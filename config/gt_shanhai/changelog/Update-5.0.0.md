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

本次更新将摘星者的恒星燃料、千载星辰的电力与算力、裂陨的定向采矿连成一条完整的生产线。下文按升级准备、第一层球壳搭建、算力接通到交付第一批粗铂的顺序展开，并汇总本版新增系统与项目优化。

> 联机协议升至 **54**（4.9.4 为 **22**，4.9.5 为 **34**，三者不可混用）。升级前请停机备份存档、配置与 KubeJS 脚本，确保客户端与服务端使用同一份 5.0.0 构建，并在两端分别安装 Kotlin for Forge **[4.12, 5.0)**。

## 联机兼容与前置

- 从 4.9.4 或 4.9.5 升级时，请先关闭客户端与服务端，完整备份存档、配置文件与 KubeJS 脚本。
- 同步最新配置与前置后完整重启，建议先使用存档副本检查登录、物品、在用产线、算力预留与 AE 补料续建流程。

<details>
<summary>完整前置版本与环境说明</summary>

- **运行环境**：Minecraft **1.20.1**、Forge **47.4.16+**、Java **21**。
- **双端必装前置**：Kotlin for Forge **[4.12, 5.0)**、GTCEu **1.4.4+**、GTLCore **1.2.3.3-fix5+**（已同步兼容 1.2.3.4 虚拟输入与快捷上传）、GTL Additions **3.6.9Custom-fix1+**、SH Better UI **1.0.18+**、SH Common Lib **0.4.1+**、GuideME **20.1.14+**、ae2wtlib **15.3.3+**。
- **可选与整合包参考**：GTL-Extend 为可选前置；GTL 整合包配套 SGJourney **0.6.55**，客户端可选用 Embeddium **0.3.19+**、Oculus **1.7.0+**、Fusion **1.3.16+**。
- **升级提醒**：请一并核对共享库、公告配置与依赖版本，切勿仅替换单个 JAR。

</details>

## 千载星辰

<a id="gtsh-figure-millennium_shell"></a>
嵌套球壳 · 剖面示意

### 星壳搭建与发电

- 将归墟千载模块装入归墟视界枢核，按「千载工程」配方制作主机与结构件，对照结构预览从外向内搭起球壳。紧邻主机的 8 格舱位可混装普通 GT 物品／流体仓、动力输出仓与千载星辰算力发射仓。
- 发电共支持 **22 种等离子体与 6 种燃料棒**。各档均可自动匹配符合结构等级的燃料。Ⅰ 档经动力输出仓供电，Ⅱ～Ⅳ 档发电直接记入主机负责人或其团队的无线电网。
- Ⅱ 阶解锁节能模式，Ⅳ 阶解锁超载模式，第四壳层完工后启用星核防护。**主机启用且第四壳层尚未完工时，请与星心保持至少 16 格距离，避开耀斑。**

### 作业计划、算力分配与科技树

- 在千载星辰终端按 **P** 打开「生产计划」，选定配方与批数后提交，等待服务器确认。停止计划会让当前批次完成，随后恢复自动匹配。
- 科技树共 **19 项**研究，现整理为**发电节料、算力供给、合成效率**三条结果导向支路及三路汇合「星核调谐」，详情页优先展示前置条件与作业门槛。每累计 200 单位有效观测量获得 1 点，四档发电每有效工作刻分别累计 **1、3、6、12** 单位（等待原料、输出堵塞与纯演算不计入；调谐自下一批生效）。
- 研究「**算力链路扩容**」并接好算力输出后，可安排只供算力、不发电的专用演算；用光缆或同团队的云端算力仓连接裂陨与摘星者，即可在「算力分配」中按设备设置上限或预留份额。

### 结构升级与壳层补料

<a id="gtsh-figure-order_trace"></a>
Ⅱ 至 Ⅳ 阶：接单 ≠ 到货 ≠ 已建造。

- 在「结构升级」选择 Ⅱ～Ⅳ 实体壳层，可由服务端核算本次真实缺口。已放置方块、可读取的输入仓及授权在线 AE 库存与独立在途成品不会重复下单。
- 确认后仅提交列出的可下单项。**已提交**仅表示 AE 已接单，不代表材料已到货或方块已安装。
- 仅已经启动且因缺料暂停的研究工单会定时自动重试取料，您也可以手动暂停自动续建或点击继续立即重试。
- 创造模式支持点击「直接建造」逐批搭建有效壳层，不消耗材料、研究点或 AE 订单，也不会解锁科技或替代研究流程。

## 裂陨

<a id="gtsh-figure-asteria_rings"></a>
整批交付，才计入粗铂目标。

### 定向采矿与第一批粗铂

- 「行星采束」优先匹配裂陨专用配方，再查找 GTL 太空采矿配方。
- 在「星核解构」模式下按 **P** 打开「采矿计划」，选择「铂定向解构」与「按目标生产」，将粗铂目标设为 **100 件**。默认无额外加成时每路产出 72 件，两路共 144 件；核对用料、总供电与输出空间后应用计划，出现「服务器已确认」方表示生效，整批交付后才计入目标。
- 可在「并行诊断」中查看本次计划的进度与瓶颈，「产物统计」另列累计交付量。切换模式会清除所选目标与配方，但不会中断已投入的批次。
- **拆除结构或卸载区块前，请先离开力场平台。**

### 并行研发与终端外观

- 终端新增「**并行研发**」（双星环研究树），包含 **9 项**本地研究节点（劈裂阵列、多束捕获、分面切割、协同采束、双轨同步、并列回收、稳态压缩、逆流回收、共振总线）。每完整交付 1 批固定获得 1 点研究点，不消耗千载算力，提升采掘与回收额定倍率并自下一批起生效。
- 裂陨终端新增 **12 套星空背景**，支持随时切换并持久化保存。

## 摘星者

- 天然恒星自 **T4** 起开放「等离子体谱析」。T4、T8、T13、Ω 阶段每批分别可产出 **7、20、27、35 种**等离子体，较高阶段保留早期产物，其中 **22 种**可直接供千载星辰发电。
- 终端将上一批实际并行数与当前上限分开显示；手动暂停后，修复结构也不会自动覆盖暂停状态。

## 知识中枢与样板系统

- **JEI 与配方界面**：JEI 工程目录支持八个工程系列展开分类，部分配方支持自适应与全屏预览。
- **全域知识中枢与实训**：支持两份档案对照阅读；入职实训流程更顺畅，也可从课程目录单独开始基础合成练习。
- **星律云端样板库**：修复样板取回与拆机恢复问题，对同一云端库的多次预览请求进行分摊处理。
- **下游生态兼容**：补齐 GTLCore 1.2.3.4 虚拟输入匹配与快捷上传目标地址适配，同步兼容新版通配样板（0.2.x）与新版 GTL Additions 的并行计算逻辑。

## 混沌演算、原初与归墟

- **混沌演算**：新增裂隙演算大厅与轨道设施，轨道光效随实际负载实时变化，指挥终端支持查阅工程认证与结算记录。
- **原始终焉引擎**：更新工作台与模块显示，打开「查看工程诊断」可查阅运行读数、功耗、事件与接口拓扑。
- **归墟与全息控制**：归墟新增本机可切换的双视界外观，可使用 `/shanhai bh optics horizon` 切换，使用 `original` 恢复。全息命令支持按回车校对、3 秒内再按一次确认、`Esc` 取消，执行结果等待服务端回执。

## 设备、材料与阅读体验

- **设备与材料**：修正多台终焉聚合枢纽共享一台普通主机时的并行计算；新增「候光」的锭、粉、晶体、液态与熔融五种形态。
- **公告阅读器**：升级为编辑式阅读排版，提供「静夜」「繁星」两种外观、宽／紧凑／窄三态响应布局与实时阅读进度提示。5.0 公告内置三幅本地动态图版，移出视口自动暂停，减少动态效果与高对比度模式显示最终静帧，资源缺失时自动回退为可读图注与替代文字。
- **星光致谢与赞助流星**：集团档案中的「星光致谢」仅公开获得授权的赞助记录；进入世界时的赞助流星支持历史流星展示，且可与名单在线更新分别关闭。

## 致谢

感谢每一位参与测试、提交反馈、协助复现问题与支持 GTSH 的玩家。从「历史更新」可随时回看 4.9.4 与 4.9.5 的更新说明。

<details>
<summary>赞助时间线、名单与贡献者</summary>

- **核心代码**：[@dishanhai](https://github.com/dishanhai)
- **问题反馈鸣谢**：[@yuanmiaomia](https://github.com/yuanmiaomia)（[#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)）、[@MuYi0552](https://github.com/MuYi0552)（[#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)）
- **4.9.4 → 5.0 赞助时间线**：4.9.4 发布页记录的基线致谢为 **Chanrian0607**、**爱发电用户_8k3s**，以及再次支持项目的 **爱发电用户_AyGF**。此后按爱发电成功记录新增 **璾懚**（11 月 24 日）、**爱发电用户_gWsA**（11 月 27 日）、**枫林宛**（12 月 4 日）、**爱发电用户_1214f**（12 月 12 日，累计 ¥90）、**喵喵**（12 月 13 日，MAX ¥66）与 **月砧**（12 月 17 日，MAX ¥66）。
- **置顶（MAX／累计支持 ≥ ¥66）**：月砧（MAX ¥66）、喵喵（MAX ¥66）、爱发电用户_1214f（累计 ¥90）、Chanrian0607（¥88）。
- **普通发电总名单**：枫林宛、爱发电用户_gWsA、[璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00)、爱发电用户_CVqE、纪念、爱发电用户_1e1c5、爱发电用户_AyGF、fkqingshan、爱发电用户_8k3s。

</details>

<!-- lang:en -->
<details>
<summary>English release notes</summary>

# Millennium Stars and ASTERIA

This update connects the Star Harvester's stellar fuel, Millennium Stars' power and computing capacity, and ASTERIA's targeted mining into one continuous production line. The sections below follow the path from upgrade preparation and the first shell to computing links and the first delivered batch of raw platinum, followed by system updates and improvements.

> Multiplayer protocol is **54** (4.9.4 uses **22** and 4.9.5 uses **34**; none can be mixed). Stop both sides and back up your world, configuration, and KubeJS scripts before upgrading. Use the same 5.0.0 build on client and server, with Kotlin for Forge **[4.12, 5.0)** installed separately on each side.

## Multiplayer and Dependencies

- Before upgrading from 4.9.4 or 4.9.5, shut down both client and server and back up your world, configuration, and KubeJS scripts.
- Sync updated configuration and dependencies, restart fully, and verify login, items, active lines, CWU reservations, and live AE supply/resume on a copy of your save first.

<details>
<summary>Full dependency versions and environment</summary>

- **Runtime**: Minecraft **1.20.1**, Forge **47.4.16+**, and Java **21**.
- **Required on both sides**: Kotlin for Forge **[4.12, 5.0)**, GTCEu **1.4.4+**, GTLCore **1.2.3.3-fix5+** (with compatibility for 1.2.3.4 virtual input matching and quick-upload targets), GTL Additions **3.6.9Custom-fix1+**, SH Better UI **1.0.18+**, SH Common Lib **0.4.1+**, GuideME **20.1.14+**, and ae2wtlib **15.3.3+**.
- **Optional and pack references**: GTL-Extend is optional. The GTL pack pairs with SGJourney **0.6.55**, and clients may use Embeddium **0.3.19+**, Oculus **1.7.0+**, and Fusion **1.3.16+**.
- **Upgrade note**: Verify shared libraries, announcement configs, and dependencies together rather than swapping a single JAR.

</details>

## Millennium Stars

<a id="gtsh-figure-millennium_shell"></a>
Nested shells · cutaway

### Shell Construction and Power

- Install the Guixu Millennium Module in a Guixu Vision Core, craft the controller and parts with Millennium Engineering recipes, and build the shells from the outside inward using the structure preview. The eight slots directly adjacent to the controller can mix ordinary GT item/fluid hatches, energy output hatches, and Millennium Stars computation transmitter hatches.
- Generation supports **22 plasma fuels and 6 fuel rods**. All tiers automatically match fuels supported by the structure. Tier I exports through energy hatches. Tiers II–IV credit the owner's or team's wireless grid.
- Stage II unlocks Economy, Stage IV unlocks Overdrive, and completing the fourth shell enables core protection. **While the controller is active and the fourth shell is incomplete, stay at least 16 blocks from the star's centre to avoid flares.**

### Production Plans, CWU Allocation, and Tech Tree

- Press **P** in the Millennium Stars terminal to open **Production Plan**, choose a recipe and batch count, submit it, and wait for server confirmation. Stopping a plan lets the current batch finish before automatic matching resumes.
- The **19-node** tech tree is organized into three outcome-driven branches—**Fuel efficiency**, **Compute supply**, and **Synthesis efficiency**—converging at **Core Tuning**, with direct prerequisites and batch gates shown first in node details. Every 200 valid observation units award 1 point; Tiers I–IV contribute **1, 3, 6, and 12** units per active working tick (waiting for inputs, blocked output, and pure computation do not count; tuning applies from the next batch).
- After researching **Compute Link Expansion** and connecting a computation output, you can schedule dedicated CWU jobs without generating power. Connect ASTERIA and the Star Harvester via optical cable or team cloud hatches, then configure limits or reservations under **Allocate CWU**.

### Structure Upgrade and AE Supply Orders

<a id="gtsh-figure-order_trace"></a>
Stages II–IV: accepted ≠ delivered ≠ built.

- Under **Structure Upgrade**, select a physical Stage II–IV shell to view the server-calculated shortage. Already placed blocks, readable input buses, authorized online AE stock, and committed standalone crafting outputs are not ordered twice.
- Confirming submits only the listed craftable items. **Submitted** means AE accepted the order, not that materials have arrived or blocks have been installed.
- Only active research builds paused for missing materials automatically retry supply on a timer; you can also pause automatic resume or click **Resume** to retry immediately.
- Creative mode offers **Build directly** to place an eligible shell in batches without consuming materials, research points, or AE orders, and without unlocking research.

## ASTERIA

<a id="gtsh-figure-asteria_rings"></a>
Only a delivered batch counts towards the platinum target.

### Targeted Mining and First Raw Platinum

- **Planetary Extraction Beam** matches dedicated ASTERIA recipes first before falling back to GTL space mining recipes.
- In Stellar Core Disassembly mode, press **P** to open **Mining plan**, choose **Targeted Platinum** and **By product target**, and set the raw platinum target to **100**. Without extra bonuses, the default recipe yields 72 per lane (144 across two lanes). Check inputs, total power, and output space before applying; **Server confirmed** indicates an active plan, and only fully delivered batches count towards the target.
- Inspect plan progress and bottlenecks in **Parallel Diagnostics**, while **Product Statistics** tracks cumulative deliveries separately. Switching modes clears the chosen target and recipe without cancelling an invested batch.
- **Step off the force field before dismantling the array or unloading its chunks.**

### Parallel Research and Terminal Skies

- The terminal adds **Parallel research** (Twin-ring research tree) with **9** controller-local nodes. Each fully delivered batch awards 1 research point without consuming Millennium Stars CWU, scaling mining and collection base capacity from the next batch onward.
- The ASTERIA terminal includes **12** switchable sky backgrounds that persist across sessions.

## Star Harvester

- Natural stars unlock **Plasma Spectroscopy** at **T4**. One batch at T4, T8, T13, or Ω yields **7, 20, 27, or 35** plasma types respectively, preserving earlier outputs; **22** types directly fuel Millennium Stars.
- The terminal displays the last batch's actual parallel count separately from the current limit, and repairing the structure does not override a manual pause.

## Knowledge Nexus and Pattern Systems

- **JEI and recipe views**: The JEI engineering directory expands eight engineering collections, with adaptive and full-screen previews where supported.
- **Universal Knowledge Nexus and training**: Supports side-by-side reading of two dossiers; onboarding flows cleanly and basic crafting practice can be launched directly from the course catalogue.
- **Stellar Cloud Pattern Library**: Fixed pattern retrieval and dismantling recovery, and distributed repeated preview requests against the same library.
- **Ecosystem compatibility**: Added support for GTLCore 1.2.3.4 virtual input matching and quick-upload targets, along with newer Wildcard Patterns (0.2.x) and updated GTL Additions parallel hooks.

## Chaos Computation, Primordial Engine, and Guixu

- **Chaos Computation**: Adds the Rift Hall and orbital facilities with workload-responsive orbital lighting; review engineering certifications and settled records in the command terminal.
- **Primordial Omega Engine**: Updated workbench and module display; open **Engineering Diagnostics** for live readings, power draw, events, and interface topology.
- **Guixu and holographic controls**: Optional local dual-horizon optics can be toggled with `/shanhai bh optics horizon` and restored with `original`. Holographic commands use Enter to review, Enter again within three seconds to confirm, and Esc to cancel while awaiting server confirmation.

## Machines, Materials, and Reader Experience

- **Machines and materials**: Fixed parallel calculation when multiple Primordial Omega Aggregation Hubs share one ordinary host; added ingot, dust, crystal, liquid, and molten forms of Lumenweft.
- **Announcement reader**: Updated with editorial typography, **Quiet night** / **Starry sky** styles, wide/compact/narrow responsive layouts, and live reading progress. The 5.0 notes include three local annotated animated figures that pause off-screen, hold their final frame under reduced motion or high contrast, and fall back cleanly to readable captions and alt text if assets are unavailable.
- **Starlight Credits and loading meteors**: **Starlight Credits** in the Group Archives lists only authorized sponsorship records. Loading-screen sponsor meteors support historical display and can be disabled independently of online roster updates.

## Credits

Thank you to everyone who tested GTSH, reported issues, helped reproduce bugs, or supported the project. Open **Release history** anytime to revisit the 4.9.4 and 4.9.5 notes.

<details>
<summary>Sponsorship timeline, roster, and contributors</summary>

- **Core code**: [@dishanhai](https://github.com/dishanhai)
- **Issue feedback**: [@yuanmiaomia](https://github.com/yuanmiaomia) ([#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)), [@MuYi0552](https://github.com/MuYi0552) ([#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72))
- **4.9.4 → 5.0 timeline**: The 4.9.4 notes credited **Chanrian0607**, **爱发电用户_8k3s**, and returning supporter **爱发电用户_AyGF**. Successful Afdian records then added **璾懚** (Nov 24), **爱发电用户_gWsA** (Nov 27), **枫林宛** (Dec 4), **爱发电用户_1214f** (Dec 12, ¥90 cumulative), **喵喵** (Dec 13, MAX ¥66), and **月砧** (Dec 17, MAX ¥66).
- **Pinned (MAX / cumulative support ≥ ¥66)**: 月砧 (MAX ¥66), 喵喵 (MAX ¥66), 爱发电用户_1214f (¥90 cumulative), and Chanrian0607 (¥88).
- **Regular supporter roster**: 枫林宛, 爱发电用户_gWsA, [璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00), 爱发电用户_CVqE, 纪念, 爱发电用户_1e1c5, 爱发电用户_AyGF, fkqingshan, and 爱发电用户_8k3s.

</details>

</details>
