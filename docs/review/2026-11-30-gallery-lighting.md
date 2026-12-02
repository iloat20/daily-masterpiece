# 2.15.0 · 预览栈能力落地与画廊光照

日期：2026-11-30
版本：`2.15.0` / `versionCode 30`
范围：把 2.14.0 预览栈里列出的六类能力接进「每日一画」，重点落地第 6 项 Compose 1.14 光照。

## 一、落地内容

| 能力 | 实现 |
|---|---|
| Navigation3 转场与共享元素 | `AppNav.kt` 用 `SharedTransitionLayout` 包住 `NavDisplay`；Tab 切换用 M3 `FadeThroughNavigationTransitions.transform()`，详情推入 / 返回用 `HorizontalSharedAxisNavigationTransitions.forwardTransform()` / `backwardTransform()`。`SharedArtwork.kt` 的 `Modifier.sharedArtworkModifier` 在今日、探索、收藏、探索详情四个入口接线；key 分别为 `today-art-${id}` 与 `explore-art-${id}`。 |
| Material3 MotionScheme | `AppTheme.kt` 使用 `MotionScheme.expressive()`；详情页心形用 `Animatable` + `MaterialTheme.motionScheme.fastSpatialSpec<Float>()` 做 1.18 / 0.88 → 1 的弹簧；底栏 tint 用 `fastEffectsSpec()`。 |
| Glance 生成预览 | `ArtworkWidget.kt` 增加响应式 `previewSizeMode` 与 `providePreview`，把 `provideGlance` 主体抽成 `render(..., preview=false)`；预览模式跳过网络、worker 与 prewarm。`WidgetSchedule.publishPreviews()` 在 API 35+ 调 `GlanceAppWidgetManager.setWidgetPreviews(...)`，由 `onEnabled` 与 `WidgetUpdateWorker` 触发。 |
| Explore 下拉刷新 | `ExploreScreen.kt` 用 `PullToRefreshBox` 包住 `LazyVerticalGrid`，指示器用 M3 1.6 的 `PullToRefreshDefaults.LoadingIndicator`；`isRefreshing = s.loading && s.loaded`。 |
| Compose 1.14 光照 | `GalleryLighting.kt` 的 `Modifier.galleryLight` 用 `DirectionalLight`（主光 + 暖色补光）、`SurfaceMaterial.None.diffuse(...).specular(...).fresnel(...)`、`SurfaceGeometrySpec.convex(...)` 与 `illuminate`。`GalleryLightPool` 额外用 `SpotLight`（墙面光池）+ 径向渐变 Canvas + `illuminate`，放在 `ArtworkViewer` 下层。`PaintingMount` 的画框、卡纸是独立 sibling 层，`MuseumLabel` 的背景也是独立层，画作 / 文字最后绘制；同时删掉了原先覆盖整幅画的竖向 spotlight / vignette，确保高光与阴影不落到画布。`DirectionalLight.directionZ` 用正值（朝观察者），负值会让表面完全不亮。 |
| 详情页装裱修复 | 用户反馈详情页固定 440dp 裸画底板在横画上留下大块灰框。`ArtworkViewer` 新增 `fill` 与 `onAspect`；今日详情用 `p.imageWidth / p.imageHeight` 初始化 `PaintingMount`，探索详情用 4:3 占位并由解码回调动画到真实比例。`contentAspect` 现在明确是**卡纸内容窗口 / 原画比例**，`PaintingMount` 用 23dp 单边卡纸反算外框，画作正好铺满窗口；首页、详情页和探索详情共用同一尺寸规则，不再出现“同一幅画在首页和详情大小不同、画框也不同”的情况。共享元素也从“首页整只画框 → 详情裸画”改为两端都挂在完整 `PaintingMount` 上，避免转场时画框和画布一起缩放；`contentAspect` 优先使用存储的原图尺寸，只有缺尺寸时才由解码比例兜底。详情 push / pop 从横向 shared-axis 改为 cross-fade，画框不再横向移动。 |
| edge-to-edge 与无障碍 | `MainActivity.kt` 调 `WindowCompat.enableEdgeToEdge(window)`，并按主题设置状态栏 / 导航栏图标明暗；详情页用 `traversalIndex` 固定心形(0) → 下载(1) → 分享(2) → 保存(3) 的 TalkBack 顺序。 |

## 二、版本与构建

- `app/build.gradle.kts`：`versionCode = 30`、`versionName = "2.15.0"`。
- 依赖仍是 2.14.0 预览栈：AGP `9.6.0-alpha07`、Kotlin `2.5.0-RC2`、Navigation3 `1.3.0-alpha05`、Glance `1.3.0-alpha02`、Compose UI/animation `1.14.0-alpha01`、Material3 `1.6.0-alpha01`。
- `compileSdk = 37` + `compileSdkMinor = 2`，`targetSdk = 35`，`minSdk = 26`。

## 三、验证结果

| 命令 | 结果 |
|---|---|
| `:app:compileDebugKotlin` | 通过；仅剩既有 `Unused return value of 'runCatching'` 提示 |
| `:app:testDebugUnitTest` | 222 tests / 0 failures / 0 errors / 0 skipped / 32 suites |
| `:app:lintDebug` | 0 error；35 warnings / 3 hints，均为既有规则（`UseKtx` 23、`ModifierParameter` 5、`AutoboxingStateCreation` 3 等） |
| `:app:compileDebugAndroidTestKotlin` | 通过 |
| `:app:assembleRelease` | 通过，R8 + lintVital 通过 |

APK：

- `releases/DailyMasterpiece-v2.15.0-gallery-arm64.apk`
- 4,026,367 bytes
- versionCode 30 / versionName 2.15.0
- SHA-256 `2509229AB1D9A57E5DCBB25B3551988475CF8D816E36EBE62EBFA044E88C9873`

## 四、已知限制 / 尚未验证

1. **没有连接真机或模拟器**（`adb devices` 为空），以下只能留给设备冒烟：画框高光是否过亮、详情页光池是否盖住画作、详情页横画在 `PaintingMount` 后的实际占比与心形是否压到画布、探索详情 4:3 → 真实比例的动画是否自然、共享元素形变是否跳位、API 32 及以下退回纯色画框的观感、TalkBack 顺序、Android 15 小组件选择器预览。
2. **光照只在 API 33+ 真正生效**：API 26–32 的 RuntimeShader 不可用，`illuminate` 自动 no-op；这是有意保留的降级，不是遗漏。
3. **小组件生成预览只在 API 35+**：Android 14 及以下仍可能显示启动器通用预览，尚未补静态 `previewImage`。
4. **预测性返回走 Nav3 默认**：只显式设置了 `transitionSpec` / `popTransitionSpec`，没有显式 `predictivePopTransitionSpec`；共享元素在预测性返回手势下的表现未实测。
5. **光照 shader 的性能未做基准**：目前画框 / 卡纸 / 展签与详情页光池都走 RuntimeShader，未在低端机上测帧时间；若卡顿，优先降低 `GalleryLightPool` 的强度或改用纯渐变。`SpotLight` 的锥形边缘是硬边，真机上需要确认墙面光池边缘是否自然。
6. 第 6 项同时用了 `DirectionalLight` 与 `SpotLight`，但没有接 `Modifier.lightAnchor` / 锚定光；当前不宣称覆盖全套光照 API。

## 五、兼容性 / 回退

- 2.14.0 预览回退包：`releases/DailyMasterpiece-v2.14.0-preview-arm64.apk`（versionCode 29，SHA-256 `67f24e7da3cca2b1ba445a2b98444f7177fce2b7f316b48d3375b4f255ff0c58`）。
- 2.13.0 稳定回退包：`releases/DailyMasterpiece-v2.13.0-stack-arm64.apk`（SHA-256 `3c953dd921750127ab75e8de361f164b99b2854da265873584580225e9fa0198`）。
- 设备冒烟清单见 `docs/superpowers/plans/smoke-checklist.md` 的「2.15.0 画廊光照与预览栈落地」段。
