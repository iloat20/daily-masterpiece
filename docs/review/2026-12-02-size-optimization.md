# 2026-12-02 体积压缩与维护成本收敛

基线：`releases/DailyMasterpiece-v2.15.7-audit-fixes-arm64.apk`（2.15.7 / versionCode 37，4,480,032 bytes）。

本轮结果：`releases/DailyMasterpiece-v2.15.8-arm64.apk`（2.15.8 / versionCode 38，3,819,312 bytes，减少 **660,720 bytes / 14.75%**）。

## 1. 体积解剖与改动

| 组成 | 基线（压缩后） | 优化后（压缩后） | 变化 |
|---|---:|---:|---:|
| `classes.dex` | 2,067,442 | 2,067,442 | 0 |
| `resources.arsc` | 244,296 | 149,456 | −94,840 |
| `assets/` | 1,210,332 | 712,631 | −497,701 |
| `res/` | 736,113 | 668,009 | −68,104 |
| `META-INF/` | 42,018 | 42,001 | −17 |
| 其他（签名块、kotlin、lib 等） | 36,828 | 36,828 | 0 |
| **APK 总计** | **4,480,032** | **3,819,312** | **−660,720** |

### 1.1 只打包中文资源

`app/build.gradle.kts` 的 `androidResources` 增加：

```kotlin
localeFilters += listOf("zh")
```

应用本身只有中文 `values/`，AndroidX/Material 却带入约 80 个语言的翻译。保留默认 `values/` 加 `zh` 后，`resources.arsc` 从 244,296 降到 149,456 bytes，UI 文案没有改动。

### 1.2 随包图转 WebP

43 张 256px 封面和 10 张 360px 博物馆门图统一用 Pillow 以 WebP q80 / method 6 重新编码：

| 资源 | 原 JPEG | WebP | 节省 |
|---|---:|---:|---:|
| `assets/covers/*` | 820,863 | 323,168 | 497,695 |
| `res/drawable-nodpi/museum_*` | 268,986 | 200,882 | 68,104 |

封面索引 `assets/covers/index.json` 的 `asset` 扩展名与 `bytes` 已同步；`BundledCoversTest` 改为同时校验 JPEG/WebP 魔数并要求 WebP 文件名一致。博物馆门图资源名不变（`R.drawable.museum_*`），`MuseumRail` 无需改代码。最低 API 26 原生支持 WebP。

新增 `scripts/optimize_bundled_images.py`，可重复执行，也可用 `--check` 在发布前检查是否还有 JPEG 或索引 `bytes` 过期。`build_museum_doors.py` 已改为直接输出 WebP；`build_cover_thumbnails.mjs` 仍负责下载 JPEG 缩略图，文档要求随后运行优化脚本。

### 1.3 移除未使用的预览依赖

全项目没有任何 `@Preview`，`ui-tooling-preview` 从 release 依赖移除，Version Catalog 中的对应条目也删除；`debugImplementation(ui-tooling)` 保留用于调试检查。该项对 dex 影响很小（R8 本来会裁掉），但减少了一条无用依赖和维护入口。

## 2. 验证

- `testDebugUnitTest --offline`：**242 tests / 0 failures / 0 errors / 0 skipped**（35 个 test XML）。
- `lintDebug --offline`：成功，**0 error / 35 warning**。
- `assembleRelease --offline`：R8 full mode、`shrinkResources`、`lintVitalRelease` 全部通过。
- APK：`versionCode 38`、`versionName 2.15.8`、`minSdk 26`、`targetSdk 35`。
- 签名：V2 单签，证书 SHA-256 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`。
- APK SHA-256：`6CC1B473975627CA2A9BE15E619C29046EACB793260633E42C959B0087830F5B`。
- `zipalign -c -p 4`：通过。
- 53 张 WebP 全部可被 Pillow 解码，`optimize_bundled_images.py --check` 通过。

## 3. 没有做的部分（保留决策）

- **`material-icons-extended`**：代码实际使用了 `Image`、`Schedule`、`Explore`、`Museum`、`SaveAlt`、`Download` 等扩展图标。R8 已只保留可达图标，删依赖需要自绘/搬 6 个矢量，收益不确定且会改视觉，故保留。
- **字体 subset**：`google_sans_flex.ttf` 346,264 bytes；按 Latin + Latin-1 + 标点 + Latin Extended-A 可降到约 262,552 bytes（省约 84 KB 原始、压缩后约 50 KB），但会改变未来新增字符的回退行为，本轮不引入视觉风险。
- **META-INF 重复许可证**：约 39 KB 压缩后体积来自各 AndroidX 构件重复的 `LICENSE.txt`，为了许可合规不排除。
- **`assets/*.json`**：`nga_paintings.json`、`seed_paintings.json`、`collections.json` 是离线内容，APK 已 deflate；没有可安全删除的重复数据。
- **版本号**：已按发布需要升到 `versionCode 38 / versionName 2.15.8`，本次 APK 即该正式版本。

## 4. 后续体积预算

本轮之后 `classes.dex`（2,067,442 bytes 压缩后）是最大项，占 APK 54%。后续若要继续压：

1. 优先审查新增依赖是否进入 release（尤其 Compose 扩展、动画、Navigation 组件）。
2. 新增随包图片必须先过 `optimize_bundled_images.py --check`，并在 `BundledCoversTest` 的 64 KB 单张上限内。
3. 资源新增语言时同步评估 `localeFilters`；不要默认把全语言打进包。
4. 每次 release 记录 APK 总量与 dex/assets/res/arsc 四项，超过 4.2 MB 时先定位再发布。
