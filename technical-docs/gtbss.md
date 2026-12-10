# GT Binary Structure System

## 入口与兼容性

山海 Forge 1.20.1 的 `assets/gt_shanhai/multiblock` 有五份手工维护的 GTBSS JSON 结构映射，分别用于以太相引擎、摘星者、原始终焉引擎、原初模块和归墟视界枢核。摘星者的匹配、预览、功能位置扫描和碰撞共享同一份不可变网格。以太相引擎继续使用原来的调色板、控制器和六个仓位验证。原始终焉引擎、原初模块与归墟各自构建 GT 图案，三个归墟子机复用原初模块布局。混沌演算星环的 JSON 由正式方块布局在构建中生成，随这些结构一起编译。[星环谓词与运行入口](universe-united/chaos-computation/orbital/GTBSS.md)归墟主机的匹配、湮灭和闪电采样共用主机布局。方向、空气、通配符、能力仓、匹配上下文、候选预览和成型语义由链接代码和 GTCEu 1.4.4 负责。转换记录见[原初系列成型图案迁移](primordial-gtbss-migration.md)和[归墟系列结构迁移](guixu-gtbss-migration.md)。

`.mb` 和剩余 GTL BIN 继续走各自的加载入口。旧摘星者 BIN 留在开发资源中，旧归墟 BIN 留在测试资源中，两者用于逐格对照。

| 位置 | 职责 |
| --- | --- |
| `src/main/java/com/dishanhai/gt_shanhai/api/structure` | Java 流式解析、回退编译、BIN 读取、资源解析、缓存和 JNI 桥 |
| `native/gtbss` | Rust 数据核心、CLI 和可选 JNI。Cargo 锁定依赖 |
| `src/gtStructureTool/kotlin` 与 `build.gradle` 中的 `configureGtStructureCompiler()` | 文件发现、并行构建、增量、逐格验证、发布选择和测量 |
| `StarLifterStructure`、`AetherophasicEngineLayout`、`PrimordialStructureTemplates` 与 `GuixuVisionCoreStructure` | 现有机器链接入口 |

## GTBS v1 协议

文件扩展名为 `.gtstructure.bin`。多字节定长字段为小端，VarInt 为无符号 base 128。网格顺序为 `[z][y][x]`，宽度以 UTF‑16 代码单元计数，与 GT 的 Java 字符索引一致。

| 顺序 | 内容 |
| --- | --- |
| 头部 | ASCII `GTBS`，1 字节格式版本，1 字节编译器 ABI，1 字节必需功能位，32 字节源 JSON 的 SHA‑256 |
| 目录 | VarInt 段数。每项依次为段 ID、压缩 ID、展开长度和存储长度。两项长度为 VarInt |
| 段 | 各段依目录顺序连续存放。压缩 ID 0 表示原始段，1 表示 raw Deflate |
| 校验 | 4 字节 CRC‑32，覆盖校验字段以前的全部文件字节 |

段 1 保存除 `aisles` 外的完整 UTF‑8 JSON 对象。附加字段、精确整数、字符串、属性、原始调色板映射及约束描述随结构往返。运行期 Java 谓词通过原符号和注册表重新链接。

段 2 保存网格。尺寸和调色板数量使用 VarInt，调色板按 UTF‑16 代码单元排序。紧随其后的是唯一行字典、由行引用组成的唯一层字典和层引用序列。编码标签 0、1、2、3、4 分别表示 8 位索引、位打包、游程、默认索引加差分位置、双符号位图。位打包低位先写且尾部补零。游程按 `长度、索引` 排列。稀疏位置以正增量记录，第一个位置相对于 -1。共享依据完整内容相等。

段 3 是网格的分块变体。调色板后存分块宽度、分块条数及逐块位打包的数据，行字典保存分块索引，尾块补调色板首项，解码时按宽度裁剪。层字典和层引用序列沿用段 2。Rust 发布编译在有界分析范围内比较分块与普通网格的 Deflate 成本。

读者跳过高位为 1 的未知可选段。协议、ABI、必需功能、目录长度、调色板索引、位打包尾部、网格尺寸与解压长度均需验证。JSON 输入限定 64 MiB，元数据限定 1 MiB，网格最多 64 Mi 格和 1,048,576 行。ABI 变化后切换磁盘目录，旧版本或损坏文件可由有效 JSON 重建。

## 构建与发布

```text
gradle compileGTStructures validateGTStructures verifyGTStructures
gradle analyzeGTStructures benchmarkGTStructures
gradle -PgtStructureBackend=BUILD_NATIVE verifyGTStructures releaseJar
gradle -PgtStructureBackend=FULL_NATIVE verifyGTStructures probeGTStructureNative
gradle cleanGTStructureCache
cargo test --locked --manifest-path native/gtbss/Cargo.toml --features jni
```

Gradle 将编译产物接入 `processResources`，开发环境保留 JSON。编译工具类、Rust CLI、源资源与旧 BIN ZIP 对照文件均参与任务输入。资源由命名空间下的 `multiblock/**/*.json` 发现。未变化的结构按源指纹复用，输出目录清理已删除的结构。

`gtStructureBackend` 支持 `JVM_ONLY`、`BUILD_NATIVE`、`RUNTIME_NATIVE`、`FULL_NATIVE` 和 `AUTO`。自动构建使用 JVM 编译结构，配置 `gtStructureNativeCli` 后使用该 Rust CLI。自摘星者知识中枢版本起，`AUTO` 在受支持的主机上也打包本机 JNI 库供工程蓝图使用。CI 发布使用 `BUILD_NATIVE`，只在构建期运行 Rust。运行期模式按 OS 与 CPU 匹配构建主机对应的库和 SHA‑256。随包库提取到按平台、ABI 和散列区分的缓存目录，复用前校验文件内容。也支持通过 `-Dgtbss.native.path=<本地库路径>` 使用可选原生库。Linux CI 增加 Rust 测试和 JNI 互读任务，本地实测平台为 Windows x86‑64。

结构 JSON 和 GTNH 文本 `.mb` 保留在源码的 `src/main/resources/assets/<命名空间>/multiblock/`，不复制到运行资源，也不进入开发、发布或源码 JAR。Gradle 自动发现两种输入，按相同资源 ID 生成 `.gtstructure.bin`。不写中间 JSON。MB 的空格、空行段和不等长切片保持原样；JVM 编译器负责 MB 桥接，Rust CLI 路径继续负责 JSON。模型、配方和语言 JSON 不受影响。摘星者的旧 GTL BIN 只作为测试对照。

Rust CLI 提供 `compile`、`compile-all`、`verify`、`inspect`、`analyze` 和 `benchmark`。批处理默认最多四个线程，接受一个线程数参数，并按最大源文件估算并发内存上限。CLI 的 `verify` 检查头部、源指纹及 CRC。Gradle 的 `verifyGTStructures` 还用正式 JVM 读者核对完整元数据及每一行。

## 游戏运行期

`GTStructureResources.load(id, resourceManager)` 使用给定服务端资源快照解析 `data/<namespace>/multiblock/<path>.json`。数据包覆盖优先于内置文件。有效源变化会使用新的内容键，原快照保持可用。内置结构使用 classpath 入口，因为现有 GT 定义缓存图案，而摘星者的预览、位置索引和世界状态依赖同一份布局。已成型机器的热替换需要同时处理客户端同步和 GT 成型失效。

L0 优先读内置 BIN，L1 按源 SHA‑256 读写版本化磁盘缓存，L2 按估算字节数和格数缓存不可变解码布局。L3 沿用 GT 定义及机器对链接图案的生命周期。GT 原生匹配器需要展开引用数组，BIN 优化减少中间 JSON 与重复行对象，匹配器自身成本依旧由 GT 管理。运行期编译仅在内置 BIN 和磁盘缓存不可用时触发，JNI 使用一次输入和一次输出数组传输。无可用原生库、ABI 不匹配或编译异常时回退 JVM。

配置位于 `gt_structure_system`，可在山海配置的“缓存与诊断”中修改。默认优先 BIN 并支持运行期编译。L2 默认最多缓存单个 10,000 格的布局，按整个矩形计数，预算 128 MiB。L1 默认预算 1024 MiB，写入时按访问时间清理。两层的容量可设为零以关闭。格数上限旁显示缓存数量、估算内存和命中次数。缓存统计也可通过 `GTStructureResources.statistics()` 读取，JNI 调用次数、传输字节和编译时间由 `GTStructureNative.statistics()` 提供。

## 测量与验收

同机 JDK 21 的结构微基准，5 次预热、15 次采样，表中为中位数。ZIP 数值为实际 Deflate 条目负载，单位字节。解析为流式 Java 基线，旧路径的真实 Forge 冷启动未与之等同。

| 真实结构 | 网格格数 | JSON 原始 / ZIP | Minified JSON / ZIP | JVM BIN / ZIP | JVM JSON 解析 | JVM BIN 解码 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 以太相引擎 | 672,945 | 762,436 / 30,591 | 697,672 / 29,826 | 34,790 / 14,900 | 4.358 ms | 1.080 ms |
| 摘星者 | 4,645,800 | 4,935,290 / 81,194 | 4,725,461 / 80,535 | 137,579 / 59,742 | 9.424 ms | 1.860 ms |

以同一组源码分别执行三次 Forge `releaseJar`。旧资源布局两份 JSON 加旧摘星者 BIN 的 ZIP 条目负载共 173,631 字节。

| 发布组合 | 实际 JAR 字节 | 已迁移结构的 ZIP 条目负载 |
| --- | ---: | ---: |
| BUILD_NATIVE + AUTO | 23,249,325 | 171,527 |
| BUILD_NATIVE + BIN_ONLY | 23,152,280 | 74,642 |
| FULL_NATIVE + AUTO，Windows x86‑64 | 23,452,731 | 171,527 |

Windows DLL 原始体积 395,776 字节，ZIP 条目负载 202,461 字节。与无运行期原生库的 AUTO 成包相比，捆绑原生库增加 203,406 字节。JNI 实际从正式 JAR 校验、提取并载入原生库，与 CLI 单文件编译字节一致。两份真实结构的 JNI 编译加 Java 验证中位数分别为 5.548 ms 和 26.567 ms。

隔离 Forge 1.20.1 实测中，摘星者与以太相引擎均从实际 GT 定义生成图案。摘星者网格尺寸为 180 × 145 × 178，模板共 114,392 个要求方块及六个接口。FULL_NATIVE + AUTO 命中摘星者的 JAR BIN，并通过随包原生库将以太相引擎编译为 17,895 字节的磁盘缓存。无原生库的 BIN_ONLY 包命中两份 JAR BIN，KubeJS 数据资源覆盖经 JVM 运行期编译，下次启动命中持久缓存。

Windows x86‑64 的 Rust CLI 批量测量使用 2 份真实结构和 298 份合成夹具。单线程编译耗时 1,000.2 ms，四线程耗时 547.5 ms，采样到的进程峰值工作集分别为 15,802,368 与 17,829,888 字节。两组产物逐文件 SHA‑256 一致。热运行耗时 47.0 ms、重编译 0 份，修改一个源文件后耗时 47.1 ms、重编译 1 份。Java 逐字段与逐行验证了全部 300 份产物，覆盖了分块段。两份真实结构的分块候选在本次 ZIP 对比中均落选，继续使用普通行及层字典。

3 项 GTBSS Rust 单元测试与 Rust Clippy 通过。未筛选的 Gradle `check` 通过，2,836 项 JVM 测试中 2,835 项通过、1 项跳过。正式 JAR 通过完整性检查。Gradle 的 Rust 批量产物经过 Java 逐字段与逐行验证，重复构建命中 Gradle 的增量检查。受控回归通过 Minecraft 的 `ReloadableResourceManager` 加载两份数据包，验证优先级及替换资源后的网格，并确认先前返回的布局保持稳定。

## 当前边界

- 上述微基准针对首批两份 JSON。跨结构全局池和带方向语义的多轴变换尚未验证收益。LZ4、Zstd、SIMD 和原生驻留缓存暂未启用。
- 数据包支持 `data/<命名空间>/multiblock/<路径>.gtstructure.bin`。装载优先级跨格式一致，同一数据包内优先 BIN。实时成型与客户端图案同步目前接入以太相引擎：以 `data/gt_shanhai/multiblock/aetherophasic_engine.gtstructure.bin` 覆盖后执行 `/reload`；先校验并构建图案，坏包保留当前版本，移除覆盖恢复内置版。已加载且成型的控制器进入 GT 重检，客户端后续打开的结构预览读取新图案。其他机器尚未接入在线重连，不会自动换图案。
- 完整整合包两次尝试 `/reload` 均在 KubeJS 配方处理阶段触发集成服务器看门狗，未取得重载完成结果。现场日志保存于 `tmp/gtbss-forge-qa/bin-only-first-game.log` 和 `bin-only-reload-game.log`。
- 未运行独立服务器、完整机器成型与失效、JEI/EMI 实机渲染对照或整服 GC 基准。
