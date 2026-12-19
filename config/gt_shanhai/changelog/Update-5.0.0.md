---
enabled: true
version: 5.0.0
title: GTSH 5.0 更新公告
title_en: GTSH 5.0 Release Notes
link: [GitHub](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) - 版本与下载 / Releases and downloads
link: [GitHub Issues](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues) - 问题反馈 / Report an issue
link: [腾讯文档](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) - 反馈表 / Feedback form
link: [Afdian](https://afdian.com/a/dishanhai) - 赞助 / Support
---

# 千载星辰与裂陨

把千载星辰的算力送到裂陨，为工厂开采第一批粗铂。

在千载星辰或裂陨的终端按 **P**，打开「生产计划」。裂陨会根据配方和目标估算产量，核对后再决定是否开工。

## 从 4.9.5 升级

本次 5.0.Alpha.7 构建使用联机协议 **48**。

1. 关闭游戏与服务器，备份存档、配置和 KubeJS 脚本。
2. 客户端与服务端使用同一构建。两端分别安装 Kotlin for Forge，版本不低于 4.12 且低于 5。
3. 同步配置与脚本。只将已替换脚本的旧副本移出 startup_scripts。
4. 完整重启两端，先用存档副本检查登录、物品和产线。

## 千载星辰的第一壳层

将归墟千载模块装入归墟视界枢核。按「千载工程」配方制作主机和结构件，再对照结构预览搭起第一壳层。

**主机启用且第四壳层尚未完工时，请避开耀斑。** 距星心不足 16 格会灼伤，创造模式下会立即死亡。

接入氦或氧等离子体即可发电。Ⅱ 阶解锁节能，Ⅳ 阶解锁超载。

## 安排作业与分配算力

只有具备设备编辑权限的研究档案负责人，才能修改千载星辰的作业计划和算力分配。

- 在千载星辰终端按 **P**，选择「编排作业」。选好配方和批数，加入「作业队列」后启动。
- 停止计划后，当前批次仍会完成，主机恢复自动匹配。
- 研究「光路扩容」并接好算力输出后，可安排专用演算。此时主机只供应算力，暂停发电。

用光缆或同团队的云端算力仓连接裂陨和摘星者。新设备首次请求算力后，才会出现在「算力分配」中。选中设备即可设置上限或预留算力。

预留越多，其他设备能用的算力就越少。解除预留后，这部分算力恢复共享。

## 裂陨的第一批粗铂

1. 在「星核解构」模式下按 **P**，打开「采矿计划」。
2. 选择「铂定向解构」和「按目标生产」，将粗铂目标设为 100 件。
3. 核对用料和预计产量。按默认配方，没有枢纽加成时每路产出 72 件。两路共 144 件，比目标多 44 件。
4. 选择「应用计划」并确认。看到「服务器已确认」，就说明计划已生效。

整批交付后才计入目标。在「并行诊断」查看本次计划的「已交付 / 目标」和限制并行数的原因。「产物统计」显示累计交付量。

切换模式会清除所选配方和目标，当前批次仍会完成。

**拆除结构或卸载区块前，请先离开力场平台。** 结构失效时平台会消失。

## 终端与设备

- 在摘星者的「等离子体谱析」中选择下一批采集目标。终端分开显示上次实际并行数和当前上限。手动暂停后，修好结构也不会自动复产。
- 混沌演算新增裂隙演算大厅和轨道设施。轨道光效随负载变化。可在指挥终端查阅工程认证和结算记录。
- 原始终焉引擎更新了工作台与模块显示。打开「查看工程诊断」，查阅运行读数、功耗、事件和接口拓扑。
- 修复了从星律云端样板库取回样板、拆机后恢复样板时的问题。

## 全域知识中枢

现在可以对照阅读两份档案。入职实训中，完成科技树操作后就会进入结构预览。想单独练习基础合成，可从课程目录开始。

在「集团档案」中打开「星光致谢」，可查看经授权公开的赞助记录。进入世界时的赞助流星和名单在线更新可以分别关闭。

感谢每一位参与测试、提交反馈和支持 GTSH 的玩家。

从「历史更新」可回看 4.9.5 的摘星工程、归墟稳定矩阵和以太相引擎说明。

<!-- lang:en -->
<details>
<summary>English release notes</summary>

# Millennium Stars and ASTERIA

Supply ASTERIA with computing power from Millennium Stars to mine your first batch of raw platinum.

Press **P** in either terminal to open **Production Plan**. In ASTERIA, choose a recipe and a target to preview the yield before starting.

## Upgrading from 4.9.5

These notes cover the protocol **48** build of 5.0.Alpha.7.

1. Shut down the game and server. Back up your world, configuration and KubeJS scripts.
2. Use the same build on both sides. Install one separate copy of Kotlin for Forge on each. Use version 4.12 or later, below 5.
3. Sync the configuration and scripts. Move only the old copies of replaced scripts out of startup_scripts.
4. Restart both sides fully. Check login, items and production lines on a copy of your world first.

## The first shell of Millennium Stars

Install the Guixu Millennium Module in a Guixu Vision Core. Craft the controller and parts using Millennium Engineering recipes. Follow the structure preview to build the first shell.

**Avoid flares while the controller is enabled and the fourth shell is incomplete.** Coming within 16 blocks of the center causes burns in Survival and instant death in Creative.

Supply helium or oxygen plasma to generate power. Stage II unlocks Economy and Stage IV unlocks Overdrive.

## Jobs and computing power

Only the research archive owner can change jobs and allocate CWU on Millennium Stars. The owner also needs permission to edit the machine.

- Press **P** and open **Plan a job**. Choose a recipe and batch count, add the job to the **Job queue** and start it.
- Stopping the plan lets the current batch finish and restores automatic recipe selection.
- Research Optical Capacity and connect a computation output to schedule dedicated jobs. These supply CWU without generating power.

Connect ASTERIA and the Star Harvester by optical cable or through your team's cloud hatches. New machines appear in **Allocate CWU** after their first request. Select a machine to set a cap or reserve capacity.

A reservation leaves less capacity for other machines. Release it to share that capacity again.

## Mining 100 raw platinum

1. In Stellar Core Disassembly mode, press **P** and open **Mining plan**.
2. Choose **Targeted Platinum** and **By product target**. Select raw platinum and enter 100.
3. Check the inputs and expected yield. Without a hub bonus, the default recipe yields 72 per run. Two runs deliver 144, a surplus of 44.
4. Select **Apply plan** and confirm. **Server confirmed** means the plan is active.

Only fully delivered batches count. Open **Parallel limits** to check **Delivered / target** for this plan and see what limits throughput. **Product totals** shows cumulative deliveries.

Switching modes clears the recipe and target. The current batch still finishes.

**Step off the force field before dismantling the array or unloading its chunks.** The platform disappears when the structure breaks.

## Terminals and machines

- Choose the Star Harvester's next target in Plasma Spectroscopy. The terminal shows the last batch's parallel count and the current limit separately. Repairs preserve manual pauses.
- Chaos Computation adds the Rift Hall and orbital facilities. Orbital lighting follows the workload. Review certifications and completed work in the command terminal.
- The Primordial Omega Engine has a redesigned workbench and module display. Open **Diagnostics** for readings, power use, events and interface topology.
- Fixed problems with retrieving patterns from the Stellar Cloud Pattern Library and recovering them after dismantling.

## Universal Knowledge Nexus

Read two documents side by side. Onboarding now goes directly from the technology tree to structure preview. Start crafting practice separately in the course catalog.

Open **Starlight Credits** in the Group Archives for sponsorship records shared with permission. You can turn off entry meteors and online roster updates separately.

Thank you to everyone who tested GTSH, sent feedback or supported the project.

Open the release history for the 4.9.5 notes on Project Star Harvester, the Guixu Event Horizon Stabilization Matrix and the Aetherophasic Engine.

</details>
