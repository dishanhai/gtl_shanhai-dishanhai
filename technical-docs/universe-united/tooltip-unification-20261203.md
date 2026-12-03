# 寰宇联合集团 Tooltip 统一工程

GTSH 的原生悬停组件由 Forge 交给 UUK。摘星者档案继续读取工程目录、模板及研究规则，在 UUK 材质上绘制分页内容和预览。NeoForge 1.21.1 的 UGE 指南通过相同的 UUK 客户端绘制接口接入。

## 类型与材质

| 类型 | 默认密度 | 典型内容 | SVG |
| --- | --- | --- | --- |
| MICRO | L0 | 短标签、图标名称 | [单行提示](tooltip/micro.svg) |
| ACTION | L1 | 操作说明与快捷键 | [操作提示](tooltip/action.svg) |
| VALUE | L2 | 精确值、单位、数据可用状态 | [精确读数](tooltip/value.svg) |
| STATUS | L2 | 状态和实际条件 | [状态解释](tooltip/status.svg) |
| DIAGNOSTIC | L2 | 已知异常和处理入口 | [设备诊断](tooltip/diagnostic.svg) |
| ITEM | L1 | 物品、方块、正式归属 | [集团物品](tooltip/item.svg) |
| ARCHIVE | L3 | 工程编号、分页、署名、模型 | [摘星者档案](tooltip/archive.svg) |
| TECHNOLOGY | L2 | 研究节点及前置条件 | [研究条件](tooltip/technology.svg) |
| TELEMETRY | L2 | 当前样本、单位和图表 | [遥测](tooltip/telemetry.svg) |

九张图是设计例。VALUE 使用标明为示例的读数，TELEMETRY 使用无样本状态。可辨认的品牌标志来自项目的正式小尺寸资产。

| 密度 | 切角 / 内边距 / 行间距 | 最小–最大宽度 | 入场时间 | 内容规则 |
| --- | --- | --- | --- | --- |
| L0 | 1 / 3 / 1 | 0–184 | 65 ms | 单行内容，省略品牌 |
| L1 | 2 / 5 / 2 | 0–246 | 85 ms | 操作及按键，简洁边缘 |
| L2 | 3 / 6 / 3 | 82–300 | 105 ms | 精确数值、参数、状态和诊断 |
| L3 | 5 / 8 / 4 | 140–360 | 145 ms | 允许小尺寸品牌、分页、预览和工程局部效果 |

尺寸使用逻辑 GUI 像素。可视区小于 220 × 120 时密度上限为 L2，小于 90 × 52 时上限为 L1，面板高度由可视区和内容布局共同约束。原生组件在安全区域放不下或无法绘制时交由宿主回退。材料统一使用深蓝黑半透明底、合金细边与低强度偏移阴影。高对比偏好提高底色不透明度及边线亮度。普通结构化提示无 FBO、动态图集和悬停音效。摘星工程在 FULL 动效且具备模型空间时继续显示已有的局部深空效果。

## UUK 扩展入口

在 SH-Better-UI 的 `src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/tooltip` 使用 `TooltipTypes.register` 注册命名空间类型。可传入多个类型，从其语义密度与用户及空间上限中取值。 `TooltipPositionResolver` 使用统一逻辑坐标，接收矩形锚点、遮挡区域及上一个方向。鼠标、槽位、控件、图表和投影位置都可表达成同一矩形。上、下、左、右候选位置结合锚点重叠、受边界挤压程度、屏幕浮层和方向滞回选取。

`com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipContent.Block` 输出带宽度、上伸、下伸和绘制函数的行。结构化数值经 `NumericValue` 计算排版，指数和单位独立绘制，完整原值保留在精确详情中。`TooltipSession` 按字体、语言、宽度、材质和内容版本缓存布局，同一目标更新读数时继续当前的入场或退出进度。`TooltipSurface.renderNative` 接收原生组件列表和外部定位器，保留文字批次、图片、自定义组件及原生回退。

## 摘星者档案重做

摘星者和控制节点外壳在 UUK 的切角容器内采用高不透明度的深蓝紫底和金紫工程线框。摘星者档案抬头右侧恢复首版的恒星和星环图层。控制节点外壳继续显示专属组件图标。完整动效可以使用已有的深空着色器。[预览恢复记录](verification/tooltip-unification-20261203/star-lifter-preview.md)

正式部门短名、署名、工程编号、技术序列和预览各占明确位置。标准抬头显示部门与 SED，狭窄抬头使用 SED，计划档案保留完整部门名称。正文恢复整栏排版，结构尺寸、方块数、接口及阵列数据继续按区块分页。物品栏定位以实际槽位所在行和容器外缘为基准，同时纳入配方浏览器面板。页面仍使用动态按键，优先保持当前放置方向。

## 入口审计

[逐行入口清单](tooltip/entry-audit.txt)覆盖 Forge、UGE NeoForge 及两个版本使用的 SH-Better-UI 源码。它包含构造、组件注册、定位、绘制和 Jade 回调。下表记录分层规则和仍需实机验证的分界。

| 场景 | 已审查入口与接入方式 |
| --- | --- |
| Forge 原版物品、方块、创造分类、第三方组件 | `ItemTooltipEvent` 和物品 `appendHoverText` 保留内容。Forge `GatherComponents` 控制折行，`ShanhaiTooltips` 在 `Pre` 按注册 ID 或界面归属选择 UUK。GTSH 界面中的原版物品使用同一材质。 |
| 原始终焉引擎 | `DShanhaiMachines.buildTooltipPrimordial` 提供工程编号和实际配方类型数。`PrimordialTooltip` 提供正式组织链和 Shift、Ctrl、Alt 分层。`BrandInspection` 省去重复部门组件。作者、GuideME 的 G 和知识中枢的 D 由原资料路径保留。 |
| 摘星者与控制节点外壳 | `StarLifterTooltip` 保留定制内容和原生回退，使用通用位置解析及材质。 `StarLifterDossier` 依据模板、规则和登记资料分页，分页图标进入同一富文本行，改键后读绑定名称。 |
| 商店、原生按钮、图标、状态、滑块 | `ClientInit` 负责单一原生入口。`ScaledScreen` 保留原生 GUI 坐标变换。 `PatternGeneratorScreen` 通过 UUK 悬停会话绘制。 |
| LowDragLib 与 GTCEu Fancy UI | 核对 `ModularUIGuiContainer`、holder、根控件、`setHoverTooltips` 和 `setTooltipsSupplier`。星律样板、远端星律、配方编辑器、提交器、归墟工作台和 Ω 主机走同一 Forge 入口，保留语义内容供应方。 |
| 摘星终端数值、状态、设备诊断、图表 | `StarLifterTerminalView` 的悬停锚点使用真实按钮或读数区域。储量从同步的 `BigInteger` 进入数值组件，缺值有明确状态。固定详情用原容器浮层承载完整读数、分页和复制。 |
| UKN、科技树、工程档案和员工培训 | 核对 `KnowledgeGraphScreen`、`KnowledgeHints`、`StellarResearchWorkspace`、`StellarEngineeringArchive`、`StellarTrainingDesk` 及员工界面。`KnowledgeAccess` 保留现有可重绑按键、长按计时、释放和失焦处理。 |
| 深空观星台 | `PublicObservatory.renderInspection` 将场景目标、键盘投影目标和观测说明交给 UUK。固定科考遥测区和文明寄语仍由观星台排布。 |
| JEI 配方与物品 | `JeiKnowledgeContext` 辨认工程配方；原生堆叠、图片和附加资料保留。兼容逻辑依实际 JEI 15.49 API。 |
| EMI / REI | `RecipeViewerKnowledgeContext` 使用可选 viewer API。根据 EMI 当前悬停的栈识别 GTSH 内容，定位读取 EMI 已启用面板的实际区域。Forge 传入的图片与其他组件照常绘制。安装 EMI 或 REI 时，摘星档案避免消费 Shift 滚轮。 |
| Jade | `DShanhaiJadePlugin` 保留原有服务端遥测与元素。摘星 `StellarHudPanel` 使用 UUK 统一底板，部门归属集中至抬头，完整称谓继续用于旁白。Ω `Theme` 由同一材料字段生成，Jade 继续管理世界叠层位置和外部元素。 |
| 其他图像和文字特效 | 检查品牌加载图片、KubeJS 内容、颜色效果、AE2/GTCEu 合成及配方 Mixin。保留第三方原有文字、图像和非原生渲染组件。 |
| NeoForge 1.21.1 | `GuideNeoForge` 处理 UGE 指南范围内的 `RenderTooltipEvent.Pre`。GTSH 机器、Jade 遥测和摘星物品属于 Forge 1.20.1 主模组。 |

## 设置与操作

Forge 的 `config/gt_shanhai/ui-client.toml` 内提供 `[tooltip]`。

- `maximumDensity = "ENGINEERING"` 设置密度上限，可选择 `MICRO`、`LIGHT`、`STANDARD`、`ENGINEERING`。
- `animation = true` 控制结构化悬停与摘星工程提示。SH-Better-UI 的减少动效和高对比设置同样参与决策。
- `styleThirdParty = false` 默认保留 GTSH 范围外的第三方提示外观。设为 `true` 时，原生事件范围内的第三方提示也可采用 UUK 容器。
- 在 Minecraft 控制设置中重绑「查看精确数值」「档案上一页」「档案下一页」。摘星者读数详情默认右键显式进入，详情内才有复制、切换及滚动。页码只有可在当前方向翻动时才消费输入。
- D 与 G 分别由知识中枢和 GuideME 控制，物品显示实际绑定。Shift、Ctrl、Alt 保留原有内容层。Shift 滚轮只在符合条件的原生物品槽启用。

## 验收记录

统一使用 JDK 21 构建，UUK 的可移植契约以 Java 17 字节码发布。旧版截图和性能数据必须与本次候选的相同场景匹配。配方或存档提供的测试数据在夹具内使用，生产代码继续读取工程目录、已同步的数据与运行状态。

| 检查 | 结果 |
| --- | --- |
| UUK 内核 | Forge 版依赖的内核测试共 584 项通过，包含新增的精确数值、扩展类型、密度、位置与生命周期测试。 |
| GTSH 定向测试 | 17 项通过，覆盖摘星者档案、分页字段与三语宽度、Ω Tooltip、Jade 排版和知识入口长按。 |
| Forge 1.20.1 打包 | GTSH 正式包、混入打包和 EECC 打包校验已完成。运行夹具使用 GTSH 正式包与本轮 SH-Better-UI 正式包。 |
| NeoForge 1.21.1 打包 | SH-Better-UI `1.0.14` 和 UGE `1.0.0` 的 `jar` 任务分别通过。 |
| 摘星实机 | 简中 GUI Scale 2／4，英文 GUI Scale 2，以及 720 × 420 实际窗口。最新包在延迟 245 ms 后仍可翻页，移出槽位便放行分页输入。终端 50 位夹具数值复制与原值完全一致。详见[截图与交互记录](verification/tooltip-unification-20261203/README.md)。 |
| 文本资产 | `python -B .github/check_guidance_text.py` 检查 8,952 项翻译键、106 篇 UKN 和 93 篇指南，无错误。九个 SVG 均通过 XML 解析。 |
| 性能 | [摘星档案的旧版与中间候选采样](verification/tooltip-unification-20261203/performance.md)，含样本量和可比性。 |

本轮两个 Forge 正式包沿用工作区已有版本号。GTSH `4.9.5.Alpha.4` 的重做版 SHA-256 为 `ef80e6011162aff5ea192c7b3fe28007e620c2955df6a02aa43c9a2ac0b9dcc4`，需与含 Tooltip API 的 SH-Better-UI `1.0.18` 配套使用。

## 剩余工作

旧文本供应方经过统一原生适配，仍有部分供应方待迁移为结构化组件。原生适配保留第三方组件与定位器的行为，通用折叠详情、旧组件跨目标转场、与切角区域一致的共享模糊和材质噪声还需补齐。实机矩阵按 [TODO](../../TODO.md#寰宇联合集团-tooltip) 继续记录。

含 EMI 1.1.22 的整合实例在重载配方阶段耗尽 Java 堆。该实例完成了物品栏中的档案翻页测试，尚未完成 EMI 侧栏搜索及鼠标交互验收。NeoForge 记录目前限于构建。
