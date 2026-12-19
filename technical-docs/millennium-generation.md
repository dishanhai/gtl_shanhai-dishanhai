# 千载星辰四档恒星发电

GTSH 5.0.Alpha.8，Minecraft 1.20.1，Forge。恒星发电支持 **22 种等离子体和 6 种燃料棒**，另有两份纯算力演算，共 30 份配方。客户端与服务端须一起升级至协议 53，科技树规则版本为 5。

**平衡风险**　一根奇异湮灭燃料棒按标准策略可发 3.2E63 EU，约为 GTLAdditions 同一根棒基础配方的 4.24E39 倍。原初深空汲取用电力和两种不消耗的催化剂产出两种Ⅳ档燃料。按基础配方持续结转余料，两者合计毛发电约为汲取耗电的 4.19 × 10³² 倍。指定计划可以避免误烧库存，不能消除这条回路。完整整合包的供电和物流尚需单独核验。

## 操作与额定参数

在 JEI 查看「恒星发电」的基础参数。右击主机，按 P 进入「生产计划」，按燃料档位选取配方和策略，核对结构等级、每批用量和收电方后启动。停止计划后恢复自动匹配，已扣料批次保留原参数。每个专用燃料仓一次存放一种等离子体，也可经 GT 流体输入仓供料。燃料棒通过物品输入总线供给。每批消耗 1 根，三种策略均不节省棒材，不返还燃料棒或湮灭约束器。

| 燃料档位 | 最低结构等级 | 等离子体基础用量 mB/批 | 收电方 | 运行方式 |
| --- | --- | ---: | --- | --- |
| Ⅰ | Ⅰ | 16,384 | GT 动力输出仓 | 自动匹配或生产计划 |
| Ⅱ | Ⅲ | 8,192 | 主机负责人的无线电网 | 仅生产计划 |
| Ⅲ | Ⅴ | 4,096 | 主机负责人的无线电网 | 仅生产计划 |
| Ⅳ | Ⅵ | 2,048 | 主机负责人的无线电网 | 仅生产计划 |

每份[配方](../src/main/resources/data/gt_shanhai/recipes/millennium_generation)的 ID 为 `gt_shanhai:millennium_generation/<短名>`。等离子体的流体 ID 为 `gtceu:<短名>_plasma`。前四种燃料棒的物品 ID 前缀为 `kubejs:`，后两种为 `gtladditions:`。

JEI 默认按档位、标准功率和时长升序显示。Ⅰ档后是氦、氧两份纯演算，再列出Ⅱ至Ⅳ档的 21 种无线发电配方。表中 E 为十进制指数，单批电量等于功率乘以工作刻数。

| 档位 | 配方短名 | 标准 EU/t | 标准时长（刻） | 标准单批 EU |
| --- | --- | ---: | ---: | ---: |
| Ⅰ | helium | 8,388,608 | 160 | 1,342,177,280 |
| Ⅰ | oxygen | 9,437,184 | 192 | 1,811,939,328 |
| Ⅰ | nitrogen | 10,485,760 | 256 | 2,684,354,560 |
| Ⅰ | argon | 11,534,336 | 320 | 3,690,987,520 |
| Ⅰ | iron | 12,582,912 | 384 | 4,831,838,208 |
| Ⅰ | silver | 13,631,488 | 512 | 6,979,321,856 |
| Ⅰ | nickel | 14,680,064 | 768 | 11,274,289,152 |
| Ⅱ | mithril | 1E12 | 320 | 3.2E14 |
| Ⅱ | enderium | 1E13 | 400 | 4E15 |
| Ⅱ | adamantium | 1E14 | 480 | 4.8E16 |
| Ⅱ | vibranium | 1E15 | 640 | 6.4E17 |
| Ⅱ | starmetal | 1E16 | 800 | 8E18 |
| Ⅱ | draconiumawakened | 1E17 | 960 | 9.6E19 |
| Ⅱ | neutronium_antimatter_fuel_rod | 1E18 | 400 | 4E20 |
| Ⅱ | draconium_antimatter_fuel_rod | 1E19 | 600 | 6E21 |
| Ⅲ | plutonium_241 | 1E20 | 480 | 4.8E22 |
| Ⅲ | degenerate_rhenium | 1E22 | 640 | 6.4E24 |
| Ⅲ | metastable_hassium | 1E24 | 800 | 8E26 |
| Ⅲ | quasifissioning | 1E26 | 1,200 | 1.2E29 |
| Ⅲ | cosmicneutronium_antimatter_fuel_rod | 1E28 | 1,000 | 1E31 |
| Ⅳ | quark_gluon | 1E32 | 600 | 6E34 |
| Ⅳ | dense_neutron | 1E34 | 900 | 9E36 |
| Ⅳ | high_energy_quark_gluon | 1E36 | 1,200 | 1.2E39 |
| Ⅳ | heavy_quark_degenerate_matter | 1E38 | 1,800 | 1.8E41 |
| Ⅳ | infinity_antimatter_fuel_rod | 1E39 | 1,600 | 1.6E42 |
| Ⅳ | chaos | 1E40 | 2,400 | 2.4E43 |
| Ⅳ | eternity_dark_matter_fuel_rod | 1E50 | 2,000 | 2E53 |
| Ⅳ | strange_annihilation_fuel_rod | 1E60 | 3,200 | 3.2E63 |

结构Ⅱ级起可选节能，功率减半、时长增至 2.5 倍，每批总量增加 25%。结构Ⅳ级起可选超载，功率翻倍，时长按标准的 40% 四舍五入到整刻。混沌等离子体节能时为 5E39 EU/t，持续 6,000 刻，共 3E43 EU。超载时为 2E40 EU/t，持续 960 刻，共 1.92E43 EU。

| 奇异湮灭燃料棒 | 功率 EU/t | 有效工作刻 | 每根发电 EU | 从零余量起算的科技点 |
| --- | ---: | ---: | ---: | --- |
| 节能 | 5E59 | 8,000 | 4E63 | 480 |
| 标准 | 1E60 | 3,200 | 3.2E63 | 192 |
| 超载 | 2E60 | 1,280 | 2.56E63 | 76，另余 160 单位 |

## 运行、研究与存档

- Ⅰ档通过 GT 原生逐刻输出供电。Ⅱ至Ⅳ档在配方 `data` 中用十进制字符串 `gt_shanhai:wireless_eut` 标明标准功率，不另设 GT 的 `tickOutputs`。无线功率和入账均使用 `BigInteger`。开批前检查负责人和电网容量。每个工作刻按已付批次的时长还原策略，经[无线入账检查](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/generator/PrimordialWirelessCredit.java)向主机负责人的电网存入电力。负责人加入团队时存入其团队电网。确认成功才推进进度、研究和算力，批末不再另发电。电网不可用或剩余容量不足时保留已扣料进度并等待。
- [产出采样](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumOutputSample.java)分开记录有线输出和无线入账。后者以十进制字符串 `CurrentWirelessEU` 提供上一刻的实绩。核对大数时以电网主账本增量为准，避免用旧版长整型监视读数或渲染亮度判断入账。
- [MillenniumFuel](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumFuel.java) 定义档位、功率、基础消耗和时长。[MillenniumProduction](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumProduction.java) 核对原始 ID、流体或物品、数量、耗时和输出，按研究与策略生成批次副本。只沿用 ID 的替换配方不自动取得研究收益。
- [MillenniumSchedule](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumSchedule.java) 区分结构等级与策略门槛。[主机](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumControllerMachine.java) 在自动与计划入口检查作业和输出能力。[生产计划](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/terminal/ProductionDesk.kt)、[科研工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/millennium/MillenniumTechBoard.kt)与 [JEI 卡片](../src/main/java/com/dishanhai/gt_shanhai/client/gui/recipe/MillenniumRecipeCard.java)共用档位定义。终端列出当前策略与研究下的批次参数，JEI 保留基础值。
- [MillenniumTech](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumTech.java) 只对发电用等离子体按基础用量累计折扣。`g1` 各减 2/32，`g2` 仅氦减 3/32，`g3` 仅氧减 3/32，`g4` 各减 3/32，节料调谐再减 4/32。「星核调谐」后，`g5`、`g6` 仅对Ⅱ至Ⅳ档各再减 2/32。完成 19 项研究并启用节料调谐后，Ⅰ档氦、氧各用 10,240 mB，其余Ⅰ档各用 11,776 mB，Ⅱ至Ⅳ档等离子体依次用 4,864、2,432、1,216 mB。功率和时长不因节料改变。
- [观测数据](millennium-research.md)按有效工作刻累计。Ⅰ至Ⅳ档每刻依次积累 1、3、6、12 单位观测量，每满 200 单位获得 1 点，保留余量。以混沌等离子体为例，从零余量开始，标准 2,400 刻得 144 点，节能 6,000 刻得 360 点，超载 960 刻得 57 点并余 120 单位。
- 算力按当批发电侧额定值乘以档位数，Ⅰ至Ⅳ档依次为 1、2、3、4 倍。燃料棒与同档等离子体供给相同。启用增算调谐后各档均为 9,223,372,036,854,775,807 CWU/t。合成与纯演算不乘档位。
- 所有内置发电在结算后累计通用发电批数，装有算力发射仓时还计入对应作业条件。氦和氧专项各自独立。纯算力作业不记入发电批数。旧研究档案沿用内层 Schema 1，首次结算新增燃料后用内层 Schema 2 记录 `OtherGeneration`。旧档该计数为零，原始氦、氧和合成计数保留。外层档案版本独立。科技树规则版本 5，[网络协议 53](../src/main/java/com/dishanhai/gt_shanhai/network/ShanhaiNetwork.java)，客户端和服务端须同步升级。

## 谱析的电力收支

按摘星者[谱析原始配方](../src/main/resources/data/gt_shanhai/recipes/stellar_deconstruction/plasma/heavy_quark_degenerate_matter.json)和[分阶段投影](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPlasmaSpectrum.java)计算。每行对应运行**一次**该阶段谱析，保留已开放的低档产物，只计算直接产出的 22 种发电用等离子体，不计再加工燃料棒。不同档每种分别产出 819,200、409,600、204,800、102,400 mB，均可开 50 个标准批次。除氦、氧外，各阶段新增品种依次为 5、6、4、5 种，累计 5、11、15、20 种。各行独立，不能把四行再相加当作一次产出。

| 摘星者阶段 | 可用燃料累计种数 | 谱析直接耗电 EU | 除氦、氧外的累计标准毛发电 EU |
| --- | ---: | ---: | ---: |
| T4 | 7 | 80,530,636,800 | 1,473,039,564,800 |
| T8 | 13 | 241,591,910,400 | 5,234,616,001,473,039,564,800 |
| T13 | 17 | 644,245,094,400 | 6,040,322,405,234,616,001,473,039,564,800 |
| Ω | 22 | 1,932,735,283,200 | 1,209,060,453,000,006,040,322,405,234,616,001,473,039,564,800 |

下表含原氦、氧发电。标准按无研究计算。节能按完成 19 项研究、启用节料调谐和节能策略计算。逐种燃料向下取整，氦、氧各 80 批，其余Ⅰ档各 69 批。Ⅱ至Ⅳ档每批用基础量的 19/32，各可烧 ⌊50 × 32 ÷ 19⌋ = 84 批。每批节能发电量为标准的 5/4。余料不计，所有结果用整数计算，扣电后仅减去该阶段一次谱析直接耗电。

| 阶段 | 计算口径 | 电量 EU |
| --- | --- | ---: |
| T4 | 标准 | 1,630,745,395,200 |
| T4 | 标准扣电后 | 1,550,214,758,400 |
| T4 | 节能 | 2,856,404,910,080 |
| T4 | 节能扣电后 | 2,775,874,273,280 |
| T8 | 标准 | 5,234,616,001,630,745,395,200 |
| T8 | 标准扣电后 | 5,234,616,001,389,153,484,800 |
| T8 | 节能 | 10,992,693,602,856,404,910,080 |
| T8 | 节能扣电后 | 10,992,693,602,614,812,999,680 |
| T13 | 标准 | 6,040,322,405,234,616,001,630,745,395,200 |
| T13 | 标准扣电后 | 6,040,322,405,234,616,000,986,500,300,800 |
| T13 | 节能 | 12,684,677,050,992,693,602,856,404,910,080 |
| T13 | 节能扣电后 | 12,684,677,050,992,693,602,212,159,815,680 |
| Ω | 标准 | 1,209,060,453,000,006,040,322,405,234,616,001,630,745,395,200 |
| Ω | 标准扣电后 | 1,209,060,453,000,006,040,322,405,234,615,999,698,010,112,000 |
| Ω | 节能 | 2,539,026,951,300,012,684,677,050,992,693,602,856,404,910,080 |
| Ω | 节能扣电后 | 2,539,026,951,300,012,684,677,050,992,693,600,923,669,626,880 |

谱析还需 16 个 `kubejs:quantum_chromodynamic_charge`、640,000 mB 时空和按阶段分别为 160,000、160,000、320,000、640,000 mB 的原始恒星混合物等离子体。表中没有扣除原料生产、采集设施、输电或等待成本，也不代表一台机器能在谱析时间内烧完全部产物。不能据此推断全包净收益。

Ω 档每次返回 102,400 mB 原始恒星混合物等离子体，回收率 16%，还需外供 537,600 mB。即使把全部 819,200 mB 氦等离子体转去[派生聚变](../src/main/java/com/dishanhai/gt_shanhai/common/recipe/MillenniumFusionRecipes.java)，按 256 比 1 也只追加 3,200 mB 副产物，同时须扣掉原表中的氦发电量，另备反应物。这里仅核算固定副产，不计聚变主产物。原始恒星混合物本身不参与发电。

## 其他来源与回供边界

1. [原初深空汲取配方](../src/main/resources/data/gt_shanhai/recipes/primordial_deep_space_extraction/ultimate_world_fragment_miner_module_world_fragments_creation.json)默认开启。采集模块与世界碎片两项输入均为 `chance: 0`。基础耗电为 33,554,432 EU/t × 100 刻，即 3,355,443,200 EU。一次必出夸克胶子和重夸克简并物质等离子体各 16,000 mB。无研究时两种各烧 7 批，标准毛发电为 7 ×（6E34 + 1.8E41）= 1.26000042E42 EU，各余 1,664 mB。扣除该次汲取耗电后为 1,260,000,419,999,999,999,999,999,999,999,996,644,556,800 EU。
2. 无研究且余料持续结转时，每 16 次汲取恰好供两种燃料各 125 批，共耗 53,687,091,200 EU，标准毛发电 2.25000075E43 EU。毛发电与耗电之比为 419,095,298,275,351,524,353,027,343,750,000 倍。完成 19 项研究、启用节料调谐和节能策略后，单次汲取可供两种燃料各 13 批，各余 192 mB。毛发电为 13 ×（6E34 + 1.8E41）× 5/4 = 2.925000975E42 EU，扣除一次汲取耗电后为 2,925,000,974,999,999,999,999,999,999,999,996,644,556,800 EU。上述闭环只在配方层面成立。实际还需Ⅵ级主机、生产计划、启动储能、可供原初模块支取的同一无线电网，以及不堵塞的副产物流。[原初模块](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/PrimordialOmegaEngineModuleBase.java)检查宿主及配置，[结算逻辑](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/PrimordialModuleRecipeLogic.java)还计算能耗系数、并行和电网余额。未按流体来源限制燃料，亦未修改原初配方。
3. [恒星采集](../src/main/resources/data/gt_shanhai/recipes/stellar_deconstruction/stellar_harvest.json)也产出上述两种燃料，但需蒸馏水。[黑洞剥离](../src/main/resources/data/gt_shanhai/recipes/distort/distort_black_hole_event_horizon_stripping_2.json)与[宇宙模拟](../src/main/resources/data/gt_shanhai/recipes/distort/distort_cosmos_simulation_pinnacle_eternity.json)可分别产出每种 131,072,000 和 2,147,483,647 mB，均另需流体和物品。不能用谱析阶段推断整合包中的唯一获取路径。

## 燃料棒的来源与替代收益

以下对照使用隔离样本 `build/millennium-1217/candidate9/kubejs/server_scripts/coils_and_casings.js` 第 207–225、256–265 行、`libs/gtladditions-3.6.9Custom-fix1.jar` 的 `data.recipes.Misc` 和 `data.recipes.newmachinerecipe.GenesisEngine` 字节码，以及 GTCEu 1.4.4 的 `GTValues`。每行比较同一根棒在两份基础配方中的毛发电量，千载使用标准策略。未计设备倍率、结构加成、超频、其他投入与返还价值，实际可用配方以目标整合包为准。

| 燃料棒（按上表顺序） | 上游配方每根毛发电 EU | 千载每根毛发电 EU | 千载与上游之比（约） |
| --- | ---: | ---: | ---: |
| neutronium | 109,951,162,777,600 | 4E20 | 3.64E6 |
| draconium | 1,759,218,604,441,600 | 6E21 | 3.41E6 |
| cosmicneutronium | 28,147,497,671,065,600 | 1E31 | 3.55E14 |
| infinity | 450,359,962,737,049,600 | 1.6E42 | 3.55E24 |
| 永恒暗物质 | 11,805,916,207,174,113,032,960 | 2E53 | 1.69E31 |
| 奇异湮灭 | 755,578,637,259,143,234,109,440 | 3.2E63 | 4.24E39 |

前四种反物质棒在样本中均用精密组装机制作，需湮灭约束器、反物质粒子、液氢和分档材料。原 `annihilate_generator` 每根运行 200 刻，功率为 2,147,483,648 EU/t 的 256、4,096、65,536、1,048,576 倍，返还一个约束器的基础概率依次为 90%、80%、70%、60%。无尽反物质棒每根另需 1,000 mB 重夸克简并物质等离子体。用谱析产物制棒时，请从直接发电量中扣除这部分投入。

后两种棒的原 `GenesisEngine` 配方均以 9,223,372,036,854,775,807 EU/t 发电，持续 1,280 或 81,920 刻。永恒暗物质棒另有 5% 基础概率消耗黑洞种子，90% 概率返还一个约束器。奇异湮灭棒消耗一个黑洞种子，60% 概率返还 64 个约束器。千载这两份配方只消耗一根棒，不另需黑洞种子，也不回收约束器。

**核对奇异湮灭棒的最低获取成本。** GTLAdditions 精密组装配方需要 192 根无尽反物质棒、64 个超立方体和四种流体。GTSH [时空扭曲配方](../src/main/resources/data/gt_shanhai/recipes/spacetime_distortion/quantum_reality/strange_annihilation_fuel_rod_easy.json)只需 8 根无尽反物质棒、8 个超立方体和三种流体，直接用电 134,217,728 × 200 = 26,843,545,600 EU。若这条配方可用，把 8 根棒直接交给千载可发 1.28E43 EU，先制成一根奇异湮灭棒再发电则为 3.2E63 EU，毛发电量相差 2.5E20 倍。后者仍需额外原料和设备，不能由这个比值推断全链净收益。

## 协议 53 的三语说明

主机用途和生产计划分别写明流体、物品的供料位置。科研页把节料对象限定为等离子体，并将发电算力倍率与观测量权重分开。下表摘录主机用途中的新句和新增的 `gt_shanhai.production.rodInput`。前版主机用途原文见下节。未新增叙事设定。

| 语言 | 主机用途新增供料说明 | 生产计划新增棒材提示 |
| --- | --- | --- |
| 简中 | 等离子体用流体输入仓，燃料棒用物品输入总线。 | 用物品输入总线供料。每批消耗 1 根，节料研究不减免用量。 |
| 繁中 | 電漿用流體輸入艙，燃料棒用物品輸入匯流排。 | 用物品輸入匯流排供料。每批消耗 1 根，節料研究不減免用量。 |
| 英文 | Feed plasma through a fluid hatch or rods through an item input bus. | Supply one rod per batch through an item input bus. Plasma savings do not apply. |

## 三语文案与基线（协议 52 历史记录）

[简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json)、[繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json)和[英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json)同步更新设备说明、燃料仓、科研效果与计数规则。以下摘录主机用途的发电段落和新增计划提示。

| 语言 | 主机用途原文 | 主机用途新文 | 新增高档提示 |
| --- | --- | --- | --- |
| 简中 | 氦、氧等离子体均可发电。 | Ⅰ 档有线发电可自动匹配。Ⅱ 至 Ⅳ 档仅通过「生产计划」无线发电。 | %1$s 档 · %2$s 阶起无线计划 |
| 繁中 | 氦、氧電漿均可發電。 | Ⅰ 檔有線發電可自動比對。Ⅱ 至 Ⅳ 檔只能透過「生產計畫」無線發電。 | %1$s 檔 · %2$s 階起無線計畫 |
| 英文 | Generate EU from helium or oxygen plasma. | Tier I can auto-select wired generation. Tiers II–IV require a production plan and send EU wirelessly. | Tier %1$s · %2$s+ · Wireless plan |

三语同步新增收电方、无线额定功率与实际入账提示，并分别说明主机未绑定负责人、电网剩余容量不足和电网暂不可用。燃料仓提示保留合成用料和 GT 流体仓供料说明，补充每仓一种等离子体与高档无线发电须指定计划的限制。

研究规则由「仅统计内置的两种发电与三种合成配方」调整为「内置的各档发电和三种基础合成（氘、氚、科研接收舱）结算后计入批数。氦、氧专项条件只计对应燃料。」原「发电每批节省 %1$s」改为「各档发电均节料，氦每批节省 %1$s」。新增燃料按档汇总，保留氦、氧单独读数。未新增组织、身份或叙事设定。

起点为 master 的 `9bbbc1fbb2681ac4b45c4798213ee4026deb7210` 加工作树已有修改。基线包 SHA-256 为 `8595d3483af4d31f1451b7e1a8e81d0a787ecd5db8c90d7d66c48ca147ed6140`。本地 `build/stellar22/baseline.txt` 中的 candidate7 为历史参照。本次同包基线见 `build/stellar22/baseline.log` 与 `build/ms-dossier-1217/candidate80/screenshots/generation.png`，从 JEI 打开恒星发电，简中，2560 × 1600，GUI 缩放 4。基线脚本记录 4 条配方并报告 `FAIL count 4`，截图只用于对照。

## 协议 52 的验证记录

以下结果覆盖当时的 22 种发电和两种演算。协议 53 的燃料棒、分级有线功率、排序与算力倍率须另行复验。

本地运行 `fullTest releaseJar --continue`，使用 JDK 21、Forge 1.20.1 与 FULL_NATIVE 结构后端。JUnit 4,532 项中通过 4,526 项、跳过 6 项，无失败或错误。两组 Rust 测试分别通过 8 项和 11 项，Node 通过 12 项，Python 通过 70 项。文案检查覆盖 12,278 个语言键、106 份 UKN 资源和 93 个 GuideME 页面，报告 0 个错误。完整日志见 `build/stellar22/final19.log`。

候选包为 `build/stellar22/final/gt_shanhai-5.0.Alpha.8.jar`，SHA-256 为 `e01fb9e5cc6de355dac400d2e3d689711f9025a3500fc9a8247dab22faa2aa66`。包内 24 份恒星发电类型的 JSON 与源码逐字节一致，清单协议为 52。从 `text_binary/lang.bin.xz` 读回生产计划和千载星辰相关的 1,131 个键，三语各自与源码一致，参数一致。KotlinForForge 4.12.0 独立提供。该包包含工作树其他改动，未部署至正式实例。

隔离单人世界使用 Forge 47.4.16、GTCEu 1.4.4、GTLCore 1.2.3.3-fix5 和 GTMThings 1.3.5.fix。通过[配方表核对脚本](../src/test/kubejs/millennium_generation_server.js)检查实际注册的 22 份发电配方。三策略共 66 组预览的用量、时长、有线功率及计划限制均符合定义。JEI 查询返回 24 项，其中两项为演算。简中混沌物质等离子体的悬停说明列出 1E40 EU/t、2,400 刻、2.4E43 EU、每工作刻 12 倍、标准每批 144 点及余量规则。

### 科技点与存档复验

隔离样本均从复制的结构存档准备，通过脚本设置初始研究、绑定测试负责人和供料。用服务端生产计划入口安排混沌物质等离子体超载、标准各一批，依次检查 960 刻与 2,400 刻。用 JEI 和原生主机菜单检查简中界面，分辨率 2560 × 1600，JEI 缩放 4、2，科研工作台缩放 4。旧界面对照见 `build/tech19/qa/updated1/screenshots/tree.png`。

1. 结构计数修正前的候选包 `17fa324693d61a5668c7e283d0c7511932bc1cf207a1c184ff9a152fb5369b45` 使用 13 项已研究、启用节料调谐的样本。自动匹配观察 60 刻未扣混沌燃料。计划共扣 2,944 mB，负责人电网从 0 增至 4.32E43 EU，已在退出后读取 `data/gtceu_wireless_energy.dat` 验证。超载、标准分别贡献 11,520、28,800 单位观测量。初始 3 点、无余量，最终 204 点、余 120 单位。通用发电从 8 批增至 10 批，氦、氧各保留 4 批。星域科技图、工程架构图和观测说明均与服务端一致。「无线节料Ⅰ」显示 10/16 批、204/240 点，尚差 7,080 单位。见 `build/stellar22/qa86.log`。

2. 最终包的样本预设已完成前 13 项及「算力扩容Ⅰ」。把动力输出仓位置换为控制舱外壳，结构仍成立。额定算力 524,288 CWU/t，自动匹配观察 60 刻未消耗高档燃料。生产计划消耗与上例相同，超载首刻 2E40 EU，切换到标准后首刻累计 1.921E43 EU。15 次采样的余额与进度一致，关服后独立读取电网和主机存档，余额 4.32E43 EU，204 点、余 120 单位，氦、氧各 4 批，其他发电 2 批，发射仓累计 10 批，队列已结束。工程图全树 14/19，算力支路 5/6，结构进度仍为 13/13。实载包哈希与最终包一致，窗口正常关闭，进程退出码 0。日志见 `build/stellar22/qa87.log`，截图与加载记录见 `build/ms-dossier-1217/candidate87/` 下的 `screenshots/` 和 `capture.json`。

## 协议 53 验收（2026-12-19）

- Forge 主模组 `releaseJar fullTest --continue` 成功。JUnit 共 4,539 项，通过 4,533 项、跳过 6 项。Rust 19 项、Python 70 项、Node 12 项通过。指引检查覆盖 12,284 个语言键、106 份 UKN 资源和 93 页 GuideME，零错误。日志见 `build/stellar22/cwuFinal.log`。
- 候选包 `build/stellar22/cwu/v3/gt_shanhai-5.0.Alpha.8.jar` 的 SHA-256 为 `bc1e70d3f863b2afd6551ecd1aaedd78dbe89eed1d7df6c266c8552b12bf5ef8`。核对包内 30 份配方与三语压缩资源中各 1,208 个相关键和占位符。候选包包含工作区原有改动，未部署。
- 隔离服实际注册 22 份等离子体与 6 份燃料棒发电配方。对全部 28 种燃料生成节能、标准、超载共 84 份计划预览，检查物料数量、时长、有线功率与原始配方。启用节料调谐时每份燃料棒预览仍用 1 根。

- [JEI 实机检查](millennium-jei-tooltip.md#协议-53-实机检查)核对了 15 页默认顺序、30 份投入及 10 张悬停图。截图索引见 `build/stellar22/cwu/candidate3/index.html`，原始记录见同目录的 `capture.json`、`classes.log` 和 `stdout.log`。已核对实际加载的主机、燃料、无线入账和卡片类来自该候选包。
- 隔离单人存档使用Ⅵ阶主机，发电侧基数为 524,288 CWU/t，装有物品输入总线和算力发射仓，未装动力输出仓。自动模式运行 60 刻，两种棒均保留。随后按超载计划依次消耗一根奇异湮灭棒和一根中子反物质棒。首批 1,280 刻，每刻入账 2E60 EU，主机供给读数为 2,097,152 CWU/t。次批 160 刻，每刻入账 2E18 EU，读数为 1,048,576 CWU/t。批内核对 1,432 个工作刻及 2 个停顿刻的供给读数，停顿读数均为零。36 个电网余额采样均与实际进度一致。
- 关服后独立读取 `gtceu_wireless_energy.dat` 和主机所在区块。无线电网从零增至 2.56E63 + 3.2E20 EU，小额追加完整保留。科技点从 3 点、余量 0，经 79 点、余量 160，到 82 点、余量 40。氦氧各保留 4 批，其他发电 2 批，发射仓累计 10 批。队列已结束，剩余 0 批。日志见 `build/stellar22/cwu3game.log`。

### 待验收

- 逐一实烧其余燃料并对照计划、终端库存与科研实际扣量。补测 JEI 筛选与收藏、生产计划手工编排、英文和繁中全流程、长名称、焦点、返回与滚动。逐档核对外接算力设备实际取得的算力和增算调谐上限。
- 混合库存验证自动模式不会扣除高档燃料。核对各档结构门槛、缺料、停止计划与读档。Ⅰ档检查动力仓输出恰好够用和不足，Ⅱ至Ⅳ档检查无负责人、电网不可用、容量用尽、恢复后逐刻入账和末刻结算。对照主账本差额、进度和已扣燃料，确认停机与重载不重发。
- 检查旧档氦氧专项、通用发电及发射仓计数，验证在制批次重载，双端核对协议与计划回执。
- 完整整合包按实际启用的上游配方复测谱析和深空汲取回供，分开记录一次投入、长期余料、单位时间吞吐和电网净变化。
