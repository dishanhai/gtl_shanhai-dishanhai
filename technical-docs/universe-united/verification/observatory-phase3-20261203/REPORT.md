# 深空公共观测设施第三阶段验收

在 Forge 1.20.1／47.4.16、JDK 21 和 NVIDIA GeForce RTX 4060 Laptop GPU 上运行。独立 OpenGL 读回使用 3.2 Core Profile，驱动为 621.24。第二阶段使用已归档发行包和对应验收夹具。第三阶段着色器、光谱与半径档案、音频和编译后的三语文本均与发行包核对。

[架构与配置](../../personnel/DEEP_SPACE_OBSERVATORY_PHASE3_20261203.md) · [第二阶段实录](../observatory-phase2-20261203/REPORT.md) · [OpenGL 设备记录](opengl-device.txt)

## Forge 实机画面

| 范围 | 截图 |
| --- | --- |
| 三种模式 | [自然观景](forge/mode-natural.png) · [科学观测](forge/mode-science.png) · [静默沉浸](forge/mode-immersive.png) |
| 小窗科学观测 | [854×480／2](forge/mode-science-compact.png) · [720×960／3](forge/mode-science-portrait.png) · [3440×1440／3](forge/mode-science-ultrawide.png) |
| 物理窗口 | [全屏](forge/fullscreen.png) · [窗口缩放后](forge/window-resized.png) · [4K 离屏／4](forge/4k-3840x2160-scale4.png) |
| 物理 DPI | [150%](forge/physical-dpi-1.5.png) · [100%](forge/physical-dpi-1.png) |
| 四档画质 | [轻量](forge/quality-low.png) · [均衡](forge/quality-medium.png) · [高质量](forge/quality-high.png) · [极致](forge/quality-max.png) |
| 三语与重载 | [简体中文](forge/mode-natural.png) · [繁體中文](forge/language-zh_tw.png) · [English](forge/language-en_us.png) · [重载后](forge/after-reload.png) |
| 卫星连续性 | [轨道节点前](forge/moon-before-orbit-node.png) · [轨道节点后](forge/moon-after-orbit-node.png) |

[全部 Forge 截图尺寸与 SHA-256](forge-screenshot-manifest.csv)

## 独立离屏读回

| 主题 | PNG |
| --- | --- |
| 恒星 | [白色主序星](offscreen/main-sequence.png) · [红超巨星](offscreen/red-supergiant.png) · [蓝超巨星](offscreen/blue-supergiant.png) · [致密恒星](offscreen/compact-star.png) · [磁场恒星](offscreen/magnetic-star.png) |
| 行星与卫星 | [类地](offscreen/terrestrial.png) · [气态巨行星](offscreen/gas.png) · [冰巨星](offscreen/ice-giant.png) · [岩质](offscreen/rock.png) · [冰封](offscreen/frozen.png) · [带环及卫星](offscreen/ringed.png) |
| 其余主题 | [星云](offscreen/nebula.png) · [巨构](offscreen/megastructure.png) · [黑洞](offscreen/black-hole.png) · [白洞](offscreen/white-hole.png) |

全部 15 个主题的七层线性色面通过有限值和 Alpha 检查。投影角度跨越 ±π 时，0.002 弧度变化在连续与回绕输入下都只有 83 个像素的线性通道差大于 .05。固定机位间隔 1/60 秒的第三阶段星场读回逐像素一致。运动采样同时记录光球和行星表面的局部最大差值，气态巨行星的峰值差略高于第二阶段。这个对照记录帧间变化，无法代替逐帧目视判定全部高速拖曳场景。

[离屏图像 SHA-256](offscreen-sha256.csv) · [时间变化](temporal-diagnostics.csv) · [投影回绕](projector-continuity.txt) · [固定通道开销](opengl-profile.csv)

两个 96 秒立体声配乐和一个 48 秒立体声舱内循环通过 Vorbis 解码，首尾采样跃变量均在单个周期内部相邻采样差值 P99 以内。两条设备反馈音也通过解码和削波检查。[音频记录](audio-decode.csv)

## 同条件性能对照

两版分别从同一隔离存档副本和员工终端入口进入。固定 1440×900、GUI Scale 2、高质量、120 FPS 上限且均处于失焦状态。隔离实例关闭 Modern UI 的额外失焦限帧。气态巨行星静置采样 6.5 秒，剔除前 0.5 秒。动作窗口执行 52 步相同方向键与投影拖动输入。两版短基准均完成后正常退出，一次失焦限帧仍为 30 FPS 的验收运行不用于对照。

| 指标 | 第二阶段静置 | 第三阶段静置 | 第二阶段操作 | 第三阶段操作 |
| --- | ---: | ---: | ---: | ---: |
| 整帧样本 | 714 | 706 | 671 | 674 |
| 整帧 P50 / P95（ms） | 8.352 / 10.584 | 8.367 / 11.444 | 8.348 / 10.610 | 8.356 / 10.628 |
| 观景 CPU P95（ms） | .125 | .208 | .130 | .161 |
| 观景 GPU P50 / P95（ms） | .147 / .802 | .083 / .955 | .219 / 2.132 | .337 / 3.006 |
| 天体 GPU P95（ms） | .135 | .140 | 1.687 | 2.129 |
| 舱体片元 GPU P95（ms） | .706 | 缓存复用 | .163 | .156 |
| 投影片元 GPU P95（ms） | .071 | .708 | .083 | .119 |
| 合成 GPU P95（ms） | .077 | .524 | .085 | .093 |
| 采样帧场景 Draw Call | 1–8 | 1–4 | 1–9 | 1–7 |
| 七层缓存命中率 | — | 89.8% | — | 78.9% |
| FBO 附件（MiB） | 56.22 | 56.22 | 56.22 | 56.22 |
| 进程 GPU 3D 利用率 | 17–23% | 15–24% | 19–25% | 21–26% |
| 进程专用显存（MiB） | 839.65 | 804.70–845.27 | 839.65 | 804.70 |

静置期，远星、星云和舱体使用缓存，观景 GPU 中位数下降 0.064 ms。第三阶段在连续切换时的观景 GPU P95 上升 0.875 ms。该负载下整帧 P95 增加 0.018 ms，静置整帧 P95 增加 0.860 ms。进程级 GPU 与显存包含整合包，只将 FBO 附件字节数归于观星场景。离屏强制刷新 10 个通道的结果单列，不能与真实游戏的按需命中窗口混算。

| 数据 | 第二阶段 | 第三阶段 |
| --- | --- | --- |
| 固定条件记录 | [启动参数核验](baseline-benchmark.txt) · [SHDT 整帧](baseline-shdt-frames.csv) | [启动参数核验](candidate-benchmark.txt) · [SHDT 整帧](candidate-shdt-frames.csv) |
| 静置 | [各阶段](baseline-stable-stages.csv) · [整帧](baseline-stable-frames.csv) · [设备](baseline-stable-device.csv) | [各阶段](candidate-stable-stages.csv) · [整帧](candidate-stable-frames.csv) · [设备](candidate-stable-device.csv) |
| 操作 | [各阶段](baseline-motion-stages.csv) · [整帧](baseline-motion-frames.csv) · [设备](baseline-motion-device.csv) | [各阶段](candidate-motion-stages.csv) · [整帧](candidate-motion-frames.csv) · [设备](candidate-motion-device.csv) |

[各阶段样本数、P50 和 P95](performance-summary.json) · [同条件 Forge 基准夹具](../../../../src/test/kubejs/public_observatory_benchmark.js)

## 长时运行与交付校验

正式功能验收记录了 168 项通过的断言，覆盖图像、视觉模式、天体、快速输入、窗口、光谱与半径、三语及物理 DPI。该进程在三语重载后停止，后续启动同一功能包完成两分钟驻留与重复开合采样。独立回归发现首次进入观星后重载资源直接返回时可能丢失焦点。交付包在进入时立即保存员工终端的当前页、阅读位置和焦点。光照与天体着色器、观景渲染器、SHDT 采集器及音频混音器经 JAR 比对保持相同字节，性能数字沿用焦点修正前的实测。

资源重载后连续驻留 120 秒，七个 framebuffer 及其颜色、深度附件名称保持稳定。随后检查八次重入，每次退出后用 OpenGL 回查旧资源名称。阶段记录中分配与释放各 70 次。驻留区间记录了 124 个包含整个整合包的 WDDM 样本，专用显存首尾读数为 1032.73 MiB 和 795.76 MiB。可用音轨维持播放，测试边界触发另一首配乐时旧音轨进入淡出。

[第二阶段实机断言](baseline-assertions.txt) · [第三阶段实机断言](candidate-assertions.txt) · [长时与重复开合断言](soak-assertions.txt) · [FBO 记录](soak-fbo-lifecycle.csv) · [驻留设备记录](soak-device.csv)

Forge 发行构建和 EECC 打包验证完成。员工终端、恒星光谱及半径 28 项 JUnit 通过。三语指引检查覆盖 8,923 个语言键，零错误，六项验证器单测通过。观景主夹具与基准夹具通过 JavaScript 语法检查。

最终发行包使用专门的首次进入、资源重载、Esc 返回用例复测。六项断言通过，随后测试实例正常退出。夹具的共用回退消息沿用原有窗口验收措辞，本次专门复测的输入为资源重载和返回。[焦点回归实机记录](focus-reload-assertions.txt)

发行包为 GTSH `4.9.5.Alpha.4`，SHA-256 为 `9cd81d920bed13f23943e6ad069f4e253b031f03d72d5dc3310306a765d38f05`。本包随 Forge 1.20.1 主模组使用。现有 NeoForge 1.21.1 构建是 UGE 指南模块。[Forge 发行包](../../../../build/observatory-phase3/gt_shanhai-4.9.5.Alpha.4-observatory-phase3.jar)
