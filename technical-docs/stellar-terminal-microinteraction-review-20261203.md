# 摘星者全屏终端 UI 与微交互审查

审查日期为 2026 年 12 月 3 日（台北时间）。对象为 GTSH Forge 1.20.1 当前工作区，基准提交 `2381f5772b8ac1f406366d01052bf8c823758fc2`，包含工作区内已有的终端实现。报告合并了布局审视与微交互补审，交付仅新增本归档。

优先问题集中在两处。控件被遮挡或滚出视口时，键盘焦点和拖动预览没有同步结束。暂停、恢复及诊断复检的入口能发送请求，但原处的视觉反馈不足以区分等待和执行结果。标准工作台在常规缩放下层次清楚，中央模型、导航和检查器适合保持现有分区。

## 入口和状态链

- 主控通过 LDLib 容器打开普通终端，放大按钮在同一个容器上启动 `StellarWorkbench`。工作台接管全屏绘制和输入，原生物品槽与服务器同步仍由原容器维护。审查覆盖总览、恒星工程、开采、共鸣、诊断、运行控制、设置、星源网络，以及科研和知识库的进出衔接。[主控构建](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java#L102>) · [全屏切换](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalDisplay.java#L16>) · [LDLib 输入分派](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterTerminalDisplayMixin.java#L32)
- GTSH 每帧重建可命中的控件，决定按压、焦点、选中、禁用与回执状态。`StellarResearchControls` 把状态交给 UUK 的 `MicroInteractionEngine`。每个控件 ID 使用一条可中断轨迹，按压 55 ms、悬停 140 ms、其余 205 ms。快速切换从当前采样值接续，减少动效时直接应用目标。全屏按钮以玻璃强调量、按压缩放、轮廓和图标显示反馈。[控件状态与时长](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchControls.kt#L33>) · [全屏按钮绘制](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1486>)
- 常规按钮以同一圆角形状绘制和命中，按下后移出并释放会取消。相机、检查器分隔条、物品抽屉与滑块各有自己的拖动处理。机器指令已有请求序号及回执，工作台在不同入口呈现这些回执的方式存在差异。[按下与释放](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1562>) · [请求与超时](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L128>)

## 按影响排序的发现

### P2 · 光学滑块结束拖动后可能保留临时值

在「画质与终端」的星空背景组拖动模糊或亮度，保持左键按下并转动滚轮，使当前行移出可见范围后再松开左键。工作台仍把释放交给原滑块。该行在重绘时已被标记为不可见，SH-Better-UI 1.0.18 的 `UiSlider.finishPointerEdit` 在使用双参数 `setOnCommit` 时只清理按压标记，既不提交也不调用取消回调。临时值继续优先于已保存配置，恢复本组默认值也只重置持久值。把滑块拖离再拖回起始档位后松开，同样会留下临时覆盖，直到后续成功提交或退出工作台。直接按 Esc 取消已有处理。

验证时对照滑块文本、实际场景与持久值，覆盖正常松开、Esc、滚出视口后松开、回到起始档位后松开，再检查恢复默认值。GTSH 已可使用 UUK 带提交条件的重载来结清这类拖动。 [工作台滑块绑定](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L168>) · [设置行可见性](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1196>) · [释放分派](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1668>) · [临时值](../src/main/java/com/dishanhai/gt_shanhai/config/ShanhaiUiClientConfig.java#L481) · [重置背景设置](../src/main/java/com/dishanhai/gt_shanhai/config/ShanhaiUiClientConfig.java#L830)

### P2 · 物品抽屉遮住的动作仍可通过键盘执行

在恒星工程页打开物品抽屉。页面仍登记下方的「结构认证」和其他操作，随后抽屉绘制在上方。鼠标命中会排除抽屉覆盖区，`Tab` 和 `Enter` 只检查控件是否属于当前交互层，仍会纳入被盖住的操作。用留存日志的 360 × 225 GUI 坐标和当前布局推算，「结构认证」位于 `(144, 141)`，尺寸 `99 × 21`。抽屉的横向范围为 `56–304`、底边为 `191`，展开高度达到 50 后即可完全遮住该按钮。焦点仍可跳入该区域，按键可能打开结构认证。

验收应检查抽屉打开、展开中、关闭中，以及关闭后的鼠标与键盘可达范围。 [操作区布局](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L677>) · [工作台与抽屉的绘制顺序](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L305>) · [鼠标遮挡规则](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1552>) · [键盘激活](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1749>) · [Scale 4 坐标日志](../tmp/stellar-review-qa-20261202-053709/logs/kubejs/client.log#L101) · [抽屉实机截图](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-inventory-scale4.png)

### P2 · 窄屏键盘导航越不过裁切，部分焦点没有可见提示

1440 × 900、GUI Scale 4 的留存实机画面只显示到「结构诊断」。滚轮能够移动左栏，`Tab` 只遍历当前已绘制的按钮，也不会滚动左栏。`Alt+1` 至 `Alt+7` 可进入主页面，两个服务入口需要先滚动。开采和设置的搜索框走鼠标或 `/`，未加入 `Tab` 顺序。宽屏工具栏中的共鸣状态、科研／运行等级等文字也能获得键盘焦点，但它们只登记点击区域，文字绘制没有焦点提示。确认窗口默认把焦点交给「取消」，鼠标打开时焦点轮廓尚未显示。取消或确认后仍保留弹窗控件 ID，下一次按 `Tab` 会从页面可用控件的首项重新开始。

验收至少覆盖 Scale 2／4 下的 `Tab`、`Shift+Tab`、搜索、从弹窗返回发起控件，以及减少动效下的静态焦点可见性。 [状态文字控件](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L396>) · [导航裁切](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L441>) · [弹窗焦点](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1046>) · [焦点绘制](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1480>) · [键盘遍历](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1726>) · [Scale 4 实机截图](../tmp/stellar-review-qa-20261202-053709/screenshots/terminal-depth-overview-4.png)

### P2 · 底栏启停与诊断复检缺少原位回执

在工程总览发出暂停或恢复命令后，底栏只变为不可用并保留原标签。等待、拒绝或超时的文字在「运行控制」页能看到，底栏也没有说明访客的只读限制。诊断复检按钮在请求等待时看起来仍可按，重复请求会被同步层拦截。复检回执显示在诊断内容里，并随回执到期自动移除。两处均可复用已有回执，无需为视觉反馈另发请求。

验收要在发起原位辨认处理中、成功、拒绝、超时与不可用原因，并在关闭音效及减少动效时复验。 [启停底栏](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L500>) · [复检按钮](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L884>) · [运行控制回执](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1023>) · [同步层](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L128>)

### P2 · 按下后收到新快照，松开时可能执行新状态对应的动作

全屏工作台在按下时只记控件 ID，释放时查找该 ID 的最新回调。以底栏启停为例，按住显示「暂停开采」的按钮，若同步更新使同一 ID 改为「恢复开采」，保持指针在原处释放就会调用恢复动作。星源网络的配方轮换也会读取重绘后重新计算的目标。该结论来自输入与快照路径，尚未在实机制造同帧时序。已经打开的再激活确认会保留所展示的报价，客户端提交和服务器扣料前均会重校验。

验收时在按下与释放之间注入新的运行状态或配方列表，检查旧手势是否被取消，或仍只提交按下时明确选定且仍有效的动作。 [启停命令闭包](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L500>) · [配方目标计算](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L851>) · [释放时重新取回调](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1668>) · [报价复核](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L158>) · [服务端报价校验](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java#L291>)

### P2 · 无关操作的确认按钮显示「确认投入」

「启用科研工作台」建立演化站点，「恢复终端默认值」重置本机配置。两者与再激活恒星共用弹窗，确认键固定为 `capture.pay`，简中显示「确认投入」。这使科研登记和本机重置看起来也需要支付材料。验收时应逐一核对三种弹窗的动作语义和三语显示，同时保留再激活的报价与校验。 [科研／再激活入口](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L980>) · [默认值入口](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1174>) · [弹窗](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1408>) · [简中按钮](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json#L2946)

### P3 · 配方入口缺失状态，开采格子在按下时就跳转

- JEI 未加载或运行时未就绪时，底栏「查看配方」及运行控制的「恒星解构」仍可点击，调用随即返回。普通窗口已有可用性判断。 [底栏入口](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L509>) · [运行控制入口](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L978>) · [普通窗口判定](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java#L452>) · [配方打开逻辑](<../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java#L1544>)
- 开采页物品／流体条目在鼠标按下时就打开来源或用途，`Shift+左键` 当场跳到工程知识库。按住后移出目标再松手无法取消，和同页筛选按钮的释放规则不同。应分别验收左键、右键、组合键、移出释放和返回开采页。 [开采输入](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1619>) · [条目分派](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchResources.kt#L181>)

### P3 · 星环背景削弱入口轮廓，两个不同操作共用电源图标

恒星工程截图中，「科技树」「结构认证」「星源网络」的底板压在细节密集的环体上，低透明度边框不易辨认。Scale 4 时，右上角「关闭终端」与底栏「暂停开采」共用电源图标。右上角关闭整个终端，旁边的对角箭头才是返回普通窗口。核验时应同时查看标准、高对比和关闭模糊的状态，并以悬停、键盘焦点和按压截图比对图标与轮廓。 [恒星工程实机截图](../tmp/stellar-review-qa-20261202-053709/screenshots/terminal-depth-star-2.png) · [Scale 4 实机截图](../tmp/stellar-review-qa-20261202-053709/screenshots/terminal-depth-overview-4.png) · [标题栏控件](<../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L423>)

## 验证记录

- 本轮核对了工作区源码、12 月 1 日及 12 月 2 日的留存截图和日志，并用 `javap` 查验本机 `sh_better_ui-1.0.18-dev.jar` 中 `MicroInteractionEngine` 和 `UiSlider` 的 API、滑块结束拖动字节码，以及 Forge 1.20.1 `AbstractWidget.mouseReleased` 的分派。GTSH 默认从相邻库目录选择最高 Forge dev JAR，显式 `-PshBetterUiJar` 可改选。该 JAR 的 SHA-256 为 `dd713b8a6ef20002c0d44d39676cb85eb655d18fe12ee06fd9b9c0c7bc44ab52`。 [依赖选择](../build.gradle#L115)
- 12 月 1 日的隔离 Forge 验收覆盖圆角按压与移出取消、键盘轮廓、GUI Scale 2／4、真实槽位、异常定位和资源重载。12 月 2 日的隔离验收另覆盖四环选择、关闭预览清除拾取、恢复预览及退出。[渲染内核验收](stellar-terminal-render-kernel-20261201.md#验证记录) · [12 月 2 日复验](star-lifter-review-follow-up-20261202.md#验证) · [键盘焦点截图](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-control-keyboard-focused.png)
- 本轮未启动 Minecraft、重跑构建或部署。滑块遮挡、控件焦点、真实回执时序和纯键盘操作的新发现以源码、字节码或布局推算为证据。独立服多人、三语小视口、高 DPI、第三方光影和长时资源行为仍需实机验收。归档中的 `tmp` 链接指向本机留存证据。 [既有验收待办](../TODO.md#摘星者恒星工程全屏工作台)
