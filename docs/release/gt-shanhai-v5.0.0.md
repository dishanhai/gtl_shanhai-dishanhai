# gt_shanhai 5.0.0 · 千载星辰与裂陨

本次更新把摘星者的恒星燃料、千载星辰的电力与算力、裂陨的定向采矿接成一条可核验的生产线。按时间线从升级准备开始，完成第一层球壳，接通算力，再交付第一批粗铂。

> ⚠️ **联机协议为 54。** 从 4.9.4 或 4.9.5 升级前请备份存档、配置和 KubeJS 脚本。客户端与服务端须使用同一份 5.0.0 构建，并分别安装 Kotlin for Forge **[4.12, 5.0)**。

[GitHub 发行文件与游戏内公告](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/untagged-bd8edcaaaeced8dbf81d) · [从 4.9.4 对照当前主线](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/gt-shanhai-v4.9.4...dd1ea099e13bc45b101ad1f8f9d58b1669921231) · [从 4.9.5 对照当前主线](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/gt_shanhai-v4.9.5...dd1ea099e13bc45b101ad1f8f9d58b1669921231)

<picture><source media="(prefers-reduced-motion: reduce)" srcset="../../.github/artwork/5.0/static/nightfall.png"><img src="../../.github/artwork/5.0/stars.gif" width="1200" alt="银河横贯星野，左侧是千载星辰的球壳，右侧是裂陨的双星环"></picture>

## 📦 联机兼容与前置

<details>
<summary>前置版本、联机升级与存档备份</summary>

- 运行环境为 Minecraft **1.20.1**、Forge **47.4.16+** 和 Java **21**。
- 双端前置为 GTCEu **1.4.4+**、GTLCore **1.2.3.3-fix5**、GTL Additions **3.6.9Custom-fix1**、SH Better UI **1.0.18+**、SH Common Lib **0.4.1+**、GuideME **20.1.14+** 和 ae2wtlib **15.3.3+**。
- GTL 整合包继续配套 SGJourney **0.6.55**。客户端可使用 Embeddium **0.3.19+**、Oculus **1.7.0+** 和 Fusion **1.3.16+**。
- 4.9.4 使用协议 **22**，4.9.5 使用协议 **34**，5.0.0 使用协议 **54**。这些协议不能混用。
- 升级前关闭客户端与服务端，备份存档、配置和 KubeJS 脚本。两端分别安装 Kotlin for Forge **[4.12, 5.0)**，同步配置后完整重启，再用存档副本检查登录、物品、在用产线和算力预留。

> ⚠️ **只换 JAR 不足以完成升级。** 正式包还需要复验公告阅读器与共享库组合、真实 AE 补料和续建、独立服务端连入及旧档升级。发布前请检查最终 JAR 和依赖清单。

</details>

<a id="gtsh-zh-changes"></a>

## 更新内容

### 🌟 千载星辰与裂陨 · 从球壳到粗铂

<details>
<summary>升级准备、壳层建造、算力接通和第一批矿物</summary>

#### 00 · 先留退路

停机并备份后，两端使用同一份正式构建。同步配置并完整重启，再用存档副本检查登录、物品、在用产线和算力预留。

#### 01 · 千载星辰 · 星壳归位

将归墟千载模块装入归墟视界枢核，按「千载工程」配方制作主控和部件，对照结构预览搭好第一壳层。接入氦或氧等离子体，从Ⅰ阶发电起步。球壳从外向内扩建，第四壳层完工后启用星核防护。

发电包含 **22 种等离子体、6 种燃料棒**。各档均可自动匹配符合结构等级的燃料。Ⅰ档通过动力输出仓供电，Ⅱ至Ⅳ档的电力记入主机负责人或其团队的无线电网。主机启用且第四壳层尚未完工时，请与星心保持至少 **16 格**距离，避开耀斑。

![千载星辰嵌套球壳剖面](../../.github/artwork/5.0/static/shell.png)

#### 02 · 作业与算力接通

在千载星辰或裂陨终端按 **P** 打开「生产计划」，选择配方和批数后提交，等待服务器确认。停止计划会让当前批次完成，再恢复自动匹配。研究「光路扩容」并接好算力输出后，可安排只供算力、不发电的专用演算。用光缆或同团队的云端算力仓连接裂陨和摘星者，在「算力分配」中按设备设置上限或预留份额。

科技树有 19 项研究。每累计 200 单位有效观测量获得 1 点，四档发电按每个有效工作刻 1、3、6、12 单位累计。等待原料、输出堵塞和纯演算不计入，调谐从下一批起生效。

#### 03 · 壳层下单 · 接单不等于到货

在「结构升级」选择Ⅱ～Ⅳ实体壳层，查看服务端核算的实际缺口。已放置方块、授权库存和已承诺的最终产物不会重复下单。确认后只提交列出的可下单项，**已提交**表示 AE 接单，不代表材料已到货或方块已安装。只有已经启动且因缺料暂停的施工会自动重试取料。创造模式可直接建造有效壳层，但不会获得研究点、科技或 AE 订单。

#### 04 · 裂陨 · 交付第一批粗铂

「行星采束」优先匹配裂陨专用配方，再查找 GTL 太空采矿配方。在「星核解构」模式按 **P** 打开「采矿计划」，选择「铂定向解构」和「按目标生产」，将粗铂目标设为 100。默认每路产出 72 件，两路共 144 件。核对用料、总供电和输出空间后应用计划，看到「服务器已确认」才表示计划生效，整批交付后才计入目标。

在「并行诊断」查看当前目标和瓶颈，「产物统计」另列累计交付。切换模式会清除所选目标和配方，但不会撤销已投入的批次。拆除结构或卸载区块前，请先离开力场平台。

![裂陨双环采矿示意](../../.github/artwork/5.0/static/rings.png)

#### 05 · 摘星者补给燃料

天然恒星从 **T4** 开放「等离子体谱析」。T4、T8、T13、Ω 阶段每批分别可产出 **7、20、27、35 种**等离子体，较高阶段保留早期产物，其中 22 种可直接供千载星辰发电。终端分开显示上一批实际并行数和当前上限，手动暂停后，修好结构也不会自动复产。

</details>

### 📚 全域知识中枢与配方界面

- JEI 工程目录支持八个工程系列展开分类，部分配方支持自适应和全屏预览。
- 全域知识中枢支持两份档案对照阅读，实训可从课程目录直接开始基础合成练习。
- 星律云端样板库修复样板取回和拆机恢复，对同库的多次预览请求分摊处理。

### ⚙️ 混沌演算、原始终焉引擎与全息显示屏

- 混沌演算新增裂隙演算大厅和轨道设施，轨道光效随实际负载变化。
- 原始终焉引擎更新工作台与模块显示，工程诊断可查看读数、功耗、事件和接口拓扑。
- 归墟增加本机可切换的双视界外观。使用 `/shanhai bh optics horizon` 切换，使用 `original` 恢复。输入全息命令后按回车校对，3 秒内再按一次确认，Esc 取消，结果等待服务器回应。

### 🧰 设备、材料与公告阅读器

- 修正多台终焉聚合枢纽共享一台普通主机时的并行计算。
- 新增「候光」的锭、粉、晶体、液态和熔融形态。
- 5.0 公告使用千载壳层剖面、AE 下单轨迹和裂陨双环三幅本地动态图。移出视口暂停，减动和高对比使用最终静帧，资源失败回退到可读占位与替代文字。

<a id="gtsh-zh-rendering"></a>

## 🙏 致谢

<details>
<summary>赞助者与贡献者</summary>

- **核心代码**　[@dishanhai](https://github.com/dishanhai)
- **4.9.4 → 5.0 时间线**　4.9.4 发布页记录的基线致谢为 Chanrian0607、爱发电用户_8k3s，以及再次支持项目的爱发电用户_AyGF。之后按爱发电后台的成功记录新增璾懚（11 月 24 日）、爱发电用户_gWsA（11 月 27 日）、枫林宛（12 月 4 日）、爱发电用户_1214f（12 月 12 日，累计 ¥90）、喵喵（12 月 13 日，MAX ¥66）和月砧（12 月 17 日，MAX ¥66）。
- **置顶：MAX／累计支持≥¥66**　月砧（MAX ¥66）、喵喵（MAX ¥66）、爱发电用户_1214f（累计 ¥90）、Chanrian0607（¥88）
- **普通发电总名单**　枫林宛、爱发电用户_gWsA、[璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00)、爱发电用户_CVqE、纪念、爱发电用户_1e1c5、爱发电用户_AyGF、fkqingshan、爱发电用户_8k3s
- **问题反馈鸣谢**　[@yuanmiaomia](https://github.com/yuanmiaomia)（[#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)）、[@MuYi0552](https://github.com/MuYi0552)（[#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)）
- 感谢每一位提供复现、测试反馈和赞助的玩家。

[爱发电赞助-支持 dishanhai](https://afdian.com/a/dishanhai)

</details>

---

<a id="gtsh-en"></a>

<!-- lang:en -->
<details>
<summary>🌐 English release notes</summary>

# gt_shanhai 5.0.0 · Millennium Stars and ASTERIA

This update connects the Star Harvester's stellar fuel, Millennium Stars' power and CWU, and ASTERIA's targeted mining into one verifiable production line. Follow the timeline from upgrade preparation to the first delivered batch of raw platinum.

> ⚠️ **Multiplayer protocol: 54.** Back up your world, configuration and KubeJS scripts before upgrading from 4.9.4 or 4.9.5. Use the same 5.0.0 build on both client and server, with Kotlin for Forge **[4.12, 5.0)** installed separately on each side.

[Release files and in-game announcement](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/untagged-bd8edcaaaeced8dbf81d) · [Compare with 4.9.4](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/gt-shanhai-v4.9.4...dd1ea099e13bc45b101ad1f8f9d58b1669921231) · [Compare with 4.9.5](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/gt_shanhai-v4.9.5...dd1ea099e13bc45b101ad1f8f9d58b1669921231)

<picture><source media="(prefers-reduced-motion: reduce)" srcset="../../.github/artwork/5.0/static/nightfall.png"><img src="../../.github/artwork/5.0/stars.gif" width="1200" alt="A galaxy crosses the star field, with Millennium Stars at left and ASTERIA's two rings at right"></picture>

## 📦 Multiplayer and dependencies

<details>
<summary>Dependencies, multiplayer upgrades, and backups</summary>

- Minecraft **1.20.1**, Forge **47.4.16+**, and Java **21**.
- Dual-side dependencies are GTCEu **1.4.4+**, GTLCore **1.2.3.3-fix5**, GTL Additions **3.6.9Custom-fix1**, SH Better UI **1.0.18+**, SH Common Lib **0.4.1+**, GuideME **20.1.14+**, and ae2wtlib **15.3.3+**.
- The GTL pack keeps SGJourney **0.6.55**. Client references are Embeddium **0.3.19+**, Oculus **1.7.0+**, and Fusion **1.3.16+**.
- Protocol 22 is used by 4.9.4, protocol 34 by 4.9.5, and protocol 54 by 5.0.0. These protocols cannot be mixed.
- Shut down both sides and back up your world, configuration and KubeJS scripts before upgrading. Install Kotlin for Forge **[4.12, 5.0)** on each side, sync configuration, restart fully, and check a copy of the world first.

> ⚠️ **Replacing the JAR alone is not the full upgrade.** Recheck the announcement reader and shared library combination, a live AE supply and resume run, dedicated-server login, and an old-save upgrade before installation.

</details>

<a id="gtsh-en-changes"></a>

## What's New

### 🌟 Millennium Stars and ASTERIA · From shell to raw platinum

<details>
<summary>Upgrade preparation, shell construction, computing, and the first delivered batch</summary>

#### 00 · Keep a way back

Stop both sides and back up first. Use one final build on both sides, sync configuration, restart fully, and check a copy of the world before upgrading the main save.

#### 01 · Millennium Stars · A shell takes shape

Install the Guixu Millennium Module in a Guixu Vision Core. Craft the controller and parts with Millennium Engineering recipes, then follow the structure preview to build the first shell. Supply helium or oxygen plasma to start Tier I power. Expand from the outer shell inward and enable core protection after the fourth shell is complete.

There are **22 plasma fuels and six fuel rods**. All tiers automatically match fuels supported by the structure. Tier I exports through energy hatches. Tiers II–IV credit the owner's or team's wireless grid. While the controller is on and the fourth shell is incomplete, stay at least **16 blocks** from the star's centre and avoid flares.

![Millennium Stars nested shell cutaway](../../.github/artwork/5.0/static/shell.png)

#### 02 · Connect jobs and computing

Press **P** in a Millennium Stars or ASTERIA terminal to open **Production Plan**. Choose a recipe and batch count, submit it, and wait for server confirmation. Stopping a plan lets the current batch finish before automatic matching resumes. Research Optical Capacity to schedule dedicated CWU work without generating power. Connect ASTERIA and the Star Harvester with a data cable or team cloud hatch, then set caps or reservations under **Allocate CWU**.

The research tree has 19 upgrades. Each point takes 200 observation units, and each working tick contributes 1, 3, 6 or 12 units by fuel tier. Waiting for inputs, blocked output and pure computation do not count. Tuning applies from the next batch.

#### 03 · Order shell materials · Accepted is not delivered

Under **Structure Upgrade**, select a physical Stage II–IV shell to see the server-calculated shortage. Already placed blocks, authorized stock and committed final outputs are not ordered twice. **Submitted** means AE accepted the order, not that materials arrived or blocks were installed. Only an active build paused for missing materials retries supply. Creative mode can build an eligible shell without items, research points or AE orders.

#### 04 · ASTERIA · Deliver the first raw platinum

In Stellar Core Disassembly mode, press **P** for **Mining plan**, choose **Targeted Platinum** and **By product target**, and enter 100 raw platinum. The default yield is 72 per lane, or 144 for two lanes. Check inputs, total power and output space before applying the plan. **Server confirmed** means that the plan is active, and only a fully delivered batch counts.

In **Parallel Diagnostics**, inspect the target and bottleneck. **Product Statistics** records delivered totals separately. Switching modes clears the selected target and recipe without cancelling an invested batch. Step off the force field before dismantling the array or unloading its chunks.

![ASTERIA twin-ring mining illustration](../../.github/artwork/5.0/static/rings.png)

#### 05 · Supply fuel from the Star Harvester

A natural star unlocks **Plasma Spectroscopy** at T4. One batch at T4, T8, T13 or Ω yields 7, 20, 27 or 35 plasma types respectively. Twenty-two types feed Millennium Stars directly. The terminal separates the last batch's actual parallel count from its current limit, and repairs do not override a manual pause.

</details>

### 📚 Universal Knowledge Nexus and recipe interface

- The JEI engineering directory expands eight engineering collections, with adaptive and full-screen previews where supported.
- The Universal Knowledge Nexus supports side-by-side reading, and basic crafting practice can start from the course catalogue.
- Pattern retrieval and dismantling recovery are fixed, with repeated previews from the same library distributed across requests.

### ⚙️ Chaos Computation, Primordial Omega Engine, and holographic controls

- Chaos Computation adds the Rift Hall and orbital facilities, with lighting that follows actual workload.
- The Primordial Omega Engine has a revised workbench and module display. Engineering Diagnostics shows readings, power use, events and interface topology.
- Optional dual-horizon rendering is available through `/shanhai bh optics horizon`, with `original` restoring the previous view. Enter reviews a command, Enter again within three seconds confirms it, and Esc cancels while the server response is pending.

### 🧰 Materials and announcement reader

- Fixed parallel computation when multiple Primordial Omega Aggregation Hubs share one ordinary host.
- Added ingot, dust, crystal, liquid and molten forms of Lumenweft.
- The 5.0 notice uses three local annotated animated figures. Figures pause off-screen. Reduced motion and high contrast use the final frame, and missing media falls back to readable text and alt text.

## 🙏 Credits

<details>
<summary>Supporters and contributors</summary>

- **Core code**　[@dishanhai](https://github.com/dishanhai)
- **4.9.4 → 5.0 timeline**　The 4.9.4 release notes recorded Chanrian0607, 爱发电用户_8k3s, and returning supporter 爱发电用户_AyGF. Successful Afdian records then added 璾懚 (Nov 24), 爱发电用户_gWsA (Nov 27), 枫林宛 (Dec 4), 爱发电用户_1214f (Dec 12, ¥90 cumulative), 喵喵 (Dec 13, MAX ¥66), and 月砧 (Dec 17, MAX ¥66).
- **Pinned: MAX / cumulative support ≥¥66**　月砧 (MAX ¥66), 喵喵 (MAX ¥66), 爱发电用户_1214f (¥90 cumulative), and Chanrian0607 (¥88)
- **Regular supporter roster**　枫林宛, 爱发电用户_gWsA, [璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00), 爱发电用户_CVqE, 纪念, 爱发电用户_1e1c5, 爱发电用户_AyGF, fkqingshan, and 爱发电用户_8k3s
- **Issue feedback**　[@yuanmiaomia](https://github.com/yuanmiaomia) ([#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)), [@MuYi0552](https://github.com/MuYi0552) ([#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72))
- Thank you to everyone who reproduced issues, tested changes or supported GTSH.

[Support GTSH on Afdian](https://afdian.com/a/dishanhai)

</details>

</details>
