# 每日一画 · Daily Masterpiece

一款 Android 应用：每天一幅画，配一句古典诗词——**不限于名家名作**，冷门佳作同样上榜。每年一册 365 天不重复的每日推荐（年份写进作品 id，新年换新池、旧年整册保留），可回溯的时间线、36 家博物馆（20 家设门馆 + 16 家仅检索馆）的全馆检索与十九道入口门（配置 Smithsonian Key 后二十道）、一枚 4×2 桌面小组件，以及详情页的「分享成图」：画作、元数据、完整简介与诗句排成一张 1080 宽、至少 1920 高的竖版卡片（简介多时自动加高），经系统分享面板发到社交平台。

> **本项目不用于商业用途，仅供个人学习与研究。** 代码以 MIT 发布，但作者本人不将其上架、不收费、不接广告，也不用于任何经营行为；图像与馆藏元数据的权利仍归各馆，详见 [NOTICE.md](NOTICE.md)。

- 包名 `com.dailymasterpiece.app` · 版本 2.27.0 (versionCode 57)
- minSdk 26 / targetSdk 37 / compileSdk 37.2 · Kotlin 2.5.0-RC2（AGP 9.6 alpha07 内建 Kotlin）+ Jetpack Compose

## 下载

- 当前版本 APK：[DailyMasterpiece-v2.27.0-arm64.apk](releases/DailyMasterpiece-v2.27.0-arm64.apk)（arm64-v8a，4.3 MB，Android 8.0+）
- SHA-256：`0b84d669459b0f5921aa24a19853b75afe10ffdf7b217dbb2212fb07b2aa26af`
- 安装：手机直接下载安装，或连接设备后执行 `adb install -r releases/DailyMasterpiece-v2.27.0-arm64.apk`。

## 功能

| 模块 | 说明 |
|---|---|
| 今日 | **今日 Tab 的根就是作品详情页**：画作、展签、诗句、下载与动作轨同页，不再有独立首页，也没有「今日 → 详情」的二跳；**画框按原画画布比例自适应**（横画不再被竖向画框裁掉两侧，竖画也不会压扁），**卡纸内容窗口正好等于原画比例，画面不会在画框里再套一层 letterbox**；宽高比 ≥5:1 的长卷不装框，走可左右拖动的 `HandscrollStrip`；画框 / 卡纸由 Compose 1.14 光照照亮，画布本身不加高光；回溯任意一天走时间线 |
| 详情 | 与今日同一套实体装裱画框，**画框按原画画布比例自适应，卡纸内容窗口正好等于原画比例，不再用固定 440dp 的灰色底板，也不在画框里二次留白**；可缩放高清大图（双指缩放至 4×、双击切换、松手不越界）、元数据（作者 / 年代 / 材质 / 尺寸 / 馆藏号）、两段式解读（墙签 + 创作与流传小史）；**作者 / 馆藏 / 分类可直接跳进对应展厅**，可下载馆方母版原图到相册——按钮上标的尺寸就是实际落盘那份文件的像素（见下文「下载原图」）；诗句排在解读之后、下载之前，不铺底色、不做卡片；下载按钮下是四格动作轨——**沉浸 / 分享 / 保存 / 收藏**（收藏状态从 Room 读，不做乐观翻转）；从探索卡片以共享元素放大进入，画作背后有画廊光池。**沉浸时底栏 / NavRail、暗角与系统栏一起隐藏，画作按位图原始像素 1:1 起始而不是 fit 到屏幕，超出部分单指拖动，双指缩放仍可用，轻点退出** |
| 时间线 | **顶部是「收藏 · N」横条**（有收藏才出现，78dp 装裱小样 + 标题 + 画家，点开进详情；取消收藏后立刻消失，不需要刷新）；下面是近 30 天历史列表，按月分组，今天用 `accent` 标记，点任意一行跳回该日；顶部日历 chip 已删除 |
| 探索 | 36 家馆藏的全馆检索（20 家设门馆 + 16 家仅检索馆，仅检索馆不设门图）与挂画墙：**页首是 12 个每月流派特展**（各展 36 幅、全年 432 幅不重复、多图画廊墙、图片预先缓存）；检索框下方的**博物馆入口默认十九扇可见门图**（配置 `SI_API_KEY` 后二十扇；只要馆里有画就设门，不再按馆藏规模或条款隐藏入口，版权状态逐馆标注在详情与声明页；360px WebP、馆名 + 代表作署名、选中的馆换成墨色展签 + 朱红小印），首帧/飞行模式就有画面，不需要先点进馆再等图；检索框是**全馆检索**——一次并发查 36 家博物馆并在结果返回时逐馆上墙，不受当前选中的博物馆限制；分类筛选只作用于浏览；**聚焦空搜索框会显示最近 8 条查询，点一条即可重搜，可一键清除**；查询级缓存与离线降级；检索会把常见中文画家名（莫奈、梵高、伦勃朗……）换成馆方英文索引再查；支持下拉刷新 |
| 桌面小组件 | 4×2：左侧当日画作（**列宽按画布比例自适应，在面板 52%–70% 之间取值；伦敦国家美术馆这类不可裁切的来源严格等比、宁可窄一点也不切构图，画面缩放到顶到底铺满左栏，不留黑边**，也不压任何文字），右侧砖墙展签自上而下为标题 / 「画家 · 年代」/ 馆名，**日期与星期钉在底边**：左端 `11/14`、右端 `星期六`；标题按剩余高度取 2–4 行，并用与渲染一致的 sans-serif、按系统字号实测排版，长标题不再被省略号截断；点按进入今日页。当日画作优先复用今日页 Coil 已解码的那张（`storeFromApp` 直接落盘），没有才由共享 OkHttp 按 `CommonsImage` 的候选链逐条回退；源图与裁切都缓存在 `noBackupFilesDir/widget/`，并优先复用 `DailyImageCache` 的 960px 文件。**换日由 `AlarmManager` 在 00:05 触发**，而画作源图在前一天就已预下载，零点只做解码与裁切；**推送发出时再刷新一次**，零点那次失败也能在通知到达时补上；Android 15+ 在小组件选择器显示生成的实时预览 |
| 通知 | 每日定时推送当日画名与诗句（时间可改，默认 08:00；`AlarmManager` 触发，Android 13+ 首次启动申请权限） |
| 设置 | 推送开关与时间、下载画质；**存储与缓存**区块把可清理的特展墙图 / 通用图片与保留的每日离线画作 / 小组件分开显示，清理前二次确认。（主题切换已移除，全应用只有一套「暗厅」配色） |

### 2.15.x 的预览能力（2026-11-30 起）

- **共享元素 + Nav3 转场**：`AppNav` 用 `SharedTransitionLayout` 包住 `NavDisplay`，Tab 切换走 Material 3 的 `FadeThroughNavigationTransitions`，详情推入 / 返回走 cross-fade（`fadeIn` / `fadeOut`），不用 `HorizontalSharedAxisNavigationTransitions`；**只有探索卡片 → 探索详情**通过 `sharedArtworkModifier` 形变，今日 Tab 的根已经是详情页，没有第二跳；时间线收藏横条也不接共享元素。
- **Material 3 MotionScheme**：主题使用 `MotionScheme.expressive()`；详情页心形收藏用 `fastSpatialSpec` 的弹簧，底栏 tint 用 `fastEffectsSpec` 过渡。
- **Glance 生成预览**：`ArtworkWidget` 声明响应式 `previewSizeMode` 与 `providePreview`，API 35+ 由 `GlanceAppWidgetManager.setWidgetPreviews` 发布从真实渲染路径生成的预览；预览模式不联网、不触发 worker。
- **探索下拉刷新**：`PullToRefreshBox` 包住挂画墙，指示器使用 M3 1.6 的 `PullToRefreshDefaults.LoadingIndicator`。
- **Compose 1.14 光照**：`Modifier.galleryLight` 用 `DirectionalLight` 主光 / 补光 + `SurfaceMaterial` + `SurfaceGeometrySpec.convex` 照亮画框、卡纸和展签；`GalleryLightPool` 用径向渐变 + `SpotLight` + `illuminate` 给详情页画作背后打一束有边界的墙面光；**只照画框、卡纸、展签与墙面，不照画作本身**，API 33 以下自动退回无光照。
- **edge-to-edge 与无障碍**：`WindowCompat.enableEdgeToEdge` 真正铺满系统栏；墙面恒为深色，状态栏 / 导航栏图标恒为浅色；详情页用 `traversalIndex` 固定 TalkBack 顺序——下载 → 沉浸 → 分享 → 保存 → 收藏（下载按钮是 1，动作轨从 2 到 5）。

### 2.16.0 的 Telegram 式改进（2026-12-04）

参考 [Telegram Android](https://github.com/DrKLO/Telegram) 的设置与缓存组织方式，只借鉴产品与架构做法，不复制其 GPL-2.0 源码：

- **最近搜索**：搜索框聚焦且为空时显示最近 8 条查询；提交搜索或点最近项都会把查询移到最前，忽略大小写去重；可一键清除。历史存 DataStore（`recent_searches`），由纯 Kotlin 的 `RecentSearches` 做 trim、空白压缩、48 字截断和控制字符清洗，`ExploreViewModel` 通过 `SearchHistory` 接口读取，不直接依赖 Android。
- **存储与缓存**：设置页新增“存储与缓存”，分开展示特展墙图 / Coil 通用图片（可清理）与每日离线画作 / 小组件（保留）；清理范围仅限可重建图片，收藏、历史、设置和已保存图片不动。`ExhibitionImageCache.clear()` 用 generation 防止清理时旧下载回写；`ImageCacheStore` 统一统计与清理，Coil 的 disk/memory cache 一并释放。

这两项都不新增依赖、不改 Room schema；Telegram 的聊天协议、账号体系和云端媒体管线没有引入。

## 数据来源

每日推荐共 365 幅，来自十六家机构（伦敦国家美术馆 92、华盛顿国家美术馆 91、普希金 31、克利夫兰 28、施泰德 22、特列季亚科夫 19、盖蒂 14、瑞典国立 13、耶鲁 12、丹麦国立 12、惠特尼 10、荷兰国立 9、故宫 5、大都会 4、V&A 2、卢浮宫 1）。2.19.0 起全年按**历法**重新策展（`scripts/curated/m01–m12.mjs` + `scripts/build_year_seed.mjs`）：每一天固定对应一幅画与一句诗，节气与节日是锚点——大雪是广重《庄野暮雪》，冬至是库因吉，平安夜是波提切利《神秘圣诞》，跨年是透纳《无畏号》，立冬是苏里科夫《近卫军临刑的早晨》；闰年的 2 月 29 日重复 2 月 28 日，其后的日期都不漂移。名画与冷门佳作并置：库因吉的《第聂伯河上的月夜》、萨夫拉索夫的《白嘴鸦归来》、雷斯达尔与特尔·博赫的冷门作品，与莫奈、梵高、伦勃朗同样排进 365 天；同一作品全年只出现一次，365 句诗也全年不重复，每句诗下附一段配对说明和一句赏析。365 段简介均为「展签 + 观看小记」两段原创文字（60–260 字），逐条对照原作图像核过；同一馆最多连续两天。图像权利状态**并不一致**：多数为 CC0 / 公有领域，故宫、特列季亚科夫、普希金、卢浮宫与惠特尼为馆方版权，盖蒂作品说明为 CC BY 4.0，伦敦国家美术馆为 CC BY-NC-ND 4.0，逐馆说明与条款链接见 [NOTICE.md](NOTICE.md)。

| 机构 | 数量 | 接口 |
|---|---|---|
| 华盛顿国家美术馆 | 145 | GitHub `NationalGalleryOfArt/opendata`（CC0）离线索引 |
| 克利夫兰艺术博物馆 | 95 | `openaccess-api.clevelandart.org`（CC0） |
| 盖蒂博物馆 | 26 | `www.getty.edu/art/collection/api/search`（未公开文档的 JSON 检索）+ IIIF manifest |
| 丹麦国立美术馆（SMK） | 25 | `api.smk.dk/api/v1/art/search` + `iip-thumb.smk.dk` IIIF（原 `iip.smk.dk` 30s 超时，2.16.2 起统一改写缩略图主机） |
| 特列季亚科夫画廊 | 23 | `my.tretyakov.ru`（非正式接口；图片走 `cdn.tretyakov.ru` 的 `pictureBig`） |
| 维多利亚与阿尔伯特博物馆 | 12 | `api.vam.ac.uk/v2`（1930 年前作品；图片走 `framemark.vam.ac.uk` IIIF） |
| 大都会艺术博物馆 | 6 | `collectionapi.metmuseum.org`（对象 JSON + 同域图片端点） |
| 荷兰国立博物馆 | 16 | `data.rijksmuseum.nl` Linked Art（仅公有领域绘画） |
| 故宫博物院 | 5 | `digicol.dpm.org.cn` `POST /cultural/queryList`（绘画类目） |
| 施泰德美术馆 | 6 | `sammlung.staedelmuseum.de/api/search`（CC0 元数据，公有领域图像） |
| 普希金造型艺术博物馆 | 6 | `collection.pushkinmuseum.art` 对象 API（馆方版权，图片长边 ≤800px，须回链） |

流派分布（每块一名额，块内交替馆别，2.12 实测 24 块）：巴洛克 37、荷兰黄金时代 28、浪漫主义 / 印象派各 24、后印象派 21、现实主义 / 巡回展览画派各 20、中国画·明清 18、文艺复兴早期 / 北方文艺复兴 / 浮世绘各 16、洛可可 14、文艺复兴盛期与威尼斯 13、象征主义 12、拉斐尔前派与学院派 / 美国现实主义与印象派各 11、新古典主义 / 现代主义前夜各 10、丹麦现实主义 9、丹麦黄金时代 / 18 世纪英国各 8、哈德逊河派 7、样式主义 / 中国画·宋元各 6。按品类：油画 305、中国画 24、版画 20、日本画 16。

明尼阿波利斯（Mia）在每日轮播里没有位置：它的图片只有 400px 与 52MB 两档，没有适合 748px 小组件主图的中间档，因此只保留在探索页的展厅（见下方展厅表）。Art Institute（Cloudflare 403）只做过探测、未接入。耶鲁的 Lux 接口 2026-11 起返回 WAF challenge，2.16.2 改用随包 24 件 IIIF 精选索引兜底；SMK 的 `iip.smk.dk` 曾 30s 超时，2.16.2 改走 `iip-thumb.smk.dk` 恢复；史密森尼的 800px 图仍慢，仅在配置 `SI_API_KEY` 时进入探索页。大都会改走 API 同域图片端点；瑞典国立以 187 幅随包 PD 油画新增。

**大都会的图片不在 `images.metmuseum.org` 上取**：那是 Imperva 后面的一台，DNS 正常（`45.60.83.20`）、TLS 握手直接被丢，HTTP 80 只回空响应，任何改写 URL 的路子都无效。但**同一台 API 主机**也发图片：

```
https://collectionapi.metmuseum.org/api/collection/v1/iiif/{objectID}/main-image
```

返回 200、`image/jpeg`、长边约 1200px。这条路是社区数据集 `graslowsnail/metmuseum-api-dump-enhanced` 的 `primary_image` 列暴露出来的——它爬官网时存下的正是这个地址（不是 API 文档里的 `primaryImage`）。两个副作用：**不接受任何查询参数**（带 `?x=1` 直接 500），且**冷请求偶发 500**（实测约 1/4），所以 `CachedArtworkImage` 为单候选 URL 保留了一次同址重试。

只有莫奈《睡莲》回不来：Met 把它（437137 与 437127 都是）标为 `isPublicDomain: false`，`primaryImage` 为空、图片端点恒定 500，因此每日数据集里**没有任何一幅取自这张图**；六件 Met 作品全部指向 API 同域端点，实测 6/6 返回 200。至此每日轮播**不含任何 `upload.wikimedia.org` 链接**。

每日期号锚定 **2026-01-01**：当天为第 1 期，此后每天 +1，365 天后回到第 1 期开始新一年——数据集每年由脚本重建一次，`DailySelector.ANCHOR_EPOCH_DAY` 是唯一的时间锚点。

探索页共二十个展厅（门排默认显示十九扇，配置 Smithsonian Key 后二十扇）：克利夫兰 / V&A / 荷兰国立 / 盖蒂 / 大都会 / 故宫 / 华盛顿国家美术馆 / 瑞典国立 / 明尼阿波利斯 / 特列季亚科夫 / 丹麦国立 / 史密森尼 / 耶鲁 / 施泰德 / 普希金 / 卢浮宫 / 伦敦国家美术馆 / 惠特尼 / 巴伐利亚州立绘画收藏馆 / 那不勒斯卡波迪蒙特博物馆。

全馆检索另接入 16 家仅检索馆（共 36 家来源）：艾尔米塔什/冬宫、普拉多、乌菲齐、柏林国家博物馆、奥赛、维也纳艺术史博物馆、提森-博内米萨、威尼斯学院美术馆、皮蒂宫、德累斯顿历代大师画廊、布雷拉、波士顿美术博物馆、博尔盖塞、芝加哥艺术博物馆、莫瑞泰斯、梵高博物馆。它们只进入全馆检索与详情页，不设门图、不进每日轮播与特展；索引来自 Web Gallery of Art 公开目录（3,209 件，仅个人研习，详情页回链 WGA）。

| 展厅（节选） | 接口 / 数据 | 说明 |
|---|---|---|
| 大都会 | `collectionapi.metmuseum.org`（v1.1 检索 + 对象 JSON） | 重新挂载；图片走同域 `…/iiif/{id}/main-image`，不再经过 `images.metmuseum.org` |
| 故宫博物院 | `digicol.dpm.org.cn` `POST /cultural/queryList` | `categoryList:[17]` 限定绘画，13,844 幅 |
| 华盛顿国家美术馆 | GitHub `NationalGalleryOfArt/opendata`（CC0） | 随包索引 2,916 幅，本地检索，无实时接口 |
| 瑞典国立博物馆 | `collection.nationalmuseum.se` 对象页 + `nationalmuseumse.iiifhosting.com` IIIF | 随包索引 187 幅公有领域油画（老大师 + 19 世纪），本地检索；III 服务上限 1000px |
| 明尼阿波利斯 | `search.artsmia.org`（匿名 Elasticsearch） | 客户端过滤 CC0 + 有效图，图片 URL 由缓存路径构造 |
| 特列季亚科夫画廊 | `my.tretyakov.ru`（非正式接口，`lang=en` + `pageNum`） | 英文子集约 1.7 千件俄国名作，仅浏览（`q` 参数被服务端忽略）；馆首固定 1882 年复作《第聂伯河上的月夜》（104 × 143 cm），原作在俄罗斯国家博物馆 |

### 接口核对（2026-11-28 实测，2026-12-04 复核）

> 当时复核 13 家馆源：Cleveland、V&A、Rijks、Getty、Met、Tretyakov、故宫、NGA、Nationalmuseum、Mia 的检索与图片链路均可用；SMK、Yale、Smithsonian 在 2.16.2 以不同方式恢复（SMK 换缩略图主机、Yale 用随包索引兜底、Smithsonian 配置 Key 后启用）。

| 机构 | 实测结果 | 处置 |
|---|---|---|
| SMK | 元数据 `api.smk.dk` 200；`iip.smk.dk` 仍慢，`iip-thumb.smk.dk` 同 id 可用且支持到 `!2400,2400` | 2.16.2 起 `CommonsImage.isSmkUrl` 统一改写缩略图主机；每日 25 件 + 探索展厅 |
| 耶鲁（YCBA / YUAG） | `lux.collections.yale.edu/api/search/item` 返回 **202 + text/html + 空 body**，`x-amzn-waf-action: challenge`；备用 `lux.collections.yale.edu` 同样不可用 | 2.16.2 起以 24 件随包 `yale_24.json` IIIF 索引兜底；运行时仍先试 Lux，失败才回落 |
| 史密森尼 | `api.si.edu` 带 Key 返回 200（4,904 幅有图绘画）；`ids.si.edu` 的 `max=800` 仍偏慢 | 配置 `SI_API_KEY` 时进入门排并启用实时检索；`Wings` 注册表与无 Key 缓存结果保留，只隐藏入口 |
| 大都会 | v1.1 检索 200（2,079 件高亮，100 IDs/页）、对象 200、`…/iiif/436535/main-image` 200 / 231,728 bytes | 重新挂载，代码沿用既有 `refreshMet` / `searchMet` |
| 瑞典国立 | 对象页 200（`__NEXT_DATA__` 可取标题/作者/IIIF）；`…/full/!800,800/0/default.jpg` 200，`full/full` 1000px；`!1200` 返回 501 | 新增随包索引 187 幅 PD 油画 |
| 芝加哥艺术博物馆 | `api.artic.edu` / `www.artic.edu/iiif` 仍 403（换 UA、`AIC-User-Agent` 无效） | 仍不接入 |

## 内容编排

365 幅数据集按流派成块存储（巴洛克 37 幅、印象派 24 幅……），同一流派块内又交替馆别，直接按 id 取片仍会出现连续多天同一家馆、同一位画家。`DailySchedule` 在取片时重建放映顺序：

1. **馆别按「到期」轮转**：每家馆以固定的 `365 / 本馆件数` 天为间隔到期（国家美术馆约每 2.5 天、克利夫兰约每 3.8 天、故宫约每 73 天），每次取最早到期的那家，取完把它的到期时间推后一格。用「件数当权重」的加权轮转不行：国家美术馆占 145/365，权重式选法会先把它选到欠账、再一次性还清，旧数据实测曾出现连续 55 天同一家馆。
2. **作者去重**：候选队列里跳过与前一天同一作者的条目，除非该馆当天的剩余作品全出自他一人。

结果是一个 365 天的置换：每幅作品一年内恰好出现一次，**没有成块的重复**——同一家馆最多连续 2 天，当前数据相邻同馆仅 9 次。顺序只由数据集与固定种子决定，同一天在任何设备、任何次启动都指向同一幅画。

## 分享成图

详情页底部是一条四格动作轨：**沉浸 / 分享 / 保存 / 收藏**。其中「分享」与「保存」共用同一张竖版卡片（1080 宽、至少 1920 高的 JPEG；简介多时自动加高）：点分享交给系统分享面板，点保存写进相册 `Pictures/每日一画/`；沉浸与收藏各自独立。

- **不用截图**：离屏 Compose 需要真实 window 与 layout pass，无法在后台完成。`ShareCard` 直接在一个 `Canvas` 上用 `StaticLayout` 排版，在 IO 线程画完，因此可以后台生成、版式确定、不依赖当前屏幕尺寸与主题。
- **取图**：`ShareComposer` 走 `CommonsImage.candidates()` 的候选链（最多 3 个 URL），解码上限约 1600px；取不到图不算失败——卡片照画，画框留空，标签本身仍值得分享。
- **完整简介**：正文用完整 `Painting.description`，保留段落空行；不设行数上限、不 `substringBefore("\n")`、不省略号。简介越长卡片越高，诗句仍贴底，页脚与印章随高度下移。
- **版式**（动态高度以 `ShareCard` 为准）：黑框 + 黑卡纸装裱、顶部「每日一画」与日期、标题（超出 46 字符时摘掉 `…, from 一百景` 这类丛书尾巴）、画家、`年代 · 材质 · 馆藏`；**诗句从底部锚定**（`height - 168 - 诗句块高度`）；页脚是「每天一件，慢慢看」与红色「画」印。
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

**一展一段艺术史，一展一月**：与每日轮播共用 2026-01-01 的年历锚点，1 月到 12 月各挂一个**按流派与时代**推进的展厅——从十四世纪意大利的金色底子，到文艺复兴、威尼斯、北方与样式主义、巴洛克、荷兰黄金时代、十八世纪、浪漫主义、现实主义、印象派，最后落在 1915 年的现代开端。`app/src/main/assets/collections.json` 是随包的 12 个展，每展 **36 幅**（全年 432 幅互不重复），全部出自署名可考的画家，并按创作年代排列。选件规则写在构建器里：候选来自随包的全部馆藏索引与每日数据，按**年代区间 + 流派名单 / 题材**匹配；每位画家每展至多 2 幅；家喻户晓的名字至多 20 幅、冷门佳作至少 12 幅；每一档都按年代均匀取样，相邻展厅用排除名单错开（罗马与佛罗伦萨不挂北方与威尼斯，巴洛克不挂荷兰风俗，现实主义不挂印象派）；展厅另设「锚点」，先挂该流派绕不开的几件，再补冷门；跨展不重复，图片逐张探测可达后才挂上。

| 月 | 展厅 | 策展短句 | 年代跨度 |
|---|---|---|---|
| 1 | 黎明：十四世纪的意大利 | 圣像第一次有了重量 | 1263—1404 |
| 2 | 透视：十五世纪的意大利与尼德兰 | 空间被算出来了 | 1400—1505 |
| 3 | 盛期：1500 年前后的罗马与佛罗伦萨 | 完美是一种平衡 | 1495—1535 |
| 4 | 颜色：威尼斯画派 | 不用线，用光 | 1465—1600 |
| 5 | 北方：丢勒、勃鲁盖尔与样式主义 | 细节里有另一个世界 | 1490—1610 |
| 6 | 剧场：巴洛克的光与暗 | 光从画面外打进来 | 1590—1700 |
| 7 | 日常：荷兰黄金时代 | 一间屋子也值得画 | 1608—1700 |
| 8 | 沙龙：十八世纪的欧洲 | 享乐也有它的语法 | 1700—1790 |
| 9 | 远方：浪漫主义 | 风景开始有情绪 | 1770—1855 |
| 10 | 尘土：现实主义 | 把画架搬到田里 | 1837—1885 |
| 11 | 追光：印象派的瞬间 | 一小时里的一个瞬间 | 1860—1892 |
| 12 | 之后：后印象派与现代的开端 | 每个人带走一条路 | 1884—1915 |

**为什么不是季节，而是流派**：季节展看起来整齐，实际每次都把同一类「冬／雪／夜」翻出来，还得靠题材标签硬凑，同一个馆（惠特尼）反复出现，展厅之间没有先后。改成流派与时代之后，十二个展按艺术史的顺序推进：每个展有明确的年代区间，谁在前谁在后一目了然；相邻展厅用排除名单各管一段，观众不会在「巴洛克」里看到荷兰风俗、又在「荷兰黄金时代」里重看一遍。2026 年 12 月的展厅是**手定**的：先钉住三十余件绕不开的作品（修拉的《阿尼埃尔浴场》、塞尚的圣维克多山、梵高的《向日葵》与《椅子》、高更的《你为何嫉妒？》、卢梭的《惊喜！》、蒙克的《嫉妒》、马蒂斯的《粉色画室》、毕加索的《沃拉尔肖像》，以及康定斯基、克里姆特、波波娃），再按年代补进冷门：卡里埃的《睡眠》、克罗斯的《粉云》、霍德勒的《基恩谷》、博纳尔、马尔克、马克。其余十一展按同一规则生成，明年再逐展重做。

**图片全部可达**：只用实测 200/206 的域——华盛顿国家美术馆与伦敦国家美术馆（IIIF）、克利夫兰、施泰德、荷兰国立、普希金、盖蒂、大都会与耶鲁的馆方图。数据集**不含任何 Commons URL**；也**不含惠特尼**：该馆二十世纪美国绘画自有其位置，但它不是欧洲流派展厅的成员，硬塞进去只会让每个展都出现同一批面孔。展签署名由单一馆名改为「N 位画家 · M 家馆藏」，只要有作品处在馆方版权期内（普希金、特列季亚科夫等），就不写「开放馆藏」。

### 自动更新：每月一号推一次，不用重新发版

- `scripts/publish_content.mjs` 把随包的每日数据与十二个展厅打成三份 JSON（`paintings.json` / `poems.json` / `exhibitions.json`）外加一份 `manifest.json`：版本号是发布时间戳，每份都带 SHA-256 与字节数。默认发布当年，`--year=2027` 可提前一年；策展数据一改，下个月的推送就带新内容。
- 2026 是手工排定的底版，2027 起由 App 自己重挂（`domain/Rehang.kt`）：在同一季候内换位（12–2 月、3–5 月、6–8 月、9–11 月四段），所以雪景不会落到七月、夏河不会进将临期；诗句按画 id 绑定，换位后仍与画同行。五枚固定日不动——立冬 11/7、大雪 12/7、冬至 12/21、平安夜 12/24、跨年 12/31 各留原本写给它的那幅；重挂还会避开「同一位画家连着两天」，用的是同一套节奏。全程离线、无随机漂移：同一年在任何设备上都挂成同一种样子，跨年才换。展厅同理：顺序与月份固定，`forCalendarMonth` 按当月取展。
- 分发走两个仓库：策展仓库（私有，包含源码与脚本）里的 `content` 分支留档，公开的 `daily-masterpiece-content` 只放这四份 JSON。App 默认按顺序试 `fastly.jsdelivr.net` → `gcore.jsdelivr.net` → `raw.githubusercontent.com` 三个镜像，谁来应答就由谁来发那三份文件（manifest 里只写文件名，不写死主机）——国内直连 raw.githubusercontent 会被重置，jsDelivr 可读，所以镜像顺序是有讲究的。
- `.github/workflows/content.yml` 每月 1 日 10:23（北京时间）跑一次，重建这一年并强推到策展仓库的 `content` 分支；仓库设置里加上 `CONTENT_REPO_TOKEN`（对公开内容仓库有写权限的 token）就会同时镜像过去，没加则跳过镜像、不影响本地数据。换内容后想立刻刷新 CDN，请求一次 `https://purge.jsdelivr.net/gh/iloat20/daily-masterpiece-content@content/manifest.json` 即可。
- App 端 `ContentUpdater` 在启动时与每周（WorkManager，需联网）检查 manifest：只有版本更高才下载，逐份校验 SHA-256、字节数与结构（365 天、12 展、每展 ≥8 件、标题含主题），任何一步失败都保持旧内容；写入用临时文件改名，装好后重导 Room、清空搜索与展厅缓存，界面下一次读取就是新一年。
- 想关掉自动更新：把 `CONTENT_MANIFEST_URL` 指向不可达地址即可（可填多个，逗号分隔），应用会一直使用随包数据。

### 展示与预缓存

探索页自上而下是**特展 → 检索框 → 博物馆入口**，三块前置内容同处一个滚动网格，特展不会被检索框压到屏外。检索框下面不是一排文字 chip，而是**默认十九扇随包图像门（配置 Smithsonian Key 后二十扇）**：每扇门一张 360px 代表作 WebP、馆名与作者署名，选中的馆换成墨色展签 + 朱红小印；图片由资源直接解码，冷启动与飞行模式第一帧就能看见，点门只切换馆别和挂画墙，不需要先进馆再等图。博物馆准入只看一件事——馆里有画且图能取到：瑞典国立的 187 件、普希金的 55 件、卢浮宫的 560 件、卡波迪蒙特的 66 件同样设门，不再有 500 件门槛，也不再把条款严格的馆降级为仅检索；每扇门的权利状态逐馆写在 `NOTICE.md`，卢浮宫与普希金的详情页回链条目永久链接，惠特尼回链对象页。耶鲁馆藏走随包 24 件精选索引（LUX 端点被 WAF 拦时仍可浏览），丹麦国立与史密森尼走各自 API；史密森尼未配置 Key 时只隐藏入口、不阻塞其余馆。**进入页时不铺「全部作品」墙**：门下方只有一句「点一扇门，进入馆藏」，分类与挂画墙都等到选门后才出现；搜索或详情页深链仍直接展开结果。除二十家设门馆外，全馆检索还覆盖 16 家仅检索馆（冬宫、普拉多、乌菲齐、柏林国家博物馆、奥赛、KHM、提森、学院美术馆、皮蒂宫、德累斯顿、布雷拉、MFA 波士顿、博尔盖塞、芝加哥艺术博物馆、莫瑞泰斯、梵高博物馆），只参与检索，不设门也不进门排。特展不再是一张裁切封面：本月大卡是 **4 幅作品错落挂置的画廊墙**（画框 + 卡纸边 + 月份朱红印章 + 展签），其余 11 个小卡各挂 2 幅；点进专题页顶部是一整排 4 幅挂画，下面才是按年代排列的整展作品网格（36 幅）。三种挂画构图按月轮换，每展另有自己的策展短句、跨馆借展署名与年代跨度，因此 12 个展各有辨识度。

图片**先缓存再看，但只在 Wi-Fi 下**：`ExhibitionImageCache` 在应用启动后用共享 OkHttp 客户端把图片下载到 `cacheDir/exhibitions/v3/`。`DailyApp` 注册 `ConnectivityManager.NetworkCallback` 实时推送计费状态——移动数据（或网络状态未知）时**完全不预下载**，缓存计划只是被记住；切回非计费网络自动续传，无需用户操作。下载中失去 Wi-Fi 会在下一个 16KB 数据块停下，最多多花一个块的流量。探索页特展条与设置页会显示「已暂停 · 等待 Wi-Fi / 正在缓存 N 张」及剩余体积估算，全部就绪后提示自动消失。用户主动浏览时仍按需联网加载单张，只是不批量预缓存。

**44 张封面随包兜底**：首次冷启动、清过缓存，或从不连 Wi-Fi 的设备上，上面的预热还没发生，特展条原本只能显示空卡。`app/src/main/assets/covers/` 随包 44 张 256px 封面（约 347 KB，`scripts/build_cover_thumbnails.mjs` 生成、`scripts/optimize_bundled_images.py` 转 WebP，与 `coverUrls()` 取到的封面一一对应），`CachedArtworkImage` 把它们画在真实图**下面**作底图：第一帧就有画面；640px 缓存或网络图**成功解码后即移除底图**，避免每个网格项长期多持一张 256px 位图；若真实图始终失败，底图继续兜底。有本地缓存文件时跳过底图，不做多余解码。每展都有封面，没有空缺；只提供固定尺寸的馆在本地缩到 256px，普希金一张按馆方条款仅作占位。

**20 张博物馆门图，默认 19 扇可见（配置 Smithsonian Key 后 20 扇）**：`res/drawable-nodpi/museum_*.webp` 是 20 张 360px 代表作，约 321 KB，由 `scripts/build_museum_doors.py` 从馆方 URL 生成、`scripts/optimize_bundled_images.py` 转 WebP；`MuseumRail` 用 `painterResource` 直接解码，不经过 Coil、磁盘缓存或网络。门上的馆名与作者署名来自 `MuseumDoors` 的同一张注册表，顺序由 `Wings.all` 决定；`MuseumDoors.visible` 只按「已注册门图 + 史密森尼是否配置 API Key」过滤，不再有件数门槛或条款降级——二十家注册馆全部设门（含那不勒斯卡波迪蒙特）。单测会检查二十家注册表一家不缺、可见门恰好缺史密森尼（未配 Key 时）、可见顺序不漂移。图片用 `ContentScale.Fit` 放在卡纸里，竖幅作品不会被裁成横幅；伦敦国家美术馆的 CC BY-NC-ND 图全链路只等比缩放、不裁切。

**清晰度与空间的平衡**：缓存只保留 640px「展墙图」，不存最高清主图。画廊墙、双图小卡与网格 tile 的实际显示尺寸都在这个范围内；详情页、缩放查看器与下载仍按需联网取 800px 回退图或 `viewerUrl` / `highResUrl` 高清图，不占缓存。按 432 幅各图片域实测采样：

| 落盘宽度 | 整套估算 | 相对 1024px |
|---|---|---|
| 1024px（旧） | ~112 MB | — |
| 800px | ~82 MB | −27% |
| **640px（现用）** | **~62 MB** | **−45%** |
| 480px | ~49 MB | −56%，3x 屏网格会糊 |

因此上限同步收紧为**单文件 4MB / 总量 140MB / 700 文件**（旧为 12MB / 180MB / 420 文件）。`CommonsImage.cacheUrl()` 还把 Mia 那幅 16.8MB 的 `_full.jpg` 主图换成固定 400px 档——它连旧的 12MB 单文件上限都过不了，等于永远缓存不上。缓存目录升到 v3 时会主动清掉 v1/v2 的旧大图，省下的空间是真实的。预热仍分两批：先「本月整展 + 12 组封面」，再补全年其余作品。

UI 通过 `CachedArtworkImage` 把本地文件放在候选链首位，缓存落盘后经 `revision` 流触发重绘，因此进入探索页或任一专题页时图片已经在墙上；网络候选链仍在后面兜底，本地文件解码失败会自动回退。缓存写入是原子操作、按魔数识别真实格式并据此命名，CDN 错误页不会混入缓存。

**Coil 与运行时内存**：全局只有一个 `ImageLoader`（`DailyApp` 实现 `SingletonImageLoader.Factory`），内存缓存前台 20% / 后台 10%，BitmapFactory 并发 3，默认 `Precision.INEXACT`，避免把 640–960px 的馆方图放大到布局尺寸。Coil 磁盘缓存单独限 64MB，只放缩略图与网络回退；每日/特展的离线底图仍由两套 140MB 手工缓存负责，2048px 缩放层不写磁盘。`CachedArtworkImage` 的随包封面在真实图成功后移除；小组件源图按 1200px 上限采样解码并在合成后立即回收；分享卡改为“母版流式落临时文件 → 1600px 采样解码”，不再把整张母版放进 `ByteArray`。

数据管道：
- `scripts/build_seasonal_collections.mjs`：**唯一**的特展构建入口。纯离线、确定性、幂等，输入是 `scripts/catalog.mjs` 能读到的全部随包索引加 `seed_paintings.json`，输出裸数组 `collections.json`；`--dry-run` 只试算不写文件，`--stats` 只看各主题的候选规模。每展 36 幅、每位画家至多 2 幅、名作与冷门佳作各设上下限、按年代均匀取样、跨展不重复；图片用 `Range` 请求逐张探测（结果缓存在 `scripts/_probe_cache.json`），探测不到的作品直接跳过。任一展少于 12 幅、画家不足 8 位、出现重复作品或年代乱序都会直接构建失败，不会静默凑数。
- `CollectionDatasetTest` 守住每月一题、每展至少 1 件、全年 432 幅全局唯一（图片 / id / 作者+题名三重去重）、无匿名作者、每展至少 8 位画家、题文与借展署名齐全、年代有序、图片域可达。

## 从标签继续

详情页不是终点：作者、馆藏、分类三处标签都可以点。

- **作者** → 该馆展厅，检索框预填作者名（用馆方索引的英文拼写）。手输中文时，检索框会先把常见画家的中文译名换成馆方英文名再查（`ArtistAliases`，如莫奈 → Claude Monet）；没有对应英文的纯中文词直接给空结果，不再把馆方描述里「顺带提到」该词的无关画作当成命中（故宫目录本身是中文，原样检索）。
- **馆藏** → 该馆展厅的默认陈列。
- **分类** → 同展厅内按「油画 / 版画 / 中国画 / 日本画 / 其他」过滤。

链接只在有去处时出现：荷兰国立与特列季亚科夫的检索只过滤各自的浏览池，因此这两类作品的作者不可点——宁可没有链接，也不送到错误的馆。

## 技术栈

Kotlin 2.5.0-RC2（AGP 9.6.0-alpha07 内建 Kotlin，不再应用 `org.jetbrains.kotlin.android`）· Compose BOM 2026.11.01（BOM 最新稳定，运行时由 Navigation 3 1.3 alpha 拉到 Compose UI / animation 1.14.0-alpha01，Material 3 单独取 1.6.0-alpha01）· **Navigation 3 1.3.0-alpha05**（类型化 NavKey 路由 + 每页签独立回退栈）· **Glance 1.3.0-alpha02**（桌面小组件）· Room 2.8.5（KSP 2.3.14）· DataStore 1.3.0 · WorkManager 2.12.0 · Retrofit 3.0 + OkHttp 5.5.1 · Coil 3.6.3（KMP，网络栈为独立构件）· kotlinx.serialization 1.13.0 · coroutines 1.11.0 · Lifecycle 2.12.0-alpha06 · Activity 1.14.0-alpha03 · core-ktx 1.20.0-alpha01 · androidTest ext:junit 1.4.0-alpha04 · Gradle 9.9.3 / JDK 17。依赖版本集中在 `gradle/libs.versions.toml`（Gradle Version Catalog）；按用户要求取各仓库当前已发布的最新版本（含 alpha/RC），compileSdk 因此升到 37.2。

**Coil 3 迁移代价**：3.6 起 `OkHttpNetworkFetcher` 被标为 `@Deprecated(HIDDEN)`，无法再给图片请求注入自定义 OkHttp 客户端——图片走 ServiceLoader 默认栈，UA / 重试拦截器仅保留在 Retrofit 元数据链路上。特展的预下载因此走自建 `ExhibitionImageCache`（复用 `NetModule.shared`），UI 把本地 `File` 交给 Coil 解码；`proguard-rules.pro` 显式保留 `FileMapper` / `FileUriFetcher` / ServiceLoader 目标，避免 R8 把这条运行时模型链路裁掉。

**发布加固**：release 默认 R8 全模式 + `shrinkResources`（约 3.8MB arm64 split release，含 347 KB WebP 随包封面；`outputs/mapping/release/mapping.txt` 供崩溃堆栈还原）；`baseline-prof.txt` 手写冷启动路径并随包 `profileinstaller` 安装；`enableOnBackInvokedCallback` 已开启（Android 15+ 预测性返回）。

**运行时约束**：seed 用 SHA-256 摘要判断是否需要重导入（仅变更时反序列化，进程内加互斥锁）；365 幅的展出顺序按数据集计算一次并缓存在 `DailyRepository`，避免每分钟重排；所有馆 API 共用一个 `OkHttpClient` 连接池（各馆仅用 `newBuilder()` 覆盖超时）；探索缓存按 key 精确查询、写入前清旧行并按 30 天裁剪；`collectAsStateWithLifecycle` 让后台不再维持 60 秒轮询；小组件未放置时不注册每日任务，砖墙位图按尺寸缓存。

## 目录结构

```
app/src/main/java/com/dailymasterpiece/app/
  data/db/          Room 实体、DAO、种子导入
  data/net/         各馆 API 与拦截器（UA、重试）
  data/repo/        DailyRepository、ExploreRepository、CollectionIndex、NgaIndex
  data/img/         CommonsImage（各馆 URL 规则、失败回退链与落盘专用的 cacheUrl）、DailyImageCache（每日画作 960px 持久预缓存）、ExhibitionImageCache（Wi-Fi 门控的特展图片磁盘预缓存）
  domain/           每日选片与期号
  ui/today|timeline|explore|detail|settings|nav|theme|common
  ui/detail/        DetailScreen、ShareCard（Canvas 分享卡排版）、ShareComposer（取图 / 落盘 / Intent）
  ui/explore/       ExploreScreen、CollectionScreen、ExhibitionArt（多图画廊墙 / 印章 / 展签）、MuseumRail（默认 19 扇可见、配 Smithsonian Key 后 20 扇；20 张随包图的博物馆入口）
  ui/common/        CachedArtworkImage（本地缓存优先的 Coil 图片组件）等共享组件
  ui/settings/      SettingsScreen、LegalScreen（代码许可 / 逐馆归因 / 隐私）
  notify/           每日推送与调度
  widget/           4×2 桌面小组件（Provider / 位图绘制 / 排版 / 调度）
app/src/main/assets/  seed_paintings.json、seed_poems.json、met_mirror.json、nga_paintings.json、nationalmuseum_paintings.json、staedel_paintings.json、pushkin_paintings.json、louvre_paintings.json、nationalgallery_paintings.json、collections.json、famous_24.json（191 件探索页九馆首屏策展名作）、yale_24.json（24 件耶鲁英国艺术中心公有领域油画 IIIF 索引，LUX 被 WAF 拦截时兜底）、covers/（43 张 256px WebP 封面）、covers/index.json（封面 URL 与缩略图索引）、licenses/google_sans_flex-OFL.txt（Google Sans Flex 字体 SIL OFL 1.1 许可文本）
app/src/main/res/drawable-nodpi/  museum_*.webp（20 张 360px 博物馆入口，约 321 KB）
scripts/             数据集构建与校验（build_seasonal_collections.mjs 生成 12 个流派展）
LICENSE              MIT（仅覆盖代码与原创文字）
NOTICE.md            逐馆归因、数据再分发、第三方组件
PRIVACY.md           权限、相册写入、本地存储、联网暴露面
```

## 构建

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease            # R8 全模式 + 资源压缩（约 3.8MB arm64，产出 mapping.txt 供崩溃还原）
adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
```

首次启动会把 `assets/` 里的 365 幅画与诗句导入 Room（`daily.db`），之后按本地日期取片，不依赖网络。

## 测试

```bash
./gradlew :app:testDebugUnitTest          # 311 项单元测试（执行约 5s）
./gradlew :app:compileDebugAndroidTestKotlin
./gradlew :app:assembleRelease            # 一并验证 R8 全模式下的本地文件解码链路
node scripts/verify_all.mjs               # 一键验收：数据集不变量 + 9 馆真图可达 + 单测（--fast 跳过 Gradle）
```

覆盖：每日选片与期号、放映顺序（馆别到期轮转 / 无成块重复 / 相邻两天不撞画家）、**今日页的换日语义（回溯选中当天内保持、跨零点第一次进入回到今天）**、图片 URL 规则、仓库缓存与降级、各馆响应解析、NGA 索引与数据完整性、小组件文案格式、详情页的分享与保存（诗句缺失不影响打开、制卡只生成一次并在交付后清空、卡片以 `每日一画-<标题>.jpg` 写进相册、保存失败只提示不丢页面），以及特展数据集不变量（12 主题 / 各展 1 件以上 / 432 幅三重去重 / 无匿名作者 / 题文与借展署名齐全 / 年代有序 / 图片域可达）与预缓存的 432 幅预热计划、封面取样、魔数校验、640px 落盘 URL、计费网络暂停与 Wi-Fi 续传（离线 OkHttp 拦截器，断言移动数据下零请求）。

## 数据管线

```bash
node scripts/seed.mjs build               # 唯一入口：按 24 个流派配额重建 365 幅（内联校验图片并量真实尺寸）
node scripts/seed.mjs verify --fast       # 改过 seed 之后必跑：数据集 + 9 馆真图 + 单测
node scripts/seed.mjs add <batch> --dry-run --report   # 加来源：先试算再落盘（批次在 scripts/swaps/<batch>.mjs）
node scripts/seed.mjs new <batch>         # 起一个新批次：生成脚手架，并列出可退役的 NGA 冗余槽
node scripts/seed.mjs batches             # 列出已有批次与各自的换片数
node scripts/copywriter.mjs               # 重写 365 段解读（build_curated_seed 已会调用）
python scripts/measure_master_dims.py --write  # 重测 365 件的母版像素并写回 seed（IIIF info.json / 克利夫兰 API / 实测下载）
python scripts/check_originals.py        # 逐馆取一件按下载规则取字节，核对尺寸与 seed 是否一致
node scripts/build_seasonal_collections.mjs --stats     # 只看 12 个流派展厅各有多少候选
node scripts/build_seasonal_collections.mjs --dry-run   # 试算 12 个流派展（含图片探测），不写文件
node scripts/build_seasonal_collections.mjs             # 重建 collections.json（纯离线、幂等）
node scripts/build_cover_thumbnails.mjs --prune          # 重取特展封面
python scripts/optimize_bundled_images.py                 # 封面缩至 256px 并转 WebP
node scripts/build_cover_thumbnails.mjs                # 重新生成随包 44 张 256px 封面（约 347 KB，随后转 WebP）
python scripts/optimize_bundled_images.py              # 将封面与博物馆门图转 WebP 并刷新 index 的 bytes
python scripts/build_museum_doors.py                 # 重新生成 20 张 360px 博物馆入口（WebP 约 321 KB）；可跟门图 key 只建指定门，如 `python scripts/build_museum_doors.py whitney pinakothek capodimonte`
python scripts/build_whitney_index.py                  # 由惠特尼馆方检索接口重建 whitney_paintings.json（1,000 条，逐张核验图片）
python scripts/build_pinakothek_index.py               # 由巴伐利亚州立绘画收藏馆检索接口重建 pinakothek_paintings.json（1,000 条，仅收 CC 标记图像）
python scripts/build_capodimonte_index.py              # 由 Web Gallery of Art 公开目录重建 capodimonte_paintings.json（66 件，逐张核验图片；仅个人研习）
python scripts/build_wga_museums.py                     # 由同一 WGA 目录重建 wga_paintings.json（16 家仅检索馆、3,209 件；逐件校验图页路径，每馆抽样核验图片；仅个人研习）
python scripts/build_nga_index.py nga.zip # 由 NGA 开放数据生成随包索引
python scripts/build_nationalmuseum_index.py # 由已保存的 nmpaint.html 重建 Nationalmuseum 187 幅 PD 油画索引
```

`scripts/seed.mjs` 是这套管线的唯一入口，它只做转调，不复制逻辑：`build` → `build_curated_seed.mjs`、`verify` → `verify_seed.mjs` / `verify_all.mjs`、`rebalance` → `rebalance_seed.mjs`、`add` → `apply_swaps.mjs`。加**新来源**必须走 `add`，因为只有 `apply_swaps.mjs` 会在写盘前逐张校验图片魔数/字节数，并守「365 不扩容、画家不整位消失、流派块不留 1 件」这些不变量。

重建日推一律走 `build_curated_seed.mjs`，它的输入是 `seed_canon.mjs` 里 22 个基础流派块的策展清单（每条 `[artistEn, 中文名, 标题提示, 来源, 年份?]`，来源取 `seed|nga|cle|va|tre`；丹麦两批补件由 `rebalance_seed.mjs` 追加，最终数据为 24 个展出流派）。它把每条候选解析成真实馆藏条目、**在解析时就校验图片可达并量出 JPEG 宽高**；注意它量的是候选里那条 URL 的尺寸——对八个馆来说那就是 800px 展示图，所以量完还要跑 `measure_master_dims.py --write` 换成母版像素（2.5 起这条已成为固定两步，323 条 `imageWidth/imageHeight` 就是这一步纠正的）。`scripts/image_dims.json` 是全局尺寸缓存，`scripts/tretyakov_dims.json` 是那 18 张慢速量出来的俄国图尺寸，靠它们重建从 10 分钟降到约 1 分钟。

特展构建细节见上文「每月特展 · 数据管道」：`build_seasonal_collections.mjs` 是唯一入口，输入随包的全部馆藏索引与每日数据、输出 12 个流派展的裸数组。

`build_nga_index.py` 的输入取自 `github.com/NationalGalleryOfArt/opendata`（CC0）：

```bash
curl -L -o nga.zip https://codeload.github.com/NationalGalleryOfArt/opendata/zip/refs/heads/main
```

## 版本记录

只保留最近三个版本；更早记录见 Git 提交历史。

| 版本 | 主要变化 |
|---|---|
| 2.27.0 | 取图提前到换日之前：每天 20:10 在不计费网络把今天起共 4 天主图写进 Coil 磁盘缓存（冷启动再补一次），零点翻到新画不再等下载；详情底图超过 220ms 未到时先铺 320px 小图，缓存命中快于 220ms 则不发起多余请求。 |
| 2.26.0 | 每日画作改为**年度策展池**：年份编进作品 id（`year*1000+slot`），Room 升 v3 把画、诗、收藏、历史整体平移，旧收藏仍指原画；内容清单新增 `editions`，`content/editions/<year>/` 分年下发、增量导入、缺版回退；`publish_edition.mjs` 带 2026 自检（诗画对齐、相邻两年零重合），2027 起读 `curated/pool-<year>.json`。顺带修掉重挂诊断跨测试残留。 |
| 2.25.0 | 把「agent 能自己判断对错」落成可执行的门禁：`scripts/agent/checks.mjs` 查禁用写法 / 死代码 / public API 基线，属性测试覆盖照片栏几何与取图判定，`WidgetFetchPolicy` 抽成纯函数做穷举模型检查，重挂加运行时后置条件（结构破损退回底版）并把 2027 的顺序钉成快照指纹；小组件失败事件落 `trace.jsonl` 可回放，远端 `flags` 提供 `widget.auto_heal` 灰度开关；顺手修掉 2027 起季末同画家连排（维米尔）——向后搜索补位。 |

## 已知限制

- **馆源可达性（构建网络实测，两个 TLS 栈交叉验证）**：
  - 克利夫兰 `openaccess-api` / `openaccess-cdn`：可用；
  - 大都会：元数据 200，`images.metmuseum.org` 握手被重置（ECONNRESET），该域图片不可取；每日 6 幅与探索页展厅均改走 `collectionapi.metmuseum.org` 同域端点（实测 6/6 为 200），2026-11-28 已重新挂载；
  - 芝加哥艺术博物馆：`api.artic.edu` 与 `www.artic.edu/iiif` 均返回 Cloudflare 403（换 UA、Referer、HTTP/1.1 均无效），暂不可接入；
  - 第二轮候选：**惠特尼**接口匿名可用（绘画类 2,626 件、图片域 `whitneymedia.org` 可达），API **没有任何版权字段**，抽样里明确在版权期的作品连 © 都不写；2.18.0 起按「有画即收」接入，随包 1,000 条逐件标为「馆方版权 · 仅个人研习」，详情页回链对象页，不再尝试机器筛公版；**MoMA** 需申请 Key（无 Key 一律 404）；**SFMOMA** 的三个 API 域名 DNS 已全部失效（接口下线）；**普林斯顿** 藏品站重建后旧 API 路径全部 404/403，页面为 JS 壳无接口线索；**沃尔特斯** `api.thewalters.org` 对浏览器 UA 也返回 Cloudflare 403。第三轮候选同样全部出局：**巴黎博物馆联盟** GraphQL 端点 403（需申请 token）；**泰特** GitHub 元数据集（CC0）仍在，但**不含图片**（泰特图像本体受版权限制），对图片优先的应用无意义；**芬兰国家美术馆** `api.fng.fi` DNS 失效、v1 端点 403（需 GitHub 申请 Key）；**挪威国家博物馆** V1 已退役、V2 未上线，DigitaltMuseum 接口 404 且多为 CC BY-NC-ND；**阿尔贝蒂娜** 未发现公开 API（藏品页路径均 404）；**Europeana** 需免费 Key（`api2demo` 仅限测试），且作为聚合器图片分散在各机构服务器，接入前必须按 `edm:rights` 只留 CC0 并逐域验证图片可达。**哈佛艺术博物馆**（第四轮，待 Key）：元数据 API 401（需免费 Key，官网表单申请、邮件发放）；真正的图片域是 `images.harvardartmuseums.org`（IIIF，`ids.…` 那个域不存在），图片由 CloudFront 签名 Cookie 保护——从任意 `harvardartmuseums.org` 页面取 `CloudFront-Policy/Signature/Key-Pair-Id` 三枚 Cookie（`domain=.harvardartmuseums.org`、`Max-Age=3600`）后图片即 200，已实测。`imagepermissionlevel=0` 可筛公版；IIIF manifest 匿名可读但内嵌图片同样要签名。**结论：拿到 Key 即可接**，实现需带"Cookie 过期自动重取"的图片拦截器。**第五轮（2027-01）那不勒斯**：选的是 Museo Nazionale di Capodimonte（那不勒斯绘画主馆，不是 MANN 考古博物馆）。馆方官网 `capodimonte.cultura.gov.it`、意大利文化部目录 `catalogo.beniculturali.it`、`museiitaliani.it`、`mann-napoli.it`、Wikimedia Commons 在构建网络全部超时或 503；唯一稳定可达的结构化目录是 **Web Gallery of Art**（`wga.hu/database/download/data_txt.zip`），筛 `LOCATION` 含 Capodimonte 得 88 行，去掉细节图（`(detail`）与重复标题后 66 件绘画，图片与作品页逐张 200/206 核验。按 WGA 条款（仅教育与个人用途、未经授权不得再分发）以「仅个人研习」接入：只存元数据并热链作品页与图片 URL，详情页回链 WGA。另外：荷兰国立官方 Search API **需要 Key**（匿名不可用，匿名 Linked Art 端点的 `q/text/search/query` 参数全部 400，因此第 III 展厅维持"仅浏览"）。**第六轮（2027-01-02）16 家仅检索馆**：直接查 Artic、Prado、Orsay、Belvedere、British Museum、National Galleries Scotland、FAMSF 均 403，Boijmans/Kröller-Müller 429，SMB/Galleria Borghese/DIA 超时或 DNS 失败；Uffizi、SKD、Thyssen、Van Gogh Museum、Philadelphia、Frick、Hermitage、KHM、Mauritshuis、Vatican、Brera、Wallace 可 200 但为结构各异的 HTML 站。仍统一取可达的 WGA 目录（`LOCATION` 精确匹配 + `FORM=painting` + 去细节图与同作者同标题重复），覆盖冬宫、普拉多、乌菲齐、柏林国家博物馆、奥赛、KHM、提森、威尼斯学院美术馆、皮蒂宫、德累斯顿、布雷拉、MFA 波士顿、博尔盖塞、芝加哥艺术博物馆、莫瑞泰斯、梵高博物馆共 3,209 件；大馆按作者排序均匀抽样至 250 件，小馆全收。WGA 对批量并发会限速（1.3s+/张），因此图页路径逐件校验、图片每馆均匀抽样核验，未抽中项按同一路径规则热链。
  - 史密森尼：2026-11-28 实测 `ids.si.edu` 的 800px 图要 30s、`_thumb` 仅 10KB，清晰度与耗时都不达门禁，已从探索页门排撤下。Key 与 `SmithsonianModule` 保留供将来恢复；`Wings` 注册表与全馆检索仍保留 `SOURCE_SI`，无 Key 时只使用缓存结果并隐藏入口，不会出现空房间。
- 荷兰国立的 Linked Art 检索拒绝 `q` 参数，该展厅只可浏览，搜索时在已取回的浏览池内本地过滤；特列季亚科夫同理（其 `q`/`author` 参数会被存进 filter 但查询逻辑从不使用，靠响应 `debug` 字段回显确认），且 `my.tretyakov.ru` 属非正式接口，无官方稳定性保证。
- **明尼阿波利斯（Mia）**：`search.artsmia.org/{query}` 匿名 Elasticsearch，查询词是路径段；响应不带图片链接，需用 `Cache_Location` + `Primary_RenditionNumber` 拼 `img.artsmia.org/web_objects_cache/...`（`_400.jpg` 网格 / `_full.jpg` 原图，实测可达）。每条查询客户端过滤 `public_access=1 + image=valid + rights_type="Public Domain"`（`painting` 检索前 200 条里仅约 138 条满足）。
- **普希金博物馆（可选后续）**：官方 `pushkinmuseum.art/json/masterpieces.json` 可用（97 件杰作、55 幅绘画、双语字段、图片实测 200），量小，可按 NGA 模式做随包离线索引；文化部平台 opendata.mkrf.ru 直连超时，izi.Travel（导览）、PRO.Культура（活动，需 apiKey）、rusmuseumvrm（无 API）、冬宫（无公开 API）均不符合馆藏图片需求。
- NGA 展厅是随包快照（2,916 幅），不是实时馆藏；新增作品需重跑脚本并重新打包。4,455 件绘画中仅 2,916 件有开放主图，标题与作者保留英文原文。
- **耶鲁 Lux 的版权解析（历史问题，Lux 接口保留但不再挂载）**：旧的 10 月「英国水彩与透纳」月展曾因构建机静默丢弃全部候选，改用克利夫兰「纸上作品」替代展。根因不是 node fetch：Yale 的 IIIF manifest 把 `Image Use Rights` 放在画布图片层 `items[].images[].metadata`，顶层 `metadata` 只有 `Copyright Statement`，旧解析器只查顶层。当时的构建脚本改为全文查找（脚本已删除，并接受顶层 CC0 URI），应用内 `ExploreRepository.yaleRights` 同步修复并补了回归测试。2026-11-28 起 Lux 返回 `202 + x-amzn-waf-action: challenge`，`Wings` 与门排改用随包 24 件索引；解析代码与测试保留，供接口恢复时重新启用。
- **Wikimedia Commons 图源（现已退出数据链路）**：旧的 11 月「名作的源头」与早年的 Met 每日画作都依赖 Commons。`Special:FilePath` 只是到 `upload.wikimedia.org` 的 302，主站被阻断时连重定向都拿不到；`CommonsImage` 因此改为直接构造 `upload.wikimedia.org/wikipedia/commons/thumb/<h1>/<h2>/<name>/<width>px-<name>` 静态缩略图，并给出「CDN 缩略图 → FilePath → 原图」回退链。主题特展与每日轮播现在都**不含任何 Commons URL**，`met_mirror.json` 与相关代码只为已撤下的大都会展厅保留，日常路径不再经过它。
- **每日画作离线缓存**：`DailyImageCache` 把 365 幅每日画作预先下载到 `noBackupFilesDir/daily/v1/`，按 960px 存盘、单张上限 4MB，总量 140MB / 400 文件封顶；只在非计费网络预热，今日 / 昨日 / 明日优先，再排其余全年。`TodayScreen` 的挂画框先读本地文件，因此飞行模式也能打开已缓存的当天画作；首次安装、清除应用数据或从未连 Wi-Fi 时仍需要一次网络。首页小组件也优先复用这份 960px 文件，源图与裁切落在 `noBackupFilesDir/widget`，不再单独维护一份易被系统回收的 `cacheDir` 缓存。查看大图 / 下载原图不写入这份缓存。
- **特展预缓存需要 Wi-Fi，只有封面随包**：`collections.json` 只有 URL，432 幅 640px 展墙图首次启动后在非计费网络下用共享 OkHttp 客户端下载到 `cacheDir/exhibitions/v3/`。首次冷启动、清过缓存、全程移动数据或完全离线时，本地文件尚未落盘，UI 会回退到网络候选链；**44 张随包封面在此刻接管**，特展条不再是空的，但看不清细节——那是 256px 占位图，不是正式展墙。只有特列季亚科夫的 1 格没有占位，仍靠网络。**博物馆入口的 20 张 360px 门图不在此列，它们始终由资源直接解码，不依赖 Wi-Fi 预热（门排默认显示其中 19 张，配置 Smithsonian Key 后 20 张）**。缓存总量 140MB / 700 文件封顶，超出按最久未用淘汰，系统也可在存储紧张时回收 `cacheDir`。查看详情 / 缩放 / 下载的高清大图始终走网络，不写入缓存。
- **特展是随包快照**：12 个流派展（各 36 幅）全部来自随包的各馆索引与 365 幅每日数据，不是实时馆藏；「知名」由脚本内的名家名单决定（用于给名作与冷门佳作各设名额），未接入外部权威名作榜单。新增或替换作品需重跑 `build_seasonal_collections.mjs` 并重新打包。
- 推送与小组件换日改由 `AlarmManager.setAndAllowWhileIdle` 触发（推送默认 08:00，小组件 00:05）。它能在 Doze 中唤醒，但**不是精确闹钟**（未申请 `SCHEDULE_EXACT_ALARM`），系统仍可能做几分钟的整点对齐；部分厂商的省电策略会额外延后。若闹铃被强制停止 / 厂商清理掉，打开 App 会重排，且当天推送在时间点后 60 分钟内打开 App 会补发一次（跨天不会补）。
- 小组件的画作源图会在前一天预下载（每日 20:00 的周期任务，以及每次前台刷新之后的空闲时机），零点只做本地改名、解码与裁切，所以正常情况下换日不再出现占位空白。预下载失败（夜间无网 / 周期任务被系统顺延）时，零点会回退到联网取图，仍可能出现 2–20 秒的占位图；下一次前台 `onResume` 或 20:00 的任务会继续补。
- 小组件圆角由启动器裁切（Android 12+），Android 11 及以下为直角。

## 许可与致谢

| 对象 | 状态 | 文件 |
|---|---|---|
| 源代码、策展文案、诗词选句与界面 | **MIT** | [`LICENSE`](LICENSE) |
| 每日作品简介与特展导语（365 + 12 条） | 全部为**本项目原创**，随 MIT；2.18 及更早版本的 310 条馆方文本改写段落已退出数据集，来源记录保留在 [`scripts/artwork_history.json`](scripts/artwork_history.json) | 本仓库 |
| 馆藏图像 | 版权归各馆；多数为 CC0 / 公有领域，故宫与特列季亚科夫为馆方版权 | 客户端运行时直连，仓库不再分发 |
| 随包数据集（十六个 JSON + 44 张封面 + 20 张博物馆门图） | 元数据多为 CC0 / 公有领域；封面与门图中含故宫、卢浮宫、普希金、惠特尼作品，版权归馆方，个人非商业使用；巴伐利亚门图为 CC BY-SA 3.0；那不勒斯卡波迪蒙特与 `wga_paintings.json` 中 16 家仅检索馆的图像与元数据来自 Web Gallery of Art（wga.hu），仅限教育与个人用途、不得再分发，全链路标为仅个人研习 | [`NOTICE.md`](NOTICE.md) |
| 界面字体 Google Sans Flex | **SIL OFL 1.1**（版权 2015 The Google Sans Flex Authors） | [`assets/licenses/google_sans_flex-OFL.txt`](app/src/main/assets/licenses/google_sans_flex-OFL.txt) |
| 你的数据 | 不收集 | [`PRIVACY.md`](PRIVACY.md) |

- **逐馆归因**：各馆的接入方式、图像权利状态与条款链接见 `NOTICE.md`。应用内「设置 → 许可 · 归因 · 隐私」是同一份清单，可离线查看（`LegalScreen`）。
- **MIT 的边界**：只覆盖代码与本项目原创文字。馆藏图像、馆方元数据、据馆方文本改写的作品小史、第三方组件（Compose / Coil / OkHttp / Retrofit / Room / Navigation 3 / Glance，均为 Apache-2.0）不在其中；界面字体 Google Sans Flex 以 SIL OFL 1.1 随包，也不在 MIT 范围内。
- **字体**：Google Sans Flex（`app/src/main/res/font/google_sans_flex.ttf`）是拉丁 / 希腊 / 西里尔字体，**没有 CJK 字形**；中文按系统字体回退到设备自带黑体，这是有意的配对，不是缺字。随包的变量字体只保留 `wght` 与 `slnt` 两轴，约 340 KB。
- **作品简介**：2.19.0 起 365 条简介均为「展签 + 观看小记」两段原创文字（60–260 字），逐条对照原作图像核过；2.18 及更早版本的 310 条馆方文本改写段落已不再随包，其来源与链接保留在 `scripts/artwork_history.json` 作为历史记录。若从旧版本再分发那些段落，Getty 按 CC BY 4.0 署名，V&A 仅限非商业使用，特列季亚科夫仅限个人研习。
- **数据再分发**：十六个 JSON 中可自由再分发的元数据，保留本文件与署名即可；故宫、特列季亚科夫、普希金、卢浮宫、惠特尼、卡波迪蒙特以及 `wga_paintings.json` 中 16 家仅检索馆的条目**不在开放许可内**（卡波迪蒙特与这 16 家仅检索馆的图像来自 Web Gallery of Art，仅限个人研习、不得再分发），公开发布前请取得馆方或权利人授权或删除对应条目；伦敦国家美术馆图像为 CC BY-NC-ND 4.0，再分发须署名且不得改编（包括裁切）；巴伐利亚州立绘画收藏馆图像为 CC BY-SA 3.0，再分发须署名并以相同方式共享。批量抓取馆方服务器仍需遵守各馆 API 条款。
- **隐私**：无账号、无广告、无统计/崩溃 SDK、无自建服务器；三个业务权限（`INTERNET` / `ACCESS_NETWORK_STATE` / `POST_NOTIFICATIONS`）逐条说明见 `PRIVACY.md`，保存相册仅在点「保存」时写入 `Pictures/每日一画/`。
- 应用与上述任何机构**没有隶属或合作关系**，也未获其背书。**本项目不用于商业用途，仅供个人学习与研究**：作者本人不上架、不收费、不接广告。







