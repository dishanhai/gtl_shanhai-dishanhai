---
id: gt_shanhai:worldview_index
title: "Civilizational History and Worldlines"
subtitle: "Blue Star, the pursuit of light, and the origins of Universe United"
department: gt_shanhai:group
cover_type: archive
revision: R01
classification: public
archive: UUG-CIVILIZATION-INDEX
status: active
tags: ["Civilizational history","Worldlines","Blue Star","Universe United"]
aliases: ["Starfire","History archives","Blue Star Civilization"]
indexes:
  - {type: semantic, target: "gt_shanhai:worldview_index", anchor: overview, category: civilization, priority: 100}
---

:::ukn:archive-header
:::

# Civilizational History and Worldlines {#overview}

Explore the five worldlines of Blue Star Civilization and trace Bridge and Gate through Starfire and the Counteraction Era to the Universe United Group. The archive records each source, its worldline, and open questions.

[Worldline Map](doc:gt_shanhai:worldview_index#worldline_map) · [Positive and Negative Universe Topology](doc:gt_shanhai:worldview_index#cosmology_map)

## Cosmology and the Old Order {#cosmology}

- [Positive and Negative Universes](doc:gt_shanhai:worldview_cosmology#overview)
- [Council of Order and the Gatekeepers](doc:gt_shanhai:worldview_old_order#overview)

## Blue Star and the Five Endings {#worldlines}

- [Technological Eras](doc:gt_shanhai:worldview_technology_eras#overview)
- [Overview of the Five Endings](doc:gt_shanhai:worldview_worldlines#overview)
- [Great Rip](doc:gt_shanhai:worldview_great_rip#overview)
- [Genesis](doc:gt_shanhai:worldview_genesis#overview)
- [Great Recoil](doc:gt_shanhai:worldview_great_recoil#overview)
- [Bridge and Gate](doc:gt_shanhai:worldview_bridge_and_gate#overview)
- [Gate and Bridge](doc:gt_shanhai:worldview_gate_and_bridge#overview)

## Starfire and the Counteraction Era {#starfire}

- [Corrector Program](doc:gt_shanhai:worldview_correctors#overview)
- [Dawn's Account of Collapse Day](doc:gt_shanhai:worldview_dawn_statement#overview)
- [Starfire](doc:gt_shanhai:worldview_starfire#overview)
- [Hope Barrier](doc:gt_shanhai:worldview_hope_barrier#overview)
- [Counteraction Era](doc:gt_shanhai:worldview_counteraction_era#overview)
- [Pan-Civilizational Community of Shared Destiny](doc:gt_shanhai:worldview_commonwealth#overview)

## Group Archives {#group}

- [Founding of the Universe United Group](doc:gt_shanhai:worldview_union_origin#overview)
- [Supreme Charter](doc:gt_shanhai:worldview_charter#overview)
- [Declaration of Infinite Evolution](doc:gt_shanhai:worldview_infinite_evolution#overview)
- [Humanistic Declaration](doc:gt_shanhai:humanistic_declaration#preamble)
- [Core Civilizational Values](doc:gt_shanhai:civilization_values#overview)

## Historical Transmissions and Open Questions {#records}

- [Historical Transmissions](doc:gt_shanhai:worldview_transmissions#overview)
- [A Hypothesis for Continuity Between Cycles](doc:gt_shanhai:worldview_continuity_inference#overview)
- [Open Questions](doc:gt_shanhai:worldview_open_questions#overview)

## Worldline Map {#worldline-reading}

In the schematic, the gold route runs from Bridge and Gate into Starfire. Genesis and the Great Recoil each have separate records of the Pre-Fantasia Era. The dashed path shows the return to the starting point through the Time Reversal Protocol after the Great Rip.

Scroll to zoom and drag the background to pan. Press Ctrl+F to find a node, use the arrow keys to select a result, and press Enter to locate it. Use the document action for the selected node or double-click the node to open its archive. Press Esc to return.

:::uge:svg {src="/shared/blueprints/worldview/worldlines.svg" title="Branches and main worldline"}
:::

:::uge:flowchart {id="worldline_map" title="Worldline Map"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: voyage, label: "Blue Star Sets Out", type: start, position: {x: 30, y: 389}, reference: "doc:gt_shanhai:worldview_technology_eras#overview", details: {description: "Post-Miracle Era"}}
    - {id: great_rip, label: "Great Rip", type: annotation, position: {x: 335, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "Cosmic Counteraction fails"}}
    - {id: rollback, label: "Time Reversal Protocol", type: reference, position: {x: 680, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "Returns to the starting point"}}
    - {id: genesis, label: "Genesis", type: reference, position: {x: 335, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "Full symbiosis with allied civilizations"}}
    - {id: genesis_pre, label: "After Genesis", type: annotation, position: {x: 680, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "Pre-Fantasia Era"}}
    - {id: great_recoil, label: "Great Recoil", type: reference, position: {x: 335, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "Harvesting and concentrated superheavy elements"}}
    - {id: blue_star_collective, label: "Blue Star Collective", type: annotation, position: {x: 680, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "Pre-Fantasia Era in the Great Recoil worldline"}}
    - {id: bridge_and_gate, label: "Bridge and Gate", type: reference, position: {x: 335, y: 452}, reference: "doc:gt_shanhai:worldview_bridge_and_gate#overview", details: {description: "Full symbiosis and retreat to the Negative Universe"}}
    - {id: starfire, label: "Starfire", type: reference, position: {x: 680, y: 452}, reference: "doc:gt_shanhai:worldview_starfire#overview", details: {description: "Continues Bridge and Gate"}}
    - {id: hope_barrier, label: "Hope Barrier", type: reference, position: {x: 1015, y: 452}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "Historical engineering at the cosmic center"}}
    - {id: counteraction_era, label: "Counteraction Era", type: reference, position: {x: 1015, y: 596}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "Continues the Starfire worldline"}}
    - {id: community, label: "Pan-Civilizational Community of Shared Destiny", type: reference, position: {x: 1015, y: 740}, reference: "doc:gt_shanhai:worldview_commonwealth#overview", details: {description: "Sustained cooperation across civilizations"}}
    - {id: union, label: "Universe United Group", type: end, position: {x: 1015, y: 886}, reference: "doc:gt_shanhai:worldview_union_origin#overview", details: {description: "Original GTSH continuation"}}
    - {id: gate_and_bridge, label: "Gate and Bridge", type: reference, position: {x: 335, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "Harvesting and retreat to the Negative Universe"}}
    - {id: council_order, label: "Council of Order System", type: annotation, position: {x: 680, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "The Gate and Bridge worldline joins the old order"}}
  edges:
    - {from: voyage, to: great_rip, label: "Counteraction fails"}
    - {from: great_rip, to: rollback}
    - {from: rollback, to: voyage, label: "Return to start", relation: feedback, style: bezier}
    - {from: voyage, to: genesis, label: "Full symbiosis, conditions met"}
    - {from: genesis, to: genesis_pre}
    - {from: voyage, to: great_recoil, label: "Harvesting, resources sufficient"}
    - {from: great_recoil, to: blue_star_collective}
    - {from: voyage, to: bridge_and_gate, label: "Full symbiosis, conditions unmet"}
    - {from: bridge_and_gate, to: starfire, label: "Begins the Starfire worldline"}
    - {from: starfire, to: hope_barrier}
    - {from: hope_barrier, to: counteraction_era}
    - {from: counteraction_era, to: community}
    - {from: community, to: union, label: "Establishes a standing engineering body"}
    - {from: voyage, to: gate_and_bridge, label: "Retreat after harvesting"}
    - {from: gate_and_bridge, to: council_order, label: "Joins the old order"}
:::

## Positive and Negative Universe Topology {#cosmology-reading}

This diagram shows the fictional topology of the Positive and Negative Universes, their centers, the Bridge, and the Gate. Lines represent transit, constraints, or historical associations. Positions and distances are schematic.

:::uge:svg {src="/shared/blueprints/worldview/cosmology.svg" title="Conceptual diagram of transit between universes"}
:::

:::uge:flowchart {id="cosmology_map" title="Positive and Negative Universe Topology"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: positive, label: "Positive Universe", type: reference, position: {x: 30, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "Cyclical collapse and recovery"}}
    - {id: positive_center, label: "Center of the Positive Universe", type: reference, position: {x: 320, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "Bridge endpoint guarded by the Gatekeepers"}}
    - {id: gate, label: "Gate", type: reference, position: {x: 490, y: 83}, reference: "doc:gt_shanhai:worldview_cosmology#gate", details: {description: "Artificial restriction on transit"}}
    - {id: bridge, label: "Bridge", type: reference, position: {x: 620, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "Transit route between universes"}}
    - {id: negative_center, label: "Center of the Negative Universe", type: reference, position: {x: 910, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "Other endpoint of the Bridge"}}
    - {id: negative, label: "Negative Universe", type: reference, position: {x: 1200, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "Continuity across eras of the Positive Universe"}}
    - {id: gatekeeper, label: "Gatekeepers", type: reference, position: {x: 100, y: 83}, reference: "doc:gt_shanhai:worldview_old_order#overview", details: {description: "A civilization cultivated by the Council of Order"}}
    - {id: cycle, label: "Positive-Universe Cycle", type: annotation, position: {x: 30, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "Birth, evolution, collapse, and recovery"}}
    - {id: capacity, label: "Bridge Capacity", type: annotation, position: {x: 620, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "The Bridge cannot carry every civilization"}}
    - {id: continuity, label: "Survival Across Eras", type: annotation, position: {x: 1200, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "Successful migration allows knowledge to endure"}}
    - {id: counteraction, label: "Cosmic Counteraction", type: reference, position: {x: 320, y: 560}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "Engineering to alter natural conditions"}}
    - {id: hope_barrier, label: "Hope Barrier", type: reference, position: {x: 680, y: 560}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "Built at the cosmic center and committed to Counteraction"}}
  edges:
    - {from: positive, to: positive_center, bidirectional: true}
    - {from: positive_center, to: bridge, label: "Bridge entrance and exit", bidirectional: true}
    - {from: bridge, to: negative_center, label: "Bridge entrance and exit", bidirectional: true}
    - {from: negative_center, to: negative, bidirectional: true}
    - {from: gate, to: bridge, label: "Controls transit"}
    - {from: gatekeeper, to: gate, label: "Builds and guards"}
    - {from: bridge, to: capacity, label: "Limits total transit", relation: optional}
    - {from: positive, to: cycle, label: "Birth and recovery", relation: feedback}
    - {from: negative, to: continuity, label: "Continuity across eras"}
    - {from: positive_center, to: counteraction, label: "Area of intervention"}
    - {from: positive_center, to: hope_barrier, label: "Construction site"}
    - {from: hope_barrier, to: counteraction, label: "Committed to Counteraction"}
:::
