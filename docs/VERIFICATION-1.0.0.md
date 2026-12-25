# 律学表 1.0.0 · 验证记录

日期：2026-12-25（Asia/Shanghai）。所有命令均在本机验证；下面是可核对的关键证据。

## 构建产物

| 项目 | 结果 |
| --- | --- |
| APK | `dist/study-reminder-1.0.0-release.apk` |
| 字节数 | 2,610,699 |
| SHA-256 | `AEFCDF6EDD6C752C0F6488D14EB37521FBFD83DAAB05B4EC4C8C9460A2A18B25` |
| versionCode / versionName | 10 / 1.0.0 |
| minSdk / targetSdk / compileSdk | 26 / 34 / 34 |
| aapt2 label | 律学表 |
| apksigner | v2: true；Signer #1 DN `CN=LawStudy, OU=Local, O=LawStudy, L=Local, ST=Local, C=CN`；证书 SHA-256 `0781c63330fea66dde110e027e1432f444e2bfbfa6eac4085c9d98fcfd85fe6e` |
| 构建 | `assembleDebug` / `assembleRelease` 成功；release 已跑 R8 minify + shrinkResources + lintVitalRelease |
| JVM 测试 | **37 tests / 0 failures / 0 errors**（ASCII 镜像路径中运行） |

## 单元测试

- 原 23 个：`AlarmTimeCalculatorTest`、`PlanTextParserTest`。
- 1.0.0 新增：`StatsCalculatorTest`（5 个统计计算测试）、`ImportTableTest`（CSV 引号/换行、时间列、
  合并时间列、数字 Excel 小数、缺表头、最小 XLSX、无 cell r 引用共 6 个）、
  `AlarmTimeCalculatorTest.nextPrimarySkipsTasksManuallyCompletedForThatDate`、
  `PlanTextParserTest.ignoredLinesBecomeLineNumberedEditableIssues`、`validSampleHasNoIssues`。
- 在独立的 ASCII 路径镜像副本中执行：

```powershell
gradle.bat --no-daemon --console=plain testDebugUnitTest
```

结果：`BUILD SUCCESSFUL`；汇总所有 `TEST-*.xml`：tests=37, failures=0, errors=0。

## 真实提醒与通知动作（LDPlayer 14，XIAOMI 2509FPN0BC，Android 14）

1. 将任务 `user_my35bk7q` 的 start/end 临时改为 23:33 / 23:35，启动 App 后按 HOME 等待。
2. 23:33:00.008 `ReminderReceiver: fired user_my35bk7q START`；通知记录：
   - `pkg=com.example.studyreminder` `importance=4` `channel=study_reminders_v2`
   - `actions=2`、`[0] "已完成"`、`[1] "5 分钟后"`
   - 有 `fullscreenIntent=PendingIntentRecord{...startActivity...}`。
3. 截图 `screenshots/1.0.0/11-notification-actions.png` 显示亮屏桌面上的 heads-up 横幅和两个按钮。
4. 点「已完成」后 `lawstudy_progress.xml` 中 `2026-12-25` 集合多了 `user_my35bk7q`，该通知从
   `dumpsys notification` 消失（只剩后台守护通知）。
5. 另一个任务 `custom_01_r98ml7` 结束/开始临时设为 23:38/23:36：23:38:00.005 `fired ... END`，
   23:36:00.009 `fired ... START`；点「5 分钟后」后通知立即消失，AlarmManager 新增：
   `RTC_WAKEUP ... origWhen=2026-12-25 23:41:43.270 ... com.example.studyreminder`。
   23:41:43.275 `ReminderReceiver: fired custom_01_r98ml7 START`，notification 重新出现（actions=2）。
6. 这说明：AlarmManager→ReminderReceiver→Notification、动作广播、完成状态、 snooze 重弹都闭环。

## 品牌页与权限

- 小米 / LDPlayer：品牌标题 `小米 / Redmi / POCO · 小米 Android`；
  `BrandDefaults` 将 8 条任务全屏强提醒设 true、keeper=true、`brand_profile_applied=xiaomi`；
  `brand_setup_seen` 自动写入；4 个小米专属检查项（悬浮通知（横幅）、后台弹出界面/锁屏显示、
  自启动/省电策略、通知过滤）在 UI 可见。截图 `03-brand-setup-xiaomi.png` / `04-brand-hints-xiaomi.png`。
- 点「按品牌顺序打开设置」实测的焦点顺序：
  1. `com.android.settings.fuelgauge.RequestIgnoreBatteryOptimizations`
  2. `com.android.settings.Settings$ZenAccessSettingsActivity`
  3. `com.android.settings.Settings$AppNotificationSettingsActivity`
  4. 两次 `com.android.settings.spa.SpaActivity`（MIUI 专用 intent 不可解析时回退应用详情）
  5. `AppNotificationSettingsActivity`
  6. 返回 `BrandSetupActivity`，Toast 提示打开完成。
- fresh install Pixel 6 API34 AVD：Tutorial → BrandSetupActivity 自动出现；返回后 `Allow 律学表 to send you
  notifications?` 运行时请求；允许后出现应用内“允许精确闹钟”对话框（按钮：暂不 / 去设置）。
- 提醒可靠性页（API34，`screenshots/1.0.0/18-reliability-center.png`）：通知权限/提醒横幅/全屏通知/后台守护为正常，
  精确闹钟/电池优化/勿扰例外为待处理（当时仅点暂不），并显示 shown → completed → skipped_done 的日志行。

## 导入 / 编辑 / 撤销 / 错行

- 粘贴示例：`8 条安排 · 18 个提醒点 · 点按可编辑`；点第一条进入草稿编辑器（更多菜单隐藏），
  给标题加 X 保存后预览为“准备开始上午学习X”，出现「撤销」；撤销后恢复原标题。
- 点第一行 × 后 `7 条安排 · 17 个提醒点`，出现撤销；再次撤销恢复 8 条 / 18 点。
- 清空后输入 `TestIssuePlan` / `08:00-08:40 English` / `bad line` / `25:99 invalidtime`：
  预览为 `1 条安排 · 3 个提醒点`，问题清单为
  `第 3 行 · 没有识别到时间，已忽略｜bad line`、`第 4 行 · 没有识别到时间，已忽略｜25:99 invalidtime`。
  （反向时间在 JVM 测试里覆盖“结束时间需要晚于开始时间”。）
- CSV（`tools/make_import_fixtures.py` 生成）：经系统文档选择器选 `csv-test.csv` 后，
  标题 `csv test`，两条 `CSV 数学` / `CSV 周复盘`，2 条 / 6 个提醒点。
- XLSX：最小 OOXML 里有数值时间 0.7916667 / 0.8333333，初版因无 `r="A1"` 导致表头读空；
  修复 `XlsxReader`（缺引用时按列序连续）后选 `xlsx-test.xlsx` 得 2 条 / 4 点：
  `Excel晚自习`（周一至周六 19:00–20:00）、`Excel睡觉提醒`（每天 22:30）。

## 计划库 / 备份 / 任务 CRUD

- 保存当前计划 → `lawstudy_plans` 中有计划；计划库显示
  `8 条 · 粘贴文本 · 12-25 23:13` 与「载入 / 删除」。
- 导出备份：系统 `ACTION_CREATE_DOCUMENT` 预填 `lvxuebiao-backup.json`；保存到 Downloads 后大小 7196 字节（JSON UTF-8），
  读取校验 `format=lawstudy-backup, version=1, tasks=8, savedPlans=1, settings.theme=system`。
- 导入：另存一份把 `planTitle` 改为“备份恢复测试计划”、`theme` 改为 `glass` 的测试文件，
  经系统文件选择器导入 → `MainActivity` 重建，首页抬头变为“备份恢复测试计划”，
  `lawstudy_prefs.xml` theme_mode=glass；旧 demo 的预置数据/test状态只在本机 LDPlayer 使用。
- 新建任务：点 `＋ 新建学习任务` 出现默认 `新学习任务`，标题可编辑，完成标准 `完成「新学习任务」，08:40 结束。`；
  保存后设置中心任务数 8 → 9，新任务在列表中；点开→更多→复制得到 `新学习任务 副本`；
  更多→删除→确认，列表回到 9 条（原任务+副本删除后回到原数量），载入下一条任务。
- 备份/恢复：主题、已保存计划、完成记录、设置随 JSON 一起恢复，导入后按新状态重建任务栈（CLEAR_TASK）。

## 主题与大字体

- 设置页三张主题卡片：晨雾玻璃 / 纸墨荧光 / 跟随系统；点纸墨 → `theme_mode=paper`，
  UI `resources.configuration.uiMode=20 type=4(TV) night=16(NO)`、`bg=f6f1e5`；
  系统切换夜间后仍显示纸墨暖纸（强制 NO）。截图 `12-paper-theme.png`。
- 点跟随系统 → `theme_mode=system`；`cmd uimode night yes` 后 Activity 自动重建，
  `uiMode=33 type=1 night=32`、`bg=0b0f1a`，深色设置页/首页截图 `13`、`14`；
  `cmd uimode night no` 即回浅色玻璃。
- 系统字体 `settings put system font_scale 1.3`：首页与设置中心截图、滚动到任务列表仍然可读，
  无严重裁切；未测 1.5× 以上。

## 桌面小组件（Pixel 6 API34 AVD，Pixel Launcher）

- 全新安装→教程→BrandSetup→允许通知后，设置 → 滚动 → 桌面小组件 → `requestPinAppWidget`：
  Pixel Launcher 的 AddItemActivity 出现，显示 4×2 预览、尺寸与说明；点 `Add to home screen`。
- 桌面固定后首次渲染：`律学表 · 下一项 / 准备开始上午学习 / 明天 07:50 · 距下一项 8:04:33`；
  倒计时是 Chronometer，截图 `08-widget-next.png`。
- 将 `weekday_english` 临时调到当天 23:48–23:50 后回桌面：显示
  `英语单词+政治选择题 / 23:48–23:50 · 距下一项 01:41` 和右上「✓ 完成」（截图 `09`）。
- 点「✓ 完成」：`lawstudy_progress.xml` 写入 `2026-12-25: weekday_english`；
  组件立刻更新为 `准备开始上午学习 / 明天 07:50`，完成按钮随之隐藏（截图 `10`）。
- 注意：`uiautomator dump` 在 Pixel Launcher 桌面偶尔返回上一个 Activity 的节点；
  上述小组件步骤用真实 `screencap` 截图与进度文件交叉验证。

## 发布签名的重新生成

```powershell
$env:JAVA_HOME='<jdk17>'
.\gradlew.bat --no-daemon --console=plain assembleRelease
& "$env:ANDROID_HOME\build-tools\34.0.0\apksigner.bat" verify --verbose --print-certs `
  app\build\outputs\apk\release\app-release.apk
```

签名密钥是本地生成并保存在交付目录 `release/` 的 4096-bit RSA 自签证书（不随公开仓库发布）；不依赖 Play App Signing。
以后每次发版请先备份该密钥/口令；不要在没有密钥的情况下用 CI 的 debug APK 覆盖正式版。
