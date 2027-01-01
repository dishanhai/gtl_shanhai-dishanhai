# 全域知识中枢视觉与版式

## 视觉基线

源码基线为 `2381f5772b8ac1f406366d01052bf8c823758fc2` 加工作树已有修正。改造前选用 Forge 1.20.1、Forge 47.4.16 和简体中文的隔离实例截图。入口为 `/ukn gt_shanhai:worldview_index#overview`，基线使用 GTSH 发行包 `AB66915D556CE787A678EE6F3351716D5E4EB8FDF3A5BB4D07FEEA6A1C8EFF5F`。旧界面把一级导航放在顶部，正文、目录和检查器填满大部分视野，观测背景主要从面板间隙露出。[宽屏 1440 × 900、GUI Scale 2](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-archive-wide.png) · [紧凑 960 × 540、GUI Scale 3、字号 125%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-archive-narrow-font125.png) · [基线实机断言](../../verification/ukn-review-20261203/client-assertions.txt)

## 页面线框

以 1440 × 900 逻辑像素绘制宽屏工作空间。组件标注、产品几何和个人历史条目用于展示设计。实际运行数据来自对应档案、组织登记、工程模型及客户端个人工作区。

| 工作空间 | 版式 | SVG |
| --- | --- | --- |
| 首页 | 全景窗口衬托知识入口，继续阅读与知识分类上下排列，检查器提供最近阅读、收藏与公告。 | [首页](01-home.svg) |
| 技术档案 | 封面左侧为项目、标题和档案编号，右侧布置工程模型。连续正文与跟随章节的目录并排。 | [技术档案](02-technical.svg) |
| 集团组织 | 中央展示集团登记标识，组织关系占用主要画面，检查器跟随选中节点。 | [集团组织](03-organization.svg) |
| 产品与工程 | 工程目录与模型视口并排，属性检查器随所选产品、结构分区及部件变化。 | [产品与工程](04-products.svg) |
| 历史与记录 | 左侧筛选、中部时间线和右侧事件详情。示例为未接入控制器的空状态。 | [历史与记录](05-records.svg) |
| 文明档案 | 文明历史序言、连续索引与图谱入口。档案出处与个人研究操作放在检查器。 | [文明档案](06-civilization.svg) |
| 个人知识空间 | 统一查看最近阅读、收藏、私人笔记、阅读进度和探索路径。 | [个人知识空间](07-personal.svg) |
| 深空观星台 | 夜空、恒星光晕、深空行星、星图、合金窗框和环境铭牌的构图。 | [背景概念](08-observatory.svg) |

SVG 中嵌入 [集团小尺寸徽标](../../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/group/mark-compact.svg) 的原始路径。游戏中的环境铭牌读取 [登记的单色徽标](../../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/group/mark-monochrome.svg)，由现有品牌渲染器按物理像素选择缓存档位。[集团品牌登记](../../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json)

## 内容层级与响应式版式

| 区域 | 宽屏逻辑尺寸 | 空间收窄时 |
| --- | --- | --- |
| 标题栏 | 高 52–60，品牌、全局搜索和常驻工具同列。 | 搜索缩为有焦点状态的图标入口，次要命令汇入设置或工具菜单。 |
| 一级导航 | 宽 204–240，图标与名称都可见。 | 先折叠为 48–56 宽图标栏，最窄使用顶部图标入口。 |
| 工作空间 | 弹性正文、索引和产品视口使用可用尺寸。 | 索引、筛选和检查器可进入独立抽屉，主内容维持可阅读宽度。 |
| 检查器 | 宽 248–320，目录、关联、笔记或属性按当前对象排列。 | 关闭抽屉恢复触发控件的焦点，沉浸模式可隐藏检查器。 |
| 状态栏 | 高 24–28，显示来源、档案版本、模式及适用的当前状态。 | 先保留来源和是否连接，详情可从当前来源回看。 |
| 间距 | 间距 12–16，正文内边距 28–48，连续阅读区域限制在约 34–46 个全角字符。 | 抽屉随可用逻辑尺寸重排，收窄外间距以保留正文宽度。 |

表中为 1440 × 900 线框的设计度量。游戏工作区需要根据窗口和 GUI Scale 测量，设计图中的绝对坐标用于表达版式。字体复用 Minecraft 与 SHBUI 的 PingFang 样式和现有资源回退，动态字形缩放按布局实际测量。主动缩放时需复验文档内容换行、阅读位置、焦点框与命中边界。[字形适配](../../../../src/main/java/com/dishanhai/gt_shanhai/client/guide/KnowledgeTypography.java)

| 文字用途 | 相应线框逻辑字号 | 字重 |
| --- | --- | --- |
| 档案主标题 | 36–44 | 600 |
| 页面标题、一级章节 | 26–30 / 22–24 | 600 |
| 二级章节 | 18–20 | 500 |
| 正文 | 15–16，目标行高为 1.75–1.9 倍 | 400 |
| 导航 | 14–15 | 500 |
| 辅助说明、档案元数据 | 12–13 / 11–12 | 400 |
| 工程读数 | 28–40 | 500 |

## 配色与材质

主题颜色集中于 [NexusArchiveTheme.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusArchiveTheme.kt)。选中项叠加背景填充和位置指示，键盘焦点采用连续描边，链接保留文字语义。

| 作用 | Token | 颜色 |
| --- | --- | --- |
| 深空底色、正文底色、浮层底色 | `BACKGROUND` / `READING_SURFACE` / `FLOATING_SURFACE` | `#09111C` / `#142131` / `#24384B` |
| 主文字、次文字 | `PRIMARY_TEXT` / `SECONDARY_TEXT` | `#DCE7EF` / `#8FA5B8` |
| 技术、组织、产品 | `TECHNICAL` / `ORGANIZATION` / `PRODUCT` | `#78CCD4` / `#8EADE4` / `#83CCB1` |
| 记录、文明、个人 | `HISTORY` / `CIVILIZATION` / `PERSONAL` | `#DDBB80` / `#B5A4DC` / `#A9BACD` |
| 首页、合金铭牌、异常 | `HOME` / `ARCHIVE_GOLD` / `ERROR` | `#C8AE85` / `#C8AE85` / `#D98181` |

| 材质 | 适用区域 | 共享采样 | 关闭采样时的色与圆角 |
| --- | --- | --- | --- |
| Atmospheric Glass | 标题栏、全局导航 | Frosted | `#142131`、84% 不透明、4 px |
| Reading Glass | 连续正文与文明史料 | Dense，增加稳定底色 | `#142131`、94% 不透明、5 px |
| Instrument Glass | 工程视口工具、工程属性 | Frosted | `#132030`、89% 不透明、4 px |
| Floating Glass | 搜索、弹窗、浮动检查器 | Modal | `#24384B`、98% 不透明、6 px |
| Archive Alloy | 环境铭牌与重点档案 | 实色 | `#1A2230`、金色描边、3 px |
| Spatial Divider | 面板分隔线 | 实色 | `#566F83`、直边 |
| Interactive Surface | 按钮、选择项、控件 | 着色 | `#24384B`、69% 不透明、4 px |

调用方通过 `ArchivePane.material` 按职责指定材质，浮动抽屉自动使用 Floating Glass，自定义专案材质优先。高对比设置使用不透明材质与明确边界。复用 UUK 的圆角几何与既有 [StellarSceneGlass](../../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSceneGlass.java)，并保留其场景生命周期。

## 环境合成与状态

[ArchiveBackground.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveBackground.kt) 复用观星台着色器绘制远景、恒星光、行星和合金窗框，加入低亮度装饰星图与品牌铭牌。探索模式增强星图与窗外对比度，启用范围受限的视差。静态阅读和搜索降低环境亮度。工程全屏继续采用摘星者工程光学，连接控制器时的观察投影继续读取现有状态。

一张共享场景提供两级采样。页面、文字和三维视口随后绘制，浮层和 Tooltip 位于前景。低画质使用静态星场与观察平台，关闭背景效果和高对比时绘制深空底色。中、高和最高品质的共享场景分别限制在 640,000、1,296,000 与 2,073,600 像素。背景动画随现有画质档位限频，已冻结的采样在场景、窗口、显示偏好或关联数据变化时更新。关闭界面释放共享场景，并结束归档投影和工程背景；离开相应模式时也释放该模式的资源。

| 状态 | 视觉表现 | 操作语义 |
| --- | --- | --- |
| Idle | 标准材质与稳定标签 | 保留完整命中区域 |
| Hover | 短时材质提亮与适用的 Tooltip | 可移出并立即取消高亮 |
| Pressed | 局部降亮与即时描边反馈 | 释放或取消后收束 |
| Focused | 独立键盘焦点轮廓 | 与当前选中项可同时显示 |
| Selected | 稳定的填充与选中位置指示 | 对应当前页签、档案或节点 |
| Disabled | 弱化对比，提供适用的不可用原因 | 阻止此控件激活 |
| Loading | 保留区域尺寸，用局部状态占位 | 正文和其他独立区域仍可操作 |
| Error | 错误颜色与可读原因 | 允许返回或重试有效操作 |

该表为此次工作空间的状态规范。现有 ArchiveButton、知识图谱和模型视口分别持有各自的输入和动效状态，材质主题负责绘制。

## 复验

八张 SVG 已通过 XML、唯一 ID 与本地引用检查，并以 1440 × 900 栅格化检查所有页面和背景。文案扫描覆盖 9,125 个语言键、106 个 UKN 资源及 93 篇 GuideME 文档，报告 0 个错误。这些检查覆盖设计资源和文字结构，游戏内结果以候选加载的实测记录为准。

复用 [Forge 隔离世界夹具](../../../../src/test/kubejs/worldview_archive_acceptance.js) 和 `tmp/ukn-review-20261203/run.py` 的启动方式。按相同入口、语言与 GUI Scale 采集候选，检查高对比、减少动效、轻量和零模糊各自的材质和交互。对宽窗、紧凑布局、探索与工程切换分别复验，并在同一加载候选中确认资源重载、关闭和重进的帧缓冲生命周期。
