# 摘星者再激活材料与故障提示

Forge 1.20.1。对照提交为 `2381f577`，工作区含既有改动。用户提供的简中截图覆盖窗口终端、全屏恒星工程与运行控制、结构诊断和 Jade。截图的 GUI Scale 未知。隔离对照使用 `SHDT-TierRoundTrip` 存档副本、1920 × 1080、简中和 GUI Scale 4。

## 入口与显示

- 窗口终端的「恒星」和「控制」页提供「再激活材料」。材料页保留原生物品栏，显示材料图标和所需数量。缺料项标色，悬停可查看材料名称、背包持有量和确切缺口。返回或 Esc 回到打开材料页前的位置。
- 全屏「恒星工程」和「运行控制」直达同一材料对话框。清单逐项显示持有量、所需数量和缺口。窗口与全屏的诊断页在储量限制时也提供材料入口。
- 旧捕获模式使用服务端同步的材料报价和储量状态。面板显示同步中、结构未就绪、只读、规则不可用、储量仍可用、缺料，以及提交和结算回执。确认投入从主物品栏扣料。库存和报价由服务端复核后恢复捕获储量。
- 科研模式标明所列材料适用于旧捕获，材料页提供「星源网络」按钮。母星仍有储量但可开采量为零时提示检查开采层级和目标星源。Jade 按两种储量机制给出下一步。终端等待提示优先显示已同步的储量、端口或催化剂问题，等候结算时可显示最近一次未成功结算的限制。

实现见 [窗口终端](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java)、[全屏工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt)、[材料读取和状态](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarCaptureSupply.java)、[服务端快照](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java)和 [Jade 遥测](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterHudTelemetry.java)。

## 验证

- 旧版 `4.9.6-Alpha.1` JAR 的 SHA-256 为 `71F82BC34EA067BE5C10ADF93475017D10033F7734824134650A435DBE1ED623`。在隔离客户端复现科研启用后窗口恒星页无入口以及全屏按钮跳到运行控制。客户端退出码为 0。[对照日志](../tmp/stellar-capture-supply-20261205/baseline.out.log)
- 52 项定向 JVM 测试通过，覆盖报价变动、材料页状态、捕获规则、演化和 Jade 遥测编码。Forge `releaseJar` 与随后独立执行的 `verifyModJar` 通过。候选 `4.9.6.Alpha.1` 的 SHA-256 为 `9B3C353F6C15712B81C07F38CB31F20707F3D5C0B1D6F190308818D476C155BF`。[定向测试日志](../tmp/stellar-capture-supply-20261205/verify.log) · [候选 JAR](../tmp/stellar-capture-supply-20261205/build/libs/gt_shanhai-4.9.6.Alpha.1.jar) · [候选校验](../tmp/stellar-capture-supply-20261205/final-verify.log)
- 三语资源检查扫描 9,598 个语言键、106 个 UKN 资源和 93 页 GuideME，零错误。文案检查器的 6 项测试通过。
- Forge 47.4.16 隔离客户端使用上述候选 JAR 通过 13 项实机断言。科研场景从两种终端打开材料面板并验证 Esc 返回、全屏控制页直达及星源网络跳转。随后在隔离存档中准备旧捕获耗尽状态，验证缺料时全屏禁用投入，以及窗口和全屏各一次实际扣料并收到储量恢复回执。客户端退出码为 0，集成服已存盘退出。[实机日志](../tmp/stellar-capture-supply-20261205/candidate-payment.out.log) · [窗口面板](../tmp/stellar-capture-supply-20261205/candidate-payment/screenshots/capture-compact-materials.png) · [全屏面板](../tmp/stellar-capture-supply-20261205/candidate-payment/screenshots/capture-fullscreen-materials.png)
- 用户原 T5 存档的 Jade 提示、独立专服和三语窄窗口版式待复验，见 [TODO](../TODO.md)。

## 全屏富文本与 JEI

同一存档、1920 × 1080、简中和 GUI Scale 4。以本专案上一轮候选的[纯文字材料对话框](../tmp/stellar-capture-supply-20261205/candidate-payment/screenshots/capture-fullscreen-materials.png)为对照。

全屏材料行采用 SHBUI 原生富文本的行内物品节点，绘制已同步材料对应的物品模型。整行可悬停，Tooltip 显示物品原有内容、库存数量和快捷键。Tab 可将焦点移到材料行及滚动区域内当前不可见的行。点击、Enter 或 R 查看来源配方，U 查看用途，A 添加 JEI 物品书签。重复按 A 保留已有书签。JEI 缺少相应配方或暂时不可用时，原地显示对应提示。关闭 JEI 后回到同一终端和材料对话框。

界面沿用 SHBUI Forge 1.0.18 的富文本和 JEI 适配，书签沿用 GTSH 已有的 JEI 桥接。实现见 [StellarCaptureRichText.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarCaptureRichText.kt) 和 [StellarWorkbench.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt)。验收使用 [stellar_capture_richtext_acceptance.js](../src/test/kubejs/stellar_capture_richtext_acceptance.js)。

JEI 同步打开新界面期间保留 LDLib 原容器和全屏会话。回到终端后继续使用原材料面板，离开原容器时沿用关闭清理流程。[StarLifterTerminalDisplay.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalDisplay.java)

- 20 项定向 JVM 测试和 6 项文案检查器测试通过，三语检查零错误。以最新工作树通过 Forge `releaseJar` 和 `verifyModJar`。候选 SHA-256 为 `977C4FB49F7D55D21D318730F4B369D0213B99293EF69AA1D5FD599B87E709DA`。[构建日志](../tmp/stellar-capture-richtext-20261205/lifecycle-build.log) · [JAR 校验](../tmp/stellar-capture-richtext-20261205/lifecycle-verify.log) · [候选 JAR](../tmp/stellar-capture-richtext-20261205/build/libs/gt_shanhai-4.9.6.Alpha.1.jar)
- Forge 47.4.16 隔离客户端通过 17 项断言。以 MAX 力场发生器核对行内物品和格式，A 写入 JEI 并保留单条书签，点击及 R 产生该物品的输出配方焦点，U 产生输入配方焦点。三次返回均保留同一个全屏材料面板。Esc 关闭面板，关闭终端会释放全屏工作台。客户端和集成服正常退出。[材料清单](../tmp/stellar-capture-richtext-20261205/lifecycle-verified/screenshots/capture-rich-materials.png) · [物品 Tooltip](../tmp/stellar-capture-richtext-20261205/lifecycle-verified/screenshots/capture-rich-item-tooltip.png) · [实机日志](../tmp/stellar-capture-richtext-20261205/lifecycle-verified.out.log)
