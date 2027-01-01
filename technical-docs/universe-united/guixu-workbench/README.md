# 归墟工程工作台

新版四页布局、拓扑、序厅、构建与性能验收见[归墟·双视界](dual-horizon/README.md)。

归墟视界枢核从机器方块打开视界拓扑、实时遥测、组件槽与工程入口。左侧导航保留机器控制、模组管理和额外挂载。右侧容纳原有机器配置器。关联模块沿用同一外框、控件材质和物品栏。工程资料仍由知识中枢阅读器展示，纪念档案使用独立的紫色档案材质，沿用既有档案记录与音频控制。

- [工作台 SVG 布局线框](layout.svg)
- [十二种语义材质与控件状态 SVG](materials.svg)

## 实现与边界

| 文件或入口 | 改动 |
| --- | --- |
| `GuixuMaterials.kt` | 定义深空、钛黑、烟晶、槽位、控件、遥测、档案、浮层、异常和焦点的材质。调用 UUK 圆角、烟晶主题、动画轨道与 Tooltip 布局。高对比和降低动态沿用共享偏好。 |
| `GuixuWorkbench.kt`、`GuixuWidgetSkin.kt` | 复用 Fancy 页面生命周期和 LDLib 菜单，统一标题栏、导航、配置器区域与槽位。可用空间决定拓扑和遥测画幅。折叠只调整客户端位置与显示状态，玩家物品栏仍保留原来的原生槽位，持物或分配时锁定折叠。 |
| `GuixuVisionCoreMachine.java`、`PrimordialOmegaEngineModuleBase.java`、`GuixuControlPanels.java` | 核心打开时进入总览，旧机器控制仍可从导航打开。归墟目录下的模块使用同一外壳。模组定位继续读取已加载区块，并发送给当前服务端菜单玩家。 |
| `GuixuTerminal.kt`、`GuixuTerminalData.kt`、`GuixuTelemetryWidget.kt` | 拓扑沿用资产内的槽位与机器运行快照，增量更新详细遥测。遥测支持展开、滚动与返回时恢复视图。容量按服务端原值显示，额外挂载在实际成型状态下显示占用与上限。 |
| `GuideSvgScreen.kt`、`guixu_topology.svg` | 内嵌与全屏使用同一等比视图状态，支持拖动、指针锚点缩放、复位、筛选与节点高亮。连线高亮读取已安装槽位与实际可用的链接状态。全屏宽布局保留遥测栏。 |
| `GuixuMemorialScreen.kt`、`GuixuJournalScreen.kt`、`StellarEngineeringArchive.kt`、`ArchiveDesign.kt` | 将纪念档案、运行日志、归墟工程文件及全屏图谱接到共用材质。其他知识中枢文档沿用原有阅读样式。 |
| `ClientInit.java`、`ShanhaiUiClientConfig.java`、三语语言文件 | 注册归墟 Tooltip 样式并提供本地渲染档位。运行状态、组件名称和操作说明使用现有语言资源机制。 |
| `GuixuVisual.kt`、`guixu_environment.svg`、`guixu_compact.svg` | 通过 UKN 的 SVG 缓存加载环境与标题标识。背景的引力视界与星尘为环境插图，与实时工作状态独立。 |
| `GuixuWorkbenchTest.kt`、`GuixuFunctionsTest.java`、`src/test/kubejs/guixu_*_acceptance.js` | 覆盖共用几何、动画中断、原版服务端读取路径，并将旧实机夹具迁移到新的默认总览入口。 |

归墟的业务数据由 GTSH 提供。圆角路径、烟晶底色的主题覆盖、动作插值、模糊和 Tooltip 排版归 UUK。`BALANCED` 默认使用静态深空背景与控件反馈。`FULL` 增加节流的背景动效以及全页背景模糊。`PERFORMANCE` 使用静态底色与即时反馈。`LOW_MOTION` 保留静态背景并停用控件动效。所有档位均使用 Minecraft 字体与原生物品绘制。

菜单保持 Minecraft 与 LDLib 的槽位、转移和服务端校验。Fancy 页切换仍经由菜单消息在服务端执行。归墟遥测在同一菜单通道发送变化数据。拓扑定位继续使用现有有效地址及世界检查。归墟 UI 的新增展示未引入机器配方、授权标记或存档字段。

## 验证方法

- 用 Forge 1.20.1 的隔离存档和同一套模组，通过右键打开真实归墟视界枢核。测试设施只有控制器，画面上的结构未成型和读数缺失来自实际状态。
- 在同一机器界面切换 JEI、折叠和恢复物品栏，检查原生槽总数。从总览打开全屏拓扑、日志与档案。使用游戏 GUI Scale 设置重排同一容器。
- 自动检查拓扑等比缩放、指针锚点与复位、圆角命中和 UUK 动画中途反向。容器检查需要实际菜单及集成或独立服务端。
- 帧率采用客户端相同位置、分辨率与帧率上限的短时样本。显存采用 Windows GPU Process Memory 的进程专用和共享字节计数，包含游戏与整个模组实例的分配。

## 实机截图

| 场景 | 实际画面 |
| --- | --- |
| 普通窗口、JEI 开关 | [改造前](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/baseline.png) · [开启，物品栏展开](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/window-jei-on-inventory-full.png) · [关闭](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/window-jei-off.png) |
| 物品栏与窗口缩放 | [折叠物品栏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/inventory-compact.png) · [GUI Scale 3](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/gui-scale-3.png) · [GUI Scale 4](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/gui-scale-4.png) |
| 全屏图谱 | [宽布局与遥测](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/topology-fullscreen.png) · [紧凑布局](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/topology-fullscreen-compact.png) |
| 日志与模块 | [运行日志](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/journal.png) · [模组管理](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/module-management.png) · [彭罗斯遏制场终端](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/containment-module-terminal.png) · [纪念档案](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/memorial.png) |
| 成型设备 | [待机枢核与挂载占用](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/formed-core.png) · [成型枢核遥测详情](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench/screenshots/formed-telemetry-detail.png) |

## 构建验证

- Forge 47.4.16、JDK 21 和 SH-Better-UI 1.0.17 上执行 `test --tests '*Guixu*Test' reobfJar`，归墟专项 351 项通过。最新三语检查覆盖 9,823 个语言键，报告 0 错误。三个 KubeJS 夹具通过语法检查。
- 微调紧凑窗口边界后，整仓复构受到工作树中摘星者 `SkeletonOpeningScreen.kt` 的同时开发影响。紧凑布局及控件源码已单独用上次构建的开发映射类路径编译，并通过 Forge 重映射。实机复拍采用隔离测试包。最后补上的控件文字裁剪通过了独立编译。

## GUI Scale 与物品浏览器

- 实机核对了 GUI Scale 2、3、4。Scale 4 的逻辑视口为 360 × 250，收窄后工作台宽度从 357 降至 256，右侧 JEI 列可见，主要操作及物品栏可用。
- Scale 4 下整合包左下角的第三方快捷按钮仍可叠在导航栏空白边缘。当前 JEI 主列表按 LDLib 原生排除区域布局。全屏图谱在较宽视口保留右侧遥测栏，紧凑视口优先显示拓扑与操作。

## 容器交互与服务端同步

- 展开与折叠均保留 41 个原生槽位。集成服务端上通过原生容器动作验证数字键交换、拾取与光标同步、双槽均分、双击收集，以及持物时阻止折叠。
- 快速转移将 12 个泥土放入允许普通物品的额外挂载槽。原夹具错误地期待所有机器槽都拒绝普通物品。关服后从该机器的 `extraMountSlots.storage.Items` 中读到相同物品与数量，确认原来的槽位规则和服务端落盘均生效。
- 清理夹具后复跑，确认物质与复写槽保持过滤，泥土进入挂载槽，合法物质模块通过快速转移进入原生组件槽，客户端读到了服务端确认的 7 个物品。
- 从已有成型夹具打开枢核，读取待机、本机／远端／回声／工作中计数均为 0、容量 24、增产 ×6、三格挂载及实际能源仓功率。全屏、日志、纪念档案返回原机器菜单。

## 动画与输入验证

- 连续切换物品栏后恢复展开。持物时折叠请求保持原状态，原生菜单继续处理鼠标分配和拾取。
- 自动检查覆盖动画中途反向、低动态即时定位、圆角内外命中、拓扑等比缩放与指针锚点复位。

## 短时性能对照

两轮都从隔离测试客户端的真实枢核菜单采样，帧缓冲为 1440 × 900，GUI Scale 2，开启 JEI。每轮在打开菜单后约 5 秒内读取 20 次 Minecraft FPS 计数，GPU 内存为打开后的单次进程采样。两版源自测试前本地构建和工作台 Forge 构建，载入缓存与内容差异会影响读数。

| 观测量 | 改造前 | 工作台 |
| --- | ---: | ---: |
| FPS 样本中位数 | 37 | 29 |
| 专用 GPU 内存 | 574.6 MiB | 709.7 MiB |
| 共享 GPU 内存 | 57.1 MiB | 53.1 MiB |

这轮观测到 FPS 中位数下降、专用 GPU 内存增加约 135.1 MiB。采样包含整包客户端、世界与插件的工作，界面 GPU 耗时与长尾帧耗时需要单独量测。

## 已知限制

- 原机器配置器与第三方附加控件继续由原实现提供图标、输入字段及权限反馈。归墟外壳负责位置和表面材质。第三方自绘物品提示可能采用自己的边框。
- 当桌面空间很窄时，导航显示图标和悬停提示，遥测详情使用滚动区域。完整长名称仍可通过 Tooltip 读取。
- 成型多机联动、远端链路、回声链路、独立服务端、多语言实机排版及不同显卡下长期资源回收仍须在具备相应现场的环境中验收。
