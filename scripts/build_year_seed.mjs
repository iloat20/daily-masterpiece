// Build the 365-day year from the curated month files in scripts/curated/.
//
//   node scripts/build_year_seed.mjs [--dry-run] [--report] [--months=1,2]
//
// The year is curated by hand: each month file names the works, their Chinese
// titles, a viewing note and a paired poem line. This script resolves every row
// against the holding museum's own catalogue (bundled indexes, the NGA object
// endpoint, or the Cleveland / V&A open-access APIs), verifies that the image is
// served, and writes the two shipped assets:
//
//   app/src/main/assets/seed_paintings.json   id = day of the year - 1
//   app/src/main/assets/seed_poems.json       pairIndex = same id
//
// Days with a fixed `d` are anchors (solar terms, festivals). The remaining
// works of a month are placed by the pacing rules at the bottom of the file so
// that neighbouring days never share a painter or a wall. The build fails on any
// violation rather than shipping a year that reads in blocks.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { ASSETS, ROOT, loadCatalog, ngaObject } from './catalog.mjs';
import { cleFind, vaFind } from './api_find.mjs';

const DRY_RUN = process.argv.includes('--dry-run');
const REPORT = process.argv.includes('--report');
const ONLY = (process.argv.find((a) => a.startsWith('--months=')) || '').replace('--months=', '').split(',').filter(Boolean).map(Number);
const MONTH_DAYS = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/4.0)';

const problems = [];
const fail = (msg) => problems.push(msg);

// ---------- catalogue ----------
const catalog = loadCatalog();
const byKey = new Map(catalog.map((r) => [`${r.src}:${r.key}`, r]));

const clean = (s) => String(s || '').replace(/\s+/g, ' ').trim();
const fold = (s) => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

/** "Caravaggio (Italian, 1571–1610)" -> "Caravaggio"; "Rubens, Peter Paul" stays. */
function cleanArtist(raw) {
  const s = clean(raw).replace(/\s*\([^)]*\)/g, '').replace(/\s*,\s*(?:[A-Za-z]+,\s*)?(?:c\.\s*)?\d{3,4}\s*[–-]\s*\d{0,4}\s*$/, '');
  return s.replace(/\s+/g, ' ').trim();
}

// ---------- year / medium / size ----------
const ROMAN = { I: 1, II: 2, III: 3, IV: 4, V: 5, VI: 6, VII: 7, VIII: 8, IX: 9, X: 10, XI: 11, XII: 12, XIII: 13, XIV: 14, XV: 15, XVI: 16, XVII: 17, XVIII: 18, XIX: 19, XX: 20, XXI: 21 };

function expandEnd(a, b) {
  return b.length < a.length ? a.slice(0, a.length - b.length) + b : b;
}

/** Cleveland writes dates as prose; the label is Chinese, so every form is turned
 * into a calendar expression here. Ported from the 2.x builder. */
function enYear(raw) {
  const s = clean(raw);
  if (!s) return '';
  let body = s;
  let printed = '';
  const pm = body.match(/printed\s+(\d{4})/i);
  if (pm) { printed = pm[1]; body = body.replace(new RegExp(`,?\\s*printed\\s+${pm[1]}`, 'i'), ''); }
  if (/date\s*unknown/i.test(body)) return '年代未详';
  const approx = /about|probably|c\.|ca\.|circa|vers/i.test(body) ? '约' : '';
  const early = /\be(rly|arliest)\b/i.test(body);
  const late = /\blate\b/i.test(body);
  const mid = /\bmid\b/i.test(body);
  const month = body.match(/\b(January|February|March|April|May|June|July|August|September|October|November|December)\b/i);
  body = body.replace(/about|probably|c\.|ca\.|circa|\be(rly|arliest)\b|\blate\b|\bmid-|\bmid\b|\bwinter\b|\bspring\b|\bsummer\b|\bautumn\b|\bnight\b|\b(January|February|March|April|May|June|July|August|September|October|November|December)\b|,\s*dated\b|\bdated\b/gi, '').replace(/\(.*?\)/g, '').trim();
  const after = /^after\b/i.test(s);
  const before = /^before\b/i.test(s);
  const later = /or\s+later/i.test(s);
  let out = '';
  const twoYears = body.match(/(\d{3,4})\s*[–\-/]\s*(\d{2,4})/);
  const decades = [...body.matchAll(/(\d{3})0s/g)];
  if (twoYears) out = `${twoYears[1]}–${expandEnd(twoYears[1], twoYears[2])} 年`;
  else if (decades.length >= 2) out = `${decades[0][1]}0 年代–${decades[1][1]}0 年代`;
  else if (decades.length === 1) out = `${decades[0][1]}0 年代${early ? '初' : late ? '末' : mid ? '中期' : ''}`;
  else { const y = body.match(/\d{4}/); out = y ? `${y[0]} 年` : ''; }
  if (month && out) out = `${out.replace(' 年', '')} 年${month[1]}`;
  if (after) out = `${out}之后`;
  else if (before) out = `${out}之前`;
  else if (later) out = `${out}之后`;
  else if (approx && /^\d{4} 年$/.test(out)) out = `约${out}`;
  else if (approx && early) out = `约${out}`;
  if (printed) out += `（${printed} 年印制）`;
  return out;
}

const MONTH_FR = { janvier: 1, 'février': 2, fevrier: 2, mars: 3, avril: 4, mai: 5, juin: 6, juillet: 7, 'août': 8, aout: 8, septembre: 9, octobre: 10, novembre: 11, 'décembre': 12, decembre: 12 };

function frYear(raw) {
  const s = clean(raw);
  if (!s) return '';
  const cent = s.match(/([IVX]+)e?\s+siècle/i);
  const quarter = s.match(/(\d)(?:e|er)\s+(quart|tiers|moitié)/i);
  const approx = /vers|env/i.test(s) ? '约' : '';
  const years = s.match(/(\d{4})/);
  if (cent) {
    const c = ROMAN[cent[1].toUpperCase()];
    let span = '';
    if (quarter) {
      const [, n, kind] = quarter;
      if (/moitié/i.test(kind)) span = n === '1' ? '上半叶' : '下半叶';
      else if (/tiers/i.test(kind)) span = n === '1' ? '初' : n === '2' ? '中叶' : '末';
      else span = n === '1' ? '初' : n === '2' ? '上半叶' : n === '3' ? '下半叶' : '末';
    }
    return `${c} 世纪${span}`;
  }
  const range = s.match(/(\d{4})\s*[-–]\s*(\d{4})/);
  if (range) return `${approx}${range[1]}–${range[2]} 年`;
  if (years) {
    const m = s.match(new RegExp(`\\b(${Object.keys(MONTH_FR).join('|')})\\b`, 'i'));
    return m ? `${approx}${years[1]} 年${MONTH_FR[m[1].toLowerCase()]} 月` : `${approx}${years[1]} 年`;
  }
  return '';
}

function zhYear(raw, src) {
  const s = clean(raw);
  if (!s) return '';
  // Legacy seed years are already Chinese ("19世纪下半叶", 约1830-32): only tidy spacing and dashes.
  if (/[\u4e00-\u9fa5]/.test(s)) return s.replace(/(\d)\s*(世纪|年代)/g, '$1 $2').replace(/(\d)\s*-\s*(\d)/g, '$1–$2');
  if (src === 'louvre') return frYear(s);
  return enYear(s);
}

function zhMedium(raw, ctx = {}) {
  const s = clean(raw).toLowerCase();
  if (!s) return '';
  if (/[\u4e00-\u9fa5]/.test(s)) return clean(raw);
  if (/woodblock|wood-block/.test(s)) return /triptych|polyptych/.test(s) ? '彩色木刻版画（联幅）' : /color|colour/.test(s) ? '彩色木刻版画' : '木刻版画';
  if (/watercolou?r|gouache/.test(s)) return /gouache/.test(s) ? '水粉' : '水彩';
  if (/tempera/.test(s)) return /wood|panel|oak|poplar/.test(s) ? '木板蛋彩' : '蛋彩';
  if (/pastel/.test(s)) return '纸本色粉';
  if (/oil on (paper|cardboard)/.test(s) || /paper.*oil/.test(s)) return /cardboard/.test(s) ? '纸板油画' : '纸本油画';
  if (/oil on copper/.test(s)) return '铜板油画';
  if (/oil on (wood|panel|oak|board|mahogany|poplar|pine|fir)/.test(s) || /oil,.*wood/.test(s)) return '木板油画';
  if (/oil on (canvas|linen|cotton)|canvas; oil|oil.*canvas|^toile$|^toile\b/.test(s)) return '布面油画';
  if (/acrylic/.test(s)) return /oil/.test(s) ? '布面丙烯与油彩' : '丙烯';
  if (/mixed technique/.test(s)) return '木板混合技法';
  if (/^oil$|^oil on canvas$/i.test(clean(raw))) return '布面油画';
  if (/\boil\b/.test(s)) return '油画';
  if (/ink/.test(s)) return ctx.category === '中国画' ? '纸本水墨' : '水墨';
  return '';
}

function zhSize(raw) {
  const s = clean(raw);
  if (!s) return '';
  if (/[\u4e00-\u9fa5]/.test(s)) return s;
  // "85.6 x 69.9 cm" -> "85.6 × 69.9 cm"; "1,95 m x 2,02 m" -> "195 × 202 cm"
  const m = s.match(/([\d.,]+)\s*(cm|mm|m)?\s*[x×]\s*([\d.,]+)\s*(cm|mm|m)\b/i);
  if (m) {
    let a = parseFloat(m[1].replace(',', '.'));
    let b = parseFloat(m[3].replace(',', '.'));
    const unit = (m[2] || m[4]).toLowerCase();
    if (unit === 'm') { a *= 100; b *= 100; }
    if (unit === 'mm') { a /= 10; b /= 10; }
    const fmt = (v) => (Number.isInteger(v) ? String(v) : v.toFixed(1).replace(/\.0$/, ''));
    return `${fmt(a)} × ${fmt(b)} cm`;
  }
  return s;
}

// ---------- image verification ----------
const DIMS_FILE = path.join(ROOT, 'scripts/image_dims.json');
const dims = JSON.parse(fs.readFileSync(DIMS_FILE, 'utf8'));
const changedDims = new Set();

function jpegSize(buf) {
  let i = 2;
  while (i < buf.length - 9) {
    if (buf[i] !== 0xff) { i++; continue; }
    const marker = buf[i + 1];
    if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
      return { height: buf.readUInt16BE(i + 5), width: buf.readUInt16BE(i + 7) };
    }
    const len = buf.readUInt16BE(i + 2);
    if (len <= 0) break;
    i += 2 + len;
  }
  return null;
}

function pngSize(buf) {
  if (buf.length >= 24 && buf.toString('ascii', 1, 4) === 'PNG') return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
  return null;
}

async function probe(url, timeout = 45000) {
  if (dims[url] && dims[url].ok) return dims[url];
  const host = new URL(url).host;
  // The Tretyakov CDN resets a connection when asked for more than one image
  // at a time, so its requests are chained.
  const run = async () => {
    for (let attempt = 0; attempt < 4; attempt++) {
      try {
        const r = await fetch(url, { headers: { 'User-Agent': UA, Range: 'bytes=0-65535' }, signal: AbortSignal.timeout(timeout) });
        if (!r.ok) { if (r.status === 404) return null; continue; }
        const buf = Buffer.from(await r.arrayBuffer());
        const dim = jpegSize(buf) || pngSize(buf);
        if (!dim) continue;
        return { ok: true, width: dim.width, height: dim.height, bytes: Number(r.headers.get('content-range')?.split('/')[1]) || buf.length };
      } catch { /* retry */ }
      await new Promise((res) => setTimeout(res, 800 * (attempt + 1)));
    }
    return null;
  };
  const out = host === 'cdn.tretyakov.ru' ? await serialize(host, run) : await run();
  if (out) { dims[url] = out; changedDims.add(url); }
  return out;
}

const chains = new Map();
function serialize(key, fn) {
  const prev = chains.get(key) || Promise.resolve();
  const next = prev.then(fn, fn);
  chains.set(key, next.catch(() => {}));
  return next;
}

async function pool(items, n, fn) {
  const out = new Array(items.length);
  let next = 0;
  await Promise.all(Array.from({ length: Math.min(n, items.length) }, async () => {
    while (next < items.length) { const i = next++; out[i] = await fn(items[i], i); }
  }));
  return out;
}

// ---------- resolve ----------
async function resolve(entry) {
  const { s: src, k: key } = entry;
  if (src === 'cle' || src === 'va') {
    const [artist, titleRe] = key.split('|');
    const rows = src === 'cle' ? await cleFind(artist, titleRe ? new RegExp(titleRe, 'i') : null) : await vaFind(artist, titleRe ? new RegExp(titleRe, 'i') : null);
    const rec = rows[0];
    if (!rec) { fail(`${src} lookup empty: ${key}`); return null; }
    return { ...rec, src, key: rec.key };
  }
  const rec = byKey.get(`${src}:${key}`);
  if (!rec) { fail(`catalog miss: ${src}:${key}`); return null; }
  const out = { ...rec };
  if (src === 'nga') {
    const obj = await ngaObject(key);
    if (obj) {
      out.medium = obj.medium || '';
      const lines = String(obj.dimensions || '').split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
      const overall = lines.find((l) => /^overall/i.test(l)) || lines[0] || '';
      out.size = overall.replace(/^overall:?\s*/i, '');
    }
  }
  return out;
}

// ---------- compose ----------
function compose(entry, rec) {
  const e = entry;
  const museum = rec.museum;
  const category = e.c || rec.category || '油画';
  const year = e.y || zhYear(rec.year, rec.src);
  let medium = e.m || (rec.src === 'seed' ? rec.medium : zhMedium(rec.medium, { category }));
  const size = e.z !== undefined ? e.z : zhSize(rec.size);
  if (!medium) { fail(`medium untranslated: ${rec.src}:${rec.key} "${rec.medium}"`); medium = '油画'; }
  if (!year) fail(`year untranslated: ${rec.src}:${rec.key} "${rec.year}"`);
  const artistEn = e.en || cleanArtist(rec.artist);
  const titleEn = clean(rec.title).replace(/\s*\[(obverse|reverse|recto|verso)\]$/i, '');
  const life = e.life ? `，${e.life}` : '';
  const label = `${e.a}（${artistEn}${life}）《${e.t}》，${year}，${medium}${size ? `，${size}` : ''}，${museum}藏。`;
  const note = e.n.trim();
  const description = `${label}\n\n${note}`;
  return {
    id: 0,
    title: e.t,
    titleEn,
    artist: e.a,
    artistEn,
    year,
    medium,
    size,
    museum,
    department: e.dep || rec.department || (museum === '华盛顿国家美术馆' ? '绘画部' : museum === '维多利亚与阿尔伯特博物馆' ? '绘画部' : '馆藏'),
    accession: rec.accession || String(rec.key),
    category,
    commonsUrl: rec.image,
    imageWidth: rec.w || 800,
    imageHeight: rec.h || 800,
    imageBytes: 0,
    description,
  };
}

function composePoem(entry, id) {
  const [dynasty, author, title, line, note] = entry.p;
  return { id, line, dynasty, author, title, appreciation: note.trim(), pairIndex: id };
}

// ---------- pacing ----------
/** Place the month's free works into the open days. Neighbouring days never
 * share a painter, no wall runs longer than two days, and famous and obscure
 * works alternate wherever the month allows it. */
function place(days, entries) {
  const slots = new Array(days).fill(null);
  const free = [];
  for (const e of entries) {
    if (e.d) {
      if (e.d < 1 || e.d > days) { fail(`day ${e.d} outside month for ${e.t}`); continue; }
      if (slots[e.d - 1]) fail(`two works anchored on day ${e.d}`);
      slots[e.d - 1] = e;
    } else free.push(e);
  }
  const yearOf = (e) => Number((e.y || byKey.get(`${e.s}:${e.k}`)?.year || '').match(/\d{4}/)?.[0] || 0);
  const usedMuseum = {};
  for (const e of entries) usedMuseum[e.s] = 0;
  const LIVE_MUSEUM = { cle: '克利夫兰艺术博物馆', va: '维多利亚与阿尔伯特博物馆' };
  const museumOf = (e) => (e ? (byKey.get(`${e.s}:${e.k}`) || {}).museum || LIVE_MUSEUM[e.s] || '' : '');
  const fits = (cand, i) => {
    const prev = i > 0 ? slots[i - 1] : null;
    const prev2 = i > 1 ? slots[i - 2] : null;
    const next = slots[i + 1] || null;
    const next2 = slots[i + 2] || null;
    if (prev && prev.a === cand.a) return false;
    if (next && next.a === cand.a) return false;
    const m = museumOf(cand);
    // A wall may hold two days at most, counting fixed anchors on either side.
    if (museumOf(prev) === m && museumOf(prev2) === m) return false;
    if (museumOf(prev) === m && museumOf(next) === m) return false;
    if (museumOf(next) === m && museumOf(next2) === m) return false;
    return true;
  };
  const score = (cand, i) => {
    const prev = i > 0 ? slots[i - 1] : null;
    let s = 0;
    if (prev) {
      if (museumOf(prev) !== museumOf(cand)) s += 4; else s -= 3;
      if (prev.f !== cand.f) s += 2;
      if (Math.abs(yearOf(prev) - yearOf(cand)) > 60) s += 1;
      // After a famous day, prefer the most obscure work available, and vice versa.
      if (prev.f === 1 && cand.f === 3) s += 2;
      if (prev.f === 3 && cand.f === 1) s += 2;
    }
    // Draw first from the wall with the most works still waiting, so a crowded
    // month cannot end with a run that the pacing rules forbid.
    const waiting = free.filter((e) => museumOf(e) === museumOf(cand)).length;
    s += Math.min(waiting, 10) * 0.6;
    return s;
  };
  for (let i = 0; i < days; i++) {
    if (slots[i]) { usedMuseum[museumOf(slots[i])] = (usedMuseum[museumOf(slots[i])] || 0) + 1; continue; }
    let best = -1;
    let bestScore = -Infinity;
    for (let j = 0; j < free.length; j++) {
      if (!fits(free[j], i)) continue;
      const sc = score(free[j], i) - j * 1e-6; // stable: author order breaks ties
      if (sc > bestScore) { bestScore = sc; best = j; }
    }
    if (best < 0) { fail(`no legal work for day ${i + 1} of the month`); slots[i] = free.shift(); continue; }
    const [e] = free.splice(best, 1);
    slots[i] = e;
    usedMuseum[museumOf(e)] = (usedMuseum[museumOf(e)] || 0) + 1;
  }
  if (free.length) fail(`${free.length} works left over after filling ${days} days`);
  return slots;
}

// ---------- main ----------
async function main() {
  const months = [];
  for (let m = 1; m <= 12; m++) {
    if (ONLY.length && !ONLY.includes(m)) continue;
    const file = path.join(ROOT, 'scripts/curated', `m${String(m).padStart(2, '0')}.mjs`);
    if (!fs.existsSync(file)) { fail(`missing month file m${String(m).padStart(2, '0')}.mjs`); continue; }
    const mod = await import(pathToFileURL(file).href);
    months.push({ month: m, entries: mod.ENTRIES });
  }

  const paintings = [];
  const poems = [];
  const seen = new Set();
  const seenUrl = new Set();
  const seenLine = new Set();
  let id = 0;
  for (const { month, entries } of months) {
    const days = MONTH_DAYS[month - 1];
    if (entries.length !== days) fail(`month ${month}: ${entries.length} works for ${days} days`);
    for (const e of entries) {
      if (seen.has(`${e.s}:${e.k}`)) fail(`duplicate work ${e.s}:${e.k}`);
      seen.add(`${e.s}:${e.k}`);
      if (seenLine.has(e.p[3])) fail(`duplicate poem line: ${e.p[3]}`);
      seenLine.add(e.p[3]);
      for (const field of ['t', 'a', 'n']) {
        if (/[A-Za-z]/.test(e[field])) fail(`Latin letters in ${field} of ${e.s}:${e.k}`);
      }
      if (/[A-Za-z]/.test(e.p[4])) fail(`Latin letters in pairing note of ${e.s}:${e.k}`);
      if (e.n.length < 60 || e.n.length > 260) fail(`note length ${e.n.length} for ${e.s}:${e.k}`);
    }
    const slots = place(days, entries);
    for (let d = 0; d < days; d++) {
      const e = slots[d];
      if (!e) continue;
      const rec = await resolve(e);
      if (!rec) continue;
      if (seenUrl.has(rec.image)) fail(`duplicate image ${rec.image}`);
      seenUrl.add(rec.image);
      const p = compose(e, rec);
      p.id = id;
      paintings.push(p);
      poems.push(composePoem(e, id));
      id++;
    }
    console.log(`month ${String(month).padStart(2)}: ${slots.filter(Boolean).length} works`);
  }

  // Image reachability + pixel size for every row that does not carry a
  // dimension already (indexes measured at 2.18.0 keep theirs).
  const need = paintings.filter((p) => p.imageWidth === 800 && p.imageHeight === 800);
  console.log(`probing ${need.length} images`);
  await pool(need, 6, async (p) => {
    const out = await probe(p.commonsUrl);
    if (!out) { fail(`image unreachable: ${p.museum} ${p.titleEn} ${p.commonsUrl}`); return; }
    p.imageWidth = out.width;
    p.imageHeight = out.height;
    p.imageBytes = out.bytes;
  });

  // Year-level checks: a wall never runs three days, a painter never twice.
  for (let i = 1; i < paintings.length; i++) {
    if (paintings[i].artist === paintings[i - 1].artist) fail(`same painter on consecutive days ${i - 1}/${i}: ${paintings[i].artist}`);
    if (i > 1 && paintings[i].museum === paintings[i - 1].museum && paintings[i].museum === paintings[i - 2].museum) fail(`three days from ${paintings[i].museum} at ${i}`);
  }
  for (const p of paintings) {
    if (p.description.length < 90) fail(`description too short for ${p.title}`);
  }
  const lines = poems.map((q) => q.line);
  if (new Set(lines).size !== lines.length) fail('duplicate poem lines across the year');
  if (!ONLY.length && paintings.length !== 365) fail(`year has ${paintings.length} works, expected 365`);

  if (problems.length) {
    console.error(`BUILD FAILED (${problems.length}):\n  - ` + problems.join('\n  - '));
    process.exit(1);
  }

  const museums = {};
  const fame = {};
  for (const p of paintings) museums[p.museum] = (museums[p.museum] || 0) + 1;
  console.log('museums:', museums);
  console.log('total:', paintings.length);
  if (REPORT) paintings.forEach((p) => console.log(String(p.id).padStart(3), '|', p.museum.slice(0, 6), '|', p.artist, '|', p.title, '|', p.year, '|', p.medium, '|', p.size));

  if (DRY_RUN) { console.log('(dry run)'); return; }
  fs.writeFileSync(path.join(ASSETS, 'seed_paintings.json'), JSON.stringify(paintings, null, 2) + '\n', 'utf8');
  fs.writeFileSync(path.join(ASSETS, 'seed_poems.json'), JSON.stringify(poems, null, 2) + '\n', 'utf8');
  if (changedDims.size) fs.writeFileSync(DIMS_FILE, JSON.stringify(dims, null, 1) + '\n', 'utf8');
  console.log(`wrote seed_paintings.json / seed_poems.json (${paintings.length} rows)`);
}

main().catch((e) => { console.error('BUILD FAILED:', e); process.exit(1); });
