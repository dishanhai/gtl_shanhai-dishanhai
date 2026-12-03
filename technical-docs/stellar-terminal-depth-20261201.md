# 摘星者恒星工程控制终端深化专案

## 冻结基线

以 GTSH `2381f577` 上的当前工作区为基线。启动审计时 GTSH 有 601 条工作区状态记录，SH-Better-UI 有 49 条。保留已有修改。冻结 `StellarWorkbenchLayout`、页顺序、按钮矩形、现有快捷键、`StellarWorkbenchScene.Framing`、`StarLifterCamera` 默认姿态、预览半径与设置默认值。普通窗口仍由 LDLib 和 GregTech 管理原生容器，全屏继续通过 `StarLifterTerminalDisplay` 路由。

## 实施前源码审计

| 范围 | 已确认的实现与缺口 |
| --- | --- |
| 页面、布局与输入 | `StarLifterControllerMachine.createUI` 创建 `StarLifterTerminal.Frame`。`Frame` 委托 `StellarWorkbench` 绘制全屏，Mixin 先交给终端处理再回到原生容器。工作台按实际绘制顺序反向命中，标签页、Tab 焦点、Esc 取消、滑块与原生物品拖动已有入口。场景按下和松开的遮挡条件存在差异。 |
| UUK 动画、形状与焦点 | `AnimationService` 在 `ClientAnimation` 中绑定作用域轨道。`InterruptibleAnimation` 已实现取样、替换、反向、优先级和释放。`UiPointerTracker` 已提供逆矩阵、有效按压和闲置计时。工作台与科技树共享 `StellarResearchControls`，但状态呈现的过渡管理仍在 GTSH。 |
| 场景玻璃与排版 | `StellarSceneGlass.drawScene` 在控件之前采集背景，在重用的离屏附件生成两级模糊。`stellar_scene_glass.fsh` 从场景采样高亮并调节遮光。`Geometry` 复用 UUK 圆角绘制和同形命中。工作台使用 Minecraft 字体，数值从同步的十进制及精确整型转换而来。暂无字形时域基线及非整数缩放实测。 |
| 恒星与日冕 | `StarLifterTerminalPreview` 使用 HDR FBO、预览 MSAA、采样与合成预算。`StarLifterRenderer` 提交光球、日冕深度和环体受光。`StellarSpectrum`、`CoronaProfile`、`CoronaEvents` 已包含多光谱、开放磁场、磁环、日珥、耀斑、抛射和人工采集扰动。复用现有光学体系。 |
| 四环与工程同步 | `StarLifterVisualState` 读取服务端同步的模式、驱动和时间线，由 Rust WASM 求解动画包络。四环的 `StarLifterGeometry.Ring` 已有不同转向、周期及角度，仍共用运行驱动时间线。客户端没有独立的四套真实故障遥测。`StarLifterTerminalSync` 已有服务端核验、回执和待处理状态。 |
| 原生资源 | 摘星者运动与科研布局通过 `StarLifterRust` 和 Chicory 调用 AOT WASM，使用每线程实例及工作区复用缓冲。该路径没有摘星者自有 JNI。GTBSS 结构解析是独立的原生资源链路。GL 仍使用 LWJGL 的原生调用，现有探针记录绘制、附件和 GPU 阶段。 |
| 拾取 | `StarLifterRingPicking` 在环体局部坐标中按扇区包围盒及实际四边形求最近面，考虑实体固定部件及恒星遮挡。公开接口仅能返回环或环面，未返回可见恒星。工作台释放时使用全屏归一化坐标，未复验当前控件、模态层、页面及三维缓冲身份。 |
| 矢量 | `StarLifterTerminalGlyphs` 将 SVG 转换为缓存的三角形网格，在 GUI 的物理比例上提交。`StellarResearchVectors` 已有矢量路径揭示、分层与多分辨率图集，并使用 UUK `DynamicSvg` 的 Skija/SMIL 通道支持复杂素材。工作台普通按钮目前主要绘制静态网格。 |
| 音频 | `StarLifterTerminalSounds` 已有多类提示及 90 ms 单类限制。`StarLifterAudio` 管理世界中的相对声源、转速声和循环淡入淡出。`CultureClient` 有独立的彩蛋与通知音量。终端尚缺完整的独立声化混音验收。 |
| 彩蛋、关怀、知识库 | `TerminalPersonality` 硬编码标识点击、长悬停及不可用按钮计数。`CultureCatalog` 已支持客户端资源热重载，`CultureClient` 按账户保存本地藏品，队列有容量限制。世界级文化事件使用既有服务端体系。`EngineeringRecognition` 已由真实回执处理研究、认证、暂停恢复、晋升等致谢。工作台已有知识中枢与科技树入口。 |
| 双产物 | `text-bin.gradle` 使用仓库内编译器验证语言及 Markdown 可逆转换，Forge 资源包提供其原始路径。`original-resources.gradle` 重用相同的重映射代码，并恢复原结构、语言、指南和配方。文化 JSON 当前作为普通资源进入双包。 |
| SHDT | `StarLifterProfile` 对终端帧和 CPU/GPU 阶段采样、复用查询并记录绘制和附件数据。SHDT 有帧时间分位、低帧分析、GPU 样本和 JFR 接口。既有报告来自更早工作状态。整屏指标、不同画质／GUI Scale 的前后长对照，以及每类分配与显存回收仍要实测。 |

## 实施顺序

1. 在隔离构建目录保存当前基线及双产物。按相同 GUI Scale、分辨率和存档采样。
2. UUK 先交付可中断控件反馈轨道及生命周期。GTSH 工作台和科研控件接入该轨道。
3. 将现有几何拾取扩展为恒星与环面共用的最近命中。输入遮挡采用工作台当前控件与场景边界，场景响应沿用扫描表现。
4. 在文化目录补充版本化的终端事件规则及翻译。沿用集合中心收藏、通知、音量及关怀开关。使用可注入随机源验证概率与连续事件。
5. 在现有场景合成与矢量链路上推进视觉和性能，通过 JUnit、OpenGL 探针和 Forge 隔离客户端分别验收。

## 执行记录

公共架构审计由主 Agent 串行完成。工作区内已有实现作为本轮基线，既有截图与指标保留其原始版本归属。

## 实施变更

| 入口 | 本轮修改 |
| --- | --- |
| SH-Better-UI `MicroInteractionEngine`，GTSH `StellarResearchControls` 与 `StellarWorkbench` | UUK 按控件 ID 复用一条过渡轨道，同时取样底色、强调色、强调量和按压量。请求从当前值接续。按压 55 ms、悬停 140 ms，其余 205 ms，科研速度配置继续参与计算。键盘焦点、禁用和真实回执共用已有状态模型，待处理和终态优先。禁用动效时保留焦点轮廓及状态色。 |
| `StellarSceneGlass`、`stellar_scene_glass.*`、`StellarWorkbenchScene` | 共享模糊缓冲继续在 UI 之前捕获。亮度从软模糊取样，亮区增加扩散。零模糊只取清晰层，较低模糊强度跳过浓模糊取样。指针反射有时间滤波，退出或闲置衰减，高对比模式增加遮光。180 秒闲置后背景绘制至多 30 FPS，输入后恢复原设定。相机目标数组和 GL 状态读取数组跨帧复用。 |
| `StellarResearchVectors`、`research_controls.svg` | 九种矢量路径覆层沿用已有路径扫描、形变和分层，分别对应总览、恒星、开采、共鸣、诊断、控制、科研、档案与网络。同一控件过渡量驱动揭示和中断，无独立播放线程。 |
| `StarLifterRingPicking`、`StarLifterTerminalPreview`、`StellarWorkbench` | 渲染后的相机矩阵用于拾取最近的恒星或环面。固定结构深度仍参与遮挡。释放时再次检查控件、模态层、栏区、拖动和预览边界。环部件读数依据命中面类型。光球纹样和四环扫描限时结束，环扫描沿用同一生产渲染链。 |
| `StellarWorkbench` 读数 | 储量、可开采储量、作业能量和科研值更新时短暂提亮，完整数值使用现有整型数据。右侧读数和已有行 Tooltip 共用精确值解析。布局和操作依据已同步数值。 |
| `EasterEggEngine`、`TerminalPersonality`、`CultureCatalog`、`CultureClient` | 新事件只访问对应索引，配置控制计数、去重、顺序、优先级、概率和冷却。通知以已有文化队列呈现，可在知识中枢的集团文化馆回看收藏。档案记录沿用本机账户，工程操作和权限仍由原同步链决定。 |
| `ShanhaiUiClientConfig`、`CultureDisplayConfig`、三语资源 | 现有设置组加入矢量动效、指针反射、按钮弹性、三维回应、玻璃折射、高对比度、普通及稀有趣闻、关怀和文化音效。按钮几何仍由原布局提供。 |
| `text-bin.gradle`、`CompileGtsTextAssets`、`TextAssetPack`、`original-resources.gradle` | 新 `GTC1` 条目按原路径提供文化目录。双包使用同一资源管理与规则解析，资源包可覆盖目录。编译校验三语及归档字节往返。 |

## 终端规则与内容

`culture/catalog.json` 的 `terminal_rules.version` 为 `1`。每个条目提供 `id`、`category`、`events`、`response`。可设 `count`、`distinct`、`interrupts`、`window_ms`、`probability`、`priority`、`cooldown_ms`、`once` 和 `cue`。单事件支持窗口计数，多事件匹配有序输入。`response` 查找目录中同名 `interactions.trigger`，其条目使用 `title`、`content`、`department`、可选 `weight`、`archive` 和 `achievement`。翻译资源以相同键加载。概率只在满足输入条件时抽取，用 `-Dgt_shanhai.terminal.forceObservation=<规则 ID>` 可在隔离实例中指定概率结果，计数、开关和冷却仍生效。

| 类型 | 清单 | 音效 |
| --- | --- | --- |
| 直接观测 | 光球七次点击、标识五次点击、四个独立星环、铭牌悬停、恒星→标识→铭牌 | `culture.interaction` |
| 高频操作 | 禁用按钮、页面切换、场景旋转、受限功能、储量、结构扫描、预览调整、采集指令拒绝 | `culture.interaction` |
| 稀有观测 | 深空问候 0.1%、恒星回信 0.05%、技术中心便签 0.01%、遗失日志 0.005%、旅人 0.001%、未来讯息 0.0001% | `culture.rare` |
| 人文关怀 | 首次打开已同步的工作台、180 秒闲置寄语。认证、研究、现场进度、最终阶段仍由既有 `EngineeringRecognition` 及文化事件呈现 | `culture.care` |

集团标识可发现六则内部存档，分别涉及星环晾晒、午餐加热、黑洞命名、理论验收、跨宇宙通信和归墟设备使用。六则稀有档案及「观测员的索引」也可回看。共 21 条规则、35 条候选文案、13 份可收集档案。既有简介、关怀与服务端文化事件仍使用原 ID。

## 尚未闭合的验收

- 四环独立惯量、单环故障与制动仍需要服务端逐环遥测。现有四环各自具有方向与周期，共用实际运行驱动时间线。
- 真实结构应力、热场、磁场和逐部件能量测量需要对应服务端源。拾取覆盖环面分类和恒星，独立机械附件的动画包围体尚未接入。世界三维声源仍使用既有调度，未实现终端专属空间混音。
- 数值使用真实数据及更新高亮。还需建立等宽工程字体、逐位数字过渡和所有相应 GUI 比例的清晰度回归。日冕、光谱与 HDR 沿用已有渲染，后续按对照数据选择进一步采样策略。
- 世界级藏品、完整操作序列组合表达式及个体贡献可归属的所有首次事件还未接入本轮终端规则。关怀与历史记录继续按项目实际证据关联。
- 新增设置和语言仍需实机覆盖全部组合。完整的过载、急停、长时显存、受限内存／GPU 与高分辨率矩阵另行查证。没有整屏 JNI、SVG 缓存命中率和全部 Draw Call 的可靠数字。

## 实机、产物与 SHDT

- 基线与两个候选包在 Forge 47.4.16、Java 21、i9-14900HX、RTX 4060 Laptop（驱动 621.24）、1440 × 900 和 GUI Scale 2 下使用同一隔离存档起点。GUI Scale 2 的总览和恒星页逐项控件边界完全一致。原始资源包的 GUI Scale 4 总览也与基线一致。`StellarWorkbenchLayout`、`StarLifterCamera`、`StarLifterGeometry` 和 `StellarRadiusController` 的发布类字节一致。`StellarWorkbenchScene.Framing` 用 `javap -p -c` 核对，两版输出一致。BIN 候选早期缩放夹具只修改了窗口比例，随后修正为同步调整原生容器尺寸。
- 基线通过 7 条、BIN 通过 10 条、原始资源版通过 11 条隔离客户端断言，三个客户端退出码均为 0。两种候选覆盖恒星投影与七次可见光球点击、四环选择与彩蛋、共享模糊开关、退出全屏。原始资源版还实测了 GUI Scale 4 和控件保持按压。三份日志均未出现 `GL_INVALID_*`。基线另一次旧夹具在 44 条断言通过后因结构复检回执等待失败，详见 `baseline-client/depth-client.log`。
- 两种 GTSH JAR 含完全一致的 4,287 个类条目。BIN 解码得到的 `culture/catalog.json` 与原始包和可编辑源逐字节一致。SH-Better-UI 隔离构建显式合并 Mixin 处理器的映射，修复 Muonium 相机启动错误。完整重建包与实机兼容包装有完全相同的 8,884 个条目，按名称与 CRC 验证一致。
- UUK 测试 2 项通过。GTSH 定向测试 28 项通过，覆盖规则索引、确定性概率、恒星拾取、原生资源覆盖、运行状态和 SVG 网格。同一隔离回归把既有几何测试加入后为 34／35 项通过。投影测试在独立 JVM 缺少 Forge 启动转换时初始化失败，实机通过投影与布局断言。三语检查本轮最终执行为 9,567 个键、40 份 UKN 资源、93 页 GuideME，0 错误。
- 同期人员终端持续编辑时，主工作区完整重编遇到缺失成员和类型错误。隔离产物已生成后，使用其重映射前的命名恢复结果运行定向测试，未改动人员终端。验收实机使用发布包。[构建与测试恢复记录](../.learnings/ERRORS-stellar-terminal-depth-20261201.md)

### 对照窗口

每个标记区间约 4.5 秒，帧率上限 120。帧时间为连续渲染起点间隔。1% 和 0.1% Low 按对应最慢帧的均值取倒数，短窗口的 0.1% 实际只含一帧。BIN 候选采样期间仍有本机的 UUK 构建负载。数值保留原样，当前证据不能把差值归因到单项代码，也未证明性能验收通过。

| 包 / 页面 | 帧数 | FPS | 1% Low | 0.1% Low | P50 ms | P95 ms | P99 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 基线 / 总览 | 394 | 86.54 | 27.32 | 17.07 | 10.64 | 18.35 | 22.84 |
| BIN / 总览 | 174 | 38.21 | 8.64 | 7.95 | 24.15 | 34.78 | 104.84 |
| 原始资源 / 总览 | 262 | 57.59 | 10.15 | 8.72 | 13.01 | 28.96 | 85.93 |
| 基线 / 恒星 | 437 | 97.05 | 18.79 | 9.50 | 8.95 | 14.99 | 24.03 |
| BIN / 恒星 | 240 | 53.18 | 10.15 | 5.03 | 17.17 | 22.94 | 43.12 |
| 原始资源 / 恒星 | 282 | 62.72 | 16.26 | 10.75 | 15.81 | 22.25 | 30.32 |

在总览和恒星页，基线共享模糊的 GPU P50 分别约 0.0174／0.0184 ms，BIN 分别约 0.0174／0.0174 ms。两版场景颜色附件记录为 5,184,000 字节，模糊附件为 404,640 字节。绘制计数针对埋点阶段。BIN 总览窗口的 JFR 记录了 1 次 GC 和 0.87／5.02 ms 两次停顿片段，恒星窗口内未记录 GC。

原始 SHDT、JFR、逐场景统计和 JAR 校验文件保存在 `tmp/stellar-terminal-depth-qa/`。[GUI Scale 2 对照图](../tmp/stellar-terminal-depth-qa/terminal-depth-comparison.png) · [GUI Scale 4 对照图](../tmp/stellar-terminal-depth-qa/terminal-depth-comparison-scale4.png) · [实际光球观测帧](../tmp/stellar-terminal-depth-qa/stellar-observation-demo.gif) · [实际控件按压帧](../tmp/stellar-terminal-depth-qa/terminal-button-demo.gif) · [SHDT BIN 窗口](../tmp/stellar-terminal-depth-qa/shdt-workbench-windows.md) · [SHDT 原始资源窗口](../tmp/stellar-terminal-depth-qa/shdt-original-windows.md) · [三组逐场景统计](../tmp/stellar-terminal-depth-qa/terminal-depth-results.json)
