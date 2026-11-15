// Replace the seven Met works in the daily rotation with reachable equivalents.
//
// Why: collectionapi.metmuseum.org answers fine, but every Met *image* is served
// from images.metmuseum.org, whose TLS handshake is reset from this network, and
// the seven Commons mirrors on upload.wikimedia.org are blocked as well. Those
// seven days could therefore never show a picture — the card and the detail page
// stayed on the placeholder no matter how long the reader waited.
//
// Two mirrors were tested before falling back to a swap (2026-11-15):
//   - Rawpixel: every request, including the image CDN root, returns 403 from a
//     plain HTTP client; Cloudflare only lets an interactive browser through, so
//     OkHttp would be refused too.
//   - Artvee: reachable and complete for four of the seven, but its object pages
//     carry no museum, accession or licence line at all — there is no way to
//     prove the file is the Met object rather than another impression, and the
//     high-resolution download tops out around 2 000px.
//
// So the seven slots are refilled from museums whose image hosts are already
// verified in this project, keeping the artist wherever one is available:
//   Van Gogh  Wheat Field with Cypresses -> The Olive Orchard      (NGA, 1889)
//   Hokusai   Great Wave                -> Great Wave, V&A impression (V&A)
//   Monet     Water Lilies              -> The Japanese Footbridge  (NGA, 1899)
//   Degas     The Dance Class           -> Four Dancers             (NGA, c. 1899)
//   Han Gan   Night-Shining White       -> 赵孟頫 秋郊饮马图卷        (故宫, 元)
//   Hokusai   Fine Wind, Clear Morning  -> 凯风快晴, V&A impression   (V&A)
//   Van Gogh  Self-Portrait, Straw Hat  -> Self-Portrait            (NGA, 1889)
//
// The ukiyo-e prints exist in many impressions; the V&A owns both titles, so the
// subject survives even though the sheet is a different pull. Every record keeps
// its original id, which keeps the poem pairing (index-based) intact.
//
// Offline and idempotent: re-running is a no-op once the slots are replaced.
//
//   node scripts/replace_met_works.mjs --dry-run   # print the plan only
//   node scripts/replace_met_works.mjs --check     # HEAD every new image url
//   node scripts/replace_met_works.mjs             # rewrite seed_paintings.json

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SEED = path.join(ROOT, 'app/src/main/assets/seed_paintings.json');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/3.2; +https://example.com)';

const NGA_800 = (uuid) => `https://api.nga.gov/iiif/${uuid}/full/!800,800/0/default.jpg`;
const VAM_800 = (id) => `https://framemark.vam.ac.uk/collections/${id}/full/!800,800/0/default.jpg`;
const DPM_800 = (url) => `${url}?imageMogr2/thumbnail/800x/format/jpg`;

/** The Met work each slot currently holds, used as the idempotency guard. */
const EXPECTED = {
  213: 'Wheat Field with Cypresses',
  214: 'Under the Wave off Kanagawa',
  215: 'Water Lilies',
  216: 'Night-Shining White',
  217: 'The Dance Class',
  218: 'Fine Wind, Clear Morning',
  219: 'Self-Portrait with a Straw Hat',
};

const REPLACEMENTS = {
  213: {
    title: '橄榄园',
    titleEn: 'The Olive Orchard',
    artist: '文森特·梵高',
    artistEn: 'Vincent van Gogh',
    year: '1889',
    medium: '布面油画',
    size: '',
    museum: '华盛顿国家美术馆',
    department: '绘画与雕塑部',
    accession: '',
    category: '油画',
    commonsUrl: NGA_800('f07617e8-43ad-4954-8223-4b40dce37061'),
    imageWidth: 2400,
    imageHeight: 1893,
    description:
      '《橄榄园》是文森特·梵高的布面油画，1889 年，现藏华盛顿国家美术馆（绘画与雕塑部）。\n\n' +
      '银灰的橄榄叶与翻卷的土色，是他在圣雷米疗养院窗外反复画的对象：树不是静的，笔触像风一样在枝叶间走。' +
      '退后看整体的节奏，靠近看每一笔的转折。',
  },
  214: {
    title: '神奈川冲浪里',
    titleEn: 'In the Hollow of a Wave off the Coast at Kanagawa',
    artist: '葛饰北斋',
    artistEn: 'Katsushika Hokusai',
    year: '约1831',
    medium: '木刻版画',
    // The V&A record carries no dimensions for this sheet, so the label omits them.
    size: '',
    museum: '维多利亚与阿尔伯特博物馆',
    department: '版画与图像部',
    accession: 'E.1311-1922',
    category: '日本画',
    commonsUrl: VAM_800('2024NX8231'),
    imageWidth: 2400,
    imageHeight: 1584,
    description:
      '《神奈川冲浪里》是葛饰北斋的木刻版画，约 1831 年，现藏维多利亚与阿尔伯特博物馆（版画与图像部）。\n\n' +
      '浪是主体，富士反而缩在浪谷里——构图把观者放在浪的下面。浮世绘由绘师、雕师与摺师分工完成，' +
      '颜色靠套版一色一版压印，纸面能摸到版痕。',
  },
  215: {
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
  217: {
    title: '四位舞者',
    titleEn: 'Four Dancers',
    artist: '埃德加·德加',
    artistEn: 'Edgar Degas',
    year: '约1899',
    medium: '色粉画',
    size: '',
    museum: '华盛顿国家美术馆',
    department: '绘画与雕塑部',
    accession: '',
    category: '油画',
    commonsUrl: NGA_800('8677586b-668f-42c9-b76c-f4ab7bdac80d'),
    imageWidth: 2400,
    imageHeight: 2008,
    description:
      '《四位舞者》是埃德加·德加的色粉画，约 1899 年，现藏华盛顿国家美术馆（绘画与雕塑部）。\n\n' +
      '色粉直接擦在纸上，一笔既能是纱裙的反光，也能是肩胛的转折。构图像随手截取的后台一角，' +
      '人物被画框切断——他要的是排练的瞬间，不是舞台的正面。',
  },
  216: {
    title: '秋郊饮马图卷',
    titleEn: 'Horses Drinking at a Stream in Autumn',
    artist: '赵孟頫',
    artistEn: 'Zhao Mengfu',
    year: '元 · 约1300',
    medium: '绢本设色',
    size: '',
    museum: '故宫博物院',
    department: '数字文物库',
    accession: '故00005866',
    category: '中国画',
    commonsUrl: DPM_800(
      'https://shuziwenwu-1259446244.cos.ap-beijing.myqcloud.com/relic/2011477277768286208/5dad949cdf83411b8e51864161d336b9.png'
    ),
    imageWidth: 2400,
    imageHeight: 175,
    description:
      '《秋郊饮马图卷》是赵孟頫的绢本设色，元，现藏故宫博物院（数字文物库）。\n\n' +
      '人马同在一段秋色里：马的骨相用细线勾出，土坡用淡墨层层积染。绢本设色的层次要凑近看，' +
      '先辨笔意与皴法，再看留白与印色；绢面反光时会失真，斜一点看反而清楚。',
  },
  218: {
    title: '凯风快晴',
    titleEn: 'Clear Day with a Southern Breeze (Gaifū kaisei)',
    artist: '葛饰北斋',
    artistEn: 'Katsushika Hokusai',
    year: '约1831',
    medium: '木刻版画',
    size: '25.2 × 37.4 cm',
    museum: '维多利亚与阿尔伯特博物馆',
    department: '版画与图像部',
    accession: 'E.4813-1916',
    category: '日本画',
    commonsUrl: VAM_800('2013GG4766'),
    imageWidth: 2400,
    imageHeight: 1629,
    description:
      '《凯风快晴》是葛饰北斋的木刻版画，约 1831 年，画幅 25.2 × 37.4 cm，现藏维多利亚与阿尔伯特博物馆（版画与图像部）。\n\n' +
      '俗称「赤富士」：夏末清晨的南风把云吹散，山体只剩一片赤红，与蓝天的分界干净得像刀口。' +
      '同一版因摺印时机不同，红色深浅会有差别。',
  },
  219: {
    title: '自画像',
    titleEn: 'Self-Portrait',
    artist: '文森特·梵高',
    artistEn: 'Vincent van Gogh',
    year: '1889',
    medium: '布面油画',
    size: '',
    museum: '华盛顿国家美术馆',
    department: '绘画与雕塑部',
    accession: '',
    category: '油画',
    commonsUrl: NGA_800('54ee6643-e0f9-4b92-a1d2-441e5108724d'),
    // Portrait: IIIF fits the long edge, so 2400px lands on the height.
    imageWidth: 1841,
    imageHeight: 2400,
    description:
      '《自画像》是文森特·梵高的布面油画，1889 年，现藏华盛顿国家美术馆（绘画与雕塑部）。\n\n' +
      '他一生画了三十多幅自画像，这一幅的笔触顺着颧骨与眉弓走，颜色不是为了还原肤色，而是记录当时的神经。' +
      '看肖像先看眼神落在哪里，再看背景的笔触是否跟着情绪走。',
  },
};

const args = new Set(process.argv.slice(2));
const dryRun = args.has('--dry-run');
const check = args.has('--check');

/** Every column of `Painting` is non-optional in kotlinx-serialization. */
const REQUIRED = [
  'id', 'title', 'titleEn', 'artist', 'artistEn', 'year', 'medium', 'size',
  'museum', 'department', 'accession', 'category', 'description',
  'commonsUrl', 'imageWidth', 'imageHeight', 'imageBytes',
];

const paintings = JSON.parse(fs.readFileSync(SEED, 'utf8'));
const byId = new Map(paintings.map((p) => [p.id, p]));

let replaced = 0;
let skipped = 0;
for (const [rawId, next] of Object.entries(REPLACEMENTS)) {
  const id = Number(rawId);
  const current = byId.get(id);
  if (!current) throw new Error(`seed has no work with id ${id}`);
  if (current.museum !== '大都会艺术博物馆') {
    // Already swapped (or the dataset was rebuilt from a different source).
    if (current.title !== next.title) {
      console.log(`skip ${id}: holds ${current.title} (${current.museum}), not the Met work`);
    }
    skipped++;
    continue;
  }
  if (current.titleEn !== EXPECTED[id]) {
    throw new Error(`id ${id} holds "${current.titleEn}", expected "${EXPECTED[id]}"`);
  }
  const merged = { imageBytes: 0, ...next, id };
  for (const key of REQUIRED) {
    if (!(key in merged)) throw new Error(`replacement for id ${id} is missing "${key}"`);
  }
  byId.set(id, merged);
  replaced++;
  console.log(`  ${String(id).padStart(3)} ${EXPECTED[id].padEnd(32)} -> ${next.title} (${next.museum})`);
  console.log(`      ${next.commonsUrl}`);
}

console.log(`\n${replaced} replaced, ${skipped} already done, ${paintings.length} works total`);

if (dryRun) {
  console.log('dry run — seed_paintings.json untouched');
  process.exit(0);
}

if (check) {
  const urls = Object.values(REPLACEMENTS).map((r) => r.commonsUrl);
  let failed = 0;
  for (const url of urls) {
    const variants = [url, url.replace('/!800,800/', '/!2400,2400/').replace('thumbnail/800x', 'thumbnail/2400x')];
    for (const v of variants) {
      let ok = false;
      try {
        const r = await fetch(v, { method: 'HEAD', headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(20000) });
        ok = r.ok;
      } catch {}
      if (!ok) failed++;
      console.log(ok ? '  200 ' : '  FAIL', v.slice(0, 110));
    }
  }
  if (failed) {
    console.error(`\n${failed} image url(s) unreachable — refusing to write`);
    process.exit(1);
  }
  console.log('\nall image urls reachable');
}

const ordered = paintings.map((p) => byId.get(p.id));
const remainingMet = ordered.filter((p) => p.museum === '大都会艺术博物馆').length;
const commons = ordered.filter((p) => p.commonsUrl.includes('upload.wikimedia.org')).length;
const dupes = ordered.length - new Set(ordered.map((p) => p.commonsUrl)).size;
const museums = {};
for (const p of ordered) museums[p.museum] = (museums[p.museum] || 0) + 1;

if (remainingMet) throw new Error(`${remainingMet} Met work(s) left in the rotation`);
if (commons) throw new Error(`${commons} work(s) still point at upload.wikimedia.org`);
if (dupes) throw new Error(`${dupes} duplicate image url(s)`);
for (const p of ordered) {
  // The app decodes this file with a strict kotlinx serializer: a missing
  // column silently kills the daily schedule at runtime.
  for (const key of REQUIRED) {
    if (!(key in p)) throw new Error(`work ${p.id} is missing "${key}"`);
  }
}

fs.writeFileSync(SEED, JSON.stringify(ordered, null, 2) + '\n', 'utf8');
console.log('wrote', path.relative(ROOT, SEED));
console.log('museums:', JSON.stringify(museums));
