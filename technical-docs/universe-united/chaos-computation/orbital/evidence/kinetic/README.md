# V5-Kinetic 离屏画面

[固定建筑基线](00-static-baseline.png)取自当前工作树的轨道版建筑生成器。工作树所在提交为 `2381f5772b8ac1f406366d01052bf8c823758fc2`。独立渲染器读取 151,063 个非空气方块，根据相邻方块选择矩阵、管道等部件模型。实体合成使用各个建筑方块的 16 × 16 材质、外露面、深度测试和机械网格。固定相机位于局部坐标 (191, 129, 216)，看向原点，垂直视场 55°，输出 800 × 600。离屏上下文没有 Minecraft HUD，GUI Scale 不参与投影。

| 组别 | 画面 | 检查对象 |
|---|---|---|
| 01 | [三重机械星环](01-three-rotors.png) | 五条转子与分层轨道 |
| 02 | [因果环定子和转子](02-stator-and-rotors.png) | 从固定建筑下方查看承力结构、耦合器和两条独立转子 |
| 03 | [演算转子装甲](03-compute-armor.png) | 架体侧壁、计算阵列、装甲接缝 |
| 04 | [连续旋转](04-rotor-motion.webp) | 固定近景观察相邻转子的相对运动，模拟时长 8 秒 |
| 05 | [交换面板停泊](05-panel-parked.png) | 辅助翼折入主板背面 |
| 06 | [交换面板展开](06-panel-deployed.png) | 同一相机、保持连接的端部铰轴 |
| 07 | [三个扇区同步偏转](07-panel-sectors.webp) | 三个局部相机使用同一时钟，显示扇区启动延迟 |
| 08 | [戴森节点结构](08-dyson-gimbal.png) | 固定基座、三层陀螺装甲与可见核心 |
| 09 | [节点三轴运动](09-triaxial-motion.webp) | 转轴随上一级真实姿态改变，模拟时长 12 秒 |
| 10 | [节点充能与制动](10-node-power-cycle.webp) | 由服务端 Kotlin 求值器生成的[逐 tick 输入轨迹](motion.csv)，每五 tick 取一帧 |
| 11 | [全域机械远景](11-far-kinetic.png) · [建筑运行时序](11-far-running.webp) | 低面数网格，固定远景观察 50 秒模拟运行 |
| 12 | [建筑与活动组件合成](12-building-and-kinetic.png) | 实体建筑参与全部深度测试 |
| 13 | [机械实体单独显示](13-geometry-only.png) | 移除固定建筑，关闭颗粒、能量流、机械发光与 Bloom |
| 14 | [完整能量场](14-full-field.png) | 实体颜色与深度送入 V5 Forge 离屏程序，绘制微缩宇宙、设施、物质捕获、HDR 与 Bloom |
| 15 | [同相位 LOD](15-lod.png) | 相同时间、相同相机，三个网格细节级别 |

组件画面从运行时使用的 `kinetic/layout.json`、`kinetic/meshes.json` 和生产 `chaos_kinetic.vsh/fsh` 直接绘制。恢复点、相机、样本数、资源 SHA-256 及 GPU 型号在[清单](manifest.json)。离屏验证涵盖纹理几何与姿态。游戏内设置入口、真实联机回执、声音和 Minecraft 实际场景的渲染状态切换需由客户端另行验收。

## 复现

在仓库根目录运行。第一步需 Python、Pillow、NumPy、SciPy 和 ModernGL。第二步使用 Kinetic Forge 编译输出、已有 V5 Forge 开发类路径与 JDK 21。可用 `--jdk`、`--build` 与 `--classpath` 指定 JDK、Forge 构建目录和 V5 probe 的 Java args 文件。单独记录建筑基线使用第一条命令的 `--baseline` 参数。

```bash
python tools/chaos/kinetic_preview.py
python tools/chaos/kinetic_preview_field.py
```

第 12 和 14 组使用 `OrbitalKineticRenderer.register` 加载同一布局，并将导出的 16 × 16 图集交给生产网格烘焙方法。`Frame.prepare` 对模拟的已通电回执求值，按真实视锥与投影选出 18 个近景、108 个中景和 59 个远景实例。离屏实体程序按这 185 项细节级别绘制建筑颜色与深度。第 14 组在此基础上增加机械遮罩、设施、微缩宇宙和 HDR 合成；24 个陀螺矩阵及半径逐项与 Forge 核对，阈值为 0.0001。清单内记录了本次编译的渲染器类 SHA-256。建筑方块及机械图集使用导出材质的第一帧。

