// P1 batch 4 — the last 6 NGA duplicate slots retired for 6 Tretyakov paintings.
// Only NGA painters with a second work in the year are touched; after this batch the
// "same painter still present" pool of NGA duplicate slots is exhausted.

const TRETYAKOV = '特列季亚科夫画廊';
const DEPT = '馆藏';

const WANDERERS = {
  name: '巡回展览画派',
  note: '1870 年成立的“巡回者”把画从宫廷搬到街市：俄国的雪、伏尔加河、农民和圣像，都进了油画。',
};
const SYMBOLISM = {
  name: '象征主义',
  note: '梦、神话与音乐压过实物：颜色开始代表情绪，人物更像一段旋律而不是一个人。',
};
const REALISM = {
  name: '现实主义',
  note: '画眼前正在发生的：劳动、贫民、石匠，以及不肯美化的天空。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: '布面油画',
  size: o.size,
  museum: TRETYAKOV,
  department: DEPT,
  accession: o.accession,
  category: '油画',
  commonsUrl: o.url,
  imageWidth: o.w,
  imageHeight: o.h,
  imageBytes: 0,
  movement: o.movement.name,
  movementNote: o.movement.note,
  description: o.description,
});

export const SWAPS = [
  { id: 205, o: work({ // 莫奈《Rouen Cathedral》— Monet keeps four other works
    title: '不期而至',
    titleEn: 'They Did Not Expect Him',
    artist: '伊利亚·列宾', artistEn: 'Ilya Repin', year: '1884',
    accession: '8415', size: '167.5 × 160.5 cm', w: 2048, h: 1954,
    url: 'https://cdn.tretyakov.ru/mytretyakov/25/c59b7bf7c82738c43f903d555ed3080b/c3bb578937b2f73315a7ebab091189b4.jpg',
    movement: WANDERERS,
    description: '《不期而至》是伊利亚·列宾的布面油画，1884 年，属巡回展览画派，现藏特列季亚科夫画廊。\n\n门开着，一个穿深褐粗呢外套的男人站在门口，帽子捏在手里，脸被风吹得又黑又瘦——他从流放地回来了。女仆扶着门框，还没想好要不要让开。房间中央，穿黑衣的妇人从椅子上半站起来，一只手撑住椅背；桌边的女孩抬起头，男孩坐在钢琴前，嘴里还含着什么。墙上挂着一排相片和一幅画，地板被门外的光切成长条。列宾没有画拥抱：他把重逢停在“认出”之前的一秒，每个人都在原地僵住。同一题材他在 1888 年又画过一版。',
  }) },
  { id: 225, o: work({ // 卡萨特《Little Girl in a Blue Armchair》— Cassatt keeps The Boating Party
    title: '无名女郎',
    titleEn: 'Portrait of an Unknown Woman',
    artist: '伊万·克拉姆斯柯依', artistEn: 'Ivan Kramskoy', year: '1883',
    accession: '8396', size: '102.3 × 76.1 cm', w: 2048, h: 1538,
    url: 'https://cdn.tretyakov.ru/mytretyakov/24/c7fff3e7d394a9e47ea1a9904ded8f1c/52c30579545fc922b186d7758c414277.jpg',
    movement: WANDERERS,
    description: '《无名女郎》是伊万·克拉姆斯柯依的布面油画，1883 年，属巡回展览画派，现藏特列季亚科夫画廊。\n\n她坐在敞篷马车的皮座上，穿一件深蓝丝绒外套，毛领和毛袖口压着冬日的冷光，头上是深色小帽，插一根白色长羽；蓝色缎带从帽檐垂到肩，手腕上一只金镯。她直视画外，下巴微抬，既像在等人，也像刚把谁打量完。背景是彼得堡的雪街：粉色的楼、结霜的窗、远处一辆马车。克拉姆斯柯依不给出她的名字——一百多年过去，这仍是俄国最有名的“不知道是谁”。',
  }) },
  { id: 357, o: work({ // 莫迪利亚尼《Girl in a Green Blouse》— Modigliani keeps two other works
    title: '女贵族莫洛佐娃',
    titleEn: 'Boyarina Morozova',
    artist: '瓦西里·苏里科夫', artistEn: 'Vasily Surikov', year: '1887',
    accession: '8452', size: '587.5 × 304 cm', w: 2048, h: 1038,
    url: 'https://cdn.tretyakov.ru/mytretyakov/25/1dddf9b2d260c44e5fc0d9b6054cd08b/ca7dd180ad2600537a6e75ca951a8a23.jpg',
    movement: WANDERERS,
    description: '《女贵族莫洛佐娃》是瓦西里·苏里科夫的布面油画，1887 年，属巡回展览画派，现藏特列季亚科夫画廊。\n\n雪地上一条宽橇，莫洛佐娃裹在黑色皮袍里，戴着铁链，右手举起两根手指——旧礼仪派坚持的“两指划十字”。她脸白得像雪，眼睛烧着火。橇子四周全是人：穿羊皮袄的少年跟着跑，戴头巾的妇人合掌，商人咬住嘴唇，教堂执事在胸前划十字；右边一个戴铁链的“圣愚”坐在雪里，只穿一件破衬衣，把两条腿伸出来。背景是结霜的屋顶、洋葱头圆顶、一排金色的圣像。苏里科夫把一场 17 世纪的宗教分裂画成一条正在移动的街。',
  }) },
  { id: 305, o: work({ // 萨金特《Street in Venice》— Sargent keeps Nonchaloir
    title: '三勇士',
    titleEn: 'The Bogatyrs',
    artist: '维克托·瓦斯涅佐夫', artistEn: 'Viktor Vasnetsov', year: '1881–1898',
    accession: '8392', size: '446 × 295.3 cm', w: 2048, h: 1353,
    url: 'https://cdn.tretyakov.ru/mytretyakov/23/b40e04f6dff49cf59e3e747216de5b40/a403ccc886b1e2f8e1fc606b7931d983.jpg',
    movement: WANDERERS,
    description: '《三勇士》是维克托·瓦斯涅佐夫的布面油画，1881–1898 年，属巡回展览画派，现藏特列季亚科夫画廊。\n\n三位壮士骑马并排站在荒原的坡上：左边的伊利亚·穆罗梅茨须发皆白，握长矛，骑一匹鬃毛几乎拖到地的白马；中间的多布雷尼亚·尼基季奇把一只手搭在额上向远处望，黑马低着头，鞍旁挂一把剑；右边的阿廖沙·波波维奇背着弓，红褐马上挂着箭袋。脚下是春天刚抽出的麦田，远处是黑森林和起伏的丘陵，天上堆着灰白的云，几只鸟在盘旋。瓦斯涅佐夫为这幅画工作了十七年——他要的不是三个人，是俄国在自己门口站岗的样子。',
  }) },
  { id: 104, o: work({ // 维米尔《A Lady Writing》— Vermeer keeps Woman Holding a Balance
    title: '天鹅公主',
    titleEn: 'The Swan Princess',
    artist: '米哈伊尔·弗鲁贝尔', artistEn: 'Mikhail Vrubel', year: '1900',
    accession: '8395', size: '93.5 × 142.5 cm', w: 1338, h: 2048,
    url: 'https://cdn.tretyakov.ru/mytretyakov/25/b97d738c3a3ff91e6d73d69c8386383b/41c4795428468761adab610a98852391.jpg',
    movement: SYMBOLISM,
    description: '《天鹅公主》是米哈伊尔·弗鲁贝尔的布面油画，1900 年，属象征主义，现藏特列季亚科夫画廊。\n\n她回过身，头上一顶镶满宝石的冠，珠串从冠沿垂下来，遮住额和鬓；白纱从肩上散开，化成两扇巨大的羽毛，把画面从中间撑满。脸是冷的，眼睛却亮，像刚唱完一句还留在耳边。背景是深蓝的水和天，左上方一座暗红色的塔楼，最后一点粉光落在羽毛的边缘。弗鲁贝尔为马蒙托夫的歌剧做舞台设计，扮演天鹅公主的正是他的妻子娜杰日达·扎贝拉；他把舞台上的那个人留在了画布上。',
  }) },
  { id: 291, o: work({ // 科尔《Sunrise in the Catskills》— Cole keeps The Return
    title: '莫斯科的食肆',
    titleEn: 'Moscow Tavern',
    artist: '鲍里斯·库斯托季耶夫', artistEn: 'Boris Kustodiev', year: '1916',
    accession: '8470', size: '128.5 × 99 cm', w: 2048, h: 1558,
    url: 'https://cdn.tretyakov.ru/mytretyakov/26/ae98ff33c0976a2e52548184824cd409/610c6331d68ca8eedf1ecaad0033aaa0.jpg',
    movement: REALISM,
    description: '《莫斯科的食肆》是鲍里斯·库斯托季耶夫的布面油画，1916 年，属现实主义，现藏特列季亚科夫画廊。\n\n整间屋子先是一面红墙：墙里挖出两个拱，一个通向里屋，一个做成货架，架上排着粉彩的瓷壶、茶炊和盘子。桌边坐满留胡子的商人，个个穿深蓝长外套，一个正读报纸，一个端着茶杯，一个把手指搭在桌布上。左边伙计穿白围裙，双手各提一只茶壶，从桌间穿过去；右边一个客人索性躺靠在窗边的长凳上，礼帽还戴着。桌布是白的，滚着红边，地板缝里透出光；椅子底下蹲着一只猫。库斯托季耶夫把莫斯科画成一间不肯暗下来的屋子。',
  }) },
];
