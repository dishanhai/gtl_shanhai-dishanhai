# 摘星者终端结构显示与实训诊断修正

入口为 Forge 1.20.1 摘星者主控的全屏恒星工程控制终端。基线工作区提交为 `2381f5772b8ac1f406366d01052bf8c823758fc2`。用户截图记录了 2560 × 1600 界面中的异常旋转、玻璃模糊、晋升扫描禁用、透明网格和分解交叠。

| 入口 | 原因与修正 |
| --- | --- |
| 工程知识库 | Forge 47.4.16 绘制下层界面时传入两个 `Integer.MAX_VALUE` 鼠标坐标。`StellarWorkbenchScene` 现在只对界面范围内的指针计算视差，知识库打开期间相机平滑回到无视差的位置。 |
| 开采管理等玻璃面板 | 原分辨率的模型被面板以低分辨率模糊层高权重覆盖。全屏终端提高共享模糊附件的采样密度，第一遍按原场景物理像素取样，降低模型轮廓处的模糊混合。沿用原有模糊档位与关闭选项。 |
| 阶段晋升实训 | 「定位异常」要求先扫描，强引导在等待修复时却屏蔽了扫描。引导先指向结构诊断和扫描，再引导定位并修复故障，沿用现有扫描提示与模拟事件。 |
| 透明结构 | 4 × 4 的像素舍弃将模型变成规则网格。终端现在先写入最近可见结构的深度，再按连续透明度混合该层；恒星参与深度遮挡。 |
| 结构分解 | 原模式沿同一轴小幅挪动各环，环的投影和实际网格仍会交叠。分解视图直接将四环布置到视图的四个象限，重新适配镜头。渲染、鼠标拾取和标注共用模型位置。 |

## 验收

[Forge 客户端夹具](../src/test/kubejs/stellar_terminal_structure_acceptance.js)通过主控进入全屏终端并点击实际界面控件。实训夹具直接选择「阶段晋升」课程，从新建模拟会话开始。

- Forge 4.9.5.Alpha.4 已重新混淆并通过 `verifyModJar`。97 项定向 JVM 测试通过。`check_guidance_text.py` 检查 8,956 个语言键、106 项 UKN 资源和 93 页 GuideME 文档，报告 0 个错误。
- 对照包 SHA-256 为 `b379ff5ee582d33b3f499dff7736cd6b0987f15ef9297d9603b12dcd2daf883f`。相同配置在知识库过渡中记录到相机偏航 `49241.16`、俯仰 `64997.86`，晋升扫描与定位的实操均未生效。候选对应角度为 `0.30`、`0.52`。[对照日志](../tmp/stellar-terminal-fixes-20261203/baseline.out.log)
- 隔离的 Forge 47.4.16 整合包载入候选 JAR，SHA-256 为 `0f4e41ee23c365e2919541771d714ce9f8ae35f69f9aeb84b74764d499bbc429`。输出为 2560 × 1570，简体中文，GUI Scale 2。7 条现场断言通过，分别核对知识库打开时的相机角度、四环各自的可见表面及鼠标拾取、阶段晋升的扫描和定位异常。客户端与集成服正常退出。[客户端日志](../tmp/stellar-terminal-fixes-20261203/candidate.out.log)
- 同一候选 JAR 在 GUI Scale 4 再通过 7 条现场断言。复核开采页玻璃、透明结构、四环分解和扫描定位截图。两轮客户端日志均无 OpenGL 错误，三个隔离实例及其集成服均已退出。[Scale 4 日志](../tmp/stellar-terminal-fixes-20261203/scale4.out.log) · [Scale 4 开采页](../tmp/stellar-terminal-fixes-20261203/scale4/screenshots/extraction-glass.png) · [Scale 4 分解视图](../tmp/stellar-terminal-fixes-20261203/scale4/screenshots/structure-exploded.png) · [Scale 4 定位异常](../tmp/stellar-terminal-fixes-20261203/scale4/screenshots/promotion-located.png)
- [开采页玻璃](../tmp/stellar-terminal-fixes-20261203/candidate/screenshots/extraction-glass.png)、[透明结构](../tmp/stellar-terminal-fixes-20261203/candidate/screenshots/structure-transparent.png)、[四环分解](../tmp/stellar-terminal-fixes-20261203/candidate/screenshots/structure-exploded.png)和[定位异常](../tmp/stellar-terminal-fixes-20261203/candidate/screenshots/promotion-located.png)均为该客户端直接输出的游戏截图。
- 对照画面左为旧包，右为候选包。[开采页玻璃对照](../tmp/stellar-terminal-fixes-20261203/extraction-glass-compare.png) · [透明网格原尺寸对照](../tmp/stellar-terminal-fixes-20261203/structure-transparent-detail.png) · [四环分解对照](../tmp/stellar-terminal-fixes-20261203/structure-exploded-compare.png) · [扫描提示与控件对照](../tmp/stellar-terminal-fixes-20261203/promotion-before-scan-compare.png)
