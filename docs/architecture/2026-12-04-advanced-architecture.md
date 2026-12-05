# 每日一画 · 先进技术与架构适配报告

日期：2026-12-04 · 适用版本：2.15.8 (versionCode 38) · 范围：`app` 单模块、96 个 Kotlin 文件、6,902 行主源码

## 0. 一句话结论

**这个项目不缺“最新库”，缺的是“最新架构杠杆”。** 依赖已经是 2026 年最前沿的预览栈：AGP 9.6.0-alpha07、Kotlin 2.5.0-RC2、Compose BOM 2026.11.01、Navigation 3.1.3-alpha05、Glance 1.3.0-alpha02、Room 2.8.5、Retrofit 3.0.0、OkHttp 5.5.1、Coil 3.6.3。再往上堆框架，收益为负。

真正值得适配的是四件事：

1. **本地优先读模型（local-first read model）**：搜索不再等 10 家馆的网络，先用本地索引出结果，网络只做后台刷新。
2. **单状态 UDF（MVI）**：`ExploreViewModel` 现在有 9 个 `MutableStateFlow`，改成单一不可变 `ExploreUiState` + `Intent`，用 reducer 收敛状态竞争。
3. **架构 fitness functions**：用 Konsist/自定义测试把“UI 不碰 DAO/Retrofit、data 不依赖 ui、widget 不复制业务逻辑”变成 CI 红绿灯，而不是只写在 `AGENT.md`。
4. **性能与 UI 的可观测闭环**：当前 `baseline-prof.txt` 只有 1.2KB，是手写启动规则；没有 `benchmark` 模块、没有 `androidTest`、没有截图测试。需要生成式 Baseline Profile + Macrobenchmark + 截图回归。

**明确不建议现在做**：Hilt、全量多模块、KMP、Compose Multiplatform、端侧 LLM 作为核心功能。它们更“先进”，但对 96 文件/6.9k 行/单人维护的项目是负杠杆。

---

## 1. 现状审计（只列与架构有关的事实）

| 维度 | 现状 | 判断 |
|---|---|---|
| 模块 | 只有 `:app` 一个 Gradle 模块 | 现阶段合理，未到拆分阈值 |
| 分层 | `ui / domain / data / widget / notify` 包级分层 | 已有分层，但边界靠约定 |
| DI | `AppContainer` 手写组合根 + 构造函数注入 | 简单、可测；不需要 Hilt |
| UI 状态 | Today/Detail/Timeline 已是单 `StateFlow`；**Explore 是 9 个 flow + 嵌套 `combine`** | Explore 是唯一明显状态债 |
| 搜索 | 10 家馆并行 fan-out，`SEARCH_ALL_TIMEOUT_MS = 15s`；本地只做失败回退 | 网络优先，不是本地优先 |
| 本地数据 | Room 2.8.5：`paintings / poems / history / explore_cache / favorites`，v2 | 没有全文索引；`explore_cache` 只是缓存 |
| 图片 | 两套手工磁盘缓存 + Coil 3 全局 ImageLoader | 已是先进做法 |
| 小组件 | Glance + 四条取图通道 + 预落盘 + 数据集戳 | 已是先进做法，不要重写 |
| 性能 | 配置缓存、R8 full、`profileinstaller`、1.2KB 手写 baseline | 缺“生成 + 测量”闭环 |
| 测试 | 35 suites / 242 unit tests；`app/src/androidTest` 为空 | 单测强，UI/性能测试弱 |
| 构建 | AGP 9 内置 Kotlin、KSP、version catalog、离线可构建 | 工具链很新 |

### 依赖不是差距

`gradle/libs.versions.toml` 已经比大多数生产项目更前沿。继续升级 alpha 版本不会让架构更好，只会增加不稳定性。**“世界最先进”在这个项目里应定义为：用最少的框架，把数据流、离线能力、可观测性和边界做对。**

---

## 2. 技术雷达（针对本项目）

图例：**Adopt** = 现在做；**Trial** = 小范围验证；**Hold** = 有条件再做；**Reject** = 不做。

| 技术 / 架构 | 世界状态 | 项目适配 | 决策 | 说明 |
|---|---|---|---|---|
| 本地优先读模型 + 后台同步 | 移动端主流先进架构 | ★★★★★ | **Adopt** | 搜索/浏览先读本地，网络只更新本地；离线可用 |
| 单不可变 UiState + Intent + reducer | 官方 UDF 推荐，MVI 主流 | ★★★★★ | **Adopt** | 先改 Explore，净代码量可能下降 |
| 架构 fitness functions（Konsist） | 大型项目标配 | ★★★★★ | **Adopt** | 80 行规则替代口头约定 |
| 生成式 Baseline Profile + Macrobenchmark | Android 性能工程标准 | ★★★★☆ | **Adopt** | 当前只有手写 1.2KB，覆盖不足 |
| Compose 编译器指标 / strong skipping | Compose 性能基线 | ★★★★★ | **Adopt** | 已有 Compose 1.14，默认 strong skipping；补报告 |
| 截图测试（Roborazzi / Paparazzi） | UI 回归主流 | ★★★★☆ | **Adopt** | 3 主题 × 4 页面，JVM 跑，不需要设备 |
| 自适应布局 + 预测性返回 | Android 16 / M3 标准 | ★★★★☆ | **Trial** | 平板/折叠屏有价值；先做 `NavigationSuiteScaffold` 试验 |
| Room 3 `@Fts5` + trigram | Room 3 新能力，CJK 子串搜索 | ★★★★☆ | **Trial** | 项目在 Room 2.8.5；升级需迁移验证 |
| Gemini Nano / ML Kit GenAI | 端侧生成式 AI 前沿 | ★★★☆☆ | **Trial** | 只做“讲解助手”，不做事实生成核心 |
| Paging 3 | 无限列表标准 | ★★☆☆☆ | **Hold** | 当前 24/40/160 条有界，不需要 |
| Hilt | 官方推荐 DI | ★★☆☆☆ | **Hold** | 单模块/单开发者/手写容器 66 行；触发条件见 §6 |
| 全量多模块 | NIA 级项目标配 | ★★☆☆☆ | **Hold** | 96 文件拆分是负收益；先做包边界 |
| KMP / Compose Multiplatform | 跨端前沿 | ★☆☆☆☆ | **Reject** | 无 iOS/桌面目标；Glance 小组件是 Android 专属 |
| 云账号 / 后端同步 | 通用 | ★☆☆☆☆ | **Reject** | 个人自用、离线优先、无账号体系 |
| 微服务 / 区块链 / NFT | 不相关 | ☆☆☆☆☆ | **Reject** | 与产品无关 |

---

## 3. 目标架构

```text
┌────────────────────────────────────────────────────────────┐
│ UI Layer                                                    │
│ Compose + Navigation 3 + Material 3 Expressive + Glance     │
│ Today / Explore / Detail / Timeline / Settings / Widget     │
│ 只消费 UiState，只发送 Intent；不碰 DAO / Retrofit / prefs  │
└───────────────────────────┬────────────────────────────────┘
                            │ UiState (immutable) / Intent
┌───────────────────────────▼────────────────────────────────┐
│ Presentation Layer                                          │
│ ViewModel：单一 StateFlow<UiState> + reducer                │
│ 一次性事件走 Channel / callback，不塞进 UiState             │
└───────────────────────────┬────────────────────────────────┘
                            │ suspend / Flow
┌───────────────────────────▼────────────────────────────────┐
│ Domain Layer（只放真正共享的纯逻辑）                        │
│ DailySchedule / DailySelector / SearchQuery / 规则校验      │
│ 不为每个 repository 调用造 UseCase                          │
└───────────────────────────┬────────────────────────────────┘
                            │
┌───────────────────────────▼────────────────────────────────┐
│ Data Layer（单一事实来源）                                  │
│ Repository：本地读模型优先，网络只做同步                    │
│ ├─ Local：Room（paintings / explore_cache / search_index）  │
│ ├─ Remote：Retrofit + OkHttp（10 家馆 API）                 │
│ ├─ Sync：WorkManager + 网络约束 + 退避                      │
│ └─ Prefs：DataStore                                         │
└────────────────────────────────────────────────────────────┘
```

### 三条硬规则

1. **UI 层只能依赖 repository 接口**，不能 import `data.db.*`、`data.net.*`、`SharedPreferences`。
2. **Repository 是唯一事实来源**：先写本地，再发 UI；网络失败不得把已有本地结果清空。
3. **Widget 复用同一套读模型与图片存储**，不复制“今天选哪幅”的业务逻辑。

### 包结构（现在就能用，不需要拆模块）

```text
com.dailymasterpiece.app
├── app/                 # DailyApp, AppContainer, ImageWarm, MainActivity
├── domain/              # 纯 Kotlin：DailySchedule, DailySelector, SearchQuery
├── data/
│   ├── db/              # Room entities/DAOs/migrations
│   ├── net/             # Retrofit APIs + DTO + interceptors
│   ├── repo/            # repositories（唯一对外数据入口）
│   ├── img/             # 图片磁盘缓存
│   └── search/          # 新增：SearchIndex / SearchDao / tokenizer
├── ui/
│   ├── today/ explore/ detail/ timeline/ settings/
│   ├── common/ theme/ nav/
├── widget/              # Glance + WidgetImageStore
└── notify/              # AlarmManager + NotificationWorker
```

---

## 4. 关键改造 1：本地优先搜索（最高优先级）

### 现在的问题

`ExploreRepository.searchAll()` 已经是并行 + 流式，但本质仍是**网络优先**：

- 10 家馆的 `searchX()` 并行发起；Met 最多 16 个详情请求，Getty 16 个 manifest，Rijks 冷缓存 16 个详情。
- 最终结果要等所有馆完成或 `15s` 超时；离线时只能用 `explore_cache` 回退，并标 `degraded`。
- 用户输入后，本地已有 592 件特展 + 240 件策展 + 365 件每日，却没有先用来出结果。

### 目标

```text
用户输入
  ├─ 0–30ms：SearchIndex 本地查询 → 立即 emit 本地结果
  ├─ 同时：后台 searchAll 网络刷新 → 写入 SearchIndex → 再 emit
  └─ 离线：本地结果始终可用；只有“本地也没有”才显示空
```

### 数据模型（推荐）

```kotlin
@Entity(tableName = "search_doc")
data class SearchDoc(
    @PrimaryKey val id: String,
    val title: String,
    val titleEn: String,
    val artist: String,
    val category: String,
    val museum: String,
    val imageUrl: String,
    val printUrl: String,
    val sourceRank: Int,
    val updatedAt: Long
)
```

中文检索两条路线：

| 路线 | 做法 | 优点 | 代价 |
|---|---|---|---|
| A. Room 3 `@Fts5` + `TOKENIZER_TRIGRAM` | 升级 Room 3，建 FTS5 虚拟表 | 子串匹配天然适合中文；SQL 简单 | Room 3 升级 + 迁移 + 构建验证 |
| B. Room 2.8.5 + 预计算 bigram 表 | 写入时把标题/画家切成双字 token，查询用 `LIKE`/`MATCH` | 不动 Room 版本 | 自写 tokenizer；索引体积约 2–3× |

**建议**：先用 B 做 P0（无依赖风险），把接口留成 `SearchIndex`；Room 3 稳定后再切 A。不要在 P0 同时做“升级 Room 3 + 迁移 + 新搜索 UI”。

### 需要改的文件

| 文件 | 改动 |
|---|---|
| `data/search/SearchIndex.kt`（新增） | 建索引、查询、增量更新；纯 Kotlin + DAO |
| `data/search/SearchDao.kt`（新增） | `search_doc` / `search_fts` 查询 |
| `data/db/AppDatabase.kt` | version 2 → 3，新增实体与迁移 |
| `data/repo/ExploreRepository.kt` | 新增 `localSearch(query, limit)`；`searchAll` 结果写索引 |
| `ui/explore/ExploreViewModel.kt` | 查询时先发本地结果，再发网络刷新状态 |
| `app/AppContainer.kt` | 组装 `SearchIndex`，注入 repository |

### 验收

- 冷启动后首次输入，本地结果 **P50 < 30ms**（JVM 单测可测 `SearchIndex.query`，不需设备）。
- 飞行模式下搜索“莫奈 / 梵高 / 第聂伯”能返回本地已有作品。
- 网络结果回来后不闪空、不重复、不跳序；`degraded` 只表示“网络刷新失败”，不再表示“没有结果”。
- 现有 242 个单测全绿 + 新增 `SearchIndexTest`（中文/英文/别名/空查询）。

---

## 5. 关键改造 2：Explore 单状态 UDF

### 现在的问题

`ExploreViewModel` 有 9 个状态源：

```text
all, results, category, query, browseLoading, searchLoading,
loaded, source, degraded
```

外层 `combine` + 内层 `combine`，再用 `refreshSeq/searchSeq` 防串台。它已经修过“browse 先返回把搜索标成完成”“清空查询不重置 loading”“切馆串池”等真实 bug。**每多一个状态源，就多一类竞态。**

### 目标

```kotlin
@Immutable
data class ExploreUiState(
    val items: List<ExploreItem> = emptyList(),
    val query: String = "",
    val category: String = "全部",
    val source: String = ExploreRepository.SOURCE_CLEVELAND,
    val phase: Phase = Phase.Idle,      // Idle / Local / Refreshing / Empty / Error
    val degraded: Boolean = false
)

sealed interface ExploreIntent {
    data class QueryChanged(val value: String) : ExploreIntent
    data class SourceSelected(val source: String) : ExploreIntent
    data class CategorySelected(val category: String) : ExploreIntent
    data object Refresh : ExploreIntent
    data object Retry : ExploreIntent
}
```

ViewModel 只暴露：

```kotlin
val state: StateFlow<ExploreUiState>
fun onIntent(intent: ExploreIntent)
```

内部用 `MutableStateFlow<ExploreUiState>` + `update { reduce(it, intent) }`；网络/本地结果用 `collectLatest` 写回。**不需要引入第三方 MVI 框架**，也不需要 Orbit/Mavericks/Circuit。

### 迁移策略

1. 先保留现有 public 方法（`setQuery` / `setSource` / `refresh`），内部转成 `onIntent`，UI 零改动。
2. 用现有 `ExploreViewModelTest` 做回归；再补“同一查询只发一次 loading / 本地先出结果 / 网络后到不闪空”三条测试。
3. 最后删掉 9 个 `MutableStateFlow`，净代码量预计 **−50～100 行**。

---

## 6. 关键改造 3：架构 fitness + 性能/UI 可观测

### 6.1 架构规则测试

不引入重量级工具也能先做：一个 JVM 测试扫描 `app/src/main/java` 的 import。

| 规则 | 违规示例 |
|---|---|
| `ui.**` 不得 import `data.db.**` / `data.net.**` | Composable 直接拿 DAO |
| `ui.**` 不得 import `android.content.SharedPreferences` | 页面自己读 prefs |
| `data.**` 不得 import `ui.**` | Repository 依赖 Composable |
| `widget.**` 只能依赖 `data.repo` / `data.img` / `domain` | 小组件复制选画逻辑 |
| `domain.**` 不得 import `android.**` / `data.**` | 纯逻辑被 Android 污染 |

后续可换 Konsist（可读性更好），但“先有规则”比“选哪个库”重要。

### 6.2 性能闭环

当前 `app/src/main/baseline-prof.txt` 只有 1.2KB，是手写启动规则；Compose/Room/Coil 的库 profile 由依赖自带，但**应用自己的滚动、详情、搜索路径没有覆盖**。

新增 `:benchmark` 模块（不打包进 APK）：

```text
benchmark/
  src/main/java/.../StartupBenchmark.kt      # StartupTimingMetric
  src/main/java/.../ScrollBenchmark.kt       # FrameTimingMetric
  src/main/java/.../BaselineProfileRule.kt   # 生成 baseline-prof
```

验收：`StartupBenchmark` 的 `timeToInitialDisplayMs` / `timeToFullDisplayMs`，`ScrollBenchmark` 的 `frameDurationCpuMs` P50/P90/P99。没有真机时只能编译 scaffold，不能声称数字。

### 6.3 UI 截图回归

Roborazzi（JVM + Robolectric）覆盖：

- Today：三主题 × 有数据/加载/错误
- Explore：门页 / 馆墙 / 搜索本地结果 / 搜索空
- Detail：长简介 / 分享卡
- Widget：4×2 黑砖展签（Glance preview 或渲染截图）

这样“改一个颜色/字号把展签挤掉”能在 CI 抓到，而不是靠真机截图。

---

## 7. 不建议的“先进”，以及触发条件

| 方案 | 为什么现在不做 | 什么条件下再做 |
|---|---|---|
| **Hilt** | `AppContainer` 66 行、构造函数注入已覆盖；Hilt 增加 KSP、生成代码、构建时间；项目无 `androidTest` | 模块 ≥ 3 个，或开发者 ≥ 3 人，或 ViewModel/Worker 数量翻倍 |
| **全量多模块** | 96 文件、单模块、配置缓存已生效；拆模块会增加 Gradle 配置与资源合并成本 | 文件 ≥ 150，或增量构建 > 30s，或需要 dynamic feature |
| **KMP / Compose Multiplatform** | 无 iOS/桌面目标；Glance 小组件、AlarmManager、MediaStore 都是 Android 专属 | 明确要做 iOS/桌面，且愿意重写平台层 |
| **Paging 3** | 当前结果 24/40/160 条有界；LazyVerticalGrid 足够 | 单馆 browse 变成无限滚动，或搜索结果 > 1000 条 |
| **端侧 LLM 作为核心** | 设备覆盖有限、模型会幻觉、下载/内存成本高；艺术事实不能交给生成模型 | 只做“讲解助手”，用本地 `description` 做 RAG，且提供静态回退 |
| **云后端/账号同步** | 个人自用、离线优先、无账号体系；引入后端会扩大隐私面 | 多设备同步/社区功能成为真实需求 |

---

## 8. 路线图

### P0 · 本周（1–2 天，低风险）

| # | 动作 | 产出 | 验收 |
|---|---|---|---|
| 1 | 新增 `SearchIndex`（先 bigram，不升 Room） | 本地搜索 API | `SearchIndexTest` 中英文/别名/空查询 |
| 2 | `ExploreViewModel` 先发本地结果，再发网络刷新 | 搜索即时感 | 飞行模式有本地结果；网络后到不闪空 |
| 3 | Explore 单状态 + Intent 重构 | 9 flow → 1 state | 现有 `ExploreViewModelTest` + 3 条新测试 |
| 4 | 架构 import 规则测试 | CI 红绿灯 | `ui` 不 import `data.db/net` |
| 5 | 生成式 Baseline Profile scaffold + `:benchmark` 模块 | 可编译、待真机跑 | `assembleRelease` 不包含 benchmark |

**P0 明确不做**：Room 3 升级、Hilt、多模块、AI。

### P1 · 两周（中风险）

| # | 动作 | 收益 |
|---|---|---|
| 1 | Room 3 `@Fts5` + trigram（或保留 bigram 并压索引） | 中文子串搜索更准、索引更小 |
| 2 | Roborazzi 截图测试（3 主题 × 4 页面） | UI 回归自动化 |
| 3 | `NavigationSuiteScaffold` + `WindowSizeClass` 平板/折叠屏 | 大屏不再只有底部导航 |
| 4 | 预测性返回 + 转场校验 | Android 16 体验 |
| 5 | 真机 Macrobenchmark + 生成 baseline-prof | 冷启动/滚动有数字 |

### P2 · 可选（高不确定性）

| # | 动作 | 前提 |
|---|---|---|
| 1 | Gemini Nano “画作讲解” | 设备支持 + 本地 RAG + 静态回退 + 隐私声明 |
| 2 | KMP 共享 domain/data | 明确 iOS/桌面目标 |
| 3 | 模块化提取 `:core:data` / `:feature:explore` | 达到 §7 触发条件 |

---

## 9. 验收指标（Definition of Done）

| 维度 | 指标 | 目标 |
|---|---|---|
| 搜索 | 本地首结果 P50 | < 30ms |
| 搜索 | 网络刷新失败时本地结果 | 不清空、不标“无结果” |
| 状态 | Explore 每次用户动作的 state 发射 | 1 次（不含网络增量） |
| 架构 | UI 层 import 违规 | 0 |
| 性能 | 冷启动 TTID / TTFD | 真机 Macrobenchmark 基线 |
| 性能 | 滚动 frame P90 | 真机 FrameTimingMetric |
| UI | 截图 diff | 3 主题 × 4 页面全绿 |
| 回归 | 单测 | ≥ 242，全绿 |

---

## 10. 参考

- Android 官方架构建议（分层、UDF、domain 层可选、简单应用可手写 DI）：<https://developer.android.google.cn/topic/architecture/recommendations?hl=zh-cn>
- Android 应用架构指南（UI / domain / data 三层）：<https://developer.android.com/topic/architecture>
- SQLite FTS5 trigram tokenizer：<https://sqlite.org/fts5.html>
- Room 3 `@Fts5` / FTS5 支持：<https://developer.android.com/jetpack/androidx/releases/room>
- Gemini Nano / AICore / ML Kit GenAI：<https://developer.android.google.cn/ai/gemini-nano>
- Paging 版本与架构（仅在需要无限列表时）：<https://developer.android.com/jetpack/androidx/releases/paging>

---

## 11. 最后一句话

**“世界最先进”不是把 Hilt、KMP、多模块、LLM 全装上，而是让这个 6.9k 行的应用在离线时仍然秒开、搜索秒出、状态不打架、每次改动都有测试和数字兜底。** 先做本地优先搜索 + Explore 单状态 + 架构规则，这三件事的收益，比换任何框架都大。
