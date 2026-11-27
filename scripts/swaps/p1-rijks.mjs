// P1 batch 5 — 10 NGA "only NGA work of this painter" slots retired for 10 Rijksmuseum
// masterpieces. This is the batch the plan flagged as needing an explicit decision:
// every retiring slot is that painter's only NGA picture, so NGA loses 10 names its
// canon page used to own (each painter survives in another museum's work).

const RIJKS = '荷兰国立博物馆';
const DEPT = '绘画部';

const GOLDEN_AGE = {
  name: '荷兰黄金时代',
  note: '没有宫廷的共和国：市民的房间、真实的空气、克制的神性。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: o.medium || '布面油画',
  size: o.size,
  museum: RIJKS,
  department: DEPT,
  accession: o.accession,
  category: '油画',
  commonsUrl: `https://iiif.micr.io/${o.iiif}/full/max/0/default.jpg`,
  imageWidth: o.w,
  imageHeight: o.h,
  imageBytes: 0,
  movement: GOLDEN_AGE.name,
  movementNote: GOLDEN_AGE.note,
  description: o.description,
});

export const SWAPS = [
  { id: 207, o: work({ // 莫奈《Houses of Parliament》— Monet keeps four other works
    title: '夜巡',
    titleEn: 'The Night Watch',
    artist: '伦勃朗', artistEn: 'Rembrandt van Rijn', year: '1642',
    accession: 'SK-C-5', iiif: 'PJEZO', w: 14645, h: 12158, size: '363 × 438 cm',
    description: '《夜巡》是伦勃朗的布面油画，1642 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n阿姆斯特丹第二区的民兵队正从一道暗门里走出来：上尉弗兰斯·班宁克·科克穿黑衣、斜挎红绶带，副官威廉·范·鲁伊滕伯奇一身金黄，两人并排走在最前；火枪手在装药、击鼓，一个穿浅黄裙的女孩提着一只鸡爪挂在腰边——那是连队的吉祥物。光从左侧切进来，把三个人从黑里挑出来，其余人还留在阴影里。它本来画的是白天的集合，十八世纪清漆变暗，才被叫成《夜巡》；今天博物馆仍用这个名字。',
  }) },
  { id: 209, o: work({ // 雷诺阿《Oarsmen at Chatou》— Renoir keeps two other works
    title: '犹太新娘',
    titleEn: 'Isaac and Rebecca, Known as ‘The Jewish Bride’',
    artist: '伦勃朗', artistEn: 'Rembrandt van Rijn', year: '约1665–1669',
    accession: 'SK-C-216', iiif: 'uRWXq', w: 7620, h: 5542, size: '121.5 × 166.5 cm',
    description: '《犹太新娘》是伦勃朗的布面油画，约 1665–1669 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n男人穿一件金线织的宽袖外套，左手轻轻搭在女人的胸前；女人穿深红的缎裙，领口一串珍珠，手里捏着一枝小花，头微微偏向一边。两人都没有看画外，像刚从一段很长的谈话里停下来。名字来自十九世纪一位收藏家，他以为画的是《圣经》里的以撒与利百加——其实更可能是一对夫妇的双人肖像。伦勃朗在这里把颜料堆到近乎浮雕：红裙、金袖、珍珠上的高光，全用手指和厚涂推出来。',
  }) },
  { id: 180, o: work({ // 米勒《The Bather》— Millet keeps two other works
    title: '倒牛奶的女仆',
    titleEn: 'The Milkmaid',
    artist: '约翰内斯·维米尔', artistEn: 'Johannes Vermeer', year: '约1660',
    accession: 'SK-A-2344', iiif: 'QkOGy', w: 4649, h: 5177, size: '45.5 × 41 cm',
    description: '《倒牛奶的女仆》是约翰内斯·维米尔的布面油画，约 1660 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n窗在左上角，光斜着落在她的额头、肩膀和围裙上。她戴白帽，黄紧身衣，蓝围裙的褶子垂到脚面；左手扶住陶罐，右手稳住罐底，牛奶拉成一条细线落进碗里，碗里已经起了一层白。桌上摆着面包和篮子，墙上挂着藤篮与铜壶，墙角一只脚炉；最下沿一排代尔夫特蓝白瓷砖。维米尔把一间厨房画得像在做一件圣事——所有声音都停了，只剩那条牛奶线。',
  }) },
  { id: 238, o: work({ // 塞尚《Still Life with Apples and Peaches》— Cézanne keeps the Getty portrait
    title: '代尔夫特小街',
    titleEn: 'View of Houses in Delft, Known as ‘The Little Street’',
    artist: '约翰内斯·维米尔', artistEn: 'Johannes Vermeer', year: '约1658',
    accession: 'SK-A-2860', iiif: 'wcmnK', w: 16341, h: 20010, size: '54.3 × 44 cm',
    description: '《代尔夫特小街》是约翰内斯·维米尔的布面油画，约 1658 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n两栋砖房挤在一条窄巷口：右边那栋有绿色的百叶窗、红色的门板，左边一栋的门洞通向后面的院子。一个女人坐在自家门口缝东西，两个孩子在门槛上玩；巷子深处还有两个小人影。地上是碎石铺的路，砖缝里长着草，天空压着灰白的云。维米尔把日常画成几何：墙是横的线，巷子是深的竖，唯一的热色是那扇红门。',
  }) },
  { id: 217, o: work({ // 毕沙罗《Boulevard des Italiens》— Pissarro keeps one other work
    title: '快乐的酒徒',
    titleEn: 'The Merry Drinker',
    artist: '弗兰斯·哈尔斯', artistEn: 'Frans Hals', year: '约1628–1630',
    accession: 'SK-A-135', iiif: 'CgrHr', w: 4639, h: 5551, size: '81 × 66.5 cm',
    description: '《快乐的酒徒》是弗兰斯·哈尔斯的布面油画，约 1628–1630 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n他戴一顶宽檐黑帽，白领子蓬松得像一团云，赭黄的外套松松垮垮；左手举着一只盛白葡萄酒的玻璃杯，右手摊开，掌心朝外，像在说“就这一杯”。脸红，胡子翘着，眼睛半眯，笑意从帽檐底下漏出来。哈尔斯几乎不描边：帽子的轮廓、杯子的高光、领子的褶，全是一笔一笔甩上去的，凑近看是颜料，退后一步人才活过来。',
  }) },
  { id: 221, o: work({ // 西斯莱《Flood at Port-Marly》— Sisley keeps one other work
    title: '快乐的一家',
    titleEn: 'The Merry Family',
    artist: '扬·斯蒂恩', artistEn: 'Jan Steen', year: '1668',
    accession: 'SK-C-229', iiif: 'SbsFC', w: 5876, h: 4619, size: '110.5 × 141 cm',
    description: '《快乐的一家》是扬·斯蒂恩的布面油画，1668 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n三代人挤在一张桌边唱同一支歌：老头坐在扶手椅上，手里举着歌词纸；抱孩子的女人、吹长笛的少年、站在下面的小女孩，全跟着调子走。壁炉上垂着一张纸，上面写着“Soo d’oude songen, soo pypen de jongen”——老人怎么唱，孩子就怎么吹。地上倒扣着锅、滚着酒壶，狗站在桌边等掉下来的东西。斯蒂恩画的不是道德训诫，是一屋子人愿意一起出丑的晚上。',
  }) },
  { id: 242, o: work({ // 高更《Te Pape Nave Nave》— Gauguin keeps one other work
    title: '有瀑布的风景',
    titleEn: 'Landscape with Waterfall',
    artist: '雅各布·范·雷斯达尔', artistEn: 'Jacob van Ruisdael', year: '约1668–1670',
    accession: 'SK-C-210', iiif: 'PDbGh', w: 6068, h: 4379, size: '142.5 × 196 cm',
    description: '《有瀑布的风景》是雅各布·范·雷斯达尔的布面油画，约 1668–1670 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n水从岩石间跌下来，撞成一片白，再顺着坡流走；左侧一根枯白的桦树干横过画面，像一道被雷劈开的括号。中景是密不透风的树，深绿里夹着赭黄，树冠把天压得很低；右边一块巨石上还留着苔。远处天光从云缝里漏下来，照亮一小片平原。雷斯达尔把“野”画得很安静：没有人物，只有水声和树影。',
  }) },
  { id: 264, o: work({ // 雷东《Pandora》— Redon keeps one other work
    title: '冬季滑冰',
    titleEn: 'Winter Landscape with Ice Skaters',
    artist: '亨德里克·阿弗坎普', artistEn: 'Hendrick Avercamp', year: '约1608', medium: '木板油画',
    accession: 'SK-A-1718', iiif: 'aXnzA', w: 6337, h: 3674, size: '77.3 × 131.9 cm',
    description: '《冬季滑冰》是亨德里克·阿弗坎普的木板油画，约 1608 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n一条冻住的河从画面中间穿过去，上面全是人：有人滑得稳，有人四脚朝天，有人推着雪橇，有人牵着孩子；一个男孩在放风筝，线一直拉到天上。左岸是盖着雪的村子，教堂的绿塔尖露出来，右岸几栋农舍冒着烟。阿弗坎普把几百个小人画进同一片灰白的天光里，远看是一张地图，近看每一格都在发生小事。',
  }) },
  { id: 361, o: work({ // 基尔希纳《Two Girls under an Umbrella》— Kirchner keeps one other work
    title: '求爱对话（父亲的告诫）',
    titleEn: 'Gallant Conversation, Known as ‘The Paternal Admonition’',
    artist: '赫拉德·特博尔赫', artistEn: 'Gerard ter Borch', year: '约1654–1655',
    accession: 'SK-A-404', iiif: 'RxOuM', w: 4647, h: 4510, size: '70 × 72.5 cm',
    description: '《求爱对话（父亲的告诫）》是赫拉德·特博尔赫的布面油画，约 1654–1655 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n一个女人背对我们站着，白缎裙的每一道折都反着光；她左边是铺红布的桌子和一本摊开的书。中间一位戴黑头巾的年长妇人坐着，低着头；右边一个年轻男人翘着腿坐在椅子上，帽子搁在膝上，手抬起来像在说话。墙角一条狗，门半掩着。十九世纪它被读成“父亲在训诫女儿”， 二十世纪的读者更愿意相信这是一场交易前的讨价还价——特博尔赫什么也没说，只把三个人的沉默摆好。',
  }) },
  { id: 310, o: work({ // 贝洛斯《Both Members of This Club》— Bellows keeps one other work
    title: '炮击',
    titleEn: 'The Cannon Shot',
    artist: '威廉·范·德·维尔德二世', artistEn: 'Willem van de Velde (II)', year: '约1680',
    accession: 'SK-C-244', iiif: 'GnNNF', w: 4591, h: 5395, size: '80.5 × 67 cm',
    description: '《炮击》是威廉·范·德·维尔德的布面油画，约 1680 年，属荷兰黄金时代，现藏荷兰国立博物馆（绘画部）。\n\n一艘荷兰战舰侧对着我们，炮口刚响过：白烟从船腰喷出来，滚成一团，把半个船身裹住。帆是松的，垂在桅杆上，海面平得像镜子，船影一直拖到前景；左下和右下各有一条小艇，几个人在划。天空是淡蓝的，只有烟在动。范·德·维尔德把一发炮响画成了静止的一刻——声音过去了，烟还停在空气里。',
  }) },
];
