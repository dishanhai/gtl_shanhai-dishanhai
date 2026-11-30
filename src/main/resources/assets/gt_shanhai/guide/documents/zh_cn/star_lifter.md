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
```mermaid
flowchart LR
  formation{结构成型且允许工作？} -->|是| recipe[匹配恒星采集配方 {#process}]
  formation -->|否| idle[等待再次尝试 {#structure}]
  recipe --> reserve{恒星储量够用？}
  reserve -->|是| debit[推进工作并扣减储量 {#telemetry}]
  reserve -->|否| idle
  debit --> output[结算配方产出 {#process}]
```
:::

### 能量运输 {#energy}

能量输入接口为控制器的配方逻辑供电。配方需要获得供电，并通过适用的储量检查，才能推进。

:::uge:flowchart {id="stellar_power" title="能量运输流程"}
```mermaid
flowchart LR
  input[已安装的能量输入接口 {#materials}] --> power{供电充足？}
  power -->|是| work[推进配方 {#process}]
  power -->|否| wait[等待供电 {#telemetry}]
```
:::

## 科研与工程认证 {#research}

摘星者的科研阶段与结构认证共同决定可运行阶段。星域科研工作台显示当前机器对应的依赖、科研消耗和解锁条件。

:::gt_shanhai:engineering {view="research"}
:::

## 实时机器遥测 {#telemetry}

- **工作状态** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **已结算批次** · {{ stellar.batches | number }}
- **恒星剩余储量** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **最近一次结算并行** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **可用科研点** · {{ stellar.research | number }}

## 运行记录 {#records}

时间轴显示当前客户端对这台控制器实际观察到的运行事件。

:::gt_shanhai:engineering {view="records"}
:::

## 文明档案 {#civilization}

文明条目记录机器在寰宇联合世界观中的定位。采集和科研条件以游戏机制为准。

:::gt_shanhai:engineering {view="civilization"}
:::

[返回结构成型与建造](#structure)
