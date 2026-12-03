# UKN 交互式图谱引擎

日期：2026-11-30。验收入口为 Forge 1.20.1 的 `/ukn gt_shanhai:star_lifter#stellar_operation`、`#stellar_power` 和 `#stellar_knowledge`。摘星者的普通配方和自然演化站点使用各自的工作逻辑。

## 实现与职责

| 文件 | 职责 |
| --- | --- |
| [UUK GraphTopology](../../../SH-Better-UI/src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/graph/GraphTopology.java) | 稳定节点索引、入边与出边、源强连通分量、反馈边、可达范围、循环、折叠与搜索展开。已同步的摘星者科研工作台也复用拓扑排名、前置关系和空间索引。 |
| [UUK GraphLayout](../../../SH-Better-UI/src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/graph/GraphLayout.java) | 接收真实节点尺寸，计算水平、垂直、树形、径向、网格、泳道、分组和作者坐标。分层用双向重排降低交叉，并保留未冲突的历史节点坐标。 |
| [UUK GraphRouting](../../../SH-Better-UI/src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/graph/GraphRouting.java) | 分配边界端口、优先试短路径、按障碍建立局部正交搜索网格，必要时在全局网格寻路。连线和标签统一生成几何快照，标签避开节点和已放置标签并带到路径的引线。圆角和 Bézier 以缓存采样点绘制。 |
| [UUK GraphCamera](../../../SH-Better-UI/src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/graph/GraphCamera.java) | 指针锚定缩放、相机阻尼与惯性、视野转换和语义缩放滞回。UUK 的 GraphMotion 同时服务视口过渡和可见状态。 |
| [UUK GraphPlayback](../../../SH-Better-UI/src/kernel/java/com/dishanhai/sh_better_ui/kernel/api/graph/GraphPlayback.java) | 静态演示状态。顺序推进、判断分支选择、并行和汇聚根据作者连接计算。播放状态独立于业务快照。 |
| [GraphDocument](../../src/main/kotlin/com/dishanhai/uge/GraphDocument.kt) | 文档图、稳定键、版本、语义类型、端口、布局、条件、引用和样式。旧 Mermaid、Markdown 列表及无版本映射继续导入。节点标题和边标签保留完整原文。 |
| [KnowledgeGraphScene](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScene.kt) | 原生 RichTextBlock 测量与绘制、已知画布颜色的 UUK 字形保护、屏幕像素对齐、视口裁剪、批量线段、语义状态、小地图缓存。游戏字体在客户端线程测量，布局与路由在后台从实测尺寸生成。 |
| [KnowledgeGraphScreen](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt) | 不透明模态、工具栏、详情与私人笔记、引用导航、搜索定位、折叠、滤镜、缩放、拖动取消、演示和 JSON 导出。父图和子图保留各自相机和选中状态。 |

图谱工具栏支持全图适配。滚轮以指针为中心缩放，右键折叠分支。按 `Home` 适配选中节点，按 `Shift+Home` 适配其下游，按 `F` 切换全屏。按 `Ctrl+F` 搜索，按 `F3` 或 `Shift+F3` 定位下一项或上一项。标准阅读比例下可按住 `Shift` 拖选节点内的文字，`Ctrl+C` 复制选区，直接复制节点时包含详情。滤镜强调匹配项并保留相关上下文。搜索定位会展开从入口到目标的必要折叠路径。

## 文档和扩展入口

图谱映射的当前版本为 `schemaVersion: 1`。无版本及版本 0 沿用原有 `nodes`、`edges` 字段。未知版本、未知端口、重复键和无效坐标在编译阶段报错。

```json
{
  "schemaVersion": 1,
  "kind": "energy",
  "layout": "vertical",
  "nodes": [
    {"id": "input", "label": "能量输入", "type": "input", "ports": [{"id": "out", "side": "bottom"}]},
    {"id": "work", "label": "推进工作刻", "type": "execution", "details": {"condition": "供电满足"}}
  ],
  "edges": [
    {"from": "input", "fromPort": "out", "to": "work", "label": "供电", "style": "rounded", "relation": "energy"}
  ]
}
```

JSON 通过指南 `uge:flowchart` 或 `uge:mindmap` 组件的 `graph` 字段或 `src` 引入。Java、Kotlin 可用 `GraphDocument.fromSchema` 解析映射，使用 `GuideResources.registerResourceProvider` 加入文档资源，使用 UUK `GraphNodeTypes.register` 登记扩展类型。KubeJS 在 `ClientEvents.highPriorityAssets` 调用 `GuideDocuments.graph(event, resourceId, graphId, title, definition)`，然后用 `src="/graphs/<资源路径>.json"` 引用。图谱也可以直接经 `GuideDocuments.json` 安装。详情中的 `item` 使用物品注册键，`svg` 使用已注册的指南 SVG 资源键。跨图节点引用使用 `flow:namespace:archive/graph#node` 或 `node:namespace:archive/graph#node`。

## 业务核对

- 普通配方路径先受结构与启用状态约束。储量耗尽时跳过匹配，新配方启动通过 `beforeWorking` 检查并行储量成本。运行刻先校验储量，再执行工作刻 I/O。只有工作进度实际增加才扣取储量。结算前模拟实际产出路由，容量不足进入等待并重试结算。[摘星者控制器](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java)
- 自然演化站点独立控制阶段、催化输入、能量库存、进度、批量核算和产出。传输刻每四游戏刻出现一次。能量入库按实际回执计量，先使用符合约束的本地输入，再尝试有账户的无线终端。已达时长等待传输刻结算，成功批次才重置进度。[演化运行时](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java)
- 三种语言中的图谱通过同一组节点和边对照。普通配方的供电检查核对了实际运行依赖 GTCEu 1.20.1-1.4.4 的 `RecipeLogic` 和 GTLCore 1.2.3.3-fix4 的 `RecipeLogicMixin` 字节码。档案界面使用「流程示意」展示演示状态。逐节点实际遥测映射依赖可明确验证的数据源。

## 验证

UUK 测试覆盖 8 种布局、显式端口、节点避障、并行与汇聚、循环、双向追踪、标签独立布局、连续视口反向、锚定缩放及低帧率全图适配。节点规模测试使用含回边的非均匀节点与独立标签。下表为一次 JVM 样本，布局计时含构建拓扑，视口查询计时共执行 1000 次。

| 节点 | 边 | 布局 ms | 路由与标签 ms | 视口查询 ms |
| ---: | ---: | ---: | ---: | ---: |
| 10 | 9 | 0.51 | 0.46 | 1.11 |
| 50 | 52 | 0.68 | 8.70 | 0.43 |
| 100 | 106 | 0.86 | 12.07 | 0.40 |
| 500 | 536 | 3.53 | 113.35 | 0.27 |
| 1000 | 1074 | 5.71 | 396.31 | 0.14 |

Forge 夹具从现有游戏存档复制出独立实例，通过游戏命令打开摘星者流程，并使用 KubeJS 加载 10、50、100、500 和 1000 节点图。稳定阶段的单独图谱 CPU 采样与客户端整帧分别记录。尚缺 GPU 分项、同源码旧版基线、长时间平移和 4K 截图，当前帧时间只描述本实例的观测值。

最终隔离客户端通过 27 项断言并完成保存退出。验收包含摘星者两张实图、嵌套子图返回、查询与定位、鼠标锚定、拖动取消、模态返回、单步示意、手动判断等待、千节点独立 KubeJS 图资源、全图适配及全部路由范围检查。三档截图为 1440×900、960×540 和 1280×720。全图适配使用批量绘制，并在低帧率时按实际经过的时间继续相机过渡。

| 视图 | 图谱 CPU P50 / P95 / P99 ms | 客户端整帧 P50 / P95 / P99 ms |
| --- | ---: | ---: |
| 10 节点 | 0.33 / 0.48 / 0.62 | 4.07 / 6.81 / 10.03 |
| 50 节点 | 0.31 / 0.45 / 0.58 | 3.00 / 33.38 / 34.04 |
| 100 节点 | 0.30 / 0.46 / 0.62 | 33.33 / 33.70 / 34.19 |
| 500 节点 | 0.31 / 0.46 / 0.49 | 33.33 / 33.99 / 34.31 |
| 1000 节点阅读 | 0.36 / 0.53 / 0.57 | 33.33 / 33.82 / 34.26 |
| 1000 节点全图 | 1.07 / 1.29 / 1.47 | 33.34 / 33.99 / 34.66 |

整帧窗口采样 240 帧，部分阶段呈现约 30 FPS 的限帧行为。图谱 CPU 分位只覆盖画布绘制，工具栏、小地图、详情和游戏帧执行另计。客户端退出时出现 ModernFix 的 BufferBuilder 回收提示，未得到可归因的分配栈。

[采集流程](../../tmp/ukn-graph-acceptance/screenshots/ukn-graph-operation.png) · [能量运输与详情](../../tmp/ukn-graph-acceptance/screenshots/ukn-graph-energy-inspector.png) · [千节点阅读](../../tmp/ukn-graph-acceptance/screenshots/ukn-graph-1000-nodes.png) · [千节点全图](../../tmp/ukn-graph-acceptance/screenshots/ukn-graph-1000-fit.png) · [Forge 夹具日志](../../tmp/ukn-graph-acceptance/client-out.log)

UUK 8 项和 GTSH 34 项定向自动化通过。NeoForge 1.21.1 的 UGE 模块通过离线构建。Forge 发布构建使用配套的 `gt_shanhai-4.9.5.Alpha.4.jar` 和含新图谱 API 的 `sh_better_ui-forge-1.20.1-1.0.16.jar`，两个发布包与隔离实例中的副本通过 SHA-256 一致性检查。GTSH 构建会检查开发包是否含对应 API。实机结果对应构建时的工作树快照，随后同一工作树仍有加载界面与摘星者的并行改动。定向 JVM 测试使用独立报告目录重跑，三种语言的图谱键集合与 JSON 格式另行核验。

## 后续验收

- 完成实时遥测所需的逐节点采样协议和权限映射，以及图谱工作区中的三维预览、动态状态和进度绑定。
- 补充围栏内的自由手动排版编辑、多选适配、图谱切换时的逐节点重排过渡和更多键盘操作。当前手动布局读取作者坐标，局部更新会保留可复用节点位置。
- 继续收敛专项科研图的渲染与路由。现有星域投影和科研操作保留专项渲染。本次验证覆盖归档图谱、共享拓扑与空间索引。
- 补独立脏区绘制、同硬件帧时间对照、全语言和高 DPI 截图，以及 Forge/NeoForge 多端实机组合验证。

