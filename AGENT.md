## 最小化原则
- 围绕用户原始目标，在项目职责范围内采用满足要求的最小充分方案，优先复用已有协议、契约和工具。将修改、验证及新增产物限制在完成当前任务所必需的范围，保留适用协议要求的核验、批准和必要保护。
- 每一步继承结论时，也继承它的假设、不确定性和适用范围；每次扩大修复范围，都重新对照原始目标和项目职责。
- 发现可复现问题后，先核定其对当前目标的实际影响及责任归属，再决定是否修复。禁止仅因问题存在就扩大项目职责，或为穷尽假设风险而重复实现语言运行时、操作系统或依赖组件的既有保障，或进行未授权的网络访问。

## 特展数据约定
- `app/src/main/assets/collections.json` 的 10 月是用户指定的克利夫兰「纸上作品」替代展（`cleveland-paper`）。`scripts/build_collections_v3.mjs` 会调 Yale Lux 并把它换回透纳展，**未经用户明确同意不得正式运行**（`--dry-run` 可以）。
- 只为特展补作品、改件数时，用纯离线且幂等的 `scripts/expand_collections.mjs`；它冻结 `id / title / note / month / tagline`，只增删作品并保持年代有序。
- 特展图片由 `ExhibitionImageCache` 预缓存、`CachedArtworkImage` 以本地 `File` 优先显示。改动这条链路需同步 `app/proguard-rules.pro` 中的 Coil keep 规则，并用 release 包的 `mapping.txt` 核验类未被混淆。
