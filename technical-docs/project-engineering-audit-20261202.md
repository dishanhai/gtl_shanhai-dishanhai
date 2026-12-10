# GTSH 项目工程审查归档

审查日期为 2026-12-02。基线为 `master` 的 `2381f577` 及审查时的工作区内容，包含未提交和未跟踪文件。范围覆盖 Forge 1.20.1 主模组、NeoForge 1.21.1 指南、Rust 与 OpenGL 路径，以及整合包交付。Kotlin 和 Java 的独立清单见 [Kotlin 与 Java 问题清单](kotlin-java-audit-20261202.md)。

优先保护玩家数据和成功回执，随后建立完整候选包的构建与验收基线。P1 表示数据或交付正确性问题，P2 表示有明确触发条件的运行、兼容或构建风险，P3 表示维护和结构债务。

## 项目与交付

| 编号 | 优先级 | 问题与证据 | 修正方向 |
| --- | --- | --- | --- |
| G-01 | P1 | **整合包交付超出 CI 验收范围。** 安装需要匹配的主模组、KubeJS 内容、共享库和工具模组。现有流水线打包并校验两种主模组 JAR，仓库内未找到完整分发包的组装和验收入口。README 已记录同为 4.9.4 的协议 22 和 23 无法联机。[安装说明](../README.md#L38) · [CI 构建](../.github/build-forge.sh#L17) | 用发行清单锁定源码、协议、依赖和附件哈希。对同一套候选安装件做客户端与专服冒烟。 |
| G-02 | P2 | **干净检出的构建依赖本机配置和动态解析。** 仓库未跟踪 Gradle Wrapper，本地批处理写死 JDK 路径并使用被忽略的 Gradle 安装目录。Forge 本地按相邻产物版本挑选依赖，NeoForge 默认引用特定相邻 JAR，CI 每次选最新兼容共享库。README 英文仍描述固定提交。[本地脚本](../簡易構建.bat#L8) · [Forge 构建](../build.gradle#L106) · [NeoForge 构建](../neoforge-1.21.1/build.gradle#L48) · [CI 解析](../.github/workflows/build.yml#L38) · [README](../README.md#L131) | 建立可从干净检出执行的构建入口。分别运行锁定依赖的发行构建和跟踪新版的兼容性检查。 |
| G-03 | P2 | **兼容性声明宽于自动验证范围。** 工作区配置共 14 份 Mixin JSON、328 条注册项。编译使用指定 GTLCore 和 GTLAdditions JAR，模组元数据声明最低版本起的开放区间。现有工作流未接入 NeoForge 指南构建、专服启动、游戏内 KubeJS 验收或 GPU 探针。部分 Mixin 测试检查源码文字及声明，发布 JAR 的注入命中仍需运行验证。[Mixin 配置](../build.gradle#L213) · [依赖范围](../src/main/resources/META-INF/mods.toml#L24) · [测试示例](../src/test/java/com/dishanhai/gt_shanhai/mixin/GtlCoreGraphPresenceCompatibilitySourceTest.java#L35) · [CI 回归入口](../.github/workflows/build.yml#L108) | 按实际支持的整合包版本运行重映射 JAR 的客户端和专服启动检查，对关键 Mixin、握手和旧档加载作断言。为 NeoForge 指南建立独立构建检查。 |
| G-04 | P2 | **核心、平台和客户端职责依赖包名维持。** Forge 主模块同时承载机器、AE2、商店、存档、指南和渲染。NeoForge 通过包名过滤直接编译主工程的 UGE 源码。摘星者端口结算横跨机器 tick、能源、区块、虚拟盘和磁盘事务。[Forge 初始化](../src/main/java/com/dishanhai/gt_shanhai/GTDishanhaiMod.java#L188) · [UGE 源集](../neoforge-1.21.1/build.gradle#L10) | 逐步隔离指南核心、平台适配和客户端入口。端口事务先测量热路径，再按数据所有权拆分。 |
| G-05 | P3 | **发布待办与依赖来源难以从克隆追溯。** 审查时工作区约两千个变更或未跟踪路径。项目依赖本地 `TODO.md` 记录未完成验收，该文件被 Git 忽略。Git 还跟踪了 36 个依赖 JAR，合计约 216 MB，部分组件有多个版本。[忽略规则](../.gitignore#L47) · [本地依赖选取](../build.gradle#L155) | 让发布阻塞项与候选提交绑定。为本地和定制 JAR 记录来源、用途及哈希。 |
| G-06 | P2 | **CI 产物上传先于回归。** 工作流先校验并上传主模组 JAR，再运行 `check`。README 已明确这些产物用于测试，回归失败时仍可下载已上传的 JAR。[工作流](../.github/workflows/build.yml#L89) · [产物说明](../README.md#L124) | 在完整候选包的交付入口加回归门槛，明确区分可供诊断的构建和通过验收的候选。 |

## Kotlin 与 Java 摘要

| 编号 | 优先级 | 问题与验证状态 |
| --- | --- | --- |
| K-01 | P1 | 实训档案读取失败后允许写回原路径。隔离复现中，格式 2 被改写为格式 1，原字段消失。 |
| K-02 | P2 | 实训客户端 tick 同步压缩并写检查点。已核对调用链，尚无客户端帧时数据。 |
| K-03 | P3 | 约 4,600 行的科研工作区把客户端绘制、交互、实训入口和状态编排放在 `common`。已核对结构和依赖，专服加载未实测。 |
| J-01 | P1 | SDA 导出写入失败时正常返回，命令仍按成功处理。写入失败已在隔离目录复现，命令分支经源码核对。 |
| J-02 | P2 | SDA 加载将确实为空和记录缺失都视作可从外部文件恢复。已核对判断条件，旧内容回填待游戏验证。 |
| J-03 | P2 | 摘星者端口结算在服务端 tick 等待磁盘，虚拟盘路径还会序列化整份虚拟单元存档。已核对调用链，放大程度待压测。 |

上述条目的触发条件、源码位置和验收条件见 [独立问题清单](kotlin-java-audit-20261202.md)。

## Rust 与 OpenGL

| 编号 | 优先级 | 问题与证据 | 验收方向 |
| --- | --- | --- | --- |
| R-01 | P2 | **一次生命周期更新跨 Java/Wasm 边界六次。** 同一组运动参数求值两次，两组包络各求值两次。Rust 每次重新计算再返回一个标量。[Java 调用方](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterLifecycle.java#L28) · [Rust 导出](../src/main/rust/star_lifter.rs#L49) | 比较批量返回与现有实现在 Chicory 中的耗时、分配和数值一致性。 |
| R-02 | P3 | **指南几何 JNI 接口缺少游戏调用方。** 本仓库对 `guideEllipsePaths` 和 `guideGraphLayout` 的调用只找到测试，知识图谱仍走现有布局。[JNI API](../src/main/java/com/dishanhai/gt_shanhai/api/structure/GTStructureNative.java#L48) · [图谱布局入口](../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScene.kt#L117) | 接入实际游戏路径并验证首次调用、降级及结果一致性，或缩小公开 API 范围。 |
| R-03 | P3 | **JNI 验证模式与上传包不同。** CI 用 `FULL_NATIVE` 验证 JNI，用 `BUILD_NATIVE` 构建上传的 JAR。后者使用 Rust CLI 处理构建期结构，发布 JAR 无 JNI 捆绑。[CI 验证](../.github/workflows/build.yml#L83) · [CI 打包](../.github/build-forge.sh#L17) · [后端配置](../build.gradle#L798) | 按计划交付的平台和后端验收实际产物，覆盖 JNI 有无两种情况下的游戏入口。 |
| GL-01 | P2 | **折射纹理分配受像素解包缓冲绑定影响，分配失败后同尺寸不重试。** RTX 4060 隔离探针中，默认状态截取成功，绑定小型 PBO 后返回 0 并报 `GL_INVALID_OPERATION`，解绑后同尺寸仍返回 0。[折射截取](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L143) · [纹理分配](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L203) · [Khronos 规范](https://github.com/KhronosGroup/OpenGL-Refpages/blob/main/gl4/glTexImage2D.xml) | 分配时保存并恢复 PBO 绑定，成功后提交缓存状态。验证失败恢复、同尺寸重试和资源重载。 |
| GL-02 | P2 | **折射覆盖调用方颜色写入掩码。** `finally` 无条件打开 RGBA 写入，截取失败提前返回也执行。已核对源码，后续合成影响未做游戏内验证。[折射状态恢复](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRefraction.java#L121) · [HDR 的恢复方式](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarHdr.java#L127) | 用非默认掩码覆盖成功、提前返回和异常路径，检查返回时的状态与调用前一致。 |

## 实际验证

- 摘星者 Rust 宿主测试 8/8，启用 JNI 的 GTBSS Rust 测试 7/7。
- CI Python 单元测试 9/9，整合包护甲脚本测试 6/6。
- 指引校验器检查 8,790 个语言键、40 份 UKN 资源及 93 个 GuideME 页面，报告 0 错误及人工复核提示。
- 隔离复现实训档案覆盖、SDA 导出静默失败及折射截取失败。SDA 命令未在游戏中执行，折射探针只验证截取路径。
- 完整发行包组装、Forge 全量回归、NeoForge 构建、专服压测和游戏整合验收未在这两轮审查中执行。
