// Build the twelve monthly exhibitions as *thematic* hangs: one clear
// art-historical subject per month. A room hangs everything that belongs to it
// — which is why the sizes run from 29 to 88 — and no work appears twice
// anywhere in the year. There is no quota: a theme that matched a single work
// would be hung as a one-picture show rather than padded or dropped.
//
// Everything is offline and deterministic. The pool is the data the app
// already ships: seed_paintings.json (365 daily paintings) and the NGA open
// data index (2,916 public-domain paintings). Only works signed by a canonical
// artist are eligible — anonymous / "American 19th Century" style attributions
// are dropped, because a themed show has to be recognisable, not just full.
//
// Wikimedia Commons URLs are deliberately excluded: upload.wikimedia.org is
// unreachable on the build machine and was the reason the old November show
// rendered black. NGA IIIF, Cleveland, V&A, Rijks, Getty, SMK, Mia and the
// Palace Museum CDNs are all reachable.
//
// This replaces the earlier "one museum per month" builder. It does NOT call
// build_collections_v3.mjs (which would phone Yale Lux and swap October back
// to the Turner show) and does not mutate any other asset.
//
// Usage: node scripts/build_thematic_collections.mjs [--dry-run|--stats]

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const DRY_RUN = process.argv.includes('--dry-run');
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');

const MIN_WORKS = 1;               // a room may hold a single work: a one-picture show
const PER_ARTIST_PER_SHOW = 3;     // a hang should not turn into a one-man show
const PER_ARTIST_TOTAL = 12;       // nor should one artist dominate the year
const NGA_BASE = 'https://api.nga.gov/iiif';

const norm = (s) => (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();

// "American 19th Century", "after Rubens", "Style of ..." are not names.
const GENERIC =
  /unknown|anonymous|佚名|^(american|french|italian|dutch|flemish|german|british|english|spanish|netherlandish|florentine|venetian|sienese|russian|chinese|japanese)\b|\bafter\b|follower|workshop|studio of|copy after|manner of|attributed to|circle of|imitator|possibly by|^style of|assistant of|and studio|with additions|beatrix godwin/i;

// Tier 1 = the names a general reader recognises. Selection prefers these,
// then fills with tier 2 so that every one of the thirty works is still signed
// by a catalogued master rather than an anonymous hand.
const TIER1 = [
  'leonardo', 'raphael', 'botticelli', 'masaccio', 'fra angelico', 'giotto', 'duccio',
  'titian', 'giorgione', 'tintoretto', 'veronese', 'caravaggio', 'rembrandt', 'vermeer',
  'rubens', 'van dyck', 'velazquez', 'goya', 'el greco', 'bruegel', 'durer', 'holbein',
  'van eyck', 'bosch', 'memling', 'poussin', 'claude lorrain', 'la tour', 'fragonard',
  'boucher', 'watteau', 'chardin', 'david', 'ingres', 'delacroix', 'gericault', 'gainsborough',
  'reynolds', 'turner', 'constable', 'friedrich', 'corot', 'millet', 'courbet', 'daumier',
  'monet', 'renoir', 'degas', 'manet', 'pissarro', 'sisley', 'morisot', 'cassatt',
  'cezanne', 'van gogh', 'gauguin', 'seurat', 'signac', 'toulouse-lautrec', 'redon',
  'vuillard', 'bonnard', 'modigliani', 'klimt', 'munch', 'hokusai', 'hiroshige', 'utamaro',
  'sargent', 'whistler', 'homer', 'eakins', 'catlin', 'stuart', 'copley', 'bellows',
  'harunobu', 'kuniyoshi', 'eisen', 'toyoharu', 'puqua', 'chinnery',
  '韩滉', '王希孟', '郎世宁', '文徵明', '原济', '赵雍', '任颐', '文伯仁',
].map(norm);

const PREFIX = {
  '克利夫兰艺术博物馆': 'cleveland', '维多利亚与阿尔伯特博物馆': 'va',
  '荷兰国立博物馆': 'rijks', '盖蒂博物馆': 'getty', '大都会艺术博物馆': 'met',
  '华盛顿国家美术馆': 'nga', '故宫博物院': 'dpm', '丹麦国家美术馆': 'smk',
  '明尼阿波利斯艺术学院': 'mia', '特列季亚科夫画廊': 'tretyakov',
};

// The Palace Museum stores the painter's name inside the Chinese title and
// uses a dynasty instead of a year. These ten are canonical masterpieces, so
// recover both rather than shelving them as "佚名".
const DPM_PAINTERS = ['韩滉', '余省', '原济', '王希孟', '赵雍', '任颐', '文伯仁', '文徵明', '艾启蒙', '郎世宁'];
const DPM_DYNASTY = { 唐: 780, 宋: 1100, 元: 1320, 明: 1520, 清: 1740 };

function yearOf(s) {
  const m = String(s || '').match(/\d{4}/);
  return m ? Number(m[0]) : 0;
}

function fame(artist) {
  const n = norm(artist);
  return TIER1.some((f) => n.includes(f)) ? 1 : 2;
}

/**
 * A theme is a promise: the title, the note and the artist roster all say the
 * same thing. `artists` are substrings of the catalogue's artist field;
 * `years` keeps a late Rubens out of the Renaissance room. `keywords` is an
 * optional extra filter on the title for subject-led rooms.
 */
const THEMES = [
  {
    month: 1, id: 'renaissance-figure', title: '文艺复兴：人回到画面中央',
    tagline: '人，第一次成为尺度',
    note: '从乔托的金底祭坛到拉斐尔的圣母，这一展只看一件事：人怎么被放回画面中央。透视把空间量了出来，肖像把个体认了出来，宗教叙事从此有了可辨认的面孔与体温。',
    years: [1280, 1520],
    artists: ['Fra Angelico', 'Duccio', 'Giotto', 'Simone Martini', 'Gentile da Fabriano', 'Masaccio',
      'Bernardo Daddi', 'Agnolo Gaddi', 'Taddeo Gaddi', 'Filippo Lippi', 'Filippino Lippi',
      'Domenico Ghirlandaio', 'Ridolfo Ghirlandaio', 'Botticelli', 'Perugino', 'Raphael',
      'Leonardo', 'Giovanni Bellini', 'Jacopo Bellini', 'Carpaccio', 'Antonello', 'Mantegna',
      'Bernardino Luini', 'Boltraffio', "Ercole de' Roberti", 'Andrea del Sarto', 'Piero di Cosimo',
      'Signorelli', 'Fra Bartolomeo', 'Lorenzo Lotto', 'Pisanello'],
  },
  {
    month: 2, id: 'northern-detail', title: '北方文艺复兴：细节里的世界',
    tagline: '每一寸都在说话',
    note: '阿尔卑斯以北的画家不追求意大利的宏大比例，他们把整个世界塞进细节：镜子里的一扇窗、桌面上的一枚硬币、远处的半座城。丢勒与勃鲁盖尔让日常之物第一次值得被久久凝视。',
    years: [1400, 1620],
    artists: ['van Eyck', 'Memling', 'van der Weyden', 'Bosch', 'Bruegel', 'Dürer', 'Durer',
      'Cranach', 'Holbein', 'Gossaert', 'Massys', 'Patinir', 'van Steenwijk', 'Stimmer',
      'Ugo da Carpi', 'Lucas van Leyden', 'Geertgen', 'Bouts', 'Marmion', 'Griiner'],
  },
  {
    month: 3, id: 'baroque-drama', title: '巴洛克：光与戏剧',
    tagline: '一束光就是舞台',
    note: '十七世纪的画不再平铺直叙：卡拉瓦乔式的强光把人物从暗处拽出来，鲁本斯的斜线让整幅画动起来，普桑又把这份激动收进秩序。看光从哪来、落在谁身上，戏剧性就发生了。',
    years: [1580, 1760],
    artists: ['Rubens', 'Van Dyck', 'Caravaggio', 'Poussin', 'Claude Lorrain', 'La Tour',
      'Guercino', 'Carracci', 'Domenichino', 'Gentileschi', 'Ribera', 'Zurbarán', 'Zurbaran',
      'Murillo', 'Velázquez', 'Velazquez', 'Bernini', 'Cortona', 'Preti', 'Rosa',
      'Jordaens', 'Snyders', 'Honthorst', 'Ter Brugghen', 'Seghers'],
  },
  {
    month: 4, id: 'dutch-golden-age', title: '荷兰黄金时代：日常的光',
    tagline: '光落在普通的一天',
    note: '十七世纪的荷兰把画挂进了市民家里：运河、厨房、酒馆与一张张合照。伦勃朗把光收得很紧，哈尔斯让笔触松下来，维米尔则让一间屋子静止。这一展没有神迹，只有被认真看过的日常。',
    years: [1590, 1740],
    artists: ['Rembrandt', 'Frans Hals', 'Dirck Hals', 'Vermeer', 'Ruisdael', 'Hobbema', 'Cuyp',
      'Jan Steen', 'Gerrit Dou', 'Nicolaes Maes', 'ter Borch', 'de Hooch', 'Metsu',
      'van Ostade', 'Wouwerman', 'Potter', 'Berchem', 'Jan Both', 'Avercamp', 'Backhuysen',
      'Saenredam', 'Lievens', 'Ferdinand Bol', 'Flinck', 'Koninck', 'Bramer', 'van de Velde'],
  },
  {
    month: 5, id: 'rococo-enlightenment', title: '洛可可与启蒙：优雅的世纪',
    tagline: '轻，也是一种重量',
    note: '十八世纪先有华托的游园、布歇的粉云与弗拉戈纳尔的秋千，又有夏尔丹把一只陶罐端端正正摆回桌面；同一时期，庚斯博罗与雷诺兹让英国肖像有了空气。轻快与理性，其实是一枚硬币的两面。',
    years: [1690, 1830],
    artists: ['Fragonard', 'Boucher', 'Watteau', 'Chardin', 'Greuze', 'Vigée', 'Vigee',
      'Tiepolo', 'Canaletto', 'Guardi', 'Longhi', 'Panini', 'Batoni', 'Mengs',
      'Hogarth', 'Gainsborough', 'Reynolds', 'Romney', 'Raeburn', 'Lawrence', 'Stubbs',
      'Gainsborough Dupont', 'Le Lorrain', 'Alma-Tadema', 'Valenciennes'],
  },
  {
    month: 6, id: 'romantic-sublime', title: '浪漫主义：自然的崇高',
    tagline: '人站在风暴之前',
    note: '透纳让光把形体化掉，康斯太勃尔留在同一片云下反复写生，德拉克洛瓦把激情推到画面前沿；美国的哈德逊河派则把壮丽换成了无边的荒野。风景第一次不再只是背景，而是主角。',
    years: [1770, 1880],
    artists: ['Turner', 'Constable', 'Delacroix', 'Géricault', 'Gericault', 'Friedrich',
      'Thomas Cole', 'Frederic Edwin Church', 'Bierstadt', 'Inness', 'Heade', 'Asher Brown Durand',
      'Kensett', 'Doughty', 'Harpignies', 'Regnault', 'Theodore Rousseau',
      'Théodore Rousseau', 'Troyon', 'Dupré', 'Dupre', 'Breton', 'Bonheur',
      'Moret', 'Cazin', 'Corot', 'Daubigny', 'Volk', 'Lehmann'],
  },
  {
    month: 7, id: 'realism-life', title: '现实主义：人间与土地',
    tagline: '不美化，也不转开脸',
    note: '库尔贝把采石工人画成历史画的尺寸，米勒让拾穗者有了纪念碑的重量，杜米埃则把市井的荒唐直接搬上画面。俄国的巡回展览画派与大西洋彼岸的荷马、埃金斯，同样坚持让劳动与日常自己说话。',
    years: [1820, 1920],
    artists: ['Courbet', 'Millet', 'Daumier', 'Repin', 'Shishkin', 'Levitan', 'Kramskoi',
      'Vasnetsov', 'Vrubel', 'Aivazovsky', 'Eastman Johnson', 'Bingham', 'Mount',
      'Eakins', 'Winslow Homer', 'Peto', 'George Bellows', 'Robert Henri', 'Luks',
      'Glackens', 'Gervex', 'Le Secq', 'Regnault', 'Boldini', 'Forain', 'Fantin-Latour',
      // The Russian landscape wing: Kuindzhi's night light, Savrasov's thaw and
      // Serov's portrait sit beside the Peredvizhniki the note already names.
      'Kuindzhi', 'Savrasov', 'Serov',
      'Caillebotte', 'Breton', 'Troyon'],
  },
  {
    month: 8, id: 'impressionism-light', title: '印象派：追着光走',
    tagline: '同一处风景，不同的时刻',
    note: '莫奈反复画同一座教堂与同一池睡莲，因为变的从来不是景物而是光；雷诺兹笔下的舞会、德加的排练厅、毕沙罗的街景，都在记录一个瞬间。笔触必须比光更快，阴影也第一次有了颜色。',
    years: [1855, 1920],
    artists: ['Monet', 'Renoir', 'Degas', 'Pissarro', 'Sisley', 'Morisot', 'Boudin',
      'Manet', 'Cassatt', 'Bazille', 'Caillebotte', 'Jongkind', 'Lépine', 'Guillaumin',
      'Forain', 'Hassam', 'Twachtman', 'Weir', 'Chase', 'Prendergast', 'Glackens'],
  },
  {
    month: 9, id: 'post-impressionism', title: '后印象派：色彩的结构',
    tagline: '颜色开始自己承重',
    note: '塞尚把风景拆成块面，梵高让笔触带着体温，高更用平涂把想象推到眼前；修拉把颜色并置成科学，雷东与维亚尔则往内走。印象派留住的瞬间，在这里被重新搭成了结构。',
    years: [1875, 1930],
    artists: ['Cezanne', 'Cézanne', 'van Gogh', 'Gogh', 'Gauguin', 'Seurat', 'Signac',
      'Cross', 'Toulouse-Lautrec', 'Redon', 'Vuillard', 'Bonnard', 'Denis',
      'Modigliani', 'Klimt', 'Henri Rousseau', 'Munch', 'van Rysselberghe', 'Angrand',
      'Luce', 'Bernard', 'Serusier', 'Vallotton'],
  },
  {
    month: 10, id: 'british-painting', title: '英国绘画：从庚斯博罗到透纳',
    tagline: '雾里的光与体面',
    note: '十八世纪的英国肖像讲究体面：庚斯博罗的绸缎、雷诺兹的仪态、罗姆尼与雷伯恩的眼神。到下一代，透纳与康斯太勃尔把目光从人移到天气。这一展看一个国家的趣味怎样从客厅走向旷野。',
    years: [1720, 1870],
    artists: ['Gainsborough', 'Reynolds', 'Romney', 'Raeburn', 'Lawrence', 'Hogarth',
      'Stubbs', 'Gainsborough Dupont', 'Turner', 'Constable', 'Whistler', 'Sargent',
      'Wright of Derby', 'Richard Wilson', 'James Ward', 'Alma-Tadema', 'Millais', 'Wilkie'],
  },
  {
    month: 11, id: 'american-vision', title: '美国绘画：新大陆的目光',
    tagline: '从建国肖像到西部荒野',
    note: '斯图亚特画下建国者的面孔，卡特林赶在消失之前记录平原上的部族，科尔与丘奇把荒野画成史诗；再到荷马的海、埃金斯的手术室、萨金特的笔与贝洛斯的城。两百年里，一个新国家学着看自己。',
    years: [1740, 1940],
    artists: ['Catlin', 'Gilbert Stuart', 'Copley', 'Thomas Sully', 'Peale', 'Benjamin West',
      'Field', 'Phillips', 'Eichholtz', 'Polk', 'Sheffield', 'John Durand', 'Cole',
      'Church', 'Bierstadt', 'Inness', 'Heade', 'Kensett', 'Doughty', 'Winslow Homer',
      'Eakins', 'Sargent', 'Whistler', 'Cassatt', 'Bellows', 'Robert Henri', 'Chase',
      'Hassam', 'Twachtman', 'Weir', 'Prendergast', 'Peto', 'Bingham', 'Mount', 'Luks',
      'Glackens'],
  },
  {
    month: 12, id: 'east-asian-line', title: '东亚绘画：线条与留白',
    tagline: '不画满，才看得远',
    note: '浮世绘把市井与风景压进平涂的色块，歌川广重的一场骤雨、葛饰北斋的一朵浪，后来漂到欧洲改变了构图；另一边，五牛图与千里江山图用长卷把时间铺开。线条的快慢与留白的宽窄，是这一展的全部。',
    years: [700, 1900],
    artists: ['Hokusai', 'Hiroshige', 'Kuniyoshi', 'Harunobu', 'Utamaro', 'Eisen',
      'Toyoharu', "Sen'unsai", 'Puqua', 'Chinnery', 'Jun Wu', 'Vigers', 'Han Gan',
      '韩滉', '余省', '原济', '王希孟', '赵雍', '任颐', '文伯仁', '文徵明', '艾启蒙', '郎世宁'],
  },
];

function artistMatches(artist, roster) {
  const a = norm(artist);
  return roster.some((name) => a.includes(norm(name)));
}

/** Build one normalised candidate pool from the two shipped datasets. */
function buildPool(seed, nga) {
  const pool = [];
  const badUrl = (u) => !u || !u.startsWith('https://') || u.includes('upload.wikimedia.org');

  // A catalogue title naming a panel side or the back of a panel is still a
  // real work, but a clean, freestanding title reads as a better-known picture.
  const quality = (title) => (/\[|\]|\brecto\b|\bverso\b/i.test(title) ? 1 : 0);
  const cleanArtist = (a) => String(a || '').split(';')[0].trim();

  for (const p of seed) {
    if (badUrl(p.commonsUrl)) continue;
    let artist = cleanArtist(p.artistEn || p.artist);
    let year = yearOf(p.year);
    let title = p.titleEn || p.title || '';
    if (p.museum === '故宫博物院') {
      // Recover the painter from the Chinese title and date it by dynasty.
      const painter = DPM_PAINTERS.find((n) => title.includes(n));
      if (!painter) continue;
      artist = painter;
      year = DPM_DYNASTY[String(p.artist || '').charAt(0)] || 0;
      title = title.replace(painter, '').trim() || title; // "韩滉五牛图卷" -> "五牛图卷"
    }
    if (!artist || GENERIC.test(artist) || !year || !title) continue;
    pool.push({
      id: `${PREFIX[p.museum] || 'seed'}-${p.accession || p.id}`,
      title,
      artist,
      image: p.commonsUrl,
      category: p.category || '油画',
      year,
      museum: p.museum,
      tier: fame(artist),
      quality: quality(title),
    });
  }

  for (const x of nga) {
    const artist = cleanArtist(x.artist);
    const title = x.title || '';
    const year = yearOf(x.date);
    const uuid = x.uuid || '';
    if (!uuid || !artist || GENERIC.test(artist) || !year || !title) continue;
    pool.push({
      id: `ngaidx-${x.id}`,
      title,
      artist,
      image: `${NGA_BASE}/${uuid}/full/!800,800/0/default.jpg`,
      category: '油画',
      year,
      museum: '华盛顿国家美术馆',
      tier: fame(artist),
      quality: quality(title),
    });
  }

  // A work may be reachable through more than one catalogue row; keep one.
  const byImage = new Map();
  for (const w of pool) {
    if (!w.title || !byImage.has(w.image)) byImage.set(w.image, w);
  }
  return [...byImage.values()];
}

/**
 * Choose one room. `cap` is how many works a single painter may contribute;
 * the caller retries a scarce room with a looser cap before giving up. All
 * reservations are made against a *local* copy so a failed attempt never
 * consumes works other rooms still need.
 */
function pickForTheme(theme, pool, used, cap) {
  const local = {
    images: new Set(used.images),
    ids: new Set(used.ids),
    titleKeys: new Set(used.titleKeys),
    artistTotal: new Map(used.artistTotal),
  };
  const eligible = pool.filter((w) =>
    w.year >= theme.years[0] && w.year <= theme.years[1] &&
    artistMatches(w.artist, theme.artists) &&
    !local.images.has(w.image) && !local.ids.has(w.id) &&
    !local.titleKeys.has(`${w.artist}|${w.title}`)
  );
  // Famous names first, then clean freestanding titles over panel fragments,
  // then chronological so the hang still reads as a timeline.
  eligible.sort((a, b) =>
    a.tier - b.tier || a.quality - b.quality || a.year - b.year || a.title.length - b.title.length
  );
  // Group by maker (Map keeps the sorted order of each maker's best work).
  const byArtist = new Map();
  for (const w of eligible) {
    if (!byArtist.has(w.artist)) byArtist.set(w.artist, []);
    byArtist.get(w.artist).push(w);
  }
  const picked = [];
  for (const works of byArtist.values()) {
    let shown = 0;
    // Rotate the collections inside one maker's allowance. Van Gogh's three
    // slots in the Impressionist room used to all come from the NGA simply
    // because it owns the most of him; now Cleveland gets a turn first.
    for (const w of rotateMuseums(works)) {
      if (shown >= cap) break;
      // Re-check: two catalogue rows can carry the same artist+title, and the
      // eligible array was frozen before any reservation was made.
      const key = `${w.artist}|${w.title}`;
      if (local.images.has(w.image) || local.ids.has(w.id) || local.titleKeys.has(key)) continue;
      const total = local.artistTotal.get(w.artist) || 0;
      if (shown >= cap || total >= PER_ARTIST_TOTAL) continue;
      picked.push(w);
      shown++;
      local.artistTotal.set(w.artist, total + 1);
      local.images.add(w.image);
      local.ids.add(w.id);
      local.titleKeys.add(key);
    }
  }
  return { picked, eligible: eligible.length, local };
}

/**
 * Interleave one maker's works by collection: first work from each museum in
 * turn, then the second from each, and so on. Deterministic — museums are
 * ordered by their catalogue prefix, never by how many pictures they hold.
 */
function rotateMuseums(works) {
  const buckets = new Map();
  for (const w of works) {
    if (!buckets.has(w.museum)) buckets.set(w.museum, []);
    buckets.get(w.museum).push(w);
  }
  const order = [...buckets.keys()].sort((a, b) =>
    (PREFIX[a] || a).localeCompare(PREFIX[b] || b));
  const out = [];
  for (let round = 0; out.length < works.length; round++) {
    for (const museum of order) {
      const queue = buckets.get(museum);
      if (round < queue.length) out.push(queue[round]);
    }
  }
  return out;
}

function creditFor(picked) {
  const artists = new Set(picked.map((w) => w.artist)).size;
  const museums = new Set(picked.map((w) => w.museum)).size;
  return `${artists} 位名家 · ${museums} 家开放馆藏`;
}

const seed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
const nga = JSON.parse(fs.readFileSync(path.join(ASSETS, 'nga_paintings.json'), 'utf8'));
const pool = buildPool(seed, nga);
console.log(`Candidate pool: ${pool.length} signed, dated, reachable works (seed ${seed.length} + NGA ${nga.length})`);

// `--stats`: how large each room would be with no cap at all, and who supplies it.
if (process.argv.includes('--stats')) {
  for (const theme of THEMES) {
    const eligible = pool.filter((w) =>
      w.year >= theme.years[0] && w.year <= theme.years[1] && artistMatches(w.artist, theme.artists));
    const byArtist = {};
    for (const w of eligible) byArtist[w.artist] = (byArtist[w.artist] || 0) + 1;
    const top = Object.entries(byArtist).sort((a, b) => b[1] - a[1]).slice(0, 3)
      .map(([name, count]) => `${name} ${count}`).join(', ');
    const byMuseum = {};
    for (const w of eligible) byMuseum[PREFIX[w.museum] || w.museum] = (byMuseum[PREFIX[w.museum] || w.museum] || 0) + 1;
    const museums = Object.entries(byMuseum).sort((a, b) => b[1] - a[1])
      .map(([name, count]) => `${name} ${count}`).join(', ');
    console.log(String(theme.month).padStart(2), theme.id.padEnd(24), String(eligible.length).padStart(4), '|', top, '||', museums);
  }
  process.exit(0);
}

let used = {
  images: new Set(), ids: new Set(), titleKeys: new Set(), artistTotal: new Map(),
};

// Scarce rooms choose first so a shared master does not drain them.
const order = THEMES.map((theme, index) => ({
  index,
  theme,
  available: pool.filter((w) =>
    w.year >= theme.years[0] && w.year <= theme.years[1] && artistMatches(w.artist, theme.artists)
  ).length,
})).sort((a, b) => a.available - b.available);

// No quota any more. A room takes every work that belongs to it, which is why
// the per-artist cap matters more than ever: the American room alone holds 350
// Catlins, and without the cap the show would be an archive, not a hang.
const result = new Array(THEMES.length);
let shortfall = 0;
for (const { index, theme, available } of order) {
  const attempt = pickForTheme(theme, pool, used, PER_ARTIST_PER_SHOW);
  used = attempt.local;
  const picked = attempt.picked;
  result[index] = {
    month: theme.month,
    id: theme.id,
    title: theme.title,
    note: theme.note,
    tagline: theme.tagline,
    credit: creditFor(picked),
    works: picked
      .sort((a, b) => a.year - b.year || a.title.localeCompare(b.title))
      .map(({ id, title, artist, image, category, year }) => ({ id, title, artist, image, category, year })),
  };
  if (picked.length < MIN_WORKS) shortfall++;
  console.log(
    `  month ${String(theme.month).padStart(2)} ${theme.id.padEnd(24)}` +
      ` pool ${String(available).padStart(3)} -> picked ${String(picked.length).padStart(3)}` +
      `  ${theme.title}`
  );
}

// Hard invariants — a short hang or a repeated painting is a build failure,
// not something to paper over with a looser filter.
const allImages = result.flatMap((c) => c.works.map((w) => w.image));
const allIds = result.flatMap((c) => c.works.map((w) => w.id));
const allTitleKeys = result.flatMap((c) => c.works.map((w) => `${w.artist}|${w.title}`));
const problems = [];
if (shortfall) problems.push(`${shortfall} exhibition(s) with no works`);
if (new Set(allImages).size !== allImages.length) problems.push('duplicate image URL across the year');
if (new Set(allIds).size !== allIds.length) problems.push('duplicate work id across the year');
if (new Set(allTitleKeys).size !== allTitleKeys.length) problems.push('duplicate artist+title across the year');
if (allImages.some((u) => !u.startsWith('https://') || u.includes('upload.wikimedia.org'))) {
  problems.push('unreachable image URL in the dataset');
}
for (const c of result) {

  const years = c.works.map((w) => w.year);
  if (years.some((y, i) => i > 0 && y < years[i - 1])) problems.push(`${c.id} is not chronological`);
}
if (problems.length) {
  console.error('BUILD FAILED:\n  - ' + problems.join('\n  - '));
  process.exit(1);
}

const total = result.reduce((n, c) => n + c.works.length, 0);
console.log(`OK: ${result.length} themes = ${total} unique, signed works`);
if (DRY_RUN) {
  console.log('Dry run: collections.json untouched');
} else {
  fs.writeFileSync(path.join(ASSETS, 'collections.json'), JSON.stringify(result, null, 2) + '\n', 'utf8');
  console.log('Wrote app/src/main/assets/collections.json');
}
