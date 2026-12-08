# 混沌演算 · 原初白洞与微缩宇宙深化

## 阶段 0 · 源码与固定基线

基线使用 `9fbd5cd72e3987b0c1d33cf2a696948d1e051997` 和开工时的本地源码。已对 763 个修改、删除及未跟踪路径记录状态与内容摘要。Forge 1.20.1 的 `releaseJar` 构建通过，制品为 `gt_shanhai-4.9.6.Alpha.1.jar`，SHA-256 为 `8b293ce919e00dad9721632226bd103ba535a7ded76d276a2f10f2172040c9ef`。两份共享库依赖与此前工程记录的哈希一致。[基线记录](../build/chaos-primordial-depthening/stage-0/)

实机使用成形轨道设施的隔离存档副本。相机由同一夹具定位，输出 1440 × 900，GUI Scale 2，FOV 70°，场景种子 `-9049056397827770569`，场景时钟锁定，亮度 1.0，主对照为 MEDIUM 与极限演算。正午、夜晚、侧面、近核、内部从 KubeJS 回执读回。独立白洞使用生产渲染器和着色器，固定 768 × 512 与 4.25 秒时钟，标准和增强分别使用既有的 42/80 步及同档曝光。测试 GPU 为 NVIDIA GeForce RTX 4060 Laptop GPU。[标准白洞正面](../build/chaos-primordial-depthening/stage-0/offscreen-ldr/front.png) · [极近机位](../build/chaos-primordial-depthening/stage-0/offscreen-ldr/horizon.png)

| 路径 | 当前实现与基线发现 |
| --- | --- |
| 世界入口和遮挡 | `OrbitalRenderer` 在 Forge 的 `AFTER_BLOCK_ENTITIES` 提交。活动 Oculus 延迟到 `AFTER_LEVEL`，复用原相机、投影与快照深度。`OrbitalUniverse` 按站点和可见矩形组织口袋空间，再由 `OrbitalPocketTarget` 合成。 |
| 原初核心 | `OrbitalPrimordialRenderer` 从只读内部颜色折射背景，积分赤道气体及喷流，随后绘制统一的发光球面。极近图中的玻璃外缘与片元着色器的整圈 `rim` 对应。 |
| 微缩宇宙边界 | `chaos_pocket.fsh` 用射线与固定半径球体的交段决定范围。当前实机的黑色圆缘与 `1.65` 格路径便达满背景不透明度对应。远景空间已经有两层不同距离的视差。 |
| 天体与空间层级 | `OrbitalCosmicScene`、`OrbitalUniverseProfile` 和 `OrbitalMacroField` 生成确定性分布。恒星、致密体、星系、星云、行星和稀有事件有各自目录及渲染器。双星和黑洞吸积已接入。当前独立恒星的六个光球类型缺少蓝白主序星。 |
| 物质与演算状态 | 创生网按路径弧长传播。视觉时钟与服务器演算回执进入 `OrbitalEffectState`，由既有动件、星环、戴森节点及提取口消费。调整范围以客户端为主，机器运行合同依据实际服务器回执验证。 |
| HDR 与色调映射 | 口袋空间在独立 RGBA16F 附件积累辐射，局部曝光和可选 Bloom 在合成时执行。可信 Forge 深度支持额外世界 HDR。活动 Oculus 复用已有兼容合成分支。 |
| 性能与生命周期 | SHDT 已分别记录宇宙、核心、星系、星云、可见的独立恒星、创生网、巨构和 HDR。天体目录按投影筛选，星系批量提交，体积共享临时目标。存在既有独立画质、压力档和可选世界动态分辨率。本轮固定原生输出，继续用已有 GPU 查询与服务端 Tick 窗口。 |

前一专项的双机长测在停车机位记录到客户端区块仍在，缺少完整的卸载、返回和双机长窗回执。该异常留作本轮专门验证。夜间亮度、历史包的站点活动与本轮素材分开判断。

## 阶段 1 · 原初白洞

白热核心沿球内射线积分不对称发光介质，软边由介质辐射与透射率决定。保留原有空间噪声的流体折叠方式，在近侧光学深度叠加温度条纹和高频细丝。喷流左右两极的传播相位、宽度、弯曲和分叉各自演进，膨胀波沿径向传播，在生命周期末端消散。既有背景透镜继续采样独立颜色附件，调整为内外连续的折射权重。外层气体沿用原有投影预算和共享目标，白热结构保持原生像素。[同机位原图](../build/chaos-primordial-depthening/stage-1/refined/)

第一版用每段可变步数统一积分，极近机位出现肉眼可见的采样台阶。改为分别积分宽尺度气体和白热介质后，修订版通过两个折射对照、前景卡保护、正面与喷流运动断言。下表是相邻独立 GPU 查询 P95，每格 18 次查询，单位 ms。增强喷流有一组较长尾帧，仍需重复采样确认其成本。[GPU 原始样本](../build/chaos-primordial-depthening/stage-1/refined/)

| 固定离屏机位 | 标准旧 / 新 | 增强旧 / 新 |
| --- | ---: | ---: |
| 正面 | 0.100 / 0.109 | 0.319 / 0.361 |
| 侧面 | 0.097 / 0.111 | 0.317 / 0.355 |
| 近景 | 0.215 / 0.237 | 2.131 / 2.055 |
| 极近 | 0.283 / 0.332 | 2.881 / 2.626 |
| 喷流 | 0.145 / 0.163 | 0.521 / 1.991 |

阶段 1 包通过打包和 56 项混沌演算 JVM 回归，校验了 JAR 内生产 Shader 与源码一致。当前基线和阶段 1 包均完成 Forge 的 7 张及 Oculus 的 5 张实际客户端图。四次运行各受理 123 份物质并完成 64 次演算，正常退出。以下为约 2.5 秒的正午短窗，各包的 GPU 时序与主机背景负载存在波动，数值记录运行状态及大致量级。[Forge 基线](../build/chaos-primordial-depthening/stage-0/live-forge/capture-summary.json) · [Forge 阶段 1](../build/chaos-primordial-depthening/stage-1/live-forge/capture-summary.json) · [Oculus 基线](../build/chaos-primordial-depthening/stage-0/live-oculus/capture-summary.json) · [Oculus 阶段 1](../build/chaos-primordial-depthening/stage-1/live-oculus/capture-summary.json)

| 环境 | 平均 FPS 旧 / 新 | 帧 P95 旧 / 新 | 白洞 GPU P95 旧 / 新 | Tick P95 旧 / 新 | 新包显存 P95 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Forge | 118.63 / 118.61 | 10.55 / 11.15 ms | 0.723 / 0.373 ms | 10.22 / 12.13 ms | 592 MiB |
| Oculus | 95.40 / 117.75 | 16.80 / 10.46 ms | 0.133 / 0.142 ms | 5.14 / 5.50 ms | 1,062 MiB |

## 阶段 2 · 有限空间的边界过渡

保持球体的物理半径和既有远处背景视差。着色器对径向密度沿可见交段解析积分，在保留深处不透明度的同时，让切向短射线连续显露宿主世界。局部密度随站点种子和空间方向变化。受真实几何阻挡的像素继续使用现有深度保护。可信通路在局部合成后恢复调用者的深度函数，允许薄层合成写回原深度。旧图在固定横切线的最大相邻色差为 102 级，新图为 25 级。[同画质外部旧图](../build/chaos-primordial-depthening/stage-2/control-pocket/pocket-day.png) · [边界新图](../build/chaos-primordial-depthening/stage-2/verified/pocket/pocket-day.png)

新增掠射断言同时检查背景混合、深度原值和 GL 深度函数恢复。旧边界在该断言失败，新的生产 Shader 通过。1440 × 900 的组合夹具完成 60 个视图，72,000 个受保护前景像素在各条件下颜色和深度逐像素一致。另有三处深度孔的故障注入、交换大小不同的三个目标和 61 帧穿越图。[组合记录](../build/chaos-primordial-depthening/stage-2/verified/composite/composite.tsv) · [离屏穿越机位](../build/chaos-primordial-depthening/stage-2/verified/crossing/motion.tsv)

阶段 2 实机包在 Forge 完成 241 帧，记录第 51 帧进入和第 190 帧离开。服务器接受 148 份输入并完成 101 次演算，客户端退出码为 0。[实机穿越录像](../build/chaos-primordial-depthening/stage-2/live-crossing/chaos-engineering-crossing.mp4) · [逐帧回执](../build/chaos-primordial-depthening/stage-2/live-crossing/capture-summary.json)

## 阶段 3 · 独立天体

为蓝白主序星增加独立光谱、半径、颗粒尺度、表面运动、星斑和短日珥。保留原有恒星目录顺序与宿主，新种类从额外宿主选取现有蓝色远景点。固定种子自然选出 14 个独立光球宿主。生产图集重新绘制七种光球和四种致密体，另复跑已有三维星系和十一种局部星云材质。此版 Forge 完整构建执行 3,301 项 JVM 用例，3,300 项通过、1 项条件跳过，正式 JAR 独立结构校验通过。[蓝白主序星](../build/chaos-primordial-depthening/stage-3/offscreen/stellar-surfaces/blue_white_main_sequence/front.png) · [独立体图集和查询](../build/chaos-primordial-depthening/stage-3/offscreen/)

Forge 实机在近核、云团、域内和外景定位。双机在同画面满载 60 秒，停车时副站客户端缓存和服务端区块均卸载，回到双机机位后副站重新接受工作。已确认原夹具使用的 `ClientLevel.hasChunk` 在该运行版本返回常量真，新的夹具用实际 `ClientChunkCache`。主站这一轮接受 195 份并完成 136 次演算，副站双机长窗结束时已完成 102 次，返回快照为 111 次。双机长窗平均 116.84 FPS，帧 P95 为 10.47 ms，服务端 Tick P95 为 6.77 ms。[双机原图](../build/chaos-primordial-depthening/stage-3/live-stress/celestial-dual.png) · [卸载与返回原始记录](../build/chaos-primordial-depthening/stage-3/live-stress/capture-summary.json)

## 阶段 4 与阶段 5 · 宇宙网与释放传播

宇宙网继续使用既有的弧长、分支和交点。每条可见射线按纤维夹角、有限厚度、口袋范围和世界遮挡裁定物质柱长度，能观察到正向和沿纤维方向的不同透射率。原初冲击波、喷流冷却前沿和创生网现在使用同一个确定性传播距离，通过既有星云与恒星的局部活动入口延续。高提取回执逐步打开位于主波前之后的局部波层。创建于同一种子的其余天体继续沿原目录和时间演化。新增验证覆盖只替换释放信号的逐机位光学对照。

标准档与增强档的独立宇宙网均完成遮挡卡验证。标准全网近景中，吸收率超过 10% 的像素由 8,565 增至 9,226，受遮挡卡保护像素保持不变。白洞播放同一空间传播时钟的四个距离时，只启用传播信号后分别改变 17,390、27,573、8,810 和 6,308 个像素。1440 × 900 的 60 组合成矩阵随后复测通过。[创生网图](../build/chaos-primordial-depthening/stage-5/offscreen/candidate-genesis-network-ldr/) · [释放与关闭对照](../build/chaos-primordial-depthening/stage-5/offscreen/candidate-primordial-release-ldr/) · [传播距离与时间](../build/chaos-primordial-depthening/stage-5/offscreen/candidate-primordial-release-ldr/release.tsv)

## 阶段 6 与阶段 7 · 巨构联动与色彩

复用 `OrbitalEffectState` 的分层状态渐变、轨道组件的驱动回执和既有提取信号。待机保持基础核心和边界，启动按实际阶段释放能量与同步路径，运行后才开放物质采集及提取响应。原初释放额外使用回执驱动的局部次级波层。白热等离子体在固定曝光下保留偏冷的边缘和局部暖色条纹。独立恒星按类型决定光谱，保留原星系和星云的颜色分布。

最终候选在 Forge 使用正午标准档的同一固定机位、原生 1440 × 900、启用能量层与动件、关闭 HDR 和 Bloom。五张客户端原图与两端回执一致，发放的 65 份投料由真实端口接收，记录完成 4 次演算。[五态回执](../build/chaos-primordial-depthening/final-optics/live-five-state/capture-summary.json) · [复现夹具](../build/chaos-primordial-depthening/final-optics/five-state-fixture/)

| 取景 | 同步机器状态 | 负载 | 服务器演算环转速与行为 |
| --- | --- | ---: | --- |
| [待机](../build/chaos-primordial-depthening/final-optics/live-five-state/lifecycle-idle.png) | `dormant` | 0% | 0 RPM，锁定 |
| [启动](../build/chaos-primordial-depthening/final-optics/live-five-state/lifecycle-accelerating.png) | `computation_sync` | 0% | 约 0.001 RPM，开始同步，24 个戴森壳区域活跃 |
| [正常演算](../build/chaos-primordial-depthening/final-optics/live-five-state/lifecycle-stable.png) | `stable` | 50% | 1.000 RPM，持续演算 |
| [高负载](../build/chaos-primordial-depthening/final-optics/live-five-state/lifecycle-high.png) | `high` | 75% | 1.175 RPM，进入高负载 |
| [极限演算](../build/chaos-primordial-depthening/final-optics/live-five-state/lifecycle-computing.png) | `limit` | 100% | 1.117 RPM，刚切入极限负载，仍在加速。 |

首次五态取景失败是夹具沿用了机械专项关闭能量层的条件。更正五态的能量层预期后重跑，使用相同的候选 JAR。状态图展示切换过程中的瞬时回执，启动和重新同步的采样时段用于验证状态，不纳入稳定负载性能比较。

## 阶段 8 · 原初白洞独立采样

`config/gt_shanhai/chaos-orbital-client.toml` 的 `primordialSampling` 默认为 `-1`，继承既有预算。`0` 至 `4` 对应近景 80、54、42、30、22 步，仍受既有投影视距限制。该设置独立于 `custom.cosmic.nebulaSampling` 和世界输出分辨率。现有 SHDT 白洞透镜、气体积分及合成阶段继续单独计时。

Forge 用同一正午机位实测极低、低、中、高、极高、极致和自定义共七档，全部以 1440 × 900 输出。窗长为 9.50–9.55 秒。极低、中、极致的白洞 GPU P95 分别为 0.106、0.435、0.407 ms。独立测试同时覆盖极低星云配最高白洞采样，以及远处的投影预算。世界动态分辨率保持默认关闭。[七档实机原图与 SHDT](../build/chaos-primordial-depthening/final/live-quality/)

## 整合性能记录

整合构建 `4b4dbf99…` 通过 `build`、正式 JAR 独立校验和六个生产着色资源的逐字节核对。3,302 项 JVM 用例中通过 3,301 项，条件跳过项为本地 JEI 优化器安装包字节码检查。离屏完成全部 21 种目录形态、五类星团、独立画质对照和巨构组件。Forge 与 Oculus 正午长窗固定原生 1440 × 900，二者均完成 122 次真实演算。两组记录各自的环境开销。[Forge 原始计时](../build/chaos-primordial-depthening/final/live-forge/capture-summary.json) · [Oculus 原始计时](../build/chaos-primordial-depthening/final/live-oculus/capture-summary.json)

| 环境 | 采集 | 平均 FPS | 1% Low | 帧 P95 | 口袋 GPU P95 | 显存 P95 | Tick P95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Forge | 60.50 s | 118.40 | 83.08 | 10.16 ms | 2.668 ms | 597.3 MiB | 4.47 ms |
| Oculus + Complementary Unbound r5.4 | 60.55 s | 118.20 | 67.90 | 10.35 ms | 1.847 ms | 1,053.3 MiB | 5.37 ms |

| 正午阶段 P95 | Forge CPU / GPU | Oculus CPU / GPU |
| --- | ---: | ---: |
| 原初白洞 | 0.040 / 0.446 ms | 0.046 / 0.154 ms |
| 原初透镜 | 0.010 / 0.015 ms | 0.012 / 0.012 ms |
| 星系实例 | 0.014 / 0.578 ms | 0.016 / 1.051 ms |
| 星云背景 | 0.045 / 0.159 ms | 0.053 / 0.150 ms |
| 创生网 | 0.010 / 0.087 ms | 0.012 / 0.289 ms |
| 巨构实体 | 0.030 / 0.026 ms | 0.034 / 0.033 ms |
| 宇宙合成 | 0.008 / 0.100 ms | 0.010 / 0.108 ms |

标准正午视线中没有独立光球的正查询。其独立采样记录在恒星图集中。Forge 的 HDR 与 Bloom 使用正午增强机位单独记账。长窗与阶段 0 短窗的负载、采样区间不同。[独立光球样本](../build/chaos-primordial-depthening/stage-3/offscreen/stellar-surfaces/gpu.csv)

## 极近机位的光学接缝

实机检查重现了基线中的画面接缝。在 1440 × 900 的域内机位，旧折射坐标预计于屏幕横坐标 450、550、680、790、940 处跨越采样附件上缘，对应屏幕行约 66、87、101、99、77。和截图中的弧线吻合。白洞光学位移现在随各轴剩余采样空间连续收敛，颜色采样和深度验证继续使用原来的只读附件。整座巨构的离屏夹具另外修正了测试类路径与现有深度着色 include 的展开。

最终候选 SHA-256 为 `f25a7a22baf499db2bed2912b978405492fd578c5085d4489fd7390d5c9e0e9c`。与上述长窗整合包比较，JAR 内只有 `chaos_primordial.fsh` 的内容变化。再跑 `build`、独立 JAR 校验、LDR 与 HDR 独立遮挡和折射，以及 Forge 7 图与实际启用 Complementary Unbound 的 Oculus 5 图。两端实装哈希、客户端退出码和固定镜头字段均已校验。原接缝弧线附近的相邻像素色差 P95 由 Forge 的 155 和 Oculus 的 154 级降至两端 9 级。[候选 JAR](../build/chaos-primordial-depthening/final-optics/candidate/gt_shanhai-4.9.6.Alpha.1.jar) · [Forge 修复前](../build/chaos-primordial-depthening/final/live-forge/universe-interior.png) · [Forge 修复后](../build/chaos-primordial-depthening/final-optics/live-forge/universe-interior.png) · [接缝测量](../build/chaos-primordial-depthening/final-optics/lens-continuity.json)

最终候选的整座巨构离屏复演从实机相机回执、201 个匹配生产类和 838 个 JAR 资源启动，使用 152,691 块结构和 24 个活动环。常规场景验证 384,600 个更近的世界像素，另加前景遮挡验证 330,389 个。最终候选的正午 Forge/Oculus 短窗平均为 117.36/118.69 FPS、帧 P95 为 10.51/10.16 ms、显存 P95 为 591.8/1,050.9 MiB、服务端 Tick P95 为 7.43/4.59 ms。近核域内的白洞 GPU P95 为 1.046/1.060 ms。更早的 60 秒数据保留在整合性能一节。[整座巨构离屏原图](../build/chaos-primordial-depthening/final-optics/offscreen/full-world/universe-front-day-ldr/images/14-full-field.png) · [离屏输入与制品证明](../build/chaos-primordial-depthening/final-optics/offscreen/full-world/inputs.json) · [最终 Forge SHDT](../build/chaos-primordial-depthening/final-optics/live-forge/capture-summary.json) · [最终 Oculus SHDT](../build/chaos-primordial-depthening/final-optics/live-oculus/capture-summary.json)

透镜修正的独立复测中，标准极近 GPU P95 由 0.339 ms 到 0.344 ms，增强极近由 3.133 ms 到 3.154 ms。增强喷流由 2.012 ms 到 1.724 ms，中位数由 1.015 ms 到 1.046 ms，每个机位各 18 次查询。增强近核及喷流的尾延迟仍值得用更长的独立窗口观察。[增强修正前 GPU](../build/chaos-primordial-depthening/final-optics/offscreen/before-hdr/gpu.csv) · [增强修正后 GPU](../build/chaos-primordial-depthening/final-optics/offscreen/after-hdr/gpu.csv)

实际文件变更集中在 `chaos_primordial.fsh`、`chaos_pocket.fsh`、`chaos_boundary.fsh`、`chaos_genesis.fsh`、恒星光球与对应的 Java 参数和配置。其余变更用于生产路径离屏回归、原生显存取样、实机缓存观测和本报告。按开工快照核对工作区，保留原分支、暂存区和无关本地修改。[源码差异文件及前后摘要](../build/chaos-primordial-depthening/final-optics/worktree-task-delta.json)

## 第三人称、存档重开与长窗

五态运行退出并保存后，重新打开该存档副本，读回原种子和 8 次已有演算。最终候选在该存档继续运行至 255 次累计演算，其中本轮增加 247 次。两张正午人称对照读取同一玩家眼位，旁观模式下的实际第三人称相机沿视线后退 4 格，前景方块仍按世界深度遮挡宇宙。验证覆盖重启客户端后的正常重开，以及同一世界内的人称切换。[第一人称](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen/universe-front-day.png) · [第三人称](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen/universe-third-person.png) · [回执](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen/capture-summary.json)

首轮长窗沿用了存档夹具的 5 GiB Java 堆。180.54 秒正午满载窗记录到平均 88.01 FPS、1% Low 3.28 FPS、帧 P95 10.27 ms、服务端 Tick P95 5.87 ms、口袋空间 GPU P95 2.797 ms。69 帧达到 500 ms，每一帧均与一次 G1 全量回收重叠至少 400 ms，窗口内全量回收共约 45.0 秒。181 个逐秒的独显样本里，首段 30 秒中位数为 556.41 MiB，中段及末段中位数均为 543.33 MiB。测试夹具同步修正了克隆存档时带入旧进程 ID 的问题，显存采样已绑定新 Forge 进程。[GC 与帧时对应](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen/gc-window-alignment.json) · [显存区间](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen/dedicated-memory-window.json)

用基线的 8 GiB 堆重跑同一候选、存档、正午机位和输出设置，180.55 秒满载窗平均 118.52 FPS，1% Low 81.62 FPS，帧 P95 10.19 ms，服务端 Tick P95 4.63 ms。该窗口全量回收与 500 ms 以上帧均为 0。独显 P95 为 572.61 MiB，首段、中段、末段 30 秒中位数分别为 572.61、560.54、560.54 MiB。第二轮读回相同的 8 次已有演算并运行到 259 次。[8 GiB 性能和截图回执](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen-8g/capture-summary.json) · [GC 和显存汇总](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen-8g/gc-and-memory-window.json)

8 GiB 长窗的开始、结束标记和所有查询完整。后续取景占满了 SHDT 的 300,000 条记录容量，八张实机原图和 Forge 退出码 0 均保留，整条路线的计时检查因此返回非零。HDR/Bloom 及其余机位的定向计时采用同一候选包的独立七图短窗。正午长窗中的白洞、星系、星云、宇宙网、巨构和合成各有 5,350 个 GPU 查询。[长窗 SHDT 原始计时](../build/chaos-primordial-depthening/final-optics/live-perspective-reopen-8g/shdt.csv.stages.csv) · [短窗原始计时](../build/chaos-primordial-depthening/final-optics/live-forge/capture-summary.json)

| 8 GiB 正午长窗阶段 | CPU P95 | GPU P95 |
| --- | ---: | ---: |
| 口袋空间总计 | 0.327 ms | 2.673 ms |
| 原初白洞 | 0.042 ms | 0.441 ms |
| 星系实例 | 0.015 ms | 0.581 ms |
| 星云体积 | 0.048 ms | 0.158 ms |
| 创生网 | 0.012 ms | 0.087 ms |
| 动态巨构不透明几何 | 0.032 ms | 0.026 ms |
| 口袋合成 | 0.009 ms | 0.098 ms |

## 图像与录像索引

| 取景 | 原始证据 |
| --- | --- |
| 巨构全景与巨构交互 | [Forge 远景](../build/chaos-primordial-depthening/stage-3/live-stress/celestial-far.png) · [完整巨构离屏](../build/chaos-primordial-depthening/final-optics/offscreen/full-world/universe-front-day-ldr/images/14-full-field.png) · [巨构和提取端口独立机位](../build/chaos-primordial-depthening/final/offscreen/device/installation/) |
| 微缩宇宙内部 | [Forge 内景](../build/chaos-primordial-depthening/final-optics/live-forge/universe-interior.png) · [Oculus 内景](../build/chaos-primordial-depthening/final-optics/live-oculus/compat-universe-interior.png) |
| 白洞正面、侧面、极近和喷发 | [最终白洞原图](../build/chaos-primordial-depthening/final-optics/offscreen/after-ldr/) · [四个传播距离与各自光学关闭对照](../build/chaos-primordial-depthening/stage-5/offscreen/candidate-primordial-release-ldr/) |
| 恒星、星系和星云 | [恒星与致密体](../build/chaos-primordial-depthening/stage-3/offscreen/) · [21 种目录形态](../build/chaos-primordial-depthening/final/offscreen/celestial-atlas/) · [局部星云](../build/chaos-primordial-depthening/stage-3/offscreen/nebula-detail/) |
| 宇宙丝状网络 | [完整宇宙网和枢纽](../build/chaos-primordial-depthening/stage-5/offscreen/candidate-genesis-network-ldr/) |
| 边界内外 | [Forge 双向穿越录像](../build/chaos-primordial-depthening/stage-2/live-crossing/chaos-engineering-crossing.mp4) · [组合离屏与遮挡矩阵](../build/chaos-primordial-depthening/stage-2/verified/composite/) |
| 待机、启动、正常、高负载和极限 | [五态原图与客户端回执](../build/chaos-primordial-depthening/final-optics/live-five-state/) |
| 画质、HDR 与活动光影 | [七档画质](../build/chaos-primordial-depthening/final/live-quality/) · [默认正午](../build/chaos-primordial-depthening/final-optics/live-forge/universe-front-day.png) · [HDR 与 Bloom](../build/chaos-primordial-depthening/final-optics/live-forge/universe-front-day-enhanced.png) · [活动 Oculus](../build/chaos-primordial-depthening/final-optics/live-oculus/compat-universe-front-day.png) |
| 全工程前后同条件 | [外部基线](../build/chaos-primordial-depthening/stage-0/live-forge/universe-front-day.png) · [外部候选](../build/chaos-primordial-depthening/final-optics/live-forge/universe-front-day.png) · [内部基线](../build/chaos-primordial-depthening/stage-0/live-forge/universe-interior.png) · [内部候选](../build/chaos-primordial-depthening/final-optics/live-forge/universe-interior.png) |

## 验收记录

| 阶段 | 本轮验证状态 |
| --- | --- |
| 0 源码与固定基线 | 构建、独立白洞 LDR/HDR、Forge 和 Oculus 实机均有原始结果。 |
| 1 原初白洞 | 构建、定向回归、前景保护、Forge 和 Oculus 固定机位通过。增强喷流尾帧保留。 |
| 2 空间与边界 | 构建、定向回归、掠射测试、组合离屏和 Forge 实机双向穿越通过。 |
| 3 独立天体 | 完整构建、独立渲染和实机同场通过。 |
| 4 创生网 | 纤维体积、遮挡和整合实机通过。 |
| 5 物质演化 | 白洞、喷流与创生网共享释放波前已实现并验证。凝聚、恒星形成、星系演化与提取之间的逐事件回执待扩展。 |
| 6 巨构与机器状态 | 最终候选的五态实机画面、客户端同步与巨构驱动回执通过。 |
| 7–8 色彩与预算 | 固定曝光复验白洞和各类天体，实测七档，独立白洞采样通过回归。 |
| 9 兼容与稳定性 | 两环境、HDR 开关、双机卸载与返回、双向穿越、Forge 资源重载、两种人称与重开存档已有回执。同一进程反复退回菜单再进入的资源释放、小时级显存与更多光影包待测。 |
| 10 图像与交付 | 正式候选包、五态及两种环境的实机画面、生产离屏图已归档。恒星、星系与星云独立分类图来自生产离屏入口，实机图覆盖同场、近核和云团。 |

## 后续验证与扩展

- 把现有共享释放前沿延伸到跨事件的演化回执，使同一股物质的凝聚、恒星形成、星系演化和提取路径可以逐段追踪。目前验证的因果关系集中在白洞释放、喷流局部响应、创生网传播及巨构的演算回执。
- 正午高反差的侧向视角仍能辨认一圈较宽的暗部过渡，域内个别暖色巨构路径在靠近镜头时仍会占据较大面积。后续可分别细化边界方向密度与近处巨构路径的透明权重，在固定曝光下复验。
- 对增强喷流、近距离独立恒星密集视野和多重星云交叠增加同机位长窗。现有预算保留原生输出、既有 LOD、裁剪、批处理及共享附件。等 GPU 计时区分采样和实例开销后，再决定是否改变其中一项。
- 为恒星、星系和星云各目录类型补充实机独立观测路线，使用与离屏图集一致的种子和镜头。同时覆盖活动 Oculus、世界反复切换、资源重载与长期显存趋势的组合。
