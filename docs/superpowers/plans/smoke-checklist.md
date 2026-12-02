# 每日一画 · 集成冒烟清单

> 本清单自 M2 起累积，正文的「M2 交付」是该阶段的历史记录；**当前版本为 2.15.7 (versionCode 37)**，最新状态以下面「自动化状态」「2.15.7 分享卡完整简介」「2.15.6 策展 24 件」「2.15.5 第聂伯河上的月夜」「2.15.4 博物馆内容门槛」「2.15.3 探索页默认收起作品墙」「2.15.2 博物馆门入口」「2.15.1 图片缓存与内存」「2.15.0 画廊光照与预览栈落地」「2.14.0 预览栈」「2.13.0 依赖栈升级」「2.12.10 三处画作比例」「2.12.9 全馆检索」「2.12.8 小组件按比例缩放」「2.12.7 小组件离线缓存」「2.12.6 每日画作离线缓存」「2.12.5 探索页馆源重排」「2.12.4 探索页搜索、馆名与许可数字」「2.12.3 今日页画作喂给小组件」「2.12.2 小组件取图」「2.12.1 小组件快照」「2.12 数据集五批换片」「2.11 收藏」「2.10 数据集再平衡」为准。

无模拟器/真机接入，以下项需在设备上执行（`connectedDebugAndroidTest` + 手动）。构建与单元测试、数据校验脚本均已通过（见下）。

## 2.15.7 分享卡完整简介（2026-12-02）

- **版本**：`versionCode=37` / `versionName=2.15.7`；依赖栈与 2.15.6 相同。
- **门禁**：`testDebugUnitTest` 238 tests / 0 failures / 0 errors / 0 skipped（分享卡没有新增 Robolectric，本轮未加专用单测）；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.7-share-full-arm64.apk`，**4,480,032 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `807814C5CEA62AB09AB3CCDF1E00C9A02BE483F770CED98FF1957C2CB72625A5`，`zipalign -c -p 4` 通过。
- 代码口径：`ShareCard` 以**完整** `Painting.description` 建 `StaticLayout`，不设 `maxLines`、不 `substringBefore("\n")`、不末尾省略；海报高度取 `max(1920, bodyTop + descHeight + 32 + 诗句/页脚区)`，简介长则加高。诗句仍锚定 `height - 168 - verseHeight`，页脚/印章随最终高度下移；`ShareComposer` 仍输出 JPEG 92。
- 手动冒烟（在 2.15.6 清单之外追加）：
  - [ ] 打开《Madonna and Child》（id 0，简介 173 字、两段）：分享成图 / 保存为图片都能看到「此画可能受佛罗伦萨…」第二段，不被省略号截断
  - [ ] 同一张卡保存到相册：图片高度明显大于 1920（约 2200–2400），宽度仍 1080；正文与诗句之间保留空隙，不重叠
  - [ ] 选一张短简介作品：卡片仍为 1920 高，诗句贴底，正文不因动态高度留出过大空白
  - [ ] 分享文案（系统分享面板里的文字）仍为标题 / 作者 / 年代 / 诗句，不因本次图片改动被塞入长简介
  - [ ] 连续分享 5 次：不 OOM；`cacheDir/share` 旧图可被覆盖，不残留多份

- **版本**：`versionCode=36` / `versionName=2.15.6`；依赖栈与 2.15.5 相同。
- **门禁**：`testDebugUnitTest` 238 tests / 0 failures / 0 errors / 0 skipped（新增 `FamousIndexTest` 7 项、`MetExploreTest` 1 项、`MuseumsTest` 1 项）；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.6-famous24-arm64.apk`，**4,480,040 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `B3020888426DD79B5021CC5B8CCF57F52BD9D76D653CDF1DA0CB55058EE19517`，`zipalign -c -p 4` 通过。
- 代码口径：`app/src/main/assets/famous_24.json` 191 条；`FamousIndex` 按 id 前缀分馆，`ExploreRepository.browse` 先取策展列表并 `remember` 到 `ExploreCache` 再返回，详情页不再依赖随机浏览池。Met 6 + 馆方高亮补 18、Rijks 18 + 补 6；V&A 24 含 8 件 API 补项；特列季亚科夫 23 + `TretyakovHighlights` pin = 24。
- 手动冒烟：
  - [ ] 点克利夫兰门：首屏 24 件是梵高《Adeline Ravoux》、莫奈《Water Lilies (Agapanthus)》、卡拉瓦乔《圣安德烈受难》、透纳《上下议院大火》、唐寅《华山图》等策展项，不再是 Thomas Moran / 匿名素描的随机抽样
  - [ ] 点 V&A 门：首屏 24 件全部有明确作者，后段可见 Constable、Landseer、Blake、Stubbs、Gainsborough、Reynolds、Turner、Sargent 补项
  - [ ] 点大都会门：首屏先出现 6 件本地名作（梵高两件、德加、北斋两件、韩幹），随后由馆方高亮补到 24；断网时至少保留 6 件，不空白
  - [ ] 点荷兰国立门：首屏 18 件本地名作 + 6 件馆方高亮补到 24；《倒牛奶的女仆》《夜巡》《犹太新娘》在前
  - [ ] 点特列季亚科夫门：第一张是《第聂伯河上的月夜（1882 年复作）》，其后 23 件为策展名作；下拉刷新不改变这组首屏
  - [ ] 任意馆点第一张：详情页能打开，不出现空白 / 无 id；返回后卡片仍在
  - [ ] 切馆 3 次：每个馆的 24 件不串馆；搜索框清空后仍显示当前馆的策展首屏，而不是旧随机池
  - [ ] 断网重进：已看过馆的策展首屏仍从 Room 读出；从未打开过的馆若策展资产不足（Met/Rijks）才显示较少件数，不崩溃

## 2.15.5 第聂伯河上的月夜（2026-12-01）

- **版本**：`versionCode=35` / `versionName=2.15.5`；依赖栈与 2.15.4 相同。
- **门禁**：`testDebugUnitTest` 229 tests / 0 failures / 0 errors / 0 skipped（新增 `TretyakovHighlightsTest` 3 项）；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.5-dnieper-pin-arm64.apk`，**4,467,361 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `C8270FA13BA6EED439FF41D1D9019D420CDC2A4FAE03C6FBAB07C388B71F6659`，`zipalign -c -p 4` 通过。
- 代码口径：`TretyakovHighlights.pinned` 是馆方 API id 10935 的 **1882 年复作**（104 × 143 cm，`cdn.tretyakov.ru`）；`refreshTretyakov` 用 `merge` 把它固定在第一位，搜索「第聂伯 / Dnieper / 库因吉 / Kuindzhi」时由 `matches` 强制命中，`searchTerm` 不再把这条中文查询当作“西馆不可搜汉字”丢掉。1880 年原作在俄罗斯国家博物馆，不在现有十家源内，标题必须保留「1882 年复作」，不要冒充原作。
- 手动冒烟（在 2.15.4 清单之外追加）：
  - [ ] 点特列季亚科夫门：墙上第一张是《第聂伯河上的月夜（1882 年复作）》，署名 Arkhip Kuindzhi，缩略图完整、不裁切
  - [ ] 下拉刷新 3 次：这张画仍在第一位；其余 23 张继续随机换页，不把它挤掉
  - [ ] 全馆检索输入「第聂伯」：结果出现这张复作，展签馆名是特列季亚科夫；输入「Dnieper」「库因吉」「Kuindzhi」同样命中
  - [ ] 输入「莫奈」或无关词：这张画不被强行塞进结果
  - [ ] 点进详情：高清图能加载，馆名与权利标注仍是特列季亚科夫「馆方版权 · 仅个人研习」，不出现俄罗斯国家博物馆

## 2.15.4 博物馆内容门槛（2026-12-01）

- **版本**：`versionCode=34` / `versionName=2.15.4`；依赖栈与 2.15.3 相同。
- **门禁**：`testDebugUnitTest` 226 tests / 0 failures / 0 errors / 0 skipped（`MuseumDoorsTest` 4 项）；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.4-content-floor-arm64.apk`，**4,467,365 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `5D94C619B5D0F53584BC4247D8C1FBD1CDAA4E0571C0B1FF992FF9E40CC9AAFC`，`zipalign -c -p 4` 通过。
- 代码口径：`MuseumDoors` 为十家馆各记一个当前馆藏量，`MIN_WORKS=500`；`visible` 只放出达到门槛的馆。Nationalmuseum 本地索引 187 件，是唯一低于门槛者，因此入口从十扇变九扇；`Wings.all`、`SEARCH_ALL_SOURCES` 与深链仍保留这家馆，隐藏的是入口，不是来源。栏头「N 家馆藏」由 `visible.size` 动态生成，不写死。
- 手动冒烟（在 2.15.3 清单之外追加）：
  - [ ] 冷启动进探索 tab：门排只有 9 扇，Nationalmuseum 的门不出现，栏头显示「9 家馆藏 · 左右滑动」
  - [ ] 左右滑动到最后一扇 Mia：9 扇门图完整，不因少一扇出现空洞或错位
  - [ ] 搜索 `Dahl` 或 `瑞典`：Nationalmuseum 的作品仍可出现在全馆检索结果里；清空查询后回到 9 扇门页
  - [ ] 从 Nationalmuseum 作品详情返回探索：不崩溃、不出现一张没有门的选中态；作品墙仍可显示该馆内容
  - [ ] 字体 1.5×：栏头「9 家馆藏 · 左右滑动」不换行、不压门排

## 2.15.3 探索页默认收起作品墙（2026-12-01）

- **版本**：`versionCode=33` / `versionName=2.15.3`；依赖栈与 2.15.2 相同。
- **门禁**：`testDebugUnitTest` 224 tests / 0 failures / 0 errors / 0 skipped；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.3-museum-entry-arm64.apk`，**4,467,361 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `205C42C8D5C04F26BCE9BC29C46ED04027615560651917F5A662ED27AC3B165F`，`zipalign -c -p 4` 通过。
- 代码口径：`ExploreScreen` 新增页面态 `wingOpen`，初始只由 `ExploreKey` 的 source/query/category 决定；`wingOpen=false` 时不渲染分类行、件数与作品网格，门下方只留「点一扇门，进入馆藏」。点门先置 `wingOpen=true` 再 `vm.setSource`；搜索和详情深链不受影响。
- 手动冒烟（在 2.15.2 清单之外追加）：
  - [ ] 冷启动进探索 tab：检索框下十扇门完整可见，门下方只有「点一扇门，进入馆藏」，**没有分类行、没有件数、没有一片油画墙**，也没有加载圈 / 空状态闪烁
  - [ ] 点 Getty / Mia：分类行与挂画墙在选中门下方出现，墙内只属于该馆；再点另一馆，墙不残留上一馆作品
  - [ ] 点门后按返回 / 切到今日再回探索：已展开的馆与挂画墙仍在，不退回空白门页；杀进程重进根页则回到只显示门的初始态
  - [ ] 在根页直接输入搜索：「点一扇门」与门排隐藏，结果墙出现；清空查询后门排回来，作品墙重新收起
  - [ ] 从详情页深链到 Mia：落地即展开 Mia 墙且门自动滚到 Mia；返回根页后仍保持展开
  - [ ] 根页下拉刷新：刷新指示器出现但下方不短暂闪出全部作品墙；刷新完成仍保持门页
  - [ ] 横竖屏切换 / 字体 1.5×：门排与提示句不重叠，门下方没有空白大洞或半截网格

## 2.15.2 博物馆门入口（2026-12-01）

- **版本**：`versionCode=32` / `versionName=2.15.2`；依赖栈与 2.15.1 相同。
- **门禁**：`testDebugUnitTest` 224 tests / 0 failures / 0 errors / 0 skipped（新增 `MuseumDoorsTest` 2 项）；`lintDebug` 0 error（35 warnings / 3 hints，共 38）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / 视觉验收。
- **APK**：`releases/DailyMasterpiece-v2.15.2-museum-doors-arm64.apk`，**4,467,361 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `D1F5D111650BC0781D31A7D18D37E7151AE3A44A56C9DC0E3217651EB3750792`，`zipalign -c -p 4` 通过。
- 代码口径：`MuseumRail` 用 `res/drawable-nodpi/museum_*.jpg` 直接 `painterResource`，不经 Coil / 磁盘缓存；`MuseumDoors` 按 `Wings.all` 固定十家映射，缺图 / 顺序漂移会被单测拦下；门宽 124dp、栏高 126dp、间距 9dp，图像 `ContentScale.Fit`，选中展签 `ink` 底 + `wall` 字 + 4dp `seal` 圆点，卡片无 UI 外描边。
- 手动冒烟（在 2.15.1 清单之外追加）：
  - [ ] 冷启动 / 飞行模式进探索页：搜索框下十扇门**首帧即有图**，不出现空卡或先占位后闪图；左右滑动到最远的 Mia / 特列季亚科夫，图片不重新解码闪白
  - [ ] 点第五扇 Getty、第十扇 Mia：选中门变墨色展签 + 朱红小印，挂画墙切到该馆且不残留上一馆作品；再点回克利夫兰，门与墙同步
  - [ ] 从详情页深链到非首屏馆（如 Mia）：返回探索页时 `LazyRow` 自动滚到该门，不出现选中门在屏外
  - [ ] 竖幅（V&A 广重、Rijks 维米尔）在 124dp 门里完整显示，不裁成横幅、不左右留白过大；DPM《花鸟图册》不出现双画框
  - [ ] 字体缩放 1.3× / 1.5×：馆名与作者不压图、不被截断；「特列季亚科夫画廊」仍能读全，展签高度不撑破 126dp
  - [ ] 搜索框输入关键词：十扇门整体隐藏，仅显示搜索计数与分类；清空查询后门排回来，未选门时作品墙保持收起（2.15.3 起）
  - [ ] `dumpsys meminfo`：探索页停留 1 分钟、左右滑门 20 次，PSS 不因十张 360px 门图持续上涨（十个 JPEG 合计约 268 KB，解码估算约 3.7 MB）

## 2.15.1 图片缓存与内存（2026-12-01）

- **版本**：`versionCode=31` / `versionName=2.15.1`；依赖栈与 2.15.0 相同。
- **门禁**：`testDebugUnitTest` 222 tests / 0 failures / 0 errors / 0 skipped；`lintDebug` 0 error（35 warnings / 3 hints）；`assembleRelease`（含 `lintVitalRelease`）通过；`adb devices` 仍为空，未做真机 / heap 采样。
- **APK**：`releases/DailyMasterpiece-v2.15.1-image-memory-arm64.apk`，**4,196,341 bytes**，V2 单签（SHA-256 证书 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），SHA-256 `54740A3F8C0B05BD25570483DB5116316CFC4967424F00C06EA1E5A041FF6291`。
- 代码口径：全局 Coil 内存缓存 20% / 后台 10%、BitmapFactory 并发 3、`Precision.INEXACT`；Coil 磁盘 64MB；2048px sharp 不落盘、不进内存缓存；网格真实图成功后移除 256px 封面（候选失败 / 缓存变化时恢复兜底）；小组件 `decodeSource` 采样解码并在合成后回收源图；分享卡母版流式临时文件 + 1600px 采样。
- 手动冒烟（在 2.15.0 清单之外追加）：
  - [ ] 探索页快速上下滑 20 次：不 OOM、不出现大面积空白；已加载 tile 在回滚后仍立即有图（内存缓存命中）
  - [ ] 打开一幅 640px 特展图：随包 256px 封面先出现，真实图成功后不重影、不长期多一层底图；断网重进仍显示 640px 本地文件
  - [ ] 详情页缩放到 1.5x 以上：sharp 层淡入；缩回 1x 再放大，允许短暂重取但不崩溃；杀进程重进详情，base 层仍可离线显示
  - [ ] 今日页换到前一天 / 后一天：换日不闪白，旧帧被新帧替换；按 Home 再回来不黑屏、不回到加载圈
  - [ ] 桌面 4×2 小组件：冷启动 / 换日 / 调整尺寸各一次；源图裁切正常，连续调整 5 次尺寸不 OOM；后台 `adb shell am send-trim-memory com.dailymasterpiece.app RUNNING_LOW` 后小组件仍能重绘
  - [ ] 详情页分享：断网时仍能生成无画作卡；有网时卡片宽度 1080、高度按简介动态（短简介 1920，长简介可到 2200–2500），连续分享 5 次不 OOM
  - [ ] 记录 `dumpsys meminfo com.dailymasterpiece.app` 在“首页 → 探索 → 详情缩放 → 分享”前后的 PSS；若 sharp 层常驻超过一屏预期，优先检查 2048px 是否仍被 Coil 内存缓存保留

## 2.15.0 画廊光照与预览栈落地（2026-11-30）

- **版本**：`versionCode=30` / `versionName=2.15.0`，依赖仍为 2.14.0 预览栈（AGP 9.6.0-alpha07、Kotlin 2.5.0-RC2、Navigation3 1.3.0-alpha05、Glance 1.3.0-alpha02、Compose UI/animation 1.14.0-alpha01、Material3 1.6.0-alpha01）。
- **门禁**：`testDebugUnitTest` 222 tests / 0 failures / 0 errors / 0 skipped；`lintDebug` 0 error（38 warnings / hints，均为既有规则或已确认的 API 提示）；`compileDebugAndroidTestKotlin`、`assembleRelease` 通过。
- **APK**：`releases/DailyMasterpiece-v2.15.0-gallery-arm64.apk`，**4,026,367 bytes**，V2 单签，SHA-256 `2509229AB1D9A57E5DCBB25B3551988475CF8D816E36EBE62EBFA044E88C9873`。
- 手动冒烟（在 2.14.0 清单之外追加）：
  - [ ] 首页 / 详情：画框与卡纸有从左上方来的柔和高光，画布本身没有高光或增亮；展签背景有极轻的光泽但文字不被洗白；竖画、横画、小尺寸时间线画框都不泛白
  - [ ] 首页 → 详情：画框作为整体原位置 cross-fade，画作本身不横向滑入、不放大或压扁；返回时同样在原位淡回，不出现整页横向移动
  - [ ] 探索卡片 → 探索详情：卡片画框与详情画框转场连续，不出现画作先被裁切放大再落位；若仍不自然，优先取消探索卡片的 sharedElement，只保留 cross-fade
  - [ ] 同一幅画从首页进详情：画框外沿宽度相同、画框比例相同、画作在卡纸里的尺寸相同；画作填满卡纸内容窗口，没有额外上下 / 左右留白
  - [ ] 详情页横画（如《Winding Yarn》）：画框收缩到画布比例，不再出现固定 440dp 的大块灰色底板；画框、卡纸与首页同一套，标题紧接画框下方
  - [ ] 探索详情首次打开：画框从 4:3 占位平滑收紧到真实画布比例，不出现大幅跳变；长按 / 双指缩放时画作不越出卡纸窗口
  - [ ] 详情页画作背后的墙有柔和光池（`SpotLight` + 径向渐变），但不盖住画作；光池边缘不出现生硬的圆形切边，滚动 / 缩放时高光不跳、不闪烁
  - [ ] API 32 及以下设备：光照自动退回纯色画框 / 渐变墙面，不崩溃、不出现黑块
  - [ ] 今日画框点进详情：画框应形变为详情页画作，不闪黑、不跳位；返回时反向形变；快速连点不产生两个共享元素
  - [ ] 探索卡片 / 收藏墙点进详情：同样从卡片形变到大图；没有共享元素的入口（如从搜索直接打开）正常淡入
  - [ ] 今日 ↔ 探索 ↔ 收藏 ↔ 设置切换 10 次：Tab 是 fade-through，详情推入是横向 shared-axis，返回栈不错乱
  - [ ] 探索页下拉：指示器从顶部出现、松手刷新、结果更新后收起；首次加载时不出现「整页 loading + 下拉指示器」双重转圈
  - [ ] Android 15+ 桌面小组件选择器：能看到当前画作的生成预览，不是通用占位；预览不触发网络请求
  - [ ] Android 14 及以下：小组件选择器允许显示通用预览，不崩溃
  - [ ] 开启 TalkBack，详情页从画作往下滑：焦点顺序为心形 → 下载 → 分享 → 保存，不跳到页脚
  - [ ] 手势导航 / 三键导航：内容铺到系统栏后面但不被遮挡，状态栏与导航栏图标在 Nocturne / Archive / Mineral 三套主题下都清晰
  - [ ] 深色 / 浅色主题切换：共享元素与光照不残留上一主题的颜色；系统栏图标随即变色
  - [ ] 任一失败记录机型 / 系统 / 步骤；若是预览栈问题，先回退 2.14.0 包（`67f24e7d…`）再排查


## 2.14.0 预览栈（2026-11-30，用户明确「用最新版」）

- **版本**：AGP `9.6.0-alpha07`、Kotlin `2.5.0-RC2`、KSP `2.3.14`、Navigation3 `1.3.0-alpha05`、Glance `1.3.0-alpha02`、Lifecycle `2.12.0-alpha06`、Activity `1.14.0-alpha03`、core-ktx `1.20.0-alpha01`、androidTest ext:junit `1.4.0-alpha04`、Material3 `1.6.0-alpha01`。Compose BOM 仍为最新稳定 `2026.11.01`，但 Navigation3 alpha 传递把 Compose UI / animation 解析到 `1.14.0-alpha01`；这是当前可解析到的最新组合。
- **compileSdk 37.2**：Compose 1.14 alpha 与 Navigation3 1.3 alpha 的 AAR metadata 强制要求；`compileSdkMinor = 2`，`targetSdk` 仍 35。
- **测试依赖冲突**：androidx.test 1.4 alpha 要 `concurrent-futures 1.2.0`，旧解析图锁在 1.1.0；`app/build.gradle.kts` 已用 `resolutionStrategy.force` 统一到 1.2.0，删掉会让 `generateDebugAndroidTestLintModel` 直接失败。
- **门禁**：`testDebugUnitTest` 222 tests / 0 failures / 0 errors；`lintDebug` 0 error（35 warnings / 3 hints，与 2.13.0 持平）；`compileDebugAndroidTestKotlin`、`assembleRelease` 通过。Kotlin 2.5 新增 21 条 `Unused return value of 'runCatching'` 编译提示（best-effort 清理代码），不影响构建，待后续清理。
- **APK**：`releases/DailyMasterpiece-v2.14.0-preview-arm64.apk`，`versionCode=29 versionName=2.14.0`，**3,977,211 bytes**，V2 单签，SHA-256 `67f24e7da3cca2b1ba445a2b98444f7177fce2b7f316b48d3375b4f255ff0c58`。
- 这是预览栈，不能替代 2.13.0 的稳定包；出现崩溃/视觉异常时先回退 `DailyMasterpiece-v2.13.0-stack-arm64.apk`（SHA `3c953dd9…`）。
- 手动冒烟（在 2.13.0 清单之外追加）：
  - [ ] 冷启动 3 次：Compose 1.14 alpha / Material3 1.6 alpha 下无启动崩溃、无首屏白屏超过 2s
  - [ ] 今日、探索、详情、设置、收藏五个页签来回切 10 次：无重组崩溃、无返回栈错乱
  - [ ] 首页画框、详情大图、分享成图：比例与 2.13.0 一致，无新增裁切或模糊
  - [ ] 搜索框仍能输入、清除、IME 搜索、外部回填；波浪进度仍动画，下载进度仍推进
  - [ ] 桌面 4×2 小组件：更新、点击进详情、深色/浅色主题下无裁切；预览栈下重点观察 Glance 1.3 alpha
  - [ ] 若上述任一失败，记录机型/系统/步骤并回退 2.13.0，不把预览栈当稳定包继续发

## 2.13.0 依赖栈升级（2026-11-30）

- **配置**：新增 `gradle/libs.versions.toml`，依赖全部改走 Version Catalog；AGP `9.5.1 → 9.5.3`、Gradle wrapper `9.9.1 → 9.9.3`、Compose BOM `2026.09.00 → 2026.11.01`（Compose 1.13 / Material 3 1.5）、Lifecycle `2.11.0 → 2.11.1`。Compose 1.13 的 AAR metadata 要求 `compileSdk 37.1`，因此 `compileSdk = 37` + `compileSdkMinor = 1`；`targetSdk` 仍 35，`minSdk` 仍 26。
- **新 API（不是只改版本号）**：
  - 4 处加载/下载换成 M3 Expressive 波浪进度：`Components.kt` 的 `PaintingFrame` 图片遮罩、`LoadingState`、`DownloadButton` 确定进度，以及 `ZoomableArtwork.kt` 详情页加载圈。`DownloadButton` 删掉手写 3dp 底槽 + 填充，改用 `LinearWavyProgressIndicator(progress = { ... })`。
  - 探索页 `SearchField` 从已废弃的 `BasicTextField(value, onValueChange)` 迁移到 `TextFieldState`：`rememberTextFieldState(initialText=query)`、`BasicTextField(state=...)`、`onKeyboardAction = KeyboardActionHandler { onSearch() }`、`TextFieldLineLimits.SingleLine`；`snapshotFlow` 把输入回写 ViewModel，`LaunchedEffect(query)` 处理清除/历史搜索的外部回填，光标由 `setTextAndPlaceCursorAtEnd` 放到末尾。
  - `BundledCovers` 的 `Json { ignoreUnknownKeys = true }` 提为 companion 单例，消掉 `Redundant creation of Json format` 编译警告。
- **测试**：**222 tests / 0 failures / 0 errors / 0 skipped**；`lintDebug` **0 error**（35 warnings / 3 hints，均为既有提示，无新增 API 级别告警）。
- **APK**：`versionCode=28 versionName=2.13.0`，**3,965,597 bytes**，V2 单签，SHA-256 `3c953dd921750127ab75e8de361f164b99b2854da265873584580225e9fa0198`。
- 手动冒烟：
  - [ ] 探索页搜索框：输入「莫奈」逐字出结果；键盘右下角是「搜索」，按下后收起键盘、结果不丢
  - [ ] 清除按钮：点 X 后输入框与结果同时清空，光标回到空框末尾；从详情页作者/馆名跳搜索，文字能回填到框里
  - [ ] 搜索框获得焦点后旋转屏幕 / 切后台再回来：文字、光标与结果保持一致，不闪空
  - [ ] 首页图片加载时是流动的波浪圈；详情页打开大图时同样是波浪圈，加载完不残留
  - [ ] 下载按钮：点下载后按钮下方出现横向波浪进度，进度推进平滑；完成后按钮恢复「保存」，通知/相册结果正常
  - [ ] 低端机或长列表快速滚动：波浪动画不掉帧到明显卡顿；若卡顿，记录机型与场景（必要时把动画降级为静态进度）

## 2.12.10 三处画作比例（2026-11-29）

- **症状**：首页把横画塞进 440dp 高的竖框，左右被裁掉；详情页完整显示；2.12.8 的小组件为了完整显示又留下黑边。三处看到的画作形状不一致。
- **修复**：`PaintingMount` 新增 `contentAspect`，`PaintingFrame` 在 Coil 解码成功后把画布宽高比交给画框，`PaintingMount` 改用 `aspectRatio` 收缩，不再固定 440dp 竖框；图片改为 `ContentScale.Fit`，装裱区域与画布同比例，因此既不裁切也不留边。详情页的 `ArtworkViewer` 本来就把完整画作 `Fit` 进 440dp 容器，画作比例与首页一致，保留其原有留白与心形按钮位置。
- **小组件**：`WidgetImageStore.sourceAspect` 用 `inJustDecodeBounds` 读画布比例；`ArtworkWidget` 以 `frame.height × aspect` 求照片列宽度（70% 仅作上限），`WidgetArt.photo` 由 aspect-fit 改为中心 cover。横画时照片列约 53%（4×2），竖画更窄，画作从顶到底铺满左栏，不再出现 2.12.8 的左右黑边。冷启动取图后会用新源图重新量比例再烘焙，不会先按 70% 裁一版。`WIDGET_RENDER_VERSION` 10 → 11，旧裁切全部失效。
- **测试**：**222 tests / 0 failures / 0 errors / 0 skipped**；`lintDebug` **0 error**（36 warnings / 3 hints）。全馆检索（2.12.9）代码与测试保持在包内。
- **APK**：`versionCode=27 versionName=2.12.10`，**3,895,183 bytes**，V2 单签，SHA-256 `b3f78858bb371e7862350c45a25fc753961064e7ffb338e189e708c460957686`。
- 手动冒烟：
  - [ ] 首页《快乐的一家》：画框应变成横向，左侧窗户、右侧人物与底部酒瓶都在，不再只剩中间人物
  - [ ] 同一幅画点进详情：画作与首页显示同一完整构图、同一画布比例（详情页上下可有画廊留白，但不再裁画）
  - [ ] 回桌面看 4×2 小组件：左栏被画作铺满，无左右/上下黑边；画作形状与首页、详情一致
  - [ ] 换一幅竖画（如肖像）：首页画框变高、详情画作变高，小组件照片列变窄、画作仍完整铺满左栏，右侧展签自动加宽
  - [ ] 调整小组件尺寸：按新尺寸重新量比例与烘焙，不拉伸、不再出现黑边
  - [ ] 飞行模式杀进程重开：三处仍显示已缓存的同一幅画，比例不回退

## 2.12.9 全馆检索（2026-11-28）

- **症状**：探索页顶部有十家博物馆 chip，但搜索框只查当前选中的那一家；用户搜「莫奈」时，只有当前馆的结果，其他馆即使有藏品也不出现。
- **修复**：`ExploreRepository.searchAll` 并发检索 `SEARCH_ALL_SOURCES`（与 `Wings.all` 十家博物馆一一对应），不再按当前 chip 过滤；`searchAll` 是 `Flow`，每家馆返回就发一版结果，本地 NGA / 瑞典国立索引和单请求馆先上墙，慢的 Met / Getty 不阻塞。结果按馆轮流交错，避免前十张全来自同一馆。搜索期间 `ExploreScreen` 隐藏 chip 并显示「全馆检索 · 十家博物馆」，清除查询后恢复当前馆浏览池与分类筛选。
- **离线边界**：全馆检索不再把「无查询缓存」的馆退化成整墙浏览池；离线时只读各馆 `source:query` 缓存，避免任意关键词都冒出几百件无关作品。单个馆超过 15s 未返回按失败处理，其他馆照常出结果。
- **测试**：`ExploreRepositoryTest` 新增 `searchAllQueriesEveryMuseumNotJustOneWing`（Cleveland + V&A 同时命中、`SEARCH_ALL_SOURCES` 与 `Wings.all` 逐项相等）；`ExploreViewModelTest` 改为断言选中克利夫兰时搜 `monet` 已同时出现 V&A 作品。**222 tests / 0 failures / 0 errors / 0 skipped**。
- **APK**：`versionCode=26 versionName=2.12.9`，**3,895,187 bytes**，V2 单签，SHA-256 `7dd5bb9921a91fecb8efb2988eee3265e8f80595d860bc879b909cd4547f779a`。
- 手动冒烟：
  - [ ] 停在克利夫兰 chip，搜 `monet`：结果应包含 V&A / 大都会等其他馆的作品，不再只有克利夫兰
  - [ ] 搜索时馆 chip 消失，出现「全馆检索 · 十家博物馆」；清空搜索后 chip 与分类恢复
  - [ ] 弱网下搜索：先返回的馆先显示，加载中的数量行不闪「0 件」；最终结果里能看到多个馆
  - [ ] 飞行模式下搜一个从未搜过的词：应为空或只显示已缓存过的查询结果，不能冒出整墙浏览作品
  - [ ] 详情页点作者/馆藏跳搜索：仍进入全馆检索，不因原馆 chip 被限制

## 2.12.8 小组件按比例缩放（2026-11-28）

- **症状**：2.12.7 装好后桌面小组件左侧仍是全黑；同时首页画框把画裁成竖向，详情是完整横向，小组件又按自己的面板中心裁切，三处比例不一致。
- **修复**：`WidgetArt.photo` 改为 aspect-fit（按原比例完整缩放），多余部分用画廊黑填充，不再裁掉画的两侧；`WidgetImageStore` 继续优先把 `DailyImageCache` 的 960px 首页画作复制成小组件源图。`ArtworkWidget` 现在**先解码本地**，解码失败才调用 `fetchForRender` 再解码一次——源图损坏或过期时，不会因为 `hasSource` 为真而跳过取图、永远停在占位框。`WIDGET_RENDER_VERSION` 从 9 升到 10，旧裁切全部失效。
- **缓存边界**：小组件只保留当前画的源图与当前尺寸裁切；源图与裁切都在 `noBackupFilesDir/widget`，清除应用数据才会删除。
- **测试**：**220 tests / 0 failures / 0 errors / 0 skipped**；`lintDebug` **0 error**（36 warnings / 3 hints）。
- **APK**：`versionCode=25 versionName=2.12.8`，**3,878,803 bytes**，V2 单签，SHA-256 `cbd600864ae6a7dd2c35bf4305541dfc9e0e17985e3c5e9f2cf8fef2bcf4daf5`。
- 手动冒烟：
  - [ ] 打开今日页确认画作完整加载，再回桌面：小组件左侧应出现同一幅画，且画面比例与缓存首页图一致（不应被左右裁掉）
  - [ ] 小组件面板中画面完整、黑边只在必要的一侧或上下留白，不拉伸、不变形
  - [ ] 开飞行模式 → 杀进程重开：小组件仍显示同一幅画，不回到占位框
  - [ ] 清除应用数据后飞行模式冷启动：允许占位；恢复网络并打开今日页后，小组件应自动补图
  - [ ] 调整小组件尺寸：重新按比例缩放，不出现横向拉伸

## 2.12.7 小组件离线缓存（2026-11-28）

- **症状**：手机断网后桌面小组件也只剩占位框。小组件本来有源图缓存，但落在 `cacheDir/widget`，系统存储紧张时会先清 `cacheDir`；而且它和今日页各下一份图，今日页已经有的 960px 文件小组件用不上。
- **修复**：`WidgetImageStore` 的源图与 `ArtworkWidget` 的裁切从 `cacheDir/widget` 迁到 `noBackupFilesDir/widget`，属于应用私有持久目录；渲染前先查 `DailyImageCache` 的 960px 文件（`noBackupFilesDir/daily/v1`），命中就复制成小组件源图，**不联网、不重复请求馆方 CDN**；本地没有时才走原来的 800 / 640 / 400 候选链。`WIDGET_RENDER_VERSION` 从 8 升到 9，旧裁切和旧源图不会被误用。
- **缓存边界**：小组件只保留当前画作的源图与当前尺寸裁切，`pruneOthers` 按画作清理；`noBackupFilesDir` 不参与系统“清缓存”，要清只能卸载或清除应用数据。首次安装、刚清应用数据、从未连 Wi-Fi 时仍需一次联网。
- **测试**：**220 tests / 0 failures / 0 errors / 0 skipped**；`lintDebug` **0 error**（36 warnings / 3 hints）。
- **APK**：`versionCode=24 versionName=2.12.7`，**3,878,803 bytes**，V2 单签，SHA-256 `5272adde19107703852a180c7e3dea5265676e360198811d85166ee7344ece93`。
- 手动冒烟：
  - [ ] Wi-Fi 下打开 App 并让今日页画作加载完成；确认 `no_backup/widget/` 出现 `src_<id>_v9.img` 或裁切文件
  - [ ] 返回桌面确认小组件已显示今日画作 → 开飞行模式 → 杀进程重开：小组件仍显示同一幅画，不是占位框
  - [ ] 只用移动数据冷启动：小组件不应产生额外批量下载；已有 `no_backup/daily/v1` 文件时应直接显示
  - [ ] 清除应用数据后飞行模式冷启动：允许占位，但不能崩溃或卡死；恢复 Wi-Fi 后今日页与小组件都自动补图
  - [ ] 调整小组件尺寸：裁切应重烘焙，源图不重复下载

## 2.12.6 每日画作离线缓存（2026-11-28）

- **症状**：手机断网后今日页、时间线都只剩空框；同一幅画每次进入都重新请求馆方 CDN。Coil 的默认磁盘缓存只在成功请求后写入，且部分馆方响应带 `no-store`，所以不能作为离线底。
- **修复**：新增 `DailyImageCache`，把 365 幅每日画作按 960px 落盘到 `noBackupFilesDir/daily/v1`，单张上限 4 MB；`TodayScreen` 的 `PaintingFrame` 先读本地文件，读不到才走原候选链。`DailyApp` 在 seed 导入后用共享 OkHttp 预热：今日 / 昨日 / 明日优先，其余全年排队；只在非计费网络执行，移动数据只记住计划，Wi-Fi 出现后自动续传。
- **缓存边界**：140 MB / 400 文件封顶，按最近使用淘汰；查看大图、下载原图不写入这份缓存。首次安装、清除应用数据或从未连过 Wi-Fi 时仍需一次联网。
- **测试**：**220 tests / 0 failures / 0 errors / 0 skipped**（新增 `DailyImageCacheTest` 3 项：密钥稳定、metered 暂停/Wi-Fi 续传、缓存文件优先）；`lintDebug` **0 error**（36 warnings / 3 hints）。
- **APK**：`versionCode=23 versionName=2.12.6`，**3,878,803 bytes**，V2 单签，SHA-256 `d02ba0ef1d2d9f3fd77be20ab67ca6ea1354e711d6605015371d63661ac501ac`。
- 手动冒烟：
  - [ ] 联网并连 Wi-Fi 打开 App，等 1–2 分钟；通过 Device Explorer 确认 `no_backup/daily/v1` 有文件（或看 logcat 无 `daily image warm-up skipped`）
  - [ ] 看当天画作 → 打开飞行模式 → 杀进程重开：今日页仍显示同一幅画，时间线最近几天也能打开
  - [ ] 清除应用数据后飞行模式冷启动：允许空框，但不能崩溃或卡死；恢复 Wi-Fi 后自动补缓存
  - [ ] 移动数据下冷启动：不产生 365 张批量下载；连 Wi-Fi 后开始续传
  - [ ] 查看大图 / 保存原图仍能联网取高分辨率，不依赖 960px 缓存

## 2.12.5 探索页馆源重排（2026-11-28）

- **症状**：探索页有三个 chip 打开是空房或破图；用户要求撤掉不能接入的馆，再补新馆。
- **实测**：Yale Lux 返回 `202 + x-amzn-waf-action: challenge`；SMK 的 `iip.smk.dk` / `iip-thumb.smk.dk` 均 30s 无响应；Smithsonian `ids.si.edu` 的 800px 图要 30s。Met 的 v1.1 检索、对象与 `collectionapi.../iiif/{id}/main-image` 均 200；Nationalmuseum 对象页与 IIIF `!800,800` 200（`full/full` 上限 1000px）。
- **修复**：撤下 Yale / SMK / Smithsonian 三个 chip；重新挂载大都会；新增瑞典国立 187 幅随包 PD 油画索引（`NationalmuseumIndex` + `nationalmuseum_paintings.json`，本地检索）；探索页恢复 10 个展厅。特展 `northern-detail` 移除 6 件失效 SMK，29 → 23 件；全年 598 → 592 件；README / NOTICE / `LegalScreen` 同步逐馆归因。
- **测试**：**217 tests / 0 failures / 0 errors / 0 skipped**；`lintDebug` **0 error**（36 warnings / 3 hints）；release APK **3,878,803 bytes**，`versionCode=22 versionName=2.12.5`，V2 单签，SHA-256 `0330b1f8…ad311c2`。
- 手动冒烟（逐项）：
  - [ ] 探索页 chips 正好 10 个：克利夫兰 / V&A / 荷兰国立 / 盖蒂 / 大都会 / 特列季亚科夫 / 故宫 / 国家美术馆 / 瑞典国立 / 明尼阿波利斯；无 SMK / Yale / 史密森尼
  - [ ] 大都会 chip 能加载，作品图片走 `collectionapi.metmuseum.org/api/collection/v1/iiif/{id}/main-image`；瑞典国立 chip 能浏览与检索，图片出 800px
  - [ ] 北方文艺复兴特展 23 件，无 `iip.smk.dk` 破图；其余 11 展无 `smk-` / `yale-` / `si-` 作品
  - [ ] 设置 → 许可 · 归因：11 家馆，含瑞典国立、无 Yale / SI；Met 行写「每日 6 件 + 探索页展厅」
  - [ ] 已知：每日 25 件 SMK 仍在轮播，图片域失效，待内容轮换替换（不在本轮范围）

## 2.12.4 探索页搜索、馆名与许可数字（2026-11-28）

- **症状**：① 在展厅里搜一个不存在的词，网格却出现一页与关键词无关的画，顶栏还写「离线 · 24 件」；② 带着搜索词切到另一个展厅，再清空搜索，新展厅名下露出上一馆的画；③ 搜「莫奈」/「梵高」这类中文名，要么空、要么只命中一幅描述里顺带提到该词的无关中国山水；④ 从特展点开一幅 NGA（`ngaidx-`）作品，馆藏信息写「克利夫兰艺术博物馆」；⑤ 日详情徽标在 NGA / SMK / 故宫的日子显示 `OPEN ACCESS`；⑥ 故宫、特列季亚科夫、Getty 的作品都顶着「开放数据 · 公共领域」；⑦ 设置 → 关于 → 数据集仍写 NGA 210 条、Getty 18 条、V&A 5 条、封面 798 KB，与当前 365 件（157 / 26 / 9、43 张约 0.8 MB）不符。
- **根因**：① `search()` 对除 Rijks/NGA/SI/Tretyakov 以外的馆，在**干净空结果**时仍用浏览缓存兜底并置 `degraded=true`，把「没搜到」伪装成「离线浏览」；② `setSource` 只在 query 为空时 `loadBrowse`，带查询切馆时 `all` 保留旧馆；③ 西方馆只索引拉丁名，Cleveland 的自由文本 `q=莫奈` 会命中描述里提到 Monet 的中国画；④ `ExploreDetailScreen` 自建前缀表没有 `ngaidx`，落到 `else` 克利夫兰；⑤ `institutionShortName` 只有八个分支；⑥ 详情页把权利行写死；⑦ 2.10–2.12 换片后，许可页的 322 条分布仍是旧 385 件数据的 NGA 210 / Getty 18 / V&A 5，NOTICE 的每日轮播表也停在旧版（合计 385），封面体积仍写 798 KB。
- **修复**：`ExploreRepository.search` 干净空结果直接 `ExploreResult(emptyList())`，只有异常才回退缓存；`ExploreViewModel.switchWing` 无条件清 `all` 并 `loadBrowse`，浏览/搜索两个独立 loading + 序号防串；`ArtistAliases` 在请求前把常见中文译名换成馆方英文名（故宫原样、纯中文无别名直接空结果、缓存 key 用原文）；新增 `domain/Museums.kt` 统一馆名 / 徽标 / 权利 / id 前缀（含 `ngaidx`，未知前缀报「开放馆藏」），详情页与 `institutionShortName` 改为调用它；`exhibitionCredit` 对含故宫/特列季亚科夫的特展把「开放馆藏」降为「馆藏」；许可页数字按 `scripts/artwork_history.json` 重算（322 条改写 / 43 条原创，逐馆 157 / 89 / 26 / 25 / 10 / 9 / 6），NOTICE 来源表补齐 SMK、荷兰国立与特列季亚科夫，封面改「约 0.8 MB」。
- **测试**：单测 **207 / 0 failures / 0 errors / 0 skipped**（新增 `MuseumsTest` 7、`ArtistAliasesTest` 5、`ExploreViewModelTest` 2、`SeedProvenanceTest` 2，`ExploreRepositoryTest` 净增 3）。`SeedProvenanceTest` 要求 `artwork_history.json` 的 322 个 id 全在 seed 中、43 件无史、逐馆 157 / 89 / 26 / 25 / 10 / 9 / 6；以后重剪数据集若忘了改许可页会直接红。
- 包：`releases/DailyMasterpiece-v2.12.4-explore-fixes-arm64.apk`，3,887,945 bytes，`versionCode=21 versionName=2.12.4`，V2 单签，SHA-256 `5681a355…32d97b`。
- 手动冒烟（逐项）：
  - [ ] 克利夫兰搜「zzz」：只显示「没有找到「zzz」」，不再出现无关画作或「离线 · 24 件」
  - [ ] 在克利夫兰搜「莫奈」，切到 V&A，再点清空：V&A 名下只出现 V&A 的作品；切回克利夫兰也应是克利夫兰
  - [ ] 克利夫兰搜「莫奈」：出现莫奈相关作品，而不是一幅描述里提到 Monet 的中国山水；搜「山水」给空结果
  - [ ] 故宫搜「江山」仍按中文命中（不能被别名层改写成英文）
  - [ ] 打开任一 `ngaidx-` 特展作品：馆藏信息是「华盛顿国家美术馆」，不是克利夫兰
  - [ ] 轮到 NGA / SMK / 故宫的日子：日详情画框右上徽标为 `NATIONAL GALLERY` / `SMK` / `PALACE MUSEUM`
  - [ ] 打开 Getty 作品：权利行「CC BY 4.0 · 需署名」；故宫 / 特列季亚科夫：「馆方版权 · 仅个人研习」
  - [ ] 设置 → 关于 → 数据集：322 条改写 / 43 条原创，逐馆 157 / 89 / 26 / 25 / 10 / 9 / 6；封面写「约 0.8 MB」，不再出现 210 / 18 / 5 / 798 KB
  - [ ] 点开「东亚线条」或「现实主义」特展：墙签不再写「N 家开放馆藏」
  - [ ] 时间线回到昨天查看旧画：小组件仍显示今天的画（2.12.3 回归项）


- **症状**：打开 App，今日页已经挂上当天的画，桌面小组件却还要几分钟才从占位变成画作。
- **根因**：墙上的画（Coil，1080px）与面板的源图（`WidgetImageStore`，800px）是两条独立下载。面板那条在 Rijks 这类「每种尺寸都要重渲 14 645px 母版」的馆上，800 / 640 / 400 每个候选只分到约 6.6 秒（inline 总预算 20 秒），冷缓存 2.6–7.7 秒的 800px 经常让整段预算落空；`ensure` 失败后渲染兜底又被 `RETRY_GAP_MS`（60 秒）压住，worker 接着从 30 秒退避重来——App 里画画已经在了，桌面还空着。
- **修复**：`PaintingFrame.onLoaded`（`Components.kt`）只在今日画作时，把 Coil 已解码的 Bitmap 交给 `WidgetSchedule.onTodayPaintingLoaded`：`resolveTodaySnapshot` 核对 `painting_id`（回溯日与跨零点串画被挡掉）→ `WidgetImageStore.storeFromApp` 等比缩放（≤1200px）并按 JPEG 90 写 `src_<id>_v8.img` → 立即 `updateAll`。这是第四条取图路，也是最快的一条：不联网、不改 `WidgetSnapshot`、不占 `next_` 预热。
- **测试**：`testDebugUnitTest` / `lintDebug` / `assembleRelease`，见下方「自动化状态」。
- 包：`releases/DailyMasterpiece-v2.12.3-widget-handover-arm64.apk`，3,887,944 bytes，`versionCode=20 versionName=2.12.3`，V2 单签，SHA-256 `4ae28c70…456869`。
- 手动冒烟（逐项）：
  - [ ] 轮到 Rijks 的日子（本轮 11-28《快乐的一家》）：打开 App，今日页出画后数秒内小组件应换成同一幅，不必等 worker 的退避
  - [ ] `cacheDir/widget/` 出现 `src_<id>_v8.img`（约 150–400KB）；`next_*` 预热文件仍在
  - [ ] 时间线回到昨天查看旧画：小组件仍显示今天的画，不被旧画覆盖
  - [ ] 无网络时打开 App：今日页提示「图像暂时无法载入」，小组件占位状态行给出原因

## 2.12.2 小组件取图不再被慢馆拖死（2026-11-27）

- **症状**：小组件有时整块停在占位（取图超时/失败），有时要等很久才出现画；换片后轮到 Rijks、特列季亚科夫的日子更明显。
- **根因**：
  - 渲染兜底只有 5 秒（`RENDER_FETCH_BUDGET_MS`），而候选链的第一个 800px 请求会拿走整段预算。Rijks 的 `iiif.micr.io` 在冷缓存下把 14645px 母版缩到 800 需要 **2.6–7.7 秒**（本次实测 10 个 code：1.26 / 1.64 / 2.02 / 2.62 / 2.74 / 3.59 / 4.31 / 5.70 / 7.51 / 7.75 s），第一个候选超时后预算已见底，640/400 兜底从未被尝试。
  - 候选链里还放着存量的 `full/max` 母版（Rijks 种子 URL 就是 max），一旦它比 800 先答完，会下载几十 MB。
  - 特列季亚科夫种子存的是 `big`（2048px、270–450KB），而同一目录有 `thumb/<name>_x2.jpg`（约 35KB、1–2 秒）；widget 只知道 big。
  - `WidgetSnapshot.read` 用 `id <= 0` 当缺失哨兵，但数据集 id 是 0..364：轮到第 0 幅那天，每次渲染都会判快照无效并重解析。
- **修复**：
  - `CommonsImage.widgetCandidates`：IIIF 依次 **800 / 640 / 400**，删掉 `full/max` 母版候选；`cdn.tretyakov.ru` 先 `thumb/<name>_x2.jpg` 再 big。
  - `WidgetImageStore.ensure` / `prewarm`：候选预算**均分**（`remaining / slotsLeft`），最后一个候选拿剩余全部；worker 90 秒下每候选 30 秒，渲染 5 秒下每候选约 1.67 秒。
  - `WidgetSnapshot.read` 缺失哨兵改 **-1**，`id = 0` 合法。
- **测试**：`CommonsImageTest` 更新 3 项（NGA 1000 档候选为 1000/640/500、800 档为 800/640/400、Tretyakov thumb 优先且不重复 `/thumb/`）；单测 **188 / 0 failures / 0 errors / 0 skipped**。
- 包：`releases/DailyMasterpiece-v2.12.2-widget-fetch-arm64.apk`，3,887,944 bytes，`versionCode=19 versionName=2.12.2`，V2 单签，SHA-256 `b13803f0…4add208`。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.12.1 → 2.12.2：当天轮到 Getty/Rijks 时，打开 App 后 20 秒内小组件应出画（先出 640/400 也算成功，worker 会补 800）
  - [ ] 轮到 Rijks 的那天（本轮为 11-28《快乐的一家》）：`iiif.micr.io` 800px 冷请求 2–8 秒，小组件不再整块空白；占位状态行不应长期停在「取图超时」
  - [ ] 轮到特列季亚科夫的那天：先请求 `thumb/<name>_x2.jpg`（约 35KB），小组件应快速出画，而不是等 300KB+ 的 big
  - [ ] 第 0 幅那天（issue 1 / 2027-01-01）：不出现「每次启动都重解析」；`painting_id=0` 能正常缓存与渲染
  - [ ] 装包后不打开 App，仅等启动器 tick：也应能在 worker 完成后出画；不必手动移除/重加小组件

## 2.12.1 小组件快照按数据集失效（2026-11-27）

- **症状**：装上 2.12 后当天，小组件仍显示换片前的画，App 里「今天」已经是新数据集的那一件。
- **根因**：`WidgetSnapshot` 的有效性只比 `dayEpoch`。2.12 换进 40 件后，同一个 epochDay 在新数据集里解析到另一幅画；面板拿着旧 `painting_id`，盘上又有旧 `src_`，`refreshIfStale` 因此判「当日已就绪」，一整天既不重解析也不重绘。
- **修复**：快照新增 `datasetStamp = "${BuildConfig.VERSION_CODE}:${SeedImporter.importedDigest(context)}"`。`resolveTodaySnapshot` 的缓存命中、`refreshIfStale` 的就绪判定、`prewarmNext` / `prewarmIfNeeded` 的预热判定全部改为 `widgetPickIsFresh` / `widgetPrewarmIsFresh`（日期 **且** 数据集戳都相等）。戳不匹配 → 重新解析（必要时顺带导入种子）→ 重取新图 → 重绘；新图落盘后 `pruneOthers` 清掉旧 `src_`。
- **迁移**：旧安装的快照没有 `datasetStamp`（读到空串），升级后首次解析即视为失效，自动重写一次，无破坏性操作。
- **测试**：新增 `WidgetSnapshotTest` 5 项（同日同数据集新鲜、同日换数据集失效、跨日失效、预热明天有效、预热跨数据集失效），单测 **187 / 0 failures / 0 errors / 0 skipped**。
- 包：`releases/DailyMasterpiece-v2.12.1-widget-stamp-arm64.apk`，3,887,940 bytes，`versionCode=18 versionName=2.12.1`，V2 单签，SHA-256 `0e48b62c…c6b724`。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.12 → 2.12.1：**不打开 App**，等一次启动器 tick（`updatePeriodMillis` 30 分钟）或手动放一次小组件，面板应换成新数据集里今天的画，展签标题/画家/馆名同步换
  - [ ] 或打开 App：`onResume` 的 `refreshIfStale` 应立即判失效并触发 `refreshInline`，几秒内换成今天的画（不是旧画，也不是占位）
  - [ ] 新画与 App 今日页一致；旧画的 `src_*` 在下载完成后被清理，缓存目录里只剩新 `src_` 与 `next_`
  - [ ] 当晚 20:00 后预热的是新数据集的明天，`prewarm_stamp` 与 `dataset_stamp` 一致；零点不出现「昨天的画」
  - [ ] 覆盖安装不清库：收藏、时间线历史、设置、主题、推送时间都保持

## 2.12 数据集五批换片（2026-11-27）

- **内容**：P1 路线图五批全部换入，只换不扩容——12 件 SMK（本茨、扎尔特曼三件、安切尔夫妇三件、达尔斯高、维尔梅伦、斯科夫高）、8 件 Getty 油画（伦勃朗《劫掠欧罗巴》、鲁本斯《卡吕冬的野猪狩猎》、马奈《春天》等）、4 件 V&A 油画（罗塞蒂《白日梦》、兰西尔《老牧羊人的首席哀悼者》、博宁顿《莫拉尔广场》、康斯特布尔《水闸》）、6 件特列季亚科夫（列宾《不期而至》、克拉姆斯柯依《无名女郎》、苏里科夫《女贵族莫洛佐娃》、瓦斯涅佐夫《三勇士》、弗鲁贝尔《天鹅公主》、库斯托季耶夫《莫斯科的食肆》）、10 件荷兰国立（伦勃朗《夜巡》《犹太新娘》、维米尔《倒牛奶的女仆》《代尔夫特小街》、哈尔斯《快乐的酒徒》、斯蒂恩《快乐的一家》、雷斯达尔《有瀑布的风景》、阿弗坎普《冬季滑冰》、特博尔赫《求爱对话》、范·德·维尔德《炮击》）。
- **分布**：365 件 / 9 馆 / 296 画家 / 24 流派。NGA 157、克利夫兰 95、Getty 26、SMK 25、特列季亚科夫 23、荷兰国立 16、V&A 12、Met 6、故宫 5；NGA 占比 54% → **43.0%**，前二 69.0%。「1870–1905 的丹麦」从 `丹麦黄金时代` 拆出独立块 `丹麦现实主义`（9 件）。
- **工具链**：新增唯一入口 `scripts/seed.mjs`（`build` / `verify` / `rebalance` / `add <batch>` / `batches` / `new <batch>`，只转调不复制逻辑）；换片由通用引擎 `scripts/apply_swaps.mjs` 执行，批次在 `scripts/swaps/p1-*.mjs`；17 个一次性脚本 `git mv` 到 `scripts/archive/`，探测脚本移到 `scripts/probes/`。引擎新增 `Content-Range` 总字节解析——此前特列季亚科夫 CDN 老实回 `206 bytes=0-1023/425614`，被误判为「只有 1024B」整批中止。
- **DB**：本版无 schema 变更（仍 `2.json`），覆盖升级不迁移、不清库。
- 包：`releases/DailyMasterpiece-v2.12-museums-arm64.apk`，3,887,936 bytes，`versionCode=17 versionName=2.12`，V2 单签，SHA-256 `c17cb51f…13e993c`；APK 内 `assets/seed_paintings.json` 解包核对为 365 件 / 9 馆 / 296 画家 / 24 流派（431,753 bytes）。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.11 → 2.12：时间线与收藏**一条都不少**（无 DB 迁移）；设置、主题、推送时间、小组件尺寸保持
  - [ ] 首启有一次重导入（seed 的 SHA-256 变了），约 0.3–0.5s；**今天这幅画会换成新顺序里的那一件**（放映顺序是数据集的函数），这是预期
  - [ ] 若收藏过被换掉的旧画：收藏横条里那一张自动隐藏、计数相应减少，库里的行仍在（数据集回滚会复活）
  - [ ] 轮到荷兰国立那天：小组件能取到 `iiif.micr.io` 的 800px 源图并落盘；《夜巡》这种超宽构图在 7:3 版式里裁切正常，展签不压字
  - [ ] 轮到特列季亚科夫那天：`pictureBig` 为 JPEG 的六件均能显示；详情页点「下载原图」得到母版而不是 800px 预览
  - [ ] 探索页九个馆仍能进入，馆内列表分页/图片无新增 403（Rijks 走 Linked Art + IIIF，V&A 走 framemark）

## 2.11 收藏（2026-11-27）

- `favorites` 表：`paintingId` 主键 + `savedAt`；数据库 **v1 → v2**，`MIGRATION_1_2` 只建这一张表，history / explore_cache / paintings 全部原样保留（没有 `fallbackToDestructiveMigration`，升级不清库）。
- 详情页画框右上角 38dp 圆盘：`FavoriteBorder` / `Favorite` 二态，墨色 ↔ 强调金；状态从 `FavoritesRepository.isSaved` 读，写失败时心停在原地，不做乐观翻转。
- 时间线顶部「收藏 · N」横条：78dp 装裱小样 + 一行标题 + 一行画家，`LazyRow` 横向滚动；`dao.observe()` 是活流，取消收藏后立刻消失（详情页在另一个页签的返回栈上，不能等页面重建）。
- 点收藏条 → `popToRoot(todayStack)` 后 push `ArtworkDetailKey` 并切到今日页签，返回键回到今天的画，不回时间线。
- 被再平衡删掉的画：`observe()` 查不到就隐藏、不删行（数据集回滚时收藏自动复活）。
- 包：`releases/DailyMasterpiece-v2.11-favorites-arm64.apk`，3,875,420 bytes，`versionCode=16 versionName=2.11`，V2 单签，SHA-256 `16d345c6…4728e38`。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.10 → 2.11：时间线里的历史**一条都不少**（v2 迁移只加表）；设置、主题、推送时间保持
  - [ ] 详情页点心：变成实心金、再点回空心；杀掉进程重进，状态与上次一致（读的是库）
  - [ ] 收藏 3 幅后进时间线：顶部出现「收藏 · 3」，按收藏时间**倒序**，点第一张进详情
  - [ ] 在详情页取消收藏，返回时间线：那一张立刻消失、计数减一，无需下拉刷新
  - [ ] 收藏横条滑到最右不卡顿（每张 78dp、只解码 200px 档，`CommonsImage.sizedUrl`）
  - [ ] 收藏数为 0 时整块不出现（不是空标签、不是空白占位）

## 2.10 数据集再平衡 + 构建提速（2026-11-27）

- **构建**：`gradle.properties` 开配置缓存（`org.gradle.configuration-cache=true`）、构建缓存、`parallel`，并把 Gradle 堆 2G→4G、Kotlin daemon 3G。`:app:help`（只配置不编译）**41s → 24s（存缓存）→ 13s（复用）**，固定开机费降到 1/3。`-q` 下单测执行 **3.9s**（178 项）。
- **来源再平衡**：`scripts/rebalance_seed.mjs` 做等量替换，13 个「同一画家在 NGA 还有第二件」的冗余槽换成丹麦国立美术馆（SMK）公有领域油画：布洛赫《罗马小酒馆》、埃克斯伯格《亚速号》《画室里的尤利乌斯》、克布克《花园门》《苏珊娜肖像》、马斯特兰德《瑙西卡》、埃克斯纳《一封电报》《人体教室》、L.A. 林《梅尔比教堂·夏夜》、克罗耶《二重奏》《室内》、哈默斯霍伊《艾达与茶杯》《客厅的傍晚》。**365 与配诗句数不变**，机构 8→9，NGA 210→197。
- 写盘前的 6 类不变量：365 件、id 连续、URL 唯一、描述唯一、描述 ≥90 字且含 `\n\n`、被删画家仍在别处；每张图先 `GET` + 前 3 字节 JPEG 魔数校验才落盘。
- 新片用 `丹麦黄金时代`（5 件）与 `拉斐尔前派与学院派`（并入 1 件）两个块名，流派块 22→23；`verify_all.mjs --fast` 实测 9 馆各抽 2 张全部可达（故宫 0.23s，V&A 1.9s）。
- 包：`releases/DailyMasterpiece-v2.10-smk-arm64.apk`，3,859,040 bytes，`versionCode=15 versionName=2.10`，V2 单签，SHA-256 `c7b609d5…ecbb81`；APK 内 `seed_paintings.json` 解包核对为 365 件 / 9 馆 / SMK 13 件。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.9.1 → 2.10：首启有一次重导入（`SeedImporter` 的 SHA-256 变了），约 0.3–0.5s；**今天这幅画会换成新顺序里的那一件**（数据集变了，放映顺序就是数据集的函数），这是预期
  - [ ] 轮到 SMK 的那天：小组件 800px 源图 276–481KB（比 NGA 的 166KB 重），仍应在 20s 预算内落盘；占位状态行不应出现
  - [ ] 详情页对 SMK 作品：画家 / 年代（如 1843–1844）/ 馆藏号 KMS6827 齐全，解读两段且第二段讲画面而非编造递藏
  - [ ] 时间线里往回翻 13 天：原来那些 NGA 作品应已被 SMK 替换，且没有一天空白
  - [ ] 探索页 SMK 展厅仍可用（SMK 同时是日推来源与展厅来源，别把两处搞混）

## 2.9.1 画作 7 : 展签 3，砖墙改黑砖（2026-11-26）

- `PHOTO_WEIGHT_NUM/DEN = 7/10`：4×2 下照片约 748 / 1068 px（原来一半），砖墙约 320 px。照片面板变宽后 4096×2531 的 NGA 图几乎不裁，涨到 800px 源图正好。
- 展签文字列因此只剩约 88dp，横向内边距从 14 / 12 收到 **12 / 10**；标题仍靠 9sp 下限 + 四行预算顶住，`WidgetType.fit` 的 `maxHeightPx` 校验不变。
- `WidgetArt.wall` 换黑砖：砖 17–25 灰阶、砂浆 `#07080A`、顶光改中性白 `0x14FFFFFF`。旧的 `0x24FFF3DE` 暖米色径向光是「棕木头」观感的来源，已删除。
- `WidgetArt.placeholder` 同步换 `#1C1C1E → #0B0B0D` 冷黑渐变（金线内框保留），避免棕色占位挨着黑墙像「坏了」。
- `WIDGET_RENDER_VERSION` → **8**：旧 v7 裁切与源图作废，升级首帧会重新取图（三条通道都在，最坏情况只多一次 800px 下载）。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.9 → 2.9.1：首帧先占位（`src_*_v8` 还没落盘，左下角「取图中…」），随后出画；只有一次重新下载
  - [ ] 4×2 面板量一下：照片宽度 / 总宽度应在 0.68–0.72（`SizeMode.Exact` 取的是启动器给的真实像素）
  - [ ] 砖墙在日光下是**中性黑**，不偏棕/橄榄；砂浆线可见但不成格子状
  - [ ] 长标题日（如 "Wheat Field with Cypresses"）在 88dp 列内不出现省略号；若出现，先查 `scaledDensity` 与 `MEASURE_SLACK`，不要直接把字号下限调小
  - [ ] 断网放置：占位是冷黑面板 + 金线，与右侧黑砖同一色系，状态行「无网络 · 待联网」可读

## 2.9 取图三通道与占位回执（2026-11-26）
反复出现的「小组件只显示深棕占位 + 文字」是一个取图从未落盘的症状：文字由渲染路径自己 `resolveTodaySnapshot` 写好，所以日期与展签永远是对的，而源图只在三条后台路径里取，任一条没跑成都只剩占位。2.9 把取图拆成三条互不依赖的通道，并让占位图自己说明原因。

- ① `WidgetUpdateWorker`：先 `WidgetImageStore.ensure`（90 秒预算）再 `updateAll`，仍是主路径；② `WidgetSchedule.refreshInline`：`MainActivity.onResume` → `refreshIfStale` 判为未就绪时，在 App 自己的协程里取（20 秒预算），不受 Doze / 厂商冻结 / 广播 10 秒上限影响；③ `provideGlance` 在**磁盘无源图时**做 5 秒有界兜底（`renderClient` 3 秒超时），因为渲染是启动器必然会调的路径。三者共用一把 `Mutex` + 60 秒 `RETRY_GAP_MS`。
- 源图宽度改 800px（`SOURCE_PX`）；下载前用 `BitmapFactory` 只读 bounds 校验正文确实是图片，200 + HTML 的门户页/挑战页不入缓存；IIIF 候选链依次 800 / 原 URL / 400。
- 源图缺失时占位左下角打印 `WidgetCopy.fetchStatus`：`取图中…` / `无网络 · 待联网` / `取图超时 · 21:44` / `取图失败 403 · 21:44` / `图片无法解码 · 21:44`；状态存 `widget_fetch` prefs（`state/detail/at`）。**这是排查线上问题的第一手证据**，比 `adb logcat` 更直接（本项目长期无 adb 设备）。
- `WIDGET_RENDER_VERSION` → 7（2.9.1 再 bump 到 8：7:3 版式 + 黑砖），升级后旧裁切与旧源图全部作废，首帧必然重新取图。
- 手动冒烟（逐项）：
  - [ ] 覆盖安装 2.8.1 → 2.9，**不打开 App**，等一次 30 分钟 tick（或改系统时间跳过）：面板应出画；未出画时占位左下角必须有一行状态（说明原因），而不是纯色
  - [ ] 飞行模式放置小组件：占位显示「无网络 · 待联网」；连上网后进一次 App（`onResume` → `refreshInline`）自动出画
  - [ ] 强停 App（`force-stop`）后只靠桌面 tick：若占位仍空，状态行应显示 `取图超时` 或 `取图失败 <code>`，据此判断是主机慢还是被拦
  - [ ] 断点验证通道②：Wi-Fi 下打开 App，首页停留 3 秒再回桌面，小组件已换画（`refreshInline` 有 20 秒预算）
  - [ ] 状态行不超过 16 字，窄到 4×2 不裁切；有画时该行不出现
  - [ ] NGA（800px）、Cleveland（`_web` 420KB ≈ 7 秒）、V&A、Rijks 各挑一天：前两者走通道①/②可出画，通道③对 Cleveland 允许超时但不得留下坏文件

## 2.8 换日与推送（2026-11-21）
- 推送触发改为 `AlarmManager.setAndAllowWhileIdle`（`DailyNotifier.reschedule`），`DailyPushReceiver` 收 `ACTION_DAILY_PUSH` 后只做「入队 + 重排」；旧的 `PeriodicWorkRequest("daily_masterpiece_push")` 在升级时被 `cancelUniqueWork` 清掉。`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` / `TIME_SET` / `TIMEZONE_CHANGED` 都会重排。
- 小组件零点改由 `AlarmManager` 在 00:05 发 `ACTION_WIDGET_FLIP` → `WidgetFlipReceiver` → 先重排下一次、再 `refreshNow`；`artwork_widget_daily` 周期任务保留作兜底。
- **画作源图提前一天预下载**：`WidgetPrewarmWorker`（每日 20:00 周期 + `refreshIfStale` 判定当日已就绪时）把明天的图写成 `next_<id>_v6.img` 并记 `prewarm_day/prewarm_id`；零点 `ensure` 直接 rename 成 `src_<id>`，不再联网。预热门失败时零点回退到联网取图。`WidgetUpdateWorker` 在 `updateAll` 之后也会 best-effort 预热明天。
- `ensureDaily` 改用 prefs 的 `placed` 标记判断「曾经放过小组件」，开机瞬间 `getAppWidgetIds` 为空也不会误取消闹铃。
- **推送发出时同步刷新小组件（2.8.1）**：`NotificationWorker` 在通知之后调 `WidgetSchedule.refreshNow`；零点刷新失败时，通知到达的那一刻会把画补上。
- 已知限制：`setAndAllowWhileIdle` 不是精确闹钟（未申请 `SCHEDULE_EXACT_ALARM`），系统可能做几分钟的整点对齐；厂商省电策略可再延后。推送在时间点后 60 分钟内会补发（`millisUntilNext` 返回 30 秒后），`show()` 按 `last_day` 去重，不会发两条。
- 手动冒烟（逐项）：
  - [ ] 把推送时间设到 5 分钟后并锁屏：通知在 ±3 分钟内到达（Doze 下不应再出现 90 分钟级延后）；通知点开进入今日页
  - [ ] 同一时段强制停止应用再打开：闹铃被重排，次日仍能收到；`adb shell dumpsys alarm` 能看到 `com.dailymasterpiece.app` 的 `DAILY_PUSH`
  - [ ] 重启手机（不打开 App）：`BOOT_COMPLETED` 后次日 00:05 与 08:00 的闹铃都在（`dumpsys alarm`）；桌面小组件跨零点换成当天画作
  - [ ] 22:00 前放置小组件并保持联网，`dumpsys jobscheduler` / 等待到 20:00 后：`cacheDir/widget/next_<id>_v6.img` 存在；00:05 后变成 `src_<id>_v6.img`，面板在 1–2 秒内换画、无占位图
  - [ ] 跨零点前 `adb shell am force-stop com.dailymasterpiece.app`（模拟零点闹铃丢失），次日推送到达时小组件自动换成当天画作（2.8.1 的推送补刷），无需打开 App
  - [ ] 飞行模式跨零点：面板先显示深色占位（不崩溃），恢复网络后进一次 App（`onResume`）自动补齐当天画作
  - [ ] 升级覆盖安装 2.7 → 2.8：首次打开后 `dumpsys jobscheduler | grep daily_masterpiece_push` 为空（旧周期任务已清），`dumpsys alarm` 有 `DAILY_PUSH`
  - [ ] 删除全部小组件：`dumpsys alarm` 中 `WIDGET_FLIP` 消失，`placed` 标记被清除；重新放置后恢复

## 自动化状态（当前）
- `./gradlew :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin :app:assembleRelease`：BUILD SUCCESSFUL（2026-11-30，2.14.0 预览栈）
- `testDebugUnitTest`：**222 tests / 0 failures / 0 errors / 0 skipped**（2.12.9 新增全馆检索测试：`searchAllQueriesEveryMuseumNotJustOneWing` 同时命中 Cleveland 与 V&A、`searchAllOfflineWithNoCacheIsEmptyButDegraded` 覆盖离线空结果、`ExploreViewModelTest` 覆盖选中馆与全馆检索；2.12.8 / 2.12.7 未加测试：小组件复用与比例缩放依赖 Android `Context` / `Bitmap` / 文件系统，真机冒烟项见上；2.12.6 新增 `DailyImageCacheTest` 3 项；2.12.5 新增 `WingsTest` 4 项、`NationalmuseumDatasetTest` 4 项、`MuseumsTest` 撤馆作品守卫 1 项；2.12.4 新增 `MuseumsTest` 7 项：592 个特展 id 全部有馆别、`ngaidx`→NGA、裸数字→Cleveland、未知前缀不猜、9 馆徽标、权利行、含版权馆的特展不称「开放馆藏」；`ArtistAliasesTest` 5 项：中文译名、圆点与变体、拉丁原样、未知中文空结果、歧义姓氏只认全名；`ExploreViewModelTest` 2 项：切馆后清搜索不串馆、清空查询停转圈；`ExploreRepositoryTest` 净增 3 项：干净空结果不伪「离线」、中文转发 Claude Monet、搜索不偷浏览行、未知中文不请求接口；`SeedProvenanceTest` 2 项：322 个史 id 全在 seed、43 件无史，逐馆 157/89/26/25/10/9/6 与 322 总数）。2.12.3 未加测试：桥接逻辑依赖 Android `Bitmap` 与 `Context`，真机冒烟项见上。2.12.2 更新 `CommonsImageTest` 3 项：NGA 1000 档候选为 1000/640/500、800 档为 800/640/400、Tretyakov thumb 优先且不重复 `/thumb/`。2.12.1 新增 `WidgetSnapshotTest` 5 项：同日同数据集新鲜、同日换数据集失效、跨日失效、预热明天有效、预热跨数据集失效。2.11 新增 4 项：`FavoritesRepositoryTest` 3 项——toggle 写/删并回报新状态、同一幅 REPLACE 成一行且置顶、画作已不在数据集时隐藏孤儿行；`DetailViewModelTest` 1 项——心形翻转后换一个页面重进仍读回已收藏，再点取消后库为空。此前：2.9 新增 `WidgetCopyTest` 4 项：无画时不打状态行、状态行说的是失败不是异常、隔天只报日期、整行足够短；`CommonsImageTest` 新增 1 项钉住小组件的 800px 首请求就是存量 URL、回退只缩小不放大。`TodayViewModelTest` 2 项钉住换日语义；`CollectionDatasetTest` 6 项；`BundledCoversTest` 4 项守住 43 张随包封面；`ExhibitionImageCacheTest` 8 项，含预热计划、`Status.paused`、640px 落盘 URL 与「移动数据零请求 → Wi-Fi 续传」离线拦截器回归）
- `collections.json` 校验：**12 个主题展 / 各展 23–88 件 / 共 592 幅**；图片 URL、work id、作者+题名三项各 592 个全局唯一；无匿名/泛称作者；每展 ≥8 位画家；按年代有序；9 个图片域全部实测 200/206；**不含 `upload.wikimedia.org`**
- **特展快照**：随包 `collections.json` 为 12 展 / 592 件（北方文艺复兴 23 件）；`build_thematic_collections.mjs` 的候选池随 seed 变化，重跑会重新挂展（当前 dry-run 为 584 件），发布前必须 diff 后再写盘
- `./gradlew :app:assembleRelease`：R8 全模式 + `shrinkResources` + arm64 split，产出 `app/build/outputs/apk/release/app-arm64-v8a-release.apk`（2.14.0：**3,977,211 bytes**，已复制为 `releases/DailyMasterpiece-v2.14.0-preview-arm64.apk`；其中 43 张随包封面约 802 KB）；`proguard-rules.pro` 显式保留 Coil 的 `FileMapper` / `FileUriFetcher` / `AssetUriFetcher` / OkHttp ServiceLoader 目标，`mapping.txt` 中这些类均保持原名未混淆；APK 内解包核对 `assets/seed_paintings.json` = 365 件 / 9 馆 / 296 画家 / 24 流派（431,753 bytes），`assets/collections.json` = 12 展 / 592 幅
- `apksigner verify --verbose`：2.14.0 preview 包 V2 签名有效，单签 `CN=Daily Masterpiece`（证书 SHA-256 `423020bed06ba92e3ae48ab4261fb4376ad6ab8754519d3b3092f579b8515e4b`），APK SHA-256 `67f24e7da3cca2b1ba445a2b98444f7177fce2b7f316b48d3375b4f255ff0c58`；`aapt2 dump badging` 为 `versionCode=29 versionName=2.14.0`，`compileSdkVersion=37`，`targetSdkVersion=35`
- `lintDebug`：0 error（35 warnings / 3 hints，均为既有 targetSdk、属性 API 级别等提示；2.14.0 预览栈未新增 lint 告警类型）；2.12.3 已修掉本机 `local.properties` 的 `PropertyEscape` 旧模型误报（文件改为转义写法 + LF，`.gitignore` 已忽略）与 `WidgetType` 里 `Layout.BREAK_STRATEGY_HIGH_QUALITY` 的 `WrongConstant` 误报（`@SuppressLint`，常量数值与 `LineBreaker` 一致，不抬 API 下限）
- `compileDebugAndroidTestKotlin`：通过（SeedImportTest 2 / SettingsRepositoryTest 3 / AppNavTest 2 已编译，未在有设备上运行）
- `node scripts/verify_seed.mjs`：365 幅 / 365 句、**9 个机构**（NGA 157 · Cleveland 95 · Getty 26 · SMK 25 · 特列季亚科夫 23 · 荷兰国立 16 · V&A 12 · Met 6 · 故宫 5）、296 位画家、24 个流派块、id 与 pairIndex 连续、无重复 URL 与诗句、无 `[object Object]`/HTML 残留；四类来源各抽 8 组（Cleveland web+print、V&A display+高解、Rijks display+高解、Getty display+高解）全部可达。Getty 的高解现在按 `full/max`（原生）校验，因为 Getty 对超出原图尺寸的 `!w,h` 直接返回 400
- `node scripts/verify_all.mjs`：一条命令三阶段——数据集不变量（含"方形像素占比 ≤5%"，旧的 800×800 假尺寸会在这里爆）+ 9 馆各抽 2 张真图验 JPEG 魔数 + `testDebugUnitTest`，末行 `PASS — 365 paintings, 9 institutions, 296 painters`。Met 端点拒绝 Range（400），探测会自动回落到整取前 8 字节
- `node scripts/fix_met_images.mjs`：七格写盘前逐条 GET 校验，六条 Met API 端点 + 一条 NGA IIIF 全部 200；重跑为幂等空操作
- 每日轮播已**不含任何 `upload.wikimedia.org` 链接**（`met_mirror.json` 的 6 条仅作备用镜像）

## 2.2 主题特展与图片预缓存
- 用户决定改为「一题一展」：12 个明确艺术史主题（文艺复兴 / 北方文艺复兴 / 巴洛克 / 荷兰黄金时代 / 洛可可 / 浪漫主义 / 现实主义 / 印象派 / 后印象派 / 英国绘画 / 美国绘画 / 东亚绘画），旧「一馆一展」与 10 月克利夫兰替代展已退役
- 探索页顶部 12 张卡片：本月大卡 4 幅错落挂画 + 朱红罗马月份印章 + 展签 + 策展短句；其余 11 个小卡各挂 2 幅；展签署名为「N 位名家 · M 家开放馆藏」
- **探索页顺序：特展 → 检索框 → 展厅 chip → 分类 → 挂画墙**（2026-11-15 用户要求「先看特展」）。它们同处一个 `LazyVerticalGrid`，特展块是第 0 项，检索块带稳定 `key = "filters"`；输入第一个字符时特展块隐藏，检索块上移到页首但不重建（否则输入框会失焦）。
- 专题详情页首项是一整排 4 幅挂画，下方才是按年代排列的 30 幅作品网格；三种挂画构图按月轮换
- `ExhibitionImageCache` 在 Application 启动后记住完整 592 幅计划，但**只在非计费网络执行**：`DailyApp` 的 `ConnectivityManager.NetworkCallback` 推送 `setMetered()`，移动数据 / 未知网络完全不下载，Wi-Fi 出现自动续传；下载中掉 Wi-Fi 在下一个 16KB 块停止。目录为 `cacheDir/exhibitions/v3/`，启动时清理 v1/v2 旧大图；预热分「本月整展 + 12 组封面 48 → 其余」两批；容量 **700 文件 / 140MB**（592 幅 × ~170KB ≈ 100MB）
- **640px 展墙图，不是最高清主图**：各图片域实测整套约 62MB（1024px 为 112MB，省 45%）；上限单文件 4MB / 140MB / 700 文件。`CommonsImage.cacheUrl()` 把 Mia 的 16.8MB `_full.jpg` 换成 400px 档（原图连旧 12MB 上限都过不了）；高清图仅在详情 / 缩放 / 下载时按需联网，网络回退 800px
- `CachedArtworkImage` 把本地 `File` 放在 Coil 候选链首位，缓存落盘经 `revision` 流触发重绘；网络候选链兜底。原子写、按魔数识别 `.jpg/.png/.gif/.webp`、CDN 错误页不入缓存
- 探索页特展条与设置页显示缓存提示：移动数据「已暂停 · 等待 Wi-Fi」/ Wi-Fi「正在缓存 · N/592」，含剩余体积估算，全部就绪后自动消失
- 手动冒烟（逐项）：
  - [ ] 杀进程后首次冷启动（Wi-Fi）：等待数秒再进探索页，本月大卡 4 幅、其余卡片 2 幅均**直接出图**，无转圈 / 无占位闪烁
  - [ ] 清缓存后冷启动（Wi-Fi）：`ExhibitionImageCache` 后台落盘期间已在探索页，图片应从占位自动变为墙上实图（验证 `revision` 重绘）
  - [ ] 纯移动数据冷启动：探索页与设置页显示「已暂停 · 等待 Wi-Fi」，用流量统计确认**没有任何批量图片下载**；用户主动浏览单张仍可按需加载，不出现整墙空白
提示变为「正在缓存」，剩余张数递减到 0 后提示自动消失；全年 592 幅补齐
  - [ ] Wi-Fi 预热中途关闭 Wi-Fi / 切到移动数据：下载立即停止，未完成的 `.tmp` 不落成完整文件；恢复 Wi-Fi 后续传不重复下载
  - [ ] 三主题下缓存提示为一行无框说明（小红点 + muted 文字，**无边框无底色**），浅色 Archive 下也可读；窄屏 360dp 文案不截断溢出
  - [ ] 设置页「特展图片」的体积估算与状态、「关于」中的展数 / 件数与实际数据一致
  - [ ] 断网 + 已有缓存：进探索页与任一专题页仍能出图（本地 `File` 解码链路在 R8 release 上有效）
  - [ ] 断网 + 无缓存：显示占位而非崩溃，不出现重复无限重试
  - [ ] 三主题（Nocturne / Archive / Mineral）下展签底板为深色、白字可读；窄屏 360dp 挂画不重叠、印章不压画
  - [ ] 12 个月卡片各显不同主题、短句与借展署名；10 月为「英国绘画：从庚斯博罗到透纳」、11 月为「美国绘画：新大陆的目光」
  - [ ] 每个专题页 23–88 件、无重复画作、作者均为可考人名；作品按创作年代递增，点任意一件进入详情可下载高清
  - [ ] 12 月东亚展：故宫十件显示还原后的作者与题名（韩滉 / 五牛图卷…），图片从 COS 正常出图

## 2.2 随包低清封面
- `app/src/main/assets/covers/`：12 个展的 4 张封面里能取到 256px 档的那些，256px、43 张、约 802 KB，索引 `covers/index.json`，由 `scripts/build_cover_thumbnails.mjs` 生成（sha1 命名、`--prune` 清旧文件、单张上限 64 KB）
- 只有克利夫兰没进包（`_web` 单张 653 KB，无小档），4 个封面位空着。SMK 改走 `iip-thumb.smk.dk` 后已可下载，故宫两张也已包含；现在 12 个展的 48 个封面位只缺克利夫兰的 2 格
- `CachedArtworkImage` 把封面画在真实图**下面**（`Box` + 两层 `matchParentSize`），有本地 640px 缓存时跳过底图；`ExhibitionImageCache.cover()` 提供映射，`BundledCovers.fromAssets()` 读索引，解析失败即退化为无底图
- R8：`proguard-rules.pro` 追加 `AssetUriFetcher` / `$Factory` 的 keep（`file:///android_asset/` 走的是另一条 fetcher，R8 同样看不见）
- 手动冒烟（逐项）：
  - [ ] 清应用数据 + 飞行模式冷启动：探索页 12 张卡片**有画面**，全库只缺 4 格（1/5/8/9 月各 1 格 Cleveland），且这 2 格显示占位而非崩溃
  - [ ] 恢复 Wi-Fi 后：底图被 640px 缓存覆盖，无闪烁、无尺寸跳动
  - [ ] 已预热过的设备：卡片不出现 256px 底图（本地文件优先时跳过），观感与之前一致
  - [ ] R8 release 包冷启动仍能解出底图（否则是 keep 规则漏了 `AssetUriFetcher`）
  - [ ] 三主题下底图不被拉伸变形（`ContentScale.Crop` 一致）

## 2.2 许可与隐私（发布前必查）
- 仓库根目录三份文件：`LICENSE`（MIT，只覆盖代码与本项目原创文字，明确排除图像 / 馆方元数据 / 第三方组件，末尾附「不商用、仅供学习」的项目说明）、`NOTICE.md`（43 张随包封面 + 其余 JSON、11 家机构逐馆归因表、数据集再分发、第三方组件 Apache-2.0）、`PRIVACY.md`（合并后权限逐条、相册写入、本地存储、联网暴露面）
- 应用内 `ui/settings/LegalScreen.kt`：设置 →「关于」底部「许可 · 归因 · 隐私 ›」进入；含代码许可（含「不商用，仅供学习」）、11 馆归因、数据集说明、隐私说明、开源组件，全部随包可离线查看
- 权限以**合并后的 APK** 为准：`aapt2 dump permissions` = `INTERNET` / `ACCESS_NETWORK_STATE` / `POST_NOTIFICATIONS`（本项目）+ `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`（WorkManager 合并）
- 手动冒烟（逐项）：
  - [ ] 设置 →「许可 · 归因 · 隐私」能打开，返回回到设置；三主题下正文与归因文字对比度可读，11 家机构无一遗漏
  - [ ] 故宫、特列季亚科夫两行以 `seal` 色标注「版权归馆方」，不与 CC0 行列混淆
  - [ ] 许可段与页脚都写明「不用于商业用途，仅供个人学习」，且与 README / NOTICE / PRIVACY / LICENSE 的表述一致
  - [ ] 断网状态下许可页仍完整可读（文案随包，不联网）
  - [ ] 冷启动不弹通知权限；只有打开推送开关时才请求 `POST_NOTIFICATIONS`
  - [ ] 全程移动数据：特展图片流量为 0 B（系统流量统计核对），设置页显示「已暂停 · 等待 Wi-Fi」
  - [ ] 点「保存」后相册出现 `Pictures/每日一画/<标题>`，且应用未请求存储权限（Android 10+）
- 已知限制：Android 8–9 写入公共相册需要存储权限，本应用未申请，保存会失败（其余功能正常，`PRIVACY.md` 已声明）

## 2.2 大都会图片改走 API 端点
- 背景：`images.metmuseum.org` 在 Imperva 后（DNS 45.60.83.20，TLS 握手被丢、HTTP 80 空响应），`primaryImage` 与各类镜像数据集都指向它；`upload.wikimedia.org` 也被阻断
- **解法**：同一台 API 主机也发图片 —— `https://collectionapi.metmuseum.org/api/collection/v1/iiif/{objectID}/main-image`，200 / `image/jpeg` / 长边约 1200px。线索来自社区数据集 `graslowsnail/metmuseum-api-dump-enhanced` 的 `primary_image` 列（289MB CSV 在 Git LFS，取头部与区段即可核对）
- 端点两个坑：**不接受任何查询参数**（`?x=1` 直接 500，因此不能靠改 URL 破缓存）；**冷请求偶发 500**（实测约 1/4，重试即好）。`CachedArtworkImage` 因此为单候选 URL 保留一次同址重试（换 `memoryCacheKey` 触发重新请求）
- 结果：6 件恢复为大都会原作（梵高《麦田与柏树》《戴草帽的自画像》、北斋两幅、德加《舞蹈课》、韩干《照夜白图》）；莫奈《睡莲》在 Met 为 `isPublicDomain: false` 且无图（437137 / 437127 都恒定 500），该格保留 NGA《日本桥》(1899)
- 手动冒烟（逐项）：
  - [ ] 第 213–219 期：六件大都会作品正常出图，不再出现占位；第 215 期显示 NGA《日本桥》
  - [ ] 六件的作者 / 馆名 / 年代 / 画幅与 Met 官网一致（1200px 图片，画幅按 `1200×955` 这类实测值显示）
  - [ ] 弱网或首次打开时偶发 500 能自愈：卡片短暂空白后自动重试成功（观察 Coil 第二次请求）
  - [ ] 详情页「保存」可得约 1200px 的 JPEG（旧 Commons 原图为 3752px，分辨率下降属已知）
  - [ ] 设置 →「许可 · 归因 · 隐私」大都会一行标注「6 件在轮播，图片走 API 端点」
- 附带修复（前一轮）：Getty 对超出原图尺寸的 `!w,h` 返回 400，`highResUrl` 改用 `full/max`

## M2 阶段构建记录（历史）
- `./gradlew clean :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`：BUILD SUCCESSFUL，零编译警告
- `testDebugUnitTest`：145 tests / 0 failures / 0 errors（CommonsImage 22 项；ArtworkRepository 4 项）
- `node scripts/build_m2_seed.mjs`：可复现重建五源数据集（逐条 HEAD 验证 web 与高清图）
- `./gradlew assembleDebug`：产出 `app/build/outputs/apk/debug/app-debug.apk`

## M2 交付
- 数据集 7 → **365 幅 + 365 句**，来自 **5 个机构**：The Met 精选 7（Commons 原图）、Cleveland Open Access CC0 140、V&A IIIF 90、**Rijksmuseum Linked Art 78**、**Getty Open Content 50**
- 分类分布：油画 234 / 版画 49 / 日本画 26 / 中国画 14 / 其他 42
- 图片源抽象 `CommonsImage`，URL 规则：
  - Commons `upload.wikimedia.org` → 直接构造 `upload.wikimedia.org/wikipedia/commons/thumb/<h1>/<h2>/<name>/<width>px-<name>`（宽度归一到 320…2048 预生成档位）；`candidates()` 依次给出 CDN 缩略图 / `commons.wikimedia.org/wiki/Special:FilePath?width=N` / 原图，加载失败逐级回退
  - Cleveland `_web.jpg` → `_print.jpg`
  - V&A `framemark.vam.ac.uk` IIIF `!800,800` → `!2400,2400`
  - Rijks `iiif.micr.io` / Getty `media.getty.edu` IIIF 同上
- 数据集版本迁移：`SeedImporter` 按资产条数判断，旧 7 幅库自动升级到 365 幅，`DailyHistory` 已读记录保留
- 探索页**九**展厅（罗马数字 I–IX）：克利夫兰 / V&A（`api.vam.ac.uk` 检索，`_primaryImageId` 直出 IIIF）/ 荷兰国立（Linked Art `?type=painting`，仅浏览）/ 盖蒂（`/art/collection/api/search` + IIIF manifest 解析）/ 丹麦 SMK（`api.smk.dk` 匿名、`keys=` 关键词）/ 故宫博物院（`POST digicol.dpm.org.cn/cultural/queryList`，`categoryList:[17]` 限定绘画 13,845 幅，图片走腾讯 COS）/ **华盛顿国家美术馆（NGA）** / **明尼阿波利斯（Mia）** / **特列季亚科夫**
- **NGA 走开放数据而非接口**：官方只提供 `github.com/NationalGalleryOfArt/opendata` 的 CSV 转储（CC0，146,457 件），没有查询 API；本网络 `raw.githubusercontent.com` 不可达，因此用 `codeload` 整包拉取，再由 `scripts/build_nga_index.py` 过滤出 **2,916 幅公版绘画**（`classification=Painting` + `openaccess=1` + `viewtype=primary` + 非虚拟件），生成 415KB 的 `assets/nga_paintings.json`。运行时浏览与关键词检索全在本地内存完成，图片走 `api.nga.gov/iiif/{uuid}/full/!800,800|!2400,2400/0/default.jpg`（已用应用 UA 实测 200）
- **大都会已从前台撤下**：`images.metmuseum.org` 在本网络 TLS 握手失败（`status=000`），除 6 件 Commons 镜像外整墙都是「图像无法载入」。代码路径（`MetApi` / `MetMirror` / `refreshMet` / `searchMet`）保留未删，网络恢复后把 `WINGS` 里对应条目加回即可
- **明尼阿波利斯（Mia）走匿名 Elasticsearch**：`search.artsmia.org/{query}`，查询词是路径段（空格 → `%20`），`from/size` 分页；浏览按 `painting/portrait/landscape…` 轮换词 + probe total 随机页，检索直接传清洗后的词。响应无现成图片 URL，用 `Cache_Location`（`\` → `/`）+ `Primary_RenditionNumber`（去 `.jpg`）拼 `img.artsmia.org/web_objects_cache/{cache}/{stem}_400.jpg`（网格）/ `_full.jpg`（原图），实测 5/5 命中 200。每条查询都客户端过滤 `public_access=1 + image=valid + rights_type="Public Domain"`（`painting` 前 200 条里仅 138 条 PD）。分类沿用 `classify()`，已扩展兼容 Mia 的复数 `Paintings/Prints/Drawings`。详情页「来源」改为按 id 前缀查表（Cleveland 无前缀兜底）
- **特列季亚科夫（my.tretyakov.ru）browse-only**：非正式接口 `/api/v1/gallery/get/`，关键参数靠响应 `debug` 字段回显破解——`lang=en`（英文翻译子集 ~1.7k 件、标题/作者全英文，俄国名家列宾/希施金/列维坦/库因芝/弗鲁贝尔齐全）+ `pageNum`（每页 50，`pageCount` 由响应给出）随机翻页。`page`/`author`/`q` 会被存进 filter 但查询逻辑从不使用（`q=landscape` count 不变）——因此与荷兰国立同为仅浏览，关键词检索走浏览池本地过滤，miss 不回退。图片 CDN `cdn.tretyakov.ru` 实测 200（thumb 125KB / 大图 456KB）；`pictureThumb` 缺失回退 `picture`。分类用 `style[].propertyNameEnValue`（Graphic→版画、空→其他、其余→油画）。本机网络对该站极不稳定（间歇 SIGTERM/超时），真机验证时留意
- **普希金博物馆暂缓**：官方 `pushkinmuseum.art/json/masterpieces.json`（97 件杰作、55 幅绘画，字段含 ru/en 双语、图片相对路径拼 URL，实测 200）可用但量小，后续可按 NGA 模式做离线 assets 索引；文化部平台 opendata.mkrf.ru 直连超时、izi.Travel（导览）/PRO.Культура（活动，需 apiKey）/rusmuseumvrm（无 API）/冬宫（无公开 API）均不符合馆藏图片需求
- **探索页联网搜索**：输入防抖 350ms → 走当前来源的 `q` 查询（Cleveland `/api/artworks/?q=`、Met `v1.1/search?q=`），结果即时渲染；清空关键词回到浏览模式
- **查询级缓存**：缓存键编码为 `来源:关键词`（如 `cleveland:monet`）写入既有 `ExploreCache` 表，**无需改 Room schema**；ViewModel 另有会话级内存 memo，重复搜索零请求、秒出
- **离线降级**：请求失败或结果为空时，先回退该关键词缓存、再回退该来源的浏览缓存，并通过 `degraded` 状态在顶部显示「闭馆 · 馆藏档案」铜牌；完全无缓存时给出「暂未陈列」铭牌与「重新检索」
- **寻宝视觉（极简版）**：（导航已迁 Navigation 3，页签各自持有回退栈）只在墙面顶部留一束柔光，其余交给作品——标题「寻宝」+ 件数、搜索胶囊、展厅胶囊（横滑，**无描边**；未选中只是 surface 色药丸，选中填墨色白字，与底栏「激活=墨色」一致）、分类文字行（选中加粗）、等高画墙（1dp 画框 + 标题 + 作者两行）；布展态为骨架画框，空态为一行居中文字
- **响应式**：`BoxWithConstraints` 按宽度切换 2 / 3 / 4 列（<600dp / <900dp / 更宽），`LazyVerticalGrid` 等高画墙，内容最大宽度 1120dp 居中，适配手机、平板与桌面窗口
- **UI 重设计**：展厅式金色画框 + 射灯渐变（机构名不再压在画面右下角，改由画下方展签/元数据行给出）、期号印章字标、卡片化馆藏签与诗句卡、时间线日历 chip 与历史卡片、探索页胶囊式展厅切换与等高画墙（无标题；页首是特展块，检索与筛选紧随其后）、**自绘扁平底栏**（56dp、1dp 分隔线、选中项墨色加重且无指示条，替换 Material NavigationBar）、统一加载/空态；三主题 token 体系不变
- 设置页「关于」动态显示数据集规模；版本 2.2（versionCode 4）（该页「来源」一行仍是旧的五馆静态文案，与当前 10 家机构不一致，待订正）
- **桌面小组件（4×2）**：Glance 1.2 `ArtworkWidget` + `ArtworkWidgetReceiver`（`SizeMode.Exact`）；左右各半：左侧当日画作（`WidgetArt.photo` 居中裁切 + 接缝阴影，**不压暗、不叠文字**），右侧砖墙（`WidgetArt.wall` 程序化错缝砌砖 + 砖面明暗 + 颗粒 + 右上打光）；右侧展签自上而下「“标题”」/ 「画家 · 年代」/ 馆名（最多 2 行）/**日期钉在底边**：左端 `11/14`、右端 `星期六`（`RowScope.defaultWeight()` 撑开，11sp，同一基线，**无时钟**）；馆名之后的 `Spacer(defaultWeight())` 吃掉剩余高度。**标题不再有下方细线**——真机调试发现，13dp 的细线在系统字号放大时正好是「第四行标题」与「省略号」的差值；行数 2–4 由剩余高度算出，再由 `WidgetType.fit` 取放得下的最大字号（同时校验 `StaticLayout.height`，保证不挤掉日期）。排版测量**必须用 `scaledDensity`**（`density × fontScale`）：sp 是按 scaledDensity 解析的，早先用 `density` 度量导致「测出来三行、真机画四行」；度量宽度再乘 0.97 作为折行余量；字体固定 sans-serif（Glance 只能用系统族，应用内 Google Sans Flex 引用不到），画家字号夹到不超过标题。`RENDER_VERSION` 变更时作废旧裁切缓存

## 设备 connected 测试
- [ ] `adb devices` 接入设备/启动模拟器（建议 API 33+ 以测通知权限）
- [ ] `./gradlew connectedDebugAndroidTest` → AppNavTest(2)、SeedImportTest(2，含 7→365 升级保留历史)、SettingsRepositoryTest(3) 全绿

## 手动冒烟（逐项）
- [ ] 首次启动：种子导入完成，今日页显示画 + 配诗词句 + 来源徽标
- [ ] 覆盖安装升级：从 M1（7 幅）升级后数据集为 365 幅，已读点仍在
- [ ] 今日页 ‹ › 回溯：日期/画作/诗词同步变化；「回到今天」复位；未来箭头禁用
- [ ] 期号显示 1–365，随日期变化；365 天内每日不重复
- [ ] 点「查看作品详情」→ 详情页：大图 + 元数据卡 + 简介 + 诗句赏析
- [ ] 详情「下载原图」→ 进度 → 「已保存到相册」；Cleveland 下载 `_print.jpg`、V&A/Rijks/Getsty 下载 `!2400,2400`、Commons 为原图
- [ ] 断网重试：下载/探索失败时不崩溃，画框显示「图像暂时无法载入」，探索显示缓存或「重新加载」
- [ ] 时间线：日历 chip 近7天 + 历史卡片 + 已读点；点任一格/行跳转今日并回溯到该日
- [ ] 探索：展厅胶囊可横向滚动切换（固定 10 个，Smithsonian Key 不再影响列表）；分类文字行筛选（含日本画）；画墙点进详情可下载高清
- [ ] 国家美术馆展厅：首屏 24 件随机窗口，断网也能出图（若图已缓存）；检索 `monet` / `rembrandt` 命中；无命中返回空态而非浏览列表；作者与标题为英文原文
- [ ] 探索页首屏无标题文字，搜索框为第一个元素；件数显示在分类行右侧（搜索时该行只剩件数）
- [ ] 底栏：四项等分、56dp 高、选中项顶部有 16×2dp 金线；切页后各 Tab 状态保留；三主题下选中/未选中色可辨
- [ ] 小组件：长按桌面 → 小组件 → 「今日一画」（4×2）；放置后 1–3 秒内出画，画面上无文字；右侧展签标题完整（换行 2–4 行，**长标题不得出现 `…`**）/ 「画家 · 年代」/ 馆名齐全，**日期与星期贴着面板底边**，左端 `11/14`、右端 `星期六`（无时钟）
- [ ] 小组件（大字号）：系统设置把字体调大后重放小组件，标题仍完整、日期不被挤出面板；这是 `scaledDensity` 修复的回归点
- [ ] 小组件换日：跨过 00:05 后自动换成当天画作与日期；未换时打开一次 App（不必冷启动）回桌面也会刷新——2.7 起 `MainActivity.onResume` 每次都会校验当日快照
- [ ] 小组件缩放：拉成 3×2 / 5×2 后位图按新尺寸重新生成，不拉伸变形；点小组件进入今日页
- [ ] 小组件离线：断网放置时图片位为深色空墙 + 金线边框、文字仍正确；联网后再进 App 恢复真实画作
- [ ] 详情页缩放：双指放大到 4× 时不糊（1.5× 后换 2048px 图源）、画面跟手不漂移、松手后边缘不越界留白
- [ ] 详情页双击：双击放大到 2.5× 并锚在手指处、再双击回 1× 居中；未放大时单指拖动仍是页面滚动
- [ ] 今日切天：连续按 ‹，画面不出现空白或转圈（上一幅留在墙上直到新图淡入）；相邻两天已在后台预取，第二次切换接近瞬时
- [ ] 详情文案：两段式（第一段藏品信息、第二段观看入口），中文标点齐全，365 条互不重复；中国画/日本画条目按绢本或版画传统行文，器物类不再套用油画术语
- [ ] 详情页链接：点「作者」进入该馆展厅并自动检索（检索框显示英文名）；点「馆藏」进入该馆浏览；点「油画」按分类过滤
- [ ] 详情页链接边界：大都会作品三处标签都不可点；荷兰国立作品只有「馆藏」「分类」可点，作者为普通文字
- [ ] 从标签进入探索后按返回键回到原详情页；底栏「探索」仍高亮；再次点「探索」不丢失已应用的筛选
- [ ] 探索页特展条：**12 个主题特展**卡片（本月大卡 4 幅 + 其余 11 卡各 2 幅）、各展 23–88 件、策展短句与借展署名齐全；随墙滚动消失；搜索或选分类时自动隐藏
- [ ] 打开「印象派：追着光走」：顶部 4 幅画廊墙、导语可读、30 幅作品按年代递增、点任意一件进入详情页并能下载
- [ ] 专题作品跨馆借展：作者均为可考人名、展签显示「N 位名家 · M 家开放馆藏」、图片均可加载；全年 12 展无重复画作
- [ ] 瑞典国立展厅：首屏 24 件有图有作者（PD 油画）；检索 `boucher` 命中、空词给空态；点详情可下载 `full/full`（上限 1000px）
- [ ] 无 Key 构建：`local.properties` 删掉 `SI_API_KEY` 后，探索页仍为 10 个胶囊，应用正常启动

- [ ] 内容编排：连续翻 7 天，相邻两天既不同馆也不同作者；时间线 7 格同样满足；同一日期多次进入显示同一幅
- [ ] 探索各展厅首屏：V&A / 盖蒂 / 丹麦 SMK / 故宫有图；荷兰国立可浏览且搜索时提示「该展厅不支持关键词检索」
- [ ] 故宫展厅：展签只显示标题（该接口无作者字段，标题本身多含画家名）；标题不含高亮 HTML
- [ ] 大都会出现在展厅牌中，且能加载探索页作品（每日推荐仍有 6 件 Met 藏品）
- [ ] 探索搜索：输入「monet」「van gogh」「伦勃朗」等，350ms 后出联网结果；清空关键词回到浏览
- [ ] 搜索缓存：同一关键词二次搜索立即出结果（无请求）；杀进程重进后再次搜索仍能命中 Room 缓存
- [ ] 离线降级：断网后搜索已缓存关键词 → 显示结果 + 「闭馆 · 馆藏档案」铜牌；搜索未缓存关键词 → 回退浏览缓存；完全无缓存 → 「暂未陈列」铭牌 + 重新检索
- [ ] 响应式：窄屏（360dp）2 列、平板 3 列、桌面窗口 4 列；错落挂画不重叠、内容居中不拉伸
- [ ] 大都会精选：镜像命中的 6 件显示 Commons 原图，其余显示 Met 缩略图（需 `images.metmuseum.org` 可达）
- [ ] 设置：三主题即时切换全局换肤；杀进程重进主题/推送时间/画质保留；关于显示 365 幅 · 365 句
- [ ] 推送开关：关后不再收到；改时间后调度更新；Android 13+ 首次启动弹通知权限
- [ ] 离线：断网下今日/时间线/设置正常；已缓存画作图可看
- [ ] 三主题下各页面无溢出/裁切（窄屏 360dp 尤其今日/详情/探索挂画墙）

## 已知限制（M2）
- **本机网络实测**：可达 = Cleveland、V&A、Rijksmuseum、Getty、Met 元数据。不可达 = Wikimedia 全域（TLS 超时）、AIC（Cloudflare 403，含 IIIF）、`images.metmuseum.org`、GitHub raw、Wikidata、Smithsonian（已接入，需 api.data.gov key，见下）、NGA、Brooklyn(429)、Mia、jsdelivr
- 因此每日推荐无法使用 AIC 与 Met 原图；Met 仅用于探索页元数据 + 6 件 Commons 镜像；11 月「名作的源头」与每日 seed 的 7 幅 Commons 名作曾因 `Special:FilePath` 入口被阻断而整墙空白，现改走 `upload.wikimedia.org` 静态缩略图并带回退链，若该 CDN 也被阻断则仍无法显示（可换可达馆替代展）
- Rijksmuseum 只取 `type=painting` 且版权标记为 Public Domain 的条目（共 5,337 幅候选）；Getty 只取 CC0 + 绘画类；V&A 只取 1930 年前作品
- 中文标题为规则化译写，未命中规则时保留英文/荷兰语原题；简介为结构化真实馆藏信息，非人工撰写的赏析
- NGA 是**随包索引**而非实时接口：`assets/nga_paintings.json` 为 2,916 幅快照，新增藏品需重跑 `scripts/build_nga_index.py` 再打包；4,455 件绘画中只有 2,916 件有开放主图；标题与作者保留英文原文，未做翻译
- 探索页关键词检索覆盖 Cleveland / Met / V&A / Getty；荷兰国立的 Linked Art 检索接口明确拒绝 `q`（400 Unsupported query parameter），因此该展厅为**仅浏览**，搜索时在已取回的浏览池里本地过滤，并在 UI 标注「该展厅仅可浏览」；Met 搜索每个 objectID 一次请求，Getty 每件作品一次 manifest 请求，首屏约 1–3 秒
- 推送与小组件换日改用 `AlarmManager.setAndAllowWhileIdle`（2.8 起）。它能穿透 Doze，但不是精确闹钟（未申请 `SCHEDULE_EXACT_ALARM`），系统仍可能做几分钟的整点对齐，厂商省电策略也可能再延后；这比 2.7 的 90 分钟级延后好得多，但不承诺秒级准点。
- 小组件圆角由启动器裁切（Android 12+），Android 11 及以下为直角；零点换画由 `WidgetFlipReceiver` 触发，源图在前一天预下载，正常情况 1–2 秒出图；预下载失败时会回退联网（2–20 秒占位），**打开 App 即补齐**（2.7 起每次 `onResume` 都会校验并补齐）。
- 无设备，connected 测试与上述手动冒烟未实机验证




