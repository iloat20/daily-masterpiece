// Look up Cleveland / V&A open-access records by artist, optionally filtered by
// a title regex, and print the fields the year builder needs. Results are cached
// in scripts/_api_cache.json so repeated lookups do not hammer the museum.
//
//   node scripts/api_find.mjs cle "<artist>" ["<title regex>"] [--n 40]
//   node scripts/api_find.mjs va  "<artist>" ["<title regex>"] [--n 40]
//   node scripts/api_find.mjs sheet cle "<artist>" ["<title regex>"] [--n 36]   -> contact-sheet manifest on stdout
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const CACHE = path.join(ROOT, 'scripts/_api_cache.json');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/4.0)';
const cache = fs.existsSync(CACHE) ? JSON.parse(fs.readFileSync(CACHE, 'utf8')) : {};

async function get(url) {
  const key = url;
  if (cache[key]) return cache[key];
  const r = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json' }, signal: AbortSignal.timeout(40000) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  const j = await r.json();
  cache[key] = j;
  fs.writeFileSync(CACHE, JSON.stringify(cache));
  return j;
}

const fold = (s) => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const strip = (s) => String(s || '').replace(/<[^>]*>/g, '').replace(/\s+/g, ' ').trim();

export async function cleFind(artist, titleRe) {
  const d = await get(`https://openaccess-api.clevelandart.org/api/artworks/?q=${encodeURIComponent(artist)}&cc0=1&has_image=1&limit=100`);
  const rows = (d.data || []).filter((r) => {
    const cr = (r.creators && r.creators[0] && r.creators[0].description) || '';
    const hit = fold(cr).includes(fold(artist)) || fold(artist).includes(fold(cr));
    return hit && r.images && r.images.web && r.images.web.url && (!titleRe || titleRe.test(r.title || ''));
  });
  return rows.map((r) => ({
    src: 'cle', key: String(r.id), museum: '克利夫兰艺术博物馆', title: strip(r.title), artist: r.creators?.[0]?.description || '',
    artistZh: r.creators?.[0]?.description || '', year: r.creation_date || '', medium: r.technique || '', size: r.dimensions?.width ? `${r.dimensions.height} × ${r.dimensions.width} ${r.dimensions.unit || 'cm'}` : '',
    image: r.images.web.url, accession: r.accession_number || '', department: r.department || '', category: r.department, id: `cleveland-${r.accession_number || r.id}`,
  }));
}

export async function vaFind(artist, titleRe) {
  const d = await get(`https://api.vam.ac.uk/v2/objects/search?q=${encodeURIComponent(artist)}&page_size=40&images_exist=1`);
  const rows = (d.records || []).filter((r) => {
    const maker = (r._primaryMaker && r._primaryMaker.name) || '';
    const hit = fold(maker).includes(fold(artist)) || fold(artist).includes(fold(maker));
    return hit && r._primaryImageId && (!titleRe || titleRe.test(r._primaryTitle || ''));
  });
  return rows.map((r) => ({
    src: 'va', key: r.systemNumber, museum: '维多利亚与阿尔伯特博物馆', title: r._primaryTitle || '', artist: r._primaryMaker?.name || '', artistZh: r._primaryMaker?.name || '',
    year: r._primaryDate || '', medium: '', size: '', image: `https://framemark.vam.ac.uk/collections/${r._primaryImageId}/full/!800,800/0/default.jpg`, accession: r.systemNumber, id: `va-${r.systemNumber}`,
  }));
}

if (process.argv[1] && process.argv[1].endsWith('api_find.mjs')) {
  const [mode, api, artist, title] = process.argv.slice(2);
  const n = Number(process.argv[process.argv.indexOf('--n') + 1] || 40);
  const re = title && !title.startsWith('--') ? new RegExp(title, 'i') : null;
  const rows = api === 'cle' ? await cleFind(artist, re) : await vaFind(artist, re);
  if (mode === 'sheet') {
    console.log(JSON.stringify(rows.slice(0, n).map((r) => ({ label: `${r.src}:${r.key} ${r.title}`.slice(0, 44), url: r.image }))));
  } else {
    for (const r of rows.slice(0, n)) console.log(`${r.src}:${r.key}`.padEnd(24), '|', r.artist.slice(0, 30).padEnd(30), '|', r.title.slice(0, 58).padEnd(58), '|', r.year.slice(0, 18).padEnd(18), '|', r.medium.slice(0, 26).padEnd(26), '|', r.size, '|', r.department);
    console.log(`-- ${rows.length} rows`);
  }
}
