// Publishes one calendar year's daily pool, plus a root manifest that keeps the
// old three-part shape for older clients. Run for the bundled year to re-deliver
// 2026, or for a future year once its curated pool exists:
//   node scripts/publish_edition.mjs --year=2026 --self-check
//   node scripts/publish_edition.mjs --year=2027
// A future year reads curated/pool-<year>.json: 365 {"painting":…,"poem":…} pairs.
import { createHash } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const assets = path.join(root, 'app/src/main/assets');
const outDir = path.join(root, 'dist/content');
const base = (process.env.CONTENT_BASE_URL || 'https://raw.githubusercontent.com/iloat20/daily-masterpiece/content').replace(/\/$/, '');
const args = process.argv.slice(2);
const unknown = args.filter((a) => !a.startsWith('--year=') && a !== '--self-check');
if (unknown.length) throw new Error(`unknown option: ${unknown[0]}`);
const selfCheck = args.includes('--self-check');
const rawYear = args.find((a) => a.startsWith('--year='))?.split('=')[1]?.trim() ?? '';
const year = rawYear ? Number(rawYear) : new Date().getFullYear();
if (!Number.isInteger(year) || year < 2026) throw new Error('--year must be 2026 or later');
const SLOTS = 365;
const idOf = (slot) => year * 1000 + slot;
const yearOf = (id) => Math.floor(id / 1000);

function bundledPairs() {
  const paintings = JSON.parse(fs.readFileSync(path.join(assets, 'seed_paintings.json'), 'utf8'));
  const poems = JSON.parse(fs.readFileSync(path.join(assets, 'seed_poems.json'), 'utf8'));
  return paintings.map((painting, i) => ({ painting, poem: poems[i] }));
}

function curatedPairs() {
  const file = path.join(root, `curated/pool-${year}.json`);
  if (!fs.existsSync(file)) {
    throw new Error(
      `curated/pool-${year}.json missing: need ${SLOTS} {"painting":…,"poem":…} pairs, found 0`
    );
  }
  const rows = JSON.parse(fs.readFileSync(file, 'utf8'));
  if (!Array.isArray(rows) || rows.length !== SLOTS) {
    throw new Error(`curated/pool-${year}.json must hold exactly ${SLOTS} pairs, found ${Array.isArray(rows) ? rows.length : 0}`);
  }
  return rows;
}

const pairs = year === 2026 ? bundledPairs() : curatedPairs();
if (pairs.length !== SLOTS) throw new Error(`edition ${year} must have ${SLOTS} days, got ${pairs.length}`);

// The id is the year and the slot; a pair's poem is bound to the same id, so the
// app can look a poem up by painting id without a second index.
const dated = pairs.map(({ painting, poem }, slot) => ({
  painting: { ...painting, id: idOf(slot) },
  poem: { ...poem, id: idOf(slot), pairIndex: idOf(slot) },
  slot,
}));

for (const { painting, poem, slot } of dated) {
  if (yearOf(painting.id) !== year || yearOf(poem.id) !== year || poem.pairIndex !== painting.id) {
    throw new Error(`slot ${slot}: ids must carry year ${year}`);
  }
  if (!painting.title?.trim() || !painting.commonsUrl?.startsWith('https://')) {
    throw new Error(`slot ${slot}: painting needs a title and an https image`);
  }
}

const sha256 = (text) => createHash('sha256').update(text, 'utf8').digest('hex');
const stableVersion = (sha) => 1_000_000_000_000 + parseInt(sha.slice(0, 10), 16);
function write(relative, text) {
  const file = path.join(outDir, relative);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, text, 'utf8');
  return { url: `${base}/${relative}`, path: relative, sha256: sha256(text), bytes: Buffer.byteLength(text) };
}

const paintingsText = JSON.stringify(dated.map((d) => d.painting));
const poemsText = JSON.stringify(dated.map((d) => d.poem));
const paintingPart = write(`editions/${year}/paintings.json`, paintingsText);
const poemPart = write(`editions/${year}/poems.json`, poemsText);
const editionVersion = stableVersion(paintingPart.sha256 + poemPart.sha256);

// Rooms are global, not yearly: the app serves the room of the calendar month.
const exhibitions = JSON.parse(fs.readFileSync(path.join(assets, 'collections.json'), 'utf8'));
const rooms = exhibitions.map((room, index) => ({ ...room, month: index + 1 }));
const exhibitionPart = write('exhibitions.json', JSON.stringify(rooms));

// Older clients read the root trio and still keep 0..364 in their database; keep
// that shape so their favourites survive. New clients read editions/ and never
// touch this copy.
const legacyRows = (text, isPoem) => JSON.stringify(
  JSON.parse(text).map((row, slot) => (isPoem ? { ...row, id: slot, pairIndex: slot } : { ...row, id: slot }))
);
const floor = 2026;
const floorDir = path.join(outDir, 'editions', String(floor));
const floorPaintings = floor === year
  ? paintingsText
  : fs.existsSync(path.join(floorDir, 'paintings.json'))
    ? fs.readFileSync(path.join(floorDir, 'paintings.json'), 'utf8')
    : fs.readFileSync(path.join(assets, 'seed_paintings.json'), 'utf8');
const floorPoems = floor === year
  ? poemsText
  : fs.existsSync(path.join(floorDir, 'poems.json'))
    ? fs.readFileSync(path.join(floorDir, 'poems.json'), 'utf8')
    : fs.readFileSync(path.join(assets, 'seed_poems.json'), 'utf8');
const legacyPaintings = write('paintings.json', legacyRows(floorPaintings, false));
const legacyPoems = write('poems.json', legacyRows(floorPoems, true));

const editions = fs.readdirSync(path.join(outDir, 'editions'), { withFileTypes: true })
  .filter((d) => d.isDirectory() && /^\d{4}$/.test(d.name))
  .map((d) => Number(d.name))
  .sort()
  .map((y) => {
    const p = JSON.parse(fs.readFileSync(path.join(outDir, 'editions', String(y), 'paintings.json'), 'utf8'));
    const o = JSON.parse(fs.readFileSync(path.join(outDir, 'editions', String(y), 'poems.json'), 'utf8'));
    const pText = fs.readFileSync(path.join(outDir, 'editions', String(y), 'paintings.json'), 'utf8');
    const oText = fs.readFileSync(path.join(outDir, 'editions', String(y), 'poems.json'), 'utf8');
    if (p.length !== SLOTS || o.length !== SLOTS) throw new Error(`edition ${y} on disk is not ${SLOTS} days`);
    return {
      year: y,
      version: stableVersion(sha256(pText) + sha256(oText)),
      paintings: {
        url: `${base}/editions/${y}/paintings.json`, path: `editions/${y}/paintings.json`,
        sha256: sha256(pText), bytes: Buffer.byteLength(pText),
      },
      poems: {
        url: `${base}/editions/${y}/poems.json`, path: `editions/${y}/poems.json`,
        sha256: sha256(oText), bytes: Buffer.byteLength(oText),
      },
    };
  });

if (selfCheck) {
  const byYear = new Map();
  for (const e of editions) {
    const rows = JSON.parse(fs.readFileSync(path.join(outDir, 'editions', String(e.year), 'paintings.json'), 'utf8'));
    byYear.set(e.year, new Set(rows.map((r) => `${r.artist}|${r.title}`)));
  }
  // 相邻两年（year-1、year-2）都不能是同一批画：这是「每年不一样」的可验证口径。
  for (const e of editions) {
    const now = byYear.get(e.year);
    for (const back of [1, 2]) {
      const prev = byYear.get(e.year - back);
      if (!prev) continue;
      const overlap = [...now].filter((k) => prev.has(k));
      if (overlap.length) throw new Error(`${e.year} repeats ${overlap.length} work(s) from ${e.year - back}: ${overlap.slice(0, 3).join('; ')}`);
    }
  }
  console.log(`self-check: ${editions.length} edition(s), ${SLOTS} days each, no repeats within two years`);
}

const version = Date.now();
const manifest = {
  version,
  generated: `${year}-${String(new Date().getMonth() + 1).padStart(2, '0')}-${String(new Date().getDate()).padStart(2, '0')}`,
  paintings: legacyPaintings,
  poems: legacyPoems,
  exhibitions: exhibitionPart,
  editions,
};
fs.writeFileSync(path.join(outDir, 'manifest.json'), JSON.stringify(manifest, null, 2), 'utf8');
console.log(`edition ${year}: ${SLOTS} days, version ${editionVersion}; manifest lists ${editions.length} edition(s)`);
console.log(`wrote ${outDir} (${(Buffer.byteLength(fs.readFileSync(path.join(outDir, 'manifest.json'))) / 1024).toFixed(1)} KB manifest)`);
