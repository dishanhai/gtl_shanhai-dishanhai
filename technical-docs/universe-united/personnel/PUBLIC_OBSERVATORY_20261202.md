# 寰宇联合集团公共观星台

从 `/shpersonnel` 或员工服务中心快捷键进入。底部「公共观星」隐藏工作区。按 Esc 或选「返回员工终端」回到原工作区。设置页可调整动效、背景更新、画质、玻璃模糊、对比度、字体及音量。观星台使用现有员工终端的 Forge 入口。

## 设计图

20 张 SVG 使用 `1280 × 720` 统一画布。凭证号码、工程成果与荣誉记录的位置以字段名称示意。集团图案沿用正式徽标轮廓。

| 内容 | SVG |
| --- | --- |
| 环境 | [完整背景](observatory-design/observatory-background.svg) · [场景分层](observatory-design/observatory-scene-layers.svg) · [集团标识](observatory-design/observatory-branding.svg) · [公共观星模式](observatory-design/observatory-view-mode.svg) |
| 基础组件 | [语义色](observatory-design/observatory-color-system.svg) · [玻璃材质](observatory-design/observatory-glass-materials.svg) · [按钮状态](observatory-design/observatory-button-states.svg) · [终端布局](observatory-design/employee-terminal-shell.svg) · [响应式布局](observatory-design/employee-responsive-layout.svg) |
| 入职与档案 | [入职认证](observatory-design/employee-onboarding.svg) · [凭证](observatory-design/employee-credential.svg) · [初始化](observatory-design/employee-initialization.svg) · [员工档案](observatory-design/employee-profile.svg) |
| 员工服务 | [实操培训](observatory-design/employee-training.svg) · [工程履历](observatory-design/employee-engineering-history.svg) · [年度报告](observatory-design/employee-annual-report.svg) · [荣誉殿堂](observatory-design/employee-hall-of-honor.svg) · [文明编年史](observatory-design/employee-civilization-chronicle.svg) · [私人笔记](observatory-design/employee-private-notes.svg) · [终端服务](observatory-design/employee-services.svg) |

## 渲染与交互

| 位置 | 职责 |
| --- | --- |
| `ObservatorySky.java`、`shaders/core/observatory.*` | Forge 注册背景着色器。依次绘制远景星场及星云、行星和月面、全景窗与护栏、近景地台和全息星图仪。 |
| `PersonnelObservatory.kt` | 主终端创建场景，培训中心、年报、荣誉、编年史和私人笔记传递同一实例。统一阻尼视差、页面镜头、礼仪与档案光色、集团铭牌和标语。主终端移除时释放共享采样资源。 |
| `StellarSceneGlass.java`、`ArchiveDesign.kt` | 复用摘星工程的场景颜色纹理与两级降采样。光学层按局部亮度调整扩散与遮罩，支持圆角、焦点轮廓和指针反射。背景采样依据当前 GL 视口，覆盖 Forge 实机和不同尺寸的离屏渲染。 |
| `PersonnelScreen.kt` | 以逻辑视口选侧栏或顶部导航，内容区按需求分栏。提交初始化时显示等待提示与凭证摘要。档案展示已有时间和归属证据的最近工程事件。观星模式复用同一 Screen 隔离输入，退出时恢复焦点。终端服务可搜索、按类别筛选、收藏和查看本机最近访问。最近访问来自可观察到的界面跳转。 |
| `PersonnelCareerScreen.kt`、`GuideNotebookScreen.kt`、`GuidePrivateNotes.kt` | 共享观星台背景。未生成报告显示封面和统计口径。沉浸回顾退出后恢复报告阅读位置。笔记列表与编辑器使用共享玻璃，沿用 UKN 搜索、保存、草稿、删除确认及访问权限。 |
| `CultureDisplayConfig.java`、`UniverseAmbience.kt`、`PersonnelClient.kt` | 本机保存观星台音乐、礼仪音量和服务偏好。常规员工页面共用既有环境循环。首次欢迎及荣誉殿堂沿用各自乐段和交叉淡化。 |

场景参数集中在 `PersonnelObservatory.View` 与同名着色器。低画质、动效关闭和背景动态为零时保留静态构图。动态低、中、高、极致档位的最大场景预算分别为 400,000、720,000、1,296,000 和 2,073,600 像素。中、高、极致背景按 12、24、60 次每秒更新，文本和控件使用当前 GUI 视口独立绘制。场景由 `StellarSceneGlass` 共享给轻质、标准、高密度和礼仪面板。

三语标语位于 `gt_shanhai.personnel.observatory.slogan.*`。观星与页首寄语服从关怀偏好。真实请求、等待、超时和核验继续使用现有网络动作与回执。凭证翻面、签发重播和观星是客户端呈现操作。测试夹具只在旧存档副本上运行。

## 验证

20 张设计图逐份通过 XML 解析、画布检查和 JSVG 2.2.0 渲染。完整 Forge 界面通过 `src/test/kubejs/personnel_terminal_workbench_acceptance.js` 采集。旧版视觉与同夹具历史采样见[员工服务终端工作台](PERSONNEL_TERMINAL_WORKBENCH_20261202.md)。

背景着色器在 RTX 4060 Laptop GPU 的 OpenGL 3.3 离屏目标上预热 16 帧、采样 96 帧。以下计量只覆盖背景 GLSL 绘制。

| 离屏尺寸 | 细节档位 | P50 毫秒 | P95 毫秒 | P99 毫秒 |
| --- | --- | ---: | ---: | ---: |
| 826 × 465 | 低 | 0.084 | 0.371 | 0.731 |
| 1280 × 720 | 高 | 0.262 | 0.909 | 1.706 |
| 2225 × 932 | 极致 | 0.580 | 1.651 | 2.113 |

### 构建与 Forge 验收

Java 21、Gradle 8.8 下运行 `build originalResourcesJar --offline` 通过。JVM 测试共 3,117 项，3,116 通过、1 跳过、0 失败。另有 8 项 Rust 测试、26 套结构及文本与彩蛋二进制打包检查通过。文案检查覆盖 8,848 个语言键、40 个 UKN 资源和 93 篇 GuideME 文档，0 项错误。两个 JAR 都通过 `verifyModJar`、ZIP 完整性、KotlinForForge 嵌入和观星台资源检查。

Forge 47.4.16、Minecraft 1.20.1 和 SH-Better-UI 1.0.18 的隔离旧存档副本从 `/shpersonnel` 进入，87 项断言通过，客户端和集成服务端正常退出。验收涵盖入职六阶段、签发时间幂等、初始化超时和重试、提交后凭证保持完整、培训暂停及跳过、履历查询与详情返回、观星 Esc 恢复、服务收藏和最近访问、报告生成与保存、荣誉与编年史入口、私人笔记编辑保存、资源重载。初始化超时使用独立客户端夹具；签发、初始化、档案观察与年报使用真实集成服务端回执。停机后重新读取档案，确认签发与入职完成已写入，跳过的结构考核保持 `SKIPPED`，并有一份保存的报告。[运行断言](../verification/public-observatory-20261202/forge-assertions.txt) · [停机回读](../verification/public-observatory-20261202/archive-readback.txt)

| Forge 4.9.5.Alpha.4 产物 | SHA-256 |
| --- | --- |
| [发布包](../../../build/delivery/public-observatory-20261202/gt_shanhai-4.9.5.Alpha.4.jar) | `48234dd19857c6132f98a2a9d1efd05467d0e686107f110c4da087492075266f` |
| [保留原始资源版](../../../build/delivery/public-observatory-20261202/gt_shanhai-4.9.5.Alpha.4-original-resources.jar) | `f2a33800c42960d2662d414506849d446fff6dc9e4a781da83d4eeb2db5696e3` |

### 实机画面

42 张 PNG 来自最终发布包。36 张使用实际 `Screen.render` 和离屏 OpenGL 帧缓冲，6 张直接采集签发与入职完成的游戏帧。员工档案覆盖需求中的九组分辨率及 GUI Scale 2–4。凭证正文、等待提示与高对比正文分别以最终画面相邻背景的第 95 百分位亮度估算，局部对比度为 10.69:1、6.18:1 和 15.26:1。[截图尺寸清单](../verification/public-observatory-20261202/screenshots.csv)

| 画面 | 证据 |
| --- | --- |
| 观星台 | [观星模式](../verification/public-observatory-20261202/offscreen-observatory.png) · [低画质完整场景](../verification/public-observatory-20261202/offscreen-observatory-low.png) · [极致画质完整场景](../verification/public-observatory-20261202/offscreen-observatory-max.png) · [资源重载后](../verification/public-observatory-20261202/offscreen-observatory-after-reload.png) |
| 入职六阶段 | [身份](../verification/public-observatory-20261202/offscreen-stage-1-identity.png) · [理念](../verification/public-observatory-20261202/offscreen-stage-2-declaration.png) · [待签发](../verification/public-observatory-20261202/offscreen-stage-3-credential.png) · [已签发](../verification/public-observatory-20261202/workbench-credential-final.png) · [初始化](../verification/public-observatory-20261202/offscreen-stage-4-initialization.png) · [培训入口](../verification/public-observatory-20261202/offscreen-stage-5-training.png) · [入职完成](../verification/public-observatory-20261202/offscreen-stage-6-completed.png) |
| 初始化状态 | [等待真实回执](../verification/public-observatory-20261202/offscreen-initialization-pending.png) · [客户端请求超时](../verification/public-observatory-20261202/offscreen-initialization-timeout.png) |
| 档案与无障碍 | [档案](../verification/public-observatory-20261202/offscreen-profile-standard.png) · [窄窗口](../verification/public-observatory-20261202/offscreen-profile-compact.png) · [超宽屏](../verification/public-observatory-20261202/offscreen-profile-ultrawide.png) · [4K](../verification/public-observatory-20261202/offscreen-profile-3840x2160-scale4.png) · [高对比](../verification/public-observatory-20261202/offscreen-profile-high-contrast.png) |
| 实操与工程 | [实操培训](../verification/public-observatory-20261202/offscreen-training-standard.png) · [工程履历](../verification/public-observatory-20261202/offscreen-engineering-wide.png) · [紧凑详情](../verification/public-observatory-20261202/offscreen-engineering-compact-detail.png) |
| 年报与文化 | [报告空状态](../verification/public-observatory-20261202/offscreen-reports-standard.png) · [已生成报告](../verification/public-observatory-20261202/offscreen-reports-generated.png) · [沉浸回顾](../verification/public-observatory-20261202/offscreen-reports-immersive.png) · [荣誉殿堂](../verification/public-observatory-20261202/offscreen-honors-standard.png) · [文明编年史](../verification/public-observatory-20261202/offscreen-chronicle.png) |
| 笔记与服务 | [笔记列表](../verification/public-observatory-20261202/offscreen-private-notes.png) · [编辑器](../verification/public-observatory-20261202/offscreen-private-note-editor.png) · [服务目录](../verification/public-observatory-20261202/offscreen-services-wide.png) · [诊断](../verification/public-observatory-20261202/offscreen-diagnostics-compact.png) |
| 重构前后 | [员工档案](../verification/public-observatory-20261202/comparison-profile-standard.png) · [初始化](../verification/public-observatory-20261202/comparison-stage-4-initialization.png) · [工程履历](../verification/public-observatory-20261202/comparison-engineering-wide.png) |

### 性能对照

前后使用同机 RTX 4060 Laptop GPU、同一旧世界来源与工程履历入口。离屏对照使用 1600×900、GUI Scale 2、减少动效，预热 12 帧后采样 70 帧。游戏帧时以各运行的 240 帧历史为准。两次为独立运行，存在本机负载和缓存差异。[旧版采样](../verification/personnel-terminal-workbench-20261202/forge-assertions.txt) · [新版采样](../verification/public-observatory-20261202/forge-assertions.txt) · [背景单独采样](../verification/public-observatory-20261202/background-gpu.csv)

| 项目 | 旧版 P50 / P95 / P99 毫秒 | 新版 P50 / P95 / P99 毫秒 |
| --- | ---: | ---: |
| 工程履历游戏帧时 | 8.767 / 13.347 / 18.896 | 8.335 / 8.823 / 9.366 |
| 履历离屏 CPU 提交 | 1.874 / 2.749 / 3.099 | 0.799 / 1.117 / 1.296 |
| 履历离屏 GPU | 1.365 / 5.439 / 6.376 | 0.113 / 3.005 / 3.204 |

进一步的交互动效、独立环境音、笔记新建与独立标题，以及专服和长时间资源采样列在[项目 TODO](../../../TODO.md#公共观星台)。
