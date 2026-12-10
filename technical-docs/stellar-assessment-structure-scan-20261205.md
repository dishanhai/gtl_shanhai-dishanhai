# 综合工程实习结构扫描定位

入口为 Forge 1.20.1 摘星者工程实训的「综合工程实习 → 结构诊断 → 扫描结构」。报告截图中的扫描线已触发，右栏统计了三处组件异常，视口仍在原施工片区且「定位异常」被禁用。对照工作区提交为 `2381f577`，验收使用隔离实例的简体中文和 GUI Scale 4。

[实训工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt)在考核扫描到组件故障后，使用模拟结构给出的真实坐标打开首处异常的局部剖面。视口为可见的异常位置绘制轮廓，缺件使用可拾取的中性占位。修复后可按「定位异常」跳到余下的首处异常。供能或共鸣故障沿用各自的回执。

考核仍由玩家判断正确的组件型号和等级。扫描和定位属于诊断操作，计分沿用既有提示机制。课程资源、语言键和检查点格式沿用原有定义。

[Forge 客户端夹具](../src/test/kubejs/stellar_terminal_structure_acceptance.js)覆盖晋升课的扫描与定位，以及综合工程实习中从故障计数到实际拾取、安装和继续定位的路径。

## 验证

- JDK 21、Gradle 8.8 离线执行 28 项实训定向测试，全部通过。Forge 4.9.6.Alpha.1 候选包完成重新混淆。[构建日志](../tmp/stellar-assessment-scan-20261205/package.log)
- 指引检查覆盖 9,665 个语言键、106 项 UKN 资源及 93 页 GuideME 文档，报告 0 个错误。
- 首个候选客户端在实训界面打开前遇到轨道预览 Mixin 和 GTLCore 冲突。工作区的轨道预览优先级调整纳入重建后，JAR 完整性校验通过，隔离客户端成功进入实训。[崩溃记录](../tmp/stellar-assessment-scan-20261205/candidate/crash-reports/crash-2026-12-05_21.51.19-client.txt) · [重建校验](../tmp/stellar-assessment-scan-20261205/verify-client-retry.log)
- Forge 47.4.16、1920 × 1080、GUI Scale 4 下通过 12 条现场断言，覆盖阶段晋升诊断，以及综合工程实习中扫描前禁用定位、扫描后标出缺件、鼠标拾取、从组件库选择并安装、定位下一处、提示消耗仍为零。客户端正常退出。候选 SHA-256 为 `fc6d9d1bea9ffdbb5ae65099e048a1a4c9549ae00c835fb9d68ff56de1e9b2d6`。[现场日志](../tmp/stellar-assessment-scan-20261205/candidate-palette.out.log) · [扫描前](../tmp/stellar-assessment-scan-20261205/candidate-palette/screenshots/practicum-before-scan.png) · [扫描后](../tmp/stellar-assessment-scan-20261205/candidate-palette/screenshots/practicum-scanned.png) · [安装后定位下一处](../tmp/stellar-assessment-scan-20261205/candidate-palette/screenshots/practicum-next-fault.png)
- 旧包对照夹具在进入课程前超时。报告截图提供了原始问题画面，隔离候选使用新建考核会话验证修复。

## 2026-12-08 组件选取与原位替换

源码基线为 `4379528d`。用户提供的简体中文画面为 2560 × 1600，GUI Scale 和实际加载的 JAR 版本待核对。综合工程实习的施工页选中了 `(80, -1, 3)`，在位组件和默认工具都是 1 级摘星者承力梁。结构模板在该坐标要求 1 级摘星者输运导管。

施工按钮显示当前工具型号。组件库打开后独立筛选和翻页，选择后焦点回到入口。选中已扫描的故障位置时，右栏并排显示在位组件和设计规格。由学员选择型号和等级，再使用「安装组件」执行原位替换。客户端夹具同时覆盖补装缺件和换掉已占位的错误型号。

- 28 项实训定向测试通过，三语指引检查报告零错误，Forge 4.9.6.Alpha.2 候选包完成重混淆并通过归档校验。
- 隔离客户端首轮在入职界面出现后等待主控菜单超时。复跑成功打开主控菜单，随后在等待晋升练习的「结构诊断」按钮时超时，未执行换件断言。两轮均完成存盘并退出。[复跑日志](../build/local/stellar-component-picker/client-retry.log)
- 待实机复验的入口为「综合工程实习 → 结构诊断 → 扫描结构 → 选中已占位的错误组件 → 选组件 → 安装组件」。核对右栏目标规格、安装后的实际型号和剩余故障数，并在用户原窗口尺寸核对长组件名称。
