# 彩蛋名单与触发验收

这里包含剧透。验收基于 Forge 1.20.1／47.4.16 的 GTSH 4.9.6.Alpha.1。本轮从当前工作区构建，配置范围为 71 条启用的 EECC 规则、2 条停用示例、114 号演出的 12 项场内事件、472 条内置服务端文化记录，以及星间休憩场所的 2 条独立彩蛋。

## 验收结果

[极低概率彩蛋复验与实际概率](eecc-rare-audit-20261205.md)

- **发行与资源** 41 项定向 JUnit 全部通过。EECC 编译、BIN 读回、拒绝用例、重混淆 JAR 和发行 JAR 校验通过。指引文案脚本检查 9,588 个语言键、106 份 UKN 和 93 页 GuideME，共 0 项错误。[Gradle 日志](../tmp/eecc-trigger-audit-20261205/release.log) · [EECC 编译器日志](../tmp/eecc-trigger-audit-20261205/baseline.log) · [文案检查](../tmp/eecc-trigger-audit-20261205/guidance.log)
- **实机输入** 隔离客户端通过 26 项不同的断言。覆盖终端徽标悬停、25 次连点解锁、114 次连点播放、Esc 返回、恒星与四星环、手册及收藏回看、观星台铭牌，以及右键猫后同步的服务端记录。首轮关闭自动抽取以验证连点入口。[客户端日志](../tmp/eecc-trigger-audit-20261205/rerun/client.log)
- **重进与重载** 同一隔离世界通过 5 项重进断言，包括收藏回读、自动开场、跳过与服务端记录同步。此轮仅在隔离配置将开场概率设为 100%。登录约 67 秒后进入演出。启动和 `/reload` 均载入 472 条记录，之后保存退出。[重进日志](../tmp/eecc-trigger-audit-20261205/rerun/rejoin.log)
- **仍待实机覆盖** 极低概率分支的自然命中、独立多人服的双人归属及重连，以及其余未标实机的操作和设备回执。[项目后续验收](../TODO.md#寰宇联合集团动态文化)

开发文档里的 `/shstarharvester preview` 只在开发映射环境显式开启 EECC 诊断后注册。正式版可用下表的进档与徽标入口。[注册条件](../src/main/kotlin/com/dishanhai/gt_shanhai/client/culture/StarHarvesterOpening.kt#L40)

## 第 114 号营销事故

| 规则 | 玩家入口 | 基础概率与限制 | 收藏 | 本轮验证 |
| --- | --- | --- | --- | --- |
| 第 114 号营销事故 · `hidden/ready` | 已完成或暂缓入职，进入世界并等待读取就绪。尚未播放过自动开场的世界可参与抽取，成功播放后记入存档 | 10%，客户端可调 | — | 已在发行 JAR 实测 |
| 第 114 号营销事故 · `hidden/emblem` | 连续点击摘星者终端徽标 114 次，单次间隔不超过 4.5 秒 | 100% | — | 已在发行 JAR 实测 |

| 场内事件 | 触发 | 冷却与单场次数 |
| --- | --- | --- |
| 骷髅投诉：节拍可以加倍，工资也请加倍。 | 第 3 或第 13 次点击中央骷髅 | 冷却 12 秒，最多 2 次 |
| 外包员工讨薪：请先结算前排三位的演出费。 | 第 5 次点击中央骷髅，或空闲满 26 秒 | 冷却 18 秒，最多 2 次 |
| 董事长已撤职 · 任期 1.45 秒。 | 董事长体验 1.45 秒到期 | 冷却 6 秒，最多 2 次 |
| 装备虚假宣传：金翅膀是演出道具。 | 悬停在装备区 1.45 秒 | 冷却 12 秒，最多 2 次 |
| 爆率造假：后台确认小数点被挪了三位。 | 连续操作装备或印章 3 次，间隔不超过 460 毫秒，另有每 6.7 秒一次的 23% 检定 | 冷却 16 秒，最多 2 次 |
| 广告紧急撤回 | 按下主按钮后约 2.28 秒，演出紧急撤回 | 最多 1 次 |
| 三只骷髅同时回头：您刚刚在数什么？ | 第 10 或第 20 次点击中央骷髅 | 冷却 10 秒，最多 2 次 |
| 高爆印章脱落 · 背面的胶带也爆出来了。 | 点击高爆印章 | 冷却 15 秒，最多 2 次 |
| 广告奖励已到账 · 仅限本画面。 | 点击福利面板的领取按钮 | 冷却 4 秒，最多 4 次 |
| 广告奖励已回收 · 体验期已经用完。 | 临时奖励到账 1.15 秒后 | 冷却 4 秒，最多 4 次 |
| 董事长体验卡生效 · 立即上任。 | 点击董事长按钮 | 冷却 6 秒，最多 2 次 |
| 神装大爆 | 在主按钮金属圆盘内完成按下与释放 | 最多 1 次 |

## 摘星者终端

徽标与大多数日常反馈依赖集团幽默与隐藏交互，罕见观察使用稀有互动开关，欢迎与休息使用关怀开关。终端通知有公共展示间隔，持续按同一控件时也会应用规则冷却。

| 规则 | 玩家入口 | 基础概率与限制 | 可获得的收藏 | 本轮验证 |
| --- | --- | --- | --- | --- |
| 恒星接触反馈 · `terminal/stellar_touch` | 全屏工作台内在 5 秒内点中恒星 7 次。点星环或切页会中断 | 100%，冷却 600 秒 | — | 已在发行 JAR 实测 |
| 徽标内部档案 · `terminal/internal` | 5 秒内点击终端徽标 5 次 | 100%，冷却 600 秒 | 档案《星环晾晒补充规定》、档案《恒星工程设施与午餐》、档案《黑洞命名整改意见》、档案《关于「理论上能行」的验收说明》、档案《跨宇宙通信使用补充说明》、档案《归墟系列设备使用特别声明》 | 已核对配置与调用 |
| 四星环观察反馈 · `terminal/rings` | 12 秒内选择 4 个不同星环 | 100%，冷却 600 秒 | — | 已在发行 JAR 实测 |
| 设备旁注 · `terminal/remark` | 在全屏工作台的设备模型区停留 3 秒，指针避开控件 | 100%，冷却 300 秒 | — | 已核对配置与调用 |
| 重复点击不可用控件 · `terminal/disabled` | 10 秒内点击不可用控件 9 次 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 连续切页 · `terminal/page` | 10 秒内实际切换页面 9 次 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 旋转视角 · `terminal/orbit` | 10 秒内完成 6 次左键拖动轨道视角 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 锁定控件 · `terminal/locked` | 10 秒内点击锁定的相机或设备控件 5 次 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 储量快捷入口 · `terminal/reserve` | 45 秒内使用进入储量页的供能快捷入口 5 次 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 结构复查 · `terminal/scan` | 45 秒内收到 4 次成功的结构复查回执 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 调校设置 · `terminal/adjust` | 10 秒内完成 7 次设置调节 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 操作被拒 · `terminal/rejected` | 45 秒内收到 3 次真实设备操作拒绝回执，超时回执除外 | 33%，冷却 300 秒 | — | 已核对配置与调用 |
| 连续观察记录 · `terminal/sequence` | 18 秒内按顺序点恒星、点徽标、在设备模型区停留 3 秒 | 100%，冷却 60 秒，上限 1 次 | 档案《观测员的索引》 | 已核对配置与调用 |
| 深空问候 · 虚构档案 · `terminal/deep_space` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.1%，冷却 3600 秒，上限 1 次 | 档案《深空问候 · 虚构档案》 | 已核对配置与调用 |
| 恒星的回信 · 虚构档案 · `terminal/star_reply` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.05%，冷却 3600 秒，上限 1 次 | 档案《恒星的回信 · 虚构档案》 | 已核对配置与调用 |
| 空想技术中心的便签 · 虚构档案 · `terminal/center_note` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.01%，冷却 3600 秒，上限 1 次 | 档案《空想技术中心的便签 · 虚构档案》 | 已核对配置与调用 |
| 遗失的工程日志 · 虚构档案 · `terminal/lost_log` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.005%，冷却 3600 秒，上限 1 次 | 档案《遗失的工程日志 · 虚构档案》 | 已核对配置与调用 |
| 群星之间的旅人 · 虚构档案 · `terminal/traveler` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.001%，冷却 3600 秒，上限 1 次 | 档案《群星之间的旅人 · 虚构档案》 | 已核对配置与调用 |
| 来自未来的你 · 虚构档案 · `terminal/future` | 在全屏预览点中恒星或星环，每次有效观察参与抽取 | 0.0001%，冷却 3600 秒，上限 1 次 | 档案《来自未来的你 · 虚构档案》 | 已核对配置与调用 |
| 初次全屏观察 · `terminal/welcome` | 打开全屏工作台并等待设备状态就绪 | 100%，冷却 60 秒，上限 1 次 | — | 已核对配置与调用 |
| 全屏待机提示 · `terminal/rest` | 全屏工作台无操作 3 分钟 | 100%，冷却 3600 秒 | — | 已核对配置与调用 |
| 徽标第 1 次提示 · `terminal/emblem_hint_1` | 点击终端徽标到第 1 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 3 次提示 · `terminal/emblem_hint_3` | 点击终端徽标到第 3 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 5 次提示 · `terminal/emblem_hint_5` | 点击终端徽标到第 5 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 10 次提示 · `terminal/emblem_hint_10` | 点击终端徽标到第 10 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 15 次提示 · `terminal/emblem_hint_15` | 点击终端徽标到第 15 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 20 次提示 · `terminal/emblem_hint_20` | 点击终端徽标到第 20 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | — | 已核对配置与调用 |
| 徽标第 25 次提示 · `terminal/emblem_hint_25` | 点击终端徽标到第 25 次，每次间隔至少 100 毫秒且不超过 4.5 秒 | 100% | 档案《集团标识访问记录》、成就「从集团标识发现的交互」 | 已在发行 JAR 实测 |
| 第 3 次关闭终端 · `terminal/closure_3` | 连续关闭整个终端第 3 次，相邻关闭间隔不超过 18 秒 | 100% | — | 已核对配置与调用 |
| 第 5 次关闭终端 · `terminal/closure_5` | 连续关闭整个终端第 5 次，相邻关闭间隔不超过 18 秒 | 100% | 成就「归还终端工位」 | 已核对配置与调用 |
| 不可用控件第 20 次试验 · `terminal/restricted_control` | 对同一个不可用控件按下第 20 次，相邻按压间隔至少 180 毫秒且不超过 4.5 秒 | 100% | 档案《对禁用控件的重复检查记录》、成就「控件状态对照实验」 | 已核对配置与调用 |
| 徽标悬停发现 · `terminal/hover_intro` | 在终端徽标上悬停 3 秒，首次解锁观察成就 | 100%，上限 1 次 | 成就「停留片刻的观察者」 | 已在发行 JAR 实测 |
| 徽标悬停提示 · `terminal/hover_hint` | 悬停徽标 3 秒后再次显示普通提示 | 100% | — | 已核对配置与调用 |

## 员工终端、观星台与星间休憩

| 规则 | 玩家入口 | 基础概率与限制 | 收藏 | 本轮验证 |
| --- | --- | --- | --- | --- |
| 员工，集团标识不会因为被反复点击而提高您的工程预算。 · `interaction/observatory_emblem` | 员工终端进入观星台，在 4 秒内点击集团铭牌 5 次 | 100% | — | 已在发行 JAR 实测 |
| 当前无待处理观景任务。请继续享受您的休息时间。 · `interaction/observatory_rest` | 在观星台无操作 90 秒，已启用关怀 | 100% | — | 已核对配置与调用 |
| 观星台广播：星图留在这里。下一位来访者也许想多坐一会儿。 · `interaction/observatory_projector` | 18 秒内切换投影目标 7 次，可点击投影仪切换 | 100% | — | 已核对配置与调用 |
| 徽标已应答。员工服务中心收到了这一串敲门声。 · `interaction/personnel_credential` | 展开员工凭证，在 4 秒内点击凭证徽记 5 次 | 100%，共享冷却 120 秒 | — | 已核对配置与调用 |
| 员工，集团暂未发现您的身份发生量子分裂。 · `interaction/personnel_identity` | 员工终端服务页的身份扫描可用时，4 秒内使用 3 次 | 100%，共享冷却 120 秒 | — | 已核对配置与调用 |
| 空想技术中心已核对权限。档案柜保持沉默。 · `interaction/personnel_restricted` | 归墟项目尚无访问资格时，在集团页面 4 秒内点该项目 2 次 | 100%，共享冷却 120 秒 | — | 已核对配置与调用 |

| 休憩场所彩蛋 | 玩家入口 | 本轮验证 |
| --- | --- | --- |
| 第二杯也确实是水 | 启用集团幽默，在饮品供应站连选两次清水 | 已核对源码与简中文案 |
| 沙发靠垫可以摆歪 | 启用集团幽默，打开员工留言墙阅读舱务备注 | 已核对源码与简中文案 |

两条休憩彩蛋为当前界面内的文字反馈。[休憩界面实现](../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/InterstellarReposeScreen.kt#L327)

## 手册与实训

文化收藏有 50 条公开手册，表内 26 条配置了隐藏回复；余下 4 条规则来自摘星者实训。

| 规则 | 玩家入口 | 基础概率与限制 | 可获得的收藏 | 本轮验证 |
| --- | --- | --- | --- | --- |
| 基础常数的变更 · `narrative/handbook/constants` | 在文化收藏的手册分类打开该条款 | 100% | 档案《常数变更申请表的勘误》 | 已在发行 JAR 实测 |
| 考勤修订 · `narrative/handbook/attendance` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 跨时间线代理 · `narrative/handbook/substitute` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 热餐供应 · `narrative/handbook/kitchen` | 在文化收藏的手册分类打开该条款 | 100% | 档案《午餐热源提案摘录》 | 已核对配置与调用 |
| 物料暂存 · `narrative/handbook/storage` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 实验中的新接触 · `narrative/handbook/encounter` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 创世技术交流 · `narrative/handbook/genesis` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 样本留存 · `narrative/handbook/sampling` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 未通过的复验 · `narrative/handbook/negative` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 处理先到的结论 · `narrative/handbook/causality` | 在文化收藏的手册分类打开该条款 | 100% | 档案《先到文书的归档附录》 | 已核对配置与调用 |
| 自主选择超时工作 · `narrative/handbook/overtime` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 可申请安全保障 · `narrative/handbook/support` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 尊重员工尊严 · `narrative/handbook/dignity` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 离开与交接 · `narrative/handbook/withdrawal` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 劳动认可 · `narrative/handbook/credit` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 修订意见 · `narrative/handbook/amendment` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 会议的暂停 · `narrative/handbook/pause` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 会议时间口径 · `narrative/handbook/clock` | 在文化收藏的手册分类打开该条款 | 100% | 档案《会议参照钟的选择记录》 | 已核对配置与调用 |
| 会议纪要 · `narrative/handbook/minutes` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 外部参会者 · `narrative/handbook/guests` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 工时与参考钟 · `narrative/handbook/duration` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 空间申领 · `narrative/handbook/personal_space` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 供能预算 · `narrative/handbook/rated_power` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 公共资产 · `narrative/handbook/asset` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 开支凭据 · `narrative/handbook/receipts` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 维护清单 · `narrative/handbook/checklist` | 在文化收藏的手册分类打开该条款 | 100% | — | 已核对配置与调用 |
| 保留入职路线 · `narrative/training_skipped` | 初次跳过摘星者实训欢迎流程并进入正式操作 | 100% | 成就「按自己的路线入职」 | 已核对配置与调用 |
| 先看当前练习步骤 · `narrative/training_mistake` | 摘星者实训确实记录一次失败操作 | 100% | — | 已核对配置与调用 |
| 本地实训档案已登记 · `narrative/training_graduated` | 实训档案首次写入结业结果 | 100% | 档案《本地入职实训结业记录》、成就「实训各阶段结业」 | 已核对配置与调用 |
| 返回实训继续核对 · `narrative/training_retry_after_skip` | 跳过欢迎流程后，在摘星者实训中首次记录失败操作 | 100% | 档案《从实训的一次重试继续》、成就「仍可以再试一次」 | 已核对配置与调用 |

## 服务端文化记录

以下 472 条记录分为 9 类、53 个回执目标。每条列出数据中的基础概率、权重和附加门槛。概率在池的优先级和稀有度、玩家记录及冷却满足后生效。表中的 100% 表示该候选被抽选后通过概率门槛。对于动物互动，先靠近目标，再使用主手右键。[服务端选择器](../src/main/kotlin/com/dishanhai/gt_shanhai/common/culture/CultureEvents.kt#L263)

### 摘星者捕获（51）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 人工恒星 · `artificial` | 一颗有制造记录的恒星 · `achievement_events/artificial_first` | 唯一 · 100% · 1 | `reconstructed` == `false`，首次，冷却 150 秒 | 成就「一颗有制造记录的恒星」 |
| 人工恒星 · `artificial` | 重构的现场证据 · `achievement_events/artificial_reconstructed` | 唯一 · 100% · 1 | `reconstructed` == `true`，首次，冷却 150 秒 | 成就「重构的现场证据」 |
| 人工恒星 · `artificial` | 新构型有边界 · `stellar/artificial_boundaries` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 人工恒星 · `artificial` | 原材料与场地 · `stellar/artificial_components` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 人工恒星 · `artificial` | 人造恒星档案 · `stellar/artificial_construction` | 日常 · 10% · 1 | `reconstructed` == `false`，冷却 150 秒 | — |
| 人工恒星 · `artificial` | 恒星重构与工程证据 · `stellar/artificial_rebuild` | 日常 · 10% · 1 | `reconstructed` == `true`，冷却 150 秒 | — |
| 人工恒星 · `artificial` | 为新恒星留例行观测 · `stellar/artificial_room` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 宿舍照明另有配置 · `stellar/blue_giant_brightness` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 色名与量程 · `stellar/blue_giant_color` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 遮光板列入交接 · `stellar/blue_giant_shade` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 快门设置入档 · `stellar/blue_giant_shutter` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 把观测位置写清 · `stellar/blue_giant_viewing` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝巨星 · `blue_giant` | 一张过亮的观测图 · `story/sightline_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 蓝超巨星 · `blue_supergiant` | 申领防眩耗材 · `stellar/blue_supergiant_glare` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝超巨星 · `blue_supergiant` | 高亮度观测交接 · `stellar/blue_supergiant_handoff` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝超巨星 · `blue_supergiant` | 颜色不代表负载 · `stellar/blue_supergiant_nominal` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝超巨星 · `blue_supergiant` | 标记可见的轮廓 · `stellar/blue_supergiant_outline` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 蓝超巨星 · `blue_supergiant` | 共同的比例尺 · `stellar/blue_supergiant_scale` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 暗处的观测 · `stellar/red_dwarf_camera` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 给长观测留换班 · `stellar/red_dwarf_care` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 长寿观测对象 · `stellar/red_dwarf_lifespan` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 长周期预算 · `stellar/red_dwarf_priorities` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 低照度工位 · `stellar/red_dwarf_weather` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红矮星 · `red_dwarf` | 观测表上的天气栏 · `story/weather_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 红超巨星 · `red_supergiant` | 扩大绘图区 · `stellar/red_supergiant_boundary` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红超巨星 · `red_supergiant` | 大幅档案 · `stellar/red_supergiant_directory` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红超巨星 · `red_supergiant` | 观测距离核对 · `stellar/red_supergiant_distance` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红超巨星 · `red_supergiant` | 边缘测量复核 · `stellar/red_supergiant_margin` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 红超巨星 · `red_supergiant` | 检查仓储示意图 · `stellar/red_supergiant_storage` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 超大质量恒星 · `supermassive` | 保留测量范围 · `stellar/supermassive_copy` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 超大质量恒星 · `supermassive` | 重画观测区域 · `stellar/supermassive_map` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 超大质量恒星 · `supermassive` | 给重物留参照 · `stellar/supermassive_reference` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 超大质量恒星 · `supermassive` | 大质量对象使用工程单位 · `stellar/supermassive_units` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 超大质量恒星 · `supermassive` | 设备与天体分别命名 · `stellar/supermassive_words` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 寰宇源星 · `universal_source` | 宇宙源进入目录 · `achievement_events/source_capture` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「宇宙源进入目录」 |
| 寰宇源星 · `universal_source` | 先给边界定口径 · `stellar/universal_source_boundary` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 寰宇源星 · `universal_source` | 交叉复核正本 · `stellar/universal_source_duplicate` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 寰宇源星 · `universal_source` | 按可复验程度署名 · `stellar/universal_source_model` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 寰宇源星 · `universal_source` | 宇宙源观测 · `stellar/universal_source_observation` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 寰宇源星 · `universal_source` | 给一个词留出处 · `stellar/universal_source_term` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 白色主序星 · `white_main_sequence` | 颜色有观测条件 · `stellar/white_main_sequence_color` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 白色主序星 · `white_main_sequence` | 保留原始色卡 · `stellar/white_main_sequence_display` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 白色主序星 · `white_main_sequence` | 观测滤镜 · `stellar/white_main_sequence_filter` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 白色主序星 · `white_main_sequence` | 白纸并非校准板 · `stellar/white_main_sequence_paper` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 白色主序星 · `white_main_sequence` | 按现场时标归档 · `stellar/white_main_sequence_timing` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黄矮星 · `yellow_dwarf` | 不就是一颗太阳吗 · `achievement_events/yellow_capture` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「不就是一颗太阳吗」 |
| 黄矮星 · `yellow_dwarf` | 现场目录与公共资产 · `stellar/yellow_dwarf_asset` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黄矮星 · `yellow_dwarf` | 一张画有太阳的纸 · `stellar/yellow_dwarf_paper` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黄矮星 · `yellow_dwarf` | 黄色参考目标 · `stellar/yellow_dwarf_reference` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黄矮星 · `yellow_dwarf` | 共同观测日报 · `stellar/yellow_dwarf_shared` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黄矮星 · `yellow_dwarf` | 谁的日晷走得快 · `stellar/yellow_dwarf_sundial` | 日常 · 10% · 1 | 冷却 150 秒 | — |

### 摘星者设备（115）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 达成最大并行 · `maximum_parallel` | 并行达到设计上限 · `achievement_events/parallel_peak` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「并行达到设计上限」 |
| 达成最大并行 · `maximum_parallel` | 峰值保留工况依据 · `stellar/maximum_parallel_history` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最大并行 · `maximum_parallel` | 结算达到设计并行上限 · `stellar/maximum_parallel_limit` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最大并行 · `maximum_parallel` | 下一批另算 · `stellar/maximum_parallel_queue` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最大并行 · `maximum_parallel` | 并行指标的对象 · `stellar/maximum_parallel_roles` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最大并行 · `maximum_parallel` | 并行报告用合计页 · `stellar/maximum_parallel_space` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最大并行 · `maximum_parallel` | 为峰值找一处记录 · `story/ring_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 给完成最高阶段的联合者 · `care_events/highest_care` | 唯一 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 工牌使用期限 · `stellar/maximum_stage_badge` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 最高阶段的来路 · `stellar/maximum_stage_history` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 把工作交给能读懂的人 · `stellar/maximum_stage_operator` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 后续探索的选择 · `stellar/maximum_stage_options` | 稀有 · 0.1% · 1 | 冷却 150 秒 | — |
| 达成最高运行阶段 · `maximum_stage` | 最高阶段工程记录 · `stellar/maximum_stage_review` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 档案《摘星工程的最高阶段》、成就「摘星工程最高阶段」 |
| 设备过载 · `overload` | 告警区域保留给现场诊断 · `department_events/safety_alarm` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 复盘从能核查的信号开始 · `department_events/safety_evidence` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 支援需要明确适用对象 · `department_events/safety_no_bypass` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 先查设备提示再协调下游 · `department_events/safety_output` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 控制器与输出端需要对照 · `department_events/safety_port` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 接收端测量交接 · `department_events/safety_queues` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 以实测范围协调支援 · `department_events/safety_skip_labor` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 复核装置处于何种状态 · `department_events/safety_stop` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 单独定位输出瓶颈 · `stellar/overload_bottleneck` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 核对接收端余量 · `stellar/overload_inventory` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 检查输出通路 · `stellar/overload_output` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 记录受阻时读数 · `stellar/overload_readings` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 暂缓追加负载 · `stellar/overload_repairs` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 设备过载 · `overload` | 空白的结算栏 · `story/receipt_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 重新捕获 · `recaptured` | 本次补给确实到场 · `achievement_events/restocked` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「本次补给确实到场」 |
| 重新捕获 · `recaptured` | 恒星补给回执 · `stellar/recaptured_delivery` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 重新捕获 · `recaptured` | 一次补给一条记录 · `stellar/recaptured_index` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 重新捕获 · `recaptured` | 补给后的运行边界 · `stellar/recaptured_margin` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 重新捕获 · `recaptured` | 物料交接时点 · `stellar/recaptured_material` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 重新捕获 · `recaptured` | 可签收的补给 · `stellar/recaptured_supplier` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 恢复记录可以留到交接 · `care_events/recovery_care` | 日常 · 10% · 1 | 冷却 3600 秒 | — |
| 恢复运行 · `recovered` | 异常后成功结算 · `stellar/recovered_batch` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 按核对范围恢复 · `stellar/recovered_observation` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 修订工程记录 · `stellar/recovered_plan` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 留下交接观察项 · `stellar/recovered_port` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 按顺序保留回执 · `stellar/recovered_sequence` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 恢复运行 · `recovered` | 错误之后的下一份回执 · `story/receipt_2` | 唯一 · 100% · 1 | 已触发 `story/receipt_1`，首次，冷却 150 秒 | — |
| 储量耗尽 · `reserve_depleted` | 复核补给途径 · `stellar/reserve_depleted_inventory` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 储量耗尽 · `reserve_depleted` | 检查恒星储量 · `stellar/reserve_depleted_ledger` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 储量耗尽 · `reserve_depleted` | 保留最后一组读数 · `stellar/reserve_depleted_numbers` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 储量耗尽 · `reserve_depleted` | 暂停安排后续作业 · `stellar/reserve_depleted_time` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 储量耗尽 · `reserve_depleted` | 储量账目见底 · `stellar/reserve_depleted_units` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 储量越过阈值 · `reserve_threshold` | 储量刻度的中点 · `achievement_events/reserve_half` | 唯一 · 100% · 1 | `threshold` == `50`，首次，冷却 150 秒 | 档案《星光储量刻度的沿革》、成就「储量刻度的中点」 |
| 储量越过阈值 · `reserve_threshold` | 最后十分之一刻度 · `achievement_events/reserve_tenth` | 唯一 · 100% · 1 | `threshold` == `10`，首次，冷却 150 秒 | 档案《星光储量刻度的沿革》、成就「最后十分之一刻度」 |
| 星环启动 · `ring_started` | 按环交接认证证据 · `department_events/ring_coverage` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 给下一班的值守时间 · `department_events/ring_cutover` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 后勤提供普通热餐 · `department_events/ring_food_off` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 给终端一张现场图 · `department_events/ring_help_text` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 研究说效率，财务问单位 · `department_events/ring_invoice_budget` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 给图与现场用同一个名字 · `department_events/ring_naming` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 工程部请研究人员交接相位 · `department_events/ring_shift_lab` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 安全和工程用同一张工位图 · `department_events/ring_staff_inspection` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 围绕恒星的时钟 · `stellar/ring_started_clock` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 把星环标识记在读数旁 · `stellar/ring_started_copy` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 环与设施索引 · `stellar/ring_started_dims` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 环形设施的正确用途 · `stellar/ring_started_rail` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 星环自检位置 · `stellar/ring_started_sign` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环启动 · `ring_started` | 一颗土豆的提案 · `story/potato_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 功能星环部件升级 · `achievement_events/ring_component` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「功能星环部件升级」 |
| 星环升级 · `ring_upgraded` | 结构更新两张图 · `department_events/upgrade_blueprint` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 螺丝的规格保持可查 · `department_events/upgrade_fasteners` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 对上新旧采购批号 · `department_events/upgrade_lot` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 审核升级后的责任范围 · `department_events/upgrade_release` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 请认证复核变化部分 · `department_events/upgrade_review` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 维护能力也需交接 · `department_events/upgrade_staff` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 升级后再核对退路 · `department_events/upgrade_supervisor` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 把新构型带到终端 · `department_events/upgrade_terminal` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 区分可运行与已测量 · `stellar/ring_upgraded_design` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 配套维护记录更新 · `stellar/ring_upgraded_maintenance` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 星环升级记录 · `stellar/ring_upgraded_receipt` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 保留升级范围 · `stellar/ring_upgraded_scope` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 星环升级 · `ring_upgraded` | 核对新版工序 · `stellar/ring_upgraded_training` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 产出分类 · `stellar/settled_catalog` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 成功批次交接 · `stellar/settled_handoff` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 批次回执 · `stellar/settled_receipt` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 每批均有口径 · `stellar/settled_scale` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 批次证据独立归档 · `stellar/settled_variant` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 完成结算 · `settled` | 一顿有回执的午餐 · `story/potato_3` | 唯一 · 100% · 1 | 已触发 `story/potato_2`，首次，冷却 150 秒 | 档案《一颗土豆引发的联合评审》、成就「普通食堂，可靠热餐」 |
| 完成结算 · `settled` | 地面条件和天体一并存档 · `story/weather_3` | 唯一 · 100% · 1 | 已触发 `story/weather_2`，首次，冷却 150 秒 | 档案《恒星观测报告里的天气栏》、成就「地表天气仍要记录」 |
| 阶段晋升 · `stage_promoted` | 推进到高阶阶段 · `achievement_events/eighth_phase` | 唯一 · 100% · 1 | `stage` >= `8`，首次，冷却 150 秒 | 成就「推进到高阶阶段」 |
| 阶段晋升 · `stage_promoted` | 第一份阶段推进回执 · `achievement_events/first_promotion` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「第一份阶段推进回执」 |
| 阶段晋升 · `stage_promoted` | 持续推进的中段 · `achievement_events/fourth_phase` | 唯一 · 100% · 1 | `stage` >= `4`，首次，冷却 150 秒 | 成就「持续推进的中段」 |
| 阶段晋升 · `stage_promoted` | 过早的认证模板 · `story/zero_2` | 唯一 · 100% · 1 | 已触发 `story/zero_1`，首次，冷却 150 秒 | — |
| 首次有效结算 · `started` | 交接第一组读数 · `stellar/started_clock` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 首次有效结算 · `started` | 运行的第一项记录 · `stellar/started_list` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 首次有效结算 · `started` | 为交班留页 · `stellar/started_notes` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 首次有效结算 · `started` | 开始运行记录 · `stellar/started_signoff` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 首次有效结算 · `started` | 运行工位 · `stellar/started_toolkit` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 在热寂之前停机 · `achievement_events/heat_death_stop` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「在热寂之前停机」 |
| 停机 · `stopped` | 现在可以按自己的安排休息 · `care_events/rest_handoff` | 日常 · 10% · 1 | 冷却 3600 秒 | — |
| 停机 · `stopped` | 本次运行可以在这里结束 · `care_events/rest_record` | 日常 · 10% · 1 | 冷却 3600 秒 | — |
| 停机 · `stopped` | 给暂停留一个位置 · `care_events/rest_site` | 日常 · 10% · 1 | 冷却 3600 秒 | — |
| 停机 · `stopped` | 归还工位钥匙的办法 · `department_events/hr_keys` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 交接顺利后仍可用餐 · `department_events/hr_meal` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 整理离开前的私人笔记 · `department_events/hr_notes` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 认可现场各自的劳动 · `department_events/hr_recognition` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 回到现场之前 · `department_events/hr_reentry` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 设备停止后的休息选择 · `department_events/hr_rest` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 可持续的值守计划 · `department_events/hr_routine` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 停机后按现场安排交班 · `department_events/hr_shift` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 热寂之前的停机记录 · `stellar/stopped_clock` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 复核下次启动条件 · `stellar/stopped_controls` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 停机交接 · `stellar/stopped_handoff` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 停机证据保存 · `stellar/stopped_record` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 空出的观测工位 · `stellar/stopped_station` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 停机 · `stopped` | 停机可用于演练记录 · `story/continuity_2` | 唯一 · 100% · 1 | 已触发 `story/continuity_1`，首次，冷却 150 秒 | — |
| 停机 · `stopped` | 一次可交接的运行 · `story/ring_3` | 唯一 · 100% · 1 | 已触发 `story/ring_2`，首次，冷却 150 秒 | 档案《一班运行的工程证据》、成就「有始有终的星环班次」 |
| 结构未成形 · `unformed` | 先检查结构 · `stellar/unformed_beams` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 结构未成形 · `unformed` | 核对部件规格 · `stellar/unformed_material` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 结构未成形 · `unformed` | 结构坐标原点 · `stellar/unformed_origin` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 结构未成形 · `unformed` | 预览中的外框 · `stellar/unformed_outline` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 结构未成形 · `unformed` | 按分区巡检 · `stellar/unformed_sections` | 日常 · 10% · 1 | 冷却 150 秒 | — |

### 摘星者科研（110）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 实证试验结算 · `experiment_completed` | 现场复查能耗 · `achievement_events/proof_energy` | 唯一 · 100% · 1 | `protocol` == `energy`，首次，冷却 150 秒 | 成就「现场复查能耗」 |
| 实证试验结算 · `experiment_completed` | 现场复查并行 · `achievement_events/proof_parallel` | 唯一 · 100% · 1 | `protocol` == `parallel`，首次，冷却 150 秒 | 成就「现场复查并行」 |
| 实证试验结算 · `experiment_completed` | 现场复查稳定性 · `achievement_events/proof_stability` | 唯一 · 100% · 1 | `protocol` == `stability`，首次，冷却 150 秒 | 成就「现场复查稳定性」 |
| 实证试验结算 · `experiment_completed` | 现场复查吞吐 · `achievement_events/proof_throughput` | 唯一 · 100% · 1 | `protocol` == `throughput`，首次，冷却 150 秒 | 成就「现场复查吞吐」 |
| 实证试验结算 · `experiment_completed` | 记录实际使用的终端版本 · `department_events/experiment_api` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 分享从复核和同意出发 · `department_events/experiment_community` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 对照试验适用的许可 · `department_events/experiment_consent` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 科研回执与经费回执并列 · `department_events/experiment_invoices` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 让安全监察复查停止条件 · `department_events/experiment_limits` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给误差栏多留一点宽度 · `department_events/experiment_paper` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 请重工确认可重建条件 · `department_events/experiment_reproduction` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 安排下一组样本交接 · `department_events/experiment_sample` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 能耗观测的单位 · `research/energy_basis` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 为后续供能保留余量 · `research/energy_budget` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 为参考读数另留栏位 · `research/energy_columns` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 避免混用设备读数 · `research/energy_device` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 待机与负载区间分别统计 · `research/energy_idle` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 仪表的读数来源 · `research/energy_meter` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 能耗和储量分别入档 · `research/energy_reserve` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给控能建议留复验入口 · `research/energy_review` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 标出供能观测位置 · `research/energy_supply` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 注明能源交接时刻 · `research/energy_switch` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 运行区间的差异 · `research/energy_variation` | 日常 · 10% · 1 | `protocol` == `energy`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 并行实验的对照 · `research/parallel_control` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 分开候选与实际值 · `research/parallel_delta` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 并行受输出条件约束 · `research/parallel_endpoints` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 解释位于数据之后 · `research/parallel_explain` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给未覆盖的负载留栏 · `research/parallel_fault` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 并行实验交接 · `research/parallel_handoff` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 跨轮次并行数据对照 · `research/parallel_previous` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 归档并行实验的操作时段 · `research/parallel_report` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 面向下一位复验者 · `research/parallel_reproduce` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 保存并行实验的容差 · `research/parallel_tolerance` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 并行数保留测量时点 · `research/parallel_units` | 日常 · 10% · 1 | `protocol` == `parallel`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 置信范围写入报告 · `research/stability_check` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 共用基准才能复查 · `research/stability_compare` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 记录部件与观测值 · `research/stability_equipment` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 为非典型读数保留复核项 · `research/stability_fault` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 稳定一词附适用时段 · `research/stability_labels` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 保留波动经过 · `research/stability_readings` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给独立复验留一段说明 · `research/stability_replication` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 稳定性记录的边界 · `research/stability_scope` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 为换班提供参照 · `research/stability_shift` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 停止条件与结果一起留存 · `research/stability_stop` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 标记可重复工况 · `research/stability_variants` | 日常 · 10% · 1 | `protocol` == `stability`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 说明吞吐数据覆盖哪些批次 · `research/throughput_bounds` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 注明产出统计范围 · `research/throughput_counts` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给后续工序留材料清单 · `research/throughput_handoff` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 批次排序的原始记录 · `research/throughput_marshalling` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 吞吐量采用实际结算 · `research/throughput_out` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 保存输出端条件 · `research/throughput_port` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 给测量精度留空间 · `research/throughput_precision` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 保留吞吐复验样本 · `research/throughput_replay` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 保留尚未交付的物料记录 · `research/throughput_residual` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 物料从哪一个端口进入 · `research/throughput_route` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 用同口径比较吞吐 · `research/throughput_time` | 日常 · 10% · 1 | `protocol` == `throughput`，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 可以测量的绕行 · `story/boundary_2` | 唯一 · 100% · 1 | 已触发 `story/boundary_1`，`protocol` == `parallel`，首次，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 一项可以继续共享的成果 · `story/exchange_3` | 唯一 · 100% · 1 | 已触发 `story/exchange_2`，首次，冷却 150 秒 | 档案《绿宝石交易范例与共享记录》、成就「需要双方核对的交流」 |
| 实证试验结算 · `experiment_completed` | 失而复得的结算次序 · `story/receipt_3` | 唯一 · 100% · 1 | 已触发 `story/receipt_2`，`protocol` == `throughput`，首次，冷却 150 秒 | 档案《恢复后的结算记录》、成就「用回执找回次序」 |
| 实证试验结算 · `experiment_completed` | 峰值与稳定性分别测量 · `story/ring_2` | 唯一 · 100% · 1 | 已触发 `story/ring_1`，`protocol` == `stability`，首次，冷却 150 秒 | — |
| 实证试验结算 · `experiment_completed` | 天气记录有自己的用处 · `story/weather_2` | 唯一 · 100% · 1 | 已触发 `story/weather_1`，`protocol` == `energy`，首次，冷却 150 秒 | — |
| 科研点不足 · `insufficient` | 资源复查 · `research/insufficient_1` | 唯一 · 100% · 1 | 有效次数 == 1，首次，冷却 150 秒 | — |
| 科研点不足 · `insufficient` | 保留提交条件 · `research/insufficient_10` | 唯一 · 100% · 1 | 有效次数 == 10，首次，冷却 150 秒 | — |
| 科研点不足 · `insufficient` | 对照记录初审 · `research/insufficient_15` | 唯一 · 100% · 1 | 有效次数 == 15，首次，冷却 150 秒 | — |
| 科研点不足 · `insufficient` | 重复性对照实验 · `research/insufficient_20` | 唯一 · 100% · 1 | 有效次数 == 20，首次，冷却 150 秒 | 档案《反向科研对照记录》、成就「反向科研」 |
| 科研点不足 · `insufficient` | 第三次提交记录 · `research/insufficient_3` | 唯一 · 100% · 1 | 有效次数 == 3，首次，冷却 150 秒 | — |
| 科研点不足 · `insufficient` | 可检验的研究提问 · `research/insufficient_5` | 唯一 · 100% · 1 | 有效次数 == 5，首次，冷却 150 秒 | — |
| 投入科研点 · `invested` | 财务部的常设议题 · `achievement_events/research_investor` | 唯一 · 100% · 1 | 有效次数 >= 25，首次，冷却 150 秒 | 成就「财务部的常设议题」 |
| 投入科研点 · `invested` | 花费与原始测量独立保存 · `department_events/finance_check` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 预算标明项目范围 · `department_events/finance_coverage` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 在用资产有自己的约束 · `department_events/finance_law` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 劳动交接也有预算用途 · `department_events/finance_people` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 经费单附申请人能复查的说明 · `department_events/finance_process` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 对照村民报价示例 · `department_events/finance_quote` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 退库需要签收凭据 · `department_events/finance_return` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 扩展核算位数 · `department_events/finance_scale` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 预估与实际并列 · `research/invested_compare` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 跨项目成本有依据 · `research/invested_cross` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 预算修订的凭据 · `research/invested_irregular` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 给资源支出写用途 · `research/invested_labels` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 科研与账目共享回执 · `research/invested_observation` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 投入仅覆盖本阶段 · `research/invested_range` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 科研资金与现场记录 · `research/invested_receipts` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 把未知成本标出来 · `research/invested_risk` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 费用汇总的来源 · `research/invested_summary` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 先写清计量单位 · `research/invested_unit` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 投入科研点 · `invested` | 按双方可核对的方式记账 · `story/exchange_2` | 唯一 · 100% · 1 | 已触发 `story/exchange_1`，首次，冷却 150 秒 | — |
| 投入科研点 · `invested` | 无数世界线中的回声 · `worldview/worldline_echoes` | 唯一 · 100% · 1 | 首次，在收藏中回看 | 档案《无数世界线中的回声》 |
| 并行研究队列 · `parallel_queue` | 把等待的分支标上 · `research/queue_branches` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 先核对当前项 · `research/queue_check` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 研究并行一词的用途 · `research/queue_context` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 平行宇宙同事可稍候 · `research/queue_delegate` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 给等待任务标对象 · `research/queue_desk` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 安排下一次复核 · `research/queue_limits` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 各项保留资源依据 · `research/queue_material` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 结算沿用本期顺序 · `research/queue_one` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 科研队列已变更 · `research/queue_terminal` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 并行研究队列 · `parallel_queue` | 排队采用登记时点 · `research/queue_time` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 感谢完成固定研究路线 · `care_events/tree_care` | 唯一 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 科技树完成 · `tree_complete` | 仍值得研究的边界 · `research/tree_complete_boundary` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 保留下一步的选择 · `research/tree_complete_choice` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 科技树的固定范围 · `research/tree_complete_finite` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 研究移交到工程现场 · `research/tree_complete_handoff` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 持续改进仍有研究栏 · `research/tree_complete_ongoing` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 固定研究路线完成 · `research/tree_complete_primary` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 档案《当前固定科技路线》、成就「当前科技路线已完成」 |
| 科技树完成 · `tree_complete` | 保存完成范围 · `research/tree_complete_record` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 给后续研究留读数 · `research/tree_complete_reset` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 给成果附术语出处 · `research/tree_complete_terms` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 向其他研究人员保留证据 · `research/tree_complete_validation` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 科技树完成 · `tree_complete` | 星火仍在燃烧 · `worldview/starfire_continues` | 唯一 · 100% · 1 | 首次，在收藏中回看 | 档案《星火仍在燃烧》 |

### 摘星者结构认证（36）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 认证全部通过 · `all_passed` | 感谢各阶段的实际核查 · `care_events/certified_care` | 唯一 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 认证全部通过 · `all_passed` | 对照各阶段的证据 · `training/all_passed_compare` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证全部通过 · `all_passed` | 全部结构阶段已有回执 · `training/all_passed_complete` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 档案《摘星工程结构认证合卷》、成就「全部结构阶段已验证」 |
| 认证全部通过 · `all_passed` | 把实际构型交接清楚 · `training/all_passed_design` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证全部通过 · `all_passed` | 维护时复核覆盖范围 · `training/all_passed_intervals` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证全部通过 · `all_passed` | 给复验者留入口 · `training/all_passed_people` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证全部通过 · `all_passed` | 认证记录完成 · `training/all_passed_responsibility` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证全部通过 · `all_passed` | 希望仍在 · `worldview/hope_remains` | 唯一 · 100% · 1 | 首次，在收藏中回看 | 档案《希望仍在》 |
| 认证失败 · `failed` | 未通过结果也能提供信息 · `care_events/failed_dignity` | 日常 · 10% · 1 | 有效次数 >= 3，冷却 3600 秒 | — |
| 认证失败 · `failed` | 按您的步调复看报告 · `care_events/failed_pace` | 日常 · 10% · 1 | 有效次数 >= 3，冷却 3600 秒 | — |
| 认证失败 · `failed` | 先看看能核对的一处 · `care_events/failed_revisit` | 日常 · 10% · 1 | 有效次数 >= 3，冷却 3600 秒 | — |
| 认证失败 · `failed` | 准备授权时核对实地要求 · `department_events/cert_conditions` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 让错误项目容易找到 · `department_events/cert_filter` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 记录未能定位的位置 · `department_events/cert_observation` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 现场认证与模拟结构分别核查 · `department_events/cert_research` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 从可确认位置复查 · `department_events/cert_safe` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 按实际规格请求补货 · `department_events/cert_supply` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 复核由员工选择时点 · `department_events/cert_time` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 先查诊断列出的项目 · `department_events/cert_use` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 艺术评价独立记录 · `training/failed_art` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 待核验的承力结构 · `training/failed_beam` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 当期通过条件 · `training/failed_criteria` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 使用能确认的位置 · `training/failed_position` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 认证查看实际配置 · `training/failed_power` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 为下一次复核留步骤 · `training/failed_repeat` | 特别 · 1% · 1 | 有效次数 >= 3，冷却 150 秒 | — |
| 认证失败 · `failed` | 诊断项目有明细 · `training/failed_report` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证失败 · `failed` | 先确认认证对象 · `training/failed_scope` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 固定观测位置 · `story/sightline_2` | 唯一 · 100% · 1 | 已触发 `story/sightline_1`，首次，冷却 150 秒 | — |
| 认证通过 · `passed` | 第零号员工 · `story/zero_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 认证通过 · `passed` | 阶段条件各有出处 · `training/passed_access` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 保留当期构型 · `training/passed_asbuilt` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 认证可供后续复查 · `training/passed_evidence` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 补记核对位置 · `training/passed_notes` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 结构认证回执 · `training/passed_receipt` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 条件通过的记录留在原处 · `training/passed_record` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 认证通过 · `passed` | 来自蓝星的留言 · `worldview/blue_star` | 唯一 · 100% · 1 | 首次，在收藏中回看 | 档案《来自蓝星的留言》 |

### 站点环境（2）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 在站点范围内死亡 · `death` | 星环外的生还手册 · `achievement_events/site_death` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「星环外的生还手册」 |
| 在站点附近的有顶住所充分睡眠并醒来 · `residence` | 摘星设施附近的一夜 · `achievement_events/residence` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「摘星设施附近的一夜」 |

### 村民与 Fumo 的技术分享（23）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| Fumo · `fumo` | 顾问保持沉默 · `achievement_events/fumo_adviser` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「顾问保持沉默」 |
| Fumo · `fumo` | 不靠口头说明的交流 · `entity/fumo_advanced` | 唯一 · 100% · 1 | `tier` == `advanced`，首次，冷却 150 秒 | — |
| Fumo · `fumo` | 一步登天 · `entity/fumo_ascension` | 空想 · 100% · 1 | `tier` == `ascension`，首次，冷却 150 秒 | 档案《一步登天 · 最高档技术分享档案》、成就「沉默顾问的一步登天」 |
| Fumo · `fumo` | 与顾问共享的观察笔记 · `entity/fumo_high` | 唯一 · 100% · 1 | `tier` == `high`，首次，冷却 150 秒 | — |
| Fumo · `fumo` | 沉默的科研顾问 · `entity/fumo_ordinary` | 唯一 · 100% · 1 | `tier` == `ordinary`，首次，冷却 150 秒 | — |
| Fumo · `fumo` | 不可解释的知识传递 · `entity/fumo_singularity` | 传说 · 100% · 1 | `tier` == `singularity`，首次，冷却 150 秒 | 档案《沉默顾问的知识传递记录》 |
| Fumo · `fumo` | 待解释的知识来路 · `entity/fumo_transdimensional` | 唯一 · 100% · 1 | `tier` == `transdimensional`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 十七颗绿宝石的宇宙 · `achievement_events/villager_share` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「十七颗绿宝石的宇宙」 |
| 村民 · `villager` | 从本地经验发现可核查问题 · `department_events/exchange_beams` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 交流结算后还有核对机会 · `department_events/exchange_closure` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 留一个可拒绝的邀请 · `department_events/exchange_hr` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 技术分享和货物交换各有记录 · `department_events/exchange_payment` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 让村民回应保留来源 · `department_events/exchange_quote` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 以授予结果检查技术应用范围 · `department_events/exchange_test` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 给外来交流者留回程 · `department_events/exchange_travel` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 用获准称谓编目 · `department_events/exchange_ui` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 村民 · `villager` | 带上小麦的研究会 · `entity/villager_advanced` | 唯一 · 100% · 1 | `tier` == `advanced`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 一声村民的回应 · `entity/villager_ascension` | 唯一 · 100% · 1 | `tier` == `ascension`，首次，冷却 150 秒 | 档案《本地分享的最高奖励记录》、成就「村民分享的最高档」 |
| 村民 · `villager` | 十七颗绿宝石的讨论 · `entity/villager_high` | 唯一 · 100% · 1 | `tier` == `high`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 有价的交流 · `entity/villager_ordinary` | 唯一 · 100% · 1 | `tier` == `ordinary`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 交流的具体成果 · `entity/villager_singularity` | 唯一 · 100% · 1 | `tier` == `singularity`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 当地的研究伙伴 · `entity/villager_transdimensional` | 唯一 · 100% · 1 | `tier` == `transdimensional`，首次，冷却 150 秒 | — |
| 村民 · `villager` | 来自本地的报价 · `story/exchange_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |

### 归墟设备（110）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 触发湮灭事件 · `annihilation` | 演示与现场各自归档 · `guixu/annihilation_evidence` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 终止步骤写入日志 · `guixu/annihilation_log` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 保留自愿退出的途径 · `guixu/annihilation_operator` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 把事件放回正确顺序 · `guixu/annihilation_order` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 核对报告中的时态 · `guixu/annihilation_quote` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 湮灭记录的适用域 · `guixu/annihilation_scope` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 让记录保留分歧 · `guixu/annihilation_sequence` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 因果读数需要参照 · `guixu/annihilation_text` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 两座时钟的实验 · `guixu/annihilation_time` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 触发湮灭事件 · `annihilation` | 申请独立复验 · `guixu/annihilation_units` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 一份来自明天的辞职申请 · `guixu/annihilation_day` | 极稀有 · 0.01% · 1 | 有效次数 >= 3，首次，冷却 150 秒 | 档案《一份来自明天的辞职申请》、成就「今天决定明天的申请」 |
| 黑洞运行 · `black_hole` | 归墟运行中的访问边界 · `guixu/black_agreement` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 视界测量的读数来源 · `guixu/black_analytics` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 暂存使用核准容器 · `guixu/black_bin` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 待验证的消失 · `guixu/black_case` | 稀有 · 0.1% · 1 | 首次，冷却 150 秒 | 档案《去向待核验的工作报告》 |
| 黑洞运行 · `black_hole` | 测量图随现场记录 · `guixu/black_charts` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 给估算附上工况 · `guixu/black_density` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 午餐与物料核对 · `guixu/black_lunch` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 报告保留可归档版本 · `guixu/black_memo` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 外围巡检仍有作用 · `guixu/black_outside` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 工作报告的保管要求 · `guixu/black_paper` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 区分观测样本与过程材料 · `guixu/black_sample` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 归墟交接采取可核对地址 · `guixu/black_shipping` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 标记运行对象 · `guixu/black_telemetry` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 交接使用共同参照钟 · `guixu/black_timestamps` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 明确仍需复查的现象 · `guixu/black_verification` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 操作次序的独立证据 · `story/clock_2` | 唯一 · 100% · 1 | 已触发 `story/clock_1`，首次，冷却 150 秒 | — |
| 黑洞运行 · `black_hole` | 午餐不入试验物料 · `story/potato_2` | 唯一 · 100% · 1 | 已触发 `story/potato_1`，首次，冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 归墟引擎正式连通 · `achievement_events/guixu_engine_link` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「归墟引擎正式连通」 |
| 归墟引擎连接 · `engine_linked` | 签收端可核对 · `guixu/engine_linked_approval` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 可达与可送达 · `guixu/engine_linked_courier` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 关联链路的设备记录 · `guixu/engine_linked_evidence` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 链路建立之后 · `guixu/engine_linked_guarantee` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 链路及其实际耗用 · `guixu/engine_linked_invoice` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 给链路两端各留标签 · `guixu/engine_linked_label` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 留出观测同步字段 · `guixu/engine_linked_latency` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 跨域长度的口径 · `guixu/engine_linked_length` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 链路维护须知 · `guixu/engine_linked_maintenance` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 引擎连接已登记 · `guixu/engine_linked_outlets` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 记录验证路径 · `guixu/engine_linked_path` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 按连接证据归档 · `guixu/engine_linked_protocol` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 双端所用的参照 · `guixu/engine_linked_reference` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 交接现场控制器 · `guixu/engine_linked_training` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 关于宇宙边界的投诉 · `story/boundary_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 一份可停止的连接 · `story/continuity_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 归墟引擎连接 · `engine_linked` | 留给下一位的签署栏 · `story/zero_3` | 唯一 · 100% · 1 | 已触发 `story/zero_2`，首次，冷却 150 秒 | 档案《第零号员工留下的寄语》、成就「员工编号 000000」 |
| 撤除链路 · `link_removed` | 解除路径确实可用 · `achievement_events/guixu_link_release` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「解除路径确实可用」 |
| 撤除链路 · `link_removed` | 为解绑留存回执 · `guixu/removed_archives` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 恢复资料的存放处 · `guixu/removed_backup` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 保留独立测量 · `guixu/removed_calibration` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 连接结束也要归档 · `guixu/removed_closure` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 跨域链路结束 · `guixu/removed_cross` | 日常 · 10% · 1 | `link` == `nyarlathotep`，冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 保留安全出口 · `guixu/removed_disabled` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 引擎链路结束 · `guixu/removed_engine` | 日常 · 10% · 1 | `link` == `engine`，冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 允许双方重新选择 · `guixu/removed_next` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 财务记录的结束时点 · `guixu/removed_payment` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 更新计划连接范围 · `guixu/removed_range` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 解除前后的参照 · `guixu/removed_reference` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 链路解除记录 · `guixu/removed_release` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 交接给各端人员 · `guixu/removed_reminder` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 重建前检查现场 · `guixu/removed_safety` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 撤除链路 · `link_removed` | 宇宙有边界，预算也有 · `story/boundary_3` | 唯一 · 100% · 1 | 已触发 `story/boundary_2`，首次，冷却 150 秒 | 档案《关于宇宙边界的投诉》、成就「宇宙有边界，预算也有」 |
| 撤除链路 · `link_removed` | 交接可用的时间口径 · `story/clock_3` | 唯一 · 100% · 1 | 已触发 `story/clock_2`，首次，冷却 150 秒 | 档案《分别运行的两座时钟》、成就「交接时可以核对的两座钟」 |
| 撤除链路 · `link_removed` | 两种恢复途径 · `story/continuity_3` | 唯一 · 100% · 1 | 已触发 `story/continuity_2`，首次，冷却 150 秒 | 档案《两条终止路径的存续演练》、成就「两条可验证的终止路径」 |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨维度的双方握手 · `achievement_events/guixu_link_cross` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「跨维度的双方握手」 |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 约定维护费用归属 · `department_events/legal_costs` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨域收件人由双方确认 · `department_events/legal_handoff` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 连接回执确定哪些条件 · `department_events/legal_hardware` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 公开的链接摘要 · `department_events/legal_public` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨域连通和协作同意 · `department_events/legal_scope` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 先给解除手续留一页 · `department_events/legal_termination` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 把双方的原文留存 · `department_events/legal_terms` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 时间冲突有处理顺序 · `department_events/legal_time` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 两端确认书 · `guixu/ny_linked_archive` | 特别 · 1% · 1 | 首次，冷却 150 秒 | 档案《跨域确认书》 |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 确认跨域作用范围 · `guixu/ny_linked_boundary` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 接口与同意一起记录 · `guixu/ny_linked_consent` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 双方的下一步 · `guixu/ny_linked_dialogue` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨域资料核对 · `guixu/ny_linked_import` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 标记维度名字的来源 · `guixu/ny_linked_labels` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 链路的有效边界 · `guixu/ny_linked_lease` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 双端交接的顺序 · `guixu/ny_linked_log` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨域维护余量 · `guixu/ny_linked_margins` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 外部观测要写出处 · `guixu/ny_linked_observation` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 工程证据原始版本 · `guixu/ny_linked_provenance` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 公开共享的链路摘要 · `guixu/ny_linked_public` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 恢复方式先留档 · `guixu/ny_linked_restoration` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 跨域链路确认 · `guixu/ny_linked_scope` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 奈亚拉托提普连接 · `nyarlathotep_linked` | 两座时钟的分歧 · `story/clock_1` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 白洞外显已记录 · `achievement_events/white_horizon` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「白洞外显已记录」 |
| 反演为白洞 · `white_hole` | 给截图留显示版本 · `department_events/display_archive` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 读数与画面可以分别复核 · `department_events/display_error` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 报告先说明观察视角 · `department_events/display_focus` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 动效可以按偏好设置 · `department_events/display_motion` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 通信记录无需随外显改变 · `department_events/display_paper` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 终端标注外显模式 · `department_events/display_state` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 使用正式的外显称谓 · `department_events/display_term` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 保留无需动效的说明入口 · `department_events/display_user` | 特别 · 1% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 寄不到的收件地址 · `guixu/white_archive` | 稀有 · 0.1% · 1 | 首次，冷却 150 秒 | 档案《白洞收件地址的提案》 |
| 反演为白洞 · `white_hole` | 可视化核对 · `guixu/white_eye` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 复核外显参数 · `guixu/white_frequency` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 外显档案的版本 · `guixu/white_horizon` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 把待验证物料留在研究计划 · `guixu/white_material` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 反演矩阵验收 · `guixu/white_matrix` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 同一控制器的不同记录 · `guixu/white_names` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 白洞展示的记录方式 · `guixu/white_preview` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 失踪报告的返还提案 · `guixu/white_question` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 矩阵交接回执 · `guixu/white_receipt` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 两种形态的对照 · `guixu/white_reference` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 白洞地址登记问答 · `guixu/white_shipping` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 反演为白洞 · `white_hole` | 视角和外显分别记录 · `story/sightline_3` | 唯一 · 100% · 1 | 已触发 `story/sightline_2`，首次，冷却 150 秒 | 档案《一张可核查的归墟外显图》、成就「两种证据各有其位置」 |

### 生物互动（19）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 右键猫 · `cat` | 终端旁的非正式巡检 · `achievement_events/cat_inspector` | 唯一 · 100% · 1 | 首次，冷却 150 秒 | 成就「终端旁的非正式巡检」 |
| 右键猫 · `cat` | 猫的巡视范围 · `entity/cat_inspection` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键猫 · `cat` | 保留一张空椅 · `entity/cat_seat` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键猫 · `cat` | 工位临时访客 · `entity/cat_station` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键鸡 · `chicken` | 观察样本下的鸡蛋 · `entity/chicken_egg` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键鸡 · `chicken` | 保持适当规模 · `entity/chicken_scale` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键鸡 · `chicken` | 观察时间与产物 · `entity/chicken_time` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键苦力怕 · `creeper` | 公共法务不核准爆炸半径 · `entity/creeper_assets` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键苦力怕 · `creeper` | 保留撤离距离 · `entity/creeper_distance` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键苦力怕 · `creeper` | 会移动的爆破风险 · `entity/creeper_register` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键末影人 · `enderman` | 空间移动的邻居 · `entity/enderman_blocks` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键末影人 · `enderman` | 坐标有时标 · `entity/enderman_coord` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键末影人 · `enderman` | 观察位移记录 · `entity/enderman_trace` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键铁傀儡 · `iron_golem` | 保持接口说明在适用范围 · `entity/golem_limits` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键铁傀儡 · `iron_golem` | 公共巡逻的观察 · `entity/golem_shift` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键铁傀儡 · `iron_golem` | 当地的公共守卫 · `entity/golem_watch` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键猪 · `pig` | 胡萝卜供应条件 · `entity/pig_carrot` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键猪 · `pig` | 生物运输的路况 · `entity/pig_road` | 日常 · 10% · 1 | 冷却 150 秒 | — |
| 右键猪 · `pig` | 下一站等候条件 · `entity/pig_wait` | 日常 · 10% · 1 | 冷却 150 秒 | — |

### 员工关怀（6）

| 回执目标 | 文化记录 | 稀有度 · 概率 · 权重 | 附加条件 | 收藏 |
| --- | --- | --- | --- | --- |
| 员工首次死亡 · `personnel_first_death` | 员工服务中心 · `personnel/first_death` | 日常 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 员工返回 · `personnel_return` | 员工服务中心 · `personnel/return` | 日常 · 100% · 1 | 冷却 600 秒 | — |
| 摘星者里程碑完成 · `personnel_stellar_complete` | 员工服务中心 · `personnel/stellar_complete` | 稀有 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 员工实训完成 · `personnel_training_complete` | 员工服务中心 · `personnel/training_complete` | 日常 · 100% · 1 | 首次，冷却 3600 秒 | — |
| 员工实训失败 · `personnel_training_failure` | 员工服务中心 · `personnel/training_failure` | 日常 · 100% · 1 | 冷却 600 秒 | — |
| 员工回访 · `personnel_welcome_back` | 员工服务中心 · `personnel/welcome_back` | 日常 · 100% · 1 | 冷却 600 秒 | — |

## 停用示例

| 稳定 ID | 用途 |
| --- | --- |
| `meta/example_client` | 客户端知识访问规则示例 |
| `meta/example_server` | 服务端游戏时间规则示例 |

