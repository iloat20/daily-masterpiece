# scripts/archive

一次性脚本的存放处。它们完成过真实工作（2.5 的母版尺寸重测、Met 图片修正、
特列季亚科夫 1,763 件全馆扫描、Yale Lux 版权解析的第一次修正），但**今天没有任何
live 引用**：`scripts/seed.mjs`、`build_curated_seed.mjs`、`build_thematic_collections.mjs`
都不再调用它们。

归档判断依据（2026-11-27）：

- `build_curated_seed.mjs` 的 `met` 条目是「从 seed 原样重指」，不再需要 `fix_met_images.mjs`；
- `collections.json` 的唯一入口是 `build_thematic_collections.mjs`，旧 `build_collections*` / `expand_collections` 停用；
- `fix_tretyakov_works.mjs` 与 `scan_tretyakov.py` 服务于已退役的 `build_v3_seed.mjs`；
- `yale_lux.mjs` 的解析逻辑已内化到 `ExploreRepository` + 主题展构建；
- `check_versions.sh`、`preview_share_card.py` 是人工核对/预览工具，非数据管道。

不要直接运行这里的脚本；需要其中某段逻辑时，先读它，再把逻辑搬进 live 脚本。

`m1_curated.json` / `m1_curated_poems.json` 是 M1 时代的策展清单，只作历史对照——
当前策展清单在 `scripts/seed_canon.mjs`。
