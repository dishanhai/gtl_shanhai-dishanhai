---
id: gt_shanhai:worldview_index
title: "文明歷史與世界線"
subtitle: "藍星文明、逐光紀元與寰宇聯合的起源"
department: gt_shanhai:group
cover_type: archive
revision: R01
classification: public
archive: UUG-CIVILIZATION-INDEX
status: active
tags: ["文明史","世界線","藍星文明","寰宇聯合"]
aliases: ["逐光","星火","文明檔案"]
indexes:
  - {type: semantic, target: "gt_shanhai:worldview_index", anchor: overview, category: civilization, priority: 100}
---

:::ukn:archive-header
:::

# 文明歷史與世界線 {#overview}

沿藍星文明的五條世界線回顧逐光紀元，並從《橋與門》追蹤到星火、對沖紀元和寰宇聯合集團。檔案索引保留來源類別、適用世界線與未解問題。

[世界線圖譜](doc:gt_shanhai:worldview_index#worldline_map) · [正反宇宙拓撲圖](doc:gt_shanhai:worldview_index#cosmology_map)

## 宇宙與舊秩序 {#cosmology}

- [正反宇宙結構](doc:gt_shanhai:worldview_cosmology#overview)
- [理世會與看門人](doc:gt_shanhai:worldview_old_order#overview)

## 藍星文明與五大結局 {#worldlines}

- [文明技術時代](doc:gt_shanhai:worldview_technology_eras#overview)
- [五大結局總覽](doc:gt_shanhai:worldview_worldlines#overview)
- [大撕裂](doc:gt_shanhai:worldview_great_rip#overview)
- [創世紀](doc:gt_shanhai:worldview_genesis#overview)
- [大反沖](doc:gt_shanhai:worldview_great_recoil#overview)
- [橋與門](doc:gt_shanhai:worldview_bridge_and_gate#overview)
- [門與橋](doc:gt_shanhai:worldview_gate_and_bridge#overview)

## 星火與對沖紀元 {#starfire}

- [訂正者計畫](doc:gt_shanhai:worldview_correctors#overview)
- [拂曉關於坍縮之日的陳述](doc:gt_shanhai:worldview_dawn_statement#overview)
- [逐光：星火](doc:gt_shanhai:worldview_starfire#overview)
- [希望壁壘](doc:gt_shanhai:worldview_hope_barrier#overview)
- [對沖紀元](doc:gt_shanhai:worldview_counteraction_era#overview)
- [泛文明命運共同體](doc:gt_shanhai:worldview_commonwealth#overview)

## 集團檔案 {#group}

- [寰宇聯合集團的誕生](doc:gt_shanhai:worldview_union_origin#overview)
- [集團最高憲章](doc:gt_shanhai:worldview_charter#overview)
- [無限演化宣言](doc:gt_shanhai:worldview_infinite_evolution#overview)
- [人文宣言](doc:gt_shanhai:humanistic_declaration#preamble)
- [文明核心價值觀](doc:gt_shanhai:civilization_values#overview)

## 歷史通訊與待研究事項 {#records}

- [歷史通訊檔案](doc:gt_shanhai:worldview_transmissions#overview)
- [跨紀元連續性假說](doc:gt_shanhai:worldview_continuity_inference#overview)
- [待研究事項](doc:gt_shanhai:worldview_open_questions#overview)

## 世界線圖譜 {#worldline-reading}

示意圖中的金色主線從《橋與門》延續至《逐光：星火》。創世紀與大反沖各有獨立的前空想時代紀錄。虛線標出大撕裂之後啟動時間回溯協議所形成的回環。

滾輪縮放，拖曳空白處平移。按 Ctrl+F 尋找節點，用方向鍵選擇結果並按 Enter 定位。選中節點後可使用圖譜的文件開啟控制項，也可點兩下節點開啟關聯檔案。按 Esc 返回檔案。

:::uge:svg {src="/shared/blueprints/worldview/worldlines.svg" title="逐光紀元的分支與主線"}
:::

:::uge:flowchart {id="worldline_map" title="世界線圖譜"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: voyage, label: "藍星文明啟航", type: start, position: {x: 30, y: 389}, reference: "doc:gt_shanhai:worldview_technology_eras#overview", details: {description: "後奇蹟時代"}}
    - {id: great_rip, label: "大撕裂", type: annotation, position: {x: 335, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "宇宙對沖失敗"}}
    - {id: rollback, label: "時間回溯協議", type: reference, position: {x: 680, y: 45}, reference: "doc:gt_shanhai:worldview_great_rip#overview", details: {description: "返回故事起點"}}
    - {id: genesis, label: "創世紀", type: reference, position: {x: 335, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "全共生，追隨文明協作"}}
    - {id: genesis_pre, label: "創世紀之後", type: annotation, position: {x: 680, y: 206}, reference: "doc:gt_shanhai:worldview_genesis#overview", details: {description: "前空想時代"}}
    - {id: great_recoil, label: "大反沖", type: reference, position: {x: 335, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "收割與超重元素集中"}}
    - {id: blue_star_collective, label: "藍星統合體", type: annotation, position: {x: 680, y: 324}, reference: "doc:gt_shanhai:worldview_great_recoil#overview", details: {description: "大反沖世界線的前空想時代"}}
    - {id: bridge_and_gate, label: "橋與門", type: reference, position: {x: 335, y: 452}, reference: "doc:gt_shanhai:worldview_bridge_and_gate#overview", details: {description: "全共生撤離至反宇宙"}}
    - {id: starfire, label: "逐光：星火", type: reference, position: {x: 680, y: 452}, reference: "doc:gt_shanhai:worldview_starfire#overview", details: {description: "歷史承接《橋與門》"}}
    - {id: hope_barrier, label: "希望壁壘", type: reference, position: {x: 1015, y: 452}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "宇宙中心的歷史工程"}}
    - {id: counteraction_era, label: "對沖紀元", type: reference, position: {x: 1015, y: 596}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "星火主世界線延伸"}}
    - {id: community, label: "泛文明命運共同體", type: reference, position: {x: 1015, y: 740}, reference: "doc:gt_shanhai:worldview_commonwealth#overview", details: {description: "跨文明持續協作"}}
    - {id: union, label: "寰宇聯合集團", type: end, position: {x: 1015, y: 886}, reference: "doc:gt_shanhai:worldview_union_origin#overview", details: {description: "GTSH 原創延伸"}}
    - {id: gate_and_bridge, label: "門與橋", type: reference, position: {x: 335, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "收割撤離至反宇宙"}}
    - {id: council_order, label: "理世會體系", type: annotation, position: {x: 680, y: 725}, reference: "doc:gt_shanhai:worldview_gate_and_bridge#overview", details: {description: "《門與橋》路線的歸屬"}}
  edges:
    - {from: voyage, to: great_rip, label: "對沖失敗"}
    - {from: great_rip, to: rollback}
    - {from: rollback, to: voyage, label: "回到起點", relation: feedback, style: bezier}
    - {from: voyage, to: genesis, label: "全共生，完成關鍵條件"}
    - {from: genesis, to: genesis_pre}
    - {from: voyage, to: great_recoil, label: "收割，滿足資源條件"}
    - {from: great_recoil, to: blue_star_collective}
    - {from: voyage, to: bridge_and_gate, label: "全共生，關鍵條件不足"}
    - {from: bridge_and_gate, to: starfire, label: "進入星火主世界線"}
    - {from: starfire, to: hope_barrier}
    - {from: hope_barrier, to: counteraction_era}
    - {from: counteraction_era, to: community}
    - {from: community, to: union, label: "建立常設工程實體"}
    - {from: voyage, to: gate_and_bridge, label: "收割後撤離"}
    - {from: gate_and_bridge, to: council_order, label: "加入舊秩序"}
:::

## 正反宇宙拓撲圖 {#cosmology-reading}

這張虛構宇宙結構示意圖描繪正反宇宙、宇宙中心、橋與門之間的關係。連線表示通行、限制或歷史關聯，位置與距離僅用於圖譜閱讀。

:::uge:svg {src="/shared/blueprints/worldview/cosmology.svg" title="正反宇宙通行關係示意"}
:::

:::uge:flowchart {id="cosmology_map" title="正反宇宙拓撲圖"}
graph:
  schemaVersion: 1
  kind: archive
  layout: manual
  nodes:
    - {id: positive, label: "正宇宙", type: reference, position: {x: 30, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "週期性崩滅與恢復"}}
    - {id: positive_center, label: "正宇宙中心", type: reference, position: {x: 320, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "橋的一端，看門人據守區域"}}
    - {id: gate, label: "門", type: reference, position: {x: 490, y: 83}, reference: "doc:gt_shanhai:worldview_cosmology#gate", details: {description: "控制通行的人工設施"}}
    - {id: bridge, label: "橋", type: reference, position: {x: 620, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "正反宇宙之間的通行路徑"}}
    - {id: negative_center, label: "反宇宙中心", type: reference, position: {x: 910, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#center", details: {description: "橋的另一端"}}
    - {id: negative, label: "反宇宙", type: reference, position: {x: 1200, y: 235}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "跨正宇宙紀元的歷史連續性"}}
    - {id: gatekeeper, label: "看門人", type: reference, position: {x: 100, y: 83}, reference: "doc:gt_shanhai:worldview_old_order#overview", details: {description: "受理世會培養的文明"}}
    - {id: cycle, label: "正宇宙輪迴", type: annotation, position: {x: 30, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#positive", details: {description: "誕生、演化、崩滅與恢復"}}
    - {id: capacity, label: "橋的承載極限", type: annotation, position: {x: 620, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#bridge", details: {description: "橋無法承載所有文明遷移"}}
    - {id: continuity, label: "跨紀元存續", type: annotation, position: {x: 1200, y: 415}, reference: "doc:gt_shanhai:worldview_cosmology#negative", details: {description: "成功遷移使知識得以延續"}}
    - {id: counteraction, label: "宇宙對沖", type: reference, position: {x: 320, y: 560}, reference: "doc:gt_shanhai:worldview_counteraction_era#overview", details: {description: "干預自然條件的工程"}}
    - {id: hope_barrier, label: "希望壁壘", type: reference, position: {x: 680, y: 560}, reference: "doc:gt_shanhai:worldview_hope_barrier#overview", details: {description: "宇宙中心的建設與投入"}}
  edges:
    - {from: positive, to: positive_center, bidirectional: true}
    - {from: positive_center, to: bridge, label: "橋的入口與出口", bidirectional: true}
    - {from: bridge, to: negative_center, label: "橋的入口與出口", bidirectional: true}
    - {from: negative_center, to: negative, bidirectional: true}
    - {from: gate, to: bridge, label: "控制通行"}
    - {from: gatekeeper, to: gate, label: "建設並據守"}
    - {from: bridge, to: capacity, label: "限制跨越規模", relation: optional}
    - {from: positive, to: cycle, label: "誕生與恢復", relation: feedback}
    - {from: negative, to: continuity, label: "跨紀元延續"}
    - {from: positive_center, to: counteraction, label: "干預區域"}
    - {from: positive_center, to: hope_barrier, label: "建設區域"}
    - {from: hope_barrier, to: counteraction, label: "投入對沖"}
:::
