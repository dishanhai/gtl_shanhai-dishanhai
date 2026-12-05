# 摘星者程式体积与源码审计

2026-12-05 · Forge 1.20.1 · GTSH 4.9.6-Alpha.1

七项发现已在后续的 Forge 候选包修复。旧存档迁移、坏档保全、定向回归与隔离客户端结果见[本轮修复记录](#audit-fixes)。

**StellarResearchWorkspace.kt 同时居源码与压缩字节码首位**。该文件有 291,934 B 源码，编译得到 25 个 class，合计 570,515 B，压入运行包后占 212,664 B。前五名合占本次 JVM 清单压缩体积的 24.0%。

**优先处理演化账本的读档校验。** 当前代码会把部分类型错误的字段读为空值或零值，下一次正常提交可能覆盖原有站点或库存。本轮另记录了四项 P2 风险与两项 P3 质量问题，各附源码位置和验收办法。

## 取样与归属

- 运行包为 [gt_shanhai-4.9.6-Alpha.1.jar](../build/local/regression-passed/libs/gt_shanhai-4.9.6-Alpha.1.jar)，物理大小 39,982,531 B，SHA-256 为 `71f82bc34ea067be5c10adf93475017d10033f7734824134650a435dbe1ed623`。核对同目录构建清单的哈希和 regression-passed 标记。另有同版本 compile-only 包，哈希不同。本表固定使用前者。
- [配套源码包](../build/local/regression-passed/libs/gt_shanhai-4.9.6-Alpha.1-sources.jar) 的 SHA-256 为 `02b931a8f4014474cff5217ce31a989f7879e1cc8dd7965339e7bebff0d772ac`。工作树基底为 `2381f5772b8ac1f406366d01052bf8c823758fc2`，含未提交源码。逐文件与源码包比较结果为 201 份完全相同、2 份存在差异。
- JVM 清单取当前 Forge 的 `common/machine/starlifter`、`client/gui/starlifter` 两包全部 Java/Kotlin，并补入[前次清单](star-lifter-audit-20261203/inventory.csv)的专用客户端与集成源码（含目录外的预览、开屏、网络及 Mixin）。共 203 个文件。文件是统计单位，开屏和预览实现也有其他调用者。另识别 98 个共享入口候选（前次清单或包含摘星者类名、包名、资源 ID 的直接引用），未把注册表、其他装置或通用框架整类大小算入合计。
- 逐项读取运行包中央目录。以 class 所在包与类文件属性 `SourceFile` 匹配源文件，把内部类、匿名类、Kotlin 顶层声明各计一次。对 SourceFile 指向标准库的 `$$inlined$` 类，按同包外部类的 SourceFile 归回调用方。源码 B 取工作树实际字节。字节码 B 和包内 B 取匹配条目的 `file_size` 与 `compress_size`。保留率 = 包内 B ÷ 字节码 B，节省率 = 1 − 保留率。表内按包内 B 排序。ZIP 头、目录、签名与路径开销未摊入，物理包占比用整个 JAR 文件作分母。

## JVM 空间排名

| 范围 | 源文件 | 源码 B | class 数 | 字节码 B | 包内 B | 保留率 |
|---|---:|---:|---:|---:|---:|---:|
| 机器与终端 Kotlin | 68 | 1,504,885 | 507 | 4,671,156 | 1,823,943 | 39.0% |
| 机器与终端 Java | 61 | 824,421 | 182 | 1,493,919 | 566,702 | 37.9% |
| 渲染、开屏与集成 | 57 | 597,492 | 184 | 1,179,821 | 493,197 | 41.8% |
| 客户端界面 | 17 | 184,825 | 60 | 367,608 | 153,360 | 41.7% |
| 合计 | 203 | 3,111,623 | 933 | 7,712,504 | 3,037,202 | 39.4% |

上述 JVM 条目占整个物理 JAR 的 7.6%。

| 包内排名 | 源文件 | 源码排名 | 源码 B | class 数 | 字节码 B | 包内 B | 保留率 |
|---:|---|---:|---:|---:|---:|---:|---:|
| 1 | [StellarResearchWorkspace.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt) | 1 | 291,934 | 25 | 570,515 | 212,664 | 37.3% |
| 2 | [StellarEngineeringArchive.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt) | 2 | 146,254 | 42 | 399,044 | 151,486 | 38.0% |
| 3 | [ArchiveGuidePage.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt) | 6 | 106,195 | 31 | 359,947 | 134,063 | 37.2% |
| 4 | [StellarWorkbench.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt) | 5 | 117,512 | 33 | 301,305 | 118,985 | 39.5% |
| 5 | [StellarTrainingDesk.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt) | 3 | 126,857 | 16 | 291,313 | 112,936 | 38.8% |
| 6 | [ArchiveDesign.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveDesign.kt) | 10 | 55,830 | 15 | 163,531 | 67,252 | 41.1% |
| 7 | [ArchivePages.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt) | 8 | 58,910 | 13 | 177,846 | 65,757 | 37.0% |
| 8 | [StarLifterTerminalView.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java) | 4 | 123,591 | 9 | 165,451 | 65,261 | 39.4% |
| 9 | [StellarTrainingCourse.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingCourse.kt) | 30 | 23,110 | 23 | 142,181 | 54,951 | 38.6% |
| 10 | [StellarResearchGraph.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchGraph.kt) | 43 | 17,008 | 27 | 138,226 | 53,610 | 38.8% |
| 11 | [StellarResearchCanvas.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchCanvas.kt) | 21 | 35,429 | 13 | 126,431 | 49,681 | 39.3% |
| 12 | [StellarResearchVectors.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchVectors.kt) | 22 | 31,540 | 11 | 122,014 | 47,823 | 39.2% |
| 13 | [StellarTrainingSession.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSession.kt) | 15 | 42,373 | 8 | 127,384 | 47,235 | 37.1% |
| 14 | [StellarEvolutionRuntime.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java) | 7 | 75,362 | 8 | 125,989 | 42,188 | 33.5% |
| 15 | [StellarEngineeringCertification.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringCertification.kt) | 40 | 17,897 | 17 | 109,782 | 40,971 | 37.3% |

整个模组命名空间另有 2 个 class 没有 SourceFile 属性。两个无属性条目均为 Chicory 生成类，列入 Rust 小计。

配套源码包与工作树字节不同的两个文件为 [StarLifterRefraction.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java)、[StarLifterProfile.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterProfile.java)。两行源码 B 取工作树，字节码 B 与包内 B 仍取上述固定运行包。

## Rust、结构与资源

| 包内归属 | 条目 | 入 ZIP 前 B | 包内 B | 保留率 |
|---|---:|---:|---:|---:|
| Rust 经 Chicory 生成的 6 个 class 与 1 份元数据 | 7 | 127,012 | 44,628 | 35.14% |
| 声音 | 40 | 606,403 | 565,777 | 93.30% |
| 纹理、SVG 及附带元数据 | 203 | 141,390 | 82,120 | 58.08% |
| 多方块结构 | 1 | 137,579 | 59,742 | 43.42% |
| 模型、方块状态和战利品 | 92 | 498,312 | 54,550 | 10.95% |
| 着色器目录 | 21 | 78,612 | 23,445 | 29.82% |
| 其他工程数据等 | 18 | 57,759 | 10,646 | 18.43% |
| 指南 | 5 | 6,041 | 2,545 | 42.13% |
| 路径含 `star_lifter` 的非 class 资源小计 | 380 | 1,526,096 | 798,825 | 52.34% |

- **结构文件在源码树里最大。** 原始 JSON 为 4,935,290 B，编译成 137,579 B 的 `.gtstructure.bin`，入包后为 59,742 B，相当于源文件的 1.21%。旧结构夹具 `assets/gtladditions/structures/multiblock/star_lifter.bin` 没有进入该包。[构建规则](../gtbss.gradle#L120)
- **直接资源的包内空间以声音为主。** 取 JAR 内名称含 `star_lifter` 的非目录、非 class 条目，得到上表 380 项。两个最大的直接声音是 `stellar_resonance.ogg`（98,131 → 96,339 B）和 `rotation.ogg`（66,221 → 64,827 B）。混沌也使用部分同名资源，评估删除收益时需检查调用者。[声音事件表](../src/main/resources/assets/gt_shanhai/sounds.json#L2)
- **Rust 有独立的编译成本。** `star_lifter.rs` 只有 22,093 B，构建将 Wasm 转为 Chicory JVM 实现。上表 44,628 B 包含生成的运行支持类，已与手写 JVM 清单去重。两项代码合计 **3,081,830 B**，约占整个 JAR 的 **7.71%**。其中最大的生成条目是 `StarLifterModuleMachineFuncGroup_0.class`（58,966 → 23,308 B）。[Rust 源码](../src/main/rust/star_lifter.rs) · [编译入口](../src/build/java/CompileStarLifterWasm.java#L11)

### 共用场景、实训与开屏的额外条目

以下各组与 380 个直接路径条目互斥。科研和终端通过场景系统选择配乐，彩蛋开屏通过声音注册表选择音频。全模组聚合的语言、Markdown、事件和配方二进制档未按源文件大小分摊。[场景音频](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/UniverseAmbience.kt#L46) · [彩蛋开屏声音](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningAudio.kt#L29) · [旧基准用途](../build.gradle#L567)

| 资源组 | 条目 | 入 ZIP 前 B | 包内 B | 保留率 |
|---|---:|---:|---:|---:|
| 科研、终端场景配乐 | 2 | 811,391 | 804,153 | 99.11% |
| 认证、练习和实训环境音 | 3 | 257,824 | 232,000 | 89.98% |
| 背景、科研节点和玻璃着色器 | 9 | 21,044 | 7,502 | 35.65% |
| 恒星和远景 GLSL 包含文件 | 8 | 44,414 | 14,015 | 31.56% |
| 黑体光谱、参数与半径表 | 3 | 16,716 | 5,677 | 33.96% |
| 旧科研天空 GPU 基准 | 3 | 9,630 | 3,223 | 33.47% |
| 实训与入职课程 | 2 | 17,935 | 3,145 | 17.54% |
| 工业遗产进度 | 6 | 3,218 | 1,392 | 43.26% |
| 两份配方界面和开采配方 | 3 | 30,664 | 2,795 | 9.11% |
| 开屏、品牌与系列图标（star_harvester） | 20 | 102,036 | 39,084 | 38.30% |
| 彩蛋开屏模型、着色器及界面图（skeleton） | 8 | 831,930 | 554,394 | 66.64% |
| 彩蛋开屏声音（culture.scene_01.* 事件） | 20 | 379,109 | 365,502 | 96.41% |
| 扩展条目合计 | 87 | 2,525,911 | 2,032,882 | 80.48% |

在上述直接与扩展资源中，包内最大的三个独立条目是科研配乐 `sounds/universe_score/stellar_research.ogg`（445,670 B）、开屏背景 `textures/gui/culture/skeleton/dungeon.png`（424,537 B）、终端配乐 `sounds/universe_score/stellar_terminal.ogg`（358,483 B）。这三项均已在资源表中计算。

## 源码质量与防御性审查

本次审查沿账本加载与提交、服务端连接命令、登录与跨维同步、客户端资源重载、实训保存、终端输入以及 Rust 桥接路径展开。空间排名覆盖上列全部文件，下面的结论来自对具体调用链的静态核对。P1 表示可能永久损失持久化数据，P2 表示有条件的功能、隔离或资源风险，P3 表示维护或规模增长时的成本。

### P1 · 可解码的错型账本可能覆盖原有数据

站点集合和库存列表使用 `getList`，缺项或类型不符时可得到空列表。金额存在却不是字符串时，`amount` 返回零。这样的账本可能顺利加载，下次正常业务提交会把空站点、空库存或零值作为完整快照写回。恢复日志已有严格校验列表类型的实现。建议在正式账本读入边界按 schema 区分必填、允许缺省与合法空值。读入失败时保留原文件并沿用设施故障处理。回归应覆盖合法空库存、旧档迁移、可解码但字段错型三类，检查拒绝后原档哈希。[StellarEvolutionSavedData.java L738](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L738) · [StellarEvolutionSavedData.java L692](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L692) · [StellarEvolutionSavedData.java L894](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L894) · [StellarEvolutionSavedData.java L340](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L340)

### P2 · 读档恢复的星源连接缺少归属复核

在线连接命令区分母星与自有星源，读档恢复目标时只检查 UUID 存在及数量上限。调度随后按阶段、配方挑选目标，将其真实储量对象交给结算。若损坏或迁移后的存档误连另一位所有者的非母星，两个账户的储量会串用。建议在读档时共用归属判断，保留既有共享母星规则。以自有星源、共享母星及误连其他账户分别验证。触发条件是存档关系异常，本次没有观察到玩家在线越权。[StellarEvolutionCommands.java L310](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L310) · [StellarEvolutionSavedData.java L621](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L621) · [StellarEvolutionSavedData.java L762](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L762) · [StellarEvolutionRuntime.java L939](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L939)

### P2 · 实训档案保存失败后，当前会话仍显示新状态

固定练习目标、清除检查点及记录通知都先改内存，再忽略保存结果。磁盘写入失败时，再次执行相同操作可能被等值判断跳过。此时当前会话看到新状态，重启会读回旧记录。单次尝试记录也忽略保存结果。课程完成路径已有可复用做法，先保存候选进度，成功后才替换内存状态。建议以临时目录模拟一次写入失败，恢复写入后重试，重开档案核对检查点、目标与通知。[StellarTrainingDesk.kt L595](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L595) · [StellarTrainingArchive.kt L207](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L207) · [StellarTrainingArchive.kt L219](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L219) · [StellarTrainingArchive.kt L257](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L257)

### P2 · 维度全量同步缺少整包预算

登录和换维会将该维度的全部装置放入一个包，编码包含每台装置的材料。单机材料有界，但装置数增长会同时增加发送字节和接收端分配。建议先在合法的多站点存档记录包长与同步耗时，再按字节预算分片，保留批次完成时的整表替换语义。验证空维度、跨片装置及同步途中到达的增量。本次未观察到断线。[StarLifterWorld.java L313](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java#L313) · [StarLifterSyncPacket.java L31](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterSyncPacket.java#L31)

### P2 · 科研图集重载缺少输入和像素预算

SVG 与 ID 清单会被完整读入，清单长度决定光栅化高度，每种分辨率都生成一张图。转换期间同尺寸的 BufferedImage 和 NativeImage 同时存在。加载器已禁止外部资源，XML 解析也禁用了 DTD，但合法的大图集仍可推高客户端重载峰值。建议按发行资源的尺寸和扩展余量限定字节数、条目数、总像素，分配前用长整数核算，失败时关闭本批已准备的图像。验收正常图集与略超预算图集的资源重载、旧图集可用性。本次未实测内存耗尽。[StellarResearchVectors.kt L162](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchVectors.kt#L162) · [StellarResearchVectors.kt L352](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchVectors.kt#L352)

### P3 · 全量拓扑替换多次扫描相同装置

新旧列表双向查找外壳，已建立的材料图集又逐个扫描新列表。新旧各 N 台时，最坏比较数随 N² 增长。该问题限定在全量替换，常规视觉增量走单独入口。建议为这一次替换构建索引，保留位置、朝向、开始 tick 和材料容量各自的判断。用 1、32、128 台设施核对标脏区块、图集复用和关闭次数。[StarLifterBlockModels.java L74](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterBlockModels.java#L74) · [StarLifterMaterialRender.java L203](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMaterialRender.java#L203)

### P3 · 最大文件同时承担实训、绘制与输入路由

科研工作区共 4,948 行。实训指令、绘制流程、指针按压与键盘导航都在同一宿主，改动输入顺序可能影响实训和正常界面。优先沿既有 Canvas 和 TrainingDesk 的职责划分输入处理，保留关闭、焦点恢复和实训返回入口。拆分的验收指标是交互回归与职责清晰度，JAR 体积变化应以重建后的条目复测。[StellarResearchWorkspace.kt L151](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L151) · [StellarResearchWorkspace.kt L711](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L711) · [StellarResearchWorkspace.kt L4166](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L4166) · [StellarResearchWorkspace.kt L4449](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L4449)

### 已有保护与待测成本

- 服务端操作入口核对距离、区块、操作权和账本状态。施工在改动目标位置前检查领地。恢复路径在持久化相关存储后清除重做记录，最终写入失败会恢复内存标记。这些约束应纳入后续改动的回归。[StellarEvolutionCommands.java L123](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L123) · [StellarEvolutionCommands.java L554](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java#L554) · [StellarEvolutionSavedData.java L396](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L396)
- 端口事务可能序列化整个改动区块，涉及虚拟盘时还会生成其存储快照。账本压缩写盘、强制刷盘以及区块同步等待均在提交路径。应按交易规模分别量测 tick 耗时与写入字节，并保留崩溃后的恢复语义。目前没有本轮 MSPT 量测。[StellarPortJournal.java L100](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L100) · [StellarPortJournal.java L128](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L128) · [StellarPortJournal.java L170](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L170) · [StellarEvolutionSavedData.java L572](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L572)
- Java 桥为每线程持有独立 Chicory 实例，按批调用 Rust。Rust 对一批点数设有上限。本轮运行宿主 Rust 单元测试 **8 通过、0 失败**。正式包与配套源码包通过 ZIP 全条目 CRC 检查。正式包 SHA-256 匹配构建清单。本次没有重跑 Forge 回归、启动客户端或专服，优先级判断属于源码审查。[Java 桥](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterRust.java#L10) · [Rust 批处理](../src/main/rust/star_lifter.rs#L239)

<a id="audit-fixes"></a>

## 七项修复与回归 · 2026-12-05

以上排名和审计正文保留修复前基线。以下源码行号对应修复工作树。Forge 1.20.1 候选包为 `gt_shanhai-4.9.6.Alpha.1.jar`，SHA-256 为 `303cfbd9c70992c3ea3abd59a44d354983013fbfd44929bb1b71c06c0e8434dc`。[候选包](../build/local/stellar-audit-fixes/libs/gt_shanhai-4.9.6.Alpha.1.jar)

| 项目 | 修复后的行为 | 验证 |
|---|---|---|
| P1 演化账本 | 按旧写入器 `dbfa2c61`、`0d964394` 区分一直必写的集合、金额与后续可选字段。必填项缺失、集合元素错型、金额错型会进入已有故障隔离，自动保存和事务提交受保护。[金额与集合读取](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L691) | schema 1 的恒星序号迁移为稳定 ID。schema 2 的实际格式夹具含账户、站点、19 个煤、41 个铁锭、超出 long 的能源及流水号。两者均经压缩 NBT 文件、自动保存为 schema 3 并用新存储实例重开。三版缺站点集合、错型集合或余额、未知版本与损坏压缩流均有文件级检查。拒绝后比对原始文件字节。[迁移](../src/test/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionLedgerLoadTest.java#L132) · [坏档保全](../src/test/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionLedgerLoadTest.java#L191) |
| P2 星源归属 | 恢复连接与在线连接命令共用站点归属判断，接受本设施的共享母星或所有者自有星源。在线命令继续按当前阶段限制连接。[归属判断](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L491) | 双账户接管同位置后，合法目标完整重开，连到他人非母星的存档被拒绝并保留原字节。[双账户回归](../src/test/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionLedgerLoadTest.java#L222) |
| P2 实训保存 | 清除检查点、记录通知、记录尝试、固定目标均先持久化候选进度，成功后发布。固定失败不跳转到认证。[保存](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L234) · [界面入口](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L590) | 让测试目录临时不可写，逐项检查失败时内存仍为旧状态，恢复后以相同操作重试，重新打开核对四项结果。[重试回归](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingCourseTest.kt#L188) |
| P2 同步包预算 | 登录与换维的全量拓扑按 256 KiB 上限分片，接收端集齐后一次发布，再按顺序处理期间的增量。带材料的周期遥测也分片。网络协议已由 37 升至 38，客户端和服务器须配套更新。[发送](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterSyncPacket.java#L29) · [接收](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterSnapshotInbox.java#L21) | 单台完整 2,505 材料槽编码 7,791 B。128 台全量的四个实际负载分别为 248,404、248,414、248,414、248,442 B。128 条材料遥测分成四包，各 247,194 B。验证了空维度、最后一片前不发布和增量交错。[编解码回归](../src/test/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterVisualStateTest.java#L277) |
| P2 科研图集 | SVG 上限 256 KiB、索引 16 KiB，按长整型在分配前核算单边 4,096 和每组 20,971,520 像素的累计上限。上传使用备用纹理名，整批成功才替换旧图集，失败释放候选。[切换与预算](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchVectors.kt#L66) | 验证发行规格的两组布局、略超预算输入、重复 ID、部分注册失败及随后成功重试。[资源回滚](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchAtlasTest.kt#L25) |
| P3 全量拓扑扫描 | 每次替换分别按名称索引新旧拓扑。音效、外壳标脏和图集复用沿用原有的位置、朝向、开始 tick 及槽数规则。匹配由双重遍历变为两轮建表和线性遍历。[匹配条件](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTopologyIndex.java#L20) | 1、32、128 台分别检查重排、移动、新增、移除，以及纹理保留或释放的判定。[拓扑回归](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTopologyIndexTest.java#L1) |
| P3 科研工作区职责 | 实训目标高亮、指令分发、演示手势和返回实训终端由训练向导处理。工作区保有通用键盘优先级和关闭入口。[实训指令](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingGraphGuide.kt#L106) · [宿主入口](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L154) | 工作区由 4,948 行降至 4,808 行。候选包工作区类族为 210,386 B，向导类族为 9,865 B，两者合计 220,251 B。原工作区类族为 212,664 B。本项改善职责划分，合计包内体积增加 7,587 B。 |

### 验证记录

- JDK 21.0.11、Gradle 8.8、Forge 47.4.16，使用隔离构建目录。摘星者机器、终端界面和预览渲染共 **49 个测试类、259 项通过，零失败、零跳过**。范围含账本加载、端口日志、采集回执、拓扑、资源、科研与实训。已执行 `releaseJar`，并以候选 JAR 的明确路径运行 `verifyModJar`。文本检查覆盖 9,588 个语言键、106 项 UKN 资源和 93 页 GuideME，零错误。[Gradle 日志](../build/local/stellar-audit-fixes/regression.log) · [测试报告](../build/local/stellar-audit-fixes/reports/tests/test/index.html) · [JAR 校验](../build/local/stellar-audit-fixes/verify.log)

- 隔离客户端复制自旧版 `SHDT-TierRoundTrip` 测试世界。安装候选的哈希与验证过的 JAR 一致。24 项不同的交互断言通过（26 条 PASS，含重复检查），日志记录 COMPLETE。覆盖正式科研树、模拟科研树、鼠标和键盘搜索、面板拖动及取消、实训任务推进、Ctrl+F 聚焦、Esc 退焦、训练指令返回终端。集成服完成存盘，客户端退出码 0。旧实例原账本测试前后 SHA-256 均为 `8d6eea95b141b2b2ce4479a4787a50f1d45358dc4236c6885c16e1e1b5c77aa7`。这个世界使用 schema 3，schema 1/2 的迁移证据来自上面的文件级回归。[客户端日志](../build/local/stellar-audit-fixes/client.log) · [实训模拟搜索截图](../build/local/stellar-audit-fixes/client/screenshots/simulated-search.png)
- 128 台分片测量取自实际包编解码。独立专服多人同时换维、高负载下的耗时以及驱动层 GPU 纹理释放次数尚未实测。[后续验收](../TODO.md)

## 完整 JVM 排名续表

<details><summary>其余 JVM 源文件逐项对照</summary>

| 包内排名 | 源文件 | 源码排名 | 源码 B | class 数 | 字节码 B | 包内 B | 保留率 |
|---:|---|---:|---:|---:|---:|---:|---:|
| 16 | [StellarOrientation.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt) | 42 | 17,116 | 14 | 104,040 | 40,316 | 38.8% |
| 17 | [StellarTrainingViewport.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingViewport.kt) | 29 | 23,316 | 13 | 93,722 | 38,588 | 41.2% |
| 18 | [StellarResearchGraphRenderer.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchGraphRenderer.kt) | 12 | 49,173 | 5 | 91,064 | 34,861 | 38.3% |
| 19 | [StarLifterTerminalPreview.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTerminalPreview.java) | 9 | 55,961 | 9 | 81,606 | 33,274 | 40.8% |
| 20 | [StarLifterRenderer.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRenderer.java) | 14 | 47,425 | 10 | 86,038 | 31,950 | 37.1% |
| 21 | [ArchiveFacets.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveFacets.kt) | 36 | 18,908 | 6 | 86,306 | 31,528 | 36.5% |
| 22 | [SkeletonOpeningScreen.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningScreen.kt) | 27 | 26,212 | 9 | 70,395 | 30,803 | 43.8% |
| 23 | [StellarJadeProvider.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarJadeProvider.java) | 20 | 38,471 | 10 | 78,062 | 30,530 | 39.1% |
| 24 | [StarLifterTerminalSync.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java) | 11 | 51,489 | 6 | 83,035 | 29,460 | 35.5% |
| 25 | [StellarEvolutionSavedData.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java) | 13 | 47,509 | 5 | 74,962 | 28,925 | 38.6% |
| 26 | [StellarTrainingStructure.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingStructure.kt) | 60 | 12,389 | 7 | 69,578 | 27,732 | 39.9% |
| 27 | [StarLifterTooltip.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterTooltip.java) | 19 | 39,897 | 7 | 62,847 | 26,614 | 42.3% |
| 28 | [ArchiveProjection.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveProjection.kt) | 26 | 27,500 | 4 | 63,647 | 26,505 | 41.6% |
| 29 | [StellarTrainingArchive.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt) | 54 | 14,232 | 7 | 63,481 | 24,457 | 38.5% |
| 30 | [StellarWorkbenchResources.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchResources.kt) | 63 | 12,336 | 8 | 61,310 | 23,834 | 38.9% |
| 31 | [ArchiveSettingsDrawer.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveSettingsDrawer.kt) | 48 | 15,309 | 10 | 60,631 | 23,356 | 38.5% |
| 32 | [StellarHudPanel.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarHudPanel.java) | 16 | 40,797 | 4 | 50,442 | 22,222 | 44.1% |
| 33 | [StellarEvolutionCommands.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionCommands.java) | 18 | 39,939 | 4 | 65,818 | 21,748 | 33.0% |
| 34 | [StellarResearchTasks.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchTasks.java) | 37 | 18,599 | 11 | 59,151 | 20,936 | 35.4% |
| 35 | [StellarEvolutionTerminalData.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionTerminalData.java) | 17 | 40,287 | 2 | 58,262 | 20,141 | 34.6% |
| 36 | [StarLifterDossier.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterDossier.java) | 28 | 23,491 | 7 | 50,142 | 19,207 | 38.3% |
| 37 | [StellarResearchPresentation.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchPresentation.kt) | 66 | 11,980 | 8 | 46,012 | 19,177 | 41.7% |
| 38 | [SkeletonOpeningPlayback.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningPlayback.kt) | 73 | 10,658 | 9 | 47,527 | 19,150 | 40.3% |
| 39 | [StarHarvesterPass.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/StarHarvesterPass.java) | 23 | 29,760 | 6 | 36,313 | 18,359 | 50.6% |
| 40 | [SkeletonOpeningArt.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningArt.kt) | 52 | 14,706 | 5 | 39,817 | 17,778 | 44.6% |
| 41 | [CivilizationArchives.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/starlifter/CivilizationArchives.kt) | 118 | 5,360 | 8 | 46,043 | 17,764 | 38.6% |
| 42 | [ArchiveEngineeringSvg.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveEngineeringSvg.kt) | 58 | 12,888 | 6 | 46,097 | 17,430 | 37.8% |
| 43 | [StarLifterBootLog.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterBootLog.java) | 31 | 22,578 | 6 | 35,721 | 16,972 | 47.5% |
| 44 | [StellarResearchComparison.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchComparison.kt) | 65 | 12,048 | 4 | 42,431 | 16,803 | 39.6% |
| 45 | [StarLifterControllerMachine.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterControllerMachine.java) | 25 | 27,724 | 2 | 43,775 | 16,571 | 37.9% |
| 46 | [StellarResearchReadout.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchReadout.kt) | 82 | 9,540 | 5 | 41,165 | 15,928 | 38.7% |
| 47 | [StellarBackgroundRenderer.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarBackgroundRenderer.java) | 32 | 22,370 | 5 | 34,390 | 15,801 | 45.9% |
| 48 | [StellarExperimentBook.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarExperimentBook.kt) | 85 | 9,215 | 7 | 36,882 | 15,457 | 41.9% |
| 49 | [StellarRadiusController.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarRadiusController.java) | 41 | 17,158 | 8 | 37,761 | 15,167 | 40.2% |
| 50 | [NexusSequence.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusSequence.kt) | 75 | 10,265 | 6 | 34,072 | 14,901 | 43.7% |
| 51 | [StarLifterHudTelemetry.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterHudTelemetry.java) | 45 | 16,561 | 7 | 41,296 | 14,817 | 35.9% |
| 52 | [StarLifterEffects.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterEffects.java) | 33 | 21,367 | 3 | 41,023 | 14,774 | 36.0% |
| 53 | [StarLifterWorld.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterWorld.java) | 35 | 19,557 | 4 | 41,014 | 14,714 | 35.9% |
| 54 | [StellarBatchLedger.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarBatchLedger.java) | 57 | 13,570 | 7 | 40,764 | 14,299 | 35.1% |
| 55 | [StellarEvolutionPages.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionPages.kt) | 47 | 15,533 | 3 | 33,676 | 14,276 | 42.4% |
| 56 | [StarLifterTerminal.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminal.java) | 24 | 28,100 | 3 | 33,640 | 14,163 | 42.1% |
| 57 | [SkeletonOpeningMesh.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningMesh.kt) | 84 | 9,402 | 5 | 30,377 | 13,928 | 45.9% |
| 58 | [StellarSceneGlass.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSceneGlass.java) | 38 | 18,168 | 5 | 29,961 | 13,840 | 46.2% |
| 59 | [StarLifterDossierArt.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterDossierArt.java) | 34 | 21,173 | 3 | 30,054 | 13,768 | 45.8% |
| 60 | [StarLifterStructure.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterStructure.java) | 39 | 18,150 | 6 | 31,660 | 13,159 | 41.6% |
| 61 | [StellarResearchSystems.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchSystems.kt) | 101 | 6,660 | 5 | 30,632 | 12,917 | 42.2% |
| 62 | [CivilizationVisuals.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/CivilizationVisuals.kt) | 78 | 9,889 | 2 | 34,443 | 12,889 | 37.4% |
| 63 | [NexusArtwork.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusArtwork.kt) | 68 | 11,579 | 3 | 27,378 | 12,774 | 46.7% |
| 64 | [StellarLegacy.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacy.java) | 46 | 15,950 | 3 | 34,585 | 12,625 | 36.5% |
| 65 | [ArchiveLayout.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveLayout.kt) | 132 | 4,493 | 7 | 26,787 | 11,916 | 44.5% |
| 66 | [StarLifterMaterialRender.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMaterialRender.java) | 62 | 12,341 | 5 | 28,542 | 11,822 | 41.4% |
| 67 | [CoronaProfile.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaProfile.java) | 70 | 11,261 | 4 | 25,405 | 11,522 | 45.4% |
| 68 | [StarLifterStreams.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterStreams.java) | 49 | 15,062 | 4 | 29,409 | 11,354 | 38.6% |
| 69 | [StellarRecipeGrid.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarRecipeGrid.java) | 77 | 9,961 | 6 | 29,253 | 11,274 | 38.5% |
| 70 | [ArchiveSelectionToolbar.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveSelectionToolbar.kt) | 109 | 6,002 | 4 | 26,425 | 11,188 | 42.3% |
| 71 | [StellarLegacyReward.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacyReward.kt) | 140 | 4,244 | 5 | 24,843 | 10,773 | 43.4% |
| 72 | [StellarResearchControls.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchControls.kt) | 90 | 8,112 | 4 | 22,196 | 10,116 | 45.6% |
| 73 | [ArchiveTextMarks.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveTextMarks.kt) | 164 | 2,650 | 5 | 23,175 | 9,811 | 42.3% |
| 74 | [StellarOperatingHistory.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOperatingHistory.kt) | 115 | 5,724 | 4 | 23,228 | 9,720 | 41.8% |
| 75 | [StellarEvolutionRules.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRules.java) | 83 | 9,507 | 4 | 25,774 | 9,655 | 37.5% |
| 76 | [StellarEvolutionProgress.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionProgress.java) | 53 | 14,279 | 3 | 25,948 | 9,531 | 36.7% |
| 77 | [NexusLanding.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusLanding.kt) | 117 | 5,410 | 3 | 24,969 | 9,527 | 38.2% |
| 78 | [StarLifterFullscreen.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterFullscreen.java) | 50 | 15,021 | 3 | 23,645 | 9,504 | 40.2% |
| 79 | [StellarTrainingNarrative.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingNarrative.kt) | 165 | 2,624 | 5 | 23,281 | 9,477 | 40.7% |
| 80 | [StarLifterRig.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRig.java) | 55 | 14,090 | 2 | 23,596 | 9,460 | 40.1% |
| 81 | [StellarResearchStartup.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchStartup.kt) | 119 | 5,315 | 5 | 20,481 | 9,447 | 46.1% |
| 82 | [StellarTrainingMaterials.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingMaterials.kt) | 159 | 2,958 | 5 | 23,379 | 9,409 | 40.2% |
| 83 | [NexusAccess.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusAccess.kt) | 149 | 3,735 | 4 | 22,043 | 9,350 | 42.4% |
| 84 | [StarLifterRingPicking.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRingPicking.java) | 80 | 9,804 | 5 | 24,380 | 9,316 | 38.2% |
| 85 | [StellarHudReadout.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarHudReadout.java) | 81 | 9,740 | 4 | 24,427 | 9,091 | 37.2% |
| 86 | [HumanisticDeclarationOpening.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/HumanisticDeclarationOpening.kt) | 92 | 7,754 | 2 | 20,990 | 9,087 | 43.3% |
| 87 | [StarLifterVisualState.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterVisualState.java) | 56 | 13,576 | 3 | 23,640 | 9,052 | 38.3% |
| 88 | [StellarResearchMaterials.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchMaterials.kt) | 99 | 6,961 | 3 | 21,670 | 9,051 | 41.8% |
| 89 | [StellarHarvestRecipe.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarHarvestRecipe.java) | 51 | 15,014 | 2 | 26,307 | 8,929 | 33.9% |
| 90 | [StellarWorkbenchScene.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchScene.kt) | 88 | 8,159 | 3 | 21,693 | 8,838 | 40.7% |
| 91 | [StellarResearchTerminalLayout.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchTerminalLayout.kt) | 121 | 5,150 | 5 | 19,233 | 8,741 | 45.4% |
| 92 | [StellarSpectrum.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSpectrum.java) | 67 | 11,653 | 2 | 17,839 | 8,725 | 48.9% |
| 93 | [StellarBrandBoot.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarBrandBoot.java) | 61 | 12,388 | 2 | 19,528 | 8,629 | 44.2% |
| 94 | [StarLifterGeometry.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterGeometry.java) | 59 | 12,459 | 5 | 19,237 | 8,593 | 44.7% |
| 95 | [StellarCaptureSandbox.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarCaptureSandbox.kt) | 152 | 3,484 | 5 | 19,244 | 8,431 | 43.8% |
| 96 | [StarLifterHudCache.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterHudCache.java) | 108 | 6,106 | 6 | 22,705 | 8,415 | 37.1% |
| 97 | [StarHarvesterOpening.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/StarHarvesterOpening.kt) | 113 | 5,826 | 3 | 19,998 | 8,013 | 40.1% |
| 98 | [StellarHdr.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarHdr.java) | 76 | 10,084 | 3 | 17,764 | 7,857 | 44.2% |
| 99 | [StarHarvesterBackdrop.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/StarHarvesterBackdrop.java) | 69 | 11,349 | 2 | 17,938 | 7,804 | 43.5% |
| 100 | [StellarTrainingPresentation.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingPresentation.kt) | 126 | 4,776 | 3 | 17,912 | 7,677 | 42.9% |
| 101 | [StellarModernizationProject.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarModernizationProject.kt) | 166 | 2,580 | 3 | 20,390 | 7,624 | 37.4% |
| 102 | [SkeletonOpeningGear.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningGear.kt) | 147 | 3,899 | 3 | 16,450 | 7,550 | 45.9% |
| 103 | [StellarResearchStartupArt.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchStartupArt.kt) | 116 | 5,472 | 3 | 17,501 | 7,548 | 43.1% |
| 104 | [SkeletonOpeningEvents.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningEvents.kt) | 175 | 2,067 | 4 | 17,640 | 7,325 | 41.5% |
| 105 | [StellarWorkbenchLayout.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchLayout.kt) | 138 | 4,341 | 3 | 19,705 | 7,270 | 36.9% |
| 106 | [StarLifterRefraction.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java) | 44 | 16,910 | 1 | 15,187 | 7,237 | 47.7% |
| 107 | [ArchiveBackground.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveBackground.kt) | 89 | 8,144 | 2 | 17,745 | 7,075 | 39.9% |
| 108 | [StarLifterAudio.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterAudio.java) | 64 | 12,135 | 2 | 16,267 | 7,067 | 43.4% |
| 109 | [StellarResearchOverlay.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchOverlay.java) | 86 | 9,054 | 4 | 20,508 | 6,915 | 33.7% |
| 110 | [StarHarvesterSettings.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/StarHarvesterSettings.java) | 128 | 4,757 | 6 | 15,855 | 6,900 | 43.5% |
| 111 | [StellarEngineeringArt.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarEngineeringArt.java) | 71 | 11,163 | 2 | 13,864 | 6,889 | 49.7% |
| 112 | [StarLifterCollision.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterCollision.java) | 95 | 7,371 | 4 | 16,010 | 6,884 | 43.0% |
| 113 | [StellarEvolutionConfig.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionConfig.java) | 93 | 7,718 | 2 | 18,500 | 6,823 | 36.9% |
| 114 | [StellarResonanceLinks.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResonanceLinks.java) | 96 | 7,309 | 3 | 16,984 | 6,799 | 40.0% |
| 115 | [StellarCoronaSystem.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarCoronaSystem.java) | 74 | 10,562 | 1 | 15,071 | 6,769 | 44.9% |
| 116 | [SkeletonOpeningAudio.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/SkeletonOpeningAudio.kt) | 158 | 2,983 | 4 | 14,805 | 6,550 | 44.2% |
| 117 | [StellarPortJournal.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java) | 94 | 7,646 | 2 | 16,864 | 6,541 | 38.8% |
| 118 | [CoronaInspector.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaInspector.java) | 79 | 9,822 | 2 | 15,732 | 6,185 | 39.3% |
| 119 | [StarLifterItemSpecifications.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterItemSpecifications.java) | 155 | 3,165 | 4 | 15,909 | 6,017 | 37.8% |
| 120 | [StellarJadeTelemetry.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarJadeTelemetry.java) | 87 | 8,725 | 2 | 15,314 | 5,957 | 38.9% |
| 121 | [EngineeringMarks.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/EngineeringMarks.java) | 110 | 5,999 | 2 | 12,727 | 5,929 | 46.6% |
| 122 | [StarLifterBlockModels.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterBlockModels.java) | 103 | 6,618 | 2 | 16,513 | 5,855 | 35.5% |
| 123 | [EngineeringRecognition.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/EngineeringRecognition.java) | 123 | 4,976 | 3 | 14,329 | 5,836 | 40.7% |
| 124 | [StarLifterProfile.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterProfile.java) | 72 | 10,694 | 1 | 11,515 | 5,823 | 50.6% |
| 125 | [StarLifterHudNetwork.java](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterHudNetwork.java) | 136 | 4,391 | 3 | 16,443 | 5,819 | 35.4% |
| 126 | [StellarTerminalBoot.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarTerminalBoot.java) | 102 | 6,634 | 4 | 12,405 | 5,786 | 46.6% |
| 127 | [StarLifterTerminalDeparture.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalDeparture.java) | 129 | 4,627 | 4 | 16,555 | 5,785 | 34.9% |
| 128 | [StellarUpgradeSupply.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarUpgradeSupply.java) | 137 | 4,357 | 3 | 15,109 | 5,745 | 38.0% |
| 129 | [StarHarvesterMotion.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/StarHarvesterMotion.java) | 100 | 6,802 | 3 | 12,133 | 5,734 | 47.3% |
| 130 | [StarLifterRelief.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRelief.java) | 104 | 6,407 | 3 | 13,047 | 5,587 | 42.8% |
| 131 | [StellarResearchCamera.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchCamera.kt) | 131 | 4,513 | 2 | 12,686 | 5,505 | 43.4% |
| 132 | [StarLifterMaterialLayout.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterMaterialLayout.java) | 122 | 5,001 | 3 | 11,808 | 5,404 | 45.8% |
| 133 | [StarLifterInstallation.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterInstallation.java) | 97 | 7,248 | 2 | 13,573 | 5,264 | 38.8% |
| 134 | [StellarNetworkInput.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarNetworkInput.java) | 111 | 5,996 | 2 | 13,998 | 5,161 | 36.9% |
| 135 | [StarLifterCamera.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterCamera.java) | 91 | 7,923 | 2 | 10,928 | 5,149 | 47.1% |
| 136 | [StellarWorldEncounters.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorldEncounters.java) | 127 | 4,759 | 2 | 14,571 | 5,081 | 34.9% |
| 137 | [StarLifterBootTimeline.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterBootTimeline.java) | 151 | 3,573 | 4 | 11,332 | 5,067 | 44.7% |
| 138 | [StarLifterRingTelemetry.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterRingTelemetry.java) | 105 | 6,363 | 2 | 11,630 | 4,866 | 41.8% |
| 139 | [CoronaEvents.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaEvents.java) | 124 | 4,934 | 3 | 10,236 | 4,785 | 46.7% |
| 140 | [StellarReserve.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarReserve.java) | 112 | 5,986 | 2 | 10,936 | 4,587 | 41.9% |
| 141 | [StellarCaptureRules.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarCaptureRules.java) | 146 | 3,967 | 2 | 11,076 | 4,521 | 40.8% |
| 142 | [StellarTerminalPresentation.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTerminalPresentation.kt) | 162 | 2,798 | 3 | 8,893 | 4,307 | 48.4% |
| 143 | [StarLifterControllerRenderer.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/machine/StarLifterControllerRenderer.java) | 139 | 4,340 | 3 | 11,254 | 4,289 | 38.1% |
| 144 | [StellarHudStyle.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarHudStyle.java) | 156 | 3,127 | 3 | 10,159 | 4,256 | 41.9% |
| 145 | [ArchiveFilterState.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveFilterState.kt) | 198 | 924 | 3 | 10,413 | 4,236 | 40.7% |
| 146 | [StarHarvesterMesh.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/StarHarvesterMesh.java) | 106 | 6,324 | 1 | 9,684 | 4,227 | 43.6% |
| 147 | [StarLifterRust.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterRust.java) | 114 | 5,749 | 2 | 9,133 | 4,221 | 46.2% |
| 148 | [StellarResearchNodePass.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarResearchNodePass.java) | 107 | 6,317 | 1 | 8,753 | 4,171 | 47.7% |
| 149 | [NexusArchiveTheme.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusArchiveTheme.kt) | 157 | 3,059 | 2 | 9,244 | 4,065 | 44.0% |
| 150 | [StellarTrainingSnapshot.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingSnapshot.kt) | 189 | 1,373 | 1 | 13,483 | 4,009 | 29.7% |
| 151 | [StellarResearchSchematicParts.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchSchematicParts.kt) | 199 | 862 | 2 | 10,180 | 4,001 | 39.3% |
| 152 | [StellarTrainingMap.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingMap.kt) | 173 | 2,225 | 1 | 8,372 | 3,944 | 47.1% |
| 153 | [StarLifterTerminalChrome.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalChrome.java) | 98 | 7,116 | 1 | 8,689 | 3,924 | 45.2% |
| 154 | [StarLifterQualityBudget.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterQualityBudget.java) | 134 | 4,451 | 2 | 7,669 | 3,775 | 49.2% |
| 155 | [StellarLegacyRecord.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacyRecord.java) | 153 | 3,378 | 1 | 9,901 | 3,764 | 38.0% |
| 156 | [StellarSchematicView.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarSchematicView.kt) | 167 | 2,482 | 3 | 7,673 | 3,747 | 48.8% |
| 157 | [StellarEvolutionJadeProvider.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarEvolutionJadeProvider.java) | 130 | 4,593 | 1 | 9,333 | 3,647 | 39.1% |
| 158 | [StarLifterTooltipProfile.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterTooltipProfile.java) | 171 | 2,259 | 2 | 7,814 | 3,521 | 45.1% |
| 159 | [StellarStructureTiers.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarStructureTiers.java) | 141 | 4,244 | 2 | 8,590 | 3,495 | 40.7% |
| 160 | [StellarCulture.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarCulture.java) | 148 | 3,809 | 1 | 10,513 | 3,475 | 33.1% |
| 161 | [StellarLegacySchedule.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacySchedule.kt) | 190 | 1,252 | 2 | 7,753 | 3,472 | 44.8% |
| 162 | [StarLifterHudTarget.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterHudTarget.java) | 168 | 2,384 | 2 | 7,967 | 3,310 | 41.5% |
| 163 | [StarLifterLifecycle.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterLifecycle.java) | 145 | 4,007 | 2 | 8,048 | 3,269 | 40.6% |
| 164 | [StarLifterVisualPacket.java](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterVisualPacket.java) | 177 | 2,001 | 2 | 9,744 | 3,268 | 33.5% |
| 165 | [StellarResearchGuidance.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchGuidance.kt) | 182 | 1,690 | 1 | 7,405 | 3,265 | 44.1% |
| 166 | [StarLifterSyncPacket.java](../src/main/java/com/dishanhai/gt_shanhai/network/StarLifterSyncPacket.java) | 154 | 3,282 | 1 | 9,766 | 3,223 | 33.0% |
| 167 | [StarLifterTerminalDisplay.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalDisplay.java) | 142 | 4,202 | 2 | 9,408 | 3,125 | 33.2% |
| 168 | [StarLifterTerminalSounds.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSounds.java) | 161 | 2,854 | 1 | 6,284 | 2,996 | 47.7% |
| 169 | [StarLifterInventorySkin.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterInventorySkin.java) | 144 | 4,017 | 1 | 6,013 | 2,949 | 49.0% |
| 170 | [StellarStarPriority.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarStarPriority.kt) | 202 | 369 | 2 | 6,216 | 2,691 | 43.3% |
| 171 | [StarLifterMaterialIndex.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterMaterialIndex.java) | 143 | 4,190 | 1 | 6,366 | 2,675 | 42.0% |
| 172 | [StellarBatchReceipt.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarBatchReceipt.java) | 169 | 2,354 | 1 | 7,230 | 2,473 | 34.2% |
| 173 | [StellarTierBlock.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTierBlock.java) | 163 | 2,755 | 1 | 6,898 | 2,416 | 35.0% |
| 174 | [StarLifterMaterialState.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterMaterialState.java) | 133 | 4,481 | 1 | 4,593 | 2,389 | 52.0% |
| 175 | [StellarTelemetryField.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarTelemetryField.java) | 201 | 432 | 3 | 6,030 | 2,339 | 38.8% |
| 176 | [StellarOperationalBudget.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOperationalBudget.kt) | 196 | 1,019 | 2 | 4,614 | 2,303 | 49.9% |
| 177 | [StarLifterRingPass.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRingPass.java) | 150 | 3,584 | 1 | 4,341 | 2,289 | 52.7% |
| 178 | [StellarResearchSource.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchSource.kt) | 184 | 1,624 | 1 | 5,347 | 2,240 | 41.9% |
| 179 | [StarLifterTerminalGlyphs.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalGlyphs.java) | 174 | 2,174 | 1 | 5,492 | 2,229 | 40.6% |
| 180 | [StarLifterTooltipSky.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StarLifterTooltipSky.java) | 170 | 2,354 | 1 | 5,394 | 2,224 | 41.2% |
| 181 | [StarLifterPreviewSamples.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterPreviewSamples.java) | 125 | 4,823 | 1 | 4,062 | 2,222 | 54.7% |
| 182 | [StarLifterTerminalDisplayMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterTerminalDisplayMixin.java) | 135 | 4,424 | 1 | 6,370 | 2,169 | 34.1% |
| 183 | [EngineeringTooltip.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/EngineeringTooltip.java) | 160 | 2,925 | 1 | 5,263 | 2,073 | 39.4% |
| 184 | [CoronaDepth.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/CoronaDepth.java) | 120 | 5,186 | 1 | 3,286 | 2,040 | 62.1% |
| 185 | [StellarResearchRenderBudget.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchRenderBudget.kt) | 185 | 1,617 | 1 | 3,548 | 1,800 | 50.7% |
| 186 | [StellarEvaluationTrace.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvaluationTrace.java) | 194 | 1,101 | 2 | 4,529 | 1,746 | 38.6% |
| 187 | [UuhiIdentity.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/UuhiIdentity.java) | 193 | 1,130 | 2 | 3,920 | 1,741 | 44.4% |
| 188 | [StellarMaterialTier.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarMaterialTier.java) | 197 | 955 | 1 | 4,008 | 1,584 | 39.5% |
| 189 | [StellarBootReadout.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/StellarBootReadout.java) | 172 | 2,238 | 1 | 3,372 | 1,521 | 45.1% |
| 190 | [StellarEngineering.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineering.java) | 176 | 2,036 | 1 | 3,536 | 1,506 | 42.6% |
| 191 | [StellarJadeLayout.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarJadeLayout.java) | 178 | 1,921 | 1 | 3,077 | 1,471 | 47.8% |
| 192 | [StarLifterMeshUpload.java](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterMeshUpload.java) | 186 | 1,575 | 1 | 3,310 | 1,268 | 38.3% |
| 193 | [StarLifterCollisionMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterCollisionMixin.java) | 195 | 1,099 | 1 | 3,460 | 1,253 | 36.2% |
| 194 | [StarLifterRadiumCollisionMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterRadiumCollisionMixin.java) | 179 | 1,877 | 1 | 3,357 | 1,225 | 36.5% |
| 195 | [JEIStarLifterDisplayInputMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/JEIStarLifterDisplayInputMixin.java) | 183 | 1,641 | 1 | 3,125 | 1,171 | 37.5% |
| 196 | [StellarTrainingFault.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingFault.kt) | 203 | 265 | 1 | 2,353 | 1,139 | 48.4% |
| 197 | [StellarResearchLedger.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchLedger.java) | 180 | 1,764 | 1 | 2,219 | 1,076 | 48.5% |
| 198 | [StarLifterShellBlock.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterShellBlock.java) | 181 | 1,758 | 1 | 2,907 | 1,066 | 36.7% |
| 199 | [StarLifterPatternChangeMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterPatternChangeMixin.java) | 188 | 1,408 | 1 | 2,325 | 1,031 | 44.3% |
| 200 | [StarLifterConfiguratorIconMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterConfiguratorIconMixin.java) | 187 | 1,414 | 1 | 2,674 | 991 | 37.1% |
| 201 | [StarLifterPageTabIconMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StarLifterPageTabIconMixin.java) | 192 | 1,201 | 1 | 2,631 | 955 | 36.3% |
| 202 | [StellarJadeRecipeOutputMixin.java](../src/main/java/com/dishanhai/gt_shanhai/mixin/StellarJadeRecipeOutputMixin.java) | 191 | 1,236 | 1 | 1,998 | 868 | 43.4% |
| 203 | [StarLifterInnerLatchBlock.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterInnerLatchBlock.java) | 200 | 844 | 1 | 1,773 | 697 | 39.3% |

</details>
