# Enforcement Index

这张表回答一个问题：某条旧规则现在由什么执行。表本身不写规则细节；细节在对应测试、lint 或 Gradle 配置里。

| 领域 | 执行者 | 抓什么 |
|---|---|---|
| UI/data 边界 | `ArchitectureBoundaryTest` | UI 不得 import `data.net.*`、`AppDatabase`、`*Dao`、`SharedPreferences` |
| 分层依赖 | `ArchitectureBoundaryTest` | `data` 不依赖 `ui`；`domain` 不依赖 Android/AndroidX/UI；`widget` 不依赖 `ui` |
| 代理文档体积 | `AgentDocsContractTest` | 根契约 ≤4 KB、≤12 条规则；INVARIANTS ≤12 KB、每条有 `INV-` 编号 |
| 代理文档内容 | `AgentDocsContractTest` | 规范文本不得复述 `PaintingMount`、`compileSdk`、`versionCode` 等实现符号 |
| 文档变更触发测试 | `app/build.gradle.kts` | `AGENT.md` / `INVARIANTS.md` / `ENFORCEMENT.md` 是 Test task 的 inputs，避免 docs-only 改动命中旧缓存 |
| 365 与诗句 | `SeedDatasetTest` / `SeedProvenanceTest` | 365 幅、365 首、ID/馆源/URL 完整性 |
| 馆名与前缀 | `MuseumsTest` | 每个 `collections.json` id 都能映射到已知馆，未知前缀不得默认克利夫兰 |
| 图片 URL 改写 | `CommonsImageTest` | Met 同域 IIIF、SMK `iip-thumb`、Getty `full/max`、Commons 候选链 |
| 每日确定性 | `DailyScheduleTest` / `DailySelectorTest` | 同一天稳定、跨日推进、历史回看 |
| 收藏 | `FavoritesRepositoryTest` | 收藏表读写与切换幂等（Fake DAO，不碰 SQLite） |
| 迁移 | `MigrationTest` / `MigrationSqlTest` | v1→v2 建出 favorites 表且 v1 数据留存（instrumentation，需设备）；迁移 SQL 与导出 schema 逐字一致（JVM） |
| 搜索与探索 | `ExploreRepositoryTest` / `ExploreViewModelTest` / `ExploreFilterTest` | 本地优先、切馆清池、中文别名、过滤 |
| 主题对比度 | `ThemeTest` | ink/muted/accent/seal 在 wall/plate/surface 上 ≥4.5:1，frame/mat 比 wall 暗 |
| 小组件快照 | `WidgetSnapshotTest` / `WidgetImageStoreTest` / `WidgetCopyTest` | 快照版本、源图 800px、候选预算、占位原因 |
| 时间线 | `TimelineViewModelTest` | 30 天、逐日递减、按月分组 |
| 封面资产 | `BundledCoversTest` | 索引、256px WebP、UI 实际引用 |
| 推送去重 | `AnnounceOnceTest` | 同一天只通知一次 |
| 缩放 | `ZoomMathTest` | 1:1 起始、边界与缩放中心 |
| 构建 | `lintDebug` / `assembleRelease` | Android lint、资源、签名与打包 |

## 命令

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:assembleRelease
python scripts/agent/audit_agent_text.py
```

`scripts/agent/audit_agent_text.py` 拒绝任何未分类的 tracked Markdown。仓库只允许三类 Markdown：`AGENT.md` / `AGENTS.md`、`docs/agent/INVARIANTS.md` / `ENFORCEMENT.md`、以及 README / NOTICE / PRIVACY / releases 说明。历史文档已删除；需要溯源时读 Git 提交，不要重新引入代理上下文。
