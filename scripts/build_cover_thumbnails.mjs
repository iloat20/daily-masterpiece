// Bundle a handful of low-resolution covers so the exhibition strip is never
// blank: on a cold install the 640px wall images only arrive after a Wi-Fi
// warm-up, and a reader who never joins Wi-Fi would otherwise stare at twelve
// empty cards forever.
//
// Scope is deliberately tiny — the same four covers per show that
// `ExhibitionImageCache.coverUrls()` samples, at 256px, which is roughly the
// pixel size of one wall slot on a 3x phone. That is ~0.3 MB for the whole
// year in WebP, against ~62 MB if every exhibition image were bundled.
//
// This script downloads JPEG thumbnails; run
// `python scripts/optimize_bundled_images.py` afterwards to convert them to
// WebP and refresh the `bytes` field before building a release.
//
// One group is left out, for a technical reason rather than licensing — this is
// a personal, non-commercial build and the licence is not the blocker:
//   - Cleveland: its CDN has no small derivative (`_web` is 653 KB for one
//     cover), so bundling two of them would cost more than the other 46.
// SMK is included again: its main IIP host is silent here, but the thumb
// gateway serves the same identifier (the rewrite mirrors CommonsImage).
//
//   node scripts/build_cover_thumbnails.mjs --dry-run   # sizes, no writes
//   node scripts/build_cover_thumbnails.mjs            # download + index
//   node scripts/build_cover_thumbnails.mjs --prune    # also drop stale files

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const COLLECTIONS = path.join(ROOT, 'app/src/main/assets/collections.json');
const OUT_DIR = path.join(ROOT, 'app/src/main/assets/covers');
const INDEX = path.join(OUT_DIR, 'index.json');
const UA = 'Mozilla/5.0 (daily-masterpiece/2.2)';

const WIDTH = 256;
const COVERS_PER_SHOW = 4;
const MAX_BYTES = 64 * 1024;

// Hosts that serve one fixed-size JPEG and no thumbnail rendition. The original
// is fetched anyway and `optimize_bundled_images.py` shrinks it to 256px before
// it reaches the APK, so a show is never left without a cover for that reason.
const FIXED_SIZE_HOSTS = [
  'openaccess-cdn.clevelandart.org', 'cdn.staedelmuseum.de', 'whitneymedia.org',
  'cdn.tretyakov.ru', 'collectionapi.metmuseum.org',
];
const MAX_SOURCE_BYTES = 6 * 1024 * 1024;
const SKIP = [];

/** Mirrors ExhibitionImageCache.coverUrls: a spread, not the first four. */
function coverUrls(urls, count = COVERS_PER_SHOW) {
  if (urls.length === 0) return [];
  if (urls.length <= count) return urls;
  return [...new Set(Array.from({ length: count }, (_, i) => urls[Math.floor((i * (urls.length - 1)) / (count - 1))]))];
}

/** The rendition in the data, re-pointed at [WIDTH]: IIIF box or a size query. */
function thumbUrl(url) {
  if (FIXED_SIZE_HOSTS.some((h) => url.includes(h))) return { thumb: url, resize: true };
  // SMK's main IIP host is silent here; the thumb gateway serves the same id.
  const hosted = url.includes('iip.smk.dk') ? url.replace('iip.smk.dk', 'iip-thumb.smk.dk') : url;
  // 伦敦国家美术馆 ships a 1200px box; every other IIIF host an 800px one.
  const box = hosted.match(/\/full\/!(800|1200),(800|1200)\//);
  if (box) return { thumb: hosted.replace(box[0], `/full/!${WIDTH},${WIDTH}/`), resize: false };
  // 故宫's Tencent COS bucket resizes through the query string.
  if (hosted.includes('imageMogr2/thumbnail/800x')) return { thumb: hosted.replace('imageMogr2/thumbnail/800x', `imageMogr2/thumbnail/${WIDTH}x`), resize: false };
  // 普希金 takes a width/height pair; 伦敦国家美术馆's media server a max box.
  if (hosted.includes('?w=800&h=800')) return { thumb: hosted.replace('?w=800&h=800', `?w=${WIDTH}&h=${WIDTH}`), resize: false };
  if (hosted.includes('rmode=max&width=1200&height=1200')) return { thumb: hosted.replace('rmode=max&width=1200&height=1200', `rmode=max&width=${WIDTH}&height=${WIDTH}`), resize: false };
  // Mia's `_full` is 16 MB; the `_400` sibling is the same picture at a usable
  // size — the same swap CommonsImage.cacheUrl() makes at runtime.
  if (hosted.includes('_full.jpg')) return { thumb: hosted.replace('_full.jpg', '_400.jpg'), resize: false };
  return null;
}

function extensionOf(buf) {
  if (buf.length > 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return '.jpg';
  if (buf.length > 4 && buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) return '.png';
  return null;
}

const args = new Set(process.argv.slice(2));
const dryRun = args.has('--dry-run');
const prune = args.has('--prune');

const collections = JSON.parse(fs.readFileSync(COLLECTIONS, 'utf8'));
const wanted = [];
const skipped = [];
for (const show of collections) {
  for (const url of coverUrls(show.works.map((w) => w.image))) {
    const hit = SKIP.find((s) => s.test(url));
    if (hit) { skipped.push([url, hit.why]); continue; }
    const thumb = thumbUrl(url);
    if (!thumb) { skipped.push([url, 'no IIIF thumbnail for this host']); continue; }
    wanted.push({ url, thumb: thumb.thumb, resize: thumb.resize, month: show.month });
  }
}

console.log(`${collections.length} shows, ${wanted.length} covers to bundle at ${WIDTH}px, ${skipped.length} skipped`);
for (const [url, why] of skipped) console.log(`  skip ${new URL(url).hostname.slice(0, 28).padEnd(30)} ${why}`);

fs.mkdirSync(OUT_DIR, { recursive: true });
const entries = [];
let total = 0;
const failures = [];

for (const { url, thumb, resize, month } of wanted) {
  const cap = resize ? MAX_SOURCE_BYTES : MAX_BYTES;
  const name = crypto.createHash('sha1').update(url).digest('hex').slice(0, 16);
  let buf = null;
  let lastError = '';
  // Re-runs reuse an already-valid file: the index can then be rebuilt without
  // the network, and a flaky museum cannot fail a build that needs no change.
  const onDisk = path.join(OUT_DIR, `${name}.jpg`);
  if (fs.existsSync(onDisk)) {
    const cached = fs.readFileSync(onDisk);
    if (extensionOf(cached) && cached.length <= cap) buf = cached;
  }
  // SMK's IIP server regularly needs more than 30s for a cold thumbnail, so
  // give each cover two chances before calling it a failure.
  for (let tryNo = 0; tryNo < 2 && !buf; tryNo++) {
    try {
      const r = await fetch(thumb, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(45000) });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      buf = Buffer.from(await r.arrayBuffer());
    } catch (e) {
      lastError = e.message;
    }
  }
  if (!buf) {
    failures.push([month, url, lastError]);
    console.log(`  FAIL ${url.slice(0, 90)} — ${lastError}`);
    continue;
  }
  const ext = extensionOf(buf);
  if (!ext) { failures.push([month, url, 'not an image']); console.log(`  FAIL ${url.slice(0, 90)} — not an image`); continue; }
  if (buf.length > cap) { failures.push([month, url, 'over cap']); console.log(`  FAIL ${url.slice(0, 90)} — ${(buf.length / 1024) | 0} KB over cap`); continue; }
  const file = `covers/${name}${ext}`;
  total += buf.length;
  entries.push({ url, thumb, asset: file, bytes: buf.length });
  if (!dryRun) fs.writeFileSync(path.join(OUT_DIR, `${name}${ext}`), buf);
  process.stdout.write(`  ${String((buf.length / 1024).toFixed(0)).padStart(3)}K ${file}\n`);
}

console.log(`\n${entries.length} covers, ${(total / 1024).toFixed(0)} KB total, ${failures.length} failed`);
// A museum's CDN being down must not leave a whole build unwritten: the index
// ships with every cover that answered, as long as no show is left bare.
const covered = new Set(entries.map((e) => wanted.find((w) => w.url === e.url)?.month));
const bare = collections.map((s) => s.month).filter((m) => !covered.has(m));
if (bare.length) {
  console.error(`refusing to write an index that leaves month(s) ${bare.join(', ')} without any cover`);
  process.exit(1);
}
if (failures.length) console.error(`warning: ${failures.length} cover(s) could not be fetched this run`);

if (dryRun) {
  console.log('dry run — assets untouched');
  process.exit(0);
}

entries.sort((a, b) => a.url.localeCompare(b.url));
fs.writeFileSync(
  INDEX,
  JSON.stringify({ version: 1, width: WIDTH, covers: entries }, null, 2) + '\n',
  'utf8'
);

if (prune) {
  const live = new Set(entries.map((e) => path.basename(e.asset)));
  for (const file of fs.readdirSync(OUT_DIR)) {
    if (file === 'index.json' || !/^[0-9a-f]{16}\.(jpg|png)$/.test(file)) continue;
    if (!live.has(file)) {
      fs.rmSync(path.join(OUT_DIR, file));
      console.log('pruned', file);
    }
  }
}

console.log(`wrote ${path.relative(ROOT, INDEX)} — ${(fs.statSync(INDEX).size / 1024).toFixed(1)} KB index`);
