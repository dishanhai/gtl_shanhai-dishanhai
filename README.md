# 山海的神人私货

<sub>Minecraft 1.20.1 · Forge 47.4.16+ · Java 21</sub>

**[下载 5.1.0](#安装与升级)** · [档案](#寰宇联合档案) · [发布说明][release] · [反馈](#反馈与支持) · [English](#english)

**GTSH** 是 GregTech Leisure（GTL）整合包的 GTCEu 附属模组。

一座工厂里，最能看出建造者心思的地方，往往是特意留空的那一格。也许将来会有一条管线从这里穿过，也许只是想给接手的人留一点余地。

在山海，这份余地有时要留给一颗恒星。

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6067f7862a1d5376e81b672dd845cba3e8276097/.github/artwork/5.0/loop/stars.png">
  <img src=".github/artwork/5.0/nightfall.gif" width="1200" alt="银河两侧，左为千载星辰的球壳，右为裂陨的双星环">
</picture>

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/millennium/orbit.svg" width="22" height="22" align="absmiddle" alt=""> **千载星辰与裂陨**　摘星者从恒星采集等离子体，千载星辰为工厂供电、分配算力。远处，裂陨的两道星环反向旋转，将小行星拆解成矿物，送回生产线。

**[5.1.0 · 举星者与坠星天矛][release]**　举星者从 6 个生产槽起步，最多可扩至 96 槽。建好 350 格长的坠星天矛后，主手空手右击主控，即可观看发射演示。

## 安装与升级

GTL 增强版 4.2 + GTSH 5.1.0 使用**联机协议 56**。客户端和服务端请使用同一份 5.1.0 主模组。已有存档请先停机，**备份存档、配置和 KubeJS 脚本**。

| 用途 | 下载与操作 |
| --- | --- |
| <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/materials.svg" width="22" height="22" align="absmiddle" alt=""> 新建客户端 | 解压 [客户端 ZIP][client]，运行包内的 PCL，或将其中的 `modpack.mrpack` 导入支持 Modrinth 的启动器。 |
| <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/network.svg" width="22" height="22" align="absmiddle" alt=""> 新建专服 | 解压 [服务端 ZIP][server]，按包内说明确认 Minecraft 服务端协议。Windows 运行 `start.bat`，Linux 运行 `sh start.sh`。 |
| <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/star_lifter/research_controls/promote.svg" width="22" height="22" align="absmiddle" alt=""> 升级已有实例 | 按 [升级包][compact] 内的说明，同步更新两端的模组、任务、奖励表、配置和 KubeJS 脚本。 |
| <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/terminal.svg" width="22" height="22" align="absmiddle" alt=""> 手动安装 | 将 [GTSH 5.1.0][jar]、[SH Common Lib 0.4.2][common] 和 [SH Better UI 1.0.20][ui] 放入两端的 `mods` 目录。核对下方前置，并同步任务、配置和脚本。 |

客户端和服务端整合包均已包含这三份 JAR。若启动中止，请在 `logs/latest.log` 搜索 `[GTSH] Missing required files`，从同版本整合包按原路径补齐缺失文件后再重启。

<details>
<summary>核对前置模组 · Runtime requirements</summary>

| 双端必装 / Both sides | 声明的版本要求 / Required versions |
| --- | --- |
| Kotlin for Forge | `[4.12,5)` |
| SH Better UI | Forge 1.0.18+ |
| SH Common Lib | Forge 0.4.1+ |
| GTCEu | 1.4.4+ |
| GTLCore | 1.2.3.3-fix5+ |
| GTL Additions | 3.6.9Custom-fix1+ |
| GuideME | 20.1.14+ |
| AE2 Wireless Terminals (ae2wtlib) | 15.3.3+ |

升级包提供 Kotlin for Forge 4.13.0 和 GTLCore 1.2.3.4-fix1。手动安装时，两端都要单独安装 Kotlin for Forge。整合包脚本还需要 KubeJS 2001.6.5-build.14+，请保留底包的其他前置。

[Forge 清单](src/main/resources/META-INF/mods.toml) · [构建参数](gradle.properties) · [5.1.0 发行文件与校验值][release]

</details>

<details>
<summary>更新脚本、试运行与回退</summary>

1. Windows 下可使用升级包里的 `一键安装山海私货.bat`。手动更新时，将已替换脚本的旧副本移出 `startup_scripts`，保留其他脚本。把公告放入 `config/gt_shanhai/changelog/`，保留个人已读记录。
2. **完整重启两端**，仅执行 `/reload` 无法重新注册启动时加载的物品。先用存档副本登录，检查任务进度、物品、样板、在用产线和算力预留。
3. 如需回退，请一并恢复两端的旧版模组、配置、脚本和升级前的存档。

</details>

## 寰宇联合档案

在蓝星文明的历史中，曾有千万颗战星环绕宇宙中心的白洞，组成「希望壁垒」。后来，这些战星悉数熄灭，成为开启对冲纪元的燃料。

寰宇联合集团诞生于这个纪元。它要把少数文明曾经独力掌握的技术，写进后来者读得懂的图纸，让不同文明能够一起建造、维护，也能在前人的基础上改进设计。

在游戏里，打开全域知识中枢，就能读到这些文明的历史与工程档案。

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/star_lifter/knowledge.svg" width="22" height="22" align="absmiddle" alt=""> [文明历史总览](src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/worldview_index.md) · [工程目录](technical-docs/universe-united/INDUSTRIAL_SYSTEM.md) · [人文宣言](src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/humanistic_declaration.md)

## 反馈与支持

谢谢你把建造时遇到的难题、试过的办法和改进的想法带回来。也感谢每一位参与测试、整理资料和支持山海的朋友。

[报告问题](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose)时，请附上 GTSH 与 GTL 版本、单人或联机环境，以及能复现问题的操作步骤。分享日志前，请隐去账号、令牌和服务器地址。

[创意与想法][ideas] · [反馈表](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) · [爱发电](https://afdian.com/a/dishanhai)

**QQ 群**　[1138533232](https://qm.qq.com/q/asTQI1FZqo) · 702828323

### <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/announcement/history.svg" width="22" height="22" align="absmiddle" alt=""> 公告与开发资料

在主菜单打开「更新公告」→「历史更新」，可回看往期公告。

[5.1.0 发布说明][release] · [5.0 公告](config/gt_shanhai/changelog/Update-5.0.0.md) · [4.9.5 公告](config/gt_shanhai/changelog/Update-4.9.5.md) · [4.9.5 发布说明](docs/release/gt_shanhai-v4.9.5.md) · [全部版本](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)

`gt_shanhai` 由山海恒长在（[dishanhai](https://github.com/dishanhai)）维护。项目使用 Java 21、Kotlin、Rust 与 GLSL。使用发行包游玩无需安装 Rust 工具链。

[构建指南](technical-docs/development-delivery.md) · [设计与验收归档](technical-docs/archive.md) · [Actions](https://github.com/dishanhai/gtl_shanhai-dishanhai/actions) · [世界观与设定](technical-docs/universe-united/README.md) · [许可证](LICENSE)

## English

<details lang="en">
<summary>GTSH 5.1.0 · About the project and installation</summary>

### GTSH 5.1.0 · Heliolift and the Starfall Spear

Shanhai (`gt_shanhai`) is a GTCEu addon for GregTech Leisure (GTL), maintained by [dishanhai](https://github.com/dishanhai). It runs on Minecraft 1.20.1 with Forge 47.4.16+ and Java 21.

You can learn a lot about the builder of a factory from the one block they left empty. A pipe might run through it someday. Or perhaps they wanted to leave the next engineer a little room to work.

In Shanhai, that space sometimes has to fit a star.

The Star Harvester gathers stellar plasma. Millennium Stars supplies power and computation, while ASTERIA’s counter-rotating rings break down asteroids and send minerals back to the factory.

[Version 5.1.0][release-en] adds the Heliolift, which grows from 6 production slots to 96. Once you build the 350-block Starfall Spear, right-click its controller with your main hand empty to watch a firing demonstration.

#### Installation and upgrades

GTL Enhanced 4.2 with GTSH 5.1.0 uses **network protocol 56**. Use the same GTSH build on the client and server. Before upgrading, shut down both sides and **back up your world, configuration and KubeJS scripts**.

| Setup | Download and install |
| --- | --- |
| Client | Extract the [client ZIP][client]. Run the bundled PCL launcher or import the enclosed `modpack.mrpack` into a launcher that supports Modrinth packs. |
| Dedicated server | Extract the [server ZIP][server] and follow the included instructions to review the Minecraft EULA. Run `start.bat` on Windows or `sh start.sh` on Linux. |
| Existing instance | Follow the [upgrade package][compact] instructions to update mods, quests, reward tables, configuration and KubeJS scripts on both sides. |
| Manual install | Put [GTSH 5.1.0][jar], [SH Common Lib 0.4.2][common] and [SH Better UI 1.0.20][ui] in both `mods` folders. Check the [runtime requirements][compat-en] and sync quests, configuration and scripts. |

Both full packs include all three JARs. For a manual installation, install Kotlin for Forge separately on both sides (4.12 or later in the 4.x series). The pack scripts require KubeJS 2001.6.5-build.14 or later.

Move backup copies of replaced scripts out of `startup_scripts`. Put announcements in `config/gt_shanhai/changelog/` and keep your read history. Restart both sides. If loading stops, look for `[GTSH] Missing required files` in `logs/latest.log`, restore the listed files from the matching pack at their original paths and restart.

Check login, quest progress, items, patterns, production lines and reserved computation on a copy of your world. To roll back, restore the original mods, configuration, scripts and world together.

#### The Universe United Group archives

Millions of battle stars once formed the Hope Barrier around the white hole at the center of the universe. They eventually went dark and became the fuel that ushered in the Counteraction Era.

The Universe United Group was founded in that era to help civilizations share what only a few had achieved. Its work gives the next generation the knowledge to understand, maintain and improve the engineering it inherits. Explore that history in the Universal Knowledge Nexus.

[History of Civilizations](src/main/resources/assets/gt_shanhai/guide/documents/en_us/worldview_index.md) · [Humanistic Declaration](src/main/resources/assets/gt_shanhai/guide/documents/en_us/humanistic_declaration.md)

Open **Release notes → Release History** on the main menu for earlier changes. When you [report an issue](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose), include the mod and pack versions, whether you were playing alone or on a server, steps to reproduce the issue and redacted logs. Share [ideas and suggestions][ideas] in Discussions.

[Build guide](technical-docs/development-delivery.md) · [Design and verification archive](technical-docs/archive.md)

</details>

[返回顶部](#山海的神人私货) · [All releases](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) · [License](LICENSE)

[release]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v5.1.0
[release-en]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v5.1.0#user-content-gtsh-en
[compat-en]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v5.1.0#user-content-gtsh-en-compatibility
[client]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/GTL.4.2%2B.5.1.0.zip
[server]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/GTLEH-4.2-GTSH-5.1.0-server.zip
[compact]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/GTSH-v5.1.0-compact.zip
[jar]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/gt_shanhai-5.1.0.jar
[common]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/sh-common-lib-forge-1.20.1-0.4.2.jar
[ui]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.1.0/sh_better_ui-forge-1.20.1-1.0.20.jar
[ideas]: https://github.com/dishanhai/gtl_shanhai-dishanhai/discussions/98
