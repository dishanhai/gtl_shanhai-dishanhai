# 摘星者 T3 晋升前置与全屏科技树入口

Forge 1.20.1。对照工作区提交为 `2381f5772b8ac1f406366d01052bf8c823758fc2`。用户截图为 2560 × 1600 简体中文界面，截图中的 GUI Scale 未知。隔离客户端使用同一 `SHDT-TierRoundTrip` 存档的副本，分别安装对照与候选 JAR。

## T3 晋升

- [演进规则](../src/main/resources/data/gt_shanhai/star_lifter/evolution.json)将等离子回收、物质压缩、引力平衡、深度勘探设为 T3 晋升协议的直接前置，科技树依现有同步字段绘制四条依赖边。四项各需 5,000 SRP。T3 晋升协议和晋升本身仍分别消耗 1,000 和 10,000 SRP。
- [科研进度](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionProgress.java)在研究、自动科研和最终晋升时检查配置中的依赖。对已持有协议的 T2 账户，晋升仍核验当下的前置完成情况。拒绝时保留科研点、协议和阶段。已经晋升的账户保留其阶段与研究等级。
- 终端、工程认证和实训按同一依赖显示晋升条件。继承奖励跨越阶段时补齐所授予协议的依赖。服务器数据包可用现有 `prerequisites` 字段调整前置。

## 全屏终端

- [全屏工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt)在左侧服务区新增「科技树」，底栏提供同一入口。底栏入口可在紧凑导航和沉浸模式使用，原「恒星工程」页入口继续调用同一科研工作台。
- 入口使用现有三语语言键、按钮焦点、库存操作检查及科研工作台生命周期。打开和返回过渡定位到触发入口，入口离开可见区时使用底栏位置。

## 验证记录

- 修复前，回归测试复现缺少等离子回收仍能研究 T3 晋升协议。回归用例覆盖四项分别缺失、持旧协议时拒绝晋升且余额不变、补齐后成功、旧阶段保留、工程条件和继承奖励。
- 对照 JAR 为 Forge 4.9.5.Alpha.4，SHA-256 `b379ff5ee582d33b3f499dff7736cd6b0987f15ef9297d9603b12dcd2daf883f`。GUI Scale 2、简体中文的工程总览同时缺少左栏和底栏入口。对照客户端及集成服正常退出。[对照画面](../tmp/stellar-t3-promotion-20261203/baseline/screenshots/fullscreen-overview.png) · [对照日志](../tmp/stellar-t3-promotion-20261203/baseline.out.log)
- 候选 JAR 为 Forge 4.9.5.Alpha.4，SHA-256 `5dd1515d145a475a1743de8a7ac207cbc6d679963de7e561471a43d32e2e8085`。`releaseJar`、`verifyModJar`、8 项 Rust 测试和 26 个结构包校验已完成。候选 JAR 内的演进配置包含四项 T2 科技，指引资源扫描报告零错误。[JAR 校验日志](../tmp/stellar-t3-promotion-20261203/verify-jar.log)
- 工作区随后的整库复编译遇到同期工程档案源码编译错误，涉及 `ArchiveGuidePage.kt`、`ArchivePages.kt` 和 `StellarEngineeringArchive.kt`。将已验证的候选 JAR 在隔离目录映射回开发命名空间后，摘星者的 19 个 JVM 测试类共 123 项测试通过。独立服务端的旧 T2 存档流程待复测。[工作区复编译日志](../tmp/stellar-t3-promotion-20261203/build.log) · [候选专项回归](../tmp/stellar-t3-promotion-20261203/snapshot-tests.log)
- [隔离客户端夹具](../src/test/kubejs/stellar_fullscreen_research_acceptance.js)从机器主控打开全屏界面，通过 6 条实际交互断言。GUI Scale 2 以鼠标从左侧打开科技树并用 Esc 返回。GUI Scale 6 以 Tab 聚焦底栏，按 Enter 打开，再用 Esc 返回同一终端。候选客户端与集成服正常退出。[全屏总览](../tmp/stellar-t3-promotion-20261203/candidate/screenshots/fullscreen-overview.png) · [打开科研工作台](../tmp/stellar-t3-promotion-20261203/candidate/screenshots/fullscreen-technology-tree.png) · [紧凑布局](../tmp/stellar-t3-promotion-20261203/candidate/screenshots/fullscreen-compact-overview.png) · [运行日志](../tmp/stellar-t3-promotion-20261203/candidate.out.log)
