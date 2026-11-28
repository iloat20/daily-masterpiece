# 每日一画 · Daily Masterpiece

一款 Android 应用：每天一幅画，配一句古典诗词——**不限于名家名作**，冷门佳作同样上榜。覆盖 365 天不重复的每日推荐、可回溯的时间线、十家博物馆的在线探索、一枚 4×2 桌面小组件，以及详情页的「分享成图」：画作、元数据与诗句排成一张 1080×1920 的竖版卡片，经系统分享面板发到社交平台。

> **本项目不用于商业用途，仅供个人学习与研究。** 代码以 MIT 发布，但作者本人不将其上架、不收费、不接广告，也不用于任何经营行为；图像与馆藏元数据的权利仍归各馆，详见 [NOTICE.md](NOTICE.md)。

- 包名 `com.dailymasterpiece.app` · 版本 2.12.4 (versionCode 21)
- minSdk 26 / targetSdk 35 / compileSdk 37 · Kotlin 2.4.21（AGP 9 内建 Kotlin）+ Jetpack Compose

## 功能

| 模块 | 说明 |
|---|---|
| 今日 | 整页只有画作、墙签与配对诗句，无标题、无日期控件、无下载按钮；**点画作或墙签「详情」进作品页**，回溯任意一天走时间线 |
| 详情 | 与今日同一套实体装裱画框，**画框右上角一颗心**（收藏 / 取消收藏，状态从 Room 读，不做乐观翻转），可缩放高清大图（双指缩放至 4×、双击切换、松手不越界）、元数据（作者 / 年代 / 材质 / 尺寸 / 馆藏号）、两段式解读（墙签 + 创作与流传小史）；**作者 / 馆藏 / 分类可直接跳进对应展厅**，可下载馆方母版原图到相册——按钮上标的尺寸就是实际落盘那份文件的像素（见下文「下载原图」）；页脚居中并排两个动作——**分享成图**与**保存为图片**（同一张卡片，一个发出去、一个进相册，见下文「分享成图」）；不显示诗句 |
| 时间线 | **顶部是「收藏 · N」横条**（有收藏才出现，78dp 装裱小样 + 标题 + 画家，点开进详情；取消收藏后立刻消失，不需要刷新）；下面是近 30 天横向滚动日历 chip + 历史列表，点任意一格跳回该日 |
| 探索 | 十家馆藏的挂画墙：**页首是 12 个每月主题特展**（各展 29–88 幅、全年 598 幅不重复、多图画廊墙、图片预先缓存），检索与分类筛选紧随其后，查询级缓存与离线降级；检索会把常见中文画家名（莫奈、梵高、伦勃朗……）换成馆方英文索引再查 |
| 桌面小组件 | 4×2：左侧当日画作（占一半，画面不压任何文字），右侧砖墙展签自上而下为标题 / 「画家 · 年代」/ 馆名，**日期与星期钉在底边**：左端 `11/14`、右端 `星期六`；标题按剩余高度取 2–4 行，并用与渲染一致的 serif、按系统字号实测排版，长标题不再被省略号截断；点按进入今日页。当日画作优先复用今日页 Coil 已解码的那张（`storeFromApp` 直接落盘），没有才由共享 OkHttp 按 `CommonsImage` 的候选链逐条回退；源图与裁切都缓存在 `cacheDir/widget/`。**换日由 `AlarmManager` 在 00:05 触发**，而画作源图在前一天就已预下载，零点只做解码与裁切；**推送发出时再刷新一次**，零点那次失败也能在通知到达时补上 |
| 通知 | 每日定时推送当日画名与诗句（时间可改，默认 08:00；`AlarmManager` 触发，Android 13+ 首次启动申请权限） |
| 设置 | 三套主题（Nocturne / Archive / Mineral）、推送开关与时间、下载画质 |

## 数据来源

每日推荐共 365 幅，来自九家机构，**按流派配额重新策展**（`scripts/seed_canon.mjs` + `scripts/build_curated_seed.mjs`，每年重跑一次）。策展规则不是「凑名画」：24 个流派块各有自己的名额，每位画家只取代表作且全年最多 4 件（莫奈、梵高各 4 件，其余至多 3 件），**佚名 0 件**——旧数据里同一画家十几幅、大量「佚名」的问题由此消失。名画与冷门佳作并置：库因吉的《第聂伯河上的月夜》、萨夫拉索夫的《白嘴鸦归来》这类在本国极重要、在中文世界少有人提的作品，与莫奈、梵高同样排进 365 天。2.10 起，13 个「同一画家在国家美术馆还有第二件」的冗余槽被等量替换为丹麦国立美术馆（SMK）的黄金时代真迹；2.12 再接五批：12 件 SMK（本茨两件学院写生、扎尔特曼三件、安切尔夫妇三件、达尔斯高、维尔梅伦、斯科夫高）并把「1870–1905 的丹麦」单独立为 `丹麦现实主义` 块，8 件 Getty 油画（伦勃朗《劫掠欧罗巴》、鲁本斯《卡吕冬的野猪狩猎》、马奈《春天》等），4 件 V&A 油画（罗塞蒂《白日梦》、兰西尔《老牧羊人的首席哀悼者》、博宁顿《莫拉尔广场》、康斯特布尔《水闸》油彩草图），6 件特列季亚科夫（列宾《不期而至》、克拉姆斯柯依《无名女郎》、苏里科夫《女贵族莫洛佐娃》、瓦斯涅佐夫《三勇士》、弗鲁贝尔《天鹅公主》、库斯托季耶夫《莫斯科的食肆》），10 件荷兰国立（伦勃朗《夜巡》《犹太新娘》、维米尔《倒牛奶的女仆》《代尔夫特小街》、哈尔斯《快乐的酒徒》、斯蒂恩《快乐的一家》、雷斯达尔《有瀑布的风景》、阿弗坎普《冬季滑冰》、特博尔赫《求爱对话》、范·德·维尔德《炮击》）。五批都只换不扩容，所以 365 与配诗句数的一比一契约原样保留，NGA 占比从 54% 降到 43.0%。365 段解读互不重复（108–322 字），每件的第二段讲创作与流传：其中 322 条据馆方公开文本改写（NGA 157、克利夫兰 89、Getty 26、SMK 25、荷兰国立 10、V&A 9、特列季亚科夫 6，均标明来源与权利，不是馆方官方译文），其余 43 条因缺少可核实文本，改用项目原创的题材与技法提示。年代统一中文化（`early 1640s` → `1640 年代初`、`winter 1905–6, printed 1913` → `1905–1906（1913 年印制）`）。图像权利状态**并不一致**：多数为 CC0 / 公有领域，故宫与特列季亚科夫为馆方版权，Getty 作品说明为 CC BY 4.0，逐馆说明与条款链接见 [NOTICE.md](NOTICE.md)。

| 机构 | 数量 | 接口 |
|---|---|---|
| 华盛顿国家美术馆 | 157 | GitHub `NationalGalleryOfArt/opendata`（CC0）离线索引 |
| 克利夫兰艺术博物馆 | 95 | `openaccess-api.clevelandart.org`（CC0） |
| 盖蒂博物馆 | 26 | `www.getty.edu/art/collection/api/search`（未公开文档的 JSON 检索）+ IIIF manifest |
| 丹麦国立美术馆（SMK） | 25 | `api.smk.dk/api/v1/art/search` + `iip.smk.dk` IIIF（公有领域油画） |
| 特列季亚科夫画廊 | 23 | `my.tretyakov.ru`（非正式接口；图片走 `cdn.tretyakov.ru` 的 `pictureBig`） |
| 维多利亚与阿尔伯特博物馆 | 12 | `api.vam.ac.uk/v2`（1930 年前作品；图片走 `framemark.vam.ac.uk` IIIF） |
| 大都会艺术博物馆 | 6 | `collectionapi.metmuseum.org`（对象 JSON + 同域图片端点） |
| 荷兰国立博物馆 | 16 | `data.rijksmuseum.nl` Linked Art（仅公有领域绘画） |
| 故宫博物院 | 5 | `digicol.dpm.org.cn` `POST /cultural/queryList`（绘画类目） |

流派分布（每块一名额，块内交替馆别，2.12 实测 24 块）：巴洛克 37、荷兰黄金时代 28、浪漫主义 / 印象派各 24、后印象派 21、现实主义 / 巡回展览画派各 20、中国画·明清 18、文艺复兴早期 / 北方文艺复兴 / 浮世绘各 16、洛可可 14、文艺复兴盛期与威尼斯 13、象征主义 12、拉斐尔前派与学院派 / 美国现实主义与印象派各 11、新古典主义 / 现代主义前夜各 10、丹麦现实主义 9、丹麦黄金时代 / 18 世纪英国各 8、哈德逊河派 7、样式主义 / 中国画·宋元各 6。按品类：油画 305、中国画 24、版画 20、日本画 16。

明尼阿波利斯（Mia）在每日轮播里没有位置：它的图片只有 400px 与 52MB 两档，没有适合 748px 小组件主图的中间档，因此只保留在探索页的展厅（见下方展厅表）。Art Institute（Cloudflare 403）只做过探测、未接入；耶鲁改走 Lux / IIIF，已作为 YCBA + YUAG 联合展厅接入。

**大都会的图片不在 `images.metmuseum.org` 上取**：那是 Imperva 后面的一台，DNS 正常（`45.60.83.20`）、TLS 握手直接被丢，HTTP 80 只回空响应，任何改写 URL 的路子都无效。但**同一台 API 主机**也发图片：

```
https://collectionapi.metmuseum.org/api/collection/v1/iiif/{objectID}/main-image
```

返回 200、`image/jpeg`、长边约 1200px。这条路是社区数据集 `graslowsnail/metmuseum-api-dump-enhanced` 的 `primary_image` 列暴露出来的——它爬官网时存下的正是这个地址（不是 API 文档里的 `primaryImage`）。两个副作用：**不接受任何查询参数**（带 `?x=1` 直接 500），且**冷请求偶发 500**（实测约 1/4），所以 `CachedArtworkImage` 为单候选 URL 保留了一次同址重试。

只有莫奈《睡莲》回不来：Met 把它（437137 与 437127 都是）标为 `isPublicDomain: false`，`primaryImage` 为空、图片端点恒定 500，因此每日数据集里**没有任何一幅取自这张图**；六件 Met 作品全部指向 API 同域端点，实测 6/6 返回 200。至此每日轮播**不含任何 `upload.wikimedia.org` 链接**。

每日期号锚定 **2026-01-01**：当天为第 1 期，此后每天 +1，365 天后回到第 1 期开始新一年——数据集每年由脚本重建一次，`DailySelector.ANCHOR_EPOCH_DAY` 是唯一的时间锚点。

探索页共十个展厅（配置史密森尼 Key 后为十一个）：上述克利夫兰 / V&A / 荷兰国立 / 盖蒂四家（大都会已撤下），再加以下六家；史密森尼为可选的第七家：

| 展厅 | 接口 / 数据 | 说明 |
|---|---|---|
| 丹麦 SMK | `api.smk.dk`（匿名，`keys=` 检索） | 5.4 万件，取公有领域 |
| 故宫博物院 | `digicol.dpm.org.cn` `POST /cultural/queryList` | `categoryList:[17]` 限定绘画，13,845 幅 |
| 华盛顿国家美术馆 | GitHub `NationalGalleryOfArt/opendata`（CC0） | 随包索引 2,916 幅，本地检索，无实时接口 |
| 史密森尼（需 Key） | `api.si.edu`（api.data.gov Key） | SAAM / 国家肖像馆 / 赫希洪，4,904 幅有图绘画 |
| 明尼阿波利斯 | `search.artsmia.org`（匿名 Elasticsearch） | 客户端过滤 CC0 + 有效图，图片 URL 由缓存路径构造 |
| 特列季亚科夫画廊 | `my.tretyakov.ru`（非正式接口，`lang=en` + `pageNum`） | 英文子集约 1.7 千件俄国名作，仅浏览（`q` 参数被服务端忽略） |
| 耶鲁（YCBA / YUAG） | Lux / IIIF（`iiif.micr.io`） | 英国艺术中心 + 大学美术馆两条馆藏，逐件 manifest 的 `Image Use Rights` 判权；应用内归因与 NOTICE / LegalScreen 同步列两家 |

### 接口核对（2026-11-15 实测）

> 全量体检脚本核对过 11 个检索端点与 11 个图片域（含两个已知被墙域），结果：**全部可用**；唯一发现的问题是下面的大都会展厅图片链路，已修。


| 机构 | README 原说法 | 实测结果 | 处置 |
|---|---|---|---|
| 盖蒂 | 「官方 API + IIIF」 | `GET /art/collection/api/search?q=…&size=…` **仍返回 200 JSON**，字段与代码模型一致（`total` / `data[].manifest.url`）；但这是**未公开文档**的端点，Getty 官方发布的是 Linked Art（CIDOC-CRM），检索要过 SPARQL（`data.getty.edu/museum/collection/sparql`，无 query 时回 400） | 代码不动；README 标注「未公开文档，可能变更」，SPARQL 作为官方替代路径记在此处 |
| NGA | 「随包离线索引」 | 正确。官方只有 GitHub CSV 数据集（CC0），无公共 REST | 维持 |
| SMK | 「匿名」 | 元数据**确实匿名**：`api.smk.dk/api/v1/art/search` 无 Key 返回 200，全库 204,931 件；需要 Key 的是另一条 collection API 文档 | 维持「匿名」；真正的坑在图片域：`iip.smk.dk` TCP 连上后无响应，`iip-thumb.smk.dk` 同 id 可用且支持到 `!2400,2400` → `CommonsImage` 统一改走缩略网关 |
| Harvard | 未接入 | 无 Key：`api.harvardartmuseums.org` 401；`nrs.harvard.edu` 403（浏览器 UA 也是 403）。但 `iiif.harvardartmuseums.org/manifests/object/{id}` **无需 Key 返回 200 JSON-LD** | 不接入：没有 Key 就拿不到 object id，IIIF 通道再通也无从检索。将来若申请免费 Key，可照 Smithsonian 的 `isConfigured` 模式加一个展厅 |
| Europeana | 未接入 | `api.europeana.eu/record/v2/search.json` 无 `wskey` 返回 401 | 不接入：需 per-user Key，且必须按 `edm:rights` 过滤，接入前要逐域验证图片可达性 |
| 大都会展厅图片 | 「Commons 镜像兜底 + `primaryImageSmall`」 | 探索页的图片链路当时仍是这两者：前者在 `upload.wikimedia.org`、后者在 Imperva 后的 `images.metmuseum.org`，**两个域都不可达**，展厅等于无图；而每日轮播早已改走 API 同域端点（6 件全 200） | `CommonsImage.metApiImage(objectID)` 统一生成 API 端点，镜像只保留 id 列表；探索页与轮播同源 |

## 内容编排

365 幅数据集按流派成块存储（巴洛克 37 幅、印象派 34 幅……），同一流派块内又交替馆别，直接按 id 取片仍会出现连续多天同一家馆、同一位画家。`DailySchedule` 在取片时重建放映顺序：

1. **馆别按「到期」轮转**：每家馆以固定的 `365 / 本馆件数` 天为间隔到期（国家美术馆约每 2.3 天、克利夫兰约每 3.8 天、故宫约每 73 天），每次取最早到期的那家，取完把它的到期时间推后一格。用「件数当权重」的加权轮转不行：国家美术馆占 157/365，权重式选法会先把它选到欠账、再一次性还清，旧数据实测曾出现连续 55 天同一家馆。
2. **作者去重**：候选队列里跳过与前一天同一作者的条目，除非该馆当天的剩余作品全出自他一人。

结果是一个 365 天的置换：每幅作品一年内恰好出现一次，**没有成块的重复**——同一家馆最多连续 2 天，当前数据相邻同馆仅 9 次。顺序只由数据集与固定种子决定，同一天在任何设备、任何次启动都指向同一幅画。

## 分享成图

详情页“下载原图”下的 **分享成图 · 保存为图片** 是一对居中并排的动作，共用同一张竖版卡片（1080×1920 JPEG）：点前者交给系统分享面板，点后者写进相册 `Pictures/每日一画/`。

- **不用截图**：离屏 Compose 需要真实 window 与 layout pass，无法在后台完成。`ShareCard` 直接在一个 `Canvas` 上用 `StaticLayout` 排版，在 IO 线程画完，因此可以后台生成、版式确定、不依赖当前屏幕尺寸与主题。
- **取图**：`ShareComposer` 走 `CommonsImage.candidates()` 的候选链（最多 3 个 URL），解码上限约 1600px；取不到图不算失败——卡片照画，画框留空，标签本身仍值得分享。
- **版式**（与 `scripts/archive/preview_share_card.py`（已归档，仅作版式对照） 一一对应，可用桌面预览校对）：黑框 + 黑卡纸装裱、顶部「每日一画」与日期、标题（超出 46 字符时摘掉 `…, from 一百景` 这类丛书尾巴）、画家、`年代 · 材质 · 馆藏`；**诗句从底部锚定**（`HEIGHT - 168 - 诗句块高度`），长竖构图也不会被挤掉；描述放在标签与诗句之间的剩余空间，够 2 行才放、最多 3 行，不够整段省略而不是留半句；页脚是「每天一件，慢慢看」与红色「画」印。
- **交付**：`FileProvider`（`${applicationId}.fileprovider`，`res/xml/file_paths.xml` 只暴露 `cache-path share/`）生成 `content://` 地址，`ACTION_SEND` + `EXTRA_STREAM` + `EXTRA_TEXT`，并同时写入 `ClipData`、在 chooser 上加 `FLAG_GRANT_READ_URI_PERMISSION`——只给 `EXTRA_STREAM` 时，微信一类目标会拿到图但读不出来。
- **保存**：不下载、不联网。`MediaStoreSaver` 的 `toGallery()` 与「下载原图」共用同一条落盘路径（Android 10+ 用 `IS_PENDING` 写入并在失败时删掉孤儿行），卡片字节直接写入相册，文件名为 `每日一画-<标题>.jpg`（标题里的 `/ : * ? " < > |` 等换成 `_`）。成功后按钮变「已存到相册」，失败给一行提示。
- **落盘**：`cacheDir/share/dailymasterpiece-<id>.jpg`，同一天重复分享/保存复用同一张，启动时清掉 24 小时前的旧卡。

## 下载原图

详情页按钮上的「下载原图」保存的是**馆方母版文件**，不是屏幕上那张 800px 展示图；按钮后面那串 `2924 × 4096` 就是这次真的写进相册那份文件的像素。设置里的三档（原图 / 高清约 2000px / 省流约 800px）只影响这一处。

**各馆的取原图规则**（`CommonsImage.highResUrl()`，`scripts/check_originals.py` 逐馆复核）：

| 馆 | 原图怎么取 | 实测尺寸 |
|---|---|---|
| 华盛顿国家美术馆 | IIIF 区域改 `/full/max/` | 2924×4096（该服务把母版压在 4096 长边，`info.json` 里的 12012×16829 取不到） |
| 盖蒂博物馆 | 同上 | 4872×2872（部分藏品 13484×10005） |
| 荷兰国立博物馆 | 同上 | 4480×5260 |
| 维多利亚与阿尔伯特博物馆 | 同上 | 2085×2500 |
| 克利夫兰艺术博物馆 | `_web.jpg` → `_print.jpg` | 1970×3400（`full` 是 3435×5929 的 TIFF，不做下载目标） |
| 大都会艺术博物馆 | `collectionapi…/iiif/<id>/main-image`（非 IIIF，原样请求） | ~1200px，该端点能给的最大 |
| 特列季亚科夫画廊 | 直连 jpg 本身已是母版 | 长边 2048 |
| 故宫博物院 | 去掉 `?imageMogr2/thumbnail/800x/format/jpg`，取 COS 上的原始对象 | 2520×100（手卷，PNG） |

两个曾经的坑：

- **IIIF 只认 `!2400,2400`**：旧实现只把这一种写法当尺寸段，而 seed 里存的全是 `full/!800,800/…`，于是 NGA / V&A / 荷兰国立的「原图」原样返回 800px 派生图。现在任何 `/full/<尺寸段>/` 都改写成 `/full/max/`——`max` 是 IIIF 的「整份文件」，用固定盒子反而会把大图压到盒子里（NGA 对 12012×16829 的扫描只给 4096 长边，V&A 的 2085×2500 会被 2400 盒裁成 2000×2400）。
- **故宫认不出域名**：旧判定查 `digicol.dpm.org.cn`，而实际图源在 `shuziwenwu-*.cos.ap-beijing.myqcloud.com`，于是原图走了「其它馆」分支，拿到的是 800×32 的缩略 jpg。现在 COS 域与 `imageMogr2` 参数都算故宫图源。

**尺寸记账**：`imageWidth/imageHeight` 记的是**下载目标那份文件**的像素（克利夫兰记 `print` 的 1970×3400，不是 TIFF，也不是 1915×3333 的 web 派生图）。2.5 之前有 323 条是展示图尺寸（其中 321 条直接写成 `800 × 800`，看起来像每幅画都是正方形），已用 `scripts/measure_master_dims.py` 逐条重测：IIIF 走 `info.json`（NGA 按 4096 盒折算），克利夫兰走开放 API 的 `images.print`，Met / 特列季亚科夫 / 故宫下载后直接量，结果存 `scripts/master_dims.json`，`--write` 写回 seed。

**文件格式按字节判定**：故宫的原图是 PNG，而 COS 的响应头仍写 `image/jpeg`。落盘前读 8 字节魔数决定 MIME 与扩展名，避免出现「扩展名 `.jpg`、内容 PNG、相册标 image/jpeg」的三重错位。

## 每月特展

**一题一展，一展一月**：与每日轮播共用 2026-01-01 的年历锚点，1 月到 12 月各挂一个明确的艺术史主题，翌年循环。`app/src/main/assets/collections.json` 是随包的 12 个展，**不设名额**：主题能匹配到多少幅就挂多少幅（当前 29–88 幅不等，全年 598 幅互不重复），全部出自署名可考的画家，并按创作年代排列。

| 月 | 主题 | 策展短句 | 年代跨度 |
|---|---|---|---|
| 1 | 文艺复兴：人回到画面中央 | 人，第一次成为尺度 | 1308—1514 |
| 2 | 北方文艺复兴：细节里的世界 | 每一寸都在说话 | 1432—1574 |
| 3 | 巴洛克：光与戏剧 | 一束光就是舞台 | 1590—1645 |
| 4 | 荷兰黄金时代：日常的光 | 光落在普通的一天 | 1625—1669 |
| 5 | 洛可可与启蒙：优雅的世纪 | 轻，也是一种重量 | 1717—1787 |
| 6 | 浪漫主义：自然的崇高 | 人站在风暴之前 | 1813—1850 |
| 7 | 现实主义：人间与土地 | 不美化，也不转开脸 | 1837—1907 |
| 8 | 印象派：追着光走 | 同一处风景，不同的时刻 | 1855—1892 |
| 9 | 后印象派：色彩的结构 | 颜色开始自己承重 | 1876—1917 |
| 10 | 英国绘画：从庚斯博罗到透纳 | 雾里的光与体面 | 1728—1863 |
| 11 | 美国绘画：新大陆的目光 | 从建国肖像到西部荒野 | 1756—1895 |
| 12 | 东亚绘画：线条与留白 | 不画满，才看得远 | 780—1899 |

**为什么改成主题展**：旧的「一馆一展」受各馆随包存量限制（故宫 10 幅、大都会 7 幅、特列季亚科夫 12 幅），凑不出 30 件；机械补足会把佚名习作挂上墙，题文也容易与作品错配。现在按「名家白名单 + 主题画家名单 + 年代区间」从两份随包数据里选片：每位画家每展最多 3 幅（候选池浅的展自动放宽到 4–6 幅）、全年最多 12 幅；排除 `Unknown / 佚名 / after … / Style of …` 等泛称，同画家同题名只留一幅，优先完整独立题名而非祭坛画的某一块板。故宫十件名作的作者原本写在中文题名里、年代只标朝代，脚本会把「韩滉五牛图卷」还原为 `韩滉 / 五牛图卷 / 780`。

**图片全部可达**：只用 `api.nga.gov`（IIIF）、Cleveland、V&A、Rijks、Getty、SMK、Mia 与故宫 COS 八个实测 200/206 的域。旧的 11 月大都会展依赖 `upload.wikimedia.org`，该域在构建机与部分手机网络被阻断，因此新数据集**完全不含 Commons URL**；10 月克利夫兰「纸上作品」替代展与 11 月七幅 Met 名作都随主题重建一并退役。展签上的署名也由单一馆名改为「N 位名家 · M 家开放馆藏」的跨馆借展说明。

### 展示与预缓存

探索页自上而下是**特展 → 检索框 → 展厅 chip → 分类 → 挂画墙**，三块前置内容同处一个滚动网格，特展不会被检索框压到屏外。特展不再是一张裁切封面：本月大卡是 **4 幅作品错落挂置的画廊墙**（画框 + 卡纸边 + 月份朱红印章 + 展签），其余 11 个小卡各挂 2 幅；点进专题页顶部是一整排 4 幅挂画，下面才是按年代排列的 30 幅作品网格。三种挂画构图按月轮换，每展另有自己的策展短句、跨馆借展署名与年代跨度，因此 12 个展各有辨识度。

图片**先缓存再看，但只在 Wi-Fi 下**：`ExhibitionImageCache` 在应用启动后用共享 OkHttp 客户端把图片下载到 `cacheDir/exhibitions/v3/`。`DailyApp` 注册 `ConnectivityManager.NetworkCallback` 实时推送计费状态——移动数据（或网络状态未知）时**完全不预下载**，缓存计划只是被记住；切回非计费网络自动续传，无需用户操作。下载中失去 Wi-Fi 会在下一个 16KB 数据块停下，最多多花一个块的流量。探索页特展条与设置页会显示「已暂停 · 等待 Wi-Fi / 正在缓存 N 张」及剩余体积估算，全部就绪后提示自动消失。用户主动浏览时仍按需联网加载单张，只是不批量预缓存。

**44 张封面随包兜底**：首次冷启动、清过缓存，或从不连 Wi-Fi 的设备上，上面的预热还没发生，特展条原本只能显示空卡。`app/src/main/assets/covers/` 随包 44 张 256px 封面（约 825 KB，`scripts/build_cover_thumbnails.mjs` 生成，与 `coverUrls()` 取到的 4 张完全一致），`CachedArtworkImage` 把它们画在真实图**下面**作底图：第一帧就有画面，640px 缓存或网络图解码后覆盖上去，离线时则一直留着。有本地缓存文件时跳过底图，不做多余解码。只剩克利夫兰 4 格因 CDN 无小尺寸档（`_web` 单张 653 KB）不进包；SMK 改走 `iip-thumb.smk.dk` 后已能取到，故宫两张也已包含（馆方版权，个人非商业使用）。

**清晰度与空间的平衡**：缓存只保留 640px「展墙图」，不存最高清主图。画廊墙、双图小卡与网格 tile 的实际显示尺寸都在这个范围内；详情页、缩放查看器与下载仍按需联网取 800px 回退图或 `viewerUrl` / `highResUrl` 高清图，不占缓存。按 598 幅各图片域实测采样：

| 落盘宽度 | 整套估算 | 相对 1024px |
|---|---|---|
| 1024px（旧） | ~112 MB | — |
| 800px | ~82 MB | −27% |
| **640px（现用）** | **~62 MB** | **−45%** |
| 480px | ~49 MB | −56%，3x 屏网格会糊 |

因此上限同步收紧为**单文件 4MB / 总量 96MB / 400 文件**（旧为 12MB / 180MB / 420 文件）。`CommonsImage.cacheUrl()` 还把 Mia 那幅 16.8MB 的 `_full.jpg` 主图换成固定 400px 档——它连旧的 12MB 单文件上限都过不了，等于永远缓存不上。缓存目录升到 v3 时会主动清掉 v1/v2 的旧大图，省下的空间是真实的。预热仍分两批：先「本月整展 30 幅 + 12 组封面 48 幅」，再补全年其余 282 幅。

UI 通过 `CachedArtworkImage` 把本地文件放在候选链首位，缓存落盘后经 `revision` 流触发重绘，因此进入探索页或任一专题页时图片已经在墙上；网络候选链仍在后面兜底，本地文件解码失败会自动回退。缓存写入是原子操作、按魔数识别真实格式并据此命名，CDN 错误页不会混入缓存。

数据管道：
- `scripts/build_thematic_collections.mjs`：**唯一**的特展构建入口。纯离线、确定性、幂等，输入 `seed_paintings.json` + `nga_paintings.json`，输出裸数组 `collections.json`；`--dry-run` 只试算不写文件。任一展为空、出现重复作品或不可达 URL 都会直接构建失败，不会静默凑数；`--stats` 可以只看各主题的候选规模。
- `scripts/archive/expand_collections.mjs` / `scripts/archive/build_collections_v3.mjs`：旧「一馆一展」时代的历史脚本，**不要再用于生成 `collections.json`**（后者会调 Yale Lux）。
- `CollectionDatasetTest` 守住每月一题、每展至少 1 件、全年 598 幅全局唯一（图片 / id / 作者+题名三重去重）、无匿名作者、题文与借展署名齐全、年代有序、图片域可达。

## 从标签继续

详情页不是终点：作者、馆藏、分类三处标签都可以点。

- **作者** → 该馆展厅，检索框预填作者名（用馆方索引的英文拼写）。手输中文时，检索框会先把常见画家的中文译名换成馆方英文名再查（`ArtistAliases`，如莫奈 → Claude Monet）；没有对应英文的纯中文词直接给空结果，不再把馆方描述里「顺带提到」该词的无关画作当成命中（故宫目录本身是中文，原样检索）。
- **馆藏** → 该馆展厅的默认陈列。
- **分类** → 同展厅内按「油画 / 版画 / 中国画 / 日本画 / 其他」过滤。

链接只在有去处时出现：大都会的作品没有对应展厅（图片域名被阻断，展厅已撤下），荷兰国立与特列季亚科夫的检索只过滤各自的浏览池，因此这三类作品的作者不可点——宁可没有链接，也不送到错误的馆。

## 技术栈

Kotlin 2.4.21（AGP 9.5.1 内建 Kotlin，不再应用 `org.jetbrains.kotlin.android`）· Compose BOM 2026.09.00 · **Navigation 3 1.2.1**（类型化 NavKey 路由 + 每页签独立回退栈）· **Glance 1.2.0**（桌面小组件）· Room 2.8.5（KSP 2.3.14）· DataStore 1.3.0 · WorkManager 2.12.0 · Retrofit 3.0 + OkHttp 5.5.1 · Coil 3.6.3（KMP，网络栈为独立构件）· kotlinx.serialization 1.13.0 · coroutines 1.11.0 · Gradle 9.9.1 / JDK 17。全部为各仓库当前最新稳定版（`scripts/archive/check_versions.sh` 一键复核，已归档）。

**Coil 3 迁移代价**：3.6 起 `OkHttpNetworkFetcher` 被标为 `@Deprecated(HIDDEN)`，无法再给图片请求注入自定义 OkHttp 客户端——图片走 ServiceLoader 默认栈，UA / 重试拦截器仅保留在 Retrofit 元数据链路上。特展的预下载因此走自建 `ExhibitionImageCache`（复用 `NetModule.shared`），UI 把本地 `File` 交给 Coil 解码；`proguard-rules.pro` 显式保留 `FileMapper` / `FileUriFetcher` / ServiceLoader 目标，避免 R8 把这条运行时模型链路裁掉。

**发布加固**：release 默认 R8 全模式 + `shrinkResources`（约 3.7MB arm64 split release，含 825 KB 随包封面；`outputs/mapping/release/mapping.txt` 供崩溃堆栈还原）；`baseline-prof.txt` 手写冷启动路径并随包 `profileinstaller` 安装；`enableOnBackInvokedCallback` 已开启（Android 15+ 预测性返回）。

**运行时约束**：seed 用 SHA-256 摘要判断是否需要重导入（仅变更时反序列化，进程内加互斥锁）；365 幅的展出顺序按数据集计算一次并缓存在 `DailyRepository`，避免每分钟重排；所有馆 API 共用一个 `OkHttpClient` 连接池（各馆仅用 `newBuilder()` 覆盖超时）；探索缓存按 key 精确查询、写入前清旧行并按 30 天裁剪；`collectAsStateWithLifecycle` 让后台不再维持 60 秒轮询；小组件未放置时不注册每日任务，砖墙位图按尺寸缓存。

## 目录结构

```
app/src/main/java/com/dailymasterpiece/app/
  data/db/          Room 实体、DAO、种子导入
  data/net/         各馆 API 与拦截器（UA、重试）
  data/repo/        DailyRepository、ExploreRepository、CollectionIndex、NgaIndex
  data/img/         CommonsImage（各馆 URL 规则、失败回退链与落盘专用的 cacheUrl）、ExhibitionImageCache（Wi-Fi 门控的特展图片磁盘预缓存）
  domain/           每日选片与期号
  ui/today|timeline|explore|detail|settings|nav|theme|common
  ui/detail/        DetailScreen、ShareCard（Canvas 分享卡排版）、ShareComposer（取图 / 落盘 / Intent）
  ui/explore/       ExploreScreen、CollectionScreen、ExhibitionArt（多图画廊墙 / 印章 / 展签）
  ui/common/        CachedArtworkImage（本地缓存优先的 Coil 图片组件）等共享组件
  ui/settings/      SettingsScreen、LegalScreen（代码许可 / 逐馆归因 / 隐私）
  notify/           每日推送与调度
  widget/           4×2 桌面小组件（Provider / 位图绘制 / 排版 / 调度）
app/src/main/assets/  seed_paintings.json、seed_poems.json、met_mirror.json、nga_paintings.json、collections.json、covers/（44 张 256px 封面）
scripts/             数据集构建与校验（build_thematic_collections.mjs 生成 12×30 主题特展）
LICENSE              MIT（仅覆盖代码与原创文字）
NOTICE.md            逐馆归因、数据再分发、第三方组件
PRIVACY.md           权限、相册写入、本地存储、联网暴露面
```

## 构建

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease            # R8 全模式 + 资源压缩（约 3.7MB arm64，产出 mapping.txt 供崩溃还原）
adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
```

首次启动会把 `assets/` 里的 365 幅画与诗句导入 Room（`daily.db`），之后按本地日期取片，不依赖网络。

## 测试

```bash
./gradlew :app:testDebugUnitTest          # 188 项单元测试（执行 3.9s）
./gradlew :app:compileDebugAndroidTestKotlin
./gradlew :app:assembleRelease            # 一并验证 R8 全模式下的本地文件解码链路
node scripts/verify_all.mjs               # 一键验收：数据集不变量 + 9 馆真图可达 + 单测（--fast 跳过 Gradle）
```

覆盖：每日选片与期号、放映顺序（馆别到期轮转 / 无成块重复 / 相邻两天不撞画家）、**今日页的换日语义（回溯选中当天内保持、跨零点第一次进入回到今天）**、图片 URL 规则、仓库缓存与降级、各馆响应解析、NGA 索引与数据完整性、小组件文案格式、详情页的分享与保存（诗句缺失不影响打开、制卡只生成一次并在交付后清空、卡片以 `每日一画-<标题>.jpg` 写进相册、保存失败只提示不丢页面），以及特展数据集不变量（12 主题 / 各展 1 件以上 / 598 幅三重去重 / 无匿名作者 / 题文与借展署名齐全 / 年代有序 / 图片域可达）与预缓存的 598 幅预热计划、封面取样、魔数校验、640px 落盘 URL、计费网络暂停与 Wi-Fi 续传（离线 OkHttp 拦截器，断言移动数据下零请求）。

## 数据管线

```bash
node scripts/seed.mjs build               # 唯一入口：按 24 个流派配额重建 365 幅（内联校验图片并量真实尺寸）
node scripts/seed.mjs verify --fast       # 改过 seed 之后必跑：数据集 + 9 馆真图 + 单测
node scripts/seed.mjs add <batch> --dry-run --report   # 加来源：先试算再落盘（批次在 scripts/swaps/<batch>.mjs）
node scripts/seed.mjs new <batch>         # 起一个新批次：生成脚手架，并列出可退役的 NGA 冗余槽
node scripts/seed.mjs batches             # 列出已有批次与各自的换片数
node scripts/copywriter.mjs               # 重写 365 段解读（build_curated_seed 已会调用）
python scripts/archive/scan_tretyakov.py          # 重扫特列季亚科夫 1,913 条含 pictureBig 的条目
python scripts/measure_master_dims.py --write  # 重测 365 件的母版像素并写回 seed（IIIF info.json / 克利夫兰 API / 实测下载）
python scripts/check_originals.py        # 逐馆取一件按下载规则取字节，核对尺寸与 seed 是否一致
node scripts/build_thematic_collections.mjs --dry-run  # 试算 12 个主题展，不写文件
node scripts/build_thematic_collections.mjs            # 重建 collections.json（纯离线、幂等）
node scripts/build_cover_thumbnails.mjs                # 重新生成随包 44 张 256px 封面（约 825 KB）
python scripts/archive/preview_share_card.py 0 318 235         # 桌面预览分享卡（PIL 近似，坐标与 ShareCard 对齐）
python scripts/build_nga_index.py nga.zip # 由 NGA 开放数据生成随包索引
```

`scripts/seed.mjs` 是这套管线的唯一入口，它只做转调，不复制逻辑：`build` → `build_curated_seed.mjs`、`verify` → `verify_seed.mjs` / `verify_all.mjs`、`rebalance` → `rebalance_seed.mjs`、`add` → `apply_swaps.mjs`。加**新来源**必须走 `add`，因为只有 `apply_swaps.mjs` 会在写盘前逐张校验图片魔数/字节数，并守「365 不扩容、画家不整位消失、流派块不留 1 件」这些不变量。

`scripts/archive/build_v3_seed.mjs`（旧「按馆别配额」入口）与 `scripts/archive/build_m2_seed.mjs` 只作历史留存（已归档）；重建日推一律走 `build_curated_seed.mjs`，它的输入是 `seed_canon.mjs` 里 22 个流派块的策展清单（每条 `[artistEn, 中文名, 标题提示, 来源, 年份?]`，来源取 `seed|nga|cle|va|tre`）。它把每条候选解析成真实馆藏条目、**在解析时就校验图片可达并量出 JPEG 宽高**；注意它量的是候选里那条 URL 的尺寸——对八个馆来说那就是 800px 展示图，所以量完还要跑 `measure_master_dims.py --write` 换成母版像素（2.5 起这条已成为固定两步，323 条 `imageWidth/imageHeight` 就是这一步纠正的）。`scripts/image_dims.json` 是全局尺寸缓存，`scripts/tretyakov_dims.json` 是那 18 张慢速量出来的俄国图尺寸，靠它们重建从 10 分钟降到约 1 分钟。

特展构建细节见上文「每月特展 · 数据管道」：`build_thematic_collections.mjs` 是唯一入口，输入两份随包数据、输出 12×30 的裸数组；旧的 `scripts/archive/expand_collections.mjs` / `build_collections_v3.mjs` 只作历史留存（已归档），不再生成 `collections.json`。

`build_nga_index.py` 的输入取自 `github.com/NationalGalleryOfArt/opendata`（CC0）：

```bash
curl -L -o nga.zip https://codeload.github.com/NationalGalleryOfArt/opendata/zip/refs/heads/main
```

## 版本记录

| 版本 | 主要变化 |
|---|---|
| 2.12.4 | **探索页搜索与馆名两处修正**：搜索无结果时不再借浏览缓存冒充「离线 · 24 件」；切换展厅会先重建新馆的浏览池（旧实现保留上一馆的池，清空搜索后会在盖蒂 / V&A 名下露出克利夫兰的画）；浏览与搜索各自维护 loading，清空查询不再留下转圈；中文画家名按 `ArtistAliases` 换成馆方英文名再查，纯中文无别名词直接空结果。馆名统一收进 `Museums`：`ngaidx-` 特展作品不再误报克利夫兰（466/598 幅），日详情徽标补齐国家美术馆 / SMK / 故宫，馆藏信息按 NOTICE 逐馆标 CC0 / CC BY / 馆方版权，含故宫或特列季亚科夫的特展不再自称「开放馆藏」；耶鲁展厅的归因补上 YUAG（此前只写了 YCBA）；许可页的 322 / 43 与逐馆 157 / 89 / 26 / 25 / 10 / 9 / 6 按 `artwork_history.json` 重算（旧稿停在 NGA 210 / Getty 18 / V&A 5），NOTICE 来源表补齐 SMK、荷兰国立与特列季亚科夫，封面改「约 0.8 MB」 |
| 2.12.3 | **今日页取到的画直接喂给小组件**：墙上那幅画由 Coil 以 1080px 取回并解码后，`PaintingFrame.onLoaded` 把同一张 Bitmap 交给 `WidgetSchedule.onTodayPaintingLoaded`——先用 `resolveTodaySnapshot` 核对 `painting_id`（回溯日不写、跨零点不串画），再经 `WidgetImageStore.storeFromApp` 缩放/压缩成 `src_<id>_v8.img` 并立即 `updateAll`。此前小组件要在 800px 上再取一次：Rijks 这类「每种尺寸都重渲母版」的馆冷请求 2.6–7.7 秒，inline 的 20 秒预算常整段失败，worker 接着吃 30/60/120/240 秒退避，于是 App 里画早就挂上、桌面却要等几分钟。现在这条路径不联网、不动快照，只填源图缓存 |
| 2.12.2 | **小组件取图不再被慢馆拖死**：候选链改为 800 / 640 / 400 并把渲染预算按候选均分——Rijks 的 `iiif.micr.io` 冷缓存下 800px 要 2.6–7.7 秒，旧逻辑让第一个候选吃完整段、640/400 从未有机会；同时特列季亚科夫先取同目录 `thumb/<name>_x2.jpg`（约 35KB，1–2 秒）再回 270–450KB 的 big 文件；不再把存量的 `full/max` 母版当作小组件候选。修掉 `painting_id = 0` 被当成缺失哨兵的 bug（数据集 id 从 0 开始，那一天会每次渲染都重解析） |
| 2.12.1 | **小组件快照按数据集失效**：此前只比日期，2.12 换进 40 件后同一天在新数据集里已指向另一幅画，面板却拿着旧 `painting_id` 与盘上旧 `src_` 判「已就绪」，当天一直不刷新。快照新增数据集戳 `versionCode:seedDigest`，`refreshIfStale` / `resolveTodaySnapshot` 任一不匹配就重解析并重取图；明天的预下载同样带戳，零点不再把旧数据集的 `next_` 提升为今天 |
| 2.12 | **每日推荐换进 40 件名作**：12 件 SMK（并把 1870–1905 的丹麦单独立为 `丹麦现实主义` 块）、8 件 Getty 油画、4 件 V&A 油画、6 件特列季亚科夫、10 件荷兰国立（《夜巡》《倒牛奶的女仆》等）；只换不扩容，365 与配诗的一比一契约不变，NGA 占比 54% → 43.0%，九馆 296 位画家；工具链收口为 `scripts/seed.mjs`（`build`/`verify`/`rebalance`/`add`/`batches`/`new`），换片走通用引擎 `apply_swaps.mjs` + `scripts/swaps/<batch>.mjs`，17 个一次性脚本归档到 `scripts/archive/` |
| 2.8.1 | **推送发出时同步刷新小组件**：`NotificationWorker` 在发出当日通知后调一次 `WidgetSchedule.refreshNow`。零点闹铃正常时这一步只是一次廉价重绘；零点被 force-stop / 厂商清理掉、或预下载失败时，小组件会在通知到达的那一刻换成当天画作，不再等到下一次打开 App |
| 2.8 | **推送和小组件换日改用 `AlarmManager` 触发**：原来的 `PeriodicWorkRequest` 在 Doze 下会被推迟到维护窗口，08:00 的推送常拖到 9:30，00:05 的换画也会晚。现在推送由 `DailyPushReceiver` 收闹铃后只做「入队 + 重排」，通知本身仍在 `NotificationWorker` 里执行；小组件由 `WidgetFlipReceiver` 在 00:05 触发热更新，原来的每日周期任务保留作兜底。**画作源图提前一天预下载**：`WidgetPrewarmWorker`（每日 20:00 + 每次 App 前台刷新后）把明天的图存成 `next_<id>`，零点 `ensure` 直接改名为 `src_<id>`，不再等 2–20 秒的馆方响应，小组件不再停在占位图；预热门失败时仍有联网回退，不会空着。开机 / 应用更新 / 改时间都会重排闹铃 |
| 2.7 | **换日兜底移到 App 前台**：进程夜里没被回收时 `DailyApp.onCreate` 不会再跑，小组件就可能一直停在昨天的画作上。现在每次 `MainActivity.onResume` 都会校验一遍（一次 prefs 读取 + 一次文件 stat），发现当日快照或源图缺失就补一次 worker；今日页的「回溯选中日」从相对 offset 改为「绝对日期 + 选择日」，跨零点不再把昨天顶成今天，新一天第一次进入始终是当天的画 |
| 2.6 | **桌面小组件不再在渲染里联网**：`provideGlance` 只读磁盘（一次 prefs 快照 + 一份裁切缓存），下载挪到 `WidgetUpdateWorker`，先取图再 `updateAll`；落盘改为「当日一幅源图 + 每个尺寸一份裁切」，改尺寸不再重下；网络预算从广播的 10 秒放宽到 worker 的 30 秒，并补了馆方主机的候选回退（NGA / 克利夫兰 / 盖蒂 / V&A 等，原来只有一条 URL）；种子 SHA-256 校验按进程记忆；小组件 `updatePeriodMillis` 改 30 分钟，兜住 Doze 把零点刷新推迟的情况 |
| 2.5 | **「下载原图」真的取母版**：IIIF 的尺寸段统一改 `/full/max/`（NGA / V&A / 荷兰国立不再回落 800px），故宫改按 COS 域 + `imageMogr2` 识别并去掉裁剪参数拿 PNG 原件；`imageWidth/imageHeight` 323 条由展示图尺寸改为下载目标像素（原 321 条写成 800×800），按钮标注与实际文件一致；相册落盘按字节魔数定 MIME 与扩展名。桌面小组件改为 OkHttp 直取当日画作（不再经过 Coil），Provider 改 `exported="true"`，缓存被系统清掉后当天也会重取而不是停在占位 |
| 2.4 | 详情页第二段由通用观看提示改为**创作与流传小史**：322 件据馆方公开文本改写（NGA 210、克利夫兰 89、Getty 18、V&A 5），逐件注明来源与链接，馆方写「可能」处保留推测语气；其余 43 件因缺少可核实文本保留原提示。同步更新 NOTICE / 应用内许可页 / LICENSE 的权利说明 |
| 2.3 | 详情页「分享成图 / 保存为图片」居中并排：画作 + 元数据 + 诗句合成 1080×1920 卡片，一个走 `FileProvider` 交给系统分享，一个直接写进 `Pictures/每日一画/`；365 幅按 22 个流派重新策展（佚名 0 件、单画家 ≤5 件、每位画家只留代表作），画框与卡纸改黑；放映顺序改为按馆「到期」轮转，消除重策展后出现的「连续 55 天同一家馆」 |
| 2.2 | 12 个每月主题特展（598 幅不重复）；展墙图降到 640px（缓存总量 −45%）；小组件与每日推送 |
| 2.1 | 时间线回溯、九馆探索展厅、三套主题 |

## 已知限制

- **馆源可达性（构建网络实测，两个 TLS 栈交叉验证）**：
  - 克利夫兰 `openaccess-api` / `openaccess-cdn`：可用；
  - 大都会：元数据 200，`images.metmuseum.org` 握手被重置（ECONNRESET），图片全部不可取——每日推荐中的 6 幅 Met 作品改走 `collectionapi.metmuseum.org` 同域端点（实测 6/6 为 200），展厅已撤下（代码路径保留）；
  - 芝加哥艺术博物馆：`api.artic.edu` 与 `www.artic.edu/iiif` 均返回 Cloudflare 403（换 UA、Referer、HTTP/1.1 均无效），暂不可接入；
  - 第二轮候选（全部不可接入）：**惠特尼**接口匿名可用（27,438 件、图片域 `whitneymedia.org` 可达），但 API **没有任何版权字段**，抽样里明确在版权期的作品（利希滕斯坦等）连 © 都不写，无法机器筛出公版——其强项恰是 20 世纪美国现代艺术，为守住“公共领域绘画”的定位而不接入；**MoMA** 需申请 Key（无 Key 一律 404）；**SFMOMA** 的三个 API 域名 DNS 已全部失效（接口下线）；**普林斯顿** 藏品站重建后旧 API 路径全部 404/403，页面为 JS 壳无接口线索；**沃尔特斯** `api.thewalters.org` 对浏览器 UA 也返回 Cloudflare 403。第三轮候选同样全部出局：**巴黎博物馆联盟** GraphQL 端点 403（需申请 token）；**泰特** GitHub 元数据集（CC0）仍在，但**不含图片**（泰特图像本体受版权限制），对图片优先的应用无意义；**芬兰国家美术馆** `api.fng.fi` DNS 失效、v1 端点 403（需 GitHub 申请 Key）；**挪威国家博物馆** V1 已退役、V2 未上线，DigitaltMuseum 接口 404 且多为 CC BY-NC-ND；**阿尔贝蒂娜** 未发现公开 API（藏品页路径均 404）；**Europeana** 需免费 Key（`api2demo` 仅限测试），且作为聚合器图片分散在各机构服务器，接入前必须按 `edm:rights` 只留 CC0 并逐域验证图片可达。**哈佛艺术博物馆**（第四轮，待 Key）：元数据 API 401（需免费 Key，官网表单申请、邮件发放）；真正的图片域是 `images.harvardartmuseums.org`（IIIF，`ids.…` 那个域不存在），图片由 CloudFront 签名 Cookie 保护——从任意 `harvardartmuseums.org` 页面取 `CloudFront-Policy/Signature/Key-Pair-Id` 三枚 Cookie（`domain=.harvardartmuseums.org`、`Max-Age=3600`）后图片即 200，已实测。`imagepermissionlevel=0` 可筛公版；IIIF manifest 匿名可读但内嵌图片同样要签名。**结论：拿到 Key 即可接**，实现需带"Cookie 过期自动重取"的图片拦截器。另外：荷兰国立官方 Search API **需要 Key**（匿名不可用，匿名 Linked Art 端点的 `q/text/search/query` 参数全部 400，因此第 III 展厅维持"仅浏览"）。
  - 史密森尼：已接入为常驻展厅（SAAM / 国家肖像馆 / 赫希洪三个艺术馆，4,904 幅有图绘画）。Key 来自 api.data.gov，写入 `local.properties`（git 忽略）经 `BuildConfig` 注入——**没有 Key 时该展厅自动隐藏**，不会出现空房间。两个坑已绕过：`fq` 参数被端点忽略，所有限制必须写进 `q`；Freer 亚洲馆在此接口下一张图都没有。
- 荷兰国立的 Linked Art 检索拒绝 `q` 参数，该展厅只可浏览，搜索时在已取回的浏览池内本地过滤；特列季亚科夫同理（其 `q`/`author` 参数会被存进 filter 但查询逻辑从不使用，靠响应 `debug` 字段回显确认），且 `my.tretyakov.ru` 属非正式接口，无官方稳定性保证。
- **明尼阿波利斯（Mia）**：`search.artsmia.org/{query}` 匿名 Elasticsearch，查询词是路径段；响应不带图片链接，需用 `Cache_Location` + `Primary_RenditionNumber` 拼 `img.artsmia.org/web_objects_cache/...`（`_400.jpg` 网格 / `_full.jpg` 原图，实测可达）。每条查询客户端过滤 `public_access=1 + image=valid + rights_type="Public Domain"`（`painting` 检索前 200 条里仅约 138 条满足）。
- **普希金博物馆（可选后续）**：官方 `pushkinmuseum.art/json/masterpieces.json` 可用（97 件杰作、55 幅绘画、双语字段、图片实测 200），量小，可按 NGA 模式做随包离线索引；文化部平台 opendata.mkrf.ru 直连超时，izi.Travel（导览）、PRO.Культура（活动，需 apiKey）、rusmuseumvrm（无 API）、冬宫（无公开 API）均不符合馆藏图片需求。
- NGA 展厅是随包快照（2,916 幅），不是实时馆藏；新增作品需重跑脚本并重新打包。4,455 件绘画中仅 2,916 件有开放主图，标题与作者保留英文原文。
- **耶鲁 Lux 的版权解析（历史问题，仍在应用内生效）**：旧的 10 月「英国水彩与透纳」月展曾因构建机静默丢弃全部候选，改用克利夫兰「纸上作品」替代展。根因不是 node fetch：Yale 的 IIIF manifest 把 `Image Use Rights` 放在画布图片层 `items[].images[].metadata`，顶层 `metadata` 只有 `Copyright Statement`，旧解析器只查顶层。`scripts/archive/yale_lux.mjs` 曾改为全文查找（已归档）（并接受顶层 CC0 URI），应用内 `ExploreRepository.yaleRights` 同步修复并补了回归测试。主题展重建后 `collections.json` 不再依赖 Lux，10 月已是「英国绘画：从庚斯博罗到透纳」；应用内耶鲁展厅走运行时 Lux 请求，与特展数据是两条独立链路。
- **Wikimedia Commons 图源（现已退出数据链路）**：旧的 11 月「名作的源头」与早年的 Met 每日画作都依赖 Commons。`Special:FilePath` 只是到 `upload.wikimedia.org` 的 302，主站被阻断时连重定向都拿不到；`CommonsImage` 因此改为直接构造 `upload.wikimedia.org/wikipedia/commons/thumb/<h1>/<h2>/<name>/<width>px-<name>` 静态缩略图，并给出「CDN 缩略图 → FilePath → 原图」回退链。主题特展与每日轮播现在都**不含任何 Commons URL**，`met_mirror.json` 与相关代码只为已撤下的大都会展厅保留，日常路径不再经过它。
- **特展预缓存需要 Wi-Fi，只有封面随包**：`collections.json` 只有 URL，598 幅 640px 展墙图首次启动后在非计费网络下用共享 OkHttp 客户端下载到 `cacheDir/exhibitions/v3/`。首次冷启动、清过缓存、全程移动数据或完全离线时，本地文件尚未落盘，UI 会回退到网络候选链；**44 张随包封面在此刻接管**，特展条不再是空的，但看不清细节——那是 256px 占位图，不是正式展墙。只有克利夫兰的 4 格没有占位，仍靠网络。缓存总量 140MB / 700 文件封顶，超出按最久未用淘汰，系统也可在存储紧张时回收 `cacheDir`。查看详情 / 缩放 / 下载的高清大图始终走网络，不写入缓存。
- **主题特展是随包快照**：12×30 幅全部来自随包的 365 幅每日 seed 与 NGA 2,916 幅开放数据索引（其中 291 幅来自 NGA），不是实时馆藏；「知名」由脚本内的名家白名单与主题画家名单决定，未接入外部权威名作榜单。新增或替换作品需重跑 `build_thematic_collections.mjs` 并重新打包。
- 推送与小组件换日改由 `AlarmManager.setAndAllowWhileIdle` 触发（推送默认 08:00，小组件 00:05）。它能在 Doze 中唤醒，但**不是精确闹钟**（未申请 `SCHEDULE_EXACT_ALARM`），系统仍可能做几分钟的整点对齐；部分厂商的省电策略会额外延后。若闹铃被强制停止 / 厂商清理掉，打开 App 会重排，且当天推送在时间点后 60 分钟内打开 App 会补发一次（跨天不会补）。
- 小组件的画作源图会在前一天预下载（每日 20:00 的周期任务，以及每次前台刷新之后的空闲时机），零点只做本地改名、解码与裁切，所以正常情况下换日不再出现占位空白。预下载失败（夜间无网 / 周期任务被系统顺延）时，零点会回退到联网取图，仍可能出现 2–20 秒的占位图；下一次前台 `onResume` 或 20:00 的任务会继续补。
- 小组件圆角由启动器裁切（Android 12+），Android 11 及以下为直角。

## 许可与致谢

| 对象 | 状态 | 文件 |
|---|---|---|
| 源代码、策展文案、诗词选句与界面 | **MIT** | [`LICENSE`](LICENSE) |
| 据馆方文本改写的作品小史（322 条） | NGA / 克利夫兰 / SMK / 荷兰国立为 CC0；Getty 为 **CC BY 4.0**（署名 The J. Paul Getty Museum）；V&A 限**非商业**；特列季亚科夫为馆方版权（仅个人研习）。不是馆方官方译文 | [`scripts/artwork_history.json`](scripts/artwork_history.json) |
| 馆藏图像 | 版权归各馆；多数为 CC0 / 公有领域，故宫与特列季亚科夫为馆方版权 | 客户端运行时直连，仓库不再分发 |
| 随包数据集（五个 JSON + 44 张封面） | 元数据多为 CC0 / 公有领域；封面中含故宫两件，版权归馆方，个人非商业使用 | [`NOTICE.md`](NOTICE.md) |
| 你的数据 | 不收集 | [`PRIVACY.md`](PRIVACY.md) |

- **逐馆归因**：12 家机构的接入方式、图像权利状态与条款链接见 `NOTICE.md`。应用内「设置 → 许可 · 归因 · 隐私」是同一份清单，可离线查看（`LegalScreen`）。
- **MIT 的边界**：只覆盖代码与本项目原创文字。馆藏图像、馆方元数据、据馆方文本改写的作品小史、第三方组件（Compose / Coil / OkHttp / Retrofit / Room / Navigation 3 / Glance，均为 Apache-2.0）不在其中。
- **作品小史**：322 条的创作与流传信息依据馆方公开文本改写，逐件记录来源与链接于 `scripts/artwork_history.json`；Getty 的 26 条按 CC BY 4.0 署名，V&A 的 9 条仅限非商业使用，特列季亚科夫 6 条仅个人研习。馆方写「可能」「据称」处保留推测语气，不补写来源中没有的细节。
- **数据再分发**：五个 JSON 的元数据可自由再分发，保留本文件与署名即可；故宫与特列季亚科夫两馆条目**不在开放许可内**，公开发布前请取得馆方授权或删除对应条目。批量抓取馆方服务器仍需遵守各馆 API 条款。
- **隐私**：无账号、无广告、无统计/崩溃 SDK、无自建服务器；三个业务权限（`INTERNET` / `ACCESS_NETWORK_STATE` / `POST_NOTIFICATIONS`）逐条说明见 `PRIVACY.md`，保存相册仅在点「保存」时写入 `Pictures/每日一画/`。
- 应用与上述任何机构**没有隶属或合作关系**，也未获其背书。**本项目不用于商业用途，仅供个人学习与研究**：作者本人不上架、不收费、不接广告。
