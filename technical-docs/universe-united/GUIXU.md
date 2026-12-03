# 归墟工程计划 · PROJECT GUIXU

当前枢核默认进入[归墟工程工作台](guixu-workbench/README.md)。该专案记录共享材质、布局、原生容器边界与本次实机结果。

## 源码基线与机制映射

Forge 1.20.1 工作树在本次修改前通过 `compileJava compileKotlin`。现有正式名称为 Universe United Group、Universe United Heavy Industries 与 Imagination Technology Center。归墟工程沿用集团品牌清单中的视界研究标识，工程授权归空想技术中心。文明档案中独立登记的空想研究中心保留原有身份。

| 实现入口 | 机制与工程解释 |
| --- | --- |
| `GuixuHostGeometry`、`GuixuVisionCoreStructure` | 外环四方各四席，上下柱各四席，按结构扫描顺序映射到三域视界工业拓扑。 |
| `GuixuVisionCoreMachine`、`GuixuEngineLink`、`GuixuHyperdimensionalLinkModuleItem` | 同一控制域接收一台成型的纯原始终焉引擎。引擎可跨维度，目标加载后才重新核对。24＋16＝40，独立的奈亚拉托提普链接还可以增加一席，合计 41。远端卸载时保留绑定，之前的容量标志可能暂时保留。 |
| `PrimordialOmegaEngineMachine#moduleSlotBonus`、`GuixuRecipeMath` | 视界物质回收提供常驻 +5，物质槽独立叠加。空槽 ×6，满栈 17 级时基础 ×23。普通遏制加成后为 ×28，稳定矩阵有效时为 ×48。挂载和其他工艺倍率由各自路径计算。 |
| `PrimordialOmegaEngineModuleBase#getModuleLevel`、`ShanhaiExtraMountGate`、`ShanhaiHeatGate` | 专用复写槽要求 64 个同级物质模块，有效级别取本地与枢核较高者。三额外挂载向直装与接管端提供条件能力。洁净、低重力、维度、研究和温度按原规则判定，容器与线圈须满栈。 |
| `GuixuPowerBudget`、`GuixuEnergyHandler`、`GuixuVisionCoreRecipeLogic` | 能源仓供能，动力仓接收产能。基础批次规划应用可调耗时下限，遏制增益随后参与部分耗时路径，最终至少 1 tick。批次保持已选工艺。 |
| `GuixuContainmentField`、`GuixuContainmentBonus`、`GuixuPenroseContainmentModule` | 常规种子开启时空流体需求，供给累计使成本上升，短供冻结催化并每秒降低稳定度。补供可停止遏制中衰减，稳定度不会回升。进入失稳后继续衰减，产出吞噬率线性升高，须用坍缩器安全关闭。自然坍缩触发 60 秒锁定。超稳种子免流体且固定低档。 |
| `GuixuEventHorizonMatrix`、`GuixuAnnihilation` | 事件视界稳定矩阵是进阶实验。压力为零时额外并行 ×4、耗时 ×0.5、增产 +20，常规最高档 ×16 仍由普通遏制场定义。矩阵供给、压力与结构事故走独立规则。 |
| `PrimordialMyriadProliferationCore`、`GuixuVisionCoreMachine#getMyriadSelection` | 万象增产仲裁选择最高候选，同倍率优先本机，随后按稳定坐标键裁决。引擎占用冲突是独立状态。高阶模块限制由服务端配置提供。 |
| `GuixuKerrSingularityModule`、`GuixuStarLiftingModule`、`GuixuNyarlathotepLink` | 柯尔轨道模块根据宿主状态加工轨道坯件，归墟摘星模块沿用恒星采集配方与真实链接规则，奈亚拉托提普协议独立于引擎接管。 |
| `DShanhaiRecipeTypes`、`data/gt_shanhai/recipes` | `gtceu:guixu_matter_decompression` 负责解构和轨道材料再加工，`gtceu:guixu_energy_extraction` 定义能流转化工艺，`gtceu:guixu_paradigm_simplification` 定义复合工艺的替代生产路线。注册配方是实际输入、输出和条件的权威。 |
| `GuixuArStatus`、`HostFxGlassArText`、`HostFxGlassArInput` | 现有服务器快照包含模块位、状态、功率与 AR 遥测，保留其更新节奏；已存在三维世界渲染和原生结构预览。 |
| `GuideResources`、`KnowledgeAccess`、`GuideCompiler`、`EngineeringCatalog`、`BrandRegistry` | 复用 UKN 资源重载、索引、富文本和知识关系图，沿用工程目录与品牌名称。摘星者的付费研究保留当前进度规则。 |
| `EngineeringRecipeTheme`、`EngineeringRecipeScene`、`EngineeringRecipeCard`、`EngineeringRecipePass` | 沿用配方查看器的现有绘制接入点、共享 Shader 和输入命中范围。 |

## 正式档案与交互入口

- `engineering/catalog.json` 扩展 `archiveSchema: 1` 和 `archives`。每条档案登记工程编号、工程归属、设备 ID、生产方、授权方、知识文档、工程分类和图形引用。`EngineeringCatalog` 校验版本、唯一性和引用格式，保留既有产品目录接口。ITC-GX-000 至 003 对应主档案、视界枢核、遏制场和超维度链接。其余编号对应已有辅助设备。`UUHI-SGE-001` 和 `UUHI-SGE-002` 属既有配方界面分类，源目录的设备身份此前没有 ITC-GX 编号。
- `guide/documents/{en_us,zh_cn,zh_tw}/guixu*.md` 含六份档案、术语、事故及知识演进图。摘星者和原始终焉引擎档案能直接跳转。工程谱系和思维导图沿用 UKN 的导航、检索、富文本、注释与全屏控制。资源包和 KubeJS 可沿用既有 UKN 文档、组件和索引扩展接口。工程身份目录是发行资源，在线重载的是 UKN 正文、索引和图形。
- 游戏内可从设备长按已有知识键，或输入 `/ukn gt_shanhai:guixu`。在 JEI 配方布局中悬停会使用配方类型索引。EMI 上的原生 GT 配方通过同一索引接入。科技知识图表达继承和跨工程研究关系，摘星者的实际科研点数与进度由原系统管理。
- `GuixuArchiveReadouts` 从槽位几何、增产函数、物质等级表、遏制加成和坍缩常量提供数值。`GuixuTooltip` 按 Shift 展开参数，物品的寻址记录来自原有 NBT。`GuixuEngineeringTelemetry` 在现有 Jade 数据包中显示成型、工作状态、模块计数、复写、真实目标解析与授权、万象仲裁、遏制供给和倒计时。等待首次供给采样时有单独的状态显示。
- 从枢核正常菜单进入「归墟工程终端」。生产槽、复写槽和三个额外挂载格复用机器库存。现有模组管理及世界 AR 的定位与控制保留。终端增设本机、远端与回声位分区图、能流双仓预算、增产来源和知识入口。全屏图使用 UKN 的缩放、拖拽、选中和播放控制，图形由已同步的位掩码、状态码与服务端冲突状态驱动。关档案、图谱或全屏 SVG 的最后一帧通过客户端任务或 Tick 移除 Forge 层。
- `guide/shared/blueprints/guixu_*.svg` 包含工程标识、单色与紧凑标志、结构拓扑、遏制场、链接与三种工艺。`textures/gui/guixu_mark.png` 是 16×16 像素标记。深空黑、工业深蓝、遥测青、银、紫为主色，黄色和红色用于限制和风险。动态 SVG 仍由 `GuideResources` 缓存绘图场景，资源重载时释放已失效的路径。
- 三类专属配方通过现有共享 Shader 显示解压层、定向抽取或拓扑束合，沿用相同配方布局、槽位和输入路由。独立 SVG 同时用作配方身份和原有进度部件的工艺示意。已有 Kerr 与白洞模式可沿原控制切换。世界 AR 继续使用原宿主渲染器的快照和配置。
- `sounds/guixu/` 提供 11 个独立合成 Ogg 音色，终端启动、点击、链接、解除、遏制开关、升档、失稳、坍缩和两种运转声共用现有声音与音量接口。运转声随真实同步启停，按设备实例管理，距控制器 32 格内取样，淡出后停止，注销、换世界或区块卸载时释放。短提示和连续声分别使用 UI 和方块声道路由。

## 构建、回归与性能

- 发布产物为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`。Forge 47.4.16、Minecraft 1.20.1、JDK 21。`releaseJar` 与归墟、UKN 文档及配方动效定向测试通过，361 项测试，0 失败。补齐繁体设备正式名称后重新打包并检查压缩包内资源，SHA-256 为 `DF1E1885893858395401E7FFB3656AC0B186B7109F2331640BB5F1C77B218DB7`。[构建及测试日志](../../tmp/guixu-final-verification.log) · [资源打包日志](../../tmp/guixu-localization-package.log)
- 全量 `build` 的结构校验与 Rust 8 项测试通过，JVM 套件共 2,943 项，1 失败、1 跳过。失败位于 `StarLifterRingPassTest#tiltedRingPassesAStationaryListener` 第 45 行。该测试和星环判定路径属于摘星者音频，纳入独立待办。[全量构建日志](../../tmp/guixu-build-gpu.log)
- 共享工程配方 OpenGL 探针在 RTX 4060 Laptop 上运行。四个 1080p 场景各取 1,200 帧。旧归墟使用的 Kerr 分支在相同探针中充当对照。表中只计 Shader GPU 查询时长。[原始 GPU 结果](../../build/reports/engineering-recipe/gpu.csv)
- 隔离 Forge 单人世界通过游戏内 `/ukn` 打开六份档案，点击结构图进入全屏，读取九节点技术谱系。该轮在 2,560×1,601 帧缓冲、GUI Scale 2 下采集。档案客户端帧 P50／P95／P99 为 4.91／6.95／19.05 ms，档案渲染 CPU 为 1.78／2.05／2.18 ms。整帧为滚动样本 240 帧，CPU 为 512 帧。这组数据没有同场景旧版对应样本。[Forge 日志](../../tmp/guixu-engineering-qa/guixu-final-out.log) · [全屏结构图](../../tmp/guixu-engineering-qa/screenshots/guixu-fullscreen-topology.png)
- 在同一隔离世界右键成型的视界枢核，经原机器菜单点击归墟工程页签，验证命中区域、实际拓扑、五个库存槽和服务端读数进入界面。该夹具的枢核处于待机，本机和远端模块计数为零，产量 ×6、规划下限 20 刻、引擎未绑定。整合包进入世界的滚动样本包含 910.38 ms 的 P99 长尾，采样早于打开终端，不能据此估算终端渲染开销。测试客户端已保存并退出。[机器验收日志](../../tmp/guixu-engineering-qa/guixu-interaction-out.log) · [终端截图](../../tmp/guixu-engineering-qa/screenshots/guixu-terminal.png) · [Forge 回归夹具](../../src/test/kubejs/guixu_engineering_acceptance.js)

| 工艺图形 | GPU P50（ms） | GPU P95（ms） | GPU P99（ms） |
| --- | ---: | ---: | ---: |
| 旧归墟共用 Kerr | 0.173 | 0.776 | 0.886 |
| 视界物质解压 | 0.138 | 0.737 | 0.746 |
| 视界能流抽取 | 0.182 | 0.787 | 1.105 |
| 原初范式简化 | 0.141 | 0.746 | 0.999 |

编译及链接 193.598 ms，首次合成 0.866 ms。三种新场景都低于 1.2 ms GPU P99，能流抽取的 P99 比 Kerr 分支多 0.219 ms。整机帧率、1% Low、显存、MSPT 与长时运行趋势需使用同存档的 SHDT 采样确认。

## 兼容与余项

本轮沿用注册 ID、多方块模板、配方、进度字段、运行状态机、物质门控、万象仲裁与存档结构。新状态只在现有同步读取、Jade 负载或当前打开的菜单中传递。采用已有 `run` 夹具的世界副本进行单机测试，生产存档及发布渠道由原流程管理。

## 三维结构、远端定位与状态反馈

- UKN 枢核、彭罗斯遏制场及辅助设备档案可直接打开正式结构。三维页加载 GTLCore 的 `PatternPreviewWidget`，沿用材料栏、分层、旋转、缩放和原始方块状态。返回或重建窗口时释放原生场景缓存。档案保持 SVG 逻辑拓扑入口。
- 全屏拓扑可切换全部、本机、远端、已安装、运行中和受阻。筛选同时作用于显示、指针命中和下一个槽位。远端地址来自已接管引擎的服务端槽位顺序和实际朝向，包含维度、方块坐标及区块加载状态。点击「定位／复制」会把地址复制到剪贴板，同维度且客户端已加载时调用现有 Glodium 高亮。跨维度定位保留地址，不移动玩家或加载远端区块。
- 枢核日志记录结构、生产开关、运行模式、远端控制权、遏制状态和并行档位、供给变化、坍缩锁定及恢复。每台已加载枢核保留最近 32 条，使用已有 10 刻生产快照采样。日志计时为世界刻，持续倒数不重复记入。没有新增 NBT 字段。日志可直接打开遏制场事故处置条目。
- 声音在客户端 Tick 中根据实际遥测播放，设备离开视野仍可按距离衰减。新增终端就绪、远端寻址、控制权冲突、链接中断、供给短缺和恢复六种声音。已有建立、解除、初始化、停机、升档、失稳与坍缩反馈继续共用同一套设备实例和限频规则。终端独立音量只影响归墟。实际链接协议可能在一个采样周期内完成，因此声音仅提示观测到的阶段。

### 工程身份扩展

资源包可添加 `assets/<namespace>/engineering/archives/<id>.json`。格式为 `{"schemaVersion":1,"archive":{...}}`，内部字段沿用发行目录的 `Archive`。无配方时提供 `"recipes":[]`。档案正文必须可公开读取，SVG 必须能由 UKN 的同一次重载解析。非法资源、重复设备归属和重新分配已发行档案的设备或配方均保留发行版本。客户端只应用展示和索引扩展，服务端继续用发行目录写 Jade 遥测。

KubeJS 可在现有 `ClientEvents.highPriorityAssets` 中调用 `GuideDocuments.engineeringArchive(event, "命名空间:资源路径", archive)` 生成相同资源。移除扩展或资源包后重载，即可返回发行数据。

### 隔离验证与重现

- 专服沿用 Forge 47.4.16。测试副本从生产映射夹具复制两台成型枢核，将成型原始终焉引擎所在区域导入具有相同高度范围的 `kubejs:flat`。安装器最初下载 Minecraft 服务端 JAR 超时，复用本机缓存且 SHA-1 与 Forge 请求一致。服务端副本仅移出 Oculus 与 Just Enough Characters 两个客户端模组。
- 将 [服务端跨维度夹具](../../src/test/kubejs/guixu_multidimension_acceptance.js) 放入副本的 `kubejs/server_scripts`。其后从实例目录启动 Java，检查两端的 `config/gtceu.yaml` 与 `config/gtlcore.yaml`。服务端演练验证两枢核和一引擎成型、跨维度控制权、16 槽、第二枢核冲突、远端卸载、绑定地址保留以及重新加载恢复。已观察第一枢核连接后有 12 个模块。[专服日志](../../tmp/guixu-forge-server/logs/latest.log)
- 关服后从枢核所在的区域文件回读 NBT。原绑定字段保存了 `kubejs:flat` 和引擎的实际坐标，事件历史及音频诊断位没有写入存档。
- 专服 `spark tps` 在两个枢核和远端引擎加载后记录 10 秒窗口 2.4 ms 中位数与 3.9 ms P95，1 分钟窗口为 1.6 ms 与 3.2 ms。该读数代表本轮已加载的测试世界。
- 原摘星者声场定向用例仍假设Ⅰ级运行时结构静止。当前生产渲染的Ⅰ级已随生命周期旋转，因此修正声场测试的运行断言，保留待机静默及Ⅱ级通过断言。
- 独立客户端握手失败时，先查两端注册项开关以及 Java 进程实际工作目录。Forge 的 `--gameDir` 与旧版 GTLCore 的相对配置路径是不同入口。记录见[隔离实例配置问题](../../.learnings/ERRORS-guixu-dedicated-config-20261201.md)。
- 从专服连接的 GUI Scale 2 客户端验证真实的 UKN 三维场景、返回阅读器、机器页签、32 条上限的服务端日志通道以及远端地址同步。实机截图中的三维页标题和原生尺寸标签曾重叠，LDLib 音量按钮的百分号触发了文字格式错误。发布版将三维场景标题移至底部返回按钮旁，独立音量控件显示简短读数并通过原生 Tooltip 解释。[专服客户端日志](../../tmp/guixu-forge-client/qa-final.log)
- 最终 Gradle `build` 成功。JVM 2,944 项，2,943 通过、1 跳过。Rust 8 项通过，5 个结构包纳入逐格校验。发行包内核对了 17 个归墟 Ogg、六个新增声音的三语字幕，以及三语九份带三维入口的档案。发布包 SHA-256 为 `5C1B3CFE28E58C1765FD5D6D6E8E8940AE8ADF089CFB61908488C61F93902497`。[完整构建日志](../../tmp/guixu-final-footer-build.log)
- 新版隔离单人实际打开三维、选择远端首槽并复制 `kubejs:flat` 的真实地址、显示日志、切换独立音量，并往返引擎维度。游戏内资源重载约 29 秒，重载后验证 KubeJS 生成的工程档案身份仍可查询，GUI Scale 4 可再次打开正式 3D 模板。[完成日志](../../tmp/guixu-shdt-new/qa.log) · [远端筛选](../../tmp/guixu-shdt-new/screenshots/guixu-remote-filter.png) · [工程事件](../../tmp/guixu-shdt-new/screenshots/guixu-event-history.png)

### SHDT 前后版短时对照

两轮使用 Forge 47.4.16、Java 21、隔离 9 GiB 堆，同一存档和机位，帧缓冲 2,560×1,601，GUI Scale 2，光影包关闭。接管后等待 24 秒，并排除每个阶段开头一秒。最慢 1% 的帧启动间隔取均值，再换算为 FPS。性能实测包为 `4A191993967750DC20775645B313D13CE220C019A2778B65549CFED99ED3DFBB`。最终发行包另将三维标题移至底部，该排版改动通过完整构建。

| 场景 | 帧数，旧 → 新 | 帧启动间隔 P95，旧 → 新 | 1% Low，旧 → 新 | RenderTick CPU P95，旧 → 新 |
| --- | ---: | ---: | ---: | ---: |
| 枢核世界机位 | 1,014 → 239 | 31.29 → 36.59 ms | 28.19 → 16.87 FPS | 7.74 → 11.15 ms |
| UKN 结构档案 | 686 → 234 | 31.90 → 36.32 ms | 15.14 → 9.30 FPS | 13.85 → 19.13 ms |
| 归墟工程终端 | 617 → 330 | 35.23 → 36.20 ms | 26.14 → 27.12 FPS | 13.21 → 22.39 ms |
| 新增原生三维页 | 343 | 36.00 ms | 16.81 FPS | 18.72 ms |

新版运行含约 30 FPS 的节流，旧版混有较高帧率。UKN 阅读窗口的单次最大 GC 暂停为 183.90 → 216.02 ms，世界和终端取样窗口没有记录到 GC 暂停。数据记录了终端 P95 上移和两个场景的尾部下降，当前采样不足以确认整机无回退。专服读数、帧启动间隔和整帧 CPU 各按独立口径呈现。SHDT 此次采集不含驱动整帧 GPU、显存或长时负载。早先 5 GiB 诊断轮 JFR 在终端采样期间发现连续 497–529 ms GC 暂停，已采用等堆大小重测共同场景。[旧版数据](../../tmp/guixu-shdt-base/qa-stats.json) · [新版数据](../../tmp/guixu-shdt-new/qa-stats.json) · [GC 诊断](../../tmp/guixu-perf-after/guixu-runtime-dump.jfr)

额外的 30 FPS 和 NVIDIA 显存复测在旧版进入世界后停在集成服暂停状态，未进入取样窗口。该轮已关闭，显存日志不用于对照。[暂停记录](../../tmp/guixu-fixed-base/qa.log)
