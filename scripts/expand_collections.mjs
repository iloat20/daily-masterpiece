// Expand every shipped monthly exhibition with more of its own museum's
// paintings. The 12 hangs (id / title / note / month) are treated as frozen:
// in particular the October Cleveland "纸上作品" substitute that replaced the
// Yale Turner show stays exactly as the reader last approved it. Only the
// works list grows.
//
// Why a separate script instead of rerunning build_collections_v3.mjs: that
// builder calls the Lux API and would swap October back to Yale as soon as the
// network allows it. This one is fully offline and never touches a title.
//
// Usage: node scripts/expand_collections.mjs [--dry-run]

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const DRY_RUN = process.argv.includes('--dry-run');
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');

const TARGET = 20; // a cabinet show, not a survey; capped by each museum's seed
const MAX_TOTAL = 24; // hard ceiling, so a rich museum never swamps the grid

/** Exhibition id prefix -> museum name in seed_paintings.json. */
const MUSEUM = {
  cleveland: '克利夫兰艺术博物馆',
  va: '维多利亚与阿尔伯特博物馆',
  rijks: '荷兰国立博物馆',
  nga: '华盛顿国家美术馆',
  getty: '盖蒂博物馆',
  smk: '丹麦国家美术馆',
  dpm: '故宫博物院',
  mia: '明尼阿波利斯艺术学院',
  tretyakov: '特列季亚科夫画廊',
  met: '大都会艺术博物馆',
  yale: '耶鲁英国艺术中心',
};

/** A hang's title promises a medium; new works should keep that promise. */
const MEDIUM_HINT = {
  'cleveland-paper': (p) =>
    p.department === '版画部' || p.department === '素描部' || p.category === '版画',
  'va-patterns': (p) => p.category !== '油画',
  'mia-crossings': (p) => p.category === '版画' || p.category === '日本画',
};

function museumOf(id) {
  const prefix = Object.keys(MUSEUM).find((k) => id.startsWith(`${k}-`));
  return prefix ? MUSEUM[prefix] : null;
}

/** Range years ("约1750–55", "1496–99") take their first four-digit number. */
function yearOf(p) {
  const m = String(p.year || '').match(/\d{4}/);
  return m ? Number(m[0]) : 9999;
}

function toWork(p) {
  const prefix = Object.keys(MUSEUM).find(
    (k) => MUSEUM[k] === p.museum
  ) || 'seed';
  return {
    id: `${prefix}-${p.accession || p.id}`,
    title: p.titleEn || p.title,
    artist: p.artistEn && p.artistEn !== 'Unknown' ? p.artistEn : p.artist,
    image: p.commonsUrl,
    category: p.category,
    year: yearOf(p),
  };
}

const collections = JSON.parse(
  fs.readFileSync(path.join(ASSETS, 'collections.json'), 'utf8')
);
const seed = JSON.parse(
  fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8')
);

// Every image already hanging anywhere is reserved; a painting should never
// appear in two monthly shows.
const used = new Set(collections.flatMap((c) => c.works.map((w) => w.image)));
const usedIds = new Set(collections.flatMap((c) => c.works.map((w) => w.id)));

let before = 0;
let after = 0;
for (const collection of collections) {
  const museum = museumOf(collection.id);
  const hint = MEDIUM_HINT[collection.id];
  const pool = seed
    .filter((p) => p.museum === museum && !used.has(p.commonsUrl))
    .map((p) => ({ p, work: toWork(p) }))
    .filter(({ work }) => !usedIds.has(work.id))
    // Keep the hang's promise: paper shows get prints and drawings first,
    // painting-led shows keep the same category mix they opened with.
    .sort((a, b) => {
      if (hint) {
        const delta = Number(hint(b.p)) - Number(hint(a.p));
        if (delta !== 0) return delta;
      }
      return yearOf(a.p) - yearOf(b.p);
    });

  const want = Math.max(0, Math.min(TARGET, MAX_TOTAL) - collection.works.length);
  const added = pool.slice(0, want).map(({ work }) => work);
  for (const w of added) {
    used.add(w.image);
    usedIds.add(w.id);
  }
  const works = [...collection.works, ...added].sort((a, b) => a.year - b.year);
  collection.works = works;
  before += works.length - added.length;
  after += works.length;
  console.log(
    `  month ${String(collection.month).padStart(2)} ${collection.id.padEnd(26)}` +
      ` ${String(works.length - added.length).padStart(2)} -> ${String(works.length).padStart(2)}` +
      ` (+${added.length})  ${collection.title}`
  );
}

const out = JSON.stringify(collections, null, 2) + '\n';
if (DRY_RUN) {
  console.log(`Dry run: ${before} -> ${after} works; collections.json untouched`);
} else {
  fs.writeFileSync(path.join(ASSETS, 'collections.json'), out, 'utf8');
  console.log(`OK: ${before} -> ${after} works across ${collections.length} exhibitions`);
}
