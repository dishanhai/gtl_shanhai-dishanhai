---
id: gt_shanhai:star_lifter
title: 摘星者
subtitle: 恒星解构及采集基础设施
designation: STELLAR HARVESTER
cover_type: engineering
revision: R01
department: gt_shanhai:heavy_industries
knowledge_level: K3
classification: public
archive: UUHI-STC-001
indexes:
  - type: item
    target: gt_shanhai:star_lifter
    anchor: overview
    category: overview
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter
    anchor: overview
    category: overview
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter
    anchor: structure
    category: engineering
    priority: 95
  - type: block
    target: gt_shanhai:star_lifter
    anchor: stellar_knowledge
    category: mindmap
    priority: 87
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: stellar_operation
    category: process
    priority: 82
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: research
    category: research
    priority: 81
  - type: structure
    target: gt_shanhai:star_lifter
    anchor: structure
    category: engineering
    priority: 95
  - type: recipe
    target: gt_shanhai:stellar_deconstruction/stellar_harvest
    anchor: process
    category: process
    priority: 100
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: stellar_capture_demo
    category: operations
    priority: 70
  - type: block
    target: gt_shanhai:star_lifter_magnet
    anchor: magnetic-coupling
    category: engineering
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter_magnet
    anchor: structure
    category: engineering
    priority: 87
  - type: component
    target: gt_shanhai:star_lifter/hatch
    anchor: energy
    category: process
    priority: 100
  - type: component
    target: gt_shanhai:star_lifter/core
    anchor: telemetry
    category: operations
    priority: 78
  - type: block
    target: gt_shanhai:star_lifter_beam
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_armor
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_ceramic
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_socket
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_conduit
    anchor: energy
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_extractor
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_stellar
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_terminal
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_interface
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_manifold
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_inner_latch
    anchor: materials
    category: engineering
    priority: 90
tags: [恒星, 巨构, 采集]
aliases: [恒星采集器,Star Lifter,Star Harvester,zhaixingzhe,zxz]
---

:::ukn:archive-header
:::

> @lang[gt_shanhai.star_lifter.dossier.intro]

## [技术概述]{class="archive-title"} {#overview}

@lang[gt_shanhai.star_lifter.dossier.purpose]

摘星者由寰宇联合重工制造。控制器协调恒星锚点、轨道星环、物质抽取及转运。 @lang[gt_shanhai.engineering.product.star_lifter]

:::gt_shanhai:engineering {view="organization"}
:::

## 工程传承 {#history}

[桥与门世界线](doc:gt_shanhai:worldview_bridge_and_gate#overview)记载，蓝星文明第一次共生对冲受到关键资源与协作力量不足的限制。在 GTSH 原创后续历史中，泛文明命运共同体需要长期的物质保障。寰宇联合由此建立摘星工程，为后续文明级工程提供物质、能源和可复核的资源研究。采集对象为恒星与天体资源，工程以协作和自主存续为目标，沿用智慧生命保护原则。

不让文明的未来，再一次止步于物质的匮乏。

四环装配、储量核算、能源耦合、引力稳定、物质转运、并行研究及结构认证共同支撑这一使命。[科技研究与结构认证](#research)说明现场要求。工程阶段和认证只记录该设备可执行的工序及已核验的条件。

## 结构成型与建造 {#structure}

@lang[gt_shanhai.star_lifter.dossier.formation]

在结构视图中拖动旋转模型，可拆解、隔离各道星环、切换材质等级或查看工程蓝图。接口位置支持兼容端口。

@item[gt_shanhai:star_lifter] [查看完整 **工程结构**]{action="model.open" target="gt_shanhai:star_lifter" tooltip="打开当前设备的可交互工程模型"}

:::gt_shanhai:engineering {view="structure"}
:::

### 材料清单 {#materials}

数量来自现用结构模板。接口位置允许使用兼容端口替换。

:::gt_shanhai:engineering {view="materials"}
:::

### 磁耦合组件 {#magnetic-coupling}

:::uge:svg {src="/shared/blueprints/star_lifter_coupling.svg" title="磁耦合示意 · 全屏查看"}
:::

@term[磁耦合外壳;gt_shanhai:terms/star_lifter_magnetic_coupling]由结构模板定义。可在原生结构查看器检查各星环的位置并切换材料等级。

:::uge:annotation {target="#magnetic-coupling" author="工程审阅" type="engineering" placement="margin"}
施工前请按同一等级的星环核对磁耦合件。
:::

:::uge:include {src="/shared/components/star_lifter.json" pointer="/components/magneticCoupling"}
:::

:::uge:mindmap {id="stellar_knowledge" title="恒星工程思维导图" layout="radial"}
- [摘星者]{class="archive-title"} {#overview}
  - 巨构结构 {#structure}
    - 材料清单 {#materials}
    - 磁耦合组件 {#magnetic-coupling}
  - 恒星解构 {#process}
    - 能量运输 {#energy}
    - 实时机器遥测 {#telemetry}
  - 科研与工程认证 {#research}
:::

## 恒星解构工艺 {#process}

@lang[gt_shanhai.star_lifter.dossier.recipe.details]

@lang[gt_shanhai.star_lifter.dossier.parallel_model]

:::gt_shanhai:engineering {view="recipe"}
:::

:::uge:interactive-demo {id="stellar_capture_demo" scenario="gt_shanhai:stellar_capture"}
:::

:::uge:flowchart {id="stellar_operation" title="恒星资源采集流程"}
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"摘星者服务端工作刻"}
    - {"id":"site","type":"decision","anchor":"process","label":"已有自然演化站点？","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"natural","type":"subgraph","anchor":"process","label":"进入演化站点采集","details":{"description":"绑定站点后使用 StellarEvolutionRuntime，普通采集配方路径不会执行。"},"reference":"flow:gt_shanhai:star_lifter/stellar_evolution_operation"}
    - {"id":"formation","type":"decision","anchor":"structure","label":"普通配方逻辑可运行？","details":{"description":"结构可用且工作已启用时才处理配方。"}}
    - {"id":"idle","type":"waiting","anchor":"structure","label":"暂停配方逻辑"}
    - {"id":"recipe","type":"decision","anchor":"process","label":"已有活动配方，或成功启动配方？","details":{"description":"储量耗尽时跳过搜索。新配方启动前检查储量是否覆盖并行成本，并尝试扣除配方输入。","source":"RecipeLogicMixin#setupRecipe"}}
    - {"id":"standby","type":"waiting","anchor":"telemetry","label":"本刻没有可运行配方"}
    - {"id":"reserve","type":"decision","anchor":"telemetry","label":"储量覆盖本工作刻的并行成本？","details":{"description":"仅在配方尚未达到时长时检查。每刻成本为 max(1, recipe.parallels)。","source":"StarLifterControllerMachine#handleRecipeWorking"}}
    - {"id":"blocked_reserve","type":"waiting","anchor":"telemetry","label":"等待储量恢复"}
    - {"id":"tick_io","type":"decision","anchor":"energy","label":"配方工作刻交互成功？","details":{"description":"包括配方工作刻的能量输入检查。只有工作刻成功且 onWorking 允许继续时才增加进度。","source":"RecipeLogicMixin#handleRecipeWorking"},"reference":"flow:gt_shanhai:star_lifter/stellar_power#power"}
    - {"id":"blocked_io","type":"waiting","anchor":"energy","label":"保留等待原因，本刻不扣储量"}
    - {"id":"debit","type":"execution","anchor":"telemetry","label":"增加配方进度并扣减储量"}
    - {"id":"duration","type":"decision","anchor":"process","label":"进度达到配方时长？","details":{"description":"已达到时长的配方在后续工作刻直接重试结算。"}}
    - {"id":"output_route","type":"decision","anchor":"process","label":"产出路由模拟成功？","details":{"source":"StarLifterControllerMachine#onRecipeFinish"}}
    - {"id":"blocked_output","type":"waiting","anchor":"telemetry","label":"等待输出可接收产物"}
    - {"id":"output","type":"output","anchor":"process","label":"提交配方产出"}
  edges:
    - {"from":"entry","to":"site"}
    - {"from":"site","to":"natural","label":"是"}
    - {"from":"site","to":"formation","label":"否"}
    - {"from":"formation","to":"recipe","label":"是"}
    - {"from":"formation","to":"idle","label":"否"}
    - {"from":"recipe","to":"reserve","label":"尚需工作刻"}
    - {"from":"recipe","to":"standby","label":"否"}
    - {"from":"recipe","to":"output_route","label":"已达时长"}
    - {"from":"reserve","to":"tick_io","label":"是"}
    - {"from":"reserve","to":"blocked_reserve","label":"否"}
    - {"from":"tick_io","to":"debit","label":"是"}
    - {"from":"tick_io","to":"blocked_io","label":"否"}
    - {"from":"debit","to":"duration"}
    - {"from":"duration","to":"output_route","label":"是"}
    - {"from":"duration","to":"reserve","label":"否","relation":"feedback"}
    - {"from":"output_route","to":"output","label":"是"}
    - {"from":"output_route","to":"blocked_output","label":"否"}
    - {"from":"blocked_output","to":"output_route","label":"再次检查","relation":"feedback"}
:::

:::uge:flowchart {id="stellar_evolution_operation" title="自然演化站点采集"}
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"运行演化站点"}
    - {"id":"requirements","type":"decision","anchor":"research","label":"结构、所有权、配方和阶段允许工作？"}
    - {"id":"idle","type":"waiting","anchor":"research","label":"本刻停止推进"}
    - {"id":"input","type":"subgraph","anchor":"energy","label":"检查催化输入并筹集能量","reference":"flow:gt_shanhai:star_lifter/stellar_power#local"}
    - {"id":"ready","type":"decision","anchor":"energy","label":"催化物及库存能量满足工作条件？"}
    - {"id":"progress","type":"execution","anchor":"telemetry","label":"工作条件满足时累加进度"}
    - {"id":"transfer","type":"decision","anchor":"process","label":"达到时长且当前为传输刻？","details":{"description":"传输刻每 4 游戏刻出现一次。"}}
    - {"id":"settle","type":"process","anchor":"process","label":"批量核算能量、库存、储量和产出容量","details":{"source":"StellarEvolutionRuntime#advance"}}
    - {"id":"result","type":"decision","anchor":"telemetry","label":"有成功结算的并行批次？"}
    - {"id":"next","type":"output","anchor":"records","label":"记录产出并重置工作进度"}
    - {"id":"hold","type":"waiting","anchor":"telemetry","label":"保留进度和限制原因"}
  edges:
    - {"from":"entry","to":"requirements"}
    - {"from":"requirements","to":"input","label":"是"}
    - {"from":"requirements","to":"idle","label":"否"}
    - {"from":"input","to":"ready"}
    - {"from":"ready","to":"progress","label":"是"}
    - {"from":"ready","to":"idle","label":"否"}
    - {"from":"progress","to":"transfer"}
    - {"from":"transfer","to":"settle","label":"是"}
    - {"from":"transfer","to":"progress","label":"否","relation":"feedback"}
    - {"from":"settle","to":"result"}
    - {"from":"result","to":"next","label":"是"}
    - {"from":"result","to":"hold","label":"否"}
    - {"from":"hold","to":"settle","label":"再次检查","relation":"feedback"}
:::

### 能量运输 {#energy}

能量输入接口为控制器的配方逻辑供电。配方需要获得供电，并通过适用的储量检查，才能推进。

:::uge:flowchart {id="stellar_power" title="能量运输流程"}
graph:
  schemaVersion: 1
  kind: energy
  nodes:
    - {"id":"site","type":"decision","anchor":"energy","label":"自然演化站点已绑定？","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"input","type":"input","anchor":"materials","label":"配方使用成型结构的能量输入接口"}
    - {"id":"power","type":"decision","anchor":"energy","label":"配方工作刻能量输入满足？","details":{"description":"适用的恒星储量检查先于工作刻 I/O。"}}
    - {"id":"work","type":"execution","anchor":"process","label":"配方工作刻可推进"}
    - {"id":"wait","type":"waiting","anchor":"telemetry","label":"记录供电等待原因"}
    - {"id":"local","type":"input","anchor":"materials","label":"传输刻先从本地能量仓取能","details":{"description":"催化条件满足后，只从符合实现的本地输入容器获取实际回执。","source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"remaining","type":"decision","anchor":"energy","label":"仍有未满足的本批能量需求？"}
    - {"id":"wireless","type":"input","anchor":"materials","label":"从已绑定的无线输入终端尝试补足"}
    - {"id":"stock","type":"process","anchor":"energy","label":"实际收到的能量记入站点库存","details":{"source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"enough","type":"decision","anchor":"telemetry","label":"库存可满足单次配方所需能量？"}
    - {"id":"advance","type":"execution","anchor":"process","label":"仅未达时长时推进，批次结算另行核算"}
    - {"id":"starved","type":"waiting","anchor":"telemetry","label":"缺能时本刻不推进"}
  edges:
    - {"from":"site","to":"local","label":"是"}
    - {"from":"site","to":"input","label":"否"}
    - {"from":"input","to":"power","relation":"energy"}
    - {"from":"power","to":"work","label":"是"}
    - {"from":"power","to":"wait","label":"否"}
    - {"from":"wait","to":"power","label":"再次检查","relation":"feedback"}
    - {"from":"local","to":"remaining","relation":"energy"}
    - {"from":"remaining","to":"wireless","label":"是"}
    - {"from":"remaining","to":"stock","label":"否","relation":"energy"}
    - {"from":"wireless","to":"stock","relation":"energy"}
    - {"from":"stock","to":"enough"}
    - {"from":"enough","to":"advance","label":"是"}
    - {"from":"enough","to":"starved","label":"否"}
:::

## 科技研究与结构认证 {#research}

恒星资源工业与归墟控制域的关系见[寰宇联合技术谱系](doc:gt_shanhai:guixu#stellar)。

通过科技树查看前置研究、恒星研究点（SRP）消耗和已取得的成果。相应研究、实体结构、结构认证及运行授权分别核对。现场结构变化可能限制当前运行阶段。

选择阶段对应的认证节点，核对实测值与要求。打开三维诊断查看结构；收到组件坐标后按位置核查，缺少坐标时按组件类别对照[结构图纸和材料清单](#structure)。修正后重新申请扫描。通过综合结构认证可为相应阶段的设备晋升提供凭证。

**T8 起，摘星者需要千载星辰提供算力。** 在归墟千载模块中按「千载工程」配方制作千载星辰主机和结构件。成型后，运行「恒星发电」或「恒星合成」。在主机周围八格中选一格输出算力，在摘星者的接口位接收算力。

**光缆直连。** 千载星辰端安装算力发射仓或 GT 算力数据源仓。摘星者端安装科研接收舱或 GT 算力数据靶仓。用光缆直接连接两端。科研接收舱可在千载星辰主机上用「恒星合成」制作。

**云端传输。** 千载星辰端安装云端算力供应仓，摘星者端安装云端算力请求仓。两个仓须属于同一团队。

发电或合成每推进一刻，千载星辰就为下一刻提供算力。初始产量为 256 CWU/t，所有输出接口共享，余量不累积。摘星者从 T8 起，每推进一刻采集消耗 64 CWU。自动科研和已完成批次的结算只检查供给，不额外扣除算力。

连接中断或算力不足时，这台摘星者暂停采集和自动科研。恢复供给后可继续。同一负责人名下的其他摘星者只要满足运行条件，仍能处理共享科研队列。

完整接入的采集批次按实际运行阶段增加恒星研究点。T8–T9 增加 20%，T10–T11 增加 50%，T12 及以上增加 80%。跨阶段的批次按最低档结算。

:::gt_shanhai:engineering {view="research"}
:::

### 恒星工程入职与实训 {#orientation}

新入职员工可通过入职导览（UUHI-STC-ORI）认识终端，并用工程导航定位当前研究、认证与设备晋升目标。

在设备工作台打开工程实训（UUHI-STC-SIM），选择章节，按当前目标在模拟终端自检、采集、研究或施工。实训目标依据操作记录确认。在结构诊断中扫描并修正异常；关注组件、供能与共鸣条件，复扫后核对结果。

通过综合考核后，可从培训档案进入正式设备实践。正式实践以设备达到目标运行阶段且该阶段结构认证有效为准。模拟研究、组件和认证保留在实训环境内。

如需了解集团称谓、知识共享与工程实践的关系，可自由阅读[人文宣言](doc:gt_shanhai:humanistic_declaration#knowledge)及[核心文明价值观](doc:gt_shanhai:civilization_values#overview)。摘星工程的实践与贡献见[劳动章](doc:gt_shanhai:humanistic_declaration#labor)。

:::gt_shanhai:engineering {view="orientation"}
:::

## 实时机器遥测 {#telemetry}

- **工作状态** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **已结算批次** · {{ stellar.batches | number }}
- **恒星储量（剩余）** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **最近一次结算并行** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **可用恒星研究点** · {{ stellar.research | number }}

## 运行记录 {#records}

时间轴显示当前客户端对这台控制器实际观察到的运行事件。

:::gt_shanhai:engineering {view="records"}
:::

## 文明档案 {#civilization}

文明档案记录摘星工程与寰宇联合恒星工业的关系。现场的采集和科研条件可在[设备遥测](#telemetry)与[科技树](#research)核对。

:::gt_shanhai:engineering {view="civilization"}
:::

[返回结构成型与建造](#structure)
