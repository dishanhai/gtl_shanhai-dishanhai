# 混沌演算 V5-Kinetic

Forge 1.20.1 在已认证的轨道版场地绘制独立机械附件。因果双环位于固定环下方，演算双环和寰宇交换环位于固定设施上方。24 组球壳面板在局部铰链上展开，8 组顶部节点各有三层陀螺和可见核心。因果双环的标称转速为 +0.42、−0.36 RPM，演算双环为 −0.88、+1.05 RPM，外环为 +0.24 RPM。实际角速度乘以服务端驱动的负载系数。

- [选址、完整扫掠域和方块数](KINETIC-LAYOUT.md)
- [15 组离屏画面和动态序列](evidence/kinetic/README.md)

## 玩家入口

在原轨道版场地完成结构认证，沿用控制器的启动、供能、负载和停机操作。客户端的 `config/gt_shanhai/chaos-orbital-client.toml` 中，`kineticAssemblies` 控制机械及其关联音效，`energyFields` 控制程序化宇宙、场与设施效果。观察纯几何时打开前者、关闭后者，同时关闭 Bloom。关掉 `kineticAssemblies` 后可观察原有定子、节点外壳、面板及桥梁。减少动效使用停泊姿态。空间音量使用已有的 `spatialAudio`。

## 渲染与运动

| 位置 | 职责 |
| --- | --- |
| `tools/chaos/kinetic_layout.py`、`kinetic/layout.json` | 从 CTS 非空气体素及净空谓词确定安装位置，记录每个局部节点的父级、轴、姿态、范围、扫掠盒和扇区 |
| `tools/chaos/kinetic_meshes.py`、`kinetic/meshes.json` | 离线生成三个细节等级的机械网格，剔除重合内部面，将共享梁、壳板和发光采样区域绑定到工程方块的 16 × 16 贴图 |
| `OrbitalKinematics.kt`、`OrbitalDrives.kt`、`OrbitalComputation.kt` | 保存四组驱动的起始相位、速度和目标，按世界 tick 对角速度曲线积分，处理启动、切载、断电、故障和恢复 |
| `ChaosConstruction.java`、`OrbitalControllerBlockEntity.java` | 在已有的状态回执中传输驱动段，观察者可从同一基准时间计算姿态 |
| `OrbitalAssemblyPose.java`、`OrbitalKineticRenderer.java`、`chaos_kinetic.*` | 局部刚性变换、扫掠包围盒裁剪、实际纹理图集 UV、法线及实例批绘。子节点继承父节点姿态，自身网格缩放留在绘制矩阵 |
| `OrbitalRenderer.java`、`OrbitalInstallationEffects.java` | 所有可见场地的机械先写世界颜色和深度，再处理体积、能量和局部发光。节点局部场及跟随光点使用对应机械轴。微缩宇宙沿用原渲染入口 |
| `OrbitalAudio.java`、`sounds/chaos_kinetic/` | 运行声按区域选择声源，解锁、同步、启动、制动和锁定使用阶段转换触发 |

环、铰座、面板和陀螺共享静态 VBO，每批最多 32 个实例。LOD 只选不同网格，姿态计算共用一套父子矩阵。重载资源后重新绑定方块图集及 VBO。SHDT 的 `Chaos.Kinetic.Motion`、`InstanceMatrices`、`SweptBounds`、`MeshUpload`、`Opaque` 和 `Fields` 分别记录运动、矩阵、裁剪、共享顶点字节和两次绘制的 CPU/GPU 耗时、调用数及实例数。

本版的位移全部发生在客户端视觉层，玩家与世界的碰撞沿用静态结构。认证目前按原档的朝向进行。锚点、旋向、法线及扫掠盒支持以同一个朝向矩阵转换；外部编辑器旋转或镜像后，现有认证回执没有可用于恢复朝向的字段。设备图中的 8 个戴森节点尚无经认证的外送通路，节点光效表示局部核心与环的校准；原有网络只沿已有拓扑路径显示交换。

## 复验

对候选构建生成的 `orbital.cts` 运行 `python -B tools/chaos/kinetic_layout.py --check --archive <orbital.cts>`。使用 JDK 21 在同一检出运行 `gradlew.bat test --tests "*Orbital*" releaseJar`。离屏和游戏验收各自记录镜头、质量、附件状态及证据。

2026-12-05 的 Forge 1.20.1 候选版本为 `4.9.6.Alpha.1`，JAR SHA-256 为 `00fc0911a19839cacd1a8f6fed078ce38f4af3cc9b09ae0ab4feafe231b5b9b3`。7 个测试类共 21 项通过，无失败或跳过。独立运行的 `verifyModJar` 检查了 1,838 个必要类和 14 份 Mixin 配置。包内施工档、机械模型和着色器哈希与验收输入一致，8 个 Ogg 文件均与源资源逐字节相同。

隔离客户端在 1440 × 900、GUI Scale 2 的同一机位完成原建筑、纯机械和完整场对照。纯机械序列的服务器 tick 为 1262361、1262381、1262402，负载 100，同一驱动基准为 1262360。首轮夹具在 Rhino 调用游戏时钟时出错，该轮截图不计入对照。已修正夹具并使用同一候选包重测。多人专服的观察者一致性仍待双客户端实测。

在 MEDIUM、HDR 和 Bloom 关闭时，固定相机单站的 32 个 SHDT 采样帧绘制 185 个实例，不透明阶段中位数为 11 批、GPU 0.0348 ms。将同一真实回执放在第二个渲染原点后，31 个采样帧绘制 370 个实例，中位数为 23 批、GPU 0.0625 ms。两组使用同一份 3,999,888 字节的共享顶点缓存。计时仅覆盖机械不透明通道。第二个原点用于测试同屏渲染，游戏世界中实际施工和认证的是第一座设施。[运行截图](evidence/kinetic/forge/forge-comparison.jpg) · [分阶段统计](evidence/kinetic/forge/metrics.json) · [SHDT 采样](evidence/kinetic/forge/shdt-kinetic.csv)
