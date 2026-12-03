# 恒星巨构工程实训中心

交互焦点、实操演示、独立考核和四级人文文案的新实现见[实训运行与人文重构](stellar-training-runtime-and-narrative-20261201.md)。

工程编号 UUHI-STC-SIM。控制终端的「工程实训」和首次打开科研工作台的欢迎页提供指导演练、继续实训、自由训练、专项和综合考核。课程档案、返回正式科技树与跳过入口对所有玩家开放。

## 源码与权限

| 位置 | 职责 |
| --- | --- |
| [StellarTrainingDesk](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt) | 实训工作台、交互反馈、知识中枢往返、模式和演示生命周期 |
| [StellarResearchWorkspace](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt) | 正式科技树和认证界面的共用入口。通过数据源处理状态与动作。 |
| [StellarTrainingSession](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSession.kt) | 虚拟研究账户、四层储量、并行、开采批次、结构扫描及认证记录 |
| [StellarTrainingStructure](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingStructure.kt) | 正式模板上的稀疏位置编辑、材料状态、撤销重做与增量等级计数 |
| [StellarTrainingViewport](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingViewport.kt) | 四环与固定结构的全部模板分区、剖面、方块射线拾取和结构差异 |
| [StellarTrainingCourse](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingCourse.kt) | 配置加载、场景可达性、事件匹配和考核评分 |
| [StellarTrainingArchive](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt) | 按玩家 UUID 写入客户端培训档案、版本化检查点与结业记录 |

虚拟会话从同一套演化规则建立研究状态，调用正式科研队列、并行评估、结算账本、认证条件及晋升判断。客户端可以编译同步的正式开采配方，缺少配方时由训练配方调用相同的科研速率和批处理规则。模拟物料来源与产出由会话持有。虚拟方块来自正式结构模板，保存的数据只包含相对坐标的变更。施工直接计算受影响位置的工程角色和等级计数，撤销及拆除可以恢复虚拟构件预算。

会话由客户端的实训界面驱动，只接收规则和配方数据。演示使用同一场景的临时副本，副本有独立的实例 UUID。正式科技树使用原来的设备状态及操作入口。结业档案记录培训成绩和提示使用情况。结业后可以从档案为当前设备登记下一阶段实践目标，正式工作台读取设备的运行阶段及有效结构认证来显示实践进度。

## 十章实操

| 章 | 通过条件 |
| --- | --- |
| 工程终端接入 | 终端加载和自检，查看恒星页，启动及停止设备 |
| 恒星开采 | 检查储量，结算开采批次，查看实测效率并停止 |
| 首次科研 | 搜索、检查科研节点和前置，提交队列并完成恒星核心矩阵研究 |
| 科技图谱 | 使用四种图谱视图，完成节点选择、缩放、拖动、筛选、搜索、收藏和依赖定位 |
| 并行工程 | 比较两个不同并行投入，完成开采批次及基础并行研究 |
| 星环建设 | 检查虚拟组件，替换并修复，再执行等级提升、撤销、重做和扫描 |
| 故障排查 | 打开诊断界面，扫描异常，实际修复并再次扫描确认 |
| 结构认证 | 查看并签发 T0 结构认证，处理预设结构变化，再扫描和认证 |
| 阶段晋升 | 修复结构，完成 T1 协议和目标阶段认证，提交晋升 |
| 综合工程实习 | 诊断、修复、复扫并完成 T1 协议，核验有效的 T1 认证，完成晋升、实际采集和安全停机后提交 |

实训引擎在启动时按事件类型建立索引。每次操作只检查同类型任务，核对事件的会话 UUID、目标、次数、不同参数要求和任务前置。需要重复操作的目标可以通过 `after` 指定先后关系，同一事件只在进入时已解锁的目标内匹配。指导模式根据前置提示当前目标，专项和自由模式允许直接选择章节。综合考核在提交时检查当前有效状态，并按课程配置对主动使用的提示扣分。

## 资源、版本及扩展

默认课程在 [assets/gt_shanhai/stellar_training/course.json](../src/main/resources/assets/gt_shanhai/stellar_training/course.json)。客户端资源包可加入 `assets/<namespace>/stellar_training/*.json`。按资源 ID 加载后，同 ID 定义可以扩展或替换默认场景和章节。配置存在引用错误时，资源加载日志标明原因，并尝试加载内置课程。

- `format` 是配置结构版本，当前为 1。`version` 是课程版本。替换已有目标语义时提高课程版本。
- 场景声明 `initialStage`、`targetStage`、`tier`、`seed`、`faults`、`faultTypes`、`points`、`reserve`、`technologies`、`parallelLimit`、`materials` 及 `certifications`。点数和储量使用十进制字符串，固定种子使故障位置可复现。
- 课程声明 `scenario`、`prerequisites`、`knowledge`、`technology`、`certification`、`goals`、`demonstration`、`animation` 及 `hintPenalty`。目标可指定 `event`、`target`、`amount`、`after`、`distinct`、`anchor` 和 `hints`。具体可用事件以 `StellarTrainingEvent.Type` 为准。
- `allowed` 可限制会话的模拟业务操作。受限操作会产生 `FAILURE` 事件，目标是小写事件 ID，例如 `promoted`。配置 `failures` 可将指定事件标记为场景失败。`reset` 可以恢复场景初始状态或现有检查点。
- 启动场景时结合实际科技图谱验证科技、认证和晋升引用，并用正式规则检查有限储量内是否有可行的修复、科研和晋升路径。
- 档案位于实例配置目录的 `gt_shanhai/stellar-training/<UUID>.dat`。原子替换压缩 NBT，记录常用的课程结果、难度模式、提示计数和模拟检查点。在课程版本改变时保留历史通过记录，已失配的场景检查点从新课程重新开始。

在 KubeJS 客户端资源事件中使用相同配置格式。以下课程使用默认开采场景，并提供额外的实测收获目标。

```javascript
ClientEvents.highPriorityAssets(event => {
    event.add('kubejs:stellar_training/extra_harvest', {
        format: 1,
        version: 1,
        lessons: [{
            id: 'extra_harvest',
            chapter: 11,
            scenario: 'harvest',
            title: 'kubejs.training.extra_harvest.title',
            description: 'kubejs.training.extra_harvest.body',
            knowledge: 'process',
            goals: [{id: 'harvest', event: 'HARVEST', amount: 32, anchor: 'start_work'}]
        }]
    })
})
```

## 验证入口

- [StellarTrainingCourseTest](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingCourseTest.kt) 覆盖真实规则下的课程可达性、事件隔离、认证任务前置、不同并行投入、检查点迁移、独立玩家档案和两条考核路线。
- [StellarTrainingViewportTest](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingViewportTest.kt) 核对每个可编辑正式模板方块在四环和固定结构分区中恰好访问一次，并验证片区和方块选择恢复。
- [Forge 客户端夹具](../src/test/kubejs/stellar_training_center_client.js) 从真实控制终端打开工作台，覆盖欢迎页、自检、启动开采、独立专项场景、方块射线选择、结构修复、GUI 缩放、检查点恢复和正式科研账本隔离。夹具使用隔离的存档及玩家配置。

## 验证结果

- 离线 Forge 发行打包及 40 项定向 JVM 测试通过，其中课程测试 8 项、模拟领域测试 8 项、施工分区测试 2 项。资源检查确认三种语言各 176 个训练条目、十章的 UKN 锚点全部存在。
- Forge 发行包为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 为 `47DBCEA85A01260A962927208F804270FC165005D6C6F45AB554F3C5EFEF5830`。
- JDK 21 无头性能采样运行 100 个预热刻和 4,000 个计时活动刻，模拟共完成 820 个批次。计时段为 37.52 ms。该数据来自模拟逻辑，客户端帧时间需由游戏实例采样。
- 2026-12-01 07:19，Forge 47.4.16 隔离客户端用上述发行包完成 `STC-TRAINING` 夹具，20 条 PASS、0 条 FAIL。覆盖可选欢迎入口、终端自检、模拟开采启停、独立专项会话及固定结构片区切换。欢迎截图确认四环展开。玩家通过射线拾取替换 3 个故障位置，在 GUI 缩放 2 与 4 间切换后重新扫描。恢复检查点时保留同一会话和已修复结构，正式科技等级保持一致。客户端及集成服务端已退出。日志与欢迎页、施工、恢复三张截图位于 `tmp/stellar-terminal-display-qa`。

## 实现边界

施工索引遍历正式模板的物料位置，移动环体按原环号及扇区分组，进一步划成 8×8×8 方块片区，固定结构单独分组。工作台支持逐片区或每八个片区跳转，并可切到故障所在的精确剖面。整体模型沿用摘星者预览，施工视口只构建当前片区的可见方块面。自由训练和考核使用内置或资源包配置的场景，可达性检查给出一条有限资源内的基础工程路线。

档案保存在当前客户端实例。待验收范围包括专服双玩家隔离、全部课程逐一实机通关、正式设备实践、更多 GUI 缩放组合和大型结构长时帧时采样。当前课程演示和反馈复用科研工作台动效、认证 SVG 印章和按事件触发的音效。
