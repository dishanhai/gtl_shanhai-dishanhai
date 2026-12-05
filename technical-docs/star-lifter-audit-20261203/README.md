# 摘星者全量代码审计

**截至 2026-12-03（台北时间）｜GTSH 4.9.5.Alpha.4｜Forge 1.20.1 / 47.4.16｜基线 `master`，HEAD `2381f5772b8ac1f406366d01052bf8c823758fc2`。**

摘星者综合代码评级 **66/100（C+）**，代码简洁性 **15/25**。共记录 **20 项缺陷和技术债**，其中 P1 两项、P2 十四项、P3 四项。普通回归通过。最高优先级问题位于设施施工授权和账本故障隔离，影响范围可越过一台机器。出入仓与扣电的同步持久化仍是服务端性能风险。客户端问题集中在键盘操作、渲染状态、原生分辨率资源预算和动效设置执行。

## 审查范围与证据

3 个子代理并行审查服务端运行与存储、科研与工程、客户端与渲染。主审查人负责跨模块入口、依赖契约、权限与协议复核、独立构建、去重和定级。审计对象为磁盘上的当前工作树，包含与摘星者相关的未跟踪文件。[工作树文件清单与 SHA-256](inventory.csv) 记录 1,174 个路径，其中 510 个当时未跟踪。HEAD 用于定位基底，文件指纹用于定位审计正文所见的版本。构建前后共同清单的文件指纹一致，封存清单补入 3 个客户端验证文件。

| 覆盖面 | 审查入口和边界 |
| --- | --- |
| 主模块 Java（61 个文件） | 注册、成型、区块卸载、碰撞与可视状态。采集、能源、环体材料、AE 出入仓、开采结算、恒星演化、工业遗产和故障恢复。终端宿主、本地与远端调用、存档迁移。 |
| 主模块 Kotlin（67 个文件） | 科研树与工作台、结构进阶、认证、实验、教程与实训、技术档案与知识中枢。覆盖快照、持久化、交互、配额与测试接口。 |
| 客户端与集成源码（74 个文件） | 世界、终端、图鉴、HUD、Jade、JEI、加载公告、隐藏开屏、碰撞及平台 Mixin、状态包。单独检查 39 份摘星者着色器的入口与资源契约。 |
| 共享实现中的相关入口（82 个文件） | 跟进注册、配置、配方、渲染、人员系统、知识中枢、文化事件和归墟的摘星调用，检查各自与摘星者的契约。 |
| 数据、工具及验证 | 406 个命名资源、339 个事件规则候选、10 个共享注册与资源文件、10 个构建与工具入口（含 Rust 源、WASM 编译器）、86 个定向及共享测试和探针候选。清单也包含美术与语言资源，用于追踪代码依赖和数据版本。 |

Forge 是摘星者机器的主体。NeoForge 1.21.1 只追踪共享指南内容与入口。恒星云库、恒星超级样板仓、归墟与共享库沿实际摘星调用向外检查。路径数是清单范围，共享文件以相关调用为审查单位。严重度按实际影响定级，置信度按触发链证据定级。P1 表示服务可用性、数据完整性或多人权限等高影响问题。P2 表示影响主要功能、恢复、性能或可访问性的缺陷。P3 表示局部错误、扩展风险或技术债。P0 表示会造成普遍且急迫的灾难性损害。

## 已确认的缺陷

### SL-01 · P1 · 施工绕过领地授权

手动和自动结构升级最终进入同一个 `upgradePart`。它检查 `ServerLevel.mayInteract` 后扣料并直接更新环体方块。Forge 47.4.16 的实际字节码表明该方法只覆盖出生保护和世界边界。FTB Chunks 2001.3.8 的保护在各自方块事件里生效，现行施工路径未进入领地授权检查。影响为受保护区域的结构状态可能被其他设施的施工改写，有多人跨区块风险。源码与依赖字节码高置信，专服领地组合待验收。

在施工报价和提交前通过同一个权限适配检查所有目标位置，扣料前复核。验证批准和拒绝两侧，检查拒绝时供料、区块和施工凭据均保持一致。

证据见 [StellarEvolutionCommands.java:548](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L548)、[StellarEvolutionCommands.java:573](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L573)、[StellarEvolutionRuntime.java:713](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L713)、[StellarEvolutionTerminalData.java:661](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionTerminalData.java#L661)。

### SL-02 · P1 · 演化账本故障可能阻断启动或所有玩家登录

演化账本遇到已移除的存档资源键、未知数据格式等错误时拒绝给旧文件创建替代账本。该保护会抛出异常，而全局工业遗产登录订阅在检查玩家是否有遗产前就读取账本。Forge 登录事件位于完成登录调用内，异常可导致有效玩家被断开。损坏的压缩账本还可能在启服恢复预读阶段中断启动。高置信，源码和 Forge 依赖流程已核，当前审计未启动损坏存档。

让普通账本加载失败进入设施只读故障态，并给运维明确路径和原因。待提交后镜像恢复继续保留写入保护。验证未参与摘星的玩家可正常登录，以及核实失败原档保存、设施停产和后镜像一致性。证据见 [StellarEvolutionSavedData.java:86](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L86)、[StellarEvolutionSavedData.java:190](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L190)、[StellarEvolutionSavedData.java:801](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L801)、[StellarLegacy.java:245](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacy.java#L245)。

### SL-03 · P2 · 共振绑定缺少设备管理权限

星渊共鸣核心通过独立物品入口记录、连接或拆除一对一链接。写入时只核实端点类型、是否成型和占用情况，链接服务也未接收操作者。普通终端已区分设施操作者和所有者。可接触端点的玩家因此可能改变其他所有者的共振关系，暂停依赖该链路的归墟摘星模块。高置信，实际限制还取决于服务器部署的交互保护。

在两端按所有者或明确授权核验并统一记录关联操作，验证换主、跨维度、卸载和断开后正常重连。证据见 [StellarAbyssResonanceCoreItem.java:33](../../src/main/java/com/dishanhai/gt_shanhai/common/item/StellarAbyssResonanceCoreItem.java#L33)、[StellarAbyssResonanceCoreItem.java:46](../../src/main/java/com/dishanhai/gt_shanhai/common/item/StellarAbyssResonanceCoreItem.java#L46)、[StellarResonanceLinks.java:32](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResonanceLinks.java#L32)、[StarLifterControllerMachine.java:120](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java#L120)、[GuixuStarLiftingModule.java:65](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuStarLiftingModule.java#L65)。

### SL-04 · P2 · 服务端 tick 同步等待持久化

高频出入仓、扣电和结算在服务端线程进入事务提交。提交包含账本与相关后镜像的同步落盘，相关区块等待 `IOWorker.join()`。机器、AE 盘和写入目标累积时，部分 tick 会承担存储延迟。阻塞调用关系高置信，实际 MSPT 幅度待测。该问题延续上一轮 J-03。

先测单机、错相与同时运行时的 MSPT P95/P99 和磁盘等待。评估按原有提交顺序批量持久化，保留事务失败保护和重启幂等。证据见 [StellarEvolutionRuntime.java:467](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L467)、[StellarEvolutionRuntime.java:482](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L482)、[StellarEvolutionSavedData.java:259](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L259)、[StellarEvolutionSavedData.java:320](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L320)、[StellarPortJournal.java:150](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L150)。

### SL-05 · P2 · 入职引导跳过后可能无法通过正常入口补课

引导把跳过作为满足先修关系的条件，也把已跳过步骤永久排除在待办外。结业又需要全部必修进入已完成。章节总览只选首个已解锁步骤，前一个已完成步骤可挡住同章节后续的被跳过步骤。并行审查用默认课程对照了第七章 `certification`，`diagnosis` 先被选中，其余项目完成后仍无法毕业。高置信，尚无客户端交互验收。

章节显示全部可重修内容，完整课程优先选择待补做的必修，完成时退出跳过状态。验证完整课程、速览和旧档恢复。证据见 [StellarOrientation.kt:95](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt#L95)、[StellarOrientation.kt:163](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt#L163)、[StellarOrientation.kt:183](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt#L183)、[StellarResearchWorkspace.kt:1083](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L1083)、[StellarResearchWorkspace.kt:1165](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L1165)。

### SL-06 · P2 · 入职引导档案读失败后可能覆盖原文件

读不到现有档案时会初始化空进度。下一次选课、标记或保存会替换旧文件，原有课程状态和每台装置的目标记录可能无法恢复。高置信。独立实训档案已经实现读取失败保护，这是同一功能域可复用的策略。

识别首次初始化、读取失败与可恢复旧格式。保留故障原档，显式恢复后再放行写入。证据见 [StellarOrientation.kt:132](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt#L132)、[StellarOrientation.kt:211](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt#L211)、[StellarTrainingArchive.kt:152](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L152)、[StellarTrainingArchive.kt:266](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L266)。

### SL-07 · P2 · 实训中间工作进度可能回滚

自动存检查点依赖交互事件变更。采集中间刻持续增加模拟 `work`，直到结算才发出记账事件。没有交互事件时，离开实训入口也可能跳过保存。重开可退回上一个检查点，玩家已等待的模拟采集时间丢失。高置信，真实界面重进场景待复验。

根据持久状态的修订号写入检查点，正常退出时提交已发生的变更。补验启动后未完成首批时的退出与恢复。证据见 [StellarTrainingDesk.kt:188](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L188)、[StellarTrainingDesk.kt:234](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L234)、[StellarTrainingDesk.kt:362](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L362)、[StellarTrainingSession.kt:461](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSession.kt#L461)、[StellarTrainingSession.kt:528](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSession.kt#L528)。

### SL-08 · P2 · 大型认证规则可超过快照预算

认证条件对递归深度和每级宽度有限制，单节点仍可含大量条件与文本。评估结果和多个历史字段随认证快照整体同步。Forge 的 `FriendlyByteBuf.readNbt()` 使用 2 MiB NBT 计量限额，现行同步未给认证结果单独限额。大型自定义规则可能增加客户端解包失败、服务端评估和存档膨胀的风险。默认数据尚无超限证据，源码与 Forge 字节码核对为高置信。

在资源载入时限制累计节点、文本与快照成本，详情和历史按预算传输。证据见 [StellarEngineeringCertification.kt:142](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringCertification.kt#L142)、[StellarEngineeringCertification.kt:218](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringCertification.kt#L218)、[StellarEvolutionRuntime.java:389](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L389)、[StarLifterTerminalSync.java:521](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L521)、[StarLifterTerminalSync.java:668](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L668)。

### SL-09 · P2 · 折射渲染污染颜色写掩码并依赖外部像素上传状态

折射 pass 在 `finally` 把四个通道都设为可写，入口提前返回也会修改来时的掩码。第三方渲染先限制颜色通道时，后续阶段可能写错颜色或透明度。深度纹理分配还会继承调用方的 `GL_PIXEL_UNPACK_BUFFER`，帧缓冲初始化失败可持久到深度目标标识或尺寸变化。隐藏 OpenGL 原语试验确认了绑定容量不足的 PBO 时纹理分配返回 1282、解除绑定时返回 0。实际第三方光影互操作待测。

在进入 pass 前记录并恢复原掩码，覆盖捕获成功和早退两条路径。复用现有日冕深度处理的解包状态隔离。证据见 [StarLifterRefraction.java:80](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L80)、[StarLifterRefraction.java:124](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L124)、[StarLifterRefraction.java:143](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L143)、[CoronaDepth.java:54](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaDepth.java#L54)、[StarLifterRenderer.java:215](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRenderer.java#L215)。

### SL-10 · P2 · 工作台的全分辨率目标绕过像素预算

工作台计算了像素预算，但原生场景和工作台预览仍固定分辨率，预算主要影响采样。按场景 RGBA8、预览 RGBA16F 和两份 4 字节深度缓冲估算，4K 的基础目标约 126.6 MiB，8K 约 506.3 MiB，实际还取决于驱动、额外阶段和采样。目标重建先释放旧目标，HDR FBO 不完整会抛出。情形包含高分辨率、显存压力和改变窗口尺寸。高置信的是代码路径和名义内存开销，实际失败阈值待测。

保留原生优先策略，允许按预算降低场景目标分辨率，保证帧缓冲失败时仍可操作二维终端。证据见 [StellarWorkbenchScene.kt:80](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchScene.kt#L80)、[StellarSceneGlass.java:135](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSceneGlass.java#L135)、[StarLifterTerminalPreview.java:317](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTerminalPreview.java#L317)、[StellarHdr.java:70](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarHdr.java#L70)。

### SL-11 · P2 · 减少动效仍会更新高级环体动态材质

启用全局减少动效或停用对应背景动画后，场景与环体时钟会冻结，工作台与普通终端仍把实时 `gameTick` 传给材质。动态材质使用该时钟更新动画相位和变更过渡，装置高阶材质仍可能活动。代码路径高置信，强度与可见度待实机核实。

让光学、材质和视觉过渡统一使用按策略处理的视觉时间，业务状态继续以实时更新。证据见 [StellarWorkbenchScene.kt:86](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchScene.kt#L86)、[StarLifterTerminalPreview.java:125](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTerminalPreview.java#L125)、[StarLifterTerminalView.java:1247](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java#L1247)、[StarLifterMaterialRender.java:54](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMaterialRender.java#L54)。

### SL-12 · P2 · 旧版重捕扣料与储量恢复分别保存

经典模式重捕从背包扣料并修改维度的独立 `SavedData`，依赖常规保存顺序。如果进程在两类文件持久化之间中断，重启时可能只看到扣料或储量恢复的一侧。源码显示缺少共同事务，真实中断窗口待验证。演化模式由另一套事务路径处理。

为旧版重捕建立玩家物品与储量的共同提交凭据，或纳入同语义的后镜像机制。验证分阶段中断重启并核对材料和储量。证据见 [StarLifterControllerMachine.java:386](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java#L386)、[StarLifterControllerMachine.java:400](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java#L400)、[StarLifterWorld.java:188](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L188)。

### SL-13 · P2 · 选中配方失效时自动科研队列也停止

失效配方下仍可排出已结算产物，运行函数随即在队列处理前返回。已有足够科研点和前置条件的队列不会推进，手动科研入口依然可用。触发条件包括数据包重载移除或替换当前配方。源码高置信，热重载场景待验收。

让科研队列依赖设备和研究前置、点数与写入保护，避免由采集配方解析结果决定是否运行。证据见 [StellarEvolutionRuntime.java:738](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L738)、[StellarEvolutionRuntime.java:750](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L750)、[StellarEvolutionCommands.java:190](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L190)。

### SL-14 · P2 · 可用于成型的普通 ME 扩展出仓无法承接演化产物

结构按物品/流体输出能力接受 GTLCore 的 `me_extended_export_buffer`。现有产出转换只适配摘星者已有可靠仓与特定 GTCEu 标准仓，普通本地仓路径排除 `IGridConnectedMachine`。实装依赖的仓类型与能力已通过字节码核实。仅使用该扩展仓时机器可以成型，产物留在虚拟库存，容量耗尽后停产。真实模组组合待验收。

让成型反馈和终端诊断提示哪些端口具备可恢复的出仓能力。按端口恢复契约增加支持后再放行提交。证据见 [StarLifterStructure.java:30](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterStructure.java#L30)、[StarLifterStructure.java:111](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterStructure.java#L111)、[StellarHarvestRecipe.java:173](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarHarvestRecipe.java#L173)、[StellarHarvestRecipe.java:219](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarHarvestRecipe.java#L219)。

### SL-15 · P2 · 设置与运行控制的裁切项目无法用 Tab 到达

工作台设置和运行控制只登记完整露出的动作。Tab 遍历登记后的动作，自动滚动只处理主导航。窄屏、高 GUI Scale 或长列表时，已裁切的控制项要先用滚轮移入视口，纯键盘无法逐项到达。源码高置信，真实键盘及辅助功能组合待复验。

使可聚焦项有独立于绘制裁切的稳定标识，键盘选项切换时自动滚动当前内容容器。证据见 [StellarWorkbench.kt:1110](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1110)、[StellarWorkbench.kt:1286](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1286)、[StellarWorkbench.kt:1877](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1877)。

### SL-16 · P2 · 恢复流程在校验全部后镜像前已写入部分存档

恢复先写区块、无线能源，再验证和写入虚拟盘及玩家后镜像。待提交记录缺少后镜像或目标 `level.dat` 无法读取时，可在部分文件已更新后中止启服。恢复日志仍保留，补全后可重放。源码路径高置信，影响依赖损坏或不完整的待恢复数据。

在改写第一个目标前检查全部记录的结构和目标可读性，保留日志并校验幂等。证据见 [StellarEvolutionSavedData.java:202](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L202)、[StellarEvolutionSavedData.java:304](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L304)、[StellarEvolutionSavedData.java:351](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L351)。

### SL-17 · P3 · 远端世界视觉同步扩展成本偏高

每个维度的视觉更新向该维度所有连接发送。客户端为每条更新在线性列表中匹配装置，批量变化时最坏为 `O(移动装置数 × 装置数)`。装置的成型与移除也会下发整维度快照。多装置、多玩家时增加不在观察距离内的同步开销。复杂度高置信，实际带宽与帧时影响待样本。

用控制器标识与实例代次索引视觉更新，再评估按可见区域订阅和快照分片。证据见 [StarLifterWorld.java:63](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L63)、[StarLifterWorld.java:119](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L119)、[StarLifterWorld.java:267](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L267)。

### SL-18 · P3 · 同维度快照抹掉其他装置的环相位校正

新机器成型或旧机器拆下时发整维度快照，客户端以新装置实例直接替换原列表。包携带当前视觉状态，但没有保留同一实例正在进行的相位纠正，其他装置可能在修正期间出现可见跳变。源码高置信，跳变幅度待实测。

按控制器和启动刻合并同一实例的状态，验证相邻机器成型和拆除期间环相位连续。证据见 [StarLifterWorld.java:55](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L55)、[StarLifterWorld.java:97](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L97)、[StarLifterSyncPacket.java:16](../../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterSyncPacket.java#L16)、[StarLifterInstallation.java:102](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterInstallation.java#L102)。

### SL-19 · P3 · 科研工作台 GPU 探针仍读取旧背景着色器

`stellarResearchGpuProbe` 读取 `stellar_research_sky`，现行生产工作台走 `StellarBackgroundRenderer` 和模型组合路径。旧任务成功无法验证当前工作台合成。已有通用背景探针能验证背景的单独职责。代码路径高置信。

让工作台组合探针调用当前生产入口，或明确标明旧任务的实际用途。证据见 [build.gradle:563](../../build.gradle#L563)、[StellarResearchGpuProbe.java:160](../../src/test/java/com/dishanhai/gt_shanhai/client/loading/StellarResearchGpuProbe.java#L160)、[StellarResearchWorkspace.kt:842](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L842)。

### SL-20 · P3 · Kotlin 跨语言可见性已产生升级警告

本轮使用 Kotlin 2.2.21。实训与科研适配部分 `internal` API 暴露包级 Java 类型，编译器报告该写法将在 Kotlin 2.4 成为错误。当前构建成功，升级时会影响编译。已由本轮编译直接确认。

将相关入口收窄至实际作用域，或改用当前包内调用已依赖的公开数据接口。证据见 [build.gradle:7](../../build.gradle#L7)、[StellarResearchSource.kt:17](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchSource.kt#L17)、[StellarTrainingSession.kt:26](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSession.kt#L26)、[StellarWorkbench.kt:51](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L51)。

## 条件性风险与设计缺口

- **已缓冲的材料缺少取回通道。** 切换配方会保留未结算材料。已有说明明示此行为。若新旧配方用料不重合，旧材料会留在内部虚拟库存，直到能再次选择使用该材料的配方。永久移除旧配方时应考虑增加可审计的停机退料通道。来源见 [stellar-evolution.md:72](../stellar-evolution.md#L72)、[StellarEvolutionRuntime.java:897](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L897)、[StellarEvolutionRuntime.java:1074](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L1074)、[StellarEvolutionRuntime.java:1117](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L1117)。
- **Jade 储备口径。** 演化批次可采集已连接星源，Jade 的「恒星储备」字段始终读取母星。若产品要展示设备正采集的星源，界面可出现工作状态正常且储量长期不变或为零。须确认设备面板应显示母星、当前源或多个源的总量。来源见 [StellarEvolutionRuntime.java:870](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L870)、[StarLifterHudTelemetry.java:249](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterHudTelemetry.java#L249)、[StellarHudReadout.java:50](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarHudReadout.java#L50)。
- **实训视口和资源热重载。** 当前屏幕跨模型热重载保留时，外层投影缓存没有模型代次。资源包替换图集后可能沿用旧 UV，直到结构或视角变化，待实际重载验证。来源见 [StellarTrainingViewport.kt:269](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingViewport.kt#L269)、[StellarTrainingMaterials.kt:23](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingMaterials.kt#L23)。
- **经典重捕的操作员权限。** 距离、报价和回放写保护已经覆盖。该入口允许未取得主控管理权的操作者用自己的材料恢复经典母星，需要产品明确是否允许代为维护。来源见 [StarLifterTerminalSync.java:282](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L282)、[StarLifterControllerMachine.java:386](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java#L386)。
- **动画计算跨 WASM 边界的成本。** `StarLifterLifecycle` 的一次重定位调用 motion 3 次、envelope 4 次，调用前还可能求目标转速。输入重用提供合并计算的空间，用多装置采样确定是否值得改 ABI。来源见 [StarLifterLifecycle.java:28](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterLifecycle.java#L28)、[StarLifterVisualState.java:90](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterVisualState.java#L90)。

## 代码简洁性与评级

这是对当前源码的工程判断。评级 A 为 90–100，B 为 75–89，C+ 为 65–74，C 为 60–64，D 低于 60。综合分为正确性和恢复 22/35、简洁性和边界 15/25、性能与资源 10/15、权限与集成 11/15、测试与可验证性 8/10。高影响缺陷以优先级跟踪。

| 子系统 | 代码评级 | 简洁性 | 评分依据 |
| --- | ---: | ---: | --- |
| 多方块、成型、结构和碰撞 | 79（B） | 19/25 | 不可变结构网格在匹配、材质与碰撞间复用。生产设备索引、视图同步和生命周期仍互相牵引。 |
| 开采、库存、能源、恢复 | 64（C） | 15/25 | 共享账本和 `BigInteger` 计算有价值。一次机器状态变化牵涉多类持久化，异常隔离与性能成为主要扣分点。 |
| 科研、认证、工程和实训 | 61（C） | 13/25 | 规则与场景有可复用模型，施工授权、进度回卷、快照上限和界面耦合仍有缺陷。 |
| 终端、工作台、UKN、HUD 与配方展示 | 67（C+） | 13/25 | 复用了统一渲染与公共档案。多个视图同时承担输入、布局、业务状态、动作和协议映射。 |
| 世界预览、Rust/WASM、着色及加载 | 76（B） | 18/25 | Rust 核与 Java 适配职责明确，几何、着色和光学分层清楚。GPU 状态传递、像素预算及动效时钟仍有职责交叉。 |
| 注册、运行适配与自动验证 | 76（B） | 18/25 | 当前依赖可隔离重建，有负载与恢复用例。多人权限、资源故障和光影互操作的自动验证不足。 |

简洁性最主要的债务是职责聚集。`StellarResearchWorkspace.kt` 4,683 物理行，同时处理画布、布局、焦点、页面动作及绘制。`StellarEngineeringArchive.kt` 2,574 行，集中了知识视图、交互与生命周期。`StellarTrainingDesk.kt` 2,271 行，承担课程控制、持久化触发和面板绘制。`StarLifterTerminalView.java` 2,221 行、`StellarWorkbench.kt` 2,070 行，同一时序策略要在多处保持一致。`StellarEvolutionRuntime.java` 1,227 行，连着机器运行、科研、文化事件与事务提交。分治应沿实际责任，优先已有可插入契约的职责边界和有回归用例的状态转换。行数用于量化维护面，在本次评分中由职责、调用深度和状态耦合解释。

## 既有审计回读

- `J-03` 同步端口 I/O 仍成立，见 SL-04。旧账本损坏保护仍保留，但外围错误影响扩大，见 SL-02。旧实训归档读失败保护在当前 `StellarTrainingArchive` 生效，入职引导仍有独立缺口，见 SL-06。
- 现行图鉴 `StarLifterDossierTest` 重新编译通过，本轮 3 项均通过。旧测试快照记录的构造签名失败已与当前工作树区分。
- 微交互旧报告中的显式提交/取消、回执原位反馈、遮挡动作阻断和开采释放确认，当前源码可找到相应处理。尚需真实键鼠和小窗口组合验收。来源见 [stellar-terminal-microinteraction-review-20261203.md](../stellar-terminal-microinteraction-review-20261203.md) 与 [StellarWorkbench.kt:169](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L169)、[StellarWorkbench.kt:1790](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1790)。
- 旧的晋级凭据差分在本轮排查中复核过。晋级写入前复制原 NBT，新对象才发生变化，当前证据支持差分能够发送。来源见 [StellarEvolutionProgress.java:179](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionProgress.java#L179) 与 [StarLifterTerminalSync.java:769](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L769)。

## 本轮验证与待验收

- Forge 1.20.1 隔离 Gradle 8.8/JDK 21 构建输出。显式选用 SH-Better-UI Forge dev 1.0.18 和 SH-Common-Lib Forge 0.4.1。主源码、测试源码、WASM 编译及转换、资源编译、重混淆和随包彩蛋扫描成功。定向 `test` 的 36 个测试类共 206 项，0 个失败、错误或跳过。包含图鉴、结构与碰撞、视觉数据、演化与结算、仓室日志、认证、客户端数值和实训状态。
- 当前 Rust 源独立编译并执行 8 个测试，全部通过。GTBSS 按本轮构建记录编译 26 个结构。三语指引脚本检查 9,152 个语言键、106 份 UKN 资源与 93 篇 GuideME 页面，0 个错误。脚本测试 6 项通过。15 份摘星 KubeJS 验收脚本通过 `node --check`，此结果只覆盖语法。
- 隐藏 OpenGL 3.3 的加载背景探针在 RTX 4060 Laptop 上完成 10 组、每组 100 帧。并行视觉审查另编译并链接了 19 个相关 GLSL 程序，成功 19 个。相关输出来自离屏探针。运行生产世界渲染、第三方光影和界面交互仍需实机。
- 科研关系报告 `--check` 成功。依赖字节码用于核实 Forge 与 FTB Chunks 的权限边界、NBT 限额与登录异常链路，以及 GTLCore 端口继承关系。
- 待实机验证的重点包括 Forge 独立服的领地和两端权限、坏账本和真实强制中断恢复、同坐标换主、区块卸载、长时多机 MSPT、光影与高 DPI 组合，以及减少动效和全屏/图鉴的键鼠覆盖。NeoForge 共享指南的交互也保留为开放验收。
- 归档记录本次审查的源码、发现、评分和证据。业务和测试源码不涉及审计改写，定级状态可在后续修复时引用问题编号。

[验证记录](verification.md) 保存关键命令、退出状态和 GPU 摘要。[归档文件校验](SHA256SUMS.txt) 可用于核对文件内容。
