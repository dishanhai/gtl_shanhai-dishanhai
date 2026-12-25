# 山海的神人私货

<sub>Minecraft 1.20.1 · Forge 47.4.16+ · Java 21</sub>

**[下载 5.0.0](#安装与升级)** · [档案](#寰宇联合档案) · [发布说明][release] · [反馈](#反馈与支持) · [English](#english)

**GTSH** 是 GregTech Leisure（GTL）整合包的 GTCEu 附属模组。

一座工厂里，最能看出建造者心思的地方，往往是特意留空的那一格。也许将来会有一条管线从这里穿过，也许只是想给接手的人留一点余地。

在山海，这份余地有时要留给一颗恒星。

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6067f7862a1d5376e81b672dd845cba3e8276097/.github/artwork/5.0/loop/stars.png">
  <img src=".github/artwork/5.0/nightfall.gif" width="1200" alt="银河两侧，左为千载星辰的球壳，右为裂陨的双星环">
</picture>

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/millennium/orbit.svg" width="22" height="22" align="absmiddle" alt=""> **5.0 · 千载星辰与裂陨**　摘星者从恒星采集等离子体，千载星辰为工厂供电、分配算力。远处，裂陨的两道星环反向旋转，将小行星拆解成矿物，送回生产线。

## 安装与升级

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/materials.svg" width="22" height="22" align="absmiddle" alt=""> **新建实例**　用启动器导入 [Modrinth 整合包][mrpack] 或 [ZIP 整合包][zip]。两者均为 GTL-EH 4.0 + GTSH 5.0.0，优先选 `.mrpack`。

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/star_lifter/research_controls/promote.svg" width="22" height="22" align="absmiddle" alt=""> **从 4.9.4 或 4.9.5 升级**　先关闭游戏和服务器，**备份存档、配置和 KubeJS 脚本**。下载 [GTSH 升级包][compact]，按包内说明一起更新模组、共享库、依赖、配置和脚本。

<img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/ultimate_terminal/terminal.svg" width="22" height="22" align="absmiddle" alt=""> **手动安装**　将 [Forge 主模组][jar] 和下方列出的前置放入 `mods` 目录，再同步整合包配置与 KubeJS 脚本。

**联机协议 54**　客户端和服务端须使用同一份 5.0.0 JAR。两端都要单独安装 Kotlin for Forge 4.12 或更高的 4.x 版本。

<details>
<summary>核对前置模组 · Runtime requirements</summary>

| 双端必装 / Both sides | 版本 / Version |
| --- | --- |
| Kotlin for Forge | `[4.12,5)` |
| SH-Better-UI | Forge 1.0.18+ |
| SH-Common-Lib | Forge 0.4.1+ |
| GTCEu | 1.4.4+ |
| GTLCore | 1.2.3.3-fix5+ |
| GTL Additions | 3.6.9Custom-fix1+ |
| GuideME | 20.1.14+ |
| AE2 Wireless Terminals (ae2wtlib) | 15.3.3+ |

升级包内含 GTLCore 1.2.3.4。GTL 底包配套 SGJourney 0.6.55。GTSH 将 GTL-Extend 和 KubeJS 列为可选依赖，使用整合包脚本时仍需安装 KubeJS 2001.6.5-build.14+，并保留底包的其他前置。

客户端可选装 Embeddium 0.3.19+、Oculus 1.7.0+ 和 Fusion 1.3.16+。

[Forge 清单](src/main/resources/META-INF/mods.toml) · [构建参数](gradle.properties) · [发行文件与 SHA-256 校验值][release]

</details>

<details>
<summary>更新脚本、试运行与回退</summary>

1. Windows 下可使用升级包里的 `一键安装山海私货.bat`。手动更新时，将已替换脚本的旧副本移出 `startup_scripts`，保留其他脚本。把公告放入 `config/gt_shanhai/changelog/`，保留个人已读记录。
2. **完整重启两端**，仅执行 `/reload` 无法重新注册启动时加载的物品。先用存档副本登录，检查物品、样板、在用产线和算力预留。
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

[玩法建议](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/13) · [反馈表](https://docs.qq.com/sheet/DYWFtSEtvTWVodkJn?tab=000002) · [爱发电](https://afdian.com/a/dishanhai)

**QQ 群**　[1138533232](https://qm.qq.com/q/asTQI1FZqo) · 702828323

### <img src="src/main/resources/assets/gt_shanhai/editorial_icons/static/announcement/history.svg" width="22" height="22" align="absmiddle" alt=""> 公告与开发资料

在主菜单打开「更新公告」→「历史更新」，可回看往期公告。

[5.0 公告](config/gt_shanhai/changelog/Update-5.0.0.md) · [4.9.5 公告](config/gt_shanhai/changelog/Update-4.9.5.md) · [4.9.5 发布说明](docs/release/gt_shanhai-v4.9.5.md) · [全部版本](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)

`gt_shanhai` 由山海恒长在（[dishanhai](https://github.com/dishanhai)）维护。项目使用 Java 21、Kotlin、Rust 与 GLSL。使用发行包游玩无需安装 Rust 工具链。

[构建指南](technical-docs/development-delivery.md) · [Actions](https://github.com/dishanhai/gtl_shanhai-dishanhai/actions) · [世界观与设定](technical-docs/universe-united/README.md) · [许可证](LICENSE)

## English

<details lang="en">
<summary>GTSH 5.0.0 · About the project and installation</summary>

### GTSH 5.0.0 · Millennium Stars and ASTERIA

Shanhai (`gt_shanhai`) is a GTCEu addon for GregTech Leisure (GTL), maintained by [dishanhai](https://github.com/dishanhai). It runs on Minecraft 1.20.1 with Forge 47.4.16+ and Java 21.

You can learn a lot about the builder of a factory from the one block they left empty. A pipe might run through it someday. Or perhaps they wanted to leave the next engineer a little room to work.

In Shanhai, that space sometimes has to fit a star.

In 5.0, the Star Harvester gathers stellar plasma. Millennium Stars supplies power and computation, while ASTERIA’s counter-rotating rings break down asteroids and send minerals back to the factory.

#### Installation and upgrades

- **New instance** — Import the [Modrinth pack][mrpack] into your launcher. If it requires a ZIP file, use the [ZIP pack][zip]. Both include GTL-EH 4.0 and GTSH 5.0.0.
- **Upgrading from 4.9.4 or 4.9.5** — Shut down the client and server. Back up your world, configuration and KubeJS scripts. Use the [upgrade bundle][compact] to update mods, libraries, dependencies, configuration and scripts together.
- **Manual install** — The [Forge JAR][jar] contains only GTSH. Check the [runtime requirements](#安装与升级) and [release notes][release-en] before starting.

GTSH 5.0.0 uses **network protocol 54**. Use the same build on both sides and install Kotlin for Forge separately on each side (4.12 or later in the 4.x series).

Move only backup copies of replaced scripts out of `startup_scripts`. Put announcements in `config/gt_shanhai/changelog/` and keep your read history. Fully restart both sides and test login, items, patterns, production lines and reserved computation on a copy of your world. To roll back, restore the original mods, configuration, scripts and world together.

#### The Universe United Group archives

Millions of battle stars once formed the Hope Barrier around the white hole at the center of the universe. They eventually went dark and became the fuel that ushered in the Counteraction Era.

The Universe United Group was founded in that era to help civilizations share what only a few had achieved. Its work gives the next generation the knowledge to understand, maintain and improve the engineering it inherits. Explore that history in the Universal Knowledge Nexus.

[History of Civilizations](src/main/resources/assets/gt_shanhai/guide/documents/en_us/worldview_index.md) · [Humanistic Declaration](src/main/resources/assets/gt_shanhai/guide/documents/en_us/humanistic_declaration.md)

Open **Release notes → Release History** on the main menu for earlier changes. When you [report an issue](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/new/choose), include the mod and pack versions, whether you were playing alone or on a server, steps to reproduce the issue and redacted logs.

</details>

[返回顶部](#山海的神人私货) · [All releases](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases) · [License](LICENSE)

[release]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v5.0.0
[release-en]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v5.0.0#user-content-gtsh-en
[mrpack]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.0.0/GTL-EH-4.0%2BGTSH-5.0.0.mrpack
[zip]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.0.0/GTL-EH-4.0%2BGTSH-5.0.0.zip
[compact]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.0.0/GTSH-v5.0.0-compact.zip
[jar]: https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/download/gt_shanhai-v5.0.0/gt_shanhai-5.0.0.jar
