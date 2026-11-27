// P1 batch 1 — 12 NGA duplicate slots retired for 12 real SMK paintings.
// Slot ids refer to the *old* seed rows; every one of them is a NGA painting
// whose painter keeps at least one other work in the year.

const SMK = '丹麦国立美术馆';
const DEPT = '绘画部';

const GOLDEN_AGE = {
  name: '丹麦黄金时代',
  note: '约 1800–1850 年的哥本哈根：学院训练、北欧的斜光与市民日常，被后人称作丹麦绘画的黄金时代。',
};
const DANISH_REALISM = {
  name: '丹麦现实主义',
  note: '1870–1905 年的丹麦：斯卡恩的渔村、日德兰的农舍、意大利山城的阳光——把眼前的日子画准，就是他们的纲领。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: '布面油画',
  size: '',
  museum: SMK,
  department: DEPT,
  accession: o.accession,
  category: '油画',
  commonsUrl: `${o.iiif}/full/!800,800/0/default.jpg`,
  imageWidth: o.w,
  imageHeight: o.h,
  imageBytes: 0,
  movement: o.movement.name,
  movementNote: o.movement.note,
  description: o.description,
});

export const SWAPS = [
  { id: 289, o: work({ // 科尔《Voyage of Life: Childhood》— Cole keeps 3
    title: '学院的人体写生课',
    titleEn: 'The Life Class at the Royal Danish Academy',
    artist: '威廉·本茨', artistEn: 'Wilhelm Bendz', year: '1826',
    accession: 'KMS54', iiif: 'https://iip.smk.dk/iiif/jp2/hd76s515h_kms54.tif.jp2', w: 14204, h: 9808,
    movement: GOLDEN_AGE,
    description: '《学院的人体写生课》是威廉·本茨的布面油画，1826 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n昏暗的写生教室里，一名裸体男模特站在高台上，顶光把他的肩和腿照得发亮；二十几个学生围着画架低头起稿，前排的人只露出后脑与纸角。左侧墙上钉着解剖图与石膏，模特脚边摆着一只骷髅。画面中央，一个人正爬上梯子修剪悬在屋顶的油灯——本茨把上课的日常画成了伦勃朗式的暗调剧场，那盏灯就是画面唯一的太阳。',
  }) },
  { id: 103, o: work({ // 维米尔《Girl with the Red Hat》— Vermeer keeps 2
    title: '雕塑家的工作室',
    titleEn: 'A Sculptor Working from the Living Model in His Studio',
    artist: '威廉·本茨', artistEn: 'Wilhelm Bendz', year: '1827',
    accession: 'KMS62', iiif: 'https://iip.smk.dk/iiif/jp2/k3569765z_KMS62.tif.reconstructed.tif.jp2', w: 4152, h: 5126,
    movement: GOLDEN_AGE,
    description: '《雕塑家的工作室》是威廉·本茨的布面油画，1827 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n午后的光从窗口斜切进来，落在模特绷紧的胸腹上：他半裸站着，一手握拳抬起，像在出拳，又像在量一个看不见的体块。雕塑家穿墨绿外套，站在转台边抬手比划比例，脚边是未完成的泥稿和一只趴在篮子里的猫。左侧整面墙堆着石膏像——躯干、胸像、浮雕——一直码到天花板，像这间工作室的图书馆。',
  }) },
  { id: 99, o: work({ // 伦勃朗《Lucretia》— Rembrandt keeps the 1659 self-portrait
    title: '囚室里的莱奥诺拉·克里斯蒂娜',
    titleEn: 'Leonora Christina in Prison',
    artist: '克里斯蒂安·扎尔特曼', artistEn: 'Kristian Zahrtmann', year: '1870',
    accession: 'KMS4313', iiif: 'https://iip.smk.dk/iiif/jp2/7d278w98c_KMS4313.TIF.reconstructed.tif.jp2', w: 6657, h: 7333,
    movement: DANISH_REALISM,
    description: '《囚室里的莱奥诺拉·克里斯蒂娜》是克里斯蒂安·扎尔特曼的布面油画，1870 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n她坐在铺干草的木板床沿，一身粉橙色缎裙、长发披散，手垂在膝上，眼睛直直看向画外，既不哀求也不愤怒。几步之外的桌旁，看守们就着酒壶玩牌、低声说话，一个女佣端着碗站在门口，仿佛牢房里的一切与她无关。石墙只刷了一层惨白，唯一的暖色就是那条裙子：扎尔特曼让贵族的尊严与看守的日常并置在同一间屋子里，谁也没有压低声音。',
  }) },
  { id: 211, o: work({ // 雷诺阿《The Dancer》— Renoir keeps Oarsmen at Chatou
    title: '约伯与他的三位朋友',
    titleEn: 'Job and His Friends',
    artist: '克里斯蒂安·扎尔特曼', artistEn: 'Kristian Zahrtmann', year: '1887',
    accession: 'KMS1661', iiif: 'https://iip.smk.dk/iiif/jp2/x059cb557_KMSKMS1661.tif.reconstructed.tif.jp2', w: 4134, h: 2563,
    movement: DANISH_REALISM,
    description: '《约伯与他的三位朋友》是克里斯蒂安·扎尔特曼的布面油画，1887 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n约伯赤身躺在灰堆与草屑上，皮肤溃烂成一片片赭红的疮；一位朋友从背后托着他，另外两人一个抱头、一个垂首，谁也不说话。背景是玫瑰色的黎明和几根惨白的柱子，像一座被烧过的城。前景一只黑陶壶横在地上——扎尔特曼把圣经里的苦难搬进了丹麦农舍：没有神迹，只有三个不肯走的人。',
  }) },
  { id: 129, o: work({ // 雷诺兹《Lady Caroline Howard》— Reynolds keeps Lady Delmé
    title: '奇维塔丹蒂诺的阳光上午',
    titleEn: "Sunny Morning in Civita d'Antino",
    artist: '克里斯蒂安·扎尔特曼', artistEn: 'Kristian Zahrtmann', year: '1905',
    accession: 'KMS8274', iiif: 'https://iip.smk.dk/iiif/jp2/1g05ff71k_KMS8274.tif.reconstructed.tif.jp2', w: 7006, h: 5973,
    movement: DANISH_REALISM,
    description: '《奇维塔丹蒂诺的阳光上午》是克里斯蒂安·扎尔特曼的布面油画，1905 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n意大利山城的中午，石墙被晒成蜂蜜色：一个穿深色背心的男人沿着石阶往下走，几个女人和孩子坐在矮墙上晒太阳，谁也不看谁。背后是青绿色的山脊，一层层淡下去；前景的草坡与碎石被光切出明暗。扎尔特曼每年夏天都带学生来这个村子写生，这幅画就是那间露天教室的作业——没有故事，只有光落在墙上的重量。',
  }) },
  { id: 254, o: work({ // 劳特累克《Maxime Dethomas》— Lautrec keeps the Moulin Rouge quadrille
    title: '母亲与孩子',
    titleEn: 'Mother and Child',
    artist: '安娜·安切尔', artistEn: 'Anna Ancher', year: '1888',
    accession: 'KMS9107', iiif: 'https://iip.smk.dk/iiif/jp2/4m90f124b_kms9107.tif.jp2', w: 4565, h: 5667,
    movement: DANISH_REALISM,
    description: '《母亲与孩子》是安娜·安切尔的布面油画，1888 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n母亲穿深蓝黑的长裙，坐在窗边的木椅上给孩子喂奶：婴儿光着身子，只搭一块红布，一只小手攥着她的衣襟。窗玻璃把阳光切成几块淡黄的方格，落在灰蓝的墙上；窗外是暗绿色的原野。安娜·安切尔几乎不画情节，只画光在室内移动的样子——这一间屋子，就是她一生的题材。',
  }) },
  { id: 56, o: work({ // 鲁本斯《Marchesa Brigida Spinola Doria》— Rubens keeps Daniel
    title: '一场葬礼',
    titleEn: 'A Funeral',
    artist: '安娜·安切尔', artistEn: 'Anna Ancher', year: '1891',
    accession: 'KMS1433', iiif: 'https://iip.smk.dk/iiif/jp2/5712mc657_kms1433.tif.jp2', w: 12592, h: 10388,
    movement: DANISH_REALISM,
    description: '《一场葬礼》是安娜·安切尔的布面油画，1891 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n低矮的粉墙房间里，棺木盖满常春藤与花圈，牧师戴着白色轮状领站在棺后，一屋子人穿黑衣挤在右边：蒙黑纱的妇人、抱孩子的母亲、几个看不清脸的男人。左边窗前站着一个背对我们的白发老人，两手交握——他是唯一没有面向棺木的人。安切尔把送葬画成一间屋子里的静：没有哭喊，只有窗光、花圈和一片沉下去的黑。',
  }) },
  { id: 40, o: work({ // 贝利尼《Madonna and Child》— Bellini keeps Feast of the Gods
    title: '把救生艇拖过沙丘',
    titleEn: 'The Lifeboat Being Hauled Through the Dunes',
    artist: '米凯尔·安切尔', artistEn: 'Michael Ancher', year: '1883',
    accession: 'KMS1222', iiif: 'https://iip.smk.dk/iiif/jp2/6q182p434_KMS1222.tif.reconstructed.tif.jp2', w: 4483, h: 3450,
    movement: DANISH_REALISM,
    description: '《把救生艇拖过沙丘》是米凯尔·安切尔的布面油画，1883 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n斯卡恩的雪后沙丘上，几十个渔民正把一条木壳救生艇推向海边：黄褐色的油布衣、宽檐帽、齐膝的海靴，绳子勒在肩上，脚陷进雪里。远处海面灰蓝，一艘船在浪里倾斜。安切尔把一场救援画成一条斜向的队列——没有英雄姿态，只有一队人同时在用力。',
  }) },
  { id: 127, o: work({ // 庚斯博罗《Mountain Landscape with Bridge》— Gainsborough keeps Mrs Sheridan
    title: '木匠把棺材送来给死去的孩子',
    titleEn: 'The Village Carpenter Bringing the Coffin to the Dead Child',
    artist: '克里斯滕·达尔斯高', artistEn: 'Christen Dalsgaard', year: '1857',
    accession: 'kms1340', iiif: 'https://iip.smk.dk/iiif/jp2/9k41zj693_kms1340.tif.jp2', w: 11622, h: 8049,
    movement: DANISH_REALISM,
    description: '《木匠把棺材送来给死去的孩子》是克里斯滕·达尔斯高的布面油画，1857 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n农舍的低檐下，木匠提着帽子站在门口，灰白头发，话还没说出口；开门的年轻人握着门闩，侧身让他进来。屋里，母亲伏在椅背上，脸埋进白头巾，肩膀塌下去——她连头都没有抬。五斗柜上摆着照片和奶壶，右边床沿盖着白布，那就是孩子。达尔斯高把一件最日常的丧事画得极安静：没有哭声，只有门开着的那一道光。',
  }) },
  { id: 156, o: work({ // 透纳《Venice: Dogana and San Giorgio》— Turner keeps Keelmen
    title: '播种者',
    titleEn: 'The Sower',
    artist: '弗雷德里克·维尔梅伦', artistEn: 'Frederik Vermehren', year: '1859',
    accession: 'KMS753', iiif: 'https://iip.smk.dk/iiif/jp2/d504rp406_KMSKMS753.tif.reconstructed.tif.jp2', w: 4209, h: 3569,
    movement: DANISH_REALISM,
    description: '《播种者》是弗雷德里克·维尔梅伦的布面油画，1859 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n翻过的黑土一直铺到天边，播种者迈开大步，斜挎的布袋贴着胸口，一只手伸进去抓种；一条黑狗紧跟着他，影子拖在垄沟上。远处一匹马拉着犁，两个人扶着；左边地平线上是教堂尖顶和几间红屋顶的房子。傍晚的天是淡粉色。维尔梅伦没让播种者看向我们——他只顾着把这一把种子撒出去。',
  }) },
  { id: 308, o: work({ // 哈萨姆《Poppies, Isles of Shoals》— Hassam keeps Allies Day
    title: '从山毛榉树干间眺望峡湾',
    titleEn: 'View Through Beech Trunks over a Fjord',
    artist: 'P.C. 斯科夫高', artistEn: 'P. C. Skovgaard', year: '1850–1859',
    accession: 'kms4278', iiif: 'https://iip.smk.dk/iiif/jp2/qj72pb409_kms4278.tif.jp2', w: 5906, h: 3758,
    movement: GOLDEN_AGE,
    description: '《从山毛榉树干间眺望峡湾》是 P.C. 斯科夫高的布面油画，1850–1859 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n几株山毛榉撑起画面，树干细而白，叶子薄得能看见后面的天；树干之间是一片蓝色的峡湾，白帆像落在水面的几个小点，对岸的岬角淡成一条灰线。近景土坡上有一条被踩出来的小路，草与石楠贴着地面。斯科夫高不画整棵树，只画树干之间的空隙——丹麦风景最美的地方常常就在这些缝里。',
  }) },
  { id: 38, o: work({ // 提香《Ranuccio Farnese》— Titian keeps Venus with a Mirror
    title: '捧向日葵的姑娘',
    titleEn: 'The Girl with the Sunflowers',
    artist: '米凯尔·安切尔', artistEn: 'Michael Ancher', year: '1889',
    accession: 'KMS3820', iiif: 'https://iip.smk.dk/iiif/jp2/cr56n174h_kms3820.tif.jp2', w: 6970, h: 8094,
    movement: DANISH_REALISM,
    description: '《捧向日葵的姑娘》是米凯尔·安切尔的布面油画，1889 年，属丹麦现实主义，现藏丹麦国立美术馆（绘画部）。\n\n姑娘站在门口，穿一件赭黄色短外套、深色长裙，怀里抱着一只铜盆，盆里插满向日葵，花瓣和叶子几乎挡住了她的腰。她的脸很白，头发拢在脑后，眼睛平静地看着画外；身后是垂着白纱帘的窗，右侧是一扇白门。安切尔把斯卡恩的夏天收拢成这样一个姿势：一个人、一盆花、一道门框。',
  }) },
];
