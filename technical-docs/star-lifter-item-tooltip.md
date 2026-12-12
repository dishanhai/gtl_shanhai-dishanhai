# 摘星者物品工程终端

物品提示由 Forge `RenderTooltipEvent` 接入背包、创造物品栏、JEI 物品列表与配方界面。注册 ID 决定 Profile，组件等级读取实际的 `BlockStateTag.stellar_tier`。工程编号和版次来自既有的寰宇联合重工目录。英文品牌沿用 Universal United Heavy Industries。

## Profile

注册命名空间统一为 `gt_shanhai`。版次均为 `R01`。最终构建内的模板共 114,392 个单元，尺寸为 180 × 145 × 178，四重星环与 6 个接口位置来自当前结构和几何配置。

| 注册路径 | 工程编号 | 模板位／数量 | 工程职能 | 预览及动效 | 强调色 |
|---|---|---|---|---|---|
| `star_lifter` | UUHI-STC-001 | `~`／1 | 文明奇迹主控 | 暖金恒星、四道倾斜星环及沿轨光点 | `#FFD080` |
| `star_lifter_terminal` | UUHI-STC-002 | `J`／40 | 服务节点机壳，计算瓶颈 | 控制电路及顺序信号 | `#9AB1FF` |
| `star_lifter_interface` | UUHI-STC-003 | `K`／6 | 可替换的外部接口，承担网络角色 | 两条反向数据通路 | `#83C9FF` |
| `star_lifter_manifold` | UUHI-STC-004 | `L`／50 | 星质汇流，提供并行预算 | 分支汇流与信号交织 | `#80DFBF` |
| `star_lifter_inner_latch` | UUHI-STC-005 | `M`／52 | 固定锁扣，承担稳定角色 | 双锁爪定位 | `#DD9EC0` |
| `star_lifter_beam` | UUHI-STC-006 | `B/b`／52,670 | 轨道承力弦梁 | 横截面和多层定位 | `#B2A4DB` |
| `star_lifter_armor` | UUHI-STC-007 | `C/c`／21,685 | 外甲防护 | 夹层外甲和机械限位 | `#AE96C0` |
| `star_lifter_ceramic` | UUHI-STC-008 | `D/d`／1,960 | 隔热屏蔽 | 多层陶瓷截面及防护标记 | `#BAC9EC` |
| `star_lifter_socket` | UUHI-STC-009 | `E/e`／10,816 | 能源接合，影响能耗系数 | 电源触点向核心汇聚 | `#F8AC67` |
| `star_lifter_conduit` | UUHI-STC-010 | `F/f`／9,482 | 输运瓶颈 | 斜向导管与流向追踪 | `#6ED8DE` |
| `star_lifter_magnet` | UUHI-STC-011 | `G/g`／948 | 磁约束，承担稳定角色 | 双磁极和场线展开 | `#D6A2FB` |
| `star_lifter_extractor` | UUHI-STC-012 | `H/h`／192 | 恒星采集，影响采集瓶颈与科研产出 | 漏斗剖面及采集汇聚 | `#FDB47D` |
| `star_lifter_stellar` | UUHI-STC-013 | `I`／16,490 | 恒星捕获表面 | 径向分层与外缘约束 | `#F6D194` |

预留接口可以保留原位，也可以安装能源输入仓、物品输入或输出总线，以及流体输入或输出仓。系列目录没有专属储存仓产品。接口图和档案以实际兼容能力及模板位置为准。

## 画面与时间

- 深空 Shader 在 Forge 注册着色器事件编译。暗蓝和暗紫底色、解析星尘、浅层星云、图标附近照明与指针视差在一个原生尺寸批次里完成。正文区域的光照自上而下衰减。
- 双线机械边框、工程刻度、局部能量、预览和数据标签共用图集批次。组件矢量源位于 `textures/gui/star_lifter/components.svg`，资源重载时使用 JSVG 抗锯齿生成 384 px 图格。主机恢复首版的日冕与星环图层，沿用工程几何的半径和倾角参数，并在页眉只绘制一次。品牌从既有工程徽标 SVG 生成。文字最后走 Minecraft 字体批次。
- 初次启动默认 310 ms，`starLifter.tooltipBootMs` 可设 280–340。背景与位置约 0–60 ms 归位，边框在约 30–150 ms 铺开，品牌和组件在约 60–230 ms 建立，数据标记在约 95–245 ms 展开。主要文字随面板显现即可开始阅读。
- 页切换 145 ms，组件换入 175 ms，离开 105 ms。图形交叉淡化，文字随当前权重较高的页面切换，避免重叠字形。退出后的同屏短悬停在 850 ms 窗口内快速恢复。页码独立于堆叠数量和无关 NBT，重入使用当前轨道采样。Shift 优先于 Ctrl，PgUp 和 PgDn 翻页，Shift 加滚轮继续在工程页翻页。
- `starLifter.motionQuality` 四档对应 FULL、STANDARD、MINIMAL、REDUCED。主机的原版 SVG 预览在标准与完整动效下分别绘制一组与三组沿轨光点，简化与减少动效使用静态预览。REDUCED 立即更新页面。UUK 的低性能及减少动效偏好参与选档。
- UUK 排版结果按字体、语言、可用尺寸、Profile、等级和归属行缓存。大窗口的页面高度上限为 356 GUI 单位。页面均提前分页，同一物品切换模式时共享排版。闲帧逐个预热默认等级。混沌演算工作台不预热摘星者提示，工作台内的尺寸变化不重置背包预热进度。返回背包时按实际尺寸继续或重新预热；资源重载仍会清空缓存。真实悬停不等待预热。Shader 和图集随资源重载准备，悬浮渲染路径只提交几何和文字。

## 工程数据

结构尺寸、单元数量、接口数量和实际配方类型沿用注册、模板及配方类型。科技页读取随模组发布的 `data/gt_shanhai/star_lifter/evolution.json`，通过服务端同一规则解析器构建参考规格。它涵盖阶段结构覆盖率、阶段上限、科技前置、基础研究点、储量分层和等级参数，并标明数据来源。远程数据包覆盖与玩家当前阶段由机内终端查询。

并行上限及结构容量使用整数格式，科技点使用 `BigInteger`。Ω 阶段可显示精确的 9,223,372,036,854,775,807。结构角色参数是计算输入，真实并行还取决于整机其他瓶颈、协同、科技、阶段及可开采储量。

## 兼容路径

受支持的绘制入口需要通过 Forge Tooltip 事件提供实际 `ItemStack`。开发高级提示、重命名物品、第三方自定义组件以及过小视口使用原生完整内容，从而保留宿主提供的文字、图片与额外行为。

整合包默认追加 GT-shanhai 归属，还可能同时显示 JEI 已注册的模组名称。工程版保留归属语义，按品牌排版，并允许 JEI 的模组名称行经过专用渲染分支。开发高级提示保留完整注册 ID、NBT 等原生字段。

创造搜索附加的分类名和 JEI 附加的作者、数量、ME 网络库存、配方 ID 等文本按原顺序与样式绘制在档案页脚。Forge 提供的文本在可用宽度内换行，正文分页会为页脚的实际高度留出空间。库存和数量更新后，行数相同时复用现有档案排版。

## 维护入口

- Forge 事件、输入、缓存和生命周期见 [StarLifterTooltip.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterTooltip.java)。
- Profile 表和分页见 [StarLifterTooltipProfile.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterTooltipProfile.java) 与 [StarLifterDossier.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterDossier.java)。
- 渲染、蓝图和 Shader 见 [StarLifterDossierArt.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterDossierArt.java)、[components.svg](../src/main/resources/assets/gt_shanhai/textures/gui/star_lifter/components.svg) 与 [star_lifter_tooltip.fsh](../src/main/resources/assets/gt_shanhai/shaders/core/star_lifter_tooltip.fsh)。
- 工程数据入口见 [StarLifterItemSpecifications.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterItemSpecifications.java)。

## 实机性能

在 Windows、Java 21、Forge 47.4.16、JEI 15.49.0.200、RTX 4060 Laptop GPU 上，于 2560 × 1601、GUI Scale 2 的同一存档副本运行测试。旧版以整合包原 Tooltip 显示，标准档新版使用工程面板。新旧各一次采样。第一次悬停的窗口约 650 ms，随后同物品驻留约 10 秒，再按约 100 ms 的间隔在系列物品之间切换。低性能档在同一设备后段测量。1% Low 和 0.1% Low 分别由 P99 和 P99.9 的最近秩帧间隔折算。

| 场景 | 帧数 | 平均 FPS | P95 帧间隔 | P99 帧间隔 | 1% Low | 0.1% Low | 最差帧间隔 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 首悬停旧版 → 新版 | 91 → 86 | 141.61 → 120.91 | 9.33 → 11.12 ms | 49.44 → 38.33 ms | 20.23 → 26.09 | 20.23 → 26.09 | 49.44 → 38.33 ms |
| 常驻旧版 → 新版 | 1,946 → 2,053 | 194.56 → 205.03 | 8.43 → 7.29 ms | 12.03 → 10.21 ms | 83.15 → 97.91 | 23.10 → 26.25 | 90.36 → 86.69 ms |
| 快速切换旧版 → 新版 | 3,107 → 3,411 | 245.72 → 274.10 | 5.80 → 4.97 ms | 7.20 → 5.95 ms | 138.98 → 168.02 | 74.59 → 27.35 | 84.97 → 85.95 ms |
| 新版低性能档 | 3,835 | 401.95 | 3.59 ms | 4.53 ms | 220.70 | 181.40 | 25.66 ms |

| 新版工程面板阶段 | CPU 平均／P95／最大 | GPU 平均／P95 | 统计绘制／帧 | 渲染线程平均分配／帧 |
|---|---:|---:|---:|---:|
| 首悬停 | 0.355／0.566／0.698 ms | 0.059／0.024 ms | 2 | 697,673 B |
| 常驻 | 0.170／0.303／0.827 ms | 0.020／0.021 ms | 2 | 692,674 B |
| 快速切换 | 0.107／0.161／1.171 ms | 0.020／0.020 ms | 2 | 572,042 B |
| JEI 配方槽 | 0.195／0.321／0.361 ms | 0.023／0.028 ms | 2 | 807,230 B |
| 低性能档 | 0.105／0.157／0.352 ms | 0.024／0.018 ms | 2 | 435,131 B |

CPU/GPU 时间为 SHDT 工程面板阶段。两次绘制包括背景和图集，Minecraft 字体批次另外提交。采样帧的 Tooltip FBO 绑定为零。内存列是整个渲染线程的分配总量，包含宿主界面及世界。快速切换采到 30 次缓存查找，30 次命中。静止帧直接沿用当前排版。配方槽早期实现曾采到 23.19 ms 的独立布局构建，改为共享正文分页后，最终版在该场景采到一次命中，83 次提交的最大 CPU 时间降至 0.361 ms。着色器在 Forge 资源重载中完成编译，实机背景显示了星尘和局部光照。首悬停阶段的 21 条 GPU 样本全部返回结果。旧版走宿主提示，缺少对应的专用阶段计数。

常驻和快速切换的 P99 分别从 12.03、7.20 ms 降至 10.21、5.95 ms。快速切换的最差帧从 84.97 ms 升至 85.95 ms，0.1% Low 从 74.59 降至 27.35 FPS。冷悬停靠近世界加载完成，样本不足以稳定估计 0.1% Low。性能尾部验收仍需同机交替复测和物理低性能设备。

## 兼容性实测

| 场景 | 观察结果 |
|---|---|
| 生存背包 | 13 个 Profile 的默认、Shift 和 Ctrl 页面共 39 张原始截图。工程页 PgDn、PgUp、Shift 滚轮及科技页 PgDn 均通过 Forge 输入夹具处理。|
| 创造物品搜索 | 摘星者装甲的默认页和 Ctrl 档案保留蓝色创造分类名。启用高级提示后显示原生注册 ID。 [创造搜索截图](../tmp/star-lifter-tooltip-qa/creative-jei-regression/creative-search-detail.png) |
| JEI 物品列表 | JEI 15.49.0.200 筛选后悬停承力梁。实际画面显示专用蓝图、工程编号和归属。 |
| JEI 配方产物 | 装配线配方的摘星者产物在默认页保留数量，Shift 页同时显示工程规格及真实配方 ID。 |
| JEI 附加库存 | 使用隔离实例向 GTLCore 客户端库存缓存提供 `0`。物品列表和输运导管配方产物槽显示档案和库存，配方产物槽同时保留数量。主控产物的 Shift 页同时显示数量、配方 ID 和库存。 [物品列表截图](../tmp/star-lifter-tooltip-qa/creative-jei-regression/stock-evidence/jei-list-detail.png) · [配方槽截图](../tmp/star-lifter-tooltip-qa/creative-jei-regression/stock-evidence/jei-recipe-detail.png) |
| GUI Scale 4 | 640 × 401 GUI 视口，减少动效档。位于左侧的分页面板保留可读正文，JEI 列表和搜索栏与面板错开。 |
| 原生高级提示 | 启用高级提示后，实际画面显示完整注册 ID、品牌和归属行。 |
| 英文排版 | 中英文的组件名与正文在 GUI 宽 205、344 的定向测试中通过。 |
| EMI 1.1.22 | 加载 EMI 的隔离实例可以进入世界，背包继续绘制专用面板。EMI 的 GTCEu 配方插件生成超维混合机预览时遇到 GTLCore 的 `PatternPreviewWidget.LEVEL` 空值，物品列表验收停在该依赖路径。 |
| REI | 测试实例未安装，缺少实机证据。 |

截图和测量见 [49 张实机截图索引](../tmp/star-lifter-tooltip-qa/evidence/index.html)、[性能汇总](../tmp/star-lifter-tooltip-qa/performance-summary.txt)、[旧版逐帧数据](../tmp/star-lifter-tooltip-qa/baseline/tooltip-frames.csv)、[新版逐帧数据](../tmp/star-lifter-tooltip-qa/jei-recipe-final/tooltip-frames.csv) 及 [新版 SHDT 阶段数据](../tmp/star-lifter-tooltip-qa/jei-recipe-final/tooltip-gpu.csv.stages.csv)。
