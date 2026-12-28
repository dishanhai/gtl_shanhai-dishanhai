# 弦环与轴流 · HV 矿石采选线

适用于 GTSH 5.0.1.Alpha.2、Forge 1.20.1。两台独立多方块共用 GTL 的配方表。按需建造和分流，任意一台均可单独运行。

| 设备 | 宽 × 高 × 深 | 含主控位置 | 基础并行上限 | 配方表 |
| --- | --- | ---: | ---: | --- |
| [弦环·碎片世界采集机](../src/main/resources/assets/gt_shanhai/ore_line/gantry_fragment_collector.nbt) | 13 × 12 × 9 | 451 格 | 4 | `gtceu:fragment_world_collection` |
| [轴流·集成矿石处理机](../src/main/resources/assets/gt_shanhai/ore_line/compact_ore_processor.nbt) | 13 × 8 × 9 | 497 格 | 16 | `gtceu:integrated_ore_processor` |

## 建造与接线

1. 在工作台合成[弦环主控](../src/main/resources/data/gt_shanhai/recipes/crafting_shaped/ore_line/gantry_fragment_collector.json)或[轴流主控](../src/main/resources/data/gt_shanhai/recipes/crafting_shaped/ore_line/compact_ore_processor.json)。弦环需要原有 ULV 碎片世界采集器，沿用整合包的获取条件。轴流需要 HV 研磨机、离心机和洗矿机。
2. 从正面看，主控在第 7 列、离地第 2 层，水平朝外。游戏内用主控查看结构投影。Builder MCP 蓝图使用 GT 方块，唯一的 HV 机械方块标记主控位置。投影施工时在此处放对应的山海主控。
3. 正背面底部中央各有两排、每排五格。扣除主控后，19 个洁净不锈钢机械方块位置可安装仓室，至少保留 9 个机壳。安装 1 个能源输入仓、至少 1 条物品输入总线和 1 条物品输出总线。开启维护时再安装 1 个维护仓。建议弦环接两条 HV 输出总线，给矿物、石料、粉和概率副产物留出空间。
4. 两台都可接流体输入仓，弦环另可接流体输出仓。按配方选择仓室。蓝图采用无框灯，常亮效果可选组装机电路 9 的反相灯。红石切换灯光不影响成型。

仅两台主控为新增方块。机身全部使用已有 GTCEu 方块。仓室限定为 GTCEu 物品总线、单格或四格或九格流体仓、普通或 4 A 或 16 A 能源输入仓和 GT 维护仓。有等级的仓室最高接受 UV。更高等级的仓室会阻止成型，安装 EV 至 UV 的能源仓也不会提高主控的 HV 功率上限。

## 试车

在 GTL 空岛模式中，向弦环输入总线放入主世界碎片，设置电路 2。将产出的粗针铁矿等粗矿分拣到轴流，石料、粉与其他副产物走旁路。轴流电路 1 可干选粗矿，电路 2、3 可依配方接入蒸馏水。以当前整合包 JEI 中的输入、产出及耗时为准。

两机分别供电，按输入电压与 HV 上限中较低者限制基础并行和标准非完美超频。单次采集可能产出多组不同的粗矿，建议设置缓冲库存并按需启停。并行上限不代表两机每秒产量相同。机器间需要外接物流。

## 实现与验收

- [注册和功率限制](../src/main/java/com/dishanhai/gt_shanhai/common/machine/oreline/OreLineMachines.java)由 `DShanhaiMachines.init()` 接入。单配方表使用 GT 电力多方块逻辑，按供电、输入和输出空间计算可用并行。
- [结构读取](../src/main/java/com/dishanhai/gt_shanhai/common/machine/oreline/OreLineStructure.java)使用随包的两份 Builder MCP 1.20.1 NBT。南侧是正面，纵向从顶到底。未放置方块的格子不参与匹配。修改蓝图后运行 [OreLineMachinesTest](../src/test/java/com/dishanhai/gt_shanhai/common/machine/oreline/OreLineMachinesTest.java) 校验主控、仓位、尺寸、材料数及功率边界。
- 基线为 `92f6349f`。两台设备均为新增，原版没有对应画面或文案。简中、繁中和英文语言资源新增名称、工艺、分流、并行与仓位提示，无既有文本替换和新世界观设定。
- 在共享工作区独立输出的 Forge 47.4.16 候选包中，`releaseJar` 与 `fullTest` 通过。JVM 5,661 项通过、30 项跳过，包含本次两个用例。三语指引检查 0 错误。
- 隔离验证使用 GTCEu 1.4.4、GTLCore 1.2.3.3-fix5、GTLAdditions 3.6.9Custom-fix1。客户端加载的 GTSH JAR SHA-256 为 `67ddf8ff7febdb327d8e43dfba8f5ef332e10a1fbab0a73cb660b5b3a1c062cc`。简中、1920 × 1080、GUI Scale 4。两台朝南，在集成服务器上由 GT 预览搭建，单主控未成型，完整结构成型。移除能源仓失效，UHV 仓不匹配，换 UV 后成型，换回 HV 后复原。
- JEI 检出两台主控及目标配方。空岛主世界电路 2 一批产出粗针铁矿 256、粗黄褐铁矿 96、粗赤铁矿 96、粗孔雀石 64 及石料、粉。脚本从输出中取 16 个粗针铁矿，移至电路 1 的轴流，得到 32 个针铁矿粉及概率副产物。测试脚本负责给能源仓补电和搬运物品，两机实际消耗 EU 并运行 GTL 配方。
- 待验证范围包括生存进度、外接发电与持续物流、流体配方、非空岛包、独立服务端和多人联机。此处的试车记录仅适用于上述候选包与测试组合。
