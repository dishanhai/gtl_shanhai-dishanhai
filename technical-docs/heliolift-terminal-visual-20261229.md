# 举星者终端 · 5.0.1.Alpha.2 视觉验收

## 改动前

2026-12-29 在本地 `master` 的 `db3455051fc7360487a36381ca75e7aaac4e8421` 和当时已有的工作区改动上冻结输入。先打包并记录旧界面。基线主包 SHA-256 为 `f5cc46b27f1069a7276710176c899c041b9c2e7b298f08eb8405a94127e6c984`。本页的对照均指这份本地快照。

- [部件交互](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftPart.java)和[主机交互](../src/main/java/com/dishanhai/gt_shanhai/common/machine/heliolift/HelioliftControllerMachine.java)共用[举星者终端](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftTerminal.kt)。本轮从下极锚座空手调用方块交互。未改动另一台设备「摘星者」的界面。
- O 型锚座位于 (800, 88, 800)。窗口 1920 × 1080，GUI Scale 2、3、4，另测 1280 × 960、GUI Scale 4。镜头复位后偏航约 −0.39 弧度，俯仰约 0.52 弧度，缩放 100%。原图在 `build/hv29/base1/game/screenshots/`，共 36 张。
- 机主场景用另一个离线副本，常规型锚座位于 (1350, 114, 800)。原包在 1920 × 1080、GUI Scale 3 和 1280 × 960、GUI Scale 4 收到服务端回执，12 张原图在 `build/hv29/originalowner/game/screenshots/`。生产保持暂停。
- 旧界面的光路状态、数值与选中项都使用暖色。右栏的多层边框压缩了可读区域。1920 × 1080、GUI Scale 4 时，相机工具另占一行，右栏底部的复扫说明需要滚动查看。

## 视觉和交互

| 区域 | 调整与验收要点 |
| --- | --- |
| [工作区](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftDesk.kt) | 双行标题有足够空间时，镜头工具进入顶栏。480 × 270 的逻辑窗口内，模型区高度由 142 增至 166。窄窗仍独立排布，输入和绘制共用尺寸。 |
| [画布](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftCanvas.kt)及开场 | 靛蓝底、银蓝读数，复用场景玻璃、终端字形与图标。选中有固定刻线，键盘焦点有外框。高对比使用实底，减少动态效果沿用已有设置。 |
| [检查栏](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftReadout.kt) | 光路、方块计数、坐标和操作说明共用一块面板。未知用浅紫，已确认受阻用暖橙，保留文字、位置及未检查区间的斜纹。光路受阻与方块完全匹配可以同时成立。 |
| [仪表](../src/main/java/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftInstrument.java) | 扫描期间显示已检查数，结束后显示已匹配数。24 段按实际比例向下取整，保留精确分子与分母。仪表着色器不匹配或横向空间不足时，未满进度改用分段横条。 |
| [机器控制](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/heliolift/HelioliftPlanPanel.kt) | 未取得机控数据时居中显示访问说明，重试按钮与分页提示分行。等待回执时不重复发起请求。运行、方案和配方复用升级树导航图标，配方编号和名称共同组成一个焦点与点击区域。 |

本次沿用原有中英文语言键、参数、物料、配方编号与旁白。没有调整服务端授权、生产、结算、存档格式或镜头初值。光路标记与机控标题反映现场检查或回执，界面图示本身不确认生产结果。

## 验收条件

本地隔离构建使用 JDK 21.0.11、Gradle 8.8、SHBUI 1.0.18 dev、SHCLIB 0.4.2 和 Kotlin for Forge 4.12.0。通过临时初始化脚本提供 Gradle 自带的 Ant，沿用工程的任务和断言。开启 `gt_shanhai.test.terminalGL` 检查实际 OpenGL 绘制。处理流程参见[开发交付](development-delivery.md)。

离线单人副本运行 Minecraft 1.20.1、Forge 47.4.16、GTLCore 1.2.3.3-fix5、GTLAdditions 3.6.9Custom-fix1、SHBUI 1.0.19、SHCLIB 0.4.2、Kotlin for Forge 4.12.0、JEI 15.49.0.200、Embeddium 0.3.31 和 Oculus 1.8.0。每次启动核对 97 份依赖、安装包摘要和终端类的加载来源。高对比和减少动态效果通过 UUK 临时预览在客户端主帧缓冲区绘制，结束后复查设置。

`build/hv29/` 下的构建副本、画面及验收日志为本地证据。每次运行的 `inputs.json`、`loaded.json`、`events.json`、`shots.json` 和 `exit.json` 分别记录输入、类来源、交互、图片摘要及退出状态。

## 本轮结果

- 受影响的界面相关回归为 960 项，其中客户端举星者包 307 项。`-PskyGL fullTest` 通过，完整入口共 5,858 项、0 失败、0 错误、0 跳过。Rust 8 项、KubeJS 12 项、Python 100 项也通过。
- `-PgtStructureBackend=BUILD_NATIVE assemble releaseJar verifyModJar` 通过。最终主包位于 `build/hv29/release/`，主包 SHA-256 为 `7f253dee9c6a839eb2466acc13a302e64fb2b455581fcdbc556e6d33e23a79a5`。本轮没有替换日常实例或提交 Git。
- 最终 JAR 的隔离客户端复验为 38 张画面、883 个活动按钮矩形、0 个边界越界或矩形重叠。GUI Scale 2、3、4，1280 × 960 窄窗，简中、繁中、英文资源重载，减少动态效果、高对比、焦点、拖出取消、键盘操作和 37% 扫描进度均已复验。O 型 8/8、阻塞后的 7/8、恢复后的 8/8 与基线镜头一致。
- 另一份已绑定的常规型隔离存档在 1920 × 1080 和 1280 × 960 下收到 READY 机控回执。运行、方案、配方三个页签均绘制完成，105 个规划器目标完成边界和重叠检查。测试前后 `gt_shanhai_heliolift.dat` 及 WAL 摘要保持一致。

对照图使用同一份游戏原图逐像素堆叠，调整前在上，调整后在下。主界面可见于 `compare-g4-entry.png`，机控与受阻光路的对照可复用 `compare-control.png` 和 `compare-fault-path.png`。`build/hv29/` 是本地忽略目录，清理构建缓存会同时清理这些证据图。

最终隔离运行的日志还保留了整合包本身的 `BufferBuilders have been leaked` 退出警告。它只出现在客户端关闭阶段，启动、绘制、资源重载、状态恢复和退出码均通过，本轮没有把它归因给举星者 UI。专用多人服务器、日常存档部署和 NeoForge 指南仍未在本轮覆盖。
