# 混沌演算的现场光效与验收记录

## 场景与基线

2026 年 12 月 12 日，Forge 1.20.1 / 47.4.16，GTSH 4.9.6.Alpha.3，JDK 21。工作树起点为 `21931931a002375a4808d0446a11682a022742a3`，保留已有的其他改动。改动前以该工作树打包，实机加载的基线 JAR 的 SHA-256 为 `b9e54edaf7c7cef4313f4e0dc06485ff99d3108f635b891b3b9b6d4b5eb377d9`。

- 在独立的测试存档副本中以真实主控、捕获端口和服务端回执驱动。中文简体，GUI Scale 2，1440 × 900，FOV 70，视距 8 区块，固定世界时间 14000。对照组使用中等画质，开启机械结构与能量场，关闭 HDR 和泛光。
- 旧版星环从原点相对坐标 `(0, 38.02, -2.18)` 观察主控。旧存档主控朝东，走道可见侧面。在另一份副本中按 GT 朝向接口转至北面观察星徽。数据环机位为 `(49, 48, 75)`，偏航 147°，俯角 40°。
- 旧版向实际端口投入 60 枚紫水晶碎片。依次将测试副本中每台抽取器的供给切至 5、1，再恢复原值。记录 64 分支、保护下 22 分支和保护下 0 分支。通过潜行操作主控关停并重启，替换相邻构件后观察故障，再恢复原方块。正面重载测试另补入 41 枚，以保持满载。
- 在不同测试副本中分别建成朝东的密闭核心布局和朝西的旧版开放裂隙。各投入 48 枚紫水晶碎片，复查跳过戴森同步、朝向和相邻构件故障。三种布局的故障位置均以服务端的 `faultPos` 为准。

## 实机画面

对照采样使用相同的相机位置、视角和工作量，机器转动相位独立。以下为未裁切的游戏原图。六个候选客户端副本共记录 602 张带状态的截图。使用 `tools/qa/Record-VisualAcceptance.ps1` 核对其中 102 张及改动前的 18 张，检查画面尺寸和对应实例中实际安装的 JAR。9 组交互对照中的 30 张 PNG 均与原始截图的 SHA-256 一致。

| 观察点 | 改动前 | 改动后 |
| --- | --- | --- |
| 数据环，推进 64 分支 | [![原有数据环](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/ring-before.png)](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/ring-before.png) | [![两条光轨在耦合座收束](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/ring-after.png)](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/ring-after.png) |

| 主控满载 | 保护下推进 22 分支 |
| --- | --- |
| ![星徽亮边及八格工作量](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/controller.png) | ![缩短的亮条和琥珀色保护符号](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/protected.png) |
| **走道可见的主控侧面** | **朝东的封闭布局** |
| ![主控侧面三个工作灯槽](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/controller-side.png) | ![红色角标标出故障方块](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/fault-east.png) |

## 视觉与数据约定

主控保留中央星徽。启动的下沿刻度按当前阶段点亮，裂隙与封闭布局空出第 4 位。稳定待料使用开口角标与低亮心跳。工作量来自当前窗口实际推进的分支数，光带长度与主控下方亮条均以 64 分支为一整份。保护时主控显示琥珀色暂停符号，实际仍在推进时保留有缺口的蓝色光带。停机无工作指示。已认证站点出现明确故障位置后，红色角标贴在出错方块的可见面，仍受场景深度遮挡。

数据环沿已有转子和耦合座绘制。正常演算时，每份新采样使两端蓝色光轨在约半秒内收束，停留 120 毫秒再展开。接到连续单次结算时出现局部白色回波，约 120 毫秒升至峰值，240 毫秒消退，两次强调至少间隔 1.5 秒。初次观察、回执跳号、长时间离开和减少动态效果均不补播强调。减少动态效果时保留静态状态。服务器的采样时间仍用于判定有效期，客户端重读不会续期。

- [工作采样](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalEffectState.java#L41)和[回执播放](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java#L85)读取既有数据，控制采集、输运、心跳与结算的表现时机。
- [主控和故障角标](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalComputationSignals.java#L39)采用原始方块纹理的 16 格坐标。[数据环光轨](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalComputationSignals.java#L123)按[转子与耦合座位置](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.java#L72)计算，仅在对应转子可绘制时提交。
- [站点视图](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java#L396)为同一站点的各次裁剪复用相机局部坐标。主控只在已加载的近景读取方块朝向，静态边界复用，避免逐帧向站点缓存插入不同的边界对象。
- [管路底带](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java#L793)直接遍历折线端点，移动光带保留弧长采样。管路、圆弧和面板按原有顺序[共用 6 KiB 缓冲](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java#L876)，缓冲写满或结束当前批次时一次性提交。使用原有 `POSITION_COLOR` 格式、光效批次和深度测试。

没有变更服务端演算、存档、网络协议、聊天和语言资源。未新增玩家文案或世界观设定。

## 顶点生成计时

在 JDK 21 的同一进程中，按轮次交替调用基线和候选类的 `OrbitalInstallationEffects.packet`，以同一批 1,245 条可用能量、物质及数据管路构建顶点。每组预热 450 次，实测 1,400 次。在三个独立 JVM 中重复，表中取各次分位数的中位数。混合组增加每条路径 23% 至 94% 区间的正反两条光带，使用不同颜色、轨道偏移和透明度，覆盖小于 0 和大于 1 的透明度截断。

| 负载 | 每轮顶点 | 基线 P50 / P95（毫秒） | 候选 P50 / P95（毫秒） | P50 降幅 |
| --- | ---: | ---: | ---: | ---: |
| 静态底带 | 32,886 | 1.615 / 2.004 | 0.500 / 0.669 | 69.0% |
| 底带与双向光带 | 88,182 | 4.711 / 7.609 | 2.102 / 3.140 | 55.4% |

核对整个顶点缓冲的 SHA-256，三次均一致。底带为 `e0c421c9efb18bd82d7d46469c1a4cc3bf3f80c3629b097f6ddbcb69eab26438`，混合组为 `fa2462aaa71841f42b66c54d03f68314f3090b469e4203bf495cc06b0109464e`。计时覆盖 CPU 生成管路顶点。测试主机有并行负载，实际每帧还受可见范围、其他渲染阶段及 GPU 影响，不能按此比例推算帧率。

另在同一进程交替调用两版的 `couplings`。使用原版机械布局、满载采样和固定的回波峰值，近景机位与上文一致，远景相对坐标为 `(84, 85, 99)`。每个机位预热 2,000 次，测量 12,000 次。三个 JVM 重复，取分位数的中位数。这里固定细节级别下限和转子状态，实机的自适应细节与遮挡会改变顶点数。

| 机位 | 基线 → 候选顶点 | 基线 P50 / P95（微秒） | 候选 P50 / P95（微秒） | P50 降幅 |
| --- | ---: | ---: | ---: | ---: |
| 数据环 | 2,424 → 3,912 | 102.9 / 139.7 | 57.9 / 77.3 | 43.7% |
| 全景 | 2,400 → 3,408 | 101.7 / 138.3 | 52.7 / 71.0 | 48.2% |

仅加入光轨时，耦合座生成顶点的耗时有上升。将原有圆弧与新增光轨合并写入后，两个机位各 160 个时刻的整批顶点字节与优化前的光轨实现一致。这里的计时均不含显卡执行和屏幕合成。

## 构建与回归

候选 JAR 的 SHA-256 为 `03f58478157191143cb1af8b164dbe3bb3a04de174a78aa2dfd429233ea56436`。ForgeGradle 的 `reobfJar/output.jar`、`releaseJar` 产物及实机副本逐一核对。测试副本使用 SH-Better-UI Forge 1.0.18 和 SH-Common-Lib Forge 0.4.1。

- `releaseJar`、`verifyModJar` 通过。定向回归用 `*Orbital*`、`*RiftOrbitalIntegrationTest`、`*ChaosRuntimeArchiveTest`，开启 `-Dgt_shanhai.test.terminalGL=true`。共 33 个测试类，177 项通过，0 跳过。文本扫描 `python -B .github/check_guidance_text.py` 为 0 错误，原有译文复核提示仍在。
- [混合顶点回归](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalTransportPlaybackTest.java#L40)将最后一个面分在两次写入中，检查顶点数、顺序、颜色和下一空批次。合并写入前后的 51 张输运帧和 67 张合成检查图逐一核对 SHA-256，全部相同。
- `OrbitalTransportPlaybackTest` 覆盖真实待料、迟到采样、首帧、跳号、观察间断、过期、部分推进、减少动态效果、回波限频、四向变换及 RGBA 字节。改动前的新增用例复现了待料无心跳、首次补播和转待料截断回传。
- `OrbitalKineticRendererTest` 核对 8 个数据环耦合座、光轨半径、裁剪范围和跨环面淡出。`OrbitalUniverseOffscreen` 的模拟回执与固定观察刻 400 对齐，保留原有戴森负载。
- RTX 4060 Laptop 上的 `transport` 模拟回执序列覆盖 24 秒、51 张图。`composite-atlas` 验证 60 组视图，前景颜色与深度保持，局部泛光、HDR、HDR 加泛光产生可见差异。深度孔与渲染目标切换检查通过。离屏模拟与下列真实工作回执分别验收。

## 旧版星环实机结果

主控正面连续 21 张工作截图中，左角标中心横坐标介于 578.5 与 622.1 像素之间。第 3 个窗口观测后的第 11 刻，近景主控和数据环机位均拍到收束时的白色回波。两组机位分别采样。主控亮条的同一条扫描线上，满载有 106 个蓝色像素，部分推进有 36 个，保护停机与主动关停均为 0。部分推进与保护停机都有琥珀色指示，主动关停时消失。石块替换故障出现后，主控亮起红色警示，四角框只定位被替换的方块。修复后恢复成形并继续演算。

截图期间的数据环机位跳过换景后的前 12 帧。基线记录 395 帧，候选记录 192 帧。单帧 `RotorCoupling` 仍最多绘制一次，顶点峰值由 2,616 增至 3,912，无额外粒子。该批次 CPU 中位值由 0.173 毫秒变为 0.052 毫秒，P95 由 0.246 毫秒变为 0.103 毫秒。GPU 中位值由 0.051 毫秒变为 0.054 毫秒，P95 由 0.056 毫秒变为 0.426 毫秒。该机位 `EnergyNetwork` 和 `DataNetwork` 也各自最多绘制一次。主机同期运行多个实例，帧间波动较大，两次实际采集的帧数差异也很大。

## 无截图实机对照

两版依次运行，使用同一存档的独立副本。中等画质、无光影、垂直同步开启、帧率上限 60。各投入 60 枚紫水晶碎片，中途补入 24 枚。数据环近景和全景交替四轮。每个机位停留 130 刻，在第 10 至 120 刻采集。8 个采集窗口的首尾均为 100% 负载、推进 64 分支、单次结算。各机位首轮只作预热。近景两版各 977 帧，全景基线 980 帧、候选 979 帧。

以下各列均为毫秒，依次列出 P50 和 P95。`Composition` 包括捕获体、管路光效和机械发光层。`RotorCoupling` 是其中的耦合座批次。`World3D` 包含游戏世界和其他模组的绘制。各阶段嵌套，耗时不能相加。

| 机位与阶段 | 基线 CPU | 候选 CPU | 基线 GPU | 候选 GPU |
| --- | ---: | ---: | ---: | ---: |
| 近景 · Composition | 2.045 / 3.622 | 0.919 / 1.652 | 0.152 / 2.543 | 0.359 / 1.615 |
| 近景 · RotorCoupling | 0.127 / 0.262 | 0.061 / 0.128 | 0.049 / 0.054 | 0.050 / 0.661 |
| 近景 · World3D | 3.487 / 5.907 | 2.589 / 4.382 | 3.109 / 5.237 | 2.140 / 3.662 |
| 全景 · Composition | 2.377 / 3.818 | 1.031 / 1.731 | 2.776 / 4.466 | 1.447 / 2.593 |
| 全景 · RotorCoupling | 0.131 / 0.247 | 0.053 / 0.103 | 0.027 / 0.028 | 0.027 / 0.028 |
| 全景 · World3D | 3.888 / 6.022 | 2.681 / 4.159 | 3.415 / 5.301 | 2.149 / 3.454 |

合成阶段的 CPU 中位耗时在近景和全景分别降低 55.1% 和 56.6%。耦合座仍然每帧最多绘制一次，未新增粒子。近景耦合座 GPU 计时超过 0.4 毫秒的帧由 2 帧增至 69 帧，带白色回波和不带回波的帧均出现过。近景能量管路和全景数据管路的 GPU P95 也有上升。帧起点间隔的 P95 在近景由 19.665 增至 20.066 毫秒，全景由 19.772 增至 20.237 毫秒。两版测量期间主机均有另一个 Forge 客户端运行，不能据此推断帧率提升。

另用 RTX 4060 Laptop 单测耦合座的 GPU 绘制。取上文固定转子与回波峰值的两版顶点，预先上传到显卡，使用项目的 `chaos_light` 着色器、1440 × 900 的 RGBA8 和 24 位深度缓冲，开启深度测试和加法混合。每组连续绘制 64 次，用 `GL_TIME_ELAPSED` 除以 64。各预热 240 组、测量 1,200 组，三次独立进程取分位数的中位数。单次绘制的 P50 / P95 在近景由 0.224 / 0.240 增至 0.464 / 0.480 **微秒**，全景由 0.208 / 0.224 增至 0.320 / 0.336 **微秒**。此项仅测连续绘制的平均开销，不含逐帧顶点生成、上传、世界遮挡和其他渲染阶段。实机相邻 GPU 时间戳间的额外波动仍待定位。

## 朝向、保护和可见性

- 保留旧版主控朝东的存档，在北侧走道可见三个工作灯槽。满载时三槽均为蓝色。保护下推进 22 分支时，前两槽保留蓝色，第三槽呈琥珀色。内外环保留缩短的蓝色光轨，中间留给琥珀色双线。零推进时只保留双线。两组环面机位分别记录 156 和 164 帧，耦合座每帧最多绘制一次。
- 朝东的密闭核心与朝西的开放裂隙均按 1、2、3、5、6、7、8 的顺序启动。满载亮条均为 106 像素。服务端分别报告故障位置 `(6135, 222, 4097)` 和 `(6153, 222, 4095)`，均与替换的方块一致。两站修复后再次推进 64 分支。
- 早期机位进入外层扩展环，最终复测将机位移到环间空隙，相对坐标为 `(41.4, 22.8 + 高度, 63.75)`，偏航 147°。以相对环面高度 ±6、±2.75、±1.75 和 ±0.25 格各采一帧，均推进 64 分支。上下两侧 6 格处能看到相应表面的蓝色弧光。在 +2.75、+0.25、−0.25、−2.75 格处，耦合座批次的顶点中位数分别为 3,504、2,304、2,304、3,264。
- 以画面左侧 `x ∈ [130, 530)`、右侧 `x ∈ [910, 1310)`，纵向 `y ∈ [365, 485)` 为观察区，+6 格处有 11,664 个亮蓝像素，±0.25 格处均为 0，−6 格处为 5,556。统计条件为 G ≥ 110、B ≥ 145、G ≥ R + 23、B > 1.15 × R。结合角度和遮挡判断可见性，未将像素数量作为线性亮度值。

## 客户端选项

- 最低画质 `VERY_LOW` 配合 SH-Better-UI 减少动态效果。满载时 21 张主控采样中的左角标中心均为 621.0 像素，白色回波均未出现，三档工作量亮条仍分别占 106、36、0 像素。保护符号与关停状态有明确区别。
- 在主控正面保持 64 分支推进。关闭能量场或将质量设为 `OFF` 时亮条消失。只关闭机械结构时主控仍显示工作量，切到最高画质并开启 HDR 和泛光也能显示。早期测试重载后视角发生偏移，因此最终包使用固定机位复测。重载前以及重载完成后第 30、65 刻均为 106 个蓝色像素，累计结算数依次为 49、53、55，结构保持成形。
- Oculus 1.8.0，Complementary Unbound r5.4，HIGH 预设。日志确认实际加载该光影包，在主世界创建渲染管线。`Chaos.AfterShaderPackComposite` 记录 5,145 次。主控、数据环、保护和相邻石块上的故障角标均可见。恢复原方块后再次推进 64 分支。光影包的 SHA-256 为 `e8c87ded236db9db6b8072cb1b2db6738ce5e1503502e0047bba89e21400e2fa`。

![光影合成后的数据环收束与回波](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212/ring-oculus.png)

## 验收范围

实机使用单人世界的集成服务端，候选和基线的其他 98 份模组 JAR 逐一核对一致。客户端没有出现本次着色器编译失败或 OpenGL 错误。整合包原有的配方、标签、战利品表和字节码分析日志也出现在基线中。未改动这些依赖。

- [ ] 独立专服上多名玩家同时进入和离开站点，在高延迟、断线重连时检查回执节奏。现有观察间断与跳号检查使用测试回执。
- [ ] 用其他光影、资源包及显卡长时间运行，观察连续重载与多站点可见时的帧时和显存。故障角标限于现有渲染入口可见且带有效位置的站点，首次认证前的结构诊断仍使用原有流程。
