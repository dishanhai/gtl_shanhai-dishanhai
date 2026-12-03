# GTSH Kotlin 与 Java 问题清单

审查日期为 2026-12-02。范围为 Forge 1.20.1 主模组，基线为 `master` 的 `2381f577` 及当时的工作区源码。Rust、OpenGL 和整体交付问题见 [项目工程审查归档](project-engineering-audit-20261202.md)。

## Kotlin

### K-01　P1 · 实训档案读取失败后覆盖原档

- **触发与影响** 档案存在，但读取失败或格式超出支持范围。加载逻辑创建空进度，退出欢迎页等保存操作会用它替换原文件，原进度及未知字段可能丢失。
- **验证** 用当前源码和隔离 NBT 文件复现。原始 `Format=2` 含标记字段，构造档案后调用 `dismissWelcome()`，返回成功。磁盘文件变成 `Format=1`，标记字段消失。
- **修正与验收** 区分新档与读失败，保留原文件并提供可恢复状态。测试不受支持版本、坏档、首次建档和合法旧档迁移，确认失败时文件字节保持原样。
- **位置** [格式验证](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L93) · [错误后初始化与首次写入](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L143) · [落盘](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L252)

### K-02　P2 · 客户端 tick 同步落盘

- **触发与影响** 实训期间有待保存变更，客户端 tick 达到 40 次的检查点间隔后会直接保存。NBT 压缩、临时文件写入和替换都占用调用线程，慢盘或档案增长时可能出现可见卡顿。
- **验证** 已核对从客户端 tick 到文件替换的调用链。客户端帧时与 I/O 耗时待测。
- **修正与验收** 在客户端线程取得快照，后台按档案顺序写入并回传结果。验证连续变化、关闭工作台、写失败、重试及重新进入时的检查点顺序。
- **位置** [客户端 tick](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L220) · [检查点入口](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt#L359) · [同步写入](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt#L252)

### K-03　P3 · 科研工作区汇集客户端和业务协调职责

- **触发与影响** 科研工作区约 4,600 行，位于 `common`，同时承接绘制、输入、实训入口和终端状态。读数与系统模块还引用它的格式化接口，调整展示会跨多个模块，业务规则也难以脱离客户端工作区测试。
- **验证** 已核对源文件及反向依赖。专用服务端加载尚未实测。
- **修正与验收** 先把客户端工作区与可独立测试的状态、格式化和操作规则分离。在 Forge 客户端验证常用入口和返回流程，在专服验证启动与打开终端所需的同步。
- **位置** [科研工作区](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt#L50) · [系统读数的反向依赖](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchSystems.kt#L73)

## Java

### J-01　P1 · SDA 导出失败后发出成功回执

- **触发与影响** 导出目录不可写、目标被占用或写入中断。写入直接使用 `FileWriter`，捕获异常后正常返回。单个及批量命令可能报告导出完成，玩家却没有得到相应导出件，已有文件也可能被部分覆盖。
- **验证** 在隔离目录把目标目录替换成普通文件。真实 `persist()` 正常返回，导出文件不存在。对照组在可写目录生成文件。命令无条件发送成功回执经源码核对。
- **修正与验收** 明确传递写入结果，使用临时文件和成功后的替换。验证写失败保留旧文件、部分批量失败如实统计，以及命令反馈与实际产出一致。
- **位置** [导出存储层](../src/main/java/com/dishanhai/gt_shanhai/api/ae/DShanhaiSdaContentStore.java#L61) · [批量导出](../src/main/java/com/dishanhai/gt_shanhai/command/DShanhaiCommands.java#L1770) · [单个导出回执](../src/main/java/com/dishanhai/gt_shanhai/command/DShanhaiCommands.java#L1820)

### J-02　P2 · SDA 恢复混淆空盘和缺失记录

- **触发与影响** 世界数据中同一 UUID 的内容为空，实例目录仍有该 UUID 的外部导出件。加载条件只判断内容是否为空，可能把旧导出件读回已经清空的盘。跨世界分发也复用同一路径。
- **验证** 已核对正常加载和只读加载的条件。旧内容回填尚未在游戏内复现。
- **修正与验收** 让世界存储能表达「存在且为空」，为缺失记录和显式导入规定单独行为。覆盖旧世界空盘、首次导入、有效世界记录及损坏导出件。
- **位置** [只读与普通加载](../src/main/java/com/dishanhai/gt_shanhai/common/item/SuperDiskArrayInventory.java#L401) · [内容读取](../src/main/java/com/dishanhai/gt_shanhai/api/ae/DShanhaiVirtualCellSavedData.java#L166)

### J-03　P2 · 摘星者端口提交阻塞服务端 tick

- **触发与影响** 实际输入、输出或能源等操作触发端口提交。机器 tick 同步保存账本，等待区块写入与 `synchronize(true)`。涉及受跟踪虚拟盘时还会快照整份虚拟单元存档。慢盘、积压的区块写入或更大的存档会增加单次 tick 的工作量。
- **验证** 已从机器 tick 追到提交、账本同步和区块 I/O。未测多机器或大存档下的 MSPT。
- **修正与验收** 先采样账本写入、区块等待、虚拟盘快照大小以及 P95/P99 MSPT，再缩小持久化范围或调整提交时序。用守恒和崩溃恢复检查验证物料、能源和区块可以正确恢复，无重复结算。
- **位置** [传输入口](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L437) · [账本提交](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionSavedData.java#L259) · [虚拟盘快照](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L80) · [区块写入等待](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarPortJournal.java#L150)

## 建议处理顺序

1. 先处理 K-01 与 J-01，保护原始档案并让导出回执反映真实结果。
2. 接着验证 J-02 的空盘与备份关系，再处理 K-02 的写入顺序和客户端卡顿。
3. 采样 J-03 后决定事务优化范围。K-03 按功能边界逐步拆分。
