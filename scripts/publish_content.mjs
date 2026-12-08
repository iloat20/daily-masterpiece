// Publishes the yearly content the app checks for: daily paintings, their poems
// and the twelve rooms. Run with no arguments to refresh the current year; pass
// --year 2027 to build the next one. Output goes to dist/content/ and is what
// the GitHub workflow commits to the `content` branch.
import { createHash } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const assets = path.join(root, 'app/src/main/assets');
const outDir = path.join(root, 'dist/content');
const base = (process.env.CONTENT_BASE_URL || 'https://raw.githubusercontent.com/iloat20/daily-masterpiece/content').replace(/\/$/, '');
const argYear = process.argv.find((a) => a.startsWith('--year='));
const rawYear = argYear ? argYear.split('=')[1].trim() : '';
const now = new Date();
const year = rawYear ? Number(rawYear) : now.getFullYear();
if (!Number.isInteger(year) || year < 2026) throw new Error('--year must be 2026 or later');

const paintings = JSON.parse(fs.readFileSync(path.join(assets, 'seed_paintings.json'), 'utf8'));
const poems = JSON.parse(fs.readFileSync(path.join(assets, 'seed_poems.json'), 'utf8'));
const exhibitions = JSON.parse(fs.readFileSync(path.join(assets, 'collections.json'), 'utf8'));
if (paintings.length !== poems.length) throw new Error('seed paintings and poems must match');

// The calendar is curated, not shuffled: each date keeps the work and the poem
// written for it (the appreciation text names the picture). A new year of
// pictures needs a new curation pass, not a rotation — so a re-publish refreshes
// the delivery, not the hang.
const shift = 0;
const poemById = new Map(poems.map((p) => [p.id ?? p.pairIndex, p]));

const dated = paintings.map((_, i) => {
  const work = paintings[(i + shift) % paintings.length];
  const poem = poemById.get(work.id);
  if (!poem) throw new Error(`no poem for painting ${work.id}`);
  return {
    painting: { ...work, id: i },
    poem: { ...poem, id: i, pairIndex: i },
  };
});

const dailyPaintings = dated.map((d) => d.painting);
const dailyPoems = dated.map((d) => d.poem);

// Rooms keep their art-history order and their months: the app already serves
// the room of the calendar month, and a re-published year only replaces the
// data behind it. New rooms come from scripts/build_seasonal_collections.mjs.
const rooms = exhibitions.map((room, index) => ({ ...room, month: index + 1 }));

const sha256 = (text) => createHash('sha256').update(text, 'utf8').digest('hex');
const write = (name, text) => {
  const file = path.join(outDir, name);
  fs.writeFileSync(file, text, 'utf8');
  // `path` is what a mirror actually serves; `url` is the canonical host.
  return { url: `${base}/${name}`, path: name, sha256: sha256(text), bytes: Buffer.byteLength(text) };
};

fs.mkdirSync(outDir, { recursive: true });
const parts = {
  paintings: write('paintings.json', JSON.stringify(dailyPaintings)),
  poems: write('poems.json', JSON.stringify(dailyPoems)),
  exhibitions: write('exhibitions.json', JSON.stringify(rooms)),
};
const version = Date.now();
const manifest = {
  version,
  generated: `${year}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`,
  ...parts,
};
fs.writeFileSync(path.join(outDir, 'manifest.json'), JSON.stringify(manifest, null, 2), 'utf8');
console.log(`content ${year}: ${dailyPaintings.length} days, ${rooms.length} rooms, shift ${shift}`);
console.log(`wrote ${outDir} (${(Buffer.byteLength(fs.readFileSync(path.join(outDir, 'manifest.json'))) / 1024).toFixed(1)} KB manifest)`);
