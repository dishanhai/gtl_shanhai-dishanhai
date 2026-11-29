# 摘星者 · 星域科研工作台 V2

寰宇联合重工 · Universal United Heavy Industries（UUHI）

摘星者控制终端的「恒星」页右栏顶部提供「科技树 · 全屏工作台」入口，也可从下方「科技树」进入内嵌视图。首次使用点同一位置的「启用科研工作台」。按钮不可用时，下方会显示当前批次、成型或启用权限要求。工作台仍由原终端菜单持有，Esc 返回同一容器。工作台、终端开屏、Jade、JEI 和工程档案使用 UUHI 品牌。

## 科技图与导航

- 星域科技图沿内旋轨道放置晋升科技，七个研究分支按阶段向外展开。四级结构门槛与 Ω 有单独几何轮廓。工程架构图以真实依赖做拓扑分层，并提供直接依赖、当前阶段、完整前置和可研究范围。
- 阶段路线图从数据包读取 T0 至 Ω、认证覆盖率和晋升费用。科技连线来自 `prerequisites`。默认规则中的多项前置均为必要条件，因此显示 AND。研究条件页汇总尚未购买的前置和晋升费用，列出必须单独完成的结构门槛。
- 巨构系统图提供 11 种工程视图。控制器先按结构和科研计算容量，再由批次账本按虚拟能源、投入物料、出仓和星源储量决定准入。巨构图从现有终端同步读取状态、最近批次限制、真实储量及缓冲。每个模块可打开相关科技或工程说明。
- Ctrl+F 搜索，G 切换视图，D 切换工程图范围，S 循环筛选科技状态，Home 适配，N 定位下一项可研究科技。双击节点聚焦，右键打开工程操作。侧栏边缘可拖动调整宽度，Esc 取消并恢复原宽度。小地图可单击定位、拖动视口或右键放大。
- 概览、技术、加成、工程图、条件、关联和档案共用所选科技。展开按钮可将详情作为宽幅技术文档查阅。在研究条件里可返回终端原有的结构认证页面继续定位和升级功能方块。

## 求值和同步

`evolutionGraph` 同步科技拓扑和阶段规则。三种科技图共享同一组不可变定义，每种布局缓存自己的空间索引和镜头位置。窗口、余额、队列和节点状态更新沿用原有增量同步。数据包定义变化时重新建立布局。

科研账户阶段保存永久进度。实际运行阶段由当前结构认证决定，可以低于账户阶段。普通晋升还要满足指定前置并支付 SRP。星火传承可直接授予阶段和部分科技，完成度需要按实际科技等级、认证和传承记录解释。标准研究点数速率从累计入账差额采样，配方科技、部件品质和星源倍率在批次计算中各应用一次。

默认定义中 T12 的十二项晋升前置各不相同。从空账户按正常晋升达到 T12 至少完成十二项科技，星火传承也会补齐跳过阶段的前置。因此默认规则下的「T12、4/67」仍需用截图对应的存档或同步数据定位。当前实现按服务器原始账户阶段与科技等级分别展示。

`StellarEvolutionRuntime.theoretical` 计算基础并行、星环协同、运算／稳定／开采／输运约束、科技乘数、引擎上限和阶段上限。加成页按需启用 `StellarEvaluationTrace`，从同一个求值路径收集整数输入、操作数和输出。当前科技的产量追踪展示一个明确标注的真实配方产物，其余产物列于技术参数页。仓储数量、价格、裁剪前后结果和入账值保持 `BigInteger` 精度。

`StellarBatchLedger.predict` 复用实际批次准入及星源分配，读取当前虚拟库存、能源、出仓空间、目标星源和余额余数。对比支持当前所选科技的下一等级、当前阶段的部件升级、下一阶段认证以及至多八项固定科技的各加一级。条件预测可能包含尚未完成的研究或认证。配方周期折算和预计储量寿命假设当前条件持续，实际速率另受供电、补料、出仓及调度间隔影响。界面分别显示条件下能准入的并行及终端最近一次实际批次。

## SVG、Shader 与探针

- `research_icons.svg` 使用 8 列方格，每格 64×64 矢量坐标。`research_schematics.svg` 使用 4 列，每格 256×128。相应 UTF-8 文本索引按从左到右、从上到下的顺序列出 SVG 组 ID。轮廓、结构和能源路径使用独立的 `path` 元素，图标保留边距，避免跨格采样。
- 资源重载以 JSVG 解析，按实际 GUI 物理像素在图标的 32、64、128、256 像素层级及插图的 256、512、1,024 像素层级之间选择。每图集批量提交，缩放期间复用已有纹理。自定义科技没有专属资源时使用其效果分支的程序化图形。
- `stellar_research_sky.fsh` 在独立背景目标绘制稳定星点、视差星云、恒星光球、机械星环和引力等势线。星源类型、剩余储量和采集状态来自服务端摘要。Shader 使用周期相位及屏幕空间导数。前景的文字、节点、命中和连线与背景分辨率独立。
- 启动参数 `-Dgt_shanhai.starLifter.profile=<输出文件>` 开启 SHDT 所用的客户端采样。`stellar.research.frame.total`、`layout`、`visible_query`、`edge.render`、`label_collision`、`text.layout`、`svg.submit`、`shader.background`、`resource.upload` 和 `minimap` 可用于分辨长帧来源。GPU 结果在后续帧异步读取。

## 验证入口

- `test --tests '*StellarResearchWorkspaceTest' --tests '*StellarBatchLedgerTest' --tests '*StellarEvolutionTest'` 覆盖布局、SVG 图块、语言资源、精确并行和结算预测。合成拓扑覆盖 100、500、1,000、5,000、10,000 个节点。
- `stellarResearchGpuProbe` 在独立 OpenGL 3.3 上编译并绘制真实背景 Shader，生成截图和 `build/reports/stellar-research-v2/sky-gpu.csv`。它测量背景 GPU pass。整套工作台的 FPS、1% Low、0.1% Low、GC 停顿及网络延迟由完整 Forge 客户端录制测量。

### 2026-11-28 验证记录

RTX 4060 Laptop 对每档采样 1,200 帧，覆盖 720p 五档、1080p 极致与竖屏极致。周期相位首尾检查通过。1080p 极致的 GPU P50／P95／P99／P99.9 为 0.541／1.394／1.879／2.288 ms。重构前背景在同一探针、同分辨率与同质量参数下为 0.191／0.759／1.374／1.717 ms。新版精细环体与光球提高了背景开销，画布自适应预算继续根据 CPU 和异步 GPU 采样降级背景。

合成 10,000 节点测试完成确定性布局、空间索引与视口查询断言。一轮实测布局耗时 120.012 ms，视口查询 P99 为 142.20 µs。该结果来自 JVM 拓扑探针。布局在 500 节点及以上使用后台执行器。

开发客户端在打开工作台前退出。Forge 报告七项运行依赖缺失，另有 `voxelregion-forge` 的 `ServerEntityManagerMixin` 在开发映射下找不到目标字段。故障记录位于 `tmp/stellar-research-v2-client/forge-dependency-check.log`。

### 2026-11-29 Forge 实机验收

使用隔离整合包 `tmp/stellar-research-v2-client/forge-baseline`，环境为 Minecraft 1.20.1、Forge 47.4.16 和 Java 21。通过整合包的生产映射和完整依赖加载 VoxelRegion 并进入本地存档 `SHDT-Star-Lifter`。停用了隔离副本里的旧品牌验收脚本。按运行包内的结构模板补齐控制器 `(602, 204, 514)` 周围的 448 个缺失方块，结构成型后通过终端启用了 T0 科研。开发 `runClient` 的依赖和映射问题仍待处理。

| 验收项 | 实机结果 |
| --- | --- |
| 工作台入口 | 恒星页可经科技树进入全屏，也可直接打开。显示 `寰宇联合重工 · UUHI`、T0、结构 Ⅰ、理论并行 64 和 0/67 个已完成科技。 |
| 星域科技图和工程架构图 | 中文搜索「基础并行」命中并定位。架构图显示依赖，并验证了滚轮缩放、拖动和小地图单击定位。 |
| 阶段路线图和巨构系统图 | 定位当前 T0，查看 T1 条件、费用和八类模块覆盖率。巨构系统图可选中并行矩阵并回到关联科技。 |
| 科研回执和返回 | 0 SRP 可将「基础并行」排队。移除、暂停和恢复自动研究均收到服务端确认。结构认证可打开，Esc 返回原终端并保留选中科技。客户端完成存档和正常退出。 |

首轮测试包的概览一直显示「正在读取服务端属性…」。包内 `StarLifterTerminalSync` 发出 `evolutionPrediction`，客户端接收列表缺少这一项。单项技术对比、加成追踪和队列回执在同一轮可用。

用当前源码重建 `gt_shanhai-4.9.5.Alpha.1.jar`，对 `StellarBatchLedgerTest`、`StellarEvolutionTest` 和 `StellarResearchWorkspaceTest` 共运行 26 项测试，全部通过。重建包的概览收到条件预测，切换到下一阶段方案后显示理论并行 1,024 → 2,560，催化剂未投入时可准入并行仍为 0。给隔离账户设置 150 SRP 后，通过正常界面花费 10 SRP 研究 T1 晋升协议，再花费 100 SRP 申请晋升。科研与运行阶段均切到 T1，理论并行从 64 增至 1,024。退出后的存档确认阶段为 1，已花费 110 SRP，余额 40 SRP。[预测与晋升日志](../tmp/stellar-research-v2-client/forge-baseline/prediction-retest.log) · [T1 预测](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.30.18.png)

重启隔离客户端并切到 GUI Scale 2，重新打开工作台后读回 T1、40 SRP 和理论并行 1,024。G 切换四视图，D 切换工程架构图的直接依赖，Ω 节点能展示条件与大额 SRP 缺口，巨构图可以点开结构认证模块，Esc 正常返回。工程架构图约 37% 和阶段路线图约 34% 时，左侧画布出现重叠的阶段环标签。`StellarResearchGraphRenderer` 绘制阶段环标签时遍历了这两个视图中未设置半径的环，四个标签落在同一位置。[GUI Scale 2 日志](../tmp/stellar-research-v2-client/forge-baseline/scale-2-retest.log) · [Ω 条件和标签重叠](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.35.31.png)

首轮在实际帧缓冲 2,560 × 1,601、GUI Scale 4、垂直同步关闭的条件下，对 T0 星域图静置采集 28.6 秒。SHDT 记录 12,967 个渲染起始间隔，平均 453.39 FPS，1% Low 为 132.96 FPS，0.1% Low 为 33.07 FPS。最慢帧 87.306 ms，前三个最慢间隔未与 JFR 的 GC 暂停重叠。数据只覆盖本次静置场景，前后版同条件和交互压力测试仍待进行。

[首轮日志](../tmp/stellar-research-v2-client/forge-baseline/workspace-acceptance.log) · [整机帧间隔报告](../tmp/stellar-research-v2-client/workspace-t0-idle-scale4-low-frames.md) · [星域科技图](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.20.06.png) · [工程架构图](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.20.29.png) · [阶段路线图](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.21.03.png) · [巨构系统图](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_06.21.09.png)

### 科研入口复测

隔离 Forge 存档 `SHDT-Research-Entry` 预置了未完成的旧批次状态。恒星页右栏显示「启用科研工作台」和「等待当前批次结束」，点击禁用按钮未启用科研。用终端暂停后，提示切换为「恢复工作以完成批次」。将测试机恢复为空闲后，通过同一按钮启用 T0，再点击「科技树 · 全屏工作台」进入全屏并正常返回。再激活材料页可正常打开和返回。构建及 21 项定向测试通过。

[未结束批次提示](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_07.05.14.png) · [全屏入口](../tmp/stellar-research-v2-client/forge-baseline/screenshots/2026-11-29_07.08.39.png) · [实机日志](../tmp/stellar-research-v2-client/forge-baseline/research-entry-test.log)
