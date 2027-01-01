# 寰宇联合集团动态工程 Tooltip

## 实现

Forge 1.20.1 从物品 Tooltip 事件、JEI 虚拟目录格、Jade 方块组件和归墟挂载终端进入。SH-Better-UI 1.0.18 的 UUK TooltipSurface 提供通用面板和避让。原生 ClientTooltipComponent 保留 Minecraft 字形、富文本样式和第三方图片行。系列视图使用 TooltipTypes、TooltipLifecycle 和 UUK 的高对比、减少动效与低性能偏好。摘星者继续使用已有四重星环档案及翻页交互。

| 位置 | 变更 |
| --- | --- |
| SeriesTooltipCatalog | 复用 JEI 工程目录的注册归属和配色，选择 T0–T3 及轻量代理。归墟按设备选择黑洞、克尔、白洞或双视界。 |
| SeriesTooltips | 在原生组件中放置品牌、系列、设备图形和工程详情。按字体、语言、宽度和内容缓存页眉排版。 |
| SeriesTooltipMotion | 复用 UUK 进入、反向及离开时间线。同系列交替悬停共享时相，松开按键时反向收回详情边缘装饰。 |
| SeriesTooltipArt | 资源重载时转换 SVG 轮廓并准备共享网格。使用原生 GUI 绘制批次、局部裁剪和分层投影。 |
| SeriesGridSource 和 SeriesOverlay | 从 JEI 当前可见原料生成分类计数。保留原生查询、精确匹配、聚合状态和目录操作。 |
| ChaosOrbitalProvider | 按同步快照显示控制器认证、运行、结算和故障。局部模块匹配结构坐标与活动掩码。 |
| EngineeringSeriesJadeProvider | 另外三个系列接入 Jade。摘星者和归墟沿用既有实时提供器，以太相使用已有配方运转及最近结算读数。 |
| GuixuMountPage | 工程挂载信息、异常及比较值使用归墟主题。 |
| SeriesTooltipOptions 和 SeriesTooltipInput | 提供独立外观配置及两项通用工程详情的 Minecraft 按键绑定。 |

## 文字与数据

- 制造归属沿用「由寰宇联合重工出品」。集团标识读取品牌注册表。混沌演算显示空想技术中心，以太相使用现有工程名称和装配说明。以太相正式研发机构待档案确认。
- 静态物品数据来自原有提示及注册目录。展开时显示实际注册号、设备分类和关联系列。摘星者档案另有设备型号、规格及能力说明。
- Jade 控制器使用服务器确认的结构认证及累计完成量。可用演算群、戴森节点、球壳和捕获装置取快照掩码位数。戴森输送、消耗及样本吞吐沿用服务器记录单位。
- 演算群、抽取器、戴森节点／球壳和捕获通路各自使用局部掩码。缺少快照、认证或局部指标时显示数据不可用。场站级数值明确标为全域读数。客户端继续使用已有同步协议与频率。
- 三语新增工程详情、归属、分类计数、Jade 读数和外观配置。故障原文及动态参数由原提供器传入。

## 使用与性能

模组配置页「工程系列 Tooltip」提供关闭、静态、轻量、完整、三维投影和自适应。默认是轻量。三维投影为简化轮廓提供分层和倾斜，与平面代理共用 GUI 绘制批次。按住 Shift、Ctrl 查看通用工程详情和结构归属，可在 Minecraft 控制选项重绑。摘星者档案沿用专用翻页绑定。

SHDT 分别记录 Tooltip.Layout、Tooltip.Text、Tooltip.Vector、Tooltip.Effects 和 Tooltip.Composition。Tooltip.Vector 含绘制顶点统计及采样 GPU 时间。热重载后从新的矢量资源重建几何缓存。所有系列代理使用局部坐标和原生批次。

[可编辑 SVG、矢量图集和布局源](../../design/tooltip/README.md)

## 构建与复验

开发工作树基线为 2381f5772b8ac1f406366d01052bf8c823758fc2。原版对照用 Forge 4.9.6.Alpha.1，SHA-256 为 8017a6ceb6d88d33a0a8a3bc81a97c087c9f345cd13a517b1ada66eb90ccf0ae。原版与候选使用同套隔离 Forge 47.4.16 客户端、简体中文和同一存档副本。基线悬停进入背包矩阵及 JEI 混沌演算占位符，实际 GUI Scale 为 2。保存原版[矩阵](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/baseline-matrix.png)和[系列格](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/baseline-jei-chaos.png)。

背包、JEI、GUI Scale 与录像使用 SHA-256 为 1ecada45c55357318603c258fa74b153242e667a17688c045e24fde7b62a7cd5 的候选。后续 Jade 裁剪修正的 Forge 包 SHA-256 为 c89cb60d84c45a1eba02d25e281397c14b4de68a09b075127cc6826f6a456be2。从共享工作树重建时带有并行更新的其他项目内容，两次实测分别绑定当时加载的 JAR。

正式包包含 39 个运行时 SVG。Forge releaseJar、独立 verifyModJar、9 项定向测试均通过。文案扫描覆盖 9,642 个语言键、106 个 UKN 资源和 93 个 GuideME 页面，零错误。

隔离实例实际加载的 SHBUI Forge 1.0.18 SHA-256 为 eb59c9a9fc27df494b4d22b5677f44c6b08ac0aaed7725d61aa0b6c4921376d9，SHCLIB Forge 0.4.1 为 12c3d8307ef24415943fe02d561b3dcbb533d4f0b407c6f035d9e26a5dc04871。

运行夹具位于 [库存和 JEI](../../src/test/kubejs/series_tooltip_acceptance.js)、[Jade 客户端](../../src/test/kubejs/series_tooltip_jade_client.js)和[Jade 集成服务器](../../src/test/kubejs/series_tooltip_jade_server.js)。Jade 夹具会在副本内建设独立场地、提交真实样本、改变隔离实例供能并移除测试抽取器。

## 背包、JEI 与 SHDT

- Forge 实机使用 1,440 × 900 画面。四系列占位符的分类数量总和分别为 14、9、9、28。绘制经过 32 次连续的系列悬停切换。展开混沌演算目录后悬停主控制中枢，名称、设备描述、搜索别名及归属均保留。[四系列对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/series-jei.png) · [展开的控制中枢](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/jei-expanded-device.png) · [原始记录](verification/series-tooltip-20261205/inventory-jei.txt)
- 矩阵在 GUI Scale 2、4 比对。关闭系列特效后，同一物品仍显示名称、用途、制造归属、分类及操作提示。铁锭沿用原生 Tooltip。[缩放和静态对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/details-and-scaling.png) · [普通铁锭](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/iron_ingot.png)
- 逐项核对悬停的混沌演算注册 ID。两次同包运行取得 28 个设备画面。补采录制捕获 150 个真实游戏帧，编码为约 6.5 秒的 1,440 × 900 MP4，包含进入、同系列和跨系列切换、Shift + Ctrl 详情、退出与 JEI 展开。[28 项设备图集](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/chaos-devices.png) · [T0 至 T3 对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/effect-levels.png) · [实机录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/tooltip-interactions.mp4) · [详情截图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/matrix-engineering.png)
- 矢量代理 SHDT 记录 736 个样本，CPU 中位数／P95 为 0.019／0.036 ms，GPU 为 0.001／0.002 ms。UUK 面板合成 CPU 中位数／P95 为 0.219／0.593 ms。采样来自一轮短时背包、目录和悬停测试。文字独立阶段采样系列页眉，原生正文包含在合成阶段。[各阶段统计](verification/series-tooltip-20261205/shdt-summary.md) · [SHDT 原始阶段数据](verification/series-tooltip-20261205/shdt-tooltip-stages.csv)
- JEI 快速悬停窗口共 3.296 秒。合成采到 95 个样本，CPU 中位数／P95 为 0.152／0.252 ms。矢量阶段单次最多一批，整轮最高为 1,808 个顶点。

## Jade 实时状态

最后一次 Forge 复验在测试场地补回抽取器，用原生结构认证重新接入站点。捕获口在生存模式下消耗 16 个真实样本。控制器正常调度时显示 25% 负载。提高分支需求时到达 100% 负载。降低每轴供能后进入保护，移除正 X 抽取器后进入结构故障。可在五种截图中看到各状态的局部代理、标识和结算读数。故障提示定位到 5438、128、4096 的抽取器。复验客户端正常保存并退出。

[休眠、稳定、极限、保护、故障实机对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/jade-states.png) · [服务端与客户端同步记录](verification/series-tooltip-20261205/jade-live.txt)

## 后续验收

- 混沌演算的局部模块已经使用真实活动掩码。独立设备的负载百分数、边界稳定度与逐段物质吞吐目前没有各自的同步读数。需要在对应业务链路补充权威遥测后再扩展 Jade。
- 需要补齐归墟挂载终端的操作提示与异常现场复验，以及其他系列终端的逐页接入和检验。
- 需要补验不同语言实际游戏画面、专服重连、极窄窗口、跨屏高 DPI、EMI 与长时 GPU 资源使用。工程详情和结构归属目前是原生 Tooltip 的即时增量文字与分类关系。可交互的大型拓扑和长期固定详情仍待验证与补齐。
