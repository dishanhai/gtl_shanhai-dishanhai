# 极低概率彩蛋复验

含剧透。验收版本为 Forge 1.20.1／47.4.16、GTSH 4.9.6.Alpha.1。以基础概率不高于 0.1% 为本次筛选线，并追查由摘星者原生技术分享决定的稀有档位。概率均按默认设置计算。[完整彩蛋名单](eecc-trigger-audit-20261205.md)

## 摘星者全屏预览

开启集团幽默和稀有终端互动。打开摘星者终端的全屏预览，点中实际渲染的恒星，或在总览、诊断及采集页点中实际渲染的星环。点击须通过终端就绪检查。成功回应后有 4 秒共享展示间隔，间隔内即使掷中也不会发放档案。6 档收藏均按本地账号首次发放。

| 玩家可见的档案 | 基础概率 | 单次检定约为 |
| --- | ---: | ---: |
| 来自未来的你 · 虚构档案 | 0.0001% | 1／1,000,000 |
| 群星之间的旅人 · 虚构档案 | 0.001% | 1／100,000 |
| 遗失的工程日志 · 虚构档案 | 0.005% | 1／20,000 |
| 空想技术中心的便签 · 虚构档案 | 0.01% | 1／10,000 |
| 恒星的回信 · 虚构档案 | 0.05% | 1／2,000 |
| 深空问候 · 虚构档案 | 0.1% | 1／1,000 |

稀有档位先投，命中后跳过本次较常见的档位。较常见档的实际选中概率还要乘以前面所有未解锁档位的失败率。共享间隔结束后，最难抽中的档位仍为百万分之一，需要约 69.3 万次有效观察才有一半概率至少命中一次。

[终端规则](../src/main/eastereggs/terminal/rules.json#L272) · [实际点击入口](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt#L1828) · [稀有开关](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/EasterEggClient.kt#L87) · [同池抽选](../src/main/kotlin/com/dishanhai/gt_shanhai/common/easteregg/EasterEggRuntime.kt#L205) · [共享展示间隔](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/CultureClient.kt#L167)

## 服务端文化记录

| 玩家可见的记录 | 概率与实际入口 | 收藏 |
| --- | --- | --- |
| 一份来自明天的辞职申请 | 0.01%。归墟处于黑洞模式，从非工作状态进入处理或发电时，为 32 格内最近的合格玩家结算。从该玩家第 3 次被服务器计入的黑洞运行开始可中 | 《一份来自明天的辞职申请》、成就「今天决定明天的申请」 |
| 待验证的消失 | 0.1%。同一个黑洞运行信号。第 3 次起，若两档均未发现，须先让「辞职申请」的 0.01% 检定落空，此时为 0.09999% | 《去向待核验的工作报告》 |
| 寄不到的收件地址 | 0.1%。潜行使用视界反演矩阵，首次成功把一台已成型的归墟虚境核心解锁为白洞。同一核心切换外观时没有第二次抽取 | 《白洞收件地址的提案》 |
| 后续探索的选择 | 首次最高阶段结算为 0%，同池的「最高阶段工程记录」优先且必出。必出记录已归档后，收到下一次合格的最高阶段结算才有 0.1%。同一设备运行周期内持续维持最高档时，只有第一笔最高档结算发出该信号 | 通知 |

不同基础概率还受服务器倍率设置影响。服务器默认对同一玩家的同类信号有 20 tick 的计入间隔。归墟黑洞次数来自多次实际进入运行状态。

[归墟黑洞事件](../src/main/java/com/dishanhai/gt_shanhai/common/machine/primordial/guixu/GuixuVisionCoreMachine.java#L1625) · [视界反演矩阵](../src/main/java/com/dishanhai/gt_shanhai/common/item/GuixuHorizonInversionMatrixItem.java#L29) · [摘星者阶段结算](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java#L630) · [服务端选池](../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/CultureEvents.kt#L260) · [阶段优先项](../src/main/eastereggs/server/stellar/maximum_stage_review.json)

## 村民与 Fumo 技术分享

服务器默认每 60 秒检查一次合格玩家。玩家须距自己的有效摘星者控制器 8 格以内，尚未领取该世界的技术分享，并有可应用的收益。第一道检定为 5,000／1,000,000（0.5%）。命中后选取控制器 150 格内一个已加载的村民或可识别的 Fumo，再抽奖励档位。下表以有有效来源且奖励可应用为前提。指定来源的概率还要乘以该来源在候选中的份额。

| 原生奖励档位 | 已进入奖励抽选后的概率 | 默认每次合格检查 |
| --- | ---: | ---: |
| 最高档 ASCENSION | 2% | 0.01%，约 1／10,000 |
| 奇点档 SINGULARITY | 0.0999% | 0.0004995%，约 1／200,200 |
| UNIVERSAL | 0.9% | 0.0045% |
| TRANSDIMENSIONAL | 4% | 0.02% |
| HIGH | 10% | 0.05% |

本次把最高档从 1／1,000,000 提高到 20,000／1,000,000，普通档由 600,000 降为 580,001。0.5% 的入口率与其余档位权重沿用原设定。上述 2% 适用于共享的技术分享奖励池。

最高档发放后，村民对应「一声村民的回应」，Fumo 对应「一步登天」。奇点档的 Fumo 记录是「不可解释的知识传递」。定义里的 100% 是对应原生回执到达时的文化记录概率。先领到任何有效档位，就会结束此世界这名玩家的技术分享抽取。

[默认检查配置](../src/main/java/com/dishanhai/gt_shanhai/config/StellarLegacyServerConfig.java#L10) · [原生检查与回执](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacy.java#L69) · [百万权重边界](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarLegacyReward.kt#L6) · [领取一次与存档回归](../src/test/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionTest.java#L513)

## 验收记录

- 25 项定向 JUnit 通过。覆盖终端观察规则、稀有触发条件、服务端选池与权重、技术分享百万分母边界、最高档发放以及存档恢复时的防重复发放。[定向测试日志](../tmp/eecc-rare-audit-20261205/test.log)

- 旧发行候选在隔离客户端通过 6 档实机输入。模拟器只控制观察抽样值，真正点中的是预览里渲染的恒星。覆盖稀有开关关闭、超过阈值和共享间隔拒绝发放。退出后检查账号配置，6 份档案均已写入，重启客户端后逐份回读通过。[实机日志](../tmp/eecc-rare-audit-20261205/rare-live7/client.log) · [重进日志](../tmp/eecc-rare-audit-20261205/rare-live7/rare-resume.log)
- 逐一扫描 100 万个原生奖励池输入。旧发行包的最高档只有 1 个输入，新源码编译产物的最高档恰有 20,000 个，首个命中值为 980,000。[旧概率复现](../tmp/eecc-rare-audit-20261205/ascension-boundary-red.log) · [新概率枚举](../tmp/eecc-rare-audit-20261205/ascension-boundary-green.log)
- 2% 调整后的正式 JAR 打包及 EECC 校验通过，新候选的 55 项定向测试通过，零失败、零跳过。对发行 JAR 再枚举确认最高档占 20,000 个输入。[构建与测试](../tmp/eecc-rare-audit-20261205/ascension-green.log) · [发行 JAR 枚举及指纹](../tmp/eecc-rare-audit-20261205/ascension-release-boundary.log)
- 隔离整合包以归墟与摘星者的服务端文化信号入口提供事件，验证真实服务器选池、回执同步及世界账本写入。黑洞信号第一、第二次未发放「辞职申请」，第三次计入后发放档案及成就。「待验证的消失」和白洞「寄不到的收件地址」均有落盘记录。[黑洞前两次](../tmp/eecc-rare-audit-20261205/rare-live7/rare-resume.log) · [归墟发放及保存日志](../tmp/eecc-rare-audit-20261205/rare-live7/rare-server-finish.log)
- 最高阶段首次结算只发同池必出项。重启后，下一次计入的最高阶段信号成功发放「后续探索的选择」。后续黑洞信号没有重复发放「辞职申请」。两份记录经正常保存后均可在服务端世界账本中读取。[后续最高阶段与防重复日志](../tmp/eecc-rare-audit-20261205/rare-live7/rare-stage-finish.log)
- 极低概率的自然命中仍待观察。归墟设备和摘星者的完整建造及运行周期沿用原有项目待验收项，本次服务端实测从文化回执入口开始。[待验收](../TODO.md#寰宇联合集团动态文化)
