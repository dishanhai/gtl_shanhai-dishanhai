# 混沌演算第二阶段渲染工程

本续作的本地 Forge 制品为 `4.9.6.Alpha.1`，SHA-256 为 `e0c64b1e4d934b0af0aef36d11909b6861781edac122533c2361149792977189`。第 8 阶段续作记录了逐类画质、自适应和三维动态分辨率。阶段 0 至 10 保留首轮实施与验收数据。[续作 JAR](../build/chaos-computation-phase-2/stage-8-followup/libs/gt_shanhai-4.9.6.Alpha.1.jar) · [构建源码快照](../build/chaos-computation-phase-2/stage-8-followup/revisions/e0c64b1e/source-snapshot.zip) · [续作验收](#续作--逐类画质与三维动态分辨率)

## 阶段 0 · 工程基线与渲染审计

### 实施状态

已完成。基准生产源码为 `9fbd5cd72e3987b0c1d33cf2a696948d1e051997`，Forge 47.4.16 / Minecraft 1.20.1。以完整重映射 JAR 建立对照。基准生产源码、结构、配方和网络协议均取自该版本。

### 本阶段目标

把同一套生产着色器、同一宇宙种子和同一场机器运转固定为前后对照条件，定位微缩宇宙、静态构筑、机械动件和演算光路的真实入口。

### 实际修改

- 为现有隐藏 OpenGL 探针补充可指定的种子、视口、背景、输出模式和固定机位。固定镜头走生产 `drawPocket`，合成的世界背景、人工视觉输入和 Minecraft 实机回执分别记录。
- 保留用于兼容降级和深度遮挡的单独探针。它使用显式深度测试矩形，图像与固定镜头分开保存。

### 修改文件

- [build.gradle](../build.gradle) 提供 `chaosOrbitalGpuProbe` 的测试参数。
- [OrbitalUniverseOffscreen.java](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java) 生成固定机位 PNG 和 `views.tsv`。
- [orbital_engineering_forge.py](../tools/chaos/orbital_engineering_forge.py) 复制隔离夹具、核对实装哈希、采集真实帧缓冲并汇总 SHDT。
- [chaos_engineering_server.js](../src/test/kubejs/chaos_engineering_server.js) 核对 GT 成形、原生映射、实物收样与完成回执。[chaos_engineering_client.js](../src/test/kubejs/chaos_engineering_client.js) 核对收到的客户端状态，记录镜头和渲染选项。

### 技术实现

| 层 | 权威入口及依赖 | 当前能力与边界 |
| --- | --- | --- |
| 世界结构 | [orbital.json](../tools/chaos/structure/orbital.json) → [orbital.py](../tools/chaos/orbital.py) → [chaos-structure.gradle](../chaos-structure.gradle) → `multiblock/chaos_orbital.gtstructure.bin` → [OrbitalControllerPattern](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalControllerPattern.java) | 257 × 225 × 257，152,691 实体、55,767 净空。坐标原点是源核，主控为 `(0,38,0)`。GT 原生判定成形，旧 CTS 仅用于离线工具和对照。 |
| 效果拓扑 | [orbital_effect_topology.py](../tools/chaos/orbital_effect_topology.py) → `chaos/runtime.bin` → [OrbitalEffectTopology](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalEffectTopology.java) | 170 个效果锚点、6,123 条路径、34,416 个路径点、91,301 个暴露面。多源搜索可达全部 32 个集群，单从主控／数据仓出发的 152 格数据通道到不了集群或演算环的正式锚点。被动能源导管只覆盖部分端点，24 路戴森供能由真实独立耦合逻辑验证。 |
| 真实运行与同步 | [OrbitalControllerMachine](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalControllerMachine.java) 和结构存档 → [OrbitalDysonNetwork](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalDysonNetwork.java) → [OrbitalControllerBlockEntity](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalControllerBlockEntity.java) → 世界/维度视觉快照 | 可观察真实成形、收样、演算强度、负载、完成分支、抽取及戴森路径。单个节点的分布式任务阶段、局部亮度和传播相位属于可视化映射。 |
| 天体生成 | [OrbitalCosmicScene](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCosmicScene.java) → [OrbitalUniverse](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java) | 定种子异步生成，包含曲线纤维、团簇、空洞、八种星系形态。星系中心、朝向与星点属于三维空间。远侧主星尺度集中，外部星点接近各向均匀，纤维在实时合成中偏弱。 |
| 世界渲染 | [OrbitalRenderer.World](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java) 在 Forge `AFTER_BLOCK_ENTITIES` → 不透明机械 → 深空域 → 捕获体积、设施发光、机械发光 → 可选 HDR 合成 | 深空域与不透明景物和后续透明层共享世界深度。水、透明地形、粒子及手持物在之后绘制。主目标的后球面深度仅对后续透明层提供单层代理。 |
| 局部时空约束层 | [OrbitalPocketTarget](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalPocketTarget.java) → [chaos_pocket.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_pocket.fsh)、[chaos_pocket_ray.glsl](../src/main/resources/assets/gt_shanhai/shaders/include/chaos_pocket_ray.glsl) → [chaos_boundary.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_boundary.fsh) | 依据近裁剪面和内外球交点积分，读取局部颜色／深度并合成，外部遮挡优先，内部保留真实几何。外部 shader pack 或 Fabulous 缺乏可信深度时切换硬件深度代理。 |
| 机械和材质 | [OrbitalKineticRenderer](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.java)、[OrbitalMotionPlayback](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMotionPlayback.java)、[OrbitalMaterialModels](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMaterialModels.java) | 已有三道静态环上的五个实体转子，以及不透明叶片、导轨和关节实例。三个 LOD 读取共享模型资源，同类实体用矩阵实例批次绘制。程序化轨道作为动件禁用时的视觉降级。旧动件生成器与当前 GTBSS 需重新核对运动净空。 |
| 运算流程效果 | [OrbitalInstallationEffects](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java)、[OrbitalCaptureVolume](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCaptureVolume.java)、[OrbitalEffectState](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalEffectState.java) | 粒子、脉冲和通道围绕拓扑坐标按掩码批绘制。局部收样、取能、供能有真实回执。演算和材质运动各自保留插值，尚需统一公共动画时钟。 |
| 光色输出 | [OrbitalHdr](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalHdr.java)、[chaos_composite.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_composite.fsh) | 默认标准 LDR。域内独立线性辐射并在输出时编码，设施 HDR 与 Bloom 可选。域内散射、深度合成和后处理有不同资源成本。 |
| 客户端预算 | [OrbitalClientConfig](../src/main/java/com/dishanhai/gt_shanhai/config/OrbitalClientConfig.java)、[StarLifterProfile](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterProfile.java) | 距离、视锥、投影尺寸和有限画质档控制工作量。SHDT 可记录已埋点的 draw、粒子、上传量、CPU 时间与 OpenGL GPU 查询；整帧驱动统计与跨模组显存需单独测量。 |

每场地按需生成一个天体场景。GPU 常驻资源包含 96³ RGBA8 介质图集（3,538,944 字节）、24³ R8 占用图（13,824 字节）、星系帧表（每星系 112 字节）、可随视向重排的索引表（每星系 4 字节）和星点顶点缓冲。球内半分辨率体积、线性 RGBA16F FBO、世界颜色及深度快照为共享资源，按视口调整。天体资源在异步生成完成后上传，世界切换、站点淘汰和资源重载走显式释放。基础逻辑无需逐帧扫描方块结构。

用夹具种子从基线 Java 生成器统计得 1,629 个星系、74 条弯曲纤维、32 个星系团和 5 个空洞。球内 448,680 个有效体素中 434,678 个四通道为零，1,823 个纤维通道至少为 45（0–255）。球内连贯结构弱可追溯至密度场本身及实时采样权重。[基准生成统计](../build/chaos-computation-phase-2/baseline/offscreen/scene-statistics.json)

已在当前生成器验证结构统计和历史构建拓扑逐字节一致。以当前 CTS 跑动件净空检查，`dyson_node_0` 旧转子扫掠球与样本主管相交。以相同 CTS 跑 `dyson_links.py --check`，24 条已有供能路径通过。动件修改后须同时复验两项。

### 视觉对照

实机以隔离的 `OrbitalAccess` 存档副本为模板，源核为 `(5120.5,128.5,4096.5)`。实际机位、运行状态、日照、画质、分辨率及加载文件哈希随原图记录。离屏使用同种子 `-9049056397827770569`、1440 × 900、FOV 70°，天体相位固定为 0。模拟视觉负载及投影参数记录在 `views.tsv`。底图使用纯色，以下镜头不含实机地形。

- [同种子固定机位索引](../build/chaos-computation-phase-2/baseline/offscreen/fixed-views.jpg)
- [亮背景 LDR](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/front.png) · [暗背景 LDR](../build/chaos-computation-phase-2/baseline/offscreen/dark-ldr/front.png) · [暗背景局部 Bloom](../build/chaos-computation-phase-2/baseline/offscreen/dark-bloom/front.png)
- [内部](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/interior.png) · [边界](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/boundary.png) · [视差 A](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/parallax-west.png) · [视差 B](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/parallax-east.png) · [远景](../build/chaos-computation-phase-2/baseline/offscreen/bright-ldr/far.png)
- [深度和兼容代理测试图](../build/chaos-computation-phase-2/baseline/offscreen/depth-probe/pocket-depth-proxy.png) · [隐藏 OpenGL 探针日志](../build/chaos-computation-phase-2/baseline/offscreen/probe.log)
- 实机 Forge 1440 × 900、GUI Scale 2、FOV 70°、Fancy、标准 LDR、关闭 Bloom 与视角摇动。此轮记录未回读减少动态偏好。GT 原生确认成形并在固定机位持续演算，捕获口实际接收 175 个样本，完成数从 0 增至 116，24 路戴森供能在拍摄时均生效。相机坐标是夹具命令推导值，实际视角、帧缓冲尺寸和同步状态另有客户端回执。[实机记录](../build/chaos-computation-phase-2/baseline/forge/summary.json)
- [实机白天](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-front-day.png) · [实机夜间](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-front-night.png) · [内部](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-interior.png) · [整体](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-far.png) · [主控](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-controller.png) · [星环](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-ring.png) · [戴森节点](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-dyson.png) · [戴森壳](../build/chaos-computation-phase-2/baseline/forge/screenshots/chaos-engineering-dyson-shell.png)

### 性能对照

以固定机位预热后采集，统计 `FrameStartInterval` 的均值、P50、P95、P99 和慢帧 1% 的平均 FPS，分开记录 `RenderTick` 和各个 GPU pass，父子 pass 的耗时不相加。记录 Draw Call 与粒子时注明为 Chaos 埋点子集。驱动、整帧 GPU、显存、内存、服务端 MSPT 和资源重载分别以可访问的计数器为准。

北东侧外景固定窗口 60.93 秒，RTX 4060 Laptop / NVIDIA 621.24，JDK 21.0.11，真实 `limit`、负载 100%。同一窗口完成 2,234 个帧样本、558 个 GPU 分阶段样本及 1,150 个服务端 tick 样本。[SHDT 原始记录](../build/chaos-computation-phase-2/baseline/forge/shdt-stages.csv) · [显存计数器](../build/chaos-computation-phase-2/baseline/forge/gpu-memory.csv)

| 指标 | P50 | P95 | P99 |
| --- | ---: | ---: | ---: |
| 帧间隔（ms） | 8.37 | 10.84 | 751.52 |
| 渲染线程墙钟（ms） | 2.83 | 4.99 | 726.44 |
| 深空域 GPU（ms） | 2.45 | 3.85 | 695.76 |
| 局部场景快照 GPU（ms） | 1.60 | 3.02 | 694.92 |
| 星系 GPU（ms） | 0.51 | 0.53 | 0.56 |
| 微缩介质 GPU（ms） | 0.13 | 0.13 | 0.15 |
| 不透明动件 GPU（ms） | 0.02 | 0.03 | 0.03 |
| 服务端 MSPT（ms） | 3.22 | 8.17 | 719.86 |

平均 FPS 36.67，1% Low 1.29。外景每个已埋点样本包含 35 次绘制和 11,034 个点或粒子提交。Windows PID 专用显存 P95 579.90 MiB、共享显存 P95 57.09 MiB，代表整个客户端。截图时 JVM 5 GiB 堆已用 4.88 GiB。帧间隔、渲染线程和服务端均有长尾，成因待 GC／安全点与帧记录对齐，当前不能归给单个 Shader。其他机位窗口只有约 0.8–1.3 秒，用于取景和确认阶段入口。

整帧 GPU、专用服务端的单独 MSPT、标准重载耗时和多台压力场景未测。发布回归需要独立复验。

复跑入口使用 JDK 21 和两个现场选定的 Forge 依赖 JAR。工作树有其他进行中的改动，候选编译从基准提交的隔离检出中只纳入本工程变更。

```bash
./gradlew.bat chaosOrbitalGpuProbe -PchaosProbeStage=fixed -PchaosProbeMode=ldr \
  -PchaosProbeWidth=1440 -PchaosProbeHeight=900 -PchaosProbeSeed=-9049056397827770569 \
  "-PshBetterUiJar=$GTSH_SHBUI_DEV_JAR" "-PshCommonLibJar=$GTSH_SHCLIB_JAR"
python -B tools/chaos/orbital_engineering_forge.py "$GTSH_TEST_INSTANCE" "$GTSH_CANDIDATE_JAR" \
  --template "$GTSH_ORBITAL_FIXTURE" --freeze-cosmos
```

### 验收结果

| 项目 | 结果 |
| --- | --- |
| 工作树和入口审计 | 已核对 Forge 协议、结构权威、状态和渲染链。 |
| 基准正式包、定向回归 | 通过 `releaseJar verifyModJar` 及 21 项定向 JUnit 测试。JAR SHA-256 为 `684ac888ab31feda4d97b01714636daf5e3575d1e6560cb74309cff76ba0b72c`。GTBSS SHA-256 为 `a64830c377db694a3ee7c00bccbe1b7c1b7ab1531cd136a0dabb36e84344e65e`。 |
| 实机成形、正常运行、固定镜头 | 通过。实际成形与 GT 映射、收样、24 条供能和连续演算有回执，保存 8 张原始实机画面。 |
| 独立离屏、前景遮挡、内外景 | 800 × 600 和 1440 × 900 探针通过日夜色隔离、球外漏光、前景遮挡、球内及无快照代理。1440 × 900 已保存 18 张固定机位与 4 张独立诊断图。 |
| 性能窗口与资源重载 | 满载外景 60 秒窗口通过，未省略长尾。资源重载和兼容／压力矩阵待专项复验。 |

### 已知问题

- 当前开采场视觉权重集中在独立近景星系，连续宏观结构辨识度不足。球内银河积分和大视口的原尺寸场景快照属于优先复测项。
- 最新结构与历史机械布局存在净空差异。关闭动件时静态 GT 方块仍保留。
- V6 的 Fabulous 与真实 Oculus 着色包兼容性没有可复用的通过记录。当前已有硬件深度代理路径。
- 第二次启动旧夹具时，出生区另一台原始终焉引擎的 GT 异步结构线程持锁等待区块，集成服务端同时等待该锁。隔离副本仅让旧出生区块 `(-1,-1)` 重新生成。混沌演算所在四个区域文件和机器存档均与原模板逐字节匹配。

### 后续处理

已存档当前 JAR、实机回执、截图和离屏帧。阶段 1 沿用现有密度图、体积渲染和深度合成，调整种子生成的结构层次、屏幕尺度的细节分配和星系衰减。

## 阶段 1 · 微缩宇宙宏观结构

### 实施状态

已完成。分层生成和共同着色器已通过定向测试、独立 OpenGL 和正式包的 Forge 实机复验。

### 本阶段目标

让围绕核心移动的观察者先看见具有深度的纤维、团簇和空洞，再看见少数主要星系及其内部结构。普通 LDR 应保留这些关系。

### 实际修改

- 将近处星系组成更紧凑的团簇，沿现有弯曲纤维分布部分小型星系。主干连续气体和宽幅密度渐变沿既有骨架生成。
- 主、次、矮星系按尺寸和局部物质场分配光度。背景星拥有近、中、远的三维位置，细节采样按固定序列淡入。
- 星系在远处使用缩小到像素量级的椭球代理。增大投影后，以连续权重进入视线积分。积分预算跨过整步时最后一段从零长度开始，站点的距离滞后及画质插值沿用生产入口。
- 把每个实例的星系帧读取移到顶点阶段，减少逐片元的静态表读取。对结合区的大星系使用有限前景消光采样。

### 修改文件

- [OrbitalCosmicScene.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCosmicScene.java) 生成连续介质、星系层级和背景点。
- [OrbitalUniverse.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java) 依据屏幕投影和画质分配稳定的星点预算。
- [chaos_galaxies.vsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_galaxies.vsh)、[chaos_galaxies.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_galaxies.fsh) 实现星系解析积分与 LOD 过渡。
- [chaos_cosmic_volume.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_cosmic_volume.fsh) 调整纤维、气体及物质墙的 LDR 对比。
- [OrbitalCosmicSceneTest.java](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCosmicSceneTest.java) 核验固定几何、近远深度、光度等级、局部物质相关性和跨团纤维连通。

### 技术实现

种子、星系实例帧表和体积图集的契约与先前一致。保留首颗星系几何锚点、32 个团簇和真实种子下 74 条纤维。该种子内半径星系由 244 增至 290，近背景采样由 0 增至 1,294。主／中／矮星系平均光度由 .708／.774／.777 改为 .551／.336／.083。球内非零体素由 14,002 增至 22,429，8 条跨团主干均达到连续气体覆盖阈值。独立统计衡量的是生成数据，显示亮度还经过积分、消光和曝光。

### 视觉对照

基准和候选使用同种子、同视口、相同 FOV、相同日照，离屏天体相位固定。实际帧缓冲有八组镜头，成形状态与 100% 负载相同，客户端偏好未回读，因此天体相位无法逐帧核对。候选实测相机位置与基准路线参数相差小于 0.0001 格。大尺度纤维诊断使用只绘制 WEB 与 VOLUME 的生产层。最显著的差异是主星之间出现可循的低亮度弥散纤维，弱小星系退为深处点光，内部视角仍有近远分层。

- [实机白天、夜间、内部及远景 A/B](../build/chaos-computation-phase-2/stage-1/forge/fixed-ab-gallery.jpg) · [实机八组回执](../build/chaos-computation-phase-2/stage-1/forge/summary.json)
- [独立离屏外观、近景、宇宙网及内部 A/B](../build/chaos-computation-phase-2/stage-1/offscreen/fixed-ab-gallery.jpg) · [双方向视差、远景及局部 Bloom A/B](../build/chaos-computation-phase-2/stage-1/offscreen/parallax-and-far-ab.jpg)

### 性能对照

| 同状态日景 | 基准 | 阶段 1 |
| --- | ---: | ---: |
| 墙钟窗口（s） | 60.93 | 61.20 |
| 帧间隔 P50 / P95 / P99（ms） | 8.37 / 10.84 / 751.52 | 8.36 / 11.27 / 729.63 |
| 平均 FPS / 1% Low | 36.67 / 1.29 | 31.06 / 1.32 |
| 深空域 GPU P50 / P95（ms） | 2.45 / 3.85 | 2.26 / 4.49 |
| 星系 GPU P95（ms） | 0.53 | 0.56 |
| 体积 GPU P95（ms） | 0.13 | 0.14 |
| Windows 进程专用显存 P95（MiB） | 579.90 | 576.12 |
| 服务端 MSPT P50 / P95 / P99（ms） | 3.22 / 8.17 / 719.86 | 2.64 / 8.67 / 695.08 |

候选窗口包含 64 次 G1 Full GC，共暂停 43.75 秒，最长 770.56 ms。5 GiB 夹具已达到堆容量上限，平均 FPS 与长尾包含频繁的整 JVM 停顿。基准没有同窗 GC 日志。球内实机的星系 GPU P95 为 2.66 → 2.52 ms，只有 7 / 15 个 GPU 样本。充足堆容量下的长窗口和多轮重复留给性能阶段。[候选 SHDT](../build/chaos-computation-phase-2/stage-1/forge/shdt-stages.csv) · [GC 与安全点](../build/chaos-computation-phase-2/stage-1/forge/gc-safepoint.log)

### 验收结果

- 隔离 Gradle `releaseJar verifyModJar chaosOrbitalGpuProbe` 与 25 项定向测试通过。候选 SHA-256 为 `ee7b71304f8e7d3d63e34a568e9ea7f44062006fdd42f09533a7b1a9099dac0d`。GTBSS、拓扑运行包和 GT 主控类与基准逐字节一致。
- 独立 1440 × 900 检查通过白天和夜间隔离、近远观察、无快照降级与前景深度保护，共保存 18 张生产域画面及单独诊断。
- 实机原生成形，实际收样 179 份、完成 119 份，24 路供能生效。客户端收到同一站点的运行回执。八组抓帧通过，长窗稳定在 `limit/100`。

### 已知问题

- 球形边缘的局部过渡和实机前景亮色采集口仍采用基准路径。
- 独立 GPU 探针没有 Minecraft 方块、世界光照与实际机器回执。

### 后续处理

已核对画面、分阶段 GPU 计时和运行回执。进入阶段 2 的时空边界验收。

## 阶段 2 · 微缩宇宙边界与时空约束场

### 实施状态

已完成。生产约束场通过独立深度检查及 Forge 成形机器的往返录制。

### 本阶段目标

在不透明几何与宇宙交界处保留深度正确的局部光学过渡。进出球面时观察同一个三维域，清楚保留外部世界。

### 实际修改

- 用屏幕空间球面梯度计算宿主颜色偏移方向，替代固定世界 X/Z 方向的偏移。折射范围最多为 2 像素，随局部覆盖、视角、场强和抽取扰动变化。
- 对四个颜色采样点分别核对对应深度。跨进前景、域内遮挡或拷贝区域外的采样权重返回原位置。透明和深度代理继续由球面区间、世界深度和覆盖率决定。
- 为靠近边界的解析星系加上有界发射光采样偏移。体积交点、吸收与遮挡依据原始射线。
- 约束边界的内侧亮层在退出球面之前随近裁剪距离淡出。客户端可独立把 `pocketRefraction` 或 `galacticLens` 设为零。默认分别为 .65 和 .38。

### 修改文件

- [OrbitalClientConfig.java](../src/main/java/com/dishanhai/gt_shanhai/config/OrbitalClientConfig.java)、[OrbitalUniverse.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java)、[OrbitalPocketTarget.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalPocketTarget.java) 传递局部场强、时钟和画质设置。
- [chaos_pocket.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_pocket.fsh)、[chaos_galaxies.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_galaxies.fsh)、[chaos_boundary.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_boundary.fsh) 及相应的 shader JSON 负责偏移、逐点深度筛选和内外过渡。
- [OrbitalUniverseOffscreen.java](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java) 新增图案背景、前景漏色和大坐标探针，以及固定路线帧。
- [Forge 采集工具](../tools/chaos/orbital_engineering_forge.py) 从真实机器状态进入逐帧相机往返，保存对应的位姿、实际帧缓冲及运行回执。

### 技术实现

保留 V6 的局部 RGBA16F 辐射目标、不透明深度与原球面相交计算。可信色深快照才执行局部折射。无可信快照的宿主继续使用后表面深度测试。光线处于球体内部、入射已淡出或投影太小时不会请求局部背景采样。

### 视觉对照

阶段 1 和阶段 2 沿同一固定路径各保存 61 张独立 GPU 帧。实机相机逐帧确认并截取实际帧缓冲，录制 241 帧，包含外部、中景、近边界、内部和返回外部。确认在第 51 帧进入、第 190 帧退出。录像按路径等距采样编码，实际采集墙钟为 68.90 秒。

- [独立 GPU 穿越 A/B](../build/chaos-computation-phase-2/stage-2/offscreen/boundary-ab.mp4) · [实机往返录像](../build/chaos-computation-phase-2/stage-2/forge/chaos-engineering-crossing.mp4) · [实际机位与运行回执](../build/chaos-computation-phase-2/stage-2/forge/summary.json)
- [条纹／前景诊断](../build/chaos-computation-phase-2/stage-2/offscreen/diagnostic-refraction-enabled.png) · [银河透镜关](../build/chaos-computation-phase-2/stage-2/offscreen/galactic-lens-disabled.png) · [银河透镜开](../build/chaos-computation-phase-2/stage-2/offscreen/galactic-lens-enabled.png)

### 性能对照

折射新增颜色读取仅发生在屏幕窄边缘，保留原快照和透明合成。往返窗口的 8,102 个实机帧样本中，帧间隔 P50 / P95 / P99 为 8.37 / 10.54 / 13.40 ms，平均 117.59 FPS，1% Low 53.40 FPS。深空域 GPU P95 为 8.53 ms，窗口覆盖近球面和球内全屏采样。本次使用 8 GiB 与移动机位，阶段 1 使用 5 GiB 与固定机位，两组指标用于不同场景。[SHDT 原始记录](../build/chaos-computation-phase-2/stage-2/forge/shdt-stages.csv)

### 验收结果

- 正式重映射包构建、校验与 11 项定向测试通过。候选 SHA-256 为 `22286dba9cff4393a18e965703d6d4116f90a3bacb9a02a499dc3f152d0a0671`。
- 隐藏 OpenGL 1440 × 900 探针通过。图案背景有 559 个像素被局部折射修改，前景颜色、深度全图、无快照代理及大坐标平移结果符合约束。星系透镜改变发射光并保留整个深度缓冲。[探针日志](../build/chaos-computation-phase-2/stage-2/offscreen/probe.log)
- 实机 GT 原生已成形，录制阶段持续 `limit/100`，接收样本 108 份并完成演算 74 份。241 帧全部落盘，FFmpeg 已编码，客户端正常退出。

### 已知问题

单层深度代理给后置透明阶段使用。真实 Fabulous、第三方启用光影包和多层半透明的复验仍在兼容性范围内。

### 后续处理

深度校验与实际进出边界均已存档。进入实体星环阶段。

## 阶段 3 · 实体星环与机械运动

### 实施状态

已完成。实体几何、离屏和实机同条件前后对照、满载整圈、停泊及重新启动已验证。

### 本阶段目标

让三道旋转星环在关闭能量场、发光和后处理时仍有独立的工业轮廓，并将机械检查定位到实际静态结构。

### 实际修改

- 因果环使用浅色陶瓷承力面、紫灰相位卡匣及冷色内壁。演算环使用深色装甲、散热片和内侧矩阵卡匣。膨胀环使用灰铂承力面及暖金交换接口。五个转子和 20 个固定机械组件沿用各自的世界锚点。
- 离屏静态结构预览读取 CTS 的楼梯和梯子方块状态。楼梯父模型读取 Minecraft 1.20.1 客户端 JAR 的原版模型，动态机械编译真实的机械 Shader。
- Forge 采集工具增加固定机位机械录像，绑定演算环外转子的服务端和客户端实际时钟与相位。配置和相机不符合或任一相位未满一圈时采集失败。

### 修改文件

- [轨道机械几何生成器](../tools/chaos/kinetic_meshes.py)及[打包几何](../src/main/resources/assets/gt_shanhai/kinetic/meshes.json)。
- [离屏机械预览](../tools/chaos/kinetic_preview.py)、[Forge 采集入口](../tools/chaos/orbital_engineering_forge.py)、[客户端相位回执](../src/test/kubejs/chaos_engineering_client.js)和[服务端相位回执](../src/test/kubejs/chaos_engineering_server.js)。

### 技术实现

现有共享 GPU 网格与实例矩阵负责实体绘制。截面沿每道环的既有外半径收敛，生成器输出独立承力块、装甲、连接部和卡匣，沿用 16×16 方块图集及三档网格。已有机械驱动提供各轴的转速、制动和锁定相位。三个环的 25 处机械包络已对实际 CTS 方块坐标检查。

### 视觉对照

RTX 4060 Laptop 离屏以 800×600、垂直 FOV 60°、固定相位 0.170 生成三道环各三档 LOD 和叠加 CTS 遮挡画面。输入网格已从两个正式 JAR 的 GSRA 资源包解出，视图独立执行同一机械 GLSL。两版各 41 帧的模拟整圈保留在各自证据目录。[离屏前后图](../build/chaos-computation-phase-2/stage-3/offscreen/fixed-ab-gallery.jpg) · [新网格模拟整圈](../build/chaos-computation-phase-2/stage-3/offscreen/after/compute-revolution.webp)

两版实机为 Forge Fancy、1440×900、FOV 70°、GUI Scale 2、默认画质、关闭场效、HDR 和 Bloom。两版均原生已成形，演算为 `limit/100`，相机固定在 `(5187.94, 151, 4124.44)`、yaw 53.678°、pitch 0.509°。各 83 帧按真实时间戳编码。对照图选取相位差小于 0.005 圈的三组画面，首组选帧相位一致。[实机对照](../build/chaos-computation-phase-2/stage-3/forge/fixed-ab-gallery.jpg) · [候选实机录像](../build/chaos-computation-phase-2/stage-3/forge/after/chaos-engineering-mechanical.mp4) · [对照回执](../build/chaos-computation-phase-2/stage-3/forge/comparison-receipts.json)

同眼位补拍停泊、联机加速和投料后三个真实状态。停泊时两端驱动均为 `LOCKED`、转速与锁销开度均为 0。主控实际启动，运转进入 `computation_sync`，两个实测相位开始变化且锁销打开。空队列阶段采图后投样 64 份，确认完成数从 1 增至 2 后拍摄负载 100% 的计算帧。[停泊](../build/chaos-computation-phase-2/stage-3/forge/lifecycle/screenshots/chaos-engineering-lifecycle-idle.png) · [加速](../build/chaos-computation-phase-2/stage-3/forge/lifecycle/screenshots/chaos-engineering-lifecycle-accelerating.png) · [进入计算](../build/chaos-computation-phase-2/stage-3/forge/lifecycle/screenshots/chaos-engineering-lifecycle-computing.png)

### 性能对照

五个转子在 LOD 0 / 1 / 2 共 33,200 / 11,280 / 9,840 个三角形，候选为 22,160 / 9,360 / 9,360。两版实机机械闭环窗口分别为 42.95 秒及 43.15 秒，各用 8 GiB 堆。

| 机械窗 | 修改前 | 修改后 |
| --- | ---: | ---: |
| 机械实体 GPU P50 / P95 | 0.044 / 0.045 ms | 0.039 / 0.041 ms |
| 帧间隔 P50 / P95 / P99 | 8.37 / 10.43 / 12.37 ms | 8.36 / 10.41 / 12.44 ms |
| 1% Low | 70.97 FPS | 67.65 FPS |
| 集成服务端 P95 | 5.00 MSPT | 5.05 MSPT |

此窗口用于机件闭环，60 秒同条件性能对照留待阶段 8。[旧版 SHDT](../build/chaos-computation-phase-2/stage-3/forge/before/shdt.csv.stages.csv) · [新版 SHDT](../build/chaos-computation-phase-2/stage-3/forge/after/shdt.csv.stages.csv)

### 验收结果

- 六项装配姿态、运动回放及特效拓扑测试通过。Forge `releaseJar verifyModJar` 通过，加载的候选 JAR SHA-256 为 `0868768c6f6989e7cf742095dead627ffcbb57e636f7901cddd27e8f07d9ae3e`。
- 离屏三道环在无发光状态各有实体截面，叠加实际方块位置的遮挡画面已存档。
- 两版实机确认演算环外转子完整旋转。候选 42.843 秒内，客户端和服务端均确认超过 1.01 圈。两版均供能 24 路，各接收样本 108 份、实际完成 48 份，客户端正常退出。

### 已知问题

实机录像覆盖单台满载及同机位外环。回锁已有终态图，停机到回锁的连续多视角验证放在状态阶段。离屏方块底色使用预览光照，真机以对应帧缓冲为准。

### 后续处理

真实运动、停泊和再启动回执均已归档。进入戴森壳体和节点的对照验收。

## 阶段 4 · 戴森壳与分布式节点

### 实施状态

已完成。壳片、节点实体和运行回执门控已实现，GPU 掩码检查、离屏和 Forge 同机位对照通过。

### 本阶段目标

提升 24 个壳片和 8 个戴森节点的机械层次，壳片传输指示对应实际供能回执。

### 实际修改

- 壳片和展开翼改为加厚骨架及内凹交换面。节点陀螺新增分层材质与可识别的接口截面。东侧 0 号节点轴心上移 1 格，避开下方样本管。其余节点和 24 路输运端点位置保持原样。
- 壳面绘制分别接收实际壳片装配掩码与供能掩码，每片使用独立相位。没有供能回执的壳片保留低强度静态轮廓。候选仍使用单批静态壳面网格。

### 修改文件

- [机械几何生成](../tools/chaos/kinetic_meshes.py)、[间隙校准](../tools/chaos/kinetic_layout.py)、[机械网格](../src/main/resources/assets/gt_shanhai/kinetic/meshes.json)和[装配矩阵](../src/main/resources/assets/gt_shanhai/kinetic/layout.json)。
- [壳面绘制](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRingMesh.java)、[效果入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java)、[壳面顶点 Shader](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_ring.vsh)、[片元 Shader](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_ring.fsh)和 [Shader 配置](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_ring.json)。

### 技术实现

0 号节点包络相对最近实心块的距离从约 3.14 格增加到约 3.83 格，认证半径 3.60 格。动态求解复用该离线校验过的布局。现有壳面静态顶点索引在顶点阶段测试实际 `dysonActive` 的对应位，片元阶段按活动位显示扫描与回传脉冲。至少有一片已装配的壳可见才提交静态批次，由顶点 Shader 裁剪其余壳片。

### 视觉对照

独立 RTX 4060 Laptop OpenGL 预览从修改前后 JAR 读取原始网格、布局、Shader、模型与 16×16 贴图。匹配白天、夜间、裸壳、壳片 08 与节点 00 机位，关闭中央微缩宇宙与发光；姿态动画使用已标记的模拟轴相位。[离屏对照](../build/chaos-computation-phase-2/stage-4/offscreen/fixed-ab-gallery.jpg) · [候选节点模拟运动](../build/chaos-computation-phase-2/stage-4/offscreen/after/node-00-rotation-day.webp)

两版实机拍摄同样的节点 00、赤道壳体近景及整机远景。均为 Fancy LDR、1440×900、FOV 70°、默认画质、同宇宙种子与同日间时间。前两张关闭场效与中央核心，最后一张恢复完整合成。实机保留实时姿态，精确机械相位对照见离屏图。[Forge 实机对照](../build/chaos-computation-phase-2/stage-4/forge/fixed-ab-gallery.jpg)

### 性能对照

典型节点陀螺的 LOD 0 / 1 / 2 共 2,656 / 1,128 / 984 个三角形，候选降为 1,632 / 936 / 936。约 0.8 秒的实机取景窗口内，节点近景的实体 GPU P95 为 0.053 → 0.052 ms，壳体近景为 0.030 → 0.029 ms，远景的壳面 Shader 两版均为 0.040 ms。窗口只用于核对各绘制路径。[旧版分阶段记录](../build/chaos-computation-phase-2/stage-4/forge/before/shdt.csv.stages.csv) · [候选分阶段记录](../build/chaos-computation-phase-2/stage-4/forge/after/shdt.csv.stages.csv)

### 验收结果

- `releaseJar verifyModJar` 和 4 项装配、拓扑测试通过。候选 SHA-256 为 `dfcf9fd796db5f76ebdd90718493c537b43f3d62705d9498c5d1526e5901f441`。
- 布局生成检查覆盖 233 个实例。24 路输运兼容检查包含 48 个实际端面、1,637 个空域单元及升降关节包络。
- 独立 Shader 掩码探针逐个启用壳片 00 和 23，分别测得 27,978 与 31,704 个动态像素，未激活的对应半屏在两时点逐像素一致。[探针截图](../build/chaos-computation-phase-2/stage-4/offscreen/shell-mask)
- 两版实机均确认原生已成形、负载 100%、客户端收到 24 片壳和 8 个节点的供能回执。两组各接收 83 份样本、实际完成 23 份。

### 已知问题

节点没有独立任务账本。壳片与节点姿态反映真实供能及机台阶段，局部相位属于客户端演出。

### 后续处理

进入物质与数据收发的视觉流程验收。

## 阶段 5 · 物质输运与分布式演算

### 实施状态

已完成。限定拓扑的演算特效、独立 24 秒序列、Forge 前后循环和实际完成回执已核验。

### 本阶段目标

赋予物质、能量、调度与回传有方向的分工，确保光流只沿已有管段和设备端面出现。

### 实际修改

- 提取与能量流由实际供能和抽取回执驱动。预先筛出已连通的能量、物质和数据管段。沿真实捕获口与转换面的局部流动保留各自形态。
- 调度、运算和回传使用 8 秒周期。演算需求限制可同时表现的簇数，常亮底光和数据包在换簇前后各渐变 0.40 秒。独立的控制器与演算环端面可显示已供电的待机心跳。
- 接收完成回执后才允许表现回传及低频反馈。已停止或未达到对应阶段的机器不再发出活动数据包。

### 修改文件

- [装置特效与时序](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java)、[输运状态测试](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalTransportPlaybackTest.java)和[离屏采样](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java)。
- [真机演算周期采集](../tools/chaos/orbital_engineering_forge.py)及两端测试脚本。

### 技术实现

控制器与演算环只使用结构导出的真实中继端面、认证管段及其正反方向。捕获锥体止于第一处实体，跨设备的光效只在有导出路径的区域绘制。戴森组件继续读取实际 24 路供能。每周期 4 / 2 / 1 是客户表现的活动簇上限，计算链路没有独立逐节点任务与逐包完成回执。

### 视觉对照

两版离屏采用相同的模拟负载、真实结构锚点、宇宙种子、固定远景和 0.5 秒采样间隔，共 49 帧。另存中继端面收发近景，方便观察沿导出管段传播的短包。[离屏同参数静帧](../build/chaos-computation-phase-2/stage-5/offscreen/fixed-ab-gallery.jpg)

两版实机均设为默认画质 LDR，场效和机械开启、候选与旧版相机一致。旧版双端各覆盖 24.25 秒，候选分别覆盖 24.15 和 24.10 游戏秒。两版录制窗均新增 24 份完成回执。[旧版 Forge 录像](../build/chaos-computation-phase-2/stage-5/forge/before/chaos-engineering-flow.mp4) · [候选 Forge 录像](../build/chaos-computation-phase-2/stage-5/forge/after/chaos-engineering-flow.mp4)

### 性能对照

固定远景的短窗口同为 8 GiB 堆，数据网络 GPU P95 从 0.596 ms 到 0.027 ms，能量网络从 2.075 ms 到 1.444 ms。帧间隔 P95 / P99 从 11.57 / 14.18 ms 到 10.55 / 13.13 ms。此视角没有显著提交近端计算阵列，阶段 8 仍需以 60 秒取样窗口核对常态和近端。[旧版 SHDT](../build/chaos-computation-phase-2/stage-5/forge/before/shdt.csv.stages.csv) · [新版 SHDT](../build/chaos-computation-phase-2/stage-5/forge/after/shdt.csv.stages.csv)

### 验收结果

- 9 项输运门控与实际拓扑测试通过，Forge `releaseJar verifyModJar` 通过。候选 SHA-256 `1fa1ced9dd73ce0f4cfa3448d783a06042bedae5379cfa172443e958a81336ed`。
- 同一资源与着色器的独立 GPU 路径通过 24 秒序列。实机两端各超过 480 刻，真实负载保持 100%，两次 Forge 均验证候选哈希并正常退出。

### 已知问题

巨构远景可见采集流和整机节奏。短距离数据包需要近景才能辨认。实际收取资源与产出以服务端回执为准，局部活动序列属于可视化映射。

### 后续处理

验证网络回执迟到、停机及资源重载时连续的视觉状态。

## 阶段 6 · 统一视觉状态与连续动画

### 实施状态

已完成。共享时钟、负载插值、迟到制动和回锁已实现，通过独立回放及真实停机重启。资源重载另有已验证回执。

### 本阶段目标

由同一机器回执驱动核心边界、运行特效和实体机械，保留中断、回锁及资源重载时的连续性。

### 实际修改

- 每台机器的视觉状态使用 Forge 场景的暂停感知帧分数。对小幅网络时钟回退保持当前画面，对需要重同步的时钟从新刻度累计表现时间。核心亮度、约束场、引流和机械采样共享同一处机器视觉状态。
- 帧对象负责 GPU 和几何资源，机械回放状态由所在机台持有。重载释放共享及每台机器的 GPU 对象和几何缓存，保留机台的视觉时钟和进行中的插值。世界卸载会释放机台状态。
- 迟到的制动回执先停止向不允许的方向转动。双方轴停转并收翼后，必要时低速校准，随后用 12 刻回锁，被重启打断时从已经显示的相位和锁销位置接续。

### 修改文件

- [视觉状态](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalEffectState.java)、[世界渲染入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java)、[装配采样](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.java)和[机械回放](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMotionPlayback.java)。
- [时钟和负载测试](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalEffectStateTest.java)及[迟到制动专项](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMotionPlaybackTest.java)。

### 技术实现

服务端驱动仍给出权威相位、负载与锁位。在已显示姿态越过权威锁位时，玩家所见姿态需要校准。使用真实演算环惯量、80 刻迟到的重放中，原版反向速度最低到 −11.37 RPM，初次候选虽消除该反转，但曾一次重建约 0.0613 转。最终校准窗口覆盖此场景，最大实测速度为 0.400 RPM，单刻回调不超过 0.000334 转。超出 360 刻校准预算的回执在台面停转后直接重建到权威姿态，再回锁。[定量轨迹](../build/chaos-computation-phase-2/stage-6/offscreen/computation-ring-braking-summary.json)

### 视觉对照

在相同机械网格、着色器、相机及采样时点，用两个版本的真实 Java 回放驱动独立 OpenGL。回执延迟由夹具控制，序列包括保护制动、回锁途中启动、再中断和满载回复。[166 帧独立前后录像](../build/chaos-computation-phase-2/stage-6/offscreen/observer-after-delayed-brake.webp)

最终候选 Forge 同一机械机位记录了停止前满载、实际断电、减速、两端回锁、再次加速和恢复满载的 67 帧。处在零转速及锁销闭合两端回执后才重新启动控制器，之前的待料继续用于计算。运行状态采样没有更改任何结构块。[Forge 停机重启](../build/chaos-computation-phase-2/stage-6/forge/restart/chaos-engineering-restart.mp4) · [双端回执](../build/chaos-computation-phase-2/stage-6/forge/restart/capture-summary.json)

### 性能对照

本阶段的晚回执重放使用确定性世界刻。资源重载实际耗时 19.886 秒，重载前后仍采集到已成形的真实满载状态。重载候选与本阶段停机录像候选只在机械回放类的迟到校准预算上有差异，重载材料、Shader 和资源管理代码相同。停机录像的 17.95 秒取景窗帧间隔 P50 / P95 / P99 为 8.36 / 10.69 / 12.74 ms。[Forge 重载回执](../build/chaos-computation-phase-2/stage-6/forge/reload/capture-summary.json)

### 验收结果

- 全部 41 项混沌演算测试通过，含真实演算环惯量的迟到制动，Forge `releaseJar verifyModJar` 通过。最终候选 SHA-256 为 `56b9fe893219a4740bcbc5882d880c82fd7856d9cf54718989fd0f926a3fb896`。
- Forge 中实际资源包已重新加载，保持成形及后续计算，可再次绘制同机位画面。此轮共接收样本 76 份，结束时完成 16 份，客户端正常退出。
- 最终候选停机和重启信号间隔 130 世界刻。两端均在经过回锁后开始重新加速，恢复段在真实队列中新增完成。此轮共接收 69 份并完成 8 份，客户端正常退出。

### 已知问题

多人实际延迟下的保护路径和高于 360 刻校准预算的姿态恢复仍需实机观测。

### 后续处理

进入昼夜及颜色合成验收。

## 阶段 7 · 构图、材质与昼夜合成

### 实施状态

已完成。材质与色彩空间修正、固定取景和独立 GPU 的亮暗 LDR、HDR、Bloom 对照通过。Forge 原生 LDR 与 HDR/Bloom 也均有实测绘制回执。

### 本阶段目标

让中央宇宙保有视觉焦点，同时保留前景结构、低亮功能照明及白天的采集束细节。

### 实际修改

- 机械遮罩作为显示颜色读入，HDR 才使用显式解码的线性辐射。LDR 从同一不透明底材估算进行显示增量合成，避免浅色底材上的高亮失真。昼夜日照系数在不透明和发光通道共用。
- 收敛核心抽取内管亮度，保留实际口缘和输运。采集束的介质散射与发光细丝分别累加，LDR 合成保留沿采集方向的细丝轮廓。
- 从认证 CTS 评估相机视线，选用无遮挡较多的远景机位，使用同一机位对照旧版和候选。未修改承力梁、楼梯、结构判定或储藏设备。

### 修改文件

- [机械发光 Shader](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_kinetic.fsh)、[采集束 Shader](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_capture.fsh)、[场光入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java)与[日照参数](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java)。
- [机械 Shader 配置](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_kinetic.json)、[机械绘制](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.java)、[离屏色彩探针](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java)及[Forge 昼夜采集](../tools/chaos/orbital_engineering_forge.py)。

### 技术实现

LDR 机械发光把单层在真实装甲底色的线性合成转换为有界显示增量。HDR 机械发光保持线性，进入现有色调映射和 Bloom，场光遵守原世界深度。采集体在 HDR 合成散射和发光两项，在 LDR 以体积透射合成散射、以加法保留沿流线的发光丝。默认 LDR 无需建立额外 Render Target。

### 视觉对照

离屏固定 1440×900、FOV 70°、同种子、同模拟满载回执，覆盖亮背景 LDR、暗背景 LDR、HDR、HDR 加 Bloom。采集口亮背景的固定区域内，旧版、散射单项试验和最终补充发光丝后，超过 8 级背景差别的像素分别为 30,551、23、12,544。线性发光探针在相同底材的单层参考中，与现有 HDR 显示结果相差最多 1 个 8 位色阶。[机件发光探针](../build/chaos-computation-phase-2/stage-7/offscreen/kinetic/field-probe.json)

方块全体积的离线视线采样里，新机位的核心整体可见率为 41.65%，原远景机位为 32.27%。其中心可见率约为 75.86% 和 62.07%。新旧 Shader 前后成对截图各自使用固定机位。该采样用于取景，实际遮挡依据 Forge 输出。[CTS 视线采样](../build/chaos-computation-phase-2/stage-7/cts-view-scan.json)

两版实机分别保存正午、午夜的正面和远景，默认 LDR 及实际 HDR/Bloom 各四张。相机、分辨率、FOV、gamma 1.0、成形和运行回执匹配。双方实际读取的减少动态偏好均为 `false`，属于同运动模式取景。独立 OpenGL 不含游戏地形光照，保留相同的测试背景和场光输入。[Forge 默认 LDR](../build/chaos-computation-phase-2/stage-7/forge/ldr-ab-gallery.jpg) · [Forge HDR/Bloom](../build/chaos-computation-phase-2/stage-7/forge/hdr-bloom-ab-gallery.jpg) · [独立 GPU 对照](../build/chaos-computation-phase-2/stage-7/offscreen/fixed-ab-gallery.jpg)

### 性能对照

每个增强取景窗约 2.5 秒。候选四机位的 Bloom GPU P95 为 0.664／0.671／0.829／0.921 ms，最终合成 GPU P95 为 0.022／0.026／0.018／0.019 ms。窗口用于确认通道实际绘制，长窗口放在性能阶段。[候选取景记录](../build/chaos-computation-phase-2/stage-7/forge/after/capture-summary.json)

### 验收结果

- 独立 OpenGL 通过亮暗 LDR、HDR 和 Bloom 编译、合成及各取景检查。
- 首次 Forge 基准被继承存档中的归墟异步结构检查阻塞。用实际安装的 JAR 与存档 NBT 定位两处控制器，在另一个隔离副本中剔除两个无关区块槽。读取四个混沌轨道区域文件重新哈希，内容完全相同。[隔离记录](../build/chaos-computation-phase-2/stage-7/verification/orbital-fixture.json)
- 最终 JAR 与独立探针的 Shader 文件逐字节相同，41 项混沌演算测试和 Forge `releaseJar verifyModJar` 通过。候选 SHA-256 `5430e948e002880cec79be1da78cd0fcf424d508b238a036de47c9a972f8c2f3`。
- 两版 16 张 Forge 图全部通过实际相机、昼夜、高动态范围与 Bloom 绘制回执。两轮均接收 132 份并完成 73 份，客户端正常退出。

### 已知问题

原版渲染 pipeline 的增强验证要求实际 HDR、Bloom 绘制回执。第三方光影和 Fabulous 各需独立复验。

### 后续处理

按同机位、同负载及相同堆容量比较正式场景性能。

## 阶段 8 · 画质、资源预算与性能

### 实施状态

逐类画质、自适应预算和三维动态分辨率已实现。首版标准档六个实机长窗、四档预算、双机满载和同帧渲染保留在下方。当前制品、补充验收和性能复测记录见本节末。首版持续运行及功能回归见阶段 10。

### 本阶段目标

在标准档保留 LDR 视觉层次，让体积、实体及运行特效有可复验的独立预算，并核对充分预热后的帧时间尾部。

### 实际修改

- 标准档仍为 `MEDIUM`，完整预设为极低 `VERY_LOW`、低 `LOW`、标准 `MEDIUM`、高 `HIGH`、极高 `VERY_HIGH`、极致 `ULTRA` 和 `CUSTOM`。沿用 `OFF`、`ADAPTIVE`、`OFFSCREEN`。
- 首版自定义档在 `[custom]` 配置几何 LOD、采集和宇宙体积档、输运细节及渲染距离。`pocketRefraction`、`galacticLens`、`hdr`、`bloom` 保持独立配置。未覆盖单项细节时，星系内容、星环及戴森结构继承共享几何 LOD，物质和数据细节继承输运预算。极致在近景域内最多 48 步，只有投影区域不超过 180,000 像素才使用原尺寸的局部采样。
- 首版 `ADAPTIVE` 使用已显示帧的采样间隔。90 帧后根据平滑帧时间调整一级，超过 23 ms 降级，低于 17.5 ms 恢复。首版依序调整输运密度、体积采样及几何细节，续作细分为六级。天体布局使用原种子。停用分析时丢弃跨场景的时间间隔。

### 修改文件

- [画质配置](../src/main/java/com/dishanhai/gt_shanhai/config/OrbitalClientConfig.java)、[画质和视图入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java)、[星系和体积预算](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java)。
- [画质预算测试](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderBudgetTest.java)、[实机采集与帧时间](../tools/chaos/orbital_engineering_forge.py)。
- [旧档复查](../src/main/java/com/dishanhai/gt_shanhai/mixin/StellarPatternBufferLoadMixin.java)、[结构锁竞争调度](../src/main/java/com/dishanhai/gt_shanhai/common/machine/part/StellarPatternBufferAdmission.java)和[主动核验与故障读取](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/ChaosConstruction.java)。

### 技术实现

几何、体积和输运预算经同一站点视图生效，从各自包围盒距离与投影覆盖范围取当次细节。沿用已按种子缓存的天体图集及网格，传输阶段只遍历预先准备的功能拓扑。客户端配置不写服务端机器、资源或队列。

### 视觉对照

同机位的标准档和多档切换取景用真实成形的 `limit`、100% 负载。相机和客户端画质均随实际帧缓冲回读。[标准档对照](../build/chaos-computation-phase-2/stage-8/forge/standard-ab-gallery.jpg) · [四档实机原图](../build/chaos-computation-phase-2/stage-8/forge/quality/screenshots)

### 性能对照

用 RTX 4060 Laptop、JDK 21.0.11、相同 8 GiB 堆上限和 120 FPS 上限测试。正式比较固定昼光、种子、Fancy 1440 × 900、FOV 70°，实际关闭 HDR 和 Bloom。进程专用、共享显存按 Windows PID 采样。CPU 和 GPU 项记录对应 SHDT 阶段，粒子和绘制数为已有埋点覆盖范围。

第一次基准的三段计时完成，但 SH-Better-UI 的模块持久化偏好覆盖了 TOML，实机读到 `reduced_motion=false`。采集工具补写隔离副本内的模块偏好并保留实际读数校验，首轮统计仅留作原动效状态参考。[首轮真实回执](../build/chaos-computation-phase-2/stage-8/forge/motion-settings-first-attempt/capture-summary.json)

首次候选进入世界时，Architectury 9.2.14 的 `NetworkManagerImpl.sendSyncPacket` 在玩家登录期间遍历 `HashMap` 抛出越界异常。该轮未到达机器，关闭了已确认的隔离进程，保留日志，随后从同一模板用相同 JAR 重试。[登录异常日志](../build/chaos-computation-phase-2/stage-8/verification/architectury-login-race.log)

下表取每版三个独立计时窗口的中位数。每个窗口的实机与 SHDT 同时覆盖至少 61.49 秒，采集前已实际演算并预热。两版实际回读 `reduced_motion=true`、`MEDIUM` 以及其余设置一致，均由原生 GT 记录成形，分别实际接收 263 份并完成 206 份。专用显存为孤立客户端进程的计数器高分位，候选的第三轮显存采样有 54 个点，其余窗口各约 61 点。堆已用量为取景瞬间，三轮均未发生 Full GC。[六窗原始指标](../build/chaos-computation-phase-2/stage-8/performance-six-windows.csv) · [基准回执](../build/chaos-computation-phase-2/stage-8/forge/before/capture-summary.json) · [候选回执](../build/chaos-computation-phase-2/stage-8/forge/after/capture-summary-with-gpu-counters.json)

| 指标 | 阶段 0 基准 | 阶段 8 候选 |
| --- | ---: | ---: |
| 平均 FPS（上限 120）／1% Low | 118.51 / 82.10 | 118.78 / 86.60 |
| 帧间隔 P50 / P95 / P99（ms） | 8.36 / 10.15 / 10.73 | 8.35 / 10.01 / 10.55 |
| 渲染线程 P50 / P95 / P99（ms） | 2.16 / 3.66 / 5.09 | 1.44 / 2.17 / 2.90 |
| 深空域 GPU P50 / P95 / P99（ms） | 2.13 / 3.25 / 4.35 | 1.67 / 2.40 / 2.93 |
| 场景快照、星系、不透明机械 GPU P95（ms） | 2.373 / 0.527 / 0.026 | 1.492 / 0.553 / 0.025 |
| 服务端 MSPT P50 / P95 / P99（ms） | 3.21 / 4.91 / 6.57 | 3.01 / 4.28 / 5.48 |
| 进程专用、共享显存 P95（MiB） | 566.82 / 55.09 | 576.89 / 53.09 |
| 取景时 JVM 堆已用量（GiB） | 5.82 | 6.45 |
| 已埋点 Draw Call／点与粒子（每帧） | 35 / 11,034 | 33 / 10,970 |

此机位星系绘制的 GPU P95 增加约 0.026 ms，包含新星系视线积分和局部消光。深空域及其场景快照时间下降，父子 pass 的时间有重叠。显存与 JVM 快照略增，进程级计数包含其他模组，不能据此归因单个资源。几何档位保持默认时，RTX 4060 Laptop 的渲染线程及长尾未出现明显性能回退。

四档切换各有 9.5 秒左右的同机位专项。`VERY_LOW`、`MEDIUM`、`ULTRA` 和 `CUSTOM` 的深空域 GPU P95 分别为 1.95、2.20、2.84 和 2.43 ms。可见点及粒子的逐帧中位数分别为 610、10,970、25,724 和 25,724。自定义保持最细几何，因此天体点数与极致档相近，同时用低档的体积采样。正面视角的同窗输运细节不能用全场点数推断。[实际切换回执](../build/chaos-computation-phase-2/stage-8/forge/quality/capture-summary.json)

独立 OpenGL 使用同一候选包的着色器、种子和机位，每档记录 60 个有效 GPU 体积样本。投影覆盖 98,910 像素，四档实际积分步数按顺序为 10、24、48、17，仅 `ULTRA` 走原尺寸体积，体积阶段 GPU P95 分别为 0.0215、0.0276、0.0471、0.0246 ms。`CUSTOM` 与极致档有相同的天体点采样，其体积为 `LOW`。离屏场景使用固定相位与模拟负载。[离屏实测](../build/chaos-computation-phase-2/stage-8/offscreen/budget-summary.json) · [离屏图片](../build/chaos-computation-phase-2/stage-8/offscreen)

自适应首次冷启动触发了既有旧档复查的锁循环。模板中主控早于玩家路线被持久区块票据加载，图样准入的已成形复查等待 `patternLock`。此时 GT 异步检查持锁，Radium 把区块读取转回服务端主线程并等待。无法由堆栈判定区块是否已驻留。修复使用 `tryLock`，竞争时留到服务端维度的后续 tick 重试，维度卸载清空待处理项。沿用同一 GT 检查与图样准入；混沌故障读取和玩家主动核验也不会为这把锁阻塞主线程。[锁等待的现场堆栈](../build/chaos-computation-phase-2/stage-8/verification/gt-pattern-load-watchdog.log) · [修复包文件对照](../build/chaos-computation-phase-2/stage-8/lock-fixed/verification/changes.json)

### 验收结果

- `releaseJar verifyModJar` 及 44 项混沌演算定向测试通过。候选 SHA-256 为 `6bbb09a1f2858d61bb20dbfcc183c4a871f2f05e29898ac2ad06b46bdeeec579`。[构建记录](../build/chaos-computation-phase-2/stage-8/verification/gradle.log)
- 旧版和候选三轮实际满载均完成，固定机位、画质和渲染设置一致，客户端均正常退出。
- 四档切换依次生效。实机 `CUSTOM` 回读为几何细节索引 0、体积 `LOW`、输运细节 4、可见距离 192 格，来源为隔离客户端 TOML。共收料 103 份、完成 77 份，客户端正常退出。
- 锁修复候选通过 156 项混沌演算及图样回归测试，`releaseJar verifyModJar` 通过，SHA-256 为 `ea6da6aa525b6974341c4db06ef1b91db243eb29c9a4af958475a87d6d649d54`。该包与四档测试包只有五个服务端或 Mixin 类条目有内容差异，客户端渲染、结构、材质和 Shader 一致。[构建记录](../build/chaos-computation-phase-2/stage-8/lock-fixed/verification/gradle.log)
- 修复后沿用原样保存的已成形模板冷启动，GT 原生映射、实际收料及演算均通过。自适应下将窗口实际帧率上限从 30 调至 120，各记录约 17.5 秒；实测平均 29.96／118.25 FPS，SHDT 顺序分别记录降级 `1 → 2 → 3` 和恢复 `2 → 1 → 0`。共收料 103 份、完成 55 份，客户端退出码为 0。[自适应双端回执](../build/chaos-computation-phase-2/stage-8/forge/adaptive/capture-summary.json)
- 隔离副本第二台通过终端新建，施工与 GT 原生成形约 9.84 秒。两台间距 352 格，使用各自的种子、捕获口和 24 路戴森供能，实际分别收料 143／104 份。在 61.998 秒共同窗口内两台各完成 62 份计算，1,834 个 SHDT 采样帧均检出双核心与双机械绘制。窗口 P50／P95／P99 为 8.36／10.12／10.77 ms，1% Low 82.75 FPS，服务端 MSPT P50／P95／P99 为 3.93／5.87／9.33 ms。双机视距是 24 区块，单机对照使用 21 区块。前两次均有真实双机成形，采集因 Rhino 的局部变量作用域失败。最终将取景确认放进独立回调，双机采集通过并正常退出。[双机实机](../build/chaos-computation-phase-2/stage-8/forge/dual/screenshots/chaos-engineering-dual-medium.png) · [双端和 SHDT 汇总](../build/chaos-computation-phase-2/stage-8/forge/dual/capture-summary.json)

### 已知问题

此轮历史数据仅包含已埋点的子阶段，彼此有嵌套的 GPU 时间无法直接相加。续作增加 `Chaos.World3D` 计时，覆盖世界绘制调用及手部阶段。HUD 和交换缓冲的耗时在此区间之外。

### 后续处理

进入同机位完整回放和动态合成验收。

### 续作 · 逐类画质与三维动态分辨率

客户端配置沿用 `config/gt_shanhai/chaos-orbital-client.toml`。将 `quality` 设为 `"CUSTOM"` 后，下列 `[custom]` 选项独立生效。细节档 `0–4` 由细到粗，`-1` 继承旧设置。已有 `geometryLod`、`flowDetail`、`volumeQuality` 和 `visibleDistance` 的 TOML 可继续读取。[客户端配置](../src/main/java/com/dishanhai/gt_shanhai/config/OrbitalClientConfig.java)

| 选项 | 控制的绘制工作 |
| --- | --- |
| `universeDetail`、`webDetail` | 远景星层、宇宙纤维及团块点阵 |
| `galaxyDensity`、`galaxyInterior` | 星系背景成员数量、星系视线采样及内部恒星 |
| `ringDetail`、`shellDetail`、`nodeDetail` | 星环几何、戴森壳网格及场纹、节点网格和活动细节 |
| `matterFlowDetail`、`dataFlowDetail` | 物质采集与输运、演算集群和数据包 |
| `particleBudget` | 按可见采集路径分配单座巨构的粒子预算 |
| `lodBias` | 投影细节阈值，`-2` 至 `2`，负值在更远处保留细节 |

星系密度沿用原种子及星系 ID。背景成员按尺度和亮度稳定排序，各档共享同一组星系团及主要星系，过渡带逐步改变背景成员透明度。`ADAPTIVE` 依序收紧粒子、星系内部、体积、数据、节点和增强合成，保留宇宙网的宏观布局与主要机械层次。[星系排序](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalGalaxySelection.java) · [预算调用与视距](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java)

`[dynamicResolution]` 可用于各画质预设，默认 `enabled = false`。开启后，`minimumScale` 与 `maximumScale` 是三维世界的线性分辨率边界，合法区间为 `0.50–1.00`。默认边界为 `0.60–1.00`，目标 `targetFps = 60`。游戏限帧和垂直同步生效时会压低目标值。两个边界相同可固定倍率以做同机位对照。手部与 HUD 保留窗口尺寸。Fabulous 和启用的 Oculus／Iris 光影沿用原尺寸。[世界目标与合成](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalWorldResolution.java)

首个缩放候选的真实 Forge 测试复现了 `STENCIL` 回退。原生 GT 处于 `limit/100`，两处取景均维持 1440 × 900，没有提交缩放合成。实装 LDLib 1.0.33.b 在客户端初始化中为主目标启用模板缓冲。修订沿用 Forge 的颜色及 `DEPTH32F_STENCIL8` 分配路径，由颜色线性插值、深度和模板最近邻拷贝完成还原。[首次实机回执](../build/chaos-computation-phase-2/stage-8-followup/forge/scaled-initial-stencil-fallback/capture-summary.json)

独立 OpenGL 用同视角、时间和种子核对首个候选的五项天体预算。逐项变化后恢复配置，基准画面逐像素重现。LDR 单独开启核心 Bloom 时有 10,746 个像素发生记录阈值以上的变化，世界 HDR 处于关闭状态。[离屏回执](../build/chaos-computation-phase-2/stage-8-followup/offscreen/quality-initial/quality.tsv) · [LDR 核心 Bloom](../build/chaos-computation-phase-2/stage-8-followup/offscreen/quality-initial/pocket-bloom-without-world-hdr.png)

修订包在原生 GT `limit/100` 下将两个实机取景的三维视口缩至 936 × 585，实测启用模板附件。主帧缓冲和 PNG 都是 1440 × 900。两组 SHDT 分别记录 5 和 6 个有效 GPU 缩放合成样本。同位 HUD 标题的白字掩码逐像素一致，世界纹理出现预期的缩放差异。画面中的铁块为独立深度诊断，遮挡区域只在标注的探针画面加入。[实机四图对照](../build/chaos-computation-phase-2/stage-8-followup/forge/scaled/native-scaled-foreground-ab.png) · [实机回执](../build/chaos-computation-phase-2/stage-8-followup/forge/scaled/capture-summary.json) · [HUD 像素检查](../build/chaos-computation-phase-2/stage-8-followup/forge/scaled/native-hud-pixel-comparison.json)

独立 OpenGL 调用同一个缩放合成函数，验证普通深度、分绑深度与模板、合绑深度与模板三种帧缓冲。四象限读回深度为 0.11、0.42、0.63、0.83，模板为 3、37、93、184，同时核对了颜色插值、原生视口及原有裁剪状态。修订包提取的 Shader 另通过白天、夜间、球外错过、前景遮挡、球内及兼容深度代理的 HDR/Bloom 组合测试。[深度](../build/chaos-computation-phase-2/stage-8-followup/offscreen/resolution/resolution.tsv) · [分绑模板](../build/chaos-computation-phase-2/stage-8-followup/offscreen/resolution/resolution-stencil.tsv) · [合绑模板](../build/chaos-computation-phase-2/stage-8-followup/offscreen/resolution/resolution-combined-stencil.tsv) · [HDR/Bloom 独立回放](../build/chaos-computation-phase-2/stage-8-followup/offscreen/pocket-bloom)

续作 Forge 本地制品仍为 `4.9.6.Alpha.1`。完整回归有 3,274 项 JVM 测试，3,273 项通过，条件跳过的 JEI Optimizer 项使用实装 JAR 独立通过。8 项 Rust、27 份 GTBSS、EECC 和版本化 JAR 完整性检查通过。上一版的 3,262 个通用类与数据条目逐字节一致，混沌结构二进制与运行拓扑哈希相同。[续作 JAR](../build/chaos-computation-phase-2/stage-8-followup/libs/gt_shanhai-4.9.6.Alpha.1.jar) · [构建及条目核对](../build/chaos-computation-phase-2/stage-8-followup/revisions/e0c64b1e/build-and-jar.json) · [实装 JEI 补测](../build/chaos-computation-phase-2/stage-8-followup/revisions/e0c64b1e/jei-optimizer-installed.log)

并行的宇宙渲染开发在制品冻结后继续修改了三个渲染源码或 Shader 文件。复现本节 JAR 时使用打包时的 54 个文件覆盖记录所示基础提交，原始校验值随快照附送。[制品源码快照](../build/chaos-computation-phase-2/stage-8-followup/revisions/e0c64b1e/source-snapshot.zip) · [工作区文件核对](../build/chaos-computation-phase-2/stage-8-followup/revisions/e0c64b1e/workspace-source-verification.json)

同一制品冷启动隔离 Forge 专服，150.61 秒进入就绪，检测到 65 个混沌通用类，客户端渲染类和缩放 Mixin 的加载数量为 0。服务端保存后退出码为 0，确认进程已退、回环端口可重绑。[专服回执](../build/chaos-computation-phase-2/stage-8-followup/dedicated/dedicated-summary.json)

实机逐轴扫档包含一组继承档与 11 组独立覆盖，使用同机位和真实 `limit/100`，共完成 209 份样本。每组读取两次全部预算，且只有对应项变化。相对继承档，远景星点从 4,431 降到 276，宇宙网从 475 降到 171，星系实例从 1,627 降到 339，星系内部恒星从 6,064 降到 163。壳体降档使不透明机械提交由 61,524 降到 59,364 个顶点，节点活动由 2,232 降到 1,368 个顶点。该正面机位主要用于宇宙核心和外部结构对照。[分类回执](../build/chaos-computation-phase-2/stage-8-followup/forge/category/capture-summary.json) · [逐项绘制计数](../build/chaos-computation-phase-2/stage-8-followup/forge/category/independent-category-work.csv)

近景另取星环、采集段和数据中枢的四组实机对照，每组只将一项从 0 调至 4。星环近景的不透明机械由 108,780 降到 70,380 个顶点，发光几何由 20,016 降到 8,928 个顶点。物质输运由 3,948 降到 3,666 个顶点，数据网络由 1,866 降到 252 个顶点。单独调整粒子上限时保持 `matterFlowDetail=0`，采集粒子的实测最大值由 78 降到 12。八窗共完成 137 份真实样本。[近景逐项计数](../build/chaos-computation-phase-2/stage-8-followup/forge/category-targets/category-closeup-work.csv) · [近景实机原图](../build/chaos-computation-phase-2/stage-8-followup/forge/category-targets/screenshots)

首轮标准档 A/B 每版三段至少 61.50 秒。同一 RTX 4060 Laptop、种子、机位、1440 × 900、120 FPS 上限、8 GiB 堆，LDR 且动效开启。各版本的绘制和点计数分别为 35 与 10,970。三个窗口中位数的帧时间 P99 由 11.18 升至 12.75 ms，1% Low 由 79.81 降至 63.95 FPS，渲染线程 P95 由 2.84 升至 4.51 ms。同一组的服务端 MSPT P95 由 7.00 升至 13.07 ms，深空快照 GPU P95 由 1.92 升至 3.13 ms，星系 GPU P95 由 1.85 降至 1.80 ms。新包记录世界绘制阶段的 GPU 计时，旧包只有既有子阶段的计时。在中间一轮，避开新增 GPU 查询及轮询的帧，其 CPU P95 仍为 4.51 ms，旧包同组为 2.83 ms。现场差异未集中在新增查询的帧。[六窗对照](../build/chaos-computation-phase-2/stage-8-followup/forge/standard-before-after.csv) · [完整阶段统计](../build/chaos-computation-phase-2/stage-8-followup/forge/verified-window-comparison.json)

固定 0.65 的实机生命周期测试暂停 1.042 秒，客户端世界 Tick 保持 1,221,248。窗口缩至 1152 × 720 时，世界目标变为 749 × 468，随后恢复 1440 × 900 和 936 × 585。实际资源重载耗时 34.777 秒，回读确认重载叠层与世界重建阶段释放了目标，恢复绘制后重新分配。两张同机位截图均处于真实满载，整轮收到 77 份样本并完成 17 份，正常退出。[暂停、窗口与重载回执](../build/chaos-computation-phase-2/stage-8-followup/forge/resize-reload/capture-summary.json)

画质自适应实机在 30 FPS 上限采集 31.47 秒，观察到实测 29.83 FPS 和 `1 → 2 → 3 → 4 → 5 → 6`。切换至 120 FPS 后采集 31.58 秒，实测 116.16 FPS，依次恢复 `5 → 4 → 3 → 2 → 1 → 0`。两窗期间收到 143 份实际样本，完成 83 份，客户端正常退出。[六级自适应实机记录](../build/chaos-computation-phase-2/stage-8-followup/forge/adaptive/capture-summary.json)

自动分辨率的三个长窗均使用实际 `limit/100`、1920 × 1080 原生输出、0.55 至 1.00 的缩放边界和 240 FPS 目标。球内 LDR 从 1.00 逐级降至 0.55，实际目标达到 1056 × 594。同机位的 HDR/Bloom 窗有 773 个采样帧同时记录世界 HDR 合成、Bloom 和缩放合成。抬头观察低负载天空的 60.55 秒内，倍率逐步回升到 0.8625，实际目标为 1656 × 932。三窗合计完成 202 份演算，所有 PNG 保留 1920 × 1080，客户端退出码为 0。[三窗与 HDR 同帧回执](../build/chaos-computation-phase-2/stage-8-followup/forge/resolution-pressure/capture-summary.json) · [缩放切换记录](../build/chaos-computation-phase-2/stage-8-followup/forge/resolution-pressure/scale-transitions.csv) · [实测主机计数](../build/chaos-computation-phase-2/stage-8-followup/forge/resolution-pressure/host-sampling.csv)

固定 0.65 请求在 Fabulous 实机保持原生 1280 × 720，在 Oculus 1.8.0 搭配 Complementary Unbound r5.4 实机保持原生 1920 × 1080。两个客户端均进入实际 `limit/100`，确认兼容深度、前景遮挡与口袋合成。Oculus 在光影包最终合成后绘制混沌效果，世界级 HDR/Bloom 保持兼容模式。两个客户端分别收样 72 份、完成 13 份并正常退出。[Fabulous 回执](../build/chaos-computation-phase-2/stage-8-followup/forge/fabulous/capture-summary.json) · [Oculus 回执](../build/chaos-computation-phase-2/stage-8-followup/forge/oculus/capture-summary.json) · [Oculus 实机图](../build/chaos-computation-phase-2/stage-8-followup/forge/oculus/screenshots/chaos-engineering-compat-oculus.png)

同机顺序复测旧包和修订包，各采集一个超过 61.50 秒的标准档满载窗口。帧时间 P99 为 11.74 → 11.01 ms，1% Low 为 67.00 → 74.24 FPS，渲染线程 P95 为 3.63 → 2.44 ms，服务端 MSPT P95 为 7.34 → 5.81 ms。深空快照 GPU P95 为 2.37 → 1.63 ms，整个局部深空域 GPU P95 为 3.29 → 3.59 ms。同一个旧 JAR 在两个测试时段的 1% Low 分别为 79.81 FPS 和 67.00 FPS。相邻复测中显卡均为 P0、核心频率中位数 2625 MHz，整机 CPU 占用中位数分别为 41.9% 和 17.9%。首轮多项指标同时升高的情况在此组复测未重现，保留两组数据及主机采样。[相邻复测](../build/chaos-computation-phase-2/stage-8-followup/forge/standard-adjacent-pair.json) · [GPU 查询帧分组](../build/chaos-computation-phase-2/stage-8-followup/forge/standard-query-strata.json)

双机复验使用两个独立种子和原生 GT 主控。第二台通过正式终端构建并成形，耗时 9.903 秒。两台同屏满载 61.989 秒，每台各完成 62 份。463 个 SHDT 采样帧均记录两次深空合成、两组不透明机械和一次有 GPU 计时的世界缩放合成。世界尺寸为 936 × 585，输出为 1440 × 900。该窗平均帧率为 29.87 FPS，世界 GPU P95 为 6.78 ms，MSPT P95 为 9.47 ms。约 33.47 ms 的帧节奏来源未确认，此窗用于验证双机同帧共享缩放目标。单机标准档性能采用同环境的相邻复测。[双机原图](../build/chaos-computation-phase-2/stage-8-followup/forge/dual-scaled/screenshots/chaos-engineering-dual-medium.png) · [双机回执](../build/chaos-computation-phase-2/stage-8-followup/forge/dual-scaled/dual-scaled-verification.json)

运行验证覆盖 RTX 4060 Laptop、Fancy、Fabulous 和存档中记录的 Oculus 光影版本。自动分辨率的天空回升窗结束于 0.8625。其他 GPU 上的缩放耗时和光影兼容仍待实测。本阶段的 15 次单机测试、双机测试和专服测试均已确认退出。[测试进程核验](../build/chaos-computation-phase-2/stage-8-followup/forge/process-exit-summary.json)

## 阶段 9 · Forge 与独立渲染对照

### 实施状态

已完成。同机位完整 LDR、HDR 和 Bloom 回放、前景深度、Forge 双模式闭环及定点增强均通过。

### 本阶段目标

将正式 JAR 的场景生成、机构布局和生产 Shader 引入同机位独立回放，同时保留游戏实际的成形、状态与拍摄回执。

### 实际修改

- 沿用现有机械离屏宿主，读取真实取景的源核相对眼位、偏航、俯角、帧缓冲大小、FOV、昼夜及减动效偏好。静态结构附件与 Java 深空域共用相机和裁剪面。记录回放使用的种子、文件哈希与模式。
- 静态场景烘焙后，复用生产机械、深空域、约束、采集与演算实例及 HDR 合成。深度探针保留在独立文件。局部域更近的深度写入、前景保护及发光阶段深度不变都有逐像素断言。
- Forge 增加环绕 145 帧路线。逐帧读取实际客户端位置与双端 64 位种子，检查真实满载状态。有实际落盘回执才前进。LDR 和世界级 HDR/Bloom 的绘制分别由 SHDT 核对。

### 修改文件

- [离屏合成](../tools/chaos/kinetic_preview_field.py)、[静态结构附件](../tools/chaos/kinetic_preview.py)、[独立 OpenGL 宿主](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java)。
- [实机入口](../tools/chaos/orbital_engineering_forge.py)、[客户端取景](../src/test/kubejs/chaos_engineering_client.js)和[服务端路线及供料](../src/test/kubejs/chaos_engineering_server.js)。

### 技术实现

输入固定为实机眼位 `(5135.5,140.62,4124.5)`、偏航 `151.821°`、俯角 `21.668°`、1440 × 900、FOV 70°、正午、标准 LDR、同种子及零动效相位。两份快照来自阶段 0 和阶段 8 各自实体包，独立导入真实布局、网格、紧凑拓扑、贴图及 Shader。离屏两版皆使用 `.05 / 700` 裁剪面及烘焙背景，模拟同等 `limit/100` 的视觉输入。游戏的实际投影矩阵、世界光照、区块环境、和逐节点任务由实际客户端画面及各自的回执提供。

### 视觉对照

四联每格为原始 1440 × 900。左栏来自真实 Forge，右栏来自对应版本的完整离屏场景。上为阶段 0，下为阶段 8。测试矩形只出现在单独的 `14-full-field-occluded.png`。[原始四联](../build/chaos-computation-phase-2/stage-9/front-day-full-comparison.png) · [基准独立输出与输入](../build/chaos-computation-phase-2/stage-9/offscreen/snapshot0) · [候选独立输出与输入](../build/chaos-computation-phase-2/stage-9/offscreen/snapshot8)

### 性能对照

实机静态对照的同状态长窗引用阶段 8。离屏按固定几何和深度收据验收，窗口累计 FPS 受宿主和捕图开销影响。

### 验收结果

- 两版实际加载的包与对应离屏冻结输入核对一致。每版合成 152,691 个结构方块、从包装读取 233 个机械部件、通过 24 组万向节生产矩阵对照。无遮挡帧和前景探针各写入更近的核心深度 554,132、499,921 像素，前景探针及后续发光通过深度验证。[阶段 0 独立日志](../build/chaos-computation-phase-2/stage-9/verification/snapshot0-front-day-01-ldr.log) · [阶段 8 独立日志](../build/chaos-computation-phase-2/stage-9/verification/snapshot8-front-day-01-ldr.log)
- 同候选、同机位和同前景附件的独立 HDR 无 Bloom、HDR 加 Bloom 分别通过，保留同样的深度结果。色调映射前的线性峰值为 2.1738。清单附带 HDR 线性色、深度、Alpha 和 Bloom 合成画面。[HDR 无 Bloom](../build/chaos-computation-phase-2/stage-9/offscreen/hdr) · [Bloom 输入与合成](../build/chaos-computation-phase-2/stage-9/offscreen/bloom/layers)
- Forge LDR 路线在 31.689 秒内实拍闭环，共 144 个不同方位、145 张有效帧，逐帧确认真实运行、客户端种子与相机。录像按帧缓冲时间戳编码，FFmpeg 复验解码为 145 帧。闭环后同机位的 LDR 与 HDR/Bloom 均有相应绘制回执。全轮实际收样 116 份，完成 57 份，客户端正常退出。[LDR 动态录像](../build/chaos-computation-phase-2/stage-9/forge/ldr/chaos-engineering-orbit.mp4) · [轨迹和定点回执](../build/chaos-computation-phase-2/stage-9/forge/ldr/capture-summary.json)
- Forge HDR/Bloom 路线复用同一组角度和 245 格水平半径，在 29.685 秒内实拍完整 145 帧。运动段有 865 个 SHDT 采样帧同时记录世界 HDR 合成与 Bloom 的实际绘制和正 GPU 计时。收样 63 份、完成 37 份，客户端正常退出，成片实解码 145 帧。两条录像按各自的实际采样时间播放，逐角度可核对机位。[动态 HDR/Bloom](../build/chaos-computation-phase-2/stage-9/forge/hdr/chaos-engineering-orbit.mp4) · [运动期双 GPU 通道](../build/chaos-computation-phase-2/stage-9/forge/hdr/capture-summary.json)
- 将两次的实拍帧按相同方位并排，统一为每秒五个方位，保持两侧相同缩放。左侧为 LDR，右侧为 HDR/Bloom，播放 29 秒。实际时间的原速视频见上方两份。[双模式逐角度对照](../build/chaos-computation-phase-2/stage-9/forge/orbit-ldr-hdr-angle-comparison.mp4)

### 已知问题

独立宿主可复用游戏相机观测项。裁剪面、环境光和模拟机械回执的输入以清单明示，游戏层的世界动态光照由 Forge 覆盖。

Bloom 目录的调试关闭图来自稍后的重绘，体积 LOD 可能仍在过渡。对照 HDR 与 Bloom 的同一输入应取两次完整合成各自第一幅图。

首次绕观在测试脚本内计算机位时将无效旋转发给 Minecraft，客户端在帧采集前断线。采集入口现在预先生成 145 个有限机位，由 Forge 逐帧确认实际位置与朝向。[首次无效机位日志](../build/chaos-computation-phase-2/stage-9/verification/forge-orbit-first-teleport.log)

### 后续处理

进入完整构建、专服和最终客户端回归。

## 阶段 10 · 最终回归与工程交付

### 实施状态

首版完成本地交付。Forge 完整构建、全量回归、独立 OpenGL、原生 GT 客户端路线、专服、双客户端联机、Oculus 目视、首版制品资源重载和满载持续运行均取得有效结果。续作制品及其验收见阶段 8。

### 本阶段目标

从同一最终产物核对原生 GT 成形、实际收料、损坏与修复、重载、专服图样准入、客户端兼容性和资源生命周期。

### 实际修改

保留各阶段的代码、Shader、取景回执和性能记录。最终候选从固定 HEAD 加本工程差异构建。游戏操作使用隔离客户端或回环专服副本。

机构在服务端游戏时钟回拨时保持当前姿态，随后用一半时钟推进速度收敛到权威时间。窗口内继续接受回拨后合法的新驱动回执。亚刻抖动沿用现有时间钳制。

演算回传由已同步的累计完成序号触发，持续 0.8 秒。同一站点保留一份活动回传和原有数据包预算，重复与过期回执不会累积。待机心跳可在最粗流效档的近距离显示。独立宿主显式提供合成回执的时刻，和实机共用同一个光效包络。

GT 的异步匹配占锁时，采用同一控制器且故障区块仍已加载的最近一次真实诊断，最长三秒。GT 下一次可读取的结果刷新或清除诊断。成功成形、开始施工或控制器更换也会使旧诊断失效。

Oculus 实际启用的帧在方块实体阶段保留世界相机和投影。等光影包完成最终颜色合成，再于 Forge `AFTER_LEVEL` 绘制机械和场效。直接使用主目标中的硬件深度；场景采样、世界 HDR 和体积增强在该兼容路径降级。普通和 Fabulous 路径仍在原有阶段绘制。兼容测试同时核对最终合成后的渲染阶段和实际画面。

### 修改文件

- [机构驱动回放](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMotionPlayback.java)、[机构回归](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalMotionPlaybackTest.java)、[实机采集入口](../tools/chaos/orbital_engineering_forge.py)及[读回校验](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java)。
- [视觉回执字段](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalControllerBlockEntity.java)、[演算回传及心跳](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalInstallationEffects.java)和[定向回归](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalTransportPlaybackTest.java)。
- [GT 故障快照](../src/main/java/com/dishanhai/gt_shanhai/common/machine/chaos/ChaosConstruction.java)及[真实跨线程锁竞争回归](../src/test/java/com/dishanhai/gt_shanhai/common/machine/chaos/OrbitalFaultObservationTest.java)。
- [Oculus 合成后绘制](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java)及[兼容流水线核验](../tools/chaos/orbital_engineering_forge.py)。

### 技术实现

先跑 Forge 完整构建和 `releaseJar`，再以 `shanhaiVerifyJar` 参数核对实际交付 JAR。校对归档加载的制作版本，单独记录本地构建、实机安装、脚本采样和正式发布状态。

首轮全量 JUnit 执行 3,258 项，1 项跳过，21 项缺少隔离工作树的兄弟源码或标准输出路径。补齐 4 个仅作用在测试目录的 junction，逐项确认缺失的 11 个路径可读。原测试与断言照常执行。

### 视觉对照

同机位的阶段 0／候选四联图、原始绕观录像和增强对照已保存于阶段 9。原生 GT 首包的两张实机图均为 1440 × 900、同一机位、标准 LDR 和真实驱动状态。[停机锁定](../build/chaos-computation-phase-2/final/forge/gt/chaos-gt-regression-locked.png) · [区块重载后恢复](../build/chaos-computation-phase-2/final/forge/gt/chaos-gt-regression-resumed.png)

最终 JAR 的独立 OpenGL 使用生产资源和同一固定机位，在 LDR、HDR、Bloom 下均通过前景深度及 24 组关节矩阵检验。三种模式的无遮挡和遮挡探针分别写入 554,132、499,921 个更近像素，后续合成保留已写入的深度。Bloom 线性峰值 2.1738。演算回执使用明确标记的模拟 `limit/100`。[LDR 合成](../build/chaos-computation-phase-2/final/offscreen-delivery/ldr/14-full-field.png) · [HDR 合成](../build/chaos-computation-phase-2/final/offscreen-delivery/hdr/14-full-field.png) · [Bloom 合成](../build/chaos-computation-phase-2/final/offscreen-delivery/bloom/14-full-field.png) · [最终包输入与哈希](../build/chaos-computation-phase-2/final/offscreen-delivery/inputs.json)

### 性能对照

同条件性能变化见[阶段 8 固定机位六窗](../build/chaos-computation-phase-2/stage-8/performance-six-windows.csv)。最终包以 RTX 4060 Laptop、8 GiB JVM、1440 × 900、FOV 70°、标准 LDR、120 FPS 上限及开启动效完成独立的 361.55 秒满载窗口。帧间隔记录 42,986 次，GPU 阶段每 16 帧采样，共 2,687 组。窗口内维持 `limit/100`、24 路戴森供能，最低排队 24 件，完成计数 `16 → 377`。整次实际收料 423 件，最终完成 379 件，客户端退出码为 0。[最终包持续运行回执](../build/chaos-computation-phase-2/final/forge/soak/capture-summary.json)

| 指标 | P50 | P95 | P99 |
| --- | ---: | ---: | ---: |
| 帧时间（ms） | 8.35 | 9.86 | 10.30 |
| 渲染线程墙钟（ms） | 1.34 | 1.83 | 2.23 |
| 深空域 GPU（ms） | 1.59 | 2.07 | 2.40 |
| 服务端 MSPT（ms） | 3.09 | 3.98 | 4.67 |
| 进程专用显存（MiB） | 564.83 | 576.90 | 576.90 |

平均 118.88 FPS，1% Low 89.56 FPS。357 个有效 Windows 进程显存样本的共享显存 P95 为 57.09 MiB。第一分钟专用显存 P95 为 576.90 MiB，后五分钟均为 564.83 MiB。截图检查点 JVM 已用 7.12 GiB，窗口内记录 16 次 GC 暂停，最长 31.66 ms，Full GC 为 0 次。Chaos 埋点每帧绘制中位数 35，点或粒子提交中位数 10,970。[原始 SHDT 阶段](../build/chaos-computation-phase-2/final/forge/soak/shdt.csv.stages.csv) · [显存计数](../build/chaos-computation-phase-2/final/forge/soak/gpu-memory.csv) · [GC 与安全点](../build/chaos-computation-phase-2/final/forge/soak/gc-safepoint.log)

### 验收结果

- `build releaseJar` 和对版本化产物执行的 `verifyModJar` 均通过。Oculus 修复后完整重跑，全量 JVM 用例共 3,266 项，3,265 项通过、1 项按条件跳过、零失败。8 项 Rust 用例及 EECC 构建与打包回归通过。GTBSS 校验 27 份结构的全部元数据和网格行。[最终构建日志](../build/chaos-computation-phase-2/final/verification/candidate-final-shaderpack-regression-retry.log) · [最终验包日志](../build/chaos-computation-phase-2/final/verification/candidate-final-shaderpack-jar-verify.log)
- 本地 Forge 1.20.1 产物版本为 `4.9.6.Alpha.1`，共 37,280,788 字节、7,929 个 ZIP 条目。SHA-256 为 `da0e7e108556fd228f095a22f492f074c1e19e8323b95a5177511b99a0ff8e55`。结构二进制、Shader、运行时包和机械数据已核对。原生 GT、双客户端联机和 Fabulous 样本使用阶段 10 首包 `1b218ad6…`。与交付包对比，差异条目只属于 `OrbitalRenderer`、`OrbitalUniverse`，两版的 1,939 个本模组资源和 2,913 个 common/Mixin 目录条目逐字节一致。最终包另行完成专服冷启动、独立 OpenGL、Oculus 实机与资源重载。[最终 JAR](../build/chaos-computation-phase-2/final/libs/gt_shanhai-4.9.6.Alpha.1.jar) · [构建及验包摘要](../build/chaos-computation-phase-2/final/verification/build-and-jar.json) · [两版条目核对](../build/chaos-computation-phase-2/final/verification/shaderpack-revision-diff.json)
- 定向复验包含机构回放 11 项、回传和视觉状态 10 项、真实跨线程 GT 锁竞争 4 项，均通过。全量任务跳过的 1 项 JEI Optimizer 字节码检查已用实机模板中的 1.1.3-15.49 JAR 和最终编译类独立补跑通过。[JEI 实装补测](../build/chaos-computation-phase-2/final/verification/jei-optimizer-installed.log)
- Forge 客户端通过原生 GT 成形、拆梯故障定位、生存终端用一件物料修复、运行及锁定、三处区块实际卸载再加载。相同种子、待处理样本 30 件、已完成 2 件在停车重载时保持一致。重启后实收样本并恢复 100% 负载、24 路供能、1.35 RPM。再排空并逐件采集三份，均实测 `stable/6%`，实际完成数 `44 → 45 → 46 → 47`。两张实机画面和 23 条原始回执已归档，客户端进程退出码为 0。[实机回归](../build/chaos-computation-phase-2/final/forge/gt/gt-regression-summary.json) · [复现夹具](../build/chaos-computation-phase-2/final/forge/gt/README.md)
- 专服在回环端口两次冷启动。准入正负矩阵确认普通总线和星律配对可成形，外部构件按真实位置拒绝。第一轮关闭准入并保存含外部构件的 `isFormed=1` 存档，第二轮开启再读取同一个存档时 GT 原生停机，诊断确认 `(7,80,8)` 的一件外部总成，停止专服后 MCA 回读 `isFormed=0`。首次试跑写出符合预期的存档，随后夹具误将可选强加载票据当成必需文件。修正后由原生区块载入启动回归，再次验证并确认三个进程结束、端口释放。[专服准入回执](../build/chaos-computation-phase-2/final/dedicated/pattern/summary.json) · [进程与证据校验](../build/chaos-computation-phase-2/final/dedicated/pattern/verification.json)
- 两个真实客户端同时接入隔离回环专服，三端的实装 JAR SHA 一致。两个 1280 × 720 客户端收到同一个站点种子、`limit/100` 及 24 路戴森信号。专服实际收样 69 件，完成计数从 1 升至 11。客户端和专服的退出码均为 0，专服保存后释放端口，类加载追踪中的混沌演算客户端渲染类数量为 0。首轮截图发生在客户端静态区块网格与星系尚未完成绘制时，保留为加载诊断，完整场景待双端就绪后重拍。[双客户端联机回执](../build/chaos-computation-phase-2/final/dedicated/multiplayer/dedicated-orbital-summary.json) · [客户端 A 早拍诊断](../build/chaos-computation-phase-2/final/dedicated/multiplayer/OrbitalQA-front-day.png) · [客户端 B 早拍诊断](../build/chaos-computation-phase-2/final/dedicated/multiplayer/OrbitalQA2-front-day.png)
- 补拍时两端均确认前景区块网格编译及 299 个已渲染区块。两端分别预热 309／274 个世界帧和 8.020／8.048 秒，各有 26 个同时记录深空背景、星系实例和深空合成的 GPU 样本。实际收料 139 件，完成计数从 1 升至 79。两张 PNG 均在得到写盘回执后结束采集。可见前景遮挡、多组星系和采集光效，三端退出码为 0。[双端就绪与取景](../build/chaos-computation-phase-2/final/dedicated/multiplayer/render-ready/dedicated-orbital-summary.json) · [客户端 A 完整画面](../build/chaos-computation-phase-2/final/dedicated/multiplayer/render-ready/OrbitalQA-front-day.png) · [客户端 B 完整画面](../build/chaos-computation-phase-2/final/dedicated/multiplayer/render-ready/OrbitalQA2-front-day.png)
- 1280 × 720 的 Fabulous 实机确认原版透明流程已启用。对真实 `limit/100` 启用 HDR 和 Bloom 选项后，77 个 SHDT 采样帧仍通过兼容代理绘制边界和深空合成，两个阶段均获得 GPU 查询。主场景快照和世界 HDR/Bloom 无提交。[Fabulous 截图](../build/chaos-computation-phase-2/final/forge/fabulous/screenshots/chaos-engineering-compat-fabulous.png) · [绘制回执](../build/chaos-computation-phase-2/final/forge/fabulous/capture-summary.json)
- Oculus 1.8.0 和 Complementary Unbound r5.4 首测的 76 个样本包含边界和深空合成，最终帧缓冲却缺失核心和场效。实际 Oculus JAR 的 `FinalPassRenderer.renderFinalPass` 将光影最终结果重写到主颜色纹理。Forge 47.4.16 在该流程结束后且清除深度之前派发 `AFTER_LEVEL`。首轮截图和计时留作故障复现。[实际缺失画面](../build/chaos-computation-phase-2/final/forge/oculus/screenshots/chaos-engineering-compat-oculus.png) · [首轮绘制回执](../build/chaos-computation-phase-2/final/forge/oculus/capture-summary.json) · [Complementary Unbound r5.4](https://modrinth.com/shader/complementary-unbound/version/r5.4)
- 最终包的 Oculus 实机按相同 1920 × 1080、眼位、朝向、FOV、日照、画质和真实 `limit/100` 重测。76 个 GPU 帧在光影最终合成之后绘制深空与边界。核心、星系和采集光效恢复，前景横梁正确遮挡。固定核心窗口约 93.1% 的像素至少一个颜色通道变化超过 30 / 255，前景横梁窗口约 0.13%。实机正常退出，世界级 HDR/Bloom 保持兼容降级。[原寸同机位对照](../build/chaos-computation-phase-2/final/forge/oculus-after/same-camera-before-after.png) · [像素窗口](../build/chaos-computation-phase-2/final/forge/oculus-after/visual-delta.json) · [绘制回执](../build/chaos-computation-phase-2/final/forge/oculus-after/capture-summary.json)
- 最终包以 127.0.0.1 回环专服单独冷启动，实际加载 65 个混沌演算通用类，客户端渲染类记录为零。专服保存后正常退出并释放端口。[最终包专服](../build/chaos-computation-phase-2/final/dedicated/final-smoke/dedicated-summary.json)
- 最终包用实际客户端资源重载入口完成关闭与重建，耗时 19.868 秒。重载前后以同机位实拍 1440 × 900 标准 LDR，机器持续产出，整轮收样 76 件、完成 16 件、退出码为 0。[资源重载回执](../build/chaos-computation-phase-2/final/forge/reload/capture-summary.json) · [资源重载后截图](../build/chaos-computation-phase-2/final/forge/reload/screenshots/chaos-engineering-reload-after.png)

### 已知问题

- 首版自定义按几何、体积、流效和距离控制预算。后续逐类画质与三维动态分辨率的实现、候选制品和验证分别记录在[阶段 8 续作](#续作--逐类画质与三维动态分辨率)。
- Oculus 兼容路径使用硬件深度和局部代理。当前光影验证覆盖 Oculus 1.8.0、Complementary Unbound r5.4 的默认预设和记录的机位。HDR/Bloom 的世界合成只在可信的主目标路径启用，兼容模式下的局部 Bloom 目前没有独立时序计数。
- GPU 数据覆盖实际埋点的阶段。整帧 GPU 总耗时、不同 GPU 厂商、暂停恢复时的大规模网络延迟、跨公网长时间双客户端运行均未测。数值和画面只对相应夹具、版本与条件负责。

### 后续处理

交付物为本地 Forge JAR、源码和阶段验收档案。记录的 16 个最终阶段测试 JVM 均已退出，回环端口可重新绑定。资源重载、专服停机和实机录像均使用隔离实例。构建输入与已编译的隔离工作树逐文件核对。[测试进程核验](../build/chaos-computation-phase-2/final/verification/process-exit.json) · [构建源文件哈希](../build/chaos-computation-phase-2/final/verification/source-scope.json)
