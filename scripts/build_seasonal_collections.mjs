// Build the twelve monthly exhibitions as *seasonal* hangs: one subject per
// month that follows the same calendar as the daily painting (snow in January,
// gardens in March, harvest in August, nativities in December). Every room
// mixes works a general reader knows with works only a specialist would — the
// famous tier is capped so it can never crowd out the obscure one.
//
// Everything is offline and deterministic. The pool is everything the app
// already ships: all bundled museum indexes (scripts/catalog.mjs) plus the
// daily seed. Only works signed by a named painter with a dated year are
// eligible; titles keep the language of their catalogue.
//
// Image hosts are probed once (cached in scripts/_probe_cache.json) so a wall
// whose CDN is down at build time is not hung with black frames.
//
// Usage: node scripts/build_seasonal_collections.mjs [--dry-run|--stats]

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { loadCatalog } from './catalog.mjs';

const DRY_RUN = process.argv.includes('--dry-run');
const STATS = process.argv.includes('--stats');
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const PROBE_CACHE = path.join(ROOT, 'scripts/_probe_cache.json');

const CAP_PER_SHOW = 36;        // a hang, not an archive
const PER_ARTIST_PER_SHOW = 2;  // no one-man rooms
const FAMOUS_TARGET = 20;       // of CAP_PER_SHOW, at most this many household names …
const OBSCURE_MIN = 12;         // … and at least this many lesser-known works when the pool has them
const LATEST_YEAR = 1965;       // the rooms end where the daily catalogue's canon does

const norm = (s) => (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();

// "American 19th Century", "after Rubens", "Style of ..." are not names.
const GENERIC =
  /unknown|anonymous|佚名|^(american|french|italian|dutch|flemish|german|british|english|spanish|netherlandish|florentine|venetian|sienese|russian|chinese|japanese|tuscan|dalmatian|umbrian|lombard|emilian|roman|rhenish)\b|\bcentury\b|\bafter\b|follower|workshop|studio of|copy after|manner of|attributed to|circle of|imitator|possibly by|^style of|assistant of|and studio|with additions|\bmaster\b|meister|associate of|pupil of|probably by|\bprobable\b|\band workshop\b/i;

// Tier 1 = the names a general reader recognises.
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
  'sargent', 'whistler', 'winslow homer', 'eakins', 'catlin', 'gilbert stuart', 'copley', 'bellows',
  'harunobu', 'kuniyoshi', 'eisen', 'hals', 'ruisdael', 'jan steen', 'ter borch', 'gerrit dou',
  'aivazovsky', 'repin', 'surikov', 'levitan', 'shishkin', 'kuindzhi', 'kramskoy', 'serov',
  '韩滉', '王希孟', '郎世宁', '文徵明', '原济', '赵雍', '任颐', '董其昌', '仇英', '沈周', '文伯仁',
].map(norm);

const MUSEUM_PREFIX = {
  '克利夫兰艺术博物馆': 'cleveland', '维多利亚与阿尔伯特博物馆': 'va', '荷兰国立博物馆': 'rijks',
  '盖蒂博物馆': 'getty', '大都会艺术博物馆': 'met', '华盛顿国家美术馆': 'nga', '故宫博物院': 'dpm',
  '丹麦国立美术馆': 'smk', '丹麦国家美术馆': 'smk', '明尼阿波利斯艺术学院': 'mia',
  '特列季亚科夫画廊': 'tretyakov', '耶鲁大学美术馆 / 英国艺术中心': 'yale',
  '瑞典国立博物馆': 'nationalmuseum', '施泰德美术馆': 'staedel', '普希金造型艺术博物馆': 'pushkin',
  '卢浮宫博物馆': 'louvre', '伦敦国家美术馆': 'ngl', '惠特尼美国艺术博物馆': 'whitney',
  '巴伐利亚州立绘画收藏馆': 'pinakothek', '史密森尼艺术博物馆': 'si',
};

/**
 * A theme is a promise: title, note and the works all say the same thing.
 * `re` matches the catalogue title, `zh` the Chinese title (故宫), `not` keeps
 * neighbours' subjects out of the room.
 */
const NAMES_NORTH = /durer|holbein|cranach|bruegel|brueghel|massys|gossaert|van orley|patinir|memling|weyden|christus|van eyck|bosch|scorel|heemskerck|bril|savery|momper|grimmer|bouts|cleve/;
const NAMES_POST = /cezanne|van gogh|gauguin|seurat|signac|cross|toulouse-lautrec|bonnard|vuillard|redon|munch|ensor|klimt|schiele|hodler|segantini|modigliani|rousseau|picasso|braque|matisse|derain|vlaminck|marquet|camoin|dufy|friesz|kirchner|heckel|pechstein|schmidt-rottluff|kandinsky|macke|marc|jawlensky|klee|feininger|mondrian|popova|larionov|goncharova|malevich|tatlin|toorop|van doesburg|balla|severini|carr|boccioni|sironi/;
const NAMES_VENETIAN = new RegExp('bellini|giorgione|titian|tiziano|veronese|tintoretto|bassano|carpaccio|lotto|bordone|savoldo|palma|mazzolino|mansueti|basaiti|cima');
const NAMES_DUTCH = new RegExp('avercamp|van breen|van de velde|van goyen|van der neer|van ostade|beerstraaten|calraet|cuyp|potter|ruisdael|hobbema|koninck|wouwerman|both|berchem|dujardin|wijnants|backhuysen|de vlieger|maes|codde|brekelenkam|netscher|schalcken|miereveld|lievens|van musscher|steen|de hooch|ter borch|gerrit dou|rembrandt|vermeer|hals|de heem|peeters|van der ast|floris van dijck|pieter claesz|willaerts|de witte|fabritius|sorgh|sweerts|moucheron|coques');
const THEMES = [
  { month: 1, id: 'proto-renaissance', title: '黎明：十四世纪的意大利', tagline: '圣像第一次有了重量',
    from: 1250, to: 1405,
    not: /crucifi|entombment|mourning/i,
    note: '一百年里，意大利画家把金色底子上的圣像换成了有体积、有阴影、会侧过脸的人。乔托让圣母坐在真实的椅子上，杜乔让天使排成一圈斜线，锡耶纳的洛伦泽蒂画出一座城最平常的一天。文艺复兴不是忽然开始的，它先在十四世纪的墙上站稳。' },
  { month: 2, id: 'early-renaissance', title: '透视：十五世纪的意大利与尼德兰', tagline: '空间被算出来了',
    from: 1400, to: 1505,
    artistNot: /durer|dürer|holbein|cranach|altdorfer|baldung|grien|beham|coninxloo|cranach|niederländisch|süddeutsch/i,
    not: /annunciation/i,
    note: '十五世纪做了两件事：意大利人用透视把空间算成一个可以走进去的房间，尼德兰人用油彩把镜面、瓷砖和地毯上的每一根线都画清楚。一边是数学，一边是耐心；两边都在回答同一个问题——人站在哪里，世界就怎样展开。' },
  { month: 3, id: 'high-renaissance', title: '盛期：1500 年前后的罗马与佛罗伦萨', tagline: '完美是一种平衡',
    from: 1495, to: 1535,
    artistNot: /durer|dürer|holbein|cranach|bruegel|brueghel|massys|gossaert|van orley|coninxloo|david|memling|weyden|christus|patinir|bosch|scorel|altdorfer|baldung|grien|beham|süddeutsch|deutsch um|bellini|giorgione|titian|carpaccio|cima|lotto|veronese|tintoretto|bassano/,
    note: '短短三十年，文艺复兴把「完美」当成可以达成的目标：构图收成一个稳定的三角，人体比例量到指节，光线像从画面外照进来。达·芬奇、米开朗基罗、拉斐尔各自给出了一个答案，答案不同，但都以「不多不少」为准则。' },
  { month: 4, id: 'venetian', title: '颜色：威尼斯画派', tagline: '不用线，用光',
    from: 1465, to: 1615,
    artist: new RegExp('bellini|giorgione|titian|tiziano|veronese|tintoretto|bassano|carpaccio|lotto|bordone|savoldo|palma|mazzolino|mansueti|basaiti|cima'),
    note: '佛罗伦萨靠素描起稿，威尼斯直接把颜色铺上去。海水把光反到画布上，帆布比木板更能吃住厚重的油彩，于是天空、丝绸和皮肤都变得湿润。提香之后，颜色自己会说话；委罗内塞与丁托列托把它推成一场剧场。' },
  { month: 5, id: 'northern-mannerism', title: '北方：丢勒、勃鲁盖尔与样式主义', tagline: '细节里有另一个世界',
    from: 1490, to: 1610,
    artist: new RegExp('durer|holbein|cranach|bruegel|massys|scorel|heemskerck|spranger|gossaert|van orley|bril|savery|momper|grimmer|coorte|bouts|memling|weyden|van der goes|christus|van eyck|bosch|patinir|brueghel|bronzino|pontormo|parmigianino|rosso|el greco|greco|vasari|angolo'),
    not: /adoration of the kings/i,
    note: '阿尔卑斯山以北，画家把眼睛贴得很近：丢勒记下每一根草，勃鲁盖尔画出一整个村庄的冬天，荷尔拜因把一张脸的皮肤画到能看见毛孔。同一时期意大利的样式主义开始拉长身体、扭动姿态——北方守细节，南方玩比例，两条路都通向下一世纪。' },
  { month: 6, id: 'baroque', title: '剧场：巴洛克的光与暗', tagline: '光从画面外打进来',
    from: 1590, to: 1700,
    not: /still life/i,
    artistNot: new RegExp(NAMES_DUTCH.source + '|saenredam|van vliet|neeffs|van der heyden|de braij|bol|steenwyck|bloemaert|wtenwael|post|van der neer'),
    note: '巴洛克把画变成舞台：一束光从侧上方切进来，人物在明暗之间转身、伸手、回头。卡拉瓦乔让圣人长着乞丐的脸，鲁本斯让肉体像涨潮，委拉斯开兹让空气里也有灰。这一百年不追求平衡，追求「正在发生」。' },
  { month: 7, id: 'dutch-golden-age', title: '日常：荷兰黄金时代', tagline: '一间屋子也值得画',
    from: 1600, to: 1705,
    artist: new RegExp('avercamp|van breen|van de velde|van goyen|van der neer|van ostade|beerstraaten|calraet|cuyp|potter|ruisdael|hobbema|koninck|wouwerman|both|berchem|dujardin|wijnants|backhuysen|de vlieger|maes|codde|brekelenkam|netscher|schalcken|miereveld|lievens|van musscher|steen|de hooch|ter borch|gerrit dou|rembrandt|vermeer|hals|de heem|clara peeters|balthasar van der ast|floris van dijck|pieter claesz|willaerts|van calraet|de witte'),
    note: '荷兰人把画挂进家里，于是画的内容变成了家里的事：倒牛奶的女仆、弹琴的女子、桌上的一杯酒、窗外的一条街。没有神话，没有圣徒，只有光从左边窗户进来，落在一个正在做事的人身上。这是欧洲绘画第一次认真对待「平常」。' },
  { month: 8, id: 'rococo', title: '沙龙：十八世纪的欧洲', tagline: '享乐也有它的语法',
    from: 1700, to: 1790,
    artistNot: /feke|stuart|trumbull|copley|theus|devis|peale|eichholtz|neagle|alexander|ammi phillips|krimmel|dickinson|jane browne/i,
    not: /portrait|self-portrait|mrs\.|mr\.|lady|gentleman|madame|^abbé/i,
    note: '十八世纪的欧洲把画挂进了客厅。华托画一场去不了岛的出游，布歇画粉色的神话，夏尔丹偏要画厨房里的一只锅；乔瓦尼·巴蒂斯塔·提埃波洛把天花板画成天空，卡纳莱托把威尼斯画成明信片，戈雅已经在画贵妇脸上那一点不安。享乐与理性并排挂着，谁也没有赢。' },
  { month: 9, id: 'romanticism', title: '远方：浪漫主义', tagline: '风景开始有情绪',
    from: 1770, to: 1855,
    artistNot: /catlin|stuart|trumbull|copley|feke|theus|devis|peale|eichholtz|neagle|ammi phillips|morse|krimmel|field|healy/i,
    re: /storm|gale|wreck|shipwreck|sea|ocean|moonlight|moonlit|night|ruin|ruins|mountain|alps|glacier|snow|forest|waterfall|torrent|cloud|sunset|sunrise|twilight|dusk|dawn|coast|cliff|desert|wilderness|cataract|avalanche|volcano|dream|vision|grave|churchyard|abbey|castle|lake|fjord|moor|heath|wanderer|pilgrim|solitude|melancholy|tempest|tower|bridge/i,
    not: /portrait|self-portrait|mrs\.|mr\.|lady|gentleman|madonna|virgin|saint/i,
    note: '浪漫主义把风景当成心情：暴风雨、废墟、雪原、月光下的海。人变小了，自然变大了；画家不再站在安全的地方看，而是把自己也画进去——透纳在蒸汽里，弗里德里希在雪地里，戈雅在战争的黑暗里。' },
  { month: 10, id: 'realism', title: '尘土：现实主义', tagline: '把画架搬到田里',
    from: 1835, to: 1885,
    artistNot: /monet|renoir|sisley|pissarro|degas|morisot|cassatt|cezanne|seurat|signac|toulouse-lautrec|catlin|healy|whittredge|richards|twachtman|la farge|bannister|field/i,
    re: /peasant|farmer|laborer|labourer|worker|working|harvest|glean|sower|sowing|stonebreakers|quarry|washerw|laundry|seamstress|miner|factory|workshop|dock|harbour|harbor|market|street|boulevard|café|cafe|inn|tavern|kitchen|at table|supper|dinner|school|village|field|plough|oxen|cattle|cows|sheep|fishing|boat|railway|station|bridge|river|mill|forge|blacksmith|beggar|poor|orphan|hospital|prison|funeral|burial|gust of wind|snow/i,
    not: /portrait|self-portrait|mrs\.|mr\.|lady|gentleman|madonna|virgin|saint/i,
    note: '现实主义拒绝修饰。库尔贝画采石工背上的汗，米勒画三个弯腰拾穗的农妇，马奈让妓女和绅士坐在同一张桌子旁。画里的人不再摆姿势，他们在干活、在走路、在等一场雨停。题材第一次比技法更重要。' },
  { month: 11, id: 'impressionism', title: '追光：印象派的瞬间', tagline: '一小时里的一个瞬间',
    from: 1860, to: 1892,
    artistNot: /van gogh|gauguin|cezanne|seurat|signac|cross|toulouse-lautrec|bonnard|vuillard|redon|munch|courbet|millet|daumier|catlin|healy|whittredge|richards|twachtman|la farge|field|perov|surikov|repin/i,
    not: /still life/i,
    re: /garden|river|seine|pond|water|sea|beach|coast|harbour|harbor|port|boulevard|street|station|bridge|field|meadow|orchard|popp|haystack|poplar|willow|snow|winter|spring|summer|autumn|morning|evening|sunset|sunrise|noon|twilight|light|shadow|boat|oar|regatta|bath|laundry|terrace|balcony|window|interior|dance|ballet|race|cafe|café|fair|jetty|cliff/i,
    not: /portrait|self-portrait|mrs\.|mr\.|lady|still life|dog|cat\b/i,
    note: '印象派把画架搬到户外，也把时间切成一个个小时：同一个干草堆，早晨、正午、傍晚各画一次。轮廓被颜色取代，阴影不再是灰的而是紫的，人物的脸可以模糊。他们画的不是物体，是物体周围的光。' },
  { month: 12, id: 'post-impressionism', title: '之后：后印象派与现代的开端', tagline: '每个人带走一条路',
    from: 1880, to: 1915,
    artist: NAMES_POST,
    anchors: [
      ['seurat', '^bathers at asnieres'], ['cezanne', 'sainte-victoire'],
      ['van gogh', 'sunflowers'], ['van gogh', 'chair'],
      ['seurat', '^the seine seen from la grande jatte'], ['gauguin', 'jealous'],
      ['rousseau', 'surprised'], ['gauguin', 'parau'],
      ['vuillard', 'yellow curtain'], ['toulouse-lautrec', 'rue des moulins'],
      ['toulouse-lautrec', 'marcelle lender'], ['munch', '^in the tavern'],
      ['signac', 'saint-tropez'], ['cezanne', 'bibemus'],
      ['kandinsky', 'kallmunz'], ['picasso', '^motherhood'],
      ['klimt', 'hermine gallia'], ['derain', 'drying of sails'],
      ['vlaminck', 'barges'], ['mondrian', 'young trees'],
      ['bonnard', 'washstand'], ['braque', 'roche-guyon'],
      ['redon', 'pandora'], ['rousseau', 'monkeys'],
      ['picasso', 'vollard'], ['matisse', 'pink studio'],
      ['marc', 'dog lying'], ['matisse', 'gold fish'],
      ['macke', 'blue lake'], ['kirchner', 'fehmarn'],
      ['munch', 'jealousy'], ['popova', 'untitled'],
      ['vuillard', 'repast'], ['cross', 'pink cloud'],
      ['hodler', 'kien'], ['carriere', 'sleep'],
    ],
    note: '印象派之后，路分成了几条：塞尚把风景拆成几何，梵高把颜色推到最响，高更把平坦的色块铺成神话，修拉把光算成公式，劳特累克把夜总会的灯画成一道斜线；再往前，马蒂斯的颜色不再描述物体，毕加索把脸拆成两个角度，康定斯基让形状离开现实。现代绘画的每一种可能，几乎都在这三十五年里试过一次。' },
];
function yearOf(s) {
  const m = String(s || '').match(/\d{4}/);
  return m ? Number(m[0]) : 0;
}

function fame(artist) {
  const n = norm(artist);
  return TIER1.some((f) => n.includes(f)) ? 1 : 2;
}

const quality = (title) => (/\[|\]|\brecto\b|\bverso\b/i.test(title) ? 1 : 0);
const cleanArtist = (a) => String(a || '').split(';')[0].split(' and ')[0].trim();

// One painter, many catalogue spellings: "Rembrandt" and "Rembrandt van Rijn"
// must not both get two walls in the same room.
const ALIAS = new Map(Object.entries({
  'rembrandt van rijn': 'rembrandt', 'rembrandt harmensz. van rijn': 'rembrandt',
  'duccio di buoninsegna': 'duccio',
  'tiziano vecellio': 'titian', 'tiziano': 'titian',
  'paolo veronese (paolo caliari)': 'veronese', 'paolo caliari': 'veronese',
  'jacopo robusti': 'tintoretto', 'jacopo tintoretto': 'tintoretto',
  'lucas cranach d. a.': 'cranach the elder', 'lucas cranach d. Ä.': 'cranach the elder',
  'lucas cranach the elder': 'cranach the elder',
  'lucas cranach d. jung.': 'cranach the younger', 'lucas cranach the younger': 'cranach the younger',
  'hans holbein d. a.': 'holbein the elder', 'hans holbein the elder': 'holbein the elder',
  'hans holbein d. j.': 'holbein the younger', 'hans holbein the younger': 'holbein the younger',
  'jan brueghel d. a.': 'jan brueghel', 'jan brueghel the elder': 'jan brueghel',
  'jean-baptiste-camille corot': 'corot', 'camille corot': 'corot',
  'paul cezanne': 'cezanne', 'paul cézanne': 'cezanne',
  'claude monet': 'monet', 'vincent van gogh': 'van gogh', 'paul gauguin': 'gauguin',
  'edgar degas': 'degas', 'auguste renoir': 'renoir', 'camille pissarro': 'pissarro',
  'alfred sisley': 'sisley', 'berthe morisot': 'morisot', 'georges seurat': 'seurat',
  'henri de toulouse-lautrec': 'toulouse-lautrec',
  'thomas gainsborough': 'gainsborough', 'sir joshua reynolds': 'reynolds',
  'joseph mallord william turner': 'turner', 'j. m. w. turner': 'turner',
  'francisco de goya': 'goya', 'francisco josé de goya y lucientes': 'goya',
  'jean-siméon chardin': 'chardin', 'jean-baptiste siméon chardin': 'chardin', 'jean siméon chardin': 'chardin',
  'antoine watteau': 'watteau', 'jean-antoine watteau': 'watteau',
  'françois boucher': 'boucher', 'jean honoré fragonard': 'fragonard',
  'peter paul rubens': 'rubens', 'anthony van dyck': 'van dyck', 'sir anthony van dyck': 'van dyck',
  'gerrit dou': 'dou', 'gerard ter borch': 'ter borch', 'jan steen': 'steen',
  'jacob van ruisdael': 'ruisdael', 'frans hals': 'hals', 'johannes vermeer': 'vermeer',
  'el greco': 'el greco', 'el greco (domenikos theotokopoulos)': 'el greco',
  'michelangelo merisi da caravaggio': 'caravaggio',
  'andrea mantegna': 'mantegna', 'sandro botticelli': 'botticelli',
  'leonardo da vinci': 'leonardo', 'raffaello sanzio': 'raphael',
  'albrecht durer': 'durer', 'albrecht dürer': 'durer', 'hieronymus bosch': 'bosch',
  'pierre-auguste renoir': 'renoir', 'edvard munch': 'munch',
  'gustave courbet': 'courbet', 'jean-françois millet': 'millet', 'édouard manet': 'manet',
  'edouard manet': 'manet', 'honoré daumier': 'daumier', 'eugène delacroix': 'delacroix',
  'théodore géricault': 'gericault', 'caspar david friedrich': 'friedrich',
  'john constable': 'constable', 'winslow homer': 'homer', 'edward hopper': 'hopper',
  'john singleton copley': 'copley', 'gilbert stuart': 'stuart',
}));

function artistKey(a) {
  const n = norm(a).replace(/\(.*?\)/g, '').replace(/\s+/g, ' ').trim();
  return ALIAS.get(n) || n;
}
// "The Adoration of the Kings" and "Adoration of the Kings" are one painting.
function titleKey(t) {
  return norm(t).replace(/^the /, '').replace(/[^a-z0-9\u4e00-\u9fff]+/g, ' ').trim();
}

/** Build one normalised candidate pool from every bundled index plus the daily seed. */
function buildPool() {
  const pool = [];
  for (const r of loadCatalog()) {
    if (r.src === 'famous') continue;
    const artist = cleanArtist(r.artist);
    const year = yearOf(r.year);
    const title = String(r.title || '').trim();
    // A hang of paintings, not of a panel's back or of last season's biennial.
    if (!artist || GENERIC.test(artist) || !year || !title || !r.image) continue;
    if (year > LATEST_YEAR || /\[(reverse|obverse|verso|recto)\]/i.test(title)) continue;
    if (/süddeutsch|sueddeutsch|deutsch um|niederländisch um|flämisch um/i.test(artist)) continue;
    // The legacy daily rows carry a bare number; re-key them by their museum so
    // the detail screen can name the collection the work actually hangs in.
    const legacy = r.src === 'seed' && MUSEUM_PREFIX[r.museum] && r.accession;
    const id = legacy ? `${MUSEUM_PREFIX[r.museum]}-${r.accession}` : r.id;
    // A movement room is European art history; and the Whitney's twentieth-century
    // American holdings are what the daily feed already covers, not what a school is.
    if (/^(whitney|smk)-/.test(String(id || ''))) continue;
    if (/中国画|日本画|浮世绘/.test(r.category || '')) continue;
    pool.push({
      id, title, artist, image: r.image, category: r.category || '油画', year,
      museum: r.museum, zh: r.titleZh || '', tier: fame(artist), quality: quality(title),
    });
  }
  const seed = JSON.parse(fs.readFileSync(path.join(ASSETS, 'seed_paintings.json'), 'utf8'));
  for (const p of seed) {
    const artist = cleanArtist(p.artistEn || p.artist);
    const year = yearOf(p.year);
    const title = String(p.titleEn || p.title || '').trim();
    if (!artist || GENERIC.test(artist) || !year || !title) continue;
    const prefix = MUSEUM_PREFIX[p.museum] || 'daily';
    if (prefix === 'whitney' || prefix === 'smk') continue;
    if (/中国画|日本画|浮世绘/.test(p.category || '')) continue;
    pool.push({
      id: `${prefix}-${p.accession || p.id}`, title, artist, image: p.commonsUrl,
      category: p.category || '油画', year, museum: p.museum, zh: p.title, tier: fame(artist), quality: quality(title),
    });
  }
  // A work may be reachable through more than one catalogue row; keep one.
  const byImage = new Map();
  for (const w of pool) if (!byImage.has(w.image)) byImage.set(w.image, w);
  return [...byImage.values()];
}

/**
 * A theme is a claim about art history: the years are the era, and an `artist`
 * regex (or a `re`/`zh` on the title) narrows it to one school. A show with
 * both accepts either — a Venetian room wants Bellini by name and any work
 * whose title says Venice.
 */
function matches(theme, w) {
  if (theme.from && w.year < theme.from) return false;
  if (theme.to && w.year > theme.to) return false;
  if (theme.not && theme.not.test(w.title)) return false;
  if (theme.artistNot && theme.artistNot.test(norm(w.artist))) return false;
  const artistHit = theme.artist ? theme.artist.test(norm(w.artist)) : false;
  const titleHit = theme.re ? theme.re.test(w.title) || (theme.zh && theme.zh.test(w.zh || '')) : false;
  if (theme.artist && theme.re) return artistHit || titleHit;
  if (theme.artist) return artistHit;
  if (theme.re) return titleHit;
  return true;
}

const probeCache = fs.existsSync(PROBE_CACHE) ? JSON.parse(fs.readFileSync(PROBE_CACHE, 'utf8')) : {};
let probeDirty = false;
const MAGIC = [[0xff, 0xd8, 0xff], [0x89, 0x50, 0x4e, 0x47], [0x47, 0x49, 0x46, 0x38], [0x42, 0x4d]];
async function probe(url) {
  if (url in probeCache) return probeCache[url];
  let ok = false;
  for (let attempt = 0; attempt < 2 && !ok; attempt++) {
    try {
      const r = await fetch(url, { headers: { 'User-Agent': 'Mozilla/5.0 (daily-masterpiece-dataset/4.0)', Range: 'bytes=0-4095' }, signal: AbortSignal.timeout(40000) });
      if (!r.ok) continue;
      const buf = Buffer.from(await r.arrayBuffer());
      ok = buf.length > 4 && MAGIC.some((m) => m.every((b, i) => buf[i] === b));
    } catch { /* retry */ }
  }
  probeCache[url] = ok; probeDirty = true;
  return ok;
}

async function pool(items, n, fn) {
  const out = new Array(items.length); let next = 0;
  await Promise.all(Array.from({ length: Math.min(n, items.length) }, async () => {
    while (next < items.length) { const i = next++; out[i] = await fn(items[i]); }
  }));
  return out;
}

/**
 * Order a room's candidates. Two rules shape it:
 *  - famous names and lesser-known works are both capped, so neither can
 *    crowd the other out, and a maker contributes at most two works;
 *  - each tier is sampled evenly across the years, so a room with four
 *    centuries of candidates is not filled by its earliest fifty years.
 * Nothing is reserved here — the caller probes images in this order and keeps
 * the first ones that answer.
 */
function orderForTheme(theme, pool, used) {
  const eligible = pool.filter((w) => matches(theme, w) && !used.images.has(w.image) && !used.ids.has(w.id) && !used.titleKeys.has(`${artistKey(w.artist)}|${titleKey(w.title)}`));
  const clean = eligible.filter((w) => w.quality === 0);
  const body = clean.length >= CAP_PER_SHOW * 2 ? clean : eligible;
  const seenTitles = new Set();
  // Two catalogues can hold the same title by the same hand; a room hangs it once.
  const unique = (w) => { const k = `${artistKey(w.artist)}|${titleKey(w.title)}`; if (seenTitles.has(k)) return false; seenTitles.add(k); return true; };
  const byYear = (list) => list.slice().sort((a, b) => a.year - b.year || a.title.localeCompare(b.title));
  // Evenly spaced sample of a year-sorted list, walking on past capped makers.
  const spread = (list, limit, depth = 0) => {
    const sorted = byYear(list); const out = []; const perArtist = new Map();
    const take = (w) => { out.push(w); perArtist.set(artistKey(w.artist), (perArtist.get(artistKey(w.artist)) || 0) + 1); };
    for (let i = 0; i < Math.min(limit, sorted.length); i++) {
      const w = sorted[Math.round((i * (sorted.length - 1)) / Math.max(1, limit - 1))];
      if (out.includes(w) || (perArtist.get(artistKey(w.artist)) || 0) >= PER_ARTIST_PER_SHOW || !unique(w)) continue;
      take(w);
    }
    // Makers capped and duplicate titles leave gaps: space the remainder out too.
    if (out.length < limit && depth < 3) {
      const rest = sorted.filter((w) => !out.includes(w));
      for (const w of spread(rest, limit - out.length, depth + 1)) take(w);
    }
    return out;
  };
  const famous = body.filter((w) => w.tier === 1);
  const obscure = body.filter((w) => w.tier === 2);
  // A room's landmarks are named, not left to the sampling: the pictures a
  // visitor would cross the city to see open the hang.
  const anchors = [];
  for (const [a, t] of (theme.anchors || [])) {
    const hit = body.find((w) => !anchors.includes(w) && new RegExp(a, 'i').test(norm(w.artist)) && new RegExp(t, 'i').test(norm(w.title)));
    if (hit) anchors.push(hit);
  }
  const head = anchors.concat(spread(famous.filter((w) => !anchors.includes(w)), Math.max(0, FAMOUS_TARGET - anchors.length)));
  const ordered = [...head, ...spread(obscure.filter((w) => !anchors.includes(w)), Math.max(OBSCURE_MIN, CAP_PER_SHOW - head.length))];
  // Anything left over, in the same spirit, for hosts that fail the probe.
  return ordered.concat(byYear(eligible).filter((w) => !ordered.includes(w) && unique(w)));
}

// Mirrors Museums.isOpenAccess(): museums whose images are under the museum's
// own copyright never let a room call its holdings "open".
const COPYRIGHT_PREFIXES = ['tretyakov', 'whitney', 'pushkin', 'louvre', 'dpm'];
function creditFor(picked) {
  const artists = new Set(picked.map((w) => artistKey(w.artist))).size;
  const museums = new Set(picked.map((w) => w.museum)).size;
  const open = picked.every((w) => !COPYRIGHT_PREFIXES.some((p) => w.id.startsWith(`${p}-`)));
  return `${artists} 位画家 · ${museums} 家${open ? '开放' : ''}馆藏`;
}

const all = buildPool();
console.log(`Candidate pool: ${all.length} signed, dated works from every bundled index`);

if (STATS) {
  for (const theme of THEMES) {
    const hit = all.filter((w) => matches(theme, w));
    const museums = {};
    for (const w of hit) museums[w.museum] = (museums[w.museum] || 0) + 1;
    console.log(String(theme.month).padStart(2), theme.id.padEnd(14), String(hit.length).padStart(4),
      'famous', String(hit.filter((w) => w.tier === 1).length).padStart(3), JSON.stringify(museums));
  }
  process.exit(0);
}

// `--only=12` re-hangs a single month and leaves the rest of the year as it is:
// next year's rooms can be curated later without disturbing the one on view.
const onlyArg = process.argv.find((a) => a.startsWith('--only='));
const ONLY = onlyArg ? Number(onlyArg.split('=')[1]) : 0;
const previous = ONLY && fs.existsSync(path.join(ASSETS, 'collections.json'))
  ? JSON.parse(fs.readFileSync(path.join(ASSETS, 'collections.json'), 'utf8'))
  : null;

if (process.argv.includes('--pool')) {
  const month = Number(process.argv[process.argv.indexOf('--pool') + 1] || 12);
  const theme = THEMES.find((t) => t.month === month);
  const rows = all.filter((w) => matches(theme, w))
    .sort((a, b) => a.year - b.year)
    .map(({ id, artist, title, year, museum, tier }) => ({ id, artist, title, year, museum, tier }));
  console.log(JSON.stringify(rows, null, 1));
  process.exit(0);
}

let used = { images: new Set(), ids: new Set(), titleKeys: new Set() };
const result = previous ? previous.slice() : new Array(THEMES.length);
if (previous) {
  for (const c of previous) {
    if (c.month === ONLY) continue;
    for (const w of c.works) {
      used.images.add(w.image); used.ids.add(w.id);
      used.titleKeys.add(`${artistKey(w.artist)}|${titleKey(w.title)}`);
    }
  }
}
// Scarce rooms choose first so a shared subject does not drain them.
const order = THEMES.filter((t) => !ONLY || t.month === ONLY)
  .map((theme) => ({ theme, index: THEMES.indexOf(theme), available: all.filter((w) => matches(theme, w)).length }))
  .sort((a, b) => a.available - b.available);

const problems = [];
for (const { index, theme, available } of order) {
  const ordered = orderForTheme(theme, all, used);
  // Probe in the curated order and keep the first images that answer, so a
  // host that is down at build time never hangs a black frame.
  const picked = []; const perArtist = new Map(); let cursor = 0;
  while (picked.length < CAP_PER_SHOW && cursor < ordered.length) {
    const chunk = ordered.slice(cursor, cursor + 24); cursor += 24;
    const answered = await pool(chunk, 6, async (w) => ((await probe(w.image)) ? w : null));
    for (const w of answered) {
      if (!w || picked.length >= CAP_PER_SHOW) continue;
      const shown = perArtist.get(artistKey(w.artist)) || 0;
      if (shown >= PER_ARTIST_PER_SHOW) continue;
      picked.push(w); perArtist.set(artistKey(w.artist), shown + 1);
    }
  }
  for (const w of picked) { used.images.add(w.image); used.ids.add(w.id); used.titleKeys.add(`${artistKey(w.artist)}|${titleKey(w.title)}`); }
  const artists = new Set(picked.map((w) => w.artist));
  if (artists.size < 8) problems.push(`${theme.id}: only ${artists.size} artists`);
  result[index] = {
    month: theme.month, id: theme.id, title: theme.title, note: theme.note, tagline: theme.tagline,
    credit: creditFor(picked),
    works: picked.sort((a, b) => a.year - b.year || a.title.localeCompare(b.title))
      .map(({ id, title, artist, image, category, year }) => ({ id, title, artist, image, category, year })),
  };
  console.log(`  month ${String(theme.month).padStart(2)} ${theme.id.padEnd(14)} pool ${String(available).padStart(4)} -> hung ${String(picked.length).padStart(3)}  ${theme.title}`);
}

// Hard invariants.
const allImages = result.flatMap((c) => c.works.map((w) => w.image));
const allIds = result.flatMap((c) => c.works.map((w) => w.id));
const allTitleKeys = result.flatMap((c) => c.works.map((w) => `${artistKey(w.artist)}|${titleKey(w.title)}`));
if (result.some((c) => c.works.length < 12)) problems.push('a room hangs fewer than 12 works');
if (new Set(allImages).size !== allImages.length) problems.push('duplicate image URL across the year');
if (new Set(allIds).size !== allIds.length) problems.push('duplicate work id across the year');
if (new Set(allTitleKeys).size !== allTitleKeys.length) problems.push('duplicate artist+title across the year');
for (const c of result) {
  const years = c.works.map((w) => w.year);
  if (years.some((y, i) => i > 0 && y < years[i - 1])) problems.push(`${c.id} is not chronological`);
}
if (probeDirty) fs.writeFileSync(PROBE_CACHE, JSON.stringify(probeCache), 'utf8');
if (problems.length) { console.error('BUILD FAILED:\n  - ' + problems.join('\n  - ')); process.exit(1); }

const total = result.reduce((n, c) => n + c.works.length, 0);
console.log(`OK: ${result.length} seasonal shows = ${total} unique, signed works`);
if (DRY_RUN) console.log('Dry run: collections.json untouched');
else { fs.writeFileSync(path.join(ASSETS, 'collections.json'), JSON.stringify(result, null, 2) + '\n', 'utf8'); console.log('Wrote app/src/main/assets/collections.json'); }
