# 恒星工程终端清晰度与实训星环

## 全屏终端

全屏工作台原来把同一像素预算用于三维预览和玻璃场景颜色。在 2560×1600 的高档预设下，约 1518×949 的星环与恒星被放大到整屏，环体细节和光球纹理同时变软。降低玻璃模糊设置也无法恢复这部分细节。

- `StellarWorkbenchScene` 让全屏观测页面以主渲染目标的物理像素尺寸捕获场景颜色，星空和磨砂玻璃保留各自的低分辨率预算与刷新策略。
- `StarLifterTerminalPreview` 按相同的物理像素尺寸渲染星环与恒星。多重采样数量按像素面积与画质预算选取，窗口缩小时释放较大的旧附件。
- `StellarSceneGlass` 继续用预算分辨率计算两级模糊纹理尺寸和第一遍模糊的采样间距。科研工作台和知识中枢沿用各自的背景预算。

## 实训中心

`StellarTrainingDesk` 的「星环建设」首页预览原来会随教学扫描自动平移各环。内环偏移后进入恒星光球，部分几何被遮挡。外环偏移时，固定构件还留在装配位置。首页现在用装配姿态展示，保留课程对应的环体高亮和扫描。

## 验证

- Forge 47.4.16、Java 21。离线执行 `releaseJar` 与定向单测，渲染通道、终端显示、课程、会话和视口共 32 项通过。课程测试直接读取三语源 JSON，测试进程额外载入源资源目录。发行包继续使用现行的文本归档机制。
- `check_guidance_text.py` 最终检查了 8,982 个语言键、40 个 UKN 资源和 93 页 GuideME，错误数为 0。
- 隔离整合包通过实际主控打开全屏终端。工程总览和恒星工程的输出、三维预览与场景颜色均为 2560×1570，高档画质的首级模糊为 383×235。切到低档与 GUI Scale 4 并关闭模糊，三维预览仍与输出同尺寸，模糊附件释放。窗口缩到 1920×1200 后，三维预览和场景颜色同步缩小。旧包全屏对照在启动及普通预览阶段耗尽超时窗口，旧分辨率以原有预算公式计算。[候选日志](../tmp/stellar-preview-clarity-qa/workbench-after.out.log) · [工程总览](../tmp/stellar-preview-clarity-qa/workbench/screenshots/clarity-after-overview.png) · [恒星工程](../tmp/stellar-preview-clarity-qa/workbench/screenshots/clarity-after-stellar.png)
- 从同一个主控打开实训中心，选择首页的「星环建设」。旧包实机复现了内环被光球截断和右侧构件悬空，记录的分解参数为 0.55。修正版的分解参数为 0，四环回到装配位置，选中环高亮和扫描仍出现。候选客户端及本地整合服正常退出。[实训修复前](../tmp/stellar-training-assembled-qa/screenshots/training-construction-baseline.png) · [实训修复后](../tmp/stellar-preview-clarity-qa/workbench/screenshots/training-construction-assembled.png)
