---
id: gt_shanhai:star_lifter
title: Star Harvester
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

Universe United Heavy Industries builds the Star Harvester. Its controller coordinates the stellar anchor, orbital rings, extraction and material transfer. @lang[gt_shanhai.engineering.product.star_lifter]

:::gt_shanhai:engineering {view="organization"}
:::

## Engineering heritage {#history}

The [Bridge and Gate timeline](doc:gt_shanhai:worldview_bridge_and_gate#overview) records that Blue Star Civilization's first counteraction under the Symbiosis Protocol fell short of the resources and collective capacity it needed. In GTSH's original continuation, the Pan-Civilizational Community of Shared Destiny needed a long-term material supply. Universe United established Project Star Harvester to meet that need. It supplies matter, energy and verifiable resource research for future civilization-scale work. Its collection targets are stars and other celestial resources. The project supports cooperation and independent survival while protecting sapient life.

Never again let civilization's future stall for lack of materials.

The four-ring assembly, reserve accounting, energy coupling, gravitational stability, material transfer, parallel research and structural certification all support that mission. See [technology research and structural certification](#research) for local requirements. An engineering stage or certificate records only the work the installation can perform and the conditions verified there.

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
- [Star Harvester]{class="archive-title"} {#overview}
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
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"Harvester cycle"}
    - {"id":"site","type":"decision","anchor":"process","label":"Is an evolution site bound?","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"natural","type":"subgraph","anchor":"process","label":"Run evolution-site harvesting","details":{"description":"A bound site runs StellarEvolutionRuntime in place of ordinary recipe logic."},"reference":"flow:gt_shanhai:star_lifter/stellar_evolution_operation"}
    - {"id":"formation","type":"decision","anchor":"structure","label":"Can ordinary recipe logic run?","details":{"description":"Recipe processing requires an available structure and enabled operation."}}
    - {"id":"idle","type":"waiting","anchor":"structure","label":"Recipe logic suspended"}
    - {"id":"recipe","type":"decision","anchor":"process","label":"Active recipe or successful recipe setup?","details":{"description":"An empty reserve skips matching. New recipe setup checks the parallel reserve cost before consuming recipe inputs.","source":"RecipeLogicMixin#setupRecipe"}}
    - {"id":"standby","type":"waiting","anchor":"telemetry","label":"No recipe ready this tick"}
    - {"id":"reserve","type":"decision","anchor":"telemetry","label":"Does reserve cover the parallel cost of this tick?","details":{"description":"Checked while progress is below duration. Each working tick costs max(1, recipe.parallels).","source":"StarLifterControllerMachine#handleRecipeWorking"}}
    - {"id":"blocked_reserve","type":"waiting","anchor":"telemetry","label":"Wait for reserve recovery"}
    - {"id":"tick_io","type":"decision","anchor":"energy","label":"Did recipe tick I/O succeed?","details":{"description":"Includes energy input. Progress increases only after tick I/O succeeds and onWorking allows it.","source":"RecipeLogicMixin#handleRecipeWorking"},"reference":"flow:gt_shanhai:star_lifter/stellar_power#power"}
    - {"id":"blocked_io","type":"waiting","anchor":"energy","label":"Wait without extracting reserve"}
    - {"id":"debit","type":"execution","anchor":"telemetry","label":"Advance progress and debit reserve"}
    - {"id":"duration","type":"decision","anchor":"process","label":"Has progress reached the recipe duration?","details":{"description":"A completed recipe retries settlement directly on subsequent ticks."}}
    - {"id":"output_route","type":"decision","anchor":"process","label":"Does output simulation succeed?","details":{"source":"StarLifterControllerMachine#onRecipeFinish"}}
    - {"id":"blocked_output","type":"waiting","anchor":"telemetry","label":"Wait for output capacity"}
    - {"id":"output","type":"output","anchor":"process","label":"Settle recipe outputs"}
  edges:
    - {"from":"entry","to":"site"}
    - {"from":"site","to":"natural","label":"Yes"}
    - {"from":"site","to":"formation","label":"No"}
    - {"from":"formation","to":"recipe","label":"Yes"}
    - {"from":"formation","to":"idle","label":"No"}
    - {"from":"recipe","to":"reserve","label":"Work remains"}
    - {"from":"recipe","to":"standby","label":"No"}
    - {"from":"recipe","to":"output_route","label":"Duration met"}
    - {"from":"reserve","to":"tick_io","label":"Yes"}
    - {"from":"reserve","to":"blocked_reserve","label":"No"}
    - {"from":"tick_io","to":"debit","label":"Yes"}
    - {"from":"tick_io","to":"blocked_io","label":"No"}
    - {"from":"debit","to":"duration"}
    - {"from":"duration","to":"output_route","label":"Yes"}
    - {"from":"duration","to":"reserve","label":"No","relation":"feedback"}
    - {"from":"output_route","to":"output","label":"Yes"}
    - {"from":"output_route","to":"blocked_output","label":"No"}
    - {"from":"blocked_output","to":"output_route","label":"Recheck","relation":"feedback"}
:::

:::uge:flowchart {id="stellar_evolution_operation" title="Evolution-site harvesting"}
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"Run bound evolution site"}
    - {"id":"requirements","type":"decision","anchor":"research","label":"Do structure, ownership, recipe and stage permit operation?"}
    - {"id":"idle","type":"waiting","anchor":"research","label":"No progress this tick"}
    - {"id":"input","type":"subgraph","anchor":"energy","label":"Check catalysts and secure energy","reference":"flow:gt_shanhai:star_lifter/stellar_power#local"}
    - {"id":"ready","type":"decision","anchor":"energy","label":"Are catalysts aligned and stock energy sufficient?"}
    - {"id":"progress","type":"execution","anchor":"telemetry","label":"Accumulate progress while work conditions hold"}
    - {"id":"transfer","type":"decision","anchor":"process","label":"Duration met on a transfer tick?","details":{"description":"Transfer ticks occur every four game ticks."}}
    - {"id":"settle","type":"process","anchor":"process","label":"Settle batch against energy, stock, reserve and output capacity","details":{"source":"StellarEvolutionRuntime#advance"}}
    - {"id":"result","type":"decision","anchor":"telemetry","label":"Did any parallel batches settle?"}
    - {"id":"next","type":"output","anchor":"records","label":"Record output and reset progress"}
    - {"id":"hold","type":"waiting","anchor":"telemetry","label":"Keep progress and limiting reason"}
  edges:
    - {"from":"entry","to":"requirements"}
    - {"from":"requirements","to":"input","label":"Yes"}
    - {"from":"requirements","to":"idle","label":"No"}
    - {"from":"input","to":"ready"}
    - {"from":"ready","to":"progress","label":"Yes"}
    - {"from":"ready","to":"idle","label":"No"}
    - {"from":"progress","to":"transfer"}
    - {"from":"transfer","to":"settle","label":"Yes"}
    - {"from":"transfer","to":"progress","label":"No","relation":"feedback"}
    - {"from":"settle","to":"result"}
    - {"from":"result","to":"next","label":"Yes"}
    - {"from":"result","to":"hold","label":"No"}
    - {"from":"hold","to":"settle","label":"Recheck","relation":"feedback"}
:::

### Energy transfer {#energy}

The energy input interfaces supply the controller's recipe logic. Recipe execution can advance only when power is available and the applicable reserve check passes.

:::uge:flowchart {id="stellar_power" title="Energy transfer flow"}
graph:
  schemaVersion: 1
  kind: energy
  nodes:
    - {"id":"site","type":"decision","anchor":"energy","label":"Is an evolution site bound?","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"input","type":"input","anchor":"materials","label":"Use formed structure's energy inputs"}
    - {"id":"power","type":"decision","anchor":"energy","label":"Is recipe tick energy available?","details":{"description":"The applicable reserve check precedes working tick I/O."}}
    - {"id":"work","type":"execution","anchor":"process","label":"Recipe tick can advance"}
    - {"id":"wait","type":"waiting","anchor":"telemetry","label":"Record energy wait reason"}
    - {"id":"local","type":"input","anchor":"materials","label":"Draw from local hatches first on transfer ticks","details":{"description":"After catalyst admission, transfer uses actual receipts from qualifying local inputs.","source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"remaining","type":"decision","anchor":"energy","label":"Is there remaining batch energy demand?"}
    - {"id":"wireless","type":"input","anchor":"materials","label":"Try bound wireless inputs for the remainder"}
    - {"id":"stock","type":"process","anchor":"energy","label":"Credit received energy to site stock","details":{"source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"enough","type":"decision","anchor":"telemetry","label":"Does stock cover one recipe's energy?"}
    - {"id":"advance","type":"execution","anchor":"process","label":"Advance below duration and account at batch settlement"}
    - {"id":"starved","type":"waiting","anchor":"telemetry","label":"No progress this tick without energy"}
  edges:
    - {"from":"site","to":"local","label":"Yes"}
    - {"from":"site","to":"input","label":"No"}
    - {"from":"input","to":"power","relation":"energy"}
    - {"from":"power","to":"work","label":"Yes"}
    - {"from":"power","to":"wait","label":"No"}
    - {"from":"wait","to":"power","label":"Recheck","relation":"feedback"}
    - {"from":"local","to":"remaining","relation":"energy"}
    - {"from":"remaining","to":"wireless","label":"Yes"}
    - {"from":"remaining","to":"stock","label":"No","relation":"energy"}
    - {"from":"wireless","to":"stock","relation":"energy"}
    - {"from":"stock","to":"enough"}
    - {"from":"enough","to":"advance","label":"Yes"}
    - {"from":"enough","to":"starved","label":"No"}
:::

## Technology research and structural certification {#research}

See the [Universe United technology lineage](doc:gt_shanhai:guixu#stellar) for the relationship between stellar resources and the Guixu control domain.

Use the technology tree to review prerequisites, Stellar Research Point (SRP) costs and recorded results. Check research, installed components, structural certification and operating authorization separately. A change to the structure can limit the current operating stage.

Select the certification node for the stage, then compare measured values with requirements. Open 3D diagnostics to inspect the structure. Where coordinates are available, inspect the indicated component. Otherwise, check the component class against the [blueprint and bill of materials](#structure). Rescan after corrections. Comprehensive structural certification provides evidence for installation advancement.

**From T8, Star Harvester needs computation from Millennium Stars.** Use Millennium Engineering recipes in the Guixu Millennium Module to make the Millennium Stars controller and structural parts. Once assembled, run Stellar Power Generation or Stellar Synthesis. Fit the output in one of the eight slots around the controller and the input in a Star Harvester interface slot.

**Direct optical link.** Fit a Computation Transmitter or GT Computation Data Transmission Hatch on Millennium Stars. Fit a Research Receiver or GT Computation Data Reception Hatch on Star Harvester. Connect the two directly with an optical cable. You can craft a Research Receiver with Stellar Synthesis on Millennium Stars.

**Cloud transfer.** Fit a Cloud Computation Transmitter Hatch on Millennium Stars and a Cloud Computation Receiver Hatch on Star Harvester. Both hatches must belong to the same team.

Each tick of generation or synthesis supplies computation for the next tick. All outputs initially share 256 CWU/t. Unused capacity expires. From T8, Star Harvester consumes 64 CWU per tick of harvesting progress. Automatic research and settlement of completed batches check availability without drawing extra computation.

If the connection breaks or computation runs short, this Star Harvester pauses harvesting and automatic research until supply returns. Other eligible Star Harvesters with the same owner can still process the shared research queue.

A fully supplied harvest earns 20% additional SRP at T8–T9, 50% at T10–T11 and 80% from T12 onward. If the operating stage changes during a batch, the lowest applicable bonus applies.

:::gt_shanhai:engineering {view="research"}
:::

### Stellar engineering induction and training {#orientation}

New employees can use the induction walkthrough (UUHI-STC-ORI) to learn the terminal and the engineering navigator to find their next research, certification or advancement objective.

Open the engineering simulator (UUHI-STC-SIM) from the workbench. Select a lesson, then perform the self-test, harvesting, research or construction required by its current objective. The simulator verifies each operation. In structural diagnostics, scan the installation and correct any component, power or resonance issues. Rescan to verify the result.

After passing the practical assessment, open live installation practice from the training archive. The live objective requires the target operating stage and valid structural certification for that stage. Simulated research, components and certifications stay within the training environment.

For forms of address, knowledge sharing and engineering practice, consult the [Humanistic Declaration](doc:gt_shanhai:humanistic_declaration#knowledge) and [Core Civilizational Values](doc:gt_shanhai:civilization_values#overview) at any time. [On Labor](doc:gt_shanhai:humanistic_declaration#labor) explains the contribution of people who build Project Star Harvester.

:::gt_shanhai:engineering {view="orientation"}
:::

## Machine telemetry {#telemetry}

- **Operating state** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **Completed batches** · {{ stellar.batches | number }}
- **Stellar reserve** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **Last settled parallel count** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **Available Stellar Research Points** · {{ stellar.research | number }}

## Operating records {#records}

The timeline shows events observed by this client for the connected controller.

:::gt_shanhai:engineering {view="records"}
:::

## Civilization archive {#civilization}

The civilization archive documents Project Star Harvester's place in Universe United stellar industry. Consult [telemetry](#telemetry) and the [technology tree](#research) for the installation's current harvest and research conditions.

:::gt_shanhai:engineering {view="civilization"}
:::

[Return to formation and construction](#structure)
