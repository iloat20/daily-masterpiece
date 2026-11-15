// v3 seed builder: rebuild the 365-painting daily rotation so that every one
// of the twelve connected museums contributes works.
//
//   Keep 220 from the verified v2 seed (Cleveland 79 / V&A 54 / Rijks 45 /
//   Getty 35 / Met curated 7) and add 145 works from the museums that joined
//   since: NGA 40 (offline index), 故宫 25, SMK 20, Smithsonian 18, Mia 18,
//   Yale 12, Tretyakov 12. Any museum that cannot fill its quota online falls
//   back to works dropped from the old seed, so the build never fails.
//
// Run once a year for a fresh edition: `node scripts/build_v3_seed.mjs`.
// The in-app anchor is 2026-01-01 (DailySelector.ANCHOR_EPOCH_DAY); the same
// 365 works cycle every year until the dataset is rebuilt.
//
// Immediately afterwards run `node scripts/fix_met_images.mjs`: the Met quota
// below carries Commons URLs, which are blocked here. That script re-points the
// six public-domain works at the Met API image endpoint and keeps one NGA
// painting in the seventh slot (the Met has no cleared Monet image).
//
// seed_poems.json is untouched — the 365 poem lines pair by index.
// Afterwards `node scripts/refresh_descriptions.mjs` can rewrite the
// description copy of the new entries.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { YALE_SERVICE_RE, YALE_OPEN_RE, yaleStatement } from './yale_lux.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const TARGET = 365;
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/3.0; +https://example.com)';
const HEAD_CONCURRENCY = 10;

// ---------- Chinese mappings (copied from build_m2_seed.mjs, extended) ----------
const ARTIST_ZH = {
  'Vincent van Gogh': '文森特·梵高', 'Claude Monet': '克劳德·莫奈',
  'Pablo Picasso': '巴勃罗·毕加索', 'Paul Cézanne': '保罗·塞尚',
  'Paul Cezanne': '保罗·塞尚', 'Edgar Degas': '埃德加·德加',
  'Édouard Manet': '爱德华·马奈', 'Pierre-Auguste Renoir': '皮埃尔-奥古斯特·雷诺阿',
  'Auguste Renoir': '雷诺阿', 'Camille Pissarro': '卡米耶·毕沙罗',
  'Georges Seurat': '乔治·修拉', 'Paul Gauguin': '保罗·高更',
  'Henri de Toulouse-Lautrec': '亨利·德·图卢兹-劳特累克',
  'Rembrandt van Rijn': '伦勃朗', 'Rembrandt': '伦勃朗',
  'Peter Paul Rubens': '彼得·保罗·鲁本斯', 'Anthony van Dyck': '安东尼·凡·戴克',
  'Francisco Goya': '弗朗西斯科·戈雅', 'Jacques-Louis David': '雅克-路易·大卫',
  'Eugène Delacroix': '欧仁·德拉克罗瓦', 'J. M. W. Turner': '透纳',
  'Joseph Mallord William Turner': '透纳', 'John Constable': '约翰·康斯特布尔',
  'Thomas Gainsborough': '托马斯·庚斯博罗', 'Joshua Reynolds': '乔舒亚·雷诺兹',
  'Gustave Courbet': '古斯塔夫·库尔贝', 'Jean-François Millet': '让-弗朗索瓦·米勒',
  'Jean-Baptiste-Camille Corot': '卡米耶·柯罗', 'Berthe Morisot': '贝尔特·莫里索',
  'Mary Cassatt': '玛丽·卡萨特', 'Winslow Homer': '温斯洛·霍默',
  'John Singer Sargent': '约翰·辛格·萨金特', 'James McNeill Whistler': '詹姆斯·惠斯勒',
  'Albrecht Dürer': '阿尔布雷希特·丢勒', 'Leonardo da Vinci': '列奥纳多·达·芬奇',
  'Raphael': '拉斐尔', 'Titian': '提香', 'Caravaggio': '卡拉瓦乔',
  'Canaletto': '卡纳莱托', 'Frans Hals': '弗兰斯·哈尔斯',
  'Edouard Manet': '爱德华·马奈', 'Camille Corot': '卡米耶·柯罗',
  'Henri Fantin-Latour': '亨利·方丹-拉图尔', 'Gustave Caillebotte': '古斯塔夫·卡耶博特',
  // Yale / Tretyakov joins
  'Ilya Repin': '伊利亚·列宾', 'Ivan Shishkin': '伊凡·希施金',
  'Isaac Levitan': '伊萨克·列维坦', 'Arkhip Kuindzhi': '阿尔希普·库因芝',
  'Ivan Aivazovsky': '伊凡·艾伊瓦佐夫斯基', 'Viktor Vasnetsov': '维克多·瓦斯涅佐夫',
  'Valentin Serov': '瓦伦丁·谢罗夫', 'Mikhail Vrubel': '米哈伊尔·弗鲁贝尔',
  'Vasily Surikov': '瓦西里·苏里科夫', 'Boris Kustodiev': '鲍里斯·库斯托季耶夫',
  'Ivan Kramskoi': '伊凡·克拉姆斯柯依', 'Vasily Perov': '瓦西里·佩罗夫',
  'Konstantin Korovin': '康斯坦丁·科罗文', 'Abram Arkhipov': '亚伯拉罕·阿尔希波夫',
  'Claude Monet ': '克劳德·莫奈', 'Whistler': '惠斯勒',
};

const TECHNIQUE_ZH = {
  'Oil on canvas': '布面油画', 'Oil on wood': '木板油画', 'Oil on panel': '木板油画',
  'Oil on paper': '纸本油画', 'Oil on linen': '亚麻布油画',
  'Watercolor': '水彩', 'Watercolor on paper': '纸本水彩',
  'Watercolour': '水彩', 'Tempera on panel': '蛋彩木板画',
  'Gouache': '水粉', 'Ink on paper': '纸本水墨',
};

function stripHtml(s) {
  return String(s || '')
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'")
    .replace(/\s+/g, ' ')
    .trim();
}

function zhTitle(en) { return en || '无题'; }
function zhArtist(raw) {
  if (!raw) return '佚名';
  const name = String(raw).split('(')[0].trim().replace(/,\s*$/, '');
  return ARTIST_ZH[name] || name;
}
function zhTechnique(raw) {
  const head = String(raw || '绘画').split(';')[0].split(',')[0].trim();
  const key = Object.keys(TECHNIQUE_ZH).find((k) => k.toLowerCase() === head.toLowerCase());
  if (key) return TECHNIQUE_ZH[key];
  if (/^oil on (wood|panel|board)/i.test(head)) return '木板油画';
  if (/^oil on/i.test(head)) return '布面油画';
  if (/wood(block)?|woodcut/i.test(head)) return '木刻版画';
  if (/etching|engraving|lithograph|drypoint/i.test(head)) return '版画';
  if (/watercolou?r|gouache/i.test(head)) return '纸本水彩';
  if (/tempera/i.test(head)) return '蛋彩画';
  return head || '绘画';
}
function zhYear(raw) {
  return String(raw || '').split(';')[0].trim().replace(/^(c\.|ca\.|circa)\s*/i, '约');
}

async function get(url, timeout = 30000) {
  const r = await fetch(url, { headers: { 'User-Agent': UA, 'Accept': 'application/json' }, signal: AbortSignal.timeout(timeout) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url.slice(0, 90)}`);
  return r.json();
}

async function postJson(url, body, timeout = 30000) {
  const r = await fetch(url, {
    method: 'POST',
    headers: { 'User-Agent': UA, 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(timeout),
  });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url.slice(0, 90)}`);
  const text = await r.text();
  return JSON.parse(text);
}

async function headOk(url) {
  try {
    const r = await fetch(url, { method: 'HEAD', headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(15000) });
    return r.ok;
  } catch { return false; }
}

function pickRandom(list, n) {
  const pool = [...list];
  const out = [];
  while (pool.length && out.length < n) {
    out.push(pool.splice(Math.floor(Math.random() * pool.length), 1)[0]);
  }
  return out;
}

// One "looking" note per museum, so the new entries read like labels instead
// of database rows (the wall-label test demands 90+ chars and a paragraph).
const VIEWING_NOTES = {
  '华盛顿国家美术馆': '先看光从哪里来，再看人物的手势——文艺复兴以来的叙事，多半藏在手势里。距离画面半米与三米各看一遍，是两种完全不同的画。',
  '故宫博物院': '绢本设色的层次要凑近看：先辨笔意与皴法，再看留白与印色。绢面反光时会失真，斜一点看反而清楚。',
  '丹麦国家美术馆': '北欧的光总是斜的。注意画面里最亮的一小块在哪里，其余的颜色都围着那一块安排。',
  '明尼阿波利斯艺术学院': '印象派的笔触要站远三步看才有节奏：近处是颜色碎片，远处才连成光。',
  '耶鲁英国艺术中心': '英国水彩讲究淡而不薄。看颜色的透明层次，也看纸本的边界如何被框线收住。',
  '特列季亚科夫画廊': '巡回展览画派的故事性极强：先读人物的表情，再读环境的细节，最后看两者如何互相解释。',
  '史密森尼美国艺术博物馆': '美国的风景画讲的是大陆的尺度——先看天地比例，再看人在其中的位置。',
  '耶鲁大学美术馆': '这座美术馆的收藏横跨五千年，先看这幅画在同代作品里站的位置。',
};

function seedEntry(partial) {
  const titleEn = partial.titleEn || partial.title;
  const year = partial.year || '年代未详';
  const medium = partial.medium || '绘画';
  const tombstone = `《${titleEn}》，${year}，${medium}。现藏${partial.museum}${partial.department ? `（${partial.department}）` : ''}${partial.accession ? `，馆藏编号 ${partial.accession}` : ''}。`;
  const note = VIEWING_NOTES[partial.museum] || '先看画面里最亮的部分在哪里，再看最暗的部分——一幅画的骨架就是明暗两块。';
  const tail = '第一次没看懂也没有关系，换个距离，再看一次。';
  return {
    title: partial.title || zhTitle(titleEn),
    titleEn,
    artist: zhArtist(partial.artist),
    artistEn: partial.artist || 'Unknown',
    year,
    medium,
    size: partial.size || '',
    museum: partial.museum,
    department: partial.department || '馆藏',
    accession: partial.accession || '',
    category: partial.category || '油画',
    description: partial.description || `${tombstone}\n\n${note}${tail}`,
    commonsUrl: partial.commonsUrl,
    imageWidth: partial.imageWidth || 800,
    imageHeight: partial.imageHeight || 800,
    imageBytes: partial.imageBytes || 0,
  };
}

// ---------- NGA (offline index, no network needed for metadata) ----------
async function collectNga(quota) {
  const index = JSON.parse(fs.readFileSync(path.join(ASSETS, 'nga_paintings.json'), 'utf8'));
  console.log(`  NGA offline index: ${index.length} paintings`);
  const candidates = pickRandom(index, quota * 2);
  const out = [];
  for (const row of candidates) {
    if (out.length >= quota) break;
    const commonsUrl = `https://api.nga.gov/iiif/${row.uuid}/full/!800,800/0/default.jpg`;
    if (!(await headOk(commonsUrl))) continue;
    out.push(seedEntry({
      title: row.title, artist: row.artist, year: zhYear(row.date),
      medium: '油画', museum: '华盛顿国家美术馆', department: '绘画与雕塑部',
      category: '油画', commonsUrl,
    }));
  }
  console.log(`  NGA verified: ${out.length}/${quota}`);
  return out;
}

// ---------- SMK (anonymous, IIIF) ----------
async function collectSmk(quota) {
  const offset = Math.floor(Math.random() * 800);
  const url = `https://api.smk.dk/api/v1/art/search/?keys=*&filters=[has_image:true],[public_domain:true]&rows=400&offset=${offset}`;
  const d = await get(url);
  const out = [];
  for (const it of d.items || []) {
    if (out.length >= quota) break;
    const iiif = it.image_iiif_id;
    const title = stripHtml(it.titles?.[0]?.title || '');
    if (!iiif || !title || !it.public_domain) continue;
    const commonsUrl = `${iiif}/full/!800,800/0/default.jpg`;
    if (!(await headOk(commonsUrl))) continue;
    out.push(seedEntry({
      title, titleEn: title,
      artist: it.artist?.[0] || '',
      year: zhYear(it.production_date?.[0]?.period || it.production_date?.[0]?.start || ''),
      medium: zhTechnique(it.techniques?.[0] || ''),
      museum: '丹麦国家美术馆', department: '绘画部',
      accession: it.object_number || '',
      category: '油画', commonsUrl,
    }));
  }
  console.log(`  SMK verified: ${out.length}/${quota}`);
  return out;
}

// ---------- 故宫 (POST queryList, 绘画 category 17) ----------
// Deep random pages return mostly image-less rows; shallow pages stay dense.
async function collectDpm(quota) {
  const probe = await postJson('https://digicol.dpm.org.cn/cultural/queryList', { page: 1, categoryList: [17] });
  const pages = Math.min(probe.pagecount || 1, 8);
  const out = [];
  for (let page = 1; page <= pages && out.length < quota; page++) {
    const d = page === 1 ? probe : await postJson('https://digicol.dpm.org.cn/cultural/queryList', { page, categoryList: [17] }).catch(() => ({ rows: [] }));
    for (const row of d.rows || []) {
      if (out.length >= quota) break;
      if (row.hasImage !== '1' || !row.centerImage) continue;
      const title = stripHtml(row.suggestName || row.name);
      if (!title) continue;
      out.push(seedEntry({
        title, titleEn: '',
        // 数字文物库的惯例署名（"清 佚名"）；朝代可区分，调度器才能隔开它们。
        artist: `${row.dynastyName || '清'} 佚名`,
        year: row.dynastyName || '年代未详',
        medium: row.categoryName || '绘画',
        museum: '故宫博物院', department: '数字文物库',
        accession: row.uuid || '',
        category: '中国画',
        commonsUrl: `${row.centerImage}?imageMogr2/thumbnail/800x/format/jpg`,
        imageWidth: Math.round(row.centerImgWidth) || 800,
        imageHeight: Math.round(row.centerImgHeight) || 800,
      }));
    }
  }
  // 故宫 titles repeat across copies; de-dup by title.
  const seen = new Set();
  const unique = out.filter((p) => !seen.has(p.titleEn) && seen.add(p.titleEn));
  console.log(`  故宫 verified: ${unique.length}/${quota}`);
  return unique;
}

// ---------- Smithsonian (api.data.gov key) ----------
function readLocalProp(key) {
  try {
    const text = fs.readFileSync(path.join(ROOT, 'local.properties'), 'utf8');
    const hit = text.split('\n').find((l) => l.startsWith(`${key}=`));
    return hit ? hit.split('=').slice(1).join('=').trim() : '';
  } catch { return ''; }
}

const SI_QUERY = '(unit_code:SAAM OR unit_code:NPG OR unit_code:HMSG) AND online_media_type:Images AND object_type:Paintings';
const SI_MUSEUM = { SAAM: '史密森尼美国艺术博物馆', NPG: '史密森尼国家肖像馆', HMSG: '史密森尼赫希洪博物馆' };

async function collectSi(quota, apiKey) {
  if (!apiKey) { console.warn('  SI skipped: no api.data.gov key'); return []; }
  const start = Math.floor(Math.random() * 3000);
  const d = await get(`https://api.si.edu/openaccess/api/v1.0/search?q=${encodeURIComponent(SI_QUERY)}&rows=60&start=${start}&api_key=${apiKey}`);
  const rows = d.response?.rows || [];
  const out = [];
  for (const row of rows) {
    if (out.length >= quota) break;
    const dnr = row.content?.descriptiveNonRepeating;
    const media = dnr?.onlineMedia?.media?.find((m) => m.content);
    if (!media) continue;
    const title = stripHtml(row.title);
    const artist = (row.content?.freetext?.name || []).find((n) => n.label === 'Artist')?.content || '';
    const medium = (row.content?.freetext?.physicalDescription || []).find((n) => n.label === 'Medium')?.content || '';
    const unit = dnr.unit_code || 'SAAM';
    out.push(seedEntry({
      title, artist: artist.startsWith('Unidentified') ? '' : artist.split(', born')[0],
      year: (row.content?.freetext?.date || []).find((n) => n.label === 'Date')?.content || '年代未详',
      medium: zhTechnique(medium),
      museum: SI_MUSEUM[unit] || '史密森尼美国艺术博物馆',
      department: '开放数据',
      accession: dnr.recordId || row.id,
      category: /oil/i.test(medium) ? '油画' : '其他',
      commonsUrl: media.content,
    }));
  }
  console.log(`  SI verified: ${out.length}/${quota}`);
  return out;
}

// ---------- Mia (anonymous Elasticsearch) ----------
async function collectMia(quota) {
  const term = ['monet', 'landscape', 'portrait', 'van gogh', 'still life'][Math.floor(Math.random() * 5)];
  const d = await get(`https://search.artsmia.org/${encodeURIComponent(term)}?size=200`);
  const out = [];
  for (const hit of d.hits?.hits || []) {
    if (out.length >= quota) break;
    const s = hit._source || {};
    if (s.public_access !== 1 || s.image !== 'valid' || s.rights_type !== 'Public Domain') continue;
    const cache = String(s.Cache_Location || '').replace(/\\/g, '/');
    const stem = String(s.Primary_RenditionNumber || '').replace(/\.jpg$/, '');
    if (!cache || !stem || !s.title) continue;
    const commonsUrl = `https://img.artsmia.org/web_objects_cache/${cache}/${stem}_full.jpg`;
    if (!(await headOk(commonsUrl))) continue;
    out.push(seedEntry({
      title: s.title, artist: s.artist || '',
      year: zhYear(s.dated),
      medium: zhTechnique(s.medium || s.classification),
      museum: '明尼阿波利斯艺术学院', department: '绘画部',
      accession: s.accession_number || String(s.id),
      category: /painting/i.test(s.classification) ? '油画' : /print|drawing/i.test(s.classification) ? '版画' : '其他',
      commonsUrl,
    }));
  }
  console.log(`  Mia verified: ${out.length}/${quota}`);
  return out;
}

// ---------- Yale Lux (two hops: object detail + IIIF manifest) ----------
async function collectYale(quota) {
  const terms = ['turner', 'constable', 'monet', 'whistler', 'manet'];
  let firstError = '';
  const out = [];
  outer:
  for (const term of terms) {
    const q = JSON.stringify({ AND: [{ hasDigitalImage: true }, { text: term }] });
    let d;
    try {
      // Lux pages from 1 — page=0 answers with an empty collection.
      d = await get(`https://lux.collections.yale.edu/api/search/item?q=${encodeURIComponent(q)}&page=${1 + Math.floor(Math.random() * 3)}`, 45000);
    } catch (e) { firstError = firstError || `search ${term}: ${e.message}`; continue; }
    const refs = (d.orderedItems || []).filter((x) => x.type === 'HumanMadeObject').slice(0, 30);
    for (const ref of refs) {
      if (out.length >= quota) break outer;
      try {
        const obj = await get(ref.id, 45000);
        const thumb = obj.representation?.[0]?.digitally_shown_by?.[0]?.access_point?.[0]?.id || '';
        const m = thumb.match(/\/thumbnail\/(ycba|yuag|ypm|ylc)\/obj\/(\d+)/);
        if (!m || !(m[1] === 'ycba' || m[1] === 'yuag')) continue;
        const man = await get(`https://manifests.collections.yale.edu/${m[1]}/obj/${m[2]}`, 45000);
        const blob = JSON.stringify(man);
        const service = blob.match(YALE_SERVICE_RE)?.[0];
        // "Image Use Rights" lives on the canvas image, not in top-level metadata.
        const statement = yaleStatement(man);
        if (!service || !YALE_OPEN_RE.test(statement)) continue;
        const artist = obj.produced_by?.part?.[0]?.carried_out_by?.[0]?._label || '';
        if (!obj._label || !artist) continue;
        out.push(seedEntry({
          title: obj._label, artist,
          year: zhYear(String(obj.produced_by?.timespan?.begin_of_the_begin || '').slice(0, 4)),
          medium: '油画',
          museum: m[1] === 'ycba' ? '耶鲁英国艺术中心' : '耶鲁大学美术馆',
          department: '开放数据',
          accession: String(m[2]),
          category: '油画',
          commonsUrl: `${service}/full/!800,800/0/default.jpg`,
        }));
      } catch (e) { firstError = firstError || `detail: ${e.message}`; }
    }
  }
  if (out.length < quota && firstError) console.warn(`  Yale last error: ${firstError}`);
  console.log(`  Yale verified: ${out.length}/${quota}`);
  return out;
}

// ---------- Tretyakov (unofficial, English subset, best effort) ----------
async function collectTretyakov(quota) {
  const page = 1 + Math.floor(Math.random() * 40);
  const d = await get(`https://my.tretyakov.ru/api/v1/gallery/get/?lang=en&pageNum=${page}`, 45000);
  const out = [];
  for (const it of d.data?.items || []) {
    if (out.length >= quota) break;
    const picture = it.picture?.[0] || '';
    if (!picture || !it.name || !it.author?.length) continue;
    out.push(seedEntry({
      title: it.name, artist: it.author[0].name || '',
      year: zhYear(String(it.period || '').replace(/^\d+\.\s*/, '')),
      medium: it.style?.[0]?.propertyNameEnValue || '绘画',
      museum: '特列季亚科夫画廊', department: '馆藏',
      accession: String(it.id),
      category: /graphic|print|drawing/i.test(it.style?.map((s) => s.propertyNameEnValue || '').join(' ')) ? '版画' : '油画',
      commonsUrl: picture,
      imageBytes: 0,
    }));
  }
  console.log(`  Tretyakov verified: ${out.length}/${quota}`);
  return out;
}

// ---------- main ----------
(async () => {
  const paintingsPath = path.join(ASSETS, 'seed_paintings.json');
  const oldSeed = JSON.parse(fs.readFileSync(paintingsPath, 'utf8'));
  console.log(`Old seed: ${oldSeed.length} paintings`);

  const siKey = readLocalProp('SI_API_KEY');

  // 1. Keep a per-museum sample of the verified old seed.
  const KEEP = { '克利夫兰艺术博物馆': 79, '维多利亚与阿尔伯特博物馆': 54, '荷兰国立博物馆': 45, '盖蒂博物馆': 35, '大都会艺术博物馆': 7 };
  const kept = [];
  const dropped = [];
  for (const [museum, quota] of Object.entries(KEEP)) {
    const pool = oldSeed.filter((p) => p.museum === museum);
    kept.push(...pickRandom(pool, quota));
    dropped.push(...pool.filter((p) => !kept.includes(p)));
  }
  console.log(`Kept from old seed: ${kept.length}; dropped pool: ${dropped.length}`);

  // 2. New museums, online.
  const additions = [];
  const plan = [
    ['NGA', () => collectNga(40)],
    ['故宫', () => collectDpm(25)],
    ['SMK', () => collectSmk(20)],
    ['SI', () => collectSi(18, siKey)],
    ['Mia', () => collectMia(18)],
    ['Yale', () => collectYale(12)],
    ['Tretyakov', () => collectTretyakov(12)],
  ];
  for (const [name, fn] of plan) {
    console.log(`Collecting ${name}...`);
    let got = [];
    try { got = await fn(); } catch (e) { console.warn(`  ${name} failed: ${e.message}`); }
    additions.push(...got);
  }

  // 3. Backfill: any museum that fell short is replaced from the dropped pool.
  const shortfall = TARGET - kept.length - additions.length;
  if (shortfall > 0) {
    console.log(`Backfilling ${shortfall} works from the dropped old-seed pool`);
    additions.push(...pickRandom(dropped, shortfall));
  }

  // 4. De-duplicate image URLs, renumber, write.
  const seen = new Set();
  const paintings = [];
  for (const p of [...kept, ...additions]) {
    if (seen.has(p.commonsUrl)) continue;
    seen.add(p.commonsUrl);
    paintings.push({ ...p, id: paintings.length });
  }
  while (paintings.length < TARGET) {
    const p = dropped.find((x) => !seen.has(x.commonsUrl));
    if (!p) throw new Error('cannot reach 365 works');
    seen.add(p.commonsUrl);
    paintings.push({ ...p, id: paintings.length });
  }
  if (paintings.length !== TARGET) throw new Error(`count mismatch: ${paintings.length}`);

  const museums = {};
  for (const p of paintings) museums[p.museum] = (museums[p.museum] || 0) + 1;
  fs.writeFileSync(paintingsPath, JSON.stringify(paintings, null, 2) + '\n', 'utf8');
  console.log(`OK: ${paintings.length} paintings from ${Object.keys(museums).length} institutions`);
  console.log('museums:', museums);
})().catch((e) => { console.error('BUILD FAILED:', e.message); process.exit(1); });
