# UKD 多源指南、资源解析与语义标注

日期为 2026-11-30。GTSH 档案从 Forge 1.20.1 的 `/ukn`、机器终端和长按 D 的索引入口访问。NeoForge 1.21.1 的独立 UGE 客户端共用编译器、指南资源和 UUK 富文本。

## 实现与数据流

| 位置 | 职责 |
| --- | --- |
| `GuideCompiler.kt`、`GuideJson.kt`、`GuideBinary.kt` | 将 UGM、JSON v1 和 UGB 转成 `GuideDocument` 与 `GuideNode`，共用组件合同、锚点、图表和知识索引。 |
| `GuideResourceResolver.kt`、`GuideWorkspace.kt` | 解析引用，跟踪实际来源、内容哈希、包含链和补丁。重载时比较资源快照，只对受影响的文档重新编译。 |
| `GuideLibrary.kt`、`GuideRichContent.kt`、`GuideAnnotationLayout.kt` | 解析文档和上下文索引链接，构建反向链接，提供搜索摘要、悬停说明和 Grapheme Cluster 范围级标注。 |
| `GuideResources.kt`、`GuideKubeJS.java` | 从 Forge 客户端资源包和注册的资源提供者创建快照。KubeJS 客户端资产生成事件使用同一资源入口。 |
| `ArchiveGuidePage.kt`、`GuidePrivateNotes.kt` | 显示页边批注、行内标注、脚注及私人笔记。私人笔记按本地玩家 UUID 持久化。 |
| `GuideSvgScreen.kt`、`ArchiveProjection.kt`、`KnowledgeGraphScreen.kt` | 用 `SemanticObjectRef` 共享标注，在工程图、摘星者三维预览、思维导图和流程图之间导航。 |
| `GuideInspection.kt`、`KnowledgeInspectorScreen.kt` | 检查实际资源重载快照的源文件、AST、JSON Schema、IR、覆盖栈、解析路径、诊断和反向链接。 |

资源包通过 Minecraft `ResourceManager` 决定同路径条目的优先级。资源的虚拟根为 `guide/`，相对引用以当前文件所在目录为基准，`/shared/example.json` 表示当前命名空间下的 `guide/shared/example.json`。跨模组文件可以写成 `namespace:guide/shared/example.json`。普通指南内容解析不访问宿主文件系统或网络，外部 HTTP(S) 链接点击后由客户端确认。

独立文档使用 `guide/documents/{locale}/{id}.md`、`.ugm`、`.json` 或 `.ugb`。标题和标注可以随语言变化，同一文档 ID 和显式锚点保持稳定。选择顺序为客户端语言、文档声明的默认语言、调用方指定的回退链、`en_us`。同语言的候选文件冲突会产生诊断。

## 编写与扩展

- Markdown 中使用 `:::uge:include {src="/shared/example.json" pointer="/components/0"}` 或 `uge:json` 围栏。JSON 中使用 `{"type":"uge:include","src":"doc:namespace:document#heading"}`。JSON Pointer 遵循 RFC 6901。图表组件的 `src` 可指向 JSON 图表配置。
- JSON 模板支持 `template` 或 `preset`。资源提供 `defaults`，节点传入 `parameters`，`{"$param":"name"}` 在结构中代入 JSON 值。对象按字段浅合并，数组覆盖。使用 `$append` 追加数组，使用 `$remove` 删除字段。
- `@term[显示名;namespace:terms/name]` 和 `[显示名]{annotations=["namespace:terms/name"]}` 可查询文档元数据中的 `annotations`。链接的 `relation` 会保留在反向链接数据中。没有声明关系的普通链接仍可查询来源。JSON `annotationRanges` 使用节点 ID、Grapheme Cluster 起止位置及所选文本的 SHA-256 指纹。
- `ClientEvents.highPriorityAssets` 是实际 Forge KubeJS 2001.6.5 入口。客户端脚本可在事件中使用 `GuideDocuments.json`、`markdown`、`patch` 和 `registry`。运行中的指南只读生成资源。补丁存放在 `guide/patches/{locale}/{target_namespace}/{document_path}/{patch}.json`，按优先级和资源 ID 顺序应用。同优先级重复修改同一稳定节点会报冲突。
- `GuideResources.registerResourceProvider` 和 `registerComponent` 在客户端初始化阶段注册，提供者在资源重载准备线程调用。每次返回当前的完整资源集合。资源快照持有字节副本，提供者保留自己输入数据的所有权。客户端刷新发布新指南库，查询时使用一次取得的同一快照。资源提供者负责将流式数据限制在其授权范围内。
- `GuideBinary.write` 写入 UGB v2。它保留嵌入式 UUK 富文本、节点来源、样式和语义，兼容读取 v1。运行 `precompileUgb -PguideLocale=en_us -PguideDocuments=gt_shanhai:star_lifter_components` 可在 `build/guide-ugb/assets` 生成指定资源。
- `:::uge:annotation {target="#magnetic-coupling" author="工程审阅" type="engineering" placement="margin"}` 将批注放在锚点旁。正文区域宽度达到 490 GUI 单位时开启并排栏，紧凑布局将它放入正文并按需展开。
- “添加私人笔记”创建文档或当前章节笔记。选中一个静态段落或标题内的文本后按 `Ctrl+Alt+N` 创建范围笔记。重新加载时优先使用稳定节点 ID，再校验文本指纹与上下文。无法唯一定位的笔记进入“待重新关联”。客户端写入独立文件 `config/gt_shanhai/ukn-notes/<玩家 UUID>.json`。
- 标注定义可声明 `targets`。摘星者示例使用 `svg:gt_shanhai:guide/shared/blueprints/star_lifter_coupling.svg#magnetic-coupling`、`model:gt_shanhai:star_lifter#ring-4/magnet` 和 `node:gt_shanhai:star_lifter/stellar_knowledge#magnetic-coupling`。SVG 标记用元素 ID 和 `data-uge-x/y` 绑定，坐标为视口宽高的比例。三维预览使用实际网格和射线拾取，只有未被遮挡的部件才显示引线。
- `GuideAnnotationTypes.register(GuideId, Type)` 注册第三方标注样式，通过 `annotation-type` 或 JSON 的 `annotationType` 使用命名空间 ID。标注的 `citation` 字段保存引用标题、作者、年份和定位信息，可用 `@cite[标签;标注ID]` 引用。
- `/ugs inspect [文档或资源ID]` 打开检查器。JSON AST 查询支持 `资源ID#/content/0`。内置 JSON 文档使用 Draft 2020-12。Forge KubeJS 记录注册事件、API 和 Rhino 提供的脚本位置。NeoForge KubeJS 7 使用 `ClientEvents.generateAssets('after_mods', ...)`。来源栈按优先级从低到高显示。

可用 [VS Code 工作区](../../docs/guide/knowledge.code-workspace) 关联 [JSON Schema](../../src/main/resources/assets/gt_shanhai/guide/schemas/knowledge_document.schema.json)。现有摘星者文档与 [磁耦合资源](../../src/main/resources/assets/gt_shanhai/guide/shared/components/star_lifter.json) 共用当前方块与工程文本。示例使用仓库实际 ID `gt_shanhai:star_lifter` 和 `gt_shanhai:star_lifter_magnet`。

## 实际入口验证

- 24 项 UGE 定向测试通过，覆盖范围重定位、JSON Schema、脚注与结构化引用、跨来源 UGB 和第三方样式。独立运行长按 D 的旧测试时，“按住换目标后继续累计”的断言失败。工作区目前在换目标时锁定输入直到松开，这项手势需要按当前交互契约复验。
- Forge 47.4.16 通过 39 项客户端断言。覆盖文档和 KubeJS 生成内容、宽屏页边批注、紧凑折叠、私人笔记保存后重新打开，以及正文 → SVG → 三维磁耦合件 → 思维导图 → 流程图。UGS 实测 Markdown AST、JSON AST、Schema 结果和 KubeJS 注册来源。见 [Forge 探针日志](../../tmp/ukd-forge-qa-20261130/continuation-forge4.log)。
- Forge 移除 KubeJS 和 Rhino 后启动到菜单，使用与 `/ukn` 相同的阅读方法打开 Markdown 及 JSON 档案。同一实例验证独立资源包覆盖原生 JSON，且检查器快照中的来源顺序与实际选用文件一致。未使用原有存档跑过无 KubeJS 的世界加载。见 [Forge 无 KubeJS 和资源包探针日志](../../tmp/ukd-forge-qa-20261130/forge-no-kube-pack2.log)。
- NeoForge 21.1.251 / Minecraft 1.21.1 分别在有、无 KubeJS 的游戏客户端打开 `/ukn` 和 `/ugs inspect`。有 KubeJS 的实例另外用 2101.7.2-build.381 打开生成的 Markdown 和带补丁锚点的 JSON。NeoForge 独立客户端提供共享指南资源和阅读器，完整 GTSH 机器场景仍在 Forge。见 [NeoForge 无 KubeJS](../../tmp/ukd-neoforge-qa-20261130/launch4.log)、[NeoForge 有 KubeJS](../../tmp/ukd-neoforge-qa-20261130/launch-with-kubejs.log)。

### §108 验收对照

| 条目 | 核对结果 |
| --- | --- |
| 1 | Forge 与 NeoForge 均打开独立 Markdown 和 JSON。 |
| 2 | Forge 点击 Markdown 中嵌入的 JSON 链接，围栏 JSON 有自动测试。 |
| 3 | 部件 JSON 文档加载 Markdown 磁耦合章节，两端均打开该档案。 |
| 4 | 双端 KubeJS 探针打开生成的 Markdown 和带补丁锚点的 JSON。 |
| 5 | 无 KubeJS 的 Forge 和 NeoForge 客户端均打开两种核心文档。 |
| 6 | 自动检查相对路径、根路径和跨命名空间路径。 |
| 7 | 自动检查 Markdown → JSON → Markdown 的来源相对路径。 |
| 8 | 客户端按文档锚点打开，自动检查 JSON Pointer。 |
| 9 | 自动检查稳定 ID 和语言回退。 |
| 10 | Forge 实测独立资源包覆盖与来源栈，自动检查后续同路径资源更新。 |
| 11 | 自动检查资源根内的父级引用。 |
| 12 | 自动检查资源根逃逸和不受支持的宿主路径。 |
| 13 | 自动检查包含及模板循环。 |
| 14 | 自动检查局部重编译。搜索和图谱仍重建快照。 |
| 15 | Forge 从术语打开语义关联，文档及上下文查找有自动测试。 |
| 16 | Forge 实测术语与文档链接的悬停预览。 |
| 17 | Markdown 链接后缀和 JSON 链接保留标注与关系，覆盖编译和二进制往返。 |
| 18 | Forge 实测行内术语。 |
| 19 | 支持多重标注及重叠范围，定向测试覆盖排版。 |
| 20 | 脚注编号、跳转与返回。结构化引用支持来源字段和文档关联，引用导出待扩展。 |
| 21 | Forge 实测宽屏并排、紧凑展开和私人笔记保存后重新打开。 |
| 22 | 自动检查 Grapheme Cluster 跨样式、重叠和指纹失效。私人范围基于静态段落和标题。 |
| 23 | Forge 实测 SVG 元素标记和反查，另有元素 ID、重复及缺失约束测试。 |
| 24 | Forge 实测外环磁耦合部件的投影标记和点击反查。 |
| 25 | Forge 实测选中思维导图和流程图节点，并从思维导图反查。 |
| 26 | Forge 实测正文、SVG、三维模型及图表间的语义跳转。 |
| 27 | 支持语义视图和 UGS 反查。D 键把至多三个反向引用放在直接索引之后，实际筛选与计时需复验。 |
| 28 | 自动检查第三方命名空间标注样式和重复 ID。 |
| 29 | 生成 UGB v2，自动检查语义、来源、样式与内嵌富文本保留。 |
| 30 | Forge 47.4.16 和 NeoForge 21.1.251 均有实际入口证据。NeoForge 上的完整 GTSH 场景待移植。 |
