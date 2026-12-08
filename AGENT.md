# AGENT

本文件是仓库唯一的根代理契约。开始工作前只读 `docs/agent/INVARIANTS.md`；可执行规则已经在测试、lint、Gradle 配置和 `docs/agent/ENFORCEMENT.md` 中，不要在这里复述。

## 交付前必须执行

1. `node scripts/agent/checks.mjs`（禁用写法、死代码、公共 API 基线）
2. `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug`
3. 改动发布物时：`.\gradlew.bat :app:assembleRelease`，随后 `node scripts/agent/skills/release.mjs`
4. 改动任何面向前代理的 Markdown 时：`python scripts/agent/audit_agent_text.py`
5. 不确定该跑哪些：`node scripts/agent/review.mjs`（按改动路径列出必跑门禁，`--run` 逐个执行）

## 规则落点

- 依赖版本只写 `gradle/libs.versions.toml`；构建逻辑只写 `app/build.gradle.kts`。
- 能用类型、lint、测试或构建脚本表达的规则，必须写在那里，不得新增说明文字。
- 新判断先问：自动检查能否捕获？能，则不写；不能，才写进 `docs/agent/INVARIANTS.md`，并保持该文件不超过 12 KB。
- 不得新增第二份根规则、技能说明或“代理须知”；本文件、`docs/agent/INVARIANTS.md` 与 `docs/agent/ENFORCEMENT.md` 是全部规范入口。

## 非规范文本

`README.md`、`NOTICE.md`、`PRIVACY.md`、`releases/README.md` 面向用户/法务。历史审计、旧计划、旧架构报告已删除；需要溯源时读 Git 提交，不要把历史文本带回仓库或代理上下文。
