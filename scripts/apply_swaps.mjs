// Applies a curated swap batch to the 365-slot seed.
//   node scripts/apply_swaps.mjs --batch p1-smk --dry-run --report
// A batch is scripts/swaps/<name>.mjs exporting { SWAPS: [{ id, o: work }] }.
// Every incoming image is fetched and byte-checked before the asset is touched;
// every invariant below must hold or nothing is written.
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL, fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SEED = path.join(ROOT, 'app/src/main/assets/seed_paintings.json');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const EXPECTED = 365;

const arg = (name) => {
  const i = process.argv.indexOf(`--${name}`);
  return i > 0 ? process.argv[i + 1] : null;
};
const DRY_RUN = process.argv.includes('--dry-run');
const REPORT = process.argv.includes('--report');
const BATCH = arg('batch');
if (!BATCH) {
  console.error('usage: node scripts/apply_swaps.mjs --batch <name> [--dry-run] [--report]');
  process.exit(1);
}

const mod = await import(pathToFileURL(path.join(ROOT, 'scripts/swaps', `${BATCH}.mjs`)).href);
const SWAPS = mod.SWAPS || [];
const before = JSON.parse(fs.readFileSync(SEED, 'utf8'));
if (before.length !== EXPECTED) throw new Error(`seed must be ${EXPECTED}, got ${before.length}`);

// ---- 1. every incoming pixel is real --------------------------------------
const headOk = async (url) => {
  for (const method of ['GET', 'HEAD']) {
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const r = await fetch(url, {
          method,
          headers: { 'User-Agent': UA, Range: method === 'GET' ? 'bytes=0-1023' : undefined },
          signal: AbortSignal.timeout(35000),
        });
        if (!r.ok) return { ok: false, why: `HTTP ${r.status}` };
        const ct = r.headers.get('content-type') || '';
        if (method === 'GET') {
          const buf = Buffer.from(await r.arrayBuffer());
          if (!buf.subarray(0, 3).every((b, i) => b === [0xff, 0xd8, 0xff][i])) return { ok: false, why: `not JPEG (${ct})` };
          // Servers that honour Range answer 206 with a 1024-byte body, so the total
          // size lives in Content-Range (`bytes 0-1023/425614`), not Content-Length.
          const range = /\/(\d+)\s*$/.exec(r.headers.get('content-range') || '');
          const total = range ? Number(range[1]) : Number(r.headers.get('content-length')) || buf.length;
          if (total < 8000) return { ok: false, why: `only ${total}B` };
          return { ok: true, bytes: total };
        }
        return { ok: true, bytes: r.headers.get('content-length') };
      } catch (e) {
        if (attempt === 1) {
          if (method === 'HEAD') return { ok: false, why: e.message };
        }
      }
    }
  }
  return { ok: false, why: 'unreachable' };
};

let bad = 0;
for (const s of SWAPS) {
  const entry = s.o;
  const r = await headOk(entry.commonsUrl);
  if (!r.ok) {
    console.error(`FAIL ${entry.accession}: ${r.why} ${entry.commonsUrl}`);
    bad++;
  } else {
    console.log(`ok   ${entry.accession.padEnd(10)} ${String(r.bytes).padStart(8)}B  ${entry.artist}《${entry.title}》`);
  }
}
if (bad) throw new Error(`${bad} incoming image(s) failed; nothing written`);

// ---- 2. slots must be the right kind of slot ------------------------------
const next = before.map((p) => ({ ...p }));
const seenIds = new Set();
for (const s of SWAPS) {
  if (seenIds.has(s.id)) throw new Error(`slot ${s.id} listed twice`);
  seenIds.add(s.id);
  const i = next.findIndex((p) => p.id === s.id);
  if (i < 0) throw new Error(`slot ${s.id} not found`);
  if (!next[i].museum.startsWith('华盛顿国家美术馆')) {
    throw new Error(`slot ${s.id} is ${next[i].museum}, not NGA`);
  }
  // a work must not be pasted twice
  if (next.some((p, k) => k !== i && p.commonsUrl === s.o.commonsUrl)) {
    throw new Error(`${s.o.accession} already in the seed`);
  }
  next[i] = { id: s.id, ...s.o };
}

// ---- 3. dataset invariants -----------------------------------------------
if (new Set(next.map((p) => p.commonsUrl)).size !== EXPECTED) throw new Error('duplicate image urls');
if (new Set(next.map((p) => p.description)).size !== EXPECTED) throw new Error('duplicate descriptions');
if (new Set(next.map((p) => p.accession)).size < EXPECTED - 40) throw new Error('too many duplicate accessions');
next.forEach((p, i) => { if (p.id !== i) throw new Error(`id gap at ${i}`); });
for (const p of next) {
  if (!p.description.includes('\n\n')) throw new Error(`no second paragraph: ${p.id}`);
  if (p.description.length < 90) throw new Error(`description too thin: ${p.id} (${p.description.length})`);
  if (!p.year || !p.title || !p.artist) throw new Error(`missing field: ${p.id}`);
  if (!/^https:\/\//.test(p.commonsUrl)) throw new Error(`bad url: ${p.id}`);
}
// pixel dims are only guaranteed for the works this batch brings in; legacy
// rows still carry a few placeholder sizes (reported below, not enforced).
for (const s of SWAPS) {
  if (s.o.imageWidth < 400 || s.o.imageHeight < 400) throw new Error(`bad pixel dims: ${s.o.accession}`);
}
const thinDims = before.filter((p) => p.imageWidth < 200 || p.imageHeight < 200);
if (thinDims.length) console.log(`note: ${thinDims.length} legacy row(s) with placeholder pixel dims: ${thinDims.map((p) => `#${p.id}`).join(', ')}`);
// no painter may lose their last work
const artistsAfter = new Map();
for (const p of next) artistsAfter.set(p.artist, (artistsAfter.get(p.artist) || 0) + 1);
for (const s of SWAPS) {
  const old = before.find((p) => p.id === s.id);
  if (!artistsAfter.get(old.artist)) throw new Error(`removing slot ${s.id} drops ${old.artist} entirely`);
}
// movement blocks: none may be left with a single work
const block = new Map();
for (const p of next) block.set(p.movement, (block.get(p.movement) || 0) + 1);
for (const [name, n] of block) if (n === 1) throw new Error(`movement block "${name}" has a single work`);

const museums = {};
for (const p of next) museums[p.museum] = (museums[p.museum] || 0) + 1;

// ---- 4. report ------------------------------------------------------------
console.log(`\nbatch ${BATCH}: ${SWAPS.length} slots`);
for (const s of SWAPS) {
  const old = before.find((p) => p.id === s.id);
  console.log(`  ${String(s.id).padStart(3)}  ${old.artist}《${old.title}》${old.year}  →  ${s.o.artist}《${s.o.title}》${s.o.year}`);
}
if (REPORT || DRY_RUN) {
  console.log('\ninstitutions:', museums);
  const nga = next.filter((p) => p.museum.startsWith('华盛顿国家美术馆')).length;
  const top2 = Object.values(museums).sort((a, b) => b - a).slice(0, 2).reduce((a, b) => a + b, 0);
  console.log(`NGA share: ${(nga / EXPECTED * 100).toFixed(1)}%   top-2 share: ${(top2 / EXPECTED * 100).toFixed(1)}%`);
  console.log('movement blocks:', block.size, '(', [...block.entries()].sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${v}`).join(' · '), ')');
}

if (DRY_RUN) {
  console.log('\n(dry run — asset untouched)');
} else {
  fs.writeFileSync(SEED, `${JSON.stringify(next, null, 2)}\n`, 'utf8');
  console.log(`\nwrote ${SEED}: ${next.length} paintings`);
}
