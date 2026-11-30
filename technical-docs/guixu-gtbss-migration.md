# 归墟系列结构迁移至 GTBSS

## 范围

四个归墟多方块注册项改用山海结构资源。视界枢核使用自己的布局，三个子机复用原初模块布局，并分别绑定原有的方块与仓室谓词。

| 注册 ID | GTBSS 布局 | 成型入口 |
| --- | --- | --- |
| `guixu_vision_core` | [guixu_vision_core.json](../src/main/resources/assets/gt_shanhai/multiblock/guixu_vision_core.json) | [GuixuVisionCoreStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreStructure.java) |
| `guixu_kerr_singularity_engine` | [primordial_omega_engine_module.json](../src/main/resources/assets/gt_shanhai/multiblock/primordial_omega_engine_module.json) | [GuixuPenroseContainmentStructure](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuPenroseContainmentStructure.java) |
| `guixu_star_lifting_module` | 同上 | 同上 |
| `guixu_penrose_containment_field` | 同上 | 同上 |

主机网格直接转换自山海此前随包发布的 [GTLASB2 模板](../src/test/resources/assets/gtladditions/structures/multiblock/guixu_vision_core.bin)，现将它作为测试对照。GT 图案网格为 131 × 135 × 148（列、行、层），对应造型坐标 148 × 135 × 131（X、Y、Z）。全网格有 2,617,380 格，其中 25,981 格为非空格符号，包含一个控制器和 24 个模块槽。主机方向为 `RIGHT, DOWN, FRONT`，子机方向为 `LEFT, UP, FRONT`。

成型、[湮灭范围](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuAnnihilation.java)和[结构闪电](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/hostfx/GuixuStructureLightning.java)共读同一份布局。湮灭索引与闪电采样直接使用 GT 图案轴序，保留原有世界坐标换算。子机沿用原初系列已迁移的 7 × 7 × 13 模板，克尔子机只在对应位接受物品仓，其余两个子机也接受流体仓。GTLAdditions 仍提供部分仓室、物品和玩法接口。

## 构建和验证

- JVM 生成的枢核 `guixu_vision_core.gtstructure.bin` 为 14,529 字节。`verifyGTStructures` 完成五份资源的元数据与逐行往返校验。
- 归墟、原初系列及 GTBSS 相关测试共 545 项全部通过。旧网格作为测试输入，覆盖新旧逐格相等、控制器与全部模块槽坐标、四个水平朝向、翻转时的湮灭范围和闪电表面取样。
- 实际检查了 Forge 1.20.1 `4.9.5.Alpha.1` 的默认 `AUTO` 发布包与 `BIN_ONLY` 重混淆包。默认包包含枢核、原初模块的 GTBS BIN 和对应 JSON，纯 BIN 包内的两个二进制与默认包逐字节一致。旧枢核模板仅出现在测试资源目录。
- 游戏内成型、子机挂载、JEI 预览与视觉效果验收已列入 `TODO.md`。
