# 归墟纪念档案

Forge 1.20.1，2026-12-02。归墟视界枢核的工程终端和全域知识中枢的《归墟工程》「工程历史 · 原初工业」打开同一阅读器。

新版史馆布局、双天体渲染与当前验收见[归墟纪念档案视觉重构](VISUAL_REDESIGN_20261202.md)。

## SVG 设计稿

- [阅读空间](reading-layouts.svg)呈现封面、宽屏三栏、全屏沉浸和窄窗。
- [章节与证据](archive-chapters.svg)呈现工程概览、历史时间线、参与记录、档案证据、深空星图和工程致谢。
- [状态、材质与操作](interaction-states.svg)呈现四种档案主状态、高对比、低动态、按钮交互、背景分层、终端入口和开场关键帧。
- [早期线框](wireframes.svg)保留原始入口和键盘流程。SVG 里的记录、编号与界面读数均为设计占位。

## 阅读与历史来源

- 宽屏按约 18／32／50 分配目录、空间示意和正文，并限制目录与正文行宽。窄窗通过抽屉访问目录和星图。阅读模式折叠三栏，沉浸模式扩展使用面积。Tab 和 Shift+Tab 遍历控件，方向键在目录和正文记录间操作，Enter 确认，PageUp／PageDown 滚动。Esc 可取消拖动、关闭证据或设置、跳过开场，并返回原界面。章节保存独立滚动位置，封面可恢复当前连接内的上次阅读进度。
- [纪念档案投影](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/GuixuMemorial.kt) 和[文化存档](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/CultureHistory.kt) 沿用原有文化事件持久化。两处入口都读取当前玩家在此存档的归墟分卷。已存在的文化事件准入路径记录引擎与奈亚拉托提普链接、解除链接、白洞启用以及黑洞和湮灭现场观测。附近观测只进入工程时间线和证据，直接操作可以进入参与记录。旧信号保留已保存的首末时刻。
- 时间为主世界游戏刻。概览展示已保存事件数、直接操作数及首末记录。终端有服务端遥测时还显示进入时的枢核运行状态。时间线可按持久化事件类别筛选，并打开证据侧栏。侧栏显示来源、版本、核验依据及可用的收藏回执编号，关闭后恢复正文焦点和位置。
- 已记录的现场位置按维度投影到 X/Z 平面，星图支持缩放、平移、复位和定位原时间线事件。其他维度与高度由明细呈现。环带和测绘网格属于概念示意。
- [读取协议](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/GuixuMemorialNetwork.kt)按连接身份异步读取已落盘的 `gt_shanhai_culture.dat`，通过有上限的分块回复。正常世界保存后，重新读取即可看到新事件。退出时取消过期请求的投递。已开始的 I/O 完成后释放，也可被快速重开的访问复用。读写协议版本为 2，提供档案通道的服务端和客户端需同版。

## 状态与版本

| 状态 | 数据依据 |
| --- | --- |
| 预览 | 通过工程概览主动切换，显示史馆结构和世界观。 |
| 未归档 | 分卷含已保存的操作或观测，暂无可验证的收藏回执。 |
| 已归档 | 已保存的 `white_address` 或 `cross_domain_acknowledgment` 收藏回执、对应发现时间和归墟信号相互吻合。状态只描述此分卷的凭据。 |
| 数据不可用 | 数据文件缺失、读取失败、文件或协议版本不兼容，分别显示原因。 |

加载中、已读空卷和部分读取各有提示。损坏区段之外能够核验的记录继续展示。文化存档外层和 `guixuMemorial` 子记录沿用版本 1，每卷保留最多 12,000 条明细。缺少子记录的旧档可使用已保存的历史信号首末节点。损坏或未知版本的原始子记录在常规存盘时保留。来源缺少可信的时间、编号或世界阶段时，档案刻意保留空白。

## 画面与配乐

正常开场约 1.15 秒，可立即操作或跳过。减少动效和高对比直接显示封面。档案设置沿用共享显示偏好，并提供独立背景、正文字号与画质。星海几何缓存，正文每页最多排版 24 条历史记录，换章、分页、缩放或接收新快照时更新。画质控制背景复杂度，自适应档依据近期帧时调整效果。

[配乐生命周期](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/GuixuMemorialScore.kt) 占用既有背景曲播放时段。资源到位时，一次访问最多开始一次独奏，离开约 500 毫秒淡出，静音立刻取消播放资格和活动的音源。播放器确认 Forge 实际附着音源后才提高音量。晚到的已取消音源停止于声音线程。

接入作者提供的[大提琴原曲](../../../src/main/resources/assets/gt_shanhai/sounds/universe_score/guixu_memorial.ogg)，格式为 44.1 kHz 双声道 Ogg Vorbis，实测时长 28.400 秒。声音事件为 `gt_shanhai:universe_score.guixu_memorial`，原件与入库资源的 SHA-256 均为 `71A01CE30BD075DDB36EE7624B0AED863F3C25437BA8375D4DCF85EA671B5166`。

## 早期版本的验证

- 定向 JUnit 19 项通过，覆盖四个展示状态、三种不可用原因、归档凭据匹配、旧信号迁移、协议转码、10,000 条数据落盘读回与 417 页边界。三语指引检查 9,771 个语言键、40 个 UKN 资源和 93 页 GuideME，0 错误。Forge `releaseJar` 与 `verifyModJar` 通过。
- 发行包 `gt_shanhai-4.9.5.Alpha.4.jar` 与实机安装包的 SHA-256 相同，为 `A36BE2FA120E1F51CCF3DB9F5E6475C4760FE4CA908F4EA94102EB21C2A1A49D`。[构建日志](../../../tmp/guixu-memorial-final-build.log)
- [隔离客户端测试](../../../src/test/kubejs/guixu_memorial_acceptance.js) 通过 UKN 工程历史进入，返回后通过真实成型枢核终端进入。截图中的归档凭据和历史数据来自专用于压力测试的合成夹具。
- Forge 实机在 2560 × 1601 帧缓冲核对 GUI Scale 2 和 4。读入 10,000 条记录后遍历全部 417 页，正文静置时复用同一份布局，历史缓存维持 64 项。返回知识中枢时验证原阅读焦点和锚点，返回枢核时验证原菜单和已选终端。覆盖 Tab、Shift+Tab、方向键、Enter、PageDown、Esc、开场跳过、高对比、减少动效与缺失音轨时的静默。[实机断言](../../../tmp/guixu-memorial-qa/acceptance-results.log)
- 重启同一隔离存档后完成 29 项实机断言，其中连续 20 次从枢核进入并退出 10,000 条记录的分卷，每次退出都释放快照。文化存档和科技树存档的前后 SHA-256 分别一致，枢核成型、引擎链接和白洞解锁状态一致。集成服保存后退出。
- 40 秒连续访问期间取得 24 个 JFR 整合包 GC 后堆样本。窗口首段与末段的中位数分别为 4,808.8 和 4,807.1 MiB，首尾分别为 4,809.3 和 4,806.6 MiB。这段测试的堆占用未呈持续增长。[JFR 样本](../../../tmp/guixu-memorial-qa/soak-heap.csv)

[宽屏](guixu-memorial-wide.png) · [窄窗正文](guixu-memorial-narrow.png) · [窄窗目录](guixu-memorial-drawer.png) · [高对比](guixu-memorial-contrast.png)

## 本轮验收与交付

- Forge `releaseJar`、指定发行包的 `verifyModJar` 及 11 项档案和音频 JUnit 测试通过。档案及文化运行时的隔离定向测试通过 19 项。三个语言资源各有 117 个档案键，项目指引检查 0 错误。发行包 `gt_shanhai-4.9.5.Alpha.4.jar` SHA-256 为 `DD00F29BF2F56654A895802ACAC73CB782EB7EDD90ADFA195E3666A3B924892F`，其中原曲与输入文件逐字节一致。
- 带原曲的 Forge 客户端完成 69 项实际断言。经知识中枢与成型枢核进入，读取 10,000 条已落盘夹具记录、遍历 417 页并复访 20 次。覆盖证据来源焦点恢复、目录键盘导航、星图缩放与复位、续读、阅读模式、沉浸布局、背景与字号设置以及实际全屏切换。文化和恒星演化存档的 SHA-256 在验收前后相同，枢核成型、引擎链接和白洞解锁状态一致。截图中的历史数据和回执来自隔离压力夹具。 [实机断言](verification/acceptance.csv) · [存档校验](verification/save-checksums.csv)
- 两处入口实测原曲附着到实际 Forge 音源。翻章、证据、布局和原生全屏切换均保留同一播放实例。自然结束在附着后 28.515 秒被采样到，随后保持静默。退出淡出实测为 501 毫秒，静音即时取消，解除静音保持当前访问静默。同刻重入仅保留新音源，播放期间压制 Minecraft 背景音乐启动。 [实机音频断言](verification/acceptance.csv)
- [客户端验收脚本](../../../src/test/kubejs/guixu_memorial_acceptance.js) 与[原曲验收函数](../../../src/test/kubejs/guixu_memorial_audio_acceptance.js)用于隔离存档。将原曲验收函数放在前面，与客户端脚本合并成一个 UTF-8 文件后装入 KubeJS，入口仍通过正式 GUI 操作。 [性能记录](../guixu-memorial-performance-20261202.md)

### 实机截图

[宽屏时间线](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/guixu-memorial-wide.png) · [窄窗正文](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/guixu-memorial-narrow.png) · [窄窗目录](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/guixu-memorial-drawer.png) · [高对比](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/guixu-memorial-contrast.png) · [归墟终端入口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/guixu-memorial-terminal.png)

### Forge 离屏渲染图

[封面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-cover.png) · [工程概览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-overview.png) · [历史时间线](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-timeline.png) · [参与记录](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-participation.png) · [档案证据](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-evidence.png) · [工程致谢](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-thanks.png)

[证据侧栏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-evidence-drawer.png) · [深空星图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-space-map.png) · [窄窗](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-narrow.png) · [沉浸布局](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-immersive.png) · [高对比](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-high-contrast.png) · [预览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-preview.png)

开场使用真实阅读器的同一条动画曲线取帧。 [80 毫秒](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-opening-80ms.png) · [320 毫秒](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-opening-320ms.png) · [640 毫秒](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-opening-640ms.png) · [1,090 毫秒](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification/offscreen-opening-1090ms.png)
