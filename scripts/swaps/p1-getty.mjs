// P1 batch 2 — 8 NGA duplicate slots retired for 8 Getty paintings.
// All eight are oils the app can show at 800px; every retiring slot belongs to
// a painter who keeps at least one other work in the year.

const GETTY = '盖蒂博物馆';
const DEPT = '绘画部';

const BAROQUE = {
  name: '巴洛克',
  note: '十七世纪：光被切成剧场追光，身体扭成斜线；天堂与市集在同一幅画里抢位置。',
};
const MANNERISM = {
  name: '样式主义',
  note: '文艺复兴之后的“变形”：比例被拉长，颜色变得不自然，人物像被摆在一个更深的舞台上。',
};
const ROMANTIC = {
  name: '浪漫主义',
  note: '感受大于规则：废墟、风暴、英雄与奔跑的马，都比准确的轮廓更重要。',
};
const REALISM = {
  name: '现实主义',
  note: '画眼前正在发生的：劳动、贫民、石匠，以及不肯美化的天空。',
};
const IMPRESSIONISM = {
  name: '印象派',
  note: '1870 年代的巴黎：把画架搬到户外，用短笔触追一小时里变化的光。',
};
const POST = {
  name: '后印象派',
  note: '印象派之后：颜色不再只描述光，也开始承担结构和情绪。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: '布面油画',
  size: '',
  museum: GETTY,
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
  { id: 34, o: work({ // 拉斐尔《Bindo Altoviti》— Raphael keeps the Alba Madonna
    title: '劫掠欧罗巴',
    titleEn: 'The Abduction of Europa',
    artist: '伦勃朗', artistEn: 'Rembrandt van Rijn', year: '1632',
    accession: '95.PB.7',
    iiif: 'https://media.getty.edu/iiif/image/9dffc982-738e-434b-8715-0f77be75d28c', w: 9710, h: 7540,
    movement: BAROQUE,
    description: '《劫掠欧罗巴》是伦勃朗的布面油画，1632 年，属巴洛克，现藏盖蒂博物馆（绘画部）。\n\n欧罗巴穿红金两色的长袍，被一头白色公牛驮着走进海里，她回身张开手，像在呼救又像在笑；岸上的同伴跪着、伸着臂，一辆覆着篷布的牛车停在树下，车夫正拉住缰绳。左侧海面停着一条船，天边压着铅灰的云。伦勃朗把奥维德的故事画成一个正在发生的下午——公牛的眼睛盯着前方，尾巴甩出水面。',
  }) },
  { id: 60, o: work({ // 凡·戴克《Isabella Brant》— Van Dyck keeps Marchesa Balbi
    title: '卡吕冬的野猪狩猎',
    titleEn: 'The Calydonian Boar Hunt',
    artist: '彼得·保罗·鲁本斯', artistEn: 'Peter Paul Rubens', year: '约1611–1612',
    accession: '2006.4',
    iiif: 'https://media.getty.edu/iiif/image/fd803195-132f-492a-857c-24fad0c98817', w: 9742, h: 6326,
    movement: BAROQUE,
    description: '《卡吕冬的野猪狩猎》是彼得·保罗·鲁本斯的布面油画，约 1611–1612 年，属巴洛克，现藏盖蒂博物馆（绘画部）。\n\n墨勒阿革洛斯赤身披着红斗篷，双手把长矛捅进野猪的肩胛；猎犬扑在猪身上，一头已被挑翻在地。左侧的阿塔兰忒拉满了弓，右侧的骑手勒住两匹直立起来的灰马。整幅画像一台同时开演的舞台：人与兽、肌肉与皮毛、红与灰，全挤在一个斜向的漩涡里。',
  }) },
  { id: 139, o: work({ // 安格尔《Pope Pius VII》— Ingres keeps Madame Moitessier
    title: '持戟者肖像',
    titleEn: 'Portrait of a Halberdier',
    artist: '蓬托尔莫', artistEn: 'Pontormo (Jacopo Carucci)', year: '约1528–1530',
    accession: '89.PA.49',
    iiif: 'https://media.getty.edu/iiif/image/9e96cce9-7a79-4260-b657-bf92ab9a661f', w: 7179, h: 9423,
    movement: MANNERISM,
    description: '《持戟者肖像》是蓬托尔莫的布面油画，约 1528–1530 年，属样式主义，现藏盖蒂博物馆（绘画部）。\n\n少年穿一件奶油色的紧身短上衣，袖子鼓成一节节灯笼，胸前挂一条细金链；红帽子压着卷发，右手扶着一杆长戟，左手叉腰，剑柄从腰侧露出来。背景是一整片沉绿的墙，只有他身后的光把衣料的褶皱一层层推出来。他没有看我们，眼睛落在画外更远的地方——样式主义的肖像总是这样：人很清楚，世界却退到后面去了。',
  }) },
  { id: 137, o: work({ // 大卫《Madame David》— David keeps Napoleon in His Study
    title: '无骑手的赛马',
    titleEn: 'The Race of the Riderless Horses',
    artist: '泰奥多尔·籍里柯', artistEn: 'Théodore Géricault', year: '约1817',
    accession: '85.PC.406',
    iiif: 'https://media.getty.edu/iiif/image/732ba10a-8456-491f-889c-e56251bfcb23', w: 9070, h: 6140,
    movement: ROMANTIC,
    description: '《无骑手的赛马》是泰奥多尔·籍里柯的布面油画，约 1817 年，属浪漫主义，现藏盖蒂博物馆（绘画部）。\n\n罗马狂欢节的街头，几匹没人骑的马被牵到起跑线：裸身的马夫抱住马颈，另一人翻身上马，马匹前蹄腾空，鬃毛甩成一条条黑线。右侧是柱廊与看台，空气里全是扬起的尘土，天光被压成一片浑浊的赭黄。籍里柯没画终点，只画开跑前那几秒——所有人都在和比自己大的力量较劲。',
  }) },
  { id: 161, o: work({ // 康斯特布尔《Salisbury Cathedral》— Constable keeps The White Horse
    title: '现代罗马：坎波·瓦奇诺',
    titleEn: 'Modern Rome – Campo Vaccino',
    artist: '透纳', artistEn: 'J. M. W. Turner', year: '1839',
    accession: '2011.6',
    iiif: 'https://media.getty.edu/iiif/image/bc8060cb-b3ed-44ef-810b-d4d689a9cf80', w: 9075, h: 6784,
    movement: ROMANTIC,
    description: '《现代罗马：坎波·瓦奇诺》是 J.M.W. 透纳的布面油画，1839 年，属浪漫主义，现藏盖蒂博物馆（绘画部）。\n\n罗马从一片金色的雾里浮出来：左边是教堂的圆顶，中间是层层叠叠的屋顶，右边三根科林斯柱孤零零地立着，柱头还顶着一段残梁。近景的坡地上，牧人赶着牛群，几个人坐在石阶上晒太阳，一只山羊站在废墟边。透纳把古罗马的遗址画成了现代人的牧场——历史只剩几根柱子，日子照旧在柱子底下过。',
  }) },
  { id: 295, o: work({ // 比尔施塔特《The Last of the Buffalo》— Bierstadt keeps Mount Corcoran
    title: '春天',
    titleEn: 'Jeanne (Spring)',
    artist: '爱德华·马奈', artistEn: 'Édouard Manet', year: '1881',
    accession: '2014.62',
    iiif: 'https://media.getty.edu/iiif/image/8094f61e-e458-42bd-90cf-a0ed0dcc90b9', w: 6381, h: 9255,
    movement: REALISM,
    description: '《春天（珍妮）》是爱德华·马奈的布面油画，1881 年，属现实主义，现藏盖蒂博物馆（绘画部）。\n\n姑娘侧身站在一片绿叶前，白底蓝花的连衣裙，草帽上缀着紫花，肩后斜撑一把阳伞；她戴黄手套的手握着伞柄，脸转向左边，像刚听见有人叫她。背景的灌木被画得极简，几笔横竖的绿，把人物衬得像一张剪纸。马奈用最少的颜色做了最亮的春天——白、绿、一点黄。',
  }) },
  { id: 164, o: work({ // 德拉克洛瓦《Arabs Skirmishing》— Delacroix keeps Columbus at La Rábida
    title: '阿尔贝·卡昂·丹弗斯',
    titleEn: "Albert Cahen d'Anvers",
    artist: '皮埃尔-奥古斯特·雷诺阿', artistEn: 'Pierre-Auguste Renoir', year: '1881',
    accession: '88.PA.133',
    iiif: 'https://media.getty.edu/iiif/image/0f6da7b7-c7f9-4ae6-9b29-90736b037095', w: 9476, h: 11506,
    movement: IMPRESSIONISM,
    description: '《阿尔贝·卡昂·丹弗斯》是皮埃尔-奥古斯特·雷诺阿的布面油画，1881 年，属印象派，现藏盖蒂博物馆（绘画部）。\n\n年轻人坐在扶手椅上，深蓝的近黑外套，白衬衫领口别着一枚小饰针，食指与中指夹着香烟，手肘搭在椅背。身后的墙纸是蓝底的花枝，左边一盆红色菊花，柜子上摆着瓷瓶。他不看画外，眼神落在半空——像在听一段只有他自己听得见的音乐。',
  }) },
  { id: 246, o: work({ // 修拉《Study for La Grande Jatte》— Seurat keeps the Honfleur lighthouse
    title: '桌边的年轻意大利女子',
    titleEn: 'Young Italian Woman at a Table',
    artist: '保罗·塞尚', artistEn: 'Paul Cézanne', year: '约1895–1900',
    accession: '99.PA.40',
    iiif: 'https://media.getty.edu/iiif/image/fd907810-4079-49b2-bb0b-92ae4cd51d52', w: 7123, h: 8972,
    movement: POST,
    description: '《桌边的年轻意大利女子》是保罗·塞尚的布面油画，约 1895–1900 年，属后印象派，现藏盖蒂博物馆（绘画部）。\n\n她坐在桌边，一手托着脸，一手搭在桌沿，白衬衫的袖子推到肘上，黄色披肩从肩头滑下来。桌上铺着一块印花布，绿、橙、蓝的碎花被画成一格一格的色块；背后的墙是暖褐色的，几乎没有细节。塞尚不描她的心事，只让她的重量压在桌边——几何比表情更靠得住。',
  }) },
];
