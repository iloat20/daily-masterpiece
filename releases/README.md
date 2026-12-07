# Releases

只保留当前可安装构建，历史版本在 Git 提交中查。

| 文件 | 版本 | 说明 |
|---|---|---|
| `DailyMasterpiece-v2.17.0-arm64.apk` | 2.17.0 / 47 | 当前发布构建，arm64-v8a，targetSdk 37，V2 签名 |

APK 默认不纳入 Git；`releases/*.apk` 已忽略，仅当前文件被放行。归档新构建时只 `git add -f` 单个文件，并在提交说明里写原因。
