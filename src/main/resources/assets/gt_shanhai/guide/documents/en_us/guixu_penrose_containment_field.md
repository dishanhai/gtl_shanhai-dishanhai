---
id: gt_shanhai:guixu_penrose_containment_field
title: "Guixu Penrose Black Hole Containment Field"
department: gt_shanhai:imagination_technology
classification: public
cover_type: engineering
archive: ITC-GX-002
indexes:
  - {type: block, target: "gt_shanhai:guixu_penrose_containment_field", anchor: overview, category: overview, priority: 100}
  - {type: item, target: "gt_shanhai:guixu_penrose_containment_field", anchor: overview, category: overview, priority: 100}
  - {type: machine, target: "gt_shanhai:guixu_penrose_containment_field", anchor: overview, category: overview, priority: 100}
  - {type: structure, target: "gt_shanhai:guixu_penrose_containment_field", anchor: safety, category: engineering, priority: 100}
---

## Engineering overview {#overview}

The Guixu Penrose Black Hole Containment Field provides a controlled rotating horizon. Kerr environment mapping supports proper-time modulation, energy flow compensation and coupling to primordial matter. Operating modifiers and limits depend on the current containment state.

Universe United Heavy Industries manufactures the installation. The Imagination Technology Center of Universe United Group licenses the technology.

:::uge:svg {src="/shared/blueprints/guixu_containment.svg" title="Rotating horizon containment"}
:::


## Initialization and tiers {#operation}

:::gt_shanhai:structure-preview {machine="gt_shanhai:guixu_penrose_containment_field"}
:::

Initial ordinary supply is @value[guixu.supply_base] mB/s. The tiers change at @value[guixu.first_threshold] and @value[guixu.second_threshold] stability. Ordinary containment reaches ×@value[guixu.peak_parallel] parallelism. Collapse locks the core for @value[guixu.lock_seconds] seconds.

Attach a formed field to the [Vision Core](doc:gt_shanhai:guixu_vision_core). A regular black hole seed opens containment and starts spacetime consumption. Successful supply accumulates catalysis, raising subsequent demand. Short supply lowers stability once per second. A hyperstable seed uses the initial production tier and requires no spacetime. Normal containment has three stability tiers. Parallelism and duration change by tier. Output, power consumption and matter-module count modifiers remain constant while ordinary containment holds. See the item tooltip, Jade or the controller for current parameters.

## Instability, collapse and recovery {#safety}

Restoring supply during containment halts decay at the current stability. Once unstable, the countdown continues despite resupply. A black hole collapser closes the field safely and resets supply cost. While unstable, the field increasingly swallows completed output. Natural collapse or removing the unstable field triggers the core lockout. Wait until it clears before initializing again. The Event Horizon Stabilization Matrix uses a [separate incident protocol](doc:gt_shanhai:guixu_auxiliary#matrix).

