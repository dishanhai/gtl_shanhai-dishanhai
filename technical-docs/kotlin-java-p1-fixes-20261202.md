# K-01 与 J-01 修复记录

本次处理 [Kotlin 与 Java 审计](kotlin-java-audit-20261202.md)中的实训档案保护和 SDA 导出回执，适用 Forge 1.20.1 主模组。

## K-01 · 实训档案保护

[StellarTrainingArchive.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingArchive.kt)只在确认档案不存在时开始新档。读取、解压或格式校验失败后，本次会话拒绝保存。无版本字段的旧档和 `Format=0` 档案仍按原规则读取，在下一次成功保存时迁移至 `Format=1`。

[StellarTrainingDesk.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt)显示档案无法读取的状态，并保留返回正式科技树的入口。恢复可读取的文件后，重新打开实训会再次读取档案。

## J-01 · SDA 导出与回执

[DShanhaiSdaContentStore.java](../src/main/java/com/dishanhai/gt_shanhai/api/ae/DShanhaiSdaContentStore.java)将完整 JSON 写到目标同目录的临时文件，关闭写入流后再原子替换。如果文件系统拒绝原子替换，导出报告失败并保留旧文件。启动刷新根据实际写入结果累计成功数。

[DShanhaiCommands.java](../src/main/java/com/dishanhai/gt_shanhai/command/DShanhaiCommands.java)在成功落盘后返回单盘导出成功，写入失败时发送失败回执并返回 `0`。任务、商店和全部导出共用成功、空盘跳过、失败计数。批量命令在至少一份导出成功时返回 `1`，有写入失败的批次通过失败通道报告完整统计。单盘为空时跳过写入，已有导出件可通过 `/山海 SDA 移除` 显式移除。移除失败也会发送失败回执。

## 文案

三个语言文件增加了实训读取失败状态与 SDA 导出回执。实训原流程把无法读取的档案显示为空进度，新提示说明原文件已保留，并给出重试时机。SDA 的旧单盘和批量成功回执改为按结果显示，专服控制台可使用发行包内置英文。

| 回执 | 简体中文 | 繁體中文 | English |
| --- | --- | --- | --- |
| 档案读取失败 | 实训档案无法读取，原文件已保留。恢复可读取的档案后，重新打开实训即可重试。 | 實訓檔案無法讀取，原始檔案已保留。還原可讀取的檔案後，重新開啟實訓即可重試。 | The training archive could not be read. The original file is preserved. Restore a readable copy and reopen training to try again. |
| 批量导出 | 导出成功 %3$s 个，跳过空盘 %4$s 个，导出失败 %5$s 个。 | 匯出成功 %3$s 個，略過空碟 %4$s 個，匯出失敗 %5$s 個。 | Exported %3$s, skipped %4$s empty entries, and failed to export %5$s. |

## 验证

| 审计验收项 | 实际结果 |
| --- | --- |
| 原档保留 | `Format=2`、错误的版本字段类型和损坏的 NBT 均触发保存保护，原文件逐字节一致。首次建档成功。无版本字段与 `Format=0` 的合法旧档迁移至 `Format=1` 并保留进度。恢复文件后重新读取并保存成功。 |
| 导出失败回执 | 目录被普通文件占用时报告写入失败。Windows 下锁住已有导出件，替换失败后原文件逐字节一致，临时文件已清理，解锁后可重试。命令测试确认单盘失败返回 `0` 并发送失败回执，成功返回 `1` 并发送成功回执。 |
| 批量导出统计 | 任务、商店和全部导出路径使用同一套统计。对每种范围验证首条写入失败后继续处理，结果为成功 1、空盘跳过 1、失败 1。另验证全部失败、全部成功及控制台英文计数。 |

- 隔离构建完成主模组与测试编译、`jar` 和 `reobfJar`。隔离输出中的定向 JUnit 报告为 39 项通过，0 项失败或跳过。
- 共享输出目录的首次编译遇到并发类文件缺失。隔离构建曾以临时副本补齐并行修改中的 `StellarSceneGlass.java` 的 `Minecraft` 导入，后续核对该副本与当前工作区源码内容一致。
- 三语指引检查为 0 错误，6 项校验器测试通过。9 个本次新增语言键的覆盖、唯一性和占位符一致。实训失败提示及 SDA 回执的游戏内显示尚未实测。
