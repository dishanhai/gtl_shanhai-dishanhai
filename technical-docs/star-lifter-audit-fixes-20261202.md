# 摘星者代码质量审查修复

## 存档与生产

- [恒星演化账本](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java)区分 4,096 位的配置及操作输入和由 NBT 保存的累计金额。旧账本仍按原有格式读取。已有文件加载失败时拒绝创建新账本，待恢复日志也先校验账本再写入区块、背包或其他后镜像。
- [结算与出仓](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java)分开执行。当前配方失效时，仍可在设备允许运转和出仓的条件下排出已结算产物，并可直接改选有效配方。有效批次仍受原有改配方限制。
- [实验观测](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarExperimentBook.kt)记录实际推进刻。短暂取下电路会中断连续工作计数，已观测的批次可在恢复后继续。结算阶段只在每次检查确实缺少电路时延续等待。
- [满批准入](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOperationalBudget.kt)区分理论并行不足和能源预算不足。两者都在提取水和电之前拦截，科研预测与现场结算沿用同一判定。

## 工程、终端与渲染

- [现代化工程](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarModernizationProject.kt)在目标阶段移除、等级或覆盖率改变后标记过期，并保留工程标识与已施工步数。落盘将过期标记写在旧版可识别的暂停状态旁，旧版读取时保持暂停。重新申请使用当前规则。自动施工先核实位置权限及材料供应，再分配等级配额。
- [终端](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalSync.java)接收终级和 Ω 晋级凭据。实训与科研覆盖层进出时，订阅按当前可见页面计算。紧凑实训欢迎页优先给等待和失败提示留出整行空间。
- [黑体纹理上传](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSpectrum.java)为查找表设置独立的像素解包参数，并恢复原状态。[世界渲染](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterRenderer.java)按真实距离分配折射及细节预算，按相机深度绘制重叠日冕，按装置半径归一化的坐标继续用于着色。

## 文案

三个状态键此前没有对应值。本次沿用现有工程状态、满批下限和结构并行术语。

| 键后缀 | 简体中文 | 繁體中文 | English |
| --- | --- | --- | --- |
| `evolution.project.expired` | 目标已过期 | 目標已過期 | Target expired |
| `evolution.limit.capacity` | 结构并行不足 | 結構並行不足 | Insufficient structural parallel |
| `evolution.tree.system.limit.capacity` | 结构并行低于满批下限 | 結構並行低於滿批下限 | Structural parallel below the full-batch minimum |

## 验证

- Forge 1.20.1 的隔离 `releaseJar` 构建成功，版本为 `4.9.5.Alpha.4`。186 项定向 JVM 测试及 8 项摘星者 Rust 测试通过。新增用例覆盖账本累计值、旧文件保护、工程读回、实验等候、满批准入、施工配额与工程凭据。
- 三语指引检查无错误，6 项指引校验器测试和 KubeJS 验收脚本语法检查通过。
- OpenGL 探针验证了非零解包参数和已绑定 PBO 下的黑体纹理上传，全部纹素与默认状态下一致，并核对调用结束后的状态恢复。
- Forge 47.4.16 的隔离客户端通过 8 项星源网络断言。打开实训后，实际服务端菜单切换到科研订阅。关闭实训后，同一菜单恢复星源网络订阅。客户端与集成服务端保存后正常退出。
- 联机供料、配方及规则热重载后的现场操作、小视口三语版式和不同半径装置同屏仍待专项实机复验。
