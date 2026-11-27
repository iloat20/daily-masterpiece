// Replace the twelve Tretyakov slots in the daily rotation with real paintings.
//
// The Tretyakov branch of build_v3_seed.mjs takes the first pages of
// my.tretyakov.ru, which opens with a run of "Modern Art Salon" interior
// photographs and three near-identical "Clouds" — interior views, not paintings.
// This script walks the whole 1,763-object catalogue once and rewrites those
// twelve rows in place, keeping every id so the poem pairing is untouched.
//
// The picks are deliberately a mix: Kuindzhi's night pieces (including the
// Dnieper moonrise the reader asked for) plus Russian landscape and portrait
// names that are canonical at home and little known elsewhere.
//
// Usage: node scripts/fix_tretyakov_works.mjs [--dry-run]

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const DRY_RUN = process.argv.includes('--dry-run');
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const UA = 'Mozilla/5.0 (daily-masterpiece/2.2)';
const MUSEUM = '特列季亚科夫画廊';

const PICKS = [
  {
    apiId: 10935,
    title: '第聂伯河上的月夜', titleEn: 'Night on the Dnieper',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '1880',
    note:
      '一八八〇年在彼得堡展出时，观众常以为画布背面点了灯，要求凑近看个究竟——库因吉用的其实只有极暗的绿与一小块月光。\n\n' +
      '看的时候先别找细节：整幅画几乎是一块夜色，月亮的光沿着河面铺下来，两岸却压得很低。他把"亮"留给水面，把"黑"留给了土地。',
  },
  {
    apiId: 8418,
    title: '白桦林', titleEn: 'Birch Grove',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '1879',
    note:
      '白桦的树干被画成一根根竖立的亮条，阳光从树叶缝里漏下来，落在草地上成为斑块。\n\n' +
      '他不太画枝叶的细部，而是把整片林子压缩成"明—暗—明"的节奏。站远一点看，树会自己立起来。',
  },
  {
    apiId: 22175,
    title: '乌克兰之夜', titleEn: 'Ukrainian Night',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '1876',
    note:
      '低矮的白墙农舍在夜里反而最亮，星空压在屋顶上方，几乎不带过渡。\n\n' +
      '这是库因吉最早一批"夜色"作品：他关心的不是房子里有谁，而是月光落在墙上的那一片白。',
  },
  {
    apiId: 20679,
    title: '第聂伯河的早晨', titleEn: 'Dnieper in the Morning',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '1881',
    note:
      '与《第聂伯河上的月夜》同一段河，换成清晨：雾还没散，水面的光变得很淡。\n\n' +
      '两幅并置着看，能看出他真正在画的东西——同一片水，在不同时刻会是两种颜色。',
  },
  {
    apiId: 21660,
    title: '被遗忘的村庄', titleEn: 'The Forgotten Village',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '1874',
    note:
      '荒着的村道、几间低矮的屋子，人和车辙都不见了，只剩一条被踩出来的路。\n\n' +
      '这是他早期的现实主义一面：俄国乡间被留在原地的那种空。',
  },
  {
    apiId: 21264,
    title: '厄尔布鲁士山·月夜', titleEn: 'Elbrus. Moonlit Night',
    artist: '阿尔希普·库因吉', artistEn: 'Arkhip Kuindzhi', year: '约1890',
    note:
      '高加索的雪线在月下不是白的，而是发青的。山体简化成大块面，只有山脊的一条边被月亮点亮。\n\n' +
      '库因吉晚年反复画高加索，画面越来越空——他要的是那种没有人、也没有边界的静。',
  },
  {
    apiId: 8416,
    title: '金色的秋天', titleEn: 'Golden Autumn',
    artist: '伊萨克·列维坦', artistEn: 'Isaac Levitan', year: '1895',
    note:
      '一条河横过画面，左岸是成排的黄叶树，远处几间白房子。秋色不是铺满的，而是被水面隔开、又被倒影接回去。\n\n' +
      '列维坦的秋天总带一点凉意：颜色很暖，光线却是斜的、短的。',
  },
  {
    apiId: 9903,
    title: '永恒的宁静之上', titleEn: 'Above the Eternal Peace',
    artist: '伊萨克·列维坦', artistEn: 'Isaac Levitan', year: '1894',
    note:
      '湖、岛上一座小教堂、压在天边的云。题目取自一句诗，画面也像一句诗：大面积的水与天，人间的部分只有很小一块。\n\n' +
      '看的时候留意地平线的高度——它把画分成了天与水两半，也把"看的人"放在了岸上。',
  },
  {
    apiId: 8390,
    title: '松林的早晨', titleEn: 'Morning in a Pine Forest',
    artist: '伊凡·希什金', artistEn: 'Ivan Shishkin', year: '1889',
    note:
      '四只小熊在倒下的松树干上翻爬，晨雾从林间透进来。熊是萨维茨基画的，树是希什金画的——这幅画常被当作两个人合作的样本。\n\n' +
      '希什金画树近乎执拗：松针、树皮、断口都交代得清清楚楚，雾气只是把远处推淡。',
  },
  {
    apiId: 8449,
    title: '白嘴鸦归来', titleEn: 'The Rooks Have Arrived',
    artist: '阿列克谢·萨夫拉索夫', artistEn: 'Alexei Savrasov', year: '1871',
    note:
      '雪还没化，白嘴鸦已经落在教堂边的白桦上。天空是灰的，但已经软了——春天不是画出来的，是从鸟和融雪里透出来的。\n\n' +
      '这幅画后来被当作俄国风景画转向"抒情"的起点。',
  },
  {
    apiId: 8433,
    title: '潘', titleEn: 'Pan',
    artist: '米哈伊尔·弗鲁贝尔', artistEn: 'Mikhail Vrubel', year: '1899',
    note:
      '一个长着羊角的老人坐在树桩上，手里握着排箫；月光把他的皮肤照成灰绿，背景是夜色里的湖。\n\n' +
      '弗鲁贝尔画的是神话，用的却是现实的光。他晚年的蓝色与绿色，几乎都是这样在暗处发亮的。',
  },
  {
    apiId: 8394,
    title: '少女与桃子', titleEn: 'The Girl with Peaches',
    artist: '瓦连京·谢罗夫', artistEn: 'Valentin Serov', year: '1887',
    note:
      '十二岁的薇拉坐在桌前，桌上是几个桃子；窗外的光把她的脸和桌布连成一体，笔触看得见，却又很轻。\n\n' +
      '这是谢罗夫二十二岁的作品。当时的人说他把"印象派的画法"带进了俄国肖像。',
  },
];

const TAIL = '第一次没看懂也没有关系，换个距离，再看一次。';

async function fetchPage(pageNum) {
  // The gallery's front end resets the odd connection when pages are pulled
  // back to back, so give every page three tries before giving up.
  let last;
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const r = await fetch(`https://my.tretyakov.ru/api/v1/gallery/get/?lang=en&pageNum=${pageNum}`, {
        headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status} page ${pageNum}`);
      return (await r.json()).data;
    } catch (e) {
      last = e;
      await new Promise((done) => setTimeout(done, 800 * (attempt + 1)));
    }
  }
  throw last;
}

function dimensions(buf) {
  if (buf[0] !== 0xff || buf[1] !== 0xd8) return null;
  let i = 2;
  while (i < buf.length - 9) {
    if (buf[i] !== 0xff) { i++; continue; }
    const marker = buf[i + 1];
    const length = buf.readUInt16BE(i + 2);
    if (marker >= 0xc0 && marker <= 0xcf && marker !== 0xc4 && marker !== 0xc8 && marker !== 0xcc) {
      return { height: buf.readUInt16BE(i + 5), width: buf.readUInt16BE(i + 7) };
    }
    i += 2 + length;
  }
  return null;
}

const seedPath = path.join(ASSETS, 'seed_paintings.json');
const seed = JSON.parse(fs.readFileSync(seedPath, 'utf8'));

const slots = seed.filter((p) => p.museum === MUSEUM).sort((a, b) => a.id - b.id);
if (slots.length !== PICKS.length) {
  throw new Error(`${slots.length} Tretyakov rows in the seed, but ${PICKS.length} picks`);
}
console.log(`Seed: ${seed.length} paintings, ${slots.length} Tretyakov rows (ids ${slots[0].id}..${slots.at(-1).id})`);

// One pass over the catalogue: 36 pages of 50.
const catalogue = new Map();
const first = await fetchPage(1);
for (const item of first.items) catalogue.set(item.id, item);
for (let p = 2; p <= first.pageCount; p++) {
  await new Promise((done) => setTimeout(done, 250));
  const page = await fetchPage(p);
  for (const item of page.items) catalogue.set(item.id, item);
}
console.log(`Catalogue: ${catalogue.size} objects from ${first.pageCount} pages`);

const resolved = [];
for (const pick of PICKS) {
  await new Promise((done) => setTimeout(done, 400));
  const item = catalogue.get(pick.apiId);
  if (!item) throw new Error(`object ${pick.apiId} (${pick.titleEn}) missing from the catalogue`);
  // Prefer the full scan; the 1024px thumb is the fallback when the CDN cuts
  // the larger file off mid-stream (it does, on a few of them).
  const candidates = [item.pictureBig?.[0], item.picture?.[0]].filter(Boolean);
  if (!candidates.length) throw new Error(`object ${pick.apiId} has no image`);
  const image = candidates[0];
  // The CDN drops the odd large file; three tries with a generous timeout.
  let buf = null;
  let used = image;
  let last;
  for (const url of candidates) {
    for (let attempt = 0; attempt < 2 && !buf; attempt++) {
      try {
        const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(90000) });
        if (!r.ok) throw new Error(`image ${r.status}`);
        buf = Buffer.from(await r.arrayBuffer());
        used = url;
      } catch (e) {
        last = e;
        await new Promise((done) => setTimeout(done, 1200 * (attempt + 1)));
      }
    }
    if (buf) break;
  }
  if (!buf) throw new Error(`${pick.titleEn}: ${last?.message || 'image failed'}`);
  const dim = dimensions(buf);
  if (!dim) throw new Error(`not a JPEG for ${pick.titleEn}`);
  const size = item.size && item.size.width
    ? `${String(item.size.width).replace(',', '.')} × ${String(item.size.height).replace(',', '.')} cm`
    : '';
  resolved.push({ ...pick, image: used, width: dim.width, height: dim.height, bytes: buf.length, size });
  console.log(`  ${String(pick.apiId).padEnd(6)} ${dim.width}x${dim.height} ${(buf.length / 1024).toFixed(0)}K  ${pick.title}`);
}

const tombstone = (p) =>
  `《${p.title}》（${p.titleEn}），${p.year}，油画${p.size ? `，画幅 ${p.size}` : ''}。` +
  `现藏特列季亚科夫画廊，馆藏编号 ${p.apiId}。`;

const next = seed.map((painting) => {
  const slot = slots.findIndex((s) => s.id === painting.id);
  if (slot < 0) return painting;
  const pick = resolved[slot];
  return {
    title: pick.title,
    titleEn: pick.titleEn,
    artist: pick.artist,
    artistEn: pick.artistEn,
    year: pick.year,
    medium: '油画',
    size: pick.size,
    museum: MUSEUM,
    department: '馆藏',
    accession: String(pick.apiId),
    category: '油画',
    description: `${tombstone(pick)}\n\n${pick.note}\n\n${TAIL}`,
    commonsUrl: pick.image,
    imageWidth: pick.width,
    imageHeight: pick.height,
    imageBytes: pick.bytes,
    id: painting.id,
  };
});

const dupes = new Set();
let duplicated = 0;
for (const p of next) {
  if (dupes.has(p.commonsUrl)) duplicated++;
  dupes.add(p.commonsUrl);
}
if (duplicated) throw new Error(`${duplicated} duplicate image url(s)`);
if (next.length !== 365) throw new Error(`expected 365 paintings, got ${next.length}`);

if (DRY_RUN) {
  console.log('Dry run: seed_paintings.json untouched');
} else {
  fs.writeFileSync(seedPath, JSON.stringify(next, null, 2) + '\n', 'utf8');
  console.log('Wrote app/src/main/assets/seed_paintings.json');
}
