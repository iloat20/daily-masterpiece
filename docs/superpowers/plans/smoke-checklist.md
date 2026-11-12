# 每日名画 · M1 集成冒烟清单

无模拟器/真机接入，以下项需在设备上执行（`connectedDebugAndroidTest` + 手动）。构建与 23 项单元测试已全部通过（见下）。

## 自动化状态
- `./gradlew clean testDebugUnitTest`：23 tests / 0 failures / 0 errors（DailySelector 5、CommonsImage 4、ArtworkRepository 3、DailyRepository 2、ExploreFilter 6、Theme 3）
- `./gradlew assembleDebug`：BUILD SUCCESSFUL，产出 `app/build/outputs/apk/debug/app-debug.apk`
- `compileDebugAndroidTestKotlin`：通过（SeedImportTest / SettingsRepositoryTest / AppNavTest 已编译，未在有设备上运行）

## 设备connected测试
- [ ] `adb devices` 接入设备/启动模拟器（建议 API 33+ 以测通知权限）
- [ ] `./gradlew connectedDebugAndroidTest` → AppNavTest(2)、SeedImportTest(1)、SettingsRepositoryTest(3) 全绿

## 手动冒烟（逐项）
- [ ] 首次启动：种子导入完成，今日页显示《麦田与柏树》(随日期) + 配诗词句
- [ ] 今日页 ‹ › 回溯：日期/画作/诗词同步变化；「回到今天」复位；未来箭头禁用
- [ ] 期号显示 1–365，随日期变化
- [ ] 点「查看详情」→ 详情页：大图 + 元数据 + 简介 + 诗句赏析
- [ ] 详情「下载原图」→ 进度 → 「已保存到相册」；相册 `Pictures/每日名画/` 出现文件，为原图分辨率（数百 KB–数 MB，长边约 4000–5600px）
- [ ] 断网重试：下载/探索失败时不崩溃，探索显示缓存或「重新加载」
- [ ] 时间线：日历条近7天 + 过往列表缩略图 + 已读点；点任一格/行跳转今日并回溯到该日；「回到今天」
- [ ] 探索：Cleveland 实时加载缩略图；搜索(如 monet/hokusai/德加)、分类筛选(油画/版画/中国画/其他)；点进探索详情可下载高清
- [ ] 设置：三主题即时切换全局换肤（墨色/纸本/青绿）；杀进程重进主题/推送时间/画质保留
- [ ] 推送开关：关后不再收到；改时间后调度更新；Android 13+ 首次启动弹通知权限
- [ ] 离线：断网下今日/时间线/设置正常；已缓存画作图可看
- [ ] 三主题下各页面无溢出/裁切（窄屏 360dp 尤其今日/详情）

## 已知限制（M1）
- 数据集 7 幅（每日推荐约 7 天一循环）；扩到 60/365 为 M2 内容冲刺
- 探索页 M1 仅 Cleveland（Met 图片在本网络被阻断，AIC 被 Cloudflare 拦截）
- archive 主题诗句暂横排（竖排为 M2 打磨项）