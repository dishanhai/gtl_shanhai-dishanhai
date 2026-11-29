# 科技树与工业成长

现有摘星者科技树保留 `STC-TECH-<id>`、`stage_*` 与 `fabrication_*` 等稳定 ID。现有 `evolution.json` 的研究点、科技前置、制造、连接与四级方块按原入口运行。文明级拓展以跨工段验收为主，早期节点可引用既有配置和成就。以下 ID 为规划数据键。

```mermaid
flowchart LR
    Physics[基础物理] --> Stellar[恒星工业与摘星]
    Stellar --> Deconstruction[恒星解构]
    Deconstruction --> Hypermatter[超物质]
    Stellar --> Energy[能源网与视界]
    Hypermatter --> Space[时空基准与域拓扑]
    Energy --> Conservation[超域守恒]
    Deconstruction --> Information[信息与独立存档]
    Space --> Causality[因果稳定]
    Space --> TUT[超宇宙统一理论]
    Conservation --> TUT
    Causality --> TUT
    TUT --> UCI[常数浸入]
    Information --> UCI
    UCI --> Laws[规律工程]
    UCI --> Continuity[文明连续性]
    Laws --> Genesis[独立宇宙构建]
    Continuity --> Genesis
    Genesis --> FRT[空想具象化]
    Causality --> FRT
    FRT --> Frontier[无限时代探索]
```

| 编号后缀 | 节点 / 支路 | 前置 | 条件、产出与限制 |
| --- | --- | --- | --- |
| `01` | 基础物理 `physical_baseline` | — | 校准物质、功率和参照钟。提供测量基准。 |
| `02` | 恒星工业 `stellar_industry` | `01` | Tier I 成型与稳定供能。提供恒星工业准入。 |
| `03` | 摘星工程 `stellar_harvesting` | `02` | 真实开采、SRP 记录及可读储量。开启星源测量。 |
| `04` | 恒星解构 `stellar_deconstruction` | `03` | 正常 GT 配方结算并核验输入、成品与余料。提供超物质原料。 |
| `05` | 恒星网 `stellar_grid` | `03` | 输运、缓冲和备用功率测试。提供稳定能源调度。 |
| `06` | 超物质制造 `hypermatter_fabrication` | `04` | Tier II、特殊材料、稳相持续验证。得到可检定高阶材料。 |
| `07` | 视界工程 `horizon_engineering` | `05`、`06` | 完成视界矩阵、校准镜像域流量。仅允许审定边界内转换。 |
| `08` | 超域守恒 `transdomain_conservation` | `07` | 扣账、交付和断链恢复可经独立对照重放。提供跨域账本规则。 |
| `09` | 时空参考 `spacetime_reference` | `06` | 至少两个独立参照钟和空间锚。开放折叠与通道试验。 |
| `10` | 超宇宙拓扑 `transuniversal_topology` | `09` | 证明连接、嵌套和隔离边界。提供跨域路径模型。 |
| `11` | 信息存档 `independent_archive` | `04` | 两处可校验档案及恢复记录。提供独立锚点前的数据来源。 |
| `12` | 因果稳定 `causal_stability` | `09`、`10` | Tier III、`UU-P05` 许可和停机隔离试验。限定因果织构范围。 |
| `13` | TUT 关键验证 `unified_theory` | `08`、`10`、`12` | 两个异质规律域复验映射和残差。为前期规律工程提供证据。 |
| `14` | 寰宇锚点 `law_anchor` | `13` | `UU-P04` 许可，消耗特殊材料和持续维护电力。建立稳定实验域。 |
| `15` | 常数浸入 `constant_immersion` | `11`、`14` | 断开物质源后由独立测站恢复，记录版本和复验摘要。 |
| `16` | 规律工程 `law_engineering` | `12`、`15` | Tier IV、受控范围内干涉及回退演习。开放常数编织。 |
| `17` | 文明连续性 `continuity` | `11`、`15` | `UU-P01`、`UU-P07`，做数据、意识与共同治理三类独立恢复。 |
| `18` | 独立宇宙构建 `genesis` | `10`、`16`、`17` | `UU-P06`，验收封闭、长期维护和迁移预案。开放创世纪工程。 |
| `19` | 空想具象化 `fantasia_realization` | `12`、`18` | `UU-PΩ`，全部工程证据有效并通过具象化八步验收。提供限定模型内的可部署工程。 |
| `20` | 无限时代探索 `infinity_research` | `19` | 只开放可复验观测和未知档案。结论保持开放。 |

文明研究编号用 `UU-TECH-` 加上编号后缀。现有 `stage_*` 仅供摘星者运行阶段。点数、前置、Tier、工程建成、理论进度、材料、协议与特定事件分别为条件，条件满足情况由服务端给出。一次验收可给资料、部件许可、结构稳定区间或新的工程能力。普通数值加成由现有配置和结算落实。

科技树从摘星者「恒星」页进入。画布展示并行支路和证据汇聚，详情同时显示档案编号、技术分类、时代、理论描述、研究进度、已满足及未满足项、后续技术、设备、真实计算加成和限制。搜索按当前语言、稳定 ID 和档案编号索引。未知技术可显示可公开的轮廓和已知前置。节点拖动时维持屏幕锚点，Esc 退出当前操作。运行阶段回落时保留永久研究，失去运行准入的能力转为等待设备条件。
