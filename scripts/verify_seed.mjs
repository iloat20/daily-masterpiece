// M2 seed validator. Checks structural invariants of the 365 painting/poem
// dataset and samples live image URLs for every reachable source
// (Cleveland web + print, V&A IIIF display + high-res).
// Usage: node scripts/verify_seed.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/2.1; +https://example.com)';
const EXPECTED = 365;
const PER_SOURCE_SAMPLE = 8;

const paintings = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
const poems = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_poems.json'), 'utf8'));
const mirror = JSON.parse(fs.readFileSync(path.join(ASSETS, 'met_mirror.json'), 'utf8'));
const errors = [];
const check = (cond, msg) => { if (!cond) errors.push(msg); };

check(paintings.length === EXPECTED, `paintings: expected ${EXPECTED}, got ${paintings.length}`);
check(poems.length === EXPECTED, `poems: expected ${EXPECTED}, got ${poems.length}`);

const required = ['title', 'titleEn', 'artist', 'artistEn', 'year', 'medium', 'museum', 'department', 'description', 'commonsUrl'];
for (const p of paintings) {
  check(p.id >= 0 && p.id < EXPECTED, `painting id out of range: ${p.id}`);
  for (const k of required) check(typeof p[k] === 'string' && p[k].trim().length > 0, `painting ${p.id}: empty ${k}`);
  check(!/\[object Object\]|<[a-z][^>]*>/i.test(p.title + p.description + p.size), `painting ${p.id}: uncleaned raw data`);
  check(/^https:\/\//.test(p.commonsUrl), `painting ${p.id}: bad image url`);
  check(p.imageWidth > 0 && p.imageHeight > 0, `painting ${p.id}: missing dimensions`);
  check(['油画', '版画', '中国画', '日本画', '其他'].includes(p.category), `painting ${p.id}: bad category ${p.category}`);
}
for (const q of poems) {
  check(q.id >= 0 && q.id < EXPECTED, `poem id out of range: ${q.id}`);
  check(q.pairIndex === q.id, `poem ${q.id}: pairIndex mismatch`);
  for (const k of ['line', 'dynasty', 'author', 'title', 'appreciation']) {
    check(typeof q[k] === 'string' && q[k].trim().length > 0, `poem ${q.id}: empty ${k}`);
  }
}
paintings.forEach((p, i) => check(p.id === i, `painting id gap at index ${i}`));
poems.forEach((q, i) => check(q.id === i && q.pairIndex === i, `poem index gap at ${i}`));
check(new Set(paintings.map((p) => p.commonsUrl)).size === EXPECTED, 'duplicate painting image urls');
check(new Set(poems.map((q) => q.line)).size === EXPECTED, 'duplicate poem lines');
check(Object.keys(mirror).length >= 6, 'met_mirror.json should contain at least 6 verified mappings');
for (const [id, url] of Object.entries(mirror)) {
  check(/^\d+$/.test(id) && /^https:\/\/upload\.wikimedia\.org\//.test(url), `bad mirror entry ${id}`);
}

const museums = {};
const cats = {};
for (const p of paintings) {
  museums[p.museum] = (museums[p.museum] || 0) + 1;
  cats[p.category] = (cats[p.category] || 0) + 1;
}
check(Object.keys(museums).length >= 5, `dataset should span at least 5 institutions, got ${Object.keys(museums).length}`);

async function headOk(url) {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const r = await fetch(url, { method: 'HEAD', headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(20000) });
      return r.ok;
    } catch {
      // Getty's IIIF box drops most parallel TLS handshakes; retry once.
    }
  }
  return false;
}

// Getty answers a single HEAD reliably but resets concurrent ones, so its
// sample is checked one URL at a time.
async function headOkSeq(urls) {
  const out = [];
  for (const url of urls) out.push(await headOk(url));
  return out;
}

function sampleOf(list, n) {
  const step = Math.max(1, Math.floor(list.length / n));
  return list.filter((_, i) => i % step === 0).slice(0, n);
}

const cleItems = paintings.filter((p) => p.commonsUrl.includes('openaccess-cdn.clevelandart.org'));
const vaItems = paintings.filter((p) => p.commonsUrl.includes('framemark.vam.ac.uk'));
const rijksItems = paintings.filter((p) => p.commonsUrl.includes('iiif.micr.io'));
const gettyItems = paintings.filter((p) => p.commonsUrl.includes('media.getty.edu'));
check(cleItems.length > 0, 'no Cleveland entries');
check(vaItems.length > 0, 'no V&A entries');
check(rijksItems.length > 0, 'no Rijksmuseum entries');
check(gettyItems.length > 0, 'no Getty entries');

const cleSample = sampleOf(cleItems, PER_SOURCE_SAMPLE);
const vaSample = sampleOf(vaItems, PER_SOURCE_SAMPLE);
const rijksSample = sampleOf(rijksItems, PER_SOURCE_SAMPLE);
const gettySample = sampleOf(gettyItems, PER_SOURCE_SAMPLE);
const [cleWeb, clePrint, vaWeb, vaHigh, rijksWeb, rijksHigh, gettyWeb, gettyHigh] = await Promise.all([
  Promise.all(cleSample.map((p) => headOk(p.commonsUrl))),
  Promise.all(cleSample.map((p) => headOk(p.commonsUrl.replace('_web.jpg', '_print.jpg')))),
  Promise.all(vaSample.map((p) => headOk(p.commonsUrl))),
  Promise.all(vaSample.map((p) => headOk(p.commonsUrl.replace('/full/!800,800/', '/full/!2400,2400/')))),
  Promise.all(rijksSample.map((p) => headOk(p.commonsUrl))),
  Promise.all(rijksSample.map((p) => headOk(p.commonsUrl.replace('/full/!800,800/', '/full/!2400,2400/')))),
  headOkSeq(gettySample.map((p) => p.commonsUrl)),
  // Getty refuses boxes larger than the source, so the app (and this check)
  // asks for `max` — the native scan — instead of an upscale.
  headOkSeq(gettySample.map((p) => p.commonsUrl.replace('/full/!800,800/', '/full/max/'))),
]);
const ok = (r) => r.filter(Boolean).length;
check(ok(cleWeb) === cleSample.length, `Cleveland web: ${ok(cleWeb)}/${cleSample.length} reachable`);
check(ok(clePrint) === cleSample.length, `Cleveland print: ${ok(clePrint)}/${cleSample.length} reachable`);
check(ok(vaWeb) === vaSample.length, `V&A display: ${ok(vaWeb)}/${vaSample.length} reachable`);
check(ok(vaHigh) === vaSample.length, `V&A high-res: ${ok(vaHigh)}/${vaSample.length} reachable`);
check(ok(rijksWeb) === rijksSample.length, `Rijks display: ${ok(rijksWeb)}/${rijksSample.length} reachable`);
check(ok(rijksHigh) === rijksSample.length, `Rijks high-res: ${ok(rijksHigh)}/${rijksSample.length} reachable`);
check(ok(gettyWeb) === gettySample.length, `Getty display: ${ok(gettyWeb)}/${gettySample.length} reachable`);
check(ok(gettyHigh) === gettySample.length, `Getty high-res: ${ok(gettyHigh)}/${gettySample.length} reachable`);

console.log(`paintings ${paintings.length} / poems ${poems.length}`);
console.log('institutions:', museums);
console.log('categories:', cats);
console.log(`poem works: ${new Set(poems.map((q) => q.title)).size} distinct titles`);
console.log(`met mirror: ${Object.keys(mirror).length} entries`);
console.log(`live sample — Cleveland web ${ok(cleWeb)}/${cleSample.length}, print ${ok(clePrint)}/${cleSample.length}`);
console.log(`live sample — V&A display ${ok(vaWeb)}/${vaSample.length}, high-res ${ok(vaHigh)}/${vaSample.length}`);
console.log(`live sample — Rijks display ${ok(rijksWeb)}/${rijksSample.length}, high-res ${ok(rijksHigh)}/${rijksSample.length}`);
console.log(`live sample — Getty display ${ok(gettyWeb)}/${gettySample.length}, high-res ${ok(gettyHigh)}/${gettySample.length}`);
if (errors.length) {
  console.error(`FAIL (${errors.length}):`);
  errors.slice(0, 20).forEach((e) => console.error('  -', e));
  process.exit(1);
}
console.log('OK — M2 multi-source dataset verified');
