---
id: gt_shanhai:star_lifter
title: 摘星者
subtitle: 恆星解構及採集基礎設施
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
tags: [恆星, 巨構, 採集]
aliases: [恆星採集器,Star Lifter,Star Harvester,zhaixingzhe,zxz]
---

:::ukn:archive-header
:::

> @lang[gt_shanhai.star_lifter.dossier.intro]

## [技術概述]{class="archive-title"} {#overview}

@lang[gt_shanhai.star_lifter.dossier.purpose]

摘星者由寰宇聯合重工製造。控制器協調恆星錨點、軌道星環、物質抽取及轉運。 @lang[gt_shanhai.engineering.product.star_lifter]

:::gt_shanhai:engineering {view="organization"}
:::

## 結構成型與建造 {#structure}

@lang[gt_shanhai.star_lifter.dossier.formation]

在結構畫面中拖曳旋轉模型，可拆解、隔離各道星環、切換材質等級或查看工程藍圖。介面位置支援相容端口。

@item[gt_shanhai:star_lifter] [查看完整 **工程結構**]{action="model.open" target="gt_shanhai:star_lifter" tooltip="開啟目前設備的互動工程模型"}

:::gt_shanhai:engineering {view="structure"}
:::

### 材料清單 {#materials}

數量來自現用結構範本。介面位置允許使用相容端口替換。

:::gt_shanhai:engineering {view="materials"}
:::

### 磁耦合組件 {#magnetic-coupling}

:::uge:svg {src="/shared/blueprints/star_lifter_coupling.svg" title="磁耦合示意 · 全螢幕檢視"}
:::

@term[磁耦合外殼;gt_shanhai:terms/star_lifter_magnetic_coupling]由結構範本定義。可在原生結構檢視器檢查各星環的位置並切換材料等級。

:::uge:annotation {target="#magnetic-coupling" author="工程審閱" type="engineering" placement="margin"}
施工前請按同一等級的星環核對磁耦合件。
:::

:::uge:include {src="/shared/components/star_lifter.json" pointer="/components/magneticCoupling"}
:::

:::uge:mindmap {id="stellar_knowledge" title="恆星工程心智圖" layout="radial"}
- [摘星者]{class="archive-title"} {#overview}
  - 巨構結構 {#structure}
    - 材料清單 {#materials}
    - 磁耦合組件 {#magnetic-coupling}
  - 恆星解構 {#process}
    - 能源運輸 {#energy}
    - 即時機器遙測 {#telemetry}
  - 科研與工程認證 {#research}
:::

## 恆星解構工藝 {#process}

@lang[gt_shanhai.star_lifter.dossier.recipe.details]

@lang[gt_shanhai.star_lifter.dossier.parallel_model]

:::gt_shanhai:engineering {view="recipe"}
:::

:::uge:interactive-demo {id="stellar_capture_demo" scenario="gt_shanhai:stellar_capture"}
:::

:::uge:flowchart {id="stellar_operation" title="恆星資源採集流程"}
```mermaid
flowchart LR
  formation{結構成型且允許運作？} -->|是| recipe[匹配恆星採集配方 {#process}]
  formation -->|否| idle[等待再次嘗試 {#structure}]
  recipe --> reserve{恆星儲量足夠？}
  reserve -->|是| debit[推進運作並扣減儲量 {#telemetry}]
  reserve -->|否| idle
  debit --> output[結算配方產出 {#process}]
```
:::

### 能源運輸 {#energy}

能源輸入介面為控制器的配方邏輯供電。配方需要取得供電，並通過適用的儲量檢查，才能推進。

:::uge:flowchart {id="stellar_power" title="能源運輸流程"}
```mermaid
flowchart LR
  input[已安裝的能源輸入介面 {#materials}] --> power{供電充足？}
  power -->|是| work[推進配方 {#process}]
  power -->|否| wait[等待供電 {#telemetry}]
```
:::

## 科研與工程認證 {#research}

摘星者的科研階段與結構認證共同決定可運行階段。星域科研工作台顯示當前機器對應的依賴、科研消耗和解鎖條件。

:::gt_shanhai:engineering {view="research"}
:::

## 即時機器遙測 {#telemetry}

- **工作狀態** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **已結算批次** · {{ stellar.batches | number }}
- **恆星剩餘儲量** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **最近一次結算並行** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **可用科研點** · {{ stellar.research | number }}

## 運行記錄 {#records}

時間軸顯示目前用戶端對這台控制器實際觀察到的運行事件。

:::gt_shanhai:engineering {view="records"}
:::

## 文明檔案 {#civilization}

文明條目記錄機器在寰宇聯合世界觀中的定位。採集和科研條件以遊戲機制為準。

:::gt_shanhai:engineering {view="civilization"}
:::

[返回結構成型與建造](#structure)
