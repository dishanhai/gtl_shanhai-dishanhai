# 混沌演算第三阶段 · 独立天体与原初白洞

## 阶段 0 · 2026-12-07 基线

同一候选的正午实机原图与原始 SHDT 均已随专案保留。压缩包包含实际客户端回执、GPU 原始逐阶段记录、基线文件指纹和录像解码清单。[Forge 正午](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/baseline/forge-matched-day.png) · [Oculus 正午](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/baseline/oculus-matched-day.png) · [基线原始数据](chaos-phase3-evidence/baseline/measurements.zip)

主机 `ROGSTRIXG18`，Git 根目录 `C:/Users/dishanhai/Desktop/gt_shanhai`。工程原文为 `C:/Users/dishanhai/Documents/GTSH-Chaos-Phase3-Brief-2026-12-07.md`，26,124 字节，SHA-256 为 `78a1fd6d2a9ff0f1d69f1b8ee7285916872ddbbc1360e56e4fd1b17d423edc59`。本专项的编号从阶段 0 重新开始。

Forge 1.20.1 / 47.4.16，GTSH 4.9.6.Alpha.1，HEAD `9fbd5cd72e3987b0c1d33cf2a696948d1e051997` 加本地改动。开始时 92 个已修改或未跟踪文件的状态和内容摘要已冻结。上一专项阶段 19 的最终 JAR、同轮 reobf 输出及八个实装副本的 SHA-256 均为 `73199f5dd389bdb29325ec6b4df49f8164be19c454f18edd1dd34ede947e2e38`。49 个场景、机器、配置及兼容 Java/Kotlin 源文件与同轮 sources JAR 逐一核对，仅统一文本行尾。33 个宇宙着色器、include 和着色程序配置与发行 JAR 逐字节一致。[候选 JAR](../build/chaos-universe/stage-19/forge-build/libs/gt_shanhai-4.9.6.Alpha.1.jar) · [原工作树](../build/chaos-phase3/stage-0/working-tree-before.json) · [本轮核验清单](../build/chaos-phase3/stage-0/verified-baseline.json)

### 固定条件与证据

实机来自上一专项最终候选。正午 6000，站点种子 `-9049056397827770569`，眼位 `(5135.5, 140.61999988555908, 4124.5)`，yaw 151.821°、pitch 21.668°，FOV 70°，1440 × 900，简中、GUI Scale 2、gamma 1.0、MEDIUM、LDR、Bloom 关闭、冻结演化。默认限帧 120。形成回执、收料、演算计数及拍摄时的 `formed/computing/energized`、`limit/100` 均可核对。Forge 实收 181，Oculus 实收 180，两个实例的已完成数均从 0 升到 122。光影包自身的成像曲线随包生效，前后视觉比较须在同一管线内进行。

| 证据 | 本轮核对 | 原件 |
| --- | --- | --- |
| Forge 实机 | 原包 5 个 LDR 机位与 2 个增强机位的 PNG、回执和哈希。另有 60.50 秒正午长窗 | [正午原图](../build/chaos-universe/stage-19/forge-matched/screenshots/chaos-engineering-universe-front-day.png) · [实机回执](../build/chaos-universe/stage-19/forge-matched/capture-summary.json) |
| Oculus 实机 | Oculus 1.8.0 + Complementary Unbound r5.4。5 组 LDR 与 Forge 的眼位、角度、昼夜、画质、gamma、机器状态一致。日志与同帧最终合成埋点可查 | [正午原图](../build/chaos-universe/stage-19/oculus-matched/screenshots/chaos-engineering-compat-universe-front-day.png) · [实机回执](../build/chaos-universe/stage-19/oculus-matched/capture-summary.json) |
| 完整场景离屏 | 4 组原件使用候选的结构、152,691 个方块、24 个万向架、烘焙不透明颜色和深度、生产口袋绘制及模拟满载回执。增强组取同一 LDR 来源机位后单独切换 HDR 或 Bloom | [四组记录](../build/chaos-universe/stage-19/full-scene/status.json) · [正午场景清单](../build/chaos-universe/stage-19/full-scene/universe-front-day-ldr/images/manifest.json) |
| 本轮新跑的完整场景 | 同机 NVIDIA OpenGL 3.3，沿用原始正午颜色、深度及万向架输入。普通帧与前景挑战帧均复现历史 PNG 的完整 SHA-256。夹具两次深度检查分别记录 554,132 和 499,921 个 nearer pixels，前景断言通过。这两个数是夹具所统计的更近深度像素 | [正午 LDR](../build/chaos-phase3/stage-0/full-scene-day/14-full-field.png) · [前景挑战](../build/chaos-phase3/stage-0/full-scene-day/14-full-field-occluded.png) · [GPU 日志](../build/chaos-phase3/stage-0/full-scene-day/replay.log) |
| 实机录像 | 重新全片解码且逐帧校验截图 SHA、种子和负载。Forge 外部环绕 145 帧、Oculus 外部环绕 145 帧为冻结演化路线。Forge 核心环绕 145 帧、内部穿越 241 帧、采集协同 91 帧启用自然演化。穿越片按 20 FPS 编排 | [五支影片的位置、时长和哈希](../build/chaos-phase3/stage-0/media.json) · [内部穿越](../build/chaos-universe/stage-19/forge-interior-motion/chaos-engineering-crossing.mp4) · [采集双端回执](../build/chaos-universe/stage-19/forge-collection-motion/capture-summary.json) |

离屏复跑使用 JDK 21、阶段 19 已编译夹具和项目自身 `build/fg_cache` 内的同版本 mapped Forge JAR。原夹具类路径有一个旧临时缓存条目在本会话不可读。实际参数留在此次输出目录，历史输入和截图未改写。

### 实际渲染路径

生产入口为方块实体同步的场地回执、`OrbitalRenderer.World.render`、站点局部变换和 `OrbitalUniverse.drawPocket`。场的后台任务由站点种子生成布局，渲染线程上传纹理和 VBO。下表以最终源码和生产口袋绘制顺序为据。该种子归档场有 1,704 个星系条目、3 个稀有体、24,792 个恒星点、10 个星团、72 条纤维、5 个空洞、16 个星云。生成总量和单帧提交量分别统计。[调度入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRenderer.java) · [场与 GPU 批次](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java) · [归档场清单](../build/chaos-universe/stage-19/final-inventory.txt)

| 对象 | 几何、着色与局限 |
| --- | --- |
| 深空、宇宙网和空洞 | 深空以球体后交点与视线采样程序场。宏观节点、弯曲的连接和空洞影响粒子分布及体素密度。网状结构同时有点层和体积层。极远景、纤维亮点、星团成员共享点着色器。 |
| 恒星与星团 | GPU 点原语定位于三维，着色器计算屏幕覆盖和尘埃透射。点尺寸夹到 4–16 px，片元中的有效半径封顶 7 px。放大后仍是软圆斑。缺少高权重恒星的球面求交、表面法线和独立演化材质。[星点顶点](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_stars.vsh) · [星点片元](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_stars.fsh) |
| 星系 | 每对象一个面向屏幕的四顶点实例，片元在有方向、有厚度的三维包围体内求交并积分。实例有旋臂、尘带、团块和核，口袋路径按中心深度排序、预乘混合。投影较小时转向廉价代理，多个形态共用密度核，近景精细积分上限 35 步。不同深度的半透明体交叠时，中心排序仅是近似。[星系程序](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_galaxies.fsh) |
| 黑洞、类星体、脉冲星、遗迹和行星状星云 | 稀有体有受种子控制的宿主及位置，上传时走星系实例通道。专用函数已有视界、盘、喷流或壳层等结构，但与星系共享片元预算和计时。部分实例通过屏幕空间局部透镜偏转口袋颜色。行星状星云是气体结构。当前口袋缺少实体行星系统、独立磁星和中心原初白洞。[生成](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalRareBodies.java) · [稀有体着色](../src/main/resources/assets/gt_shanhai/shaders/include/chaos_celestial.glsl) |
| 星云与星际介质 | 九种生成类别有三维密度、发光、消光和空区占用。96³ 图集跨约 44.5 格，采样间距约 0.47 格。标准档主要依靠有限步进和大区域半宽半高积分、再按深度重建。窄结构同时受体素和积分间距限制。近处云气会占据许多像素而缺少细节，深度和色彩已有差异。[密度塑形](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalNebulae.java) · [体积积分](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_cosmic_volume.fsh) · [重建](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalVolumeTarget.java) |
| 物质采集与边界 | 生产采集体沿各面裁切视线，再积分带状介质。巨构本体还有动件与其他输运效果。亮金色大截面和端部外形在近景照片中遮住内部对象。抽取口掩码、节点活动和演算结果已有控制器回执可用。[采集体着色](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_capture.fsh) · [运行态](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalEffectState.java) |

### 可复用实现

| 实现 | 能迁入的部分与资源边界 |
| --- | --- |
| 归墟白洞 | `guixu_white_primary.glsl` 有球、喷流和盘的有限区间、分段积分、光球及前景截断。`guixu_white_world.glsl` 与宿主背景、投影视口和缓存绑定。可分离区间与发射模型，保留口袋自己的颜色源和坐标。[主要辐射](../src/main/resources/assets/gt_shanhai/shaders/include/guixu_white_primary.glsl) · [宿主合成](../src/main/resources/assets/gt_shanhai/shaders/include/guixu_white_world.glsl) |
| 克尔黑洞 | `guixu_kerr.glsl` 的光线状态、临界曲线、薄盘转移和 `guixu_kerr_exterior.glsl` 的外盘路径可作为高权重对象的算法来源。历史帧复用、屏幕 FBO 和整机位置属于原宿主。普通实例沿用有界近似。[克尔着色](../src/main/resources/assets/gt_shanhai/shaders/include/guixu_kerr.glsl) · [预算和资源生命周期](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/blackhole/KerrRenderPass.java) |
| Rust 实验分支 | 本机 Git 对象 `origin/experiment/rust-white-hole@400ac58f0e766d711d43e2706723901c9f006fa0` 中实际读取了 `RustWhiteHoleRenderer.java` 和 `native/white-hole/src/lib.rs`。ABI 2 显式加载 DLL；Java 持有纹理、缓存、缓冲与当前上下文函数表；Rust 在原渲染线程批量下发 GL 4.3 compute、间接分派和内存屏障。调度路径没有逐帧像素回读。部分预算判断跨 JNI，逐天体复用会放大调用数。正式候选使用 Java/GLSL；项目主线的同名 Rust A/B 工具只负责运行 Java 探针。此次没有测量 JNI 独立成本，标准 LDR 可沿用 GL 3.3。[主线 GPU 粒子资源](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/blackhole/WhiteHoleParticleGrid.java) · [A/B 工具](../src/test/rust/whitehole_gpu_ab.rs) |
| 摘星者恒星 | 预览与现场已有球面网格、热辐射和活动参数。空间对流、波段映色、分型日冕与演化阶段权重可单独使用；装置环、收集器、终端相机和整套后处理属于摘星者场景。[球面与等离子体](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRenderer.java) · [三维对流](../src/main/resources/assets/gt_shanhai/shaders/include/stellar_photosphere.glsl) · [日冕分型](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaProfile.java) |

### Forge 与 Oculus 的深度合同

Forge 常规路径在 `AFTER_BLOCK_ENTITIES` 提交。可用时，先对子矩形复制世界色深供采样，再把真实世界深度附到口袋的 RGBA16F 目标。背景、体积、点、星系及边界完成后切回原 FBO，再采样口袋颜色。局部曝光后输出 LDR。写回深度时保留球内不透明前景，无遮挡光线写球后交点。目前的局部透镜已从独立口袋颜色读取。后续在同一口袋内增加光学物体时，采样端与写入端仍需使用不同附件。[口袋目标](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalPocketTarget.java) · [色深采样](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java) · [像素合成](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_pocket.fsh)

活动光影包路径先冻结相机和矩阵，在 `AFTER_LEVEL` 最终合成后消费一次，同帧清除待绘状态。`trustedDepth=false` 跳过世界色深拷贝；暂存目标移除世界深度附件，最终返回主目标，启用硬件深度测试并写球后交点。遮挡物位于球中间时整条射线会让给该方块，可能损失方块前方的内部天体。实机照片中横梁保持在前，现有 SHDT 证明最终阶段确实提交。Oculus 对球内墙体、楼梯、外梁三种相对深度的逐像素挑战仍待测。历史 Forge HDR/Bloom 画面独立存档，默认 LDR 的内部浮点累积不等于启用整世界 HDR。[兼容检测](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/blackhole/BlackHoleIris.java) · [可选整机 HDR](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalHdr.java)

### 实机逐阶段 GPU · 正午长窗

从原始 `shdt.csv.stages.csv` 的 Start/End 时间戳重新分窗，对每个阶段的正 GPU 时间取最近秩 P95，和原回执逐项核对。口袋总样本数分别为 448 与 446。短阶段有零值，正样本数见清单。父子查询存在重叠，各行 P95 不可相加。[Forge 原始 CSV](../build/chaos-universe/stage-19/forge-matched/shdt.csv.stages.csv) · [Oculus 原始 CSV](../build/chaos-universe/stage-19/oculus-matched/shdt.csv.stages.csv) · [重算结果](../build/chaos-phase3/stage-0/verified-baseline.json)

| GPU 阶段 P95，ms | Forge | Oculus |
| --- | ---: | ---: |
| 世界色深快照 | 1.310720 | 跳过 |
| 深空 | 0.105472 | 0.160768 |
| 星云体积，含重建 | 0.157696 | 0.155648 |
| 体积重建 | 0.068608 | 0.044032 |
| 宇宙网点层 | 0.001024 | 0.001024 |
| 远景背景点 | 0.001024 | 0.002048 |
| 恒星点与星团成员 | 0.001024 | 0.004096 |
| 星系和稀有体实例 | 0.488448 | 1.025024 |
| 球界 | 0.036864 | 0.016384 |
| 口袋最终合成 | 0.086016 | 0.079872 |
| 口袋合计 | 2.205696 | 1.454080 |
| 采集体积 | 0.001024 | 跳过 |
| 活动光影包最终合成之后的提交 | 未走此路径 | 1.506304 |

整帧时间 P95 为 10.21 / 10.41 ms，1% Low 为 79.43 / 67.79 FPS，进程专用显存 P95 为 586.07 / 1,019.45 MiB，依次为 Forge / Oculus。在这两个窗口看不到逐对象黑洞、实体恒星、行星和原初白洞 GPU 时间，也没有整帧 GPU 时间、全游戏 Draw Call、多台同屏或非满载的同条件长窗。后续实体和光学分派须有独立计时。

后续验收依次从阶段 1 的调度与预算开始。原初白洞先独立检查正面、侧面、近景、视界、喷流及背景畸变，标准 LDR 与增强模式分别留存画面、动态录像及 GPU 记录。通过对应门槛后接入完整场景，并复用上述相机、种子、曝光及服务端负载。

## 阶段 1 · 共享空间、预算与生产分派

生产口袋通过 `OrbitalCelestialFrame` 统一传递完整站点种子、局部至眼空间及裁剪空间的变换、逆矩阵、物理半径、同一演化时间、运行强度、抽取口状态、深度可用性与各层平滑 LOD。体积积分、辅助点和星系/光学实例使用相同帧的调度。星系、致密体、云气和辅助点实现同一局部空间描述，原有宿主选择、三维布局和 GPU 批次得以复用。[天体描述](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCelestialBody.java) · [共享帧](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCelestialFrame.java) · [生产入口](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.java)

以 JDK 21 局部编译本阶段生产类，前置这些类运行同轮最终候选的完整场景夹具。正午 LDR 普通帧和额外前景挑战帧与阶段 0 对应 PNG 字节完全一致。10 个混沌渲染测试类共 49 项成功，文案校验 0 错误。两轮独占离屏 SHDT 取样各包含三个机位、两个细节档，每组 61 帧。核心机位 q2 的口袋 GPU P95 从 1.247232 到 1.289216 ms，q0 从 1.640448 到 1.515520 ms。计时使用夹具模拟运行态，同一套相机和时间序列，仅替换阶段 1 的生产类。两轮各收 11,334 条埋点，GPU 查询缺失数为 0。该阶段未重新打包客户端。[同机位正午](../build/chaos-phase3/stage-1/full-scene/14-full-field.png) · [前景挑战](../build/chaos-phase3/stage-1/full-scene/14-full-field-occluded.png) · [分阶段数值](../build/chaos-phase3/stage-1/offscreen-performance.json) · [单测输出](../build/chaos-phase3/stage-1/tests.log)

## 阶段 2 · 寰宇联合集团·原初白洞核心

### 独立验收

种子 `-9049056397827770569`，域半径 22.25 格，核心半径 2.59440756 格。核心位于局部原点，核心直径占宇宙直径 11.66%，背景透镜的最大作用直径占 34.40%。正反喷流沿同一根种子固定的三维轴向外传播。高亮脊线、两束绕轴等离子体、稀薄鞘层与末端弓形扰动具有各自的密度和传播相位。视界表面复用摘星者的三维对流函数，周围的偏轴光弧、抛射薄层和光学形变分别计算。

首次近景审查发现亮面和喷流鞘层难以分辨，留存了首版对照。调整局部明暗、抛射带和双股脊线后重新渲染。标准画质 42 步、增强画质 80 步，均为 768 × 512、相同机位与时间、相同 LDR 映射，关闭 Bloom。两个模式各输出正面、侧面、近景、视界、双极喷流、轴向、网格和星盘透镜，以及两段 48 帧的实绘动态录像。独立夹具在浮点目标绘制，不包含 Minecraft 世界或机器负载。增强画质样本增加光学积分采样，游戏内 HDR 合成另行复验。[标准画质总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/white-hole-ldr.jpg) · [标准喷流录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/standard/jets-motion.mp4) · [增强正面录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/enhanced/front-motion.mp4) · [全部机位参数](chaos-phase3-evidence/white-hole/standard/views.tsv)

以相同背景及相同时间关闭透镜，统计任一 8 位显示通道变化至少 3 的像素。标准档的网格/背景星点有 32,510 个像素变化，位于核心后方、完全在宇宙域内的倾斜测试星盘有 18,604 个。增强档分别为 32,513 和 18,571。前景不透明深度挑战区域内的颜色逐像素一致。视界、外流、旋转喷流及透镜通过本轮独立验收。[星盘原始参考](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/standard/galaxy-reference.png) · [关闭透镜](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/standard/galaxy-lens-disabled.png) · [开启透镜](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/standard/galaxy-lens.png)

| 独立绘制 GPU P95，ms | 正面 | 侧面 | 近景 | 视界 | 喷流 | 星盘透镜 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 标准 | 0.335 | 0.324 | 1.668 | 1.801 | 0.430 | 0.466 |
| 增强 | 0.555 | 0.555 | 2.678 | 2.573 | 1.893 | 0.747 |

各机位 4 帧预热、18 个正 GPU 查询，P95 使用最近秩。计时包含本对象绘制，排除离屏底图生成、像素回读和录像编码。4 段视频各完整解码 48 帧。短窗 P95 用于区分视角和采样成本，完整场景另取长窗。[标准原始样本](chaos-phase3-evidence/white-hole/standard/gpu.csv) · [增强原始样本](chaos-phase3-evidence/white-hole/enhanced/gpu.csv) · [成片与原始帧哈希](../build/chaos-phase3/stage-2/lens-verification/receipt.json)

### 接入完整场景

在口袋合成内读取另一张 RGBA16F 纹理，复制范围涵盖当前视角下的核心、喷流和有效透镜取样区。外部世界颜色不进入该纹理。外部不透明深度可用时，沿每条射线截断光学积分，同时核对背景采样点的深度。活动光影包继续走原有的最终合成路径。画质决定积分步数，取值为 22、30、42、54、64、80。深度恢复、纹理释放和视口缩放沿用口袋目标的生命周期。

复用阶段 0 的同一份完整巨构不透明颜色与深度附件。正午 1440 × 900 普通帧有 56,532 个像素颜色变化，前景挑战帧有 27,989 个。两帧通过逐像素深度检查，深度更近的像素数仍为 554,132 和 499,921。前景挑战区的附加不透明体保留原深度。边界保护加入独立夹具后，两个画质的网格和星盘透镜对照维持相同像素数。[接入前完整场景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/baseline/14-full-field.png) · [接入后完整场景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/full-scene/14-full-field.png) · [遮挡挑战](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/full-scene/14-full-field-occluded.png)

Forge 局部测试 JAR 从上一专项最终候选替换本轮定向重映射的生产类和两个白洞着色器资源，逐项验证其余 7,956 个归档条目内容一致。该测试载体的 SHA-256 为 `f928a318a032db7236b2987147805666fc249538a225adacee5a712a51ba2289`。实机使用隔离存档副本并核验实际安装包。Forge 正面、侧面、近景、内部及增强共七个视图采集成功。正午标准窗口 60.50 秒，演算回执与原基线逐项一致。外部横梁和原有采集效果在画面中可见，近景的亮金采集束仍占据较大面积，留待阶段 9 调整。[Forge 正午与近景前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/full-scene/forge-before-after.jpg)

同一局部测试包在 Oculus 1.8.0、活动的 Complementary Unbound r5.4 下另取五个实机视图，正午长窗 60.56 秒。两套客户端的种子、机位、视场、亮度、GUI Scale、实际运行状态和负载与各自的阶段 0 对应记录相符。Forge 实收 181、Oculus 实收 180，加工完成数均从 0 增至 122。游戏画面包含动态方块材质和光影包的时间性变化，整幅 PNG 的跨次颜色差不能全部归因于白洞。[Forge 实机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/full-scene/forge-matched-day.png) · [Oculus 实机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/white-hole/full-scene/oculus-matched-day.png) · [核验摘要及两份原始 SHDT](chaos-phase3-evidence/white-hole/full-scene/measurements.zip)

| 正午标准档实机长窗 | Forge 基线 | Forge 接入 | Oculus 基线 | Oculus 接入 |
| --- | ---: | ---: | ---: | ---: |
| 白洞独立 GPU P95，ms | 无此对象 | 1.245184 | 无此对象 | 1.470464 |
| 内部颜色复制 GPU P95，ms | 无此复制 | 0.021504 | 无此复制 | 0.476160 |
| 口袋整体 GPU P95，ms | 2.205696 | 4.304896 | 1.454080 | 4.213760 |
| 1% Low，FPS | 79.43 | 81.36 | 67.79 | 49.50 |

Oculus 长窗出现性能回退。因此将背景光学偏转与发射、消光拆成两次有界绘制。颜色复制仅覆盖有效透镜和它所需的背景，在射线积分中跳过远离抛射层和细喷流的空区域。使用同一离屏巨构、三个机位和两个档位做前后各 61 帧对照。在核心机位 q2，白洞 GPU P95 从 0.167 降至 0.108 ms，口袋从 1.990 降至 1.694 ms。q0 分别从 0.247 降至 0.158 ms、从 1.656 降至 1.533 ms。默认 LDR 视界独立图的三个通道 RMS 差均低于 0.10 个 8 位色阶。深度挑战再次通过。[优化前离屏 SHDT](../build/chaos-phase3/stage-2/full-scene/universe-front-day-ldr/shdt.csv.stages.csv) · [优化后离屏 SHDT](../build/chaos-phase3/stage-2-opt/full-scene/universe-front-day-ldr/shdt.csv.stages.csv)

优化版实机增量包为 `ea5cc982acd596566568dbce7758fa482d99b4306845955773d045b4d740e3b5`。第一次复验的 Forge/Oculus 正午口袋 GPU P95 为 5.196/4.399 ms，白洞为 1.446/1.361 ms，内部复制为 0.014/0.224 ms，1% Low 为 67.97/47.59 FPS。以上长窗同机位、同种子、同曝光和机器运行状态。Forge 全路线加工完成数为 123，Oculus 为 122。[本次实机 SHDT 和机器回执](chaos-phase3-evidence/white-hole/full-scene/stage-2-opt/measurements.zip)

同日晚间又将原包及优化包依次装在两个新的 Oculus 实例中，按同一脚本重跑，并将每秒显卡传感器与正午 SHDT 时间戳对齐。两次五个机位、游戏设置和各机位遥测相符，全程均实收 180 份物料，原包完成 122 次，优化包完成 121 次。各约 60.5 秒的正午长窗各有 61 条传感器记录。GPU 中位利用率均为 100%，温度为 86.66/86.46 °C，核心频率为 2355/2340 MHz，功耗为 78.45/77.10 W。包间存在可测的帧时间成本，也能看到同一二进制跨时段变化。将低负载历史结果单独保留。

| Oculus 正午，相邻实机运行 | 口袋 GPU P95 | 白洞 GPU P95 | 内部复制 P95 | 客户端帧 P95 | 1% Low | 服务端 MSPT P95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 原始候选，367 个正 GPU 样本 | 4.081 ms | — | — | 16.630 ms | 42.92 FPS | 9.215 |
| 白洞优化版，343 个正 GPU 样本 | 5.383 ms | 0.891 ms | 0.018 ms | 18.465 ms | 37.15 FPS | 10.048 |

此配对中口袋 P95 增加 1.303 ms，1% Low 下降 5.77 FPS。优化后的外流积分占白洞 P95 的 0.879 ms，透镜仅 0.012 ms。阶段 12 应以标准 LDR 预算单独核对外流与表面成本。每个阶段的 P95 分别取最近秩，不能相加还原口袋分位数。[配对的原始 SHDT、GPU 传感器和完整回执](chaos-phase3-evidence/white-hole/full-scene/oculus-paired.zip)

## 阶段 3 · 恒星实体的独立验收

固定种子从既有星系成员中选出 12 颗高权重恒星，包含六种形态。天体的位置、宿主、物理半径和活动相位固定。自转和既有远景星点的宿主公转分别求值。高权重恒星采用解析球面，红超巨星使用随三维对流变化的位移表面。共享的摘星者等离子体函数提供表面湍流、颗粒和采样足迹过滤。色球层、日冕和日珥沿视线单独积分。选取三枚种子复核六类星体、宿主半径和时钟回绕，连同受影响的渲染回归共 51 项通过。[恒星目录](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalStellarBody.java) · [表面与外层实现](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_stellar_surface.fsh)

初版的白矮星在 LDR 近景呈大面积均匀浅色，巨星大对流单元边界也过硬。第二轮加深白矮星临边、加入有方向的极区，并调整巨星的细颗粒和宽阔暗带。每类输出正面、侧面、近景，以及每档一段 32 帧、12 fps 的动态录像。12 段视频均已完整解码。分辨率 512 × 384，标准/增强日冕分别积分 18/34 步，共用相同曝光。独立镜头按各自半径取景，真实尺寸见表，完整巨构中的星体遮挡和总开销另验。[六类标准近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/stars/six-stars-ldr.jpg) · [标准黄矮星动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/stars/standard/yellow_dwarf/motion.mp4) · [增强蓝巨星动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/stars/enhanced/blue_giant/motion.mp4) · [原始 GPU、机位与逐帧指纹](chaos-phase3-evidence/stars/measurements.zip)

| 星体 | 本样本半径，格 | 可见结构 | 标准近景 GPU P95，ms | 增强近景 GPU P95，ms |
| --- | ---: | --- | ---: | ---: |
| 红矮星 | 0.1283 | 红橙细颗粒、局部黑子和突出表面的耀斑弧 | 0.184 | 0.313 |
| 黄矮星 | 0.1891 | 金白对流面、暗沟、太阳黑子和日珥 | 0.182 | 0.310 |
| 蓝巨星 | 0.4265 | 蓝白光球、极区增亮和各向异性的蓝色恒星风 | 0.158 | 0.232 |
| 红巨星 | 0.5776 | 大尺度热区、暗带和扩张色球层 | 0.196 | 0.309 |
| 红超巨星 | 0.6354 | 随三维对流起伏的轮廓、大斑块与稀薄外层 | 0.237 | 0.339 |
| 白矮星 | 0.0777 | 致密蓝白表面、磁极色差、窄蓝边与临边昏暗 | 0.068 | 0.103 |

## 阶段 4 · 克尔黑洞与磁性致密星

小尺度黑洞沿用归墟的 `KerrGeometry` 计算视界、ISCO 及顺行/逆行光子轨道，并直接采样归墟的 128 项 Page–Thorne 零力矩薄盘热通量。近景光路使用有限步数的弯折近似，按每个实际三维盘段积算温度、消光、绕转流纹和接近侧增亮。盘的背面附加一支随观察方向变化的强偏转像。独立星空来自单独的底图，固定相机关闭背景偏转时，近景有 10,607 个像素至少一个显示通道变化 3 级。[几何与薄盘适配](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalCompactBody.java) · [独立黑洞与磁性天体着色器](../src/main/resources/assets/gt_shanhai/shaders/core/chaos_compact.fsh)

中子星、磁星、脉冲星各有实体表面。磁轴相对自转轴倾斜，发射束围绕自转轴转动，磁力线按照偶极方程生成。首次审查发现薄线体积采样在近景有断点，现按具有厚度的三维曲线段直接求与视线的最近距离，并按实体表面遮住背后管段。沿脉冲束和垂直磁轴的机位得到不同的极区颜色。固定种子的黑洞、中子星和磁星来自实际生成目录。该种子未生成脉冲星，脉冲星图使用相同种子的明确标记独立样例。[标准近景与侧面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/compact/compact-ldr.jpg) · [沿磁轴](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/compact/standard/pulsar/on-beam.png) · [垂直磁轴](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/compact/standard/pulsar/off-beam.png)

| 独立天体，512 × 384 | 标准近景 GPU P95，ms | 增强近景 GPU P95，ms |
| --- | ---: | ---: |
| 克尔黑洞 | 0.092 | 0.151 |
| 中子星 | 0.415 | 0.537 |
| 磁星 | 0.416 | 0.534 |
| 脉冲星 | 0.415 | 0.530 |

标准/增强分别使用 46/82 个积分步，保持相同曝光。每种天体输出正面、侧面、近景、斜视和两档动态录像。八段视频均解码 36 帧。渲染、几何和薄盘回归共 82 项通过。独立数据用于确认天体形态与绘制成本，完整宇宙中的遮挡排序、稀有体切换及整机成本仍需在组合场景中测量。[增强克尔黑洞动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/compact/enhanced/kerr/motion.mp4) · [标准磁星动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/compact/standard/magnetar/motion.mp4) · [原始计时和机位](chaos-phase3-evidence/compact/measurements.zip)

## 阶段 5 · 三维星系与尘埃透射

沿用原候选的星系目录、差速自转、分层密度积分及成员星。固定种子的旋涡、棒旋和交互星系分别为目录第 0、119、145 项，拥有 1,928、1,914、32 个已有成员采样。近景补入较厚的老年恒星盘、紧凑暖核、薄尘埃层和沿旋臂分布的立体星团空腔。空腔、局部电离壳及壳外分子尘埃跟随同一材料坐标。交互星系的伴核具有独立倾斜星盘和弯出主盘面的潮汐桥。三轮验收分别修正了侧视积分边界过硬和伴核难辨的问题。[三类星系的标准 LDR 图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/galaxies/three-galaxies-ldr.jpg) · [交互星系正面原图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/galaxies/standard/interacting/front.png) · [棒旋星系侧视](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/galaxies/standard/barred/side.png)

旧材质取自原始 JAR 并核对指纹，在相同夹具重新绘制。固定 FOV 39°，输出正面、侧面、斜视、近景和 135 个宿主半径的远景。最后一种机位的三类星系在两档画质下分别与旧材质逐像素一致。用 0 和 0.25 的线性灰背景重复整次绘制，取输出辐射差求尘埃透射率。标准档侧视棒旋星系有 9,178 个像素截去一半以上的背景光，最低透射率为 0.221；旋涡和交互星系侧视分别有 8,335、19,841 个像素截去至少一成背景光。[同机位透射、旧新材质指纹及原始 GPU 样本](chaos-phase3-evidence/galaxies/measurements.zip)

| 512 × 384 独立近景 GPU P95 | 标准旧版 | 标准新版 | 增强旧版 | 增强新版 |
| --- | ---: | ---: | ---: | ---: |
| 旋涡星系 | 0.520 ms | 1.287 ms | 0.942 ms | 2.121 ms |
| 棒旋星系 | 0.444 ms | 1.264 ms | 0.681 ms | 1.697 ms |
| 交互星系 | 0.427 ms | 1.452 ms | 0.806 ms | 3.538 ms |

包含成员星和星系片元，两档均沿用相同显示映射，每个静态机位取 15 个正查询。六段动态录像各完整解码 32 帧。增强近景双星系的独立成本最高。原机位完整场景与多台巨构同时运行时的代价仍待组合测试。[交互星系增强录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/galaxies/enhanced/interacting/motion.mp4)

## 阶段 6 · 局部体积星云与远景代理

近景沿每条射线积分独立的三维气体、吸收性尘埃及电离边界。尘柱、马头、环、双极叶、超新星遗迹、分叉丝、贝壳激波、发射区、分子云、恒星风空腔和反射云分别有自己的密度函数。种子决定原目录天体的位置、朝向、尺度和结构变体，帧内光照随采样点到内部恒星的距离及视线方向变化。标准/增强分别取 44/80 步，共用相同 LDR 曝光。首次审查发现尘柱边界过于均匀、遗迹缺少断裂和细丝，后续加入受蚀沟槽、非对称抛射壳及依射线步长过滤的激波纤维。[十一种星云](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/nebulae/nebulae-ldr.jpg) · [创生柱近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/nebulae/standard/pillars/near.png) · [遗迹动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/nebulae/standard/supernova/motion.mp4)

固定主种子自然生成其中九种，环状和贝壳状样本分别取自种子 439661、439664 的实际目录。十一种均有正、侧、近、斜视和两档动态录像，22 段影片各解码 32 帧。逐个检查近景前方不透明遮挡卡，遮挡区颜色变化都是 0 像素。53 项局部回归通过。粗级别继续使用既有 96³ 体素附件，按相同原始天体选取密度变体。与原始 JAR 的种子 439661 对照，81 个原有星云环境机位的宿主、位置、距离、取景及曝光字段全部相同；独立新夹具与旧全域图集分别记录。[原有图集变体和新图集回执](chaos-phase3-evidence/nebulae/coarse-comparison.zip) · [逐机位 GPU 与原始光学回执](chaos-phase3-evidence/nebulae/measurements.zip)

| 512 × 384 独立近景 GPU P95 | 标准 | 增强 |
| --- | ---: | ---: |
| 创生柱 | 0.956 ms | 1.346 ms |
| 超新星遗迹 | 0.950 ms | 1.749 ms |
| 马头、环状、双极 | 0.509 / 0.694 / 0.709 ms | 0.947 / 1.257 / 1.276 ms |
| 丝状、贝壳激波 | 0.556 / 0.801 ms | 1.006 / 1.447 ms |
| 发射、分子、恒星风、反射 | 0.514 / 0.607 / 0.575 / 0.526 ms | 0.976 / 1.109 / 1.059 / 0.897 ms |

## 阶段 7 · 原初脉冲与宇宙网

两股不对称外流从既有白洞轴线出发，分别加入真实星系团网络中的邻近枢纽。传播距离按原纤维空间曲线的弧长累计。孤立分量仍可见，无法收到来自中心的脉冲。首次独立视图只绘制了通达的局部分支，复验时恢复远端原有纤维和节点。固定种子共绘制 894 段，沿三个局部坐标轴分别跨越 23.43、36.26、41.45 格。五种空间分区使用可重叠的平滑权重，影响局部气体密度及恒星活动、形成区和星系团事件的取样概率。未移动原星系目录。[独立宇宙网与汇聚节点](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/genesis/genesis-ldr.jpg) · [局部节点动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/genesis/standard/formation_node/motion.mp4)

参考种子的源头在模拟时钟 16.654469 秒达到本轮峰值。62 个逐秒采样中，28 个不同位置收到局部响应。关联的白洞局部亮层与透镜、远景形成区、近景电离层和恒星日珥共享这一传播时钟。标准/增强的独立全网近景 GPU P95 为 0.039/0.043 ms，跟踪最近汇聚节点分别为 0.171/0.180 ms。四段原速录像各完整解码 32 帧，两种机位和两种画质均通过前景卡检查。54 项回归通过。[传播位置、逐段弧长和 GPU 原始记录](chaos-phase3-evidence/genesis/measurements.zip)

同机位完整巨构重新绘制，24 个活动环验证通过，普通及附加前景深度挑战分别核对 554,132、499,921 个较近像素。三个机位两档的固定夹具共产生 13,164 条 SHDT 记录，GPU 查询不可用数为零。合并六种条件的 365 个正创生网样本 P95 为 0.049 ms。该数字来自离屏夹具。此版未做新的 Forge/Oculus 实机配对。[完整场景默认 LDR 原图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/genesis/full-scene/14-full-field.png) · [前景遮挡图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/genesis/full-scene/14-full-field-occluded.png) · [原始完整场景 SHDT](chaos-phase3-evidence/genesis/full-scene/measurements.zip)

## 阶段 8 · 行星系统、双星与稀有天象

五类行星围绕既有恒星在有偏心率的轨道平面上运动，双星围绕共同质心运动。光照按当帧实际主星的位置求值。环体的有限厚度、环在行星上的投影、行星在环上的投影共用相同的光照方向。第二轮根据近景调整气态行星的条带、风暴及类地行星冰盖。主种子自然生成气态巨行星、熔岩星和类地星，冰质星与环状星分别来自种子 439661、439663。独立机位随行星跟踪以显示表面自转，原始坐标和尺度另存于系统清单。[五类行星近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/systems/systems-ldr.jpg) · [环状行星录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/systems/standard/ringed/motion.mp4) · [机位、轨道与计时](chaos-phase3-evidence/systems/measurements.zip)

潮汐瓦解绑定既有克尔黑洞，超新星冲击壳和潮汐流仅在自然事件周期的活动段显示。明亮大质量星系核具有双极喷流。星系团透镜使用独立的内部颜色源，验收夹具在其后设置倾斜的测试星系，近景折射改变 85,145 个像素。两档画质均保留镜前底图。星系并合样本来自种子 439661 的第 72 个星系，34 个已有成员采样随宿主演化。[天象与双星近景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/wonders/wonders-ldr.jpg) · [透镜底图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/wonders/standard/cluster_lens/source.png) · [并合星系](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/wonders/standard/merger/near.png) · [并合录像与 GPU 计量](chaos-phase3-evidence/wonders/merger-measurements.zip)

| 512 × 384 独立近景 GPU P95，ms | 标准 | 增强 |
| --- | ---: | ---: |
| 气态、环状、熔岩、冰质、类地 | 0.068 / 0.053 / 0.070 / 0.072 / 0.077 | 0.066 / 0.074 / 0.072 / 0.074 / 0.074 |
| 双星、恒星与克尔伴体 | 0.077 / 0.067 | 0.113 / 0.098 |
| 超新星、潮汐瓦解、大质量喷流 | 0.433 / 0.359 / 0.194 | 0.734 / 0.550 / 0.312 |
| 星系团透镜、并合星系 | 0.018 / 0.300 | 0.016 / 0.678 |

每项记录同曝光正、侧、近景和原始查询。24 段录像各解码 32 帧。11 类行星和天象的两档近景前景卡均为零像素变化，合并星系另测视线透射。55 项回归通过。近景时间只覆盖对应的独立渲染器。[天象逐帧指纹、GPU 查询与前景卡结果](chaos-phase3-evidence/wonders/measurements.zip)

## 阶段 9 · 六向能量提取与物质采集

同一成形巨构、机位、时钟、昼光、曝光与深度附件分别关闭两种效果。原版粗大金色长束来自六个能量提取口。关闭物质采集后，这个正面机位的颜色逐像素相同。真正的物质采集仍沿现有采集器入口、收束站及物质管道执行。[改动前](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/before.png) · [仅关闭能量提取](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/without-energy.png) · [仅关闭物质采集](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/without-matter.png)

能量提取层沿创生网已连通、靠近对应端口的节点，经过约束边界，到达实际端口表面。某个方向没有通达节点时，仅在本地端口前汇入。端口保持相同口径，负载提高脉冲速度和细流数。沿实际管道及星环、戴森节点的后续活动仍分别取自服务器端口掩码、输运及转换回执。接口的局部压缩只采样另一张已完成的宇宙内部颜色附件，默认最高偏移 1.9 像素。[改动后原图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/after.png) · [同机位附加遮挡卡](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/after-occluded.png)

以完全关闭能量提取的原图为参照，在 1440 × 900 画面计算 R 大于 160、R−B 大于 50、G−B 大于 24 的新增像素，旧版 11,844，新版 3。任一显示通道相差至少 3 级的像素从 55,522 降至 3,383。固定昼光机位仍核对 24 个活动环，前景深度检查分别为 554,132、499,921 个像素。三个机位、两档画质的离屏正查询合并统计中，能量提取 GPU P95 从 0.605 ms（350 个样本）降至 0.097 ms（356 个样本）。原始计时单独保存，离屏时钟和负载属于固定夹具。[前后分层、阈值、采样和深度指纹](chaos-phase3-evidence/transport/measurements.zip)

固定端口额外绘制 20% 和 100% 两种模拟负载，标准及增强共四段录像，各解码 32 帧。增量实机候选 `b74b2f78…` 与原始 JAR 有 7,939 个条目逐字节相同。Forge 七个机位和开启 Complementary Unbound 的 Oculus 五个机位全部取得实际窗口截图。两端有效计时 60.55 / 60.50 秒，接受计算 181 / 180 次，各完成 122 次。完整微缩宇宙阶段 GPU P95 分别为 4.520 / 5.238 ms，1% Low 分别为 79.73 / 48.66 FPS；这两次运行不作为同温度的性能增益对照。[低负载细流](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/standard/load-20/motion.mp4) · [满载细流](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/standard/load-100/motion.mp4) · [Forge 实机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/live/forge-matched-day.png) · [Oculus 实机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/transport/live/oculus-matched-day.png) · [实机原始记录](chaos-phase3-evidence/transport/live/measurements.zip)

## 阶段 10 · 外部与内部的构图

创生网点、极远背景和宿主内的成员星使用不同的投影尺寸上限。原初核心保留独立预算。实体、致密天体、稀有事件和局部星云按物理半径、实际视锥、屏幕半径及可见角度排序。预算边沿连续淡出，保留稳定身份，再按视线深度从远到近排列。完整场景中的新细流保持第六级视觉权重。其余独立渲染器在总体验收前使用此目录审核取景，合成结果另记。

固定种子、70° FOV、时钟零、同一曝光拍摄外部、中距、近核与三个内部方向。标准档选中 1 / 7 / 7 / 7 / 2 / 6 个细节候选，增强档分别为 1 / 8 / 14 / 14 / 2 / 6 个。三个内部方向固定玩家位置，仅旋转相机。512 × 384 的标准档独立宇宙查询 P95 为 0.242 / 1.526 / 4.401 / 3.253 / 3.570 / 7.128 ms，包含当时已接入的所有口袋层。每个机位 15 个正查询。这些视图未画巨构外壳，另以 1440 × 900 复验原始昼光完整巨构及前景遮挡。56 项回归通过。[不同尺度与方向](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/composition/composition.jpg) · [完整场景原图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/composition/complete-day.png) · [目录选择、机位及光学计时](chaos-phase3-evidence/composition/measurements.zip)

## 阶段 11 · 方块遮挡与最终合成

在两份独立的本机世界副本中分别放置 8 块横梁、24 块墙面和 9 级楼梯。测试仅填充原为空气的位置，测量后恢复。实机固定相机、种子、正午、MEDIUM、曝光以及服务端满载状态，在同一位置分别截取宇宙开启、关闭及无障碍物的对照。逐射线计算与方块实体的交集，楼梯只计一定为实心的下半级。遮罩内缩后，只计无遮挡时确有宇宙贡献、放置方块后确有前景颜色变化的像素。

| 实机与几何 | 有效像素 | RGB 最大通道差 P95 / 最大值 |
| --- | ---: | ---: |
| Forge 横梁 | 106,883 | 0 / 0 |
| Forge 墙面 | 181,505 | 0 / 0 |
| Forge 楼梯 | 77,252 | 0 / 0 |
| Oculus 横梁 | 112,795 | 1 / 26 |
| Oculus 墙面 | 195,912 | 1 / 196 |
| Oculus 楼梯 | 85,916 | 2 / 29 |

Forge 的 365,640 个遮挡像素逐像素一致。Oculus 使用实际启用的 ComplementaryUnbound r5.4，墙面原图的 (1096,465) 出现孤立的高色差像素。此表使用不同帧的开关对照，不能从中归因到体积或后处理。Forge 在 130.948 秒接受 190 项、完成 131 项，Oculus 在 158.849 秒接受 218 项、完成 159 项。[Forge 截图、逐像素遮罩和原始运行记录](chaos-phase3-evidence/depth/forge/measurements.zip) · [Oculus 截图条件和原始运行记录](chaos-phase3-evidence/depth/oculus/measurements.zip) · [Oculus 墙面开启](chaos-phase3-evidence/depth/oculus/wall-on.png) · [关闭](chaos-phase3-evidence/depth/oculus/wall-off.png)

独立离屏复验覆盖 60 个合成条件。每幅有 10,880 个受保护前景像素，全部保持原颜色和深度。相同输入下可选局部 Bloom、世界 HDR、世界 HDR + Bloom 相对 LDR 的最大单幅变化分别为 47,527、49,857、58,141 像素。各天体投影矩形与所在宇宙的可见矩形取交集，站点释放时一并释放天体目录。局部编译回归 56 项通过。[合成矩阵、前景差分与代表原图](chaos-phase3-evidence/depth/offscreen/compositing.zip)

另外用同一份上一轮冻结几何和不透明附件渲染完整巨构远景。世界相机 (5008.973,253.938,4263.412)，偏航 −146.25°，俯仰 32°，FOV 70°，正午 LDR，1440 × 900。远景沿用旧实机姿态记录中的运动相位 0.095，两版完全相同。离屏负载由夹具重放，覆盖 152,691 个结构方块与 24 个活动组件。两版分别有 4,549 个原场景近景像素及 2,001 个额外遮挡挑战像素通过深度断言。[同机位基线](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/baseline/complete-far-day.png) · [阶段 11 远景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/composition/complete-far-day.png) · [相机、输入摘要与显卡输出](chaos-phase3-evidence/composition/complete-far-measurements.zip)

### 同一实机帧中的深度孔

在专用的局部测试 JAR 里，对 Oculus 已完成最终合成的主目标读取四遍颜色与浮点深度，依次位于绘制入口、口袋前、口袋后、绘制出口。关闭宇宙的对照只取入口与出口。每个条件取两个完整帧。逐像素读回只用于定位，产生的 SHDT 时间不参加性能比较。修复前发现横梁有 3 / 4、墙面有 4 / 3 个像素被口袋改写颜色和深度。楼梯两帧均为零。墙面一处原有深度为 1.0，四个相邻像素约为 0.99039，光影包已经画出不透明墙面，仍有天体像素通过硬件深度测试。另有一个横梁像素在机械绘制时已改变，之后又被口袋改写。[修复前逐帧摘要、坐标及读回哈希](chaos-phase3-evidence/depth/oculus-before/same-frame.json)

以原生分辨率只复制活动主目标的深度。四个紧邻样本都在目标片元前方、支持同一个局部深度平面且中心深度显著偏远时，保留原方块的颜色和深度。仍使用硬件深度测试，口袋内部透镜继续采样独立的浮点颜色附件。第一次修正口袋及边界后，两帧 × 三类遮挡的颜色与深度差值全部为零，空场对照的两帧分别有 554,746 / 554,726 个像素在口袋绘制时变化。单独向 GPU 前景输入三个已知深度孔，并留出三像素宽的开口，三个孔均得到保护，开口中心仍能看到宇宙。[修复后实机读回](chaos-phase3-evidence/depth/oculus-after/same-frame.json) · [故障注入原图、60 组合成与 56 项测试](chaos-phase3-evidence/depth/offscreen/isolated-depth-holes.zip)

将只读深度提前至首个可见组件绘制前，并让同一最终合成中的口袋、运动组件、导流光和环共用这份快照。逐个站点独立调用时，按其投影矩形捕获。目标缺失可复制深度时该次兼容叠加让出画面。实机第三次复验在完整绘制入口与出口间比较：横梁 112,795、墙面 195,912、楼梯 85,916 个受保护像素，开启和关闭各两帧，全部颜色和深度逐像素一致。无遮挡开启组的口袋本身仍改变 554,726 / 554,653 个像素。服务端 100.948 秒内接受 160 项、完成 101 项。另用 Forge 可信深度夹具重新渲染近景与前景挑战，两幅整图均与修改前逐像素一致。[完整同帧读回、相机与输入](chaos-phase3-evidence/depth/oculus-shared/trace-receipt.zip) · [实机横梁](chaos-phase3-evidence/depth/oculus-shared/beam-on.png) · [墙面](chaos-phase3-evidence/depth/oculus-shared/wall-on.png) · [楼梯](chaos-phase3-evidence/depth/oculus-shared/stairs-on.png)

去除读回探针的局部候选 SHA-256 为 `ff1c51f5cb70bf34aba78b5f1f7abe57d594fe7cde3d35a06fff8ca9b23b22fe`。实际加载它的 Forge 复验中，横梁 106,946、墙面 181,533、楼梯 77,347 个有效样本全部零色差，服务端接受 132 项、完成 73 项。WGL 另外在原 FBO、不同尺寸和深度的 FBO、原 FBO 间切换，验证目标像素、读写绑定与深度生命周期。阶段 11 的方块遮挡、目标切换和合成回归通过。[Forge 实机复验](chaos-phase3-evidence/depth/forge-shared/measurements.zip) · [各候选内容摘要](chaos-phase3-evidence/depth/oculus-shared/candidate-manifests.zip) · [目标切换原始结果](chaos-phase3-evidence/depth/offscreen/target-lifecycle.zip)

## 阶段 12 · 投影预算与 GPU 帧时间

白洞视界、细光弧及背景透镜继续使用原生像素。投影较大的标准档气体积分复用星云的 RGBA16F 目标，存储辐射、透射率以及射线是否命中实体表面。重建排除另一侧轮廓和不同前景深度的样本，必要时该像素回到原生积分。高档使用更大的投影阈值，极高和极致保持原生积分。共享目标只清除本次使用的矩形。每个宇宙的近景细节候选上限还受投影半径限制；极低至极致的画质上限依次为 2、4、7、10、14、16 项。

同一 GPU、种子、时间和曝光，768 × 512 独立渲染的白洞光学总耗时如下。P95 按正 GPU 查询的最近秩计算，单位 ms。标准档白洞视界的 RGB 平均绝对差为 0.054 / 255，99% 的通道差不超过 1；增强档八个机位的原生画面逐像素一致。这组数据没有计入世界及机器负载。[原始视图、时间戳及对照图](chaos-phase3-evidence/performance/core/optical-measurements.zip) · [双极喷流与视界对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence/performance/core/optical-comparison.jpg) · [逐视图数值和哈希](chaos-phase3-evidence/performance/core/summary.json)

| 标准 LDR 独立 GPU P95 | 正面 | 侧面 | 近景 | 视界 | 双极喷流 | 星盘透镜 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 原生气体积分 | 0.182 | 0.195 | 0.545 | 1.630 | 0.265 | 0.321 |
| 按投影自适应积分 | 0.115 | 0.122 | 0.274 | 0.360 | 0.146 | 0.154 |
