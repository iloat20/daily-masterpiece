// Point the Met works at the image endpoint that actually answers.
//
// The Met's `primaryImage` field (and every mirror built on it, including
// graslowsnail/metmuseum-api-dump-enhanced) resolves to
// `images.metmuseum.org`, which sits behind Imperva: DNS answers 45.60.83.20,
// then the TLS handshake is dropped and plain HTTP returns an empty reply. No
// URL rewrite on that host can work.
//
// The same host that serves the JSON also serves the pixels:
//
//   https://collectionapi.metmuseum.org/api/collection/v1/iiif/{objectID}/main-image
//
// 200, image/jpeg, ~1200px on the long edge (its first request often answers
// 500; a retry succeeds, which is why the app's 5xx retry matters here).
// Verified for all six public-domain works below; 1200px is smaller than the
// old Commons originals, so the download button now yields ~1200px files.
//
// One slot cannot come back: Claude Monet's Water Lilies at the Met (437137
// and 437127 alike) is flagged `isPublicDomain: false` with an empty
// `primaryImage`, and the image endpoint answers 500 for it every time. That
// slot keeps the NGA painting of the same garden series.
//
// Offline apart from the verification GETs, idempotent, and it keeps the
// original ids so the poem pairing is untouched.
//
//   node scripts/fix_met_images.mjs --dry-run   # print the plan only
//   node scripts/fix_met_images.mjs            # verify every image, then write

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SEED = path.join(ROOT, 'app/src/main/assets/seed_paintings.json');
const UA = 'Mozilla/5.0 (daily-masterpiece/2.2)';

const metImage = (objectID) => `https://collectionapi.metmuseum.org/api/collection/v1/iiif/${objectID}/main-image`;
const NGA_800 = (uuid) => `https://api.nga.gov/iiif/${uuid}/full/!800,800/0/default.jpg`;

/** Every column of `Painting` is non-optional in kotlinx-serialization. */
const REQUIRED = [
  'id', 'title', 'titleEn', 'artist', 'artistEn', 'year', 'medium', 'size',
  'museum', 'department', 'accession', 'category', 'description',
  'commonsUrl', 'imageWidth', 'imageHeight', 'imageBytes',
];

const RECORDS = {
  213: {
    metObjectID: 436535,
    title: '麦田与柏树',
    titleEn: 'Wheat Field with Cypresses',
    artist: '文森特·梵高',
    artistEn: 'Vincent van Gogh',
    year: '1889',
    medium: '布面油画',
    size: '73 × 93.4 cm',
    museum: '大都会艺术博物馆',
    department: '欧洲绘画部',
    accession: '1993.132',
    category: '油画',
    imageWidth: 1200,
    imageHeight: 955,
    description:
      '《麦田与柏树》是文森特·梵高的布面油画，1889 年，画幅 73 × 93.4 cm，现藏大都会艺术博物馆（欧洲绘画部）。\n\n' +
      '风景经营的是纵深与空气：近景实、远景淡，天空占多大比例决定了画面的呼吸。' +
      '油画颜料干得慢，可以反复罩染，明暗过渡因此格外细腻；退后看整体，再靠近看笔触。',
  },
  214: {
    metObjectID: 45434,
    title: '神奈川冲浪里',
    titleEn: 'Under the Wave off Kanagawa',
    artist: '葛饰北斋',
    artistEn: 'Katsushika Hokusai',
    year: '约1831',
    medium: '木刻版画 · 锦绘',
    size: '25.7 × 37.9 cm',
    museum: '大都会艺术博物馆',
    department: '亚洲艺术部',
    accession: 'JP1847',
    category: '日本画',
    imageWidth: 1200,
    imageHeight: 807,
    description:
      '《神奈川冲浪里》是葛饰北斋的木刻版画，约 1831 年，画幅 25.7 × 37.9 cm，现藏大都会艺术博物馆（亚洲艺术部）。\n\n' +
      '看风景可以顺着一条线走——道路、河流或光线，通常会把你引向画家想让你停下的地方。' +
      '版画的颗粒感来自版材与压力，纸上的凹凸就是它被印出来的证据。',
  },
  215: {
    // No Met image exists for Water Lilies (isPublicDomain false, no primary
    // image), so this slot stays with the NGA painting of the same series.
    title: '日本桥',
    titleEn: 'The Japanese Footbridge',
    artist: '克劳德·莫奈',
    artistEn: 'Claude Monet',
    year: '1899',
    medium: '布面油画',
    size: '',
    museum: '华盛顿国家美术馆',
    department: '绘画与雕塑部',
    accession: '',
    category: '油画',
    commonsUrl: NGA_800('0b9cefb5-1ee4-401a-8154-8d4039191a28'),
    imageWidth: 2400,
    imageHeight: 1935,
    description:
      '《日本桥》是克劳德·莫奈的布面油画，1899 年，现藏华盛顿国家美术馆（绘画与雕塑部）。\n\n' +
      '同一座桥他画了十几遍，颜色比形状重要：睡莲的紫、水面的绿、桥身的蓝在光里互相渗透。' +
      '看这类画，先看色块的冷暖，再看笔触的方向。',
  },
  216: {
    metObjectID: 39901,
    title: '照夜白图',
    titleEn: 'Night-Shining White',
    artist: '韩幹',
    artistEn: 'Han Gan',
    year: '唐 · 约750',
    medium: '纸本水墨',
    size: '30.8 × 33.5 cm',
    museum: '大都会艺术博物馆',
    department: '亚洲艺术部',
    accession: '1977.78',
    category: '中国画',
    imageWidth: 1200,
    imageHeight: 901,
    description:
      '《照夜白图》是韩幹的纸本水墨，唐，约 750 年，画幅 30.8 × 33.5 cm，现藏大都会艺术博物馆（亚洲艺术部）。\n\n' +
      '中国画以线造型、以留白造境，墨色浓淡替代了明暗；手卷要逐段展开，册页则一开一景。',
  },
  217: {
    metObjectID: 438817,
    title: '舞蹈课',
    titleEn: 'The Dance Class',
    artist: '埃德加·德加',
    artistEn: 'Edgar Degas',
    year: '1874',
    medium: '布面油画',
    size: '85 × 75 cm',
    museum: '大都会艺术博物馆',
    department: '欧洲绘画部',
    accession: '1987.47.1',
    category: '油画',
    imageWidth: 1113,
    imageHeight: 1200,
    description:
      '《舞蹈课》是埃德加·德加的布面油画，1874 年，画幅 85 × 75 cm，现藏大都会艺术博物馆（欧洲绘画部）。\n\n' +
      '风俗画记录的是日常的一瞬，人物的动作、衣着与身边的器物都是时代的注脚。' +
      '油画颜料干得慢，可以反复罩染，明暗过渡因此格外细腻；退后看整体，再靠近看笔触。',
  },
  218: {
    metObjectID: 55736,
    title: '凯风快晴（赤富士）',
    titleEn: 'South Wind, Clear Sky',
    artist: '葛饰北斋',
    artistEn: 'Katsushika Hokusai',
    year: '约1830–32',
    medium: '木刻版画 · 锦绘',
    size: '25.4 × 38 cm',
    museum: '大都会艺术博物馆',
    department: '亚洲艺术部',
    accession: 'JP2960',
    category: '日本画',
    imageWidth: 1200,
    imageHeight: 822,
    description:
      '《凯风快晴（赤富士）》是葛饰北斋的木刻版画，约 1830–32 年，画幅 25.4 × 38 cm，现藏大都会艺术博物馆（亚洲艺术部）。\n\n' +
      '看风景可以顺着一条线走——道路、河流或光线，通常会把你引向画家想让你停下的地方。' +
      '版画以版为中介：线条的粗细来自刀或酸的走向，同一版可以印出多张，因此常有不同版本存世。',
  },
  219: {
    metObjectID: 436532,
    title: '戴草帽的自画像',
    titleEn: 'Self-Portrait with a Straw Hat',
    artist: '文森特·梵高',
    artistEn: 'Vincent van Gogh',
    year: '1887',
    medium: '布面油画',
    size: '40.6 × 31.8 cm',
    museum: '大都会艺术博物馆',
    department: '欧洲绘画部',
    accession: '67.187.70a',
    category: '油画',
    imageWidth: 964,
    imageHeight: 1200,
    description:
      '《戴草帽的自画像》是文森特·梵高的布面油画，1887 年，画幅 40.6 × 31.8 cm，现藏大都会艺术博物馆（欧洲绘画部）。\n\n' +
      '看肖像先看姿态与衣着，它们和面孔一样，都是被安排过的身份线索。' +
      '油画靠层层罩染出深度，靠近能看到笔触的堆叠、刮擦与修改的痕迹。',
  },
};

const dryRun = process.argv.includes('--dry-run');

const paintings = JSON.parse(fs.readFileSync(SEED, 'utf8'));
const byId = new Map(paintings.map((p) => [p.id, p]));

let rewritten = 0;
for (const [rawId, record] of Object.entries(RECORDS)) {
  const id = Number(rawId);
  if (!byId.has(id)) throw new Error(`seed has no work with id ${id}`);
  const { metObjectID, ...rest } = record;
  const next = {
    ...rest,
    id,
    imageBytes: 0,
    commonsUrl: metObjectID ? metImage(metObjectID) : rest.commonsUrl,
  };
  for (const key of REQUIRED) {
    if (!(key in next)) throw new Error(`record ${id} is missing "${key}"`);
  }
  byId.set(id, next);
  rewritten++;
  console.log(`  ${String(id).padStart(3)} ${next.title.padEnd(12)} ${next.museum.padEnd(10)} ${next.commonsUrl.slice(0, 92)}`);
}

console.log(`\n${rewritten} slots set`);
if (dryRun) {
  console.log('dry run — seed_paintings.json untouched');
  process.exit(0);
}

// The Met endpoint 500s on its first call often enough that a single attempt
// would be a coin flip, so retry before trusting it.
async function imageOK(url) {
  for (let attempt = 0; attempt < 4; attempt++) {
    try {
      const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000) });
      if (r.ok) {
        const buf = Buffer.from(await r.arrayBuffer());
        if (buf[0] === 0xff && buf[1] === 0xd8) return true;
      }
    } catch {}
    await new Promise((res) => setTimeout(res, 700));
  }
  return false;
}

let failed = 0;
for (const id of Object.keys(RECORDS)) {
  const url = byId.get(Number(id)).commonsUrl;
  const ok = await imageOK(url);
  if (!ok) failed++;
  console.log(ok ? '  200 ' : '  FAIL', url.slice(0, 100));
}
if (failed) {
  console.error(`\n${failed} image url(s) unreachable — refusing to write`);
  process.exit(1);
}

const ordered = paintings.map((p) => byId.get(p.id));
const met = ordered.filter((p) => p.museum === '大都会艺术博物馆').length;
const commons = ordered.filter((p) => p.commonsUrl.includes('upload.wikimedia.org')).length;
const dupes = ordered.length - new Set(ordered.map((p) => p.commonsUrl)).size;
if (met !== 6) throw new Error(`expected 6 Met works, found ${met}`);
if (commons) throw new Error(`${commons} work(s) still point at upload.wikimedia.org`);
if (dupes) throw new Error(`${dupes} duplicate image url(s)`);

fs.writeFileSync(SEED, JSON.stringify(ordered, null, 2) + '\n', 'utf8');
const museums = {};
for (const p of ordered) museums[p.museum] = (museums[p.museum] || 0) + 1;
console.log('wrote', path.relative(ROOT, SEED));
console.log('museums:', JSON.stringify(museums));
