# GTBSS 未纳入结构盘点

2026-11-29 · 待审查 · 基线 `11c75658`（`codex/starlifter-material-evolution`）

本页保留首次盘点的基线。原始终焉引擎、34 个原初模块、归墟主机及三个归墟子机已陆续接入 GTBSS，详见[原初系列成型图案迁移](primordial-gtbss-migration.md)和[归墟系列结构迁移](guixu-gtbss-migration.md)。

山海当前有 **64 个 GT 多方块结构注册项，包含预览机**。其中 **2 个已接入 GTBSS，62 个仍走其他结构入口**。尚未接入的注册项包含 12 个读取 `.mb`、9 个使用 Java 内联结构、1 个读取项目自带的 GTLASB2，以及 40 个复用 GTLAdditions 提供的两份 GTLASB3。按注册 ID 统计，共享模板只列一次资源。

## 已接入 GTBSS

[构建入口](../build.gradle#L780)发现 `src/main/resources/assets/*/multiblock/**/*.json`，生成 `build/gtbss/resources` 下的 `.gtstructure.bin`，由 `processResources` 引入。[默认 AUTO 打包](../build.gradle#L904)使用 `.auto-binary` 选取随包 BIN。以下为当前本地 `build/libs/gt_shanhai-4.9.5.Alpha.1.jar` 的实际条目。

| 结构 | JSON 与加载入口 | 本地生成 BIN | 本地发布 JAR |
| --- | --- | ---: | --- |
| 摘星者 `star_lifter` | [star_lifter.json](../src/main/resources/assets/gt_shanhai/multiblock/star_lifter.json) · [StarLifterStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterStructure.java#L273) | 137,579 字节 | JSON + GTBS BIN |
| 以太相引擎 `aetherophasic_engine_preview` | [aetherophasic_engine.json](../src/main/resources/assets/gt_shanhai/multiblock/aetherophasic_engine.json) · [AetherophasicEngineLayout](../src/main/java/com/dishanhai/gt_shanhai/common/machine/aetherophasic/AetherophasicEngineLayout.java#L86) | 34,790 字节 | JSON。默认配置可在首次读取时编译并缓存 BIN。 |

旧版 `star_lifter.bin` 为 GTLASB2，开发期保留用于结构对照，当前发布包主动排除该文件。协议、配置和打包模式见 [GTBSS 技术文档](gtbss.md)。

## 项目自带的未接入结构

### 读取 MB 的 12 个注册项

14 份在用成型资源，包含工坊主机的 5 份拼接片和三种工坊模块共享的 1 份模板。表中的尺寸按原始 MB 的最大行宽 × 每行最多逗号段数 × 非空行数记录，实际轴向及拼接结果以读取入口为准。

| 机器 | 源资源 | 原始尺寸 | 读取入口与审查点 |
| --- | --- | --- | --- |
| 星律云端样板库核心 `cloud_pattern_library` | [cloud_pattern_library.mb](../src/main/resources/assets/gt_shanhai/multiblock/cloud_pattern_library.mb) | 15 × 17 × 11 | [StellarCloudLibraryStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/part/cloud/StellarCloudLibraryStructure.java#L35)。保留 `#`／`.` 的空气与通配语义和现有方向。 |
| 奈亚拉托提普之回响 `nyarlathoteps_echo` | [nyarlathoteps_echo.mb](../src/main/resources/assets/gt_shanhai/multiblock/nyarlathoteps_echo.mb) | 13 × 12 × 15 | [ShanhaiNyarlathotepEchoStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/preview/ShanhaiNyarlathotepEchoStructure.java#L20)。由专用布局类读取。空白要求空气，`C` 与 `M` 共用能力仓谓词。 |
| 奇点数据中枢 `singularity_data_hub` | [singularity_data_hub.mb](../src/main/resources/assets/gt_shanhai/multiblock/singularity_data_hub.mb) | 15 × 31 × 15 | [SingularityDataHubMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/SingularityDataHubMachine.java#L389)。保留方向、常规仓口和 `J` 的 ME 磁盘仓。 |
| 引力波天线发射器 `gravitational_wave_antenna_transmitter` | [str_structure.mb](../src/main/resources/assets/gt_shanhai/multiblock/str_structure.mb) | 50 × 56 × 50 | [STRStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/structure/STRStructure.java#L33)。保留方块注册表查找、现有方向与仓口谓词。 |
| 世线裂解枢纽 `worldline_cracking_hub` | [worldline_cracking_hub.mb](../src/main/resources/assets/gt_shanhai/multiblock/worldline_cracking_hub.mb) | 73 × 68 × 73 | [WorldlineCrackingHubStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/worldline_cracking/WorldlineCrackingHubStructure.java#L73)。保留 `BACK, UP, LEFT` 与现有材料、控制器及仓口谓词。 |
| 天界星云零点虹吸枢纽 `nebula_siphon` | [harpoon_satellite.mb](../src/main/resources/assets/gt_shanhai/multiblock/harpoon_satellite.mb) | 81 × 112 × 82 | [HarpoonSatelliteStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/HarpoonSatelliteStructure.java#L22)。保留 `RIGHT, UP, BACK` 与现有材料、控制器及仓口谓词。 |
| 奈亚拉托提普之触 `nyarlathoteps_tentacle_preview` | [nyarlathoteps_tentacle.mb](../src/main/resources/assets/gt_shanhai/multiblock/nyarlathoteps_tentacle.mb) | 165 × 48 × 49 | [ShanhaiNyarlathotepPreviewStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/preview/ShanhaiNyarlathotepPreviewStructure.java#L32)。成型入口会先标记控制器附近 20 格允许仓口的位置。客户端失稳渲染也读取源文件。 |
| 天界领航塔 `tianjie_navigation_tower` | [tianjie_navigation_tower.mb](../src/main/resources/assets/gt_shanhai/multiblock/tianjie_navigation_tower.mb) | 232 × 255 × 247 | [TianjieNavigationTowerMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/TianjieNavigationTowerMachine.java#L58)。原始文本整理为矩形后有 14,612,520 格，需核对填充、`BACK, RIGHT, UP`、主控坐标和高结构匹配。 |
| 永恒格雷工坊 `eternal_gregtech_workshop` | [top](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/top.mb)、[up](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/up.mb)、[center](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/center.mb)、[down](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/down.mb)、[bottom](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/bottom.mb) | 五段拼接 | [EternalGregTechWorkshopStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/EternalGregTechWorkshopStructure.java#L20)。保留每段偏移、放置顺序、重叠处理及朝向。 |
| 永恒格雷工坊聚变模块 `eternal_gregtech_workshop_fusion_module`、创世之眼模块 `eternal_gregtech_workshop_eye_of_harmony_module`、额外模块 `eternal_gregtech_workshop_extra_module` | [module.mb](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/module.mb) | 9 × 7 × 7 | [EternalGregTechWorkshopModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/workshop/EternalGregTechWorkshopModuleStructure.java#L24)。三项共享网格并转置，各自绑定控制器。 |

### Java 内联的 9 个注册项

| 机器 | 注册 ID | 当前图案来源 |
| --- | --- | --- |
| 进阶质量发生器 | `advanced_mass_fabricator` | [AdvancedMassFabricatorStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/mass_fabricator/AdvancedMassFabricatorStructure.java#L17) 的 `FactoryBlockPattern` |
| 零点光子转换器 | `zero_photon_condenser` | [ZeroPhotonCondenserMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/ZeroPhotonCondenserMachine.java#L34) 的 `FactoryBlockPattern` |
| 绝对量子完美净化单元 | `absolute_quantum_perfect_purification_unit` | [AbsoluteQuantumPerfectPurificationUnitMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/AbsoluteQuantumPerfectPurificationUnitMachine.java#L455) 的 `FactoryBlockPattern` |
| 盒系统中央控制器 | `box_system_central_controller` | [BoxSystemCentralControllerMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/BoxSystemCentralControllerMachine.java#L516) 的 `FactoryBlockPattern` |
| 物质定增 | `matter_copier` | [MatterCopierMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/MatterCopierMachine.java#L514) 的 `FactoryBlockPattern` |
| 代理执行者 | `proxy_executor` | [ProxyExecutorMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/ProxyExecutorMachine.java#L482) 的 `FactoryBlockPattern` |
| 亚稳态黑洞遏制场 | `black_hole_containment` | [BHCStructure.parseRaw(DATA)](../src/main/java/com/dishanhai/gt_shanhai/common/machine/structure/BHCStructure.java#L27) |
| 大明科技 | `shanhai_nine_industrial` | [ShanhaiNineIndustrialMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/ShanhaiNineIndustrialMachine.java#L155) 的 `FactoryBlockPattern` |
| 蒸汽生成机 | `steam_generator` | [ShanhaiSteamGeneratorMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/steam/ShanhaiSteamGeneratorMachine.java#L83) 的 `FactoryBlockPattern` |

亚稳态黑洞遏制场和大明科技以表中 Java 入口为准。它们各有同名 `.mb` 留在资源目录，本次搜索未发现成型入口读取这两份文件。

### 项目自带的 GTLASB2

| 机器 | 当前来源 | 审查点 |
| --- | --- | --- |
| 归墟视界枢核 `guixu_vision_core` | [旧版 BIN 测试副本](../src/test/resources/assets/gtladditions/structures/multiblock/guixu_vision_core.bin) · [GuixuVisionCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreStructure.java) | 基线版本随山海发布，由 GTL 加载器读取。网格为 148 × 135 × 131，关联[主机几何](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuHostGeometry.java)、[湮灭](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuAnnihilation.java)及[结构闪电](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/hostfx/GuixuStructureLightning.java)。 |

## 依赖 GTLAdditions 的 40 个未接入注册项

实际依赖为 `libs/gtladditions-3.6.2Custom.jar`。JAR 内的 `MultiBlockStructure` 和资源文件头均已核对。两个 BIN 位于 JAR 内的 `assets/gtladditions/structures/multiblock/`，山海链接各自的方块条件、控制器和仓口。

| GTLASB3 模板 | 消费者 |
| --- | --- |
| `forge_of_the_antichrist.bin` | 终焉创始现实修改矩阵 `spacetime_wave_matrix`（[SpacetimeWaveMatrixStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/spacetime/SpacetimeWaveMatrixStructure.java#L41)）、原始终焉引擎 `primordial_omega_engine`（[PrimordialOmegaEngineStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/PrimordialOmegaEngineStructure.java#L119)）。 |
| `forge_of_the_antichrist_module.bin` | 下表所列 38 项。其中 35 项走 `MultiBlockStructure`，3 项归墟附属模块用 `StructureResourceLoader` 直接读取同一个文件。 |

| 机器 | 注册 ID | 绑定入口 |
| --- | --- | --- |
| 原始真空零点能发生器 | [`primordial_void_induction_armature`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L317) | [PrimordialOmegaVoidInductionArmatureStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/generator/PrimordialOmegaVoidInductionArmatureStructure.java#L21) |
| 原初质能核心 | [`primordial_mass_energy_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L338) | [PrimordialMassEnergyCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/generator/PrimordialMassEnergyCoreStructure.java#L21) |
| 原初生物核心 | [`primordial_biological_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L361) | [PrimordialBiologicalCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/core/PrimordialBiologicalCoreStructure.java#L17) |
| 原初混沌蜉蝣解构结晶炉 | [`primordial_chaotic_ephemeral_deconstruction_crystallization_furnace`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L390) | [PrimordialChaoticEphemeralDeconstructionCrystallizationFurnaceStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/furnace/PrimordialChaoticEphemeralDeconstructionCrystallizationFurnaceStructure.java#L17) |
| 原初薪火裂解窑 | [`primordial_flame_cracking_kiln`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L423) | [PrimordialFlameCrackingKilnStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/furnace/PrimordialFlameCrackingKilnStructure.java#L17) |
| 原初渊薮炼化塔 | [`primordial_abyssal_refinery`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L450) | [PrimordialAbyssalRefineryStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/processing/PrimordialAbyssalRefineryStructure.java#L17) |
| 原初寰宇探源核心 | [`primordial_cosmic_origin_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L481) | [PrimordialCosmicOriginCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/collector/PrimordialCosmicOriginCoreStructure.java#L17) |
| 原初六源统御核心 | [`primordial_sixfold_resource_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L509) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初深空汲取核心 | [`primordial_deep_space_extraction_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L531) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初万象衍生核心 | [`primordial_myriad_proliferation_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L553) | [PrimordialMyriadProliferationCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/core/PrimordialMyriadProliferationCoreStructure.java#L15) |
| 原初寰宇模拟核心 | [`primordial_universe_simulation_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L577) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初物质重组核心 | [`primordial_matter_recombinator_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L600) | [PrimordialMatterRecombinatorCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/core/PrimordialMatterRecombinatorCoreStructure.java#L17) |
| 原初因果编织矩阵 | [`primordial_causal_weaving_matrix`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L626) | [PrimordialCausalWeavingMatrixStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/matrix/PrimordialCausalWeavingMatrixStructure.java#L17) |
| 原初奇点反演核心 | [`primordial_singularity_inversion_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L653) | [PrimordialSingularityInversionCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/core/PrimordialSingularityInversionCoreStructure.java#L17) |
| 原初世界碎片采集器 | [`primordial_world_fragments_collector`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L680) | [PrimordialWorldFragmentsCollectorStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/collector/PrimordialWorldFragmentsCollectorStructure.java#L17) |
| 原初反熵冷凝核心 | [`primordial_anti_entropy_condensation_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L708) | [PrimordialAntiEntropyCondensationCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/core/PrimordialAntiEntropyCondensationCoreStructure.java#L17) |
| 原初分歧发生器 | [`primordial_divergence_generator`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L739) | [PrimordialDivergenceGeneratorStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/generator/PrimordialDivergenceGeneratorStructure.java#L17) |
| 原初物质铸造机 | [`primordial_matter_caster`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L767) | [PrimordialMatterCasterStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/caster/PrimordialMatterCasterStructure.java#L17) |
| 原初装配线模块 | [`primordial_assembly_line_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L796) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初临界加工模块 | [`primordial_critical_processing_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L826) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初多维聚爆核心 | [`primordial_multidimensional_implosion_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L891) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初超临界物质生成核心 | [`primordial_supercritical_matter_generation_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L919) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初宇宙反应炉 | [`primordial_cosmic_reactor`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L940) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初分子裂隙核心 | [`primordial_molecular_rift_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L960) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初天琼组装核心 | [`primordial_tianqiong_assembly_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L980) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初永恒熔炼炉 | [`primordial_eternal_smelting_furnace`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1001) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初世线穿刺矩阵 | [`primordial_worldline_traversal_matrix`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1030) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初量子扭曲矩阵 | [`primordial_quantum_distortion_matrix`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1055) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初韶光聚合核心 | [`primordial_shaoguang_aggregation_core`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1082) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初未央重构模块 | [`primordial_weiyang_reconstruction_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1105) | [PrimordialAssemblyLineModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/assembly/PrimordialAssemblyLineModuleStructure.java#L17) |
| 原初世线蚀刻核心 | [`primordial_engraving_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1132) | [PrimordialEngravingModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/engraving/PrimordialEngravingModuleStructure.java#L17) |
| 原初分子操纵模块 | [`primordial_molecular_assembler_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1163) | [PrimordialMolecularAssemblerModuleStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/crafting/PrimordialMolecularAssemblerModuleStructure.java#L17) |
| 原初铸币工厂 | [`primordial_coin_forge`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1188) | [PrimordialCoinForgeStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/module/forge/PrimordialCoinForgeStructure.java#L17) |
| 世线剥离震荡发生器 | [`world_line_stripping_oscillation_generator`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1226) | [WorldLineStrippingOscillationGeneratorStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/stripping/WorldLineStrippingOscillationGeneratorStructure.java#L20) |
| 原初太虚宇宙锻炉 | [`taixu_smelting_furnace`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/DShanhaiMachines.java#L1898) | [TaixuSmeltingFurnaceStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/misc/TaixuSmeltingFurnaceStructure.java#L20) |
| 归墟克尔奇点引擎 | [`guixu_kerr_singularity_engine`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreMachines.java#L62) | [GuixuPenroseContainmentStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuPenroseContainmentStructure.java#L45) |
| 归墟摘星模块 | [`guixu_star_lifting_module`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreMachines.java#L71) | [GuixuPenroseContainmentStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuPenroseContainmentStructure.java#L49) |
| 归墟彭罗斯黑洞遏制场 | [`guixu_penrose_containment_field`](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreMachines.java#L85) | [GuixuPenroseContainmentStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuPenroseContainmentStructure.java#L41) |

## 同目录附带资源

项目资源目录共 20 份 `.mb`。上表中的 14 份参与成型，余下 6 份如下。

| 资源 | 当前证据 |
| --- | --- |
| [eternal_gregtech_workshop/extra.mb](../src/main/resources/assets/gt_shanhai/multiblock/eternal_gregtech_workshop/extra.mb) | 由 [EternalGregTechWorkshopRingBuffer](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/machine/EternalGregTechWorkshopRingBuffer.java#L40) 读取，供客户端环形渲染。额外模块成型使用 `module.mb`。 |
| [black_hole_containment.mb](../src/main/resources/assets/gt_shanhai/multiblock/black_hole_containment.mb)、[shanhai_nine_industrial.mb](../src/main/resources/assets/gt_shanhai/multiblock/shanhai_nine_industrial.mb) | 对应机器走 Java 内联入口。当前源码未发现对这两份资源的读取。 |
| [integrated_assembly_facility.mb](../src/main/resources/assets/gt_shanhai/multiblock/integrated_assembly_facility.mb)、[integrated_assembly_matrix.mb](../src/main/resources/assets/gt_shanhai/multiblock/integrated_assembly_matrix.mb)、[space_scaler.mb](../src/main/resources/assets/gt_shanhai/multiblock/space_scaler.mb) | 在山海当前 Java、Kotlin 和脚本范围内未找到读取入口，保留待确认。 |

另外，GTLAdditions 的 `assets/gtladditions/structures/rings/forge_of_the_antichrist_rings.bin` 由 [ShanhaiRingHelper](../src/main/java/com/dishanhai/gt_shanhai/client/ShanhaiRingHelper.java#L39) 读给 Ω 环形渲染。工作区 `docs/tc/结构映射/` 中还留有回响的 `.schem` 和 `.mb`。逐行比对发现该 `.mb` 与运行资源存在差异，归档以运行资源为准。

## 核对结果与审查事项

- 使用项目现有 `GTStructureTool verify` 核对 2 份生成 BIN 的完整元数据和每一行网格，通过。两份 BIN 的源 JSON SHA-256 和 CRC-32 均相符。
- 查阅本地发布 JAR 的实际条目，确认默认包只有摘星者使用内置 GTBS BIN。归墟的 GTLASB2 仍在包内。
- 逐个对照 64 个 GT 多方块注册 ID、图案工厂及对应资源。统计范围为当前项目的生产源码和资源、与这些入口直接关联的 GTLAdditions 依赖，以及上文点名的本地设计备份。AE 多方块、测试夹具、构建产物副本和整合包自定义结构不计入 64 项。
- 待审查后确定转换范围。若选择迁移，需逐结构核对坐标和方向、空气与通配符、控制器与能力仓限制，兼顾现有预览与渲染消费者。本次为文档归档，未执行游戏成型或预览验收。
