# 候光 · GTCEu 五态验收

目标：在山海创造物品栏和物品检索中识别同一候光材质的锭、粉、晶态与两种高温流体。适用于 GTSH 5.0、Forge 1.20.1、GTCEu 1.4.4。基线 `6e10a39c` 没有候光条目，不覆盖旧材质。

| 形式 | 权威词缀 | 简中 | 繁中 | English |
| --- | --- | --- | --- | --- |
| 锭 | `tagprefix.ingot` | 候光锭 | 候光錠 | Lumenweft Ingot |
| 粉 | `tagprefix.dust` | 候光粉 | 候光粉 | Lumenweft Dust |
| 晶态 | `tagprefix.gem` | 候光 | 候光 | Lumenweft |
| 液态，2,800 K | `gtceu.fluid.liquid_generic` | 液态候光 | 液態候光 | Liquid Lumenweft |
| 熔融，3,600 K | `gtceu.fluid.molten` | 熔融候光 | 熔融候光 | Molten Lumenweft |

GTCEu 该版本的晶态词缀只有 `%s`，直接显示材质名。两种流体共用材质，不共用图像。模型只引用原生 16×16 动画：单帧一游戏刻，76 帧一轮，关闭插值。采用修订的原版轮廓锭与细粒粉，晶态及两种流体使用同系列五态稿；不加载额外着色器。未引入新机器或手写工艺配方，合成、回收和摘星者替代路线不在本次验收范围。

## 接入位置与约束

- `DShanhaiFluids` 在原有材质事件中注册 `gt_shanhai:lumenweft`。主键 `LIQUID` 对应 `lumenweft`，`MOLTEN` 对应 `molten_lumenweft`。两者各指定自己的 `customStill`；同一状态的流动与静止共用该帧带。沿用 GT 生成的两只桶，不新增流体方块。
- `DShanhaiItems` 使用现有 `TagPrefixItem` 和 `GTItems.unificationItem`，只注册 `lumenweft_ingot`、`lumenweft_dust`、`lumenweft_gem`。三者共用候光的专属图标集 `gt_shanhai_lumenweft`，不替换其他材质的模型。
- GT 1.4.4 的锭和宝石属性互斥。这里绑定前缀，不赋予锭、粉、宝石加工属性。取物用 `ChemicalHelper.get(TagPrefix.ingot, material)` 等明确前缀的接口；不要依赖要求物性的 `getIngot/getDust/getGem` 或自动生成表 `GTItems.MATERIAL_ITEMS`。
- 配方文件和现有材质的标签不变。GTLAdditions 3.6.9Custom-fix1 的 `ChaosWeave` 已按 `#forge:ingots`、`#forge:dusts`、`#forge:gems` 各自生成 64 件换 24 个 `kubejs:scrap_box` 的配方，耗时 100 刻。若整合包保留这些配方、注册了废料盒且相应标准标签包含候光，候光三种固态也可作输入。不要为此替换通用标签或修改其他材质。

## 验收清单

- [x] 与候光源码包逐字节比对 13 份模型、贴图和动画描述。五条原生帧带每态 76 个不同帧，透明度逐像素恒定。源码包中的旧测试记录不代替当前构建。
- [x] 三语各新增一个 `material.gt_shanhai.lumenweft` 键，保留旧值；上表为按 GT 1.4.4 模板推导的译名。核对 GT 先创建流体、再初始化附属的顺序，以及附属材质注册表与山海创造栏使用同一个注册器。
- [ ] 在完整 5.0 源码和匹配依赖上运行 Gradle 编译、测试、发布包校验。确认最终 JAR 包含专属模型和帧带，三语键进入 `text_binary/lang.bin.xz`。
- [ ] 用隔离客户端核验创造栏、JEI 检索、三前缀正反映射及可用的物品与流体标签。读回两种流体的注册名、温度、图集位置和原生桶名，观察完整循环及客户端重载后的贴图。
- [ ] 在目标整合包的最终 RecipeManager 核实上述三条宽标签配方、脚本增删及实际输入，排除未预期的自动加工。此处不验证尚未设计定稿的候光专属工艺。
