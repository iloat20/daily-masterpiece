// Curated collections for the explorer.
//
// A collection is a named selection with a curatorial note, ordered by date so
// the grid reads as a walk through time rather than a random wall. Membership is
// decided by explicit artist rosters (or, for the East Asian set, by the
// dataset's own category) — no guessing from titles, no invented attributions.
//
//   node scripts/build_collections.mjs
//
// Output: app/src/main/assets/collections.json

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');

// Chinese names for the curated roster, so a collection never mixes
// "Claude Monet" with "克劳德·莫奈" in the same grid.
const ZH = {
  'claude monet': '克劳德·莫奈',
  'pierre-auguste renoir': '皮埃尔-奥古斯特·雷诺阿',
  'auguste renoir': '皮埃尔-奥古斯特·雷诺阿',
  'edgar degas': '埃德加·德加',
  'camille pissarro': '卡米耶·毕沙罗',
  'alfred sisley': '阿尔弗雷德·西斯莱',
  'berthe morisot': '贝尔特·莫里索',
  'mary cassatt': '玛丽·卡萨特',
  'vincent van gogh': '文森特·梵高',
  'paul gauguin': '保罗·高更',
  'georges seurat': '乔治·修拉',
  'paul cezanne': '保罗·塞尚',
  'rembrandt van rijn': '伦勃朗·范·莱因',
  'johannes vermeer': '约翰内斯·维米尔',
  'frans hals': '弗兰斯·哈尔斯',
  'jacob van ruisdael': '雅各布·范·勒伊斯达尔',
  'jan steen': '扬·斯滕',
  'gerard ter borch': '赫拉德·特博尔赫',
  'pieter de hooch': '彼得·德·霍赫',
  'thomas cole': '托马斯·科尔',
  'frederic edwin church': '弗雷德里克·埃德温·丘奇',
  'albert bierstadt': '阿尔伯特·比尔施塔特',
  'george inness': '乔治·英尼斯',
  'john frederick kensett': '约翰·弗雷德里克·肯塞特',
  'asher brown durand': '阿舍·布朗·杜兰德',
};

const COLLECTIONS = [
  {
    id: 'impressionism',
    title: '印象派的光影',
    note:
      '这七位画家把画架搬到了户外：光线一天里都在变，笔触必须更快。看的时候先找光源在哪，再看阴影——印象派让阴影也带上了颜色。',
    artists: [
      'claude monet', 'pierre-auguste renoir', 'auguste renoir', 'edgar degas',
      'camille pissarro', 'alfred sisley', 'berthe morisot', 'mary cassatt',
    ],
  },
  {
    id: 'post-impressionism',
    title: '色彩自己说话',
    note:
      '印象派把颜色还给光，这一代人把颜色还给自己：修拉用点，梵高用旋涡一样的笔触，高更用平涂，塞尚用几何。四个人四条路，都从印象派出发，又都不肯停在原地。',
    artists: ['vincent van gogh', 'paul gauguin', 'georges seurat', 'paul cezanne'],
  },
  {
    id: 'dutch-golden-age',
    title: '荷兰黄金时代',
    note:
      '十七世纪的荷兰没有宫廷赞助，画家靠市场吃饭，画的是市民看得懂的东西：餐桌、庭院、街角、自己的脸。画面通常不大，光从一侧的窗子进来，细节密到要靠近看。',
    artists: [
      'rembrandt van rijn', 'johannes vermeer', 'frans hals', 'jacob van ruisdael',
      'jan steen', 'gerard ter borch', 'pieter de hooch',
    ],
  },
  {
    id: 'hudson-river',
    title: '新大陆的风景',
    note:
      '十九世纪中叶，美国画家把欧洲的风景传统搬到新大陆的河谷与山谷：画幅很大，天光带着近乎宗教的庄严。先看天，再看人有多小。',
    artists: [
      'thomas cole', 'frederic edwin church', 'albert bierstadt', 'george inness',
      'john frederick kensett', 'asher brown durand',
    ],
  },
  {
    id: 'east-asian',
    title: '纸上的东方',
    note:
      '这一组是两条线索并列：一条是纸绢上的水墨，讲究线描与留白；一条是浮世绘版画，颜色靠套版一版一版压上去。前者看笔，后者看印。',
    categories: ['中国画', '日本画'],
    // The dataset files a few Western watercolours and oils under these
    // categories; the note promises brush and woodblock, so keep only media
    // that actually belong to those traditions.
    media: /水墨|设色|绢本|版画|木刻/,
  },
];

const normalize = (name) =>
  (name || '')
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim();

const parseYear = (text) => {
  const match = (text || '').match(/\d{3,4}/);
  return match ? Number(match[0]) : Number.POSITIVE_INFINITY;
};

const seed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
const nga = JSON.parse(fs.readFileSync(path.join(ASSETS, 'nga_paintings.json'), 'utf8'));

function buildCollection(spec) {
  const roster = (spec.artists || []).map(normalize);
  const works = [];

  for (const p of seed) {
    if (spec.categories) {
      if (!spec.categories.includes(p.category)) continue;
      if (spec.media && !spec.media.test(p.medium)) continue;
    } else if (!roster.includes(normalize(p.artistEn))) {
      continue;
    }
    const key = normalize(p.artistEn);
    works.push({
      id: `seed-${p.id}`,
      title: p.title,
      // The dataset already carries a Chinese name; the roster dictionary wins
      // so one artist reads the same across both sources.
      artist: ZH[key] || p.artist,
      image: p.commonsUrl,
      category: p.category,
      year: parseYear(p.year),
    });
  }

  for (const p of nga) {
    if (spec.categories) continue; // NGA's bundled index is Western paintings only
    const key = normalize(p.artist);
    if (!roster.includes(key)) continue;
    works.push({
      id: `nga-${p.id}`,
      title: p.title,
      artist: ZH[key] || p.artist,
      image: `https://api.nga.gov/iiif/${p.uuid}/full/!800,800/0/default.jpg`,
      category: '油画',
      year: parseYear(p.date),
    });
  }

  works.sort((a, b) => a.year - b.year || a.title.localeCompare(b.title));
  // `year` ships with each work so the "按创作年代排列" claim can be verified by
  // a test; the app itself ignores it and shows title + artist only.
  return { id: spec.id, title: spec.title, note: spec.note, works, span: works.length };
}

const collections = COLLECTIONS.map(buildCollection);
const total = collections.reduce((n, c) => n + c.works.length, 0);
if (total < 100) throw new Error(`only ${total} works matched; the roster broke`);

// `span` is a build-time statistic, not part of the shipped model.
fs.writeFileSync(
  path.join(ASSETS, 'collections.json'),
  `${JSON.stringify(collections.map(({ span, ...c }) => c), null, 2)}\n`,
);

for (const c of collections) {
  const first = c.works[0];
  const last = c.works[c.works.length - 1];
  console.log(`${String(c.works.length).padStart(4)}  ${c.title}  (${first?.title?.slice(0, 24)} → ${last?.title?.slice(0, 24)})`);
}
