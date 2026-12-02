# 每日一画 2.13.0：依赖栈升级与新 API 落地

日期：2026-11-30　工程：`C:\Users\Administrator\Downloads\work\milan`　版本：`2.13.0` / `versionCode 28`

## 结论

这一轮不是只改版本号：依赖全部迁入 Gradle Version Catalog，构建工具链升到当前稳定最新；同时把 **Compose 1.13 的 `TextFieldState`** 和 **Material 3 1.5 Expressive 的波浪进度**真正用进了搜索框、图片加载、列表加载、详情加载与下载进度。单元测试 222 项全过，lint 0 error，release APK 已签名产出。

## 版本变化

| 组件 | 升级前 | 升级后 | 说明 |
|---|---|---|---|
| AGP | 9.5.1 | **9.5.3** | 当前稳定最新；9.6.0-alpha07 未采用 |
| Gradle wrapper | 9.9.1 | **9.9.3** | 2026-11-27 发布的当前稳定 |
| Compose BOM | 2026.09.00 | **2026.11.01** | 对应 Compose 1.13 / Material 3 1.5（2026-11-18 稳定） |
| Lifecycle | 2.11.0 | **2.11.1** | viewmodel-compose / runtime-compose / viewmodel-navigation3 |
| compileSdk | 37 | **37.1** | Compose 1.13 的 AAR metadata 强制要求；`compileSdkMinor = 1` |

其余依赖（Kotlin 2.4.21、KSP 2.3.14、Navigation 3 1.2.1、Glance 1.2.0、Room 2.8.5、DataStore 1.3.0、WorkManager 2.12.0、Retrofit 3.0.0、OkHttp 5.5.1、Coil 3.6.3、serialization 1.13.0、coroutines 1.11.0、JUnit 4.13.2、androidx.test.ext:junit 1.3.0）升级前已是稳定最新，本轮不改版本，只迁入 `gradle/libs.versions.toml` 统一管理。

没有采用 alpha / RC：

- AGP `9.6.0-alpha07`、Kotlin `2.5.0-RC2`、Lifecycle `2.12.0-alpha06`、core-ktx `1.20.0-alpha01`、activity-compose `1.14.0-alpha03`、Navigation3 `1.3.0-alpha05`、Glance `1.3.0-alpha02`。
- 这是每天使用的成品 App，用户未明确要求预览版；稳定版已覆盖本轮需要的新 API。要追预览版时，上面这些版本可直接接续。

## 新 API 落地

### 1. 搜索框迁移 `TextFieldState`

文件：`app/src/main/java/com/dailymasterpiece/app/ui/explore/ExploreScreen.kt`

Compose 1.13 已废弃 `BasicTextField(value, onValueChange)`。迁移后：

- `rememberTextFieldState(initialText = query)` 持有文字、光标、选择区与 IME 组合状态；
- `BasicTextField(state = textState, lineLimits = TextFieldLineLimits.SingleLine, onKeyboardAction = KeyboardActionHandler { onSearch() })`；
- `snapshotFlow { textState.text.toString() }.distinctUntilChanged().collect { ... }` 把输入回写 ViewModel，保留原有 350ms 防抖与全馆检索；
- `LaunchedEffect(query)` 处理清除按钮、历史搜索、详情页作者/馆名跳转的外部回填，并用 `setTextAndPlaceCursorAtEnd` 把光标放末尾；
- 占位文字移到外层 `Box`，按 `textState.text.isEmpty()` 显示；清除按钮同时清 `TextFieldState` 与 ViewModel，避免“框空了但结果没清”。

职责边界未变：ViewModel 仍是 query 唯一来源，UI 只是多了一层输入状态。

### 2. M3 Expressive 波浪进度（4 处）

- `Components.kt` 的 `PaintingFrame` 图片加载遮罩：`CircularWavyProgressIndicator`，26dp。
- `Components.kt` 的 `LoadingState`：`CircularWavyProgressIndicator`，28dp。
- `Components.kt` 的 `DownloadButton` 确定进度：删掉手写 3dp 底槽 + 填充，改为 `LinearWavyProgressIndicator(progress = { ... })`，10dp 高。
- `ZoomableArtwork.kt` 详情页大图加载圈：`CircularWavyProgressIndicator`，24dp。

颜色统一用主题 accent + 半透明 matte 轨道；该 API 在 Material 3 1.5 已稳定，不需要 `@OptIn`。

### 3. 顺手清理

`BundledCovers.kt` 的 `Json { ignoreUnknownKeys = true }` 从每次调用新建提为 companion `private val json`，消掉编译器 `Redundant creation of Json format` 警告。

## 验证

| 项目 | 结果 |
|---|---|
| `:app:testDebugUnitTest` | **222 tests / 0 failures / 0 errors / 0 skipped** |
| `:app:lintDebug` | **0 error**（35 warnings / 3 hints，均为既有提示） |
| `:app:compileDebugAndroidTestKotlin` | 通过 |
| `:app:assembleRelease` | 通过（R8 + shrinkResources + arm64 split） |
| APK | `releases/DailyMasterpiece-v2.13.0-stack-arm64.apk` |
| 大小 | 3,965,597 bytes |
| 签名 | V2 单签，`CN=Daily Masterpiece` |
| SHA-256 | `3c953dd921750127ab75e8de361f164b99b2854da265873584580225e9fa0198` |
| badging | `versionCode=28 versionName=2.13.0`，compileSdk 37 / targetSdk 35 / minSdk 26 |

没有模拟器或真机接入，以下交互需在设备上补一遍：

- 搜索框逐字输入、IME「搜索」键、清除按钮、详情页跳搜索回填、旋转/切后台后的文字与光标；
- 首页与详情页波浪加载圈的动画、下载按钮横向进度；
- 低端机长列表滚动时波浪动画的帧率。

## 未采用的新技术（评估过，但不适合本轮）

- `Modifier.progressiveBlur` / `BlurRadiusSpec`：API 31 行为差异，且可能模糊画作，暂不用于详情页玻璃效果。
- M3 1.5 的 shape-morphing `FilterChip` / `ButtonGroup` / `SplitButton` / `FloatingToolbar` / shared-axis transitions：与当前无描边、极简画廊视觉不一致。
- Compose 1.13 的 FlexBox/Grid：当前没有需要替换的复杂布局点。
- `placeholderShimmer`：Wear Material API，不适合手机 App。
- Navigation3 `HorizontalSharedAxisNavigationTransitions`：会改变现有页面切换节奏，未改。

## 关键文件

- `gradle/libs.versions.toml`（新增，全部版本集中）
- `build.gradle.kts`、`app/build.gradle.kts`（插件别名 + `libs.*` + `compileSdkMinor = 1`）
- `gradle/wrapper/gradle-wrapper.properties`（9.9.3）
- `ExploreScreen.kt`（`TextFieldState`）
- `Components.kt`、`ZoomableArtwork.kt`（波浪进度）
- `BundledCovers.kt`（Json 单例）
- `README.md`、`AGENT.md`、`PRIVACY.md`、`docs/superpowers/plans/smoke-checklist.md`（版本与约定同步）
