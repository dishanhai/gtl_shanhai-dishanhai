# 寰宇联合集团 · 深空观星台

从摘星者员工终端底部「公共观星」打开。鼠标悬停可观测窗外天体，点击中央投影仪可切换观测目标。Tab 在投影仪和返回控件间移动焦点，左右方向键切换目标，Enter 操作当前焦点。Esc 返回原工作区。

2026 年 12 月 3 日的审查修复覆盖轨道遮挡、Shader 采样、动画重定向、命中、键鼠交接及焦点恢复。当前实机证据、性能数据和发行包见[审查修复验收](../verification/deep-space-observatory-fix-20261203/REPORT.md)。

后续合金舱室重构见[新版结构与实现](DEEP_SPACE_OBSERVATORY_ALLOY_20261203.md)及[前后对照验收](../verification/observatory-alloy-20261203/REPORT.md)。

## 场景与所有权

[构图示意](public-observatory-composition.svg)对应场景的自适应布局。[PersonnelScreen](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelScreen.kt)在员工终端内开启观景会话，保存页面、阅读锚点和逻辑焦点。[PublicObservatory](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PublicObservatory.kt)协调各层更新、动画和交互。[PublicObservatoryPass](../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/PublicObservatoryPass.java)拥有色面并在 Forge 资源重载时注册 [GLSL](../../../src/main/resources/assets/gt_shanhai/shaders/core/public_observatory.fsh)。

| 层 | 绘制与更新方式 |
| --- | --- |
| 深空底色 | 静态渐变，独立的 4,096 像素预算。初始化、尺寸变化、质量切换及资源重载时更新 |
| 远场恒星 | 固定空间种子、星等分布和色温，少量亮星独立低幅变化，视差为零 |
| 星云与中场 | 独立时钟和刷新预算，低频分形尘埃及吸收带。视差为舱室的 0.096 倍 |
| 行星与卫星 | 以球面法线采样六类材质。卫星轨道由 CPU 求解，同一组坐标用于绘制与命中。环带、行星盘面和卫星按像素比较视空间深度。视差为舱室的 0.58 倍 |
| 窗玻璃与护栏 | 独立的透明材质色面，计算边缘覆盖率、接缝和掠射高光。视差随舱室，摄像变化时更新 |
| 舱室 | 拱梁、支柱、下窗台、地板和铭牌按结构面着色。导光沿地板透视分割。视角、投影功率或标识亮度变化时更新 |
| 投影机 | 独立动画时钟与刷新预算。视差随舱室，唤醒复用 UUK 弹簧，功率、镜头和操作状态变化时即时刷新 |
| 叙事与交互 | 独立于色面合成，以整数 GUI 坐标输出系统字体。命中沿用最近一次实际呈现的天体构图与环带覆盖率 |
| 合成 | 七个 RGBA16F 色面在线性空间合成，随后统一压缩高光并转换为显示颜色。星点子像素重建依档位取 1、3、5 或 9 个样本。文字和标识在原生 GUI 分辨率输出 |

色面分配复用摘星者 HDR 的目标创建逻辑。每层跟踪最后更新时间、Shader 版本和质量，并在下次呈现需要时更新。七个色面在退出时释放。窗口布局、动画和圆角交互沿用员工终端及 UUK，标识纹理由 BrandClient 维护。

| 档位 | 远星 | 星云 | 天体 | 玻璃 | 舱室 | 投影机 | 大气 / 云层 / 粒子 |
| --- | --- | --- | --- | ---: | ---: | --- | --- |
| 低 | 0.24 MP / 4 Hz | 0.12 MP / 3 Hz | 0.48 MP / 30 Hz | 0.30 MP | 0.62 MP | 0.42 MP / 30 Hz | 2 / 8 Hz / 5 |
| 中 | 0.48 MP / 8 Hz | 0.23 MP / 6 Hz | 0.92 MP / 45 Hz | 0.56 MP | 1.29 MP | 0.86 MP / 45 Hz | 3 / 16 Hz / 10 |
| 高 | 0.79 MP / 14 Hz | 0.40 MP / 12 Hz | 1.68 MP / 60 Hz | 0.99 MP | 2.10 MP | 1.68 MP / 60 Hz | 4 / 24 Hz / 15 |
| 极高 | 1.30 MP / 24 Hz | 0.64 MP / 18 Hz | 3.69 MP / 90 Hz | 1.66 MP | 4.15 MP | 3.69 MP / 90 Hz | 5 / 32 Hz / 20 |

各色面分辨率以实际输出为上限。高、极高开放额外稀疏星层、玻璃次级反射和更多材质细节。关闭视差只影响镜头偏移。减少动效冻结场景时钟并让交互即时切换。动画时标用于观景展示。

## 人文、声音与资源

- 默认寄语保留「群星之外，仍有人同行。」新增五条用户提供的寄语，每 36 秒轮换，沿用人文关怀开关。减少动效时持续显示默认句。
- 待机 15 秒渐隐操作控件，42 秒降低投影功率，90 秒后可呈现一次休息寄语。集团铭牌和投影广播通过 [EECC 规则](../../../src/main/eastereggs/interaction/observatory.json)及[三语彩蛋资源](../../../src/main/eastereggs/meta/observatory_text.json)提供。构建包内以 BIN 加载，触发结果进入观景文本区。
- 48 秒、24 kHz、双声道 Vorbis 轨道由[合成脚本](gen_observatory_ambience.py)生成，包含舱室低频、设备远响和投影脉冲。UniverseAmbience 播放循环流，使用既有音量及交叉淡化。设置页音量设为 0 可静音。
- 场景几何、星场和天体表面使用程序化采样。JAR 中新增 Shader、语言键、彩蛋记录和一份循环音频。图形附件实测值见 SHDT 报告。

## 初版截图与验证入口

| 验收内容 | Forge 截图 |
| --- | --- |
| 同机位、1600×900、GUI Scale 2 | [低](../verification/deep-space-observatory-20261202/observatory-quality-low.png) · [中](../verification/deep-space-observatory-20261202/observatory-quality-medium.png) · [高](../verification/deep-space-observatory-20261202/observatory-quality-high.png) · [极高](../verification/deep-space-observatory-20261202/observatory-quality-max.png) |
| 六类天体 | [类地](../verification/deep-space-observatory-20261202/observatory-body-terrestrial.png) · [气态](../verification/deep-space-observatory-20261202/observatory-body-gas.png) · [冰巨](../verification/deep-space-observatory-20261202/observatory-body-ice-giant.png) · [岩质](../verification/deep-space-observatory-20261202/observatory-body-rock.png) · [冰封](../verification/deep-space-observatory-20261202/observatory-body-frozen.png) · [环状](../verification/deep-space-observatory-20261202/observatory-body-ringed.png) |
| 离屏构图 | [854×480 · Scale 2](../verification/deep-space-observatory-20261202/observatory-compact-854x480-scale2.png) · [720×960 · Scale 3](../verification/deep-space-observatory-20261202/observatory-portrait-720x960-scale3.png) · [2560×1080 · Scale 3](../verification/deep-space-observatory-20261202/observatory-wide-2560x1080-scale3.png) |
| 实际窗口模式 | [初始窗口](../verification/deep-space-observatory-20261202/observatory-restored-live.png) · [窗口缩小](../verification/deep-space-observatory-20261202/observatory-window-resized.png) · [全屏](../verification/deep-space-observatory-20261202/observatory-fullscreen.png) |
| 场景状态 | [天体信息](../verification/deep-space-observatory-20261202/observatory-planet-inspection.png) · [自由观景](../verification/deep-space-observatory-20261202/observatory-free-view.png) · [资源重载](../verification/deep-space-observatory-20261202/observatory-after-reload.png) |

[验收脚本](../../../src/test/kubejs/public_observatory_acceptance.js)从真实员工终端入口操作，离屏样本复用场景正常绘制入口。脚本通过像素读取检查舱室结构层的亮度与 Alpha，覆盖离屏目标的混合状态回归。[运行断言](../verification/deep-space-observatory-20261202/forge-assertions.txt) · [图片尺寸清单](../verification/deep-space-observatory-20261202/screenshots.csv)

Forge 最终包通过 **46 项实机断言**，共归档 **19 张截图**。覆盖投影启动与稳定、反向切换、可见命中、天体悬停、减少动效、待机与唤醒、三个彩蛋、返回后的页面与焦点、声音交叉淡化、窗口与全屏切换，以及资源重载。待机分支以夹具推进空闲时间复验。测试客户端及其集成服务端已退出。[实机断言](../verification/deep-space-observatory-20261202/forge-assertions.txt)

以 Gradle 8.8 执行 build 和 verifyEasterEggBinary 成功。JUnit 共 3,117 项，3,116 项通过、1 项跳过、0 项失败。三语指引检查 0 错误，检查器的 6 项单元测试通过。实机使用的 Forge 1.20.1 发行包为 GTSH 4.9.5.Alpha.4，SHA-256 为 6650cceb4209d2bcc8d8ad96779e916198f9d275c3cc7acb66e3caeec8c649da。[Forge 发行包](../../../build/libs/gt_shanhai-4.9.5.Alpha.4.jar)

高档 1440×900 的稳定场景采样记录到整帧 P95 10.277 ms、观景绘制 GPU P95 0.517 ms。报告归档了 CPU、GPU、绘制调用、显存与资源压缩统计。[SHDT 实测报告](../verification/deep-space-observatory-20261202/PERFORMANCE.md)

本轮运行采样使用 RTX 4060 Laptop GPU，实际画面为简体中文。繁体中文与英文已通过资源验校。跨显卡、长时重复开合、三语实际窗口排版和听感复验列入后续。
