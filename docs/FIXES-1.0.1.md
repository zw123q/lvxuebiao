# 律学表 1.0.1 · 修复记录

1.0.1 只修 1.0.0 的两个问题，功能范围不变。versionCode 11 / versionName 1.0.1。

## 1. 主题切换后出现“半套玻璃、半套纸墨”

**现象**：在设置里把主题从晨雾玻璃切到纸墨荧光，再返回首页，顶部/hero 仍是玻璃，
下面已重新渲染的任务列表已经变成纸墨。

**根因有两层**：

1. 1.0.0 只 `recreate()` 了当前设置页。首页 MainActivity 留在返回栈里，没有重建；
   返回时 BaseActivity 的主题槽位没有校验，所以旧的玻璃静态 View 和新渲染的纸墨任务行拼在一起。
2. 纸墨主题为了不与 `-night` 深色资源冲突，使用 `-television` 资源槽位，并在 Activity 的
   `onCreate` 里写回 `UI_MODE_TYPE_TELEVISION`。该配置会被共享的 Resources 保留：
   从纸墨切回玻璃时，即使 Activity 正确重建，也只有 night 位正确，类型仍可能留在电视槽位，
   于是读到的还是纸墨资源。1.0.0 的签名只记录主题名/夜间位，也识别不出这种“类型过期”。

**修复**（`BaseActivity.kt`）：

- 每次 `onCreate`（super 之后、设置布局之前）都显式写回目标 `uiMode`：
  - 纸墨：`UI_MODE_TYPE_TELEVISION + UI_MODE_NIGHT_NO`
  - 晨雾玻璃：`UI_MODE_TYPE_NORMAL + UI_MODE_NIGHT_NO`
  - 跟随系统：保留系统夜间位 + `UI_MODE_TYPE_NORMAL`
- 记录完整签名 `theme:uiMode`；在 `onResume` 时若签名与当前不一致，就 `recreate()`。
  这样留在返回栈里的旧 Activity 在回来时也会按新主题重建。

**验证**（LDPlayer 14 / Android 14，debug + release 签名构建）：

- glass → 设置 → paper → 返回：`MainActivity resume stored=glass:17 current=paper:20 → recreate`，
  截图 `screenshots/1.0.1/01-after-switch-paper.png` 为完整纸墨。
- paper → 设置 → glass → 返回：`stored=paper:20 current=glass:17 → recreate`，
  截图 `screenshots/1.0.1/02-after-switch-glass.png` 为完整玻璃。
- 跟随系统 → `cmd uimode night yes` → 深色（`system:33`）；`night no` → 浅色（`system:17`）。
  截图 `screenshots/1.0.1/03-system-dark.png`。

## 2. 设置里的「桌面小组件」入口点了没反应

**原因**：1.0.0 只在 `AppWidgetManager.isRequestPinAppWidgetSupported` 为 true 时调用
`requestPinAppWidget`，其余情况只弹 Toast。小米 / HyperOS 的桌面可能报告“支持”但并没有显示
系统确认框，也不接受请求；从用户视角就是入口完全没有反馈。用户没添加过小组件，
因此不是组件本身没有数据。

**修复**（`PreferencesActivity.requestWidgetPin()`）：

- 现在点击「桌面小组件」**总是先弹出对话框「把「下一项」放上桌面」**。
- 对话框内始终写明手动路径：
  ① 回到桌面，长按空白处或双指捏合
  ② 选择「添加小工具」或「小组件」
  ③ 找到「律学表 · 下一项」，拖到桌面
- 若系统报告支持一键固定，额外提供「尝试一键添加」按钮；请求返回 false 或抛异常会 Toast 失败；
  即使返回 true，也会提示“没看到确认框就按手动路径添加”。不再有静默无反应的路径。
- 设置行副标题改为「下一项 + 倒计时 + 一键完成；点此查看添加方法」。

**验证**：LDPlayer 14 上直接点击设置里的入口，弹出完整手动说明对话框（截图
`screenshots/1.0.1/04-widget-add-dialog.png`）。Pixel Launcher 上的一键添加与小组件
点击“完成”在 1.0.0 已验证过的代码路径未改动。

## 1.0.1 构建

- `versionCode = 11`，`versionName = 1.0.1`
- 与 1.0.0 同一正式签名；可以直接覆盖安装 1.0.0。
- APK：2,614,683 字节；SHA-256：`A3E98349B02BEC9A26599CB228B1D57685F4B9A2804AC99D39BC52442EBEEF68`
- 37 项 JVM 单元测试通过；release v2 签名校验通过。
- 最终验证：在卸载 debug 后，于 LDPlayer 14 上安装 `dist/study-reminder-1.0.1-release.apk` 重新走
  首次教程 → 品牌配置 → 设置 → 纸墨 → 返回首页；再切回玻璃 → 返回首页；并验证小组件入口弹窗。
