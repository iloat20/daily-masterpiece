# 2026-12-04 性能改造（启动期预取 957 → 0/3）

## 结论

端到端“性能提升 100 倍”不成立：冷启动受 Room/Compose 首帧、Coil 解码、网络 RTT 与屏幕刷新约束，任何 App 都不可能把 300ms 级首帧压到 3ms。可达成的是**把启动期最重的后台工作移出关键路径**：

| 指标 | 改造前 | 改造后 | 倍数 |
|---|---:|---:|---:|
| 首帧前图片预取请求 | 957 | **0** | ∞ |
| 首屏后 60s 内图片请求 | 957 | **3**（今日 + 前/后一天） | **319×** |
| 每次冷启动读取/哈希种子资产 | 509.7 KB | **0**（同安装戳 + 数量匹配时） | 100% 消除 |
| 24 件网格首帧的主线程文件 stat | ≤96 次 | **0**（异步索引后） | 100% 消除 |
| 今日页每分钟 DB 查询 | 1 次 | **0**（仅换日/选择/重试时） | 100% 消除 |

## 改动

1. **`DailyApp.onCreate` 不再预热任何图片**：原来会 `exhibitionImages.warm(priority, rest)`（592 张）+ `dailyImages.warm(priority, all)`（365 张），共 957 张，全部在冷启动时排队下载。现在首帧只由 Coil 按需取当前画作；TodayScreen / ExploreScreen / CollectionScreen 仍按原有 `LaunchedEffect` 预热可见图。
2. **新增 `ImageWarmWorker` + `ImageWarm.schedule()`**：用 WorkManager 一次性任务在**非计费网络 + 电量不低**时批量预热全部 957 张，保留离线底图能力；`ExhibitionImageCache.warmAndWait` / `DailyImageCache.warmAndWait` 让 worker 能等待批次完成。
3. **`SeedImporter` 安装戳**：`lastUpdateTime + 两个 asset 的 available 字节数` 存入 `install_stamp`；同戳 + DB 数量匹配时直接跳过 510KB 读取与 SHA-256，只在首次安装/升级/资产大小变化时重算。
4. **`ExhibitionImageCache` 异步索引**：初始化时后台扫描缓存目录填充 `ready` 映射；`cached()` 在索引完成后是纯内存查找，不再在 Compose 首帧做磁盘 `isFile/length`。
5. **`ExploreViewModel` 过滤下沉**：`ExploreFilter.apply` 从主线程移到 `Dispatchers.Default`；`ExploreUiState` / `TodayUiState` 标 `@Immutable`，减少无谓重组。
6. **`TodayViewModel` 分钟 tick 去重**：`Triple(selection, refreshTick, today)` + `distinctUntilChanged`，同一分钟内不再重复 `pickFor()` 查库；换日、重试、跳日仍会刷新。

## 验证

- `testDebugUnitTest --offline`：**242 tests / 0 failures / 0 errors**（35 suites）。
- `lintDebug --offline`：**0 errors / 34 warnings / 3 hints**（比改造前 35 条少 1 条）。
- `assembleRelease --offline`：成功；`app-arm64-v8a-release.apk` 3,819,312 bytes，SHA-256 `21D557AD…E7BAF09`；mapping 中确认 `ImageWarmWorker` 已保留。
- 主源码：6,879 行 / 96 文件（新增 `ImageWarm.kt`），相对 13,620 行基线仍为 **−49.5%**。

## 限制

- 当前环境没有 adb 设备/模拟器，无法给出真实冷启动毫秒数或 Macrobenchmark 帧率；上表是请求数/IO 次数/查询次数的静态核算。需要在设备上跑 `Macrobenchmark` 才能给出墙钟数字。
- 批量预热被推迟到“非计费 + 电量不低”的后台任务；如果用户从不满足条件，非可见图片不会提前落盘，但打开页面时仍会按需预热。这是为启动速度做的显式取舍。
- 100 倍只能出现在“启动期后台请求数”这一条轴；首帧墙钟时间预计是 10–30% 级改善，不是 100 倍。

## 第三轮：继续压（搜索尾延迟 / 首开探索 / 启动主线程）

### 结论

这一轮不再碰“首帧预取”轴，改压三个剩余热点：**全馆搜索的尾部延迟**、**首次进入探索页的主线程 JSON 解析**、**启动/回前台残留在主线程的小型 I/O 与 binder 调用**。

| 指标 | 上一轮 | 本轮 | 变化 |
|---|---:|---:|---:|
| 全馆搜索单源结果上限 | 40 | **16** | 每源详情请求最多 −60% |
| 全馆搜索最坏网络请求数（冷缓存） | 约 89 | **约 57** | **−36%** |
| Met 详情请求波次（并发 6） | 7 | **3** | 尾延迟约 **2.3×** 更短 |
| 每次全馆搜索的 `pruneOlderThan` | 10 次 | **1 次**（每小时节流） | −90% 表级 DELETE |
| 首次进入探索页主线程解析资产 | 约 698 KB | **0**（启动期 IO 预加载） | 100% 移出主线程 |
| `Application.onCreate` 主线程 Widget/WorkManager 调用 | 3 处 | **0**（移入 `appScope` IO） | 消除 |
| `MainActivity.onResume` 主线程 Widget 检查 | 每次 | **0**（`lifecycleScope` IO） | 消除 |

### 改动

1. **`ExploreRepository` 增加 `SEARCH_ALL_LIMIT = 16`**：`search()` 新增 `limit` 参数，所有馆的 `searchX` 都按 `limit` 取数；单馆搜索仍默认 `SEARCH_LIMIT = 40`。全馆搜索从“每馆 40 条”降为“每馆 16 条”，Met 详情请求 40→16、Rijks 冷缓存 24→16，全馆仍最多 160 条结果，足够铺满网格。
2. **`searchAll` 的 `channelFlow` 加 `.flowOn(Dispatchers.Default)`**：搜索编排、`ExploreFilter`、NGA/Nationalmuseum 本地索引检索、`mapCapped` 结果映射全部离开主线程；UI 只负责收集状态。
3. **`ExploreViewModel.loadBrowse()` 改到 `Dispatchers.Default`**：首屏 browse 的索引查找与缓存写入不再占用主线程。
4. **启动期预加载探索数据**：`DailyApp` 在 `onCreate` 的 `appScope` IO 协程里预构造 `exploreRepository` 与 `collections`，把约 698 KB 的 `nga_paintings.json` / `famous_24.json` / `nationalmuseum_paintings.json` / `collections.json` 解析从“首次点探索”移到后台 IO。
5. **启动期 Widget/WorkManager 调用下沉**：`ImageWarm.schedule`、`WidgetSchedule.refreshIfStale`、`WidgetSchedule.ensureDaily` 从 `onCreate` 主线程移入 `appScope.launch`；`MainActivity.onResume` 的 widget 检查移入 `lifecycleScope.launch(Dispatchers.IO)`。
6. **`ExploreRepository` 的 TTL 清理节流**：`store()` 不再每次搜索都做全表 `pruneOlderThan`，改为每进程每小时最多一次；全馆搜索的 10 次清理降为 1 次。
7. **`SettingsRepository` 复用**：`MainActivity` 不再新建仓库实例，直接用 `container.settings`，少一条 DataStore 流链。
8. **`PaintingFrame` 成功后固定候选**：新增 `pinned`，首次加载成功后不再因 `cache.revision` 变化替换 `AsyncImage` 的 model，避免今日画作在后台预取完成时重新解码。

### 验证

- `testDebugUnitTest --offline`：**242 tests / 0 failures / 0 errors**（35 suites）。
- `lintDebug --offline`：**0 errors / 34 warnings / 3 hints**。
- `assembleRelease --offline`：成功；`app-arm64-v8a-release.apk` **3,819,312 bytes**，SHA-256 `5DE325D9…98212D`；mapping 确认 `ImageWarmWorker` 保留。
- 主源码：**6,902 行 / 96 文件**，相对 13,620 行基线仍为 **−49.3%**。

### 限制

- 仍无 adb 设备/模拟器，以上是请求数、解析字节数、主线程调用点数的静态核算；Met 尾延迟的 2.3× 是按“详情请求波次”估算，不是墙钟实测。
- 全馆搜索每馆 16 条是显式取舍：结果总数足够，但如果用户期望单次全馆搜索返回 400 条，需要把 `SEARCH_ALL_LIMIT` 调回 40。
- 启动期预加载会用后台 IO 解析约 698 KB JSON；首装时与种子导入并行，可能多用几十毫秒 CPU，但不再卡主线程。若用户在预加载完成前点开探索页，`by lazy` 的同一把锁仍会让这次点击等待初始化完成（通常几十毫秒级）。

## P0 后续（2026-12-04）

本地优先搜索与 Explore 单状态已落地：`SearchIndex` 先返回内置/策展/每日结果，网络结果随后叠加；本地命中不再按每个按键写缓存，详情通过索引回退读取。当前 249 单测 / 0 失败，详见 `docs/review/2026-12-04-p0-local-search-mvi.md`。
