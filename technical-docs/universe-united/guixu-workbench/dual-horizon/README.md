# 归墟·双视界

归墟视界枢核的四个主页面共用紧凑导航、中心工作区、真实遥测和背包托盘。顶部使用机器名称、空想技术中心署名、设备编号与同步状态。归墟纪念档案使用同一深空色板，封面保留独立的中央阅读区和左右天体。

## SVG 设计实例

- [总览](design/overview.svg)
- [机器控制](design/machine.svg)
- [模组管理](design/modules.svg)
- [额外挂载](design/mounts.svg)
- [归墟纪念档案](design/memorial.svg)

设计实例使用待同步状态。可运行的拓扑、环境背景与跨维度图谱使用资源包内的 SVG。

## 修改范围

| 文件 | 内容 |
| --- | --- |
| `GuixuWorkbench.kt` | 统一四页宽高、收窄导航、绘制真实设备摘要、处理托盘重排、配置器输入隔离与键盘焦点。 |
| `GuixuMaterials.kt`、`GuixuWidgetSkin.kt`、`GuixuArchiveTheme.kt` | 双视界色板、透明玻璃、无阴影整数像素标签、对齐数字及原生槽位反馈。背景、高对比、共享模糊和提示样式沿用 UUK。 |
| `GuixuTerminal.kt`、`GuixuTerminalData.kt`、`GuixuTelemetryWidget.kt` | 共享拓扑视角与选中节点。使用既有服务端快照、地址、本地槽位载入掩码和连接方向。遥测数字右对齐，确认后的变化有短时反馈。 |
| `GuixuMachinePage.kt` | 默认显示认证、配方调度、运行状态、连接、遏制场和双仓存量。三个原生槽保持可见，旧机器诊断按需展开，配置器沿用原生操作。 |
| `GuixuModulePage.kt`、`GuixuControlPanels.java` | 保留外环、上柱、下柱编号。增加状态矩阵、筛选、悬停、箭头键导航、拓扑来回跳转及原有服务端定位。详情继续从服务端读取模组。 |
| `GuixuMountPage.kt`、`GuixuVisionCoreMachine.java` | 三张挂载卡复用同一机器存储。用既有 `ShanhaiHeatGate` 判定单格热力源，保留普通物品的原生收纳行为和服务器的配方条件判定。 |
| `GuixuMemorialScreen.kt` | 序厅左上返回、右上设置与音频，缩小主标题及档案入口。保留持久化凭据、阅读历史、章节、模态焦点与只读请求。 |
| `GuideSvgScreen.kt`、`guixu_topology.svg`、`guixu_environment.svg` | 全屏图可直接跳到本地模组详情。拓扑沿用实际槽位编号、符号和位置口径，连接脉冲由实际运行中的远端模组触发。 |
| `ShanhaiUiClientConfig.java`、三语 `lang/*.json` | 背景支持高、中、低、关闭与额外的低动态预设。新的文本覆盖简中、繁中与英文。 |
| `GuixuFunctionsTest.java`、`guixu_dual_horizon_acceptance.js` | 更新模块定位的回归断言。在隔离 Forge 世界通过真实机器菜单切页并采集游戏成像、输入和性能。 |

## 行为与数据

- 本地模组详情保留当前位置、有效等级、并行限制、进度和实际失败原因。定位请求使用当前菜单的服务端玩家并校验同一世界。
- 额外挂载的条件说明依据已同步的真实堆叠。热力线圈及恒星热力容器需单格达到 64。既有全能力物品仍使用原有豁免。当前配方是否有效继续由服务器判断。
- 挂载区和背包继续走原生 LDLib 槽。切换托盘高度时更新真实位置，并尽量冻结持物或快速分配期间的布局。
- 工程档案继续经全域知识中枢打开。全屏拓扑、遏制场和链接图谱复用原有 `GuideSvgScreen`。纪念档案由存档中的真实事件和凭据决定归档状态。
- 背景和文字分别绘制。中档使用静态环境，低档省略背景辅助线与物质流细节，高档调用共享磨砂。低动态沿用时间驱动的 UUK 运动轨道并允许即时到位。

## 验收环境

Forge 47.4.16、Minecraft 1.20.1、Java 21、SH-Better-UI 1.0.18。实机使用 Intel Core i9-14900HX、RTX 4060 Laptop GPU 和相同成型枢核的隔离存档副本。归档凭据来自夹具中已经持久化的记录，空卷与不可用画面使用单独标记的客户端测试快照。

整仓的早期校验遇到并行编辑中的人员终端签名不一致，以及摘星者玻璃组件缺少 `Minecraft` 导入。使用 Java、Kotlin 源码副本固定编译输入，仅在副本中补齐玻璃组件的导入。首轮实机包 SHA-256 为 `93A83232EAAE9028A6969EC96E5CCC6DD4C27A2233E6CA11F3702A9D643B1003`。最终包为 `92596D7EFA273FB886AB7B455C1D71CA1AE8046108A0F7408E76164043EE41D8`。逐项核对 JAR 内条目，最终包仅替换了机器控制页类与三语文本。对照包为归墟前代实机版本 `2AE6D04730D7FB0EA1DD78607677C565A590CDA58A954D02FDCE947A6128B0D5`。

## 采样口径

同一机位、启动配置和显示设备，窗口帧缓冲 2560 × 1601，GUI Scale 2，开启 JEI。使用现有 `StarLifterProfile` 的帧间隔与 GPU 时间戳，按进入页面的时刻截取阶段并略过前 500 毫秒。Windows GPU Process Memory 计数包含世界、整合包、JEI 与界面的显存占用。界面间隔较短，结果用于本轮对照。完整阶段数据以 [帧率和显存 CSV](verification/frame-comparison.csv) 及 [UI 阶段 CSV](verification/render-stages.csv) 为准。

| 画面 | FPS（中位帧间隔换算） | 帧间隔 P95 | 专用显存中位数 |
| --- | ---: | ---: | ---: |
| 总览 | 28.89 → 44.99 | 44.061 → 33.529 ms | 662.590 → 664.305 MiB |
| 机器控制（最终包） | 40.21 → 68.67 | 30.365 → 21.992 ms | 662.590 → 666.375 MiB |
| 模组管理 | 39.76 → 52.33 | 30.049 → 25.522 ms | 662.590 → 666.305 MiB |
| 额外挂载 | 45.01 → 64.97 | 28.896 → 19.799 ms | 662.590 → 666.305 MiB |
| 纪念档案序厅 | 43.61 → 87.66 | 32.168 → 16.560 ms | 696.402 → 694.750 MiB |

候选版总览阶段的 P95 为背景 0.889 ms CPU／0.086 ms GPU、标题文字 0.271 ms CPU、拓扑 1.510 ms CPU／2.636 ms GPU、托盘动画采样 0.008 ms CPU、单次槽面绘制 0.017 ms CPU。槽面统计覆盖皮肤和可用性提示，原生物品图标由独立容器绘制。布局阶段已接入采样，短时运行没有取得有效的布局重排分位数。前后数据来自顺序运行的不同整包快照，包含世界和 JEI 的波动。

## 实机证据

- [总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-overview.png)、[机器控制](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/structured-machine.png)、[模组管理](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-modules.png)、[额外挂载](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-mounts.png)
- [全屏拓扑](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-topology.png)、[遏制场图谱](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-containment.png)、[链接图谱](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-link.png)
- [GUI Scale 4](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-scale4-overview.png)、[收起背包托盘](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-inventory-compact.png)、[高画质](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-overview-high.png)
- [纪念档案序厅](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-memorial.png)、[正文](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-memorial-reading.png)、[空卷夹具](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-memorial-empty-fixture.png)、[不可用夹具](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/current-memorial-missing-fixture.png)
- [前版总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/base-overview.png)、[前版序厅](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/dual-horizon/verification/base-memorial.png)、[首轮实机断言](verification/current-acceptance.log)、[最终包机器控制复测](verification/structured-acceptance.log)

最终包从成型枢核打开机器控制，显示能源仓存量、容量及动力仓未安装状态。原生诊断可展开及收起。首轮 23 条及最终包复测 5 条断言通过，覆盖低动态托盘、连续切页、模组与拓扑切换、GUI Scale 4 的总览尺寸、两种图谱入口、从档案返回同一菜单及三个档案数据状态。基线和两轮候选实机均记录到一次打开菜单之前的 OpenGL 无效纹理诊断。三次测试客户端均已退出。

## 构建与本地化

- 最终版 Forge `releaseJar` 及专项 JUnit 完成，367 项通过。覆盖归墟及热力门控。 [专项构建日志](../../../../tmp/guixu-dual-structured-build.log)
- 独立校验最终发行包，`verifyModJar` 通过。 [JAR 校验日志](../../../../tmp/guixu-dual-jar-verification.log)
- 整仓 `build` 运行了 3,117 项 JVM 测试，3,115 项通过、1 项跳过、1 项失败。失败项 `SdaExportCommandTest.batchHasZeroCommandResultWhenEveryWriteFails` 在第 70 行收到未解析的 SDA 翻译键，完整构建退出失败。8 项 Rust 测试通过，26 个结构包通过校验。 [完整构建日志](../../../../tmp/guixu-dual-exact-full-build.log)
- 整仓复跑产物与实机包的 JAR 条目差异只涉及 `lang.bin`。解码核对 362 个归墟翻译键一致。
- 三语检查覆盖 8,848 个语言键、40 项知识中枢资源和 93 页 GuideME，0 错误。5 份交付设计稿与 10 份归墟资源 SVG 均通过 XML 解析。

## 未覆盖场景

- 真实生产、供电异常、远端回声节点切换和独立专服交互。
- 物品 Shift 转移、快捷栏交换、拖拽分配、热力源 63／64 边界以及 JEI 拖入。本轮实机覆盖了容器打开、挂接的真实槽、托盘折叠和恢复。
- 狭窗时 JEI 需要足够的可用列宽；多语言长文本、GUI Scale 1／3、原生窗口全屏和不同分辨率尚需验证。窄栏标题有省略号并可通过对应提示查看。
- 切换存档、断线、资源重载和重复复访的长时显存回收。短时运行仅取得进程显存采样。
- 切页使用可打断的当前页淡入。上一页画面与当前页同时交叉淡出、原生容器拒绝的服务端专用回执和第三方自绘 Tooltip 的统一边框仍待补齐。
