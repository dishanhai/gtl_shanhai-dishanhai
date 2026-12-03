# Forge 1.20.1 GT 配方 JSON 预编译与本地缓存

## 范围

Forge 47.4.16、GTCEu 1.4.4、KubeJS 2001.6.5-build.26、Java 21、GTSH `4.9.5.Alpha.4`。首版适配 `gtceu:assembler`、`gtceu:photon_matrix_etch` 和 `gtceu:dimensional_focus_engraving_array`。静态归档随发布包交付，启用的外部目录包或 ZIP 包进入实例目录下 `.gtsh/recipe-bin/recipes-*.bin`。已存在的 GTSH 配方导出包按本轮胜出的 JSON 处理。代码和脚本本轮新建的配方仍由各自的原有入口注册。

本地 `neoforge-1.21.1` 是 `uge_guide` 项目。它使用 NeoForge 21.1.251、可选 KubeJS 2101.7.2-build.381，没有依赖 GTCEu，也不编入根项目的机器、配方或资源。独立 `build` 成功，当前没有可接入的 NeoForge GT 机器加载入口。仓库所见 `Integrate`、`rewrite` 的模组构建使用 Forge 1.20.1。纯 Java 磁盘格式和真实 JSON 测试样本位于根项目，迁移时需要另行核对 1.21.1 GTCEu 的真实序列化器 ID、机器类型键、Data Components 和 `RecipeHolder` 发布入口。

## 调用链

1. 静态样本 [assembler_gravel.json](../src/main/resources/data/gt_shanhai/recipes/assembler/material_manipulation/assembler_gravel.json) 位于 `src/main/resources`。`build.gradle` 也把 `src/generated/resources` 当作最终资源根。`compileGTRecipeArchive` 消费两处资源并校验往返，`processResources` 把归档和 JSON 一起打包，`releaseJar` 复制正常重映射产物。当前分支没有注册 Gradle `runData` 任务。外置 Datagen 必须先完成，独立 Gradle 生产任务可通过资源源集的任务输出建立依赖。
2. 锁定 GTCEu 中，`CommonProxy#registerPackFinders` 注册 `gtceu:dynamic_data`，同一入口触发 GT 的配方生成。`GTRecipes`/`GTRecipeBuilder` 经 `FinishedRecipe` 交给 `GTDynamicDataPack#addRecipe`，后者将 JSON 字节放进运行时包。构建期已落盘的 Datagen JSON 只计入一次发布资源。
3. Minecraft `ReloadableServerResources#loadResources` 准备监听器。`SimpleJsonResourceReloadListener#prepare` 调用 `scanDirectory`，`FileToIdConverter#listMatchingResources` 调用资源管理器，`FallbackResourceManager#listResources` 按包优先级及过滤规则选出胜出文件。`RecipeBinaryScanMixin` 只包围这次扫描中的 Gson 调用，沿用平台的原有枚举、异常诊断、配方 ID 和写入顺序。
4. 原始 Gson 入口或 BIN 解码都交回新 `JsonElement` 树。KubeJS `RecipeManagerMixin#customRecipesHead` 在有监听器时调用 `RecipesEventJS#post`，先建立脚本可见集合，在原位置发送 `ServerEvents.recipes`，再构造最终 `Recipe`，让插件 `injectRuntimeRecipes` 有机会处理本轮对象，并发布管理器表。Forge 条件和 GTCEu `GTRecipeSerializer#makeCodec` 的注册表及配方条件解码仍在本轮路径执行。局部 JSON、数组顺序和数值文本保持原样，脚本可照常读取和改动。
5. GTCEu `RecipeManagerMixin#gtceu$cloneVanillaRecipes` 或整合包的兼容发布路径重建 `GTRecipeLookup`。`RecipeLogic#searchRecipe` 调用 `GTRecipeType#searchRecipe`，再沿原有匹配、条件、`setupRecipe`、`handleRecipeIO` 和结束产出路径执行。客户端仍走既有配方同步，`GTRecipeTypeCategory#registerRecipes` 从客户端 `RecipeManager` 建立 JEI 包装。磁盘格式独立于 `GTRecipeSerializer#toNetwork`。

## GTRB 磁盘协议 v1

固定字段均为大端。偏移与长度以字节表示，偏移相对文件起始位置。数字 ID 没有写入注册表编号。容器最大 16 MiB，最多 32,768 条记录、131,072 个池字符串，单个 UTF-8 字符串最多 16,384 字节。单记录最多 16,384 个树节点，深度最多 32，供加载路径处理的源文本最多 128 Ki UTF-16 code unit。长度超限走有效 JSON 来源。

| 分区 | 布局 |
| --- | --- |
| 头部（24 字节） | ASCII `GTRB`，随后为五个 `u32`。分别为版本 `1`、目录始址、负载始址、记录数与池字符串数。 |
| 字符串池 | `ULEB128` 字节长度加 UTF-8。版本／依赖标识放在池索引 `0`。资源名、Tag 键、JSON 键和数值原文共用池。v1 的索引与树长度最多 3 字节。 |
| 目录（每条 56 字节） | 配方 ID、来源、序列化器 ID、GT 机器配方类型的四个 `u32` 池索引，随后是负载始址、负载长度和 32 字节 SHA-256。Forge 1.20.1 这几个 GT 序列化器注册名与机器类型一致，磁盘中有各自字段。 |
| 负载 | 标签 `0` 为 null、`1`/`2` 为 bool、`3` 为字符串池引用、`4` 为数值原文池引用、`5` 为数组，`6` 为对象。数组与对象包含 `ULEB128` 长度，对象键取池索引。保留成员与元素顺序。数值不经浮点转换。 |
| 尾部（4 字节） | 全部前置字节的 CRC32。 |

源摘要来自平台 UTF-8 Reader 解出的文本，再编码为 UTF-8 后计算。当前实现会把每个候选命中的源 JSON 完整读完。命中省掉 Gson 文本解析，额外产生读取验证、SHA-256、归档读取及构造等价 JSON 树的成本。内置归档只匹配 GTSH 所在的 Forge 包与当前有效资源。外部记录同时校验胜出包 ID、路径和摘要。禁用、删除及过滤都由平台资源选择自然决定，归档不向扫描输出添加新 ID。

嵌入归档以适配器标识区分，外部归档额外记录当前 Minecraft、Forge、GTCEu、KubeJS、GTSH 与实际 Gson 模块版本。验证实例的运行时 Gson 是 2.10，工具编译侧是 2.10.1。外部缓存用资源 ID 的 Java 哈希分 16 片，命中记录不触发整片重写；发生变更时只替换有变化的片。通过同目录临时文件写入、重新开启并校验全部记录后，执行原子替换。CRC、版本、长度及地址校验失败时保留平台原有 JSON 诊断和来源。筛选后的 JSON 和运行后对象均不落入 BIN。缓存目录可随时清除。

已适配带 `item`、`fluid`、`eu` 的普通和逐 tick IO，原生物品／Tag、流体／Tag、普通候选数组、GT sized/long Ingredient、集成电路，支持受限的 `euTier`、`slotName`/`uiName`、概率和加成字段，以及 `forge:mod_loaded`、`gt_shanhai:recipe_enabled` 的条件输入。验证包含 `Long.MIN_VALUE` EU、`Long.MAX_VALUE` 物品数量、真实不消耗电路和大堆叠。其他 Capability、未知条件、NBT Ingredient、KubeJS actions、任意自定义 Ingredient 或未知字段交由原路径。Java 入口继续使用当前注册表和 Tag 成员，不在档案里保存解析后的成员或者脚本结果。

归档内部采用无压缩的连续负载。打包时由 ZIP 对整个内置归档做一次 DEFLATE，所以首次打开内置归档解压整个 85,037 字节，解出后读取某条记录只访问它的负载切片。本地分片不解压，读取时只加载被本轮外部资源访问的片，对该片做一次边界与 CRC 校验。可通过 `-Dgtsh.recipeBin.native=true` 试用现有 GTBSS JNI 的批量帧验证和 CRC，JVM 仍负责编码、重建 JSON 和原有 Minecraft/GT 绑定。JNI 按归档调用，复制一个 JVM `byte[]` 给 Rust，Rust 在调用结束释放副本，只返回 CRC 标量；未新增直接缓冲区或 mmap。

## 构建与复现

```bash
./gradle-install/gradle-8.8/bin/gradle.bat compileGTRecipeArchive
./gradle-install/gradle-8.8/bin/gradle.bat test --tests '*RecipeBinaryArchiveTest' build
python src/test/fixtures/recipe-bin/measure.py build/libs/gt_shanhai-4.9.5.Alpha.4.jar
```

- 运行默认启用。`-Dgtsh.recipeBin=false` 走原始 JSON，`-Dgtsh.recipeBin.profile=true` 报告分阶段耗时以及包来源和发布 ID 计数。原生校验默认关闭。
- 集成测试用 [run.py](../src/test/fixtures/recipe-bin/run.py) 和两个 KubeJS 脚本。准备隔离的 Forge 整合包实例、可快速进入的已保存世界，以及可重用的 Java 启动参数文件。`run.py --help` 列出路径、机器坐标、性能模式和破坏性故障注入选项，只对该隔离实例使用。
- `measure.py --logs <log...> --csv <file>` 将 `GTRB scan`、`GTRB apply`、验收阶段和包来源日志转为 CSV。`gtDeserializeWorkerNs` 是并行反序列化 CPU 工作线程的计时合计，不能与墙钟时间直接相加。`gtIndexNs` 统计现有 GT 索引清空与添加调用。扫描 `parseNs` 不含被计量的 Reader I/O，脚本事件测量包含所有配方回调。
- 工作区开始时的 Kotlin 界面签名变动阻塞了完整构建。实机样本来自过渡期间的隔离快照，快照对 `KnowledgeInspectorScreen.kt` 与 `ArchiveSettingsDrawer.kt` 做了两处仅供构建的兼容处理，并通过 Forge 发布构建与 4 项配方测试。原工作区后来已能运行完整构建和这 4 项测试。`compileGTRecipeArchive` 在当前工作区强制重编译前后的 SHA-256 均为 `31bc9508586fb7de910056ffff766934fa73aa3a3bdfd10fce25f8b087e63df2`。

```bash
python src/test/fixtures/recipe-bin/run.py \
  --instance "$QA_INSTANCE" --world "$QA_WORLD" \
  --launch "$QA_LAUNCH_ARGS" --java "$JAVA21" \
  --position 608 204 516 --behavior --require-jei
```

## 真实样本的体积

同一发布包和同一批 242 条源 JSON，单位为字节。单条 JSON 开销取 ZIP 条目的压缩数据长度。聚合数据使用原始 DEFLATE level 6，接近发布 ZIP 默认压缩设置。无池树是按 v1 的树标记、相同字符串和长度编码把字符串内联的反事实估算，目录和摘要不计入该行。

| 量 | 字节 |
| --- | ---: |
| 发布 JAR 的 700 条 JSON 独立压缩数据 | 251,696 |
| 242 条适配 JSON 的独立压缩数据 | 66,364 |
| 格式化聚合 JSON，原始／压缩 | 291,439 / 7,538 |
| 紧凑聚合 JSON，原始／压缩 | 160,495 / 5,624 |
| 无池树负载／池化树负载 | 144,612 / 31,515 |
| 池／目录／其中偏移与长度表 | 39,942 / 13,552 / 1,936 |
| BIN 归档，原始／JAR 内 DEFLATE | 85,037 / 19,431 |
| BIN 带来的发布 ZIP 增量，包含目录项 | 19,777 |
| 实例测试使用的隔离构建发布 JAR | 25,388,033 |
| 当前工作区最终发布 JAR | 25,418,351 |
| 单条覆盖配方外部缓存，原始／假设 DEFLATE | 651 / 450 |
| 当前发布 JAR 写入该外部记录后的缓存 | 656 |

独立条目合并带来的压缩收益大于此语料中 BIN 对聚合 JSON 的收益。归档保留来源摘要和索引，摘要对 DEFLATE 的压缩率较低。首版保留源 JSON，发布包增加约 19.3 KiB 归档及相关实现代码。

## 实例数据口径

Forge 实测实例使用 GTL 整合包的 99 个模组 JAR（含 GTSH）与现有 KubeJS 脚本，JEI 为 15.49.0.200，另装 GTL 的 JEI 优化器。主机是 Windows 11 x64、i9-14900HX、约 32 GiB 内存，使用 Java 21.0.11、`-Xms1G -Xmx6G`、同一隔离存档的副本。应用缓存与系统文件缓存分别看待，测试没有清除 Windows 文件缓存。文件名与大小见 [实例模组清单](recipe-bin-mods-20261130.csv)。

| 观测层 | 数量 |
| --- | ---: |
| GTSH 发布 JAR JSON，按资源路径去重 | 700 |
| 源文件适配，按 ID 去重 | 242（34.6%） |
| 构建回退 | 456 个其他序列化器，2 个 Ingredient 超出范围 |
| 同一次资源扫描的胜出 ID | 55,697 |
| GTCEu `dynamic_data` 中胜出的运行时字节资源 | 50,876（91.3%） |
| KubeJS 数据资源包中胜出的资源 | 28 |
| GTSH JAR 胜出／覆盖包胜出 | 687 / 1 |
| 发布后有效 ID | 61,747 |
| 仍在发布结果中的资源 ID／已移除或不成立的资源 ID | 52,152 / 3,545 |
| 只出现在发布结果的新增 ID | 9,595 |
| 首轮内置命中／外部分片首次编译 | 241 / 1（合计为胜出资源的 0.43%） |

KubeJS 日志中的新增、删除和修改次数与最终 ID 的差集口径不同。同 ID 修改仍算同一条有效记录。新增差集包括脚本和插件代码成果，无法从 ID 差集再划分同 ID 运行时替换，不能把它与 KubeJS `added` 日志相加。

## 计时与结论

读取内存中的 242 条真实源 JSON，对照 Gson Reader 与每条都做 SHA-256 的 BIN 路径。用 [RecipeBinaryBenchmark.java](../src/test/fixtures/recipe-bin/RecipeBinaryBenchmark.java) 在 Java 21 上预热 6 轮，取 9 轮，两种顺序交替，每轮 30 次完整批处理。JSON 中位数 34.62 ms，范围 30.33–54.18 ms。BIN 中位数 17.19 ms，范围 13.59–20.72 ms。折合一次 242 条批处理约 1.15 ms 和 0.57 ms。该探针已预读源字节和 BIN 归档，不含资源枚举、磁盘 I/O、开包、游戏注册表绑定、脚本和索引。逐轮数据在 [纯解析对照](recipe-bin-parser-samples-20261130.csv)。

GTL 的关闭优化样本中，全部 55,697 个资源的 JSON 解析耗时 0.334 s，占打开世界总计 129.869 s 的 0.26%。全扫描耗时 0.842 s，占 0.65%。有效范围只覆盖其中 242 条。GT 运行时数据生成耗时 1.408 s，配方发布阶段耗时 16.688 s，其中 KubeJS 配方事件占 13.818 s。真实整合包应以这些阶段的墙钟和重新进入世界的可用时间判断收益。

| 启动方式 | 扫描 s | 配方发布 s | KubeJS 配方事件 s | 打开世界端到端 s |
| --- | ---: | ---: | ---: | ---: |
| 原始 JSON | 0.842 | 16.688 | 13.818 | 129.869 |
| 内置 BIN 与外部分片首次生成 | 1.030 | 19.306 | 15.394 | 139.467 |
| 内置 BIN 与外部缓存命中 | 1.298 | 22.771 | 18.425 | 165.605 |

每个主表场景只有一个同口径启动样本。端到端来自 ModernFix 的打开世界标记。缓存首次写入并回读验证是 4.18 ms。缓存命中样本读验证源文本 290,704 字符，测得 SHA-256 2.24 ms、JSON 树重建 3.97 ms、归档打开及校验 12.38 ms。启动样本的读取、脚本和注册对象构建波动远大于纯解析对照的差异。实机逐阶段原始值在 [Forge 日志摘录](recipe-bin-forge-samples-20261130.csv)。

## 实机行为

`-Xmx6G` 的全包热重载在配方脚本阶段触发集成服务端看门狗。另一次异步触发的复验仍使堆涨到 6,258,956 KiB，最大堆为 6,291,456 KiB。行为矩阵改用 `-Xmx10G` 的隔离实例并关闭其集成服务端看门狗，从游戏的 `MinecraftServer#reloadResources` 走正常重载。切换后的实例运行时生成包多出 1 条资源，以下结果与 6 GiB 启动表分别记录。

| 情景 | 实测 |
| --- | --- |
| `assembler_gravel` 内置 `gravel`，高优先数据包改成 `clay`，KubeJS 仅替换 `clay` | 首次编译和缓存命中均真实产出 1 个 `brick`，均消耗 640 EU，催化物保留。缓存命中样本的客户端 `RecipeManager` 已同步，JEI 的可见和含隐藏条目数均为 1，产物为 `brick`。 |
| 无改动重载 | 241 条内置和 1 条外部记录命中，脚本事件 1 次，发布 ID 总数保持 61,748。服务端端到端 22.174 s，扫描 1.131 s。 |
| 改动覆盖配方一处持续时间 | 内置仍命中 241，外部 `stale=1`、`compiled=1`，脚本事件 1 次。服务端端到端 31.372 s，扫描 1.077 s。 |
| 截断文件／改变适配器版本 | 本地片各出现 1 次 `invalid`，日志分别为 `archive size` 和 `adapter/dependency version`。各从有效 JSON 重编译 1 条，原脚本处理 `clay`，发布仍有 61,748 个有效 ID。服务端端到端分别为 28.513 s 和 24.528 s。 |
| 禁用覆盖数据包 | 脚本只能读到 `gravel`，LV 装配机恢复为 1 个 `gravel`、640 EU。等候客户端同步和查看器索引之后，JEI 恢复为 1 条 `gravel` 配方。 |
| 按同一 Tag 键替换成员 | 移出 `cobblestone` 后机器产出 0、耗电 0。新加入的 `andesite` 可产出 1 个 `brick`、耗电 640 EU。 |
| KubeJS 删除同 ID | 该 ID 从 `RecipeManager.byKey` 消失。 |
| 第二条真实配方 `assembler/circuit_conversion/uhv_to_uv` | 产出 16 个 `kubejs:uv_universal_circuit`，总耗电 400 EU，对非耗用催化物及配置 7 的集成电路均通过断言。 |

另外在同一隔离实例和 10 GiB 堆上关闭优化。砂砾配方的 JEI 可见条目为 1，产物为 `brick`，实际产出与能耗仍是 1 块砖、640 EU。电路配方仍产出 16 个 UV 通用电路，消耗 400 EU，催化物和配置 7 电路保留。两组各进行 1 次无改动和 1 次单文件改动重载。开关之间有 1 条 GTCEu 动态资源的数量变化，与归档范围无关。运行期间的整合包和后台负载使这组数据只适合报告实际区间和行为。

最终工作区发布包另做了一次缓存命中验收，计数为 241 条内置命中与 1 条外部命中，KubeJS 配方事件 1 次。LV 装配机产出 1 块砖并消耗 640 EU，JEI 可见条目 1 条且产物为砖。该轮扫描 0.842 s，打开世界 108.442 s。禁用覆盖包的前一轮验收捕获到机器先恢复砂砾，JEI 在服务端报告完成后约 18 秒刷新到砂砾。最后发布 JAR 的 SHA-256 为 `dae9f50ce256af613142ec7fa24acf76cb66130e61b7ae1f958b7807df27d0dd`。

| 服务端重载条件 | JSON s | BIN s |
| --- | ---: | ---: |
| 无改动 | 21.860 | 22.174 |
| 改一条覆盖配方 | 25.401 | 31.372 |

无改动重载覆盖的 23 秒 JFR 窗口中，JSON 与 BIN 的采样分配权重合计为 25.70 和 24.87 GB，GC 次数为 16 和 17，暂停累计为 748 和 564 ms，GC 后堆峰值分别为 9.34 和 9.23 GB。这里只比较一组重载，内存和时间变化都缺少重复对照。

发布包增加归档。嵌入归档由构建完成，首次玩家启动仅为外部数据包生成本地缓存。在关闭与开启优化的启动对照中，尚未测得稳定收益。计算首次外部编译的回本次数需要跨轮稳定的后续节省量，当前无法给出有意义的回本次数。首版保持 GT 现有候选索引，未计入任何 MSPT 收益。

JNI 直接对发布归档做完整校验时，运行中的 JVM 向 Rust 单次复制 85,037 字节，校验结果与 JVM CRC 一致。另起 JVM 指向缺失 DLL，0 次 JNI 调用下校验并重建了相同的 242 条记录。整合包计时用 JVM 默认路径，`jniCalls=0`。

使用 [RecipeBinaryJfr.java](../src/test/fixtures/recipe-bin/RecipeBinaryJfr.java) 读取应用关闭组的 19 秒窗口和首次编译组的 21 秒窗口，均覆盖扫描、配方脚本及发布。JFR 采样分配权重合计为 21.14 和 20.88 GB，GC 次数为 19 和 20，暂停累计为 609 和 514 ms，GC 后堆峰值约 3.68 和 3.74 GB。缓存命中样本的一次性进程读数是 6.06 GB 工作集、7.11 GB 私有提交。内存未形成同阶段多轮对照，无法据此判断改善。

## 发布包去重（2026-12-01）

构建先按现有白名单将内置配方编译到 GTRB，再解码逐条比较。只有通过校验的配方会列入构建排除清单：默认发行包仅保留对应 BIN，未支持的序列化器和原料继续保留 JSON。发给 Forge 和 KubeJS 的资源 ID 不变；BIN 由低优先级内置数据包提供，数据包可以按原优先级覆盖；脚本仍能修改或删除配方。不启用二进制加速时，资源读取器在内存中提供等价的 JSON。

原始资源版保留构建输入中的配方 JSON，不打包配方 BIN，可用于对照。

### 在线修改

已加载的 GT 配方可从服务端 KubeJS 回调调用 `RecipeModAPI.patchRecipe`，无需重新构建 JAR 或重载全部数据包。改动写入现有配方编辑器的覆盖文件，只刷新目标配方并通知客户端。`clearRecipePatch` 清除该覆盖，恢复当前数据包和 KubeJS 脚本共同提供的基线。普通的 `ServerEvents.recipes` 仍可用来替换或删除配方。

```js
const type = 'gtceu:assembler'
const id = 'gt_shanhai:assembler/material_manipulation/assembler_gravel'
RecipeModAPI.patchRecipe(type, id, JSON.stringify({ duration: 80, eut: 32 }))
// RecipeModAPI.clearRecipePatch(type, id)
```

可改字段：`duration`（刻）、`eut`（正的 EU/t）、`inputs`、`outputs`、`conditions`。未提供的字段保持原值；提供的输入、输出表和条件列表按整字段替换。脚本应在配方加载完成后的服务端线程上调用，不要在配方注册回调中重复写覆盖。

Forge 实机回归：内置配方命中 242 条；装配机和 JEI 均读到 BIN 的碎石产出。在线改方将耗时从 20 改到 80 刻，清除覆盖后恢复 20 刻。KubeJS 删除后配方离开 RecipeManager，清除删除规则后装配机再次成功生产。启用同 ID 外部数据包后，KubeJS 将数据包的黏土产出改为砖，装配机与 JEI 均显示砖。两种 JAR 构建通过，60 项配方相关测试通过；配方区的 ZIP 压缩负载从 251,700 降至 204,767 字节。
