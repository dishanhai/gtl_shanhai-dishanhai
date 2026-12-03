# 摘星者科技树 V2 开发与验证记录

## 源码和配置

| 入口 | 实际行为 |
| --- | --- |
| `StellarEvolutionConfig`、`StellarResearchTasks` | 在一次数据包准备阶段验证科技、晋升、任务条件和解锁依赖，再整体替换配置。科研 ID 沿用既有短 ID，任务采用命名空间 ID。 |
| `StellarEvolutionProgress`、`StellarEvolutionCommands` | 手动科研与自动科研使用同一套严格任务判定。自动科研可保留指定的精确 SRP。所有者通过原有命令权限校验。 |
| `StellarStructureTiers`、`StellarEvolutionRuntime`、`StellarModernizationProject` | 八类部件独立计算缺口。优先选当前等级更接近门槛的部件，分批执行逐级升级，逐步扣料并以既有的升级日志持久化。 |
| `StarLifterTerminalSync`、`StellarResearchWorkspace` | 从服务端读取任务和工程快照。「条件」页显示任务状态、工程进展、材料预算和工程控制。「历史」页显示已设置的自动科研保留量。 |

默认配置的原有八个顶层字段与 Git 基线 `0e61a08d` 逐值相同。15 个阶段、14 次晋升、67 项科研及其 59 项一次性和 8 项可重复研究、星源定义、费用、倍率、前置和原有数值格式均保留。六项配置任务和 95 项由原有科研、晋升和结构门槛生成的任务详见[关系图](stellar-research-relationships.md)。

## 既有运行机制

- 主控通过配方逻辑的服务端 tick 进入 `StellarEvolutionRuntime`。运行阶段来自已晋升阶段和当前结构认证，与科研阶段独立。任务和工程均读取现有结构快照。
- `StellarBatchLedger` 按真实开采批次结算星源储量、输入、输出、能源和 SRP。既有星源发现、连接上限、人工恒星和重构入口及结算规则继续生效。任务可读取累计 SRP、研究／结构状态和当前站点的完整实验结果。
- 旧版工作台已有图谱布局、实际收益对照、SRP 路线估算、结构诊断和 UKN 知识入口。新增条目复用其滚动、裁剪、按钮和服务端确认。严格任务的复杂依赖尚待纳入原路线估算。
- 项目已有面向 FTB Quests 的辅助类、KubeJS API、AE2 存储及知识中枢。后续适配需要单独约定归属、授权与外部重复事件的处理。

## 数据包

继续覆盖 `data/gt_shanhai/star_lifter/evolution.json`。服务器数据包以整份配置为单位覆盖。以下对象展示新增字段，合并至现有配置即可。

```json
{
  "strict_research_tasks": true,
  "research_tasks": {
    "pack:observatory": {
      "title": "pack.stellar.observatory",
      "condition": {
        "all_of": [
          {"research": "basic_parallel"},
          {"earned_srp": "125"}
        ]
      },
      "bindings": {"stellar_core_matrix": "PREREQUISITE"}
    }
  }
}
```

- `title` 是可选资源包翻译键。玩家未安装对应语言资源时，会看到任务 ID。
- 目标支持 `research`、`stage`、`operating_stage`、`structure_stage`、`earned_srp`、`spent_srp`、`task` 和 `experiment`。阶段使用数字 0–14。结构目标取对应阶段的八类实时认证门槛。积分目标可以使用十进制字符串。实验目标接受[运行实验协议](stellar-applied-research.md)。
- `all_of` 和 `any_of` 接受数组。`not` 接受单个条件。`at_least` 接受 `{"count": 2, "of": […]}`。`conditional` 使用依次包含条件、真分支和假分支的数组。单一表达式最多 64 项，最大嵌套深度为 8。
- `PREREQUISITE` 在严格模式下参与新增科研购买校验。`UNLOCK` 需要关联科技已完成。其余关系表达引导、验证或归档关系。`RECURRING` 与 `BONUS` 当前只提供标注，周期重置、奖励发放和外部事件接入待实现。
- 数据包可新增 128 项任务及 256 条绑定。科技仍使用原有 256 项配置上限。任务引用、科研前置、解锁及晋升边共同参与循环检查。组合表达式的每条引用都进入循环检查，确保运行期没有递归依赖。
- 已购科技及现有能力按原有科研和运行阶段规则生效。可重复研究的后续购买也会按当时的数据包校验。

## 存档与事务

原有演化存档兼容既有 Schema 1 和 2。可选的 `ResearchTasks` 和 `Modernization` 各自保存版本。没有这些字段的站点从空任务记录、无工程开始。`QueueReserve` 属于科研账户，缺省为 0。任务历史按站点 `GlobalPos` 记录。同维度同位置仍沿用原站点归属，新位置或新维度使用各自的站点。可从现有科研、实存累计 SRP、已晋升阶段和现有结构补判，记录首次观测满足的时刻。当前实现只有站点任务历史。

一台主控可保存一个现代化工程，包含目标阶段、覆盖率、可选部件类别、已执行步数和状态。每次从当前结构、研究和所有者物品栏重新计算下一批候选。提交前再次检查方块、区块及交互权限。材料不足、所需制造研究未解锁或所有者不在场时等待后续调度，已执行的方块与扣料通过原有升级日志一起保存。数据包改动工程的等级或覆盖率后，该工程等待玩家取消并按新门槛重新启动。

## 交付边界

新增的扩展入口是数据包字段。Java 与 Kotlin 类目前属于摘星者内部接口。公开 Java／Kotlin 注册 API、KubeJS 扩展示例、FTB Quests 双向同步、AE2 工程供料和 UKN 逐任务双向锚点仍待接入。既有 UKN 科研入口继续适用。

交付覆盖兼容审查、任务基础设施、旧节点关联、晋升工程、背包批量升级及自动科研保留量。后续接通的首项运行能力和四种实测协议见[技术应用与运行实验](stellar-applied-research.md)。实验扩展、其余八学科技术应用、跨学科节点、数字孪生扩展、终局项目、独服工程压力和客户端界面专项验收列入 [TODO](../TODO.md)。

使用 `python src/build/python/gen_stellar_research_report.py --check` 校验节点清单与关系图，去掉 `--check` 即可重新生成。

## 验证结果

- JDK 21、Gradle 8.8、Forge 1.20.1 / 47.4.16，在隔离输出目录运行完整构建及摘星者定向测试。22 个测试类共 118 项 JVM 测试通过，其中 24 项为演化测试。另有 8 项摘星者 Rust 测试通过。
- 正式包 `gt_shanhai-4.9.5.Alpha.4.jar` 与重新混淆输出的 SHA-256 一致。与 Git 基线比较默认配置，同时校验中英三份语言资源新增词条、生成的关系图和 Git 差异格式。
- 用正式包在隔离 Forge 单人存档实测 Ω 级主控的现代化指令。测试将主控设为Ⅲ级，给所有者一瓶龙息。暂停期间无消耗，恢复后只扣一瓶并升到Ⅳ级。客户端收到工程完成反馈。从磁盘读回工程状态 `COMPLETE`、执行次数 1、SRP 保留量 42 及 88 条历史任务记录。脚本见 [Forge 工程验收](../src/test/kubejs/stellar_modernization_acceptance.js)。
- 此轮未采集真实多人场景的 MSPT、GC、界面帧时间及同步数据量，暂无性能前后对照。
