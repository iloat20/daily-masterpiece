# 每日名画 · 设计规格

日期：2026-11-11
状态：已与用户确认设计，待审阅本规格

## 1. 概述

一个安卓 App，每天推荐一幅世界名画与一句中国名诗词。名画含标题、馆藏博物馆、年代、作者、简介；支持时间线回溯任意过去日期、下载尽可能高清的原图；UI 采用「馆藏」概念主题。诗词含朝代、作者、赏析，与名画按日期配对。

### 已确认的关键决策

| 决策点 | 选择 |
|---|---|
| 数据来源 | 博物馆开放 API 在线获取（混合模式）|
| 内容质量 | 每日推荐用内置中文精选清单；另设「探索」页从 API 随机浏览 |
| 技术栈 | Kotlin + Jetpack Compose（原生）|
| 工程架构 | 单模块 MVVM（方案 A）|
| UI 主题 | 三主题可切换：墨色展厅 / 纸本档案 / 青绿山水；默认墨色展厅 |
| 推送 | 每日本地通知（WorkManager），无需服务器 |
| 诗词数据 | 内置精选数据集，全离线 |

## 2. 数据源可行性（本机实测）

探测时间 2026-11-11，结果直接约束架构：

| 源 | 元数据 | 高清图片 | 结论 |
|---|---|---|---|
| Met API `collectionapi.metmuseum.org` | ✓ 可达 | ✗ `images.metmuseum.org` TLS 握手被阻断（curl 与 Node 均 ECONNRESET）| 仅取元数据 |
| Met search v1 | 已于 2026-10-01 退役 | — | 改用 `v1.1/search`（Elastic，分页 offset/limit，返回 `{total, objectIDs}`）|
| Met objects / department 列表 | ✓ 可达（欧洲绘画部 2650 件）| — | 用于精选验证与探索 |
| 芝加哥 AIC `api.artic.edu` | ✗ Cloudflare JS 挑战 | ✗ IIIF 403 | 放弃 |
| Cleveland `openaccess-api.clevelandart.org` | ✓ 可达（41819 件有图，CC0）| ✓ `openaccess-cdn.clevelandart.org` 200 | 探索页主力 |
| Wikimedia Commons | — | ✓ 可达，原图最高 5610×5269 | 高清图主源 |

### 修正后的图片策略

- 精选清单每幅画记录 **Wikimedia Commons 原图 URL** 作为显示与下载主源（公共领域、国内可达、分辨率最高）。
- Met / Cleveland API 提供元数据；探索页图片优先 Cleveland CDN（可直接加载），Met 作品配 Commons 镜像图（数据阶段建立 objectID → Commons URL 映射）。
- 不依赖 `images.metmuseum.org` 与 AIC，规避已证实的阻断。

## 3. 架构与组件

单模块 Android 工程，分层：

```
UI 层      Compose 页面 + ViewModel（今日 / 详情 / 时间线 / 探索 / 设置）
Domain 层  DailyRepository · ExploreRepository · ArtworkRepository
Data 层    Room · Retrofit(Met v1.1 / Cleveland) · 种子 JSON · Coil 磁盘缓存 · DataStore
系统服务   WorkManager 每日通知 · MediaStore 保存原图
```

技术选型：minSdk 26 / targetSdk 35 / compileSdk 35；Compose BOM + Material 3；Navigation-Compose；Room；Retrofit + kotlinx.serialization；Coil；WorkManager；DataStore Preferences；JUnit + coroutines-test + Compose UI Test。

组件职责：
- `DailyRepository`：按日期确定性返回名画 + 配对诗词；记录已读历史。
- `ArtworkRepository`：画作详情、高清下载（含画质选择与回退）。
- `ExploreRepository`：Cleveland 随机 + Met 精选池，结果缓存。
- `NotificationScheduler`：WorkManager 周期任务，按用户设定时间触发本地通知。
- `ThemeRepository`：DataStore 持久化主题选择，提供三套 Material 3 配色 + 自定义 token。

## 4. 数据模型

Room 实体：
- `Painting`：id、title、titleEn、artist、artistEn、year、medium、size、museum、department、accession、category、description、commonsUrl（原图）、metObjectId（可空）、clevelandId（可空）、imageWidth、imageHeight、imageBytes。
- `Poem`：id、line、dynasty、author、title、appreciation（赏析）、pairIndex（与 Painting 配对）。
- `DailyHistory`：epochDay（主键）、paintingId、viewedAt。
- `ExploreCache`：source、sourceId、title、artist、imageUrl、fetchedAt。

种子数据：`assets/seed_paintings.json`、`assets/seed_poems.json`，首次启动导入 Room。数据集为纯 JSON 资产，扩充无需改代码。

## 5. 核心数据流

### 每日推荐（确定性）
```
epochDay = 当天 UTC 日序
paintingIndex = epochDay mod N        // N = 数据集规模（M1=60，M2=365）
poemIndex     = paintingIndex         // 一一配对
issueLabel    = (epochDay mod 365) + 1 // 期号标签，固定一年循环
```
- 中文元数据全部来自 Room，离线可看。
- 首次查看时按 commonsUrl 加载高清图，Coil 磁盘缓存接管。
- 任意过去日期用同一公式直接算出，不依赖历史记录。

### 时间线回溯
- 日历条（近 7 天）+ 列表（过往各期缩略图）。
- `DailyHistory` 记录实际看过的日子，已读/未读标记。
- 点任意过去日期 → 今日页跳转到该日。

### 探索页
- M1：Cleveland API 随机取一批（has_image=1、CC0），图走 CDN。
- M2：加入 Met 精选池（v1.1/search isHighlight+hasImages），配 Commons 镜像图（数据阶段建立 objectID → Commons URL 映射）。
- 结果存 ExploreCache；支持分类筛选（油画/版画/中国画等）与关键词搜索（中标题+英标题+中作者+英作者）。
- 英文原文资料为主，有中文译名则附中文。

### 高清下载
- 主源 commonsUrl 原图；画质设置：原图（最高清）/ 高清（约 2000px 缩略）/ 省流（约 800px 缩略），缩略走 Commons thumb URL 规则。
- 流式写入 + 进度 + 失败重试；Android 10+ 经 MediaStore 存入 `Pictures/每日名画`，免存储权限。
- 文件名：`日期_标题.jpg`。

### 每日推送
- WorkManager 周期任务，默认 08:00（设置可调 07:00/08:00/09:00/20:00 或关闭）。
- 本地通知内容：今日名画《××》+ 今日诗句；点击直达今日页。
- Android 13+ 运行时申请 `POST_NOTIFICATIONS`。

### 诗词
- 内置精选（朝代/作者/赏析全中文），与名画按 index 配对，完全离线。

## 6. UI 设计

三主题可切换（设置页），默认 **A 墨色展厅**。共用信息结构，仅换肤。

| 主题 | 气质 | 关键色 | 特征 |
|---|---|---|---|
| A 墨色展厅 | 夜访美术馆 | 展墙 #16130f / 暖金 #c9a35c / 象牙白 #ede4d3 / 朱砂 #b54534 | 射灯聚光、金线画框、衬线标题 |
| B 纸本档案 | 东方图录 | 宣纸 #efe7d6 / 墨 #2b2620 / 朱砂 #a63a2b / 靛蓝 #31567a | 档案编号、朱砂藏书印、竖排诗句 |
| C 青绿山水 | 千里江山 | 深青 #0e2a2d / 石绿 #5aa583 / 石青 #4a86b0 / 泥金 #c8a24a | 远山剪影、泥金渐变字标 |

字体：标题/诗句用衬线（系统宋体 / Noto Serif CJK），签注用无衬线；不依赖网络字体。

页面（底部导航：今日 / 时间线 / 探索 / 设置）：
- **今日**：字标 + 期号 + 日期与前一天/后一天步进；画作（画框+射灯）；馆藏签（分类/编号/标题/作者·年代/博物馆/简介/查看详情）；今日诗句卡（诗句/朝代作者/印章）；下载原图按钮（标注真实分辨率与体积）。
- **详情**：返回 + 大图 + 中英标题 + 元数据网格（作者/年代/材质/尺寸/馆藏/编号）+ 简介 + 高清下载卡（分辨率/体积/进度）+ 诗句卡（含赏析）。
- **时间线**：月份 + 日历条（已读点）+ 过往列表（缩略图/日期/期号/标题/作者/已读）+ 回到今天。
- **探索**：搜索框 + 分类筛选 chips + 瀑布流网格（英标题/博物馆/分类）+ 结果计数；点进详情。
- **设置**：每日推送开关 + 推送时间；馆藏主题三选一；默认画质；关于（版本/数据集规模）。

交互细节：主题切换即时换肤；回溯日期实时换画换诗；下载进度动画→完成态；所有控件键盘可达、≥32px 触达；尊重 prefers-reduced-motion。

## 7. 错误处理

- 网络：Retrofit 超时 + 指数退避重试；探索失败显示缓存/空态 + 重试。
- 图片：三级回退 Commons → Met → 占位图；离线已缓存图可看。
- 离线：内置元数据全离线；已看过的画缓存图离线可回看。
- 下载：失败可重试；MediaStore 写入异常提示。
- 通知：权限被拒时引导去设置开启；WorkManager 应对 Doze（周期任务电池友好，时间窗口内触发）。
- API 变更：Met v1.1 分页封装隔离；单源失败不影响每日推荐（每日推荐纯本地）。

## 8. 权限

- `INTERNET`
- `POST_NOTIFICATIONS`（Android 13+，运行时申请）
- 无需存储权限（MediaStore 分区存储，Android 10+）

## 9. 测试策略

- 单元：日期→画作确定性、诗词配对、期号计算、搜索/筛选逻辑、画质 URL 生成。
- 仪器：Room 种子导入与查询、MediaStore 下载写入。
- Compose UI：导航、主题切换、日期回溯、探索筛选。
- 构建：命令行 `gradlew assembleDebug` 产出 APK；模拟器/真机冒烟（每日/详情/时间线/探索/设置/下载/通知）。

## 10. 构建环境

本机当前无 JDK / Android SDK / Gradle（仅有 Node.js）。需安装：
- JDK 17（Temurin）
- Android cmdline-tools → `sdkmanager` 安装 `platform-tools`、`platforms;android-35`、`build-tools;35.0.0`，接受 licenses
- Gradle 8.x（经 wrapper）
- 模拟器镜像（用于冒烟测试）或连接真机

约 1–2GB 下载。安装前向用户确认。

## 11. 范围与分期

- **M0 环境与骨架**：安装构建链；工程脚手架；三主题系统；导航骨架。
- **M1 完整 App + 60 幅精选**：数据层（Room + 60 幅已验证名画 + 60 句配对诗词）；今日/详情/时间线/下载/通知/设置/探索（Cleveland）；错误处理；测试 → 可运行 APK，两个月每日不重复。
- **M2 扩充到 365**：内容撰写与逐条 API 验证，数据集扩至 365 幅 + 365 诗；Met 探索镜像映射。

### 已验证的样本数据（M1 起点，7 幅）

| 标题 | 作者 | 年代 | Met 编号 | Commons 原图分辨率 |
|---|---|---|---|---|
| 麦田与柏树 | 梵高 | 1889 | 1993.132 (436535) | 3752×2940 |
| 神奈川冲浪里 | 葛饰北斋 | 约1831 | JP1847 | 3859×2594 |
| 睡莲 | 莫奈 | 1906 | 欧洲绘画部（编号待 M1 验证）| 5610×5269 |
| 凯风快晴（赤富士）| 葛饰北斋 | 约1830–32 | JP2960 | 4400×2937 |
| 舞蹈课 | 德加 | 1874 | 1987.47.1 (438817) | 3406×3682 |
| 戴草帽的自画像 | 梵高 | 1887 | 67.187.70a (436532) | 4411×5572 |
| 照夜白图 | 韩幹 | 唐·约750 | 1977.78 (39901) | 4000×2009 |

配对诗词示例：麦田与柏树↔苏轼《定风波》；神奈川冲浪里↔李白《行路难》；睡莲↔杨万里《晓出净慈寺送林子方》；凯风快晴↔杜甫《望岳》；舞蹈课↔白居易《琵琶行》；自画像↔李白《将进酒》；照夜白图↔李贺《马诗·其五》。

每幅画的博物馆 ID 在数据阶段逐一调 API 验证有效且有公共领域高清图；中文标题与简介由实现者撰写。注意：不在开放 API / Commons 馆藏的名画（如《星月夜》藏 MoMA）不收录。

## 12. 不在范围内（YAGNI）

账号体系、后端服务器、iOS 版、社交分享、AI 翻译、应用内购买、桌面小组件、收藏夹（可作后续迭代）。

## 13. 风险

- 网络可达性随环境变化：已用 Commons 主源 + Cleveland 降低风险；每日推荐纯本地不受影响。
- 365 条中文内容撰写与验证工作量大：以分期消化，M1 先交付 60 条。
- 模拟器/真机可用性影响冒烟测试：M0 确认测试设备。
- Met 图片阻断在不同网络可能不同：架构以 Commons 为主源，对此鲁棒。