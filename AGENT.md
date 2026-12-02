## 最小化原则

- 围绕用户原始目标，在项目职责范围内采用满足要求的最小充分方案，优先复用已有协议、契约和工具。将修改、验证及新增产物限制在完成当前任务所必需的范围，保留适用协议要求的核验、批准和必要保护。
- 每一步继承结论时，也继承它的假设、不确定性和适用范围；每次扩大修复范围，都重新对照原始目标和项目职责。
- 发现可复现问题后，先核定其对当前目标的实际影响及责任归属，再决定是否修复。禁止仅因问题存在就扩大项目职责，或为穷尽假设风险而重复实现语言运行时、操作系统或依赖组件的既有保障，或进行未授权的网络访问。

## 依赖与新 API 约定（2026-11-30 起）

- **所有依赖版本只在 `gradle/libs.versions.toml` 里改**，`build.gradle.kts` 与 `app/build.gradle.kts` 只使用 `libs.*` 访问器；不要在模块里重新硬编码版本字符串。默认取最新**稳定版**；用户明确说「用最新版」时才取各仓库当前已发布的最新（含 alpha/RC）。2.15.x 沿用 2.14.0 的预览栈：AGP 9.6.0-alpha07、Kotlin 2.5.0-RC2、Navigation3 1.3.0-alpha05、Glance 1.3.0-alpha02、Lifecycle 2.12.0-alpha06、Activity 1.14.0-alpha03、core 1.20.0-alpha01、Material3 1.6.0-alpha01、androidTest ext:junit 1.4.0-alpha04；Compose BOM 最新仍是稳定 2026.11.01，但 Navigation3 alpha 把 Compose UI / animation 拉到了 1.14.0-alpha01，这是传递解析结果，不是写错版本。
- **compose 1.14 alpha / Navigation3 1.3 alpha 要求 `compileSdk 37.2`**：`app/build.gradle.kts` 用 `compileSdk = 37` + `compileSdkMinor = 2`；只改 `compileSdk` 会在 `checkDebugAarMetadata` 报 5 条 AAR metadata 失败。2.13.0 的稳定栈只要求 37.1（`compileSdkMinor = 1`），降回稳定版时记得同步改回。`targetSdk` 仍保持 35，不要顺手抬到 36/37——运行时行为（边到边、权限）需要单独验证。
- **androidx.test 1.4 alpha 与旧解析图在 `concurrent-futures` 上冲突**：test core 要 1.2.0，既有图锁在 1.1.0。`app/build.gradle.kts` 用 `resolutionStrategy.force` 把 `androidx.concurrent:concurrent-futures` / `-ktx` 统一到 1.2.0，不要删；删掉后 `generateDebugAndroidTestLintModel` 会报 `1.1.0 - from lock file` 而失败。
- **加载/下载进度统一用 M3 Expressive 的 `CircularWavyProgressIndicator` / `LinearWavyProgressIndicator`**（`Components.kt` 的 `PaintingFrame`、`LoadingState`、`DownloadButton`，`ZoomableArtwork.kt` 详情加载圈）。不要改回 `CircularProgressIndicator` / 手写 3dp 进度条；这套 API 不需要 `@OptIn(ExperimentalMaterial3Api::class)`。
- **探索页搜索框必须用 `TextFieldState`**（`rememberTextFieldState` + `BasicTextField(state=...)` + `onKeyboardAction`）。旧的 `BasicTextField(value, onValueChange)` 在 Compose 1.13 已废弃；迁移后 ViewModel 仍是 query 唯一来源，靠 `snapshotFlow` 回写、`LaunchedEffect(query)` 处理清除/历史回填。改搜索框时不要退回 value/onValueChange。
- 编译若出现 `Redundant creation of Json format`，把 `Json { ... }` 提为 `private val` 单例（`BundledCovers` 已修），不要用 `@Suppress` 压掉。
- **Kotlin 2.5 新增 `Unused return value of 'runCatching'` 提示**（当前 21 处，均为 best-effort 清理/缓存，构建不失败）。清理时改成 `try { ... } catch (_: Throwable) {}` 或 `runCatching { ... }.onFailure { }`，不要为了消警告在模块级全局 suppress `UnusedReturnValue`。

## 2.15.x 预览能力约定（2026-11-30 起）

- **共享元素只在四个入口接线**：今日 `today-art-${p.id}`、探索 / 收藏 / 探索详情 `explore-art-${item.id}`。今日与探索的 id 不是同一命名空间，前缀不要合并。`Modifier.sharedArtworkModifier` 在 scope 为 null 时返回原 Modifier，预览 / 测试 / 没有 `SharedTransitionLayout` 的页面不能崩。
- **Nav3 转场分层**：Tab 用 `FadeThroughNavigationTransitions.transform()` 包住 `NavDisplay`，详情推入 / 返回用 cross-fade（`fadeIn` / `fadeOut`），**不要**用 `HorizontalSharedAxisNavigationTransitions`；两者都要求 `LocalNavAnimatedContentScope.current` 传进页面。不要为了「统一」把 Tab 也改成 shared-axis——Tab 是同级切换，fade-through 才是 M3 的语义。
- **光照只照画框、卡纸、展签与墙面，不照画布**。`PaintingMount` 的 frame / mat 必须是独立 sibling 层并各自 `galleryLight`，画作 `content()` 最后绘制；`MuseumLabel` 的背景也要单独一层再叠文字；`GalleryLightPool` 放在 `ArtworkViewer` 下层，用 `SpotLight` + 径向渐变给墙面一束有边界的光。`DirectionalLight` 的 `directionZ` 必须是正值（朝观察者）；负值会把光放到墙后，`nDotL` 为负，表面完全不亮。`SurfaceMaterial` 构造器是 internal，只能 `SurfaceMaterial.None.diffuse(...).specular(...).fresnel(...)`；`SurfaceGeometrySpec.flat` 必须传 `thickness`，画框用 `convex(shape, thickness, bevelWidth)` 才能让边框接住高光。API 33 以下 shader 不可用，`illuminate` 会自动 no-op，不要加版本判断把它变成另一套渲染路径。
- **Glance 生成预览是 API 35+ 能力**：`providePreview` / `previewSizeMode` 可以无条件声明，但 `GlanceAppWidgetManager.setWidgetPreviews` 必须放在 `Build.VERSION.SDK_INT >= VANILLA_ICE_CREAM` 的 `@RequiresApi(35)` helper 里；预览渲染走 `render(..., preview=true)`，跳过网络、worker 和 prewarm，不要为预览单独再写一套布局。
- **下拉刷新只包浏览网格**：`PullToRefreshBox` 的 `isRefreshing` 用 `s.browseLoading && s.loaded`，避免首次加载时同时出现整页 loading 和下拉指示器，也避免搜索 loading 误点亮刷新；搜索态不触发刷新，`onRefresh` 仍走 `refresh()`。
- **详情页的装裱不能再回到固定 440dp 裸画底板**：今日详情用 `PaintingMount(contentAspect = 原画宽高比)` 包住 `ArtworkViewer(fill = true)`，初始比例取 `p.imageWidth / p.imageHeight`；探索详情没有尺寸字段，先用 4:3 占位，等 `ArtworkViewer` 的 `onAspect` 回调拿到 Coil 解码比例后动画到真实比例。`contentAspect` 是**画布 / 卡纸内容窗口**比例，不是外框比例：`PaintingMount` 自己按 23dp 单边卡纸反算外框，保证画作正好铺满卡纸窗口；不要再把外框比例传进来，也不要在卡纸上再留一层 letterbox。
- **共享元素两端必须挂在同一个完整画框上**：今日 `PaintingFrame`、详情 `PaintingMount` 都使用完整外框作为 shared element，不要把“首页整只画框”分享到“详情裸 `ArtworkViewer`”。源端是 frame、目标端是 canvas 时，共享元素会把框和画布一起缩放，观感会像画作突然放大/变形。`contentAspect` 优先使用 `p.imageWidth / p.imageHeight` 并保持稳定；只有没有存储尺寸时才让 Coil 解码比例兜底。
- **详情 push / pop 用 cross-fade，不要用 `HorizontalSharedAxisNavigationTransitions`**：横向 shared-axis 会把画框和画作一起横移，和“画作尽量不动”的页面锚点冲突。Tab 切换继续用 `FadeThroughNavigationTransitions`；详情转场用 `fadeIn(...) togetherWith fadeOut(...)`，画框靠 shared element 维持原位。
- **edge-to-edge**：`MainActivity` 调 `WindowCompat.enableEdgeToEdge(window)`，状态栏 / 导航栏图标明暗必须跟主题走（浅色背景深图标，深色背景浅图标）；Scaffold 的 bottom bar 继续吃 `navigationBarsPadding()`，不要让内容被手势条盖住。详情页动作按钮的 TalkBack 顺序由 `traversalIndex` 固定为心形(0) → 下载(1) → 分享(2) → 保存(3)，不要依赖布局顺序。



- 用户决定改为「一题一展」：12 个明确艺术史主题，**每展件数由主题决定（不设名额，当前 29–88 件）、全年全局不重复、全部署名名家**，题文与作品同主题。旧「一馆一展」与 10 月克利夫兰「纸上作品」替代展已退役。
- `app/src/main/assets/collections.json` **只能**由 `scripts/build_thematic_collections.mjs` 生成（纯离线、确定性、幂等，输入 `seed_paintings.json` + `nga_paintings.json`，`--dry-run` 只试算）。任一展为空、出现重复作品或不可达 URL 会直接构建失败——不要放宽过滤去凑数。**不要重新引入「每展 N 件」的名额**：用户明确要求「同主题的都可以放进来」，只有 1 件也算一个展。
- 不要用 `scripts/archive/build_collections_v3.mjs`（会调 Yale Lux）或 `scripts/archive/expand_collections.mjs`（只补旧馆别展件数）生成数据，它们仅作历史留存。
- 特展图片必须来自已实测可达的馆方 CDN / NGA IIIF；`upload.wikimedia.org` 在构建机不通，`collections.json` 里不要出现 Commons URL。
- 特展缓存**只在非计费网络预热**（移动数据暂停、Wi-Fi 自动续传），落盘 640px 展墙图而非最高清主图；高清图仅在详情 / 缩放 / 下载时按需联网，不写缓存。当前基线：592 幅 / `v3` / 单文件 4MB / 140MB / 700 文件。调整宽度或容量前先按各图片域实测体积估算整套大小，并同步 `CACHE_VERSION` 以清理旧大图目录。
- 改 Coil 本地 `File` 链路需同步 `app/proguard-rules.pro` 的 keep 规则，并用 release `mapping.txt` 核验类是否被混淆。

## 图片缓存与内存约定（2026-12-01 起）

- **Coil 只允许一个全局 `ImageLoader`**，由 `DailyApp` 实现 `SingletonImageLoader.Factory` 提供；不要在页面里再 `ImageLoader.Builder(...).build()`。当前口径：内存缓存前台 20% / 后台 10%，BitmapFactory 并发 3，`Precision.INEXACT`（不把 640–960px 的馆方图放大到 2048px），Coil 磁盘缓存 64MB（目录 `cacheDir/coil3_disk_cache`）。
- **离线底图只由两套手工磁盘缓存负责**：`DailyImageCache` 960px / 140MB，`ExhibitionImageCache` 640px / 140MB。Coil 的 64MB 磁盘缓存只服务缩略图与网络回退，不是第二套离线档案；不要把每日/特展原图再写进 Coil 磁盘缓存。
- **2048px 缩放层不落 Coil 磁盘、不进 Coil 内存缓存**：`ZoomableArtwork` 的 sharp 请求固定 `diskCachePolicy(DISABLED)` + `memoryCachePolicy(DISABLED)`。它是一次性检查层，解码可达 16MB；离开详情页即释放，重新缩放时按需再取。640/960px 的 base 层才是离线可见的底。
- **不在成功图上永久叠 256px 封面**：`CachedArtworkImage` 的 bundled cover 只在该图尚未成功前作为离线地板，真实图 `onSuccess` 后必须从组合里移除；否则每个网格项会长期多持一张 256px 位图。`coverPainted` 要随 `url` / `localReady` / `attempt` 重置，候选失败或磁盘文件被淘汰时重新露出封面，不能留下空洞。
- **小组件图不整包读进内存**：`WidgetImageStore.decodeSource` 用 `BitmapFactory.decodeFile` + `inSampleSize`（长边上限 1200），不得回到 `file.readBytes()` + `decodeByteArray`；`ArtworkWidget.photoFor` 在 `WidgetArt.photo` 返回后立即 `recycle()` 源图，只保留合成后的面板图。`WidgetArt.wall` 的缓存只在内存压力（`DailyApp.onTrimMemory` / `onLowMemory`）时 `clear()`，**不要 recycle**——launcher 可能仍在绘制。
- **分享卡下载走临时文件**：`ShareComposer` 不再 `Response.body.bytes()` 持有整张母版；流式写入 `cacheDir/share` 的临时文件，按 1600px 采样解码，结束后删除。母版上限 32MB，卡与作品位图在 `try/finally` 中回收。
- **分享卡必须装下完整简介（2026-12-02 起）**：`ShareCard` 的高度是动态的，最小 1920；`StaticLayout` 用完整 `Painting.description` 测量，正文不设 `maxLines`、不再 `substringBefore("\n")`。不要退回固定 1920 或三行截断——那会把第二段和长简介裁成省略号。诗句仍以 `height - 168 - verseHeight` 贴底，页脚/印章也按最终高度定位；新增版式优先真机分享验证，`scripts/archive/preview_share_card.py` 只是旧版坐标对照，不再代表动态高度。
- **今日墙的旧帧只在换日过渡时持有**：`PaintingFrame.onWall` 用于换日不闪白，成功换上新帧后它指向新帧，旧帧随组合释放；不要为了“后台释放”在 `ON_STOP` 清空它——`AsyncImagePainter` 仍持有当前帧像素，清 `onWall` 并不会释放 Bitmap，只会增加恢复时空窗的风险。真正需要压内存时清 Coil 内存缓存与小组件墙缓存。

## 许可与隐私约定（2026-11-15 起）

- 三份仓库级文件是**发布前必查项**，任何一项与实现不符都算 bug：`LICENSE`（MIT，只覆盖代码与本项目原创文字）、`NOTICE.md`（逐馆归因 + 数据集再分发）、`PRIVACY.md`（权限、相册、本地存储、联网暴露面）。
- 应用内 `ui/settings/LegalScreen.kt` 是同一份清单的离线副本。**改馆源、改图片域、加权限、加 SMB/统计 SDK、改相册或缓存路径时，必须同步这三份文件与 LegalScreen**，否则用户看到的声明会与代码不符。
- 新增馆源时，`NOTICE.md` 的归因表、`LegalScreen` 的 `MUSEUMS`、README「许可与致谢」三处要同时加行，并写清图像权利状态（CC0 / 公有领域 / 馆方版权）与条款链接；没有开放许可的馆（如故宫、特列季亚科夫）必须显式标注，不能混进 CC0 行列。
- 权限以合并后的 APK 为准（`aapt2 dump permissions`），不要只看 `AndroidManifest.xml`——WorkManager 会引入 `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`。
- 本项目为个人自用的非商业项目，不追求法律完备性；但不得在文档里把未获授权的内容描述成开放许可。
- **定位是「不商用、只用于学习」**：README 开头、AGENT 本节、NOTICE 免责、PRIVACY 结尾、`LICENSE` 末尾的 project note、应用内 LegalScreen（许可段 + 页脚）都要能查到这句话。因此不要引入付费、内购、广告、统计/崩溃 SDK、应用商店元数据，也不要写「上架后如何变现」这类内容。

## 收藏约定（2026-11-27 起）

- 收藏进 `favorites` 表（`paintingId` 主键 + `savedAt`），**不是放进 history**：history 回答"那天展了什么"，收藏回答"我想留什么"，两者语义不同，绝不合并。
- 数据库升到 **v2**，`MIGRATION_1_2` 只 `CREATE TABLE favorites`。**永远不要用 `fallbackToDestructiveMigration`** 来省这一步：那会连读者的时间线一起清空，为了一颗心不值得。
- 心形的状态**必须从库里读**（`FavoritesRepository.isSaved`），不做乐观翻转；写失败时心停在原地，读者看到的是事实。`toggle` 返回翻转后的状态，UI 不自己猜。
- 时间线的收藏条是**活流**（`dao.observe()` 排序 `savedAt DESC`），在详情页取消收藏后不刷新也会立刻消失——详情页在另一个 tab 的返回栈上，不能指望页面重建。
- 行的 `paintingId` 可能指向已被再平衡删掉的画：`observe()` 里查不到就**隐藏但不删除**（数据集若回滚，收藏自动复活）。
- 收藏只覆盖随包的 365 幅（有 `id` 的画）。探索页的外部馆藏没有本地 id，**不要给它们加心**，除非先解决外部 id 的持久化。

## 探索页搜索与馆名约定（2026-11-28 起）

- **馆名只有一个来源：`domain/Museums.kt`**。`ExploreDetailScreen` 曾自己写一张 `when(prefix)` 表，漏了特展数据的 `ngaidx-` 前缀（NGA 随包索引），466/592 幅特展作品因此把克利夫兰当成来源；`Components.institutionShortName` 又漏了国家美术馆 / SMK / 故宫，日详情徽标显示 `OPEN ACCESS`。改任何馆名、徽标、权利行都先改这里，UI 不要再复制表。
- **id 前缀就是唯一可持久馆别**：`ExploreCache` 没有 museum 列，Room 行只留 `sourceId`。`Museums.forId` 必须覆盖 `cleveland / met / va / rijks / getty / smk / dpm / nga / ngaidx / si / mia / tretyakov / yale`；克利夫兰的运行期 id 是裸数字（无 `-`），其余馆都带前缀。**未知前缀返回 `开放馆藏`，不要再默认克利夫兰**——错归属比不归属更糟。`MuseumsTest` 会遍历 `collections.json` 的 592 个 id，新增前缀不登记就红。
- **馆藏权利按 NOTICE 逐馆写**：克利夫兰 / 荷兰国立 / NGA / SMK / Mia / Met / SI 是 `开放数据 · CC0`；Getty 是 `CC BY 4.0 · 需署名`；V&A 是 `公有领域图像 · 限非商业 API`；耶鲁按逐件 manifest；**故宫与特列季亚科夫是馆方版权，不能继承「开放数据 · 公共领域」**。特展墙签的 `credit` 含这两馆时，`exhibitionCredit` 会把「开放馆藏」降为「馆藏」；不要为了文案好听改回去。
- 耶鲁展厅实际同时取 **YCBA（英国艺术中心）与 YUAG（大学美术馆）**（`YALE_UNITS`），归因必须两家都写。`Museums.YALE`、`NOTICE.md`、`LegalScreen` 与 README 展厅表已并列两家；只写 YCBA 是漏归因，新增 Yale 作品时不要只看 manifest 的 host 就以为是单一馆。
- **浏览、搜索各自一个 loading 位**。旧的单个 `flags.loading` 有两个真实故障：browse 先返回会把仍在跑的搜索标成「已完成」，空网格闪一下「没有找到」；清空查询不会重置，离线空馆会一直转圈。`switchWing` 用 `refreshSeq`、`enqueueQuery` 用 `searchSeq`，只有当前序号能落状态。
- **切展厅必须重建新馆的浏览池**。旧实现只在 query 为空时 `loadBrowse`，带着关键词切馆会把上一馆的 `all` 留在内存；清空搜索后，盖蒂 / V&A 的展厅里会露出克利夫兰的画。`switchWing` 现在无条件 `all=[] + loadBrowse()`，搜索另起；不要为了省一次请求改回条件加载。
- **无结果就是无结果（degraded=false）**。搜索干净地返回空时不许拿 `cached(browseKey)` 冒充结果——旧逻辑会显示「离线 · 24 件」完全不相干的画，这正是被报的搜索 bug。只有**异常/离线**才回退缓存并标 `degraded=true`。宁可显示「没有找到」，也不要把浏览池伪装成命中。
- **中文检索走 `ArtistAliases`**：西方馆只索引拉丁名，克利夫兰对「莫奈」会命中一幅描述里顺带提到 Monet 的中国山水（比空结果更糟）。仓库在 `search()` 前把常见中文译名换成馆方英文名（莫奈→Claude Monet；支持中圆点与变体，梵高 / 凡高 / 梵谷）；**故宫目录是中文，原样传**；纯中文且无别名词直接返回空、不请求接口。缓存 key 仍用读者输入的原文，不是译名。新增译名只加这张表，不要在 UI 层拼字符串。
- 搜索缓存写库用 `store(..., keepExisting = true)`（DAO 的 `insertIfAbsent`）：`ExploreCache` 主键是作品 id，普通 REPLACE 会把浏览池已有的行挪进查询 key，搜索越多、离线展厅越空。浏览写库仍是 REPLACE，它是正本。
- **特列季亚科夫馆首固定 1882 年复作《第聂伯河上的月夜》**：`TretyakovHighlights` 把它钉在 `refreshTretyakov` 第一位，并在搜索「第聂伯 / Dnieper / 库因吉 / Kuindzhi」时强制命中，因为它藏在 1,763 件随机分页里，靠刷新碰不到。标题必须写「1882 年复作」；**1880 年原作在俄罗斯国家博物馆，不在现有十家源内，不要把复作标成原作，也不要为了这一幅画伪造一整套馆藏**。图片用馆方 `cdn.tretyakov.ru`，权利沿用特列季亚科夫的「馆方版权 · 仅个人研习」。
- **每馆探索首屏是策展的 24 件，不是随机馆藏流（2.15.6 起）**：`app/src/main/assets/famous_24.json` 是唯一策展资产，`FamousIndex.fromAssets` 解析后按 id 前缀分馆；`ExploreRepository.browse` 必须先取 `famousIndex.items(source, limit)`，把整组 `remember(items, sourceKey(source))` 写入 `ExploreCache`，再返回。**不要退回直接调用 `refreshMet/refreshVa/...` 作为首屏**——那些接口是随机分页，用户截图里 Thomas Moran 与匿名素描并排就是旧行为。Met 只有 6 件、Rijks 18 件，`liveBrowse` 只负责补足；V&A 的 9 件 API 补项（Constable 两件、Landseer、Blake、Stubbs、Gainsborough、Reynolds、Turner、Sargent）不能删。特列季亚科夫资产 23 件，运行时由 `TretyakovHighlights.merge` 补 pin 成 24，资产里故意不放《第聂伯河上的月夜》。新增或替换名作先改 `build/build_famous_24.py` 重生成资产，再跑 `FamousIndexTest` 的每馆计数、唯一 id/图、`browse` 缓存与 Met 补足测试。
- **搜索框下是随包博物馆图门，当前只显示 9 扇，不要退回文字 chip**：`MuseumRail` 用 `res/drawable-nodpi/museum_*.jpg` 直接 `painterResource`，不经 Coil/磁盘缓存，冷启动与飞行模式首帧就有画面；`MuseumDoors.all` 按 `Wings.all` 固定十家映射，`visible` 再按 `MIN_WORKS=500` 过滤。Nationalmuseum 的本地索引只有 187 件，是唯一低于门槛的馆，因此不设门，但保留在全馆检索、深链和 `Wings.all` 中；不要为了凑十扇把一扇低内容馆放回入口。门图用 `ContentScale.Fit` 放在卡纸里，竖幅不被裁成横幅。**探索 tab 根页不铺全部作品墙**：`wingOpen=false` 时门下方只留「点一扇门，进入馆藏」，分类行与挂画墙都等选门后才出现；搜索与详情深链仍直接展开，清空搜索时未选门则回到门页、已选门则保持该馆墙面。选中态按既有约定用 `ink` 展签 + 朱红小印，**不要给卡片加 UI 外描边**；画纸内那圈 `frame` 边属于装裱，不是容器描边。新增馆先跑 `python scripts/build_museum_doors.py`，再登记 `MuseumDoors` 并给出馆藏量，否则测试会红。
- 回归钉在 `MuseumsTest`、`ArtistAliasesTest`、`ExploreViewModelTest`（切馆后清搜索不串馆、清空查询停转圈）与 `ExploreRepositoryTest`（干净空结果 / 中文转发 / 浏览行不被偷）。

## 每日轮播数据约定（2026-11-15 起）
- `seed_paintings.json` 里**不得出现 `upload.wikimedia.org`**（本网络不通）。新增图源前先在构建机 HEAD 一次，确认 200 再写数据。
- 大都会的图片走 `https://collectionapi.metmuseum.org/api/collection/v1/iiif/{objectID}/main-image`（与 JSON 同域、返回 ~1200px JPEG），**不是** `images.metmuseum.org`（Imperva 后，TLS 直接断）。`primaryImage` 字段与各类镜像数据集都指向后者，别用。
- **Met 条目由 `build_curated_seed.mjs` 原样重指，不再需要 `fix_met_images`**（它随 `build_v3_seed.mjs` 一起归档到 `scripts/archive/`）。莫奈《睡莲》在 Met 是 restricted 无图，那一格固定为 NGA《日本桥》。
- 替换保留原 `id`（诗句按索引配对），所以**必须同时重写 `description`**，不能留旧画的文案；作者 / 馆名 / 年代 / 画幅要与馆方页面一致，缺数据就留空，不要编。
- IIIF 高清：Getty 对超出原图尺寸的 `!w,h` 返回 400（有 1024px 的藏品），走 `full/max`；其余馆仍用 `!2400,2400`。改 `highResUrl` / `sizedUrl` 需同步 `CommonsImageTest` 与 `verify_seed.mjs` 的取样断言。
- **SMK 的图片主机要换**：`iip.smk.dk` 在此网络 TCP 连上后无响应，`iip-thumb.smk.dk` 同 id 可用且支持到 `!2400,2400`。`CommonsImage.isSmkUrl/smkThumb` 已在 display/sized/highRes 三处统一改写，数据里保留原 URL，不要手工改数据。
- **Getty 的检索端点未公开文档**（`/art/collection/api/search`，2026-11-15 实测 200 且结构未变）；官方发布的是 Linked Art + SPARQL。该端点若变更，展厅会整体失效，改走 SPARQL 需要重写解析。
- Harvard / Europeana 均需免费 Key（实测无 Key 分别 401 / 401），**未接入**；Harvard 的 IIIF manifest 虽然免 Key，但拿不到 object id 就无法检索。
- 特展封面由 `scripts/build_cover_thumbnails.mjs` 生成到 `assets/covers/`（256px、索引 `covers/index.json`、按 sha1 命名）。**不要手工往目录里丢图**：`BundledCoversTest` 会校验索引里的每一条都指向真实小 JPEG、都确实是 256px 档、且都是 UI 真正会挂的封面。本项目为个人自用，**版权不作为排除理由**（故宫两张已随包，页面照常署名）；Cleveland / SMK 只是因为取不到小尺寸档才跳过。加新图源时先确认能取到 ≤64KB 的 thumbnail。
- **加来源只能"等量替换"，不能扩容**（2026-11-27 起）：365 与配诗句数是一比一契约（`SeedImporter.require`、`SeedDatasetTest`、`poem_corpus.mjs` 三处都钉着），把总数改成 400 会同时打断导入、测试与诗库。正确的加法是 `scripts/rebalance_seed.mjs`：只替换"同一画家在本馆还有第二件"的冗余槽，新作年代必须落在原槽的时代块内。2.10 用它把 13 个 NGA 冗余槽换成了 SMK。
- **改 seed 之后必跑 `node scripts/verify_all.mjs --fast`**（数据集 6 类不变量 + 9 馆各抽 2 张真图）。它比 `verify_seed.mjs` 多一条"方形像素占比 ≤5%"——旧的 `800×800` 假尺寸 bug 会在这里立刻爆出来。
- 新增流派块要同步 `README.md` 的流派分布表（2.12 起 24 块：`荷兰黄金时代` 28 件、`丹麦黄金时代` 8 件、`丹麦现实主义` 9 件、`拉斐尔前派与学院派` 11 件、`巡回展览画派` 20 件、`印象派` 24 件；V&A 12 件、特列季亚科夫 23 件、荷兰国立 16 件、NGA 157 件）。单个块的件数不要留 1 件——那看着像没做完，2.10 就把孤零零的 `学院派` 并进了 `拉斐尔前派与学院派`。加来源只走 `node scripts/seed.mjs add <batch> --dry-run --report`（引擎是 `scripts/apply_swaps.mjs`，批次在 `scripts/swaps/<batch>.mjs`），不要手改 `seed_paintings.json`：它把图字节、slot 类型、画家不消失、块不留 1 件这些不变量写在了脚本里。批次本身可用 `node scripts/seed.mjs new <batch>` 起步（会列出当前可退役的 NGA 冗余槽）。

## 桌面小组件约定（2026-11-15 起）

- 展签是「标题 / 画家 · 年代 / 馆名 + 贴底日期」的固定栈，标题下方**不再有细线**。日期与星期必须钉在底边（馆名之后放 `Spacer(defaultWeight())`），不要再变回「紧跟馆名」。
- **度量必须用 `scaledDensity`（`density × fontScale`），不是 `density`**。`sp` 是按 scaledDensity 解析的；用 density 量会系统性偏小，用户把系统字号调大后就是「测量说三行、启动器画四行、最后一行带省略号」。这一条是 2026-11-15 真机复现的根因，改排版先检查它。
- 行高不要用「字号 × 系数」估算，用 `WidgetType.lineHeight()`（`StaticLayout.height`）。估算会同时多留和多占，把标题的行预算算错。标题字号上限由 `maxHeightPx` 直接校验布局高度，宁可小一号也不能挤掉日期——高度不够时 Column 裁的是最后一个子元素。
- 标题行数 2–4 由剩余高度算出；**上限 4** 是 4×2 的物理极限，再多的行在最小字号下也放不下。
- `WidgetType` 必须用 **sans-serif** 度量（渲染字体是 `FontFamily.SansSerif`；应用内字体 Glance 引用不到），且度量宽度乘 `MEASURE_SLACK`（0.97）留折行余量。族不一致或少留余量，都会出现「测量说放得下、启动器上却出现省略号」。
- 画家字号夹到不超过标题（`minOf(creditSp, titleSp)`），否则长标题把标题压小后，层级会倒过来。
- 改图文比例、展签内边距或字号后，**必须 bump `RENDER_VERSION`**：裁切缓存的签名含它，不 bump 会在同尺寸下复用旧裁切，升级当天能看到占位图。该常量现在是 `WIDGET_RENDER_VERSION`（`WidgetImageStore`），源图与裁切两套文件名都含它。
- **画作宽度由画布比例推导，7/3 只是上限（2026-11-29 起）**：`PHOTO_WEIGHT_NUM/DEN = 7/10` 仍保留，但 `ArtworkWidget` 不再固定 70%——它用 `WidgetImageStore.sourceAspect` 读源图宽高比，按 `frame.height × aspect` 求照片列宽度，且不超过 70%。横画约 53%、竖画更窄，画作用中心 `cover` 铺满左栏，不再留 2.12.8 的 aspect-fit 黑边；展签在剩余宽度里自动加宽。4×2 下 70% 上限对应照片约 748 / 1068 px、砖墙约 320 px，展签横向内边距保持 `CAPTION_START_DP=12` / `CAPTION_END_DP=10`（别再改回 14/12，每 dp 都是一个字符）。**砖墙是黑砖**（`WidgetArt.wall`：砖 17–25 灰阶、砂浆 `#07080A`、顶光用中性白 `0x14FFFFFF`），旧版的暖米色径向光会把砖打成木头色，不要再加回来。占位图（`WidgetArt.placeholder`）必须同色系（`#1C1C1E → #0B0B0D` + 金线内框），棕色占位挨着黑墙会被读成"坏了"而不是"在等"。
- **取图有三条独立通道（2026-11-26 起）**：① `WidgetUpdateWorker`（`ensure`）先取图再 `updateAll`，budget 90 秒，是主路径；② `WidgetSchedule.refreshInline`（`MainActivity.onResume` → `refreshIfStale` 判为当日未就绪时触发）在 App 自己的协程里取，budget 20 秒，不受 Doze、后台任务冻结、广播 10 秒上限影响——打开 App 是小组件唯一能确定等到的信号；③ `provideGlance` 在**磁盘上没有源图时**做一次有界兜底取图（`WidgetImageStore.RENDER_FETCH_BUDGET_MS` 5 秒，`renderClient` 3 秒超时），因为渲染是启动器必然会调的唯一代码路径。三者共用一把 `Mutex` + 60 秒重试间隔（`RETRY_GAP_MS`），不会互相重复下载。
- **`provideGlance` 里只允许这一种联网**：正常渲染（源图已在盘）仍然只做三件事——读 `WidgetSnapshot`、解磁盘裁切、烤砖墙；只有 `hasSource == false` 时才允许上面那 5 秒兜底。**不要**把兜底改成无上限等待：V&A 那种 12–20 秒的主机会超广播预算，启动器就一直停在旧画面。要更长预算就放到 worker / `refreshInline` 里。
- **今日页已解码的画直接写进小组件源图（2026-11-28 起）**：`PaintingFrame` 的 `onLoaded` 在只有 `epochDay == todayEpoch` 时调 `WidgetSchedule.onTodayPaintingLoaded`——先 `resolveTodaySnapshot` 核对 `painting_id`（回溯日、跨零点串画都会被挡掉），再用 `WidgetImageStore.storeFromApp` 写 `src_<id>` 并立即 `updateAll`。这是第四条、也是最快的一条取图路：墙上已经证明这张图可达并解码完成，面板不该再向馆方发一次 800px 请求。Rijks 这类「每种尺寸都重渲母版」的馆冷请求 2.6–7.7 秒，inline 的 20 秒预算常整段失败，接着就是 worker 的 30/60/120/240 秒退避——这正是「App 里早就看到画、桌面几分钟后才出画」的根因。这条路径不联网、不改 `WidgetSnapshot`、不预热明天，**也不占下载锁**：`storeFromApp` 用唯一 `.part-app*` 临时文件 + rename 落盘（`pruneOthers` 必须跳过所有 `.part`，否则会删掉别人正在写的临时文件），否则会排到 worker 的 90 秒预算后面，等于没修；压缩时只做等比缩放（≤1200px）与 JPEG 90，硬件位图先转软件位图。
- **占位图必须说明原因（2026-11-26 起）**：源图缺失时面板左下角打印 `WidgetCopy.fetchStatus`（「取图中…」「无网络 · 待联网」「取图超时 · 21:44」「取图失败 403 · 21:44」「图片无法解码」），状态以 `WidgetFetchState` 存进 `widget_fetch` prefs（`state/detail/at`）。这样一张用户截图就能区分「任务没跑」「没网」「主机 4xx」和「拿到 200 但正文不是图片」，不要退回到无信息的纯色占位。有画时该行不出现。
- 磁盘缓存是「当日一幅源图 + 每个尺寸一份裁切」（`src_<id>_v<ver>.img` 与 `<id>_<w>x<h>_v<ver>.jpg`），**不要退回只存裁切**：只存裁切会让每次改尺寸、每次被系统清缓存都重新下载。源图与裁切都按当日 id 做清理，别让缓存按天累积。
- 小组件源图宽度是 **800px**（`WidgetImageStore.SOURCE_PX`）：NGA 等 IIIF 馆存的就是 `!800,800` 展示档，请求与原 URL 相同，能少一次变体请求；4×2 的照片面板最宽约 640dp，800px 在 2x 屏上够用。候选链由 `CommonsImage.widgetCandidates` 出：**IIIF 馆依次是 800 / 640 / 400（不再尝试存量的 `full/max`，那是几十 MB 的母版）；特列季亚科夫先取同目录 `thumb/<name>_x2.jpg`（约 35KB）再回 big**；Commons 走 CDN→FilePath→原图。**每张候选按剩余预算均分，不许让第一个候选吃完整段**：Rijks 的 `iiif.micr.io` 在冷缓存下 800px 要 2.6–7.7s，均分后 640/400 仍有机会在 5 秒渲染预算内落盘；worker 的 90 秒同样均分。下载落盘前必须用 `BitmapFactory` 只读 bounds 验一遍正文是图片：门户页、Cloudflare 挑战页、馆方错误页都会以 200 + HTML 返回，不能进缓存。
- 改 `updatePeriodMillis`（现 1800000）前先确认渲染足够便宜：它每半小时叫醒一次 `provideGlance`，是 Doze 把零点刷新推迟时的兜底，不是刷新主路径。
- **App 前台是换日的最后一道兜底（2026-11-21 起）**：`DailyApp.onCreate` 只在进程新建时跑，进程夜里没被回收就不会再触发小组件；因此 `MainActivity.onResume` 调 `WidgetSchedule.refreshIfStale`（一次 prefs 读取 + 一次源图 stat），当日快照或源图缺失才 enqueue worker。不要再把「打开 App 会顺带修小组件」依赖在 `onCreate` 上。
- **小组件快照的身份是「日期 + 数据集戳」，不只是日期（2.12.1 起）**：`WidgetSnapshot.datasetStamp = "${BuildConfig.VERSION_CODE}:${SeedImporter.importedDigest}"`，`widgetPickIsFresh` 要求两项都相等。只比日期时，换数据集（如 2.12 换进 40 件）会在同一天把今天指向另一幅画，而面板仍拿旧 `painting_id` + 盘上旧 `src_`，`refreshIfStale` 判「已就绪」一整天不刷新。stamp 不匹配 → 重解析 + 新图落盘 + 重绘。新增任何「按日缓存画作」的地方都要带同样的戳。快照的 `painting_id` 缺失哨兵是 **-1**，不是 0——数据集 id 从 0 开始，`<= 0` 会让「今天是第 0 幅」的那一天每次渲染都重解析。
- 今日页的回溯选中日是**绝对 epochDay + 选择当日**（`TodayViewModel.Selection`），不要改回相对 offset：相对值跨零点会整体偏移一天，第二天第一次进入就会把「昨天」当成今天。
- **零点换画走 `AlarmManager`，周期任务只当兜底（2026-11-21 起）**：`WidgetSchedule.scheduleFlip` 用 `setAndAllowWhileIdle(RTC_WAKEUP)` 在 00:05 发 `ACTION_WIDGET_FLIP` 给 `WidgetFlipReceiver`，收到后先重排下一次、再 `refreshNow`。`artwork_widget_daily` 的 `PeriodicWorkRequest` 保留，用于闹铃被 force-stop / 厂商清理掉的情况；两者都是幂等的。`ensureDaily` 用 prefs 里的 `placed` 标记而不是实时 `getAppWidgetIds`——开机瞬间启动器还没绑定，实时查询为空会把闹铃误取消。
- **明天的源图必须提前落盘（2026-11-21 起）**：`WidgetPrewarmWorker`（每日 20:00 + 每次 `refreshIfStale` 判为当日已就绪时）调 `prewarmNext`，把明天的图存成 `next_<id>_v<ver>.img` 并记 `prewarm_day/prewarm_id/prewarm_stamp`；零点 `WidgetImageStore.ensure` 发现 `src_` 缺失就把 `next_` 直接 rename 提升，**不许再在零点等联网**。预热门失败只回退到联网，不算换日失败；`pruneOthers` 必须保留 `next_*`，否则预热门会被自己的清理删掉。`refreshIfStale` 只在当日已就绪时才预热明天——两者共用一把下载锁，先热明天会让当天的空白更久。**预热的有效期同样是「明天 + 数据集戳」**：换 APK/换种子后，旧 `next_` 不能再被当作明天的画。
- `WidgetUpdateWorker` 在 `updateAll` 之后顺带 `runCatching { prewarmNext }`，这就是每日的正常预热点；预热门失败不得影响今天的 `Result`（今天已经画上去了）。

## 推送调度约定（2026-11-21 起）

- 每日推送的**触发**是 `AlarmManager.setAndAllowWhileIdle`（`DailyNotifier.reschedule`），`NotificationWorker` 只负责取当天那一幅并发通知。原来的 `PeriodicWorkRequest("daily_masterpiece_push")` 在 Doze 下会被推到维护窗口（08:00 → 9:30 的实测），升级时在 `reschedule` 里显式 `cancelUniqueWork` 清掉它，不要退回去。
- 广播只做两件事：`enqueueToday`（expedited one-time work）与 `rearm`。`DailyPushReceiver` 同时接 `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` / `TIME_SET` / `TIMEZONE_CHANGED`，开机和更新后必须能重排——闹铃在重启和 force-stop 后都会丢。
- 没有申请 `SCHEDULE_EXACT_ALARM`，`setAndAllowWhileIdle` 是非精确闹钟，接受几分钟的系统对齐；**不要**为了「精确到秒」引入 exact alarm 权限。`millisUntilNext` 在时间点后 60 分钟内返回 30 秒后的补发，`show()` 用 `last_day` 去重，所以进程恰好在 08:00 启动不会把当天推送顶到明天、也不会发两条。
- `reschedule` 每次进程启动都会调用（DataStore 首次收集即发射），这是有意的：它同时修复被 force-stop 清掉的闹铃。改这里前先想清楚「重排」与「去重」的配合。
- **推送发出后要顺带刷新小组件（2026-11-21 起）**：`NotificationWorker` 在 `DailyNotifier.show` 之后调 `WidgetSchedule.refreshNow`。零点闹铃正常时它只是一次廉价重绘；零点刷新丢了或取图失败时，小组件就在通知到达那一刻换成当天画。别把这段放进 `DailyNotifier.show` 里——`show` 会因通知权限关闭而提前返回，小组件不该跟着不刷新。小组件刷新失败不得影响通知的 `Result`。

## 选题定位：每日一画，不是每日名画（2026-11-15 起）

- 用户把产品定位从「每天一幅名画」改成「每天一幅画」：**名气不是入选条件**，冷门佳作同样要推送、进特展。判断标准是「这幅画值不值得看一天」，不是「它够不够有名」。
- **探索馆藏首屏是「24 件有名」的导览，不是每日选题的翻版（2026-12-02 起）**：用户要求每个博物馆首屏取 24 件有名作品，这是为了让「点一扇门」先看到该馆的代表作；每日 365 幅仍按上一条的「值不值得看一天」选，不要因为这次改动把每日轮播改成名画榜。
- 因此**不要**再按 `TIER1` 名人榜做硬过滤（它目前只用于排序，这是对的）；新增图源、替换作品时，优先补那些「本国重要、中文世界少人知」的作品，例如库因吉、萨夫拉索夫、列维坦、弗鲁贝尔。
- 特列季亚科夫条目现在由 `scripts/apply_swaps.mjs` 的批次按 API id 精确写入；旧 `fix_tretyakov_works.mjs` 已随 `build_v3_seed.mjs` 归档到 `scripts/archive/`。别再走首页取件：`my.tretyakov.ru` 首页前九条是「现代艺术沙龙」室内照片，后三条是三张重复的《云》——那不是画。
- 应用名、通知渠道、相册目录、设置页文案统一为「每日一画」（包名 `com.dailymasterpiece.app` 与 `Daily Masterpiece` 的工程名不变）。相册目录改成 `Pictures/每日一画/`，升级前已保存的图仍在旧目录。
- **大都会探索页的图片与轮播同源**：一律走 `CommonsImage.metApiImage(objectID)`（API 同域端点）。`MetMirror.resolve` / `primaryImageSmall` 两条老链路（Commons 与 images.metmuseum.org）在本网络都不可达，不要再改回去；`met_mirror.json` 只剩「id 列表」一个用途。

## UI 配色约定（2026-11-15 起）

- **`matte` 是中性暖灰的「发丝线」色，永远不要指向 accent**。三主题曾把 matte 与 accent 设成同一个金色，导致全 app 所有 `c.matte` 描边（搜索框、特展卡片、挂画框、设置面板、缩放查看器的 2dp 画框）渲染成黄框；用户明确不要黄色框。改 `Color.kt` 时必须保持 matte 与 accent 分离。
- **容器一律「填充、不描边」，没有例外**：搜索框、chip、提示行、面板、特展卡、骨架占位只用 surface/wall 填充或完全裸排（缓存提示是一行小红点 + muted 文字）。按钮一律 `TextButton`，不要 `OutlinedButton`。2026-11-15 用户明确要求「所有地方都不要描边」，原先「确需边框时用 ink/muted 低透明度」的口子已关闭。
- **唯一保留的边框是画作装裱**：`FramedArt` 的框条与卡纸暗线、`ZoomableArtwork` 的 2dp 画框、`ExhibitionArt` 的 `c.frame` 边、`ArtworkTile` 与时间线 `HistoryRow` 的迷你装裱、小组件砖墙框。这些模拟的是实体画框，不是 UI 描边，不要跟着一起删。发丝分隔线（1dp 色块）同样保留。
- **选中态 = 墨色**：博物馆门选中填 `ink`（配 `wall` 色文字，另加一颗朱红小印作为馆别标记）、设置页主题选中用 `ink 7%` 底 + ink ✓，与 BottomNav「激活=墨色」的既有约定一致。金色 accent 只用于文字强调（「本月 · XI」「详情」链接）与功能控件（开关、下载按钮、光标）。

## 字体约定（2026-12-01 起）

- **全应用只有一套字体：Google Sans Flex**（`app/src/main/res/font/google_sans_flex.ttf`，SIL OFL 1.1）。随包的是上游变量字体裁掉多余轴后的版本：只保留 `wght`（1–1000）与 `slnt`（−10–0），`wdth` / `opsz` / `ROND` 固定在默认值，3.9 MB → 约 340 KB。`ui/theme/Type.kt` 的 `GoogleSans` 是唯一入口，`AppTypography` 已把 M3 的十五个文本角色全部换成它；新 UI 不要再写 `FontFamily.Serif` / `FontFamily.Default`。
- **这个字体没有 CJK 字形**：中文按系统字体回退，落到设备自带黑体（AOSP 为 Noto Sans CJK）。这是有意的配对（Google 自家中文产品也是 Google Sans + 黑体），不要为了「统一」加宋体回退，也不要再随包一个中文字体。
- **Canvas 绘制的分享卡**走 `GoogleSansTypefaces.regular(context)` / `bold(context)`；`ShareCard.render` 已把两个 `Typeface` 作为参数接收，不要再写死 `Typeface.SERIF` / `Typeface.SANS_SERIF`。API 28+ 用 `Typeface.create(base, 700, false)` 取变量字体的真实粗体，26–27 只能退回合成粗体。
- **桌面小组件不能引用应用内字体**（Glance `Text` 只有 `Default / Serif / SansSerif / Monospace / Cursive` 这几种系统族）：展签固定 `FontFamily.SansSerif`，`WidgetType` 的度量必须同步用 `Typeface.SANS_SERIF`。只改其中一处会出现「测量放得下、启动器省略号」。

## 页面骨架约定（2026-11-15 起）

- **今日页只有画作、墙签、诗句三块**：无页首标题、无日期导航（`DateNavigator` / `Wordmark` / `shiftDay` / `dateLabel` / `canForward` 已删）、无「查看大图与下载」按钮。画框 440dp，**点画作即进详情**。回溯日期只走时间线。
- **时间线与设置页也没有页首标题**。时间线只保留「回到今天」按钮（非今日时右对齐出现），设置页以「每日推送」SectionHeader 开头。
- **画框只有一套**：`PaintingMount` 是唯一的实体装裱外壳（阴影 + 渐变框条 + 卡纸窗口），`PaintingFrame`（静态）与 `ArtworkViewer`（缩放）都套它。不要给 `ArtworkViewer` 另画平面框，那会让详情页与今日页的框不一致。今日与详情均 440dp，探索详情 300dp。
- **详情页不显示诗句**：`DetailViewModel` 仍从 `PoemSource` 取 `poem`，但只用于 2.15.7 分享卡透传，不在详情页排版；`DetailUiState` 的这个字段不是页面内容契约。

## 时间线约定（2026-11-15 起）

- 时间线回溯 **30 天**（`TimelineViewModel` 的 `(0..29)`），不再是 7 天。`TimelineViewModelTest` 钉住天数与「从今天逐日递减」的顺序。数据层无需改：`pickFor` 对任意 epochDay 都确定性取值。
- 日历条是**横向滚动**的固定 44dp chip（间距 5dp），选中日自动滚进可视区。不要改回 `weight(1f)` 平分一行——30 个每个只剩约 12dp，字放不下。
- 列表用 `LazyColumn`，头部与日历条固定、不随列表滚走。改回整屏 `verticalScroll` 会让 30 张缩略图同时进构图、同时发起加载。




