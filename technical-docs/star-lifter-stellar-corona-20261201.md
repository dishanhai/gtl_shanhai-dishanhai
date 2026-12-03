# 摘星者日冕与外部大气改造

2026-12-01 · GTSH 4.9.5.Alpha.4 · Forge 1.20.1

## 运行入口

世界摘星者、终端预览和离屏探针调用同一个体积材质。光球先写入实体深度。日冕仅提交覆盖体积的屏幕区域，使用逆投影重建局部三维视线，求出大气入口和出口，在更近的实体深度处截断积分。终端的正交、透视和过渡投影共用此路径。仅拷贝体积覆盖区域的深度，纹理向上对齐到 64 像素并复用，高质量终端先解析 MSAA 深度。日冕体积可穿过星环空间，像素只累计相机到实际遮挡点之间的介质。

光球、色球、日冕和采集流使用现有 HDR 合成路径。体积内前向累积发射和透射，包含局部谱线、按电子密度缩放的散射和掠射方向权重。LDR 路径对体积辐射单独做色调映射和预乘合成。视线终止于已映射的光球时，按实体接触程度减小颜色增量，保留盘面高光层次。星环受光使用真实可见谱的外层积分近似，蓝紫伪色仅用于显示高能层。Bloom 由观察合成器独立处理。

## 形态与预设

十六个名称是项目内渲染分类。组合权重读取后归一化，随尺寸控制器给出的阶段权重连续插值。冕洞改变开放磁场比例并降低密度。喷发调制局部事件，脉动调制已有外层密度。基础外层、磁环、羽流、风、日珥及喷发各有独立衰减范围。噪声、磁导向、各向异性和出流相位都在以光球半径归一化的三维空间计算。

| 阶段 | 主要结构 | 默认日冕厚度 |
| --- | --- | ---: |
| 红矮星 | COMPACT、CORONAL_LOOP、FILAMENTARY，局部 ERUPTIVE | 0.18 R |
| 黄矮星 | HELMET_STREAMER、CORONAL_LOOP、POLAR_PLUME、CORONAL_HOLE、DIFFUSE | 0.34 R |
| 白色主序星 | DIFFUSE，少量 COMPACT，光球维持 9500 K | 0.09 R |
| 蓝巨星 | RADIAL_WIND、POLAR_PLUME、局部 WIND_SHOCK | 0.44 R |
| 红超巨星 | CLUMPED、DIFFUSE、PULSATING，少量 FILAMENTARY | 0.54 R |
| 蓝超巨星 | RADIAL_WIND、CLUMPED、WIND_SHOCK，可用权重启用 SPIRAL_WIND | 0.70 R |
| 超大质量恒星 | WIND_SHOCK、RADIAL_WIND、CLUMPED、ERUPTIVE | 0.84 R |
| 寰宇源星 | ORIGIN_PHASE、MAGNETIC_CONFINEMENT、ENGINEERED、DIFFUSE | 0.49 R |

磁拓扑使用偶极、四极和更高阶切向扰动的近似，低空闭合，叠加由极区和冕洞调制的开放场。磁环采用随机间隔的成对表面锚点，截面随足点方向扭曲。日珥使用局部事件让抬升和回落弧改变高度，两者在自然调度中共享站点。耀斑、重联、抛射、风震、团块、脉动和人工场重构各自拥有固定站点、发生窗口、增长、传播及衰减。调度由安装位置、事件类型和时间窗口派生，阶段活动指标与运行状态连续改变事件贡献。

四环相位、姿态及首环采集器位置沿用现有几何。静止时运行耦合为零，启动时逐步加入引导场，采集时部分自然外流密度转入有序通道，外侧通过既有采集曲线和 GPU 粒子表示，过载时压缩通道并在局部加亮。寰宇源星的六层分别控制原初光球边界、源相辐射、磁约束、有序传输、四环耦合及衰减。静止源星仍保留其固有的受控外层。

## 数据与调试

客户端资源包可覆盖 `assets/gt_shanhai/shaders/corona_profiles.json` 中的完整阶段条目。未提供的阶段使用内置值，范围无效的资源重载恢复内置预设。旧光谱和尺寸文件的已废弃日冕字段会被忽略。尺寸控制器保留现有光球和扫掠安全上限，日冕使用归一厚度和独立模型单位上限。

| 参数 | 含义 |
| --- | --- |
| `primaryMorphology`、`secondaryMorphologies`、`morphologyWeights` | 主形态、参与组合的次形态及相对权重 |
| `innerRadius`、`outerRadius`、`maxDisplayThickness` | 归一内外半径、模型坐标系绝对厚度上限 |
| `densityScale`、`densityFalloff`、`electronDensity`、`opticalDepth` | 密度增益、径向衰减、电子密度和消光系数 |
| `coronaTemperature`、`ionizationBias`、`emissionIntensity`、`scatteringIntensity` | 日冕温度预设（K）、电离偏移、发射与散射增益 |
| `spectralProfile` | `scatteredVisible`、`visibleLines`、`highEnergyFalseColor` 为线性 RGB。另有 `anisotropy`、`lineStrength`、`falseColorFraction` |
| `magneticStrength`、`magneticComplexity`、`openFieldRatio`、`magneticTilt`、`fluxTwist`、`dipoleWeight`、`quadrupoleWeight` | 磁场增益、多极权重、开放比例、轴向和扭曲 |
| `loopDensity`、`loopHeight`、`streamerCount`、`plumeDensity` | 闭合活动区、磁环高度、冠流谐波和羽流密度 |
| `windVelocity`、`turbulenceStrength`、`asymmetry`、`clumpDensity` | 外流速度显示系数、湍流、非对称度、团簇密度 |
| `shockIntensity`、`pulseAmplitude`、`flareFrequency`、`eruptionProbability` | 激波、脉动、耀斑发生倾向及抛射概率 |
| `confinementStrength`、`temporalScale` | 人工约束增益、局部材质时钟倍率 |
| `baseReach`、`plumeReach`、`loopReach`、`prominenceReach`、`windReach`、`eruptionReach` | 相对配置厚度的连续衰减上限 |
| `originBoundary`、`originRadiation`、`originMagnetic`、`originTransport`、`originCoupling`、`originDecay` | 源相六层的分量增益 |
| `lodPolicy` | 近、中、远及离屏采样上限和投影像素阈值 |

在客户端使用 `/shanhai star_lifter corona`。子命令 `solo <id>` 隔离形态，`weight <id> <value>` 编辑组合，`preset` 恢复配置权重。使用 `radius <innerOffset> <thickness>` 修改内缘偏移与厚度倍率，`spectrum <red> <green> <blue>` 固定光球与所有大气波段的色相以便比较。现有 `/shanhai star_lifter spectrum` 继续调节光球大小。

`field` 支持 `radiance`、`topology`、`density`、`velocity`、`temperature`、`holes`、`shock`、`coupling`。使用 `event <id>` 手动触发，`visible false` 隐藏日冕，`bloom false` 关闭终端 Bloom，`exposure 1` 固定曝光。使用 `camera true` 锁定终端观察视角，`pause` 冻结终端时间，`step` 前进一游戏刻，`resume` 恢复。世界命令暂停恒星材质时钟，四环及其采集设施仍跟随当前世界时间。所有覆盖可用 `reset` 清除。

## 采样与性能

默认远、中、近、高质量离屏采样上限分别为 3、10、20、36。实际步数还取决于实体截断后的视线路径长度。每段使用指数透射的闭式积分。远景减少取样并抑制微观噪声和角向细丝。近景按像素足迹调低超过像素带宽的结构。固定采样位置，无跨帧累积。SHDT 记录 `CoronaDepthCopy`、`CoronaVolume`、`CoronaMagneticTopology`、`CoronaEventSchedule`、`CollectorCurves`、`CollectorParticles`、`StellarBloom` 与 `StellarResolve`。磁场的 CPU 提交单独计时，片元磁场成本包含在同一次体积绘制中。

## 验收

在仓库根目录使用 Gradle 任务 `stellarCoronaGpuProbe`。可设置 `-PcoronaCaptureWidth=1920` 和 `-PcoronaCaptureReport=build/reports/stellar-corona`。八张满级装置和八张无环近照为 1920 × 1080。十六种形态、同光谱八阶段、Bloom／日冕开关、四种运行状态、独立调试场、近中远、两段 GIF 与深度样例均由当前渲染器生成。每次导出提供逐帧连续性、场景设置、LOD 计时与 SHDT 原始数据。

- [十六种形态](../build/reports/stellar-corona-final/morphologies.png) · [八阶段无环特写](../build/reports/stellar-corona-final/ringless.png) · [八阶段同光谱对照](../build/reports/stellar-corona-final/matched-spectrum.png) · [满级四环](../build/reports/stellar-corona-final/full-installations/comparison-2x4.png)
- [日冕和 Bloom 的独立开关](../build/reports/stellar-corona-final/corona-and-bloom.png) · [四种运行状态](../build/reports/stellar-corona-final/operating-states.png) · [四环耦合动态](../build/reports/stellar-corona-final/coupling-motion.gif) · [调试场](../build/reports/stellar-corona-final/inspector-fields.png)
- [近中远对照](../build/reports/stellar-corona-final/lod.png) · [透视深度](../build/reports/stellar-corona-final/depth-integration.png) · [正交 2× MSAA 深度](../build/reports/stellar-corona-final/depth-msaa.png) · [阶段转换](../build/reports/stellar-corona-final/stage-transitions.gif)

七次阶段转换逐游戏刻比较 791 帧，最大的相邻帧平均 RGB 差为 2.221／255。保留第七次转换的全部 113 张 PNG，其余转换每隔四刻保存画面。透视用前景、穿入大气与背景三种深度截断同一体积，验证了前景遮挡和前侧介质保留。终端正交深度用 2× MSAA 和启用的剪裁区域复验。释放日冕深度纹理后重新渲染光球，离屏没有 OpenGL 错误。[逐帧结果](../build/reports/stellar-corona-final/frame-continuity.csv)

RTX 4060 Laptop GPU、OpenGL 3.3、960 × 540 HDR 固定曝光。每阶段每距离 20 帧。以下 p50 和 p95 分别取八阶段中位数，统计整幅离屏帧。LOD 测试关闭 Bloom，在隔离 Forge 客户端退出后单独采集。

| LOD | 日冕投影直径 | GPU p50 / p95 | CPU p50 / p95 |
| --- | ---: | ---: | ---: |
| 近 | 200 px | 0.433 / 1.167 ms | 0.391 / 1.021 ms |
| 中 | 98 px | 0.184 / 0.195 ms | 0.388 / 0.859 ms |
| 远 | 41 px | 0.137 / 0.145 ms | 0.345 / 1.010 ms |

SHDT 采到 9,958 条记录，GPU 查询没有缺失。分阶段 GPU p50 为深度拷贝 0.0061 ms、体积积分 0.0481 ms、采集曲线和粒子各约 0.0010 ms、Bloom 0.0307 ms、HDR 合成 0.0123 ms。另在同一黄矮星机位各取 25 帧，弥散型整帧 GPU p50 为 0.529 ms，磁环型为 0.862 ms。两次测量包含同一套星环、采集和合成。磁环与弥散的差是控制形态后的整帧差值。[LOD 计时](../build/reports/stellar-corona-final/performance.csv) · [受控阶段计时](../build/reports/stellar-corona-final/performance-stages.csv) · [SHDT 原始数据](../build/reports/stellar-corona-final/shdt-gpu.csv.stages.csv)

隔离 Gradle 构建通过 `test` 与 `reobfJar`，63 项定向测试通过，0 失败、0 跳过。三语资源检查为 0 错误，检查器自身 6 项测试通过。最终复验包以该构建的二进制为基础，仅替换最后调整的两份 GLSL 资源。校验确认 ZIP 结构有效，其余条目 CRC 完全一致。复验包的 SHA-256 是 `1a0d5962d6748b31672a58ce7927af1c3159df4800eecbe53e6461a15b68d868`。[构建日志](../build/corona-isolated-gradle.log) · [实机复验包](../build/corona-forge-smoke/corona-ldr-verified.jar)

LDR 暂存探针通过 32 次交错网格重建、世界颜色和深度拷贝、光谱、采集与多装置压力检查。红矮星、黄矮星和蓝巨星中心各取 1,600 像素，最终三组均无单通道裁切。RGB 色调数量分别为 853、340、218。[探针日志](../build/corona-staging-ldr-recheck.log)

Forge 47.4.16 隔离存档中复验了世界四环、实体主控、1440 × 900 的 2× MSAA 全屏终端、固定相机和曝光、Bloom 开关、单形态与权重、拓扑、事件触发及逐刻检查。首轮结束时出现一条失效纹理绑定警告。移除日冕绘制后仍留在着色器实例上的深度采样器，并在离场时释放深度快照。修正后同路径复验的 OpenGL 错误为 0，保存存档并退出，客户端退出码为 0。最终实机 SHDT 在退出时有 29 条查询尚未回读。[世界](../build/reports/stellar-corona-final/forge/corona-world.png) · [全屏终端](../build/reports/stellar-corona-final/forge/corona-fullscreen.png) · [拓扑调试](../build/reports/stellar-corona-final/forge/corona-inspector.png) · [实机记录](../build/reports/stellar-corona-final/forge/verification.log)

## 已知边界

- 实体遮挡覆盖能写入深度的游戏表面。半透明方块及第三方 Shader Pack 的逐层透射需要相应的深度与合成接口。世界 LDR 的发射和合成采用显示近似。
- 磁线、三维速度、温度和电离用于观察渲染状态。没有进行流体或磁流体求解。四环捕获用现有采集器状态和曲线近似映射，无持久化等离子体粒子轨迹。
- 高质量外层采样使用同一材质，长视线和大面积高分辨率画面成本最高。SHDT GPU 体积统计同时包含发射、密度、磁场和吸收积分。

## 源码

| 位置 | 内容 |
| --- | --- |
| `CoronaProfile.java`、`corona_profiles.json` | 参数定义、校验、阶段插值和预设 |
| `StellarCoronaSystem.java`、`CoronaDepth.java`、`stellar_corona.glsl`、`star_lifter_plasma.*` | 帧参数、体积区深度、形态、事件场与积分 |
| `StellarRadiusController.java`、`StellarSpectrum.java` | 尺寸约束和独立光球材质 |
| `CoronaEvents.java`、`CoronaInspector.java` | 确定性事件窗口、客户端检查入口 |
| `StarLifterRenderer.java`、`StarLifterTerminalPreview.java`、`StarLifterStreams.java`、`stellar_irradiance.glsl` | 世界及终端接入、星环受光、曲线和粒子 |
| `StellarSpectrumGpuProbe.java`、`StellarCoronaSystemTest.java` | 实际 OpenGL 采集和预设、事件、尺寸回归 |
