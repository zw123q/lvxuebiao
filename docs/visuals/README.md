# 律学表 1.0.0 · 视觉图

四张用于 GitHub README / Release 的排版图。不是 AI 生成图片，所有应用画面都来自
`screenshots/1.0.0/` 的真实验证截图；文字、卡片、手机框和流程由图中的 HTML/CSS 源文件渲染。

| 文件 | 尺寸 | 用途 |
| --- | --- | --- |
| [`01-hero.png`](01-hero.png) | 1600×1000 | README 顶部主视觉：把学习表，排进每一天。 |
| [`02-feature-map.png`](02-feature-map.png) | 1600×1120 | 1.0.0 六个能力：品牌、可靠性、计划备份、导入、统计、小组件。 |
| [`03-reminder-flow.png`](03-reminder-flow.png) | 1600×1000 | 一次提醒的闭环：到点 → 已完成 / 5 分钟后 → 记录。 |
| [`04-screens.png`](04-screens.png) | 1600×1420 | 六个真实界面总览。 |

## 源文件

在 `src/`：

- `visuals.css`：共享色板、字体、`.phone` 和基础类。
- `01-hero.html` / `02-feature-map.html` / `03-reminder-flow.html` / `04-screens.html`：四张图的排版源。

字体使用本机 Windows 自带的 Noto Serif SC、Microsoft YaHei 与 Bahnschrift；没有打包字体文件。
HTML 中的截图相对路径是 `../../../screenshots/1.0.0/...`，源文件和截图都在仓库里即可重现。

在本机（Windows）用 headless Chrome 重新渲染：

```powershell
$root = '.\docs\visuals'
$chrome = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
$profile = "$env:TEMP\lawstudy-visual-chrome"

function Render($name, $width, $height) {
  $src = (Resolve-Path "$root\src\$name.html").Path
  $uri = ([uri]$src).AbsoluteUri
  & $chrome --headless=new --disable-gpu --hide-scrollbars `
    --allow-file-access-from-files --user-data-dir=$profile `
    --window-size="$width,$height" --force-device-scale-factor=1 `
    --screenshot="$root\$name.png" $uri
}

Render '01-hero' 1600 1000
Render '02-feature-map' 1600 1120
Render '03-reminder-flow' 1600 1000
Render '04-screens' 1600 1420
```

色板：`#14261E` 墨绿、`#F6F1E5` 暖纸、`#D9F36A` 荧光笔、`#6D79FF` 玻璃主题的紫色。
文案不包含未经验证的“实体 HyperOS 真机测试”结论；品牌图仍保留“需要系统页确认”的边界。
