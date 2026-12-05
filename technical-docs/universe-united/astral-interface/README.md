# 寰宇联合集团星空界面系统

集团界面使用深空留白、银色结构与低频光场组织信息。对象名称、当前操作和真实状态占据最高视觉权重。空想金用于集团核心徽记、重大节点和正式文书。工程青与技术蓝负责控制和导航。历史资料用纪念金与暖银灰。危险状态配有现有的标签或图形。

## 现状审查与接入

| 入口 | 已有实现 | 此次接入与遗留 |
| --- | --- | --- |
| 寰宇万象 | `BrandRegistry`、`BrandCollection`、会话内缩放和平移、分支焦点回归 | 统一合金页眉和母徽。摘星、归墟、空想技术等分支取独立星野，继续使用现有关系图。 |
| 全域知识中枢 | `StellarEngineeringArchive`、`ArchiveBackground`、`StellarSceneGlass`、UGE 与 UUK | 主页、集团与文明页按用途取样。移除固定演示星座连线，由实际图谱绘制知识关系。正文沿用原版阅读面及滚动状态。 |
| 知识关系图 | `KnowledgeGraphScreen`、`KnowledgeGraphScene` 与 UUK 图布局、输入和焦点 | 为档案关系、组织关系和知识探索共享同一星野能力，并为节点与说明降低背景亮度。 |
| 设备内科技树、摘星控制台 | `StellarResearchWorkspace`、`StellarBackgroundRenderer`、`StarLifterTerminalPreview` | 保留实时光谱、四环、认证、研究依赖、实际调度与原生槽位。共享字体色和 fallback 基调。专用 HDR 和状态联动仍由各工程渲染器提供。 |
| 归墟终端与工程纪念 | `GuixuWorkbench`、`GuixuMaterials`、`GuixuArchiveOptics` 及真实档案请求 | 工程控制、遥测、原生配方及色彩保持归墟主题。档案的星野和黑白双视界光学按层绘制，归档继续读取服务端凭据。 |
| 员工终端、认证与观星台 | `PersonnelScreen`、`PersonnelObservatory`、`PublicObservatory`、`PublicObservatoryPass` | 员工界面根据身份流程、工程和纪念属性改变低频光色。观星台采用原有专用舱体、天体观察与环境音，继续支持隐藏界面。 |
| 文化合集、荣誉、报告 | `CultureScreen`、`PersonnelCareerScreen`、文化提示与业务回执 | 文化合集区分集团、共同体、纪念与空想主题。年报、荣誉与历史照旧由已存在的数据源产生。 |
| Tooltip、Jade、原生容器 | UUK `TooltipSurface`、`TooltipTheme` 与 GTSH `ShanhaiTooltips` | 中性、研究及档案提示采用语义强调色，设备来源和专用色继续读取现有品牌归属。Jade 和容器仍有专用宿主。 |
| 序章、启动与声音 | `BrandOpeningScreen`、`BrandEvolution`、真实 Forge 加载状态、Minecraft 分类音量与文化声音开关 | 品牌分支反馈使用现有节流音色。文明序章仍沿用八幕时间轴、原有动画和配乐。每日加载、更新和工程开机继续使用独立预设。 |
| NeoForge 1.21.1 | `uge-neoforge-1.21.1` 只包含独立 UGE 指南 | 指南使用该加载器对应的 SHBUI 依赖。集团设施和工程终端当前运行在 Forge 主模组。 |

商店、AE2 原生终端、LDLib 容器、JEI/EMI 和 Jade 的背景、命中、槽位及 Tooltip 归属不同。它们仍从各自可用的宿主接入。将星野扩展到其他入口前，须保留容器背景取样边界和第三方浮层的避让区域。

[界面源码索引](evidence/ui-source-inventory.txt)收录常规 Screen 文件和核心工程挂载器。设备窗口、HUD 和第三方浮层的接入按上表的宿主归属追踪。

## 世界观映射

所有符号按[世界观基准](../WORLDVIEW_CANON.md)、[世界观与术语](../WORLDVIEW_TERMINOLOGY.md)和[正式品牌登记](../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json)解释。历史组织使用现行中文名「理世会」。集团原创内容、星火主线、创世纪支线和阵营陈述沿用档案内的来源标签。

| 视觉预设 | 语义与图形 |
| --- | --- |
| `origin`、`union`、`united` | 蓝白起源光、共同体的多源联系、集团银金框架。独立历史实体由既有徽记表达。 |
| `cycle`、`inverse` | 正宇宙的闭合结构与反宇宙深色留白。背景本身只表达光场取向和曲率。 |
| `bridge`、`boundary` | 桥的轴向空间、门与看门人的边界结构。实际档案负责说明通路承载和设施管制。 |
| `imaginary` | 空想技术的规律框架和非平面光层。组织研发归属按档案核实。 |
| `harvester` | 由现有模型和状态表现四环、恒星光谱、日冕与工程采集。 |
| `horizon` | 黑白视界使用已有光学。双侧关系由真实几何空间和工程事实表达。 |
| `knowledge` | 图谱展示现有节点与关系。搜索、表格和文档保持独立路径。 |
| `observatory` | 舱体、观察窗和天体形成公共空间。 |
| `memorial` | 暖色深空、档案来源及真实凭据。 |

场景参数是客户端外观。它们与设备运行、解锁、组织身份和档案证据分属不同的数据源。当前场景登记表使用 v1 JSON，通过资源重载读取和校验。全部条目有效时整体替换。读入失败记录异常，使用内建参数。

## 渲染、材质与交互

- Forge 端以 `AstralScene` 注册预设，`ObservatorySky` 共享原星野采样、噪声和 Shader 生命周期。深空基色、远星、星云、尘带和远处光场合成一个背景 Pass。高级工程天体及舱体仍由对应场景绘制。HUD、文字和 Tooltip 接在材质层之后。
- `AstralBackdrop` 调用现有 `StellarSceneGlass` 存放背景采样。页面状态、渲染尺寸、画质与 Shader 重载决定缓存失效。静态星野复用同一帧，动态星野上限 8 Hz。低、中、高和最高画质预算分别为 230,400、409,600、614,400 和 921,600 像素，自动选用高。该适配器不启用模糊级联。启用高对比、关闭相关 Shader 或关闭页面时释放背景缓存。
- 知识中枢已有局部采样面负责玻璃。背景、工程天体和结构先进入采样，主要文字保持原生像素。按钮和浮层由 UUK 圆角材质及其宿主绘制。完整 UI 画布的全局缩放不参与版式计算。
- 语义颜色见 `AstralPalette`。普通正文优先文明银和主文字色，次级文章使用次文字色。色标用作辅助，按钮选择、焦点、状态保留文字、轮廓和形状。空间玻璃、合金、重点仪器按局部用途选用已有材质。
- 保留 UUK Spring、图谱镜头与滚动。控件焦点、点击、拖动、按 Esc 撤销和返回路径沿用宿主。读取页降低光场，低动态模式冻结星野。`ArchiveDesign` 的音频仍使用现有音量、开关和节流。
- 布局按任务组织。档案和知识重视阅读宽度，图谱支持可见区域和上下文详情，工程场景为主体天体留白，观星台保留无遮挡模式。SVG 的间距建议 4、8、12、24，运行时继续由原生文字、源尺寸和内容测量决定断点。动画建议从现有 UUK 按下、悬停和弹簧轨道取样，控制动画不占用网络回执等待。

## SVG 设计稿

以下为可独立打开的设计，工程状态是排版示意。真实客户端画面见[验证](VERIFICATION.md)。

| 内容 | 文件 |
| --- | --- |
| 集团主视图、标识及规格 | [集团](design/corporate.svg)、[标识变体与微型](design/identity.svg)、[正式标识全集合](../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/full_collection.svg) |
| 知识与工程 | [知识中枢](design/knowledge.svg)、[科技树](design/research-tree.svg)、[摘星工程](design/star-harvester.svg)、[归墟终端](design/guixu-terminal.svg) |
| 公共空间、员工与档案 | [观星台](design/observatory.svg)、[入职认证](design/onboarding.svg)、[文明档案](design/civilization-archive.svg)、[工程纪念](design/engineering-memorial.svg) |
| 控件、动效与版式 | [Tooltip](design/tooltips.svg)、[材质与按钮](design/materials.svg)、[序章关键帧设计](design/civilization-opening.svg)、[自适应布局](design/responsive-layout.svg) |

`python -B tools/generate_astral_design.py` 从实际语义颜色、场景参数和标识 SVG 重新生成设计。运行 JAR 仅包含客户端使用的资源。完整、标准、简化、单色、明暗、微型与动画几何沿用正式登记资料和现有 SVG 生成流程。
