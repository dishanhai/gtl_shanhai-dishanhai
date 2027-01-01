# JEI 工程系列聚合

## 适用范围

GTSH 的 Forge 1.20.1 主模组对接仓库中的 JEI 15.49.0.200。该依赖 JAR 的 SHA-256 为 `F61F8964725AA72A0D4AFFEB32184C642FD0E5807B73BD1495269F33D50A316B`。NeoForge 1.21.1 子模块使用 `uge_guide` 模组 ID，只发布指南。它没有这些工程的物品注册和 GTSH 的 JEI 插件。

## 成员归属

| 系列 | 成员来源 | 分类依据 |
| --- | --- | --- |
| 摘星者 | `EngineeringCatalog.products()` 的 13 项摘星工程产品、共用的星渊共鸣核心和独立注册的微缩模型，共 15 项 | 控制器、采集、星环结构、约束、控制、输运、共鸣、微缩模型 |
| 归墟 | 5 台设备（含归墟千载模块）和 4 个专属组件 | 视界枢核、黑洞、白洞、约束、接口与输运 |
| 以太相 | `AetherophasicEnginePreviewMachine` 和 `DShanhaiBlocks` 的 8 个结构及功能方块 | 引擎、结构、相位组件、输运 |
| 混沌演算计算机 | `ChaosDeviceBlock.Device` 的 28 个轨道工程设备和单独注册的检修梯、工业楼梯 | 注册枚举的功能族，两种通行部件归入主体结构 |
| 千载星辰 | 15 个方块和采掘板，共 16 项 | 主控、星核、球壳、控制、功能舱室、采掘组件、微缩模型 |
| 裂陨 | `asteria` 和 24 个 `asteria_*` 部件 | 主控、指挥桥、采掘、星能、输运、主体结构、散热 |
| 原初工业 | 34 个常驻设备（含太虚宇宙锻炉），另有按配置注册的原初铸币工厂 | 核心、采集、熔炼与化工、加工、装配、合成与重构、世线与模拟 |
| 奈亚回响 | 奈亚拉托提普之触、奈亚拉托提普之回响、奈亚回响远程链接模块 | 主机、广播、远程链接 |

星渊共鸣核心在摘星者与归墟目录共用，仍保留独立的 JEI 条目。引力子碎片沿用永恒工作站来源和普通 JEI 条目。通用框架与机器壳体保留原生位置。目录只展示 JEI 已索引并通过当前可见性和查询的原料。成员数量按 JEI 原料条目计，技术等级按 JEI 当前实际提供的变体排列。

[举星者与摘星者微缩模型](stellar-miniatures.md)均可按物品名查找。摘星者展台归入摘星工程的「微缩模型」，举星者展台保留独立条目。实机复验目录时检查摘星者展台只出现一次、两条制作配方均能从产物查询，且展台不显示分级部件档案。

扩展系列时，在 `assets/gt_shanhai/jei/series/collections.json` 增加定义、分类及注册 ID，按需在 `themes.json` 添加主题。每个分类可声明专属 `items` 或保持全局可见的 `shared`，多系列声明同一物品时也会保留它的独立条目。注册受配置或整合包脚本控制时使用 `optional`，例如原初铸币工厂和世线电路板。常驻项仍须通过注册校验。纹理通过原版资源管理器解析，可由资源包替换。每组提供 16×16 与 32×32 图标，主题共用 64×64 纹样。

## 5.0.1.Alpha.2 整合包物品目录

改前基线为 `92f6349f` 加本地并行修改。用户提供的两张简中截图分别是背包右侧 JEI 第 1/3 页和「千载星辰」悬停卡，按 72 像素槽距推定 GUI Scale 4。原客户端的 JAR 和完整窗口尺寸未知。原图保存在本地 `build/series-01a2bc35/before/`。

原来逐件排列的 `dishanhai:*` 物品沿用现有目录。悬停查看分项数量，左键展开，右键打开设置，Esc 收起。用系列名称或别名检索整组，唯一精确命中仍交给 JEI 显示单件。表中数字是清单上限，实际数量由注册、可见性与当前检索决定。

| 新目录 | 项数 | 分类依据 |
| --- | ---: | --- |
| 五大结局 | 5 | 桥与门、门与桥及另外三条世界线结局，保留原注册名 `gate_and_bridg` 和 `big_tear` |
| 太虚材料 | 6 | 太虚与太虚之上各 3 项 |
| 物质模块 | 17 | 按原初引擎的模块等级分为 1–4、5–8、9–12、13–15、16–17 级 |
| 配方线程 | 11 | 7 种世线残片、3 种超限器组件和寰宇并行超限器 |
| 世线电路 | 20 | ULV 至 ET 的 16 种电路板和 4 种蚀刻矩阵 |
| 引力波组件 | 6 | 收发组件、中子星与透镜、强相互作用水滴 |
| 世线材料 | 8 | 种子与并行子、世线碎片、凝核与奇点、虚弦与创世胚 |
| 逐光 | 5 | 初光与导航、启航与星火 |
| GT 币 | 22 | 依照商店默认分档，5 种基础币，锇起 17 种高阶币。Doge 币和蠢民币仍独立显示 |
| 代理共鸣核心 | 18 | MK1 至 MK6，每代分基础型、A 型和 B 型 |
| 太空采集模块 | 6 | 太空电梯快速采集模块 MK1–3 和 MK4–6 |

`PackMigratedItems` 保证前八种 GT 币、引力波组件与前三种太虚材料共 17 项注册，其余 107 项按可选 ID 匹配。仅调整客户端目录、三语 `gt_shanhai.jei.series.*` 资源、`textures/gui/jei/series/` 图标和 `tooltip/<系列>/` 矢量图。沿用工程系列的八套主题。没有改动单件物品名、配方、存档、商店、Jade 或脚本注册。五大结局和逐光沿用原物品对应关系，目录不代表已取得物品或完成剧情。

回归入口为 `SeriesProjectionTest`、`SeriesTooltipAssetsTest` 和 [隔离客户端脚本](../src/test/kubejs/jei_series_acceptance.js)。该脚本会修改测试副本选项、截屏并关闭客户端，仅在一次性简中实例中使用。

本次新增目录原来没有悬停说明。首轮简中实机中「按电压查找世线电路板，另列蚀刻矩阵。」将「阵。」挤到下一行。缩短以下四条说明并同步繁中，保留各物品原有全名。

| 系列 | 初稿 | 调整后 |
| --- | --- | --- |
| 物质模块 | 按等级查找模块，核对配方的最低要求。 | 按配方要求查找对应等级的模块。 |
| 配方线程 | 查找世线残片、寰宇并行超限器及其组件。 | 查找世线残片、超限器及其组件。 |
| 世线电路 | 按电压查找世线电路板，另列蚀刻矩阵。 | 电路板按电压分组，蚀刻矩阵单列。 |
| 世线材料 | 按形态查找世线碎片、凝核和虚弦等材料。 | 查找世线碎片、凝核和虚弦等材料。 |

### 验证记录

- Forge 1.20.1 隔离构建包含当时工作树的其他改动。最初复制构建输入时漏掉了 `design/asteria/GTSH/terminal-v2` 的 8 个着色器，导致 `AsteriaSkyTest` 失败。按 `processResources` 声明补齐后重跑，最终 `releaseJar`、`verifyEasterEggPackaging`、`verifyModJar` 和 `fullTest` 通过。JVM 5,760 项通过、32 项跳过，含系列投影与提示的 20 项通过。Python 84 项、KubeJS 12 项、Rust 19 项和 30 个结构校验通过。
- 本地归档在 `build/series-01a2bc35/verified/`，主包 SHA-256 为 `f6ae6b2601eb9ce83e3b8809877a640d5ed57e5316ca6453d9fa47979cfd4477`。解包核对原 8 个目录定义未变，新增 124 个 ID 无重复，22 张 PNG 与源图像素一致，22 份 SVG 与源文件一致。三种语言各新增 91 个键且与打包文本一致。指引检查为零错误。
- 各轮实机使用同一存档副本来源、选项和 97 个依赖，包含 GTLCore 1.2.3.3-fix5、JEI 15.49.0.200、SH-Better-UI 1.0.19、SH-Common-Lib 0.4.2 和 Kotlin for Forge 4.12.0。首轮脚本只对生存背包计时，创造背包没有采样。脚本改为识别这两种背包并要求两段计时使用同一界面。第二轮中 Rhino 无法反射调用 JEI 返回的不可变列表的 `get(0)`，精确查询检查改为遍历列表、核对数量和物品 ID。
- 简中 1920×1200、GUI Scale 4，创造背包的 JEI 查询为 `@dishanhai`。关闭全部聚合时网格有 541 格，开启全部 19 组时有 296 格。网格数包含非物品原料，与 JEI 单独报告的 511 个物品堆统计范围不同。新增系列的 124 项逐一匹配到可见注册项，收成 11 格，减少 113 格。千载星辰仍有 16 项。短说明复验时四张卡的分隔线均从第 316 像素上移到第 280 像素，少换一行。

- 最后一轮 `check3` 由隔离脚本驱动真实 Forge 客户端。加载日志核对系列注册、列表、叠加层和悬停卡均来自归档包的同哈希副本。19 个系列的悬停计数、展开和 Esc 返回通过，新增组逐项对照注册 ID。精确搜索「基础物质模块」直接得到 `dishanhai:wzjc`，另验组内搜索、清空恢复、右键菜单、书签和配方及用途页。共 49 张截图，进程正常退出。本地 `build/series-01a2bc35/compare.html` 展示其中 26 张。
- 实机范围为简中单人创造背包，未覆盖繁中和英文游戏画面、其他缩放、实体键鼠、读屏或多人环境。可选项未注册或被 JEI 隐藏时的数量依整合包而定。本次未部署到日常实例。

## 5.0 系列收束与悬停布局

基线为 `9bbbc1fb` 加本地改动。用户录像为简中 1920×1200 的背包右侧 JEI，按槽位估计 GUI Scale 3，附图估计为 4，原客户端 JAR 未知。录像 00:00 摘星者有两行重复的 14，00:36 共鸣核心显示了英文档案键，00:58 千载星辰和 01:10 裂陨逐件平铺。本地旧包 5.0.Alpha.8（SHA-256 为 `194f5a052ad69e72e3873be0c788e26786c6ac0c3ecfc7a046f5b37ad38164fe`）在隔离环境的 3.25 GiB 堆下内存不足。改前画面采用用户原图与录像。

- `SeriesSummary` 复用 UUK 提示面与系列矢量页眉。「可见原料 14」与「搜索匹配 14」合为「共 14 项」。部分命中显示「匹配 3 / 14 项」，分类按命中数展开，标签与数字按字体宽度选择一列或两列。左键提示随开合变化，快捷键绑定后才显示。
- `SeriesGridSource` 与 `SeriesOverlay` 让配方页显示原生元素，唯一精确结果可直接操作。目录窄到无法显示筛选栏时暂停局部过滤。全局查询排除当前系列时返回搜索结果。
- `SeriesTooltipCatalog` 将目录与单件档案分开，保留千载星辰原有的单件提示和 Jade 入口。三语资源补齐共鸣核心的英文副标题，沿用已有物品名 Stellar Abyss Resonance Core。新增系列采用用途说明，未推定研发归属。
- 录像 00:31 的原初机器与 00:44 的奈亚回响相关物品分别收进「原初工业」和「奈亚回响」。归墟的联动模块仍在归墟目录。补齐原初、奈亚 37 个繁体中文单件名称。
- 1920×1200 下，初次试排的「主环负责捕获和输送。」会让「送。」落在第二行。改成「采掘环采矿，主环捕获并输送矿物。」并精简千载星辰与原初工业的说明。窄目录省略放不下的装饰，避免在标题上下露出裁切残线。

## JEI 接入

| JEI 15.49.0.200 源码位置 | 限制及处理 |
| --- | --- |
| `api/runtime/IIngredientFilter.java`、`gui/ingredients/IngredientFilter.java#getElements` | 公开 API 提供过滤查询，布局数据源由内部实现持有。ESC 在过滤结果上投影，原生搜索语法、可见性和排序先执行。系列名称、别名通过 `IIngredientAliasRegistration` 注册到真实原料。 |
| `gui/overlay/ingredients/IngredientGridWithNavigation.java#<init>` | 原生分页器、滚动条和布局共同持有数据源。构造时接入商店及 ESC 投影，原生布局消费压缩后的条目数量。启用商店模式时保留商店投影语义。 |
| `gui/overlay/ingredients/IngredientListSlot.java` 和 `IngredientGridPageState.java#isSameIngredientElement` | 原生网格内部以 `IElement` 排页。虚拟元素使用独立类型，槽位接口过滤配方聚焦、拖拽与批量原料渲染所见的虚拟值，分页锚点以虚拟槽位标识比较。作弊模式的删除热区也排除虚拟槽位。 |
| `gui/overlay/IngredientListOverlay.java#updateBounds`、`createInputHandler`、`createDragHandler` | 公共叠加层接口没有网格工厂或输入扩展点。窄界面复用现有网格，宽界面调用同版 JEI 内部工厂组装目录网格，并接回原生查询、书签、拖拽和作弊输入。 |
| GTLCore 1.2.3.3-fix4 的 `TagGroupNavigationMixin`、`TagGroupSource#getElements` 与 `tagOf` | GTL 也会包装 JEI 列表源，导航类需要识别原有 GTL 源对象才能绘制标签组和处理命中。ESC 保留该对象，仅在标签组输出上投影。工程独占成员先单列，目录成员始终来自底层 JEI 过滤结果。 |

运行时适配锁定已核对的 JEI 版本。显示投影异常会对当前 JEI 运行时停用聚合和目录，并保留原生元素。没有新增 Item、Block、服务端网络包或物品存档格式。ESC 不改变原料 UID，JEI 已登记的系列别名继续由原生索引处理。

## 配置和交互

全局选项使用 Forge 客户端配置 `config/gt_shanhai/jei-series-client.toml`，也可在 GTSH 配置界面修改。右键虚拟格子进入单系列设置与按键预览。按键保存在 Minecraft 控制选项里，默认全未绑定。推荐预设使用 Forge 原生支持的单修饰键，应用前会显示与现有绑定的冲突。

默认只展开当前目录。允许多个展开时，ESC 保留已打开的目录，可用系列导航切换当前目录。局部搜索与分类只缩小当前 JEI 查询。临时平铺可在系列设置恢复。配方、用途、书签提示读取 JEI 当前绑定。

## 5.0.Alpha.8 验证记录

Forge 1.20.1 的 `releaseJar` 与指定成品的 `verifyModJar` 通过。归档副本为 `build/series18/verified2/gt_shanhai-5.0.Alpha.8.jar`，SHA-256 为 `a2e76297499d44d0412f05ca6d719ac5d6845c0a46d6166e43ffd2cad00068f7`。包内 27 张 PNG 与源文件逐像素一致，8 个新增 SVG、两份目录 JSON 与源文件一致。解压 `text_binary/lang.bin.xz` 核对了三语目录和共鸣核心相关文本。文案检查覆盖 12,219 个语言键、106 份 UKN 资源和 93 页 GuideME，零错误。

隔离客户端使用 Forge 47.4.16、GTLCore 1.2.3.3-fix5、GTLAdditions 3.6.9Custom-fix1、原生 JEI 15.49.0.200、SH-Better-UI 1.0.18 和 SH-Common-Lib 0.4.1。安装副本与归档包哈希一致。当前工作树同时包含其他开发改动，成品中的网络协议为 49。工程目录功能只改客户端显示，本次未调整协议、配方注册或存档格式。

- `fullTest` 通过。最终工作树共 4,442 项 JVM 测试，4,436 项通过，6 项跳过。系列投影 7 项与提示资源 5 项均通过。Python 66 项、Rust 19 项以及 KubeJS 和 JNI 校验通过。
- 隔离客户端由独立 KubeJS 脚本调用实际游戏和 JEI 入口。日志确认目录、列表、悬停卡片和注册类从上述 JAR 加载。简中背包 1920×1200 下检查了摘星者 GUI Scale 2、3、4 及八个系列的 3 倍悬停效果。4 倍目录页眉无装饰残线，3 倍下三条精简说明均在一行内，星渊共鸣核心显示英文名。14 张实机图和用户原图保存在本地离线对照页 `build/series18/compare.html`。
- 联合查询得到八个目录格和一个独立共鸣核心。逐个打开、核对分类总和、按 Esc 关闭，实测摘星者 14、归墟 10、以太相 9、混沌演算 30、千载星辰 14、裂陨 25、原初工业 35、奈亚回响 3。验证了右键菜单、局部筛选、清空结果和恢复。全局搜索「裂陨 装甲」显示主体结构 3 项，匹配 3 / 25。精确查询「以太相装甲外壳」返回单个真实原料。
- 打开 JEI 合成页后搜「摘星者」，右侧为 15 个原生结果，无目录占位，关闭后恢复系列格。全局搜索可能包含其他系列的命中项，数目与单个目录不同。客户端保存世界并以 0 退出，验收清单位于 `build/series18/qa/after4/capture.json`。

待验证项包括繁中和英文的完整实机版式、多人联机、禁用原初铸币工厂的启动配置、EMI 共存、书签拖放与作弊模式、屏幕朗读、高对比度、减少动态和长时性能。下方 4.9 的性能数据与兼容性记录仅适用于历史版本。

## 4.9 历史验证记录

测试环境使用隔离 Forge 实例的同一存档副本，GUI Scale 2、简体中文。旧版 `gt_shanhai-4.9.5.Alpha.4.jar` 的 SHA-256 为 `7EAFBDE58CEC114DC641C79554BFB9A33F2CA03B396F0D7BADD164DA93583873`。实例在 5 GB 堆内存下发生世界 tick OOM，调整为 10 GB 和 4 区块视距后进入存档。原夹具同时装有 EMI 和 JEI，截图中的可见叠加层由 EMI 提供。原生 JEI 对照改用移除 EMI 的隔离副本。[原夹具截图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/baseline.png)

- Forge `releaseJar` 和对正式 JAR 的独立 `verifyModJar` 通过。产物为 `build/libs/gt_shanhai-4.9.6..jar`，SHA-256 为 `CF51608509A5AB2B7F0DA13793BFF52CAB077CF6F4EB48F57E50DEA873350394`。
- 五项 JVM 定向测试通过，覆盖投影位置、共享项保留、布局排除区、三语键和透明纹理，以及商店和 JEI 运行时源码契约。文案校验报告零错误。NeoForge 1.21.1 指南模块独立执行 `jar` 成功。
- 原生 JEI 以四个工程别名作或查询时命中 59 条真实原料。右侧投影包含四个系列格和一个独立的共用组件，项目成员与原生搜索结果保留。截图分辨率为 2560×1601。[四系列折叠截图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/folded.png)
- 分别点击四个虚拟格后，目录包含摘星者 14 项、归墟 9 项、以太相 9 项、混沌演算 28 项。虚拟格不产生 JEI 原料焦点或原料拖拽来源，Esc 分别收起已获得焦点的目录和快捷菜单。分别记录[摘星者](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/star_harvester.png)、[归墟](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/guixu.png)、[以太相](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/aetherphase.png)和[混沌演算](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/chaos_computation.png)。
- 精确查询「以太相装甲外壳」返回一个真实原料。强制 INLINE 模式后，局部搜索把以太相目录缩到一项，Esc 只取消文本焦点。把 JEI 书签绑定临时改为鼠标侧键，原生书签从 0 增至 1，测试随后还原绑定。该外壳的原生左键打开配方，右键打开用途。目录格提供原生拖拽来源，虚拟格不提供可点击或可拖拽原料。另有[INLINE](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/inline-aetherphase.png)、[配方](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/recipe.png)、[用途](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/uses.png)、[快捷菜单](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/context-menu.png)和[按键设置](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/bindings.png)截图。
- 无 JEI 的隔离客户端使用相同正式 JAR。移除 JEI 及随附 JEI 扩展后，通过日志确认集成服务器启动、客户端登录和进度加载，再正常关闭测试窗口。退出时完成区块保存，进程退出码为 0。版本门禁和商店缓存清理分别跟随 Forge 的模组发现与客户端生命周期。

### 短时性能对照

同一台 Windows 11 客户端、同一正式 JAR、同一背包画面。搜索以八条查询顺序循环，丢弃第一轮，每种配置记录 16 次从修改原生搜索到读取当前列表源的耗时。渲染和帧间隔在 `@gt_shanhai` 筛选下各采样约 2.6 秒，渲染测量范围为 Forge 容器画面的 Pre 到 Post 事件，帧间隔取相邻 Post 事件之间的时间。游戏设为 120 FPS 上限。

| 指标 | 关闭聚合 中位数 / P95 | 开启聚合 中位数 / P95 |
| --- | ---: | ---: |
| 搜索及列表投影 | 0.236 / 9.727 ms | 6.026 / 12.382 ms |
| 容器画面渲染 | 2.572 / 2.938 ms | 2.601 / 2.938 ms |
| 帧间隔 | 8.419 / 11.068 ms | 8.440 / 10.710 ms |

这次样本的搜索中位数增加约 5.79 ms，渲染中位数增加约 0.03 ms。长时运行和更大目录仍需单独采样。KubeJS 验收脚本位于 `src/test/kubejs/jei_series_acceptance.js`，使用简中原生 JEI 的隔离实例。脚本会调整测试客户端选项、采集截图并关闭测试客户端。[原始采样](universe-united/verification/jei-engineering-series/native-results.txt) · [关闭聚合](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/native-unfolded.png) · [开启聚合](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/jei-engineering-series/native-folded-full.png)

### 余项

兼容矩阵仍需覆盖 GTCEu 机器、AE2 终端、其他动态排除区、整段原料拖放、作弊与编辑模式、高 GUI Scale、资源重载、专服及不受支持的 JEI 版本。当前多个目录设置保留展开集合，视口展示当前目录。逐系列装饰短动效和多个目录同屏列入项目 TODO。
