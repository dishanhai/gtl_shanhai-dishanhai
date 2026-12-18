---
enabled: true
version: 5.0.0
title: gt_shanhai 5.0 更新公告
title_en: gt_shanhai 5.0 Release Notes
link: [GitHub](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) - 版本与下载 / Releases and downloads
link: [GitHub Issues](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues) - 问题反馈 / Report an issue
link: [腾讯文档](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) - 反馈表 / Feedback form
link: [Afdian](https://afdian.com/a/dishanhai) - 赞助 / Support
---

# 千载星辰与裂陨

需要 100 件粗铂，怎么安排开采？在裂陨终端按 **P**，打开「生产计划」。选好配方和目标后，可以先看预计产量，再决定是否开工。

## 升级前请确认

备份存档、配置与 KubeJS 脚本。客户端与服务端请使用同一构建，分别安装一份 Kotlin for Forge（4.12 或更高，低于 5）。本公告对应 5.0.Alpha.7 的协议 **48** 构建。更新启动脚本后，请完整重启两端。

## 千载星辰 · 发电与演算

**主机启用且第四壳层尚未完工时，请避开耀斑。距星心不足 16 格会灼伤，创造模式下会立即死亡。**

- 用氦或氧等离子体发电。Ⅱ 阶解锁节能，Ⅳ 阶解锁超载。研究「光路扩容」并接好算力输出后，可安排只供算力的专用演算。
- 按 **P** 进入「编排作业」，选好配方与批数，加入「作业队列」后启动。停止计划会恢复自动匹配，当前批次仍会完成。
- 在「算力分配」中为裂陨或摘星者设置上限或预留算力。预留会减少其他设备可用的额度。

## 裂陨 · 第一份采矿计划

**拆除结构或卸载区块前，请先离开力场平台。结构失效时平台会消失。**

1. 在「星核解构」模式下打开「采矿计划」，选择「铂定向解构」与「按目标生产」。
2. 选择粗铂，输入 100。默认配方无枢纽加成时每路产出 72 件，两路共 144 件，多出 44 件。
3. 核对投入并确认执行。看到「服务器已确认」表示计划生效。整批交付后才计入目标，可在「产物统计」核对结果。

切换模式会清除原配方与目标。在途批次仍会完成。排查产量受限的原因时，打开「并行诊断」。

## 其他变化

- 在摘星者的「等离子体谱析」中选择下一批采集目标。手动暂停后，维修结构不会自动恢复生产。
- 混沌演算新增裂隙演算大厅和轨道设施。可在终端查看工程认证及结算记录。
- 全域知识中枢支持对照阅读。入职实训的基础合成实践可从课程目录单独开始。

从「历史更新」可回看 4.9.5 的摘星工程、归墟稳定矩阵和以太相引擎说明。

<!-- lang:en -->
<details>
<summary>English release notes</summary>

# Millennium Stars and ASTERIA

Need 100 raw platinum? Press **P** in the ASTERIA terminal to open **Production Plan**. Select a recipe and a target to see how much ore the array will produce before you commit.

## Before upgrading

Back up your world, configuration and KubeJS scripts. Use the same build on both sides and install one separate copy of Kotlin for Forge on each (4.12 or later, below 5). These notes cover the protocol **48** build of 5.0.Alpha.7. Restart both sides fully after updating startup scripts.

## Millennium Stars

**While the controller is enabled and the fourth shell is incomplete, avoid flares. Coming within 16 blocks of the center causes burns in Survival and instant death in Creative.**

- Generate power with helium or oxygen plasma. Tier II unlocks Economy and Tier IV unlocks Overdrive. Research Optical Capacity and connect a computation output to run dedicated jobs that supply CWU without generating power.
- Press **P**, open **Plan a job**, select a recipe and batch count, then add it to the **Job queue** and start it. Stopping the plan restores automatic selection and lets the current batch finish.
- Open **Allocate CWU** to cap or reserve capacity for ASTERIA or the Star Harvester. Reserved capacity leaves less for other machines.

## A first mining plan

**Step off the force field before dismantling the array or unloading its chunks. The platform disappears when the structure breaks.**

1. In Stellar Core Disassembly mode, open **Mining plan**. Choose **Targeted Platinum** and **By product target**.
2. Select raw platinum and enter 100. The default recipe yields 72 per run without a hub bonus. Two runs yield 144, a surplus of 44.
3. Check the inputs and confirm. **Server confirmed** means the plan has taken effect. Only fully delivered batches count. Check **Product totals** for deliveries.

Switching modes clears the recipe and target. The batch in progress still finishes. Open **Parallel limits** to see what limits throughput.

## Other changes

- Choose the Star Harvester's next target in Plasma Spectroscopy. Repairs preserve manual pauses.
- Chaos Computation adds the Rift Hall and orbital facilities. Review certifications and completed work in the terminal.
- Read documents side by side in the Universal Knowledge Nexus. Start crafting practice separately from the course catalog.

Open the release history for the 4.9.5 notes on Project Star Harvester, the Guixu Event Horizon Stabilization Matrix and the Aetherophasic Engine.

</details>
