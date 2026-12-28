# 举星者 GT 多方块与主机 · 5.0.1.Alpha.2

> 本页保留三档主机与原位补装记录。新站请看[统一主机、双舱与 OpV–MAX 升级树](heliolift-unified.md)。

## 在赤道东侧找到主机

在 JEI 搜索「举星者主机」，打开对应型号的「多方块结构信息」。展开全屏预览，点右上角带主机图标的「定位控制器」，视角会移到东塔正面。滚轮向下缩小视图即可看见平台。若坐标轴挡住面板，可点「隐藏旋转原点」。

由星心沿世界正东（+X）到达赤道捕获塔，主机在塔面中央，与周围装甲齐平。站上外侧平台，面向西，双手留空、停止潜行，右击星环面板。结构未成型时，可潜行空手右击查看 GT 投影。

| 型号 | 主机 ID（命名空间 `gt_shanhai`） | 相对星心 (X, Y, Z) | 面板识别 | HLL1 部件 | GT 总数 |
| --- | --- | --- | --- | ---: | ---: |
| 常规型 | `heliolift_controller_standard` | (+62, 0, 0) | 琥珀色，一道灯 | 29,130 | 29,174 |
| AB 型 | `heliolift_controller_ab` | (+75, 0, 0) | 冰蓝色，两道灯 | 45,141 | 45,185 |
| O 型 | `heliolift_controller_o` | (+88, 0, 0) | 紫罗兰色，三道灯 | 60,662 | 60,706 |

方向固定。以 O 型为例，星心为 (800, 174, 800) 时，主机在 (888, 174, 800)，平台占 X=889 至 891、Y=172、Z=798 至 802。站在平台中间时脚底 Y=173，视线正对主机。下极锚座仍在 (800, 88, 800)。

如果在平台上看到结构未成型，先确认远端区块已加载，再按 GT 投影检查缺件。从平台中心向西到蓝图最西端，常规型相距 127 格，AB 型 154 格，O 型 182 格。按星心在区块内的位置，O 型两端的区块 X 坐标相差 11 或 12。主机不会强制加载远端区块。

## 新建与旧站

- [施工布局](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftLayout.java)沿用原塔四边龙骨。在 5 × 5 塔面补入主机和 24 块面板。平台宽 5 格、向东伸出 3 格，有 15 格地板和 4 格底托，地板上方留空 3 格。三档均需另备同型号主机 1 台、龙骨 15、钛甲 10、镍边 8、换热栅 6 和同型号辉线 4。常规型用日冕辉线，AB 型用蓝白辉线，O 型用紫外辉线。
- 原星心、下极锚座、外接器和光路位置保持不变。常规型和 AB 型比原蓝图分别向东多占 2 格和 1 格，O 型外廓不变。检查东侧空间后，可在主机位安放对应型号主机，再用施工终端补齐。若试用过下极主机版，可自行收回旧主机移到东塔。施工不会拆除旧主机或覆盖其他方块。
- 操作员可用 `/heliolift check <standard|ab|o> <x> <y> <z>` 预检，再用 `/heliolift build` 加同一组参数补建。坐标为**原星心**。主机可从创造栏、`/give` 或建造命令获得，本次未增设制造配方。
- GT 成型和施工统计包含这 44 格。现场蓝图扫描和标定计费沿用 HLL1。机主可在成型主机或下极锚座 8 格内操作。两处均用**下极锚座坐标**绑定。由主机操作时服务端还会核验主机型号、成型状态、锚座实体和两处的访问权限。两点之间的空间不提供远程控制。详见[生产后端](heliolift-production.md)及[工业生产](heliolift-industry.md)。

## 施工与兼容

- [注册](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftControllerMachine.java)为每档提供一个 GT 定义，兼容仅读取首个形状的投影入口。[结构](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftStructure.java)从同一份蓝图生成成型条件和 JEI 预览，按方块状态匹配面板、下极锚座和指定光路。光路和平台上方 45 格须留空，其他空格不限制布线。主机纹理朝东，全屏预览的「定位控制器」只对这三台机器调整观察方向。[定位适配](../src/main/java/com/dishanhai/gt_shanhai/mixin/GTLCorePatternPreviewCompatibilityMixin.java)保留其他 GT 机器原有的朝向。
- [JEI](../src/main/java/com/dishanhai/gt_shanhai/integration/jei/HelioliftJeiCategory.java)在原工业页左侧列出能运行该类别工艺的主机。光球物质分选、恒星高温冶炼、恒星物质重构支持三档，极端恒星物质约束与全环恒星举升仅列 O 型。聚焦孔与外接器保留。实际产出仍由服务端工业账本结算。
- [施工](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftCommands.java)先逐批检查现场，再按蓝图恢复面板花纹，最后复核光路、平台净空、主机和锚座。施工期间手持终端留在主机旁，收起工具可停止。已放置的方块保留，缺料后可补料续建。整站拆解入口关闭。
- [材料](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftMaterials.java)优先用花纹匹配的回收面板，其次使用普通部件。原位激活普通聚焦孔不重复扣料。GT、GTL 与 GTMThings 走随身材料，只有山海终端可沿用绑定的 AE 网络。订单确认时重新核对库存缺口，仅申请无标签标准件。
- 资源包含三张 16 × 16 星环面板和共用的散热顶盖、侧壁。原有 18 种外壳部件继续使用连接纹理。新增三语主机名称、定位、打开、预览、锚座核对和施工提示，使用 `block.gt_shanhai.heliolift_controller_*`、`gt_shanhai.heliolift.controller.*` 和 `gt_shanhai.heliolift.terminal.*`。原有聚焦孔名称和说明保留。

[终端](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftTerminal.kt)以实际主机为开启位置，通过[现场定位](../src/main/java/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftSurvey.java)关联原锚座。生产状态查询携带主机位置，工业方案仍以锚座标识站点。[服务端](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftProduction.java)复核两处的距离和权限，主机不替代机主授权、签发或标定。

## 改动前

本地起点为 `0dc0789b1acdb31c29396fd60485822b11692926`，工作区另有未提交的举星者工业编排、JEI 与三语资源。用户提供的简中截图显示 JEI「极端恒星物质约束」左栏中的聚焦孔和外接器，未显示独立主机。截图未记录 GUI Scale 或加载的 JAR，原图 SHA-256 为 `17ff4af1aa2e4654d8e01d1714a1f2df5f87ed9bb3890d1d8018410e99eba44b`。

对照环境采用仓库内独立 Forge 1.20.1 单人副本、简中、1920 × 1080、GUI Scale 3。对照包为已有工业版本 5.0.1.Alpha.1，SHA-256 为 `cb4d6e5c1443b0488f85023d7f1c91b36cbe1eb0cd258670bfa50b651210e644`。首轮试装包 `75029007ca09ec089f6be530322669ca068e3283b49cdb2538120b29bcac4869` 将主机挂在下极冷凝鳍外，没有落脚平台，操作测试依赖临时垫块。原画面位于 `build/heliolift-gt-delivery/screenshots/o-angle.png`。本轮从赤道同一机位对照塔面的补建前后画面，生存操作不得放置临时支撑。

## 文案变化

简中、繁中和英文同步调整。下表列出 `gt_shanhai.heliolift.` 下的简中对照，型号距离在显示时填入。

| 键 | 试装版 | 赤道版 |
| --- | --- | --- |
| `ui.industrial.access` | 请由机主在已绑定锚座的 8 格范围内操作。 | 请机主在成型主机或下极锚座 8 格内操作。 |
| `controller.mount` | 安装在下极锚座向南 6 格、向上 1 格处，紧贴冷凝鳍。 | 与星心同高，向东 %1$s 格，嵌入赤道捕获塔正中。 |
| `controller.use` | 双手留空，右击打开终端。请在锚座 8 格内操作。 | 站上东侧平台，双手留空，右击主机打开终端。 |
| `ui.production.control.RANGE` | 操作须在锚座 8 格内。 | 请靠近成型主机或下极锚座，距离不超过 8 格。 |
| `production.help` | 先用 /heliolift_production status &lt;星系> 查看修订号。在锚点 8 格内绑定，使用 ports 核对外接器，使用 upgrade 查看标定清单。 | 用 /heliolift_production status &lt;星系> 查看修订号。在成型主机或下极锚座 8 格内，使用下极锚座坐标绑定。使用 ports 核对外接器，使用 upgrade 查看标定清单。 |
| `production.denied` | 请核对工程所有权、维度和领地权限。现场操作须在锚点 8 格内执行。 | 请核对工程所有权、维度和领地权限。现场操作须在成型主机或下极锚座 8 格内执行。 |
| `production.site` | 绑定未通过。请在锚点 8 格内检查型号、区块、领地权限、结构占位、外壳和全部光路，再重试。 | 绑定未通过。请在成型主机或下极锚座 8 格内核对锚座坐标、型号、区块、领地权限、结构占位、外壳和全部光路，再重试。 |
| `command.reason.walkway` | 新增 | 平台上方有障碍，请为操作留出 3 格高的净空 |

## 验收记录

2026-12-27 使用 JDK 21、Gradle 8.8、Forge 47.4.16、GTCEu 1.4.4、GTLCore 1.2.3.3-fix5、GTLAdditions 3.6.9Custom-fix1。编译使用 SH-Better-UI 1.0.18 dev 和 SH-Common-Lib 0.4.1。隔离客户端实际使用 1.0.19 和 0.4.2，JEI 15.49.0.200，GTMThings 1.3.5.fix。

隔离构建固定了含并行改动的工作区快照。自动测试读取与快照配套的终端布局测试，资源目录由同一构建的输出提供，共 5,496 个文件逐一核对。第一次发行校验在复制新版之前读到旧包，缺少后加入的 `HelioliftInstrument`。复验将新包生成和 `verifyModJar` 分开顺序执行。

| 检查 | 结果 |
| --- | --- |
| 蓝图与美术 | `layout.py --check` 三档逻辑行 CRC32 依次为 `7cae71b5`、`6cfb4d9e`、`d3ee1db6`。`resources.py --check` 复核 169 份资源、18 种部件和 38 种面板。 |
| 自动回归 | `-PgtStructureBackend=FULL_NATIVE fullTest` 通过。JVM 5,277 项，其中举星者 520 项。另有 Python 83 项、KubeJS 12 项、Rust 8 + 11 项和 JNI 结构核验。文案检查覆盖 13,293 个语言键、106 份 UKN 和 93 页指南，0 错误。 |
| GTL 4.0 | `testGtl40` 在 Core 1.2.3.4 和 ADD 3.6.10Custom-fix3 上通过 17 项兼容测试，含 4 项举星者需求测试。该组验证依赖契约。 |
| 回归包 | `e2bf3bf7a1e775734f9467d6ad1bddcf4e0ac6377818e3caa12585a8f33a564d`。3 份蓝图、9 份模型与方块状态、5 张贴图的像素和每种语言的 19 条主机与施工文案已核对。 |
| Forge 发行包 | `-PgtStructureBackend=BUILD_NATIVE assemble releaseJar verifyEasterEggPackaging` 通过。对新生成的 `gt_shanhai-5.0.1.Alpha.2.jar` 单独执行 `verifyModJar` 通过。发行包、原始资源包与回归包共有的 6,257 个 GTSH 类逐字节一致。Kotlin for Forge 4.12.0 保持独立。 |

交付包位于 `build/heliolift-east-delivery/gt_shanhai-5.0.1.Alpha.2.jar`，SHA-256 为 `c37e469a24b09a9c1d3fe07a77d50ad28f2949bf10066cb320a2784aef8ece75`。本轮客户端和集成服务端加载同一份发行包。

首轮赤道版在隔离副本实际加载 `9338d8ed02188783abc080dc132725cb63f21bde862a3050087f26aebcce17c3`。界面采用简中，1920 × 1080，GUI Scale 3。该轮保存 51 张画面并正常退出。对照原下极主机，东侧平台上的操作全程使用结构本身的地板。

- [x] 三档各有一个 `gtceu:multiblock_info` 条目。全屏定位后面向东塔正面。五类工业页依次有 6、4、6、4、3 个配方，主机列表符合最低型号，聚焦孔和外接器保留。
- [x] GT 材料统计每档 17 种物品，含对应主机 1 台。三档均从旧蓝图补建，常规型与 AB 型预先放好主机，O 型由施工命令放置主机。每档均核对塔面 25 格、地板 15 格及净空 45 格。原下极冷凝鳍外没有自动生成第二台主机。
- [x] 生存模式下确认脚底有平台方块、玩家着地、双手为空。准星命中主机东面后右击，各档均打开正确终端，匹配全部原蓝图。机主在平台上用原锚座坐标绑定，按 P 和 I 收到对应站点的生产状态和工业方案。分别在主机和锚座 8 格处修改并行上限成功，8.25 格处被拒。平台净空被占后 GT 失效，控制请求被拒，修订号不变。
- [x] 各档移除一块龙骨、遮挡第一条光路，再分别修复。GT 成型状态与现场一致。终端报告相同的遮挡位置，清障后恢复 6、8、8 条光路。
- [x] 单独保留 O 型主机所在区块 (55, 50)，卸载下极锚座所在区块 (50, 50)。GT 成型状态与区块索引清除，再次检查没有强制加载锚座。重载后同一主机重新成型，临时加载票已释放。
- [x] 从常规型的平台用 GT、山海、GTL 和 GTMThings 高级终端分别修复一格龙骨，各消耗 1 件。单独修复缺失的平台格消耗 1 件。缺料未写入，预检期收起工具停止且保留材料。
- [x] 将常规型龙骨从 `panel=0` 改为 `panel=1`，GT 判定结构不完整。潜行空手右击主机，世界投影生效。改回原花纹后重新成型。将下极锚座换为普通聚焦孔，再用 GT 终端将原格恢复为 `anchor=1`，无需额外聚焦孔。

## 交付包复测

2026-12-27 在 5.0.1.Alpha.1 单人存档的隔离副本中，使用上述交付包重复验收。已比对发行包、加载目录和类加载记录，确认布局、主机、结构、终端、现场定位、生产、状态、方案、仪表与 JEI 类均来自该包。简中，1920 × 1080，GUI Scale 3，视距 17 区块，模拟距离 9 区块。保存 57 张实机画面，进程退出码为 0。

- 三档均在旧塔补建，生存模式下直接站在平台空手右击主机，生产页和工业页分别收到本站回执。机主可在东塔使用原下极锚座坐标绑定。两处操作距离均通过 8 格和 8.25 格边界复测。
- 逐站挡住平台上方并移除地板一格，施工保留障碍和缺口。清障后仅补回缺失的地板，主机和锚座实体保持原实例，修订号仍为 3，并行上限仍为 1。
- 三个 GT 全屏预览均能定位到主机正面。隐藏旋转原点、滚轮向下五格后可看清塔面与平台，镜头仍正对主机。随后恢复原点和缩放。「极端恒星物质约束」左栏首项为 O 型主机，提示从星心向东 88 格定位。
- 退出后从区块存档逐格比对 134,933 格原蓝图及三站各 44 格增量，共 135,065 格。358 格光路、135 格平台净空和三处旧外挂位置均为空。每站各有一个匹配型号的主机实体和一个下极锚座实体。
- Forge 日志中 6 条新注册项数字编号调整均对应三台主机的方块和物品。对照升级前后的 `level.dat`，原有 10,164 个方块和 19,536 个物品的名称与数字编号全部保持一致，两个注册表各新增三个主机条目。

验收文件位于 `build/heliolift-east-delivery/`。本轮画面在 `screenshots/`，其中 `*-approach.png` 是东塔正面，`*-focus-wide.png` 是 GT 定位后缩小的视图。`checks/acceptance.json` 记录构建和加载来源，`checks/verified.json` 记录操作回执，`checks/saved-world.json` 记录存盘比对结果。可在交付目录运行 `sha256sum -c SHA256SUMS` 核对文件。

## 待验证

- [ ] 在独立多人专服验证跨领地访问、不同玩家同时施工、权限变更和跨区块卸载。
- [ ] 使用实际绑定的 AE 网络验证库存变化、下单、网络离线和重连，确认领地拒绝和放置事件取消时的材料归属。未在用户存档演练生产迁移。
