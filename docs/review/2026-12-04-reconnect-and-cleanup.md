# 第二轮处置：接回三家馆 + 清理 releases + 其余审计项

日期：2026-12-04
项目：`milan`（每日一画，`com.dailymasterpiece.app`）
基线：2.16.1 / 40（第一轮审计构建）
交付：2.16.2 / 41，`releases/DailyMasterpiece-v2.16.2-arm64.apk`

---

## 一、按你的三个决定执行

### 1. “1 接回”：SMK、史密森尼、耶鲁重新进入产品

三家现在同时出现在：

- `Wings.all` 的博物馆切换器（13 家）；
- `MuseumDoors` 的门排注册表（13 张门图，12 扇可见）；
- `Discovery.wingOf` 的详情页馆藏/作者深链；
- `ExploreRepository.SEARCH_ALL_SOURCES` 的全馆检索（13 家）。

各馆的实际取数路径：

- **SMK（丹麦国立）**：原有 `SmkApi` 恢复使用，`SmkMapper` 与 `refreshSmk` 本就在仓库里；门图取 Hammershøi《Aften i stuen》，API `found=54,478`，缩略图 HTTP 200。
- **史密森尼**：恢复 `SmithsonianModule.isConfigured`；`SiMapper` 新增 `siSized()`，把 IDS 原图统一改成 `&max=800`（卡片）与 `&max=2400`（详情），不再让 1.2 MB 原图直接进列表；门图也改用 `max=800`。无 `SI_API_KEY` 时门排隐藏该馆，但代码路径仍保留。
- **耶鲁**：LUX 端点仍被 CloudFront WAF 以空 202 challenge 拦截，无法恢复实时搜索。处理方式是**双路径**：
  - `refreshYale` / `searchYale` 仍先走 LUX；
  - LUX 抛错或返回空结果时，回退到新增的 `YaleIndex`（`assets/yale_24.json`，24 件 YCBA 公有领域油画，逐件 IIIF manifest 已核验 HTTP 200）；
  - 这样 WAF 恢复后自动回到实时搜索，当前则至少有稳定可浏览的 24 件精选。

门图新增 `museum_smk.webp`、`museum_si.webp`、`museum_yale.webp`，总门图 13 张 / 约 228 KB（原 10 张 / 约 196 KB）。`MuseumDoors.visible` 仍是 12 扇：Nationalmuseum 的 187 件低于 500 件门槛；史密森尼另受 API Key 开关控制。

### 2. “2 只留一二个”：releases 从 42 个收到 2 个

- 本地只保留 `DailyMasterpiece-v2.16.2-arm64.apk` 与 `DailyMasterpiece-v2.16.1-audit-arm64.apk`，合计 7.4 MB（原 42 个 / 157.8 MB）。
- 其余 40 个 APK 已从工作区删除；20 个此前被跟踪的 APK 已 `git rm --cached`，不再进版本库。
- `.gitignore` 去掉了 `!releases/*.apk` 反向放行，改为 `releases/*.apk` 全部忽略；新增 `releases/README.md` 说明保留策略。

### 3. “其他的你来修复”

本轮额外修掉：

| 项 | 落点 |
|---|---|
| 应用图标仍是系统相册图标 | 新增 adaptive icon（`mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml`、`ic_launcher_foreground.xml`、`ic_launcher_monochrome.xml`），深底 + 金框 + 山形/日轮 + 朱印 |
| 通知小图标是系统相册图标 | `DailyNotifier` 改用 `R.drawable.ic_stat_artwork` 白色剪影 |
| 没有备份规则 | `allowBackup=true`，`backup_rules.xml` / `data_extraction_rules.xml` 只备份 Room 数据库与 DataStore 设置，排除图片缓存/相册 |
| 小组件每次回前台都重渲染 | `WidgetSchedule.refreshIfStale` 的 ready 分支只 `prewarmIfNeeded`；主题切换由设置页补一次 `refreshNow` |
| 小组件零点双路径 | `AlarmManager` 仍在 00:05 换日；周期 Work 改为 01:00 兜底 |
| `ImageWarm` 每次冷启动全量重跑 | 用 `image_warm.day` 记录当天已预热，worker 成功才写；跨午夜按启动日记录 |
| 时间线 30 次串行取画 | `DailyRepository.picks(days)` 单次批量；`PoemDao.getByIndexes` 一次查完 30 句诗 |
| 分享卡每次重新下载母版 | `ShareComposer` 先读 `DailyImageCache.cachedFile`，未命中才联网 |
| 下载失败无提示 | `DetailUiState.downloadFailed` + 详情页“下载失败，检查网络或相册权限” |
| NGA / Nationalmuseum 两份索引逐行重复 | 抽 `StaticPaintingIndex`，两者变为薄子类；新增 `YaleIndex` 复用同一套 browse/search |
| 旧探索缓存 `source` 无冒号的行只能等 30 天 | `ExploreDao.deleteLegacySourceKeys()` + 首次 `cached`/`store` 一次性清理 |
| 故宫门图数 13,845 vs 实际 13,844 | README 与 `MuseumDoors` 统一为 13,844 |
| README / NOTICE / Legal / PRIVACY 过期数字 | 10→13 张门图、9→12 扇、196→228 KB、七个→八个 JSON、SMK/Yale 撤展文案、UA 版本、备份说明 |
| 空 `res/layout`、临时探测文件、历史脚本与 230 MB 原型工具 | 删除 `res/layout`、根目录 `m_*.json` / `si.json` / `out.*` / `bing.html` / sitemap 等；删除 `scripts/archive`、`scripts/probes`、`scripts/swaps`、`tools/hand-me-downs-workers` |
| 无 `.gitattributes`，每个文本文件报 CRLF | 新增 `.gitattributes`（文本 LF，APK/WebP/JPG/PNG binary） |

`ThemeColors.accent2` 已删除（无读取者）；`DailySelector.poemIndex` 与 `CollectionIndex.forCalendarMonth` 仍被单测当作契约使用，保留。

---

## 二、验证

- `:app:testDebugUnitTest`：**260 tests / 0 failures / 0 errors**（39 suites；新增 `YaleIndexTest` 3 项、`YaleDatasetTest` 2 项、门排接回断言 1 项）。
- `:app:lintDebug`：**37 issues = 34 warnings + 3 hints，0 error**（原 35；新增的 monochrome 图标警告已通过补 `<monochrome>` 消除）。
- `:app:assembleRelease`：成功。
- APK：`releases/DailyMasterpiece-v2.16.2-arm64.apk`，**3,905,120 B**，SHA-256 `19270F04FC7623562BAA682CAC6C96579A666EAEA5B66F280FD46614DBF2E2F6`；`aapt2` 核验 `versionCode=41`、`versionName=2.16.2`、`minSdk=26`、`targetSdk=35`。

未做真机验证：当前环境没有 adb 设备/模拟器，门图观感、备份恢复、Android 8–9 相册授权仍只到编译 / lint / 单测级。

---

## 三、留给你审查的剩余项

1. **Yale 的 LUX 端点仍被 WAF 拦截**：这是外部服务行为，不是代码缺陷。现在的 24 件精选是可靠下限；若你希望产品展示“耶鲁全馆”，需要另找可用的 Yale 数据源或申请 API，当前没有可验证的公开入口。
2. **史密森尼依赖 `SI_API_KEY`**：`local.properties` 有 40 字符 key；无 key 时门排隐藏，但 `SEARCH_ALL_SOURCES` 仍会尝试该馆（会以 degraded 形式失败）。若希望无 key 时彻底不查，可把该馆从搜索源条件排除，但这会破坏 `Wings.all == SEARCH_ALL_SOURCES` 的现有锁步测试，需要一起改。
3. **`allowBackup=true` 是默认选择**：只备份数据库与 DataStore；如果你希望完全关闭系统备份，把 Manifest 改成 `false` 并删两个 XML 即可。
4. **`MuseumDoors` 的 Yale 库存写 70,000（YCBA 馆藏口径）**，实际随包可浏览 24 件；门卡不显示件数，所以 UI 不会直接暴露这个差异。若你希望写 24，则它会低于 500 件门槛而隐藏入口，需要同时调整门槛规则。
5. **仓库仍有约 202 个未提交条目**（含本轮改动、第一轮改动、被删除的跟踪 APK / 历史脚本、以及大量文本文件的 CRLF 差异）。我没有擅自提交；`.gitattributes` 已就位，若要一次性收敛行尾，可执行 `git add --renormalize .` 后单独提交。
6. **`scripts/apply_swaps.mjs` 与 `tools/luxy/`** 未删：前者是旧换片流程的入口，后者是 LUX/YCBA 的探测工具，均不随 APK 分发；如果你确认不再用，我可以下一轮清掉。
7. **无真机 UI 验证**：自适应图标、通知剪影、门图 13 张的实际显示、备份/换机恢复都未在设备上点过。

---

## 四、产物

- 新 APK：`releases/DailyMasterpiece-v2.16.2-arm64.apk`
- 对照 APK：`releases/DailyMasterpiece-v2.16.1-audit-arm64.apk`
- 本报告：`docs/review/2026-12-04-reconnect-and-cleanup.md`
- 第一轮报告（保留原样，顶部加了第二轮指引）：`docs/review/2026-12-04-project-audit.md`
