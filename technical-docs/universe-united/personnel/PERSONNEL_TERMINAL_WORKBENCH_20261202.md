# 寰宇联合集团员工服务终端工作台

从 `/shpersonnel` 或员工服务中心快捷键进入。适用 Minecraft 1.20.1、Forge 47.4.16、GTSH 4.9.5.Alpha.4 与 SH-Better-UI 1.0.18。上轮的欢迎、服务端接入、员工档案、真实实操、荣誉和报告归档见[员工终端重构](PERSONNEL_TERMINAL_REWORK_20261202.md)、[员工终端续作](PERSONNEL_TERMINAL_FOLLOWUP_20261202.md)及[员工培训与报告续作](PERSONNEL_CAREER_FOLLOWUP_20261202.md)。

## 页面设计

| 页面 | SVG | 主要交互 |
| --- | --- | --- |
| 入职认证 | [阶段轨道与主体](terminal-design/page-1.svg) | 宽屏左侧阶段轨道，窄屏在内容区排列。已记录阶段可回查回执。 |
| 员工档案 | [身份中心](terminal-design/page-2.svg) | 电子凭证、同步与学习状态、称谓编辑及六个归档入口。 |
| 实操培训 | [课程与操作目标](terminal-design/page-3.svg) | 未初始化时浏览目标并返回初始化入口。现场操作、模拟、暂停、恢复、再练沿用课程系统。 |
| 工程履历 | [时间线与详情](terminal-design/page-4.svg) | 按名称、日期、范围、编号或工程引用检索。宽屏并列详情，紧凑窗口在独立详情页返回。 |
| 终端服务 | [分类工作台](terminal-design/page-5.svg) | 系统与诊断、知识与研究、员工服务。诊断摘要可复制，连接与档案可重新核对。 |

| 阶段 | SVG | 凭据与操作 |
| --- | --- | --- |
| 身份接入 | [当前账户与接入来源](terminal-design/stage-1.svg) | 头像使用当前客户端账户。身份服务回执决定核验状态。 |
| 理念确认 | [宣言主题与阅读](terminal-design/stage-2.svg) | 六个摘要可展开，链接到正式 UKN 章节。员工主动确认游戏内入职。 |
| 凭证签发 | [待签发轮廓](terminal-design/stage-3.svg) | 等待期间保留轮廓和操作状态，签发确认后显示编号、头像、印章及历史记录。 |
| 终端初始化 | [服务可用性面板](terminal-design/stage-4.svg) | 员工档案接入以权威回执为准。关联服务显示当前探测结果，可单独查阅诊断。 |
| 实操培训 | [实操入口](terminal-design/stage-5.svg) | 接收服务端档案后选择实际课程，模拟与现场凭据沿用原业务判定。 |
| 入职完成 | [回执和后续入口](terminal-design/stage-6.svg) | 依据已归档的完成状态展示徽记、凭证和四个后续操作。 |

[签发、初始化及完成演出的关键帧](terminal-design/ceremony-keyframes.svg) · [控件状态对照](terminal-design/control-states.svg)。两份 SVG 表示设计时序和控件意图。实际帧、可用性探测和提交回执见验证部分。

## 文件与数据

| 文件 | 改动 |
| --- | --- |
| `client/personnel/PersonnelScreen.kt` | 内容宽度导航、UUK 选中指示器、分栏与模块卡片、每页阅读与键盘焦点、六阶段界面、凭证摘要、工程履历搜索与详情、诊断复制。 |
| `client/personnel/PersonnelEngineering.kt` | 读取已送达员工事件和站点资格，计算时间线、记录类型和来源，复用科技树认证名称。 |
| `client/personnel/PersonnelCareerScreen.kt` | 员工报告与文明编年史的结构认证、科研事件复用相同名称。 |
| `client/personnel/PersonnelClient.kt`、`PersonnelTraining.kt` | 提示音与真实回执绑定，限制并发，实操高亮受显示偏好控制。 |
| `config/CultureDisplayConfig.java` | 员工终端背景动态、模糊、音量与培训高亮偏好。旧配置首次读取时继承原音量，显式调整后保存独立值。 |
| `common/machine/starlifter/ArchiveDesign.kt` | 暴露现有 ArchivePane 行内焦点的捕获与恢复方法。 |
| `lang/{zh_cn,zh_tw,en_us}.json` | 同步维护工程履历、宣言摘要、完成礼、服务分类、诊断与操作标签。 |
| `sounds.json`、`sounds/personnel/{terminal_initialized,onboarding_completed}.ogg` | 初始化与入职完成的原创提示音及三语字幕。用 `gen_personnel_cues.py` 和现有合成器生成单声道 Ogg Vorbis。 |
| `client/personnel/PersonnelEngineeringTest.kt` | 覆盖动态部件认证 ID、员工与迁移证据、站点历史、待写入保护。 |
| `src/test/kubejs/personnel_terminal_workbench_acceptance.js` | 使用复制的旧世界执行阶段交互、采集离屏尺寸与动画检查帧。 |

存档格式、员工 UUID、编号、阶段枚举、首次签发回执、工程认证 ID、科技树进度及网络动作沿用现有协议。历史站点认证标记为站点记录，历史迁移标记为补录，个人活动引用实际事件的归属与凭据。服务器快照缺少时间、来源或凭据时显示相应的未知状态。现场有效性由对应的工程节点核验。复制诊断摘要只包含诊断状态、相关服务、档案格式及本次界面的异常记录。

部件认证原先在员工终端走 `evolution.tech.cert_energy_0` 一类查找，缺键时显示原始 ID。新版使用现有科技树命名规则，以实际阶段与 `engineering.role.*` 配合 `cert.role` 显示名称。综合结构认证及各部件使用已有三语说明。旧键和 ID 可继续参与存档及搜索。新宣言主题是原章节的摘要，原文、原有锚点和归属保持权威。

## 验证

文案检查覆盖 8,756 个语言键、40 份 UKN 资源、93 篇 GuideME 页面，0 错误。验证脚本自测 6 项通过。SVG 均通过 XML 解析和标题检查。另核对三语的 24 个部件名称、12 个认证模板与说明及 18 个宣言目标锚点。两个原创声音已核验为 22,050 Hz 单声道 Ogg Vorbis。

### 构建与回归

- Java 21、Gradle 8.8 下，独立输出目录运行 `build originalResourcesJar --offline` 通过。JVM 共 3,107 项，3,106 项通过、1 项跳过、0 项失败。员工档案、培训、报告和摘星结构认证相关用例 36 项全部通过。另有 8 项 Rust 测试通过、26 套结构通过、文本与彩蛋二进制通过打包检查。
- 默认测试发现阶段遗漏 Kotlin 输出。验证使用临时 Gradle init 脚本补入主、测试 source set 的输出，并冻结 SH-Better-UI 依赖快照、隔离 Gradle 项目缓存和构建输出。打包清单要求 SH-Better-UI 1.0.18。编译时冻结的开发包与 1.0.18 开发包的全部 6,545 个 `.class` 条目逐字节一致。
- 两份 GTSH 发布包分别通过 `verifyModJar`。发布包已核对员工履历类、两份新 Ogg，以及语言、Markdown 和目录 BIN。回环专服在登录握手阶段超时，随后使用真实单人 Forge、集成服务端和旧存档副本运行终端验收。

| 包 | SHA-256 |
| --- | --- |
| [GTSH Forge 4.9.5.Alpha.4](../../../build/delivery/personnel-terminal-20261202/gt_shanhai-4.9.5.Alpha.4.jar) | `087651e5b34764f79f22aaf50099d05439bf729cac0d1547b90ffd9cf599a79f` |
| [保留原始资源版](../../../build/delivery/personnel-terminal-20261202/gt_shanhai-4.9.5.Alpha.4-original-resources.jar) | `b3db5b1638f49cd453673b4803f8417f2369cdee023a63bdbc5a557e011456c2` |
| [同轮 SH-Better-UI Forge 1.0.18](../../../build/delivery/personnel-terminal-20261202/sh_better_ui-forge-1.20.1-1.0.18.jar) | `476084a2b258a45ce9cd0a3daee557115aaf7375bf4fc288c5de2774e44d84ba` |

### Forge 实机与视觉回归

使用最终 Forge JAR 和 SH-Better-UI 1.0.18，从旧摘星者世界副本执行 44 项断言。核对当前游戏账户、旧存档科研及结构等级、宣言返回、签发等待与幂等、实操暂停与继续、档案编号复制、跳过现场练习、工程详情和快速切页、诊断、荣誉殿堂和报告入口。打开员工档案产生了实际实操观察回执。停机后重读 NBT，确认签发时间与完成时间已归档，跳过的结构认证仍为 `SKIPPED`、`trainedAt` 为零。隔离客户端和集成服务端正常退出。[实机断言](../verification/personnel-terminal-workbench-20261202/forge-assertions.txt) · [停机回读](../verification/personnel-terminal-workbench-20261202/archive-readback.txt)。

23 张 PNG 由同一最终候选包生成。离屏图片使用真实 Minecraft `Screen.render` 和 OpenGL 帧缓冲。工程履历宽屏为 1600 × 900、GUI Scale 2，标准窗口为 1280 × 800、GUI Scale 2，紧凑窗口为 960 × 720、GUI Scale 3。

| 页面 | 实机证据 |
| --- | --- |
| 入职认证 | [身份接入](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-1-identity.png) · [理念确认](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-2-declaration.png) · [签发轮廓](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-3-credential.png) · [服务初始化](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-4-initialization.png) · [实操入口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-5-training.png) · [入职完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-6-completed.png) |
| 员工档案 | [员工凭证与档案入口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-profile-standard.png) · [荣誉殿堂](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-honors-standard.png) · [员工报告](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-reports-standard.png) |
| 实操培训 | [培训工作区](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-training-standard.png) |
| 工程履历 | [宽屏分栏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-engineering-wide.png) · [标准窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-engineering-standard.png) · [紧凑窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-engineering-compact.png) · [紧凑详情](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-engineering-compact-detail.png) |
| 终端服务 | [服务工作台](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-services-wide.png) · [诊断](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-diagnostics-compact.png) |

签发和完成各从 1440 × 900 的实际客户端帧中截取三个时点。相邻两帧的像素均有变化。初始化证据记录实际请求前、请求等待和确认后进入下一阶段的界面。

- 签发。[起始](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-credential-early.png) · [中段](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-credential-mid.png) · [完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-credential-final.png)
- 初始化。[可用性检查](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-4-initialization.png) · [等待服务端](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-initialization-pending.png) · [进入实操阶段](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/offscreen-stage-5-training.png)
- 完成。[起始](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-completion-early.png) · [中段](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-completion-mid.png) · [完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-workbench-20261202/workbench-completion-final.png)

### 性能采样

Windows 11、Java 21、Core i9-14900HX 和 GeForce RTX 4060 Laptop GPU。宽屏履历关闭动态背景后预热 12 帧，再单独计量 70 帧实际 UI 提交与 GPU 耗时。游戏帧时来自同一客户端的 240 帧历史，JFR 读取 GC 后 JVM 堆，设备显存由 `nvidia-smi` 每秒采集。

| 采样项 | P50（毫秒） | P95（毫秒） | P99（毫秒） |
| --- | ---: | ---: | ---: |
| 进入世界时的两次帧时读数 | 19.121 | 20.581–20.677 | 99.606–257.420 |
| 工程履历打开后的游戏帧时 | 8.767 | 13.347 | 18.896 |
| 宽屏工程履历离屏 CPU 提交 | 1.874 | 2.749 | 3.099 |
| 宽屏工程履历离屏 GPU | 1.365 | 5.439 | 6.376 |

进入世界的窗口里，GC 后堆为 5,208.8–5,352.4 MiB，设备显存为 4,469–4,939 MiB。工程履历窗口里，GC 后堆为 5,349.1–5,513.1 MiB，七个设备样本的显存为 5,178–5,352 MiB、利用率为 43–62%。游戏前后两个窗口分别处于进世界加载和较稳定的终端使用时段，显存数字覆盖整台设备。用同场景长时间反复开合才能测定增量与资源回收。待验收项见[项目 TODO](../../../TODO.md)。
