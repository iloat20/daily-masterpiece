// One command that answers "is this build shippable?".
//
//   node scripts/verify_all.mjs [--fast]
//
// Phases:
//   1. dataset  — 365/365, contiguous ids, unique urls + descriptions, no
//                 800x800 "square paintings", every institution carries weight.
//   2. sources  — two live images per institution, ranged GET, latency printed.
//                 A museum whose host is blocked shows up here, not on the
//                 user's phone.
//   3. app      — :app:testDebugUnitTest, then the JUnit XML totals.
//
// --fast skips phase 3 (dataset + network only, ~30 s).
//
// Exit code 1 on any failure. This replaces the habit of remembering which of
// the fourteen scripts/*.mjs validators to run before shipping.
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const RESULTS = path.join(ROOT, 'app/build/test-results/testDebugUnitTest');
const FAST = process.argv.includes('--fast');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const EXPECTED = 365;

const failures = [];
const fail = (msg) => { failures.push(msg); console.error(`  FAIL  ${msg}`); };
const ok = (msg) => console.log(`  ok    ${msg}`);

// ---------------------------------------------------------------- 1. dataset
console.log('\n[1/3] dataset');
const seed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
const poems = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_poems.json'), 'utf8'));

if (seed.length === EXPECTED) ok(`${EXPECTED} paintings`); else fail(`paintings ${seed.length} != ${EXPECTED}`);
if (poems.length === EXPECTED) ok(`${EXPECTED} poems`); else fail(`poems ${poems.length} != ${EXPECTED}`);
seed.forEach((p, i) => { if (p.id !== i) fail(`id gap at ${i}`); });
poems.forEach((q, i) => {
  if (q.id !== i || q.pairIndex !== i) fail(`poem id/pairIndex gap at ${i}`);
});
const urls = new Set(seed.map((p) => p.commonsUrl));
if (urls.size === seed.length) ok('image urls unique'); else fail(`duplicate image urls (${seed.length - urls.size})`);
const descs = new Set(seed.map((p) => p.description));
if (descs.size === seed.length) ok('descriptions unique'); else fail(`duplicate descriptions (${seed.length - descs.size})`);
const thin = seed.filter((p) => !String(p.description || '').includes('\n\n') || p.description.length < 90);
if (!thin.length) ok('every description is a wall label'); else fail(`${thin.length} thin descriptions`);

// The old dataset claimed 800x800 for 321 works: a square that no painting is.
// Two tondi legitimately have square pixels (Raphael's Alba Madonna), so the
// gate looks at the share, not at the single row.
const square = seed.filter((p) => p.imageWidth === p.imageHeight);
if (square.length / seed.length <= 0.05) {
  ok(`no square-pixel bug (${square.length} tondo${square.length === 1 ? '' : 's'})`);
} else {
  fail(`${square.length} paintings claim square pixels — the measuring bug is back`);
}

const byMuseum = {};
for (const p of seed) byMuseum[p.museum] = (byMuseum[p.museum] || 0) + 1;
const halls = Object.entries(byMuseum).sort((a, b) => b[1] - a[1]);
console.log('        ' + halls.map(([m, n]) => `${m} ${n}`).join(' · '));
if (halls.length >= 8) ok(`${halls.length} institutions`); else fail(`only ${halls.length} institutions`);
if (halls[0][1] / seed.length <= 0.6) ok(`largest hall ${(halls[0][1] / seed.length * 100).toFixed(0)}%`); else fail(`largest hall ${halls[0][1]} is too dominant`);

const artists = {};
for (const p of seed) artists[p.artist] = (artists[p.artist] || 0) + 1;
console.log(`        ${Object.keys(artists).length} painters, ${Object.values(artists).filter((n) => n > 1).length} repeat`);

// ---------------------------------------------------------------- 2. sources
console.log('\n[2/3] sources (ranged GET, 2 per institution)');
const sample = (museum) => {
  const rows = seed.filter((p) => p.museum === museum);
  const step = Math.max(1, Math.floor(rows.length / 2));
  return rows.filter((_, i) => i % step === 0).slice(0, 2);
};

// Read only the first bytes of a body, then hang up. Buffering a 20 MB Met
// JPEG just to see whether it exists is how a 20 s gate becomes a 2 min gate.
const sniff = async (url, headers, ms) => {
  const r = await fetch(url, { headers: { 'User-Agent': UA, ...headers }, signal: AbortSignal.timeout(ms) });
  if (!r.ok) {
    const err = new Error(`HTTP ${r.status}`);
    err.status = r.status;
    throw err;
  }
  const ct = (r.headers.get('content-type') || '').toLowerCase();
  if (ct && !ct.startsWith('image/')) throw new Error(`content-type ${ct.slice(0, 40)}`);
  let head = Buffer.alloc(0);
  for await (const chunk of r.body) {
    head = Buffer.concat([head, chunk]).subarray(0, 8);
    if (head.length >= 3) break;
  }
  return head;
};

const probe = async (url) => {
  const t0 = Date.now();
  let last = null;
  // Range first (2048 bytes instead of 20 MB), then a plain GET: the Met's
  // IIIF endpoint answers 400 to Range but serves the app a 200 happily.
  for (const headers of [{ Range: 'bytes=0-2047' }, {}]) {
    try {
      const head = await sniff(url, headers, 20000);
      const jpeg = head.length >= 3 && head[0] === 0xff && head[1] === 0xd8 && head[2] === 0xff;
      return jpeg
        ? { ok: true, ms: Date.now() - t0 }
        : { ok: false, ms: Date.now() - t0, why: 'not JPEG' };
    } catch (e) {
      last = e;
    }
  }
  return { ok: false, ms: Date.now() - t0, why: String((last && last.message) || 'unknown').slice(0, 60) };
};

for (const [museum] of halls) {
  const rows = sample(museum);
  const res = await Promise.all(rows.map((p) => probe(p.commonsUrl)));
  const worst = Math.max(...res.map((r) => r.ms));
  const bad = res.filter((r) => !r.ok);
  if (bad.length) fail(`${museum}: ${bad.map((b) => b.why).join(', ')} (${worst}ms)`);
  else ok(`${museum}: ${res.length}/${res.length} · ${worst}ms`);
}

// -------------------------------------------------------------------- 3. app
if (!FAST) {
  console.log('\n[3/3] app · :app:testDebugUnitTest');
  const code = await new Promise((resolve) => {
    const p = spawn('gradlew.bat', [':app:testDebugUnitTest', '--console=plain', '-q'], {
      cwd: ROOT, stdio: 'inherit', shell: true,
    });
    p.on('exit', (c) => resolve(c ?? 1));
  });
  if (code !== 0) fail(`gradle test exit ${code}`);
  else ok('gradle test green');
}

if (fs.existsSync(RESULTS)) {
  let tests = 0, fails = 0, errs = 0, skipped = 0;
  for (const f of fs.readdirSync(RESULTS).filter((n) => n.endsWith('.xml'))) {
    const x = fs.readFileSync(path.join(RESULTS, f), 'utf8');
    const head = /<testsuite[^>]*>/.exec(x)?.[0] || '';
    const n = (a) => Number((new RegExp(`${a}="(\\d+)"`).exec(head) || [])[1] || 0);
    tests += n('tests'); fails += n('failures'); errs += n('errors'); skipped += n('skipped');
  }
  console.log(`        JUnit ${tests} tests / ${fails} failures / ${errs} errors / ${skipped} skipped`);
  if (fails || errs) fail('JUnit reported failures');
}

console.log('');
if (failures.length) {
  console.error(`FAILED: ${failures.length} problem(s)`);
  process.exit(1);
}
console.log(`PASS — ${seed.length} paintings, ${halls.length} institutions, ${Object.keys(artists).length} painters`);
