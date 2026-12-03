# GTSH 叙事规范、人文宣言与工程致谢封存

记录日期 2026-12-01。覆盖 Forge 1.20.1 GTSH 4.9.5.Alpha.4 和共享给 NeoForge 1.21.1 阅读器的 UKN 资源。

## 规范与正式档案

简中候选正文以游戏内 [人文宣言](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/humanistic_declaration.md) 为原文来源。逐条比对提交的 121 个正文段落、题字和署名，全部保留。繁中与英文是同一份档案的地区版本，三语沿用同一个文档 ID、公开状态、档案号、修订号和章节锚点。保留候选正文原有的英文题字 `HUMANISTIC DECLARATION OF THE UNIVERSAL UNION`，封面中的机构正式英文为 `Universe United Group`。元数据标示候选状态 R01，日期以实际项目维护记录为准。

[文明核心价值观](CIVILIZATION_VALUES.md)连接到游戏中的十二项独立价值条目。生命尊严、个体自由、知识共享、探索精神、劳动尊重、技术责任、文明平等、失败包容、时间与生活、文明谦逊、历史与传承、技术服务于生命均可跳转到相关宣言章节。摘星者、归墟和以太相引擎提供相关工程例证。

[叙事与写作](NARRATIVE_STYLE_GUIDE.md)、[世界观与术语](WORLDVIEW_TERMINOLOGY.md)、[指引与工程文档](GUIDANCE_CONTENT_STANDARD.md)、[人文宣言入口](HUMANISTIC_DECLARATION.md)、[文明核心价值观](CIVILIZATION_VALUES.md)、[技术与工程伦理](TECHNOLOGY_ETHICS.md)、[人文关怀文案](HUMANISTIC_CONTENT_STANDARD.md)及[项目维护规则](../../AGENTS.md)构成后续维护入口。既有 [三语词汇表](LOCALIZATION_GLOSSARY.md)补充了正式机构名、员工、联合者与项目索引。

## 资源和运行入口

| 位置 | 内容 |
| --- | --- |
| `guide/documents/{zh_cn,zh_tw,en_us}` | 三语人文宣言、文明价值观、以太相引擎，摘星者与归墟相关档案和原初引擎工程文本。保留已有组件、动态读数、索引、流程图、结构预览和术语入口。 |
| `guides/gt_shanhai/guide` | 46 页逐段改写，含首页、原初系列、归墟链接、AE2 仓室与线程、巨构施工、商店和账户操作。保留导航、注册 ID、代码、物品组件及技术兼容描述。 |
| `lang/{zh_cn,zh_tw,en_us}.json` | 实训与导览、科研、结构认证、知识中枢、归墟提示、Jade、设备 Tooltip、集团名称及寄语。新增 11 个独立主题，每主题短、中、长各一条，共 33 条、99 个语言值。调和重复键，补齐 204 个重点繁中工程及设备资源键。 |
| `branding/cosmos_union` 与 `engineering/imaginary_technology.svg` | 统一公开品牌名称、集团及重工英文轮廓字标、恒星工程部字标。既有品牌目录名、注册 ID、设备绑定及标识图形继续适用。 |
| `StellarTrainingDesk.kt`、`StellarResearchWorkspace.kt` | 分开显示入职导览、模拟训练、设备实践和正式认证。按实训事件显示当前目标与完成状态。认证显示适用对象、已满足项、未满足项、可用坐标、修正方法及有效认证的作用。 |
| `EngineeringRecognition.java`、摘星者命令与终端、档案记录页 | 统一人文事件、显示内容和机构署名。保留已有控制、扫描和运行规则。T13、Ω 复用晋升演出与真正成功的站点回执，正式文书在 UKN 运行记录中回看。 |
| `HumanisticDeclarationOpening.kt`、`StellarEngineeringArchive.kt`、`ArchiveDesign.kt`、`ArchiveGuidePage.kt`、`humanistic_declaration.svg` | 宣言复用公开档案阅读器。集团入口提供可查找页面，使用同一目录、锚点、正文选取、标注、笔记、收藏、历史及阅读布局。首读可跳过，重复默认直读，封面可重播或关闭开场。配合 UUK 动画和已缓存 SVG，支持低动效。显式章节链接优先定位目标，工作台续读可恢复保存位置。 |
| `GuixuHyperdimensionalLinkModuleItem.java`、`AetherophasicEnginePreviewMachine.java`、原初 Jade 与 `DShanhaiMachines.java` | 按已确认状态本地化归墟地址绑定、失败和解除原因。以太相引擎显示最近实际结算刻。原初终焉引擎、真空零点能发生器 Jade 及重点设备 Tooltip 使用已有读数和三语资源。 |
| `ShanhaiUiClientConfig.java`、`DShanhaiConfigScreen.java`、`ClientInit.java`、`ShanhaiLoadingRenderer.java` | 本机开关控制加载寄语、可选工程关怀和提醒。读取仅基于使用者已选设置及项目自身的事件，正式状态与归档仍可查看。 |
| `.github/check_guidance_text.py`、`.github/test_check_guidance_text.py`、Forge CI | 审查语言文件重复键和格式、关键区域翻译、参数签名、引用与锚点、GuideME 导航及课程/工程数据所需的键。把语义和例外列为审阅项。实际 UGE 编译回归检查三语资源、公开状态、锚点、跨档案链接及全文检索。 |

## 致谢与关怀凭据

| 触发或展示位置 | 使用的事实 |
| --- | --- |
| 第一次开始入职实训 | 实训场景初始化成功并开始记录。打开欢迎页只是浏览。 |
| 实训结业、正式设备实践、失败后恢复 | 综合考核实际通过并存档，正式设备达成并且同阶段认证有效，或已受阻的实训处理恢复。引导页的下一步只确认相应说明，实操以本章事件为依据。 |
| 结构认证、失败提示 | 以相应工程节点的已核验结果及真实回执为依据。失败时保留当前条件与不确定项。 |
| 研究、实验、全部一次性研究 | 以实际入账等级、已完成实验报告和当前站点规则中的完整一次性研究集合为依据。重复研究仍可继续。 |
| 现代化施工、完成、暂停与恢复 | 施工步数、工程完成判定及显式的有效状态变化。设备开关的回执只说明开关状态。 |
| T13、Ω | 实际晋升回执。前者标记摘星工程进入最终阶段，后者确认已完成 Ω 工程。文书保留站点和服务器世界刻。缺少可靠时间的旧记录可以保留原有晋升回看。 |
| 归墟、以太相引擎 | 归墟只在实际建立新绑定后向操作账户发送致谢。以太相引擎以产物已成功结算作为客观记录。自动运行和已有独立记录无法确认个人贡献时，使用设备状态。 |

这里的阶段、工程资格与结构等级属于设备及研究记录。员工和联合者都是身份称谓。知识访问沿用现有来源权限，公开宣言及价值档案可自由访问。

## 典型文本

| 场景 | 原写法 | 现写法与依据 |
| --- | --- | --- |
| 旧指南首页 | 山海的神人私货 | 山海工程指引。首页直接提供设备、物流、配方与兼容技术索引。 |
| 入职导览 | 你负责建造星环、管理科研和确认运行许可。 | 新入职员工可在此了解摘星者的星环、科研与运行授权。正文解释设备目的及下一项操作，角色由场景确认。 |
| 结构认证 | 认证失败 | 本次核验未通过。附各项实测与要求，未知位置明确提示未收到组件坐标。 |
| 真空零点能发生器 | 将这微弱的量子泡沫能量汇聚成足以扭曲时空的洪流 | 通过原初发电协议提取零点能。引擎连接、编程电路与并行读数见独立行。 |
| 归墟地址 | 记录的归墟主机不存在或未成型 | 记录地址处未找到已成型的归墟视界枢核。核对地址和现场结构。 |
| 工程重大里程碑 | 晋升状态与阶段名称 | 根据同站点 T13 或 Ω 回执显示工程阶段、已确认成果、贡献感谢、发布机构与可用完成时间。 |

## 语义边界及待确认事项

- 空想技术中心与文明档案独立登记的空想研究中心具有不同归属。使用者确认「恒星工程部·摘星工程」署名，现有 `stellar_engineering` 和 SED 保持数据及历史识别。目前没有可由游戏断言的集团正式入会事件，首次入职以实训接入为准。
- 保留早期资料的正式名称、搜索别名与注册 ID。项目世界观时间线中已有空想纪年、科技阶段及跨文明关系，声明资源只采用用户提供与已确认资料。候选宣言发布日期及批准状态尚待发布主体确认。
- 结构认证只能显示服务端返回的坐标、组件样本或区块状态。升级候选位置与结构异常位置各有独立语义。训练的模拟结构验证与真实设备管理权限分别由现行系统确认。
- FTBQ 的玩家或队伍身份、Minecraft 按键及模组兼容术语有技术用途。角色对白、旧搜索别名和私人笔记保留来源。旧版商店、存档编辑、若干机器注册 Tooltip 与旧 Jade 供应器仍有历史文案和繁中回退；后续按实际入口分批迁移。
- 尚缺可归因、可归档的正式归墟竣工和以太相工程文明里程碑回执。主动离开探索没有集团侧专用事件。关怀可用于暂停与恢复，保留主动结束的选择和相关架构边界。

## 验收

- **文本审查**。执行 `python -B .github/check_guidance_text.py`，覆盖 6,554 个语言键、40 份 UKN 资源、93 页 GuideME，0 个结构错误。另执行 `python -B -m unittest discover -s .github -p 'test_check_guidance_text.py'`，6 项通过。2 处《摘星者》的既有搜索别名已按兼容目的复核。旧资源仍有 3,392 条繁中回退。
- **Forge 1.20.1**。Gradle 8.8 与 JDK 21 执行 `build verifyModJar --offline --no-daemon`，退出 0。JUnit 2,978 项，2,977 通过、1 跳过、0 失败，其中包含三语 UGE 解析及致谢旧回执兼容。Rust 8 项通过，GTBSS 验证 5 个结构。发行包与工作区 131 份指南、语言、宣言 SVG 及品牌资源逐字节一致，隔离客户端安装包与发行包 SHA-256 一致。[构建日志](../../tmp/narrative-forge-anchor.log)
- **NeoForge 1.21.1**。Gradle 8.8 与 JDK 21 执行阅读器 `build --offline --no-daemon`，退出 0。37 份抽检的共享语言、正文及 SVG 资源与 Forge 工作区文件一致。[构建日志](../../tmp/narrative-neoforge-build.log)
- **Forge 实机**。最终包在隔离存档通过 22 项操作断言。覆盖公开命令、候选封面和正式英文标题、首读开场、跳过、同一页面手动重播、低动效、关闭自动开场、GUI Scale 2 与 4、旧读点下的明确章节定位、重复请求同一锚点、价值观和以太相档案跳转以及关闭可选人文提示。1280 × 720 下核对了中文封面与正文。客户端与集成服务器保存后退出。独立 NeoForge 客户端、繁中与英文不同 DPI 的视觉测试待补。[实机日志](../../tmp/humanistic-forge-acceptance/client-anchor-out.log) · [开场](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-anchor-intro-scale2.png) · [四倍缩放封面](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-anchor-cover-scale4.png) · [显式章节定位](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-anchor-chapter-scale4.png)
- **Forge 观测采样**。GUI Scale 2 阶段的 UKN 采样 CPU 帧时 P50 / P95 为 1.71 / 2.72 ms，读取和跳转后的累积样本为 0.39 / 0.77 ms。两次报告的 UKN 分配分别为 186,551 和 93,616 字节/帧。客户端进程从正文采样开始至退出共 10 个系统样本。工作集为 7,305–7,728 MiB，专用 GPU 内存为 159–543 MiB，进程 3D 引擎利用率观测峰值为 23%。样本含整合包、页面切换及退出，只有绝对读数；同配置的版本间性能差值、长时显存和物理高 DPI 待独立验收。[进程采样](../../tmp/humanistic-forge-acceptance/anchor-reader-telemetry.csv)
- **离屏 SVG**。使用项目 UUK 和 Skija 的原生实现加载动态 SVG，诊断 0。480 × 260 离屏 CPU 栅格在 60 帧预热后取 180 帧，中位 0.129 ms、P95 0.229 ms，确认星空揭示和淡出。此测量范围为 SVG 栅格，游戏内 GPU、全局内存与多场景基线另行验收。
- **发行包**。Forge `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 `285a155f5004ab02c0d0a07edbd46125a9b94741a3797c78e51442d752e95bcc`。NeoForge `neoforge-1.21.1/build/libs/uge-neoforge-1.21.1-1.0.0.jar`，SHA-256 `01dd10ecef8e0bdd354123ac5d67fd640a0ccd8e3f9a90b7d7329721acb52ada`。

## 第二轮复验与文案迁移

### 文本与入口

| 范围 | 修改与依据 |
| --- | --- |
| 旧版 Jade | `EternalGregTechWorkshopInfoProvider`、`DShanhaiAENetworkInfoProvider`、`SelfSynthesisChamberInfoProvider`、`MatterCopierInfoProvider`、`BHCInfoProvider`、`HubInfoProvider`、`ModuleBaseInfoProvider`、`NineIndustrialInfoProvider`。新增三语标签、状态和工坊升级效果。保留原 NBT 字段与类型，AE 输出模式使用现有 `outputModeId` 并兼容旧文本，自合成仓新增类型 ID 和隐藏数量并兼容旧 `types`。工坊计时写为成型累计时间，按 72,000 刻换算为 1 h。定增机器每 20 刻触发一次复制检查，上限按单批呈现，物品用件数、流体用 mB。 |
| 商店导览 | `ShopWelcomeScreen`、`ShopSettingsScreen`、`ShopWizardCommand`。将导览正文、三页说明、启用设置、本机偏好及重置反馈迁入三语资源。复用既有操作练习入口。全局停用、个人配置与服务端回执分别表述。 |
| 存档编辑器 | `ShanhaiSaveEditCloseConfirmOverlay`、`ShanhaiSaveEditText`。用完整三语句表达丢弃后果，暂存数量作为模板参数，分别显示读取中、无更改和已有更改。保留关闭、返回和暂存行为及原有旧资源键。 |
| 主动结束探索 | `ArchivePages.kt`、`StellarEngineeringArchive.kt`。集团档案提供「结束本次探索」。在阅读器关闭完成后，按本机关怀设置显示一条告别寄语。常规返回与内部跳转保持原入口，主动告别使用既有寄语资源、无需同步或归档。 |
| 实训文本对照 | 按工作区已更新的考核事件补齐 T1 诊断、修复、复扫、研究、认证、晋升、采集和停机的三语说明。实训英文署名采用 `Project Star Harvester`。本轮文本仅对齐已存在的考核数据。 |
| 以太相术语 | `WORLDVIEW_TERMINOLOGY.md`、`TECHNOLOGY_ETHICS.md` 同步已确认的可运行控制器、配方输出及最近结算读数。旧 `_preview` 注册 ID 继续用于兼容。工程投产、正式文明里程碑和贡献人员仍缺权威回执。 |
| NeoForge 可读性 | `NeoGuideScreen.kt` 修复正文被默认屏幕模糊覆盖。阅读器先绘制自己的不透明背景，再绘制正文与控件。第一轮断言全部通过时仍可从截图观察到正文模糊，第二轮用语言重载结束后的帧缓冲截图直接核对修复。 |

| 场景 | 原文 | 修订后的表达 |
| --- | --- | --- |
| 工坊计时 | 运行时间 | 成型累计时间。 |
| 定增上限 | 每刻上限 | 单批上限。数值和运行周期沿用设备。 |
| 存档编辑器 | 真的要关闭这个面板吗？ | 关闭存档编辑器？关闭会丢弃暂存的更改。存档不会写入这些更改。 |
| 商店启用设置 | 仅 OP 可配置。保存到服务端 config，所有玩家（含 OP）停止使用商店。 | 禁用后，服务器上的所有玩家均无法使用商店。只有 OP 可以修改此设置。 |

新增 206 个三语键。补齐 114 个既有繁中键，剩余 3,278 个旧键沿用现有回退规则。Jade 本批核对 79 处静态调用的参数数量，移除八个供应器中 71 处直接传入字面组件的中文显示文案。FTB Quests 动态任务与运行诊断、工坊和定增的上游诊断、原初模块条件错误仍需上游提供稳定的状态 ID 和参数。用户自定义名称保持原样。

### 权威事件与专服验证

- 归墟链路成功可以归因本次执行绑定的员工。视界枢核成型、重连和模块状态可以反复变化，现有数据只证明设备与链路状态。归墟正式竣工的范围、贡献人和文书签发条件待确认。
- 以太相跃迁只有匹配并成功交付产物才更新 `lastCompletionTick`。该值同步给界面，随结构失效清除，能证明当前会话中本机最近的成功结算。正式文明里程碑仍需定义范围及可归因、可持久化的签发条件。
- Forge 47.4.16 隔离专服用两个独立 `FakePlayer` UUID 驱动真实生产命令，12 条断言通过。非拥有者提交的扫描与晋升请求被拒绝，拥有者的异步认证与 Ω 晋升成功，重复晋升拒绝。关服回读确认认证和晋升在同一站点均为游戏刻 1,216,284，准确扣除现行 Ω 成本，未创建访客账本，也未补造旧 T13 的签发刻。生产 UKN 投影仅给实际站点生成一份 Ω 文书。专服使用第一轮已验证 Forge 包，PID 56928 已退出且监听端口已关闭。真实双客户端的菜单网络回执另待验收。[专服日志](../../tmp/narrative-dedicated-receipt-qa/server-confirmed-out.log) · [NBT 回读](../../tmp/narrative-dedicated-receipt-qa/verified-world.log) · [UKN 投影](../../tmp/narrative-dedicated-receipt-qa/verified-ukn-projection.log)
- 实训、认证与致谢 25 项定向测试通过，覆盖十章配置与引用、选定模拟操作及账户隔离。全部十章逐关操作和双客户端实际菜单还需验证。[实训专项日志](../../tmp/narrative-dedicated-receipt-qa/training-core-tests.log)

### NeoForge 独立阅读器复验

- NeoForge 21.1.251 / Minecraft 1.21.1 在 1280 × 1000 帧缓冲下通过 84 项实机断言。覆盖三语公开命令、GUI Scale 2 和 4、语言切换、技术章节定位、通过实际富文本链接进入文明价值观、返回时恢复原位置、拒绝无效锚点。9 张截图均在语言重载遮罩退出后取得，正文可读。英文四倍缩放的单行工具栏继续使用截短显示，封面及正文可完整阅读。独立阅读器覆盖共享文档和链接，Forge 专用开场与工程功能由 Forge 复验。实机退出码 0。[运行日志](../../tmp/humanistic-neoforge-acceptance/packaged-client-out.log) · [繁中修复前](../../tmp/humanistic-neoforge-acceptance/screenshots-before-reader-fix/zh_tw-technology-scale4.png) · [繁中修复后](../../tmp/humanistic-neoforge-acceptance/screenshots/zh_tw-technology-scale4.png)
- NeoForge 最终 `build` 退出 0，发行包 `uge-neoforge-1.21.1-1.0.0.jar` SHA-256 为 `c3b9657dacf7f42e4efcccded0d6a45c4f6a6f068d9528d3c789fe6d8624cfba`。与实测包 `0d0ccf8e…` 的 919 个条目逐字节比较，差异只涉及三语文件中的 Forge 实训与 Jade 键。三语文件与本轮工作区内容逐字节一致。[最终构建](../../tmp/narrative-followup-neo-locale-sync.log)

### Forge 发行与客户端复验

- Forge 全量构建和 `verifyModJar` 退出 0。JUnit 共 2,981 项，2,980 通过、1 跳过；Rust 8 项通过，GTBSS 核验 5 个结构。并行编辑的考核一度因 T0 提前消耗可及储量而停在采集目标，保留全部考核条件并核对已同步的课程配置后，两条研究路径均完成。此次文本工程根据新考核数据修订了说明。[全量构建](../../tmp/narrative-followup-forge-release.log) · [实训对照](../../tmp/narrative-dedicated-receipt-qa/assessment-reserve-controls.log)
- Forge 隔离实机通过 19 项断言。覆盖英文商店五页、GUI Scale 2/4、存档编辑暂存计数的客户端插值、通过公开命令和集团页主动结束探索、启用关怀时仅显示一条告别、关闭关怀后照常结束、常规 Esc 返回及再次进入。实机运行包 SHA-256 `8e40c6e2a9fd8f05b78e65e8214d894e1e15a74179259cdb8c4226c55e8f33fa`。PID 57988 的客户端与集成服保存后退出 0。Jade 各设备面板及存档编辑器的实际丢弃操作保留为分项视觉验收。[Forge 实机](../../tmp/humanistic-forge-acceptance/followup-out.log) · [商店偏好 4 倍缩放](../../tmp/humanistic-forge-acceptance/screenshots/narrative-followup-shop-preferences-en-scale4.png) · [英文宣言 4 倍缩放](../../tmp/humanistic-forge-acceptance/screenshots/narrative-followup-declaration-en-scale4.png)
- 同步并行更新的训练资源后，`releaseJar verifyModJar` 退出 0。Forge 最终发行包 `gt_shanhai-4.9.5.Alpha.4.jar` SHA-256 `7bc96aacd32aec8565e77d3b67191d6f2e5d7569e796b697b3011ccbf1523104`。13 份抽检的语言、指引与课程资源和工作区逐字节一致。55 个本轮相关类文件、商店导览、存档编辑确认、Jade 及人文提示键与实机运行包一致。[最终打包](../../tmp/narrative-followup-forge-locale-sync.log) · [发行包核对](../../tmp/narrative-followup-forge-release-verification.log)
- 本轮文本审查覆盖 6,832 个语言键、40 份 UKN 资源及 93 篇 GuideME。结构错误为 0，审查工具的 6 项回归通过。两条文档警告来自旧搜索别名，实训关怀相关的人称审阅项来自入职及结业寄语、修复反馈和实践致谢，按相应场景保留使用「你」。

## 人文事件对照

事件 ID、机构签名、本地化键与宣言章节由 [EngineeringRecognition.Event](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/EngineeringRecognition.java) 定义。工程事件使用 `gt_shanhai.engineering.recognition.<ID>`，UKN 回访与告别复用寄语库现有的欢迎与告别主题。以下「实训」为客户端模拟学习记录，「现场」为真实设备与服务端工程记录。

| 事件 ID | 主题及章节 | 触发和重复规则 | 呈现、优先级与复看 |
| --- | --- | --- | --- |
| `induction` | 欢迎和知识 · 知识章 | 每账户首次成功启动实训。欢迎页浏览可随时退出。 | 实训可选提示及历史。集团。 |
| `practice_resumed` | 修复和再开始 · 失败章 | 已受阻的实训经实际修复或通过复扫恢复，诊断确认为正常。共用实训的 160 刻防重复门限。 | 实训可选提示及历史。重工。 |
| `training_complete` | 独立实践和劳动 · 劳动章 | 每账户首次独立考核达标且本地结业记录写入成功。 | 实训可选致谢与可主动阅读的结业文书。重工。 |
| `field_practice` | 现场核验 · 劳动章 | 设备达到目标阶段，且同阶段认证有效。随对应实践状态展示。 | 现场实践页中等篇幅可选致谢。摘星工程。 |
| `certification`、`certification_retry` | 核验及失败 · 技术章、失败章 | 通过使用当前有效结构或系统认证回执；未通过使用核验结果。 | 诊断之后的简短可选关怀。重工。 |
| `research`、`all_finite_research`、`experiment` | 研究和知识 · 知识章 | 分别使用研究等级变化、当前规则要求的一次性研究集合、已完成实验报告。 | 结果区简短提醒或中等篇幅致谢。摘星工程。 |
| `project_progress`、`project_complete` | 施工和贡献 · 劳动章 | 分别从本阶段实际施工记录、工程完工状态读取。 | 工程页可选反馈与致谢。摘星工程。 |
| `project_paused`、`project_resumed`、`work_paused`、`work_resumed` | 休息和继续 · 时间章 | 工程暂停或恢复成功，或设备开关实际改变。 | 短提示。摘星工程。 |
| `final_stage`、`omega` | 摘星里程碑 · 劳动章、未来章 | 从同一站点 T13、Ω 成功晋升回执取得实际世界刻。 | 复用里程碑演出与 UKN 正式文书。点击文书中的章节标题可直达宣言。恒星工程部·摘星工程。 |
| `guixu_link` | 归墟设备接入 · 技术章 | 玩家实际完成一条新的归墟链接绑定。 | 一条可选短致谢。空想技术中心·归墟工程。 |
| `nexus_return`、`exploration_ended` | 欢迎、告别和选择 · 知识章、自由章 | 回访读取本机已有的公开阅读记录；告别由显式结束成功后的回调触发，每次一条。 | 中等欢迎语或简短告别。集团。由本机关怀开关控制。 |

普通提示随本机关怀开关显示。设备诊断、训练结果、操作状态、安全说明以及已有正式工程档案始终可读。工程现场文书的回看来源为服务器回执。实训历史保存本机曾出现的关怀事件，适用对应模拟档案。

## 十五项交付核对

| 项目 | 交付与证据 |
| --- | --- |
| 1. 宣言资源 | [简中原文](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/humanistic_declaration.md)为候选正文 R01，另有繁中和英文。去除资源元数据、阅读说明和章节锚点后，标题、章名、正文、英文题字及署名共 134 个非空行，与随工程保存的候选正文对照一致。 |
| 2. 十二项价值 | [价值档案](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/civilization_values.md)提供十二项分别定位的条目。与宣言、摘星工程、归墟和以太相引擎的公开档案互引。 |
| 3. 寄语数量 | 11 个主题各有短、中、长完整文案，共 33 条、99 个三语值。事件的状态、致谢和署名采用独立语言键。 |
| 4. 致谢范围 | 见[事件对照](#人文事件对照)。归墟现覆盖可归因的实际链路绑定。以太相引擎目前可核对设备结算；正式竣工或个人贡献文书待确认依据。 |
| 5. UKN 索引与阅读 | 游戏中使用 `/ukn gt_shanhai:humanistic_declaration` 自由打开，或从集团档案进入。共享阅读器提供目录、锚点、全文检索、术语、文字选择、标注、笔记、收藏、历史和全屏布局。初次档案与显式锚点跳转已有实机记录；私人笔记从创建到跨会话恢复仍需逐项复验。 |
| 6. 动画与动态 SVG | Forge 开场依次呈现档案接入、文明引言和正式标题。支持跳过、重复默认直读、手动重播、关闭和低动效。动态图形沿用 UUK/Skija，既有实机与离屏检查见前文。 |
| 7. 科技树与入职 | 摘星者 T13、Ω 详情可打开宣言章节。归墟与以太相引擎工程页说明影响与责任。入职导览与实训连接公开档案，实际考核依据是已验证的操作与工程条件。 |
| 8. 典型文本 | 本轮将「欢迎加入恒星巨构工程」改为「欢迎来到恒星工程实训。选择训练章节后，可在模拟环境中操作设备。」写入失败明示「实训记录未能写入。本次考核结果仍保留，可再次提交。」历次设备、商店与 Jade 文本对见前文。 |
| 9. 一致性审查 | 对 46 页 GuideME 指引和关键工程、认证、Jade、Tooltip、科技树、实训与加载页面作上下文审阅。旧设备及外部模组动态诊断继续按来源审查，具体缺口见 [TODO](../../TODO.md#寰宇联合叙事与人文工程)。 |
| 10. 术语及本地化 | 机构名使用 Universe United Group，身份用 Employee 和 Fellow member。公开档案三语共享稳定 ID、状态、版本及锚点。现有 3,278 个旧键沿用既定繁中回退。 |
| 11. 字体、布局与交互 | Forge 和 NeoForge 的实际分辨率、GUI Scale 和语言范围见各轮验收。物理高 DPI、多屏和独立阅读器英文工具栏截短仍列入复验。 |
| 12. 性能 | 保留 UKN 长文索引、可视区域绘制和布局缓存，正文沿原解析路径。动态 SVG 离屏及 Forge 进程采样见前文；当前包的两份公开文档同期样本见下节。 |
| 13. 未定设定 | 集团历史上的批准及发布日期、归墟正式竣工与以太相文明里程碑的范围、机构和贡献归属待确认。首次正式加入集团和首次独立完成现场工程仍缺对应权威凭据；实训与设备事件采用各自可核查的事实。 |
| 14. 构建与运行 | Forge 包和 NeoForge 独立阅读器的构建、资源逐字节校验、隔离客户端、专服与自动测试证据见各轮验收。 |
| 15. Markdown 封存 | 本专案包含文件导览、文本前后对照、事件权威来源、项目规范、三语、实机截图与性能证据。 |

## 事件接入与发行复验

- 使用同一事件定义接通实训起始、恢复、结业、UKN 回访及显式告别。实训进度按客户端账户保存。失败的磁盘写入保留可提交的练习状态，结业只在写入成功后生效。测试以文件占用目录路径制造失败，移除阻碍后同一实例成功重试并回读。旧档案的首次开始状态由原欢迎页状态迁移。正式摘星文书中的宣言章名来自已加载的公开档案。
- 文案审查覆盖 6,836 个语言键、40 份 UKN 资源和 93 篇 GuideME，结构错误为 0，审查工具 6 项通过。事件键、署名及章节锚点纳入检查。对具有贬损、效忠与强迫迹象的三语资源和显示源文件按用词筛查，再结合上下文检查命中项。设备耗材、技术级别和宣言所反对的行为按实际语义保留。仍有旧工程 Tooltip 与 Jade 使用中文固定标签，例如普通质量发生器与配方类型样板仓的代理状态，见 [TODO](../../TODO.md#寰宇联合叙事与人文工程)。
- Forge 1.20.1 的 JUnit 共 2,981 项，2,980 通过、1 跳过、0 失败，Rust 8 项通过，GTBSS 验证 5 个结构。Forge 和 NeoForge 各有 43 份 UKN、语言及 SVG 资源与源码逐字节一致。[Forge 构建](../../tmp/humanistic-cover-anchor-build.log) · [Forge 发行核验](../../tmp/humanistic-cover-anchor-release.log) · [NeoForge 构建](../../tmp/humanistic-integration-neo-build.log)
- Forge 在发行包 `581d6f93…` 上重做实训和阅读器验收。实训日志有 38 次断言通过，覆盖首次开场、关怀设置、首次实践、第二课不重发、真实模拟运行、自检、修复、复扫、续训及演示和服务端科研记录隔离。阅读器与商店日志有 21 次断言通过，覆盖英文 GUI Scale 2/4、公开入口、集团页主动结束、关闭关怀、Esc 返回及直达关联档案。两次进程与集成服均退出 0。[Forge 实训日志](../../tmp/humanistic-integration-training-out.log) · [首次实践截图](../../tmp/stellar-training-refactor-qa/verified-client/screenshots/humanistic-integration-training-focus.png) · [Forge 阅读日志](../../tmp/humanistic-integration-reader-out.log)
- NeoForge 21.1.251 的本轮发行 JAR `3de196c0…` 在独立客户端重跑三语公开命令和锚点验收。84 条断言通过、9 张帧缓冲截图、退出 0。[NeoForge 实机](../../tmp/humanistic-neoforge-acceptance/humanistic-integration-out.log)

### 正文性能对照

Forge 47.4.16 在同一隔离实例、同一会话、1280 × 720、GUI Scale 4、英文与标准布局下，两份公开文档各预热 2.4 秒后静置采样 16 秒。进程表各取 9 个样本，UKN 使用每段末尾 512 帧。此对照使用封面补充前的发行包 `581d6f93…`，采样位置为正文，未包含封面动效。两页内容与采样顺序不同，CPU、GPU 和内存的进程读数同时包含客户端世界、整合包和集成服务器。[UKN 帧时](../../tmp/humanistic-integration-reader-out.log) · [进程计数](../../tmp/humanistic-integration-reader-metrics.csv)

| 观测项 | 文明价值观 · 生命尊严 | 人文宣言 · 关于技术 |
| --- | ---: | ---: |
| UKN CPU 帧时 P50 / P95 | 0.28 / 0.37 ms | 0.28 / 0.39 ms |
| 客户端总体帧时 P50 / P95 | 1.40 / 1.92 ms | 1.36 / 2.76 ms |
| UKN 平均渲染分配 | 73,772 B/帧 | 80,232 B/帧 |
| 进程 CPU 每秒累计时间 | 6.84 CPU·s/s | 7.28 CPU·s/s |
| 进程工作集区间 | 7,677–7,718 MiB | 7,579–7,676 MiB |
| 3D 引擎利用率峰值 | 25% | 29% |
| 专用 GPU 内存区间 | 553 MiB | 538–553 MiB |

采样期间两页的文本布局计数均无新增缓存查询或未命中。开场 SVG 的离屏样本及长文读取的旧版观测参见前文。封面动效单独纳入本轮画面验收。

### 正式封面与低动效

[Forge 档案封面](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)复用开场的星图 SVG，使用公开寄语库的「星空与未来」短文案。图景在封面内部按可见区域裁切，正常动效按 SVG 时间轴揭示后静止，低动效直接呈现末帧。关闭矢量效果时继续呈现档案元数据、品牌标识、官方标题及寄语。正文版式、语言资源和文档内容沿原阅读入口加载。

稳定入口 `doc:gt_shanhai:humanistic_declaration#declaration-cover` 沿用三语锚点。Forge 将它定位到正式封面的布局块，供实训入口、目录、命令与对读窗口复用。正文标题仍保留自身的可选择文本。首次画面复核发现此前锚点落在封面下方，修正后以布局块偏移量和截图共同核验。

- Forge 最终发行包 `gt_shanhai-4.9.5.Alpha.4.jar` SHA-256 为 `1199bf16e8e9c708acfcb34c2024c05865e07b478dda5f101941ff44544a99f3`。以此包在 1440 × 1000 复验 7 条操作断言，覆盖真实 GUI Scale 2/4、低动效、读取中切换矢量效果、封面定位与同档案技术章节定位。已目视检查 4 张帧缓冲截图。封面中英文标题、候选状态、档案号、版本及寄语可读。客户端与集成服退出 0。[最终 Forge 日志](../../tmp/humanistic-integration-cover-out.log) · [低动效封面](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-verified-cover-vector-enabled.png) · [关闭矢量](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-verified-cover-vector-disabled.png) · [标准动效封面](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-verified-cover-vector-normal-motion.png) · [章节直达](../../tmp/humanistic-forge-acceptance/screenshots/humanistic-verified-cover-technology-chapter.png)
- 同一会话保持 GUI Scale 4 与低动效，封面矢量开关两态各测 8.5 秒。开启时 UKN CPU 帧时 P50 / P95 为 0.73 / 1.04 ms、100,793 B/帧；关闭时为 0.36 / 0.50 ms、96,670 B/帧。两态文本布局计数均无新增缓存未命中。五个进程样本中，专用 GPU 内存分别为 587 MiB 和 576–587 MiB，3D 引擎利用率峰值分别为 22% 和 30%，工作集为 7,695–7,715 MiB 和 7,653–7,686 MiB。运行按开启后关闭的顺序采样，进程读数包含集成服及世界后台活动，适合作为该次运行的范围记录。[封面两态进程样本](../../tmp/humanistic-integration-cover-metrics.csv)
