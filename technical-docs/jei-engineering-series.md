# JEI 工程系列聚合

## 适用范围

GTSH 的 Forge 1.20.1 主模组对接仓库中的 JEI 15.49.0.200。该依赖 JAR 的 SHA-256 为 `F61F8964725AA72A0D4AFFEB32184C642FD0E5807B73BD1495269F33D50A316B`。NeoForge 1.21.1 子模块使用 `uge_guide` 模组 ID，只发布指南。它没有这四个工程的物品注册和 GTSH 的 JEI 插件。

## 成员归属

| 系列 | 成员来源 | 分类依据 |
| --- | --- | --- |
| 摘星者 | `EngineeringCatalog.products()` 的 13 项摘星工程产品 | 控制器、星环结构、采集、约束、控制、输运 |
| 归墟 | `GuixuVisionCoreMachines` 的 4 台设备和 `GTDishanhaiMod` 的 4 个专属组件 | 视界枢核、黑洞、白洞、约束、接口与输运 |
| 以太相 | `AetherophasicEnginePreviewMachine` 和 `DShanhaiBlocks` 的 8 个结构及功能方块 | 引擎、结构、相位组件、输运 |
| 混沌演算计算机 | `ChaosDeviceBlock.Device` 的 28 个轨道工程设备 | 注册枚举的功能族 |

星渊共振核心在摘星者与归墟目录共用，仍保留独立的 JEI 条目。引力子碎片沿用永恒工作站来源和普通 JEI 条目。通用框架与机器壳体保留原生位置。目录只展示 JEI 已索引并通过当前可见性和查询的原料。成员数量按 JEI 原料条目计，技术等级按 JEI 当前实际提供的变体排列。

扩展系列时，在 `assets/gt_shanhai/jei/series/collections.json` 增加定义、分类及注册 ID，按需在 `themes.json` 添加主题。每个分类可声明专属 `items` 或保持全局可见的 `shared`，多系列声明同一物品时也会保留它的独立条目。纹理通过原版资源管理器解析，可由资源包替换。四套 16×16 与 32×32 图标分别绘制，另有 64×64 的主题纹样。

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

## 验证记录

测试环境使用隔离 Forge 实例的同一存档副本，GUI Scale 2、简体中文。旧版 `gt_shanhai-4.9.5.Alpha.4.jar` 的 SHA-256 为 `7EAFBDE58CEC114DC641C79554BFB9A33F2CA03B396F0D7BADD164DA93583873`。实例在 5 GB 堆内存下发生世界 tick OOM，调整为 10 GB 和 4 区块视距后进入存档。原夹具同时装有 EMI 和 JEI，截图中的可见叠加层由 EMI 提供。原生 JEI 对照改用移除 EMI 的隔离副本。[原夹具截图](universe-united/verification/jei-engineering-series/baseline.png)

- Forge `releaseJar` 和对正式 JAR 的独立 `verifyModJar` 通过。产物为 `build/libs/gt_shanhai-4.9.6..jar`，SHA-256 为 `CF51608509A5AB2B7F0DA13793BFF52CAB077CF6F4EB48F57E50DEA873350394`。
- 五项 JVM 定向测试通过，覆盖投影位置、共享项保留、布局排除区、三语键和透明纹理，以及商店和 JEI 运行时源码契约。文案校验报告零错误。NeoForge 1.21.1 指南模块独立执行 `jar` 成功。
- 原生 JEI 以四个工程别名作或查询时命中 59 条真实原料。右侧投影包含四个系列格和一个独立的共用组件，项目成员与原生搜索结果保留。截图分辨率为 2560×1601。[四系列折叠截图](universe-united/verification/jei-engineering-series/folded.png)
- 分别点击四个虚拟格后，目录包含摘星者 14 项、归墟 9 项、以太相 9 项、混沌演算 28 项。虚拟格不产生 JEI 原料焦点或原料拖拽来源，Esc 分别收起已获得焦点的目录和快捷菜单。分别记录[摘星者](universe-united/verification/jei-engineering-series/star_harvester.png)、[归墟](universe-united/verification/jei-engineering-series/guixu.png)、[以太相](universe-united/verification/jei-engineering-series/aetherphase.png)和[混沌演算](universe-united/verification/jei-engineering-series/chaos_computation.png)。
- 精确查询「以太相装甲外壳」返回一个真实原料。强制 INLINE 模式后，局部搜索把以太相目录缩到一项，Esc 只取消文本焦点。把 JEI 书签绑定临时改为鼠标侧键，原生书签从 0 增至 1，测试随后还原绑定。该外壳的原生左键打开配方，右键打开用途。目录格提供原生拖拽来源，虚拟格不提供可点击或可拖拽原料。另有[INLINE](universe-united/verification/jei-engineering-series/inline-aetherphase.png)、[配方](universe-united/verification/jei-engineering-series/recipe.png)、[用途](universe-united/verification/jei-engineering-series/uses.png)、[快捷菜单](universe-united/verification/jei-engineering-series/context-menu.png)和[按键设置](universe-united/verification/jei-engineering-series/bindings.png)截图。
- 无 JEI 的隔离客户端使用相同正式 JAR。移除 JEI 及随附 JEI 扩展后，通过日志确认集成服务器启动、客户端登录和进度加载，再正常关闭测试窗口。退出时完成区块保存，进程退出码为 0。版本门禁和商店缓存清理分别跟随 Forge 的模组发现与客户端生命周期。

### 短时性能对照

同一台 Windows 11 客户端、同一正式 JAR、同一背包画面。搜索以八条查询顺序循环，丢弃第一轮，每种配置记录 16 次从修改原生搜索到读取当前列表源的耗时。渲染和帧间隔在 `@gt_shanhai` 筛选下各采样约 2.6 秒，渲染测量范围为 Forge 容器画面的 Pre 到 Post 事件，帧间隔取相邻 Post 事件之间的时间。游戏设为 120 FPS 上限。

| 指标 | 关闭聚合 中位数 / P95 | 开启聚合 中位数 / P95 |
| --- | ---: | ---: |
| 搜索及列表投影 | 0.236 / 9.727 ms | 6.026 / 12.382 ms |
| 容器画面渲染 | 2.572 / 2.938 ms | 2.601 / 2.938 ms |
| 帧间隔 | 8.419 / 11.068 ms | 8.440 / 10.710 ms |

这次样本的搜索中位数增加约 5.79 ms，渲染中位数增加约 0.03 ms。长时运行和更大目录仍需单独采样。KubeJS 验收脚本位于 `src/test/kubejs/jei_series_acceptance.js`，使用简中原生 JEI 的隔离实例。脚本会调整测试客户端选项、采集截图并关闭测试客户端。[原始采样](universe-united/verification/jei-engineering-series/native-results.txt) · [关闭聚合](universe-united/verification/jei-engineering-series/native-unfolded.png) · [开启聚合](universe-united/verification/jei-engineering-series/native-folded-full.png)

### 余项

兼容矩阵仍需覆盖 GTCEu 机器、AE2 终端、其他动态排除区、整段原料拖放、作弊与编辑模式、高 GUI Scale、资源重载、专服及不受支持的 JEI 版本。当前多个目录设置保留展开集合，视口展示当前目录。逐系列装饰短动效和多个目录同屏列入项目 TODO。
