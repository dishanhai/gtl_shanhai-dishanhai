# 全域知识中枢 · 摘星者档案迁移

日期为 2026-11-30。版本为 GTSH 4.9.5.Alpha.1，目标为 Forge 1.20.1。文档 ID 为 `gt_shanhai:star_lifter`，档案编号沿用工程目录的 `UUHI-STC-001`。

## 入口与源数据

- 摘星者终端原「工程档案」按钮打开全域知识中枢的技术档案页。关闭时沿用 Forge 界面层返回同一终端。运行时间轴和科研工作台使用原会话，包含原有研究及运行权限。
- 公共客户端入口为 `/ukn`，可用 `/ukn gt_shanhai:star_lifter#structure` 定位章节。Ctrl+F 打开搜索，目录和搜索结果都可跳转章节。公共入口可读取资料、结构、材料、服务端已同步的配方和公开文明条目。实时字段显示可用性，不用估算值填充。
- 集团与部门、设备册、运行时间轴及文明档案成为同一终端的侧页。继续使用既有品牌清单、目录编号、文案、章节点和解锁条件。资源目录提供简中、繁中和英文版本，且三语用同一组章节 ID。
- 材料来源为 `StarLifterStructure.specifications` 和 `templateCount`。模型复用 `StarLifterTerminalPreview`，支持原有拖动、缩放、正交／透视、星环隔离和爆炸模式，并提供四级材质切换。配方依据实际注册的 `StellarHarvestRecipe.ID` 查询客户端 `RecipeManager`，转换沿用原采集结算规则。
- 实时字段来自原机 `status`、`progress`、`reserve` 和 `evolution` 同步分组。批次、储量与并行保留 `Long`，科研余额以十进制字符串转为 `BigInteger`。档案 UI 按变化更新，资源重载之外不重复解析 Markdown。材料和配方布局按列宽及实际配方对象缓存。

## 架构和原生构建

`com.dishanhai.uge` 持有与游戏类解耦的类型化节点、诊断、组件参数合同、CommonMark/UGM 编译和分章节倒排索引。Forge 资源监听器编译资源包内容并应用新快照，客户端搜索经防抖后在后台执行。UKN 的摘星者组件和机器会话位于 GTSH 展示层，复用 UUK 滚动、焦点、材质、动效及已有机器模型。语法协议见 [UGM 规范](../../docs/guide/UGM_SPEC.md)。

工程蓝图按一批椭圆投影参数调用 `GTStructureNative.guideEllipsePaths`。Rust 计算环阵内外边界和恒星轮廓的采样点，JVM 持有输入与返回数组，客户端缓存本批结果，UUK 负责向量绘制。JNI 对数组长度、段数和非法浮点数设有界限。该接口沿用 GTBSS 的原生加载和散列校验，结构二进制 ABI 保持 1。常规本地构建为当前 OS 和 CPU 打包原生库；`JVM_ONLY` 或不匹配的运行平台会禁用蓝图控件，三维模型仍可浏览。

## GuideME 迁移检查

本次新入口和档案运行时不调用 GuideME。GTSH 现有 GuideME 资源目录有 93 个 Markdown 文件，指南书、商店物品指南反查、配方目录生成及三类自定义配方标签仍使用旧依赖。检查入口为 `GuideRegistration`、`GuideBookItem`、`ShopGuideLookup`、`RecipeTypeSubPageGenerator` 及 `api/guideme`。旧文档为后续批量迁移保留。GuideME 的强制依赖以实际替代、第三方集成及功能对照检查为解除条件。

SH-Better-UI 有 NeoForge 1.21.1 入口，当前 GTSH 仓库的 `settings.gradle` 只定义 Forge 1.20.1 主工程。UGE 核心的包边界允许复用编译器，实际 NeoForge 客户端适配、资源加载和双平台验证仍需实现。

## 验证

- `cargo test --manifest-path native/gtbss/Cargo.toml --locked --features jni --target-dir build/gtbss/cargo` 通过 5 项。
- Gradle `test --tests "*GuideCompilerTest" --tests "*GuideNativeGeometryTest" --tests "*StellarEngineeringTest" releaseJar` 通过 13 项且无跳过。覆盖三语实际 Markdown、分隔线与元数据歧义、嵌套与转义、表格及脚注、搜索、错误位置、原生动态库加载与数值验证，以及既有工程目录回归。
- 成包为 `build/libs/gt_shanhai-4.9.5.Alpha.1.jar`，SHA-256 为 `44B8CF6BFD92A627AEFF30BC95AC59257A834A842B4C75608ABC6CB84C8997BD`。核对了三语资源、CommonMark 等 Jar-in-Jar 依赖、Windows x86-64 原生库及其 SHA-256。
- 在隔离的 Forge 47.4.16 存档中测试最终构建。窗口为 1280 × 840 和 720 × 520，GUI Scale 为 2，语言为简体中文。验证公共命令、章节深链接、中文材料搜索、结果定位、结构模型、一级切换至二级材质、Rust JNI 蓝图，以及机器终端打开、读现场遥测和返回同一终端。材料清单显示模板所需的 114,392 块及 6 个接口位置，机器读数显示待机、储量 144,000、科研点 40、已结算批次与最近并行均为 0。
- 隔离实例的首轮启动错误来自工作目录使用了原工程目录下的 GTLCore 配置，导致缺失空岛设备的注册。改在隔离实例目录启动后完成交互与正常退出。最终运行日志和截图位于 `tmp/ukn-forge-qa-013431/client-final-compact.log` 和同目录的 `screenshots`。
- 资源包覆盖和热重载、其余材质逐级实机复查、专服权限、非 Windows 原生包与长期性能对照需要额外实测。
