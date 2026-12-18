# 山海的神人私货 · GTSH 5.0

**Minecraft 1.20.1 · Forge 47.4.16+ · Java 21**　|　[English](#english) · [5.0 发布说明](docs/release/gt-shanhai-v5.0.0.md) · [版本下载](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) · [反馈](#反馈与支持)

![深蓝星空中，银河在千载星辰和裂陨双星环之间旋展，流星划过星野](.github/artwork/5.0/stars.gif)

**山海的神人私货**（`gt_shanhai`）是山海恒长在（[dishanhai](https://github.com/dishanhai)）为 GregTech Leisure（GTL）整合包开发的 GTCEu 附属模组。您可以用 AE2 样板调度产线，建造跨维度的归墟工程，再把恒星的能量送到深空采矿阵列。

> **5.0 即将发布。** 本页介绍的是 `5.0.Alpha.7` 中使用协议 **48** 的预发布构建。同名开发包的协议可能不同，请在客户端和服务器使用同一份 JAR。正式包上线前，[Releases](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) 中的旧版附件仍对应各自版本。升级前请先看[安装说明](#安装与升级)。

## 从第一层球壳到第一批粗铂

### <img src=".github/artwork/5.0/millennium.gif" width="56" height="56" alt=""> 千载星辰

在归墟视界枢核装入**归墟千载模块**，到 JEI 查「千载工程」配方，制作主机和结构件。按结构预览搭起第一壳层，接入氦或氧等离子体，便可开始发电。

- **让主机积累观测数据。** 内置发电与合成累计每 200 个有效工作刻获得 1 点。缺料或输出堵塞期间不计时。打开[科技树](technical-docs/millennium-research.md)查看本机研究进度。
- **安排下一批作业。** 在终端按 **P** 打开「生产计划」，编排作业并启动队列。Ⅱ 阶可选节能发电，Ⅲ 阶可编排多步和循环，Ⅳ 阶可用超载发电。
- **把算力送到另一台机器。** 用光缆连接算力发射仓与科研接收舱，或使用同一团队的云端算力仓。在「算力分配」中为摘星者或裂陨预留额度。

> **星核危险区**　主机启用且第四壳层尚未完工时，请避开耀斑。距星心不足 **16 格**会灼伤，创造模式下会立即死亡。

### <img src=".github/artwork/5.0/asteria.gif" width="56" height="56" alt=""> 裂陨 · 双星环采矿阵列

[查阅实建蓝图与舱位](technical-docs/asteria-mining.md)后，在固定指挥桥接入能源、原料和输出。选择「行星采束」可使用适配的 GTL 太空采矿配方。要指定矿物与数量，试试「星核解构」。

**以 100 件粗铂为例**，在终端按 **P**，进入「采矿计划」，选择「铂定向解构」和「按目标生产」。默认配方无枢纽加成时每路产出 72 件，两路会交付 144 件。核对原料和多出的 44 件，再确认执行。完整交付后才计入目标。

拆除结构或卸载区块前，请先离开力场平台。结构失效时平台会消失。

## 继续探索

| 想做什么 | 从哪里开始 |
| --- | --- |
| 了解设备、研究和结构认证 | 打开全域知识中枢，搜索工程档案，或在入职实训中练习结构预览。 |
| 采集恒星物质 | 在摘星者工程终端检查星环与恒星储量，用「等离子体谱析」选择下一批目标。 |
| 建设演算设施 | 在混沌演算的指挥终端查看裂隙演算大厅、轨道设施和工程认证。 |
| 调度后期生产 | 通过原始终焉引擎的工作台管理模块，用配方线程仓安排多条配方。 |
| 整理 AE2 自动化 | 用星律样板总成编排配方，在云端样板库集中管理样板，接入 ME 库存供料。 |
| 采购物品和流体 | 携带山海钱包打开商店，下单前核对预计产物和 ME 库存消耗。 |

主菜单的**更新公告 → 历史更新**可回看 [4.9.5 游戏公告](config/gt_shanhai/changelog/Update-4.9.5.md)。也可直接阅读 [5.0 游戏公告](config/gt_shanhai/changelog/Update-5.0.0.md)与 [4.9.5 完整发布说明](docs/release/gt_shanhai-v4.9.5.md)。

## 安装与升级

1. **备份。** 关闭游戏和服务器，备份世界、配置和 KubeJS 脚本。按[发布页](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)选择匹配的 GTL 底包和山海附件。
2. **检查双端前置。** 将同一构建的 GTSH、两个 Forge 共享库和独立的 `kotlinforforge-4.12.0-all.jar` 放入客户端与服务端各自的 `mods`。已有符合范围的独立 Kotlin for Forge 时只保留一份。4.11 版本过低。
3. **同步整合包内容。** 一并更新配套配置和 KubeJS，旧脚本备份放在 `startup_scripts` 之外。手动更新时将公告 Markdown 放入 `config/gt_shanhai/changelog/`，保留个人已读记录。
4. **完整重启两端。** 先用存档副本检查登录、物品、样板及产线。单独执行 `/reload` 无法刷新启动注册。回退时一并恢复原模组、配置、脚本和存档。

<details>
<summary>5.0 开发构建的依赖清单 · Runtime requirements</summary>

| 运行环境或模组 | 当前要求或配套版本 |
| --- | --- |
| Minecraft / Forge / Java | 1.20.1 / 47.4.16+ / 21 |
| GTCEu / GTLCore / GTL Additions | 1.4.4+ / 1.2.3.3-fix5 / 3.6.9Custom-fix1 |
| SH-Better-UI / SH-Common-Lib | Forge 1.0.18+ / Forge 0.4.1+ |
| Kotlin for Forge | 4.12 ≤ 版本 < 5，双端独立安装 |
| GuideME / AE2 Wireless Terminals | 20.1.14+ / 15.3.3+ |
| KubeJS | 模组清单中可选，使用整合包脚本时需 2001.6.5-build.14+ |
| GTL-Extend | 可选 |

按对应整合包保留其他前置。版本依据见 [Forge 清单](src/main/resources/META-INF/mods.toml)和[构建参数](gradle.properties)。

</details>

## 反馈与支持

[报告问题](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose) · [玩法建议](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/13) · [腾讯文档反馈表](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) · [爱发电](https://afdian.com/a/dishanhai) · QQ 群 [1138533232](https://qm.qq.com/q/asTQI1FZqo)、702828323

请附上 GTSH 和 GTL 版本、单人或联机环境、复现步骤和相关日志。分享前请隐去账号、令牌和服务器地址。

开发使用 Java 21、Kotlin、Rust 与 GLSL。预编译版本无需安装 Rust 工具链。[构建与回归](technical-docs/development-delivery.md) · [Actions](https://github.com/dishanhai/gtl_shanhai-dishanhai/actions) · [寰宇联合档案](technical-docs/universe-united/README.md) · [许可证](LICENSE)

## English

**Shanhai** is a GTCEu addon for GregTech Leisure (GTL), maintained by dishanhai. It connects AE2 automation and late-game multiblocks with stellar engineering, research and deep-space mining.

**5.0 is coming soon.** This page covers the `5.0.Alpha.7` preview with protocol **48**. Builds with the same version label can use different protocols. Use the same JAR on both sides. [Read the release notes](docs/release/gt-shanhai-v5.0.0.md#english) or [browse published builds](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases).

- **Millennium Stars.** Craft the controller and shell parts in the Guixu Millennium Module. Generate power from helium or oxygen plasma. Press **P** to queue jobs and allocate computation. Until the fourth shell is complete, avoid flares while the controller is enabled. Coming within 16 blocks of the center causes burns in Survival and instant death in Creative.
- **ASTERIA.** In Stellar Core Disassembly mode, press **P** and select **Mining plan → Targeted Platinum → By product target**. With the default recipe and no hub bonus, a target of 100 raw platinum takes two runs and yields 144. Step off the force field before dismantling the array or unloading chunks.
- **Find your next project.** Compare engineering dossiers in the Universal Knowledge Nexus, select a harvest target on the Star Harvester, or explore Chaos Computation. Open **Release notes → Release History** on the main menu for earlier changes.

**Upgrading from 4.9.5** requires Minecraft 1.20.1, Forge 47.4.16+ and Java 21. Back up your world, configuration and scripts. Use matching mod builds and Forge libraries on both sides. Install Kotlin for Forge separately (4.12 or later, below 5). Update the pack configuration and KubeJS scripts together, restart both sides fully and test on a world copy.

[Report an issue](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose) with the mod and pack versions, reproduction steps and redacted logs. [License](LICENSE)
