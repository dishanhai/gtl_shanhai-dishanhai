# 归墟工程工业交互系统

[SVG 设计稿](design.svg)包含 19 个场景，覆盖监控阵列五页及远距状态、Jade、三类 Tooltip、终端、拓扑、模组、挂载、材质、背景及状态画面。SVG 的文字与图形使用独立分组。图中的设备状态用于检视版式。双视界终端、档案和集团 Tooltip 的正式品牌资产沿用项目现有资源。[双视界工作台](../dual-horizon/README.md) · [集团 Tooltip](../../tooltip-unification-20261203.md)

## 续作交付

- 成型枢核的监控阵列可左击「打开机器终端」。服务端校验当前维度、已加载的枢核、玩家交互范围、沿视线首先命中的方块，以及玻璃是否属于该结构。成功时沿用 GTCEu 的原生机器菜单与 41 个原生槽位。每台机器的翻页、锁定与自动轮播属于当前客户端。网络协议升至 34，需要客户端与专服更新为同一协议。
- 客户端配置 `guixu-client.toml` 的 `[monitor].layout` 提供 `WIDE`（22×4 格）、`COMPACT`（17.6×3.2 格）和 `PANORAMIC`（22×3.36 格）。绘制和射线命中使用同一视口变换，占据实际观测墙的不同范围。保持四个水平安装朝向与正反面。LOD 切换使用前一次布局缓存和当前布局淡入淡出 140 ms，开启减少动效时立即切换。底衬按玻璃位置的世界光照读数和白洞观测状态调整。
- 生产页从服务端调度器读取主机运行线程、已经占位的等待批次、当前批次数、运行批次实际投入的并行份数和自该调度器加载以来的完成数。正在运行且带来源的批次提供一个真实配方 ID。显示的主机配方进度与耗能沿用现有快照口径。表头、空态和输出范围说明已提供三语。枢核总览同步额外挂载占用，诊断页显示最近一次全量读数发生变化的世界刻与受影响的工程范围。
- 额外挂载页可按住 Shift，用光标拿着另一件同类线圈或恒星热力容器，悬停在已装组件所在卡片上查看炉温或等级变化。对比使用与配方条件同源的挂载解析器，展示部件属性。资格仍按实际装入的数量和结构状态判断。
- 归墟独立音量设置控制新增声音。已占用挂载槽增加或减少、服务端调度器完成数增长、设备从停止变为运行时使用已有声音资产的不同反馈。回顾档案入口补充独立档案音效。快速变化时沿用既有限流。

独立的续作候选 JAR SHA-256 为 `C28C38571D722E70656E6E141C1E12CE018DBF4C520848AA7D4D2AD56DBB6A3D`。Forge 客户端与专服装入同一候选。JAR 经重混淆、EECC 封包和独立 `verifyModJar` 校验。归墟、投影与调度器相关的 463 项 JVM 测试使用该候选编译批次的主程序字节码并全部通过。NeoForge 1.21.1 指南 `check jar` 通过。文案检查覆盖 9,075 个语言键、106 个 UKN 资源和 93 个 GuideME 页面，6 项检查器测试通过。

工作区并行改动中的 `RecipeTypePatternBufferPartMachine` 一度缺少 `WildcardMotherExpansion`，重跑全量构建时阻断主程序编译。复用已编译的候选字节码重跑全量 JVM 测试时，3,140 项有 4 项样板缓存源码检查失败及 1 项跳过。失败涉及通配样板配方 ID、缓存槽枚举、倍数退款槽索引、稀疏槽型检查。归墟续作保留了该模块及其改动。

隔离专服成功复跑上一轮的 9 项跨维度接管与卸载恢复断言。在客户端尚未加入的时刻，`forge tps` 记录整服平均 4.108 ms/tick、主世界 2.848 ms/tick，两者均为 20 TPS。此项是空载采样。

同一候选在 Forge 单机集成服务端完成投影入口的 17 项断言。距墙约 22 格、交互距离为 15.5 格时，服务端拒绝开窗。在约 3 格处放置实体方块也会阻止开窗。移除遮挡并确认准星命中聚变玻璃后，真实攻击键事件打开 GTCEu 原生菜单，保留 41 个槽位并切换四页。夹具保存后退出。[准星命中画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-integrated-projection-open.png) · [总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-integrated-0.png) · [机器控制](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-integrated-1.png) · [模组管理](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-integrated-2.png) · [额外挂载](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-integrated-3.png)

独立专服使用同一 JAR 通过成型、生产快照同步和以 5 格交互距离拒绝越距请求的断言。近距开窗专项中，服务端接受了传送指令，夹具角色随后出现在出生点，近距开窗尚待用稳定机位复验。原生控制器开窗的专服结果见上一轮。

### 续作窗口验收

同一候选在单机实际绘制 LOD 三档，4、11、20 格分别提交 15、9、3 行文字。Jade 的默认层与详情层通过 Provider 协调断言。全屏拓扑接受键盘查询，返回后保留原生菜单。下表从真实帧缓冲读尺寸，各组菜单范围检查均通过并保留 41 个原生槽位。[每场景 240 帧的短时样本](verification/continuation-frame-samples.csv)

| 请求尺寸 | 实际帧缓冲 | GUI Scale | 截图 |
| --- | --- | ---: | --- |
| 1920×1080 | 1920×1080 | 2 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-1920x1080-scale-2.png) |
| 2560×1440 | 2560×1440 | 3 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-2560x1440-scale-3.png) |
| 2560×1600 | 2560×1570 | 2 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-2560x1600-scale-2.png) |
| 3840×2160 | 3840×1570 | 3 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-3840x2160-scale-3.png) |
| 2560×1080 | 2560×1080 | 2 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-2560x1080-scale-2.png) |
| 720×560 | 720×560 | 2 | [画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-window-720x560-scale-2.png) |

初始最大化窗口的帧缓冲为 2560×1601。窗口模式试图提高至 2160 像素时被桌面高度约束。窄窗中部分按钮出现省略号，相关操作说明仍需在三语下核对。繁中切换触发实际资源重载，120 秒时资源线程仍在处理图集，后续语言断言未执行。重载专项夹具上限已延长为五分钟，未使用静态校验作为运行时重载证据。[最新近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/continuation-near.png)

## 入口与数据

| 信息层 | 入口 | 读取范围 |
| --- | --- | --- |
| L0 | 成型枢核的聚变玻璃墙，远距离 | 工程名称、结构、运行状态、首要诊断。 |
| L1 | 玻璃墙近距离 | 工程总览、视界观测、生产监控、枢核网络、工程诊断。中间让出世界实景，生产页沿用模组表和主机进度。 |
| L2 | 瞄准设备的 Jade 与物品或控件悬停 | Jade 默认显示工程识别、结构、运行状态、枢核容量、挂载和首要诊断。由 Jade 显示详情键展开现有字段和检查建议。Tooltip 沿用 UUK 的定位、密度、主题和原生组件回退。 |
| L3 | 枢核原生机器菜单 | 同一套工作台继续承载总览、机器控制、模组、额外挂载、原生物品栏和视界图谱。全屏拓扑可根据槽位编号、设备名称或位置搜索，并沿用已有筛选和定位。 |
| L4 | 工程档案、知识中枢、归墟纪念档案 | 现有档案和可信归档凭据继续决定内容、返回位置与公开阅读范围。 |

`GuixuStatusDisplay` 统一同步未知、停用、待机、加工、发电与受阻的含义。诊断优先处理遏制场锁定，其次是已核实的失稳与输入／输出受阻。世界显示屏、菜单和 Jade 各自读取对应的服务端挂载数据。`GuixuArStatus` 保留既有机器状态字段及 wire 版本。生产概览随枢核既有定期快照中的变更同步。

## 材质、输入和渲染

- `GuixuIndustrialPalette` 提供深空、玻璃、合金、凹陷槽、文本、交互及状态颜色。终端材质继续调用 UUK 的主题、高对比、模糊与动效。世界显示屏使用带有局部底衬的低辉度投影，几何与字体沿用分离的深度平面，并在视界透镜后按远近提交。
- 全屏拓扑在同一 LDLib 容器的上层打开。搜索使用原生文本输入，空结果显示提示。可用 `Ctrl+F` 聚焦，`Esc` 先清空有内容的搜索栏。选择、缩放、平移、复位以及回到本地模组仍由已有 SVG 画布与工作台处理。
- 投影的窗口距离取相机到玻璃矩形最近点，并考虑投影后字形像素。近详、中距、远距分别按 1、4、10 游戏刻重新采样客户端镜像。模糊区域外的阈值使用迟滞。显示屏不会因缩放、锁页或刷新请求改变服务器数据节拍。超出距离上限时跳过该面板，面板缓存和透镜后的在途提交各限 16 台。
- 左右按钮切页并锁定。解锁恢复轮播。玩家视线命中可达范围内玻璃时暂停计时，移开后继续剩余计时。生产页的模组表独立分页。刷新只重读已到达本机的同步数据。客户端侧每个实例独立保留页面状态。
- 终端沿用原生图标和反馈音效。投影翻页保持静音。SHDT 可采样 `GuixuMonitor.Readings`、`GuixuMonitor.Layout`、`GuixuMonitor.Geometry` 及 `GuixuMonitor.Text`。

## 配置

| 客户端归墟配置 `[monitor]` | 默认值 | 含义 |
| --- | --- | --- |
| `adaptiveLod` | `true` | 依据距离和字号切换层级。 |
| `distance` | `48` | 世界格数，范围 8–128。 |
| `opacity` | `0.72` | 局部底衬不透明度，范围 0.20–0.95。机器已有的投影遮罩开关仍有效。 |
| `brightness` | `1.0` | 投影文字亮度系数，范围 0.60–1.0。 |
| `autoCycle` | `true` | 自动轮播。UUK 的减少动效选项也会停用轮播。 |
| `cycleSeconds` | `14` | 阵列轮播间隔，范围 5–120 秒。 |

## 验收范围

Forge 为机器、投影、Jade 和终端的实际运行入口。NeoForge 1.21.1 子项目发布 UGE 指南，包含共享语言资源。候选验证使用 SH-Better-UI Forge 1.0.18、SH-Common-Lib Forge 0.4.1 和 NeoForge 指南的 SH-Better-UI 1.0.14。

- Forge `check`、`reobfJar` 与独立 `verifyModJar` 通过。JVM 测试共 3,138 项，3,137 项通过、1 项跳过。8 项 Rust 测试和 26 个结构包验证通过。NeoForge UGE `check jar` 通过。指引校验覆盖 9,045 个键、106 个 UKN 资源及 93 个 GuideME 页面，零错误。6 项指引检查器测试通过。
- Forge 47.4.16、GUI Scale 2、帧缓冲 2560×1601。用同一成型枢核的隔离存档拍摄对照，基线来自 `2381f577` 工作区当时的已有回归制品，JAR SHA-256 为 `B379FF5EE582D33B3F499DFF7736CD6B0987F15EF9297D9603B12DCD2DAF883F`。画面与阶段采样候选 SHA-256 为 `19C75A682A3EAABB802649BBEA35760EB18BAA5DC26947250FE2EA949F72625B`。专服菜单构造修正后的正式候选 SHA-256 为 `4A2A41FE973806349CE1FD874B6A34BDEFFC3BF92D778737DB6F6B1A4BD3A18C`。
- 实拍终端打开后保持五个机器槽和 36 个玩家槽。全屏试输 `slot-12`，图中保留匹配节点。对照同一机位的近景、中景、原生终端和全屏拓扑。远景补拍从玻璃对面取景。两轮整合包环境均有部分建筑贴图缺失。[基线近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/baseline-near.png) · [候选近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-near.png) · [基线中景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/baseline-middle.png) · [候选中景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-middle.png) · [候选远景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-far.png) · [终端](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-terminal.png) · [拓扑](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-topology.png) · [搜索结果](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-topology-search.png)
- Forge 实机逐项检查 Jade Provider 标签。默认和展开层均保留归墟摘要，并移除了旧终焉引擎身份与重复结构行。倍率与独立线程面板移入展开视图。GTCEu 的机器模式和实际配方提示仍由原 Provider 显示。[基线 Jade](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/baseline-jade.png) · [默认层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-jade.png) · [展开层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/candidate-jade-details.png) · [实测断言](verification/candidate-probe.log)
- 正式候选在独立 Forge 专服通过 17 项客户端与服务端检查。两端 JAR 的 SHA-256 一致。已有服务端夹具校验了跨维度接管、第二台枢核争用、远端卸载和重载恢复。局域回环客户端完成握手、成型同步、原生菜单及四页切换，总览的 41 个原生槽位均在。专服初次打开菜单时发现纪念档案按钮会在容器构造期加载客户端 Screen，修正后重跑同一入口通过。[专服断言](verification/dedicated-probe.log) · [总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/dedicated-overview.png) · [机器控制](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/dedicated-machine.png) · [模组管理](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/dedicated-modules.png) · [额外挂载](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/industrial/verification/dedicated-attachments.png)

### 短时性能对照

首次改造包 `99B8230F4D738800C11E46FF5011ED0729CD9D47CE210CC2BEDEA61E85181EB6` 与基线的帧计时器各取 240 个样本。最终包随后修正 Jade Provider 协调。本表的三个投影机位使用相同摄像机朝向和世界坐标。

| 机位 | 基线 → 候选提交字行 | 平均帧时 | P99 帧时 |
| --- | ---: | ---: | ---: |
| 4 格，近景 | 56 → 14 | 294.086 → 10.679 ms | 1329.964 → 19.266 ms |
| 11 格，中景 | 51 → 9 | 18.453 → 11.408 ms | 30.908 → 17.717 ms |
| 20 格，墙外遮挡 | 51 → 3 | 11.378 → 8.729 ms | 16.532 → 13.525 ms |

基线近景样本包含首次加载的长停顿，20 格机位有实际墙体挡住投影。字行统计用于核对各档提交预算。整帧数据受世界、启动预热及整合包影响，不能据此归因 UI 的 CPU 或 GPU 成本。[原始汇总](verification/short-frame-samples.csv)

画面候选的 SHDT 采样中，监控阵列布局 P95 为 0.131 ms CPU，文字 P95 为 0.095 ms CPU／0.002 ms GPU，投影几何 P95 为 0.132 ms CPU／2.656 ms GPU。同机也在启动隔离专服，这组数据用于观察阶段成本分布。几何 GPU 长尾和工作台拓扑 P95 的 4.256 ms GPU 仍需在只运行客户端的固定场景复测。[阶段采样](verification/candidate-profile-stages.csv)

## 尚待实现或复验

- 预设投影视口沿用既有 22×4 玻璃结构。独立安装、任意位置与面板比例，以及仅对局部高亮背景进行逐区域衬底调整仍待实现。
- 生产页仍需展示全部活动配方的逐项展开、模组层的等待队列和细分异常定位。历史数据现有入口在终端档案，投影提供最近快照。
- 挂载对比当前覆盖同类线圈和恒星热力容器。更多组件的专属档案、属性对比与 UUK 语义内容，以及同一槽内等占用替换和操作失败的音效回执仍待补齐。
- 继续验证专服多玩家同时看同一面板、多阵列同屏、页锁与自动轮播、黑洞与白洞切换、真正运行与故障恢复、JEI 拖放、4K、超宽屏、窄窗口、三语以及资源重载。
- 性能验收需在同机位长期采集原始帧时、分阶段 CPU/GPU、显存、堆、GC、绘制调用、同步频率及专服 MSPT。
