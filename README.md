<sub>GTSH 5.0　·　GregTech Leisure</sub>

# 山海的神人私货

<sub>Minecraft 1.20.1 · Forge 47.4.16+ · Java 21</sub>

[English](#english) · [下载](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) · [安装](#安装与升级) · [发布说明](docs/release/gt-shanhai-v5.0.0.md) · [反馈](#反馈与支持)

山海的神人私货（`gt_shanhai`）是 GregTech Leisure（GTL）整合包的 GTCEu 附属模组，由山海恒长在（[dishanhai](https://github.com/dishanhai)）维护。

在 5.0 里，千载星辰能给工厂发电，也能把算力分给裂陨。在任一主机的终端按 <kbd>P</kbd> 就能打开「生产计划」。工厂还缺多少粗铂，填进裂陨的采矿计划，就能看到预计要开采几路。

![银河横贯星野，左侧是千载星辰的球壳，右侧是裂陨的双星环](.github/artwork/5.0/nightfall.gif)

> **5.0 即将发布。** 本页介绍的 `5.0.Alpha.7` 使用协议 **48**。同名开发包的协议也可能不同，客户端和服务端请使用同一份 JAR。下载时请核对[发布页](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)上的版本号。

## 从第一层球壳到第一批粗铂

### 千载星辰 <img align="right" src=".github/artwork/5.0/dark/shell.gif" width="82" height="82" alt="">

先把归墟千载模块装入归墟视界枢核，按 JEI 里的「千载工程」配方制作主机和结构件。照着结构预览搭好第一壳层，接入氦或氧等离子体，就能开始发电。

<details>
<summary>研究、编排作业与分配算力</summary>

主机运行内置发电或合成配方时，每累计 200 个有效工作刻就能攒下 1 点观测数据。缺料和输出堵塞的时间不计入其中。每台主机单独记录研究进度，打开[科技树](technical-docs/millennium-research.md)就能查看。

千载星辰的生产计划由具备编辑权限的研究档案负责人安排。选好配方和批数，加入「作业队列」后启动。Ⅱ 阶可选节能发电，Ⅲ 阶能把多步作业排成循环，Ⅳ 阶可用超载发电。

给摘星者或裂陨输送算力，可以用光缆直连算力发射仓和科研接收舱，也可以用同一团队的云端算力仓。设备首次请求算力后，才会出现在「算力分配」列表里。选中设备就能为它预留算力，解除预留后这部分算力恢复共享。

研究「光路扩容」并接好算力输出后，还可以安排专用演算。这时主机只供算力，暂停发电。

</details>

> 主机启用且第四壳层未完工时，请避开耀斑。距星心不足 **16 格**会灼伤，**创造模式下会立即死亡**。

### 裂陨 <img align="right" src=".github/artwork/5.0/dark/rings.gif" width="82" height="82" alt="">

按[蓝图](technical-docs/asteria-mining.md)搭好双星环采矿阵列，在固定指挥桥接好电源和进出料口。「行星采束」沿用适配的 GTL 太空采矿配方。想指定矿物和数量，就切换到「星核解构」。

<details>
<summary>要 100 件粗铂，为何产出 144 件？</summary>

按 <kbd>P</kbd> 打开「生产计划」，进入「采矿计划」。选择「铂定向解构」和「按目标生产」，把粗铂目标设为 100 件。

默认配方在没有枢纽加成时，每路产出 72 件。一路不够，开两路就有 **144 件**，多出 44 件。

核对原料和预计产量后再确认执行。看到「服务器已确认」，说明计划已经生效。整批交付后才计入目标。想看这次计划还差多少，打开「并行诊断」对照已交付量和目标。「产物统计」显示各项产物的累计交付量。

切换模式会清除所选配方与目标，当前批次仍会完成。

</details>

> **拆机或卸载区块前，先离开力场平台。** 结构失效时平台会消失。

## 继续探索

### 混沌演算 <img align="right" src=".github/artwork/5.0/dark/chaos.gif" width="72" height="72" alt="">

轨道光效会随演算负载变化。打开指挥终端，可以查看裂隙演算大厅和轨道设施，核对工程认证与结算记录。

### 摘星者 <img align="right" src=".github/artwork/5.0/dark/harvester.gif" width="72" height="72" alt="">

下一批采什么，可以在「等离子体谱析」里选。工程终端除了显示星环状态和恒星储量，还会分开列出上一批的实际并行数和当前上限。

### 原始终焉引擎 <img align="right" src=".github/artwork/5.0/dark/omega.gif" width="72" height="72" alt="">

在主机工作台管理模块，用配方线程仓安排多条配方。「查看工程诊断」里列有功耗、事件和接口连接。

### 星律云端样板库 <img align="right" src=".github/artwork/5.0/dark/patterns.gif" width="72" height="72" alt="">

用星律样板总成编排 AE2 配方，把样板集中放进云端样板库，接入 ME 网络供料。

缺少物品或流体时，带上山海钱包打开商店。下单前可以先看这笔订单能拿到什么、要从 ME 库存扣多少材料。

### 全域知识中枢 <img align="right" src=".github/artwork/5.0/dark/nexus.gif" width="72" height="72" alt="">

搜索工程档案时，可以打开两份资料对照阅读。第一次搭多方块，可以先在入职实训里练习结构预览。基础合成实践也能从课程目录单独开始。

## 安装与升级

1. 按[发布页](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)说明选好配套的 GTL 底包和山海附件。升级旧版前，关闭游戏和服务器，**备份存档、配置与 KubeJS 脚本**。
2. 在客户端和服务端的 `mods` 目录里放入同一份 GTSH、两个 Forge 共享库和独立的 Kotlin for Forge。4.11 版本过低，可用 `kotlinforforge-4.12.0-all.jar`。已有兼容版本就不用重复安装。
3. 同步更新整合包配置与 KubeJS 脚本。只把已替换脚本的旧副本移出 `startup_scripts`，其余脚本保留。手动更新时，公告文件放在 `config/gt_shanhai/changelog/`，保留个人已读记录。
4. 完整重启两端，先用存档副本检查登录、物品、样板和产线。仅执行 `/reload` 不会重新注册物品。

如果需要回退，请一并恢复原模组、配置、脚本和存档。

<details>
<summary>前置模组 · Runtime requirements</summary>

| 客户端与服务端 / Both | 版本 / Version |
| --- | --- |
| GTCEu | 1.4.4+ |
| GTLCore | 1.2.3.3-fix5 |
| GTL Additions | 3.6.9Custom-fix1 |
| SGJourney | 0.6.55 |
| SH-Better-UI | Forge 1.0.18+ |
| SH-Common-Lib | Forge 0.4.1+ |
| Kotlin for Forge | `[4.12,5)` |
| GuideME | 20.1.14+ |
| AE2 Wireless Terminals (ae2wtlib) | 15.3.3+ |

| 仅客户端 / Client only | 版本 / Version |
| --- | --- |
| Embeddium | 0.3.19+ |
| Oculus | 1.7.0+ |
| Fusion | 1.3.16+ |

KubeJS 与 GTL-Extend 在模组清单中为可选依赖。使用整合包脚本时需安装 KubeJS 2001.6.5-build.14+，并保留整合包的其他前置。版本依据见 [Forge 清单](src/main/resources/META-INF/mods.toml)和[构建参数](gradle.properties)。

</details>

主菜单的「更新公告 → 历史更新」可回看旧版公告。

[5.0 公告](config/gt_shanhai/changelog/Update-5.0.0.md) · [4.9.5 公告](config/gt_shanhai/changelog/Update-4.9.5.md) · [4.9.5 发布说明](docs/release/gt_shanhai-v4.9.5.md)

## 反馈与支持

<img align="right" src=".github/artwork/5.0/dark/credits.gif" width="72" height="72" alt="">

感谢大家帮忙测试、反馈问题，也谢谢一直支持 GTSH 的朋友。

报告问题时，请写明 GTSH 和 GTL 版本、是在单人还是联机时遇到的，以及怎样复现。附上相关日志前，请隐去账号、令牌和服务器地址。

[报告问题](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose) · [玩法建议](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/13) · [反馈表](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) · [爱发电](https://afdian.com/a/dishanhai)

**QQ 群**　[1138533232](https://qm.qq.com/q/asTQI1FZqo) · 702828323

### 开发与资料

项目使用 Java 21、Kotlin、Rust 与 GLSL。直接下载成品 JAR 游玩，无需安装 Rust 工具链。

[构建](technical-docs/development-delivery.md) · [Actions](https://github.com/dishanhai/gtl_shanhai-dishanhai/actions) · [寰宇联合档案](technical-docs/universe-united/README.md) · [许可证](LICENSE)

## English

<details>
<summary>Gameplay and installation</summary>

### GTSH 5.0 · Millennium Stars and ASTERIA

Shanhai (`gt_shanhai`) is a GTCEu addon for GregTech Leisure (GTL), maintained by [dishanhai](https://github.com/dishanhai). It connects AE2 automation and late-game multiblocks with stellar engineering, research and deep-space mining.

**5.0 is coming soon.** This page covers the protocol **48** build of `5.0.Alpha.7`. Builds with the same version label can use different protocols. Use the same JAR on both sides. [Read the release notes](docs/release/gt-shanhai-v5.0.0.md#english) or [browse published builds](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases).

#### From your first shell to your first shipment

Install the **Guixu Millennium Module** in a Guixu Vision Core. Find Millennium Engineering recipes in JEI, build the first shell and fuel **Millennium Stars** with helium or oxygen plasma. Press <kbd>P</kbd> to open **Production Plan**. Only the research archive owner with edit permission can queue jobs and allocate computation. ASTERIA and the Star Harvester appear under **Allocate CWU** after their first request for computation.

> **Stay at least 16 blocks from the center.** While the controller is enabled and the fourth shell is incomplete, avoid flares. Entering the core zone causes burns in Survival and instant death in Creative.

On **ASTERIA**, switch to Stellar Core Disassembly and press <kbd>P</kbd>. Choose **Mining plan → Targeted Platinum → By product target**. With the default recipe and no hub bonus, a target of 100 raw platinum takes two runs and yields 144. Only fully delivered batches count. Check **Parallel limits** for progress toward this target and **Product totals** for cumulative deliveries.

> **Step off the force field before dismantling the array or unloading chunks.** The platform disappears if the structure breaks.

#### Where to go next

Compare engineering dossiers in the Universal Knowledge Nexus, choose a plasma target on the Star Harvester or inspect orbital facilities in Chaos Computation. Manage modules on the Primordial Omega Engine, store patterns in the Stellar Cloud Pattern Library or bring a Shanhai Wallet to the shop.

#### Upgrading from 4.9.5

1. Shut down both sides. Back up your world, configuration and KubeJS scripts.
2. Use Minecraft 1.20.1, Forge 47.4.16+ and Java 21. Install matching GTSH and Forge libraries on both sides. Install Kotlin for Forge separately (4.12 or later, below 5). See [Runtime requirements](#安装与升级) for the full list.
3. Update the pack configuration and scripts together. Move only backup copies of scripts you replaced out of `startup_scripts`. Leave the other scripts in place. Place announcement files in `config/gt_shanhai/changelog/` and keep your read history.
4. Restart both sides fully and test on a copy of your world. To roll back, restore the original mods, configuration, scripts and world backup together.

Open **Release notes → Release History** on the main menu for earlier changes. [Report an issue](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose) with the mod and pack versions, reproduction steps and redacted logs. [License](LICENSE)

</details>
