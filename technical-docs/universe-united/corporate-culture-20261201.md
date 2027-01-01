# 寰宇联合集团企业文化、隐藏彩蛋与动态叙事

本专案适用于 GTSH 4.9.5.Alpha.4、Forge 1.20.1。文化收藏从全域知识中枢标题栏的集团标识进入。公开资料有集团标语、组织、内部公告、员工行为规范、关怀寄语和文明资料。发现的档案与成就依据当前账号的收藏状态开放，搜索使用同一读取条件。人文宣言沿用知识中枢的公开正文及三语档案。

## 入口与归属

| 位置 | 变更 |
| --- | --- |
| [服务端文化运行时](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/) | Forge 重载编译事件索引，按触发上下文、范围、历史、稀有度和冷却选择事件。文化档案、成就与历史在同一账本提交。 |
| [网络包](../../src/main/java/com/dishanhai/gt_shanhai/common/culture/CultureNetwork.java) | 服务端只同步接收者自己的发现历史及解锁 ID。客户端请求历史使用限频的只读入口。 |
| [客户端文化收藏与通知](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/) | 提供分类、条件筛选、文本搜索和富文本选取。通知限长并按稀有度排队，已发现条目可手动重播。 |
| [客户端显示配置](../../src/main/java/com/dishanhai/gt_shanhai/config/CultureDisplayConfig.java) | 模组配置的集团文化页提供幽默、公告、关怀、隐藏交互、音量、动效、最低稀有度和通知间隔。总人文偏好继续控制可选关怀。 |
| [数据包事件](../../src/main/resources/data/gt_shanhai/culture/events/) 与 [文化目录](../../src/main/resources/assets/gt_shanhai/culture/catalog.json) | 数据包事件保存条件和开放动作。三语客户端目录保存可阅读内容、部门视觉和加载场景。 |
| [摘星终端](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StarLifterTerminalView.java) 与 [全屏工作台](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt) | 两个展示入口使用同一终端人格会话，分别在实际徽标与禁用控件的输入路径接入。终端优先显示操作和诊断提示。 |
| [文化提示音](gen_culture_cues.py) | 原创七组短音，以 Vorbis 保存。动效复用知识中枢的 Dynamic SVG 与资源缓存。 |

## 实际信号与文案边界

- 摘星使用真实捕获、主恒星演化、星环运行、实际采集、储量阈值、故障恢复、晋升和认证回执。科技树资源不足按通过防抖的提交计数，结算走现有科研流程。
- 归墟叙事依据真实运行、有效链路状态、湮灭与反演矩阵的表现形态。白洞是反演后的外显形态。因果会议和历史报告有各自档案来源，设备诊断继续报告实际读数。
- 村民与 Fumo 文化事件读取原有技术分享结算。沿用 150 格条件、实体识别、原有奖励概率和一次性规则。Fumo 最高档的科研数值与解锁数量由原技术分享结果完整呈现。已落盘技术分享在下次登录时可补记能由正式回执唯一确定的文化收藏。补记跳过随机结果和候选冲突。
- 培训先显示真实纠错指引。文化入口使用本地的跳过选择、实际操作反馈和结业回执。终端、手册和练习产生的本地纪念记录按客户端账号保存，作用范围是文化收藏。
- 关怀寄语可以独立关闭。客户端累计活跃输入满一小时后提供一次休息寄语。首次加入提示保存在本地账号偏好。原有工程致谢以权威结果为依据。
- Forge 启动、世界加载、更新公告、终端、科技树、知识中枢以及首次加入各有独立文案池。辅助文本占独立空间，保留加载状态、进度与错误消息，也不延长原有进程。

## 扩展与复测

开发者从 /gtsh_culture list 查询事件，使用 show 查看定义，使用 why 查看可从当前上下文验证的条件，使用 preview 和 preview_rarity 预览，使用 roll 检查概率，使用 history 和 export 收集诊断。预览使用临时展示回执。

服务端数据格式、资源覆盖、Java、Kotlin 与 KubeJS 调用见[文化运行时 API](culture-runtime-api.md)。三语文本遵循[叙事与写作规范](NARRATIVE_STYLE_GUIDE.md)、[世界观与术语](WORLDVIEW_TERMINOLOGY.md)和[人文关怀文案规范](HUMANISTIC_CONTENT_STANDARD.md)。

首批资源包含 462 个服务端事件、14 个部门、41 份公告、50 条手册条款、30 份隐藏档案、51 项隐藏成就及 10 组连续叙事。七个加载场景共 100 条，客户端另收录 50 条关怀寄语、15 组文明资料和 9 条研究旁支。简中、繁中、英文各有 1,938 个文化键。一次性正式收藏使用自己的结算条件，与普通文案的共享冷却彼此独立。

## 验证记录

- 定向 Gradle 测试覆盖 10 个套件、70 项测试，全部通过。全屏工作台与科研终端另外通过 14 项专项回归。核心覆盖非法定义、同优先级权重、防抖、精确数值条件、连续事件、玩家／设备／存档隔离、存档重开、损坏档案、网络编码上限、真实 Forge 资源包覆盖和技术分享回执恢复。
- 资源格式与三语文化引用的 5 项测试通过。项目指引文案检查扫描 8,970 个语言键、40 项 UKN 资源和 93 页 GuideME，报告 0 个错误。检查器的 6 项单元测试通过。
- Forge 重载完整索引 462 个事件。JDK 21 五轮各 100 万次测试中，黄色矮星的 6 个候选跨两个池，索引和选择耗时为 181.1–210.7 ns/次。整机 tick、网络和 GPU 分项另行验收。
- releaseJar 构建通过。核对成品中的 486 个核心文化资源及三份语言文件与源码一致。发行包 SHA-256 为 CA036D8C451BD791B5BE2692905D5901E6E1BBE47D473FFBC1269C7B9C5081EA。
- [Forge 隔离客户端复测](../../src/test/kubejs/corporate_culture_acceptance.js) 验证了实际 UKN 入口、两档 GUI 缩放、已解锁与锁定条目的搜索、防抖、收藏重启回读、管理员预览无奖励和全屏重播返回。32 项断言通过。客户端已保存存档并退出。[实机验收日志](verification/corporate-culture/acceptance.txt)
- 截图对应通知定位修复后的实机样本。最终包额外明确标示管理员预览，并区分返回目录与关闭文化界面。这两处文字调整已重新构建和校验资源。
- 实机混合样本涵盖知识中枢打开、文化收藏和重播。整帧 P50/P95/P99 为 10.14/16.77/68.99 ms。界面 CPU P95 为 3.34 ms，SVG P95 为 1.17 ms，页面布局 6 次采样的最大值为 910.89 ms。样本尚不能区分每个单独场景的 GPU 和首次布局贡献。

### 实机画面

- [公告，GUI Scale 2](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/announcement-scale-2.png) · [公告，GUI Scale 4](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/announcement-scale-4.png)
- [手册，GUI Scale 2](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/handbook-scale-2.png) · [手册，GUI Scale 4](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/handbook-scale-4.png)
- [日常通知，管理员预览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/daily-preview.png) · [Fumo 空想级通知，管理员预览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/fantasy-preview.png)
- [已解锁徽标档案](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/unlocked-archive-scale-4.png) · [档案全屏重播](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/corporate-culture/archive-replay.png)

多人独立连接、设备实际概率流程、高负载采样和部分 UKN 正文组件复用列在[后续验收](../../TODO.md#寰宇联合集团动态文化)。
