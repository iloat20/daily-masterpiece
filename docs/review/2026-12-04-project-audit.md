# 全项目审计 · 2026-12-04

审计对象：`milan`（每日一画，`com.dailymasterpiece.app`），审计前为 2.16.0 / versionCode 39。
范围：`app/src` 全部 Kotlin 源码、Manifest、资源与 assets、构建脚本、README / PRIVACY / NOTICE、git 工作树。
方法：逐文件阅读 + 全仓符号引用计数 + assets JSON 结构校验 + 合并清单比对 + lint 全量导出 + 单测 / release 构建。

> **第二轮处置（同日）**：P0-1 选择“接回”SMK / 史密森尼 / 耶鲁，P0-2 把 `releases/` 从 42 个 APK 收到 2 个，其余可修项已直接修掉。处置明细与新的验证记录见 [`2026-12-04-reconnect-and-cleanup.md`](2026-12-04-reconnect-and-cleanup.md)。本文件保留第一轮审计现场，便于对照。

结论：**代码本身没有发现会在普通使用中立即崩溃的缺陷**；发现并修复了 1 个真实的功能缺口（Android 8–9 保存相册必然失败）、若干死代码 / 重复实现 / 过期文案，以及 3 个输入边界兜底。剩余问题主要是**产品取舍、仓库卫生和性能上的“可做但不该擅自做”**，列在第二节供你拍板。

---

## 一、已修复（16 项）

### 1. Android 8–9「保存 / 下载原图」必然失败（真实功能缺口）

`MediaStoreSaver.toGallery()` 在 `SDK_INT < 29` 时直接 `File(Environment.getExternalStoragePublicDirectory(DIRECTORY_PICTURES))` 写公共目录，再用 `MediaStore.insert(DATA)` 登记；但合并后的 Manifest 里没有 `WRITE_EXTERNAL_STORAGE`。结果是 Android 8/9 上点「保存」或「下载原图」一定 `EACCES`，而 `PRIVACY.md` 把这点写成“已知限制”。

修复：
- `app/src/main/AndroidManifest.xml` 声明 `WRITE_EXTERNAL_STORAGE`，`maxSdkVersion="28"`（Android 10+ 走分区存储，不声明也不申请）。
- 新增 `ui/common/GalleryPermission.kt`：`LegacyGalleryPermission.needed()` + `rememberGalleryWriteGate()`；只在 API 26–28 且未授权时弹一次运行时权限，授权后继续原动作，拒绝则走原有失败提示。
- `DetailScreen` 的「下载原图」「保存为图片」、`ExploreDetailScreen` 的「高清原图」都套上这道门。
- 同步改 `PRIVACY.md`（权限从 3 个业务权限改为 4 个，新增逐条说明，并把“未申请、保存会失败”改成“保存前请求、拒绝后失败”）与 `LegalScreen`（新增 `WRITE_EXTERNAL_STORAGE` 行）。

> 说明：本机无 adb 设备/模拟器，运行时授权流程只做到编译、lint、release 通过；**未在 Android 8/9 真机上点过**。

### 2. `AppContainer` 建了两个 `MediaStoreSaver`

`artworkRepository` 内部 `new MediaStoreSaver(applicationContext)`，字段 `mediaStoreSaver` 又建一个，两者各自 lazy 一个 90s 读超时的 OkHttp 客户端。改为先声明 `private val mediaStoreSaver`，`artworkRepository` 复用它；下载原图与保存卡片从此共用一个连接池。

### 3. `SeedImporter.installStamp()` 用 `available()` 当文件长度

原实现每次启动额外打开两次 asset 流，`InputStream.available()` 也不保证返回资源总长。改为只用 `PackageInfo.lastUpdateTime` 做快路径；内容是否变化仍由后面的 SHA-256 digest 兜底（注释已写清）。

### 4. UA 固定在 `1.0`

`UserAgentInterceptor` 的 `DailyMasterpieceApp/1.0` 与 2.16.x 不符，改为 `BuildConfig.VERSION_NAME` 动态拼接（2.16.1 起生效）。

### 5. `DetailScreen` 重复 new 数据源包装

详情页原来自己 `RoomPaintingSource(container.db.paintingDao())` / `RoomPoemSource(...)`，而 `AppContainer` 已有 `paintingSource` / `poemSource`。改为复用容器实例，少两个包装对象，也避免以后在容器里加缓存时详情页绕过。

### 6. `WidgetCopy` 两个相同的日期 formatter

`DATE` 与 `DAY_CLOCK` 都是 `MM/dd`；`stamp()` 改用 `DATE`，删掉 `DAY_CLOCK`。

### 7. 小组件 `.part` 临时文件永久堆积

`WidgetImageStore.pruneOthers()` 原来把所有 `name.contains(".part")` 都当“自己的文件”保留，失败下载遗留的 `.part` 永远不删。改为**只保留 10 分钟内修改过的 `.part`**（避免和正在写入的临时文件打架），超时的当垃圾清掉。

### 8. `CachedArtworkImage` 对空候选缺少兜底

`candidates[attempt.coerceAtMost(candidates.lastIndex)]` 在候选为空时是 `index = -1`，会在组合期抛 `IndexOutOfBoundsException`。现在候选为空直接画空 `Box` 返回。当前 URL 构造基本不会产生空列表，但这是零成本的边界保护。

### 9. `ShareCard` 对 0 / NaN 画布比例没有兜底

`painting.imageWidth=0` 时 `aspect=0`，`picH = inner/0 = Infinity`，最终画框宽度塌成 0，分享卡会出现一条细线。现在比例统一 `takeIf { isFinite() && > 0 } ?: 4f/3f`。

### 10. API 28 及以下 `MediaStore.insert` 返回 null 被当成成功

原来 `resolver.insert(...)` 的返回值直接丢弃，登记失败也报成功。改为 `checkNotNull(...)`，让保存失败如实回到 UI。

### 11. 三份标题清洗正则

`ArtworkRepository.safeFileName`、`CardSaver.cardFileName`、`ExploreDetailViewModel.download` 各写一遍 `[\\/:*?"<>|\p{Cntrl}]`，且每次都新建 `Regex`。统一为 `data/download/CardSaver.kt` 里的 `safeFileStem(title, fallback)` + 一个顶层 `Regex`，三处调用；行为与文件名格式完全不变。

### 12. `ui/common/Icons.kt` 是死文件

整文件只有一个 `BottomNavIcons`，全项目 0 引用（底栏直接用 `Tab` 里的 `ImageVector`）。已删除。

### 13. `DailyNotifier` 两条 `minSdk 26` 下恒真的分支

`Build.VERSION.SDK_INT >= O`（建通知渠道）和 `>= M`（PendingIntent flags）在 minSdk 26 永远为真，lint `ObsoleteSdkInt` 两条。已去掉分支与 `android.os.Build` import。

### 14. `SmithsonianModule.isConfigured` 0 引用

删掉；`BuildConfig.SI_API_KEY` 仍由接口默认参数使用。

### 15. 文档数字不一致

- `README.md` 测试章节仍写“242 项单元测试”，实际 254 → 改为 254。
- `README.md` 门图脚本段写“约 268 KB”，实际 10 张 WebP 合计 200,882 B → 改为“WebP 约 196 KB”。
- `LegalScreen` 写“43 张封面约 0.8 MB”，实际 323,168 B → 316 KB；门图“0.27 MB” → 196 KB。
- `PRIVACY.md` 权限数量与 Android 8–9 限制文案随第 1 项同步更新。

### 16. 版本号与发布记录

`versionCode 39 → 40`，`versionName 2.16.0 → 2.16.1`；README 头部版本、版本表新增 2.16.1 行（2.16.0 行保留为历史）。原因是源码已变更，若继续叫 2.16.0 会与上一轮已交付的 APK 无法区分。

---

## 二、需要你审查 / 拍板（未擅自改）

### P0 · 产品取舍

**1）SMK / Smithsonian / Yale 三套“活代码但产品不可达”的探索集成**

现状：`ExploreRepository` 里 `refreshSmk / refreshSi / refreshYale`、`searchSmk / searchSi / searchYale`，`SmkApi` / `SmithsonianApi` / `LuxApi`，`SmkMapper` / `SiMapper` / `YaleMapper` 全在，单测 `MuseumSourcesTest` 约 300 行也在跑；但 `SEARCH_ALL_SOURCES` 只含 10 家，`Wings.all` 10 家、`MuseumDoors.visible` 9 扇门，三家没有入口。SMK 在 `LegalScreen` 注明“探索页已撤下；每日 25 件待轮换”；SI 需要 API key；Yale 的 LUX 详情链路依赖逐件 manifest + rights。

三个选项：
- **接回**：给 SMK/SI/Yale 补 500 件内容门槛、门图、`Wings` 条目，并解决 SI key 与 Yale manifest 延迟；
- **删掉**：删 3 个 API、3 个 mapper、6 个 Repository 方法、对应测试，代码量与测试时间都会下降；
- **冻结**：保留但加 `@Deprecated`/注释，明确“不可达、待重接”，避免后来者以为它在产品里。

我倾向**删掉或冻结**；但这是产品能力取舍，不属“确信可改”。

**2）`releases/` 的 APK 仓库膨胀**

磁盘上 42 个 APK，合计 **157.8 MB**；其中 **20 个被 git 跟踪（75.2 MB）**，另外 22 个（含 2.16.0/2.16.1）是未跟踪状态。`.gitignore` 先 `*.apk` 又 `!releases/*.apk` 反向放行，导致“新 APK 不自动进库、旧 APK 已进库”的混合状态。

建议：`git rm --cached releases/*.apk`，只保留最近 1–2 个在 Releases/外部存储；`.gitignore` 改成 `releases/*.apk`（去掉 `!`），需要留档的用 Git LFS 或 release 附件。这会改写历史索引但不会删工作区文件。

**3）137 个未提交改动 + CRLF 噪声**

`git log` 最新提交仍是 `f06271c release: 2.15.8 (38)`；`core.autocrlf=true`、无 `.gitattributes`，每个文本文件都报 “LF will be replaced by CRLF”。建议：
- 加 `.gitattributes`：`* text=auto eol=lf`、`*.bat eol=crlf`、`*.apk binary`、`*.webp binary`、`*.ttf binary`；
- 先 `git add --renormalize .` 单独提交一次“仅换行”提交，再提交功能改动，避免 diff 无法审阅。
这会触发一次大规模 renormalize diff，属于仓库策略，需你确认。

### P1 · 体验 / 架构

**4）应用图标与通知小图标仍是系统相册图标**

`AndroidManifest` 的 `android:icon="@android:drawable/ic_menu_gallery"`，`DailyNotifier.setSmallIcon(android.R.drawable.ic_menu_gallery)`；没有 adaptive icon、没有 `roundIcon`。功能不受影响，但桌面/通知栏看起来像“系统相册”。需要视觉确认（可以用 `museum_met.webp` 做 adaptive foreground，或另画一枚“画框+朱印”图标）。

**5）`allowBackup` / `dataExtractionRules` 未声明**

Manifest 没有 `allowBackup`、`fullBackupContent`、`dataExtractionRules`。当前默认允许备份：收藏、历史、设置会进云备份；`noBackupFilesDir` 里的每日/小组件缓存本身已被系统排除。需要决定：是否要让“收藏与历史”跟随 Google 备份；若要，建议显式 `allowBackup="true"` + `dataExtractionRules` 排除 `cacheDir`/`filesDir` 下可重建内容；若不要，显式 `allowBackup="false"`。这是数据策略，不擅自改。

**6）每次回前台都重渲染小组件**

`MainActivity.onResume` → `WidgetSchedule.refreshIfStale()`；当 snapshot 当天且图已就绪时，`ready` 分支仍 `refreshInline` → `resolveTodaySnapshot` → `hasSource` → `ArtworkWidget().updateAll()`，等于每次回前台都重建一次 RemoteViews；`TodayScreen` 图片 `onLoaded` 在已有源时也会 `updateAll`。目前这样做的唯一必要理由是**主题切换后让小组件换色**。建议：快照里存 `themeKey`，只有主题/日期/数据集变化才 `updateAll`；或设置页改主题时直接触发一次小组件刷新。这是性能优化，不改会继续每次启动多几次 binder 调用（量不大，但确实冗余）。

**7）`ImageWarm.schedule()` 每次冷启动都入队一次全量预热**

`DailyApp.onCreate` 无条件 `enqueueUniqueWork("image_bulk_warm", KEEP, OneTimeWork)`；该 work 成功后，下次冷启动 `KEEP` 会重新入队。`warmAndWait` 内部对 365 张每日图 + 592 张展墙图逐张 `cached()`（SHA-256 + 文件 stat），已缓存的不会重新下载，但每次启动仍会做一轮全量存在性扫描。建议持久化“当前 dataset stamp 已预热完成”，命中则跳过；或在 `ImageWarmWorker` 入口先比较 `SeedImporter.importedDigest` 与上次预热记录。

**8）`NgaIndex` 与 `NationalmuseumIndex` 约 90% 重复**

两个类都有 `loader / lazy items / searchKeys / browse / search / empty / fromJson / fromAssets`，只有 asset 名、id 前缀、URL 构造不同。可抽一个 `StaticJsonIndex(asset, idPrefix, imageUrl)` 基类/函数，预计省 100–130 行，并让新增静态馆只改一行。涉及两个文件与测试，属结构性重构，未擅动。

**9）凌晨 00:05 同时有 Alarm 和 WorkManager 两条换日路径**

`WidgetSchedule.ensureDaily` 既 `scheduleFlip()`（AlarmManager 每天 00:05）又入队 `PeriodicWorkRequest(1 DAY, initialDelay 00:05)`；`WidgetFlipReceiver` 和 `WidgetUpdateWorker` 都会 `refreshNow`，零点可能重复抓图/重渲染。建议二选一：保留 Alarm 作为主路径，周期 Work 改为 01:00 兜底；或反过来。

**10）探索缓存的 legacy `source` 行**

`ExploreDao.bySource(key, bareKey)` 的 SQL 是 `source = :key OR source = :bareKey`，`cached()` 传 `("cleveland:", "cleveland")`，这是在兼容旧版本写入的无冒号 key。`store()` 的 `deleteBySource(key)` 只删精确 key，旧的无冒号行不会被新结果覆盖，只能等 30 天 `pruneOlderThan`。若确认旧格式已无设备在用，可加一次迁移删除 `source NOT LIKE '%:%'` 的行；否则保留兼容，但要知道它会短暂造成 `cached()` 里新旧混排。

### P2 · 一致性 / 小账

**11）故宫馆藏数 13,844 vs README 13,845**

`MuseumDoors.inventories[SOURCE_DPM] = 13_844`，README 第 77 行写“13,845 幅”。这个数字只用于 500 件门槛判断，不显示；但两处不一致。需要按 DPM `queryList` 实际返回核对后统一。

**12）README 2.15.2 历史条目仍写 `museum_*.jpg`**

2.15.2 当时确实是 JPEG，2.15.8 才转 WebP；作为历史记录可以不动，但读者容易误以为当前资源是 jpg。建议在那句后加“（2.15.8 起转 WebP）”。

**13）未读的设计 token / 仅测试 API**

- `ThemeColors.accent2` 三个主题都填了值，但全项目无读取（0 引用）；
- `DailySelector.poemIndex` 只有测试引用；
- `CollectionIndex.forCalendarMonth` 只有测试引用；
- `Wings.all`、`MuseumDoors.all` 是注册表，保留合理。

这些不是 bug，删不删取决于是否还想留扩展点。

**14）`TimelineViewModel` 串行 30 次 `pickFor`**

`build()` 对 0..29 每天调用一次 `repo.pickFor(day)`，每次都 `withContext(Dispatchers.Default)` 再加锁；数据在内存里，30 次切换开销很小但没必要。可加 `pickFor(epochDays: List<Long>)` 批量接口，一次锁内取 30 个。

**15）分享卡每次都重新下载母版**

`ShareComposer.loadArtwork` 用 `NetModule.shared` 现拉 `painting.commonsUrl` 的候选链，不复用今日页 Coil 已解码的图。分享是低频动作，影响不大；若想快，可在 `DetailScreen` 把 `PaintingFrame` 的 bitmap 传下去（注意生命周期与 recycle 归属）。

**16）详情页「下载原图」失败没有提示**

`DetailViewModel.download` 失败只把 `progress=null, done=false`，UI 没有 `downloadFailed` 文案；「保存为图片」有“保存失败，检查相册权限后重试”。建议补一个 `downloadFailed` 字段与一行提示，尤其 Android 8/9 拒绝权限后。

**17）空资源目录**

`app/src/main/res/drawable/`、`app/src/main/res/layout/` 是空目录，git 不跟踪空目录，只存在于本机；不影响构建，可删可留。

**18）`scripts/archive` / `probes` / `swaps` / `tools/hand-me-downs-workers`**

`scripts/archive` 17 个一次性脚本、`probes` 抓包脚本、`swaps` 替换脚本；`tools/hand-me-downs-workers` 是完整 Node/Cloudflare Workers 子项目（已被 gitignore）。这些不属于 APK，但让仓库看起来比实际复杂。建议移到 `docs/archive/` 或单独仓库；`hand-me-downs-workers` 如果不再用直接删。

---

## 三、已核验为正常（避免重复怀疑）

- **assets 7 个 JSON**：`collections.json` 183,608 B（12 展 / 592 件 / 无重复 / 月份 1–12 齐全）、`famous_24.json` 69,390 B（191 件：cleveland/va/getty/nga/dpm/mia 各 24，tretyakov 23，rijks 18，met 6）、`met_mirror.json` 753 B、`nationalmuseum_paintings.json` 36,133 B、`nga_paintings.json` 424,565 B、`seed_paintings.json` 431,753 B、`seed_poems.json` 90,235 B。
- **随包图片**：`assets/covers/` 恰 43 张 WebP，合计 323,168 B（约 316 KB），`index.json` 43 条 / width=256；`res/drawable-nodpi/museum_*.webp` 恰 10 张，合计 200,882 B（约 196 KB）。
- **清单权限**：合并后 `INTERNET`、`ACCESS_NETWORK_STATE`、`POST_NOTIFICATIONS`、`WRITE_EXTERNAL_STORAGE(maxSdk=28)`、`RECEIVE_BOOT_COMPLETED`、`WAKE_LOCK`、`FOREGROUND_SERVICE` + WorkManager 的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`；没有多余的存储/定位/相机权限。
- **`MuseumDoors` 映射**：`Wings.all` 10 家与 `MuseumDoors.covers/artists/inventories` 一一对应；`visible` 9 家，Nationalmuseum 187 件被 500 门槛拦下；单测 `MuseumDoorsTest` 通过。
- **`DailySchedule.order`**：按馆分队列 + 固定 seed + 同画家/同馆去邻，365 条可重复生成；`DailySelector` 锚点 2026-01-01、issue 1..365。
- **探索图候选链**：`CommonsImage.candidates` 至少有 1 个元素；`ExhibitionImageCache` v3 / 640px / 140MB / 700 文件 / 单文件 4MB；`clear()` 有 generation 防回写；`DailyImageCache` v1 / 960px / 140MB / 400 文件。
- **lint**：0 error；35 条全部为 warning/hint（UseKtx 22、ModifierParameter 5、AutoboxingStateCreation 3、UnusedAttribute 3、ChromeOsAbiSupport 1、OldTargetApi 1），无 UnusedResources。

---

## 四、验证记录

| 项 | 结果 |
|---|---|
| `:app:compileDebugKotlin` | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest` | 37 suites / **254 tests / 0 failures / 0 errors** |
| `:app:lintDebug` | BUILD SUCCESSFUL；0 error，32 warning + 3 hint |
| `:app:assembleRelease` | BUILD SUCCESSFUL（R8 + shrinkResources） |
| APK | `3,852,336 B`（约 3.85 MB） |
| SHA-256 | `74BB7C0F59BC03B219AED55B91A0414275354B32011334D6768D57CD0D922FFE` |
| 产物 | `releases/DailyMasterpiece-v2.16.1-audit-arm64.apk` |

**边界**：本机没有 adb 设备、没有模拟器/AVD、没有 Macrobenchmark，因此**没有真机冷启动耗时、帧率、内存峰值、Android 8/9 权限弹窗实测**；所有结论到源码 / 编译 / 单测 / lint / release 级别。

---

## 五、审计中的一次误判（记录备查）

`ExploreRepository.store(items, key, keepExisting)` 起初看起来是“死参数”：先 `deleteBySource(key)`，再按 `keepExisting` 选 `insertIfAbsent`，删除后表里已无同 key 行，`IGNORE` 似乎没意义。我把它删掉后，`ExploreRepositoryTest.searchDoesNotStealTheBrowseRowItReturns` 立刻失败——这个参数的真正作用是**保护浏览行**：搜索 key 是 `cleveland:query`，浏览行 key 是 `cleveland:`，`deleteBySource` 只删搜索 key，`insertIfAbsent` 防止搜索结果用同一个 `sourceId` 覆盖掉浏览行。已完整回滚，并保留测试。结论：**看起来死的参数不一定死，先跑测试再下结论**。
