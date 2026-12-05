# 摘星者自然星源储量调整

## 原因

启用摘星者演化时，`StellarEvolutionSavedData.claim` 为星心建立确定性的红矮星储量。旧默认数据给红矮星约 \(10^{24}\) 至 \(10^{26}\) SU。每路完成的基础恒星解构扣除 1 SU，T0 可以开采 10% 的表层。即使使用 T0 的 64 路并行上限，旧表层也远超实际推进所需。恒星页原先直接显示整颗母星的总余量，因此低运行阶段也会看到完整的大数。

## 调整

- 默认红矮星生成 2,000,000 至不足 6,000,000 SU。T0 开放其中 10% 的表层。即使承接旧捕获机制默认可消耗的 144,000 个工作刻，最低值仍留下 56,000 SU 表层储量，供 T0 至 T2 的前置研究与晋升使用。
- 八类自然星源的储量依勘探解锁顺序递增。T14 的寰宇源保持高于 `Long.MAX_VALUE` 的容量，科研倍率、阶段并行上限和结算单位沿用现行值。
- 存档首次加载到可写入的服务端后，以旧版内置配置和星源原种子重算原始总储量。精确匹配旧内置分布且超出当前生成范围的自然星源迁移到新范围。各层按旧余量比例迁移，已耗尽的层保留零，人工储量和自定义生成量沿用存档。已有批次、科研、资源库存和星源引用继续使用原记录。
- 恒星页与总览显示当前运行阶段可开采的母星余量。悬停显示完整可开采量和整颗母星总余量，进度尺度按当前已开放的层计算。

## 验证

- `gradle build` 成功，2,987 项 JVM 测试通过、1 项跳过，8 项 Rust 测试通过。`python -B .github/check_guidance_text.py` 报告 0 个错误。发行包 SHA-256 为 `49023502fddc21072c5977645e37d24754d7f186014ea6b1f240c2fc69bd4abb`。
- `StellarEvolutionTest` 覆盖新母星的储量范围、最满默认旧捕获消耗、星源容量梯度、分层迁移及存档往返。迁移用例保留耗尽层和部分开采层，并核对自定义、人工星源与科研账本。
- Forge 47.4.16 首次加载旧存档副本时迁移了 1 颗红矮星。其既有总储量从 `30477658592124017843390564` 降为 `4124344` SU。T0 收到 `412434` SU 表层，可开采进度为 100%。正常关服后在同一世界账本读回完全相同的分层储量。原始迁移日志位于 `tmp/stellar-reserve-rebalance-qa/migration.stdout.log`。
- 重启同一副本后，5 条客户端断言通过。服务端继续报告 T0 与相同储量，恒星页显示「可开采 412,434 SU」，日志未再次执行迁移。截图位于 `tmp/stellar-reserve-rebalance-qa/screenshots/stellar-reserve-t0.png`，两轮隔离客户端已退出。

## 星源网络储量显示

2026-12-05 的问题截图来自普通控制终端的恒星页与星源网络。基线工作树的 HEAD 为 `2381f577`。截图中红矮星初始 5,751,231 SU，按现行默认比例分为 575,123、1,437,807、2,012,930 和 1,725,371 SU。前两层合计 2,012,930 SU，全部采尽后深层仍有 3,738,301 SU。旧界面同时显示「剩余 3738301 SU」和「可开采 0 SU」，缺少各自的范围。

- [普通终端](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionPages.kt)与[全屏工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarWorkbench.kt)共用[储量显示逻辑](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTerminalPresentation.kt)。原「剩余」改为「全星剩余」，原「可开采」改为「当前可采」。开放层已空且深层有余量时，读数为「开放层已采尽 · 0 SU」，悬停显示精确的当前可采量和深层未开放量。连接列表中的不可用目标显示其当前状态。
- 顶栏改用「当前可采量不足」。简中、繁中和英文同步更新，读数沿用服务端下发的目标资格、全星剩余和当前可采量。

定向 Forge 测试共 52 项通过，覆盖截图储量、开放第三层、全星采尽及目标不可用。指引和本地化校验报告 0 个错误。从 Forge 1.20.1 候选件 `gt_shanhai-4.9.6.Alpha.1.jar` 的 `lang.bin.xz` 读回三语文案，并核对普通与全屏入口均引用共用实现。候选件 SHA-256 为 `0d1a5601f890a6489f239a290f5a8b09d6905184c9f0c87fefe73c8453e3c1c3`。

隔离客户端使用复制存档、简中和 GUI Scale 4。进世界时，候选件的 `OrbitalWorldPreviewOrientationMixin` 与 GTLCore 1.2.3.3-fix4 的多方块预览 Mixin 在同优先级发生冲突，客户端退出码为 1。终端尚未打开，截图和交互复验待补。[客户端崩溃记录](../build/local/stellar-reserve-labels/client/crash-reports/crash-2026-12-05_21.48.23-client.txt)

## 低阶星源浅层冗余与预览兼容

T5 红矮星样本的第一、二层已消耗 2,012,930 SU，T6 晋升仍缺 9,360,254 SRP。提高三类低阶自然星的默认容量，继续按 10%、25%、35%、30% 分层。新红矮星最低两层合计 87,500,000 SU，按基础 1 SRP/SU 结算截图缺口后仍有超过 75,000,000 SU 的可采余量。

| 星型 | 前一版范围（SU） | 新范围（SU，上界不含） | 最低前两层（SU） |
| --- | ---: | ---: | ---: |
| 红矮星 | 2,000,000–6,000,000 | 250,000,000–450,000,000 | 87,500,000 |
| 黄矮星 | 20,000,000–60,000,000 | 600,000,000–1,200,000,000 | 210,000,000 |
| 白色主序星 | 200,000,000–600,000,000 | 2,000,000,000–6,000,000,000 | 700,000,000 |

存档加载使用原种子及前一版的默认分层核对星源。增容时每层的新剩余量等于新容量减去该层过去实际开采的 SU。较早的超大储量版本沿用按消耗比例重标的迁移，新档直接使用当前配置。人工星继续由人工星源规则管理。

GTLCore 1.2.3.3-fix4 以优先级 1000 覆盖 `showPreview`。GTSH 在优先级 1100 将两个朝向读取绑定到 GTCEu `showPreview(BlockPos, MultiblockControllerMachine, int)` 和 GTLCore `WorldPreview.show(BlockPos, MultiblockControllerMachine, int)`。轨道控制器使用固定参考朝向，其他控制器继续从主机取向。

### 验证

- Forge 定向回归 91 项通过。覆盖已采尽的三类低阶默认星、自定义分层、重复迁移及红矮星以基础科研产率结算截图的 T6 缺口。指引校验零错误。Forge 1.20.1 候选 JAR 的 SHA-256 为 `e38bcc26cb296f4ed14f7a6c9287e6d52659109d12d631338349285cc8b2bcd1`。
- 隔离 Forge 47.4.16 与 GTLCore 1.2.3.3-fix4 从候选 JAR 进入世界，两个预览类均完成 Mixin 转换。用种子 250059 生成与问题截图完全相同的旧分层，服务端迁移 1 颗自然星。T5 下开放的前两层从 0 SU 变为 140,008,054 SU，已采仍为 2,012,930 SU，未开放的深层 263,753,256 SU。普通终端悬停、全屏读数及关闭存盘通过，客户端退出码为 0。落盘检查确认四层读数、18 个批次、科研账本及原始夹具哈希。实机夹具在停机状态核对额度，T6 缺口由结算测试覆盖。[客户端日志](../build/local/stellar-reserve-headroom/client.log) · [普通终端截图](../build/local/stellar-reserve-headroom/client/screenshots/stellar-reserve-compact.png) · [全屏截图](../build/local/stellar-reserve-headroom/client/screenshots/stellar-reserve-fullscreen.png)

## 低阶星源回调与并行消耗

三类低阶自然星的默认总储量在增容版基础上下调 25%。红矮星为 187,500,000–337,500,000 SU，黄矮星为 450,000,000–900,000,000 SU，白色主序星为 1,500,000,000–4,500,000,000 SU，上界不含。可由原种子和默认分层复现的增容版星源在首次加载时，每层扣减四分之一未采储量（扣减量向下取整），已采记录按层保留。截图中已经增容的样本从 T5 可采 140,008,054 SU 调至 105,006,041 SU。旧小容量星源直接迁移到此次范围。

最低档红矮星的前两层有 65,625,000 SU。以截图已采 2,012,930 SU、可用 639,746 SRP 为起点，按基础 1 SRP/SU 和截图理论并行对应的 10% 额外消耗估算，补足 T6 缺口后仍有超过 53,000,000 SU 的浅层储量。自动化结算将缺口合并为一笔测试账目。[并行消耗规则](stellar-evolution.md#并行开采的储量消耗)

摘星者定向回归 200 项通过，包含高并行回执、跨档降并行、全批要求、多星扣减取整、长整数上限及重复加载不重复扣减。Forge 1.20.1 候选包 SHA-256 为 `7b0a721ac21dbae2b9cfaee1b7fbfec7f825880f071e11209ce9f866333f1758`。隔离客户端从上一版已增容的账本进入世界，确认 T5 同步 105,006,041 SU 可采。关机后从存档读回四层新余量，历史已采量、18 个批次和科研账户通过核对。复用的客户端脚本在悬停步骤超时，实机只确认到迁移、同步和落盘，高并行扣减由自动化结算验证。[构建与测试日志](../build/local/stellar-reserve-balance/gradle-retry.log) · [客户端日志](../build/local/stellar-reserve-balance/client.log)

## 并行单耗配置与终端提示

Forge 简中、GUI Scale 4 的界面基线为 `2381f577` 工作树的前次隔离实测。基线包 SHA-256 为 `e38bcc26cb296f4ed14f7a6c9287e6d52659109d12d631338349285cc8b2bcd1`，入口为同源存档副本的普通终端和全屏工作台星源网络。[普通终端基线](../build/local/stellar-reserve-headroom/client/screenshots/stellar-reserve-compact.png) · [全屏基线](../build/local/stellar-reserve-headroom/client/screenshots/stellar-reserve-fullscreen.png)

- 将并行阈值和 SU 倍率移入 `evolution.json` 的 `reserve_cost_bands`。配置读取、预测、真实结算和实训使用同一份已校验的档位。已有数据包缺少该字段时使用原默认值。星源网络使用现有 NBT 状态组同步档位，无需修改包结构。
- 普通窗口在连接数旁显示「SU 档位」，全屏工作台在可采储量后显示「理论上限单耗 ×…」。悬停列出理论并行、对应倍数、基础档和服务端配置的阈值。没有理论并行时只显示档位说明。简中、繁中和英语同步提供。 [配置操作与档位规则](stellar-evolution.md#并行开采的储量消耗)
- 摘星者定向测试 202 项通过，覆盖缺省、关闭额外档位、格式校验、预测与结算一致及终端序列化。指引和本地化校验零错误。Forge 1.20.1 候选 JAR SHA-256 为 `573dd443de29b2ebf59b54963e612be361d340603d252521245bd779dd90b8d7`。
- 隔离 Forge 客户端用同源存档启动服务端覆盖数据包，配置为 1,000 并行 ×1.35、10,000,000 并行 ×1.6。简中 GUI Scale 4 下，普通与全屏两处悬停都显示这两个自定义档位，以及 5,242,880 理论并行对应的 ×1.35。客户端正常存盘退出。自定义倍率的实际扣量由自动化结算测试覆盖。[普通终端](../build/local/stellar-reserve-config/client/screenshots/reserve-config-compact.png) · [全屏工作台](../build/local/stellar-reserve-config/client/screenshots/reserve-config-fullscreen.png) · [客户端日志](../build/local/stellar-reserve-config/client.log)
