// P1 batch 3 — 4 NGA duplicate slots retired for 4 Victoria & Albert Museum oils.
// Each retiring slot leaves its painter with at least one other work in the year.

const VA = '维多利亚与阿尔伯特博物馆';
const DEPT = '绘画部';

const PRE_RAPHAELITE = {
  name: '拉斐尔前派与学院派',
  note: '十九世纪欧洲美术学院的完成式：精确的解剖、舞台式的构图，以及被安排得恰到好处的异国题材。',
};
const ROMANTIC = {
  name: '浪漫主义',
  note: '感受大于规则：废墟、风暴、英雄与奔跑的马，都比准确的轮廓更重要。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: o.medium || '布面油画',
  size: '',
  museum: VA,
  department: DEPT,
  accession: o.accession,
  category: '油画',
  commonsUrl: `https://framemark.vam.ac.uk/collections/${o.imageId}/full/!800,800/0/default.jpg`,
  imageWidth: o.w,
  imageHeight: o.h,
  imageBytes: 0,
  movement: o.movement.name,
  movementNote: o.movement.note,
  description: o.description,
});

export const SWAPS = [
  { id: 294, o: work({ // 丘奇《El Rio de Luz》— Church keeps Niagara
    title: '白日梦',
    titleEn: 'The Day Dream',
    artist: '但丁·加百列·罗塞蒂', artistEn: 'Dante Gabriel Rossetti', year: '1880',
    accession: 'O14962', imageId: '2006AP8073', w: 1439, h: 2500,
    movement: PRE_RAPHAELITE,
    description: '《白日梦》是但丁·加百列·罗塞蒂的布面油画，1880 年，属拉斐尔前派与学院派，现藏维多利亚与阿尔伯特博物馆（绘画部）。\n\n简·莫里斯坐在一棵梧桐的枝叶间，墨绿的长裙铺满画面下半部，膝上摊着一本打开的书，手指间夹着一枝忍冬；她的头微微后仰，眼睛越过观者看向别处，嘴唇半张，像刚从一段很长的思绪里被叫醒。罗塞蒂为这幅画配写了一首十四行诗，诗里说枝叶把光筛成碎片，而她“坐着，像在等一句话”。画中的绿色一层压一层——裙、叶、天光下的阴影——只有皮肤和书页是亮的。',
  }) },
  { id: 150, o: work({ // 戈雅《Señora Sabasa Garcia》— Goya keeps the Marquesa de Pontejos
    title: '老牧羊人的首席哀悼者',
    titleEn: "The Old Shepherd's Chief Mourner",
    artist: '埃德温·兰西尔', artistEn: 'Edwin Landseer', year: '1837',
    accession: 'O16452', imageId: '2006AT0993', w: 2500, h: 2068,
    movement: PRE_RAPHAELITE,
    description: '《老牧羊人的首席哀悼者》是埃德温·兰西尔的布面油画，1837 年，属拉斐尔前派与学院派，现藏维多利亚与阿尔伯特博物馆（绘画部）。\n\n一间只有一扇小窗的牧人小屋：木板床上停着覆了白布的棺木，一条黑褐色的牧羊犬把前爪搭在棺沿，头埋在布上，耳朵垂着，尾巴一动不动。地上摊着主人的草帽、手杖和一只木凳，凳上搁着一本翻开的书；墙角的火只剩下灰。兰西尔不画人，只画人留下的东西和一条不肯离开的狗。这幅画 1857 年随约翰·希普尚克斯的捐赠进入博物馆，罗斯金曾在《现代画家》里专门称赞它的真实。',
  }) },
  { id: 101, o: work({ // 哈尔斯《Haarlem Civic Guard》— Hals keeps Willem Coymans
    title: '莫拉尔广场，日内瓦',
    titleEn: 'La Place du Molard, Geneva',
    artist: '理查德·帕克斯·博宁顿', artistEn: 'Richard Parkes Bonington', year: '约1830',
    accession: 'O132002', imageId: '2006BD7880', w: 2500, h: 1898,
    movement: ROMANTIC,
    description: '《莫拉尔广场，日内瓦》是理查德·帕克斯·博宁顿的布面油画，约 1830 年（馆方定年），属浪漫主义，现藏维多利亚与阿尔伯特博物馆（绘画部）。\n\n广场被正午的光压得发白：左边一座带尖顶的塔楼，中间一栋覆着陡斜瓦顶的老屋，屋顶下开着一道拱门，门洞里能看见更远的街和天；右边的公寓楼一排排百叶窗，绿得像刚刷过。近景几个戴软帽的妇人在摊位前说话，一条狗贴着地面走，影子缩在脚边。博宁顿 1828 年二十六岁就去世了，他画的石墙和空气比同代人更轻——颜料薄，边缘几乎不描，光自己就把街道分成了几段。',
  }) },
  { id: 292, o: work({ // 科尔《Voyage of Life: Manhood》— Cole keeps The Return and Childhood
    title: '水闸，也许在斯陶尔河上',
    titleEn: 'A Sluice, perhaps on the Stour',
    artist: '约翰·康斯特布尔', artistEn: 'John Constable', year: '约1830–1836',
    medium: '油彩·纸本裱于布面',
    accession: 'O82727', imageId: '2006BF2240', w: 1853, h: 2500,
    movement: ROMANTIC,
    description: '《水闸，也许在斯陶尔河上》是约翰·康斯特布尔的油彩草图（纸本裱于布面），约 1830–1836 年，属浪漫主义，现藏维多利亚与阿尔伯特博物馆（绘画部）。\n\n天空先占了三分之一：铅灰的云被风推到左边，露出一道冷白的光；一丛深绿的树站在坡上，树冠被压得向右倾。中间的木质水闸横过河面，闸门提起，水从缺口翻下来，撞成一团白；闸边坐着一个小小的人影，穿着红衣，是整幅画里唯一的热色。康斯特布尔晚年把颜料刮得很薄，又用刀尖挑出亮处——这不是一张完成的画，是一阵天气的记录。',
  }) },
];
