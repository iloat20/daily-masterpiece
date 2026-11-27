// v3 collections builder: one curated exhibition per museum, one museum per
// month. The list order IS the calendar — collection #1 opens in January 2026,
// #2 in February, and after #12 the cycle restarts (same anchor as
// DailySelector: 2026-01-01).
//
// Works come from the v3 seed (365 verified paintings across ten museums);
// each exhibition shows 12-16 of its museum's works, ordered by date, mixing
// categories the way a real hang would. Yale tries the Lux API online — fewer
// than eight verified works swaps October to a reserved Cleveland "纸上作品"
// hang: works, id, title AND note all change together, never a mislabelled show.
//
// The shipped 2026-10 dataset is that substitute. The root cause was NOT the
// build machine's node fetch: Yale keeps "Image Use Rights" on the canvas
// image (items[].images[].metadata), while top-level metadata only carries
// "Copyright Statement". The old parser checked only the top level and dropped
// every candidate. scripts/yale_lux.mjs now walks the whole manifest, so a
// rerun on any machine that can reach Lux restores the Turner show by itself.
// Use --dry-run to verify that without touching collections.json.
//
// Usage: node scripts/build_collections_v3.mjs [--dry-run]

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { YALE_SERVICE_RE, YALE_OPEN_RE, yaleStatement } from './yale_lux.mjs';

const DRY_RUN = process.argv.includes('--dry-run');

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const UA = 'Mozilla/5.0 (daily-masterpiece-collections/3.0; +https://example.com)';

/** month → museum prefix → how the work id looks in ExploreCache. */
const PREFIX = {
  '克利夫兰艺术博物馆': 'cleveland', '维多利亚与阿尔伯特博物馆': 'va',
  '荷兰国立博物馆': 'rijks', '盖蒂博物馆': 'getty', '大都会艺术博物馆': 'met',
  '华盛顿国家美术馆': 'nga', '故宫博物院': 'dpm', '丹麦国家美术馆': 'smk',
  '明尼阿波利斯艺术学院': 'mia', '特列季亚科夫画廊': 'tretyakov',
  '耶鲁英国艺术中心': 'yale', '耶鲁大学美术馆': 'yale',
};

// The twelve monthly hangs. A museum without seed works (Yale) is filled by
// collectYale online; a failed attempt falls back to the reserved extra hang.
const PLAN = [
  { month: 1, museum: '克利夫兰艺术博物馆', id: 'cleveland-crossroads', title: '欧陆到美洲', note: '克利夫兰的收藏横跨五千年，这一程只走绘画：从欧洲的宗教叙事到美国的新风景，看题材怎么随大陆漂移。' },
  { month: 2, museum: '维多利亚与阿尔伯特博物馆', id: 'va-patterns', title: '纹样与装饰', note: 'V&A 收的是"被使用过的美"。这一展看纹样如何在纸上、布上、瓷器上生长，装饰本身就是主题。' },
  { month: 3, museum: '荷兰国立博物馆', id: 'rijks-golden-age', title: '荷兰黄金时代', note: '十七世纪的荷兰把静物、风俗与海景画成了市民生活的一部分——光落在日常之物上，就是这一展的全部秘密。' },
  { month: 4, museum: '华盛顿国家美术馆', id: 'nga-renaissance', title: '文艺复兴之光', note: '从祭坛画到肖像，文艺复兴把"人"放回了画面中央。看透视线怎么收敛，也看金底怎么退成空气。' },
  { month: 5, museum: '盖蒂博物馆', id: 'getty-impressionism', title: '印象派的光影', note: '莫奈、雷诺阿与他们的同代人把画架搬到了户外：光一天里都在变，笔触必须更快。先找光源，再看阴影——印象派让阴影也带上了颜色。' },
  { month: 6, museum: '丹麦国家美术馆', id: 'smk-nordic', title: '北欧的晨昏', note: '丹麦绘画的冷静表面下是极敏感的光。看晨与昏的两极，也看斯堪的纳维亚怎么处理"漫长的黄昏"。' },
  { month: 7, museum: '故宫博物院', id: 'dpm-brush', title: '紫禁城的笔墨', note: '数字文物库里的宫廷绘画：绢本设色的层次要凑近看，先辨笔意与皴法，再看留白与印色。' },
  { month: 8, museum: '明尼阿波利斯艺术学院', id: 'mia-crossings', title: '亚洲与印象派之间', note: '明尼阿波利斯的收藏同时握着印象派与亚洲艺术——看浮世绘的构图怎么漂过太平洋，落进欧洲画布的取景框。' },
  { month: 9, museum: '特列季亚科夫画廊', id: 'tretyakov-peredvizhniki', title: '巡回展览画派', note: '俄国的现实主义极会讲故事：先读人物的表情，再读环境的细节，最后看两者如何互相解释。' },
  { month: 10, museum: '耶鲁英国艺术中心', id: 'yale-turner', title: '英国水彩与透纳', note: '世界最大的透纳收藏之一。英国水彩讲究淡而不薄——看颜色的透明层次，也看光怎么从纸里透出来。' },
  { month: 11, museum: '大都会艺术博物馆', id: 'met-masterpieces', title: '名作的源头', note: '七幅手选的大都会名作：梵高的麦田、老彼得·勃鲁盖尔的收获……每一幅都值得单独一展。' },
  { month: 12, museum: '华盛顿国家美术馆', id: 'nga-baroque', title: '巴洛克与洛可可', note: '年末的暗调子：巴洛克的强光与深影，洛可可的金粉与柔雾——看戏剧性如何在画里发生。' },
];

/** Slots whose online museum may be unreachable get a same-quality hang from
 *  another museum — title and note swap with the works, never the other way. */
const FALLBACKS = {
  'yale-turner': {
    museum: '克利夫兰艺术博物馆', id: 'cleveland-paper',
    title: '纸上作品', note: '素描与版画是画家的手稿与复写：看线条的快慢，也看复制品如何传播图像。克利夫兰的纸本收藏给了这一展足够的纵深。',
  },
  'nga-baroque': {
    museum: '克利夫兰艺术博物馆', id: 'cleveland-europe',
    title: '欧洲的画室', note: '年末再看欧洲：从画室的学徒制度到完成件，克利夫兰的欧洲绘画补全这条年表。',
  },
};

async function get(url, timeout = 45000) {
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(timeout) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url.slice(0, 90)}`);
  return r.json();
}

/** Yale: two hops per work (object detail + manifest), like ExploreRepository.
 *  Every rejection is counted and printed — a silent 0/12 used to look exactly
 *  like a healthy build that simply lacked Yale works. */
async function collectYale(quota) {
  const terms = ['turner', 'constable', 'whistler', 'monet'];
  const out = [];
  const drop = { search: 0, noThumb: 0, noService: 0, noRights: 0, noLabel: 0, error: 0 };
  for (const term of terms) {
    if (out.length >= quota) break;
    let d;
    try {
      const q = JSON.stringify({ AND: [{ hasDigitalImage: true }, { text: term }] });
      d = await get(`https://lux.collections.yale.edu/api/search/item?q=${encodeURIComponent(q)}&page=${1 + Math.floor(Math.random() * 3)}`);
    } catch (e) {
      drop.search++;
      console.warn(`  Yale search ${term} failed: ${e.message}`);
      continue;
    }
    const refs = (d.orderedItems || []).filter((x) => x.type === 'HumanMadeObject').slice(0, 30);
    for (const ref of refs) {
      if (out.length >= quota) break;
      try {
        const obj = await get(ref.id);
        const thumb = obj.representation?.[0]?.digitally_shown_by?.[0]?.access_point?.[0]?.id || '';
        const m = thumb.match(/\/thumbnail\/(ycba|yuag)\/obj\/(\d+)/);
        if (!m) { drop.noThumb++; continue; }
        let man;
        try {
          man = await get(`https://manifests.collections.yale.edu/${m[1]}/obj/${m[2]}`);
        } catch { drop.error++; continue; }
        const service = JSON.stringify(man).match(YALE_SERVICE_RE)?.[0];
        if (!service) { drop.noService++; continue; }
        const statement = yaleStatement(man);
        if (!YALE_OPEN_RE.test(statement)) { drop.noRights++; continue; }
        const artist = obj.produced_by?.part?.[0]?.carried_out_by?.[0]?._label || '';
        if (!obj._label || !artist) { drop.noLabel++; continue; }
        out.push({
          id: `yale-${m[2]}`, title: obj._label, artist,
          image: `${service}/full/!800,800/0/default.jpg`,
          category: '油画', year: String(obj.produced_by?.timespan?.begin_of_the_begin || '').slice(0, 4),
        });
      } catch { drop.error++; }
    }
  }
  console.log(`  Yale online works: ${out.length}/${quota} (dropped ${JSON.stringify(drop)})`);
  if (out.length < 8) {
    console.warn('  Yale below the 8-work threshold — October keeps the Cleveland substitute.');
  }
  return out;
}

function worksForMuseum(seed, museum, quota, seen) {
  const pool = seed
    .filter((p) => p.museum === museum)
    // A hang mixes periods and categories: sort by year, then interleave.
    .sort((a, b) => String(a.year).localeCompare(String(b.year), undefined, { numeric: true }));
  const picked = [];
  for (const p of pool) {
    if (picked.length >= quota) break;
    if (seen.has(p.commonsUrl)) continue;
    seen.add(p.commonsUrl);
    const prefix = PREFIX[p.museum] || 'seed';
    // Range years ("1680–1700") must not glue together — take the first year.
    const year = parseInt(String(p.year).replace(/[^\d]/g, ' ').trim().split(/\s+/)[0], 10) || 9999;
    picked.push({
      id: `${prefix}-${p.accession || p.id}`,
      title: p.titleEn || p.title,
      artist: p.artistEn && p.artistEn !== 'Unknown' ? p.artistEn : p.artist,
      image: p.commonsUrl,
      category: p.category,
      year,
    });
  }
  return picked;
}

(async () => {
  const seed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
  console.log(`Seed pool: ${seed.length} works`);

  const seen = new Set();
  const collections = [];
  for (const slot of PLAN) {
    let works = worksForMuseum(seed, slot.museum, 14, seen);
    let id = slot.id;
    let title = slot.title;
    let note = slot.note;
    if (slot.id === 'yale-turner') {
      const online = await collectYale(12);
      if (online.length >= 8) {
        for (const w of online) seen.add(w.image);
        works = online;
      }
    }
    // A hang of fewer than five works looks broken; swap the whole show
    // (works AND title) for a reserved hang rather than mislabelling it.
    if (works.length < 5) {
      const fb = FALLBACKS[id] || { museum: '克利夫兰艺术博物馆', id: `${id}-fallback`, title: `${title}（替代展）`, note };
      works = worksForMuseum(seed, fb.museum, 14, seen);
      id = fb.id;
      title = fb.title;
      note = fb.note;
    }
    collections.push({
      month: slot.month,
      id, title, note,
      works: works.sort((a, b) => (a.year || 9999) - (b.year || 9999)).slice(0, 16),
    });
    console.log(`  month ${slot.month}: ${title} — ${collections[collections.length - 1].works.length} works`);
  }

  const out = collections.map(({ month, id, title, note, works }) => ({ month, id, title, note, works }));
  // Bare array — the same shape build_m2's collections shipped with, and the
  // shape CollectionIndex.fromJson expects.
  if (DRY_RUN) {
    console.log(`Dry run: ${out.length} monthly exhibitions, ${out.reduce((n, c) => n + c.works.length, 0)} works — collections.json untouched`);
  } else {
    fs.writeFileSync(path.join(ASSETS, 'collections.json'), JSON.stringify(out, null, 2) + '\n', 'utf8');
    console.log(`OK: ${out.length} monthly exhibitions, ${out.reduce((n, c) => n + c.works.length, 0)} works total`);
  }
})().catch((e) => { console.error('BUILD FAILED:', e.message); process.exit(1); });
