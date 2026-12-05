# 全项目打磨审计 · 2026-12-05

审计对象：`milan`（每日一画，`com.dailymasterpiece.app`）。审计起点是 2.16.3 / versionCode 42 的未提交工作区；本轮产出 2.16.4 / 43。

范围：`app/src` 全部 Kotlin 源码、Manifest 与 `res/values`、Room/DataStore、Coil 与两套手写图片缓存、小组件、通知、下载落盘、README / AGENT / releases 说明。方法：逐文件阅读 + 全仓符号引用计数 + 资源与数据集交叉核对 + 单测 / lint / R8 release 构建。**没有 commit，也没有删除任何未提交改动或历史 APK。**

结论：没有发现会在普通使用中立即崩溃的缺陷；发现并修复了 1 条已经断掉的高价值链路（小组件最快取图）、2 条明确的交互契约缺口（沉浸返回、通知回到今天）、1 条会把 HTML 存成 JPEG 的数据损坏风险，以及一组首帧 / 文案 / 归因 / 死代码问题。剩余项见第四节。

---

## 一、本轮修复（16 项）

### 1. 小组件最快取图路径断了（最高价值）

2.16.3 把今日 Tab 改成直接渲染 `DetailScreen` 后，旧的 `PaintingFrame.onLoaded → WidgetSchedule.onTodayPaintingLoaded` 没有调用者，`onTodayPaintingLoaded` 成了死代码；README / AGENT 仍在宣称这条路径存在。结果：App 里已经看到画，桌面小组件却要重新向馆方取一次 800px 图，Rijks 这类慢馆会退到 worker 的 30/60/120/240 秒退避。

修复：
- `ArtworkViewer` / `ZoomableArtwork` 增加 `onImageLoaded: ((Bitmap) -> Unit)?`，在 Coil `AsyncImage` 的 `onSuccess` 里从 `BitmapImage` 取 Bitmap。
- `HandscrollStrip` 同样增加 `onImageLoaded`，长卷也能把已解码的图交给小组件。
- `DetailScreen` 增加 `isTodaySurface` 参数；只有今日页（`TodayHome` 传 `s.epochDay == s.todayEpoch`）且作品已加载时才构造回调，调用 `WidgetSchedule.onTodayPaintingLoaded`。回溯日、跨零点串画仍由 `resolveTodaySnapshot` 的 `painting_id` 核对挡掉。
- `WidgetSchedule.onTodayPaintingLoaded` 的 `storeFromApp`、`.part-app` 临时文件、`pruneOthers` 跳过 `.part` 等既有保护未改。

### 2. 沉浸模式不满足「轻点任意处退出」

`DetailScreen` 没有 `BackHandler`，系统返回会直接退出页面；`ArtworkViewer` 的双击手势又会消费单击，点画也无法退出。

修复：`BackHandler(enabled = immersive) { immersive = false }`；`ArtworkViewer` 增加 `onTap`，沉浸态传 `{ immersive = false }`；`rememberUpdatedState` 保证手势回调拿到最新 lambda。

### 3. 探索详情首帧闪「已不在缓存」

`ExploreDetailViewModel` 没有 `loaded` 状态，`item == null` 时立刻显示「该作品已不在当前缓存中」，加载完成前也会闪。

修复：`ExploreDetailState` 增加 `loaded` / `error`；`load()` 先重置，成功 `loaded=true`，异常 `loaded=true + error`；UI 改为 `!loaded → LoadingState`、`item != null → 内容`、`else → EmptyState`。载入失败提供「返回」动作。

### 4. 探索详情下载失败无提示

原实现 `onFailure` 只把进度清空，按钮恢复但没有任何说明。

修复：增加 `downloadFailed`；失败后显示「下载未完成 · 请检查网络后重试」；重试开始时清除标记。

### 5. 最近搜索点击不置顶

`RecentSearchesPanel.onPick` 只发 `QueryChanged`，没有 `SubmitSearch` / `recordSearch`；README 契约是「提交搜索或点最近项都会把查询移到最前」。

修复：新增 `ExploreIntent.RecentSearchPicked`，ViewModel 里 `updateQuery(query, 0L) + recordQuery(query)`；Screen 改发这个 intent。新增单测钉住顺序。

### 6. 探索页计数文案陈旧

硬编码「十家博物馆」「十家博物馆都没有找到」，实际 `Wings.all` 13 家、可见门 12 扇。

修复：两处改用 `Wings.all.size`；不再随馆源增减漂移。

### 7. 许可页归因不完整

`LegalScreen.MUSEUMS` 只有 11 家，缺史密森尼与耶鲁；SMK 条目还写「探索页已撤下」，而 2.16.2 已接回。AGENT 把 `LegalScreen` 与 NOTICE/README 同步列为发布前必查项。

修复：补 Smithsonian、Yale（YCBA + YUAG 并列）；SMK 改为「每日 25 件 + 探索展厅」；「九馆首屏」改为「九家策展馆首屏」，避免把策展资产说成全部馆源。设置页「2,916 幅公版绘画」改为「2,916 幅馆藏图像（NGA 为公版）」，不再把故宫算成公版。

### 8. 原图下载会把 HTML 当 JPEG 存进相册

`MediaStoreSaver.sniff` 未知格式默认返回 JPEG；200 的 Cloudflare / 门户 HTML 会被保存为损坏 `.jpg` 并提示成功。

修复：新增 `ImageHeader`，严格识别 JPEG（FF D8 FF）、PNG、GIF87a/89a、WebP（RIFF....WEBP），未知返回 `null`；`MediaStoreSaver` 对未知正文直接抛「响应不是图片」，扩展名由识别结果决定；API<29 写入 / 登记失败时删除半截文件。新增 `ImageHeaderTest` 6 项。

### 9. 通知点击可能显示回溯日

`AppNav` 的 `LaunchedEffect(jumpToToday)` 只 pop 到今天栈根 + 切 tab，没有 `todayVm.resetToday()`；用户此前从时间线 `jumpTo` 到过去某天时，点每日推送会看到那一天。

修复：先 `todayVm.resetToday()` 再 `popToRoot(todayStack)`、切 `TODAY`。

### 10. 今日页首帧预热 1970 年画

`TodayViewModel.prefetchUrls` 对初始 `epochDay=0` 也会计算邻居，`cache.warm` 下载无关 URL。

修复：`day <= 0L` 直接返回空列表。

### 11. 详情页空诗句 / 0×0 尺寸 / 收藏心跳误播

- `poem != null` 时 fallback 空 poem 会渲染空行和「 · 《》」。
- `imageWidth/Height` 为 0 时显示「0 × 0」。
- `heartWasSaved` 在 p 未加载时初始化为 false，已收藏作品首次加载会误播一次心跳。

修复：诗句改为 `poem != null && poem.line.isNotBlank()`；新增 `poemCredit` 过滤空朝代 / 作者 / 题名；尺寸为 0 时传空字符串；`heartWasSaved` 改为 `remember(p?.id) { mutableStateOf(s.saved) }`。

### 12. 探索详情不支持手卷

详情页有 `HANDSCROLL_ASPECT` / `HandscrollStrip`，探索详情没有，故宫长卷会被压进 4:3 画框。

修复：探索详情按 `animatedAspect >= HANDSCROLL_ASPECT` 分流；手卷不套 `PaintingMount`，非手卷保持原装裱。共享元素 modifier 只挂在非手卷分支。

### 13. 启动闪屏颜色不一致

Manifest 用 `@android:style/Theme.Material.NoActionBar`，windowBackground 是 `#303030`，与墙色 `#0D0C0B` 不一致。

修复：新增 `Theme.DailyMasterpiece`，`windowBackground` / `colorBackground` 设为 `gallery_wall`，状态栏透明、导航栏同墙色；Manifest 改用该主题。`windowLightNavigationBar` 因 minSdk 26 会触发 lint `NewApi`，已移除（默认深色导航栏足够）。

### 14. 文档与代码脱节

README 版本头停在 2.16.2；AGENT 仍有 `PaintingFrame`、四个共享元素入口、每展 29–88、9 扇门 / jpg / 十家、今日页三块 / 440dp、详情页不显示诗句等旧描述。

修复：README 升到 2.16.4，补 2.16.3 / 2.16.4 版本行，重写今日 / 详情 / 时间线功能表；AGENT 改共享元素范围、23–88、13 张 WebP / 可见 12 扇、`DetailScreen` 的 `onImageLoaded` 路径、今日页骨架与诗句位置。`docs/review/` 新增本文件。

### 15. 次要性能与正确性

- `RecentSearches.normalize` 每次调用都新建 `Regex("\\s+")`：提为 `private val WHITESPACE`。
- `MediaStoreSaver` 的 API<29 失败清理：写入或登记失败时删除半截文件。
- 探索搜索框聚焦时系统返回：`BackHandler(searchFocused) { focus.clearFocus() }`，先收键盘而不是直接退出探索页。

### 16. 测试与发布产物

- 新增 `ExploreDetailViewModelTest`（3 项：缓存命中、缺失作品、下载失败）。
- 新增 `ImageHeaderTest`（6 项：JPEG / PNG / GIF / WebP / HTML 拒绝 / 短读）。
- `ExploreViewModelTest` 追加「点最近搜索置顶」1 项。
- 版本升到 2.16.4 / 43；新增 `releases/DailyMasterpiece-v2.16.4-arm64.apk` 与 SHA-256，未覆盖 2.16.3。

---

## 二、验证记录

| 项目 | 结果 |
|---|---|
| `:app:compileDebugKotlin --offline` | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest --offline` | 41 suites / 275 tests / 0 failures / 0 errors（基线 36 suites / 265 tests） |
| `:app:lintDebug --offline` | BUILD SUCCESSFUL，0 errors / 34 warnings / 2 hints（warning 与既有基线同量级） |
| `:app:assembleRelease --offline` | BUILD SUCCESSFUL，R8 + resource shrink 通过，lintVital 通过 |
| APK 校验 | `aapt2 dump badging`：versionCode 43、versionName 2.16.4、arm64-v8a、label 每日一画；`apksigner verify`：V2 签名有效（CN=Daily Masterpiece） |
| APK | `releases/DailyMasterpiece-v2.16.4-arm64.apk`，3,967,024 bytes |
| SHA-256 | `d9dec67ac93c23f17ae950c4315afd6d595248a6d65bf3e3f75db0693fdb1ea6` |

未做：真机 / 模拟器点击验证。当前机器没有可用 adb 设备；小组件、沉浸手势、相册写入、通知跳转的运行时行为只做到编译、单测、lint 与 release 构建验证。这一点必须如实保留，不能把构建通过说成真机通过。

---

## 三、为什么没有做某些「看起来该做」的事

- **没有 commit**：工作区原本就有 137 个 modified 与若干 untracked；用户没有要求提交，本轮只保证改动可编译、可测试、可回滚。
- **没有删除 `releases/` 的旧 APK**：仓库说明希望只保留最近两个，但删除用户文件不属于「打磨代码」的授权范围；本轮只新增 2.16.4 并在 `releases/README.md` 注明目录里仍有对照构建。
- **没有把 `DetailScreen` 的 `onImageLoaded` 做成全局事件总线**：小组件只需要「今天这一幅、且已解码」的 Bitmap；回调参数 + `isTodaySurface` 是最小充分方案，避免引入新的生命周期订阅。
- **没有改 `ExploreRepository.byId` 的 O(n) 本地索引**：当前探索详情单次打开只查一次，索引规模 592 + 随包数据集，实测不构成瓶颈；改成 Map 需要同时改 `SearchIndex` 的构建与测试，收益低于风险。
- **没有给探索页加「返回清空搜索」的全局 BackHandler**：只在搜索框聚焦时拦截返回，保留用户用系统返回退出探索页的预期。

---

## 四、仍建议后续观察

1. **真机验证小组件快速路径**：在 Rijks / V&A 这类慢馆上，确认今日页解码后桌面在数秒内换图；若仍慢，检查 `WidgetImageStore.hasSource` 是否被旧的低清源图命中。
2. **沉浸手势与长卷的冲突**：长卷本身要横向拖动，沉浸态点按退出；目前手卷分支没有接 `onTap`，退出靠外层 Box 的 `clickable`。真机上要确认横向拖动不会误触退出。
3. **探索详情的手卷共享元素**：从 4:3 列表项进入长卷详情时，`animatedAspect` 跨过 5:1 会从 `PaintingMount` 切到 `HandscrollStrip`，共享元素在切换点结束。视觉上可接受，但如果用户觉得跳，可改为进入即按 `item` 的已知比例预判（当前数据没有尺寸字段）。
4. **`windowLightNavigationBar`**：minSdk 26 不能用 XML 属性；如果以后要在 API 27+ 强制深色导航栏，放 `values-v27/themes.xml`，不要直接加回 `values/themes.xml`。
5. **`SearchIndex.byId`**：如果探索详情打开频率上升或数据集扩容到数千条，再把它改成 `Map<String, ExploreItem>`；现在不改。
