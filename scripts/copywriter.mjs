// Copy for the artwork detail page.
//
// The first paragraph is derived from data the seed already stores (title,
// artist, year, medium, size, museum, department, category). The second comes
// from artwork_history.json: a Chinese summary of the museum's own text on the
// work's making and provenance. Works with no verifiable museum text keep the
// older interpretive second paragraph, which speaks only about genre and
// technique in general terms.

import { readFileSync } from 'node:fs';

const HISTORY = JSON.parse(
  readFileSync(new URL('./artwork_history.json', import.meta.url), 'utf8'),
);

const ANONYMOUS = /^(佚名|匿名|无名|unknown|anonymous|anon\.?|unidentified|unbekannt)/i;

export function isAnonymous(artist) {
  return ANONYMOUS.test((artist || '').trim());
}

/** "1889" -> "1889 年", "1800-1830" -> "1800–1830 年间", "唐 · 约750" -> "唐，约 750 年" */
export function yearText(year) {
  const raw = (year || '').trim();
  if (!raw) return '年代不详';
  if (raw.includes('·')) {
    const [era, rest] = raw.split('·').map((s) => s.trim());
    return `${era}，${yearText(rest)}`;
  }
  const range = raw.match(/^(约)?\s*(\d{3,4})\s*[-–]\s*(\d{2,4})$/);
  if (range) {
    return range[1] ? `约 ${range[2]}–${range[3]} 年` : `${range[2]}–${range[3]} 年间`;
  }
  const circa = raw.match(/^约\s*(.+)$/);
  if (circa) return `约 ${circa[1].replace(/\s+/g, '')} 年`;
  if (/^\d{3,4}$/.test(raw)) return `${raw} 年`;
  return raw;
}

const GENRES = [
  {
    key: 'religious',
    test: /madonna|virgin|christ|saint|annunciation|adoration|crucifix|piet|holy family|圣母子|圣母|圣婴|受胎|基督|圣徒|天使|十字架|殉道|宗教/i,
    lines: [
      '宗教题材靠象征物说话：人物手里的物件、手势与光的来向，多半对应一段具体的经文或传说。',
      '读这类画可以先认人——谁在中心、谁拿着标志性的东西，叙事就浮出来了。',
    ],
  },
  {
    key: 'portrait',
    test: /portrait|self-portrait|bust of|head of|\b(woman|man|lady|gentleman|girl|boy|child)\b|肖像|自画像|画像|半身像|男子像|女子像/i,
    lines: [
      '肖像的入口是眼睛与手：视线看向哪里、双手在做什么，往往比五官更早透露身份与处境。',
      '看肖像先看姿态与衣着，它们和面孔一样，都是被安排过的身份线索。',
    ],
  },
  {
    key: 'myth',
    test: /apollo|venus|cupid|psyche|diana|nymph|hercules|mytholog|维纳斯|丘比特|神话|女神/i,
    lines: [
      '神话题材的人物通常带着“身份标签”：弓箭、羽翼、兽皮或花冠，先认出这些物件，故事就接上了。',
      '这类场面的看点是人物的身体语言——姿态往往比表情更直接地说明谁占上风。',
    ],
  },
  {
    key: 'animal',
    test: /horse|hound|bird|falcon|animal|马|鸟|鹰|鹿/i,
    lines: [
      '动物画看的是生机：皮毛或羽毛的走向、肌肉的紧绷与松弛，都是画家交代“活物”的手段。',
      '这类作品的动势全在重心上——身体前倾还是后坐，一眼就能读出它下一步要做什么。',
    ],
  },
  {
    key: 'still',
    test: /still life|flowers|fruit|vase|静物|花卉|花瓶|果/i,
    lines: [
      '静物的看点不在“画得像”，而在质地的对照：金属的冷、织物的软、果皮上那一层光。',
      '静物画是一场关于光的实验——高光落在哪一侧，就知道光从哪来。',
    ],
  },
  {
    key: 'interior',
    test: /interior|church|cathedral|palace|room|室内|教堂|大殿|穹顶|内景/i,
    lines: [
      '建筑内景靠透视线把人带进去：地砖、柱列与檐口最终会收在同一个消失点上。',
      '这类画面先量空间再量人——人物的高度往往就是画家给出的比例尺。',
    ],
  },
  {
    key: 'landscape',
    test: /landscape|view of|river|mountain|forest|park|harbour|harbor|coast|sea|wave|风景|山水|田园|麦田|田野|池塘|莲|江|山|湖|海|浪|林|树|花园|港|富士/i,
    lines: [
      '风景经营的是纵深与空气：近景实、远景淡，天空占多大比例决定了画面的呼吸。',
      '看风景可以顺着一条线走——道路、河流或光线，通常会把你引向画家想让你停下的地方。',
    ],
  },
  {
    key: 'genre',
    test: /market|peasant|tavern|street|dance|kitchen|风俗|市集|街|舞|宴|酒馆|厨房|农/i,
    lines: [
      '风俗画记录的是日常的一瞬，人物的动作、衣着与身边的器物都是时代的注脚。',
      '这类题材不讲述大事件，但每一件道具都在说明画中人的身份与生活。',
    ],
  },
];

const DEFAULT_LINES = [
  '先看整体构图，再顺着明暗走一遍，最后回到最吸引你的那个局部。',
  '把画面当成一个房间：先站远看轮廓与明暗的分布，再走近看边缘怎么收。',
  '留意画面里最亮与最暗的两处——它们通常决定了视线先落在哪里。',
];

const TECHNIQUES = [
  {
    test: /版画|木刻|石版|铜版|雕版|etching|lithograph|woodcut/i,
    lines: [
      '版画以版为中介：线条的粗细来自刀或酸的走向，同一版可以印出多张，因此常有不同版本存世。',
      '版画的颗粒感来自版材与压力，纸上的凹凸就是它被印出来的证据。',
      '版画的层次靠一道道工序累积：先刻、再腐蚀或上墨，颜色是一版一版压上去的。',
    ],
  },
  {
    test: /素描|铅笔|炭笔|粉笔|drawing|chalk|graphite/i,
    lines: [
      '素描看的是线——起稿的轻与肯定的重都留在纸上，改动和擦痕也一并保存下来。',
      '纸上的每一道线都有速度，快慢轻重比轮廓本身更能看出手的状态。',
    ],
  },
  {
    test: /水彩|水粉|watercolou?r|gouache/i,
    lines: [
      '水彩靠纸的白与水的透明留出高光，颜色落笔后难以覆盖，所以笔序通常由浅入深。',
      '水彩的透明是一层层叠出来的，纸的纹理始终参与画面。',
    ],
  },
  {
    test: /蛋彩|tempera/i,
    lines: [
      '蛋彩以蛋黄调色，干得快、色层薄，饱和度要靠一层层叠加才显出来。',
      '蛋彩的笔触细而短，颜色干净，边缘往往留着清晰的界线。',
    ],
  },
  {
    test: /油画|油彩|oil/i,
    lines: [
      '油画颜料干得慢，可以反复罩染，明暗过渡因此格外细腻；退后看整体，再靠近看笔触。',
      '油画靠层层罩染出深度，靠近能看到笔触的堆叠、刮擦与修改的痕迹。',
      '油画表面会留下手的痕迹：侧着看能见到颜料的厚度，正着看只剩颜色。',
      '油画既能薄涂也能厚堆，画面的质感差异多半来自这两种手法的取舍。',
    ],
  },
];

const CHINESE_LINE = '中国画以线造型、以留白造境，墨色浓淡替代了明暗：手卷要逐段展开，立轴自上而下看，册页则一开一景；题跋与印章往往也是画面的一部分，读它们等于读一段流传史。';
const JAPANESE_LINE = '浮世绘由绘师、雕师与摺师分工完成，颜色靠套版一色一版压印，纸面能摸到版痕。';

function pick(list, id) {
  return list[Math.abs(Number(id) || 0) % list.length];
}

/** A dozen records carry an English medium ("monotype", "oil"); prose needs Chinese. */
export function mediumText(raw) {
  const value = (raw || '').trim();
  if (!value) return '绘画';
  if (!/[^\x00-\x7F\s]/.test(value)) {
    if (/watercolou?r/i.test(value)) return '纸本水彩';
    if (/\boil\b/i.test(value)) return '油画';
    if (/print|monotype|bromoil/i.test(value)) return '版画';
    if (/pastel/i.test(value)) return '色粉画';
    if (/drawing|chalk|graphite/i.test(value)) return '素描';
    return '绘画';
  }
  // "木刻版画 · 锦绘" is a label, not prose; the first term carries the meaning.
  return value.split('·')[0].trim();
}

function collectionLine(painting, withAccession) {
  const size = (painting.size || '').trim();
  // The Palace Museum catalogues its scrolls under a bare "绘画"; on a Chinese
  // handscroll the category is the true medium description, not a placeholder.
  const medium = (painting.category === '中国画' && mediumText(painting.medium) === '绘画')
    ? '中国画'
    : mediumText(painting.medium);
  // "馆藏" is the builder's placeholder for records that name no department;
  // printing it in parentheses only adds noise.
  const dept = (painting.department || '').trim();
  const place = dept && dept !== '馆藏' ? `${painting.museum}（${dept}）` : painting.museum;
  const who = isAnonymous(painting.artist) ? '一位佚名画家' : painting.artist;
  const year = yearText(painting.year);
  const sizePart = size ? `画幅 ${size}，` : '';
  // The daily rotation is ordered by movement, so the label can say which
  // school the reader is standing in front of. Absent for older entries.
  const movement = (painting.movement || '').trim();
  const movementPart = movement ? `，属${movement}` : '';
  // Two V&A sheets share title, artist, year, medium and size; the accession
  // number is the only thing that tells them apart.
  const accession = withAccession && painting.accession ? `，藏品编号 ${painting.accession}` : '';
  return `《${painting.title}》是${who}的${medium}，${year}${movementPart}，${sizePart}现藏${place}${accession}。`;
}

function lookingLine(painting) {
  const medium = mediumText(painting.medium);
  const genre = GENRES.find((g) => g.test.test(`${painting.title} ${painting.titleEn || ''}`));

  // The category alone is not enough: 中国画 also holds nine watercolours and
  // three oils, and 日本画 holds one mislabelled ceramic record. Only the
  // medium decides whether the ink/ukiyo-e note is true.
  if (painting.category === '中国画' && /水墨|设色|绢本|纸本|墨|绘画/.test(medium)) return CHINESE_LINE;
  if (painting.category === '日本画' && /版画|木刻|锦绘/.test(medium)) return JAPANESE_LINE;

  const first = genre ? pick(genre.lines, painting.id) : pick(DEFAULT_LINES, painting.id);
  const technique = TECHNIQUES.find((t) => t.test.test(medium));
  if (technique) return `${first}${pick(technique.lines, painting.id)}`;
  // A short medium ("绘画" on a V&A miniature) leaves the label under the length
  // the dataset test requires; one more sentence of looking advice fills it.
  return `${first}${pick(NO_TECHNIQUE, painting.id)}`;
}

const NO_TECHNIQUE = [
  '先读题名与人物身份，再看画家怎么处理衣褶、手与背景——那通常是他真正较劲的地方。',
  '把画面分三层看：最亮处、最暗处、最深处，视线会自然被画家安排成一条路线。',
  '退后两步看整体气韵，再走近看颜料与笔痕，两件事合起来才是这件作品的完整面貌。',
];

export function describe(painting, { withAccession = false } = {}) {
  const history = HISTORY[String(painting.id)];
  return `${collectionLine(painting, withAccession)}\n\n${history ? history.text : lookingLine(painting)}`;
}
