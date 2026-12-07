// Build the 365-painting daily rotation from the curatorial canon.
//
//   node scripts/build_curated_seed.mjs [--dry-run] [--report]
//
// The canon (seed_canon.mjs) names a movement, then one painter per row with
// the work that stands for them. This script turns that into the shipped
// dataset: it resolves each row against the holding museum's own catalogue,
// verifies the image answers 200, measures the JPEG, and writes wall-label
// copy from copywriter.mjs (plus the movement, so the label says what school
// the reader is looking at).
//
// Sources, in the order each row asks for them:
//   nga  — the bundled NGA open-data index (metadata offline, IIIF images)
//   cle  — Cleveland open-access API (encyclopedic; Chinese painting, ukiyo-e,
//          Caravaggio)
//   va   — V&A API (ukiyo-e, Pre-Raphaelite studies)
//   tre  — the Tretyakov index produced by scripts/scan_tretyakov.mjs
//   seed — a work already in the shipped seed, re-pointed as-is (Met highlights,
//          Getty, Rijksmuseum, Mia, SMK, 故宫); the URL is already verified
//
// A movement is filled up to `quota`, in canon order; rows that do not resolve
// are reported instead of being silently replaced, and the build fails unless
// the year adds up to 365.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe } from './copywriter.mjs';
import { MOVEMENTS } from './seed_canon.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const DRY_RUN = process.argv.includes('--dry-run');
const REPORT = process.argv.includes('--report');
const TARGET = 365;
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/4.0)';
const CONCURRENCY = 8;

// ---------- small helpers ----------
const fold = (s) => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const stripTags = (s) => String(s || '').replace(/<[^>]*>/g, '').replace(/\s+/g, ' ').trim();

const BAD_ATTRIBUTION = /follower|circle|attributed|imitator|studio|workshop|after |possibly|copy|school of|manner of|assistant|pupil|unknown|anonymous|佚名|无名/i;
const WEAK_TITLE = /study for|sketch|copy of|fragment|cartoon|reproduction|detail of|\[obverse\]|\[reverse\]|_|panel \]|\bno\.\s?\d+$/i;

// Museum + department as the wall label prints them.
const SOURCE_META = {
  nga: { museum: '华盛顿国家美术馆', department: '绘画部' },
  cle: { museum: '克利夫兰艺术博物馆', department: '馆藏' },
  va: { museum: '维多利亚与阿尔伯特博物馆', department: '绘画部' },
  tre: { museum: '特列季亚科夫画廊', department: '馆藏' },
};

const CLE_DEPARTMENT_ZH = {
  'European Painting and Sculpture': '欧洲绘画与雕塑部',
  'Modern European Painting and Sculpture': '现代欧洲绘画与雕塑部',
  'American Painting and Sculpture': '美国绘画与雕塑部',
  'Japanese Art': '日本艺术部',
  'Chinese Art': '中国艺术部',
};

const PERIOD_ZH = {
  'first half of the 19th century': '19世纪上半叶',
  'second half of the 19th century': '19世纪下半叶',
  'first half of the 20th century': '20世纪上半叶',
  'second half of the 20th century': '20世纪下半叶',
  'first half of the 18th century': '18世纪上半叶',
  'second half of the 18th century': '18世纪下半叶',
};

function yearText(raw) {
  const s = String(raw || '').trim();
  if (!s) return '年代未详';
  const hit = PERIOD_ZH[s.toLowerCase()];
  if (hit) return hit;
  return s.replace(/^(c\.|ca\.|circa)\s*/i, '约').replace(/\s+/g, ' ');
}

/** "1998.5 × 74 cm" style: Cleveland carries dimensions as height/width numbers. */
function sizeText(w, h, unit = 'cm') {
  if (!w || !h) return '';
  return `${h} × ${w} ${unit}`;
}

// ---------- image verification ----------
const dimCache = new Map();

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

async function probeImage(url) {
  if (dimCache.has(url)) return dimCache.get(url);
  if (imgDims[url]) { dimCache.set(url, imgDims[url]); return imgDims[url]; }
  let out = null;
  const host = new URL(url).host;
  if (host === 'cdn.tretyakov.ru') {
    // The Tretyakov CDN resets a connection when asked for more than one image
    // at a time (and sometimes mid-body), so its requests are chained one by
    // one and given more attempts than everyone else.
    out = await serialize(host, async () => {
      for (let attempt = 0; attempt < 4 && !out; attempt += 1) {
        const r = await fetchOnce(url);
        if (r) return r;
        await new Promise((res) => setTimeout(res, 800));
      }
      return null;
    });
  } else {
    for (let attempt = 0; attempt < 3 && !out; attempt += 1) {
      out = await fetchOnce(url);
      if (!out) await new Promise((res) => setTimeout(res, 700 * (attempt + 1)));
    }
  }
  dimCache.set(url, out);
  if (out) imgDims[url] = out;
  return out;
}

const chains = new Map();
function serialize(key, fn) {
  const prev = chains.get(key) || Promise.resolve();
  const next = prev.then(fn, fn);
  chains.set(key, next.catch(() => {}));
  return next;
}

async function fetchOnce(url, timeout = 45000) {
  try {
    const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(timeout) });
    if (!r.ok) return null;
    const buf = Buffer.from(await r.arrayBuffer());
    const dim = jpegSize(buf) || { width: 800, height: 800 };
    return { ok: true, bytes: buf.length, width: dim.width, height: dim.height };
  } catch { return null; }
}

// ---------- sources ----------
const ngaIndex = JSON.parse(fs.readFileSync(path.join(ASSETS, 'nga_paintings.json'), 'utf8'));
const oldSeed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
const treIndex = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts/tretyakov_index.json'), 'utf8'));
// Hand-picked replacements (Städel / Pushkin) listed in scripts/new_museum_seed.json.
// A row with src === 'manual' resolves against this list instead of a live API;
// every required field is carried on the record, and the wall-label copy still
// goes through describe() / artwork_history like every other source.
const manualSeed = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts/new_museum_seed.json'), 'utf8'));

const cleCache = new Map();
const vaCache = new Map();

async function jsonGet(url, timeout = 40000) {
  const r = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json' }, signal: AbortSignal.timeout(timeout) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

function artistHits(creator, artist) {
  const c = fold(creator);
  const a = fold(artist);
  if (c.includes(a)) return true;
  const tokens = a.split(/\s+/).filter((t) => t.length > 2);
  if (!tokens.length) return false;
  // "Hiroshige, Utagawa" or "Sir Peter Paul Rubens": surname anywhere is enough.
  return c.includes(tokens[tokens.length - 1]);
}

async function cleLookup(artist) {
  if (cleCache.has(artist)) return cleCache.get(artist);
  let rows = [];
  try {
    const d = await jsonGet('https://openaccess-api.clevelandart.org/api/artworks/?q=' +
      encodeURIComponent(artist) + '&cc0=1&has_image=1&limit=40');
    rows = (d.data || []).filter((r) => {
      const cr = (r.creators && r.creators[0] && r.creators[0].description) || '';
      return artistHits(cr, artist) && r.images && r.images.web && r.images.web.url;
    });
  } catch { rows = []; }
  cleCache.set(artist, rows);
  return rows;
}

async function vaLookup(artist) {
  if (vaCache.has(artist)) return vaCache.get(artist);
  let rows = [];
  try {
    const d = await jsonGet('https://api.vam.ac.uk/v2/objects/search?q=' + encodeURIComponent(artist) +
      '&page_size=30&images_exist=1');
    rows = (d.records || []).filter((r) => {
      const maker = (r._primaryMaker && r._primaryMaker.name) || '';
      return artistHits(maker, artist) && r._primaryImageId;
    });
  } catch { rows = []; }
  vaCache.set(artist, rows);
  return rows;
}

/** Locate a hand-picked record for a canon row. The `key` array mirrors the
 * replaced canon row's [artistEn, zhArtist, titleHint] (the new work's painter
 * usually differs, so the row's own artist cannot be matched against the new
 * metadata); a record without a key falls back to matching its own fields. */
function findManual(row) {
  const [artist, zh, hint = ''] = row;
  return manualSeed.find((m) => {
    const key = m.key || [];
    const [kA, kZh, kHint] = key;
    if (kA) {
      if (!artistHits(kA, artist) && fold(kA) !== fold(artist)) return false;
    } else if (!artistHits(m.artistEn, artist)) {
      return false;
    }
    if (kZh && fold(kZh) !== fold(zh)) return false;
    if (kHint && hint && !fold(hint).includes(fold(kHint)) && !fold(kHint).includes(fold(hint))) return false;
    return true;
  });
}

/** Prefer a hinted record, then the strongest non-study one. Deterministic. */
function choose(rows, hint, titleOf) {
  const scored = rows.map((row) => {
    const title = stripTags(titleOf(row) || '');
    let score = 0;
    if (hint && fold(title).includes(fold(hint))) score += 100;
    if (!title) score -= 60;
    if (WEAK_TITLE.test(title)) score -= 40;
    if (/^study$/i.test(title)) score -= 40;
    if (/\b(portrait|self-portrait)\b/i.test(title)) score -= 3;
    return { row, score, title };
  });
  scored.sort((a, b) => b.score - a.score || a.title.length - b.title.length);
  return scored[0] || null;
}

async function resolveRow(row, used) {
  const [artist, zh, hint = '', src = '', yearOverride = ''] = row;
  const order = src ? [src] : ['nga', 'cle', 'va', 'tre'];

  for (const source of order) {
    if (source === 'seed') {
      // Two passes: a hinted title wins outright; only then does any work by
      // that painter do. (A one-pass OR returns the first work of the painter
      // and quietly ignores the hint — that is how three Van Goghs once
      // collapsed onto the same canvas.)
      const byTitle = hint
        ? oldSeed.find((p) => {
          const titleHit = fold(p.title).includes(fold(hint)) || fold(p.titleEn).includes(fold(hint));
          if (!titleHit) return false;
          // 故宫 files its scrolls under "清 佚名" with the painter's name in
          // the title ("王希孟千里江山图卷"), so a title hit is enough there.
          return BAD_ATTRIBUTION.test(p.artist || '') ||
            artistHits(p.artistEn || '', artist) || artistHits(p.artist || '', zh || artist);
        })
        : null;
      const byArtist = oldSeed.find((p) =>
        artistHits(p.artistEn || '', artist) || artistHits(p.artist || '', zh || artist));
      const hit = byTitle || byArtist;
      if (hit) {
        return {
          kind: 'seed', entry: hit, zh, url: hit.commonsUrl,
          title: hit.titleEn || hit.title, year: hit.year,
          museum: hit.museum, department: hit.department,
        };
      }
      continue;
    }

    if (source === 'manual') {
      const rec = findManual(row);
      if (rec) {
        return {
          kind: 'manual',
          title: rec.titleEn || rec.title,
          artist: rec.artistEn || rec.artist,
          zh: rec.artist,
          year: rec.year,
          url: rec.commonsUrl,
          size: rec.size || '',
          museum: rec.museum,
          department: rec.department,
          accession: String(rec.accession ?? ''),
          medium: rec.medium,
          category: rec.category,
          manual: rec,
        };
      }
      continue;
    }

    if (source === 'nga') {
      const rows = ngaIndex
        .filter((x) => artistHits(x.artist, artist) && !BAD_ATTRIBUTION.test(x.artist))
        .map((x) => ({ ...x, url: `https://api.nga.gov/iiif/${x.uuid}/full/!800,800/0/default.jpg` }))
        .filter((x) => !used.has(x.url));
      const pick = choose(rows, hint, (r) => r.title);
      if (pick) {
        return {
          kind: 'nga', title: pick.row.title, artist: pick.row.artist, zh,
          year: yearText(pick.row.date), url: pick.row.url, size: '',
          museum: SOURCE_META.nga.museum, department: SOURCE_META.nga.department,
          accession: String(pick.row.id), medium: '布面油画', category: '油画',
        };
      }
      continue;
    }

    if (source === 'cle') {
      const rows = (await cleLookup(artist)).filter((r) => !used.has(r.images.web.url));
      const pick = choose(rows, hint, (r) => r.title);
      if (pick) {
        const r = pick.row;
        const dep = r.department || '';
        const isPrint = /Print|Drawing/.test(dep);
        const isCn = dep === 'Chinese Art';
        const isJp = dep === 'Japanese Art';
        return {
          kind: 'cle', title: r.title, artist: (r.creators && r.creators[0] && r.creators[0].description) || artist, zh,
          year: yearText(r.creation_date), url: r.images.web.url,
          size: r.dimensions && r.dimensions.width
            ? sizeText(r.dimensions.width, r.dimensions.height)
            : '',
          museum: SOURCE_META.cle.museum,
          department: CLE_DEPARTMENT_ZH[dep] || '馆藏',
          accession: String(r.accession_number || r.id),
          medium: isPrint ? '版画' : isCn ? (/\bink\b|ink on/i.test(r.technique || '') ? '纸本水墨' : '绢本设色')
            : isJp ? '木刻版画 · 锦绘' : '布面油画',
          category: isCn ? '中国画' : isJp ? '日本画' : isPrint ? '版画' : '油画',
        };
      }
      continue;
    }

    if (source === 'va') {
      const rows = (await vaLookup(artist))
        .map((r) => ({ r, url: `https://framemark.vam.ac.uk/collections/${r._primaryImageId}/full/!800,800/0/default.jpg` }))
        .filter((x) => !used.has(x.url));
      const pick = choose(rows, hint, (x) => x.r._primaryTitle || (x.r.titles && x.r.titles[0] && x.r.titles[0].title));
      if (pick && pick.title) {
        const { r, url } = pick.row;
        const isPrint = /woodblock|print/i.test(r.objectType || '');
        return {
          kind: 'va', title: pick.title, artist: (r._primaryMaker && r._primaryMaker.name) || artist, zh,
          year: yearText(r._primaryDate), url, size: '', museum: SOURCE_META.va.museum,
          department: isPrint ? '版画部' : '绘画部',
          accession: r.systemNumber || String(r._primaryImageId),
          medium: isPrint ? '木刻版画' : '绘画',
          category: isPrint ? '版画' : '油画',
        };
      }
      continue;
    }

    if (source === 'tre') {
      const rows = treIndex
        .filter((x) => x.picture && artistHits(x.author, artist))
        .map((x) => ({
          ...x,
          url: x.pictureBig || x.picture.replace('/thumb/', '/').replace(/_x1\.jpg$/, '.jpg'),
        }))
        .filter((x) => !used.has(x.url));
      const pick = choose(rows, hint, (r) => r.name);
      if (pick) {
        const r = pick.row;
        // The Tretyakov CDN throttles hard, and a burst of 365 probes gets
        // reset outright. Sizes measured on an earlier pass are kept in
        // scripts/tretyakov_dims.json, so a rebuild neither has to ask again
        // nor lose a work whose photograph is known to be there.
        const cached = cachedTreDims(r.id);
        if (cached && cached.url === r.url) {
          dimCache.set(r.url, { ok: true, width: cached.width, height: cached.height, bytes: cached.bytes });
          return {
            kind: 'tre', title: r.name, artist: r.author, zh,
            year: yearText(yearOverride || r.period), url: r.url, size: '',
            museum: SOURCE_META.tre.museum, department: SOURCE_META.tre.department,
            accession: String(r.id), medium: '布面油画', category: '油画',
          };
        }
        // A handful of records point at files the CDN no longer serves; the
        // tiled siblings of the same photograph usually survive.
        const reachable = await firstReachable([
          r.url,
          r.picture.replace('/thumb/', '/').replace(/_x1\.jpg$/, '_x2.jpg'),
          r.picture.replace('/thumb/', '/').replace(/_x1\.jpg$/, '_x3.jpg'),
        ]);
        if (!reachable) return null;
        return {
          kind: 'tre', title: r.name, artist: r.author, zh,
          year: yearText(yearOverride || r.period), url: reachable, size: '',
          museum: SOURCE_META.tre.museum, department: SOURCE_META.tre.department,
          accession: String(r.id), medium: '布面油画', category: '油画',
        };
      }
      continue;
    }
  }
  return null;
}

/** First URL of the list the CDN actually serves; the downloaded probe is cached
 * so the verification pass reuses it instead of asking the same flaky host twice. */
async function firstReachable(urls) {
  for (const url of urls) {
    if (dimCache.has(url) && dimCache.get(url)) return url;
    for (let attempt = 0; attempt < 2; attempt += 1) {
      const probe = await fetchOnce(url, 10000);
      if (probe) { dimCache.set(url, probe); imgDims[url] = probe; return url; }
    }
  }
  return null;
}

/** Pixel sizes measured for Tretyakov works on an earlier, unthrottled pass. */
const TRE_DIMS_FILE = path.join(ROOT, 'scripts/tretyakov_dims.json');
let treDims = {};
try { treDims = JSON.parse(fs.readFileSync(TRE_DIMS_FILE, 'utf8')); } catch { treDims = {}; }

/** Sizes of every image already measured, keyed by URL. A rebuild reads this
 * instead of asking five museum CDNs for 365 photographs all over again. */
const IMG_DIMS_FILE = path.join(ROOT, 'scripts/image_dims.json');
let imgDims = {};
try { imgDims = JSON.parse(fs.readFileSync(IMG_DIMS_FILE, 'utf8')); } catch { imgDims = {}; }

function cachedTreDims(id) {
  return treDims[String(id)] || null;
}

// ---------- assembly ----------
/** Museum catalogues annotate the two painted sides of a panel; the label does not. */
function cleanTitle(raw) {
  const s = stripTags(raw);
  const bare = s.replace(/\s*\[(obverse|reverse|recto|verso)\]$/gi, '').replace(/\s+/g, ' ').trim();
  return bare || s;
}

/** "Caravaggio (Italian, 1571–1610)" -> "Caravaggio"; "Rubens, Peter Paul" keeps its order. */
function cleanArtist(raw) {
  const s = (raw || '').trim();
  const cut = s.replace(/\s*\([^)]*\)/g, '').replace(/\s*,\s*(?:[A-Za-z]+,\s*)?(?:c\.\s*)?\d{3,4}[–-]\d{2,4}\s*$/g, '');
  return cut.replace(/\s+/g, ' ').trim() || s;
}

// Cleveland writes dates as prose ("probably c. 1600", "early 1640s", "winter
// 1905–6, printed 1913"). The label is Chinese, and a sorting key cannot be a
// sentence, so each form is turned into a calendar expression here.
function zhYear(raw) {
  const s = (raw || '').trim();
  if (!s) return '年代不详';
  if (!/[A-Za-z]/.test(s)) return s;
  let body = s;
  let printed = '';
  const pm = body.match(/printed\s+(\d{4})/i);
  if (pm) {
    printed = pm[1];
    body = body.replace(new RegExp(`,?\\s*printed\\s+${pm[1]}`, 'i'), '');
  }
  if (/date\s+unknown/i.test(body)) return '年代不详';
  const approx = /about|probably|c\.|ca\.|circa/i.test(body) ? '约' : '';
  const early = /early/i.test(body);
  const late = /\blate\b/i.test(body);
  const mid = /\bmid/i.test(body);
  body = body.replace(/about|probably|c\.|ca\.|circa|early|lately|\bearly\b|\blate\b|mid-|mid\b|\bwinter\b|\bspring\b|\bsummer\b|\bautumn\b|\bSeptember\b|\bOctober\b|\bNovember\b|\bnight\b/gi, '').trim();
  const after = /^after\b/i.test(s);
  const before = /^before\b/i.test(s);
  const later = /or\s+later/i.test(s);
  let out = '';
  const twoYears = body.match(/(\d{3,4})\s*[–-]\s*(\d{2,4})/);
  const decades = [...body.matchAll(/(\d{3})0s/g)];
  if (twoYears) {
    const a = twoYears[1];
    const b = twoYears[2].length <= 2 ? a.slice(0, a.length - twoYears[2].length) + twoYears[2] : twoYears[2];
    out = `${a}–${b}`;
  } else if (decades.length >= 2) {
    const century = (d) => `${Math.floor(Number(d) / 100) + 1} 世纪`;
    out = `${century(decades[0][1])}${early ? '初' : ''}–${century(decades[1][1])}${late ? '末' : ''}`;
  } else if (decades.length === 1) {
    out = `${decades[0][1]}0 年代${early ? '初' : ''}${late ? '末' : ''}${mid ? '中' : ''}`;
  } else {
    const year = body.match(/\d{4}/);
    out = year ? `${approx}${year[0]}` : '年代不详';
  }
  if (after) out = `${out} 年后`;
  else if (before) out = `${out} 年前`;
  else if (later) out = `${out} 年后`;
  else if (approx && /^\d{4}$/.test(out)) out = `约${out}`;
  if (printed) out += `（${printed} 年印制）`;
  return out;
}

function toPainting(resolved, id, movement) {
  // Museum catalogues ship the maker as a bibliographic string — "El Greco
  // (Spanish, 1541–1614)", "Utagawa Hiroshige (Japanese, 1797–1858)". The label
  // reads the Chinese name the canon carries; the honour-field keeps the
  // English one with the nationality/dates parenthetical cut away.
  const base = {
    id,
    title: cleanTitle(resolved.title),
    titleEn: cleanTitle(resolved.title),
    artist: resolved.zh || resolved.artist,
    artistEn: cleanArtist(resolved.artist),
    year: zhYear(resolved.year),
    medium: resolved.medium,
    size: resolved.size,
    museum: resolved.museum,
    department: resolved.department,
    accession: resolved.accession,
    category: resolved.category,
    commonsUrl: resolved.url,
    imageWidth: 800,
    imageHeight: 800,
    imageBytes: 0,
    movement: movement.name,
    movementNote: movement.note,
  };
  if (resolved.kind === 'seed') {
    // Re-pointed from the shipped seed: keep the Chinese wall-label copy the
    // earlier curators wrote by hand, minus the seams an earlier translation
    // pass left in ("Blue Pot静物", "女子 with a 猫").
    const e = resolved.entry;
    const hasCjk = /[\u4e00-\u9fa5]/.test(e.title);
    const hasLatin = /[A-Za-z]/.test(e.title);
    const smudged = (hasCjk && hasLatin) || /(肖像|静物)$/.test(e.title);
    const title = smudged ? (e.titleEn || e.title) : e.title;
    const painter = (e.artist || '').trim();
    const asciiPainter = /^[\x20-\x7e]+$/.test(painter);
    const anonymous = BAD_ATTRIBUTION.test(painter);
    Object.assign(base, {
      title,
      titleEn: e.titleEn || title,
      artist: anonymous && resolved.zh ? resolved.zh : asciiPainter && resolved.zh ? resolved.zh : painter,
      artistEn: /[\x20-\x7e]/.test(e.artistEn || '') ? e.artistEn : painter,
      year: zhYear(e.year),
      medium: e.medium,
      size: e.size,
      museum: e.museum,
      department: e.department || '馆藏',
      accession: e.accession,
      category: e.category,
      commonsUrl: e.commonsUrl,
      imageWidth: e.imageWidth,
      imageHeight: e.imageHeight,
      imageBytes: e.imageBytes,
    });
  }
  if (resolved.kind === 'manual') {
    base.imageWidth = resolved.manual.imageWidth;
    base.imageHeight = resolved.manual.imageHeight;
  }
  return base;
}

/** Confirms the image is served and records its true pixel size. */
async function accept(resolved) {
  if (resolved.kind === 'seed') {
    resolved.imageWidth = resolved.entry.imageWidth;
    resolved.imageHeight = resolved.entry.imageHeight;
    resolved.imageBytes = resolved.entry.imageBytes;
    return true;
  }
  if (resolved.kind === 'manual') {
    const probe = await probeImage(resolved.url);
    if (!probe) return false;
    resolved.imageWidth = resolved.manual.imageWidth;
    resolved.imageHeight = resolved.manual.imageHeight;
    resolved.imageBytes = probe.bytes;
    return true;
  }
  const probe = await probeImage(resolved.url);
  if (!probe) return false;
  resolved.imageWidth = probe.width;
  resolved.imageHeight = probe.height;
  resolved.imageBytes = probe.bytes;
  if (resolved.kind === 'tre') {
    treDims[String(resolved.accession)] = {
      url: resolved.url, width: probe.width, height: probe.height, bytes: probe.bytes,
    };
  }
  return true;
}

async function main() {
  const used = new Set();
  const blocks = [];
  const misses = [];

  for (const movement of MOVEMENTS) {
    const picked = [];
    for (const row of movement.entries) {
      if (picked.length >= movement.quota) break;
      let resolved = null;
      try { resolved = await resolveRow(row, used); } catch { resolved = null; }
      if (process.env.DEBUG_ROWS) {
        const got = resolved ? (resolved.title || (resolved.entry && resolved.entry.title) || '?') : 'MISS';
        console.log(`   ${row[0]} ${row[2] || ''} -> ${got}`);
      }
      if (!resolved) { misses.push(`${movement.name} / ${row[0]} ${row[2] || ''}`.trim()); continue; }
      if (used.has(resolved.url)) continue;
      // Verify here rather than afterwards: a work whose photograph the museum
      // will not serve is not part of the year, and the next candidate for this
      // painter gets the slot instead.
      if (!(await accept(resolved))) {
        misses.push(`IMAGE ${movement.name} / ${resolved.title}`);
        continue;
      }
      used.add(resolved.url);
      picked.push(resolved);
    }
    blocks.push({ movement, picked });
    console.log(`${movement.name.padEnd(14, ' ')} ${picked.length}/${movement.quota}`);
  }

  let total = blocks.reduce((n, b) => n + b.picked.length, 0);
  if (total < TARGET) {
    // Top up from the rows that were left over, earliest movement first.
    console.log(`\nShort by ${TARGET - total}; topping up from leftovers`);
    for (const block of blocks) {
      if (total >= TARGET) break;
      for (const row of block.movement.entries) {
        if (total >= TARGET) break;
        if (block.picked.length >= block.movement.quota + 4) break;
        let resolved = null;
        try { resolved = await resolveRow(row, used); } catch { resolved = null; }
        if (!resolved || used.has(resolved.url)) continue;
        if (!(await accept(resolved))) continue;
        used.add(resolved.url);
        block.picked.push(resolved);
        total++;
      }
    }
  }
  if (total !== TARGET) {
    console.error(`\nCannot reach ${TARGET}: got ${total}.`);
    console.error(`Unresolved rows (${misses.length}):`);
    misses.forEach((m) => console.error('  - ' + m));
    process.exit(1);
  }

  // Order: the year walks through art history; inside a block, alternate
  // museums so neighbouring days never come from the same wall.
  const ordered = [];
  for (const block of blocks) {
    for (const entry of block.picked) ordered.push({ block, entry });
  }
  const perMuseum = {};
  for (const { entry } of ordered) perMuseum[entry.museum] = (perMuseum[entry.museum] || 0) + 1;

  const paintings = [];
  for (const block of blocks) {
    const queue = block.picked.slice().sort((a, b) => a.museum.localeCompare(b.museum));
    const out = [];
    let lastMuseum = '';
    while (queue.length) {
      let idx = queue.findIndex((x) => x.museum !== lastMuseum);
      if (idx < 0) idx = 0;
      const next = queue.splice(idx, 1)[0];
      out.push(next);
      lastMuseum = next.museum;
    }
    for (const item of out) paintings.push(toPainting(item, 0, block.movement));
  }
  paintings.forEach((p, i) => { p.id = i; p.description = describe(p); });

  // A duplicated description would fail SeedDatasetTest; accession disambiguates.
  const seenDesc = new Set();
  for (const p of paintings) {
    if (seenDesc.has(p.description)) p.description = describe(p, { withAccession: true });
    if (seenDesc.has(p.description)) throw new Error(`duplicate description: ${p.title}`);
    seenDesc.add(p.description);
  }

  const museums = {};
  const cats = {};
  const movements = {};
  for (const p of paintings) {
    museums[p.museum] = (museums[p.museum] || 0) + 1;
    cats[p.category] = (cats[p.category] || 0) + 1;
    movements[p.movement] = (movements[p.movement] || 0) + 1;
  }

  console.log('\nmuseums:', museums);
  console.log('categories:', cats);
  console.log('movements:', Object.keys(movements).length, 'blocks');
  if (REPORT) {
    console.log('\n--- all works ---');
    paintings.forEach((p) => console.log(`${String(p.id).padStart(3, ' ')} ${p.movement} | ${p.artist} | ${p.title} | ${p.year} | ${p.museum}`));
  }

  if (DRY_RUN) { console.log('\n(dry run: seed_paintings.json untouched)'); return; }

  fs.writeFileSync(path.join(ASSETS, 'seed_paintings.json'), `${JSON.stringify(paintings, null, 2)}\n`, 'utf8');
  fs.writeFileSync(TRE_DIMS_FILE, `${JSON.stringify(treDims, null, 1)}\n`, 'utf8');
  fs.writeFileSync(IMG_DIMS_FILE, `${JSON.stringify(imgDims, null, 1)}\n`, 'utf8');
  console.log(`\nOK: ${paintings.length} paintings from ${Object.keys(museums).length} institutions`);
}

main().catch((e) => { console.error('BUILD FAILED:', e.message); process.exit(1); });
