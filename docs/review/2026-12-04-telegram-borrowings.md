# 从 Telegram Android 借鉴的两处改进

日期：2026-12-04  
版本：2.16.0（versionCode 39）  
参考仓库：[DrKLO/Telegram](https://github.com/DrKLO/Telegram)（GPL-2.0）

## 结论

本轮只借鉴 Telegram 的产品组织与架构做法，**没有复制其源码**。Telegram Android 使用 GPL-2.0，本项目是 MIT；直接搬运代码会把许可证冲突带进来。因此落地的是两个与“每日一画”浏览场景匹配、且能独立验证的改进：

1. **探索页最近搜索**：搜索框聚焦且为空时显示最近 8 条查询，支持点选重搜与一键清除。
2. **设置页存储与缓存**：把可重建图片缓存与必须保留的离线内容分开统计，只清理前者。

两者都不新增第三方依赖，也不改 Room schema。

## 调研到的 Telegram 做法

查看的是 `TMessagesProj` 下三个设置相关页面：

- `SettingsActivity.java`：设置首页把 “Data and Storage” 作为一级入口，设置搜索会记录最近访问项。
- `DataSettingsActivity.java`：存储用量、下载 / 自动下载策略、缓存大小入口分开呈现。
- `CacheControlActivity.java`：按图片、视频、文档等类别统计缓存，并提供清理入口；清理对象是可重建媒体，不是账号数据。

对应到本项目，聊天协议、账号体系、云端媒体管线和自动下载策略都没有可复用的落点；真正适合的是“最近使用记录”和“缓存分类 + 可清理边界”。

## 实现一：探索页最近搜索

### 分层

- `data/repo/SearchHistory.kt`
  - `RecentSearches`：纯 Kotlin 模型，最多 8 条，`\u001F` 作为持久化分隔符。
  - `normalize()`：trim、压缩空白、把换行 / 回车 / 分隔符转空格，单条最长 48 字符。
  - `add()`：忽略大小写去重，新查询放最前。
  - `encode()` / `decode()`：DataStore 字符串往返。
  - `SearchHistory` 接口：`recentSearchesFlow`、`recordSearch()`、`clearRecentSearches()`。
- `SettingsRepository` 实现 `SearchHistory`，DataStore key 为 `recent_searches`。
- `ExploreViewModel` 只依赖 `SearchHistory` 接口；`ExploreUiState` 增加 `recentSearches`，`ExploreIntent` 增加 `SubmitSearch`、`ClearRecentSearches`。
- `ExploreScreen` 在搜索框聚焦、query 为空且历史非空时显示横向 chip 面板；键盘 Search 动作会清焦点并提交查询。

### 行为细节

- 提交搜索和点击最近项都会把该查询移到最前。
- 重复查询忽略大小写合并，保留用户最近一次输入的大小写。
- 空白查询不写入历史。
- 历史是本地 DataStore 数据，不上传。

## 实现二：设置页存储与缓存

### 分层

- `data/cache/ImageCacheStore.kt`
  - `Usage(exhibitionBytes, coilBytes, dailyBytes, widgetBytes)`。
  - `disposableBytes = exhibitionBytes + coilBytes`；`totalBytes = disposable + daily + widget`。
  - `usage()` 在 IO 线程统计展览缓存目录、Coil disk cache、`DailyImageCache.directory(context)` 和 `noBackupFilesDir/widget`。
  - `clearDisposable()` 清理展览缓存 + Coil memory/disk cache，返回释放字节数。
- `ExhibitionImageCache`
  - 新增 `sizeBytes()`、`clear()`。
  - `clear()` 递增 `clearGeneration`，清空 desired/ready/absent/scheduled/inFlight，删除并重建缓存目录，重置 revision/status。
  - `fetch()` / `download()` 在写入前、重命名前、重命名后检查 generation，避免清理过程中旧下载把文件写回缓存。
- `SettingsViewModel` 增加 `storage`、`cacheClearing`、`lastFreed` 以及 `refreshStorage()`、`clearImageCache()`。
- `SettingsScreen` 新增“存储与缓存”区块和二次确认对话框。

### 清理边界

会清理：

- 特展墙图（`ExhibitionImageCache`）
- Coil 通用图片 memory/disk cache

不会清理：

- 每日离线画作（`DailyImageCache`）
- 桌面小组件图片（`noBackupFilesDir/widget`）
- 收藏、历史、设置
- 用户已保存到相册的图片

这个边界和 Telegram 的 “clear cache 不动账号数据” 是同一原则：只删可重建的派生数据。

## 验证

当前环境无 adb 设备、无模拟器 / AVD、无 Macrobenchmark，因此没有设备墙钟、帧率或真机点击验证。以下为源码级验收：

| 项目 | 上一轮基线 | 本轮 |
|---|---|---|
| 单测 | 36 suites / 249 tests | **37 suites / 254 tests / 0 failures / 0 errors** |
| Lint | 0 errors / 34 warnings / 3 hints | **0 errors / 34 warnings / 3 hints** |
| Release APK | 3,835,696 bytes | **3,852,276 bytes** |
| SHA-256 | `58D1A22B...7275E486` | **`D076031332E73E8BBF02C7E484B638C305C0DE7279844CBBF3E5359A413E8171`** |

新增测试：

- `RecentSearchesTest`：去重 / 顺序、上限 / 空查询、编码解码与控制字符。
- `ExploreViewModelTest.submitAndClearDriveThePersistedRecentSearches`：提交会记录、清空会同步到 `ExploreUiState.recentSearches`。
- `ExhibitionImageCacheTest.clearDropsOnlyTheRebuildableWallCache`：清理后文件、索引、状态都归零。

构建命令：

```powershell
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain
.\gradlew.bat :app:testDebugUnitTest --offline --console=plain
.\gradlew.bat :app:lintDebug --offline --console=plain
.\gradlew.bat :app:assembleRelease --offline --console=plain
```

产物：

`releases/DailyMasterpiece-v2.16.0-telegram-cache-search-arm64.apk`

## 风险与未验证项

- 没有真机 / 模拟器：最近搜索面板的焦点行为、键盘提交、缓存清理对话框和清理耗时都未做 UI 自动化或人工点击验证。
- `ImageCacheStore` 清理 Coil 单例缓存时，屏幕上正在显示的图片可能短暂重新加载；这是预期行为，但没有设备侧观感验证。
- 缓存用量只统计 Coil disk cache，不含 Coil memory cache；清理会同时清 memory，所以“释放量”按磁盘前后差值计算，可能小于实际释放的内存。
- `ExhibitionImageCache.clear()` 的 generation 校验覆盖写入前、重命名前、重命名后三个点，但极端并发下仍有极小窗口；没有压力测试。
- 最近搜索只在“提交搜索”时记录，不记录每次输入，避免历史被半截关键词污染。

## 没有做的事

- 没有复制 Telegram 的任何 Java/Kotlin 源码。
- 没有引入 Telegram 的账号、聊天、MTProto、云端媒体管线。
- 没有照搬 Telegram 的自动下载策略；本项目没有聊天媒体，只有展览图和每日画作，策略不可直接映射。
- 没有为了“像 Telegram”而拆模块；当前项目规模下，新增两个内聚文件比拆 feature module 更划算。
