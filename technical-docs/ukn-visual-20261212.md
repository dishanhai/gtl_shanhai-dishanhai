# 全域知识中枢界面重构与验收

## 设计和范围

入口为 `/ukn` 与 `/ukn gt_shanhai:worldview_index#overview`，物品、控制器和已有档案链接也能进入。沿用品牌图标、星空背景和 UUK 控件，保留聊天系统、机器逻辑、服务器判定、存档格式和宣言原文。

动手前与 ChatGPT 做了两轮设计评审。第一轮按首次打开、继续阅读、进入正文的顺序梳理首页。搜索占据主要位置，已有记录紧随其后，分类和相关档案并排。没有记录时直接展示分类。星空只作为背景，常用入口保持可读、可点。

第二轮检查七个栏目在窄窗下的入口，以及只用键盘时如何确定操作对象。窄窗显示当前栏目和下拉箭头，单栏对照显示切换方向。全局搜索与文内查找各有快捷键。查找时优先显示当前档案和已选章节。

| 使用场景 | 旧版观察 | 本次处理 |
| --- | --- | --- |
| 首次打开和继续阅读 | 搜索与普通链接并列，继续阅读位于分类下方，最近阅读重复同一篇 | 搜索框显示当前绑定，续读紧跟其后。首次访问直接列分类。进度取自对应语言、布局与文档的本地阅读记录。同一文档的不同落点显示章节名，失效链接不占名额 |
| 更改窗口大小 | 标签、索引和工具挤占小窗口可用高度 | 宽窗左导航，中窗按译文宽度排标签，短窗用当前栏目和下拉箭头。320 × 180 可一次选择七个栏目 |
| 阅读、查找和笔记 | 同名封面与正文可能叠加，图谱源码和遥测字段名进入摘要，长标题挤压搜索结果 | 保留可选择的原始标题及锚点。Ctrl+F 空查询可选章，输入后标明结果类型。摘要显示图谱标题和遥测项目名。索引和目录末行过短时重新折行，行数不变。绑定键仍可搜索，正文代码原样保留 |
| 档案封面 | 中英文版面都可能将公开状态截断，窄窗放大的引言只剩一两个字换行 | 优先保留完整编号，依次缩短分隔符和收起末尾字段。悬停与展开时仍显示完整信息。引言在能排成一行时按实际余量放大 |
| 对照 | 单列难以识别正在操作哪一栏，副栏图谱跳转会替换主文 | 首次排版立即定位章节，连续改变尺寸时保留两栏位置。窄窗显示 A→B 或 B→A，宽窗标出当前栏。目录、查找、批注、SVG 和图谱跳转跟随来源栏。Esc 退一层，子图的“阅读”操作直接返回正文 |
| 集团、产品、记录、文明 | 组织连线遮挡节点，缩放后选中位置易丢失，长名称与图表争用空间 | 组织图分行，点击保留视口。产品分离预览与参数，文明目录和时间轴按可见空间排版。记录仍按实际连接状态显示 |
| 主文、对照和历史 | 窄窗隐藏一栏时，共用滚动区会被其他栏目复用。切换排版后，文末可能退回上一屏 | 主文暂存文字位置，对照栏保留独立阅读记录。只有滚动过且到达文末的页面才恢复到新的文末。记录索引内的事件操作先打开正文再定位 |
| 工程模式 | 搜索同一档案的章节后，可能仍停在投影 | 进入正文时保留工程偏好。历史区分同一章节的投影与正文。主动选择工作区后解除 F8 临时沉浸 |
| 快速重开 | 关闭动画已经画完、客户端还没移除界面时，打开另一个档案的请求可能丢失 | 保留原界面，反转关闭动画并在新位置继续。没有新请求时仍按时关闭 |

### 如何使用

- 在首页点击搜索框，或使用当前绑定的全局搜索键。默认是 Ctrl+K。输入 `#products` 可查产品，输入 `#records` 可查当前控制器已同步的运行记录。
- 在档案内按 Ctrl+F。不输入文字时，方向键可直接选章。滚轮将所选项移出可视区域后，首次 Enter 会重新显示该项，再按一次才会打开。按 Esc 取消。
- 在分屏阅读时，点击正文确定要操作的栏。窄窗中 A→B 表示显示对照，B→A 表示返回主文。两栏各自记住当前图谱节点、蓝图位置和阅读位置。
- 在窄窗图谱中点击工具栏的「…」。上下方向键跨页移动，Home 和 End 定位首尾，Page Up 和 Page Down 翻页。按 Enter 打开当前工具，按 Esc 返回图谱。在右下角的百分比框输入新的缩放比例，按 Enter 应用。
- 工作区的导航取决于可用的逻辑尺寸、界面缩放和本地化文字实测宽度。100% 缩放时，宽度达到 960、高度达到 360 时启用侧栏。宽度达到 480 且标签能容纳时使用横向标签。高度不足 258、沉浸模式或标题空间不足时，点击当前栏目名称可切换栏目。

## 实现位置

- [入口与阅读状态](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt)协调路由、焦点、抽屉、投影与两个阅读栏。[ArchiveLayout](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveLayout.kt)计算导航、检索层及翻页边界。[菜单](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeConnectionsScreen.kt)按实际高度分页。[图谱](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt)在缩放框旁只显示可见节点总数，给当前节点标题留出空间。
- [首页与个人空间](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusLanding.kt)共用续读、快捷入口和文档列表。[其余栏目](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt)与同目录的 `CivilizationVisuals`、`ArchiveProjection` 负责图表、预览与记录。
- [阅读器](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)处理目录、标题、检索和笔记。绘制与命中共用 `ArchiveDesign` 的矩形，`ArchiveBackground` 和 `NexusArchiveTheme` 区分阅读面与背景。共享 [GuideLibrary](../src/main/kotlin/com/dishanhai/uge/GuideLibrary.kt)分开保存匹配正文和展示摘要，Forge 与 NeoForge 读取同一份摘要。
- [KnowledgeAccess](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeAccess.kt)传递现有阅读记录中的进度，新旧记录沿用同一存储格式。[NexusRouter](../src/main/kotlin/com/dishanhai/uge/NexusRouter.kt)只在会话历史中区分投影视图。文档 ID、锚点、深层链接与服务端协议均保持原样。
- [NexusSequence](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusSequence.kt)区分关闭动画已经结束但尚未移除的界面与首次初始化。收到重开请求时取消原有的退出动作。未开启动画时仍立即释放界面。
- 独立指南由 [NeoGuideScreen](../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideScreen.kt)和[查找页](../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideSearchScreen.kt)共用[版面和列表行](../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideStyle.kt)。复用 SH-Better-UI 富文本、按钮、输入框、滚动条与偏好设置，保留独立指南的公开阅读范围。[图文转换](../neoforge-1.21.1/src/main/kotlin/com/dishanhai/uge/neoforge/NeoGuideContent.kt)按编译结果列出分支、说明和来源，保留章节与子图两个入口。缺少对应模组对象时显示译名或资源 ID，已注册的对象仍由富文本组件渲染。

## 用户可见文字

[简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json)、[繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json)、[英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json)的导航标签沿用 `gt_shanhai.ukn.navigation.` 前缀。以下是新增键，原有全称、提示和正文保留。未增加世界观设定。

| 键 | 简中 | 繁中 | 英文 |
| --- | --- | --- | --- |
| home | 首页 | 首頁 | Home |
| knowledge | 档案 | 檔案 | Docs |
| civilization | 文明 | 文明 | Civilization |
| personal | 个人 | 個人 | Personal |
| sections | 切换栏目 | 切換欄目 | Switch section |
| show_primary | 切换到主文 | 切換至主文 | Show main dossier |
| show_comparison | 切换到对照文档 | 切換至對照文件 | Show comparison dossier |
| to_primary | B→A | B→A | B→A |
| to_comparison | A→B | A→B | A→B |
| more | 更多操作 | 更多操作 | More actions |
| find_in | 在《%s》中查找 | 在《%s》中查找 | Find in %s |
| section | 章节 | 章節 | Section |
| graph | 图谱 | 圖譜 | Graph |

独立指南为 `gt_shanhai.ukn.graph.relation.` 新增六个关系名称，普通连线只显示方向。

| 键 | 简中 | 繁中 | 英文 |
| --- | --- | --- | --- |
| feedback | 反馈 | 回饋 | Feedback |
| waiting | 等待 | 等待 | Waiting |
| async | 异步 | 非同步 | Asynchronous |
| optional | 可选 | 可選 | Optional |
| material | 物料 | 物料 | Material |
| energy | 能量 | 能量 | Energy |

图谱页脚曾同时显示状态文字和缩放输入框中的百分比。状态文字改用 `gt_shanhai.ukn.graph.node_count`，保留原有 `graph.stats` 的两个参数及译文。

| 位置 | 简中原文 → 新文 | 繁中原文 → 新文 | 英文原文 → 新文 |
| --- | --- | --- | --- |
| 图谱缩放框左侧 | `%s 个节点 · %s%%` → `%s 个节点` | `%s 個節點 · %s%%` → `%s 個節點` | `%s nodes · %s%%` → `%s nodes` |

首页和检索使用已有译文。历史记录包含不同栏目和工程投影，相应的四个操作名称改用通用的导航词。短标签留在窄窗，完整名称用于提示和旁白。

| 位置 | 简中原文 → 新文 | 繁中原文 → 新文 | 英文原文 → 新文 |
| --- | --- | --- | --- |
| 首页主标题 | 知识中枢首页 → 全域知识中枢 | 知識中樞首頁 → 全域知識中樞 | Nexus home → Universal Knowledge Nexus |
| 首页与工具栏的全局检索 | 搜索档案 → 搜索全域知识中枢 | 搜尋檔案 → 搜尋全域知識中樞 | Search dossiers → Search the Knowledge Nexus |
| 历史菜单 `navigation.back` | 返回上一篇阅读 → 后退 | 返回上一筆閱讀 → 返回 | Back in reading history → Back |
| 历史菜单 `navigation.forward` | 前进到下一篇阅读 → 前进 | 前進到下一筆閱讀 → 前進 | Forward in reading history → Forward |
| 快捷键 `key.gt_shanhai.ukn_back` | UKN 阅读历史后退 → UKN 后退 | UKN 閱讀歷史返回 → UKN 返回 | UKN reading history back → UKN back |
| 快捷键 `key.gt_shanhai.ukn_forward` | UKN 阅读历史前进 → UKN 前进 | UKN 閱讀歷史前進 → UKN 前進 | UKN reading history forward → UKN forward |

Ctrl+F 的输入框和结果区域名称包含实际档案名。方向键改变选中项时，标题滚入视口后按游戏旁白设置读出名称和来源。输入框保留焦点，私人笔记的正文与摘录不参与播报。首页从按键设置返回后重新读取当前绑定，解除绑定时不显示快捷键。

## Forge 实机对照

基线提交 `21931931a002375a4808d0446a11682a022742a3`。原版 `gt_shanhai-4.9.6.Alpha.3.jar` 的 SHA-256 为 `465b65b61819be33b3e944f169753f7fb1e8a27ca8b939837716694b76392234`。在同一单人世界的独立副本中运行 Minecraft 1.20.1、Forge 47.4.16、SH-Better-UI 1.0.18、SH-Common-Lib 0.4.1。每次仅载入一个山海主模组，核对发行包、实例内文件哈希与 Forge 发现日志。

以下截图保留游戏渲染的原像素。选取同一简中环境下的 1440 × 900、GUI 2 画面，点击图片可查看原图。

| 原版 | 重构后 |
| --- | --- |
| [![原版首页](ukn-visual-20261212/before-home-standard.png)](ukn-visual-20261212/before-home-standard.png) | [![搜索与续读](ukn-visual-20261212/after-home-standard.png)](ukn-visual-20261212/after-home-standard.png) |
| [![原版技术档案](ukn-visual-20261212/before-archive-1440x900-gui2.png)](ukn-visual-20261212/before-archive-1440x900-gui2.png) | [![标题、章节和两侧目录](ukn-visual-20261212/after-archive-1440x900-gui2.png)](ukn-visual-20261212/after-archive-1440x900-gui2.png) |
| [![原版集团组织图](ukn-visual-20261212/before-group-1440x900-gui2.png)](ukn-visual-20261212/before-group-1440x900-gui2.png) | [![分行部门节点与组织连线](ukn-visual-20261212/after-group-1440x900-gui2.png)](ukn-visual-20261212/after-group-1440x900-gui2.png) |
| [![原版查找](ukn-visual-20261212/before-search-standard.png)](ukn-visual-20261212/before-search-standard.png) | [![文内检索、章节和图谱](ukn-visual-20261212/after-search-standard.png)](ukn-visual-20261212/after-search-standard.png) |

| 其他场景 | 实机画面 |
| --- | --- |
| 产品、文明、个人空间 | [结构模型和参数](ukn-visual-20261212/after-products.png) · [文明目录](ukn-visual-20261212/after-civilization.png) · [个人空间](ukn-visual-20261212/after-personal.png) |
| 摘星者封面，1440 × 900，GUI 2 | [原生 SVG](ukn-visual-20261212/after-cover-vector.png) · [缺少 Skija 时的 3D 预览](ukn-visual-20261212/after-cover-model.png) |
| 控制器 | [现场记录](ukn-visual-20261212/after-records.png) · [窄窗检索已同步的事件](ukn-visual-20261212/after-find-records.png) |
| 目录与对照 | [两份不同档案](ukn-visual-20261212/after-split.png) · [同一档案的不同章节](ukn-visual-20261212/after-independent-readers.png) · [150% 的单栏对照](ukn-visual-20261212/after-comparison-150.png) |
| 320 × 180 逻辑尺寸 | [七栏目菜单](ukn-visual-20261212/after-sections-compact.png) · [重新显示选中章节](ukn-visual-20261212/after-find-again.png) · [封面与引言](ukn-visual-20261212/after-cover-compact.png) |
| 960 × 540，GUI 3 | [节点与缩放输入框](ukn-visual-20261212/after-graph-compact.png) · [分页图谱工具](ukn-visual-20261212/after-graph-tools.png) |
| 宽窗 | [2240 × 1260，GUI 2](ukn-visual-20261212/after-stellar-wide.png) · [3840 × 2160，GUI 4](ukn-visual-20261212/after-cover-4k.png) |
| 首次进入和三语布局 | [无阅读记录](ukn-visual-20261212/after-first-home.png) · [英文目录和长标题](ukn-visual-20261212/after-archive-en.png) · [繁中高对比首页，150%](ukn-visual-20261212/after-home-tw-150.png) |

开发实例启动参数中的 `gt_shanhai.stellar.debug` 会在模型上叠加半径、日冕和辐射线框。产品图和上述两种封面均在关闭这些调试选项的实例中采集。安装原生库时可切换向量图和模型。缺少 Skija 时，第一次绘制确认无法编译向量图，封面随即显示 3D 模型。正文仍可查阅，但内嵌 SVG 的零件点击依赖原生库。

在 990 × 570、GUI 3 下，读者可以直接看到引言末尾和正文链接。查找框使用整个窗口的可用高度，保留查询和输入焦点。较早的一次采样发生在帧缓冲区重建后、首次绘制前，两张截图全黑。交互脚本现在等待渲染帧计数变化再截图，重新核对图像的尺寸和实际内容。

| 330 × 190 逻辑尺寸 | 原版 | 重构后 |
| --- | --- | --- |
| 文明历史与世界线 | [双行工具栏](ukn-visual-20261212/before-archive-compact.png) | [单行导航和正文](ukn-visual-20261212/after-archive-compact.png) |
| Ctrl+F 输入 R 后调整窗口 | [原版查找](ukn-visual-20261212/before-in-dossier-search-compact.png) | [恢复查找并保留焦点](ukn-visual-20261212/after-in-dossier-search-compact.png) |

候选截图使用 [Record-VisualAcceptance](../tools/qa/Record-VisualAcceptance.ps1) 读取对应实例的安装文件。[截图与模组校验清单](ukn-visual-20261212/screenshots.json)按加载器合并相同的安装信息，每张图保留场景、语言、GUI Scale、帧缓冲区尺寸和 SHA-256。

### 构建与包内容

以基线提交为底，在独立目录同步本次修改的 16 个实现文件、4 个 JVM 测试文件和三份语言文件中的 UKN 键。五份受影响的 KubeJS 验收脚本单独在测试实例中执行。构建时排除同时进行的其他功能改动。使用 JDK 21、Gradle 8.8 和 `-PgtStructureBackend=FULL_NATIVE`。候选发行包 SHA-256 为 `e69acd87522ffa8046a62a0891bda6bfe2fa5d8cc59f14476eaea4be7ec6f079`。

- `fullTest releaseJar` 与 `verifyModJar testKubeJs` 通过。JVM 共 770 个测试套件、3,601 项，3,595 项通过、6 项跳过、0 项失败。跳过项属于 `ShanhaiLoadingJeiWaitPatchTest` 和 `OrbitalTerminalLifecycleGlTest`。原生测试 19 项、Python 37 项、Node 6 项通过。Node 项目检查与下文进入游戏的 KubeJS 验收分开统计。
- 发行包与混淆输出字节一致，压缩包完整性与 16 个主要实现类检查通过。包内未嵌入 SH-Better-UI 或 SH-Common-Lib。解包读取运行时语言数据，逐语种核对新增 20 个键、修改 4 个键及其格式化参数，其他键与基线一致。
- 在当前工作区另用独立构建目录执行 `compileKotlin compileJava test`，涵盖 UGE、客户端指南、指南注册、文明档案与中枢启动序列。16 个套件的 79 项均通过，包含 11 项布局测试、10 项文档编译测试、6 项启动序列测试和 4 项路由测试。
- 文案检查 `python -B .github/check_guidance_text.py` 通过。检查工作区中的 10,552 个语言键、106 个 UKN 资源和 93 个 GuideME 页面。保留既有的用语复查和翻译回退提示。隔离发行包的同项检查覆盖 10,504 个语言键。与当前工作区相差的 48 个新增键和 1 个既有译文均在 UKN 范围之外。

### 客户端验收

同一份候选发行包完成 22 组客户端验收，共 987 项通过，0 项跳过，保存 313 张原始截图。逐组核对启动目录中唯一的主模组、SHA-256、Forge 加载记录、完成标记和进程退出码。相同用例的复测只计一次。缺少 Skija 的对照组单列验证，不计入总数。

| 覆盖范围 | 客户端组数 | 通过项 | 核对内容 |
| --- | ---: | ---: | --- |
| 首次打开、快捷键与旁白 | 3 | 79 | 空配置不显示虚构记录，最近阅读区分同文不同章节。重绑及解绑搜索后，提示、响应和旁白名称同步变更。完整开场最终进入可交互首页。 |
| 简中、繁中、英文 | 3 | 159 | 各走一遍公共档案、首页、分类、查找、封面和滚动。繁中另打开高对比和减少动效，以 150% 界面缩放检查最小逻辑尺寸。 |
| 尺寸、偏好与续读 | 3 | 143 | 核对五种帧缓冲区尺寸、缩放滑块取消、显示默认值、重启后偏好及同一存档中的续读位置。 |
| 图谱、对照与批注 | 4 | 209 | 同档异章和不同档案分别核对。副栏批注归属副栏。进入嵌套图谱、点击磁耦合蓝图的原生 SVG 几何及关联档案后，链接和返回均保留来源栏。 |
| 窄窗、焦点与关闭 | 3 | 120 | 目录、鼠标拖动、键盘查找、视野外选项、末帧重开与自然退出。 |
| 跨栏目、工程投影与历史 | 3 | 191 | 组织图、产品、文明尺度与关系。保留已应用的筛选条件。投影和章节可独立前进后退，切换工作区退出临时沉浸。 |
| 筛选、全屏与富文本 | 1 | 38 | 预览和取消都保留原条件，应用草稿后更新索引。SVG 往返全屏，跨段拖选保留字素簇，选区工具栏在阅读区内。 |
| 物品与世界入口 | 1 | 19 | 从背包长按、提前放开、多索引选择及材料单索引直达。准星命中控制器后长按打开索引，关闭后回到世界并恢复鼠标捕获。 |
| 控制器记录 | 1 | 29 | 从真实控制器的原生终端进入，读取已同步的 4 条事件。窄窗中按 1,200 世界刻筛选、定位最早和最新记录、Ctrl+K 按 `#records` 检索并聚焦所选项。 |

测试在单人世界的隔离副本中运行，包含测试专用的客户端脚本。背包和世界入口向 Forge 发送按键事件，槽位取自原生背包，目标取自游戏的实际准星命中。测试未替换日常实例的模组、配置或存档。

有两次正常退出时，KubeJS 单独的客户端日志缺少末尾几行。逐行比对游戏主日志、调试日志和进程输出，三份完整序列一致，均有最后一个断言和完成标记。窄窗查找另起客户端复测，50 项通过。筛选与富文本组依据三份完整记录统计 38 项。

[布局测试](../src/test/kotlin/com/dishanhai/gt_shanhai/client/guide/ArchiveLayoutTest.kt)和[图谱摘要测试](../src/test/kotlin/com/dishanhai/uge/GuideCompilerTest.kt)覆盖布局边界和实际编译结果。[尺寸与对照夹具](../src/test/kubejs/ukn_next_acceptance.js)等待 GLFW 回调后再固定 GUI 3，并断言客户区为 320 × 180。仅修改选项时，960 × 540 可能被还原至 GUI 2，得到的 480 × 270 画面不计为最小视口。[交互夹具](../src/test/kubejs/ukn_interaction_acceptance.js)覆盖检索、返回、焦点和图谱操作。

[多尺寸验收](../src/test/kubejs/ukn_v2_acceptance.js)核对实际帧缓冲区、GUI 缩放与屏幕逻辑尺寸。首次请求 3840 × 2160 时窗口只分配到 3840 × 1570，未采用这张图。在独立测试窗口临时固定客户区大小，截图后解除限制。再次检查五张 PNG 的宽高和游戏记录，两者一致。

| 帧缓冲区 | GUI Scale | 逻辑尺寸 | 导航 |
| --- | --- | --- | --- |
| 1920 × 1080 | 2 | 960 × 540 | 侧栏 |
| 2560 × 1440 | 3 | 854 × 480 | 横向标签 |
| 3840 × 2160 | 4 | 960 × 540 | 侧栏 |
| 820 × 600 | 2 | 410 × 300 | 栏目菜单 |
| 960 × 540 | 3 | 320 × 180 | 栏目菜单 |

### 图谱与对照阅读

[图谱验收](../src/test/kubejs/ukn_graph_acceptance.js)共 52 项通过。960 × 540、GUI 3 下，缩放框接受 `85%` 并在 Enter 后生效。工具菜单可跨页移动焦点，单步运行在需要选择分支时暂停。分别载入 10、50、100、500 和 1,000 个节点。千节点总览覆盖全部布线范围，失效引用保留当前视图并说明不可用。

复现过一次对照栏跳回封面的问题。预设副栏目标为 `star_lifter#energy`，主栏打开 `star_lifter#structure`，首帧前再次排版。旧逻辑保存了平滑滚动的起点，副栏目标正确但偏移为 0。首次恢复现在直接定位，已有阅读记录仍优先使用。重测时两栏偏移分别为 554 和 3,785。切换图谱、从节点返回和按 Esc 退出后，章节与位置均保持，键盘焦点返回来源栏。这些数值只用于记录当前字号和窗口下的观察，验收脚本核对章节、相对位置和返回误差。

### 快速重开的回归

从运行流程切换到能源流程时，关闭动画结束后的最后一帧可能先于客户端的移除操作。此时新命令已经通过校验，旧界面仍处于关闭状态，下一次更新便移除了收到新命令的界面。在同一组编译输出上，分别使用快速打开和减少动效，比较最后一帧已绘制和未绘制的两种顺序。修复前，先绘制的两种情况均未能重开。修复后，四种顺序都回到可交互状态。

[启动序列回归](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusSequenceTest.kt)覆盖关闭中的反转、最后一帧、关闭动效和已释放的界面。另在隔离客户端上，让上一轮关闭停在移除之前，分别发送新链接、调整窗口和等待自然退出，核对重开目标、遮罩和最终界面。客户端共 34 项通过。

### 重启与续读

多尺寸客户端退出后，先对存档、配置、JAR 与截图保留校验记录。[边界验收](../src/test/kubejs/ukn_v2_edge_acceptance.js)在副本中启动新 JVM，确认工作区、缩放和减少动效偏好持久化。无结果的检索保留面板和查询。按 Esc 返回原文，失效文档不替换已打开的内容。文明尺度和关系选择保留。共 17 项通过。

再使用原测试实例和相同存档路径启动新 JVM。首页对 `gt_shanhai:star_lifter` 只列一次续读，实际进度 `0.07395424` 显示为 7%。鼠标点击后回到 `body-5`，段内偏移 1，页面滚动位置 320，与退出前一致。再次刷新仍保持，共 11 项通过。此处百分比只表示当前阅读位置。

### 同页绘制开销

选用公开档案 `/ukn gt_shanhai:worldview_index#overview`。每次从同一单人世界副本启动新 JVM，关闭开发调试选项和开场动画。固定简中、1440 × 900、GUI 2、知识中枢 100%、标准模式、均衡动效、普通对比度、垂直同步及 60 FPS 上限。视距 6、模拟距离 5。比对启动参数（替换实例路径）、其余模组、原生库、`options.txt`、初始 `level.dat` 和采样脚本的哈希。页面在采样时保持可交互，未连接控制器。

进入正文后预热 30 秒，每次启动连续测五段，每段 8 秒。用 [ArchivePerformance](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/ArchivePerformance.kt) 的 `start()` 与 `stop()` 界定每段，调用 `report()` 读取数据。客户端列取 Minecraft 帧计时器最近 240 个有效帧。中枢列取 `renderArchive` 前后的经过时间，包含等待，最多保留 512 次。每段分配量取渲染线程在这些绘制调用中的平均字节数。

表内的三个时间依次为 P50、P95、P99。每次启动取五段各指标的中位数，汇总行直接取同版二十段各指标的中位数，不合并原始帧。百分比按未取整的汇总值计算。[逐段数据](ukn-visual-20261212/performance.csv)列出每段的读数和样本数。

| 先后顺序 | 客户端帧时间（毫秒） | 中枢绘制耗时（毫秒） | 绘制线程分配量（字节/帧） |
| --- | ---: | ---: | ---: |
| ① 原版 | 16.67 / 16.99 / 17.36 | 1.37 / 1.67 / 1.91 | 398,072 |
| ② 候选版 | 16.67 / 17.00 / 22.50 | 1.19 / 1.42 / 1.59 | 326,352 |
| ③ 候选版 | 16.67 / 16.99 / 17.43 | 1.14 / 1.35 / 1.55 | 330,056 |
| ④ 原版 | 16.67 / 17.02 / 17.37 | 1.30 / 1.53 / 1.76 | 396,920 |
| ⑤ 候选版 | 16.67 / 17.01 / 17.54 | 1.18 / 1.41 / 1.65 | 327,984 |
| ⑥ 原版 | 16.67 / 17.05 / 17.46 | 1.34 / 1.58 / 1.78 | 394,928 |
| ⑦ 原版 | 16.67 / 16.97 / 17.51 | 1.31 / 1.55 / 1.75 | 394,568 |
| ⑧ 候选版 | 16.67 / 17.01 / 19.76 | 1.18 / 1.38 / 1.50 | 328,464 |
| 原版 20 段 | 16.67 / 17.02 / 17.43 | 1.34 / 1.58 / 1.77 | 395,978 |
| 候选版 20 段 | 16.67 / 17.01 / 17.95 | 1.18 / 1.39 / 1.56 | 328,276 |

两版的客户端帧时间中位数均为 16.67 毫秒。中枢绘制 P50 从 1.34 降至 1.18 毫秒，降低 11.9%。绘制线程每帧的平均分配量按段取中位数，从 395,978 降至 328,276 字节，降低 17.1%。两版各有 4,800 个客户端帧样本，原版和候选版分别有 9,569 和 9,564 次绘制。结果仅限这篇静止档案、这组画面设置和整合包。

客户端 P99 从 17.43 升至 17.95 毫秒。原版 2 段、候选版 6 段的客户端 P99 超过 20 毫秒。按每段报告时间回看约 4 秒，候选版这 6 段中有 3 段出现 G1 暂停，其中 P99 最高的一段（第 2 轮第 1 段）没有超过 1 毫秒的 JVM 安全点停顿。两项统计的帧数不同，单看这些分位数无法判断同一帧花在中枢内外的时间。

### 逐帧复核

用相同页面和配置另起四个 JVM 做逐帧复核。每次预热 30 秒后连续采集约 90 秒，每隔 3 秒读取客户端帧计时器与中枢绘制计时器。每批核对环形缓冲区写入位置和累计调用次数，按顺序配对，采集结束后才输出明细。下表按各帧计算 P50、P95、P99，合计行合并该版本的全部配对帧。最后一列是倒数第二列中满足条件的帧数。

| 顺序与版本 | 帧数 | 客户端（毫秒） | 中枢绘制（毫秒） | 整帧超过 20 毫秒 | 其中中枢绘制低于 2 毫秒 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 候选版 | 5,388 | 16.67 / 17.01 / 17.71 | 1.21 / 1.45 / 1.68 | 42 | 42 |
| 2 原版 | 5,411 | 16.67 / 17.00 / 17.38 | 1.34 / 1.74 / 1.99 | 23 | 22 |
| 3 原版 | 5,412 | 16.67 / 17.02 / 17.46 | 1.25 / 1.62 / 1.83 | 23 | 20 |
| 4 候选版 | 5,404 | 16.67 / 17.02 / 17.52 | 1.19 / 1.49 / 1.75 | 35 | 34 |
| 原版合计 | 10,823 | 16.67 / 17.01 / 17.42 | 1.30 / 1.69 / 1.93 | 46 | 42 |
| 候选版合计 | 10,792 | 16.67 / 17.01 / 17.62 | 1.20 / 1.47 / 1.72 | 77 | 76 |

两版共核对 21,615 帧。客户端 P99 从 17.42 毫秒升至 17.62 毫秒，超过 20 毫秒的帧占比从 0.43% 升至 0.71%。去掉每批的首帧后，P99 分别为 17.42 和 17.58 毫秒。候选版的 77 个慢帧中，76 帧的中枢绘制调用低于 2 毫秒，全部低于 3 毫秒。最慢一帧总计 47.19 毫秒，其中中枢绘制为 1.28 毫秒。

将客户端帧时间累加，按每批结束时间的中位偏差对齐 JVM 日志。以耗时至少 5 毫秒、与帧重叠超过 1 毫秒的安全点为准，原版有 23 个慢帧、候选版有 21 个慢帧与之重叠。时间戳只适合粗略对照。实测支持降低中枢绘制耗时和分配量，整帧长尾仍较高。这组测试无法单独衡量 GPU、交换缓冲和其他模组的影响。

一次尝试在 Architectury 的 `NetworkManagerImpl.sendSyncPacket` 发生数组越界，进入单人世界前就已断线。世界保存完成后关闭该进程，使用同一输入重新启动隔离副本。失败的尝试没有产生中枢样本。四次有效采样中有两次 KubeJS 独立日志未写完，均从三份逐行一致的完整记录核对数据。

### 手动核对路径

| 操作 | 预期 |
| --- | --- |
| 在新建的测试配置中执行 `/ukn`，随后打开一篇档案，滚动、关闭、重开首页 | 首次不显示续读和虚构进度。重开后可回到原文。更换全局搜索键，回到首页时键名随之更新。解除绑定后不再显示键名 |
| 将 960 × 540 测试窗口固定在 GUI 3，知识中枢缩放设为 150%，选择另一个栏目 | 左上角显示当前栏目。打开菜单后当前项具有焦点，七项都可选。Esc 可取消，方向键和 Enter 可直接切换 |
| 对照模式两栏都选择摘星者。在主文用 Ctrl+F 选择 `#structure`，在对照选择 `#energy` | 从对照打开思维导图时选中能源传输。点击阅读回到对照原处。主文仍在结构章节，打开其导图时选中结构节点 |
| Ctrl+F 保持空查询，按 ↓ 选中首章，鼠标滚动到末尾，再按两次 Enter | 第一次只把高亮项移回画面，输入框保持焦点。第二次在原栏跳转。放大或缩小窗口后仍能返回原来的另一栏 |
| 从工程投影查找同一档案的章节，在后退和前进之间切换 | 同一入口下，章节正文和投影可以分别恢复 |
| 从公开入口和已连接控制器分别打开运行记录 | 公开入口显示未连接。控制器完成同步后按实际数据筛选，记录详情和检索结果可返回 |
| 在独立指南目录用 Tab、Enter 打开检索，输入内容、拖动滚动条并按 Esc，再次拖动并松开 | 取消时恢复此前选中行与位置，松开时保留新位置，Enter 打开高亮结果。重载资源后查询与语言一致 |

## NeoForge 独立指南

独立指南使用 Minecraft 1.21.1、NeoForge 21.1.251、SH-Better-UI 1.0.14 和 JDK 21，单独构建 `uge-neoforge-1.21.1-1.0.0.jar`。它与 Forge 共用文档解析、检索和历史记录，保留独立指南公开阅读的范围。七个工作区属于 Forge 主模组。

界面对照包使用 `21931931` 的 NeoForge 界面与当时已经修正的共用图谱摘要。对照包 SHA-256 为 `51192a26283e88cbf2cec08971c32e1defc43d767c6fa582ef101b74c1770c2d`，候选包为 `fe2aa7faef21bdb7d2c0a1d32c4dae6ffe4c1ded6ebe9c0f814c3835b5150c8a`。

| 入口与尺寸 | 对照包 | 候选包 |
| --- | --- | --- |
| `/ukn`，简中 1280 × 720，GUI 2 | [目录](ukn-visual-20261212/neo-before-directory.png) | [整行可点、编号与范围](ukn-visual-20261212/neo-after-directory.png) |
| `/ukn gt_shanhai:star_lifter#magnetic-coupling`，同上 | [正文中出现锚点和 YAML](ukn-visual-20261212/neo-before-deep-anchor.png) | [带链接的图谱与来源](ukn-visual-20261212/neo-after-deep-anchor.png) |

候选包的章节检索在[简中 960 × 540、GUI 2](ukn-visual-20261212/neo-after-contents.png)和[英文 960 × 720、GUI 3](ukn-visual-20261212/neo-after-contents-en.png)下均可显示选中项和章节摘要。[可选工程分支](ukn-visual-20261212/neo-after-optional.png)直接标出关系。[从简中切换至繁中后](ukn-visual-20261212/neo-after-reload-tw.png)，悬停提示、章节和图谱都使用当前语言。

- `check jar` 通过。Gradle 的 `test` 显示 `NO-SOURCE`。核验包内依赖声明、170 份资源和每种语言 35 篇文档。比对上一个测试包的 1,055 个条目，仅三份语言文件各新增了 `gt_shanhai.ukn.graph.node_count`。独立运行两组图谱摘要测试，14 条断言通过。
- 直接复用 Forge 测试字节码时，Kotlin 的内部方法后缀与 NeoForge 模块名不同。以实际 NeoForge 包为友元依赖，重新编译六项独立文档测试和四项历史测试，十项全部通过。核对了 `GuideLibrary`、`GuideCompiler`、`NexusRouter` 与 `NexusRoute` 的实际类来源。
- 无 KubeJS 的隔离客户端共 12 组，328 项通过，保存 90 张原始截图。核对候选包哈希、加载记录、探针与进程退出码。覆盖目录、焦点、检索、拖放、链接、资源重载、键盘选章、历史前进后退，以及三语图谱关系和 320 × 240 逻辑尺寸。
- 上一测试包的首轮图谱返回测试中，Esc 将偏移恢复至 288，松开鼠标后的延迟检查却读到 78。增加松开瞬间、滚轮事件和后续帧的记录后，同一包在两个独立客户端复测时均未重现。最终候选包又完成 38 项图谱与链接检查及 32 次交替方向的拖动取消，松开时和后续帧均保持 288。客户端统计只计最终包的 38 项，未把循环重复计入。首次偏移的原因尚未确认。

## 验收边界

- 旁白验证覆盖可访问名称、内容过滤和游戏中的调用路径，未逐句试听合成语音。
- 正文使用原有 UUK 富文本换行机制。个别行宽下，链接后的句号仍可能出现在下一行开头。导航行的短末行调整不改写正文或选区。
- 联机状态下来自实际控制器的新增运行记录、未读数变化和权限开启，须在有相应设备的授权实例中另验。
- 测试整合包的原版和候选版均有 ModernFix 关于 Redirector 5.x 的兼容性提示。未更改整合包依赖。
