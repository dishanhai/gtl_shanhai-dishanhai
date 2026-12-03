# 摘星者全屏终端空间工作台

## 实现与入口

在 Forge 1.20.1 打开摘星者主控，进入全屏工作台。全屏视图与主控窗口共用 LDLib 容器，设备操作沿用原同步命令和服务端回执。全屏场景直接使用生产渲染器绘制实时恒星、四环、材质和运行效果。

| 位置 | 改动 |
| --- | --- |
| `StellarWorkbenchLayout.kt` | 根据实际 GUI 坐标、页面最小宽度和局部控件尺寸计算安全区、状态栏、导航、中央区、检查器、操作坞和物品抽屉。宽屏检查器先让出超过最小宽度的部分，空间继续缩小时进入抽屉。绘制、裁剪、视口交互与命中共用计算结果。 |
| `StellarWorkbench.kt` | 页首按身份、状态和操作划分。运行 SVG 由主机状态驱动。工程服务集中到导航下方。操作坞按内容居中，宽度不足时保留图标和完整悬停标签。检查器按页显示独立卡片，可折叠和重新排序。结构诊断可拖动分隔边界，按 Esc 恢复拖动前的尺寸。 |
| `StellarWorkbenchScene.kt`、`StellarSceneGlass.java` | 场景覆盖全屏。继续使用一份颜色采样及两级共享模糊，前景独立绘制。工程模式降低背景曝光与视差。背景亮度、镜头缩放、恒星尺寸、星环构图和动效参数实时应用。 |
| `StellarWorkbenchResources.kt` | 开采网格优先分配空间给产出。无投入记录时，产出占用完整资源区。窄幅布局中，投入收为上方的有限滚动区。两组列表均沿用可见行绘制、配方交互、物品和流体过滤。 |
| `StellarResearchWorkspace.kt` | 从专业模式进入科技树时收起分支导航，优先显示科研画布。保留节点检查器、搜索、分支入口、小地图以及已有的画布手势。 |
| `ShanhaiUiClientConfig.java`、游戏语言文件 | 保存工作台模式、导航密度、检查器偏好宽度、各页检查器的隐藏状态和模块的顺序与折叠状态。物品栏固定状态沿用现有配置，设置页可恢复默认。新增设置与模式标签在简中、繁中及英文资源同步维护。 |

顶部布局按钮按「标准、专业、沉浸、标准」循环。观测工具栏的一键沉浸可用 Esc 恢复上一个模式。标准模式优先显示完整工程导航。专业模式默认使用图标导航。沉浸观测保留观测工具、暂停或恢复开采、物品抽屉和退出。观测页的物品抽屉覆盖工作区，开采和绑定页面在高度允许时为抽屉预留空间。

## 布局与材质参数

- GUI 宽度达到 430 时安全边距为 10、区块间隔为 8。更窄视口使用 5 单位边距与间隔。GUI 宽度达到 525 时导航可以按实际语言文本展开。顶部标准状态栏按宽窄使用 37 或 46 GUI 单位。
- 标准观测内容区最小宽度为 264，开采、设置和星源网络为 298，结构诊断为 206。检查器首选宽度随窗口变化，集成检查器至少 132。保存的偏好宽度随当前工作区约束重新计算。
- 布局变化沿用 UUK 弹簧动画。导航宽度、检查器宽度、侧栏开合、选中条及抽屉高度用同帧采样值。操作切换使用已有状态反馈，模型相机平滑追随当前工作区。
- 清透、磨砂、高密度、物品栏、模态玻璃默认染色系数分别为 0.32、0.60、0.77、0.81、0.88，基础模糊半径分别为 2.4、7、12、12、16。共用纹理使用场景四分之一与八分之一边长。全局玻璃染色和物品栏玻璃染色分别可调。
- 背景亮度范围为 30–125%，镜头缩放为 75–150%，恒星显示尺寸为 55–100%。星环构图和背景动画强度为 0–100%。滑块拖动可预览，松开保存，Esc 取消。恒星视觉尺寸只作用于客户端观测快照。
- 共鸣拓扑提供横向和纵向布局。连接线复用游戏 SVG 绘制路径，以实际绑定状态点亮，选中节点强调相邻链路。结构异常的现场位置取自控制器同步快照。已有结构检查只提供当前定位结果。

## 验收口径

相关布局单元测试覆盖宽屏、窄屏、低高度、偏好宽度约束、侧栏留白和物品抽屉占位。Forge 验收通过 `src/test/kubejs/star_lifter_terminal_display_client.js` 操作隔离存档中的真实主控。

性能使用 SHDT 的 `FrameStartInterval`、`StarLifterUI.WorkbenchLayout`、`SceneColor`、`GlassBlur`、`ScenePresent` 和 `GlassPanel` 记录。进程专用显存来自 Windows GPU 进程计数器。场景附件指标从实际帧缓冲尺寸估算，统计口径与进程显存不同。

### Forge 验收结果

- 发行构建和布局、科研、生产 SVG 加载相关的 32 项单元测试通过。文案检查覆盖 7,032 个语言键、40 项知识中枢资源和 93 页 GuideME 内容，报告 0 个错误。
- Forge 在隔离存档中通过 88 条现场断言，输出 32 张 1920×1080 的游戏截图。覆盖真实主控打开、GUI Scale 2／4、分隔条拖动和取消、检查器模块折叠、共鸣布局切换、设置搜索、模糊开关、原生槽位取放、普通窗口返回、科研及知识库、暂停与恢复回执。
- 连续五次从全屏回到设备窗口，再次进入全屏。每次退出后，场景颜色与两级模糊目标的颜色纹理均已释放。本项观察的是显式资源生命周期。长时设备级显存趋势单列待验。
- 实机截图显示窄抽屉覆盖局部检查器。开采和绑定页面在空间足够时采用占位布局。测试存档处于等待条件、共鸣未绑定状态。 [现场日志](../tmp/stellar-spatial-qa/delivery/stdout.log)

### 全屏截图

| 页面 | 标准工作台 | 专业工作台 | 沉浸观测 |
| --- | --- | --- | --- |
| 工程总览 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-overview-scale2.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-overview.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-immersive-overview.png) |
| 恒星工程 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-star-scale2.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-star.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-immersive-star.png) |
| 开采管理 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-extraction.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-extraction.png) | — |
| 共鸣网络 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-resonance.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-link.png) | — |
| 结构诊断 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-diagnostic.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-diagnostic.png) | — |
| 运行控制 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-controls.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-power.png) | — |
| 画质与终端 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-settings.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-render.png) | — |
| 星源网络 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-stellar-network.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-network.png) | — |
| 科技树 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-research.png) | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-professional-research.png) | — |
| 结构认证 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-certification.png) | — | — |
| 入职引导 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-orientation.png) | — | — |
| 工程知识库 | [查看](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-knowledge.png) | — | — |

补充画面包括[GUI Scale 4 原生物品栏](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-inventory-scale4.png)、[普通设备窗口](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-window.png)、[关闭背景模糊](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-blur-off.png)、[红矮星实机同步](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-spectrum-red-dwarf.png)和[蓝巨星实机同步](../tmp/stellar-spatial-qa/delivery/screenshots/stellar-workbench-spectrum-blue-giant.png)。

### 恒星工程页性能对照

两轮分别启动此前的玻璃终端发行包与本次发行包。使用同一台 i9-14900HX、RTX 4060 Laptop，Forge 47.4.16、Java 21、同一隔离存档起点、1920×1080、GUI Scale 2、30 FPS 限帧并关闭垂直同步。进入恒星工程页后记录 10 秒，从头尾各去除 0.5 秒。对照以整包装载为单位。

| 指标 | 改动前 | 改动后 |
| --- | ---: | ---: |
| 帧样本数 | 266 | 268 |
| 平均 FPS | 29.55 | 29.74 |
| P95 帧间隔 | 36.56 ms | 36.05 ms |
| P99 帧间隔 | 59.83 ms | 50.09 ms |
| 最长帧间隔 | 69.20 ms | 63.50 ms |
| 超过 50 ms 的帧 | 4 | 3 |
| 渲染线程阶段 CPU 时间均值 | 5.96 ms | 7.55 ms |
| 工作台布局 CPU 时间均值 | 0.009 ms | 0.041 ms |
| 场景颜色 GPU 时间均值 | 1.67 ms | 2.61 ms |
| 共享模糊 GPU 时间均值 | 0.114 ms | 0.030 ms |
| 每采样帧玻璃绘制 | 33 | 44 |
| 进程专用显存均值 | 954.73 MiB | 971.09 MiB |
| 进程 CPU 使用率均值，单逻辑核为 100% | 335.4% | 90.1% |

两轮的场景颜色与两级模糊附件合计约 8.53 MiB。每帧共享模糊均为两次绘制，显存与进程 CPU 各取 9 个样本。进程 CPU 包含集成服及整个模组包的活动。该短样本中尾部帧间隔收窄，场景 GPU、渲染线程及进程专用显存开销有所增加。无帧率上限的吞吐、长时尾部与设备显存变化需要额外采样。 [指标 JSON](../tmp/stellar-spatial-qa/comparison.json) · [基线 SHDT](../tmp/stellar-spatial-qa/baseline-paired/frame-profile.csv.stages.csv) · [最终 SHDT](../tmp/stellar-spatial-qa/delivery/frame-profile.csv.stages.csv)

## 当前已知边界

- 现场夹具提供真实主机、恒星及四环。其生产输入不足，真实持续开采、逐环过载和已绑定共鸣路径需要另一个现场存档。
- 单台主机当前结构同步只提供一项可定位异常。可以从检查器定位该坐标。多故障逐项选择依赖扩展服务端诊断快照。
- 长时设备级显存回收、物理全屏切换、物理 4K、超宽屏、三语实机版式、原生 Shift 点击和拖拽分配仍需验证。
- 共鸣节点可在预设的横向、纵向布局间切换。节点自由排布、面板重排的完整几何过渡、光学物品 Tooltip 和部分科研阅读子页材质仍待补齐。 [项目待办](../TODO.md#摘星者恒星工程全屏工作台)
