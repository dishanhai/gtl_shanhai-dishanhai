---
id: gt_shanhai:star_lifter
title: Star Lifter
subtitle: Stellar deconstruction and extraction infrastructure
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
tags: [stellar, megastructure, extraction]
aliases: [Star Harvester,摘星者,xing zhai,zhaixingzhe,zxz]
---

:::ukn:archive-header
:::

> @lang[gt_shanhai.star_lifter.dossier.intro]

## [Engineering overview]{class="archive-title"} {#overview}

@lang[gt_shanhai.star_lifter.dossier.purpose]

The Universal Union Heavy Industries builds the Star Lifter. The controller coordinates anchor, orbital rings, extraction and material transfer. @lang[gt_shanhai.engineering.product.star_lifter]

:::gt_shanhai:engineering {view="organization"}
:::

## Formation and construction {#structure}

@lang[gt_shanhai.star_lifter.dossier.formation]

Use the structure viewer to rotate and explode the model, isolate individual rings, change the material grade and inspect the blueprint. Interface positions can accept compatible ports.

@item[gt_shanhai:star_lifter] [Open the **engineering model**]{action="model.open" target="gt_shanhai:star_lifter" tooltip="Inspect this machine in the interactive structure viewer"}

:::gt_shanhai:engineering {view="structure"}
:::

### Bill of materials {#materials}

Counts come from the active structure template. Interface positions may be occupied by compatible replacement ports.

:::gt_shanhai:engineering {view="materials"}
:::

### Magnetic coupling {#magnetic-coupling}

:::uge:svg {src="/shared/blueprints/star_lifter_coupling.svg" title="Magnetic coupling · Open full screen"}
:::

The @term[magnetic shell;gt_shanhai:terms/star_lifter_magnetic_coupling] is supplied by the structure template. Use the native structure viewer to inspect ring positions and switch the material grade.

:::uge:annotation {target="#magnetic-coupling" author="Engineering review" type="engineering" placement="margin"}
Check the couplers against the matching ring grade before construction.
:::

:::uge:include {src="/shared/components/star_lifter.json" pointer="/components/magneticCoupling"}
:::

:::uge:mindmap {id="stellar_knowledge" title="Stellar engineering mind map" layout="radial"}
- [Star Lifter]{class="archive-title"} {#overview}
  - Infrastructure {#structure}
    - Bill of materials {#materials}
    - Magnetic coupling {#magnetic-coupling}
  - Deconstruction {#process}
    - Energy transfer {#energy}
    - Live telemetry {#telemetry}
  - Research and certification {#research}
:::

## Stellar Deconstruction process {#process}

@lang[gt_shanhai.star_lifter.dossier.recipe.details]

@lang[gt_shanhai.star_lifter.dossier.parallel_model]

:::gt_shanhai:engineering {view="recipe"}
:::

:::uge:interactive-demo {id="stellar_capture_demo" scenario="gt_shanhai:stellar_capture"}
:::

:::uge:flowchart {id="stellar_operation" title="Stellar deconstruction flow"}
```mermaid
flowchart LR
  formation{Structure formed and working enabled?} -->|Yes| recipe[Resolve the stellar harvest recipe {#process}]
  formation -->|No| idle[Wait for retry {#structure}]
  recipe --> reserve{Reserve sufficient?}
  reserve -->|Yes| debit[Advance work and debit reserve {#telemetry}]
  reserve -->|No| idle
  debit --> output[Settle recipe outputs {#process}]
```
:::

### Energy transfer {#energy}

The energy input interfaces supply the controller's recipe logic. Recipe execution can advance only when power is available and the applicable reserve check passes.

:::uge:flowchart {id="stellar_power" title="Energy transfer flow"}
```mermaid
flowchart LR
  input[Installed energy input {#materials}] --> power{Power available?}
  power -->|Yes| work[Advance recipe {#process}]
  power -->|No| wait[Wait for energy {#telemetry}]
```
:::

## Research and certification {#research}

Stellar research qualifies operating stages against structural certification. The research workspace shows dependencies, research costs and unlock criteria for the connected machine.

:::gt_shanhai:engineering {view="research"}
:::

## Machine telemetry {#telemetry}

- **Operating state** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **Completed batches** · {{ stellar.batches | number }}
- **Stellar reserve** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **Last settled parallel count** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **Available research points** · {{ stellar.research | number }}

## Operating records {#records}

The timeline shows events observed by this client for the connected controller.

:::gt_shanhai:engineering {view="records"}
:::

## Civilization archive {#civilization}

The archive entry records the machine in the Universal Union setting. Stellar extraction and its research rules describe gameplay.

:::gt_shanhai:engineering {view="civilization"}
:::

[Return to formation and construction](#structure)
