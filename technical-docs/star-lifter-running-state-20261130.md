# 摘星者开采状态与一级环体

适用 Forge 1.20.1、GTSH 4.9.5.Alpha.4。

## 问题与修复

- 截图对应存档的摘星者已经启用恒星演化。存档里恒星解构记录有 1622 刻批次进度，GT 原生配方逻辑的状态为 `IDLE`。实例使用的旧 Alpha.4 JAR 仍从原生配方逻辑为自绘 Jade 取样，因此显示「待机」，批次栏显示横线。本次构建包含当前源码中已经接入演化采集的 `StarLifterHudTelemetry`。
- `StarLifterControllerMachine` 把演化是否正在采集同步给 GT 主机状态灯。标记来自演化运行模式，在禁止工作、结构失效或仓室卸载时清除。普通采集继续沿用 GT 状态。
- 主机增加了一个 LDLib 同步字段。联机协议升至 33，客户端与服务端需一起更新。
- `StarLifterInstallation` 移除一级环体的零相位限制。世界渲染、终端预览和环体碰撞使用同一运行相位，暂停后沿原有减速曲线停下。一级继续使用原贴图，采集时显示环体运动和采集流光。

## 验证

- `StarLifterVisualStateTest` 在修复前复现了一级环体停转。修复后，98 项摘星者和 Jade 定向测试通过，其中包含启动、减速至停止和视觉数据同步。
- `releaseJar` 通过，发布 JAR 与重混淆产物的 SHA-256 均为 `5acb62b87cb8a64a4ade7923e562f80906777ab56b51fb2feddaed72c64865cb`。本次复现使用 `0e61a08d` 的 Kotlin 源码、Kotlin 测试和语言资源，以隔离工作区中正在修改的档案页面。
- 在隔离 Forge 客户端打开原存档副本，实际自绘 Jade 已收到 `PROCESSING 1649/2800` 和 `PROCESSING 2181/2800`，记录在 `tmp/star-lifter-running-forge/first-run.log` 和 `second-run.log`。这两轮运行的是协议升版前的修复包。
- 协议 33 的最终包在同一实例里两次遇到 Architectury 9.2.14 登录异常，栈顶为 `NetworkManagerImpl.sendSyncPacket` 内的 `HashMap.keysToArray`。最终包的客户端主机灯和环体在世界里的开采、停机及恢复流程仍待复验。隔离客户端已退出。
