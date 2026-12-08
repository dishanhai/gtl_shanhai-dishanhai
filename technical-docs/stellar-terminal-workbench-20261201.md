# 摘星者恒星工程全屏工作台

Forge 1.20.1 的摘星者主控继续通过原 GregTech／LDLib 容器打开。主机页签右上角进入全屏工作台，`Esc` 依次关闭当前弹层、抽屉或观测聚焦，然后回到原机器窗口。窗口模式沿用原有尺寸。全屏工作台使用当前 GUI 逻辑尺寸计算导航、工作区、检查器与操作坞，实际渲染像素由观测管线按 framebuffer 尺寸换算。

## 实施

| 位置 | 内容与原因 |
| --- | --- |
| `StarLifterTerminalDisplay`、`StarLifterTerminalDisplayMixin`、`StarLifterTerminal.Frame` | 移除原固定面板的全屏投影层。工作台和命中区域使用同一坐标系，沿用原 LDLib 菜单和背包槽。按住物品或拖拽分配时，原生容器继续处理手势。抽屉动画期间裁剪槽位绘制，槽位稳定后交回原生事件。 |
| `StellarWorkbenchLayout`、`StellarWorkbench` | 宽窗口在工作区内显示检查器，紧凑窗口由操作坞打开抽屉。总览、恒星、开采、共鸣、诊断、控制和设置有各自的工作区。返回机器窗口时保留原窗口页签。全屏内部页面切换时保留各自的相机和滚动状态。 |
| `StarLifterTerminalView`、`StarLifterTerminalPreview` | 原版模型、材质、恒星 Shader、星环拾取、诊断标记与普通模式共用观测渲染实现。工作台使用可释放的全屏缓冲，高质量模式仍使用原预览预算。 |
| `StellarWorkbenchResources`、`AdaptiveRecipeUI` | 投入与产出分栏。槽宽决定列数，大列表只绘制当前可见行。物品名称、流体名称、精确数量和 JEI 焦点读取同一份已同步配方。Shift 点击沿用工程知识入口。 |
| `StarLifterTerminalSync`、`StarLifterControllerMachine` | 开采、演出、演化和储量恢复继续经过原请求和回执。手动结构复检在服务端工作站范围内执行，使用独立的 GT 检查状态和原结构锁。每台设备的复检间隔为 100 个游戏刻。 |
| `ShanhaiUiClientConfig` | 物品抽屉默认折叠，固定展开独立保存于客户端配置。画质和局部默认值调整更新现有实际渲染配置。 |
| `en_us.json`、`zh_cn.json`、`zh_tw.json` | 新工作台标签、绑定步骤、结构复检回执和设置说明同步为三语。已有设备型号、状态、配方和认证保留各自的资源键。 |

## 数据边界

- 运行状态、阻塞信息、仓室数量、绑定节点位置和科研读数由原终端同步。拓扑只有在连接状态从未连接变为可用时播放确认动效。物品数量显示使用配方数据。
- 现有结构同步报告首个已知异常坐标。缺少坐标的条件提示现场检查。现行科研工作台继续提供结构认证、多级缩放、搜索、小地图、研究队列和实训。
- 设置中的帧率和 framebuffer 尺寸取自运行客户端。帧时间及 GPU 分段耗时使用已有 `StarLifterProfile`。

## 验证入口

- `StarLifterTerminalDisplayTest` 检查 16:9、16:10、4:3、21:9、超宽和紧凑布局，以及抽屉与操作坞的几何关系。
- `src/test/kubejs/star_lifter_terminal_display_client.js` 在隔离 Forge 存档中，从真实主控进入工作台，检查页面切换、原生槽位和操作回执。
- 历史基线截图与短样本见[摘星者控制终端 2.0](stellar-terminal-2.0-20261201.md)。本轮隔离实例的原始日志、截图和 profile 输出位于 `tmp/stellar-workbench-qa`。

## 验证结果

- `gradle build --offline --console=plain` 通过。JVM 测试 2,988 项通过，1 项跳过。Rust 测试 8 项通过，GTBSS 核对 5 套结构。
- `python -B .github/check_guidance_text.py` 检查 7,003 个语言键、40 个 UKN 资源及 93 页 GuideME 内容，0 个错误。文案校验器自身 6 项测试通过。
- 最终包在 `SHDT-TierRoundTrip` 隔离 Forge 存档中通过 43 条断言。实测覆盖总览和恒星相机入口、开采的 120 个物品和 24 个流体产出、名称搜索、排序入口、分栏滚动、共鸣节点选择、结构复检回执、暂停与恢复回执、画质确认框取消、科技树、认证、入职引导、星源网络，以及 GUI Scale 2／4 下同一原生菜单和槽位的保留。大产出场景使用该实例实际注册的配方，由隔离脚本绑定到终端读数。
- 截图复核确认缩窄视口时状态和设备编号分行显示，开采网格保留完整的数量单位，完整数量仍可在 Tooltip 查看。窗口截图、认证截图及各页面截图在 `tmp/stellar-workbench-qa/candidate-final/screenshots`。
- Forge 发行包为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 为 `26F827B97825DE625D846CEF11EA6EF2AF338CED8A253159ED71374034FC6726`，隔离实例使用哈希相同的副本。对照的终端 2.0 发行包 SHA-256 为 `C3BE0A5E8413569E729474919367EF7CF114EF605592A3EEC9C34D27B0AF3CB4`。

### 同限帧性能对照

在同一 RTX 4060 Laptop、Forge 47.4.16、1440×900、GUI Scale 2 和同一存档起点上依次启动旧版和最终包。两边将帧率上限设为 30 FPS，并关闭垂直同步。恒星页打开后等待 3.5 秒，标记 10 秒窗口，再从头尾各去掉 0.5 秒。旧包使用当时的储量规则，最终包包含工作区中既有的储量调整。

| 指标 | 终端 2.0 | 全屏工作台 |
| --- | ---: | ---: |
| 帧数／平均 FPS | 271／29.84 | 269／29.78 |
| P95／P99 帧时 | 35.93／39.47 ms | 36.53／39.76 ms |
| 渲染主线程平均耗时 | 6.13 ms | 5.33 ms |
| 三维预览 CPU／GPU 平均耗时 | 0.158／0.259 ms | 0.174／0.082 ms |
| 三维合成 CPU／GPU 平均耗时 | 0.023／0.006 ms | 0.038／0.017 ms |
| 原布局过渡／新根布局平均耗时 | 0.005 ms | 0.015 ms |
| 恒星页预览视口 | 290×396 px | 756×526 px |
| 恒星页缓冲附件 | 7.23 MiB | 7.58 MiB |
| 进程专用显存平均值 | 763.29 MiB | 782.71 MiB |
| 进程平均 CPU 核心占用 | 0.697 | 1.229 |

采样窗口中两侧均未重分配预览缓冲。进程计数包含整套模组活动，旧版有 8 个样本，新版有 7 个样本。限帧对照用于观察该工况下的帧间隔及各阶段成本，最大吞吐和长时显存回收仍待测。两轮限帧实例和交互验收实例均已退出。

- [旧版恒星页截图](../tmp/stellar-workbench-qa/benchmark-baseline/screenshots/stellar-benchmark-star-scale2.png)
- [新版恒星页截图](../tmp/stellar-workbench-qa/benchmark-candidate-final/screenshots/stellar-benchmark-star-scale2.png)
- [性能原始汇总](../tmp/stellar-workbench-qa/matched-performance-comparison.json)

## 待验收

这轮使用未绑定的成型主机，已覆盖节点选择和绑定指引。真实绑定、跨维度目标卸载、逐环联锁以及持续过载属于待测场景。尚需增加真实故障夹具以核验多件异常的逐项坐标、原生 Shift 点击、拖拽分配、动态窗口尺寸、实际 4K 与超宽屏、三语交互版式，以及长时资源释放。其余功能与验收缺口见[项目待办](../TODO.md#摘星者恒星工程全屏工作台)。

## 全屏入口动效审查

审查以 `4379528d` 的工作台为源码基线。实机对照使用 Forge 1.20.1、`OrbitalAccessPaused` 存档副本、简体中文、1440 × 900 和 GUI Scale 2。原版从真实摘星者主控的右上角展开，使用 `4.9.6.Alpha.1`，JAR SHA-256 为 `448953064528becdf2f22b7cc0769b72ba73a61906997efeb062315936770022`。

| 入口 | 动效 |
| --- | --- |
| 进入全屏、切换页面、检查栏 | 顶栏、导航、检查栏和底部操作坞依次点亮。切页及重新打开检查栏时卡片逐条扫光，折叠和排序时标示当前卡片，紧凑抽屉打开时背景渐暗。 |
| 观测与结构诊断 | 构图线和坐标渐显／渐隐。单环隔离、爆炸视图和标准／实物切换使用短淡入。相机复位、平移、缩放继续沿用现有相机过渡。 |
| 开采、共鸣和设置 | 资源类型、列表视图、排序、预览、等离子配方面板、共鸣节点及排布、星源选择和设置分组切换使用短淡入。 |
| 确认与异步操作 | 确认框遮罩渐显。启停、结构复检、运行控制、供给恢复和星源网络操作从同步回执取动画起点。处理中循环扫光，成功、拒绝或超时短扫一次。 |
| 已有动效的入口 | 导航宽度、原生背包抽屉、按压、选环、透明结构以及科研覆盖层沿用各自的过渡。配方和知识库跳转交由目标界面呈现。 |

过渡沿用 UUK 时钟与终端减少动态效果设置。工作台面板扫光另受现有「矢量动效」开关控制。界面交互和服务端提交沿用原生坐标及回执。

- 隔离构建的 Forge `4.9.6.Alpha.2` 发行包通过归档校验，SHA-256 为 `950b069ad5b66cb5c0548681e4b2f9f91d3c1973db47b708c62487cb1bd32282`。布局、回执、启动及视觉状态的 35 项 JVM 定向测试通过。隔离构建排除了工作区里尚未接线的 `TerminalTheme.java` 和 `TerminalIcons.java`，其中 `TerminalTheme.java` 依赖当前 SH-Better-UI 开发包缺少的 `GlassStyle`。
- 候选包在同一隔离存档副本中通过全屏入口及原容器保留、总览与恒星页切换、辅助线开关及减少动态效果、取消确认后焦点恢复、集成服务器结构复检确认。测试通过正常的主控交互进入终端，已安装 JAR 哈希与构建产物一致。客户端和集成服务器已退出。
- 实机采用暂停且共鸣未绑定的主控，仍待核对运行中高负载、真实绑定网络、命令拒绝和超时、GUI Scale 4，以及全屏进入头几帧的扫光。
- [原版总览](../tmp/stellar-terminal-motion/baseline/screenshots/motion-reduced-8-471.png) · [候选恒星页](../tmp/stellar-terminal-motion/candidate-recheck/screenshots/motion-page-8-248.png) · [候选确认框](../tmp/stellar-terminal-motion/candidate-recheck/screenshots/motion-modal-3-166.png) · [候选复检回执](../tmp/stellar-terminal-motion/candidate-recheck/screenshots/motion-receipt-4-234.png)
