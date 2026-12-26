# 律学表 · Android 1.0.1 正式版

把学习计划粘贴进来，自动排成一张会响、会记住进度的学习表。  
Kotlin + XML 原生 Android；**本地离线、无账号、免费无广告**，数据只保存在本机。

GitHub：[zw123q/lvxuebiao](https://github.com/zw123q/lvxuebiao) · 
[Releases 发布页](https://github.com/zw123q/lvxuebiao/releases/latest)

![律学表 1.0.0 主视觉](docs/visuals/01-hero.png)

## 直接安装

- APK：[`dist/study-reminder-1.0.1-release.apk`](dist/study-reminder-1.0.1-release.apk)
  - 大小：**2,614,683 字节**
  - SHA-256：`A3E98349B02BEC9A26599CB228B1D57685F4B9A2804AC99D39BC52442EBEEF68`
- 版本：`versionName = 1.0.1`，`versionCode = 11`，minSdk 26 / target & compileSdk 34
- 正式签名：v2 签名通过；证书 `CN=LawStudy, OU=Local, O=LawStudy, L=Local, ST=Local, C=CN`
  - 证书 SHA-256：`0781c63330fea66dde110e027e1432f444e2bfbfa6eac4085c9d98fcfd85fe6e`
- 已开启 R8 代码收缩 + 资源收缩（release 2.61 MB；debug 不用于分发）
- 校验文件：[`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt)

```powershell
adb install dist\study-reminder-1.0.1-release.apk
```

也可以把 APK 发到手机后直接安装（系统会要求允许安装未知来源应用）。

> **从 0.2.0-demo 升级前必读**：0.2.0-demo 是 debug 签名，1.0.x 是正式 release 签名，
> Android 会因签名不同而拒绝覆盖安装。请先卸载旧 Demo，再安装 1.0.1；旧 Demo 的任务与设置**不会保留**
> （0.2.0-demo 还没有备份功能）。0.2.0-demo 的留档在 [`dist/archive/0.2.0-demo/`](dist/archive/0.2.0-demo/)。
> 从 1.0.0 起，后续用同一正式密钥签名的更新可以覆盖安装。
> 发布密钥与口令**不随公开仓库发布**，只保存在本机交付目录的 `release/`；请离线备份，
> 丢失后将无法给 1.0.0 用户做同签名升级。签名说明见 [`release/README.md`](release/README.md)。

## 1.0.1 修复（2026-12-27）

1.0.1 只修两个用户反馈的问题，功能范围不变：

- **主题切换串色**：修复在设置里换主题后，返回的下层页面没有重建（标题 / hero 还是玻璃、
  任务区已经是纸墨）；也修复从纸墨切回玻璃后共享 Resources 仍停在 `-television` 槽位的问题。
  现在每次 `onCreate` 都为玻璃 / 纸墨 / 跟随系统写回正确的 `uiMode`，`onResume` 若发现主题签名
  （主题 + 完整 uiMode）变了就重建。玻璃↔纸墨双向、跟随系统深色/浅色都重新验证。
  见 [`docs/FIXES-1.0.1.md`](docs/FIXES-1.0.1.md) 与 `screenshots/1.0.1/`。
- **「桌面小组件」入口点了没反应**：1.0.0 只在系统报告支持一键固定时调用 `requestPinAppWidget`；
  HyperOS 等桌面可能不弹确认框也没有反馈。现在点入口**一定**弹出「把下一项放上桌面」说明框，
  写明手动添加路径（长按桌面空白处或双指捏合 → 添加小工具 / 小组件 → 律学表 · 下一项），
  并在系统报告支持时再提供「尝试一键添加」。如果一键请求无确认框，会提示改走手动路径。

1.0.0 APK 和验证记录保留在 [`dist/archive/1.0.0/`](dist/archive/1.0.0/) 与
[`docs/VERIFICATION-1.0.0.md`](docs/VERIFICATION-1.0.0.md)。1.0.1 使用同一正式签名，可以直接覆盖安装 1.0.0。

## 视觉一览

![不是更花哨，是更不会漏 —— 1.0.0 能力地图](docs/visuals/02-feature-map.png)

![到点会弹，点一下就能完成 —— 提醒闭环](docs/visuals/03-reminder-flow.png)

![六个画面 · 1.0.0](docs/visuals/04-screens.png)

顶部主视觉是 [`01-hero.png`](docs/visuals/01-hero.png)。这四张图用
[`docs/visuals/src/`](docs/visuals/src/) 里的 HTML/CSS 源文件经 headless Chrome 渲染，
尺寸与颜色设计 token 见 [`docs/visuals/README.md`](docs/visuals/README.md)。

## 1.0 系列的能力

### 更可靠的提醒（P0）

- **按品牌自动配置**：`BrandProfileDetector` 读取厂商/品牌和 MIUI/HyperOS 等属性；识别小米/Redmi/POCO、
  华为、荣耀、OPPO、vivo、三星与通用 Android。首次教程后会进入品牌配置页。
  - 应用能自己做的先自动做：对小米、华为、荣耀、OPPO、vivo 自动把现有任务的全屏强提醒打开，
    并开启后台守护、确保高优先级提醒渠道。
  - 逐项检测并解释：通知权限、提醒渠道是否高优先级、精确闹钟、全屏通知、电池优化、勿扰例外。
  - 从小米 HyperOS 到通用 Android 都给出品牌专属检查项（悬浮通知/横幅、锁屏显示、后台弹出界面、
    自启动、省电策略、通知过滤等）；点「去开启 / 打开设置」直接尝试对应系统页，找不到就回退到应用详情。
  - **一键按品牌顺序打开设置**会按顺序打开所有未完成项，返回后自动继续下一项。
  - 诚实边界：Android 不允许第三方 App 替用户切换「悬浮通知」「自启动」等厂商开关，
    这些开关仍需要用户自己在系统页确认；律学表负责识别品牌、应用可自动应用的设置、并把路径缩到最短。
- **全屏强提醒兜底**：任务级 `fullScreen`；提醒带 `fullScreenIntent` 与锁屏/唤醒 intent，
  同时有 IMPORTANCE_HIGH 的横幅渠道和 `USAGE_ALARM` 铃声。系统拒绝全屏时仍然有高优先级横幅兜底。
  注意：亮屏解锁时 Android 14 一般显示 heads-up（不会全屏拉起 Activity），这是系统行为。
- **提醒可靠性中心 / 提醒记录**（设置 → 提醒可靠性）：关键权限实时自检、指向品牌自动配置/权限中心，
  保存最近 80 条本地事件：已显示提醒、通知权限缺失、已完成、稍后 5 分钟、因已完成而跳过。
  不联网，无统计 SDK；清空记录不影响计划和完成状态。
- **通知动作**：每条学习提醒都有「已完成」与「5 分钟后」两个按钮。
  - 已完成：写入今天的完成记录并取消该任务的通知。
  - 5 分钟后：取消当前通知，由同一个 `ReminderActionReceiver` 排一个一次性精确闹钟；到点后再次弹出同一条提醒。
- 首页、通知、桌面小组件共享同一份**手动完成状态**（`ProgressStore`，按日期保存）：
  完成的任务当天不再提醒后续点，第二天重新开始；不再用时间推断“已完成”。
- 后台守护前台服务、开机重新排程、精确闹钟不可用时降级为 `setAndAllowWhileIdle`、删除任务时清理旧请求码。

### 计划、任务与数据（P0）

- **任务增删改复制**：设置 → 新建学习任务；任务标题现在直接可编辑；右上角更多菜单可「复制这个任务」
  （标题追加“副本”、新 id）和「删除这个任务」（有确认，删后自动载入下一条）；保留切换任务和恢复默认学习表。
- **多计划 / 计划库**：设置 → 计划库。当前计划可另存为命名计划；列表显示条数、来源和更新时间；
  一键载入会替换当前计划并重新排程；可删除已保存计划（不影响当前计划）。
- **完整本地备份**：JSON 导出 / 导入到系统文档选择器。包含当前计划（标题、来源、任务）、已保存计划、
  所有日期的完成记录、主题、后台守护、教程/品牌配置状态、铃声与响铃时长。
  导入前完整校验；导入会覆盖当前计划、完成记录和偏好（界面已明确提示），恢复后重新排程并刷新小组件。
- **导入可编辑 / 可撤销 / 错行提示**：
  - 粘贴或从文件导入后，可点任一条安排进入「草稿编辑」（改标题、时间、星期、触发点、完成标准），
    保存只更新预览，不写计划库；× 可从本次导入中移除单条。
  - 「撤销」会恢复上一次编辑或删除的状态；最多保留 20 步，文本再次改动后重置。
  - 解析器把未识别行变成带行号的问题清单（如“第 3 行 · 没有识别到时间”），有效行仍保留在预览中。
- **CSV / Excel 导入**：从文件按钮支持 `.txt / .csv / .xlsx`。
  - CSV：RFC 4180 引号、逗号、换行、BOM；可用逗号、Tab 或分号分隔。
  - XLSX：读取第一个工作表的 sharedStrings / inlineStr / 数字单元格；支持 Excel 时间小数
    （如 0.7916667 → 19:00），也兼容省略 `r="A1"` 引用的生成器。
  - 表头识别：`星期 / 重复`、`时间` 或 `开始时间` + `结束时间`、`任务 / 标题`、`完成标准 / 标准`。
    表格先转成同一种自然语言行，再走同一个可编辑预览和解析器；缺表头/空文件给出明确错误。
  - 只支持第一个工作表；密码保护、合并单元格的复杂表格不在支持范围。

### 学习反馈与桌面（P1）

- **学习统计**（设置 → 学习统计）：连续打卡、最长连续、今日完成率、本周完成率（周一到今天）、
  本周每天柱状图；按“启用且当天应完成的任务”和手动完成记录计算，空白天数不会除零。
- **桌面小组件**（设置 → 桌面小组件 → 尝试固定；或长按桌面 → 小组件 → 律学表）：
  4×2 尺寸，显示下一项任务标题、相对日期、时间范围和 Chronometer 实时倒计时；当天任务显示「✓ 完成」，
  点一下完成并刷新下一项。点击组件其余区域打开 App。`updatePeriodMillis` 每 30 分钟由系统刷新，
  此外闹钟触发、任务保存、完成/稍后、开机、重新排程都会调用更新。
  在 Pixel Launcher 上验证了固定、显示与一键完成；LDPlayer 自带桌面不支持固定时会提示改从长按桌面添加。
- **自定义铃声与响铃时长**（设置 → 铃声与响铃）：
  - 内置三音铃声 / 系统铃声选择器 / 试听，铃声通过通知渠道的 `USAGE_ALARM` 音频属性播放。
  - 默认「仅通知音（默认）」：保持渠道声音，一次提醒响一次。
  - 可选 5–60 秒循环：将提醒渠道设为静音，由应用内 `ReminderSoundPlayer` 循环播放所选铃声到设定时长，
    完成/稍后/重新进入 App 会停止；试听使用当前铃声。自定义铃声改动会重新应用渠道声音。
  - 受系统“闹钟音量”和勿扰策略管理；若用户在系统里锁定了渠道声音，系统可能保留旧设置。
- **三套主题**：晨雾玻璃（冷灰玻璃）、纸墨荧光（暖纸/墨绿/荧光笔）、**跟随系统**（真正的深色 `-night` 资源）。
  纸墨主题走独立 `-television` 资源槽位，不占用深色资源；纸墨始终浅色，即使系统处于夜间。
  深色设置页、首页、主题切换和深色状态栏/导航栏图标已实测。
- **大字体**：键盘输入与布局主要使用 sp / wrap_content；在系统字体 1.3× 下实测首页与设置中心可用。
  自适应限于常见放大，极端字号仍可能让固定尺寸的装饰性元素拥挤。
- **无障碍**：首页完成图标点击区 40dp 并有随完成状态变化的 `contentDescription`；
  自定义开关、导航、返回、撤销、移除、版本切换、权限行等关键控件都有文字或描述；状态不仅靠颜色表达。
  没有做完整的 TalkBack 逐控件审计。

### 正式发布工程

- Gradle release 配置：`signingConfigs.release` 从 `release/keystore.properties` 读取；
  `isMinifyEnabled = true`、`isShrinkResources = true`；`proguard-rules.pro` 保留本应用的清单组件与
  由 XML 反射实例化的自定义 View。release APK 与 debug 包同代码同版本（当前 1.0.1），但签名不同。
- 2026-12-25 的验证摘要：**37 个 JVM 单元测试全部通过**（0 failures / 0 errors）。
  - 新增 `StatsCalculatorTest`、`ImportTableTest`、Parser 错行带行号测试、`nextPrimary` 过滤完成状态测试。
  - 构建：`assembleDebug` / `assembleRelease` 成功；`apksigner verify --verbose` → v2 通过；
    `aapt2 dump badging` → 包名 `com.example.studyreminder`、versionCode 10、versionName 1.0.0
    （1.0.1 重新构建后为 versionCode 11 / versionName 1.0.1）。
  - LDPlayer 14（Android 14，XIAOMI 型号 2509FPN0BC）：品牌页正确识别小米/Redmi/POCO 并自动开全屏强提醒；
    真实闹钟 23:33:00.008 `fired user_my35bk7q START`，importance=4、actions=2、带 fullscreenIntent；
    点「已完成」后本地完成记录写入、通知取消；点「5 分钟后」后排到 23:41:43.270，到点再次 `fired`；
    近期还有 23:38:00 的 END 提醒。计划库保存/载入/删除、JSON 备份导出+系统文件选择器导入、
    编辑/删除/撤销、CSV 与 XLSX 经系统文档选择器导入、统计页、三主题、纸墨在系统夜间下保持浅色、
    新建/复制/删除任务、可靠性页与提醒记录均实际走通。
  - Pixel 6 / API34 AVD（全新 wipe 安装）：四步教程 → 自动弹出品牌配置（generic Android）→ 返回后
    请求通知权限 → 精确闹钟说明；通过设置入口把小组件固定到 Pixel Launcher，截图显示下一项+倒计时；
    临时把 `weekday_english` 调到当天下一项后组件出现「✓ 完成」，点击写入 `lawstudy_progress` 并立刻跳到下一项。
    另用同一 AVD 应用自身 uid 的显式广播（`--user 0`）验证了 shown / completed / skipped_done 三种日志事件。
  - 最终 release 还在 LDPlayer 做了全新安装 / 跳过教程 / 品牌页返回 / 设置 / 新建的可靠性页 / 统计 /
    计划库 / 品牌配置页的实际点开冒烟，无 `ClassNotFoundException` 或崩溃。

1.0.0 的详细证据和可复现命令见 [`docs/VERIFICATION-1.0.0.md`](docs/VERIFICATION-1.0.0.md)；
1.0.1 的根因、修复和回归验证见 [`docs/FIXES-1.0.1.md`](docs/FIXES-1.0.1.md)。

## 首次使用顺序

1. 看完 4 步教程（可跳过）；完成后进入 **品牌自动配置**，确认界面识别出的品牌，按需点「按品牌顺序打开设置」。
   真正的横幅/自启动/后台弹出等厂商开关还要在系统页确认。
2. 设置中心 → **提醒可靠性**：一眼查看通知、横幅渠道、精确闹钟、全屏通知、电池、勿扰、后台守护的状态。
3. 设置中心 → **铃声与响铃**：试听内置铃声，或选系统铃声与响铃时长。
4. 设置中心 → **桌面小组件**：尝试一键固定，或长按桌面 → 小组件 → 律学表。
5. 首页每个任务左侧的圆圈可手动完成；通知里的「已完成 / 5 分钟后」与小组件「✓ 完成」是同一份完成状态。
6. 右上角状态胶囊/设置里的权限入口照常可用；原权限中心在 1.0 里仍保留。

## 权限与边界

- `POST_NOTIFICATIONS`（Android 13+ 运行时）、`SCHEDULE_EXACT_ALARM`（Android 12+ 特殊访问）、
  `USE_FULL_SCREEN_INTENT`（Android 14+ 特殊访问）、`FOREGROUND_SERVICE_SPECIAL_USE`、
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`、`ACCESS_NOTIFICATION_POLICY`、`VIBRATE`、`WAKE_LOCK`、
  `RECEIVE_BOOT_COMPLETED`、`FOREGROUND_SERVICE`。
- **没有任何网络权限**、没有账号体系、没有分析/广告 SDK；`allowBackup=false` 并不自动云同步；
  所有备份都是用户显式导出/导入的本地文件。
- **没有在真实的小米/红米 HyperOS 手机上验证**。本次测试是 LDPlayer 14（厂商值 XIAOMI、Android 14，
  没有 MIUI/HyperOS 版本属性时显示“小米 Android”）与官方 Android 11/14 AVD（上一版留档）。
  HyperOS 的悬浮通知页、自启动页和权限页入口在不同版本可能改名；品牌页的内置 Intent 已做异常处理并
  回退应用详情，用户仍应使用提示的品牌检查清单确认开关。
- 全屏提醒、厂商自启动、后台保活最终由系统/厂商策略决定；应用只能请求权限、保持合规前台服务、
  提供高优先级渠道与全屏兜底，无法承诺在所有 ROM 上“必弹”。提醒可靠性页会把缺的权限列出来。
- `targetSdk = 34`。若要上架 Google Play，需要按当时政策升级 target API、申报 `specialUse` 前台服务，
  并重新评估 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` 等敏感权限；本版定位是自分发 APK。
- CSV/XLSX 只读第一张表；非结构化自然语言只支持 [`PlanTextParser`](app/src/main/java/com/example/studyreminder/PlanTextParser.kt)
  中列出的行格式，不做 AI 推断。导入最多 12,000 字符文本；表格行先转成同样的自然语言行。
- 自定义系统铃声选择、长响铃循环、各品牌锁屏全屏拉起没有在实体机/所有 OEM 上逐一实际听测；
  7 个真实场景已覆盖：通知横幅动作、稍后重弹、组件完成、品牌引导页、主题/资源、备份导入、统计与表格导入。
- 旧 0.2.0 的 `docs/board.html`、`docs/device-matrix.html` 和 `screenshots/final-*.png` 是历史留档，
  不代表 1.0.0 的能力集。1.0.0 的截图在 [`screenshots/1.0.0/`](screenshots/1.0.0/)。

## 构建与测试

环境：JDK 17、Gradle 8.7、Android SDK Platform 34 / Build-Tools 34.0.0；Kotlin 1.9.24、AGP 8.4.2。
依赖只有 `core-ktx`、`appcompat`、`material`、`constraintlayout`。

```powershell
$env:JAVA_HOME='<jdk17>'
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleRelease
```

- release 签名读取本机交付目录的 `release/keystore.properties` 和 `release/lawstudy-release.jks`；
  二者都在 `.gitignore` 中，不随公开仓库发布，请妥善备份、不要提交。
- 本机仓库在含中文/空格的 Windows 路径。`gradle.properties` 有 `android.overridePathCheck=true`，
  构建 APK 可以；但 Gradle 的 JVM 测试 worker 在此路径可能 `ClassNotFoundException`。
  本次测试在独立的 ASCII 路径镜像副本中运行，结果 **37/37 通过**。
- 本次 GitHub 发布**不含 GitHub Actions 工作流文件**（首次授权的 OAuth token 没有 `workflow` scope）；
  本机交付目录另存了 `build-apk.yml` 示例，可在 GitHub 设置好签名 secrets 后再从网页添加。
  不要把 CI 产出的 debug 包当正式版分发。

## 文件地图

- `app/src/main/java/com/example/studyreminder/`：所有 Kotlin 源码。
  - 核心：`TaskRepository`、`ProgressStore`、`AlarmScheduler`、`AlarmTimeCalculator`、`NotificationHelper`、
    `ReminderReceiver`、`ReminderActionReceiver`、`ReminderLog*`、`NextTaskWidgetProvider`。
  - 数据：`TaskJson`、`PlanLibrary`、`BackupManager`、`StatsCalculator`、`ReminderLogStore`。
  - 引导：`BrandProfile`、`BrandDefaults`、`BrandSetupActivity`、`PermissionGuideActivity`、`ThemeManager`。
  - 入口：`PreferencesActivity`（设置）、`ImportActivity`（导入/编辑/撤销/CSV+XLSX）、
    `SettingsActivity`（任务编辑/新建/复制/删除）、`PlansActivity`、`StatsActivity`、
    `ReminderLogActivity`、`TutorialActivity`。
- `app/src/main/res/`：`values`（晨雾玻璃）、`values-television` + `drawable-television`（纸墨荧光槽位）、
  `values-night` + `drawable-night`（真实深色）、`layout`、`raw/lawstudy_chime.wav`。
- `tools/make_chime.py`：内置铃声合成；`tools/make_import_fixtures.py`：CSV/XLSX 导入手工测试文件生成。
- `docs/visuals/`：四张 1.0.0 视觉图与 `src/` 排版源；`screenshots/1.0.0/`：原始实机验证截图；
  `screenshots/1.0.1/`：1.0.1 修复回归截图；`docs/VERIFICATION-1.0.0.md` 与 `docs/FIXES-1.0.1.md`：证据、根因与命令。
- `release/README.md`：本地签名说明（密钥与口令不随仓库发布）；`dist/`：最终 APK、SHA256SUMS；
  `dist/archive/0.2.0-demo/`：旧 Demo。

视觉参考沿用工作区上级的 `design-v2/README.md`（晨雾玻璃）与 `design/`（纸墨荧光）。
