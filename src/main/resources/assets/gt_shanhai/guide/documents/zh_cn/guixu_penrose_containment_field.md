---
id: gt_shanhai:guixu_penrose_containment_field
title: "归墟彭罗斯黑洞遏制场"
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

## 工程总览 {#overview}

归墟彭罗斯黑洞遏制场为主机提供受控旋转视界。克尔时空工业映射用于局部固有时调制、能流补偿和物质范式耦合。运行增益和约束以当前遏制状态为准。

制造机构为寰宇联合重工。技术授权由寰宇联合集团·空想技术中心签发。

:::uge:svg {src="/shared/blueprints/guixu_containment.svg" title="旋转视界遏制结构"}
:::


## 初始化与档位 {#operation}

:::gt_shanhai:structure-preview {machine="gt_shanhai:guixu_penrose_containment_field"}
:::

普通初始流量为 @value[guixu.supply_base] mB/s。档位在稳定度 @value[guixu.first_threshold] 和 @value[guixu.second_threshold] 切换，普通峰值并行 ×@value[guixu.peak_parallel]。坍缩锁定 @value[guixu.lock_seconds] 秒。

将成型遏制场接到[视界枢核](doc:gt_shanhai:guixu_vision_core)后，普通黑洞种子开启遏制并消耗时空流体。供给累计会提高后续流量要求，短供按秒降低稳定度。超稳态种子固定在初档，免时空流体消耗。普通遏制随稳定度降低切换三档，分别改变并行与耗时，增产、用电和物质模块数量加成在遏制期间保持。档位、用量和最终主机增益可查看 Tooltip、Jade 或主机终端。

## 失稳、坍缩与恢复 {#safety}

遏制中恢复足额供应可停止衰减，已损失的稳定度保留。进入失稳后，补流体无法结束倒计时。使用黑洞坍缩器安全关闭，将稳定度和供给成本重置。继续失稳会逐步增加吞噬产出的概率。自然坍缩或拆除失稳遏制场会触发枢核锁定及停机。等待锁定解除后可再次初始化。事件视界稳定矩阵使用[独立事故协议](doc:gt_shanhai:guixu_auxiliary#matrix)。

