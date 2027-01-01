# 寰宇联合集团 · 入职认证终端

入口为 Forge 1.20.1 的 `/shpersonnel` 或员工服务中心快捷键。面向已有记录迁移、新存档首次接入、认证中途返回和已完成认证的员工。两张参考图用于确定分区、阅读顺序和仪式重点，正式徽记采用 GTSH 品牌登记中的图形。

## 实现位置

| 文件 | 职责 |
| --- | --- |
| [PersonnelScreen.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelScreen.kt) | 集团身份与连接栏、连续导航、宽屏和窄屏轨道、固定主操作、履历回查、独立宣言页、凭证、仪式回看及焦点恢复。 |
| [PersonnelClient.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelClient.kt) | 同一连接的认证请求去重、窗口重开时恢复等待状态、隔离旧连接回包、全量快照恢复。 |
| [PersonnelObservatory.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelObservatory.kt)、[ObservatorySky.java](../../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/ObservatorySky.java)、[observatory.fsh](../../../../src/main/resources/assets/gt_shanhai/shaders/core/observatory.fsh) | 同一终端场景随理念、签发、培训和完成平滑调整。保留远星、行星大气和舱体纵深，将阅读区内的结构和星点压低。 |
| [StellarSceneGlass.java](../../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StellarSceneGlass.java) | 沿用 UUK `GlassOptics`、圆角和共享背景采样，给工作区、账户、导航、主要操作、结构和凭证选用不同材质。禁用控件使用低反射材质。Tooltip 沿用全局样式接入。 |
| [UniverseAmbience.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/UniverseAmbience.kt) | 欢迎乐与背景音乐遵循音乐音量。操作提示、仪式及观星环境声继续由已有各自的音量和节流管理。 |
| [CultureClient.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/CultureClient.kt)、[CultureToast.kt](../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/CultureToast.kt) | 员工终端显示身份栏时，待显示的集团通知留在原队列。已出现的通知暂停计时，返回游戏或观星模式后继续。 |
| [三语源文](../../../../src/main/resources/assets/gt_shanhai/lang) | 简中保留需求中的 19 段正式宣言，繁中及英文同步。全文、摘要、预览、称谓与回顾均使用本地化资源，经已有文本 BIN 管线打包。UKN《人文宣言》作为独立文献保留。 |
| [Forge 终端夹具](../../../../src/test/kubejs/personnel_terminal_workbench_acceptance.js)、[集团通知复验夹具](../../../../src/test/kubejs/personnel_toast_safety_acceptance.js) | 用真实客户端和集成服务端推进原业务阶段，检查窄屏、回执、回看和通知，并通过生产 `Screen.render` 绘制到 OpenGL 帧缓冲。 |

## 回执和权限

客户端从既有快照映射轨道、可用操作及签发信息。实操开始后保持在第五阶段，直到服务端归档入职完成。已完成阶段只在存在时间回执时成为可导航的记录。账户使用当前玩家皮肤，编号、签发日期、会话来源和存档身份使用对应的现有字段。在凭证回执到达前，宣言阅读页标为公开预览。

服务端继续校验登记、签发、初始化及实操条件。超时后显示可重新同步或重试的操作。服务端幂等处理可以继续确认已签发凭证，保留原编号及原签发时间。终端的服务可用性来自本地入口或已到达的档案快照。已有协议提供整次初始化回执。需要各服务独立回执的演出仍依赖各模块提供独立确认接口。

UUK 的弹簧、页面过渡与滚动控件负责表现。正文和运行中主操作都有稳定区域。宽屏支持竖向轨道，窄屏控件保留完整旁白与 Tooltip。动画关闭时按相同阶段和回执直接呈现。公共观星模式继续由独立的 `PublicObservatoryPass` 负责。低画质关闭终端动态背景与模糊采样。关闭观星视差也会关闭终端背景的鼠标位移。

## SVG 设计和动画时序

| 区域 | 矢量设计 |
| --- | --- |
| 认证六阶段 | [身份接入](design/stage-1.svg) · [理念确认](design/stage-2.svg) · [凭证签发](design/stage-3.svg) · [终端初始化](design/stage-4.svg) · [实操培训](design/stage-5.svg) · [入职完成](design/stage-6.svg) |
| 详情 | [全文阅读](design/declaration.svg) · [员工凭证](design/credential.svg) |
| 状态 | [窄窗口](design/narrow.svg) · [低画质](design/low-quality.svg) · [重试](design/retry.svg) · [原版通知避让](design/toast-safe-area.svg) |
| 动画 | [关键帧设计](design/motion-keyframes.svg) |

SVG 中的文本、徽记、轨道、图标及材质均为矢量。示意中的槽位表示排版，实际头像和回执来自 Forge 的渲染证据。

## 验证

基线采用现有生产映射包 `86bb26a8f5c02946e713fef39056de466dc8f3ebe3c1598c45d8fc22ba6655cc`，工作区起点为 `2381f577` 加已有修改。使用同一旧世界来源、同一 Forge 47.4.16、SH-Better-UI 1.0.18、简中与指定 GUI Scale，分别复制隔离客户端。基线运行原工作台流程及身份页离屏采样。首轮候选发现 960×720、GUI Scale 3 时长导航占用两行。窄屏已经改用排版短标签，验证结果见离屏与断言记录。

基准由 Forge 的 `TextureTarget` 绘制并取图。每项预热 12 帧，采样 70 帧。CPU 值是 UI 提交时间，GPU 值来自 OpenGL 时间查询。结果不含整包进世界时的资源加载，也不足以衡量长时显存或服务端 Tick 表现。

### 构建和性能

Forge `build`、`verifyModJar` 均通过。JVM 共 3,166 项，3,165 项通过、1 项跳过、零失败。Rust 8 项通过，26 套结构校验通过。文案检查覆盖 9,308 个语言键、106 份 UKN 资源及 93 篇 GuideME 页面，报告 0 个错误。已按实际字节核对生产包的两份观星资源及 `lang.bin`。[Forge 4.9.5.Alpha.4 JAR](../../../../build/onboarding-rebuild/libs/gt_shanhai-4.9.5.Alpha.4.jar)

发行包 SHA-256 为 `8762c0b1ff29c17e9b46e1d8057aa147a7554339107b5c4ebe26cd0ba5a15f57`。

采样设备为 Core i9-14900HX 和 RTX 4060 Laptop GPU，驱动 621.24。身份页分辨率为 1280×800、GUI Scale 2，减少动效开启。

| 身份页采样 | CPU P50 / P95 / P99（ms） | GPU P50 / P95 / P99（ms） |
| --- | ---: | ---: |
| 旧版，同等默认画质 | 2.113 / 3.847 / 14.642 | 2.341 / 5.221 / 16.319 |
| 最终发行包，同等默认画质 | 2.321 / 3.347 / 3.988 | 2.236 / 5.432 / 6.465 |
| 最终发行包，低画质 | 1.403 / 2.080 / 3.086 | 1.222 / 3.426 / 4.089 |

仅英文文案有差异的前一轮包，在同条件下测得默认画质 GPU P95 为 4.138 ms。最终发行包默认画质 GPU P95 比旧版高 0.211 ms。较早候选在相同身份页测得 GPU P99 为 35.538 ms，短样本的尾延迟随运行状态变化。先前完整基线与候选退出时均出现 ModernFix 的 BufferBuilder 提示，日志未提供分配来源。长时资源回收继续留待复测。[原始采样](evidence/performance.json)

### 实际离屏画面

最终发行包的终端流程确认 106 项断言，覆盖旧档接入、六阶段、凭证重复签发保护、初始化超时后重试、实际培训观察、三语窄窗、资源重载及原版成就通知。存档读回保留已签发的时间和入职完成记录，24 项实操中 2 项来自实际观察、22 项由测试员工主动跳过。现场结构认证仍为跳过，`trainedAt` 为零。

终端夹具最后一次关闭认证时回到了下层员工档案，集团通知按规则继续等待。以最终发行包和该已完成存档进行专项复验，6 项全数通过，包括活动通知暂停计时、等待通知保留队列、返回游戏后恢复计时和实际显示。测试实例均已退出。[终端断言](evidence/forge-assertions.txt) · [集团通知专项](evidence/forge-notifications.txt) · [存档读回](evidence/archive-readback.json)

| 验收项 | 实际渲染 |
| --- | --- |
| 认证六阶段 | [身份接入](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-1-identity.png) · [理念确认](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-2-declaration.png) · [凭证签发](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-3-credential.png) · [终端初始化](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-4-initialization.png) · [实操培训](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-5-training.png) · [入职完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-6-completed.png) |
| 阅读和凭证 | [宣言开头](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-declaration-reader.png) · [宣言结尾](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-declaration-end.png) · [英文宣言](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-declaration-en-us.png) · [员工档案与凭证](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-profile-standard.png) |
| 布局和状态 | [旧界面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/baseline-identity.png) · [简中窄窗](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-1-narrow.png) · [英文窄窗](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-6-en-us-narrow.png) · [繁中窄窗](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-stage-6-zh-tw-narrow.png) · [低画质](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-identity-low.png) · [超时和重试](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-initialization-timeout.png) · [等待身份回执](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-identity-pending.png) · [原版成就通知](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-native-toast-safe-area.png) |
| 动画实帧 | [凭证签发预览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/credential-issuance.png) · [接纳仪式预览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/institutional-ceremony.png) · [阶段推进](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-motion-phase-identity-confirmed.png) · [导航](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-motion-navigation-enter.png) · [实操工作区](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence/offscreen-motion-training-focus.png) |

32 张静帧包含基线，另有 2 段动图按实际离屏帧编排播放。超时图由客户端夹具缩短等待触发，服务端档案不受影响。重试随后经真实服务端完成。[文件校验值](evidence/sha256.txt)

## 已知边界

- 认证采用现有 24 项实操证据和课程入口。帮助、设置、观星与休息室仍可实际操作。它们无独立结业回执。新的实操项需要业务证据接入后才可计入。
- 长期回归、工程成果、休息与科技解锁仍由现有文化目录按其真实触发规则负责。此次新增的欢迎和理念文案集中在三语资源，仅由对应阶段、阅读或回顾入口触发。
- 页面切换沿用 UUK 可重定向的入场位移及选中线弹簧。前一页未保留独立的离屏画面用于淡出。资源重载和返回时按稳定 ID 恢复已有焦点与阅读位置。
- 玻璃的清晰度沿用全局高对比、终端模糊比例和画质。终端目前没有独立透明度滑杆。音频沿用已有语义提示。尚缺普通悬停音、每个阶段独立音轨，以及阶段对象逐一跨页移动的演出。
- 离屏实测使用旧世界副本，没有重新采集新世界的首次开屏动画。原版单条成就与集团通知已实测，多条同时堆叠及第三方 HUD 仍待复验。
- 交付范围为 Forge 主模组。NeoForge 子项目当前只面向指南阅读器。专服弱网、旁白、物理高 DPI 和长期设备回收仍列于项目 [TODO](../../../../TODO.md)。
