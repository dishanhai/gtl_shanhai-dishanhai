# 全域知识中枢 V2 实施与验收

[Forge 实机结果、性能与发行包](VERIFICATION.md)

## 入口与职责

公开入口沿用 `/ukn`、知识上下文快捷键和档案深链接。设备入口由摘星者终端提供，仍由现有控制器同步组件持有运行记录和授权。界面继续使用 UGE 的文档、语义锚点、索引与私有笔记。集团使用品牌登记与档案声明的前置链接，产品使用工程目录、GTCEu 结构定义和现有渲染器，文明沿用原有章节资源及各条目的访问条件。

SH-Better-UI 1.0.18 的 `WorkspaceColumns` 统一测算导航、正文与检查列，并提供 8 单位分隔线吸附。UKN 负责决定哪些列适用于当前模块和模式，沿用原来的宽度配置与释放提交行为。各模块在同一会话保留现有筛选、选中项和滚动偏移。阅读历史另存档案锚点、阅读位置与控件焦点。

界面共用 UUK 原有的圆角材质、玻璃背景、滚动、原生滑杆、动效轨道、OKLab 颜色插值和 SVG 缓存。布局计算使用 GUI 坐标，背景捕获与前景字形绘制保持独立。低画质、关闭背景或将场景模糊设为零时跳过档案玻璃场景捕获。模块配色从当前呈现值连续过渡，标准速度为 280 毫秒。自动首次进入为 820 毫秒，自动重访为 240 毫秒，显式选择完整开屏可回顾 3.8 秒原演出。

## 改动位置

| 文件 | 行为 |
| --- | --- |
| [StellarEngineeringArchive.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt) | 模块主题过渡、居中命令面板、输入遮挡、跨模块结果、历史焦点、工作区与原生全屏解耦、记录到达提示 |
| [ArchiveGuidePage.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt) | 融合档案、章节、图谱、笔记及模块结果，复用关键词高亮与键盘选择 |
| [ArchivePages.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt) | 组织视图和档案前置关系、产品的真实多方块检视入口、运行记录连接状态与游戏刻筛选 |
| [CivilizationVisuals.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/CivilizationVisuals.kt) | 使用等权重、可选择的尺度图谱，突出选中实体的连线 |
| [ArchiveProjection.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveProjection.kt) | 模型视口、网格及焦点边框承接当前主题。产品目录和档案工程视图分别保存三维／蓝图与剖面状态 |
| [ArchiveSettingsDrawer.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveSettingsDrawer.kt) | 工作空间实时预览、单独全屏操作、原生滑杆拖动预览与取消 |
| [ArchiveLayout.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveLayout.kt)、[ArchiveDesign.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveDesign.kt)、[ArchiveBackground.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveBackground.kt) | 共享列布局适配、深空底色和模块配色、低成本背景绘制 |
| [NexusSequence.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusSequence.kt) | 调整自动开屏节奏，保留原演出、跳过、关闭与重开 |
| [语言资源](../../../src/main/resources/assets/gt_shanhai/lang) | 简中、繁中和英文同步更新搜索提示、组织视图、记录状态与产品结构入口 |
| [Gradle 配置](../../../build.gradle) | 配套 UUK 1.0.18 和构建时接口校验，SHBUI 继续作为独立依赖 |
| [Forge 主验收](../../../src/test/kubejs/ukn_v2_acceptance.js)、[边界与重启验收](../../../src/test/kubejs/ukn_v2_edge_acceptance.js) | 经真实 Forge 屏幕、部件与输入入口采集截图、体验矩阵和帧耗时 |

## SVG 设计稿

| 一级模块 | 交互样例 |
| --- | --- |
| [技术档案](design/01-archive.svg) | [显示设置](design/06-settings.svg) |
| [集团](design/02-group.svg) | [搜索面板](design/07-search.svg) |
| [产品](design/03-assets.svg) | [历史与收藏](design/08-history-favorites.svg) |
| [记录](design/04-records.svg) | [浮层](design/09-popovers.svg) |
| [文明](design/05-civilization.svg) | |

## 文案与数据证据

- 搜索提示从三种档案语法扩展到集团、产品、记录和文明模块过滤。模块结果从当前会话已有的数据集构建，记录需要有效控制器同步，文明条目受现有开放规则约束。
- “技术传承”只呈现公开档案声明的前置关系。组织显示保留正式英文名称 **Universe United Group**。品牌、编号、工程名称、资料正文、运行数据格式与档案锚点由原有资源提供。
- 记录时间范围以最近记录的游戏刻为锚点。待同步、控制器数据源未连接、会话无事件和筛选无匹配各有对应状态。
- 文明尺度的选择点表示档案中的概念层级，采用等大标记。各文明条目继续标记档案状态；图谱和文本沿用既有设定。

## 构建顺序

先在 SH-Better-UI 运行 `kernelTest devJar releaseJar`，再使用产出的 Forge dev JAR 构建 GTSH 的 `releaseJar devJar`，随后对发行 JAR 运行 `verifyModJar`。配套发行包是 SH-Better-UI Forge 1.0.18 和 GTSH Forge 4.9.5.Alpha.4。依赖解析器取公开发行版，远端 CI 需等待配套 SHBUI 发行。
