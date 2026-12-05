# P0 落地记录：本地优先搜索 + Explore 单状态

日期：2026-12-04  
范围：架构报告中的 P0-1、P0-2，不改 Room schema，不引入新依赖。

## 1. P0-1：本地优先 SearchIndex

### 决策

没有直接上 Room 3 / FTS5 迁移。当前可检索数据约 1,200 条：

- `collections.json`：592 件特展作品
- `famous_24.json`：24 馆 × 10 件，约 240 件策展作品
- `seed_paintings.json`：365 件每日作品

这个规模用进程内只读索引足够，且不触碰 `AppDatabase` 的 v2→v3 迁移，风险最低。FTS5/trigram 留到 P1，等 Room 3 升级验证后再做。

### 实现

新增 `data/search/SearchIndex.kt`：

- `suspend fun search(query, limit = 24)`
- `suspend fun byId(id)`
- `fun invalidate()`
- `suspend fun documentCount()`
- 文档懒构建，`Mutex + @Volatile` 双检；`invalidate()` 带 generation，避免种子完成时与正在构建的旧索引竞争。
- 文档来源按 id 去重：collections → famous → daily。
- daily 只在 `seedReady` 已完成时纳入；不阻塞、不等待种子。种子完成后 `DailyApp` 调 `invalidateLocalSearch()`，下次查询重建并纳入 365 件。
- 文本归一化：小写 → NFD → 去音调 → 去空白/标点；`Cézanne` 可以用 `Cezanne` 命中。
- 中文别名：`ArtistAliases.variants()` 把“莫奈/莫内/Claude Monet”等同组别名展开，解决中文别名与英文画家名互查。
- 评分：标题精确 100、前缀 80、包含 60、画家包含 50、全文包含 20；按分数降序、标题升序，`distinctBy(id).take(limit)`。

### 关键行为

- 本地命中不写 `explore_cache`。之前每个键盘字符会写 24 行缓存，既污染缓存也增加 DB 压力；现在 `localSearch` 纯内存查询。
- 本地命中点进详情时，`ExploreRepository.byId()` 先查 DAO；DAO 未命中则回退 `localIndex.byId()`，并在 `Dispatchers.Default` 上扫描索引。这样“只被本地索引命中、尚未缓存”的作品也能正常打开。
- `Museums` 增加 `daily` 前缀映射，每日作品的详情来源显示为“每日一画”。

### 涉及文件

- `app/src/main/java/com/dailymasterpiece/app/data/search/SearchIndex.kt`（新增）
- `app/src/main/java/com/dailymasterpiece/app/data/repo/ExploreRepository.kt`
- `app/src/main/java/com/dailymasterpiece/app/data/repo/FamousIndex.kt`
- `app/src/main/java/com/dailymasterpiece/app/data/repo/ArtistAliases.kt`
- `app/src/main/java/com/dailymasterpiece/app/domain/Museums.kt`
- `app/src/main/java/com/dailymasterpiece/app/AppContainer.kt`
- `app/src/main/java/com/dailymasterpiece/app/DailyApp.kt`

## 2. P0-2：Explore 单状态 UDF/MVI

`ExploreViewModel` 从多路 `combine` 改为一个对 UI 暴露的 `StateFlow<ExploreUiState>`：

- `ExploreUiState` 字段保持原样：`items/category/query/loading/browseLoading/loaded/source/searching/degraded`，UI 不需要改字段。
- 新增 `ExploreIntent`：`QueryChanged`、`SourceSelected`、`CategorySelected`、`ApplyRequest`、`ClearQuery`、`Refresh`。
- 新增 `onIntent(intent)`；旧的 `setQuery/clearQuery/setSource/setCategory/applyRequest/refresh` 保留为兼容层，内部全部委托给 intent。
- 内部仍保留 `browse` / `results` 两个私有列表，但 UI 只看到 `ExploreUiState.items`；`publishVisible()` 统一计算展示列表。
- 本地优先搜索链路：
  1. 输入变化先清空旧 results/items，取消旧 job；
  2. 空 query 回到 browse；
  3. 内存缓存命中则直接显示；
  4. 未命中先跑 `repo.localSearch()`，立即发布本地结果，`loaded=true`；
  5. 再等 `debounce`（默认 350ms，`applyRequest` 为 0），收集 `repo.searchAll()`；
  6. 网络快照追加到本地结果后面并去重；网络为空/失败不覆盖本地结果；
  7. 干净的网络结果写入有界内存缓存。
- `browseLoading` 与 `searchLoading` 分离；`loading = browseLoading || searchLoading`，`searching = query 非空 && searchLoading`。
- `refreshSeq` / `searchSeq` 防止旧请求回写；切换馆时旧 browse 结果不会覆盖新馆。
- `@Volatile` 保护跨 Default/Main 线程读取的字段；`publishVisible()` 用 `MutableStateFlow.update` 原子计算，避免分类/查询状态竞争。

### 涉及文件

- `app/src/main/java/com/dailymasterpiece/app/ui/explore/ExploreViewModel.kt`
- `app/src/main/java/com/dailymasterpiece/app/ui/explore/ExploreScreen.kt`

## 3. 验证结果

最后一次全量验证（当前源码）：

- 单测：**36 suites / 249 tests / 0 failures / 0 errors**
- Lint：**0 errors / 34 warnings / 3 hints**
- Release：`:app:assembleRelease --offline` 成功
- APK：`app/build/outputs/apk/release/app-arm64-v8a-release.apk`
  - 3,835,696 bytes（3.66 MiB）
  - SHA-256：`58D1A22B2F38394559BA1FDD3060BC4A196D6F4A53B38EADA211A8307275E486`
- 发布副本：`releases/DailyMasterpiece-v2.15.8-local-search-mvi-arm64.apk`
- 主源码：97 个 Kotlin 文件 / 7,105 行；相对 13,620 行基线约 **−47.8%**
- 测试源码：36 个 Kotlin 文件 / 3,839 行

新增/加强的测试：

- `SearchIndexTest`：中文别名、英文/无音调、标题子串、空 query、`byId` 回读。
- `ExploreViewModelTest.localIndexAnswersBeforeSlowNetwork()`：网络被 Gate 卡住时，本地结果先出现。
- `ExploreRepositoryTest.localSearchResultOpensWithoutBeingCachedFirst()`：本地命中不写缓存，但 `byId` 仍能打开详情。

## 4. 边界与后续

- 当前环境没有 adb 设备、模拟器、Macrobenchmark 模块，不能给出墙钟/帧率数据；本记录的“快”是链路与算法层面的结论，不是设备实测。
- 本地索引覆盖内置特展、24 馆策展、每日种子；未内置的博物馆搜索仍需要网络。网络结果会叠加在本地结果之后，不会阻塞首屏。
- `SearchIndex` 是进程内索引，冷启动首次构建有一次性成本；构建后查询只做内存扫描。
- P1 候选：Room 3 `@Fts5`/trigram、Paging 3、Macrobenchmark/截图测试、更多来源的本地索引覆盖。

## 5. 验收清单

- [x] 输入中文/英文/无音调画家名，本地先出结果
- [x] 网络慢/失败时本地结果不被清空
- [x] 本地结果点进详情可打开（DAO 未命中时回退索引）
- [x] 本地搜索不再按每个按键写 `explore_cache`
- [x] Explore UI 只消费单一 `ExploreUiState`
- [x] 旧调用点通过兼容方法继续工作
- [x] 249 个单测全绿
- [x] lint 0 errors
- [x] release APK 构建成功
