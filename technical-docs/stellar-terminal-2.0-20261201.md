# 摘星者恒星工程控制终端 2.0

交付范围为 Forge 1.20.1 的摘星者主控终端。附件中的总览与共鸣 SVG、运行状态示意图用于核对布局、色彩和状态层级。设备型号继续读取工程目录，实时值来自终端同步和客户端观测。

## 源码审查与实现

| 入口 | 本次改动 |
| --- | --- |
| `StarLifterControllerMachine#createUI` → `StarLifterTerminal.Frame` → `StarLifterTerminalView` | 保留 LDLib 容器、GregTech 原生配置和服务端回执。普通总览以观测和操作为主，窗口足够宽时全屏把实时遥测移入独立侧栏，将原详情区交给模型。较窄窗口增加可用观测高度，并使用统一坐标变换处理缩放、裁剪和输入。 |
| `StarLifterTerminalView`、`StellarTerminalPresentation`、`StarLifterTerminalGlyphs` | 统一面板、控制和状态颜色。状态来自 `StarLifterVisualState` 的同步时间轴，青色代表开采，金色代表接入和启动，紫色共鸣独立叠加，真实载荷和异常使用橙色与红色。状态图标复用缓存的 SVG 网格。 |
| `StarLifterTerminalPreview` | 继续复用原有 3D 网格、FBO 和几何拾取。接入星环分解、双击聚焦、透明结构，以及由三维投影锚点驱动的单条部件标注。透明结构使用有深度遮挡的有序覆盖，抑制实体表面时保留边缘。知识中枢置顶期间暂停原终端预览绘制。 |
| `StarLifterTerminalSync` → `StellarTerminalHistory` | 使用同步的采集刻、配方、结算并行和恒星储量。演化作业的耗能以 EU／次呈现，普通配方以 EU/t 呈现。储量读取服务端十进制值，短读数共用科研工作台的大数格式，悬停给出精确值。短期历史按四个游戏刻采样，峰值从本次打开终端以来观测到的并行数求得。 |
| `AdaptiveRecipeUI.terminalResources` | 投入及产出分列，物品及流体独立分组。沿用 GT 配方槽、催化及每刻属性，通过外层滚动访问长列表。可筛选物品和流体，点击槽位可查询 JEI，Shift 点击打开恒星解构文档。演化配方资源表示配方所含资源。 |
| `StarLifterTerminal.Frame`、`StarLifterTerminalDisplayMixin` | 物品舱支持展开、快捷栏及折叠。切换前检查原生携带物和拖拽状态。隐藏槽随布局撤销输入。完整及快速唤醒期间隔离终端操作与 JEI 输入，允许 Esc 跳过。 |
| `StellarEngineeringArchive`、`StellarOperatingHistory` | 总览显示真实的最近工程事件，日志入口直达知识中枢记录页。原页面与机器容器继续由 Forge GUI 层保管。 |

## 文案和演出

- 主操作由「允许工作／禁止工作」改为简中「恢复开采／暂停开采」、繁中「恢復開採／暫停開採」和英文「Resume work／Pause work」。状态以服务端回执确认，暂停沿用禁止工作的控制语义。
- 新增三语的遥测、作业能量、储量、事件日志、资源筛选、结构分解和快捷栏标签。只有真实结构状态、回执和遥测进入运行面板。
- 首次完整演出沿用已与音轨同步的 5.6 秒时间轴，重复唤醒为 320 ms。沿用现有减少动效和关闭唤醒设置。待同步时操作继续显示等待状态。

## 验证记录

- `gradle build` 和 `starLifterMaterialGpuProbe` 完成。JVM 测试通过 2,985 项，跳过 1 项。Rust 测试通过 8 项。本轮终端验收包保留于 `tmp/stellar-terminal-2-qa/delivery/mods/gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 为 `c3be0a5e8413569e729474919367ef7cf114ef605592a3eec9c34d27b0af3cb4`。其后的储量修订见[自然星源储量调整](stellar-natural-reserve-rebalance-20261201.md)。
- `python -B .github/check_guidance_text.py` 检查 6,910 个语言键、40 个 UKN 资源与 93 页 GuideME 内容，报告 0 个错误。旧实训文案的审阅提示仍由实训专案维护。
- 首轮隔离试玩在状态 SVG 首次解析时发现素材格式错误。六位描边色修正覆盖于 `RecipeButtonSvgMeshTest`，错误与修复记录见 [SVG 网格素材格式](../.learnings/ERRORS-star-lifter-terminal-svg-format-20261201.md)。
- 最终包的 26 条 Forge 隔离实例断言通过，覆盖唤醒隔离和跳过、全屏布局、GUI Scale 2／4、预览拖动、三种物品舱状态、原生物品取放、知识中枢返回及暂停和恢复的服务端同步。资源检查把当前实例注册的配方装入测试终端，核对 120 种物品产出、24 种流体产出、两种投入、滚动与裁剪外禁用命中。最终截图和日志位于 `tmp/stellar-terminal-2-qa/delivery`，全部测试实例已退出。
- `starLifterMaterialGpuProbe` 使用生产着色器验证透明覆盖改变、恢复实心后像素一致，结果见 `build/reports/star-lifter-structure-materials/gpu`。

### SHDT 短样本

Forge 47.4.16，RTX 4060 Laptop，1440×900，GUI Scale 2，帧率上限 120。两个样本来自同一隔离存档副本的全屏恒星页，取短暂稳定区间，各 55 帧。候选包采样发生于最终背景投影修正前。这次采样用于观察当前改动的量级，仍需更长的交替对照。数据位于 `tmp/stellar-terminal-2-qa/profile-comparison.json` 以及基线和候选的 `frame-profile.csv.stages.csv`。

| 指标 | 原终端 | 候选终端 |
| --- | ---: | ---: |
| 平均 FPS | 67.57 | 68.85 |
| 1% Low（最慢 1% 帧的平均帧时取倒数） | 44.05 | 45.99 |
| 帧时 P95／P99 | 21.28／22.70 ms | 19.40／21.75 ms |
| 预览 CPU 平均／GPU 平均 | 0.42／1.89 ms | 0.28／1.29 ms |
| 预览合成 GPU 平均 | 0.0074 ms | 0.0069 ms |
| 布局转场 CPU 平均 | 0.0099 ms | 0.0044 ms |
| 控件与 SVG CPU 平均 | 未单独计时 | 1.30 ms |
| 遥测栏 CPU 平均 | 无独立遥测栏 | 0.75 ms |

全屏扩大观测区域后，首次全屏观测缓冲从旧版约 3.46 MB 增至候选约 7.58 MB。物品舱循环和 GUI 缩放后，候选本次记录的最高预览附件占用约 11.86 MB。日志单位按实际字节换算。采样窗口内没有缓冲重新分配或大于 33.33 ms 的帧，整屏 Draw Call、文本独立 GPU 耗时、每帧分配与长期显存回收仍待采集。

背景修正后的最终包另外记录了 91 帧，平均 114.04 FPS、1% Low 86.41 FPS，帧时 P95／P99 为 10.89／11.57 ms。原版与两次候选采样的运行环境负载并未作交替控制，记录于 `profile-delivery-comparison.json`，性能结论仍以长时交替任务为准。

## 待补齐

- 跨部件标注避让、可固定的富文本 Tooltip、逐节点原生配置依赖预览、独立环境音混音和自由摆放物品舱仍待实现。
- 在线输运填充需要独立的现场流体和吞吐数据。当前槽位来自同步配方，流体图标表示配方要求或产出。
- 1440×900、GUI Scale 4 的普通模式仍沿用 GT 固定容器高度，顶部边缘会超出屏幕。全屏模式已验证此缩放的原生槽位操作。后续需覆盖普通模式的极窄窗口、4K、EMI、独立服权限与多人并发、过载和完整共鸣场景，以及长时内存、显存和整屏 Draw Call。
