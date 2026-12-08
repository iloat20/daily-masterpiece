// One normalised view of everything the app already ships, so the year can be
// curated from the whole holding rather than from one hall.
//
//   node scripts/catalog.mjs find "<artist regex>" ["<title regex>"] [--src nga,ngl] [--n 40]
//   node scripts/catalog.mjs dump <src> <key>            full record + NGA object data
//
// Every record carries the same shape:
//   { src, key, id, museum, title, artist, year, medium, size, image, w, h, category }
// `id` is the prefix the app resolves a work by (Museums.forId), `key` the
// catalogue row it came from.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const ASSETS = path.join(ROOT, 'app/src/main/assets');

export const MUSEUM = {
  nga: '华盛顿国家美术馆',
  ngl: '伦敦国家美术馆',
  staedel: '施泰德美术馆',
  louvre: '卢浮宫博物馆',
  nationalmuseum: '瑞典国立博物馆',
  pushkin: '普希金造型艺术博物馆',
  yale: '耶鲁大学美术馆 / 英国艺术中心',
  whitney: '惠特尼美国艺术博物馆',
  pinakothek: '巴伐利亚州立绘画收藏馆',
  cleveland: '克利夫兰艺术博物馆',
  met: '大都会艺术博物馆',
  va: '维多利亚与阿尔伯特博物馆',
  rijks: '荷兰国立博物馆',
  getty: '盖蒂博物馆',
  smk: '丹麦国立美术馆',
  dpm: '故宫博物院',
  mia: '明尼阿波利斯艺术学院',
  tretyakov: '特列季亚科夫画廊',
  si: '史密森尼艺术博物馆',
};

const read = (name) => JSON.parse(fs.readFileSync(path.join(ASSETS, name), 'utf8'));
const readLegacy = (name) => JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts', name), 'utf8'));

const clean = (s) => String(s || '').replace(/\s+/g, ' ').trim();

export function loadCatalog() {
  const out = [];
  const push = (r) => { if (r.image && r.title && r.artist) out.push(r); };

  for (const x of read('nga_paintings.json')) {
    push({
      src: 'nga', key: String(x.id), id: `ngaidx-${x.id}`, museum: MUSEUM.nga,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.date), medium: '', size: '',
      image: `https://api.nga.gov/iiif/${x.uuid}/full/!800,800/0/default.jpg`, w: 0, h: 0, category: '油画',
    });
  }
  for (const x of read('nationalgallery_paintings.json')) {
    push({
      src: 'ngl', key: String(x.id), id: `ngl-${x.id}`, museum: MUSEUM.ngl,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: clean(x.size),
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  for (const x of read('staedel_paintings.json')) {
    push({
      src: 'staedel', key: String(x.id), id: `staedel-${x.id}`, museum: MUSEUM.staedel,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: clean(x.size),
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  for (const x of read('louvre_paintings.json')) {
    push({
      src: 'louvre', key: String(x.id), id: `louvre-${x.id}`, museum: MUSEUM.louvre,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: clean(x.size),
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  for (const x of read('nationalmuseum_paintings.json')) {
    push({
      src: 'nationalmuseum', key: String(x.id), id: `nationalmuseum-${x.id}`, museum: MUSEUM.nationalmuseum,
      title: clean(x.title), artist: clean(x.artist), year: '', medium: '', size: '',
      image: `https://nationalmuseumse.iiifhosting.com/iiif/${x.uuid}/full/!800,800/0/default.jpg`, w: 0, h: 0, category: '油画',
    });
  }
  for (const x of read('pushkin_paintings.json')) {
    push({
      src: 'pushkin', key: String(x.id), id: `pushkin-${x.id}`, museum: MUSEUM.pushkin,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: clean(x.size),
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  for (const x of read('yale_24.json')) {
    push({
      src: 'yale', key: String(x.id), id: `yale-${x.id}`, museum: MUSEUM.yale,
      title: clean(x.title), artist: clean(x.artist), year: '', medium: '', size: '',
      image: x.image, w: 0, h: 0, category: x.category || '油画',
    });
  }
  for (const x of read('whitney_paintings.json')) {
    push({
      src: 'whitney', key: String(x.id), id: `whitney-${x.id}`, museum: MUSEUM.whitney,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: '',
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  for (const x of read('pinakothek_paintings.json')) {
    push({
      src: 'pinakothek', key: String(x.id), id: `pinakothek-${x.id}`, museum: MUSEUM.pinakothek,
      title: clean(x.title), artist: clean(x.artist), year: clean(x.year), medium: clean(x.medium), size: '',
      image: x.imageUrl, w: x.imageWidth || 0, h: x.imageHeight || 0, category: '油画', accession: clean(x.accession),
    });
  }
  // The previous daily set, kept as scripts/legacy_seed.json once the year
  // is rebuilt: every row is already a verified, labelled work.
  for (const x of readLegacy('legacy_seed.json')) {
    push({
      src: 'seed', key: String(x.id), id: `daily-${x.id}`, museum: x.museum,
      title: clean(x.titleEn || x.title), artist: clean(x.artistEn || x.artist), year: clean(x.year),
      medium: clean(x.medium), size: clean(x.size), image: x.commonsUrl, w: x.imageWidth || 0, h: x.imageHeight || 0,
      category: x.category, accession: clean(x.accession), department: clean(x.department),
      artistZh: clean(x.artist), titleZh: clean(x.title),
    });
  }
  // Curated highlights per hall (the "24 件有名" rail). Ids are self-describing.
  for (const x of read('famous_24.json')) {
    const prefix = x.id.replace(/^famous-/, '').split('-')[0];
    const hall = MUSEUM[prefix] || MUSEUM[x.id.split('-')[0]];
    if (!hall) continue;
    push({
      src: 'famous', key: x.id, id: x.id, museum: hall,
      title: clean(x.title), artist: clean(x.artist), year: '', medium: '', size: '',
      image: x.image, w: 0, h: 0, category: x.category || '油画', artistZh: clean(x.artist),
    });
  }
  return out;
}

/** NGA's index has no medium or size; scripts/nga_objects.json, cut from the
 * museum's open-data dump (objects.csv), does. */
const NGA_OBJECTS = path.join(ROOT, 'scripts/nga_objects.json');
export function ngaObjects() {
  try { return JSON.parse(fs.readFileSync(NGA_OBJECTS, 'utf8')); } catch { return {}; }
}
export async function ngaObject(id) {
  return ngaObjects()[String(id)] || null;
}

const fold = (s) => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

if (process.argv[1] && process.argv[1].endsWith('catalog.mjs')) {
  const [cmd, a, b] = process.argv.slice(2);
  const catalog = loadCatalog();
  if (cmd === 'dump') {
    const rec = catalog.find((r) => r.src === a && r.key === String(b));
    console.log(JSON.stringify(rec, null, 1));
    if (rec?.src === 'nga') console.log(JSON.stringify(await ngaObject(rec.key), null, 1));
  } else if (cmd === 'find') {
    const args = process.argv.slice(2);
    const flag = (name) => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : null; };
    const limit = Number(flag('--n') || 40);
    const srcs = (flag('--src') || '').split(',').filter(Boolean);
    const reA = a && a !== '.' ? new RegExp(a, 'i') : null;
    const reT = b && !b.startsWith('--') ? new RegExp(b, 'i') : null;
    let n = 0;
    for (const r of catalog) {
      if (srcs.length && !srcs.includes(r.src)) continue;
      if (reA && !reA.test(r.artist)) continue;
      if (reT && !reT.test(r.title)) continue;
      console.log(`${r.src}:${r.key}`.padEnd(26), '|', r.artist.slice(0, 34).padEnd(34), '|', r.title.slice(0, 60).padEnd(60), '|', r.year.slice(0, 16).padEnd(16), '|', (r.medium || '').slice(0, 22), '|', r.size || '', '|', r.w ? `${r.w}x${r.h}` : '');
      if (++n >= limit) break;
    }
    console.log(`-- ${n} shown`);
  } else if (cmd === 'sheet') {
    // Same query as `find`, but emits the contact-sheet manifest for
    // scripts/contact_sheet.py: node scripts/catalog.mjs sheet <regex> ... > x.json
    const args = process.argv.slice(2);
    const flag = (name) => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : null; };
    const limit = Number(flag('--n') || 36);
    const srcs = (flag('--src') || '').split(',').filter(Boolean);
    const reA = a ? new RegExp(a, 'i') : null;
    const reT = b && !b.startsWith('--') ? new RegExp(b, 'i') : null;
    const out = [];
    for (const r of catalog) {
      if (srcs.length && !srcs.includes(r.src)) continue;
      if (reA && !reA.test(r.artist)) continue;
      if (reT && !reT.test(r.title)) continue;
      out.push({ label: `${r.src}:${r.key} ${r.artist.split(' ').slice(-1)[0]} · ${r.title}`.slice(0, 44), url: r.image });
      if (out.length >= limit) break;
    }
    console.log(JSON.stringify(out));
  }
}
