# 摘星者预设科研与任务关系

由 `src/build/python/gen_stellar_research_report.py` 从默认演化配置生成。

- 67 项科技，含 8 项可重复研究。
- 一次性科研合计 35,100,000,110,115,120,100,352,581,781,645 SRP，14 次晋升合计 1,000,001,001,001,001,001,007,586,111,100 SRP。

## 科研依赖图

箭头从前置条件指向受它控制的科技或晋升阶段。

```mermaid
flowchart LR
    S0["T0"]
    S1["T1"]
    S0 --> S1
    R_stage_1 --> S1
    S2["T2"]
    S1 --> S2
    R_stage_2 --> S2
    S3["T3"]
    S2 --> S3
    R_stage_3 --> S3
    S4["T4"]
    S3 --> S4
    R_fabrication_2 --> S4
    S5["T5"]
    S4 --> S5
    R_stage_5 --> S5
    S6["T6"]
    S5 --> S6
    R_stage_6 --> S6
    S7["T7"]
    S6 --> S7
    R_stage_7 --> S7
    S8["T8"]
    S7 --> S8
    R_fabrication_3 --> S8
    S9["T9"]
    S8 --> S9
    R_stage_9 --> S9
    S10["T10"]
    S9 --> S10
    R_stage_10 --> S10
    S11["T11"]
    S10 --> S11
    R_stage_11 --> S11
    S12["T12"]
    S11 --> S12
    R_fabrication_4 --> S12
    S13["T13"]
    S12 --> S13
    R_stage_13 --> S13
    S14["Ω"]
    S13 --> S14
    R_stage_14 --> S14
    R_stage_1["stage_1"]
    S0 --> R_stage_1
    R_stage_2["stage_2"]
    S1 --> R_stage_2
    R_stage_1 --> R_stage_2
    R_stage_3["stage_3"]
    S2 --> R_stage_3
    R_stage_2 --> R_stage_3
    R_plasma_recovery --> R_stage_3
    R_matter_compression --> R_stage_3
    R_gravity_balance --> R_stage_3
    R_deep_prospecting --> R_stage_3
    R_fabrication_2["fabrication_2"]
    S3 --> R_fabrication_2
    R_stage_3 --> R_fabrication_2
    R_stage_5["stage_5"]
    S4 --> R_stage_5
    R_fabrication_2 --> R_stage_5
    R_stage_6["stage_6"]
    S5 --> R_stage_6
    R_stage_5 --> R_stage_6
    R_stage_7["stage_7"]
    S6 --> R_stage_7
    R_stage_6 --> R_stage_7
    R_fabrication_3["fabrication_3"]
    S7 --> R_fabrication_3
    R_stage_7 --> R_fabrication_3
    R_stage_9["stage_9"]
    S8 --> R_stage_9
    R_fabrication_3 --> R_stage_9
    R_stage_10["stage_10"]
    S9 --> R_stage_10
    R_stage_9 --> R_stage_10
    R_stage_11["stage_11"]
    S10 --> R_stage_11
    R_stage_10 --> R_stage_11
    R_fabrication_4["fabrication_4"]
    S11 --> R_fabrication_4
    R_stage_11 --> R_fabrication_4
    R_stage_13["stage_13"]
    S12 --> R_stage_13
    R_fabrication_4 --> R_stage_13
    R_stage_14["stage_14"]
    S13 --> R_stage_14
    R_stage_13 --> R_stage_14
    R_basic_parallel["basic_parallel"]
    S0 --> R_basic_parallel
    R_stellar_core_matrix["stellar_core_matrix"]
    S1 --> R_stellar_core_matrix
    R_basic_parallel --> R_stellar_core_matrix
    R_multi_ring_network["multi_ring_network"]
    S3 --> R_multi_ring_network
    R_stellar_core_matrix --> R_multi_ring_network
    R_cluster_computing["cluster_computing"]
    S5 --> R_cluster_computing
    R_multi_ring_network --> R_cluster_computing
    R_gravitational_parallel["gravitational_parallel"]
    S7 --> R_gravitational_parallel
    R_cluster_computing --> R_gravitational_parallel
    R_spacetime_folding["spacetime_folding"]
    S8 --> R_spacetime_folding
    R_gravitational_parallel --> R_spacetime_folding
    R_hyperdimensional_engine["hyperdimensional_engine"]
    S10 --> R_hyperdimensional_engine
    R_spacetime_folding --> R_hyperdimensional_engine
    R_causal_parallel["causal_parallel"]
    S12 --> R_causal_parallel
    R_hyperdimensional_engine --> R_causal_parallel
    R_singularity_engineering["singularity_engineering"]
    S14 --> R_singularity_engineering
    R_causal_parallel --> R_singularity_engineering
    R_energy_coupling["energy_coupling"]
    S0 --> R_energy_coupling
    R_plasma_recovery["plasma_recovery"]
    S2 --> R_plasma_recovery
    R_energy_coupling --> R_plasma_recovery
    R_ring_energy_cycle["ring_energy_cycle"]
    S5 --> R_ring_energy_cycle
    R_plasma_recovery --> R_ring_energy_cycle
    R_dense_energy_transfer["dense_energy_transfer"]
    S8 --> R_dense_energy_transfer
    R_ring_energy_cycle --> R_dense_energy_transfer
    R_vacuum_optimization["vacuum_optimization"]
    S11 --> R_vacuum_optimization
    R_dense_energy_transfer --> R_vacuum_optimization
    R_universal_energy_network["universal_energy_network"]
    S14 --> R_universal_energy_network
    R_vacuum_optimization --> R_universal_energy_network
    R_stellar_extraction["stellar_extraction"]
    S0 --> R_stellar_extraction
    R_matter_compression["matter_compression"]
    S2 --> R_matter_compression
    R_stellar_extraction --> R_matter_compression
    R_plasma_separation["plasma_separation"]
    S5 --> R_plasma_separation
    R_matter_compression --> R_plasma_separation
    R_core_deconstruction["core_deconstruction"]
    S8 --> R_core_deconstruction
    R_plasma_separation --> R_core_deconstruction
    R_rare_extraction["rare_extraction"]
    S11 --> R_rare_extraction
    R_core_deconstruction --> R_rare_extraction
    R_higher_dimensional_mining["higher_dimensional_mining"]
    S14 --> R_higher_dimensional_mining
    R_rare_extraction --> R_higher_dimensional_mining
    R_spectral_analysis["spectral_analysis"]
    S0 --> R_spectral_analysis
    R_stellar_data["stellar_data"]
    S3 --> R_stellar_data
    R_spectral_analysis --> R_stellar_data
    R_advanced_research["advanced_research"]
    S7 --> R_advanced_research
    R_stellar_data --> R_advanced_research
    R_research_amplification["research_amplification"]
    S10 --> R_research_amplification
    R_advanced_research --> R_research_amplification
    R_information_sharing["information_sharing"]
    S14 --> R_information_sharing
    R_research_amplification --> R_information_sharing
    R_curvature_computing["curvature_computing"]
    S0 --> R_curvature_computing
    R_folded_transport["folded_transport"]
    S3 --> R_folded_transport
    R_curvature_computing --> R_folded_transport
    R_space_compression["space_compression"]
    S7 --> R_space_compression
    R_folded_transport --> R_space_compression
    R_higher_dimensional_matrix["higher_dimensional_matrix"]
    S10 --> R_higher_dimensional_matrix
    R_space_compression --> R_higher_dimensional_matrix
    R_matter_network["matter_network"]
    S14 --> R_matter_network
    R_higher_dimensional_matrix --> R_matter_network
    R_ring_synchronization["ring_synchronization"]
    S0 --> R_ring_synchronization
    R_gravity_balance["gravity_balance"]
    S2 --> R_gravity_balance
    R_ring_synchronization --> R_gravity_balance
    R_load_stability["load_stability"]
    S5 --> R_load_stability
    R_gravity_balance --> R_load_stability
    R_ring_resonance["ring_resonance"]
    S8 --> R_ring_resonance
    R_load_stability --> R_ring_resonance
    R_singularity_stability["singularity_stability"]
    S11 --> R_singularity_stability
    R_ring_resonance --> R_singularity_stability
    R_causal_coordination["causal_coordination"]
    S14 --> R_causal_coordination
    R_singularity_stability --> R_causal_coordination
    R_reserve_prospecting["reserve_prospecting"]
    S0 --> R_reserve_prospecting
    R_deep_prospecting["deep_prospecting"]
    S2 --> R_deep_prospecting
    R_reserve_prospecting --> R_deep_prospecting
    R_loss_control["loss_control"]
    S4 --> R_loss_control
    R_deep_prospecting --> R_loss_control
    R_stellar_core_extraction["stellar_core_extraction"]
    S6 --> R_stellar_core_extraction
    R_loss_control --> R_stellar_core_extraction
    R_deep_space_survey["deep_space_survey"]
    S8 --> R_deep_space_survey
    R_stellar_core_extraction --> R_deep_space_survey
    R_multi_star_network["multi_star_network"]
    S10 --> R_multi_star_network
    R_deep_space_survey --> R_multi_star_network
    R_stellar_reconstruction["stellar_reconstruction"]
    S12 --> R_stellar_reconstruction
    R_multi_star_network --> R_stellar_reconstruction
    R_artificial_stars["artificial_stars"]
    S14 --> R_artificial_stars
    R_stellar_reconstruction --> R_artificial_stars
    R_infinite_parallel["infinite_parallel"]
    S14 --> R_infinite_parallel
    R_singularity_engineering --> R_infinite_parallel
    R_infinite_research["infinite_research"]
    S14 --> R_infinite_research
    R_information_sharing --> R_infinite_research
    R_infinite_yield["infinite_yield"]
    S14 --> R_infinite_yield
    R_higher_dimensional_mining --> R_infinite_yield
    R_infinite_energy["infinite_energy"]
    S14 --> R_infinite_energy
    R_universal_energy_network --> R_infinite_energy
    R_infinite_transfer["infinite_transfer"]
    S14 --> R_infinite_transfer
    R_matter_network --> R_infinite_transfer
    R_infinite_folding["infinite_folding"]
    S14 --> R_infinite_folding
    R_matter_network --> R_infinite_folding
    R_infinite_synergy["infinite_synergy"]
    S14 --> R_infinite_synergy
    R_causal_coordination --> R_infinite_synergy
    R_infinite_network["infinite_network"]
    S14 --> R_infinite_network
    R_artificial_stars --> R_infinite_network
```

## 科研与默认里程碑

| 科技 ID | 阶段 | 基础 SRP | 费用增长因子 | 里程碑 |
| --- | --- | ---: | ---: | --- |
| `stage_1` | T0 | 10 | — | `gt_shanhai:research/stage_1` |
| `stage_2` | T1 | 100 | — | `gt_shanhai:research/stage_2` |
| `stage_3` | T2 | 1,000 | — | `gt_shanhai:research/stage_3` |
| `fabrication_2` | T3 | 10,000 | — | `gt_shanhai:research/fabrication_2` |
| `stage_5` | T4 | 100,000 | — | `gt_shanhai:research/stage_5` |
| `stage_6` | T5 | 1,000,000 | — | `gt_shanhai:research/stage_6` |
| `stage_7` | T6 | 10,000,000 | — | `gt_shanhai:research/stage_7` |
| `fabrication_3` | T7 | 1,000,000,000 | — | `gt_shanhai:research/fabrication_3` |
| `stage_9` | T8 | 100,000,000,000 | — | `gt_shanhai:research/stage_9` |
| `stage_10` | T9 | 100,000,000,000,000 | — | `gt_shanhai:research/stage_10` |
| `stage_11` | T10 | 100,000,000,000,000,000 | — | `gt_shanhai:research/stage_11` |
| `fabrication_4` | T11 | 100,000,000,000,000,000,000 | — | `gt_shanhai:research/fabrication_4` |
| `stage_13` | T12 | 100,000,000,000,000,000,000,000 | — | `gt_shanhai:research/stage_13` |
| `stage_14` | T13 | 100,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/stage_14` |
| `basic_parallel` | T0 | 5 | — | `gt_shanhai:research/basic_parallel` |
| `stellar_core_matrix` | T1 | 500 | — | `gt_shanhai:research/stellar_core_matrix` |
| `multi_ring_network` | T3 | 50,000 | — | `gt_shanhai:research/multi_ring_network` |
| `cluster_computing` | T5 | 5,000,000 | — | `gt_shanhai:research/cluster_computing` |
| `gravitational_parallel` | T7 | 500,000,000 | — | `gt_shanhai:research/gravitational_parallel` |
| `spacetime_folding` | T8 | 50,000,000,000 | — | `gt_shanhai:research/spacetime_folding` |
| `hyperdimensional_engine` | T10 | 5,000,000,000,000,000 | — | `gt_shanhai:research/hyperdimensional_engine` |
| `causal_parallel` | T12 | 5,000,000,000,000,000,000,000 | — | `gt_shanhai:research/causal_parallel` |
| `singularity_engineering` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/singularity_engineering` |
| `energy_coupling` | T0 | 5 | — | `gt_shanhai:research/energy_coupling` |
| `plasma_recovery` | T2 | 5,000 | — | `gt_shanhai:research/plasma_recovery` |
| `ring_energy_cycle` | T5 | 5,000,000 | — | `gt_shanhai:research/ring_energy_cycle` |
| `dense_energy_transfer` | T8 | 50,000,000,000 | — | `gt_shanhai:research/dense_energy_transfer` |
| `vacuum_optimization` | T11 | 5,000,000,000,000,000,000 | — | `gt_shanhai:research/vacuum_optimization` |
| `universal_energy_network` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/universal_energy_network` |
| `stellar_extraction` | T0 | 5 | — | `gt_shanhai:research/stellar_extraction` |
| `matter_compression` | T2 | 5,000 | — | `gt_shanhai:research/matter_compression` |
| `plasma_separation` | T5 | 5,000,000 | — | `gt_shanhai:research/plasma_separation` |
| `core_deconstruction` | T8 | 50,000,000,000 | — | `gt_shanhai:research/core_deconstruction` |
| `rare_extraction` | T11 | 5,000,000,000,000,000,000 | — | `gt_shanhai:research/rare_extraction` |
| `higher_dimensional_mining` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/higher_dimensional_mining` |
| `spectral_analysis` | T0 | 5 | — | `gt_shanhai:research/spectral_analysis` |
| `stellar_data` | T3 | 50,000 | — | `gt_shanhai:research/stellar_data` |
| `advanced_research` | T7 | 500,000,000 | — | `gt_shanhai:research/advanced_research` |
| `research_amplification` | T10 | 5,000,000,000,000,000 | — | `gt_shanhai:research/research_amplification` |
| `information_sharing` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/information_sharing` |
| `curvature_computing` | T0 | 5 | — | `gt_shanhai:research/curvature_computing` |
| `folded_transport` | T3 | 50,000 | — | `gt_shanhai:research/folded_transport` |
| `space_compression` | T7 | 500,000,000 | — | `gt_shanhai:research/space_compression` |
| `higher_dimensional_matrix` | T10 | 5,000,000,000,000,000 | — | `gt_shanhai:research/higher_dimensional_matrix` |
| `matter_network` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/matter_network` |
| `ring_synchronization` | T0 | 5 | — | `gt_shanhai:research/ring_synchronization` |
| `gravity_balance` | T2 | 5,000 | — | `gt_shanhai:research/gravity_balance` |
| `load_stability` | T5 | 5,000,000 | — | `gt_shanhai:research/load_stability` |
| `ring_resonance` | T8 | 50,000,000,000 | — | `gt_shanhai:research/ring_resonance` |
| `singularity_stability` | T11 | 5,000,000,000,000,000,000 | — | `gt_shanhai:research/singularity_stability` |
| `causal_coordination` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/causal_coordination` |
| `reserve_prospecting` | T0 | 5 | — | `gt_shanhai:research/reserve_prospecting` |
| `deep_prospecting` | T2 | 5,000 | — | `gt_shanhai:research/deep_prospecting` |
| `loss_control` | T4 | 500,000 | — | `gt_shanhai:research/loss_control` |
| `stellar_core_extraction` | T6 | 50,000,000 | — | `gt_shanhai:research/stellar_core_extraction` |
| `deep_space_survey` | T8 | 50,000,000,000 | — | `gt_shanhai:research/deep_space_survey` |
| `multi_star_network` | T10 | 5,000,000,000,000,000 | — | `gt_shanhai:research/multi_star_network` |
| `stellar_reconstruction` | T12 | 5,000,000,000,000,000,000,000 | — | `gt_shanhai:research/stellar_reconstruction` |
| `artificial_stars` | Ω | 5,000,000,000,000,000,000,000,000,000,000 | — | `gt_shanhai:research/artificial_stars` |
| `infinite_parallel` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_parallel` |
| `infinite_research` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_research` |
| `infinite_yield` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_yield` |
| `infinite_energy` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_energy` |
| `infinite_transfer` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_transfer` |
| `infinite_folding` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_folding` |
| `infinite_synergy` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_synergy` |
| `infinite_network` | Ω | 1,000,000,000,000,000,000,000,000,000,000 | 2 | `gt_shanhai:research/infinite_network` |

## 晋升任务

| 目标 | 关联科技 | 晋升里程碑（MILESTONE） | 结构认证（PARALLEL） |
| --- | --- | --- | --- |
| T1 | `stage_1` | `gt_shanhai:promotion/1` | `gt_shanhai:certification/1` |
| T2 | `stage_2` | `gt_shanhai:promotion/2` | `gt_shanhai:certification/2` |
| T3 | `stage_3` | `gt_shanhai:promotion/3` | `gt_shanhai:certification/3` |
| T4 | `fabrication_2` | `gt_shanhai:promotion/4` | `gt_shanhai:certification/4` |
| T5 | `stage_5` | `gt_shanhai:promotion/5` | `gt_shanhai:certification/5` |
| T6 | `stage_6` | `gt_shanhai:promotion/6` | `gt_shanhai:certification/6` |
| T7 | `stage_7` | `gt_shanhai:promotion/7` | `gt_shanhai:certification/7` |
| T8 | `fabrication_3` | `gt_shanhai:promotion/8` | `gt_shanhai:certification/8` |
| T9 | `stage_9` | `gt_shanhai:promotion/9` | `gt_shanhai:certification/9` |
| T10 | `stage_10` | `gt_shanhai:promotion/10` | `gt_shanhai:certification/10` |
| T11 | `stage_11` | `gt_shanhai:promotion/11` | `gt_shanhai:certification/11` |
| T12 | `fabrication_4` | `gt_shanhai:promotion/12` | `gt_shanhai:certification/12` |
| T13 | `stage_13` | `gt_shanhai:promotion/13` | `gt_shanhai:certification/13` |
| Ω | `stage_14` | `gt_shanhai:promotion/14` | `gt_shanhai:certification/14` |

## 任务关联图

科研里程碑和晋升任务按上表应用相同的关联规则。以下展开数据配置中的任务。

```mermaid
flowchart LR
    research["每项科研"] -->|MILESTONE| milestone["对应科研里程碑"]
    promotion["每项晋升前置科研"] -->|MILESTONE| promotion_task["对应晋升里程碑"]
    promotion -->|PARALLEL| certification["对应结构认证"]
    T0["gt_shanhai:network_research"]
    R_stellar_core_matrix["stellar_core_matrix"] -->|RECOMMENDED| T0
    R_multi_ring_network["multi_ring_network"] -->|VALIDATION| T0
    T1["gt_shanhai:ring_industry"]
    R_stage_3["stage_3"] -->|PARALLEL| T1
    R_fabrication_2["fabrication_2"] -->|VALIDATION| T1
    T0 -->|条件| T1
    T2["gt_shanhai:experiment/parallel"]
    R_basic_parallel["basic_parallel"] -->|VALIDATION| T2
    T3["gt_shanhai:experiment/energy"]
    R_energy_coupling["energy_coupling"] -->|VALIDATION| T3
    T4["gt_shanhai:experiment/throughput"]
    R_curvature_computing["curvature_computing"] -->|VALIDATION| T4
    T5["gt_shanhai:experiment/stability"]
    R_ring_synchronization["ring_synchronization"] -->|VALIDATION| T5
```

| 配置任务 | 条件 |
| --- | --- |
| `gt_shanhai:network_research` | `{"all_of": [{"research": "multi_ring_network"}, {"operating_stage": 3}]}` |
| `gt_shanhai:ring_industry` | `{"all_of": [{"task": "gt_shanhai:network_research"}, {"structure_stage": 4}]}` |
| `gt_shanhai:experiment/parallel` | `{"experiment": "parallel"}` |
| `gt_shanhai:experiment/energy` | `{"experiment": "energy"}` |
| `gt_shanhai:experiment/throughput` | `{"experiment": "throughput"}` |
| `gt_shanhai:experiment/stability` | `{"experiment": "stability"}` |
