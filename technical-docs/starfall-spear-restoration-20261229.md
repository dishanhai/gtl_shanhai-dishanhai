# 坠星天矛 · 展示巨构与分段施工

**GTSH 5.0.1.Alpha.1 · Forge 1.20.1 · 2026-12-29**

整机占 **350 × 97 × 97 格**，四种建材加主控共 **32,293 格**。本页记录隔离展示版。完成四段后，主手空手右击主控可播放 100 游戏刻的蓝白恒星发射演示。两道聚焦环在待机和发射时持续旋转、沿炮轴往复。演示不接生产配方，不生成弹体，不破坏世界，也不伤害实体。四段可分开施工、编辑，展示版主控只判定整机，无升级进度或阶段配方。工作树中另行开发的火控、供给和微缩模型不在此包内。

[施工说明与蓝图](../design/starfall-spear/construction/README.md) · [Blender 5.3 场景](../design/starfall-spear/Starfall-Spear.blend) · [参考机位](../design/starfall-spear/starfall-spear-reference.png) · [全景](../design/starfall-spear/starfall-spear-preview.png)

![Forge 隔离客户端中的坠星天矛，光束已通过两道聚焦环](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/fit-beam.png)

## 从构件到整机

[布局](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starfall/StarfallSpearLayout.java)同时定义施工坐标、角色、分期和必空区。[结构判定与预览](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starfall/StarfallSpearStructure.java)共享这些数据。北向时长轴为 X，主控位于全域最小角的 `(125, 23, 16)`，星心相对主控为 `(0, 25, 32)`，光束朝东。转向时整机跟随主控水平旋转。主控 ID 为 `gt_shanhai:starfall_spear`。

| 施工段 | 方块增量 | 模型增量 | 三角面增量 | 成型模型组 |
| --- | ---: | ---: | ---: | --- |
| 1 主环与支架 | 12,761 | 50 | 14,976 | `stator` 和 `orbit_0…5` |
| 2 七根方尖碑和喷口 | 3,227 | 14 | 39,536 | `obelisk_core_0…6` 和 `obelisk_hull_0…6` |
| 3 上下炮板 | 14,853 | 14 | 5,212 | `barrel_top` 和 `barrel_bottom` |
| 4 聚焦环与星门 | 1,452 | 51 | 13,616 | `focus_0`、`focus_1` 和 `gate` |
| 整机 | 32,293 | 129 | 73,340 | 26 组、43,905 个顶点 |

- 承力装甲 19,512，发射环 8,583，聚能发射器 1,404，方尖碑 2,793，另有主控 1 个。四种专属建材使用各自的 [32 × 32 像素稿](../design/starfall-spear/blocks/)，保留独立掉落与镐类标签。六道转环属于成型模型，无需铺设动态方块。
- 结构认证覆盖 32,293 个占位和 15,850 个必空格。其余 3,245,007 格不约束。固定布局复用 [PrimordialStructurePattern](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/PrimordialStructurePattern.java) 的稀疏匹配。光路中的纯空气区块也要加载，控制器不申请强加载票。
- [主控](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starfall/StarfallSpearMachine.java)继承展示用多方块控制器，保留 UHV 等级标签。取消早期草稿的 `STAR_LIFTING` 接口。启动前服务端复核结构，只同步起始刻。演示中再次点击不会重启计时。结构失效或卸载时停止，修复后回到待机。
- GTLCore fix5 在部分仓位变化时跳过复核。旧版实测将 LV 输入总线放入光路后仍能播放。现由天矛自己的 `SpearState` 对认证格中的 GT 机器触发已有重试流程。没有调整其他机器的仓位策略。

## 还原依据与边界

本机《群星》奇观扩展 `! Age of Wonder`，Workshop `2660548454`。核对 `gfx/models/ships/megastructures/starfall_spear/` 下的实体链、模型定义和特效时序。实体定义 `starfall_spear.asset` 的 SHA-256 为 `6364fab40f088dec9f4b62ed941e0554c0b0f62a61f68e61f265647f45db5202`。参考图为用户提供的 1861 × 604 蓝白恒星画面。工坊文件仅供本地读取核对。

[装配程序](../design/starfall-spear/assembly/assemble.py)以工作区已有的草稿部件和 UV 为起点，按成品实体 `starfall_spear_04_entity` 对齐七根方尖碑、主炮和主环。源缩放 1.3，展示换算每单位 2.6 格，合计 3.38 格。两道聚焦环和星门的挂点位于星心沿 +X 方向 36、42、65 个局部单位。六转环分三轴，周期为 40 和 60 秒。

[装配清单](../src/main/resources/assets/gt_shanhai/models/obj/starfall_spear/starfall_spear-source.json)区分了源数据与图像估算。星半径 5.9、两聚焦环半径 3.42 和 1.71、星门半径 4.81 由参考图估算。环、门、夹具和动态光效有程序补建部分。展示主控只播放图示蓝白恒星效果，未加入原音效或毁星事件。两种引擎的反射、曝光、星空背景和光晕有差异，未达到逐像素 1∶1。施工范围不含尾流和门闪在空气中的延伸。

## 双环运动

奇观扩展 `starfall_spear.asset` 第 172–200 行为大、小聚焦环指定同一个 `interstellar_assembly_01_stage_1_mesh`，播放速率和缩放各不相同。本机《群星》的可见环体绑定到 `ring_2`。其 `interstellar_assembly_01_stage_4_idle.anim` 在约 20.791667 秒内转两圈，源动画 SHA-256 为 `2e032880f4a2c14896d88f122fb8be7ff13a1a3532e87ed5a29d303a9ad80bda`。

| 部件 | 速率 | 缩放 | 20 TPS 下每圈 | 从静止挂点向星心的最大行程 |
| --- | ---: | ---: | ---: | ---: |
| 大环 `focus_0` | 0.5× | 0.30 | 20.791667 秒 | 1.173076 格 |
| 小环 `focus_1` | 1.5× | 0.15 | 6.930556 秒 | 0.586538 格 |

两环都按右手系绕 +X 正向转动。保留展示版原挂点，只施加相对于绑定姿态的位移。先向星心靠近，再向星门退回，换向时减速至零。[运动采样](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearFocus.java)独立按 2,495 游戏刻取模，避免光球的 240 秒时钟回绕造成跳转。待机与发射共用世界时间，触发演示不会重置转角。开启减少动效后双环停回绑定姿态。

每帧通过同一组 `FocusPose` 数据驱动金属环、两片透镜、光束增强位置和到达判定。以源动画首尾闭合的 312 个采样点作对照，最大角差 0.00288°，相对位移最大误差 0.000028 格。此误差只衡量运动曲线，不计环体形状和静止挂点的差异。另取 39,921 个时点测得两环最小轴距约 17.52 格。

## 材质和发射

[客户端入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearRenderer.java)复用项目的网格上传和渲染状态管理。主体 4 批、光球 1 批、加色光效 1 批。只在模型绘制成功后遮蔽该控制器对应的施工格，主控仍能交互。拆解、资源重载或渲染失效时恢复方块显示。

- [金属与光球](../src/main/resources/assets/gt_shanhai/shaders/core/starfall_spear.fsh)分开计算原 UV 纹理梯度和局部加工纹路。凹槽、倒角、格栅、沉孔与拉丝改变表面法线、遮蔽和粗糙度。窄线随像素覆盖率衰减。方向反射、星心补光和高光压缩保留内环细节。光球以三维流场生成卷动纹理，靠近边缘时渐亮。
- [光学部件](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/starfall/StarfallSpearOptics.java)和[光效着色器](../src/main/resources/assets/gt_shanhai/shaders/core/starfall_light.fsh)复用 28 个四边形，开启深度测试，叠加光效不写深度。待机只显示日冕。发射时七路喷口电弧和尾流伴随聚能启动，光束前沿依次带动炮板与两道聚焦环的金属补光，最后在星门形成旋涡与径向闪光。
- [时序](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starfall/StarfallSpearPulse.java)从服务端确认时算起。第 20 刻开始出束，第 30 刻抵达星门，第 31 刻门闪最强，第 88 刻开始衰减，第 100 刻回到待机。开启减少动效后停转、抑制闪光、降低亮度并使光束整体渐显。

## 编辑与分件复核

在 Blender 5.3 中选中 `SS · 装配阶段 1–4`，修改自定义属性 `stage` 可累计显示 50、64、78、129 个机械件。A 机位对齐参考图，B 为完整结构，C 自星门回望，D 为侧面，E 观察双聚焦环。20 fps，时间线共 2,495 帧。第 1 帧对应第 0 刻，第 32 帧门闪最强，第 41 帧观察稳定光束，第 101 帧恢复待机。小环在第 70 帧、大环在第 208 帧附近靠近星心。第 416 帧附近两环接近初始挂点。时间线长度按双环周期选择，六道内转环的周期另算。贴图已内嵌。Eevee 节点与游戏 GLSL 各自实现对应光效。

[分件程序](../design/starfall-spear/assembly/cuts.py)保留星心为共同原点。OBJ 使用 Y 向上、+X 朝向星门，Blender 对应 `(x, -z, y) × 3.38`。各段为增量。清单 `piece_id` 对应拆件清单的 `id`，`model_group` 对应 `part`。两种粒度的 OBJ 都经过逐面重组检查。施工格对应部件组，不能把一个机械件直接等同为一个方块。

装配与分件检查按原始字节核对模型。天矛的 OBJ、MTL 与装配清单固定为 LF，避免 Windows 检出后哈希改变。已在独立目录以 `core.autocrlf=true` 检出 22 份相关文件，原件哈希均一致。重新装配得到相同的 OBJ、MTL 和清单。

## 远端命中预演

另开 [Starfall-Impact.blend](../design/starfall-spear/impact/Starfall-Impact.blend)，用场景菜单切换「星系 · 恒星命中」和「行星 · 穿透大气」。这是独立的可编辑场景，没有绑定控制器、网络事件、结算、存档或游戏世界。两套场景均为 20 fps，第 1 帧为各自事件起点。未规定它与本地门闪之间的传播延迟。

| 场景 | 参考时序 | 预演表现 |
| --- | --- | --- |
| 星系 | `starfall_spear_o_effect.asset` 第 105–135 行及 `AOW_o_hit_file.asset` 的粒子起始时间 | 第 1 帧虫洞出束，第 11 帧在恒星表面形成爆闪、放射线与扩散波 |
| 行星 | `starfall_spear_o_effect.asset` 第 141–180 行 | 先展开虫洞，第 21 帧同时出束、形成暗核并触发大气冲击波 |

按展示需要重新绘制星体、云层、电弧和涡流，第 81 帧开始衰退，第 101 帧复位，第 121 帧仍保持复位。可用 [场景脚本](../design/starfall-spear/impact/impact_scene.py) 重新生成，用 [检查脚本](../design/starfall-spear/impact/impact_check.py) 核对 107 个驱动、光束长度和接触时点。两场景分别检查 247 个时间点。1920 × 1080、24 采样的输出中，每个场景的第 0、101、121 帧解码后 RGB 完全一致。

[实时预演](../design/starfall-spear/impact/README.md)另用 GLSL 表现球面冲击波、虫洞、日冕和云层。独立计时从第 0 刻开始，对应 Blender 第 1 帧。常规模式下暗核仅出现在行星上。减少动效时光束整体渐显，取消峰值闪光，停止云层、波前和虫洞旋转。着色器留在设计目录，展示包没有注册它。

## 复核命令

在仓库根目录执行，生成新场景时请使用尚不存在的输出路径。装配程序可额外传入 `--source` 和本机工坊项目目录以核对挂点。

```bash
python -B design/starfall-spear/construction/export.py --check
python -B design/starfall-spear/construction/builder_export.py build/starfall/builder
python -B design/starfall-spear/assembly/assemble.py --output build/starfall/rebuilt
python -B design/starfall-spear/assembly/cuts.py --output build/starfall/parts
python -B design/starfall-spear/assembly/cuts.py --output build/starfall/parts --verify-only
blender --background --factory-startup --disable-autoexec --python-exit-code 3 --python design/starfall-spear/assembly/scene.py -- build/starfall/preview.blend
blender --background --factory-startup --disable-autoexec design/starfall-spear/Starfall-Spear.blend --python-exit-code 3 --python design/starfall-spear/assembly/check.py
blender --background --factory-startup --disable-autoexec design/starfall-spear/impact/Starfall-Impact.blend --python-exit-code 3 --python design/starfall-spear/impact/impact_check.py
```

## 实机与回归记录

固定基线 `9202305837bf8523715f07f483568021b5e919b6`，在已核验的上版展示快照 `b0cd9249…` 上更新 15 份视觉输入。隔离渲染器调用现有四参数展示重载，使用 O 型光谱和零储能，保留手动触发。构建输入 9,410 项，清单 SHA-256 为 `32df32659b3abb8a6253159e2cd5e74cda7bc7ec391307c844f3f0227297f31c`。

两次 Gradle 任务均退出 0。打包后的主树一致性检查因并行编辑返回 1。复核时 15 份视觉输入中有两份存在额外变化。主树 `StarfallSpearMesh` 增加加载画面所用的共享几何构造器，`StarfallSpearRenderer` 增加微缩模型释放、加载画面的独立绘制与分层开关。隔离包未带入这些功能。已按冻结清单核对构建输入、实机副本及类加载来源。下列游戏结果只覆盖这份隔离展示包。专案文档和设计交付物不进入运行 JAR。

| 检查 | 结果 |
| --- | --- |
| `FULL_NATIVE fullTest` | JVM 共 5,753 项，5,720 项通过、33 项跳过、0 失败，天矛 53 项全通过 |
| `BUILD_NATIVE releaseJar` | `verifyEasterEggPackaging`、`verifyModJar`、`verifyGTStructures` 通过。核对安装副本、实际类加载来源、三语各 14 个键、8 张贴图的 RGBA 和两套着色器接口 |
| 施工文件 | 7 份 Sponge v2 文件逐格回读。5 份 Java NBT 和 5 份 Litematic 经 Builder MCP 逐格核对，四段无重叠且并集等于整机 |
| Blender 5.3.1 | 重开核对 129 件、73,340 个三角面、UV、镀层、内嵌贴图、四期显隐、121 帧发射和 530 个双环姿态。五机位和分期共 13 张复验图，补光取消投影后未再出现阴影缓存溢出 |
| 离屏 OpenGL | 包内资源与隔离源码各 355 帧、240 项检查全部通过，两次 RGB 及 5,680 条参数回读一致。包含穿环、门闪、减少动效、时钟回绕和额外光谱输入。其他光谱与储能仅通过离屏传参测试 |
| 双环顶点 | 隔离版与工作树着色器分别回读 36 组姿态、163,548 个顶点。透镜中心与实测金属环中心的最大偏差小于 0.000011 模型单位 |
| 远端独立预演 | OpenGL 3.2 编译、链接与 RGBA32F 回读通过。四种画幅共 388 帧，覆盖起束、爆闪、行星暗核、衰退、减少动效和复位。未接入游戏 |
| 三段静音视频 | 双环 840 帧、40 fps，使用候选包的模型和 GLSL 离屏绘制。两段远端各 101 帧、20 fps，使用 Blender Eevee。各抽 6 帧解码对照原渲染，RGB 平均绝对误差均低于 1.4 个灰阶，峰值信噪比均高于 38.8 dB |
| 离线 Forge 客户端 | 1.20.1 / 47.4.16，1920 × 1080，GUI Scale 4，简中，垂直视场角 62°，视距 13 区块。69 张截图和相机记录通过，客户端退出码 0，已确认进程结束 |
| 离线查看器 | Chrome 159 断网环境，宽度 320 至 1,440 像素。验证暂停、变速、逐帧定位、关键帧跳转、两种远端渲染方式切换、减少动效和复位。未发出外部请求 |
| 装配包 | 解压后重开两份工程，从包内脚本重新生成主工程、两套远端场景和分件。主工程再次核对 530 个姿态和 121 帧，远端两场景分别核对 247 个时点。Blender 5.3.1 提示部分节点接口将在 6.0 调整，未验 6.0 |

本次离线交付目录中的 `Preview.html` 与三段视频应放在一起。双环视频的画面编号从 0 起算，位移曲线来自同帧 `FocusPose` 回读。第 383 帧和第 385 帧分别为光束前沿首次越过大环和小环平面的采样，间隔 0.05 秒。远端视频和实时着色器共用各自的本地时间点。查看器不向游戏发送指令。

正式候选 `gt_shanhai-5.0.1.Alpha.1.jar` 的 SHA-256 为 `0e6e14e0b7c8354cd9ccb6eb41ff699b216b68919a0659e7e774eb11f99e8591`。KotlinForForge 4.12.0 为独立依赖。SH-Better-UI 编译版本 1.0.18-dev、隔离运行版本 1.0.19，SH-Common-Lib 0.4.2，GTCEu 1.4.4，GTLCore fix5，GTLAdditions 3.6.9Custom-fix1。

**画面对照。** [初始 17 格草稿](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/initial-reference.png)的 JAR 为 `1f8d9a12…`，仅用于记录外形基线。350 格旧材质基线为 `b0bb2a30…`。相同机位对比 [旧主环](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/prior-rim.png) 与 [新主环](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/rim.png)、[旧发射](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/prior-fit-beam.png) 与 [新发射](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/fit-beam.png)。另见 [矛身](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/shaft.png)、[门闪](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/fit-flash.png)、[拆开后](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/broken.png) 和 [修复后](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/rebuilt.png)。两版在不同运行中拍摄，旋转角度与星面相位存在差别。

**双环实测。** [待机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/dual-idle-00.png)和[稳定出束](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear/dual-beam.png)采用同一机位。25 张待机截图横跨 416 游戏刻，跨越一次 2,495 刻周期边界。根据四个同形信标估计转角，按 90° 取模后同时搜索正反向角速度。按 20 TPS 换算，大环 20.81 秒一圈，小环 6.94 秒一圈。各环 25 张均拟合成功，轴向估算与公式的绝对误差中位数约为 0.023 和 0.012 格。截图请求刻与插值渲染时刻存在偏差。另有同机位 6 张发射截图，穿环后两处 17 × 17 像素的轴心均从亮白恢复到待机。

**行为。** 测试程序在隔离世界逐格放置并拆除四向实体。北、东、南、西在测试坐标分别维持 57、56、58、58 个所需区块加载。实际数量随落点变化。缺少一件远端发射器时不成型，补齐后成型。核对预览网格 1,048 个采样和各向 1,047 个遮蔽采样。生存玩家主手空手右击触发，重复点击未重置。三次完整展示在第 99 刻都仍活动，全景和双环近景在第 100 刻观测到待机，参考机位首次观测到待机在第 101 刻。另验拆解中断、资源重载、主控与光路堵塞、远端星门区块离开 FULL 和重载后恢复。第 35 刻在光路放入真实 LV 输入总线，服务端第 38 刻、客户端第 45 刻均已取消。第 47 刻移除后，第 53 和 56 刻分别恢复成型，均为空闲。

**诊断与未验项。** 测试用存档中出现 10 条天矛相关的 Forge 数字 ID 重映射警告，初始草稿亦有。按资源名核验注册、放置和掉落查询均通过。退出时 ModernFix 报告一次 BufferBuilder 回收警告，初始草稿和两版 350 格基线同样出现，尚未确定来源。未测试已有生产存档迁移、专服重启、联机、第三方光影、游戏内 WorldEdit 粘贴或完整生存获取。测试使用临时区块票，未改变日用实例、原存档或工坊。未部署。

## 上一版材质的绘制开销

下表比较 `b0bb2a30…` 和 `b0cd9249…`，没有计入本次双环运动。新版展示包未重测耗时。

RTX 4060 Laptop，驱动 621.24，OpenGL 3.2，1920 × 1080 单采样。比较两版同一机位、同一时钟的 4 批机械件、光球和加色层。每个场景每个版本合计预热 600 次、实测 2,400 次。64 位 `GL_TIME_ELAPSED`，保留长尾，未锁频。结果仅为单台巨构的离屏 GPU 绘制时间，不含其他世界内容、上传、CPU 或显示。

| 场景 | 旧版 p50 / p95，毫秒 | 新版 p50 / p95，毫秒 |
| --- | ---: | ---: |
| 全景待机 | 0.063 / 0.072 | 0.143 / 0.450 |
| 全景发射 | 0.063 / 0.077 | 0.157 / 0.756 |
| 炮板近景 | 0.104 / 0.119 | 0.558 / 1.226 |
| 主环近景 | 0.208 / 0.815 | 0.525 / 1.164 |

移除加色层后，炮板近景新版中位耗时仍为 0.554 毫秒，主要增量来自实体着色。此项测量不能直接换算游戏帧率。
