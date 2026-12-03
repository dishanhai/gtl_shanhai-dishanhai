# 摘星者全屏终端微交互修复

依据 2026 年 12 月 3 日的[审查](stellar-terminal-microinteraction-review-20261203.md)实施，范围为 Forge 1.20.1 摘星者 LDLib 全屏工作台。

## 交互与状态

| 审查项 | 实施结果 |
| --- | --- |
| 光学滑块的临时值残留 | 使用 UUK 带提交条件的滑块接口。正常释放保存变更；Esc、设置列表滚动、控件被遮住、回到起始档位释放和离开界面均结束预览。组内重置先结束正在进行的编辑，再还原持久设置。 |
| 物品抽屉遮挡后的键盘操作 | 每帧用实际绘制的抽屉范围检查控件可见性。抽屉遮到操作时，焦点、Tab 与键盘激活同步受限；指针仍可命中控件露出的区域。抽屉退出后恢复该区域的可达性。 |
| 窄屏导航与键盘焦点 | Tab 与 Shift+Tab 会揭示裁切的导航行，包括实训和知识库。开采和设置的搜索框加入 Tab 顺序。标题栏文字入口显示焦点轮廓。确认框默认高亮「取消」，关闭后将焦点交回发起控件。 |
| 启停与复检回执 | 底栏直接显示等待、确认、拒绝、超时及不可用原因。诊断复检在按钮旁显示同步状态与实际回执。等待期间两处均禁止重复提交，复用原有请求和超时机制。 |
| 按压期间的目标变化 | 按下时记录控件意图，松开时核对。启停、预览切换、星源网络策略和配方等操作另与当前同步值复核，覆盖输入事件之间收到快照且尚未重绘的情形。 |
| 确认框动作语义 | 科研登记用「启用科研」，还原本机配置用「恢复默认值」，再激活恒星用「确认投入」。三处均使用三语资源，保留再激活报价及原有校验。 |
| 配方可用性和开采格子手势 | 普通终端和全屏终端共用 JEI 就绪条件。开采格在按下时提供反馈，松开时核对同一格子及配方。沿用左键来源、右键用途及 Shift+左键工程知识库。滚动或移出释放可取消。 |
| 星环背景上的操作边界 | 恒星工程入口采用较密的玻璃底板和更明确的轮廓。标题栏用关闭图标，启停分别用暂停和播放图标，返回普通窗口保留缩放图标。 |

改动集中在 [StellarWorkbench.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt)、[StellarWorkbenchLayout.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchLayout.kt)、[StellarWorkbenchResources.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbenchResources.kt) 与 [StarLifterTerminalView.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java)。文案位于 [简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json)、[繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json) 和 [英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json) 资源。

## 验证记录

- `python -B .github/check_guidance_text.py` 检查 8,952 个语言键、106 份 UKN 资源、93 份 GuideME 页面，0 错误。人工复核本次新增的三语状态、动作标签和已有文字复用。
- 首次实机打开全屏时，关闭图标因缺少圆角连接属性在生产加载器报错。补齐该属性后，生产解析器成功生成关闭、暂停、播放和返回四个网格，四个图形互不相同。关闭图标已加入现有 SVG 解析测试。
- Forge `releaseJar` 与 20 项终端布局、同步回执和 SVG 解析测试通过。构建使用 SH-Better-UI Forge 1.0.18 和 SH-Common-Lib Forge 0.4.1。隔离构建同时使用独立的输出及项目缓存目录。[构建日志](../tmp/stellar-microinteraction-20261203/final-build.log) · [发行包](../tmp/stellar-microinteraction-20261203/verified/forge/libs/gt_shanhai-4.9.5.Alpha.4.jar)
- [Forge 回归脚本](../src/test/kubejs/stellar_terminal_microinteraction_acceptance.js) 从主控正常入口驱动全屏容器。第二轮隔离客户端通过 31 项断言，覆盖两档缩放、键盘聚焦、抽屉、设置预览、中途更新启停状态、重复复检防护与真实诊断回执。复检的服务器结果为 `action.applied`，关闭音效时仍显示「服务器已确认」。客户端和集成服务器已正常退出。该轮验证的 55 个终端类和关闭图标与发行包逐字节一致。[第二轮日志](../tmp/stellar-microinteraction-20261203/run2-latest.log) · [低动效键盘焦点](../tmp/stellar-microinteraction-20261203/client/screenshots/stellar-micro-scale4-keyboard-reduced.png) · [静音复检回执](../tmp/stellar-microinteraction-20261203/client/screenshots/stellar-micro-recheck-receipt-muted.png)
- 第三轮使用正式重映射包，39 项断言通过。底栏实际暂停并恢复开采，两次均收到 `action.applied`。等待回执时连点只发送一次请求。模拟 JEI 运行时缺失后，配方入口禁用。还原运行时后，入口恢复可用。客户端正常退出，集成服务器保存了所有维度。[第三轮日志](../tmp/stellar-microinteraction-20261203/client/logs/latest.log) · [暂停开采回执](../tmp/stellar-microinteraction-20261203/client/screenshots/stellar-micro-dock-confirmed-false.png) · [恢复开采回执](../tmp/stellar-microinteraction-20261203/client/screenshots/stellar-micro-dock-confirmed-true.png)

独立服多用户、拒绝和超时回执的实际画面、星源网络配方同步、其余确认框和开采格的完整 JEI 手势，继续在[项目待办](../TODO.md#摘星者恒星工程全屏工作台)跟踪。
