# 巨构微缩模型

当前候选为 GTSH 5.0.1.Alpha.2，Minecraft 1.20.1，Forge 47.4.16。千载星辰、举星者、摘星者和坠星天矛的展台各占一格，放置后自动播放。右击暂停，再次右击从暂停位置继续。开启「减少动效」会让本机显示静止画面，不会切换其他玩家看到的播放模式。只有底座有碰撞体积，准星也可以选中上方模型。

## 获取

| 模型 | 制作入口 | 材料 | 耗时 |
| --- | --- | --- | --- |
| 千载星辰 | [千载工程](../src/main/resources/data/gt_shanhai/recipes/millennium_engineering/millennium_miniature.json) | 控制舱外壳、星核网架、日冕层、反射内衬各 1 件，超突变活性焊料 144 mB | 40 刻 |
| 举星者 | [装配机](../src/main/resources/data/gt_shanhai/recipes/assembler/heliolift_miniature.json)，电路 21，电路保留 | 举星者龙骨、钛甲、超导结、聚焦孔各 1 件，铋铅合金-140 共 144 mB | 40 刻 |
| 摘星者 | [归墟摘星模块](../src/main/resources/data/gt_shanhai/recipes/star_lifting/star_lifter_miniature.json)，接入已成型的归墟视界枢核 | 摘星者承力梁和装甲各 16 件、接合件 8 件、恒星捕获层 1 件，时空和磁流体约束恒星物质各 144 mB | 80 刻 |
| 坠星天矛 | [UHV 装配机](../src/main/resources/data/gt_shanhai/recipes/assembler/starfall_spear_miniature.json)，2,097,152 EU/t，电路 31，电路保留 | 坠星天矛承力装甲、发射环、聚能发射器、方尖碑各 1 件，铋铅合金-140 共 144 mB | 40 刻 |

每次制作产出 1 件。摘星者使用建造配方，尚未建立恒星共鸣时也可查询。其物品列入 [JEI 摘星工程系列](jei-engineering-series.md) 的「微缩模型」分类，举星者可以直接按物品名称查找。四座展台均为装饰方块，不参与生产、结构成型或恒星绑定。坠星天矛只演示发射过程，不连接火控台，也不消耗能量或生成弹体。

有命令权限的本地测试可使用以下命令。

```mcfunction
/give @s gt_shanhai:millennium_miniature
/give @s gt_shanhai:heliolift_miniature
/give @s gt_shanhai:star_lifter_miniature
/give @s gt_shanhai:starfall_spear_miniature
```

## 运行与兼容

- [方块注册](../src/main/java/com/dishanhai/gt_shanhai/common/block/DShanhaiBlocks.java)为四个模型分别保留方块、物品及方块实体 ID。[展台](../src/main/java/com/dishanhai/gt_shanhai/common/block/StellarMiniatureBlock.java)共用交互和碰撞逻辑。[播放状态](../src/main/java/com/dishanhai/gt_shanhai/common/block/StellarMiniatureBlockEntity.java)保留千载星辰已有的 `dynamic`、`AnimationTicks` 和 `AnimationAnchor`，由服务端在放置和切换时写入。无每刻方块实体更新。
- [举星者](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/heliolift/HelioliftMiniatureRenderer.java)以 O 型恒星、蜂巢外壳、八束光和双舱展示完成形态。近景复用世界光学着色器和舱段几何，不查询邻近区块。超过 8 格、光影管线接管渲染目标或着色器不可用时，使用物品中的投影部件，围绕同一中心旋转。
- [摘星者](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMiniatureRenderer.java)共用原巨构的星体和四重环网格，四环沿原有轨迹运动。放置后，恒星使用[整机的等离子着色器](../src/main/resources/assets/gt_shanhai/shaders/core/star_lifter_plasma.fsh)绘制光球和日冕。环面发光、采集器和流束使用各自的结构着色器。两座展台的投影可见距离上限沿用千载星辰的 32 格。
- 物品模型各自组合底座与投影。简中、繁中和英文新增举星者名称、提示和两条操作回执。摘星者草案英文名称由 `Star Lifter Megastructure Miniature` 改为 `Star Harvester Megastructure Miniature`，与现有系列一致。千载星辰原文和注册名均保留。

## 举星者与摘星者复验入口（5.0.1.Alpha.1）

基线为 `9202305837bf8523715f07f483568021b5e919b6` 和工作区已有的摘星者草案。基线主包 SHA-256 为 `e2e10af309382ca1978ebb4fea2ff1ae57954b24cd806521fe80951067419d4c`。测试使用同一离线单人世界的独立副本，简中、1920 × 1200、GUI Scale 4 与 2。先将千载星辰、摘星者依次放在主世界 (114, 205, 112)、(112, 205, 112)，候选另在 (110, 205, 112) 放置举星者。基线 14 张截图留在本机 `build/mm29/before2/game/screenshots/`。

以[开发交付流程](development-delivery.md)区分主包验证、自动回归、客户端检查与实例部署。候选需在客户端与服务端配套使用，独立前置为 Kotlin for Forge 4.12.0。

## 2026-12-29 验证记录

在独立构建目录按上述基线合入两座微缩相关改动，保留摘星者草案，排除并行的坠星天矛。以 JDK 21、Gradle 8.8、FULL_NATIVE 构建。编译使用 SHBUI 1.0.18 dev、SHCLIB 0.4.2 以及隔离环境中的 Embeddium 0.3.31。实机模板使用 SHBUI 1.0.19。没有改动日用实例。

- 主包 `gt_shanhai-5.0.1.Alpha.1.jar` 通过 `releaseJar` 和 `verifyModJar`。加载包 SHA-256 为 `b30c81c21d186345be6e5cb47e9d274c99ca78be3fc6b4209e90da559bf09b36`。从包内解码三语语言档和装配机配方档，核对物品与方块模型、投影 OBJ、掉落和摘星工程配方，均与候选输入一致。
- 专项回归通过 22 项，另有 13 项 OpenGL 测试通过，1 项参考图导出未启用。验证了前景遮挡、相同时间的画面复现、投影边界以及绘制展台前后整机画面一致性。
- `fullTest` 通过。JVM 共 5,707 项，5,674 项通过，33 项跳过，0 失败。另通过 19 项 Rust、84 项 Python 和 12 项 Node 测试，以及结构回读与 JNI 探针。语言检查覆盖 13,936 个键、106 份 UKN 资源和 93 页 GuideME，0 错误。首轮缺少 SHBUI 源码的相对路径，已在隔离目录补齐同一依赖快照。摘星者档案测试改用真实的 12 个分级部件，保留逐项翻译、页面和版式断言，同时确认三种展品均不套用部件档案。
- 隔离客户端从该 JAR 加载三个渲染器。生存模式分别手持物品放置，空手对准投影右击两次。比对两端的播放标志、暂停刻数和锚点。最终复测中，摘星者在第 473 刻、举星者在第 641 刻暂停，两者均停留 75 刻，恢复后 14 刻分别读到 487 和 655。近景画面中央 640 × 468 像素区域，两件展品各自的暂停帧差异均为 0，恢复后均有变化。
- 核对 GUI Scale 2 与 4 热栏、约 9.5 至 9.7 格远景、举星者减少动效与恢复、客户端资源重载，并在生存模式调用玩家采收逻辑，每座各得到 1 个对应物品。服务端配方管理器能查询两条配方。
- 最终场景 `build/mm29/after3` 中，三种物品在山海创造栏各出现 1 次。客户端正常退出，保存 31 张截图。加载来源与交互记录见该目录的 `results.json`，画面差异见 `pixel-counts.json`。前两轮验收分别遇到检查脚本变量重名和跨区块放置时未读到支撑方块，调整脚本变量并确认两端地台就绪后，使用同一主包完成全流程。

## 2026-12-29 摘星者微缩恒星

以同一提交上的双展台候选包 `b30c81c2…9bf09b36` 为对照，沿用上面的世界副本、坐标、语言、分辨率和两档 GUI Scale。对照图为 `build/mm29/after3/game/screenshots/star_lifter-moving-a.png` 与 `star_lifter-moving-b.png`。

[绘制入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRenderer.java)使用 T1 运行演示状态。星面自转、对流、日冕、四环和采集流束共用展台播放时间。演示只在本地取样，不连接生产设备。光球基准半径为 0.1479 格。受光、日冕和流束起点共用[半径控制器](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarRadiusController.java)的计算结果。物品栏模型、配方和存档格式不变。

1. 先绘制[环面材质和发光纹路](../src/main/resources/assets/gt_shanhai/shaders/core/star_lifter_observation.fsh)、[采集器](../src/main/resources/assets/gt_shanhai/shaders/core/star_lifter_rig.vsh)和光球。随后由整机的日冕程序读取[局部深度副本](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaDepth.java)，最后绘制[采集流束](../src/main/resources/assets/gt_shanhai/shaders/core/star_lifter_streams.vsh)。退出时还原视图矩阵、采样器和三个纹理单元。
2. 世界恒星特效、动态材质及采集流束分别沿用现有选项。关闭世界恒星特效或星面着色器不可用时改用贴图星体。光影管线接管时，星体与四环均走原贴图路径。投影直径估值低于 16 像素或目标缺少深度附件时省略体积日冕。
3. 首轮近景仅绘制星面。后续补入日冕和结构着色器。在本机 OpenGL 3.3 核心模式下，查询 `GL_DEPTH_BITS` 返回 `GL_INVALID_ENUM`。改为检查当前帧缓冲的深度附件类型，分别验证了默认、有深度附件和无深度附件的渲染目标。

### 双特效复验

最终加载的主包 SHA-256 为 `bff0df7b523c9c08ba62127e66688361e46d85884f7f304d08e245b2c081ed82`。与双展台基线相比，5 个渲染类有逻辑改动，3 个内部类仅调试行号改变。包内其他条目逐项一致。编译与实机依赖同上。隔离客户端 `build/mm29/after5` 正常退出，保存 44 张原始截图，未替换日用实例。

- `releaseJar`、`verifyModJar`、`fullTest` 通过。JVM 5,676 项通过，33 项跳过，0 失败，含[展台光球与采集流测试](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMiniaturePlasmaTest.java)。Rust 19 项、Python 84 项、Node 12 项均通过。语言检查 0 错误。
- 保持机位不动，空手右击使展台停在第 483 刻。依次关闭采集流束、世界恒星特效、动态材质，再依次恢复恒星、材质、流束。暂停共 219 刻，恢复后第 15 刻读到 498。客户端和集成服务端的播放状态、锚点与暂停刻一致。在画面中央的 640 × 468 区域，暂停前后两张静止帧、开关复原前后、开启「减少动效」后的两帧，三组各自差异均为 0 像素。
- 同刻只切换世界恒星特效，星缘外无遮挡背景的 3,339 个样本全部增亮。半径 150 像素以外的 228,839 个样本无变化。前景环梁的 484 个样本单通道最大差异为 1。只切换动态材质，中央区域 24,459 个像素变化。只切换采集流束，2,506 个像素变化。比较的是同一候选的特效开关，关闭动态材质时仍有基础受光。
- `fx-gpu.json` 汇总客户端 GPU 记录。资源重载后的近景取样中，星面、局部深度复制、日冕、采集器、流束和粒子各有 50 次记录。关流束时保留星面和日冕，再关恒星时仍有采集器。两座展台的恢复播放、约 9.5 格远景、物品栏、创造栏、配方表及生存采收均已复核。

## 坠星天矛微缩模型（5.0.1.Alpha.2）

### 尺寸与光效

- [展台绘制](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearMiniatureRenderer.java)和[物品绘制](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearMiniatureItemRenderer.java)复用[整机网格与着色器](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearRenderer.java)。保留 73,340 个三角面、O 型蓝白恒星、双聚焦环、门闪和尾焰。展台使用独立播放时钟，每 160 刻循环一轮，前 100 刻演示蓄能、发射和衰减，后 60 刻间歇。环组与星面连续运动。物品显示第 40 刻的静止画面。
- 投影沿底座对角线布置。将缩放系数从 0.011 调为 0.01232，等比放大 12%，并将中心偏移从 15 调为 16.5 个模型单位。星心至门心的实际距离从 0.715 格增至 0.8008 格。底座和碰撞形状保持原样。天矛方块实体的渲染范围在水平方向各预留 1/16 格，避免边缘的尾焰和门闪过早消失。
- 32 格内使用同一套整机网格。[局部超采样](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallMiniatureSamples.java)先复制前景颜色和深度，在半浮点颜色缓冲中绘制。投影区域长边不超过 384 像素时每像素取 16 个样本，不超过 1280 像素且面积不超过 1,048,576 像素时取 4 个样本。过近、过大或目标不适配时直接绘制精模。光影管线接管或整机渲染不可用时使用[备用投影](../src/main/resources/assets/gt_shanhai/models/item/starfall_spear_miniature.json)。
- 物品渲染器等到模型烘焙时才读取方块 ID。此前在客户端加载事件订阅类时读取 ID，会早于 GT 插件设置创造栏，导致四件展品都未进入山海创造栏。

### 新增文案

三语各新增四个键，旧版无对应文案。名称键为 `block.gt_shanhai.starfall_spear_miniature`，提示和两条回执沿用千载星辰的交互用语。

| 语言 | 名称 | 提示 | 动态与静态回执 |
| --- | --- | --- | --- |
| 简中 | 坠星天矛·巨构微缩模型 | 右击切换动态与静态显示。开启「减少动效」后，模型保持静止。 | 巨构微缩模型已启用动态显示。／巨构微缩模型已切换为静态显示。 |
| 繁中 | 墜星天矛·巨構微縮模型 | 右鍵點選可切換動態與靜態顯示。開啟「減少動效」後，模型保持靜止。 | 巨構微縮模型已啟用動態顯示。／巨構微縮模型已切換為靜態顯示。 |
| 英文 | Starfall Spear Megastructure Miniature | Right-click to switch between animated and static views. Reduced motion keeps the model still. | Megastructure miniature animation enabled. / Megastructure miniature set to static display. |

### 复验环境

以 `c584d4ccc1b402aebfbd629a00cecbb23c070dfa` 和当时工作区中的天矛本体、展台为起点，独立冻结构建输入。对照[整机发射画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/fit-beam.png)（1920 × 1080，GUI Scale 4）和 `build/mm29/after5/game/screenshots/pair-a.png`。放大前高精度主包 SHA-256 为 `e5fc4d4cd3b386e06364a0b15ff8ad7c2102cd799e6d550f13e6dbfe3b3dfb02`。对应的 `after7` 仅用作视觉对照，创造栏检查未通过，第一人称手持画面下沿有裁切。

复用离线世界副本与前述三个坐标，在 (108, 205, 112) 放置坠星天矛。简中，1920 × 1200，GUI Scale 4 和 2。主视角眼位 (108.5, 205.62, 111.45)，偏航 0°，俯角 2.18°。用空手准星交互检查播放状态。另在暂停后设置 `AnimationTicks`，固定相位比较发射画面。此项只验证演示效果，不触发整机火控。

放大版首轮构建通过 `releaseJar`、`verifyModJar` 和 `fullTest`。随后调整左右手位置、延迟物品模型初始化并补充加载测试。最终隔离候选为 `build/mm29/spear-12/gt_shanhai-5.0.1.Alpha.2.jar`，SHA-256 为 `7c345832278d37b9861d2dc8f40caca74fd307752d76f1f097d389c243fefa88`，协议 56。最终包已通过打包和完整性校验。按要求缩减测试，停止后续全量回归与离线客户端，未部署。新尺寸同机位实拍、左右手、创造栏和重载仍待最终版复验。

## 待复验

独立多人专服的权限与同步、重启和旧存档迁移、实际机器投料与产出、光影包开启时的渲染和 8 格切换仍待实机验证。
