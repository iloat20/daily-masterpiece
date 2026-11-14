## 最小化原则
- 围绕用户原始目标，在项目职责范围内采用满足要求的最小充分方案，优先复用已有协议、契约和工具。将修改、验证及新增产物限制在完成当前任务所必需的范围，保留适用协议要求的核验、批准和必要保护。
- 每一步继承结论时，也继承它的假设、不确定性和适用范围；每次扩大修复范围，都重新对照原始目标和项目职责。
- 发现可复现问题后，先核定其对当前目标的实际影响及责任归属，再决定是否修复。禁止仅因问题存在就扩大项目职责，或为穷尽假设风险而重复实现语言运行时、操作系统或依赖组件的既有保障，或进行未授权的网络访问。

## 特展数据约定（2026-11-15 起）
- 用户决定改为「一题一展」：12 个明确艺术史主题，**每展恰好 30 件、全年 360 幅全局不重复、全部署名名家**，题文与作品同主题。旧「一馆一展」与 10 月克利夫兰「纸上作品」替代展已退役。
- `app/src/main/assets/collections.json` **只能**由 `scripts/build_thematic_collections.mjs` 生成（纯离线、确定性、幂等，输入 `seed_paintings.json` + `nga_paintings.json`，`--dry-run` 只试算）。任一展不足 30 件、出现重复作品或不可达 URL 会直接构建失败——不要放宽过滤去凑数。
- 不要用旧的 `build_collections_v3.mjs`（会调 Yale Lux）或 `expand_collections.mjs`（只补旧馆别展件数）生成数据，它们仅作历史留存。
- 特展图片必须来自已实测可达的馆方 CDN / NGA IIIF；`upload.wikimedia.org` 在构建机不通，`collections.json` 里不要出现 Commons URL。
- 改动 `ExhibitionImageCache` 的容量或版本时要对照当前作品总数（360 幅 / `v2` / 180MB / 420 文件）；改 Coil 本地 `File` 链路需同步 `app/proguard-rules.pro` 的 keep 规则，并用 release `mapping.txt` 核验类未被混淆。
