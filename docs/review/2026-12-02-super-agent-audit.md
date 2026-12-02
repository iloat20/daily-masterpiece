# 项目 Bug 审查报告 — 每日一画 / Daily Masterpiece

> **执行方式**：本次由 DeepSeek Harness Super-agent（Router + Worker 双层）执行。Router 建立基线后并行派发 3 个互不重叠的 Worker（数据层/探索页/小组件+文档），随后对全部候选缺陷逐条复核、去重、定级。**模型路由**：DeepSeek account provider（`deepseek-v4-pro`）；DeepSeek 官方 API key 当前不可用、OpenRouter 免费额度已耗尽，均未使用。
> **构建/测试状态**：Super-agent 沙箱禁止写用户主目录 `.gradle`，未能在其内部执行 `testDebugUnitTest --offline`；主环境随后单独执行 `testDebugUnitTest --offline --rerun-tasks`，结果为 **238 tests / 0 failures / 0 errors / 0 skipped**。

## 一、结论

1. **未发现 P0（崩溃/数据丢失/隐私法律硬伤），也未发现 P1（明显功能回归）**——56 个改动文件 + 新增文件整体防御性编写良好，Room 迁移、Coil 单例、收藏契约、许可四件套等高风险路径均符合 AGENT.md 硬约束。
2. 最值得优先处理的是 **Getty 图片越界请求**：`sizedUrl` 对源图 <1080px 的 Getty 藏品构造 `!1080,1080` 会命中 HTTP 400，在缓存未就绪/计费网络下图片无法显示（`isGettyUrl` 是只定义未接线的死代码）。
3. 次之是 **推送补发窗口常量 15 与事实源 AGENT.md 的 60 分钟不符**（15–60 分钟窗口启动会漏当天推送），以及 **探索页搜索态误点亮下拉刷新指示器**（违反「搜索态不触发刷新」）。
4. 其余为文档/许可一致性与边界/性能/资源类（均为 P2）。
5. **可发布**：无阻断项；建议发布前修复 Getty 越界请求、对齐推送补发窗口，并同步 README/PRIVACY/LegalScreen/AGENT.md 的陈旧版本戳与描述。

## 二、缺陷清单（共 14 条，均为 P2；按影响排序）

### P2-1  Getty `sizedUrl` 对源图小于请求尺寸的藏品构造越界 `!w,h`，命中 HTTP 400
- **位置**：`app/src/main/java/com/dailymasterpiece/app/data/img/CommonsImage.kt:270`（`sizedUrl` 的 `isIiifUrl` 分支）
- **症状与触发条件**：`isIiifUrl`（:53-56）包含 `media.getty.edu`，`sizedUrl` 对 IIIF 一律 `replace(IIIF_REGION_RE, "/full/!$width,$width/")`，而 Getty 对超过源图尺寸的 `!w,h` 返回 400。`DailyImageCache.FALLBACK_WIDTH=1080`（`DailyImageCache.kt:70`），当某幅源图 ≤1024px 的 Getty 藏品本地缓存尚未落盘（冷启动瞬间 / 计费网络 / 离线）时，1080 回退请求被拒，今日墙/特展墙报「图像暂时无法载入」。计费网络下缓存永不预热，该图**持续性**不可显示。
- **证据**：`CommonsImage.kt:107-110` 注释明写「Getty refuses any `!w,h` larger than the source (HTTP 400)… a 1024px archive scan cannot be asked for at 2400」，并定义了 `isGettyUrl`，但 `isGettyUrl` 全库仅 1 处匹配（定义处），**从未在任何分支被调用**；`highResUrl`（:251）对 IIIF 走 `iiifMax`（`/full/max/`）避开了此坑，唯独 `sizedUrl` 未特判。`AGENT.md:88` 明确「有 1024px 的藏品」+ 400 行为。
- **根因**：`sizedUrl` 把「有任意尺寸档的 IIIF」与「源图小于请求尺寸会 400 的 Getty」混在同一条 `isIiifUrl` 分支；`isGettyUrl` 是为处理它而写但未接线。
- **修复建议**：在 `CommonsImage.sizedUrl` 中把 `isGettyUrl` 提前分支（Getty 的屏幕档用 `min(width, 1024)` 或沿用存储档 800、不放大），与 `highResUrl` 的 Getty `full/max` 语义对齐；改后同步 `CommonsImageTest` 与 `verify_seed.mjs` 取样断言。
- **验证方式**：对已知 1024px 藏品的 Getty URL 调用 `sizedUrl(url, 1080)`，应返回 ≤1024 的盒子而非 `!1080,1080`；或网络可达时 HEAD `!1080,1080` 不再 400。

### P2-2  每日推送补发窗口常量 15 分钟，与事实源 AGENT.md 的「60 分钟」不符
- **位置**：`app/src/main/java/com/dailymasterpiece/app/notify/DailyNotifier.kt:39`（`CATCH_UP_MINUTES = 15L`），判断处 `:164`
- **症状与触发条件**：进程在推送时间点之后 15–60 分钟启动时，按事实源应在 30 秒后补发当天推送，但代码只补发 15 分钟内的；15–60 分钟窗口内启动会把闹钟排到明天、漏掉当天推送。
- **证据**：`DailyNotifier.kt:39` 常量 15；`AGENT.md:125`「`millisUntilNext` 在时间点后 60 分钟内返回 30 秒后的补发」。
- **根因**：常量 15 与事实源 60 不一致（该文件本次未改，为历史遗留；需判定哪一侧为真——代码注释「How late a process start may still catch up」写得刻意，可能 AGENT.md 才是过时侧）。
- **修复建议**：将 `CATCH_UP_MINUTES` 改为 60，或反向修订 AGENT.md:125；需由维护者确认产品意图。
- **验证方式**：构造时间点后第 20 分钟调用 `millisUntilNext`，预期返回 30s 补发而非 `next.plusDays(1)`。

### P2-3  探索页搜索态误点亮下拉刷新指示器（违反「搜索态不触发刷新」）
- **位置**：`app/src/main/java/com/dailymasterpiece/app/ui/explore/ExploreScreen.kt:139`；根因在 `ExploreViewModel.kt:68-69,77`
- **症状与触发条件**：浏览墙加载完成后（`loaded=true`）输入关键词，`searchLoading=true` → 合流的 `s.loading=true` → `refreshing = s.loading && s.loaded = true`，`PullToRefreshBox` 顶部指示器在搜索期间持续转圈，与网格内「检索中…」叠加成两个 loading。
- **证据**：`ExploreViewModel.kt:68` `combine(browseLoading, searchLoading, ...) { b, s, ... -> ExploreMeta(b || s, ...) }`；`ExploreScreen.kt:139` `val refreshing = s.loading && s.loaded`。`AGENT.md:23`「搜索态不触发刷新」。
- **根因**：ViewModel 内部已用 `refreshSeq/searchSeq` 分离浏览/搜索 loading，但暴露给 UI 的 `ExploreUiState.loading` 仍是 `browseLoading || searchLoading` 合流布尔，`refreshing` 本应只反映浏览网格刷新却被搜索态误点亮。
- **修复建议**：在 `ExploreUiState` 暴露独立的 browse loading，或让 `refreshing = s.loading && s.loaded && s.query.isBlank()`，使指示器只由浏览刷新驱动。
- **验证方式**：冷启进探索 tab、等墙加载完，输入关键词观察顶部是否出现下拉转圈；预期搜索期间不出现。

### P2-4  Nationalmuseum 浏览结果不落库，详情页 `byId` 解析可能失败（潜在/当前难触发）
- **位置**：`app/src/main/java/com/dailymasterpiece/app/data/repo/ExploreRepository.kt:113-115`（`browse` 的 `else` 分支未 `remember`）与 `:138`（`SOURCE_NATIONALMUSEUM -> nationalmuseumIndex?.browse(limit)`）
- **症状与触发条件**：`browse()` 只在 `curated.isNotEmpty()` 分支调用 `remember(selected, sourceKey(source))`（:111），无策展列表的馆走 `else { liveBrowse(...) }` 不落库。Nationalmuseum 是 Wings.all 里唯一无 famous_24 策展列表的馆，故 `browse(Nationalmuseum)` 只返回本地索引结果、从不写 ExploreCache；详情页 `byId(sourceId)` 命中 null 时显示「该作品已不在当前缓存中」。当前因该馆 187 件低于门槛不设门、且 seed/collections 无 `nationalmuseum` 前缀，无直接 UI 入口触发；仅「搜索 → 详情 → 馆藏标签 → 切馆 → 点另一件未搜过的作品」这条绕路可达。
- **证据**：`ExploreRepository.kt:96-98` KDoc「Curated rows must be written through remember… byId 从缓存解析」，与 `:113-115` 的 `else` 分支漏 `remember` 相矛盾；`AGENT.md:79`「browse 必须把整组 remember(items, sourceKey(source)) 写入 ExploreCache 再返回」对非策展馆同样应适用。
- **根因**：持久化契约只落在策展分支，本地索引直连分支漏了 `remember`。
- **修复建议**：`browse` 的 `else` 分支在返回前同样 `remember(items, sourceKey(source))`（或让 Nationalmuseum 调用方统一落库）。
- **验证方式**：补一条 `repo.browse(SOURCE_NATIONALMUSEUM, 24)` 后 `repo.byId(first.id)` 非空的回归用例（现有 `NationalmuseumDatasetTest` 只测 index 层，未钉住 repo 层持久化）。

### P2-5  README 头部版本号过期（2.15.5/35 vs 实际 2.15.7/37）
- **位置**：`README.md:7` vs `app/build.gradle.kts:41-42`
- **症状/证据**：README:7 写「版本 2.15.5 (versionCode 35)」，代码实际 `versionCode=37 / versionName="2.15.7"`，README 内部自相矛盾（版本记录表 `:290-291` 已到 2.15.7/37）。
- **根因**：2.15.6/2.15.7 两次发版只更新了版本记录表，未回改头部元信息行。
- **修复建议**：README:7 改为「版本 2.15.7 (versionCode 37)」。
- **验证方式**：grep README 头部与 `app/build.gradle.kts` 的 versionCode/versionName 一致。

### P2-6  PRIVACY.md 适用版本戳过期（2.15.0）
- **位置**：`PRIVACY.md:3`
- **症状/证据**：写「适用版本：每日一画 2.15.0」，落后 7 个 patch；`app/build.gradle.kts:42` 为 2.15.7。
- **根因**：发版未回改隐私说明版本戳。
- **修复建议**：改为 2.15.7。
- **验证方式**：grep PRIVACY 版本戳与 versionName 一致。

### P2-7  LegalScreen 隐私段权限清单缺 3 个调度权限（与 PRIVACY.md / 合并后 APK 不一致）
- **位置**：`app/src/main/java/com/dailymasterpiece/app/ui/settings/LegalScreen.kt:129-132`
- **症状/证据**：LegalScreen 只列 `INTERNET / ACCESS_NETWORK_STATE / POST_NOTIFICATIONS / 相册` 四条，漏 `WAKE_LOCK / RECEIVE_BOOT_COMPLETED / FOREGROUND_SERVICE`；`PRIVACY.md:42-44` 已列全 6 项；`AndroidManifest.xml:8` 显式声明 `RECEIVE_BOOT_COMPLETED`（且 WorkManager 还会并入 `WAKE_LOCK`/`FOREGROUND_SERVICE`）。违反 `AGENT.md:52`（LegalScreen 是离线副本）与 `:54`（权限以合并后 APK 为准）。
- **根因**：LegalScreen 权限段未随 PRIVACY.md 同步（「详情见 PRIVACY.md」缓解部分）。
- **修复建议**：补齐三条 `PermissionLine`；`RECEIVE_BOOT_COMPLETED` 的引入方写「本项目 + WorkManager」。
- **验证方式**：`aapt2 dump permissions` 合并后清单与 LegalScreen 逐条一致。

### P2-8  AGENT.md:157 与 DetailViewModel 的 `poem` 字段矛盾（事实源过期，代码正确）
- **位置**：`app/src/main/java/com/dailymasterpiece/app/ui/detail/DetailViewModel.kt:25,44-45,58` vs `AGENT.md:157`
- **症状/证据**：AGENT.md:157 断言「DetailViewModel 不再依赖 PoemSource，DetailUiState 没有 poem 字段」，实际两者都在（`poem: Poem? = null`、`private val poems: PoemSource`、`load` 里 `poems.byIndex(id)`）。功能无错：详情页**不显示**诗句（首句满足），`poem` 仅为 2.15.7 分享卡透传（`share.compose(painting, current.poem, palette)`）。
- **根因**：2.15.7 分享卡需诗句，把 poem 流回 DetailViewModel；AGENT.md:157 未随该特性更新。
- **修复建议**：修订 AGENT.md:157 为「详情页不显示诗句，但 DetailUiState 为分享卡透传 poem」。
- **验证方式**：确认分享卡在诗句缺失时仍能制卡（已有单测覆盖）。

### P2-9  README:24 与 AGENT.md:20 详情转场描述陈旧（代码已改 cross-fade，AGENT.md 内部自相矛盾）
- **位置**：`README.md:24`、`AGENT.md:20`（陈旧）vs `AGENT.md:26`、`AppNav.kt:129-134`（现行为）
- **症状/证据**：README:24 与 AGENT.md:20 仍写「详情推入/返回走 HorizontalSharedAxisNavigationTransitions」；AGENT.md:26 已改为「详情 push/pop 用 cross-fade，不要用 HorizontalSharedAxisNavigationTransitions」，代码 `fadeIn(tween(240)) togetherWith fadeOut(tween(160))`。即 **AGENT.md 内部第 20 行与第 26 行互相矛盾**，README:24 跟随了陈旧的第 20 行。
- **根因**：2.15.0 引入 cross-fade 后，AGENT.md 第 20 行与 README:24 未同步删除旧表述。
- **修复建议**：删改 AGENT.md:20 与 README:24 中关于详情转场的旧句，统一为 cross-fade。
- **验证方式**：grep README/AGENT.md 无「详情…HorizontalSharedAxisNavigationTransitions」残留。

### P2-10  AGENT.md 特展件数「598」与资产实际 592 不符
- **位置**：`AGENT.md:35`（「当前基线：598 幅」）、`:69`（「466/598 幅」）、`:70`（「598 个 id」）
- **症状/证据**：`collections.json` 实际为 592 幅/592 唯一 id（`NOTICE.md:16/95`、`README.md:148` 均为 592；2026-11-28 移除 6 件 SMK 后由 598 → 592）。
- **根因**：SMK 撤展后 collections 由 598 减到 592，AGENT.md 三处计数未同步。
- **修复建议**：AGENT.md 三处 598 改为 592（`466/598` 相应改为 `466/592` 或按当前实际值修正）。
- **验证方式**：`node scripts/verify_all.mjs --fast` 或 `jq length collections.json` 确认 592。

### P2-11  小组件 `writeCrop` 清理旧裁切时未跳过 `.part` 临时文件（并发竞态）
- **位置**：`app/src/main/java/com/dailymasterpiece/app/widget/ArtworkWidget.kt:447-449`
- **症状与触发条件**：两个不同尺寸的 render（resize 期间 launcher 触发 + `updateAll`，或多实例不同尺寸）并发写同一画作的不同裁切文件时，先完成者会 `delete()` 掉另一方的 `.part`/已落盘裁切，导致对方 `renameTo` 失败或裁切被误删，下一轮才重烤（瞬时空白/多余解码）。
- **证据**：`:447-449` 的 filter `.startsWith("${target.name.substringBefore('_')}_") && it != target` 会命中 `123_800x600_v11.jpg.part` 这类在途 `.part`；`WidgetImageStore.pruneOthers`（:647）已按要求 `name.contains(".part")` 跳过，本处是另一处独立清理、未跳过。
- **根因**：`writeCrop` 的「只留当前尺寸裁切」清理未排除在途 `.part`。
- **修复建议**：filter 加 `&& !it.name.contains(".part")`，或改用唯一临时文件名。
- **验证方式**：并发触发两个不同 `photoWidth` 的 `writeCrop`，观察对方裁切/`.part` 是否被误删。

### P2-12  `prewarmId` 用 0 作「未预热」哨兵，而 painting id 0 是合法值
- **位置**：`app/src/main/java/com/dailymasterpiece/app/widget/WidgetSnapshot.kt:112-113`；判断处 `WidgetSchedule.kt:246,368`
- **症状与触发条件**：当「明天」的画作 id 恰为 0（seed 0..364）时，`id > 0` 恒为 false，预热新鲜度短路永不命中 → 每次 `onResume`/render 都重复 enqueue 一次 prewarm worker（KEEP，很快返回成功）。预热文件本身经 `hasPrewarm(0)` 仍正确判定存在，故无数据错误，仅多余调度。
- **证据**：`WidgetSnapshot.kt:112-113` `getInt(KEY_PREWARM_ID, 0)`；`WidgetSchedule.kt:246` `val warmed = id > 0 && ...`、`:368` `if (cachedId > 0 && ...)`。对照：快照 `painting_id` 已正确用 -1 哨兵（`WidgetSnapshot.kt:80-82`）。
- **根因**：prewarm_id 沿用 0 作「无记录」，未像 snapshot painting_id 那样用 -1。
- **修复建议**：`prewarmId` 默认值改为 -1，两处判断改 `cachedId >= 0`（或 `!= -1`）。
- **验证方式**：单测写 prewarm id=0 后 `prewarmIfNeeded` 不再重复 enqueue。

### P2-13  `cached()` 在组合期（主线程）做文件系统 stat
- **位置**：`app/src/main/java/com/dailymasterpiece/app/data/img/ExhibitionImageCache.kt:114-125`；调用点 `ui/common/CachedArtworkImage.kt:48`、`ui/common/Components.kt:237-239`
- **症状与触发条件**：`CachedArtworkImage`/`PaintingFrame` 在 `remember(url, revision, …)` 里同步调 `cache.candidates()` → `cached()`，后者对每个 URL 做最多 4 次 `File.isFile()`+`length()`；`ready` 映射只缓存命中结果，未命中结果不缓存，预热期 `revision` 每 300ms 抖动会让可见 tile 重复 stat（主线程 syscall，滚动/预热期可能掉帧）。
- **证据**：`ExhibitionImageCache.kt:165-167` 注释自己承认「every cached() is a filesystem stat, so the whole scan belongs on IO, never on the calling (main) thread」，但 `candidates()` 恰在组合线程被调用。
- **根因**：`candidates()` 同步接口放进 `remember`（主线程），内部 `cached()` 做未命中磁盘探测，未命中结果不进缓存。
- **修复建议**：对 `cached()` 未命中结果做短期负缓存（或把磁盘探测结果缓存在 `ready`/新增 `absent` 集合、随 `revision` 失效）。
- **验证方式**：预热期压测滚动，观察同一未缓存 URL 的 stat 次数是否随 revision 线性增长（应为常数）。**注：实际掉帧未实测，可能为理论性**。

### P2-14  特展/每日缓存 `.tmp` 半成品文件在进程被杀后不被清理
- **位置**：`app/src/main/java/com/dailymasterpiece/app/data/img/ExhibitionImageCache.kt:227`（`$id.tmp`）、`:264-266`（`finally` 清理）、`:293-308`（`trim` 只认图片扩展名）、`:311-321`（`pruneOldVersions` 只删版本目录）
- **症状与触发条件**：下载写 `$id.tmp` 再 `renameTo`，正常路径由 `finally` 清理；进程写盘中被杀（崩溃/系统回收）留下孤儿 `.tmp`，`trim()` 只认 `.jpg/.png/.webp/.gif`、`pruneOldVersions()` 只认版本目录，两者都不删 `.tmp`，只在下次 `CACHE_VERSION` bump 整目录删除时才顺带清掉（单次 ≤3 个、每个 ≤4MB，长期累积）。
- **证据**：`:227` 创建 `.tmp`；`:294-296` 过滤 `EXTENSIONS.any { f.name.endsWith(it) }` 明确排除 `.tmp`。
- **根因**：缺启动期对当前版本目录内 `*.tmp` 的清扫。
- **修复建议**：在 `init` 的 `pruneOldVersions()` 同一次 IO 协程里追加删除当前目录 `*.tmp`。
- **验证方式**：冷启动后检查 `cacheDir/exhibitions/v3` 与 `noBackupFilesDir/daily/v1` 下是否残留 `.tmp`。

## 三、存疑清单（需真机/网络/构建才能确认，缺对应证据）

1. **构建/单测/lint 未验证**：`./gradlew testDebugUnitTest --offline` 在 wrapper 启动阶段即失败（沙箱阻止向用户主目录 `C:\Users\Administrator\.gradle` 写锁文件），且无外网（`services.gradle.org` SSL 握手失败）、磁盘仅剩 6.2GB（Gradle 缓存 6.4GB 无法复制进工作区）。**Super-agent 自身没有编译/测试证据；主环境补充执行 `testDebugUnitTest --offline --rerun-tasks`，238 tests 全部通过，编译通过。Super-agent 的静态结论仍需真机/网络验证补齐。**
2. **Getty 400 的具体藏品范围**（P2-1）：需要网络 HEAD 实测确认哪些 Getty 藏品源图 <1080px，以及 `!1080,1080` 的 400 是否在所有尺寸档复现（AGENT.md:88 是唯一间接证据）。
3. **组合期主线程 stat 的实际掉帧**（P2-13）：需真机 heap/帧率采样确认影响量级。
4. **`writeCrop` 并发竞态**（P2-11）：需并发 render（resize + updateAll 或多实例不同尺寸）才能复现。
5. **合并后 APK 权限清单**（P2-7）：本环境无 `aapt2`，未能 dump 合并后权限逐条核对。

## 四、已核对未发现问题的高风险项

1. **Coil 单例与缓存配置**：全工程仅 `DailyApp.newImageLoader` 一处 `ImageLoader.Builder`（实现 `SingletonImageLoader.Factory`）；内存缓存 20%/后台 10%、`bitmapFactoryMaxParallelism(3)`、`Precision.INEXACT`、磁盘 64MB 于 `coil3_disk_cache`，与 `AGENT.md:40` 完全一致。
2. **Room v2 迁移与收藏契约**：`version=2`、`MIGRATION_1_2` 仅 `CREATE TABLE favorites`、无 `fallbackToDestructiveMigration`；`favorites` 主键 `paintingId`、DAO `observe()` 按 `savedAt DESC` 活流、`isSaved` 从库读、`toggle` 返回翻转后状态、`mapNotNull` 隐藏（不删）已消失画作——与 `AGENT.md:60-64` 一致。
3. **2048px 缩放层不落 Coil 缓存**：`ZoomableArtwork` sharp 请求固定 `diskCachePolicy(DISABLED)+memoryCachePolicy(DISABLED)`。
4. **小组件取图四通道与内存安全**：`Mutex` 共用、`pruneOthers` 跳过 `.part`/保留 `next_*`、`scaledDensity` 度量、`WidgetType` sans-serif + `MEASURE_SLACK(0.97)`、`photoFor` 后立即 `recycle` 源图、`WidgetArt.trimMemory()` 只 `clear()` 墙缓存不 `recycle`。
5. **零点换画与预热**：`setAndAllowWhileIdle(RTC_WAKEUP)` 00:05、`ensureDaily` 用 prefs `placed` 标记、快照身份「日期+数据集戳」、`painting_id` 哨兵 -1、prewarm 有效性「明天+数据集戳」。
6. **推送调度**：`reschedule` 显式 `cancelUniqueWork` 清旧 PeriodicWorkRequest、`DailyPushReceiver` 接 BOOT/REPLACED/TIME_SET/TIMEZONE_CHANGED、`show()` 按 `last_day` 去重、无 `SCHEDULE_EXACT_ALARM`、通知后独立 `refreshNow`。
7. **探索状态流与中文检索**：`refreshSeq/searchSeq` 独立序号只让当前序号落状态、`switchWing` 无条件重建浏览池、无结果 `degraded=false`、搜索缓存 `store(keepExisting=true)`、`ArtistAliases` 中文→英文、纯中文无别名直接空、故宫中文原样传。
8. **许可四件套**：NOTICE.md 逐馆归因含 Nationalmuseum/故宫/特列季亚科夫并正确标注馆方版权、famous_24 已登记、PRIVACY.md 6 权限、「不商用/仅供学习」在 README/AGENT/NOTICE/PRIVACY/LICENSE/LegalScreen 六处齐全。

---

**汇总**：14 条缺陷均为 P2，无 P0/P1。最需动手的是 P2-1（Getty 越界请求，功能）、P2-2（推送补发窗口，功能）、P2-3（搜索下拉指示器，视觉回归），其余为文档一致性与边界/性能/资源类。**结论：可发布，但建议发布前修复 P2-1、对齐 P2-2、并同步文档四件套的陈旧版本戳与描述。**

