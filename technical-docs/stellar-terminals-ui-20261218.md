# 千载星辰与裂陨终端的交互和绘制优化

适用版本为 GTSH 5.0.Alpha.7、Minecraft 1.20.1、Forge 47.4.16。使用 SH-Better-UI 1.0.18 的 UUK、SH-Common-Lib 0.4.1 和独立的 Kotlin for Forge 4.12.0。

## 复验入口

起点为 `master` 的 `530e58c52e101e5da378420845b260cb21d6b97f`，当时工作树已有未提交的千载星辰与裂陨开发内容。以下基线按实际加载的文件区分。截图、测试日志和隔离存档位于本地构建目录，不随源码分发。

| 终端 | 客户端入口与相同条件 | 基线画面 |
| --- | --- | --- |
| 千载星辰 | 从 `MillenniumControllerMachine` 打开 `MillenniumTerminal`，结构 V、待机、简中、2560×1440、GUI Scale 4 | 改动前参考 `build/millennium-1217/candidate9/screenshots/home.png`，同一旧包重跑见 `build/twin18/ms/candidate3/screenshots/home.png` |
| 裂陨 | 从 `AsteriaMachine` 打开 `AsteriaTerminal`，选择采矿管理，已成型、待机、简中、2560×1600、GUI Scale 4 | `build/astfix/qa/candidate03/screenshots/mining.png` |

两台终端对照用旧包的 SHA-256 为 `d55da1afa9c9389c71fce4c257b64b8626d82ee5ea915efe2da1b2caea4e3682`。初始千载星辰参考图另来自 `d8f1d5f953f3b8a85821e1ad97d576aa595f11075438255b7a2ddf75f377da79`。模型和星空会随时间变化，比较界面布局时保持相同页签、语言、缩放和结构等级。

## 操作与实现

- **千载星辰。** `MillenniumWorkspace` 为额定输出、可用算力、本机观测数据增加分色和图标。窄列优先显示文字。研究段条按服务端确认的已研究数量填充，未知时隐藏。段条表达总数，不能由亮起的位置推断研究顺序。
- **读数和升级。** `MillenniumShell` 与 `MillenniumWorkbench` 为窄版两处展开按钮分配独立焦点，恢复 G 读数面板的完整值提示。材料预览在 `MillenniumStageView` 中复用当前阶段的用量，仅在短缺项变化时重排。可视区外的材料不查图集、不绘制、不占用提示。收起并结束过渡后的详情跳过测量与折行。
- **裂陨。** `ConsoleFrame` 把 JEI 入口、当前作业和本地筛选留在列表上方。行内分别显示名称、模式、功率和时长。页码只统计配方。筛选不会发送机器命令。进入输入输出页后，Esc 或返回配方会恢复原来的筛选、行位置与焦点。交付记录使用服务端给出的模式、功率、配方 ID 和时长。未同步与空记录分开显示。
- **输入。** `MiningConsole`、`ConsoleList` 支持小数滚轮、方向键、按可见行数翻页和 Home / End。模型页仍能使用相机操作。Tab 和 Shift+Tab 可查看完整按钮提示。底栏按下和释放时校验同一动作，避免状态改变后触发相反命令。
- **共用实现。** `TerminalScroll` 使用 UUK `VerticalScroll`，由各页保管行号或像素位置。拖动中按 Esc、失焦或内容长度变化时回滚，旧位置越界则限于新范围。两台终端通过 `MillenniumMotion.Touch` 分别遵循悬停和按压动效偏好，减少动态效果时保留静态反馈。涉及 `MillenniumObservation`、`MillenniumTechBoard`、`ConsoleMotion` 等调用处。
- **资源与缓存。** `TerminalIcons` 选择图集时计入裂陨的局部缩放，保留原入口。`TerminalTypography` 在完整文本能放下时复用测宽字形，实际截断仍按宽度处理。`MiningCatalog` 只保留当前菜单这批配方的可翻译组件，目录引用更新时淘汰。活跃作业、回执与机器模式不从缓存推断。

本次终端改动未调整协议、存档、配方或权限。并行开发的机器逻辑和并行研发页保留在工作树中。未引入新世界观设定。

## 文案核对

`assets/gt_shanhai/lang/{zh_cn,zh_tw,en_us}.json` 共涉及四个键。原有两条均不含格式参数。

| 键 | 原简中 | 新简中 |
| --- | --- | --- |
| `gt_shanhai.asteria.ui.key5` | F6 切换 GT 面板，Page Up / Down 翻页。 | F6 切换 GT 面板。拖动滚动条或用 PgUp / PgDn 翻页，Home / End 跳到首尾。 |
| `gt_shanhai.asteria.ui.all_modes` | 新增 | 全部模式 |
| `gt_shanhai.asteria.ui.no_samples` | 新增 | 当前筛选下没有配方样例。 |
| `gt_shanhai.millennium.ui.diagnostics.scroll` | 滚轮或 PgUp / PgDn 翻阅 | 拖动滚动条、滚动滚轮或用 PgUp / PgDn 翻阅 |

## 性能对照

在 JDK 21、同一测试类路径和固定字宽的 Minecraft 测试字体下执行。每种负载预热 6 轮，再取 9 轮中位数。以 `System.nanoTime` 计时，以 `ThreadMXBean` 读取当前线程分配量。以下是同一次多场景运行的结果，原始记录见 `build/twin18/bench-boundaries.log`。

| 每次迭代的工作 | 旧版时间 | 新版时间 | 旧版分配量 | 新版分配量 |
| --- | ---: | ---: | ---: | ---: |
| 32 条配方取 7 条，逐页移动 | 30.55 µs | 1.77 µs | 92,308 B | 1,832 B |
| 32 个标签测宽并排版，列宽 130–177 | 9.51 µs | 3.20 µs | 17,417 B | 8,719 B |
| 同上，列宽 75–122，包含截断 | 20.05 µs | 14.84 µs | 32,325 B | 25,999 B |
| 同上，列宽固定为 150 | 1.92 µs | 2.02 µs | 8,715 B | 8,713 B |

配方每轮 1,200 次，每 200 次用新列表模拟刷新。旧路径按原算法构造每条配方的标识和文本，新路径调用 `MiningCatalog`。逐条比较组件及可见行校验值。文字每轮 1,800 次，分别加载原版与候选 `TerminalTypography`，比较宽度校验值。全部一致。固定宽度这一轮慢了 0.10 µs，未观察到稳定收益。测量范围不含 GPU、模型、图标或原生提示绘制，不能换算为整机帧率。

## 验证记录

- 用隔离构建目录 `build/twin18/out`，Gradle 8.8 离线运行 `releaseJar`、`verifyModJar` 和 `fullTest`，设置 `-PgtStructureBackend=FULL_NATIVE`。校验目标为混淆后的版本包。交付副本在 `build/twin18/verified/gt_shanhai-5.0.Alpha.7.jar`，SHA-256 为 `6ce9ae8c6f78ee983ffbb1c716b725107e6beab582572c5ea821c1eebe0ae6c2`，独立前置在同目录。2,068 个必要类与 14 个 Mixin 配置通过检查。
- JVM 共 4,359 项，4,353 项通过，6 项跳过。按 Millennium、Asteria、Console 和 TerminalTypography 筛出的 569 项全部通过。`ConsoleListTest` 覆盖滚轮累积、翻页、拖动取消、动态长度变化与缓存刷新。`MillenniumMotionTest` 和 `TerminalTypographyTest` 验证动效偏好与排版复用。跳过的项目是 5 个按需启用的轨道终端 GL 测试与 1 个依赖外部优化器 JAR 的测试。
- Rust 两组分别通过 8 项和 11 项，Python 51 项、KubeJS 12 项通过。另行运行 `python -B .github/check_guidance_text.py`，文案检查 0 错误，相关单测 6 项通过。解压并解析交付包的 `text_binary/lang.bin.xz`，核实四个键共 12 个语言值与源文件一致。
- 首次验证时解决了包校验先于产物就绪、并行开发期间增加的类未进入首次编译、隔离存档的旧接口坐标和时钟不匹配，以及测试脚本读取不可访问的 Java 集合实现等问题。修正后使用独立目录重跑。保留真实菜单、控制器、渲染与服务端逻辑，通过 Forge 事件驱动输入。
- 早期截图显示，从配方详情返回时自动提示遮住了焦点行的模式。改为自动返回仅恢复轮廓，Tab 或 Shift+Tab 主动聚焦时才显示键盘提示，按实测宽高定位，鼠标移动后自动收起。
- 从采矿页打开操作指南时，原有物品图标和粗体字曾穿过对话框。绘制弹窗前提交页面绘制批次，再在前景绘制遮罩和对话框，原生提示仍在最上层。对照 `ast/candidate3` 与 `ast/candidate4` 的 `help.png`，左侧留白区的亮字像素从 2,081 降至 0，右侧留白区的金色图标像素从 262 降至 0。实机原图见本地 `build/twin18/compare.html`，含七组版本对照和两组缺陷修正对照。

## 隔离客户端与存档

使用本地离线 Forge 客户端和集成服务端。每次在新目录中启动，从类加载日志确认代码来源，并对比实际加载的模组与交付包的 SHA-256。输入由测试脚本派发，画面通过游戏原生截图取得。

- **千载星辰** 的 `build/twin18/ms/candidate6/capture.json` 记录 19 个来源类、33 张截图和 93 个步骤。覆盖 GUI Scale 2、4、6，GT 读数、结构 IV 和 VI 的预览、供料说明、材料拖动与 Esc、科技树、全屏观测、减少动态效果、关闭重开。窄版识别到独立的 `header:expand` 和 `expand`。停用和恢复主机均收到匹配的服务端回读。使用弹窗修正前的 `c9ef74076d785ae4fc15c4914331b34b01267e3fce9fcf4ea82b279ecf9cd8af`。与交付包逐项比对，只有裂陨的 `ConsoleFrame` 和两个内部类变化，其他 9,648 项字节一致。
- 在同一套字体和排版实现下，用简中、繁中、英文原文分别测量裂陨快捷键末行，10 号字宽度为 323、314、359，均小于 386。测宽不能替代切换语言后的整页检查。
- **裂陨** 的 `build/twin18/ast/candidate4/evidence.json` 记录 16 个来源类和 37 张截图。最终交付包通过全部步骤。先核对完整外壳、缺块和无供电状态，再安装测试接口。行星采束筛选下滚动到 10–16 行，拖动滑块后用 Esc 复位，再进入 `gtceu:miner_module/space_ore_1_122` 详情。返回时首行下标为 9，焦点回到同一条，实时机器模式为 0，无待处理命令。已核查 Shift+Tab、Tab、鼠标接管和减少动态效果。暂停后的本地预览未推进生产，恢复命令收到服务端确认。真实测试批次消耗 671,088,640 EU，运行 320 刻。存档内一条交付记录与 48 份粗金、32 份粗银相符。

## 待验收

- 在繁中和英文界面逐页检查长文本、旁白与第三方字体或资源包组合。当前整套实机流程采用简中。
- 在多人延迟、只读权限、频繁改配方和高对比度组合下复查界面，特别是指针按住时其他玩家切换主机状态的情况。
- 需要整机性能结论时，用固定镜头、材质包、分辨率和光效设置单独采集帧时间与 GPU 数据。此次没有部署至现有实例或专用服务端。
