# 摘星者技术应用与运行实验

研究「能源耦合」后，可以在该节点的「条件」页设置单路配方耗能预算或清除预算。所有者也可以运行 `/shanhai stellar_evolution <控制器坐标> energy_budget <EU>`，输入精确整数。输入 0 清除预算。

## 服务端结算

`StellarOperationalBudget` 以当前有效配方的单路总耗能计算预算可容纳的并行量。实际请求取理论并行、玩家上限和预算允许并行中的最小值。自动模式可以收缩批次，手动满批无法满足预算时等待。摘星者不会为该次开采预提新物资或能源，之前缓存中的产物仍可输送。已有能源缓存、输入、输出与星源储量仍按原有逻辑限制结算。

`StellarEvolutionRuntime.Configuration.request` 同时供真实开采和工作台准入预测使用。已配置预算会保留在站点。运行认证或来源科技失效时暂停该限制，条件恢复后重新生效。能力属于能源耦合，范围为此站点每次开采结算。默认值为 0，已有存档按原用量工作。

## 运行实验

每台主控同时执行一项实验。所有者在对应科研节点的「条件」页可以开始、暂停、恢复、取消并查看最新成功记录。指令入口是 `/shanhai stellar_evolution <控制器坐标> experiment start <协议>`，同级还有 `status`、`pause`、`resume` 和 `cancel`。已经完成的实验可以重新执行，旧结果在新结果成功时替换。

| 协议 | 来源科研 | 完成条件 |
| --- | --- | --- |
| `parallel` 并行负载 | `basic_parallel` | 成功结算两次全程观测批次，其中至少一批实际并行达到 2。 |
| `energy` 能源计量 | `energy_coupling` | 成功结算两次全程观测批次，记录正耗能及物品或流体产出。 |
| `throughput` 产出吞吐量 | `curvature_computing` | 成功结算三次全程观测批次，测量写入内部缓存的产出。 |
| `stability` 稳定运行 | `ring_synchronization` | 获得由实际成功结算确认的连续 160 个有效工作刻。 |

实验固定启动时的开采配方。切换到其他配方时等待，切回后从可完整观察的新批次继续。只统计从首次进度增长到结算均可观察的批次。单个世界刻内的多次推进只计作一个工作刻。批次中短暂停顿只中断连续工作时间，后续成功结算时仍登记真实产出和耗能。末次推进后的正常结算等待最多三刻。停机、区块卸载、结构失效和服务器重启会清除未结算观测与当前连续段。累计成功批次、历史最长连续工作时间与已完成报告保存在站点。实验利用原有开采的投入。报告中的物品和流体是写入开采内部缓存的产出，流体按 mB 独立计量。外部 AE2 出货量统计列入后续工作。

服务端将实验结果、达成的任务和实际批次写入同一结算检查点。新增的 `Experiments` 有独立存档版本，`EnergyBudget` 是可选的十进制字符串。工作台只有站点管理者能收到实验明细，并用实验控制版本拒绝过期的重复操作。

## 数据包关联

默认配置为四份实验各定义一项 `VALIDATION` 任务，不增加默认晋升或购买门槛。列表见[科研与任务关系](stellar-research-relationships.md)。数据包可把 `{"experiment":"energy"}` 作为独立条件或组合条件。严格模式下，给其他科技添加 `PREREQUISITE` 关联会使手动和自动购买都检查**执行站点**的完成报告。配置验证将实验的来源科研加入依赖图，禁止用某项实验阻塞它自己的解锁科研。任务历史和实验报告都从旧存档的空记录开始。

## 验证入口

- `StellarAppliedResearchTest` 覆盖大数预算、预测与满批拒绝、真正结算后的精确计量、暂停、跨间隔与存档恢复。
- `StellarEvolutionTest` 覆盖严格实验任务在本站校验、其他站点隔离、完成后的存档恢复及循环依赖拒绝。
- [隔离 Forge 验收脚本](../src/test/kubejs/stellar_applied_research_acceptance.js) 在 SHDT-TierRoundTrip 副本中用已启用的数据包覆盖 `data/gt_shanhai/recipes/stellar_deconstruction/stellar_harvest.json`，内容取自[短配方夹具](../src/test/kubejs/fixtures/stellar_applied_harvest.json)。预充 1,000,000 EU，初始预算设为 1 EU。真实主控先因预算拒绝两路满批，再结算两次单路配方。验收脚本比较内部 EU 余额。

## 验证结果

- 隔离输出目录执行 `build test --tests '*starlifter.*Test'`，23 个 JVM 测试类共 123 项通过，8 项摘星者 Rust 测试通过。工作树并行加入的归墟音效源码引用了当前 SH-Better-UI 开发包里没有的 `UiSoundThrottle`。隔离构建的初始化脚本仅让该文件的临时副本引用 GTSH 现有实现，工作树中的归墟源文件由原开发流程继续维护。
- Forge 47.4.16 通过指令验收。两路满批在 652 EU 的预算下等待，无结算也无 EU 扣除。切换到自动模式并恢复实验后成功结算两批，每批一路、652 EU。正常退出后读取存档，余额 998,696 EU，实验累计 48 个实际工作刻、最长连续 26 刻、6 件物品、16 mB 流体、26 SRP。实验完成与 `gt_shanhai:experiment/energy` 在同一世界刻写入。实测使用测试短配方，沿用正常机体、研究倍率、开采结算和存档事务。
- 默认演化配置的原有八个顶层字段与 Git 基线 `0e61a08d` 一致。三份语言资源的 28 个新增词条通过唯一键检查，关系图再生成检查和 Git 差异检查通过。工作台的鼠标操作、独服和多机压力基准列入后续验收。

涉及文件包括 `StellarExperimentBook.kt`、`StellarOperationalBudget.kt`、`StellarEvolutionRuntime.java`、`StellarEvolutionSavedData.java`、`StellarResearchTasks.java`、`StellarEvolutionCommands.java`、`StellarEvolutionProgress.java`、`StellarEvolutionTerminalData.java`、`StarLifterTerminalSync.java`、`StellarResearchWorkspace.kt`、默认演化数据包及三语词条。
