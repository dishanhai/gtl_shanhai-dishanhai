---
id: gt_shanhai:worldview_index
title: "文明历史与世界线"
subtitle: "蓝星文明、逐光纪元与寰宇联合的起源"
department: gt_shanhai:group
cover_type: archive
revision: R01
classification: public
archive: UUG-CIVILIZATION-INDEX
status: active
tags: ["文明史","世界线","蓝星文明","寰宇联合"]
aliases: ["逐光","星火","文明档案"]
indexes:
  - {type: semantic, target: "gt_shanhai:worldview_index", anchor: overview, category: civilization, priority: 100}
---

:::ukn:archive-header
:::

# 文明历史与世界线 {#overview}

沿蓝星文明的五条世界线回看逐光纪元，并从《桥与门》追踪到星火、对冲纪元和寰宇联合集团。档案索引保留来源类别、适用世界线与未解问题。

[世界线图谱](doc:gt_shanhai:worldview_index#worldline_map) · [正反宇宙拓扑图](doc:gt_shanhai:worldview_index#cosmology_map)

## 宇宙与旧秩序 {#cosmology}

- [正反宇宙结构](doc:gt_shanhai:worldview_cosmology#overview)
- [理世会与看门人](doc:gt_shanhai:worldview_old_order#overview)

## 蓝星文明与五大结局 {#worldlines}

- [文明技术时代](doc:gt_shanhai:worldview_technology_eras#overview)
- [五大结局综述](doc:gt_shanhai:worldview_worldlines#overview)
- [大撕裂](doc:gt_shanhai:worldview_great_rip#overview)
- [创世纪](doc:gt_shanhai:worldview_genesis#overview)
- [大反冲](doc:gt_shanhai:worldview_great_recoil#overview)
- [桥与门](doc:gt_shanhai:worldview_bridge_and_gate#overview)
- [门与桥](doc:gt_shanhai:worldview_gate_and_bridge#overview)

## 星火与对冲纪元 {#starfire}

- [订正者计划](doc:gt_shanhai:worldview_correctors#overview)
- [拂晓关于坍缩之日的陈述](doc:gt_shanhai:worldview_dawn_statement#overview)
- [逐光：星火](doc:gt_shanhai:worldview_starfire#overview)
- [希望壁垒](doc:gt_shanhai:worldview_hope_barrier#overview)
- [对冲纪元](doc:gt_shanhai:worldview_counteraction_era#overview)
- [泛文明命运共同体](doc:gt_shanhai:worldview_commonwealth#overview)

## 集团档案 {#group}

- [寰宇联合集团的诞生](doc:gt_shanhai:worldview_union_origin#overview)
- [集团最高宪章](doc:gt_shanhai:worldview_charter#overview)
- [无限演化宣言](doc:gt_shanhai:worldview_infinite_evolution#overview)
- [人文宣言](doc:gt_shanhai:humanistic_declaration#preamble)
- [文明核心价值观](doc:gt_shanhai:civilization_values#overview)

## 历史通信与待研究事项 {#records}

- [历史通信档案](doc:gt_shanhai:worldview_transmissions#overview)
- [跨纪元连续性假说](doc:gt_shanhai:worldview_continuity_inference#overview)
- [待研究事项](doc:gt_shanhai:worldview_open_questions#overview)

## 世界线图谱 {#worldline-reading}

示意图中的金色主线从《桥与门》延续至《逐光：星火》。创世纪与大反冲各有独立的前空想时代记录。虚线标出大撕裂之后启动时间回溯协议所形成的回环。

滚轮缩放，拖动空白处平移。按 Ctrl+F 查找节点，用方向键选择结果并按 Enter 定位。选中节点后可使用图谱的文档打开控件，也可双击节点打开关联档案。按 Esc 返回档案。

:::uge:svg {src="/shared/blueprints/worldview/worldlines.svg" title="逐光纪元的分支与主线"}
:::

:::uge:flowchart {id="worldline_map" title="世界线图谱"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: voyage, label: "蓝星文明启航", type: start, position: {x: 30, y: 389}, reference: "doc:gt_shanhai:worldview_technology_eras#overview", details: {description: "后奇迹时代"}}
    - {id: great_rip, label: "大撕裂", type: annotation, position: {x: 335, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "宇宙对冲失败"}}
    - {id: rollback, label: "时间回溯协议", type: reference, position: {x: 680, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "返回故事起点"}}
    - {id: genesis, label: "创世纪", type: reference, position: {x: 335, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "全共生，追随文明协作"}}
    - {id: genesis_pre, label: "创世纪之后", type: annotation, position: {x: 680, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "前空想时代"}}
    - {id: great_recoil, label: "大反冲", type: reference, position: {x: 335, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "收割与超重元素集中"}}
    - {id: blue_star_collective, label: "蓝星统合体", type: annotation, position: {x: 680, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "大反冲世界线的前空想时代"}}
    - {id: bridge_and_gate, label: "桥与门", type: reference, position: {x: 335, y: 452}, reference: "doc:gt_shanhai:worldview_bridge_and_gate#overview", details: {description: "全共生撤离至反宇宙"}}
    - {id: starfire, label: "逐光：星火", type: reference, position: {x: 680, y: 452}, reference: "doc:gt_shanhai:worldview_starfire#overview", details: {description: "历史承接《桥与门》"}}
    - {id: hope_barrier, label: "希望壁垒", type: reference, position: {x: 1015, y: 452}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "宇宙中心的历史工程"}}
    - {id: counteraction_era, label: "对冲纪元", type: reference, position: {x: 1015, y: 596}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "星火主世界线延伸"}}
    - {id: community, label: "泛文明命运共同体", type: reference, position: {x: 1015, y: 740}, reference: "doc:gt_shanhai:worldview_commonwealth#overview", details: {description: "跨文明持续协作"}}
    - {id: union, label: "寰宇联合集团", type: end, position: {x: 1015, y: 886}, reference: "doc:gt_shanhai:worldview_union_origin#overview", details: {description: "GTSH 原创延伸"}}
    - {id: gate_and_bridge, label: "门与桥", type: reference, position: {x: 335, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "收割撤离至反宇宙"}}
    - {id: council_order, label: "理世会体系", type: annotation, position: {x: 680, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "《门与桥》路线的归属"}}
  edges:
    - {from: voyage, to: great_rip, label: "对冲失败"}
    - {from: great_rip, to: rollback}
    - {from: rollback, to: voyage, label: "回到起点", relation: feedback, style: bezier}
    - {from: voyage, to: genesis, label: "全共生，完成关键条件"}
    - {from: genesis, to: genesis_pre}
    - {from: voyage, to: great_recoil, label: "收割，满足资源条件"}
    - {from: great_recoil, to: blue_star_collective}
    - {from: voyage, to: bridge_and_gate, label: "全共生，关键条件不足"}
    - {from: bridge_and_gate, to: starfire, label: "进入星火主世界线"}
    - {from: starfire, to: hope_barrier}
    - {from: hope_barrier, to: counteraction_era}
    - {from: counteraction_era, to: community}
    - {from: community, to: union, label: "建立常设工程实体"}
    - {from: voyage, to: gate_and_bridge, label: "收割后撤离"}
    - {from: gate_and_bridge, to: council_order, label: "加入旧秩序"}
:::

## 正反宇宙拓扑图 {#cosmology-reading}

这张虚构宇宙结构示意图描绘正反宇宙、宇宙中心、桥与门之间的关系。连线表示通行、限制或历史关联，位置与距离仅用于图谱阅读。

:::uge:svg {src="/shared/blueprints/worldview/cosmology.svg" title="正反宇宙通行关系示意"}
:::

:::uge:flowchart {id="cosmology_map" title="正反宇宙拓扑图"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: positive, label: "正宇宙", type: reference, position: {x: 30, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "周期性崩灭与恢复"}}
    - {id: positive_center, label: "正宇宙中心", type: reference, position: {x: 320, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "桥的一端，看门人据守区域"}}
    - {id: gate, label: "门", type: reference, position: {x: 490, y: 83}, reference: "doc:gt_shanhai:worldview_cosmology#gate", details: {description: "控制通行的人工设施"}}
    - {id: bridge, label: "桥", type: reference, position: {x: 620, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "正反宇宙之间的通行路径"}}
    - {id: negative_center, label: "反宇宙中心", type: reference, position: {x: 910, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "桥的另一端"}}
    - {id: negative, label: "反宇宙", type: reference, position: {x: 1200, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "跨正宇宙纪元的历史连续性"}}
    - {id: gatekeeper, label: "看门人", type: reference, position: {x: 100, y: 83}, reference: "doc:gt_shanhai:worldview_old_order#overview", details: {description: "受理世会培养的文明"}}
    - {id: cycle, label: "正宇宙轮回", type: annotation, position: {x: 30, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "诞生、演化、崩灭与恢复"}}
    - {id: capacity, label: "桥的承载极限", type: annotation, position: {x: 620, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "桥无法承载所有文明迁移"}}
    - {id: continuity, label: "跨纪元存续", type: annotation, position: {x: 1200, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "成功迁移使知识得以延续"}}
    - {id: counteraction, label: "宇宙对冲", type: reference, position: {x: 320, y: 560}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "干预自然条件的工程"}}
    - {id: hope_barrier, label: "希望壁垒", type: reference, position: {x: 680, y: 560}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "宇宙中心的建设与投入"}}
  edges:
    - {from: positive, to: positive_center, bidirectional: true}
    - {from: positive_center, to: bridge, label: "桥的入口与出口", bidirectional: true}
    - {from: bridge, to: negative_center, label: "桥的入口与出口", bidirectional: true}
    - {from: negative_center, to: negative, bidirectional: true}
    - {from: gate, to: bridge, label: "控制通行"}
    - {from: gatekeeper, to: gate, label: "建设并据守"}
    - {from: bridge, to: capacity, label: "限制跨越规模", relation: optional}
    - {from: positive, to: cycle, label: "诞生与恢复", relation: feedback}
    - {from: negative, to: continuity, label: "跨纪元延续"}
    - {from: positive_center, to: counteraction, label: "干预区域"}
    - {from: positive_center, to: hope_barrier, label: "建设区域"}
    - {from: hope_barrier, to: counteraction, label: "投入对冲"}
:::
