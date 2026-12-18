# gt_shanhai 4.9.5

本次更新新增摘星者恒星工程、全域知识中枢、归墟双轨锻造和白洞模式，补齐以太相引擎的结构、部件和运行配方，并改进山海商店的 AE 下单与 JEI 配方预览。

> ⚠️ **联机协议为 34。** 从 4.9.4 升级前请备份存档与配置，客户端与服务端须换成同一份 4.9.5 构建。

[GitHub 发行文件与实机截图](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v4.9.5) · [源码对照](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/c59f23e2...1765ae98ef9ff858a65c70b0c59419dd501c7796)

GTSH QQ 交流群：[1138533232](https://qm.qq.com/q/asTQI1FZqo)、702828323
⭐ **觉得 GTSH 不错？[点个 Star 吧！](https://github.com/dishanhai/gtl_shanhai-dishanhai)**

## 📦 联机兼容与前置

<details>
<summary>前置版本、联机升级与存档备份</summary>

- 运行环境为 Minecraft **1.20.1**、Forge **47.4.16+**。
- Forge 1.20.1 / Java 21 前置：SH Common Lib **0.4.1**、SH Better UI **1.0.18**、GTCEu **1.4.4**、GTLCore **1.2.3.3-fix4**、GTL Additions **3.6.2Custom**、GuideME **20.1.14**、ae2wtlib **15.3.3**。KotlinForForge 为 **[4.12, 5.0)**。KubeJS 在 Forge 清单中为可选，使用整合包脚本时按整合包要求安装（声明版本 **2001.6.5-build.14+**）。
- 升级前备份存档与自定义配置。联机以发行文件标注的构建及协议为准。

> ⚠️ **GTL-Extend（`gtl_extend`）已弃用，4.9.5 将其声明为可选前置。**

</details>

<a id="gtsh-zh-changes"></a>

## 更新内容

### 🌟 摘星者与恒星工程

- 更新深空观星台、恒星实训和终端工程档案，补充星环、终端与科技树的场景音效。

<details>
<summary>恒星采集、星环、研究和工程终端</summary>

- 摘星者整合恒星采集、星环与工程终端，支持恒星演进与研究进度。不同阶段更新环体、结构材质和外形。 [#74](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/74) · [#75](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/75)
- 工程终端与 Jade 显示运行状态和恒星工程遥测；为终端自检、星环和科技树配上音效。
- 接入 ME 供料并保存恒星演进扣料凭据；修复重启或回溯后的状态恢复，超大并行数继续按长整型精确显示。 [审查修复](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/0d964394) · [ME 供料](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/38eb3cc1)

</details>

### 📚 全域知识中枢与配方界面

- 扩充寰宇联合集团档案、员工认证及实训内容，增加归墟工程资料和纪念档案。

<details>
<summary>知识网络、工程档案、滚动配方与结构预览</summary>

- 全域知识中枢接入知识网络、工程档案与恒星研究工作台。指南构建新增 UGB 资源格式。 [知识中枢](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/b260c44b) · [指南编译](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/a0bc1bac)
- 四个专属配方页支持全屏查看：摘星工程、恒星解构、视界物质解压、原初范式简化。
- JEI 配方界面随窗口尺寸调整，支持滚动和全屏预览；过滤结果缓存时去重超级磁盘阵列。 [配方界面](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/9d151955) · [结果去重](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/46e527bd)
- 修复星云样板退料和租约回收，统一增强核心的电网余额显示，改进 Jade 无线能源与说明文字。 [样板修复](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/aa86806f) · [Jade 修复](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/52695930)

</details>

### ⚙️ 归墟与轨道锻造

<details>
<summary>克尔奇点引擎、双轨加工与稳定矩阵</summary>

- 新增 **归墟克尔奇点引擎**。顺旋内轨提升主黑洞自旋，可回收定向晶核；逆旋外轨降低自旋，可回收时空层板。面板显示预计产物与回收余量，「仅成品」模式按预期产物决定是否投料。
- 新增 **归墟事件视界稳定矩阵**。稳定时获得额外并行 **×4**、耗时 **×0.5**、增产倍率 **+20**，时空流体用量 **×4**。**断供 6 秒或关键结构失效会引爆主黑洞，永久湮灭归墟本体与直装模块。** 优先恢复供液，失稳值归零后可用黑洞坍缩器安全关闭。

</details>

#### 🛠️ 归墟配方速查

<details>
<summary>克尔奇点引擎和事件视界稳定矩阵</summary>

| 产物 | 设备与耗时 | 材料 |
| --- | --- | --- |
| **归墟克尔奇点引擎 ×1** · 首台 | UIV 装配机 · 33,554,432 EU/t · 20 秒 | UIV 力场发生器 ×8、维度注入机械外壳 ×16、粒子束导向管道机械方块 ×16、世线发散核心 ×2 |
| **归墟克尔奇点引擎 ×1** · 扩建 | UIV 装配机 · 33,554,432 EU/t · 10 秒 | UIV 力场发生器 ×8、粒子束导向管道机械方块 ×8、克尔定向晶核 ×2、时空层板 ×8 |
| **归墟事件视界稳定矩阵 ×1** | 3 × 3 工作台 | 四角放 UIV 力场发生器；上、下中格放 UIV 传感器；左、右中格放遏制场发生器；正中放黑洞种子 |

先做首台引擎，再用它产出的克尔定向晶核和时空层板走扩建配方。装配机无需流体输入。

[首台配方](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/assembler/guixu_kerr_singularity_engine.json) · [扩建配方](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/assembler/guixu_kerr_singularity_engine_expansion.json) · [稳定矩阵配方](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/guixu_event_horizon_matrix.json)

</details>

### 🌌 克尔黑洞与群星终焉

<details>
<summary>近景细节、侧视、吸积盘与预览</summary>

- 重做克尔引力透镜、吸积盘、远景星场和「群星终焉」演出。吸积盘亮度随自旋、观察角度和供料变化。
- 改善近距离的模糊、锯齿与闪烁；镜头掠过侧边或洞心移出画面时，仍能绘制可见的透镜细弧。吸积尾迹更连续，并为高画质采样设置显存上限。 [#66](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/66)
- 主线优化纯黑洞光线追踪，减少渲染开销。 [性能优化](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/aa049b47)
- 客户端可切换画质、背景和渲染模式。用 `/shanhai bh kerr panel` 调整自旋、曝光与泛光；管理员可在已成型的枢核运行 `/shanhai guixu blackhole_preview`，查看轨道加工、失稳与坍缩演出。

</details>

### ✨ 白洞模式

<details>
<summary>永久解锁、模式切换、辐射与爆发</summary>

- 对成型的归墟视界枢核**潜行右键**使用 **归墟视界反演矩阵**，消耗一枚并永久解锁白洞模式。解锁后可在渲染参数中切换黑洞和白洞，解锁状态随机器保存并同步。
- 白洞新增独立的辐射、外流粒子与爆发壳层，支持世界内显示和独立预览，并接入 HDR 泛光与场景遮挡。主线复用相邻尺寸的白洞 GPU 纹理，减少近景缓冲区重建。 [#73](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/73) [#67](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/67)

</details>

### 💰 商店与 AE 下单

<details>
<summary>前置补齐、分项确认与操作指南</summary>

- AE 下单支持补齐交易材料、商品前置和阶段前置。确认页列出预计产物、计划消耗的 ME 库存与未排单原因，可选择只提交可合成项。
- 商店操作指南提供搜索、加入购物车、确认交易的练习流程，使用独立练习数据。

</details>

### 🧰 物品、指南与整合包修复

- **原初集成矿处模块**：适配 GTL Additions **3.6.2Custom** 的新配方计算接口，修复旧存档进入世界后，模块开始计算配方时因找不到 `RecipeCalculationHelper` 而崩溃的问题。 [#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)
- **星律云端样板库**：修复搬移星律样板总成后读不到原云端样板，以及旧样板卡在库里取不出来的问题。 [#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)

<details>
<summary>新组件、创造栏、配方图标和兼容性</summary>

- 新增 **世线晶核**和**物质模块批产模块-MK1**；三款 Fumo/Fomo 玩偶现已列入山海创造栏。
- JEI 配方工具栏的六个图标改为 SVG；修复 GuideME 第一次扫描资源时山海指南的注册顺序。 [#64](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/64)
- 修复龙之坍缩的恒星输入兼容性；整合包的飞行装备按键修复在 KubeJS 覆盖脚本中。 [#62](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/62)

</details>

### 🔧 构建与反馈

- 构建时编译多方块结构、内置语言、指南和支持的配方为二进制资源。已迁移的 KubeJS 配方在保留原 ID 的同时接入实时修改。

<details>
<summary>Forge 构建、自动依赖解析与 Issue 表单</summary>

- GitHub Actions 支持手动构建和分支推送构建，输出经过校验的 Forge JAR。修复回归测试初始化、LDLib 映射及测试夹具换行问题。 [#63](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/63)
- 构建期预编译支持的 GT 配方与部分原初、归墟机器结构；加入 Rust/JNI 构建与档案校验，并记录启动阶段耗时。 [结构与 JNI](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/f6413ce9) · [配方预编译](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/e824d67f)
- 新增 Bug、功能建议和兼容性反馈表单。 [#68](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/68)

</details>

## 🌟 以太相引擎

<details>
<summary>巨构装配、以太相跃迁和归墟回收</summary>

**4.9.5 已接入。** 以太相引擎以结构预览、部件制造和星核点火／相位锁定配方为主。 [主线提交](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/009a780e)

- **巨构结构。** 以太相引擎为 **85 × 91 × 87** 的多方块机器，包含 **80,186** 个占用方块、一个控制器和六个可替换仓位，支持 JEI 结构预览与山海终端建造入口。
- **制造链。** 控制器和八种专属结构件走 **OPV 超时空装配**，包括装甲外壳、结构肋、能量导管、光学耦合器、装甲紧固件、光阑、散热口和恒星表层。制造配方按部件用途分别选材，OPV 与 MAX 电路按标签匹配。
- **运行链。** 成型后先通过「星核点火」将原始恒星混合物等离子体转为不稳定以太相，再在「相位锁定」中加入星辉等离子体制成稳定以太相。稳定以太相可供归墟返工，将待返工克尔晶核回收为克尔轨道坯料。

</details>

<a id="gtsh-zh-rendering"></a>

## 🙏 致谢

<details>
<summary>赞助者与贡献者</summary>

- **核心代码**　@dishanhai
- 🎉 **本期新增发电**　**[爱发电用户_gWsA](https://afdian.com/u/bffd1b7ed7c711eebd345254001e7c00)**、**[璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00)**
- 💖 **发电总名单**　**爱发电用户_CVqE**、**纪念**、**爱发电用户_1e1c5**、**落幕**、**有c**、**爱发电用户_AyGF**、**fkqingshan**、**Chanrian0607**、**爱发电用户_8k3s**
- 🐛 **问题反馈鸣谢**　[@yuanmiaomia](https://github.com/yuanmiaomia)（[#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)）、[@MuYi0552](https://github.com/MuYi0552)（[#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)）。
- 感谢每一位提供复现、测试反馈和赞助的玩家。

[爱发电赞助-支持dishanhai](https://afdian.com/a/dishanhai)

</details>

<a id="gtsh-en"></a>

<!-- lang:en -->
<details>
<summary>🌐 English release notes</summary>

# gt_shanhai 4.9.5

This update adds the Star Harvester, the Universal Knowledge Nexus, Guixu dual-orbit forging, and white-hole mode. It also adds the Aetherophasic Engine structure, parts, and operating recipes, and improves AE shop orders and JEI recipe previews.

> ⚠️ **Multiplayer protocol: 34.** Back up your saves and config before upgrading from 4.9.4. Use the same 4.9.5 build on both client and server.

[Release files and in-game screenshots](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases/tag/gt_shanhai-v4.9.5) · [Source comparison](https://github.com/dishanhai/gtl_shanhai-dishanhai/compare/c59f23e2...1765ae98ef9ff858a65c70b0c59419dd501c7796)

GTSH QQ groups: [1138533232](https://qm.qq.com/q/asTQI1FZqo), 702828323
⭐ **Enjoying GTSH? [Give it a Star!](https://github.com/dishanhai/gtl_shanhai-dishanhai)**

## 📦 Multiplayer and Dependencies

<details>
<summary>Dependencies, multiplayer upgrades, and backups</summary>

- **Minecraft 1.20.1** and **Forge 47.4.16+**.
- Forge 1.20.1 / Java 21 dependencies: SH Common Lib **0.4.1**, SH Better UI **1.0.18**, GTCEu **1.4.4**, GTLCore **1.2.3.3-fix4**, GTL Additions **3.6.2Custom**, GuideME **20.1.14**, ae2wtlib **15.3.3**, and KotlinForForge **[4.12, 5.0)**. The Forge manifest makes KubeJS optional. Packs that use its scripts still need the version required by the pack (declared minimum: **2001.6.5-build.14**).
- Back up your saves and custom configuration. Use the build and protocol listed with the release files.

> ⚠️ **GTL-Extend (`gtl_extend`) is deprecated and optional in 4.9.5.**

</details>

<a id="gtsh-en-changes"></a>

## What's New

### 🌟 Star Harvester and Stellar Engineering

- Updated the Deep Space Observatory, stellar training and engineering dossier, with additional audio for the rings, terminal and tech tree.

<details>
<summary>Stellar harvesting, rings, research, and the engineering terminal</summary>

- The Star Harvester brings together stellar harvesting, rings, stellar evolution, and a research terminal. Ring geometry, structure materials, and appearance change with progression. [#74](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/74) · [#75](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/75)
- The engineering terminal and Jade display status and telemetry. The terminal self-test, rings, and research tree have dedicated sound cues.
- ME can supply stellar evolution and the game saves material deduction records. Review fixes improve recovery across restarts and rewinds and preserve full-width parallel counts. [Review fixes](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/0d964394) · [ME supply](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/38eb3cc1)

</details>

### 📚 Universal Knowledge Nexus and Recipe Interface

- Expanded the Universe United archive, employee certification and practical training, and added Guixu engineering and memorial records.

<details>
<summary>Knowledge network, engineering archives, and recipe previews</summary>

- The Universal Knowledge Nexus provides a knowledge network, engineering archives, and a stellar research workspace. Guide compilation adds the UGB resource format. [Universal Knowledge Nexus](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/b260c44b) · [Guide compiler](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/a0bc1bac)
- Full-screen recipe views are available for Project Star Harvester, Stellar Deconstruction, Horizon Matter Decompression, and Primordial Paradigm Simplification.
- JEI recipes adapt to window size and support scrolling and full-screen previews. Cached filtering deduplicates Super Disk Arrays. [Recipe interface](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/9d151955) · [Result deduplication](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/46e527bd)
- Fixed cloud-pattern material returns and lease recovery, standardized EnhancedCore grid balances, and improved wireless-energy data and text in Jade. [Pattern fix](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/aa86806f) · [Jade fix](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/52695930)

</details>

### ⚙️ Guixu and Orbital Forging

<details>
<summary>Kerr Singularity Engine, dual-orbit forging, and stabilization</summary>

- Added the **Guixu Kerr Singularity Engine**. Prograde inner-orbit forging raises the main black hole's spin and can yield an oriented core. Retrograde outer-orbit forging lowers spin and can yield a spacetime laminate. The panel shows expected outputs and the remaining recoverable amount. Finished-product-only mode feeds materials only when the expected output qualifies.
- Added the **Guixu Event Horizon Stabilization Matrix**. While stable, it multiplies parallel processing by **4**, halves recipe time, adds **20** to the output multiplier, and quadruples spacetime fluid use. **Six seconds without supply or a critical structure failure causes the main black hole to detonate, permanently destroying Guixu and directly installed modules.** Restore fluid supply first. Once instability reaches zero, use the Black Hole Collapser to shut down safely.

</details>

##### 🛠️ Guixu Recipe Reference

<details>
<summary>Kerr Singularity Engine and Event Horizon Stabilization Matrix</summary>

| Output | Machine and time | Ingredients |
| --- | --- | --- |
| **Guixu Kerr Singularity Engine ×1** · first build | UIV Assembler · 33,554,432 EU/t · 20 seconds | 8 UIV Field Generators, 16 Dimension Injection Machine Casings, 16 Particle Beam Guidance Pipe Casings, 2 Worldline Divergent Cores |
| **Guixu Kerr Singularity Engine ×1** · expansion | UIV Assembler · 33,554,432 EU/t · 10 seconds | 8 UIV Field Generators, 8 Particle Beam Guidance Pipe Casings, 2 Kerr Oriented Cores, 8 Spacetime Laminates |
| **Guixu Event Horizon Stabilization Matrix ×1** | 3 × 3 crafting table | UIV Field Generators at the corners; UIV Sensors at top and bottom center; Containment Field Generators at middle left and right; a Black Hole Seed in the center |

Build the first engine, then use its Kerr Oriented Cores and Spacetime Laminates for the expansion recipe. Neither assembler recipe consumes fluids.

[First-build recipe](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/assembler/guixu_kerr_singularity_engine.json) · [Expansion recipe](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/assembler/guixu_kerr_singularity_engine_expansion.json) · [Stabilization Matrix recipe](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/2381f5772b8ac1f406366d01052bf8c823758fc2/src/main/resources/data/gt_shanhai/recipes/guixu_event_horizon_matrix.json)

</details>

### 🌌 Kerr Black Holes and Stellar End

<details>
<summary>Close-up detail, grazing angles, accretion, and previews</summary>

- Reworked Kerr gravitational lensing, the accretion disk, distant starfields, and the **Stellar End** sequence. Disk brightness varies with spin, viewing angle, and material feed.
- Reduced close-up blur, aliasing, and flicker. Fine lensing arcs remain visible at grazing angles or with the black hole center off-screen. Accretion trails are more continuous, and high-quality sampling has a VRAM limit. [#66](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/66)
- Mainline reduces ray-tracing overhead in the black-hole-only path. [Performance change](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/aa049b47)
- Switch quality, background, and render mode in the client. Use `/shanhai bh kerr panel` to adjust spin, exposure, and bloom. Administrators can use `/shanhai guixu blackhole_preview` at a formed core to preview orbital forging, instability, and collapse.

</details>

### ✨ White-Hole Mode

<details>
<summary>Permanent unlock, mode switching, radiation, and bursts</summary>

- Sneak-right-click a formed Guixu Horizon Core with a **Guixu Horizon Inversion Matrix**. This consumes one matrix and permanently unlocks white-hole mode. Switch between black-hole and white-hole modes in the render settings. The unlock is saved and synced with the machine.
- White holes have their own radiation, outflow particles, and burst shell. They support in-world rendering and a standalone preview, with HDR bloom and scene occlusion. Mainline reuses nearby white-hole GPU texture sizes to reduce buffer rebuilds. [#73](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/73) · [#67](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/67)

</details>

### 💵 Shop and AE Orders

<details>
<summary>Prerequisites, per-item confirmation, and the shop guide</summary>

- AE orders can supply transaction materials, product prerequisites, and stage prerequisites. The confirmation page lists expected outputs, planned ME inventory consumption, and why any entries were left out. You can submit just the entries that can be crafted.
- The shop guide walks you through searching, adding an item to the cart, and confirming a transaction using separate practice data.

</details>

### 🎎 Items, Guides, and Modpack Fixes

- **Primordial Integrated Ore Processing Module**: Updated the recipe calculation integration for GTL Additions **3.6.2Custom**, fixing a crash in existing worlds when the module started calculating a recipe and could not find `RecipeCalculationHelper`. [#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)
- **Stellar Cloud Pattern Library**: Fixed cloud patterns becoming inaccessible after moving a Stellar Pattern Assembly, and older stored patterns becoming stuck in the library. [#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)

<details>
<summary>New components, the creative tab, recipe icons, and compatibility</summary>

- Added the **Worldline Crystal Core** and **Material Module Mass Production Module-MK1**. All three Fumo/Fomo dolls now appear in the Shanhai creative tab.
- The JEI recipe toolbar now uses six SVG icons. Shanhai GuideME pages register in time for the first resource scan. [#64](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/64)
- Fixed stellar input compatibility for Draconic Collapse. The modpack's flight-equipment keybind fix is supplied as a KubeJS override. [#62](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/62)

</details>

### 🔧 Builds and Issue Reports

- Build-time binary compilation covers multiblock structures, built-in languages, guides and supported recipes. Migrated KubeJS recipes retain their IDs and support live edits.

<details>
<summary>Forge builds, automatic dependency resolution, and issue forms</summary>

- GitHub Actions builds a verified Forge JAR on demand and on branch pushes. Fixed regression-test initialization, LDLib mappings, and line endings in test fixtures. [#63](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/63)
- Supported GT recipes and selected Primordial and Guixu structures are precompiled during the build. Added Rust/JNI packaging, archive validation, and startup stage timing. [Structure and JNI](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/f6413ce9) · [Recipe precompilation](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/e824d67f)
- Added separate forms for bug reports, feature requests, and compatibility reports. [#68](https://github.com/dishanhai/gtl_shanhai-dishanhai/pull/68)

</details>

## 🌟 Aetherophasic Engine

<details>
<summary>Megastructure assembly, phase transition, and Guixu rework</summary>

**Included in 4.9.5.** The current implementation covers the structure preview, dedicated parts, and the Stellar Ignition and Phase Locking recipes. [Mainline commit](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/009a780e)

- **Structure.** An **85 × 91 × 87** multiblock with **80,186** occupied blocks, one controller, and six replaceable hatch positions. JEI shows the structure preview, and the Shanhai Terminal provides a construction entry.
- **Manufacturing.** The **OPV Suprachronal Assembly Line** produces the controller and eight dedicated parts: armored casing, structural rib, energy conduit, optical coupler, armor fastener, aperture, heat vent, and stellar surface. Each recipe uses materials suited to the part's role. OPV and MAX circuits are matched by tag.
- **Operation.** In a formed engine, **Stellar Ignition** converts raw stellar mixture plasma into unstable aetherophase. **Phase Locking** adds starmetal plasma to make stable aetherophase. Guixu can use it to rework Kerr cores into Kerr orbital blanks.

</details>

<a id="gtsh-en-rendering"></a>

## 🙏 Credits

<details>
<summary>Supporters and contributors</summary>

- **Core code** · @dishanhai
- 🎉 **New supporters** · **[爱发电用户_gWsA](https://afdian.com/u/bffd1b7ed7c711eebd345254001e7c00)**, **[璾懚](https://afdian.com/u/40c88640cc2011f1bcb35254001e7c00)**
- 💖 **Supporter roll** · **爱发电用户_CVqE**, **纪念**, **爱发电用户_1e1c5**, **落幕**, **有c**, **爱发电用户_AyGF**, **fkqingshan**, **Chanrian0607**, **爱发电用户_8k3s**
- 🐛 **Bug report credits** · [@yuanmiaomia](https://github.com/yuanmiaomia) ([#70](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/70)) and [@MuYi0552](https://github.com/MuYi0552) ([#72](https://github.com/dishanhai/gtl_shanhai-dishanhai/issues/72)).
- Thanks to everyone who shared reproduction steps, tested changes, or supported GTSH.

[Support dishanhai on Afdian](https://afdian.com/a/dishanhai)

</details>

<a id="gtsh-en-compatibility"></a>

</details>
