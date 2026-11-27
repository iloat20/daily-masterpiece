// Rebalance the 365-day rotation: trade redundant National Gallery duplicates
// for a museum the rotation has never shown — Statens Museum for Kunst (SMK),
// Copenhagen.
//
//   node scripts/rebalance_seed.mjs [--dry-run] [--report]
//
// Why a swap and not an append: the daily set is exactly 365 paintings paired
// 1:1 with 365 poem lines (SeedImporter requires equal counts, the poems are a
// fixed corpus). Growing the set would mean writing new classical poems, which
// is not something a script should invent. So the year stays 365 and the mix
// changes instead.
//
// Which slots: only NGA works whose painter has at least one *other* work in
// the same museum. Dropping one of Monet's five leaves Monet with four, and
// the label never loses a name. The 13 slots below are the least load-bearing
// duplicates of the 19th century — a second Turner marine, the fourth Manet,
// the second Pissarro — and each incoming Danish work sits in the era it
// belongs to (1827-1907), so the canon still reads chronologically.
//
// Every incoming image is probed before it is written: SMK serves 800px IIIF
// crops, and a 200 with an HTML body has burned this project before.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app/src/main/assets');
const SEED = path.join(ASSETS, 'seed_paintings.json');
const DRY_RUN = process.argv.includes('--dry-run');
const REPORT = process.argv.includes('--report');
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const EXPECTED = 365;

const SMK = '丹麦国立美术馆';
const DEPT = '绘画部';
const GOLDEN_AGE = {
  name: '丹麦黄金时代',
  note: '约 1800–1850 年的哥本哈根：学院训练、北欧的斜光与市民日常，被后人称作丹麦绘画的黄金时代。',
};
const ACADEMIC = {
  name: '学院派',
  note: '十九世纪欧洲美术学院的完成式：精确的解剖、舞台式的构图，以及被安排得恰到好处的异国题材。',
};
const REALISM = {
  name: '现实主义',
  note: '画眼前正在发生的：劳动、贫民、石匠，以及不肯美化的天空。',
};
const PRE_MODERN = {
  name: '现代主义前夜',
  note: '二十世纪的头十年：形状开始脱离对象，颜色彻底自由。',
};
const SYMBOLISM = {
  name: '象征主义',
  note: '不再描绘世界，而是描绘世界背后的东西：梦、神话、不可见。',
};

const work = (o) => ({
  title: o.title,
  titleEn: o.titleEn,
  artist: o.artist,
  artistEn: o.artistEn,
  year: o.year,
  medium: o.medium,
  size: '',
  museum: SMK,
  department: DEPT,
  accession: o.accession,
  category: o.category || '油画',
  commonsUrl: `${o.iiif}/full/!800,800/0/default.jpg`,
  imageWidth: o.w,
  imageHeight: o.h,
  imageBytes: 0,
  movement: o.movement.name,
  movementNote: o.movement.note,
  description: o.description,
});

// id -> work. ids are the NGA duplicates being retired (see header).
const SWAPS = [
  {
    id: 158, // 透纳《莫特莱克台地》1827 — Turner keeps 3
    o: {
      title: '俄国战列舰“亚速号”停泊赫尔辛格锚地',
      titleEn: 'The Russian Ship of the Line "Asov" and a Frigate at Anchor off Elsinore',
      artist: '克里斯托弗·威廉·埃克斯伯格',
      artistEn: 'C. W. Eckersberg',
      year: '1828',
      medium: '布面油画',
      accession: 'KMS608',
      iiif: 'https://iip.smk.dk/iiif/jp2/7h149v115_kms608.tif.jp2',
      w: 13039, h: 15939,
      movement: GOLDEN_AGE,
      description: '《俄国战列舰“亚速号”停泊赫尔辛格锚地》是 C.W. 埃克斯伯格的布面油画，1828 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n三桅战列舰几乎顶到画面上缘，帆桁与缆索一根根理得清楚；它泊在赫尔辛格的锚地，右后方一艘护卫舰落了帆，左下角一条小艇正划向舰身。云从海面堆上来，一半是铅灰，一半被夕阳照亮。埃克斯伯格年轻时随船出海写生，把海员眼里的索具画成了教科书——也正是他教出来的那批学生，撑起了丹麦绘画的黄金一代。',
    },
  },
  {
    id: 174, // 康斯特布尔《雅茅斯码头》1822 — Constable keeps 3
    o: {
      title: '画室里的尤利乌斯',
      titleEn: "Julius Eckersberg as a Boy in Eckersberg's Studio at Charlottenborg",
      artist: '克里斯托弗·威廉·埃克斯伯格',
      artistEn: 'C. W. Eckersberg',
      year: '1831',
      medium: '布面油画',
      accession: 'KMS1767',
      iiif: 'https://iip.smk.dk/iiif/jp2/rj430761v_KMS1767.tif.reconstructed.tif.jp2',
      w: 3217, h: 4656,
      movement: GOLDEN_AGE,
      description: '《画室里的尤利乌斯》是 C.W. 埃克斯伯格的布面油画，1831 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n画家的儿子尤利乌斯还是个孩子，穿一件红绿格纹的罩衫，站在夏洛滕堡画室的木桌旁，双手捧着一张画着牛的习作，眼睛却看向父亲。背景只是素净的灰墙、一把木椅和桌角，光从左侧进来，把孩子的脸颊、罩衫的衣褶与纸面的阴影一层层分开。埃克斯伯格把一幅儿童肖像画成了一次关于“怎么看”的训练。',
    },
  },
  {
    id: 163, // 德拉克洛瓦《虎与蛇》1862 — Delacroix keeps 2
    o: {
      title: '罗马小酒馆',
      titleEn: 'In a Roman Osteria',
      artist: '卡尔·布洛赫',
      artistEn: 'Carl Bloch',
      year: '1866',
      medium: '布面油画',
      accession: 'KMS4087',
      iiif: 'https://iip.smk.dk/iiif/jp2/fx719r05n_KMS4087.tif.reconstructed.tif.jp2',
      w: 7911, h: 6370,
      movement: ACADEMIC,
      description: '《罗马小酒馆》是卡尔·布洛赫的布面油画，1866 年，属学院派，现藏丹麦国立美术馆（绘画部）。\n\n画的是罗马一家客栈的桌边：戴白头巾的姑娘转过脸来，颈间一串红珊瑚；同伴披着黄披肩，端着酒杯；右侧的青年背对桌子，回身直视画外。桌上铺着白布，摆着面包、酒瓶，一只猫蹲在椅边；里屋还有几位客人在低声说话。布洛赫把每个人的视线都指向不同的方向，让一张静止的画读起来像一屋子同时发生的事。',
    },
  },
  {
    id: 178, // 库尔贝《特鲁维尔的黑岩》1865 — Courbet keeps 1
    o: {
      title: '布勒格丹面包师宅院的花园门',
      titleEn: "The Garden Gate at the Baker Købke's Courtyard, Blegdammen",
      artist: '克里斯滕·克布克',
      artistEn: 'Christen Købke',
      year: '1843–1844',
      medium: '纸本油画（裱于布）',
      accession: 'KMS6827',
      iiif: 'https://iip.smk.dk/iiif/jp2/cj82kb29j_KMS6827.TIF.reconstructed.tif.jp2',
      w: 3007, h: 3631,
      movement: GOLDEN_AGE,
      description: '《布勒格丹面包师宅院的花园门》是克里斯滕·克布克的纸本油画（裱于布），1843–1844 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n一张白色木栅门半开着，门后的小径被树荫压暗；两株老树的树干占住画面两侧，树皮被夕阳照得发暖，叶片一层层暗下去。天空只剩一抹淡粉，远处的屋顶与小塔若隐若现。克布克晚年住在面包师父亲的宅院里，反复画这道门——它既是入口，也是他给自己找的一个安静构图。',
    },
  },
  {
    id: 191, // 马奈《死去的斗牛士》1864 — Manet keeps 2
    o: {
      title: '苏珊娜·塞西莉·克布克肖像',
      titleEn: 'Susanne Cecilie Købke, the Artist’s Wife',
      artist: '克里斯滕·克布克',
      artistEn: 'Christen Købke',
      year: '1836',
      medium: '布面油画',
      accession: 'KMS3793',
      iiif: 'https://iip.smk.dk/iiif/jp2/zk51vk866_KMS3793.TIF.reconstructed.tif.jp2',
      w: 3837, h: 4947,
      movement: GOLDEN_AGE,
      description: '《苏珊娜·塞西莉·克布克肖像》是克里斯滕·克布克的布面油画，1836 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n画中人是画家的妻子：粉红长裙、绿色丝巾、深色底子；头发中分，两侧盘成辫环，脸正对观者，双手交叠放在腹前，一枚金戒指压住衣褶。克布克没有给她安排任何动作或道具，只让光从左侧落在皮肤上——那一点粉与绿，就是整幅画全部的事件。',
    },
  },
  {
    id: 233, // 马奈《赛马场》1875 — Manet keeps 2
    o: {
      title: '瑙西卡为落难的奥德修斯送衣',
      titleEn: 'Nausicaa Bringing Clothes to the Shipwrecked Odysseus',
      artist: '威廉·马斯特兰德',
      artistEn: 'Wilhelm Marstrand',
      year: '1835',
      medium: '布面油画',
      accession: 'kms3891',
      iiif: 'https://iip.smk.dk/iiif/jp2/70795b91k_kms3891.tif.jp2',
      w: 7867, h: 9845,
      movement: GOLDEN_AGE,
      description: '《瑙西卡为落难的奥德修斯送衣》是威廉·马斯特兰德的布面油画，1835 年，属丹麦黄金时代，现藏丹麦国立美术馆（绘画部）。\n\n奥德修斯赤身站在河岸上，手里攥着一把树叶遮身；瑙西卡披着赭黄长袍抬手指点，侍女捧着衣物，另一人蹲在水边。背景是岩壁与更远处的同伴，光把人物的肩背和衣褶压成沉静的体积。《奥德赛》第六卷的这一幕，被马斯特兰德处理成一堂关于“文明如何接待陌生人”的课。',
    },
  },
  {
    id: 219, // 毕沙罗《浴者》1895 — Pissarro keeps 2
    o: {
      title: '一封电报',
      titleEn: 'A Telegram',
      artist: '尤利乌斯·埃克斯纳',
      artistEn: 'Julius Exner',
      year: '1893',
      medium: '布面油画',
      accession: 'KMS1482',
      iiif: 'https://iip.smk.dk/iiif/jp2/jq085p30t_KMS1482.tif.reconstructed.tif.jp2',
      w: 3295, h: 4165,
      movement: REALISM,
      description: '《一封电报》是尤利乌斯·埃克斯纳的布面油画，1893 年，属现实主义，现藏丹麦国立美术馆（绘画部）。\n\n窗边的桌上摊着电报纸，穿深色长裙、系红头巾的妇人伏在桌沿，脸埋进手臂；左边纺车旁站着个孩子，正抬头看她。屋里的光只从窗口进来，落在窗格、陶碗和那条红头巾上，其余都沉在暗处。埃克斯纳画了一辈子丹麦农家的日常，这一张把坏消息留在画外，只画它落下之后的屋子。',
    },
  },
  {
    id: 234, // 毕沙罗《栅栏》1872 — Pissarro keeps 2
    o: {
      title: '美术学院的人体教室',
      titleEn: "From the Academy's Sculpture Hall",
      artist: '尤利乌斯·埃克斯纳',
      artistEn: 'Julius Exner',
      year: '1843',
      medium: '布面油画',
      accession: 'KMS3110',
      iiif: 'https://iip.smk.dk/iiif/jp2/xk81jm39r_KMSKMS3110.tif.jp2',
      w: 3689, h: 4724,
      movement: REALISM,
      description: '《美术学院的人体教室》是尤利乌斯·埃克斯纳的布面油画，1843 年，属现实主义，现藏丹麦国立美术馆（绘画部）。\n\n石膏厅里立着古希腊罗马的雕像：荷马、带翼的神像、柱旁的维纳斯，墙上一圈浮雕带；两个穿深色礼服的学生坐在画架前，一个在石膏像脚下起稿，一个侧身比量比例。木门、地板的接缝与靠墙的画框都画得一丝不苟。这是十九世纪学院训练的真实现场——先临摹石膏，再面对真人，次序不能乱。',
    },
  },
  {
    id: 215, // 德加《后台的舞者》1876 — Degas keeps 2
    o: {
      title: '梅尔比教堂·夏夜',
      titleEn: 'Melby Church, Summer Evening',
      artist: 'L.A. 林',
      artistEn: 'L. A. Ring',
      year: '1899',
      medium: '布面油画',
      accession: 'KMS9066',
      iiif: 'https://iip.smk.dk/iiif/jp2/9593v077x_kms9066.tif.jp2',
      w: 6853, h: 5290,
      movement: REALISM,
      description: '《梅尔比教堂·夏夜》是 L.A. 林的布面油画，1899 年，属现实主义，现藏丹麦国立美术馆（绘画部）。\n\n教堂的屋顶与砖塔从土坡后探出来，白色院墙沿坡脊拉出一道长线；前景是压低的地面、草坡和一条小路，天空占了近三分之二，淡蓝里透出一点将尽的橙。林把北欧夏夜那种“天还亮着、人已经睡了”的安静画得很准，人物的缺席比任何叙事都更有分量。',
    },
  },
  {
    id: 244, // 高更《布列塔尼少女》1888 — Gauguin keeps 2
    o: {
      title: '二重奏',
      titleEn: 'A Duet',
      artist: 'P.S. 克罗耶',
      artistEn: 'P. S. Krøyer',
      year: '1887',
      medium: '布面油画',
      accession: 'KMS1304',
      iiif: 'https://iip.smk.dk/iiif/jp2/9w0326534_KMS1304_crop.tif.jp2',
      w: 2123, h: 2441,
      movement: PRE_MODERN,
      description: '《二重奏》是 P.S. 克罗耶的布面油画，1887 年，属现代主义前夜，现藏丹麦国立美术馆（绘画部）。\n\n烛光里的室内乐：穿金褐长裙的女士站着歌唱，男士在钢琴前伴奏，宾客围坐，有人举着扇子，有人侧耳。克罗耶把光源全部交给烛台——脸、衣料、酒杯上的反光都从同一处亮起来，边缘溶进暗处。这种把一场聚会画成一团光的做法，后来成了他笔下的标志。',
    },
  },
  {
    id: 252, // 劳特累克《穆兰街》1894 — Lautrec keeps 2
    o: {
      title: '室内',
      titleEn: 'Interior',
      artist: 'P.S. 克罗耶',
      artistEn: 'P. S. Krøyer',
      year: '1896',
      medium: '布面油画',
      accession: 'KMS1571',
      iiif: 'https://iip.smk.dk/iiif/jp2/gx41mm99c_kms1571.tif.jp2',
      w: 5906, h: 3721,
      movement: PRE_MODERN,
      description: '《室内》是 P.S. 克罗耶的布面油画，1896 年，属现代主义前夜，现藏丹麦国立美术馆（绘画部）。\n\n一张铺着绿色台布的长餐桌，椅子拉开着，几顶黑色高礼帽搁在桌边；枝形吊灯与烛台把光散在墙布和椅背上，房间空无一人。克罗耶在这里几乎放弃了叙事，只留下“刚刚散场”的气味——这是他晚年反复画的题材，光比人更重要。',
    },
  },
  {
    id: 240, // 塞尚《黑堡》1900 — Cézanne keeps 2
    o: {
      title: '画家的妻子艾达·哈默斯霍伊与茶杯',
      titleEn: "The Artist's Wife Ida Hammershøi with a Teacup",
      artist: '维尔赫姆·哈默斯霍伊',
      artistEn: 'Vilhelm Hammershøi',
      year: '1907',
      medium: '布面油画',
      accession: 'KMS3352',
      iiif: 'https://iip.smk.dk/iiif/jp2/pn89d956v_KMS3352-cropped.tif.jp2',
      w: 5750, h: 7229,
      movement: SYMBOLISM,
      description: '《画家的妻子艾达·哈默斯霍伊与茶杯》是维尔赫姆·哈默斯霍伊的布面油画，1907 年，属象征主义，现藏丹麦国立美术馆（绘画部）。\n\n艾达穿黑色高领长衣坐在桌前，面前的茶杯与碟子是整幅画最亮的两块白；一只手搭在杯柄上，一只手平放桌布，目光偏开，不与观者相接。背景是一片几乎没有差别的灰，桌布的白也是灰的白。哈默斯霍伊把“沉默”画成了一种可以测量的东西。',
    },
  },
  {
    id: 258, // 卢梭《赤道丛林》1909 — Rousseau keeps 1
    o: {
      title: '客厅的傍晚',
      titleEn: 'Evening in the Drawing Room',
      artist: '维尔赫姆·哈默斯霍伊',
      artistEn: 'Vilhelm Hammershøi',
      year: '1904',
      medium: '布面油画',
      accession: 'KMS6658',
      iiif: 'https://iip.smk.dk/iiif/jp2/5x21tg258_KMS6658.tif.jp2',
      w: 4724, h: 3865,
      movement: SYMBOLISM,
      description: '《客厅的傍晚》是维尔赫姆·哈默斯霍伊的布面油画，1904 年，属象征主义，现藏丹麦国立美术馆（绘画部）。\n\n暮色里的客厅几乎看不清人：几个人围坐在长桌旁，只有头和肩的浅色轮廓从窗下的暗处浮出来；窗框把微弱的余晖切成几块，桌布上摊着纸页。整幅画是褐灰的，只有最亮的地方还留着一点天光——哈默斯霍伊让“看不清”本身成为画面的主角。',
    },
  },
];

const before = JSON.parse(fs.readFileSync(SEED, 'utf8'));
if (before.length !== EXPECTED) throw new Error(`seed must be ${EXPECTED}, got ${before.length}`);

const headOk = async (url) => {
  for (const method of ['GET', 'HEAD']) {
    try {
      const r = await fetch(url, {
        method,
        headers: { 'User-Agent': UA, Range: method === 'GET' ? 'bytes=0-1023' : undefined },
        signal: AbortSignal.timeout(20000),
      });
      if (!r.ok) return { ok: false, why: `HTTP ${r.status}` };
      const ct = r.headers.get('content-type') || '';
      if (method === 'GET') {
        const buf = Buffer.from(await r.arrayBuffer());
        if (!buf.subarray(0, 3).every((b, i) => b === [0xff, 0xd8, 0xff][i])) return { ok: false, why: `not JPEG (${ct})` };
      }
      return { ok: true, bytes: r.headers.get('content-length') };
    } catch (e) {
      if (method === 'HEAD') return { ok: false, why: e.message };
    }
  }
  return { ok: false, why: 'unreachable' };
};

// ---- verify every incoming image before touching the asset -----------------
let bad = 0;
for (const s of SWAPS) {
  const entry = work(s.o);
  const r = await headOk(entry.commonsUrl);
  if (!r.ok) { console.error(`FAIL ${entry.accession}: ${r.why} ${entry.commonsUrl}`); bad++; }
  else console.log(`ok   ${entry.accession.padEnd(8)} ${String(r.bytes).padStart(8)}B  ${entry.title}`);
}
if (bad) throw new Error(`${bad} incoming image(s) failed; nothing written`);

// ---- apply ----------------------------------------------------------------
const next = before.map((p) => p);
for (const s of SWAPS) {
  const i = next.findIndex((p) => p.id === s.id);
  if (i < 0) throw new Error(`slot ${s.id} not found`);
  const old = next[i];
  if (old.museum !== '华盛顿国家美术馆') throw new Error(`slot ${s.id} is ${old.museum}, not an NGA duplicate`);
  next[i] = { id: s.id, ...work(s.o) };
}

// ---- invariants -----------------------------------------------------------
const urls = new Set(next.map((p) => p.commonsUrl));
if (urls.size !== EXPECTED) throw new Error('duplicate image urls');
const descs = new Set(next.map((p) => p.description));
if (descs.size !== EXPECTED) throw new Error('duplicate descriptions');
next.forEach((p, i) => { if (p.id !== i) throw new Error(`id gap at ${i}`); });
for (const p of next) {
  if (!p.description.includes('\n\n') || p.description.length < 90) throw new Error(`description too thin: ${p.id}`);
}
// every painter that lost a slot must still be in the year
const artistsBefore = new Map();
for (const p of before) artistsBefore.set(p.artist, (artistsBefore.get(p.artist) || 0) + 1);
const artistsAfter = new Map();
for (const p of next) artistsAfter.set(p.artist, (artistsAfter.get(p.artist) || 0) + 1);
for (const s of SWAPS) {
  const artist = before.find((p) => p.id === s.id).artist;
  if (!artistsAfter.get(artist)) throw new Error(`removing slot ${s.id} drops ${artist} entirely`);
}

const museums = {};
for (const p of next) museums[p.museum] = (museums[p.museum] || 0) + 1;

if (REPORT || DRY_RUN) {
  console.log('\nslots traded:');
  for (const s of SWAPS) {
    const old = before.find((p) => p.id === s.id);
    console.log(`  ${String(s.id).padStart(3)}  ${old.artist}《${old.title}》→ ${work(s.o).artist}《${work(s.o).title}》`);
  }
  console.log('\ninstitutions before:', museumsOf(before));
  console.log('institutions after: ', museums);
}

if (DRY_RUN) { console.log('\n(dry run — asset untouched)'); } else {
  fs.writeFileSync(SEED, `${JSON.stringify(next, null, 2)}\n`, 'utf8');
  console.log(`\nwrote ${SEED}: ${next.length} paintings, ${museums[SMK]} from ${SMK}`);
}

function museumsOf(list) {
  const m = {};
  for (const p of list) m[p.museum] = (m[p.museum] || 0) + 1;
  return m;
}
