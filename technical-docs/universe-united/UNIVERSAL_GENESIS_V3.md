# 寰宇初启 · Universal Genesis

## 从 V2 到 V3

[V2 实机基线](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-v2/after-fullscreen.png)使用独立轨道和按层揭示的徽记图集。两者没有共享的几何变换。部分后备英文仍沿用旧名，资源进度直接跳到原生报告值，计量器达到 1.0 时可能早于成功回调出现 100%。

V3 保留 [CUG 正式标志](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/group/mark.svg) 的六个图层、轮廓和比例。上下锚点是同一图层的两个独立轮廓。开屏沿用集团中英字标，从原初辉白、文明银白和寰宇苍蓝过渡到锁定构图。空想时代和文明宣言依次出现，加载区同时展现主题状态与原生资源状态。视觉阶段标签与真实任务计量分别显示。

## 动画与加载

| 阶段 | 首次完整演出 | 画面与触发 |
| --- | ---: | --- |
| 未初始化 | 首帧 | 寰宇深黑与远星开始显现 |
| 原初星火 | 约 0–408 ms | 正式四芒星从中心放大成形，逐渐点亮页头 |
| 寰宇构轨 | 约 408–1,032 ms | 多轴参考轨迹、曲率网与标志轮廓的前身沿线揭示 |
| 高维收束 | 约 1,032–1,896 ms | 各条 SVG 轮廓从旋转的窄轨道连续变形为正式路径，其他轨迹退至后方 |
| 文明显现 | 约 1,896–2,400 ms | 集团名称、时代标识、宣言和一次局部涟漪依次呈现 |
| 稳定初始化 | 真实加载决定 | 徽记轮廓固定，材质、星尘和背景轨道缓慢运动 |
| 寰宇初启完成 | 原生成功回调 | 合并未完成的构筑，沿环带传播光脉冲，视觉进度追赶原生完成值 |
| 交接 | 原生覆盖层接管 | 让出主界面并释放 GPU 对象 |

`BrandMotion` 使用单调时间。F8 跳过构筑，F9 暂停或恢复构筑，原生完成可打断暂停。以后启动和资源重载使用快速演出。成功回调以前数值最多为 99.9%，无可靠进度时显示不定进度。计量来自 `ReloadInstance`，模组数来自 `ModList`，可选任务和计数来自 Forge 活动计量器。Minecraft 没有提供足够信息判断具体缓存状态时，开屏省略该项。失败与取消直接归还原生处理。动画压缩到原生覆盖层的剩余寿命内。

## 渲染与资源

- `GenesisMark.kt` 用现有 JSVG 命令解析器读取正式 SVG 的路径，以 0.10 SVG 单位容差展平曲线，缓存三角形和覆盖边。GLSL 使用同一批顶点从参考轨道收束到正式标志，按物理像素扩展覆盖边，在 1:1 局部 framebuffer 合成。主体经过一次静态缓冲上传。
- `GenesisScene.kt` 复用 V2 的多轴投影、深度遮挡和曲线自适应细分。前景星尘、远星、深空星云和局部折射在合成着色器绘制，曲率只作用于背景。指针通过指数衰减影响轨道和星尘，稳定标志和文字使用固定布局。
- `GenesisTheme.java` 管理八种标准色，把同一组色值注入 GLSL。正式标志、背景及进度条分开控制。局部 FBO 复用物理尺寸与深度附件，VBO 复用直接缓冲；静止或重复网格输入跳过重新生成。
- `GenesisPass.java` 在后台读取 Shader 和解析 SVG。GL 程序、缓冲及纹理在 Minecraft 覆盖层所属的渲染线程创建、使用和释放。Shader 失败时保留深色底、真实计量和共享品牌回退，SVG 失败时保留背景及原生交接。
- 原生独立早期窗口仍由 Forge 管理。Forge 交接后使用 `ShanhaiLoadingOverlayMixin`，关闭早期窗口或游戏内重载时使用 `ShanhaiVanillaLoadingOverlayMixin`。两条路径进入同一个客户端适配器。开屏不依赖 Skija 或 Minecraft 资源 Shader 已完成注册。

## 配置

实例的 `config/gt_shanhai/client/loading_animation.json` 保留 `startup` 总开关、`brandIntro`、`reduceMotion` 与旧 `brandQuality` 的迁移。新版首次成功标记为 `universal_genesis_v3_seen`。

| `universalGenesis` 键 | 默认值 | 行为 |
| --- | --- | --- |
| `quality` | `AUTO` | `LOW` 保留正式矢量标志和基本星场，`MEDIUM` 加入轨道、星云和星尘，`HIGH` 加入完整空间场和能量，`ULTRA` 使用最高轨道密度。旧 `brandQuality` 在缺少新值时迁移 |
| `adaptiveQuality` | `true` | AUTO 根据帧间隔跨档调整，降档和升档采用不同阈值及连续样本数 |
| `startupAnimation` / `logoMorphing` | `true` | 分别控制完整构筑和几何收束 |
| `backgroundAnimation` / `spatialDistortion` | `true` | 分别控制背景运动和空间曲率 |
| `nebulaEffect` / `stardustEffect` / `energyHighlight` | `true` | 控制星云、前景星尘和材质高光 |
| `mouseInteraction` / `completionAnimation` | `true` | 控制鼠标响应和完成后的局部收束 |
| `terminalInformation` / `detailedLoadingInformation` | `true` / `false` | 控制低密度阶段标签，以及有数据时的任务计数和耗时 |
| `reducedMotion` / `legacyStyle` | `false` | 减少动效使用稳定标志和基本星场。兼容样式复用以前的低透明徽记图集 |

## 核心文件

- 入口和版面位于 `ShanhaiLoadingClient.java`、`ShanhaiLoadingRenderer.java`、`ShanhaiLoadingLayout.java`。
- 动画、几何及渲染位于 `BrandMotion.kt`、`GenesisMark.kt`、`GenesisScene.kt`、`GenesisPass.java` 和 `shaders/loading/genesis/`。
- 色板和偏好位于 `GenesisTheme.java`、`GenesisSettings.java`、`ShanhaiLoadingPreferences.java`。
- 启动文案使用 `en_us`、`zh_cn`、`zh_tw`，资源就绪前沿用项目随包字形图集。

## 验收记录

### Forge 客户端

Minecraft 1.20.1、Forge 47.4.16、Java 21，使用 106 个模组的隔离整合包。关闭 Forge 独立早期窗口时，从原版覆盖层进入主菜单并写入 V3 首次标记。第二轮启用 Forge 独立早期窗口，完成全屏开机、主菜单、缩窗、原生资源重载和正常退出。画面从客户端 framebuffer 直接取得。

| 实机画面 | 条件 |
| --- | --- |
| [高维收束](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-v3/convergence.png) | 2560 × 1601，全屏，GUI Scale 4，84.8% |
| [启动稳定态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-v3/fullscreen.png) | 2560 × 1601，全屏，GUI Scale 4，97% |
| [资源重载](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-v3/reload.png) | 1088 × 704，窗口，GUI Scale 2，98% |
| [资源重载完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-v3/handoff.png) | 已收到成功回调，100.0%。截图摄于完成状态文案去重前 |

离屏测量和实机采样受 GPU 调度、整合包资源任务及后台负载影响。只比较同一渲染入口的指标，启动时间保留原始单轮观测。

### 离屏 GPU

RTX 4060 Laptop、NVIDIA 621.24、OpenGL 3.3，每组 300 帧。探针在不同物理分辨率和逻辑 GUI Scale 上运行生产着色器，检查正式矢量标志、深度合成、动画阶段、减少动效和 OpenGL 状态恢复。原始数据为 [V2](verification/genesis-v3/gpu-v2.csv) 和 [V3](verification/genesis-v3/gpu-v3.csv)。

| 场景 | V2 GPU P50 / P95 | V3 GPU P50 / P95 | V3 CPU P95 |
| --- | ---: | ---: | ---: |
| 1920 × 1080，标准映射 | 0.896 / 2.937 ms | 0.802 / 2.964 ms | 2.327 ms |
| 2560 × 1440，最高档 | 0.718 / 2.727 ms | 1.051 / 3.721 ms | 2.213 ms |
| 3840 × 2160，标准映射 | 1.087 / 2.818 ms | 0.873 / 3.995 ms | 2.208 ms |
| 900 × 1440，低档 | 0.523 / 1.919 ms | 0.043 / 1.142 ms | 0.664 ms |
| 640 × 360，减少动效 | 0.019 / 0.595 ms | 0.014 / 1.142 ms | 0.200 ms |

另通过 720p、16:10、21:9 和 32:9 的离屏检查。首轮在 4K 测得 6.931 ms 的 GPU P95。收窄进度轨道计算区域、提前剔除星点与缩减高档背景采样后，复测为 3.995 ms。相对 V2，4K 中位数下降，P95 仍上升。极低档绕过背景轨道网格绘制，包括高精度 SVG 在内的主体保持物理像素清晰度。

V3 离屏类路径准备和一次 SVG 解析／三角化合计 91.835 ms，首次 GL 提交 132.623 ms。固定尺寸下复用同一局部 framebuffer。4K、GUI Scale 4 时，RGBA8 和深度附件按每像素合计 8 字节估算约 9.3 MiB。轨道直接缓冲区为 4 MiB，由覆盖层释放。轨道采样使用原始 `double` 回调，消除 JFR 发现的细分路径逐点装箱。

### 实机性能与构建

关闭 Forge 独立早期窗口，1280 × 800、GUI Scale 3、简中，两份隔离实例从同一整合包模板启动。ModernFix 报告总启动时间，山海加载报告统计覆盖层关联的加载阶段。测试间存在整合包任务及后台负载波动。

| 指标 | V2 基线 | V3 定稿包 |
| --- | ---: | ---: |
| 总启动时间 | 93.069 s | 84.489 s |
| 加载报告覆盖时间 | 40.169 s | 38.441 s |
| 加载期间进程 CPU | 294.422 s | 293.531 s |
| 采样堆峰值 | 2,451,157,952 B | 2,593,431,432 B |
| GC 次数及总时间 | 53 次／685 ms | 54 次／674 ms |
| 开屏 GL 初始化 | 32 ms | 41 ms |
| 字形图集首次上传 | 9 ms | 8 ms |
| 总帧平均 FPS／1% Low／0.1% Low | 56.98／42.71／42.71 | 46.03／4.48／4.48 |

整帧数据取品牌绘制首尾查询间隔内的 29／49 帧。低分位分别用最慢 1%／0.1% 帧间隔均值取倒数，两组均由单个最慢帧支配。V3 早先一轮同配置观测为 128.321 s。现有样本不足以判断开屏对总启动时长和尾帧的长期影响。定稿包 JFR 的分配热点列表已无先前的 `GenesisScene.needsSplit`／`subdivide` 两项，且发行包的回调描述符经 `javap` 核对为 `(D)V`。

Gradle `releaseJar` 通过。加载套件 72 项通过，1 项因缺少外部优化器夹具跳过。首次全仓测试编译出现工作区其他模块的类符号缺失，因此本轮使用临时 init 脚本将测试编译限定在加载套件及共用测试夹具。生产源码照常编译。发行包 SHA-256 为 `ABA89909164F31667AB16781CAB3D69D8936606BBC914FCFF2C2C90B4A71AAD5`。已核对六个 GLSL、SVG、三语资源、字形图集及启动类，发布包未带截图插桩。所有测试客户端均已关闭。

物理 4K、集显、Windows DPI 组合、最小化恢复、实机 F8／F9、原生加载失败与取消、故障注入、极短启动及多轮交替性能仍待验收，见 [TODO](../../TODO.md)。
