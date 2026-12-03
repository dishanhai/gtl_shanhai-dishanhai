---
id: gt_shanhai:guixu_penrose_containment_field
title: "歸墟彭羅斯黑洞遏制場"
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

## 工程總覽 {#overview}

歸墟彭羅斯黑洞遏制場為主機提供受控旋轉視界。克爾時空工業映射用於局部固有時調變、能流補償和物質範式耦合。運行增益和限制以目前遏制狀態為準。

製造機構為寰宇聯合重工。技術授權由寰宇聯合集團·空想技術中心簽發。

:::uge:svg {src="/shared/blueprints/guixu_containment.svg" title="旋轉視界遏制結構"}
:::


## 初始化與檔位 {#operation}

:::gt_shanhai:structure-preview {machine="gt_shanhai:guixu_penrose_containment_field"}
:::

普通初始流量為 @value[guixu.supply_base] mB/s。檔位在穩定度 @value[guixu.first_threshold] 和 @value[guixu.second_threshold] 切換，普通峰值平行 ×@value[guixu.peak_parallel]。坍縮鎖定 @value[guixu.lock_seconds] 秒。

將成型遏制場接到[視界樞核](doc:gt_shanhai:guixu_vision_core)后，普通黑洞種子開啟遏制并消耗時空流體。供給累計會提高后續流量要求，短供按秒降低穩定度。超穩態種子固定在初檔，免時空流體消耗。普通遏制隨穩定度降低切換三檔，分別改變并行與耗時，增產、用電和物質模組數量加成在遏制期間保持。檔位、用量和最終主機增益可查看 Tooltip、Jade 或主機終端。

## 失穩、坍縮與恢復 {#safety}

遏制中恢復足額供應可停止衰減，已損失的穩定度保留。進入失穩后，補流體無法結束倒計時。使用黑洞坍縮器安全關閉，將穩定度和供給成本重置。繼續失穩會逐步增加吞噬產出的概率。自然坍縮或拆除失穩遏制場會觸發樞核鎖定及停機。等待鎖定解除后可再次初始化。事件視界穩定矩陣使用[獨立事故協議](doc:gt_shanhai:guixu_auxiliary#matrix)。

