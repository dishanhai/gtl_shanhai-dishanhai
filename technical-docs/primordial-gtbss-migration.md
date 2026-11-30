# 原初系列成型图案迁移

2026-11-29 · 山海 Forge 1.20.1 · GTCEu 1.4.4

原始终焉引擎和 34 个原初模块，包括原初太虚宇宙锻炉，现从山海的 GTBSS 资源加载成型网格。21 个结构工厂通过 [PrimordialStructureTemplates](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/PrimordialStructureTemplates.java) 共享两份不可变布局，并为每次链接创建独立的 GT 图案构建器。各机器继续在原先的工厂中绑定控制器、材料、空气、通配格和仓口。

| 山海布局 | GTLAdditions 3.6.2Custom 来源 | 尺寸（行宽 × 行数 × 层数） | GT 图案方向 | JVM 生成 BIN |
| --- | --- | --- | --- | ---: |
| [`primordial_omega_engine.json`](../src/main/resources/assets/gt_shanhai/multiblock/primordial_omega_engine.json) | `forge_of_the_antichrist.bin` | 127 × 29 × 187 | LEFT、DOWN、BACK | 12,867 字节 |
| [`primordial_omega_engine_module.json`](../src/main/resources/assets/gt_shanhai/multiblock/primordial_omega_engine_module.json) | `forge_of_the_antichrist_module.bin` | 7 × 7 × 13 | LEFT、UP、FRONT | 350 字节 |

源模板位于依赖 JAR 的 `assets/gtladditions/structures/multiblock/`，其模组元数据标注 LGPLv3.0。转换时按 GTLASB3 记录的轴顺序恢复原始层、行和列，再写入 GTBSS JSON。来源随 JSON 元数据进入编译后的 BIN。

[GTBSS 打包](../gtbss.gradle#L150)在默认 AUTO 模式内置两份原初 BIN，并保留 JSON 降级源。BIN_ONLY 模式只打包对应 BIN。GTLAdditions 仍为工程提供无线供能、无线配方、模块位置计算与环形渲染资源。世线剥离震荡发生器隶属终焉创始现实修改矩阵，归墟附属模块也有各自的加载入口。相关条目见[迁移前盘点](gtbss-unmapped-structures-20261129.md)。

## 验证

- `verifyGTStructures` 通过，对四份生成 BIN 的 JSON 元数据及每一行网格完成比对。
- 原初及 GTBSS 定向回归共 363 项通过。新模板测试将两张布局合计 689,358 格与原始 GTLASB3 逐行比对，并检查两套方向及构建器实例独立性。21 个调用方的谓词段与基线一致。
- 默认 AUTO 的 `releaseJar` 与 BIN_ONLY 的 `reobfJar` 均成功。JAR 条目、来源指纹及 CRC 已核对，BIN_ONLY 中四份 GTBS 均存在且对应 JSON 均已排除。
- 本次未在游戏内实测成型、模块挂载和 JEI 预览。构建在隔离输出目录完成。
