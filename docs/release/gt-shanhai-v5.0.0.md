# GTSH 5.0 · 千载星辰与裂陨

Minecraft 1.20.1 · Forge 47.4.16+ · Java 21 · [English](#english)

![银河与群星下的千载星辰和裂陨采矿阵列](../../.github/artwork/5.0/stars.gif)

从归墟造出第一块外层装甲，到裂陨交付第一批粗铂，5.0 把恒星发电、算力调度与深空采矿连在了一起。在千载星辰或裂陨的终端按 **P** 打开「生产计划」，就能安排下一批作业。

> **从 4.9.5 升级前，请备份存档、配置和 KubeJS 脚本。** 本说明对应 `5.0.Alpha.7` 的协议 **48** 构建。客户端与服务端须使用同一构建，并单独安装 Kotlin for Forge。

## 从归墟到双星环

1. **建造千载星辰。** 把归墟千载模块装入归墟视界枢核，按「千载工程」配方制造主机和结构件，跟随结构预览搭建第一壳层。用氦或氧等离子体发电，Ⅱ 阶解锁节能，Ⅳ 阶解锁超载。研究「光路扩容」后可安排专用演算，只供算力，不发电。
2. **分配算力。** 通过光缆或同团队的云端算力仓连接裂陨和摘星者。在「算力分配」中为指定设备预留额度或设置上限。预留会减少其他设备可用的算力，解除后恢复共享。
3. **让裂陨按目标采矿。** 在「采矿计划」选择「铂定向解构」和「按目标生产」，把粗铂目标设为 100。无枢纽加成时每路产出 72 件，两路共 144 件，预计多出 44 件。完整交付后才计入目标。切换模式会清除所选配方与目标，当前批次仍会完成。

> **星核危险区**　千载星辰启用且第四壳层尚未完工时，请避开耀斑，与星心保持至少 **16 格**距离。进入范围会灼伤，**创造模式下会立即死亡**。

> **裂陨力场平台**　结构失效时平台会消失。拆除结构或卸载区块前，请先离开平台。

## 其他更新

- **混沌演算**新增裂隙演算大厅与轨道设施。指挥终端可查看工程认证和结算记录，轨道光效随实际演算负载变化。
- **摘星者**可在「等离子体谱析」选择下一批采集目标。终端分开显示上次实际结算的并行数和当前上限，维修结构时保留手动暂停。
- **原始终焉引擎**重做工作台和模块显示。**星律云端样板库**修复样板取回与拆机恢复问题。
- **全域知识中枢**支持对照阅读。入职实训完成科技树操作后直接进入结构预览，基础合成实践可从课程目录单独开始。
- **星光致谢**位于全域知识中枢的「集团档案」，用于展示获授权公开的赞助记录。进入世界时的赞助流星和联网更新名单可以分别关闭。

## 升级步骤

1. 关闭游戏和服务器。按下表更新配套模组，各模组只保留一个版本。Kotlin for Forge 4.11 不满足要求。
2. 同步整合包配套的配置与脚本。8 种基础 GT 币、6 种引力与中子星组件、3 种太虚物品沿用原有 `dishanhai:*` ID。更新启动脚本时，把旧副本移出 `startup_scripts`。
3. 完整重启两端，先用存档副本检查登录、物品和在用产线。单独执行 `/reload` 无法更新启动注册。回退时一并恢复原模组、脚本、配置和存档备份。

| 安装位置 / Install on | 配套版本 / Versions |
| --- | --- |
| 双端 / Both | GTCEu 1.4.4+ · GTLCore 1.2.3.3-fix5 · GTL Additions 3.6.9Custom-fix1 · SGJourney 0.6.55 |
| 双端 / Both | SH Better UI 1.0.18+ · SH Common Lib 0.4.1+ · Kotlin for Forge `[4.12,5)` · GuideME 20.1.14+ · ae2wtlib 15.3.3+ |
| 客户端 / Client | Embeddium 0.3.19+ · Oculus 1.7.0+ · Fusion 1.3.16+ |

## English

**GTSH 5.0 · Millennium Stars and ASTERIA** connects stellar power generation to deep-space mining. Press **P** in either terminal to open **Production Plan**.

> **Upgrading from 4.9.5?** Back up your world, configuration and KubeJS scripts first. These notes cover the protocol **48** build of `5.0.Alpha.7`. Install the same build on the client and server, with Kotlin for Forge as a separate mod.

### From Guixu to the twin rings

1. Install the **Guixu Millennium Module** in a Guixu Vision Core. Use Millennium Engineering recipes to craft the controller and parts, then follow the preview to build the first shell. Fuel Millennium Stars with helium or oxygen plasma. Stage II unlocks Economy and Stage IV unlocks Overdrive. Research Optical Capacity to schedule a dedicated computation job that supplies CWU without generating power.
2. Connect ASTERIA and the Star Harvester by optical cable or through your team's cloud hatches. In **Allocate CWU**, set a cap or reserve capacity for each machine. Release a reservation to return that capacity to the shared pool.
3. In **Mining plan**, choose **Targeted Platinum** and **By product target**. Request 100 raw platinum. Without a hub bonus, two runs yield 144, leaving a surplus of 44. Only fully delivered batches count. Switching modes clears the recipe and target but lets the current batch finish.

> **Core hazard**　While Millennium Stars is enabled and the fourth shell is incomplete, avoid flares and stay at least **16 blocks** from the center. Entering the core zone causes burns in Survival and **instant death in Creative**.

> **ASTERIA force field**　Step off the platform before dismantling the array or unloading chunks. It disappears if the structure breaks.

### Other changes

- Chaos Computation adds the Rift Hall and orbital facilities. Inspect certifications and completed work in the terminal. Orbital lighting follows the actual workload.
- Choose the Star Harvester's next target in **Plasma Spectroscopy**. The terminal distinguishes the last batch's parallel count from the current limit. Structural repairs preserve manual pauses.
- The Primordial Omega Engine has a new workbench and module displays. The Stellar Cloud Pattern Library fixes pattern retrieval and recovery after dismantling.
- Compare documents in the Universal Knowledge Nexus. Onboarding now moves directly from the technology tree to structure preview. Start crafting practice separately in the course catalog.
- Open **Starlight Credits** in the Group Archives of the Universal Knowledge Nexus to view sponsorship records shared with permission. You can turn off entry meteors and online roster updates separately.

### Upgrade steps

1. Shut down both sides and install the versions in the table above. Keep one copy per mod. Kotlin for Forge 4.11 is too old.
2. Update the pack's configuration and scripts together. The eight base GT coins, six gravity and neutron-star components and three Taixu items retain their `dishanhai:*` IDs. Keep old scripts outside `startup_scripts`.
3. Restart both sides fully. A `/reload` cannot refresh startup registrations. Check login, items and active production lines on a copy of your world first. To roll back, restore the original mods, scripts, configuration and world backup together.

---

**反馈与支持 / Feedback and support** · [GitHub Issues](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues) · [腾讯文档反馈表](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) · [玩法建议 / Suggestions](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/13) · [爱发电 / Afdian](https://afdian.com/a/dishanhai)

**GTSH QQ 交流群 / Community** · [1138533232](https://qm.qq.com/q/asTQI1FZqo) · 702828323
