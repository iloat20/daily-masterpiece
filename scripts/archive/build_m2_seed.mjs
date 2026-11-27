// M2 seed builder: 365 verified paintings + 365 classical Chinese poem lines.
//
// Sources (all live-checked at build time):
//   1. Wikimedia Commons  — 7 hand-curated masterpieces from the Met (M1)
//   2. Cleveland Open Access (CC0) — web/print CDN
//   3. Victoria & Albert Museum Open API — IIIF framemark CDN
//   4. Met v1.1 metadata is used by the in-app explore pool (met_mirror.json)
//
// Wikimedia itself is unreachable from this build network (proxy TLS timeout),
// so those 7 URLs are only format-checked; Cleveland/V&A images are HEAD-verified.
// Usage: node scripts/build_m2_seed.mjs
//
// The per-source builders below only emit a metadata line for `description`.
// Run `node scripts/refresh_descriptions.mjs` afterwards to rewrite it into the
// wall-label copy the detail page shows.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { POEM_CORPUS } from './poem_corpus.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const HERE = path.dirname(fileURLToPath(import.meta.url));
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const CLE_API = 'https://openaccess-api.clevelandart.org/api/artworks/';
const VA_API = 'https://api.vam.ac.uk/v2';
const VA_IIIF = 'https://framemark.vam.ac.uk/collections';
const RIJKS_API = 'https://data.rijksmuseum.nl';
const GETTY_API = 'https://www.getty.edu/art/collection/api/search';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/2.3; +https://example.com)';
const TARGET = 365;
const CURATED_COUNT = 7;
const CLEVELAND_QUOTA = 140;
const VA_QUOTA = 90;
const RIJKS_QUOTA = 78;
const GETTY_QUOTA = TARGET - CURATED_COUNT - CLEVELAND_QUOTA - VA_QUOTA - RIJKS_QUOTA;
const HEAD_CONCURRENCY = 12;

const ARTIST_ZH = {
  'Vincent van Gogh': '文森特·梵高', 'Claude Monet': '克劳德·莫奈',
  'Pablo Picasso': '巴勃罗·毕加索', 'Paul Cézanne': '保罗·塞尚',
  'Paul Cezanne': '保罗·塞尚', 'Edgar Degas': '埃德加·德加',
  'Édouard Manet': '爱德华·马奈', 'Pierre-Auguste Renoir': '皮埃尔-奥古斯特·雷诺阿',
  'Auguste Renoir': '雷诺阿', 'Camille Pissarro': '卡米耶·毕沙罗',
  'Georges Seurat': '乔治·修拉', 'Paul Gauguin': '保罗·高更',
  'Henri de Toulouse-Lautrec': '亨利·德·图卢兹-劳特累克',
  'Toulouse-Lautrec': '图卢兹-劳特累克', 'Rembrandt van Rijn': '伦勃朗',
  'Rembrandt': '伦勃朗', 'Peter Paul Rubens': '彼得·保罗·鲁本斯',
  'Anthony van Dyck': '安东尼·凡·戴克', 'Francisco Goya': '弗朗西斯科·戈雅',
  'Francisco de Goya': '弗朗西斯科·戈雅', 'Jacques-Louis David': '雅克-路易·大卫',
  'Jean-Auguste-Dominique Ingres': '让-奥古斯特-多米尼克·安格尔',
  'Eugène Delacroix': '欧仁·德拉克罗瓦', 'J. M. W. Turner': '透纳',
  'Joseph Mallord William Turner': '透纳', 'John Constable': '约翰·康斯特布尔',
  'Thomas Gainsborough': '托马斯·庚斯博罗', 'Joshua Reynolds': '乔舒亚·雷诺兹',
  'Joseph Wright of Derby': '约瑟夫·赖特·德比', 'Gustave Courbet': '古斯塔夫·库尔贝',
  'Jean-François Millet': '让-弗朗索瓦·米勒', 'Jean-Baptiste-Camille Corot': '卡米耶·柯罗',
  'Berthe Morisot': '贝尔特·莫里索', 'Mary Cassatt': '玛丽·卡萨特',
  'Winslow Homer': '温斯洛·霍默', 'John Singer Sargent': '约翰·辛格·萨金特',
  'James McNeill Whistler': '詹姆斯·惠斯勒', 'Albrecht Dürer': '阿尔布雷希特·丢勒',
  'Albrecht Durer': '阿尔布雷希特·丢勒', 'Katsushika Hokusai': '葛饰北斋',
  'Utagawa Hiroshige': '歌川广重', 'Kitagawa Utamaro': '喜多川歌麿',
  'Hiroshige': '歌川广重', 'Hokusai': '葛饰北斋',
  'Leonardo da Vinci': '列奥纳多·达·芬奇', 'Michelangelo': '米开朗基罗',
  'Raphael': '拉斐尔', 'Titian': '提香', 'Tintoretto': '丁托列托',
  'Caravaggio': '卡拉瓦乔', 'Nicolas Poussin': '尼古拉·普桑',
  'Frans Hals': '弗兰斯·哈尔斯', 'Jan van Goyen': '扬·凡·霍延',
  'Salvator Rosa': '萨尔瓦托·罗萨', 'Giovanni Battista Tiepolo': '提埃波罗',
  'Canaletto': '卡纳莱托', 'William Hogarth': '威廉·荷加斯',
  'William Blake': '威廉·布莱克', 'William Etty': '威廉·埃蒂',
  'Jasper Johns': '贾斯珀·约翰斯', 'Henri Matisse': '亨利·马蒂斯',
  'Wassily Kandinsky': '瓦西里·康定斯基', 'Edvard Munch': '爱德华·蒙克',
};

const TECHNIQUE_ZH = {
  'Oil on canvas': '布面油画', 'Oil on wood': '木板油画', 'Oil on panel': '木板油画',
  'Oil on paper': '纸本油画', 'Oil on linen': '亚麻布油画',
  'Watercolor': '水彩', 'Watercolor on paper': '纸本水彩',
  'Tempera on panel': '蛋彩木板画', 'Tempera and gold on panel': '蛋彩描金木板画',
  'Gouache': '水粉', 'Ink on paper': '纸本水墨', 'Ink and color on paper': '纸本设色',
  'Ink and color on silk': '绢本设色', 'Ink on silk': '绢本水墨',
  'Engraving': '雕版版画', 'Etching': '蚀刻版画', 'Lithograph': '石版画',
  'Woodcut': '木刻版画', 'Woodblock print': '木刻版画', 'Drypoint': '干刻版画',
  'Aquatint': '飞尘版画', 'Mezzotint': '网纹版画', 'Charcoal': '炭笔素描',
  'Graphite': '铅笔素描', 'Pen and ink': '钢笔墨水', 'Pastel': '色粉画',
  'Color woodblock print': '彩色木刻版画', 'Albumen print': '蛋白照片',
  'Gelatin silver print': '明胶银盐照片',
};

const CULTURE_ZH = {
  'United States': '美国', 'America': '美国', 'England': '英国', 'Britain': '英国',
  'Great Britain': '英国', 'France': '法国', 'French': '法国',
  'Italy': '意大利', 'Italian': '意大利', 'Germany': '德国', 'Netherlands': '荷兰',
  'Dutch': '荷兰', 'Flanders': '佛兰德斯', 'Spain': '西班牙', 'Spanish': '西班牙',
  'Japan': '日本', 'Japanese': '日本', 'China': '中国', 'Chinese': '中国',
  'India': '印度', 'Mughal': '莫卧儿', 'Korea': '朝鲜', 'Egypt': '埃及',
  'Greece': '希腊', 'Russia': '俄罗斯', 'Switzerland': '瑞士', 'Austria': '奥地利',
  'Belgium': '比利时', 'Mexico': '墨西哥', 'Iran': '波斯', 'Persia': '波斯',
  'Turkey': '土耳其', 'Portugal': '葡萄牙',
};

const DEPT_ZH = {
  'European Painting and Sculpture': '欧洲绘画与雕塑部',
  'Prints': '版画部', 'Drawings': '素描部',
  'Asian Art': '亚洲艺术部', 'Chinese Art': '中国艺术部', 'Japanese Art': '日本艺术部',
  'Indian and Southeast Asian Art': '印度与东南亚艺术部',
  'American Painting and Sculpture': '美国绘画与雕塑部',
  'Medieval Art': '中世纪艺术部', 'Decorative Art and Design': '装饰艺术与设计部',
  'Photography': '摄影部', 'Textiles': '织物部', 'Egyptian and Ancient Near Eastern Art': '埃及与古代近东艺术部',
  'Greek and Roman Art': '希腊罗马艺术部', 'Modern European Painting and Sculpture': '现代欧洲绘画部',
  'Contemporary Art': '当代艺术部', 'African Art': '非洲艺术部',
  'Art of the Americas': '美洲艺术部', 'Islamic Art': '伊斯兰艺术部',
};

const TITLE_RULES = [
  [/^Portrait of (?:a |an |the )?(.+)$/i, (m) => `${m[1]}肖像`],
  [/^Self[- ]Portrait/i, () => '自画像'],
  [/^Still Life with (?:a |an |the )?(.+)$/i, (m) => `${m[1]}静物`],
  [/^Still Life$/i, () => '静物'],
  [/^Landscape with (?:a |an |the )?(.+)$/i, (m) => `${m[1]}风景`],
  [/^Landscape$/i, () => '风景'],
  [/^View of (?:a |an |the )?(.+)$/i, (m) => `${m[1]}景色`],
  [/^The (.+) Madonna$/i, () => '圣母子像'],
  [/^Madonna and Child$/i, () => '圣母子像'],
  [/^The Annunciation$/i, () => '受胎告知'],
  [/^The Crucifixion$/i, () => '受难图'],
  [/^The Nativity$/i, () => '圣诞图'],
  [/^The Adoration of the Magi$/i, () => '三王来朝'],
  [/^The Holy Family$/i, () => '圣家族'],
  [/^Study for (.+)$/i, (m) => `${m[1]}习作`],
  [/^Sketch for (.+)$/i, (m) => `${m[1]}草图`],
  [/^Figures? in (?:a |the )?(.+)$/i, (m) => `${m[1]}中的人物`],
  [/^Flowers? in a Vase$/i, () => '瓶花'],
  [/^Water Lilies$/i, () => '睡莲'],
  [/^The Great Wave$/i, () => '巨浪'],
  [/^Night-Shining White$/i, () => '照夜白图'],
];

const TITLE_WORDS = [
  ['Woman', '女子'], ['Man', '男子'], ['Girl', '少女'], ['Boy', '少年'],
  ['Child', '孩童'], ['Children', '孩童'], ['Artist', '画家'], ['Saint', '圣者'],
  ['River', '河'], ['Mountain', '山'], ['Mountains', '群山'], ['Sea', '海'],
  ['Forest', '森林'], ['Garden', '花园'], ['Church', '教堂'], ['Village', '村庄'],
  ['Bridge', '桥'], ['Boat', '船'], ['Horse', '马'], ['Dog', '犬'], ['Cat', '猫'],
  ['Flower', '花'], ['Flowers', '花卉'], ['Tree', '树'], ['Trees', '树木'],
  ['Night', '夜'], ['Morning', '晨'], ['Sunset', '日落'], ['Winter', '冬'],
  ['Summer', '夏'], ['Spring', '春'], ['Autumn', '秋'],
];

function stripHtml(s) {
  return String(s || '')
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'")
    .replace(/\s+/g, ' ')
    .trim();
}

// Cleveland `dimensions` is an object with framed/unframed sizes in metres.
function cleSize(dim) {
  if (!dim || typeof dim !== 'object' || Array.isArray(dim)) return '';
  const u = dim.unframed || dim.framed || {};
  const h = Number(u.height);
  const w = Number(u.width);
  if (!(h > 0 && w > 0)) return '';
  const cm = (v) => String(Number((v * 100).toFixed(1))); // 129.0 -> "129"
  return `${cm(h)} × ${cm(w)} cm`;
}

// V&A dimensions are a list of {dimension, value, unit} objects.
function vaSize(dimensions) {
  const list = Array.isArray(dimensions) ? dimensions : [];
  const h = list.find((x) => /height/i.test(x.dimension || ''));
  const w = list.find((x) => /width/i.test(x.dimension || ''));
  if (h && w) return `${stripHtml(h.value)} × ${stripHtml(w.value)} ${stripHtml(h.unit || w.unit || 'cm')}`;
  // No height/width pair (e.g. "Diameter 40cm；Width 54cm"): rebuild from values.
  const vals = list.map((x) => parseFloat(stripHtml(x.value))).filter((v) => v > 0);
  if (vals.length) return `${vals.slice(0, 3).join(' × ')} ${stripHtml(list[0].unit || 'cm')}`;
  return '';
}

function sizeFromChunk(chunk) {
  const cleaned = String(chunk || '')
    .replace(/\([^)]*\)/g, ' ')
    // "Object: ...", "Leaf (Cutting): ..." — drop the label, keep the numbers.
    .replace(/^[^:：]*[:：]/, ' ')
    // Getty both drops the × and uses it: normalise either form to a space so
    // "49.5 × 35.5 cm" and "49.5  35.5 cm" parse the same way.
    .replace(/\s*[\u00d7xX]\s*(?=\d)/g, ' ');
  const m = cleaned.match(/([\d.]+(?:\s+[\d.]+){0,2})\s*(cm|mm|in)\b/i);
  if (!m) return '';
  const nums = m[1].trim().split(/\s+/).map(Number).filter((n) => n > 0);
  return nums.length ? `${nums.slice(0, 3).join(' × ')} ${m[2].toLowerCase()}` : '';
}

/**
 * Getty packs several labelled measurements into one string and loses the
 * multiplication sign: "Framed [Outer Dim]: 67.3  78.4  6.4 cm (26 1/2 ...)
 * Unframed: 50.2  61 cm (...)". Prefer the unframed value (the work itself),
 * drop the inch conversions, and rebuild a single "a × b cm" string.
 */
function normalizeSize(raw) {
  const text = stripHtml(String(raw || '')).trim();
  if (!text) return '';
  // Already metric and already carrying the ×: only strip a label prefix.
  if (/×/.test(text)) return sizeFromChunk(text) || text;
  const parts = text.split(/(?=\bunframed\b|\bframed\b)/i).map((s) => s.trim()).filter(Boolean);
  const labelled = parts.length > 1 || /^(unframed|framed)/i.test(parts[0] || '');
  if (labelled) {
    const unframed = parts.find((c) => /^unframed/i.test(c));
    const preferred = unframed ? sizeFromChunk(unframed) : '';
    if (preferred) return preferred;
    const sized = parts.map(sizeFromChunk).filter(Boolean)
      .sort((a, b) => b.split('×').length - a.split('×').length);
    if (sized.length) return sized[0];
  }
  // "Leaf: 14.6  9.8 cm" / "Diameter 40cm；Width 54cm": collect every number
  // run that ends in a unit, so neither the first nor the last value is lost.
  const runs = [...text.replace(/\([^)]*\)/g, ' ').matchAll(/((?:\d+(?:\.\d+)?\s*){1,3})(cm|mm)\b/gi)];
  const nums = [];
  for (const m of runs) {
    for (const token of m[1].trim().split(/\s+/)) {
      const v = Number(token);
      if (v > 0) nums.push(v);
    }
  }
  if (nums.length) return `${nums.slice(0, 3).join(' × ')} ${runs[0][2].toLowerCase()}`;
  return sizeFromChunk(text);
}

function zhTitle(en) {
  for (const [re, fn] of TITLE_RULES) {
    const m = en.match(re);
    if (m) return fn(m);
  }
  let out = en;
  let hits = 0;
  for (const [enWord, zh] of TITLE_WORDS) {
    const re = new RegExp(`\\b${enWord}\\b`);
    if (re.test(out)) { out = out.replace(re, zh); hits++; }
  }
  return hits >= 2 ? out : en;
}

function zhArtist(raw) {
  if (!raw) return '佚名';
  const name = raw.split('(')[0].trim().replace(/,\s*$/, '');
  return ARTIST_ZH[name] || name;
}

function zhTechnique(raw) {
  if (!raw) return '绘画';
  const head = raw.split(';')[0].split(',')[0].trim();
  const key = Object.keys(TECHNIQUE_ZH).find((k) => k.toLowerCase() === head.toLowerCase());
  if (key) return TECHNIQUE_ZH[key];
  if (/^oil on (wood|panel|board)/i.test(head)) return '木板油画';
  if (/^oil on/i.test(head)) return '布面油画';
  if (/^ink and colo(u)?r on silk/i.test(head)) return '绢本设色';
  if (/^ink and colo(u)?r on paper/i.test(head)) return '纸本设色';
  if (/^ink on (paper|silk)/i.test(head)) return '纸本水墨';
  if (/wood(block)?|woodcut/i.test(head)) return '木刻版画';
  if (/etching|engraving|lithograph|drypoint|aquatint|mezzotint/i.test(head)) return '版画';
  if (/watercolou?r|gouache|wash/i.test(head)) return '纸本水彩';
  if (/graphite|pencil|charcoal|chalk|pen and|brush and|silverpoint/i.test(head)) return '纸本素描';
  if (/tempera|gesso|gold on/i.test(head)) return '蛋彩画';
  return head;
}

function zhYear(raw) {
  return String(raw || '').split(';')[0].trim()
    .replace(/^(c\.|ca\.|circa)\s*/i, '约');
}

function zhCulture(raw) {
  if (!raw) return '';
  const first = String(raw).split(',')[0].trim();
  const key = Object.keys(CULTURE_ZH).find((k) => first.toLowerCase().startsWith(k.toLowerCase()));
  return key ? CULTURE_ZH[key] : '';
}

function categoryOf(a) {
  const culture = JSON.stringify(a.culture || []);
  const dept = a.department || '';
  if (/China|Chinese|日本|Japan/i.test(culture + dept)) {
    if (/Japan|Japanese/i.test(culture + dept)) return '日本画';
    return '中国画';
  }
  if (a.type === 'Print' || a.type === 'Drawing' || a.type === 'Photograph') return '版画';
  if (a.type === 'Painting') return '油画';
  return '其他';
}

function zhDescription(a, titleEn, zhDept, zhMedium, year) {
  const bits = [`《${titleEn}》，${year}，${zhMedium}。`];
  if (a.is_highlight) bits.push('克利夫兰艺术博物馆重点珍藏。');
  const culture = zhCulture(a.culture?.[0]);
  if (culture) bits.push(`${culture}作品，`);
  bits.push(`现藏克利夫兰艺术博物馆${zhDept}。`);
  return bits.join('');
}

async function get(url, timeout = 30000) {
  const r = await fetch(url, {
    headers: { 'User-Agent': UA, 'Accept': 'application/json' },
    signal: AbortSignal.timeout(timeout),
  });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url.slice(0, 100)}`);
  return r.json();
}

async function headOk(url) {
  try {
    const r = await fetch(url, {
      method: 'HEAD',
      headers: { 'User-Agent': UA },
      signal: AbortSignal.timeout(15000),
    });
    return r.ok;
  } catch { return false; }
}

// ---------- Cleveland ----------
async function clevelandCandidates() {
  const plan = [['Painting', [0, 100, 200, 300]], ['Print', [0, 100, 200]], ['Drawing', [0, 100]]];
  const seen = new Set();
  const byType = { Painting: [], Print: [], Drawing: [] };
  for (const [type, skips] of plan) {
    for (const skip of skips) {
      const url = `${CLE_API}?has_image=1&cc0=1&type=${encodeURIComponent(type)}&limit=100&skip=${skip}`;
      let d;
      try { d = await get(url); } catch (e) { console.warn(`  cleveland ${type} skip=${skip}: ${e.message}`); continue; }
      for (const a of d.data || []) {
        if (seen.has(a.id)) continue;
        const web = a.images?.web?.url;
        const w = parseInt(a.images?.web?.width, 10);
        const h = parseInt(a.images?.web?.height, 10);
        if (!web || !a.title || !a.creation_date || !(w > 0) || !(h > 0)) continue;
        seen.add(a.id);
        byType[type].push(a);
      }
    }
  }
  // Weighted interleave keeps the daily feed painting-led while still varied.
  const weights = { Painting: 4, Print: 1, Drawing: 1 };
  const cursor = { Painting: 0, Print: 0, Drawing: 0 };
  const out = [];
  while (true) {
    let added = false;
    for (const t of ['Painting', 'Print', 'Drawing']) {
      for (let k = 0; k < weights[t]; k++) {
        if (cursor[t] < byType[t].length) { out.push(byType[t][cursor[t]++]); added = true; }
      }
    }
    if (!added) break;
  }
  console.log(`  Cleveland candidate pool: ${out.length}`);
  return out;
}

function toClevelandPainting(a, id) {
  const web = a.images.web;
  const titleEn = a.title.trim();
  const zhDept = DEPT_ZH[a.department] || a.department || '馆藏';
  const zhMedium = zhTechnique(a.technique);
  const year = zhYear(a.creation_date);
  const dims = cleSize(a.dimensions);
  return {
    id,
    title: zhTitle(titleEn), titleEn,
    artist: zhArtist(a.creators?.[0]?.description),
    artistEn: (a.creators?.[0]?.description || 'Unknown').split('(')[0].trim(),
    year, medium: zhMedium, size: dims,
    museum: '克利夫兰艺术博物馆', department: zhDept,
    accession: a.accession_number || '', category: categoryOf(a),
    description: zhDescription(a, titleEn, zhDept, zhMedium, year),
    commonsUrl: web.url,
    imageWidth: parseInt(web.width, 10) || 0,
    imageHeight: parseInt(web.height, 10) || 0,
    imageBytes: parseInt(web.filesize, 10) || 0,
  };
}

// ---------- V&A ----------
// Asian-art queries come first and get an extra page so the daily feed keeps
// a visible share of Chinese/Japanese/Indian works alongside Western painting.
const VA_QUERIES = [
  'Chinese painting', 'Japanese woodblock print', 'Indian painting', 'ukiyo-e print',
  'oil painting', 'watercolour landscape', 'engraving', 'portrait painting',
  'still life painting', 'etching', 'textile design', 'book illustration',
  'marine painting', 'pastel', 'ceramic design',
];

function vaNormalizeMaker(raw) {
  const s = String(raw || '').trim();
  if (!s) return 'Unknown';
  // V&A uses "Surname, Forename"; reverse to match the artist dictionary.
  if (s.includes(',')) {
    const [last, ...rest] = s.split(',');
    return `${rest.join(',').trim()} ${last.trim()}`.trim();
  }
  return s;
}

function vaCategory(objectType, medium, place) {
  const t = `${objectType || ''} ${medium || ''} ${place || ''}`;
  if (/Chinese|China/i.test(t)) return '中国画';
  if (/Japanese|Japan|ukiyo/i.test(t)) return '日本画';
  if (/print|woodcut|engraving|etching|lithograph/i.test(objectType || '')) return '版画';
  if (/oil/i.test(medium || '') || /oil painting/i.test(objectType || '')) return '油画';
  return '其他';
}

function vaDepartment(objectType) {
  const t = String(objectType || '');
  if (/print|woodcut|engraving|etching/i.test(t)) return '版画与图像部';
  if (/painting|oil|watercolou|drawing|pastel/i.test(t)) return '绘画部';
  if (/textile|ceramic|design/i.test(t)) return '装饰艺术与设计部';
  return '馆藏珍品';
}

async function vaCandidates() {
  const seen = new Set();
  const out = [];
  for (const q of VA_QUERIES) {
    const pages = /chinese|japanese|indian|asian|ukiyo/i.test(q) ? [1, 2, 3] : [1, 2];
    for (const page of pages) {
      const url = `${VA_API}/objects/search?q=${encodeURIComponent(q)}&page_size=50&images_exist=true&page=${page}`;
      let d;
      try { d = await get(url); } catch (e) { console.warn(`  V&A "${q}" p${page}: ${e.message}`); continue; }
      for (const r of d.records || []) {
        const imageId = r._primaryImageId || r._images?._primary_thumbnail?.match(/collections\/([^/]+)\//)?.[1];
        if (!imageId || !r._primaryTitle || seen.has(r.systemNumber)) continue;
        // Only pre-1930 works: safely public domain originals.
        const date = r._primaryDate?.text || r._primaryDate || '';
        const yearMatch = String(date).match(/\b(1[0-9]{3}|20[0-2][0-9])\b/);
        if (yearMatch && parseInt(yearMatch[1], 10) > 1930) continue;
        seen.add(r.systemNumber);
        out.push({ ...r, _vaImageId: imageId });
      }
    }
  }
  console.log(`  V&A candidate pool: ${out.length}`);
  return out;
}

async function vaDetail(systemNumber, imageId) {
  const [detail, info] = await Promise.all([
    get(`${VA_API}/museumobject/${systemNumber}`),
    get(`${VA_IIIF}/${imageId}/info.json`, 20000),
  ]);
  return { d: detail.record || detail, info };
}

function toVAPainting(r, detail, info, id) {
  const d = detail.d || {};
  const titleEn = stripHtml(r._primaryTitle) || 'Untitled';
  const artistEn = vaNormalizeMaker(stripHtml(r._primaryMaker?.name));
  const year = zhYear(stripHtml(d.productionDates?.[0]?.date?.text || r._primaryDate?.text || r._primaryDate) || '年代未详');
  const medium = zhTechnique(stripHtml(d.materialsAndTechniques || r.objectType));
  const size = vaSize(d.dimensions);
  const place = stripHtml(d.placesOfOrigin?.[0]?.place?.text || '');
  const placeZh = zhCulture(place);
  const dept = vaDepartment(r.objectType);
  const desc = `《${titleEn}》，${year}，${medium}。${placeZh ? `${placeZh}作品，` : ''}现藏维多利亚与阿尔伯特博物馆${dept}，馆藏编号 ${stripHtml(r.accessionNumber || r.systemNumber)}。`;
  return {
    id,
    title: zhTitle(titleEn), titleEn,
    artist: zhArtist(artistEn), artistEn,
    year, medium, size,
    museum: '维多利亚与阿尔伯特博物馆', department: dept,
    accession: r.accessionNumber || r.systemNumber,
    category: vaCategory(r.objectType, d.materialsAndTechniques, place),
    description: desc,
    commonsUrl: `${VA_IIIF}/${r._vaImageId}/full/!800,800/0/default.jpg`,
    imageWidth: parseInt(info.width, 10) || 800,
    imageHeight: parseInt(info.height, 10) || 800,
    imageBytes: 0,
  };
}

// ---------- Rijksmuseum (Linked Art) ----------
const RIJKS_MATERIAL_ZH = {
  canvas: '布面', panel: '木板', paper: '纸本', copper: '铜板', wood: '木板',
  'oil paint': '油画颜料', oil: '油彩', 'oil on canvas': '布面油画', ink: '墨',
  chalk: '粉笔', watercolour: '水彩', 'watercolor': '水彩', glass: '玻璃',
};

function rijksText(v) {
  if (!v) return '';
  if (typeof v === 'string') return v;
  if (Array.isArray(v)) return v.map(rijksText).find(Boolean) || '';
  return v.content || v._label || '';
}

function rijksType(d) {
  const n = d.classified_as?.[0]?.notation;
  return Array.isArray(n) ? (n.find((x) => x['@language'] === 'en')?.['@value'] || '') : '';
}

function rijksTitle(d) {
  return (d.identified_by || []).find((x) => x.type === 'Name')?.content || '';
}

function rijksObjectNumber(d) {
  const hit = (d.identified_by || []).find((x) => JSON.stringify(x.classified_as || []).includes('object number'));
  return hit?.content || '';
}

function rijksRights(d) {
  const all = (d.subject_of || [])
    .flatMap((s) => s.digitally_carried_by || [])
    .flatMap((x) => x.referred_to_by || [])
    .map((r) => `${r._label || ''} ${r.content || ''}`);
  return all.some((l) => /public.?domain|publicdomain|zero/i.test(l));
}

function rijksImage(d) {
  const id = (d.subject_of || [])
    .flatMap((s) => s.digitally_carried_by || [])
    .flatMap((x) => x.access_point || [])
    .map((a) => a.id)
    .find((u) => typeof u === 'string' && u.includes('iiif.micr.io')) || '';
  if (!id) return '';
  // Some records expose the bare service ("…/mPymb"), others a complete image
  // URL ("…/mPymb/full/max/0/default.jpg"); both must end up as an 800px URL.
  return /\/full\//.test(id) ? id.replace(/\/full\/[^/]+\//, '/full/!800,800/') : `${id}/full/!800,800/0/default.jpg`;
}

function rijksYear(d) {
  const ts = d.produced_by?.part?.[0]?.timespan || d.produced_by?.timespan || {};
  const raw = ts.begin_of_the_begin || ts.end_of_the_end || '';
  return raw ? String(raw).slice(0, 4) : '年代未详';
}

// Artist names are embedded in produced_by[].part[].carried_out_by[].notation,
// so no extra person requests are needed.
function rijksArtist(d) {
  const parts = d.produced_by?.part || [];
  const persons = [
    ...parts.flatMap((p) => p.carried_out_by || []),
    // Some records only expose the maker through assigned_by[].assigned.
    ...parts.flatMap((p) => (p.assigned_by || []).flatMap((a) => a.assigned || [])),
  ].filter((x) => x && x.type === 'Person');
  for (const p of persons) {
    const n = p.notation;
    if (Array.isArray(n)) {
      const en = n.find((x) => x && x['@language'] === 'en')?.['@value'];
      if (en) return en;
      const any = n.find((x) => x && x['@value'])?.['@value'];
      if (any) return any;
    } else if (typeof n === 'string' && n.trim()) {
      return n.trim();
    }
  }
  return '';
}

function rijksDimensions(d) {
  const dims = d.dimension || [];
  const pick = (label) => {
    const hit = dims.find((x) => (Array.isArray(x.classified_as) ? x.classified_as : []).some((c) =>
      (Array.isArray(c.notation) ? c.notation : []).some((n) => n && n['@value'] === label)));
    return hit?.value ? String(hit.value) : '';
  };
  const h = pick('height');
  const w = pick('width');
  return h && w ? `${h} × ${w} cm` : '';
}

function rijksMedium(d) {
  const blob = JSON.stringify(d.made_of || []).toLowerCase();
  if (blob.includes('canvas')) return '布面油画';
  if (blob.includes('panel') || blob.includes('wood')) return '木板油画';
  if (blob.includes('copper')) return '铜板油画';
  return '油画';
}

async function collectRijks() {
  let url = `${RIJKS_API}/search/collection?type=painting`;
  const ids = [];
  for (let page = 0; page < 4 && url; page++) {
    const d = await get(url);
    ids.push(...(d.orderedItems || []).map((x) => x.id.split('/').pop()));
    url = d.next?.id || null;
  }
  console.log(`  Rijks candidate pool: ${ids.length}`);

  const picked = [];
  let scanned = 0;
  while (picked.length < RIJKS_QUOTA && scanned < ids.length) {
    const batch = ids.slice(scanned, scanned + HEAD_CONCURRENCY);
    scanned += batch.length;
    const details = await Promise.all(batch.map(async (id) => {
      try {
        const d = await get(`${RIJKS_API}/${id}`);
        if (rijksType(d) !== 'painting') return null;
        if (!rijksRights(d)) return null;
        const image = rijksImage(d);
        const title = rijksTitle(d);
        if (!image || !title) return null;
        return { d, image, title };
      } catch { return null; }
    }));
    for (const x of details) if (x && picked.length < RIJKS_QUOTA) picked.push(x);
    if (picked.length % 40 < HEAD_CONCURRENCY) console.log(`  Rijks verified ${picked.length}/${RIJKS_QUOTA}`);
  }
  if (picked.length < RIJKS_QUOTA) throw new Error(`only ${picked.length} Rijks paintings verified`);

  return picked.map((x) => ({ ...x, artist: rijksArtist(x.d) }));
}

function toRijksPainting(r, info, id) {
  const d = r.d;
  const titleEn = r.title.trim();
  const display = r.image.replace('/full/max/', '/full/!800,800/');
  const year = rijksYear(d);
  const medium = rijksMedium(d);
  const desc = `《${titleEn}》，${year}，${medium}。荷兰国立博物馆藏，馆藏编号 ${rijksObjectNumber(d) || id}。`;
  return {
    id,
    title: zhTitle(titleEn), titleEn,
    artist: r.artist ? zhArtist(r.artist) : '佚名',
    artistEn: r.artist || 'Unknown',
    year, medium, size: rijksDimensions(d),
    museum: '荷兰国立博物馆', department: '绘画部',
    accession: rijksObjectNumber(d) || String(id), category: '油画',
    description: desc, commonsUrl: display,
    imageWidth: parseInt(info.width, 10) || 800,
    imageHeight: parseInt(info.height, 10) || 800,
    imageBytes: 0,
  };
}

// ---------- Getty (Open Content, IIIF) ----------
const GETTY_QUERIES = [
  'monet', 'van gogh', 'rembrandt', 'renoir', 'degas', 'cezanne', 'turner',
  'landscape painting', 'portrait painting', 'still life', 'impressionism',
  'baroque painting', 'dutch painting', 'flemish painting',
];

function gettyMeta(man, needle) {
  const hit = (man.metadata || []).find((m) =>
    ((m.label?.en || []).join(' ')).toLowerCase().includes(needle));
  return hit ? (hit.value?.en || []).join(' ').trim() : '';
}

async function collectGetty() {
  const seen = new Set();
  const candidates = [];
  for (const q of GETTY_QUERIES) {
    try {
      const d = await get(`${GETTY_API}?q=${encodeURIComponent(q)}&size=25`);
      for (const r of d.data || []) {
        if (seen.has(r.id) || !r.manifest?.url || !r.primary_name) continue;
        seen.add(r.id);
        candidates.push(r);
      }
    } catch (e) { console.warn(`  Getty "${q}": ${e.message}`); }
  }
  console.log(`  Getty candidate pool: ${candidates.length}`);

  const picked = [];
  for (let i = 0; i < candidates.length && picked.length < GETTY_QUOTA; i += HEAD_CONCURRENCY) {
    const batch = candidates.slice(i, i + HEAD_CONCURRENCY);
    const results = await Promise.all(batch.map(async (r) => {
      try {
        const man = await get(r.manifest.url);
        const services = [...new Set(JSON.stringify(man).match(/https:\/\/media\.getty\.edu\/iiif\/image\/[0-9a-f-]+/g) || [])];
        if (!services.length) return null;
        const license = `${JSON.stringify(man.rights || '')} ${JSON.stringify(man.requiredStatement || '')}`;
        if (!/cc0|public.?domain/i.test(license)) return null;
        const kind = `${gettyMeta(man, 'object type')} ${gettyMeta(man, 'material')}`;
        if (!/painting|oil|canvas|tempera|watercolou?r/i.test(kind)) return null;
        return { r, man, image: services[0] };
      } catch { return null; }
    }));
    for (const x of results) if (x && picked.length < GETTY_QUOTA) picked.push(x);
    if (picked.length % 20 < HEAD_CONCURRENCY) console.log(`  Getty verified ${picked.length}/${GETTY_QUOTA}`);
  }
  if (picked.length < GETTY_QUOTA) throw new Error(`only ${picked.length} Getty works verified`);
  return picked;
}

function toGettyPainting(x, info, id) {
  const r = x.r;
  const man = x.man;
  const titleEn = String(r.primary_name).trim();
  const artistRaw = (r.producers || []).find((p) => (p.role || []).includes('Artist'))?.primary_name
    || (r.producers || [])[0]?.primary_name || '';
  const artistEn = artistRaw.replace(/\s*\([^)]*\)\s*$/, '').trim() || 'Unknown';
  const year = String(r.date_created || gettyMeta(man, 'date') || '年代未详').split(',')[0].trim();
  const medium = zhTechnique(gettyMeta(man, 'material') || 'Oil on canvas');
  const size = normalizeSize(gettyMeta(man, 'dimension'));
  const culture = (r.culture || [])[0] || '';
  const desc = `《${titleEn}》，${year}，${medium}。${culture ? `${culture}作品，` : ''}现藏盖蒂博物馆，馆藏编号 ${r.object_number || r.accession_number || id}。`;
  return {
    id,
    title: zhTitle(titleEn), titleEn,
    artist: artistEn === 'Unknown' ? '佚名' : zhArtist(artistEn),
    artistEn, year, medium, size,
    museum: '盖蒂博物馆', department: '绘画部',
    accession: r.object_number || r.accession_number || String(id),
    category: '油画',
    description: desc,
    commonsUrl: `${x.image}/full/!800,800/0/default.jpg`,
    imageWidth: parseInt(info.width, 10) || 800,
    imageHeight: parseInt(info.height, 10) || 800,
    imageBytes: 0,
  };
}

async function collectValid(candidates, quota, mapper) {
  const out = [];
  let scanned = 0, checked = 0, failed = 0;
  while (out.length < quota && scanned < candidates.length) {
    const batch = candidates.slice(scanned, scanned + HEAD_CONCURRENCY);
    scanned += batch.length;
    const results = await Promise.all(batch.map(async (a) => {
      try { return await mapper(a); } catch { return null; }
    }));
    checked += batch.length;
    for (const item of results) {
      if (item && out.length < quota) out.push(item);
      else if (!item) failed++;
    }
    if (out.length % 100 < HEAD_CONCURRENCY) console.log(`  verified ${out.length}/${quota}`);
  }
  if (out.length < quota) throw new Error(`only ${out.length}/${quota} verified items`);
  console.log(`  checked ${checked}, rejected ${failed}`);
  return out;
}

function buildPoems(existing, neededTotal) {
  const used = new Set(existing.map((p) => p.line));
  const pool = [];
  for (const row of POEM_CORPUS) {
    const parts = row.split('|');
    if (parts.length < 5) throw new Error(`bad corpus row: ${row.slice(0, 40)}`);
    const [dynasty, author, title] = parts;
    const appreciation = parts[parts.length - 1];
    for (const line of parts.slice(3, -1)) {
      if (!line || used.has(line)) continue;
      used.add(line);
      pool.push({ line, dynasty, author, title, appreciation });
    }
  }
  if (pool.length < neededTotal - existing.length) {
    throw new Error(`poem corpus too small: ${pool.length} unique lines, need ${neededTotal - existing.length}`);
  }
  const result = [...existing];
  for (let i = existing.length; i < neededTotal; i++) {
    const p = pool[i - existing.length];
    result.push({ id: i, line: p.line, dynasty: p.dynasty, author: p.author, title: p.title, appreciation: p.appreciation, pairIndex: i });
  }
  return result;
}

(async () => {
  const paintingsPath = path.join(ASSETS, 'seed_paintings.json');
  const poemsPath = path.join(ASSETS, 'seed_poems.json');

  // Offline repair: normalise the size strings of an existing dataset without
  // re-fetching anything (Getty/V&A wording changed after the first build).
  if (process.argv.includes('--fix-sizes')) {
    const data = JSON.parse(fs.readFileSync(paintingsPath, 'utf8'));
    let changed = 0;
    for (const p of data) {
      const next = normalizeSize(p.size);
      if (!next || next === p.size) continue;
      console.log(`  ${p.id}: ${p.size.slice(0, 46)}… -> ${next}`);
      p.size = next;
      changed++;
    }
    fs.writeFileSync(paintingsPath, JSON.stringify(data, null, 2) + '\n', 'utf8');
    console.log(`OK: normalized ${changed} size strings`);
    return;
  }

  const curated = JSON.parse(fs.readFileSync(path.join(HERE, 'm1_curated.json'), 'utf8'));
  const curatedPoems = JSON.parse(fs.readFileSync(path.join(HERE, 'm1_curated_poems.json'), 'utf8'));
  console.log(`Curated: ${curated.length} paintings / ${curatedPoems.length} poems`);

  console.log('Collecting Cleveland CC0 candidates...');
  const cleveland = await collectValid(
    await clevelandCandidates(), CLEVELAND_QUOTA,
    async (a) => {
      // Verify both the display image and the derived high-res print: a few
      // Cleveland records have a web image without a print variant.
      const web = a.images.web.url;
      if (!(await headOk(web))) return null;
      if (!(await headOk(web.replace('_web.jpg', '_print.jpg')))) return null;
      return toClevelandPainting(a, -1);
    }
  );

  console.log('Collecting V&A IIIF candidates...');
  const va = await collectValid(
    await vaCandidates(), VA_QUOTA,
    async (r) => {
      const display = `${VA_IIIF}/${r._vaImageId}/full/!800,800/0/default.jpg`;
      if (!(await headOk(display))) return null;
      const detail = await vaDetail(r.systemNumber, r._vaImageId);
      return toVAPainting(r, detail, detail.info, -1);
    }
  );

  console.log('Collecting Rijksmuseum paintings...');
  const rijksRaw = await collectRijks();
  const rijks = [];
  for (let i = 0; i < rijksRaw.length; i += HEAD_CONCURRENCY) {
    const batch = rijksRaw.slice(i, i + HEAD_CONCURRENCY);
    const mapped = await Promise.all(batch.map(async (r) => {
      const key = (r.image.match(/iiif\.micr\.io\/([^/]+)\//) || [])[1] || '';
      let info = {};
      try { info = await get(`https://iiif.micr.io/${key}/info.json`); } catch { /* keep defaults */ }
      return toRijksPainting(r, info, -1);
    }));
    rijks.push(...mapped);
  }

  console.log('Collecting Getty Open Content...');
  const gettyRaw = await collectGetty();
  const getty = [];
  for (let i = 0; i < gettyRaw.length; i += HEAD_CONCURRENCY) {
    const batch = gettyRaw.slice(i, i + HEAD_CONCURRENCY);
    const mapped = await Promise.all(batch.map(async (x) => {
      let info = {};
      try { info = await get(`${x.image}/info.json`); } catch { /* keep defaults */ }
      return toGettyPainting(x, info, -1);
    }));
    getty.push(...mapped);
  }

  const paintings = [
    ...curated,
    ...cleveland.map((p, i) => ({ ...p, id: curated.length + i })),
    ...va.map((p, i) => ({ ...p, id: curated.length + cleveland.length + i })),
    ...rijks.map((p, i) => ({ ...p, id: curated.length + cleveland.length + va.length + i })),
    ...getty.map((p, i) => ({ ...p, id: curated.length + cleveland.length + va.length + rijks.length + i })),
  ];
  const poems = buildPoems(curatedPoems, TARGET);

  if (paintings.length !== TARGET || poems.length !== TARGET) throw new Error('count mismatch');
  paintings.forEach((p, i) => { if (p.id !== i) throw new Error(`painting id gap at ${i}`); });
  poems.forEach((p, i) => { if (p.pairIndex !== i || p.id !== i) throw new Error(`poem index gap at ${i}`); });
  if (new Set(poems.map((p) => p.line)).size !== TARGET) throw new Error('duplicate poem lines');
  if (new Set(paintings.map((p) => p.commonsUrl)).size !== TARGET) throw new Error('duplicate image urls');

  const tmpP = paintingsPath + '.tmp';
  const tmpQ = poemsPath + '.tmp';
  fs.writeFileSync(tmpP, JSON.stringify(paintings, null, 2) + '\n', 'utf8');
  fs.writeFileSync(tmpQ, JSON.stringify(poems, null, 2) + '\n', 'utf8');
  fs.renameSync(tmpP, paintingsPath);
  fs.renameSync(tmpQ, poemsPath);

  const museums = {};
  const cats = {};
  for (const p of paintings) {
    museums[p.museum] = (museums[p.museum] || 0) + 1;
    cats[p.category] = (cats[p.category] || 0) + 1;
  }
  console.log(`OK: ${paintings.length} paintings from ${Object.keys(museums).length} institutions`);
  console.log('museums:', museums);
  console.log('categories:', cats);
  console.log(`OK: ${poems.length} poem lines, ${new Set(poems.map((p) => p.title)).size} distinct works`);
})().catch((e) => { console.error('BUILD FAILED:', e.message); process.exit(1); });
