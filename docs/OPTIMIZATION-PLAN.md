# 每日一画 · 全项目审计与五步法改造方案

基线：`2.9.1 (versionCode 14)` · 目标：`2.10 (versionCode 15)`
审计日期：2026-11-27 · 所有数字均为本机实测，非估算

---

## 0. 一页结论

1. **最大的瓶颈不是功能，是构建**。`:app:help`（只配置、不编译）基线 41s；开配置缓存 + 构建缓存 + 4G 堆后，首次 24s、复用 13s。固定开机费降到 1/3，这一条对所有后续迭代都生效。
2. **内容失衡是真问题，但不是靠扩容解决**。NGA 占 54%，NGA + Cleveland 占 80%。改法是"等量替换同画家的冗余槽"，本轮已把 13 个 NGA 冗余槽换成丹麦国立美术馆（SMK）的真迹，机构 8 → 9。
3. **结构债集中在一个文件**：`ExploreRepository.kt` 1131 行 / 54KB，里面是 11 个馆的私有 mapper 扩展函数。拆成 11 个文件后"加一个馆 = 加一个文件"，而 `MuseumSourcesTest`（764 行）已经能兜住拆分回归。
4. **工作流缺口是"收藏"（2.11 已补上）**。全代码库搜不到 `favorite` / `bookmark` / `收藏`：看完今天的画，除了时间线里留下的浏览记录，用户没有任何"留住它"的动作。这是留存率最高、成本最低的一刀——现在有了 `favorites` 表、详情页的心、时间线顶部的收藏条。
5. **365 天既是天花板也是契约**。真正该质疑的是"一画必须配一诗、数量必须相等"这条硬约束——它把内容规模永久锁在 365。建议改成"诗句池 ≥ 画作数 + mood 配对"，一次性解锁扩容。

---

## 1. 体检（实测）

### 代码与仓库

| 指标 | 数值 | 备注 |
|---|---|---|
| Kotlin 文件 / 行数 | 74 / ≈9.6k | 单 `app` 模块 |
| `widget/` | 7 文件 1656 行 | 最重的子系统，改动最频繁 |
| `data/repo/` | 7 文件 1512 行 | 其中 `ExploreRepository.kt` 1131 行 |
| `data/net/` | 14 文件 816 行 | 一馆一 Api + 两个拦截器 |
| `ui/explore/` | 1296 行 | 仅次于 repo 的 UI 面 |
| `scripts/` | 34 文件 | 其中 4 个 JSON 中间产物：851KB + 146KB + 57KB + 12KB |
| 文档 | `README.md` 47KB、`AGENT.md` 20KB | README 含大量历史段落 |
| 单测 | 23 套 / 178 项 / **执行 3.9s** | 测试本身不是瓶颈，Gradle 才是 |

### 构建

| 阶段 | 耗时 | 说明 |
|---|---|---|
| 基线 `:app:help` | **41s** | 关缓存，jvmargs 2G |
| 首次（存缓存） | **24s** | `Configuration cache entry stored` |
| 二次（复用） | **13s** | `entry reused` |
| 178 项单测 | 3.9s 执行 | 232 行 XML 合计 |

### 数据

- 365 件画作 / 365 句诗（`SeedImporter.require(size == size)` 硬校验）
- 9 个机构：NGA 197 · Cleveland 95 · Getty 18 · Tretyakov 17 · **SMK 13** · V&A 8 · Rijks 6 · Met 6 · 故宫 5
- 279 位画家，69 位有第二件（"重复画家"冗余槽的来源）
- 类别：油画 305 / 中国画 24 / 版画 20 / 日本画 16
- 描述全部 ≥90 字且含 `\n\n`（"展签体"），URL / 描述唯一 —— `verify_all` 每次都会验

### 来源可达性（今日实测，本机默认路由 = 中国大陆普通宽带）

| 机构 | 接口 | 单图时延 | 现册数 | 判定 |
|---|---|---|---|---|
| 故宫博物院 | `POST digicol.dpm.org.cn/cultural/queryList` | **0.25s** | 5 | ✅ 最快，13,844 件绘画，纵深最大 |
| Getty | IIIF | 0.2s | 18 | ✅ 可用 |
| NGA | IIIF `!800,800` | 1.2s | 197 | ✅ 稳，但已过度使用 |
| Cleveland | `openaccess-cdn` | 1.2s | 95 | ✅ 已饱和 |
| Tretyakov | 自建索引 | 1.2s | 17 | ✅ 可用 |
| SMK | `iip.smk.dk` IIIF | 1.2s | 13 | ✅ 新入册 |
| Rijks | IIIF | 1.5s | 6 | ✅ 可用 |
| Met | `collectionapi…/iiif/<id>/main-image` | 0.9s | 6 | ✅ 可用，但**拒绝 Range**（400），只能整取 |
| V&A | IIIF | 2.2s | 8 | ⚠️ 最慢，可留不可扩 |
| Art Institute | `api.artic.edu` | — | 0 | ❌ Cloudflare 403，无 UA 也 403 |
| Yale LUX | `lux.collections.yale.edu` | — | 0 | ❌ 200 但 0 字节（AJAX 墙） |
| Minneapolis | `search.artsmia.org` | 1.1s | 0 | ❌ 只有 400px 与 52MB 两档，无中间档 |

---

## 2. 第一步：质疑需求（Make the requirements less dumb）

| 现有需求 | 质疑 | 判定 |
|---|---|---|
| 每天一幅、365 天不重复 | 是真需求。但"365"是**数据契约**不是产品目标：`poems.size == paintings.size`、`SeedDatasetTest` 断言 365、`poem_corpus.mjs` 就是 365 句语料 | 保留数字，改造约束（见下方 P2） |
| 一幅画配一句诗，数量必须相等 | 抽样 8 组配对：4 组意象相合（瓜尔迪《威尼斯运河》配张继《枫桥夜泊》、克罗普西《哈德逊河秋色》配王湾《次北固山下》），4 组纯属索引巧合（提香《镜前维纳斯》配杜甫《春望》、乔托《圣母子》配苏轼《定风波》） | **伪约束**：配对本来就没有语义绑定，却拿它锁死了容量 |
| 11 个博物馆适配器 | 其中 2 个已死：`LuxApi`（端点空响应）、`MiaApi`（无中间档图，只能进探索页缩略图） | 死代码，删 |
| 小组件"30 分钟"刷新 | 真需求是"零点前把明天的图备好"，不是"每 30 分钟跑一次"。现在已有 00:05 闹钟 + 20:00 预落盘 + 日更兜底 | 现有三条通道已够，不再加 |
| 小组件右侧 7:3 + 黑砖 | 是用户明确下的视觉指令 | 保留 |
| 原始画质（ORIGINAL）默认 | 单张可达 20MB+；每日一幅按需下载，可接受；但小组件必须 800px 落盘 | 保留，分层 |
| 探索页 8 个馆的实时检索 | 真需求（"逛美术馆"），且已能离线缓存 | 保留 |

**结论**：这条产品里唯一"看起来是需求、其实是历史包袱"的，是"365 句诗 = 365 幅画"的一比一绑定。

---

## 3. 第二步：删除（Delete）

| 对象 | 体量 | 处置 | 状态 |
|---|---|---|---|
| 13 个 NGA 同画家冗余槽 | 13 件 | 换成 SMK 真迹（已写入） | ✅ 本轮已做 |
| `scripts/tretyakov_index.json` 等 4 个构建中间产物 | 1.07MB | 移出仓库 / 进 `.gitignore`（运行时不读） | 待做 |
| 一次性脚本（`build_m2_seed` `build_v3_seed` `build_curated_seed` `build_collections*` `expand_collections` `fix_met_images` `fix_tretyakov_works` `scan_tretyakov` `_scan_tretyakov` `yale_lux` `discover` 等 12 个) | ≈200KB | 归档到 `scripts/archive/`，保留 `rebalance_seed` / `verify_seed` / `verify_all` / `poem_corpus` / `seed_canon` | 待做 |
| `LuxApi.kt` | 90 行 | 删除（端点已死，无调用价值） | 待做 |
| README 的历史段落 | 47KB → 目标 20KB | 合并"版本演进"到 `docs/CHANGELOG.md` | 待做 |
| 321 条 `800×800` 假尺寸 | — | 已修，剩 1 件合法的圆形画（拉斐尔《阿尔巴圣母》） | ✅ 已做 |
| 小组件第三条取图通道 | — | 已收敛为"预取优先 + 渲染兜底"，共用一把 Mutex | ✅ 上一轮已做 |

**删除原则**：只有当"删掉之后没有任何一处代码/脚本引用它"才动。`scripts/` 里的 JSON 中间产物被 `build_*` 脚本引用，所以先归档脚本、再挪数据，不反过来。

---

## 4. 第三步：简化（Simplify）

### 4.1 目标结构：一个馆 = 一个 Mapper 文件

现状：`ExploreRepository.kt` 一个文件里躺着 11 个馆的 `toItem()` 扩展函数 + 各自的 URL 正则 + 分类器。

目标：

```
data/explore/
  ExploreRepository.kt      # 只做编排：search(source, query) / detail(source, id)
  ExploreSource.kt          # interface { id, name, search(), map() }
  nga/NgaMapper.kt          # classify + toItem
  cleveland/ClevelandMapper.kt
  getty/ GettyMapper.kt
  rijks/ RijksMapper.kt
  vanda/ VaMapper.kt
  met/   MetMapper.kt
  smk/   SmkMapper.kt
  dpm/   DpmMapper.kt
  si/    SiMapper.kt
  mia/   MiaMapper.kt
  tretyakov/TretyakovMapper.kt
```

搬家清单（全部是 `ExploreRepository.kt` 现有的私有函数，逐个文件搬，不改逻辑）：

| 目标文件 | 搬走的符号 |
|---|---|
| `NgaMapper` | `classify` |
| `ClevelandMapper` | `hasWebImage` `ClevelandArtwork.toItem` |
| `VaMapper` | `classifyVa` `VaRecord.toItem` |
| `RijksMapper` | `rijksText` `rijksImage` `IIIF_SIZE_RE` `rijksSized` `rijksTitle` `rijksArtist` `rijksYear` `rijksAccession` |
| `GettyMapper` | `GETTY_IMAGE_RE` `gettyStrings` `gettyMeta` `classifyGetty` `GettyRecord.toItem` |
| `SmkMapper` | `classifySmk` `SmkItem.toItem` |
| `DpmMapper` | `HTML_TAG_RE` `DpmRow.toItem` |
| `SiMapper` | `SI_RESERVED_RE` `SI_WHITESPACE_RE` `siQuery` `siArtist` `siCategory` `SiRow.toItem` |
| `MiaMapper` | `miaImage` `MiaObject.isUsable` `MiaObject.toItem` `miaQuery` |
| `TretyakovMapper` | `classifyTretyakov` `TretyakovItem.toItem` |
| `MetMapper` | `classifyMet`（`JsonObject.arr/str` 两个工具函数放 `JsonExt.kt`） |

风险控制：`MuseumSourcesTest`（764 行）+ `MetExploreTest`（107 行）覆盖了这些 mapper；拆完只跑 `:app:testDebugUnitTest` 即可判定。**一次只搬一个馆，搬完跑测，绿了再搬下一个**——不要一次性全搬。

> **实际落地（比计划更省事）**：没有建 `explore/smk/` 这种子包，11 个 `*Mapper.kt` 全部留在 `data/repo/` 同一 package，成员从 `private` 改 `internal`。好处是零 import 改动、`MuseumSourcesTest` 对 `siQuery`/`miaQuery` 的 import 原样可用；等价于"加一个馆 = 加一个文件"。实测 `ExploreRepository.kt` 1131 → 783 行 / 54KB → 34.5KB，剩余部分是 11 个 `refresh*/search*` 编排方法 + 缓存层，mapper 已全部出离。代价：`classify` 是 Cleveland/Mia 共用的，落在 `ClevelandMapper.kt`（不是计划里的 `NgaMapper`），且 `metItems`/`gettyItems`/`luxWorkToItem` 因要联网留在仓库里——它们是"取数 + 映射"混合体，硬拆会引入回调，不划算。

### 4.2 数据管线：一个入口，四个子命令

现状：`scripts/` 里 34 个文件，读的人不知道该跑哪个。目标：

```
node scripts/seed.mjs build      # 从各馆索引重建 seed
node scripts/seed.mjs verify     # = 现在的 verify_seed + verify_all --fast
node scripts/seed.mjs rebalance  # = 现在的 rebalance_seed
node scripts/seed.mjs add --from smk --ids KMS4087,KMS608   # 半自动增收
```

`add` 子命令是最值钱的那个：给 uuid/accession → 抓元数据 → 下载 640px 预览给人看 → 生成描述骨架（画什么、光线、构图三段式）→ 跑 6 类不变量 → 写盘。现在这一步是手写的，一条 5–10 分钟。

### 4.3 小组件：两条通道，不是三条

上一轮为了让"被冻结后台任务"的机器也能出图，建了 worker / 前台 / 渲染三条通道。这个决定是对的，但要写进代码注释的是**不变式**，而不是"再补一条"：

- 唯一写入者：`WidgetImageStore`（一把 `Mutex` + 60s `RETRY_GAP_MS`）
- 预取优先：00:05 闹钟 + 20:00 预落盘（`next_*`）
- 兜底有界：`provideGlance` 最多 5s
- 任何新通道都要回答"它和 Mutex 的关系是什么"，否则不许加

---

## 5. 第四步：加速（Accelerate）

| 动作 | 收益 | 状态 |
|---|---|---|
| 配置缓存 + 构建缓存 + 并行 + 4G 堆 | 41s → 13s | ✅ 本轮已做 |
| 单测只跑 `testDebugUnitTest`（不跑 androidTest，无设备） | 3.9s | ✅ 现状 |
| R8 + `shrinkResources` 已开 | APK 3.86MB 稳定 | ✅ 现状 |
| baseline-prof.txt 已有，profileinstaller 已装 | 冷启动受益 | ✅ 现状 |
| 小组件源图 800px（不是 1000/1200） | 单张 166KB，下载/解码快 | ✅ 已做 |
| 预落盘（20:00 抓明天） | 零点换画零等待 | ✅ 已做 |
| **待测**：冷启动 TTID 基线 | 现在没有数字，无法优化 | 待做（需真机一次 `am start -W`） |
| **待做**：`ExploreRepository` 拆分后的编译增量 | 单文件 1131 行改一行要重编整个 `data.repo` | 待做 |
| **待做**：APK 体积归因 | v2.1 → v2.2 涨了 940KB，未归因（疑 icons-extended） | 待做 |

---

## 6. 第五步：自动化（Automate）

### 已落地：`scripts/verify_all.mjs`

一条命令回答"这个包能不能发"，三阶段：

1. **dataset**：365/365、id 连续、URL 与描述唯一、描述是展签体、方形像素占比 ≤5%（旧的 800×800 bug 会在这里爆）、机构 ≥8 且最大馆 ≤60%
2. **sources**：每个馆抽 2 张真图，Range 取前 2KB 验 JPEG 魔数；Range 被拒（Met 400）自动回落到整取前 8 字节
3. **app**：`:app:testDebugUnitTest` + 解 JUnit XML 汇总

```
$ node scripts/verify_all.mjs
[1/3] dataset … 9 institutions · largest hall 54% · 279 painters
[2/3] sources … 9/9 museums reachable (0.2s–2.2s)
[3/3] app … JUnit 178 tests / 0 failures
PASS — 365 paintings, 9 institutions, 279 painters
```

`--fast` 跳过 Gradle（约 25s），改完数据必跑。

### 待做

| 自动化 | 做法 | 收益 |
|---|---|---|
| pre-push 钩子 | `git config core.hooksPath .githooks`，钩子跑 `verify_all --fast` | 挡住"改数据不验图"的低级错误 |
| seed:add 向导 | 见 4.2 | 增收一件从 8 分钟降到 2 分钟 |
| 发布脚本 | `scripts/release.mjs`：bump version → assemble → aapt dump → apksigner → 复制到 `releases/` → 打印 SHA | 消除手工打包的 6 步 |
| 文档数字守卫 | `verify_all` 顺带校验 `smoke-checklist.md` 里的 tests/versionCode 与真实值一致 | 防止文档漂移（本轮就漂了） |

---

## 7. 内容：从 9 馆到 12 馆的配额表

现在的分布不是"多来源"，是"两家独大"。配额目标：**任一馆 ≤ 35%，前二 ≤ 65%，机构 ≥ 12**。

| 阶段 | 动作 | NGA | Cleveland | SMK | Getty | Rijks | 其它 | 前二占比 | 馆数 |
|---|---|---|---|---|---|---|---|---|---|
| 现状 | — | 197 | 95 | 13 | 18 | 6 | 36 | 80% | 9 |
| 本轮 | SMK +13（等量替换 13 个 NGA 冗余槽） | 197 (54%) | 95 | 13 | 18 | 6 | 36 | **80%** | 9 |
| P1 | 再替换 40 个 NGA 冗余槽：SMK +12、Rijks +10、Getty +8、Tretyakov +6、V&A +4 | 157 (43%) | 95 | 25 | 26 | 16 | 46 | 69% | 9 |
| P2 | 再替换 55 个：SMK +10、Rijks +8、Getty +10、Tretyakov +8、故宫 +15（先做深）、V&A +4 | 102 (28%) | 95 | 35 | 36 | 24 | 73 | **54%** | 9 |
| P3 | 新开 3 馆（每馆 8–12 件），同时替换 15 个 NGA | 87 (24%) | 95 | 42 | 40 | 30 | 71 | **50%** | **12** |

读法：这一步唯一没动的数字是 Cleveland 95 —— 它已经饱和且 API 干净，是最不该被砍的那一家。P1 换完仍有 69%，因为 40 个槽填不满 NGA 的 54%；把前二压到 65% 以下要在 P2 一次换 55 个（NGA 的"同画家第二件"冗余槽实测够用，69 位重复画家里 NGA 占大头）。

### 故宫为什么值得单独说

- 接口最快（0.25s），13,844 件绘画，是唯一能撑起"中国画"半壁的来源
- **但它不给作者与年代**：列表只有 `name`（如"郎世宁狮子玉轴"）、`dynastyName`（清）、`centerImage`、`aspectRatio`。作者要从 `suggestName` 前缀按白名单解析，年代只有朝代粒度
- 现册 5 件的 `artistEn` 是 `"宋 佚名"` 这类占位串（连王希孟都被写成佚名），`description` 是同一段模板套 5 遍 —— **这是内容债，不是内容**
- 结论：故宫要么做深（补详情接口、抓作者/材质/尺寸、重写 5 条描述），要么别再加量。半成品比没有更伤

### 明确不做

- Art Institute（403，Cloudflare 无解）
- Yale LUX（空响应）
- Minneapolis（无 800px 中间档，52MB 会打死小组件）
- `upload.wikimedia.org`（本网络不通；`met_mirror.json` 已被测试断言锁死在该域，不动）
- 把 365 扩到 400/500（会同时破坏 importer、`SeedDatasetTest`、`poem_corpus`）

---

## 8. 路线图

### P0 · 本轮已交付

- [x] Gradle 41s → 13s
- [x] SMK 13 件入册（8 → 9 馆，NGA 210 → 197），逐张看过图、描述按画面写；新增 `丹麦黄金时代` 块（5 件），并把只剩 1 件的 `学院派` 并进 `拉斐尔前派与学院派`（流派块 22 → 23）
- [x] `scripts/verify_all.mjs` 一键验收（三阶段，PASS）
- [x] 178 项单测全绿，`2.10 (15)` 出包

### P1 · 下一版（1–2 天）

| # | 动作 | 收益 | 成本 | 风险 |
|---|---|---|---|---|
| 1 | ~~**收藏**：`favorites` 表 + 详情页心形 + 时间线「收藏 · N」横条~~ **（2.11 已交付）** | 留存率最高的一刀 | 中（Room + UI + 1 套测试） | 低 |
| 2 | ~~拆 `ExploreRepository`（一次一个馆）~~ **（已交付：1131 → 783 行，11 个 `*Mapper.kt`，182 测全绿）** | 加馆变成加文件 | 中 | 中（有 764 行测试兜底） |
| 3 | 再替换 40 个 NGA 冗余槽（配额表 P1 行：SMK +12、Rijks +10、Getty +8、Tretyakov +6、V&A +4） | NGA 54% → 43% | 高（40 条描述） | 低 |
| 3a | **已完成 40/40**：SMK 12（`p1-smk`）+ Getty 8（`p1-getty`）+ V&A 4（`p1-va`）+ 特列季亚科夫 6（`p1-tretyakov`）+ 荷兰国立 10（`p1-rijks`）— NGA 197→157、SMK 13→25、Getty 18→26、V&A 8→12、特列季亚科夫 17→23、荷兰国立 6→16、新增 `丹麦现实主义` 9 件、`样式主义` 5→6、`拉斐尔前派与学院派` 9→11、`巡回展览画派` 16→20、`荷兰黄金时代` 18→28 | NGA 43.0%，前二 69.0% | 每批约 3 小时 | 低 |
| 3b | **已按用户口径执行**：后 10 槽动的是"该画家在 NGA 唯一一件"的藏品，被换下的是莫奈《国会大厦》、雷诺阿《沙图划船者》、米勒《浴者》、塞尚《静物》、毕沙罗《意大利大道》、西斯莱《马尔利洪水》、高更《Te Pape》、雷东《潘多拉》、基尔希纳《伞下两女孩》、贝洛斯《拳台》——十位画家都仍在其他馆有作品。换来的是荷兰国立顶级藏品（《夜巡》《犹太新娘》《倒牛奶的女仆》《代尔夫特小街》等） | 有取舍，已确认 | 一次策展取舍 | 中 |
| 4 | `scripts/seed.mjs` 四合一 + `add` 向导 | 增收效率 ×4 | 中 | 低 |
| 5 | 归档 12 个一次性脚本 + 4 个中间 JSON | 仓库瘦 1.2MB，读的人不再迷路 | 低 | 低 |

> **P1 实施前的两个实测修正（2026-11-27，先于动手）**
>
> **(a) 40 个槽里有 10 个不是"冗余槽"。** 按"每位画家至少留一件"计算，NGA 197 件里可回收的同画家冗余槽只有 **30** 个（167 位画家里 30 位有 2–4 件：科尔 4、维米尔 3、其余 28 位各 2）。要凑 197→157 必须额外砍掉 10 个"只有一件"的画家。可选名单是 115 个 NGA 单件画家里最边缘的 10 位；砍画家还是把 P1 目标改成 167（NGA 45.8%）需要在动手前定，因为配额表 P1 行（157 / 43%）是按 40 槽算的。
>
> **(a') 后来的计数修正：真正可用的池子是 35，不是 0。** `apply_swaps.mjs` 的"画家不消失"判定看的是**全库**，不是本馆——所以一个 NGA 槽只要画家在克利夫兰 / Getty / V&A 还有作品，就仍然可退役。30 个同馆冗余槽用完之后，还剩 35 个"该画家在 NGA 唯一一件"的槽；本轮按用户确认动了其中最不影响主线的 10 个，代价是 NGA 失去这十位画家的唯一入口（画家本身仍在库里）。
>
> **(b) 抽查发现 3 行 NGA 记录的画家名是错的，画本身没错。** #68 标成"胡塞佩·德·里贝拉《The Café Singer》1876"——图是一幅 1876 年的咖啡馆演唱场面，签名 `R. K…`，不是里贝拉（他 1652 年就去世了）；#124 标成"于贝尔·罗贝尔《Catharine》1913"——图是罗伯特·亨利（Robert Henri）签名的儿童肖像，而亨利正是 1913 年画过《Catharine》；#171 标成"约翰·马丁《Saint Simon》约1315"——图是一块金底中世纪木板圣像，铭文 `SANTUS SYMON`，与 19 世纪的马丁无关。三行的 `description` 都是按错误画家名批量生成的，因此**换名不能只改字段，描述也要重写**。三行都是"该画家唯一一件"，正好落在 (a) 的退役池里——最省事的处理是借本轮 40 槽把它们换成别馆真迹，而不是逐行考据。#124 例外：改标为罗伯特·亨利、`美国现实主义与印象派`，是本轮白捡的一件美国现实主义作品（但同样需要重写描述）。
>
> 结论：**NGA 的 `artist` 字段不可全信**。真正的修法是给 seed 加一条自动核对（画家生卒年 vs `year`、签名/馆方文本 vs `artist`），否则同类错误会在下一轮扩容里继续混进来。


### P2 · 结构（3–5 天）

| # | 动作 | 收益 | 风险 |
|---|---|---|---|
| 1 | **诗画配对改造**：诗句池（≥365）+ `mood` 标签 + 贪心配对，把 `poems.size == paintings.size` 放宽为 `poems.size >= paintings.size` + `pairIndex` 映射 | 解锁扩容到 500+；配对质量从"随机"到"有意象" | 高：动 importer + 3 套测试 + 全部 365 条 `pairIndex` |
| 2 | 故宫做深：详情接口 + 作者/材质/尺寸 + 重写 5 条描述 | 中国画比重与可信度 | 中：详情接口未通，需再探 |
| 3 | 新开 3 馆（配额表 P3） | 12 馆、NGA 31% | 中：每馆一次可达性验证 |
| 4 | 冷启动基线（`am start -W`）+ APK 体积归因 | 有数字才能谈优化 | 低：需真机一次 |

---

## 9. 发版风险与验收口径

**2.10 装上去之后会发生什么**

1. 首启会重导入（`SeedImporter` 的 SHA-256 摘要变了，`REPLACE` 就地更新 365 行），约 0.3–0.5s，一次性
2. **今天的画会变**：轮换顺序是 `DailySchedule.order(dataset)` 的函数，数据集变了顺序就变。这是数据升级的正常代价，不是 bug
3. 小组件会在下一次刷新时取新图；如果这天恰好轮到 SMK，首图下载 276–481KB（比 NGA 的 166KB 重，仍在 800px 预算内）

**验收口径（Definition of Done）**

- `node scripts/verify_all.mjs` → `PASS`
- 装机后：今日页出画、详情页三家信息齐全、小组件出画且右侧仍为黑砖展签、零点换画正常
- 若小组件仍空：看占位左下角状态行（取图中…／无网络／取图超时 HH:mm／取图失败 code／图片无法解码）——这一行就是判据

---

## 10. 一句话

这个项目的功能面已经相当完整，真正的成本在**构建速度、内容配额、单文件结构债**三处；而唯一被历史锁死的产品上限，是"365 句诗必须等于 365 幅画"。按上面的顺序动，先删、再简、再快、最后自动化——不要反过来先优化一个本该不存在的东西。
