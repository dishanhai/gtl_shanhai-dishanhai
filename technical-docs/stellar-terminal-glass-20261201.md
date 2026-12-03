# 摘星者全屏终端动态背景与磨砂玻璃

## 实现

| 位置 | 内容 |
| --- | --- |
| `StellarWorkbenchScene`、`StarLifterTerminalPreview` | 每个可见工作台先提交一次实时巨构。使用已同步的恒星光谱、储量、工程等级、节点和运行相位。星面、四环、等级材质、HDR、辉光和色调映射继续由生产观测渲染器负责。页面相机连续收敛到当前构图，模型拾取使用该帧的屏幕坐标。 |
| `StellarSceneGlass`、`stellar_scene_glass.*` | 复用场景颜色附件，生成四分之一和八分之一边长的两级模糊纹理。所有面板从统一物理像素坐标采样。材质使用 UUK 的 `GlassOptics`，在前景绘制前完成圆角遮罩、染色、亮部对比补偿、边缘反光及可选折射。限帧期间复用最近的场景及模糊结果。暂停背景动效时冻结动画时钟。 |
| `StellarWorkbench`、`StellarWorkbenchResources` | 清透玻璃用于按钮和观测工具，磨砂玻璃用于状态栏、导航和操作坞，高密度玻璃用于遥测、资源及文本，模态玻璃用于操作确认。保留原工作台布局、容器和按键路由，遥测图只使用本次会话实际采样。 |
| `StellarResearchWorkspace`、`ArchiveBackground`、`StellarEngineeringArchive` | 科研工作台及知识中枢展开稳定后使用同一套玻璃采样。来自实时主机的科研图谱和阅读页显示低亮巨构。进入研究演出、模拟培训和工程剖面时，沿用这些视图的专用数据及绘制流程。 |
| `ShanhaiUiClientConfig`、三语语言文件 | 背景设置独立控制模糊、玻璃染色、场景缩放、恒星显示尺寸、背景帧率和辉光。原画质预设调整预算。显示尺寸只修改客户端观测快照，沿用恒星物理安全半径。 |

随需求提供的 SVG 用于核对边缘、层次和空间构图。星环形态和状态文本分别沿用设备几何与已有语言资源。项目使用真实连接状态点亮共鸣拓扑。控制器只同步整机运行阶段、采集联锁和当前可定位的异常，四环展示沿用共享环相位和各环已定义的运动规则。

## 验收入口

- Forge 隔离存档 `SHDT-TierRoundTrip` 使用 `src/test/kubejs/star_lifter_terminal_display_client.js` 从主控打开实际容器。
- SHDT 的 `StarLifterUI.SceneColor`、`StarLifterUI.GlassBlur`、`StarLifterUI.ScenePresent`、`StarLifterUI.GlassPanel` 与既有三维、布局阶段分别记时。附件量为渲染目标估算，进程专用显存另行采样。
- 原始日志、截图、JVM 报告和性能数据位于本地 `tmp/stellar-glass-qa`。

## Forge 验证与性能对照

- Forge 47.4.16、Minecraft 1.20.1、Java 21。隔离目录执行 `build --offline` 通过，JVM 登记 2,994 项，跳过 1 项，失败和错误均为 0。Rust 8 项通过，GTBSS 核对 5 套结构。三语文案检查覆盖 7,015 个语言键、40 份 UKN 资源和 93 页 GuideME，0 个错误。
- 隔离发行包 `gt_shanhai-4.9.5.Alpha.4.jar` 与实际加载副本的 SHA-256 均为 `70D70499B6C2F75AF50070205FCF94BACCB202CB5BB756BBA73FFC5310EE5BDE`。
- 实机复验总览、恒星工程、开采、共鸣、诊断、运行控制、画质、科技树和原生物品栏。GUI Scale 2／4 下保持同一容器，完成原生物品取放、结构复检、暂停与恢复回执、低／极致预设及模糊和背景动效的独立开关。修正后切换模糊的实机日志无 OpenGL 错误。
- 补测在隔离存档中更换实际主星光谱配置，等待真实主控同步，再截图。红矮星和蓝巨星均通过光谱 ID 回读与目视检查。还原原星体后由工作台进入知识中枢，等待阅读页进入可交互状态并截图。运行控制截图记录服务端暂停和恢复回执，测试主机受输入仓条件阻塞。
- 另以 1920×1080 实机采集页面及画质截图。SH 开发工具保存了设备级显卡遥测。FAT 在 Java 21 拒绝启动，在 Java 25 可启动该 Forge 实例，但不支持其参数文件和类路径模式的 CPU 热点导出。CPU 与帧时数据使用 SHDT 和 JFR。两种 JVM 的数据分别保存，性能表沿用 Java 21。 [辅助遥测](../tmp/stellar-glass-qa/fat-new/telemetry.csv) · [FAT 输出](../tmp/stellar-glass-qa/benchmark-new-run.log)

前后使用同一 RTX 4060 Laptop、隔离存档来源、1440×900、GUI Scale 2、关闭垂直同步和 30 FPS 上限。两段恒星页样本各选 10 秒并从头尾各去掉 0.5 秒。前版为已归档的全屏工作台，后版同时记录 JFR。1% Low 用整帧样本中最慢 1% 的平均帧时间折算。

| 指标 | 前版 | 当前 |
| --- | ---: | ---: |
| 帧数 | 269 | 268 |
| 平均 FPS | 29.78 | 29.69 |
| 1% Low FPS | 19.23 | 16.60 |
| 帧时间 P95／P99 | 36.53／39.76 ms | 35.95／41.08 ms |
| 超过 50 ms 的帧／最长帧 | 2／63.36 ms | 1／94.15 ms |
| 渲染主线程 CPU 平均 | 5.326 ms | 5.109 ms |
| 布局 CPU 平均 | 0.0149 ms | 0.0074 ms |
| 三维预览 GPU 平均 | 0.0822 ms | 0.6166 ms |
| 进程专用显存均值 | 782.71 MiB | 812.91 MiB |

新版场景颜色、共享模糊及场景合成的 GPU 均值分别为 0.8163、0.0159 和 0.0152 ms。场景颜色计时包含三维与星场提交。每个采到的恒星页帧提交 33 个玻璃面板，共用两次模糊绘制和两次模糊目标绑定。面板提交 CPU 均值 0.1810 ms，面板阶段使用 CPU 埋点。色彩与模糊附件合计上限约 5.33 MiB，三维 HDR、深度和采样附件另计。进程专用显存对照取 7／4 个样本。最长帧的时间窗口内未采到重叠的 JFR GC 暂停或渲染线程执行样本，原因待定位。短窗口显示平均帧率接近，尾部帧时与显存仍需长时复验。SHDT 报告中的帧间隔来自客户端渲染起点。

- [图像与实机日志](../tmp/stellar-glass-qa/final)
- [原始阶段对照](../tmp/stellar-glass-qa/comparison.json)
- [SHDT 渲染分析](../tmp/stellar-glass-qa/shdt-comparison.md)

## 游戏内截图

- [工程总览](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-overview-scale2.png) · [恒星工程](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-star-scale2.png) · [开采管理](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-extraction.png)
- [共鸣网络](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-resonance.png) · [结构诊断](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-diagnostic.png) · [运行控制](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-controls.png)
- [画质设置](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-settings.png) · [科技树](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-research.png) · [知识中枢](../tmp/stellar-glass-qa/spectra/screenshots/stellar-workbench-knowledge.png)
- [低画质](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-settings-low.png) · [极致画质](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-settings-ultra.png) · [关闭模糊](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-blur-off.png) · [GUI Scale 4 物品栏](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-inventory-scale4.png)
- [红矮星](../tmp/stellar-glass-qa/spectra/screenshots/stellar-workbench-spectrum-red-dwarf.png) · [蓝巨星](../tmp/stellar-glass-qa/spectra/screenshots/stellar-workbench-spectrum-blue-giant.png) · [暂停](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-work-paused.png) · [运行许可恢复](../tmp/stellar-glass-qa/final/screenshots/stellar-workbench-work-permitted.png) · [1920×1080](../tmp/stellar-glass-qa/benchmark-new/screenshots/stellar-workbench-star-scale2.png)

## 待验收范围

当前真机夹具缺少启动采集的输入，实测范围为等待条件、暂停、工作许可恢复、未绑定共鸣与结构复检回执。持续开采、过载、真故障与已绑定链路的画面需要具备相应条件的存档。完成了当前主页面和知识阅读的玻璃覆盖。科研详情的专用全屏工程剖面、部分培训控件仍使用原材质。逐项动态 SVG 路径、专服及显卡兼容情况列入[项目待办](../TODO.md#摘星者全屏终端磨砂玻璃)。
