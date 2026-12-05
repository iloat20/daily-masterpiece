# 第三轮深度打磨审计 · 2026-12-05

审计对象：`milan`（每日一画，`com.dailymasterpiece.app`）。起点是第二轮已交付的 2.16.5 / versionCode 44 工作区；本轮产出 2.16.6 / 45。

范围：前两轮未处理的数据一致性、预热任务返回值、清缓存后的预热标记，以及小组件取图互斥、损坏源图和临时文件生命周期。方法：逐文件阅读 + 调用链核对 + 单测 + lint + R8 release 构建 + APK 元数据校验。**没有 commit，也没有删除任何未提交改动或历史 APK。**

结论：修复了 5 处会在数据集换版、清缓存或小组件取图竞态下暴露的问题；新增 3 条回归用例。当前 42 suites / 280 tests / 0 failures / 0 errors。剩余项见第四节，真机验证仍未进行。

---

## 一、本轮修复（5 项）

### 1. 种子数据换版后，退役作品仍留在 Room 里

`SeedImporter` 用 `@Insert(onConflict = REPLACE)` 写入 365 件作品；REPLACE 只覆盖新资产里存在的 id，旧资产中被替换掉的 id 不会删除。数据集换版后 `paintings` / `poems` 可能超过 365 行，旧作品重新进入 `DailySchedule` 的确定性轮转，破坏「365 天不重复」的契约。

修复：
- `PaintingDao` / `PoemDao` 增加 `@Query("DELETE FROM paintings")` / `DELETE FROM poems`。
- `SeedImporter` 在同一个 `db.withTransaction` 内先 `deleteAll()` 两张表，再 `insertAll`。事务失败会整体回滚，不会留下半套数据。
- 只清 `paintings` / `poems`；`favorites` / `history` 保留，找不到画的收藏继续按既有约定隐藏。

### 2. 计费网络下预热任务仍把当天标记为已完成

`ExhibitionImageCache.warmAndWait` 在 `metered` 时直接 `return`，`ImageWarmWorker` 看不到「没有真正执行」，仍然 `markWarmed`。如果 WorkManager 启动时 `DailyApp` 的网络回调尚未把缓存状态置为 false，当天就不会再自动预热。

修复：
- `ExhibitionImageCache.warmAndWait` 返回 `Boolean`：没有 URL 可做时返回 true；`metered` 时返回 false；批处理结束后再检查一次 `metered`，中途切换到计费网络也返回 false。
- `DailyImageCache.warmAndWait` 原样透传 Boolean。
- `ImageWarmWorker` 只有在特展与每日两次预热都返回 true 时才 `markWarmed`；否则不写 `KEY_DAY`，下次 App 启动会重新排队。
- 同时把 `LocalDate.now()` 只取一次，避免跨零点时月份与日期来自不同时刻。

### 3. 清空特展缓存后，当天自动预热不会再发生

`ImageWarm.KEY_DAY` 记录「今天已预热」；`ImageCacheStore.clearDisposable()` 只删展墙文件，没有清这个标记。用户清缓存后，当天自动预热仍会被 `schedule` 判为已完成，只能等第二天或手动触发。

修复：`ImageWarm.forgetToday(context)` 删除 `KEY_DAY`，`ImageCacheStore.clearDisposable()` 在 `exhibition.clear()` 后调用。下次 App 启动会重新排队；不会在用户点「清缓存」的瞬间立刻重新下载。顺手把 `ImageWarm` 的 SharedPreferences 写入改成 KTX `edit {}`，减少两条 lint 警告。

### 4. 小组件取图锁被占用时，可能把上一张的 READY 当成当前作品

`WidgetImageStore.ensure` 的 `mutex.tryLock()` 失败时返回全局 `lastFetch(context)`。如果上一条记录是 READY（属于上一张画），`WidgetUpdateWorker` 会认为当前作品已就绪并返回 success，不再重试；面板只能停在占位图。

修复：锁被占用时统一返回 `WidgetFetchState.FETCHING`，不再借用全局 READY。Worker 会按既有退避重试；渲染侧会显示「取图中」而不是假的「图片无法解码」。

### 5. 损坏源图与过期 `.part` 文件会长期占住缓存

- `decodeSource` 解不出图时只记日志，源文件长度仍大于 0，`hasSource` 永远为 true，后续不再下载。
- `pruneOthers` 的 `name.startsWith(source)` 优先级高于 `.part` 的 10 分钟 TTL；`src_<id>_v11.img.part` / `.part-app` 即使进程被杀、超过 TTL，也会被当成「当前源图」保留。

修复：
- `decodeSource` 解码失败时删除该源文件，让下一次 `fetchForRender` / `ensure` 重新取图。
- 抽出 `keepWidgetCacheFile(name, ageMillis, keepPaintingId)`：当前源图、当前裁切、`next_` 预热门保留；`.part` 只保留 10 分钟内；过期 `.part` / `.part-app` 即使命中 `src_` 前缀也删除。
- `pruneOthers` 改为调用该纯函数，行为可用单测钉住。

### 6. 文档同步

README 版本头、版本表、`releases/README.md`、`releases/SHA256SUMS.txt` 更新到 2.16.6 / 45；AGENT 增加三条契约：种子导入先清空再写入、预热返回值与清缓存重置、小组件锁占用返回 FETCHING 及临时文件 TTL。

---

## 二、验证记录

| 项目 | 结果 |
|---|---|
| `:app:testDebugUnitTest --offline` | BUILD SUCCESSFUL，42 suites / 280 tests / 0 failures / 0 errors（第二轮基线 277 tests） |
| `:app:lintDebug --offline` | BUILD SUCCESSFUL，0 errors / 33 warnings / 2 hints（比第二轮少 1 条警告） |
| `:app:assembleRelease --offline` | BUILD SUCCESSFUL，R8 + resource shrink 通过，`lintVitalRelease` 通过 |
| APK 校验 | `aapt2 dump badging`：versionCode 45、versionName 2.16.6、arm64-v8a、label 每日一画 |
| 签名 | `apksigner verify`：V2 有效，CN=Daily Masterpiece |
| APK | `releases/DailyMasterpiece-v2.16.6-arm64.apk`，3,967,024 bytes |
| SHA-256 | `ebde60c58765b60621338274a7805331f0e1185097c2cc6a048b716ad66a04ef` |

新增测试：
- `ExhibitionImageCacheTest.warmAndWaitReportsWhetherItActuallyRan`：计费网络返回 false、无请求；Wi-Fi 后返回 true、有落盘。
- `WidgetImageStoreTest` 2 项：当前源图 / 裁切 / 预热门保留，别的作品清理；过期 `.part` / `.part-app` 即使命中源图前缀也清理。

未做：真机 / 模拟器点击验证。当前机器没有可用 adb 设备；种子换版后的 Room 行数、清缓存后的自动预热、小组件锁竞争只做到编译、单测、lint 与 release 构建验证。**不能把构建通过说成运行时通过。**

---

## 三、为什么没有做某些「看起来该做」的事

- **没有 commit**：工作区原本就有大量未提交改动；用户没有要求提交，本轮只保证改动可编译、可测试、可回滚。
- **没有删除 `releases/` 的旧 APK**：删除用户文件不属于「打磨代码」的授权范围；本轮只新增 2.16.6，并在 `releases/README.md` 注明目录里仍有对照构建。
- **没有给 SeedImporter 加单元测试**：`SeedImporter` 直接依赖 Android `Context` / assets / Room，当前测试栈没有 Robolectric；为它引入一套 Android 测试运行时，风险和体积都高于这次修复本身。修复用 `withTransaction` 保证原子性，行为仍需真机升级验证。
- **没有把 `WidgetImageStore` 的锁改成可等待**：小组件渲染有 5 秒预算，`tryLock` 失败立即返回 FETCHING 比排队更符合广播/渲染时限；把锁改成 `withLock` 会让启动器等满 90 秒 worker 预算。
- **没有改 `SearchIndex.byId` 的 O(n)**：当前 592 件特展 + 随包数据集，探索详情单次打开只查一次，不构成瓶颈。

---

## 四、仍建议后续观察

1. **真机验证种子换版**：构造一次数据集换版（替换若干 id、总数不变），升级后确认 `paintings` / `poems` 都是 365 行，旧 id 不再出现在时间线；收藏指向退役 id 时应隐藏而不是崩。
2. **清缓存后的预热**：在 Wi-Fi 下清空特展缓存，退出再进 App，观察 `image_bulk_warm` 是否重新入队、展墙是否逐步恢复；如果当天仍不预热，检查 `ImageWarm.KEY_DAY` 是否被其他入口写回。
3. **小组件锁竞争**：在 20:00 预热门与 App 前台刷新重叠时，确认面板短暂显示「取图中」后能重试成功，而不是一直占位；锁占用现在返回 FETCHING，Worker 依赖既有 30/60/120/240 秒退避。
4. **损坏源图**：手动截断 `noBackupFilesDir/widget/src_<id>_v11.img`，确认下次渲染会删除并重新下载，而不是永久显示「图片无法解码」。
