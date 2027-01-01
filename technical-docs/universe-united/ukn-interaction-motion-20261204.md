# 全域知识中枢交互与动效审查

源码基线为 Forge 主线 `2381f5772b8ac1f406366d01052bf8c823758fc2` 和 2026-12-04 工作区既有改动。基线 Forge 1.20.1 候选包 SHA-256 为 `654AEE9523731794BA40F9F9890342678F7974CD1919B2CE71569689B785972F`，配套 Forge 47.4.16 和 SHBUI 1.0.18。

基线使用简体中文，从 `/ukn` 进入首页，从 `/ukn gt_shanhai:worldview_index#overview` 进入档案。参考 [2240 × 1260、GUI Scale 2 首页](ukn-next/evidence/forge/home-wide.png)、[1440 × 900、GUI Scale 2 档案](ukn-next/evidence/forge/archive-1440x900-gui2.png)和 [960 × 540、GUI Scale 3 档案内搜索](ukn-next/evidence/forge/in-dossier-search-960x540-gui3.png)。

## 交互逻辑

| 问题 | 本轮处理 |
| --- | --- |
| 从组织页开启全局搜索时，原页面和导航高亮切到档案，取消搜索再切回来。 | 独立搜索输入与结果视口覆盖在原工作区上。背景保留原来的版式和导航。搜索层接管点击、滚轮和键盘，Esc、关闭按钮或点击层外恢复发起处的焦点。缩放窗口保留查询和输入焦点。 |
| 返回历史时会多次重建布局，可能丢失对照视图、产品详情或记录跟随状态。部分跨档案深链接从旧滚动位置启动。 | 恢复可见布局、阅读位置与控件焦点。按返回或前进方向播放切换，跨档案直接就位，同一档案内的章节继续使用平滑滚动。恢复运行记录历史时使用当时的跟随状态。 |
| 图谱搜索结果框的标题行空白可点到下层节点。小地图有拖动能力，但 Esc 无法像主画布一样取消，滚轮会直接缩放下层画布。 | 按结果框全区域挡住下层输入。小地图拖动与画布拖动共用镜头位置恢复，拖动期间暂缓保存，松手后提交镜头位置。 |
| NeoForge 公共阅读器重建目录和搜索列表时，焦点按屏幕行号移动，确认键可能落到另一份档案。正文外侧也可能触发标注或链接。 | 目录以档案 ID 保持焦点，搜索结果以档案和锚点保持焦点。目标滚出视口后回到返回键或搜索框。正文标注和链接只在可见阅读区命中。 |

实现见 [Forge 工作区](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt)、[档案检索](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)、[知识图谱](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt)、[NeoForge 阅读器](../../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideScreen.kt)和 [NeoForge 搜索](../../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideSearchScreen.kt)。

## 微交互、动效与渲染

- 宽屏侧栏和紧凑页签沿各自轴向移动选中标记。连续切换时由已有 UUK 弹簧重定向。切换布局轴或关闭页面动效时直接就位。
- 文档封面收起时，标题栏由中枢副标题短暂过渡到档案标题。动效结束后只呈现一个标题。关闭动效、减少动效或停用页面动效时直接显示当前标题。
- 搜索层在工作区、收合中的侧栏和背景模型之后绘制，抑制背景悬停和提示。面板限制最大高度，在宽屏保留来源上下文，紧凑窗口按可用高度滚动。启动动画期间，从可见区域内开始的按压仅能在仍可见的目标上提交。
- 档案正文继续使用 SHBUI PingFang 的既有测量与绘制路径。该轮沿用现有材质和 UUK 动效能力。

## 验证

Forge 对照夹具记录工作区、输入焦点、作用域、窗口尺寸、历史和图谱镜头。[Forge 客户端夹具](../../src/test/kubejs/ukn_interaction_acceptance.js)

旧包实机确认组织页搜索跳到档案页，宽屏标记仍使用横向坐标，缩放时查询与焦点保持断言失败。首次启动携带的旧 SHBUI 发行包同为 1.0.18，但缺少 `TooltipTypes$Density`。两组隔离实例改用与编译依赖对应的发行包后继续对照。

Forge 候选为 `gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 为 `7C9992E5B61F1929AAECF457FC659FAAF63EEC94948FD3B78932F64B621FF958`。`releaseJar`、对该发行包的 `verifyModJar` 和 64 项 UGE／UKN 定向 JVM 测试通过。文案检查扫描 9,361 个语言键、106 份 UKN 资源和 93 篇 GuideME 页面，报告 0 个错误。

Forge 隔离客户端的最终候选通过 33 项断言，涵盖覆盖层输入隔离、关闭焦点恢复、检索结果直达和返回、缩放后重新聚焦、宽屏导航标记定位以及小地图拖动取消。截图复核了 2240 × 1260、GUI Scale 2 的组织页与全局搜索，990 × 570、GUI Scale 3 的档案与档案内搜索，以及 1440 × 900、GUI Scale 2 的图谱。两个加载器的隔离客户端均已退出。旧包与候选均在退出时报告 ModernFix `BufferBuilder` 泄漏警告，来源待定位。

- [旧包组织页](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/baseline-organization-wide.png) · [候选组织页](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/organization-wide.png) · [候选宽屏搜索](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/organization-search-wide.png)
- [候选紧凑档案](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/archive-compact.png) · [候选紧凑搜索](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/in-dossier-search-compact.png) · [图谱镜头复位](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-interaction-motion-20261204/graph-minimap-restored.png)
- [旧包 Forge 断言](verification/ukn-interaction-motion-20261204/baseline-forge-assertions.txt) · [候选 Forge 断言](verification/ukn-interaction-motion-20261204/candidate-forge-assertions.txt) · [候选 NeoForge 断言](verification/ukn-interaction-motion-20261204/neoforge-assertions.txt)

NeoForge 1.21.1 使用 21.1.251 和 SHBUI 1.0.14。独立 `check jar` 通过，候选 JAR SHA-256 为 `C551F6474DEA843AC0E961A72F8E210B4E76E882FD0234DF42C7BAB85F5A923F`。隔离客户端既有夹具通过 19 项目录、检索、双向历史和深链断言。另用[目录焦点夹具](../../src/test/neoforge/GuideNeoForgeProbe.java)验证聚焦档案随滚动保留，档案滚出后焦点回到返回键。

## 待复验

- Forge 控制器实际记录在暂停跟随、过滤和定位后的前进／后退，完整开屏期间的逐帧输入和低帧率下的连续导航。
- 跨环境专案背景仍使用各自的渲染路径，跨场景改配时需要验证视觉连续性和显存成本。此轮截图覆盖常规显卡和隔离实例。原生 4K、其他 DPI、不同光影组合、长会话与 GPU 帧时间仍需独立测量。
- NeoForge 在资源重载中恢复搜索条目焦点，及繁中、英文在窄屏的实际阅读。当前 NeoForge 模块提供公共目录与阅读器。
