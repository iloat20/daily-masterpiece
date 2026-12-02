# 每日一画 2.14.0：全部依赖切到当前最新预览栈

日期：2026-11-30　工程：`C:\Users\Administrator\Downloads\work\milan`　版本：`2.14.0` / `versionCode 29`

## 为什么有这一版

2.13.0 用的是“各仓库最新稳定版”，并明确没有引入 alpha/RC。用户随后回复“用最新版”，因此这一版把**已发布的最新版本（含 alpha/RC）**全部接上；不是只改版本号，而是在新工具链下重新编译、跑测试、lint 和 release 包。

## 版本选择

| 组件 | 2.13.0（稳定） | 2.14.0（最新，含预览） | 备注 |
|---|---|---|---|
| AGP | 9.5.3 | **9.6.0-alpha07** | 当前最新 |
| Kotlin | 2.4.21 | **2.5.0-RC2** | 当前最新；AGP 9.6 alpha 接受 |
| KSP | 2.3.14 | 2.3.14 | 当前最新，和 Kotlin 2.5 RC2 编译通过 |
| Gradle | 9.9.3 | 9.9.3 | 最新**稳定版**；9.10 目前只有 nightly snapshot，未采用 |
| Compose BOM | 2026.11.01 | 2026.11.01 | 最新已发布 BOM 仍是这个稳定版，没有更新的 alpha BOM |
| Compose UI / animation | 1.13.0 | **1.14.0-alpha01** | 由 Navigation3 1.3 alpha 的传递依赖拉上来 |
| Material 3 | 1.5.0 | **1.6.0-alpha01** | 比 BOM 里的 1.5.0 更新，单独在版本目录指定 |
| Navigation3 | 1.2.1 | **1.3.0-alpha05** | 当前最新 |
| Glance | 1.2.0 | **1.3.0-alpha02** | 当前最新 |
| Lifecycle | 2.11.1 | **2.12.0-alpha06** | 当前最新 |
| Activity Compose | 1.13.0 | **1.14.0-alpha03** | 当前最新 |
| core-ktx | 1.19.1 | **1.20.0-alpha01** | 当前最新 |
| androidTest ext:junit | 1.3.0 | **1.4.0-alpha04** | 当前最新 |
| Room / DataStore / WorkManager / ProfileInstaller / Retrofit / OkHttp / Coil / serialization / coroutines / JUnit | — | 版本不变 | 这些已经是当前稳定最新，没有更高版本可升 |

## 兼容性处理

### 1. compileSdk 升到 37.2

Compose UI 1.14 alpha 与 Navigation3 1.3 alpha 的 AAR metadata 要求 `compileSdk 37.2`。`app/build.gradle.kts` 使用：

```kotlin
compileSdk = 37
compileSdkMinor = 2
```

不改会报 5 条 `checkDebugAarMetadata` 失败（ui-tooling、ui-tooling-data、ui、animation、navigation3-ui）。`targetSdk` 保持 35，`minSdk` 保持 26。

### 2. concurrent-futures 冲突

androidx.test 1.4 alpha 的 `androidx.test:core:1.8.0-alpha04` 依赖 `androidx.concurrent:concurrent-futures 1.2.0`，旧解析图锁在 `1.1.0`，`generateDebugAndroidTestLintModel` 会报 `1.1.0 - from lock file`。`app/build.gradle.kts` 加了：

```kotlin
configurations.configureEach {
    resolutionStrategy.force(
        "androidx.concurrent:concurrent-futures:1.2.0",
        "androidx.concurrent:concurrent-futures-ktx:1.2.0"
    )
}
```

这不是临时绕过：1.2.0 是 test core 期望的版本，也是 API 兼容的升级；删掉会让 androidTest 的 lint model 直接失败。

### 3. Gradle 没有追 nightly

Gradle 9.10 当前只有 `9.10.0-20261130025128+0000` 的 snapshot，没有 RC/正式版；继续用最新稳定 `9.9.3`。若后续发布 9.10 RC，再单独升 wrapper。

## 新 API 状态

2.13.0 落地的两处新 API 在 Compose 1.14 alpha / Material3 1.6 alpha 下继续通过：

- 探索页搜索框的 `TextFieldState` + `snapshotFlow` + `onKeyboardAction`；
- 4 处 `CircularWavyProgressIndicator` / `LinearWavyProgressIndicator` 波浪进度。

本轮没有为了“用最新”再改交互；预览栈的风险主要在依赖本身，不在 UI 逻辑。

## 验证

| 项目 | 结果 |
|---|---|
| `testDebugUnitTest` | **222 tests / 0 failures / 0 errors / 0 skipped** |
| `lintDebug` | **0 error**（35 warnings / 3 hints，和 2.13.0 持平） |
| `compileDebugAndroidTestKotlin` | 通过 |
| `assembleRelease` | 通过（R8 + shrinkResources + arm64 split） |
| APK | `releases/DailyMasterpiece-v2.14.0-preview-arm64.apk` |
| 大小 | 3,977,211 bytes |
| 签名 | V2 单签，`CN=Daily Masterpiece` |
| SHA-256 | `67f24e7da3cca2b1ba445a2b98444f7177fce2b7f316b48d3375b4f255ff0c58` |
| badging | `versionCode=29 versionName=2.14.0`，compileSdk 37 / targetSdk 35 / minSdk 26 |

## 已知的编译提示

Kotlin 2.5 对 `runCatching` 新增 `Unused return value of 'runCatching'` 提示，当前工程有 **21 处**。这些地方都是 best-effort 的清理/缓存写入，原本就故意吞掉异常，不影响构建和运行；已记录在 `AGENT.md`，后续清理时改成 `try/catch (_: Throwable)` 或 `.onFailure { }`，不做模块级全局 suppress。

## 风险与回退

这是预览栈，不应替代 2.13.0 稳定包：

- Compose 1.14 alpha、Material3 1.6 alpha、Navigation3 1.3 alpha、Glance 1.3 alpha 都可能有运行时回归；
- 当前没有真机/模拟器，冷启动、页签切换、小组件刷新、搜索 IME、波浪动画都需要按 `smoke-checklist` 的 2.14.0 清单走一遍；
- 一旦出现启动崩溃、页面错乱、画作裁切或小组件异常，回退 `DailyMasterpiece-v2.13.0-stack-arm64.apk`（SHA `3c953dd9…`）。

## 改动文件

- `gradle/libs.versions.toml`（全部预览版本）
- `app/build.gradle.kts`（`compileSdkMinor = 2`、concurrent-futures force、2.14.0/29）
- `gradle.properties`（Gradle metaspace 1024m → 1536m，避免 AGP 9.6/Kotlin 2.5 下 daemon 耗尽）
- `README.md`、`AGENT.md`、`PRIVACY.md`、`docs/superpowers/plans/smoke-checklist.md`（版本、预览栈约定、冒烟项）
- 运行时代码未改；2.13.0 的 `TextFieldState` 搜索框和波浪进度原样保留
