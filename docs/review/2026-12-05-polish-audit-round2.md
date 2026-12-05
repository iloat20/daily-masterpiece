# 第二轮深度打磨审计 · 2026-12-05

审计对象：`milan`（每日一画，`com.dailymasterpiece.app`）。起点是第一轮已交付的 2.16.4 / versionCode 43 工作区；本轮产出 2.16.5 / 44。

范围：第一轮未深入的子系统——通知关闭与排队补发、时间线已读刷新、探索缓存 `keepExisting` 语义、IME 搜索、协程取消、分享卡 Bitmap 生命周期，以及 README / AGENT 残留的旧 UI 契约。方法：逐文件阅读、调用链核对、单测、lint、R8 release 构建与 APK 元数据校验。**没有 commit，也没有删除任何未提交改动或历史 APK。**

结论：本轮没有发现会立即崩溃的缺陷；修复了 7 处用户可感知或数据语义上的问题，并新增 2 条回归用例。当前 41 suites / 277 tests / 0 failures / 0 errors。剩余项见第四节，真机验证仍未进行。

---

## 一、本轮修复（7 处代码 + 文档同步）

### 1. 关闭「每日推送」后，已排队的补发任务仍可能弹通知（最高价值）

`DailyNotifier.reschedule(false)` 只取消了闹铃和周期 work，没有取消 `PUSH_ONCE_ID` 这个 one-time work；系统已经 enqueue 的补发任务仍会执行。用户关闭推送后，通知仍可能在几秒后出现。

修复：
- `reschedule(false)` 增加 `WorkManager.cancelUniqueWork(PUSH_ONCE_ID)`，并 `NotificationManagerCompat.cancel(NOTIFICATION_ID)` 移除已经显示的通知。
- `NotificationWorker` 在 `DailyNotifier.show` 前读取 `SettingsRepository(applicationContext).pushEnabledFlow.first()`；关闭时丢弃通知，但仍调用 `WidgetSchedule.refreshNow`，避免「关推送」连带小组件不刷新。
- 保留 `DailyNotifier` 原有的 `last_day` 去重，避免同一天重复发两条。

### 2. 时间线从详情 / 今日页返回后，已读点不刷新

`TimelineViewModel.state` 只在首次订阅或手动 retry 时重建；详情页 `markViewed` 写入 Room 后，返回时间线不会重新读 history，读者看到的还是旧圆点。

修复：`TimelineScreen` 增加 `LifecycleEventObserver`，在 `ON_RESUME` 调用 `vm.refresh()`；`onDispose` 移除 observer，避免重复注册。新增 `TimelineViewModelTest.refreshReloadsReadMarksFromHistory`，先标记已读、再 refresh，断言 `state.read` 出现该 epochDay。

### 3. `ExploreRepository.store(keepExisting = true)` 先把旧缓存删光

搜索写库的契约是「保留浏览池已有行，只补新行」，但 `store` 无条件 `dao.deleteBySource(key)`，随后 `insertIfAbsent`；结果每次搜索都会把该 key 下旧缓存清掉，`keepExisting` 名存实亡。

修复：只有 `!keepExisting` 时才删除；`keepExisting=true` 直接 `insertIfAbsent`，旧行保留。新增 `ExploreRepositoryTest.aQueryRefreshKeepsTheOlderCachedResultsItWasMeantToKeep`，构造旧 `cleveland-99` 行和新的查询结果，断言两行同时存在。

### 4. IME 搜索键只记历史，不立即检索

`ExploreViewModel.submitSearch()` 原实现只调用 `recordQuery`，真正的网络检索仍等 `QueryChanged` 的 350ms 防抖；用户按下键盘「搜索」后，界面可能继续显示旧结果或空态。

修复：先 `recordQuery(query)`，再 `updateQuery(query, 0L)`，显式跳过防抖；输入框内容未变化时也会重新发起检索，符合「提交」语义。

### 5. `WidgetImageStore.downloadCandidates` 吞掉协程取消

`runCatching` 会把 `CancellationException` 也转成 `Attempt.Failure`，小组件刷新被取消后仍继续走失败分支，可能写错误状态或继续占用下载预算。

修复：显式 `catch (e: CancellationException) { throw e }`，其余异常才转 `Attempt.Failure`；协程取消可以正常向上传播。

### 6. `ExhibitionImageCache.fetch` / `download` 吞掉协程取消

特展缓存清理或页面退出时，`catch (_: Exception)` 会把取消当成普通下载失败，留下「失败」状态和幽灵协程。

修复：两处分别重抛 `CancellationException`；真正的 IO / HTTP 异常仍按原逻辑清理临时文件并返回失败。

### 7. `ShareComposer` 裁剪启动图标后不回收源 Bitmap

`loadMark` 里 `Bitmap.createScaledBitmap(src, ...)` 生成裁剪图后，源 Bitmap 没有回收；分享卡生成一次会多留一张图标位图。

修复：增加 `if (cropped !== src) src.recycle()`，只回收确实新建的中间图，不误回收 `cropped` 自身。

### 8. 文档与代码再次脱节

README 仍写「今日画框、探索卡片、收藏墙与详情页画作通过 sharedArtworkModifier 互相形变」，实际只有探索列表 → 探索详情；TalkBack 顺序仍写「心形 → 下载 → 分享 → 保存」，实际是下载 → 沉浸 → 分享 → 保存 → 收藏；分享段仍写「分享成图 · 保存为图片 是一对居中并排的动作」，实际是四格动作轨。

修复：
- README 共享元素段改为「只有探索卡片 → 探索详情」，明确今日根页就是详情、时间线收藏条不接共享元素。
- README 无障碍段改为「下载 → 沉浸 → 分享 → 保存 → 收藏」，并注明下载按钮 `traversalIndex=1`、动作轨 2–5。
- README 分享段改为四格动作轨「沉浸 / 分享 / 保存 / 收藏」，说明分享与保存共用同一张竖版卡片。
- AGENT 补「关闭推送必须取消 PUSH_ONCE_ID + worker 二次读设置」和「时间线 ON_RESUME 重读 history」两条契约，避免下轮改回去。
- README 版本头、版本表、`releases/README.md`、`releases/SHA256SUMS.txt` 同步到 2.16.5 / 44。

---

## 二、验证记录

| 项目 | 结果 |
|---|---|
| `:app:testDebugUnitTest --offline` | BUILD SUCCESSFUL，41 suites / 277 tests / 0 failures / 0 errors（第一轮基线 275 tests） |
| `:app:lintDebug --offline` | BUILD SUCCESSFUL，0 errors / 34 warnings / 2 hints（warning 与第一轮同量级，均为既有 `runCatching` / 资源提示） |
| `:app:assembleRelease --offline` | BUILD SUCCESSFUL，R8 + resource shrink 通过，`lintVitalRelease` 通过 |
| APK 校验 | `aapt2 dump badging`：versionCode 44、versionName 2.16.5、arm64-v8a、label 每日一画 |
| 签名 | `apksigner verify`：V2 有效，CN=Daily Masterpiece |
| APK | `releases/DailyMasterpiece-v2.16.5-arm64.apk`，3,967,024 bytes |
| SHA-256 | `4c7585708bb5907460825d2a914f2190a65f01a767eddff290c5044a0f9a5f95` |

未做：真机 / 模拟器点击验证。当前机器没有可用 adb 设备；通知关闭后的排队任务、时间线已读刷新、相册写入、小组件取消行为只做到编译、单测、lint 与 release 构建验证。**不能把构建通过说成真机通过。**

---

## 三、为什么没有做某些「看起来该做」的事

- **没有 commit**：工作区原本就有大量未提交改动；用户没有要求提交，本轮只保证改动可编译、可测试、可回滚。
- **没有删除 `releases/` 的旧 APK**：删除用户文件不属于「打磨代码」的授权范围；本轮只新增 2.16.5，并在 `releases/README.md` 注明目录里仍有对照构建。
- **没有在 `DailyNotifier.show` 层再加一次设置校验**：`reschedule(false)` 已取消队列和现有通知，worker 也在显示前读取设置；剩下的是「worker 读到 true 后用户恰好关闭」的极小窗口，再引入一个进程内 volatile 开关会增加跨进程/重启状态，收益低于复杂度。此处如实保留为残余竞态。
- **没有改 `ImageWarmWorker`**：WorkManager 的 `UNMETERED` 约束已经保证任务只在非计费网络运行，`DailyApp` 也会在网络回调里把缓存 `metered` 置为 false；worker 里再查一次 `ConnectivityManager` 属于重复保障，且要在 worker 中处理回调未及时到达的边界，本轮不改。
- **没有改 `SearchIndex.byId` 的 O(n)**：当前 592 件特展 + 随包数据集，探索详情单次打开只查一次，实测不构成瓶颈；改成 Map 需要改索引构建与测试，收益低于风险。

---

## 四、仍建议后续观察

1. **`ImageWarmWorker` 的计费网络竞态**：缓存初始 `metered = true`，如果网络回调尚未把状态置 false，worker 可能提前返回并 `markWarmed`，当天不再自动预热。当前靠 WorkManager 的 `UNMETERED` 约束兜底；若真机日志出现「Wi-Fi 下当天没有预热」，再在 worker 内显式同步一次网络状态。
2. **清空特展缓存后 `ImageWarm.KEY_DAY` 仍是当天**：自动预热可能当天不再排队；目前依赖重新进入探索页 / 收藏页触发 `warm`。若用户反馈「清缓存后当天展墙一直空」，再在清理入口重置预热标记。
3. **时间线跨零点**：`todayEpoch` 在组合时计算一次；正常从后台 / 详情返回会走 `ON_RESUME` 刷新，但如果用户停在时间线跨过零点，列表可能仍显示昨天的 30 天。低概率，暂不为它加轮询定时器。
4. **通知关闭与 worker 显示的极小窗口**：见第三节；若要彻底消除，可在 `DailyNotifier` 增加进程内开关，由设置流和维护任务共同更新。
5. **真机验证**：优先验证关闭推送后不再补发、从详情返回时间线圆点即时出现、清空特展缓存后重新进入探索页能重新预热，以及分享卡生成后的内存曲线。
