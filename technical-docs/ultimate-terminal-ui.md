# 山海终极终端界面重构

## 原版入口与业务约束

原版工作区基线为 `4379528d` 加既有本地改动。隔离 Forge 1.20.1 实例使用已有 Alpha.2 JAR，SHA-256 为 `d72ab2643e564dc6ed28f94a12664c2e226e3e4eb15e7855bbefa383c2a42e38`。简体中文，1440 × 900，GUI Scale 2，角色位于摘星者站点。首轮录制漏掉有效施工页与转场画面。补采目录 `tmp/ultimate-terminal-qa/bench-final-baseline/screenshots` 保存稳态施工页、稳态部件页及能观察到横向文字拖影的转场帧。

| 入口或数据 | 原有行为与职责 |
| --- | --- |
| 右键空气 | 终端物品行为经客户端入口打开设置。设置从手持物副本读取，写入经既有单字段包发送。 |
| 配置 | 物品 `gt_shanhai_terminal` 版本 4。重复层数默认 0，全局范围 0–648。无仓室和下单默认开启。镜像、部件替换、绝对替换、AE、拆解、模块检查默认关闭。旧 AE 请求标记沿用既有迁移。 |
| 重复结构 | 终端保存请求值，结构适配器在取得控制器后按各段最小/最大值约束。固定方向结构有自己的规划路径。设置页没有正在施工的控制器引用。 |
| 部件 | GTL 的 `BlockMap.tierBlockMap` 提供分类与等级。当前目标为单一分类与等级，已有 `TierSelections` 保存各分类上次等级。部件替换开关决定规划器是否使用该目标。 |
| AE 绑定 | 潜行右击在线 AE 节点写入维度和坐标。操作时服务端验证维度、区块、节点和网格，再通过原有材料服务取料或回收。界面仅凭绑定坐标不能判断连接。 |
| AE 合成 | 生存模式请求缺料方案，方案就绪后再次普通右击提交，然后潜行右击同一目标按现有材料施工。配置包关闭 AE 或下单时继续清理待确认任务。 |
| 扫描 | 左击经原有客户端及服务端入口做结构扫描。开启模块检查后，受支持的主机改为标出模块插槽。扫描和施工回执继续进入已有报告界面。 |
| 施工与拆解 | 绑定判定优先处理。拆解随后优先于创造模式直建、普通施工和潜行确认。普通生存施工按原有预检和替换确认处理。绝对替换由结构规划器标记不匹配的受阻位置。 |
| Tooltip、指南、商店 | 终端原 Tooltip 集中展示状态和完整用法。全局 UUK 渲染器支持原生 Tooltip 组件及边缘避让。商品快捷键仅在本机目录能定位对应商品时出现。 |
| 原版渲染 | 固定设计坐标整体缩放，两页共享同一滚动目标。转场把离场和入场内容一起绘制，再请求整页模糊，文字与物品模型因此参与采样。 |

## 新实现

- 终端在单个原生 Minecraft Screen 中显示施工、部件、AE 网络、高级操作和指南。宽度决定侧栏或顶部导航。各页和部件分类保存滚动位置与内容焦点。
- 重复层数步进器由文本框、正负步进、按住连发和滑块组成。滑块支持 Shift 精调和键盘边界。全局上限与配置读写共用同一常量，结构段范围仍在规划时计算。
- 部件项使用原生物品模型和 Tooltip。列表读取已注册分类，选中项显示当前目标，各分类显示上次选择。使用原有替换开关可停用替换并保留选定部件。现有包不接受空分类，清除持久化选择未加入。
- 材质沿用 UUK 的主题、圆角、玻璃采样与减动效设置。完整和均衡档在前景绘制前采样背景，性能档取消采样。页面内容按整数逻辑像素移动，离场内容不再绘制。UUK 弹簧用于页面、滚动、选中及开关，原生组件保留文字输入和物品绘制。
- Tooltip 默认展示设备状态、风险和操作方式。Shift 展开绑定与替换信息。槽位悬停 G 打开只读指南，终端内 G 切到指南页。继续使用已有商店键绑定和商品匹配逻辑。
- 无 UUK 仓库源码变更。画面消费已发布于本地的 Forge UUK 1.0.18 API。

| 文件 | 职责 |
| --- | --- |
| [UltimateTerminalScreen.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalScreen.java) | 自适应布局、页面、原生物品、步进器、焦点、滚动、热键和反馈。 |
| [TerminalTheme.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/TerminalTheme.java) · [TerminalIcons.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/TerminalIcons.java) | UUK 主题、玻璃档位、图标栅格缓存与释放。 |
| [UltimateTerminalTooltip.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalTooltip.java) · [ShanhaiTooltips.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/ShanhaiTooltips.java) | 默认与详情内容、G 指南入口、共享 Tooltip 样式。 |
| [ShanhaiUltimateTerminalBehavior.java](../src/main/java/com/dishanhai/gt_shanhai/common/item/ShanhaiUltimateTerminalBehavior.java) · [ShanhaiUltimateTerminalConfig.java](../src/main/java/com/dishanhai/gt_shanhai/common/item/ShanhaiUltimateTerminalConfig.java) | 将 Tooltip 委托给客户端，共用重复层数约束并读取已有部件记录。 |
| [ShopItemHotkey.java](../src/main/java/com/dishanhai/gt_shanhai/client/shop/ShopItemHotkey.java) | 在原有商品匹配成功时显示终端的本地化商店提示。 |
| [简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json) · [繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json) · [英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json) | 页面、操作与风险提示翻译。 |
| [界面回归](../src/test/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalScreenSourceTest.java) · [终端契约回归](../src/test/java/com/dishanhai/gt_shanhai/common/item/ShanhaiUltimateTerminalSourceTest.java) | 核对新入口、配置绑定及 Tooltip，并保留服务端契约断言。 |

## SVG 资源

`assets/gt_shanhai/textures/gui/ultimate_terminal/` 下包含 24 × 24 视口图标。资源名为 `terminal`、`scan`、`build`、`repeat`、`mirror`、`parts`、`replace`、`sc`、`sepm`、`cal`、`coil`、`network`、`binding`、`materials`、`recover`、`order`、`chambers`、`force`、`dismantle`、`warning`、`guide`、`back`、`close`、`search`、`confirm`、`cancel`。沿用 UUK 提供的 JSVG 运行件和密度分档，静态 SVG 按档光栅化为带透明度的纹理，依据当前主题着色。关闭界面时释放纹理。

## 验收范围

- [x] 采集同场景有效原版施工设置页与原版转场关键帧。
- [x] 对候选包执行隔离客户端交互并核对实际加载的 JAR 和截图。数字输入 128 后步进为 129，点击部件与拆解开关，读回服务端同步的物品配置。潜行右键实际 AE 节点后读回 `minecraft:overworld` 的 `604, 204, 516`。生存模式下从背包槽位悬停进入指南，并左键摘星者控制器取回服务端扫描报告。
- [ ] 在生存以及独立专服验证 AE 取料、回收、合成提交、下单取消和完整结构施工/拆解。
- [x] 验证 GUI Scale 2 和 4、逻辑窄窗口顶部导航、简中与英文施工页、默认 Tooltip 和 G 指南入口。
- [ ] 复验繁中实际版面、Shift Tooltip、JEI 商店跳转、减动效与连续快速输入边界。默认 Tooltip 中仍会同时显示 GuideME 和终端的 G 提示。
- [ ] 对同场景收集前后帧时间、首开、分配率、GPU 时间/显存和反复切换后的资源占用。单次抓图期间的 FPS 不作性能结论。

## 构建与自动检查

- Forge 1.20.1 使用 JDK 21、SHBUI 1.0.18 与 SHCLIB 0.4.1 构建。`jar releaseJar` 成功，最终 JAR 的 `verifyModJar` 成功。终端相关 JVM 定向回归 87 项通过。
- `check_guidance_text.py` 报告零错误。26 个 SVG 使用 JSVG 光栅化至 16 × 16，均有可见内容且透明度图形各异。实际图标仍需从游戏截图检查。
- 首轮客户端已确认服务端物品同步。测试复现了 Skija 原生库不可用导致首版候选图标缺失，后续候选改走静态 SVG 光栅化。首轮测试夹具传入了错误的 GUI Scale 数值类型，相关截图以修复后复验为准。
- 最终候选为 [GTSH 4.9.6.Alpha.2 Forge 1.20.1](../tmp/ultimate-terminal-qa/build/libs/gt_shanhai-4.9.6.Alpha.2.jar)。构建件与隔离客户端实际加载件的 SHA-256 一致，为 `e8089b514136306e03a4cf955b0097362535a070f268ede6144ad3cdbf0d19e3`。

## 真实渲染

| 场景 | PNG |
| --- | --- |
| 施工配置 | [原版](../tmp/ultimate-terminal-qa/bench-final-baseline/screenshots/settings-settled.png) · [候选](../tmp/ultimate-terminal-qa/release-client/screenshots/01-construction.png) |
| 重复层数编辑 | [编辑为 128 层](../tmp/ultimate-terminal-qa/release-client/screenshots/02-repeat-input.png) |
| 功能部件 | [分类](../tmp/ultimate-terminal-qa/release-client/screenshots/03-component-categories.png) · [选择与原生物品 Tooltip](../tmp/ultimate-terminal-qa/release-client/screenshots/04-component-selected.png) |
| AE 网络 | [已绑定](../tmp/ultimate-terminal-qa/release-client/screenshots/05-ae-bound.png) · [未绑定](../tmp/ultimate-terminal-qa/release-client/screenshots/06-ae-unbound.png) |
| 高级操作 | [高级页面](../tmp/ultimate-terminal-qa/release-client/screenshots/07-advanced.png) · [拆解激活](../tmp/ultimate-terminal-qa/release-client/screenshots/08-dismantle.png) |
| 默认物品 Tooltip | [生存背包，拆解模式激活](../tmp/ultimate-terminal-qa/supplement-slot/screenshots/09-tooltip-default.png) |
| 操作指南 | [终端内指南](../tmp/ultimate-terminal-qa/release-client/screenshots/11-guide.png) · [槽位 G 键打开的只读指南](../tmp/ultimate-terminal-qa/supplement-slot/screenshots/11-guide-key.png) |
| 结构扫描 | [生存模式下左击控制器取得的服务端报告](../tmp/ultimate-terminal-qa/supplement-slot/screenshots/16-scan-report.png) |
| GUI 缩放 | [Scale 2 侧栏](../tmp/ultimate-terminal-qa/release-client/screenshots/01-construction.png) · [Scale 4 顶部导航](../tmp/ultimate-terminal-qa/release-client/screenshots/12-narrow-scale.png) |
| 语言 | [简体中文施工配置](../tmp/ultimate-terminal-qa/release-client/screenshots/01-construction.png) · [英文施工配置](../tmp/ultimate-terminal-qa/supplement/screenshots/english-construction.png) |
| 材质 | [完整](../tmp/ultimate-terminal-qa/release-client/screenshots/01-construction.png) · [性能](../tmp/ultimate-terminal-qa/release-client/screenshots/14-performance-material.png) |
| 页面转场 | [原版首个有效转场帧](../tmp/ultimate-terminal-qa/bench-final-baseline/screenshots/transition-first-rendered.png) · [候选切换后 38 ms](../tmp/ultimate-terminal-qa/release-client/screenshots/15-transition-38ms.png) |

## 性能样本

同一摘星者站点存档副本、简体中文、1440 × 900、GUI Scale 2，原版与候选各稳态采样约 12 秒。使用 Minecraft `FrameTimer` 的整帧时长计算吞吐量，截图在采样结束后获取。

| 项目 | 原版 | 候选 |
| --- | ---: | ---: |
| 有效帧 | 637 | 634 |
| 平均 FPS | 52.67 | 52.08 |
| 平均整帧时长 | 18.99 ms | 19.20 ms |
| P95 整帧时长 | 17.64 ms | 12.78 ms |
| 整帧时长标准差 | 76.53 ms | 75.81 ms |
| 最慢帧 | 710.00 ms | 641.85 ms |
| 单次首次打开调用 | 83.42 ms | 712.59 ms |

样本含整个客户端及后台区块活动。旧侧使用原先归档的完整 JAR，新侧使用当前工作区完整构建，数据无法单独归因给 UI。候选首次打开在英文补测中为 681.17 ms，随后 5 次热开调用为 2.22–8.96 ms。首次打开回退已经复现，原因仍待剖析。完整与性能材质的截图风险状态不同，用于观察材质表现。

英文补测在实例内启用 SHDT。去掉打开后最初 2 秒，433 个稳定帧的客户端 `RenderTick` 平均 10.29 ms，P95 为 10.95 ms，属于整个客户端渲染回调区间。SHDT 文件的 GPU 字段为 `-1`。GPU 时间、显存、内存分配率与反复开关后的资源留存缺少配套采样。[SHDT 原始记录](../tmp/ultimate-terminal-qa/supplement/shdt-frames.jsonl)

## 尚待补充

Tooltip 的 Shift 展开目前即时切换，实机详细截图待采。材质档位在当前客户端进程内保留。部分控件使用共享点击音，按操作结果区分的音效待接入。终端尚无独立的 GPU/分配诊断或在线 AE 订单遥测。扫描、施工和下单继续使用已有报告界面及服务端回执，报告界面沿用原有视觉。

## 第二阶段 · 布局、状态与渲染

以 `4379528d` 上的第一阶段工作区和上文哈希为 `e8089b51…` 的实际 Forge JAR 为基线。对照采用摘星者站点存档的独立副本，简体中文、1440 × 900、GUI Scale 2，使用鼠标点击和持终端右键入口。基线与候选共用 SHBUI 1.0.18、SHCLIB 0.4.1 和 SHDT 0.1.0。所有操作均在本地验证副本中执行。

| 范围 | 第二阶段实现 |
| --- | --- |
| 施工、部件、指南 | 宽屏侧栏按标签测量并限制在面板宽度的 16–19%，窄屏保留顶部导航。施工按层数与施工选项分组，部件保留搜索、排序、选择、原生物品渲染，指南保留只读入口与材质选择。正文普通设置以分隔线和留白组织。 |
| AE 网络 | 绑定位置、服务端节点状态、实际取料策略分开显示。配置值与服务端回读分别维护。已开启下单配置在 AE 关闭或拆解模式下仍保留。流程说明可展开，无订单实时进度显示。 |
| 高级操作 | 共用页眉风险区，拆解优先于绝对替换，直接说明右键有效控制器的操作。开关旁提供本地上下文。拆解执行、回收、权限和确认链继续使用现有处理器。 |
| 材质和动效 | 底板通过 UUK 执行一次背景采样，悬浮、内凹、选中及危险层使用独立明暗和边缘。完整、均衡、性能三档沿用；高对比/低性能模式降低材质成本，大帧缓冲把完整档限制到均衡档。导航指示器、滚动、滑杆、开关和悬停使用可重定向的 UUK 弹簧。切页时前景文字固定在整数位置，动画作用于指示器和页面顶部光照。 |
| 热路径 | SVG 在资源重载时解析并生成多密度纹理图集，关窗后复用，资源重载时释放旧图集。常规帧不再重新换行和测量侧栏/滑杆文本。布局阶段记录最长行，绘制从可能可见的第一行开始。 |

新增 AE 状态包只读取请求玩家指定手上的终端，在服务端从已保存的绑定解析节点。区块未加载时返回待核验状态，首个请求和过期窗口有独立提示。客户端每 3 秒查询当前 AE 页面，7 秒未获回执会撤下旧状态。该结果仅表示节点核验时的状态，具体取料及下单继续由实际操作验证。Forge 网络协议更新为 **39**，联机两端需要同版。

| 文件 | 修改内容 |
| --- | --- |
| [UltimateTerminalScreen.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalScreen.java) | 页面布局、AE 状态区、全局危险区、共享输入、滚动裁切与动画。 |
| [TerminalTheme.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/TerminalTheme.java) · [TerminalIcons.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/TerminalIcons.java) | 材质与降级、SVG 预处理、纹理图集生命期及分段计时。 |
| [UltimateTerminalTooltip.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalTooltip.java) | 配置依赖文案、风险去重及原生物品指南入口。 |
| [UltimateTerminalNetworkStatus.java](../src/main/java/com/dishanhai/gt_shanhai/network/UltimateTerminalNetworkStatus.java) · [ShanhaiNetwork.java](../src/main/java/com/dishanhai/gt_shanhai/network/ShanhaiNetwork.java) | 节点只读核验、状态回执及版本注册。 |
| [简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json) · [繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json) · [英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json) | 配置、取料、风险与分阶段说明。 |
| [界面回归](../src/test/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalScreenSourceTest.java) · [终端契约](../src/test/java/com/dishanhai/gt_shanhai/common/item/ShanhaiUltimateTerminalSourceTest.java) · [状态包编解码](../src/test/java/com/dishanhai/gt_shanhai/network/UltimateTerminalNetworkStatusTest.java) | 更新资源重载、风险文案及渲染路径断言，验证手别、坐标、节点状态与独立设置。 |

### 第二阶段 · 构建与性能口径

- [Forge 1.20.1 · 4.9.6.Alpha.2](../tmp/ultimate-terminal-phase2/build/libs/gt_shanhai-4.9.6.Alpha.2.jar) 的 SHA-256 为 `97a6c9f38d52202389a9db443348290f8e20c225203506587719c5ebc2b512f7`，与最终隔离实例中的加载件一致。JDK 21、Gradle 8.8，`jar releaseJar` 及最终件 `verifyModJar` 通过。45 项定向 JVM 测试通过，三语文案扫描零错误。
- 原夹具 Modern UI 对失焦窗口限帧 30 FPS，且堆上限为 5 GiB。该条件下，关窗回到游戏时也观察到 FPS 14、最低 1 和 715 ms 级帧间隔。最早的关窗段实际停留在入职页面，该段排除。受控复测使用 RTX 4060 Laptop GPU、相同存档镜头、8 GiB 堆、120 FPS 上限，关闭失焦限帧和 VSync，两包顺序运行。
- 每个稳定测试窗约 8.5 秒，统计取开始后 1.25–4.0 秒及 5.5 秒至结束前 0.15 秒，排除取图附近。首开窗用全段。SHDT 记录渲染起点间隔和客户端渲染线程 CPU，GPU 分段以 OpenGL 时间戳采样。JFR 分配值为采样权重。受控旧包首开窗口最大间隔为 221 ms，同一窗口记录到 146 ms GC 停顿。相机画面、帧率限制和 GC 会影响整体耗时，原截图的具体最低帧缺少同期记录。

| 受控场景 | 帧间隔 P95，旧 → 新（ms） | 帧间隔 P99，旧 → 新（ms） | RenderTick CPU P95，旧 → 新（ms） |
| --- | ---: | ---: | ---: |
| 终端关闭 | 11.51 → 11.23 | 12.03 → 12.08 | 4.05 → 3.28 |
| 首开窗口 | 11.30 → 10.36 | 28.86 → 11.15 | 5.70 → 3.23 |
| 施工静置 · 完整材质 | 10.33 → 10.32 | 10.87 → 10.84 | 3.00 → 3.59 |
| 连续切页 | 10.52 → 10.43 | 11.24 → 13.70 | 3.30 → 3.34 |
| SVG 密集指南页 | 10.18 → 10.14 | 10.73 → 10.53 | 2.78 → 2.60 |
| 部件原生物品模型 | 10.24 → 10.17 | 10.82 → 10.73 | 2.95 → 2.85 |
| 物品 Tooltip | 10.21 → 10.32 | 10.71 → 10.93 | 3.18 → 3.30 |
| AE 网络页 | 10.23 → 10.23 | 10.80 → 10.67 | 2.60 → 2.64 |
| 高级页 · 拆解开启 | 10.41 → 10.07 | 11.24 → 10.62 | 2.80 → 2.24 |
| 均衡材质 | 10.69 → 10.05 | 11.25 → 10.70 | 4.31 → 2.43 |
| 性能材质 | 10.78 → 10.09 | 11.63 → 10.52 | 4.10 → 2.28 |
| 退出终端后 | 11.34 → 10.79 | 12.05 → 11.32 | 3.30 → 2.87 |

首开调用为 24.00 → 21.55 ms，每包单次记录。受控候选采集 25,805 帧。连续切页出现 129 ms 长帧，与 118 ms 的 GC 停顿重叠。施工静置 CPU P95 增加 0.59 ms。默认部件列表较短，滚轮对照覆盖输入分发。候选增设线圈长列表，83 次滚轮输入期间确认视口滚动，帧间隔 P95/P99 为 10.10/10.63 ms。

最终候选的完整、均衡、性能档底板 GPU P95 分别为 **1.889、0.911、0.616 ms**。该计时区间包含全屏变暗及底板绘制，性能档跳过 UUK 背景采样。原生物品模型的 CPU/GPU P95 为 0.028/0.002 ms，原生物品 Tooltip 为 0.536/0.003 ms，单次 SVG 图集绘制 CPU P95 为 0.007 ms。这些是分段时间，旧包缺少同名终端 GPU 打点。JFR 在稳定施工窗内的终端栈加权分配估计为 77.6 → 65.4 MiB，物品 Tooltip 为 110.0 → 51.7 MiB。

常规绘制只调用一次 UUK 底板路径，子组件共享已合成的背景。共享模糊路径有 OpenGL 状态查询，底板时间仍是主要终端 GPU 开销。尚缺驱动等待、状态切换计数、Framebuffer 复建及进程显存的独立实测。图集常驻像素约 5.12 MiB，纹理释放在资源重载时发生，长时间反复开关及重载的内存驻留仍待验证。

[基线汇总](../tmp/ultimate-terminal-phase2/before-controlled-summary.json) · [候选汇总](../tmp/ultimate-terminal-phase2/final-summary.json) · [GPU 报告](../tmp/ultimate-terminal-phase2/final-gpu.md) · [分场景 GPU/CPU](../tmp/ultimate-terminal-phase2/final-stages.csv) · [基线突刺](../tmp/ultimate-terminal-phase2/before-low-frames.md) · [候选突刺](../tmp/ultimate-terminal-phase2/final-low-frames.md)

### 第二阶段 · 实际渲染与交互

最终候选有 24 张 PNG，由隔离 Forge 的主渲染目标直接读回，保留原始像素及实际业务状态。施工页和宽屏组为 GUI Scale 2，窄屏组为 Scale 4。

| 场景 | 原始 PNG |
| --- | --- |
| 施工 | [第一阶段](../tmp/ultimate-terminal-phase2/before-controlled/screenshots/steady.png) · [最终候选](../tmp/ultimate-terminal-phase2/final/screenshots/steady.png) |
| 部件 | [分类与原生物品](../tmp/ultimate-terminal-phase2/final/screenshots/items.png) · [物品 Tooltip](../tmp/ultimate-terminal-phase2/final/screenshots/item-tooltip.png) · [长列表滚动](../tmp/ultimate-terminal-phase2/final/screenshots/long-scroll.png) |
| AE 网络 | [未绑定且下单配置开启](../tmp/ultimate-terminal-phase2/final/screenshots/network.png) · [节点实际可用](../tmp/ultimate-terminal-phase2/final/screenshots/bound.png) · [节点移除后不可用](../tmp/ultimate-terminal-phase2/final/screenshots/offline.png) · [展开说明](../tmp/ultimate-terminal-phase2/final/screenshots/flow.png) |
| 高级与危险提示 | [普通状态](../tmp/ultimate-terminal-phase2/final/screenshots/advanced.png) · [拆解启用](../tmp/ultimate-terminal-phase2/final/screenshots/danger.png) |
| 指南与报告 | [指南](../tmp/ultimate-terminal-phase2/final/screenshots/svg-guide.png) · [背包物品 Tooltip](../tmp/ultimate-terminal-phase2/final/screenshots/inventory-tooltip.png) · [槽位 G 只读指南](../tmp/ultimate-terminal-phase2/final/screenshots/guide-shortcut.png) · [生存扫描服务端回执](../tmp/ultimate-terminal-phase2/final/screenshots/scan-report.png) |
| 缩放与材质 | [Scale 4 顶部导航](../tmp/ultimate-terminal-phase2/final/screenshots/scale4.png) · [减少动效](../tmp/ultimate-terminal-phase2/final/screenshots/reduced-motion.png) · [均衡](../tmp/ultimate-terminal-phase2/final/screenshots/balanced.png) · [性能](../tmp/ultimate-terminal-phase2/final/screenshots/performance.png) |
| 页面转场 | [48 ms 回调取景](../tmp/ultimate-terminal-phase2/final/screenshots/transition-first-48ms.png) · [103 ms 回调取景](../tmp/ultimate-terminal-phase2/final/screenshots/transition-follow-up-103ms.png) · [稳态](../tmp/ultimate-terminal-phase2/final/screenshots/transition-settled.png) |

在集成服务端实际绑定 `minecraft:overworld` 的 `604, 204, 516`，获得可用回执。移除节点后，绑定位置保留，下一次服务端核验改为不可用。普通施工提示曾在拆解激活时出现，修正后用最终 JAR 复验。实际扫描从生存模式左键对应控制器打开服务端报告。

SHDT 将真实 Forge 渲染回调与界面属性作为 `runtime` 样本。首轮 11 项交互断言均通过，Tooltip 入场、按钮和材质有 3 个属性观测缺口。补采沿用同一 JAR，从未悬停状态开始，实际检查按下、释放与服务端回读，并采集选定材质。第二轮 `motion --gate complete` 通过，11 项断言、9 项运动、2 项预期静止，零缺口。开场和滚动各观察到超目标预算的回调间隔。材质用例验证档位切换后的稳定属性，动画用例的完成区间可能包含到位后的静止样本。[首次动效报告](../tmp/ultimate-terminal-phase2/motion-report.md) · [补采动效报告](../tmp/ultimate-terminal-phase2/motion-recheck-report.md)

待验收项包括独立专服、真实取料/下单/拆解全流程、未加载绑定区块的实机状态、繁中与英文实际排版、Shift 展开、外挂渲染器/光影兼容、逐屏视觉和高频长时交互。保留既有报告/弹窗业务和布局，报告已做真实入口复验。材质档位即时切换，局部材质明暗沿用状态弹簧。完整材质跨档渐变、物品档案 Shift 展开动画仍待补。
