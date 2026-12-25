# 千载星辰 · 脉冲挖矿与星图收藏

GTSH 5.0.0，Minecraft 1.20.1，Forge。菜单快照和世界投影使用网络协议 55，双端需一起更新。旧存档默认关闭挖矿，无须调整原发电、合成或算力外送配置。

## 接入与操作

1. 在千载工程配方中各制作一台矿机仓和至少一块矿板。两种配方均消耗 144 mB 超变异活性焊料，功率 503,316,480 EU/t，持续 40 刻。具体材料见[矿机仓配方](../src/main/resources/data/gt_shanhai/recipes/millennium_engineering/millennium_miner_hatch.json)与[矿板配方](../src/main/resources/data/gt_shanhai/recipes/millennium_engineering/millennium_miner_board.json)。
2. 在八个通用接口位中安排一台矿机仓，保留至少一个算力输出接口。主机成型后，负责人主手持矿板普通右击矿机仓装入一块，空手右击取回一块。四个物理插槽可预装，实际生效数取决于科研进度。矿板随拆仓单独掉落。
3. 从矿机仓正面独立供电，最高 OpV 1 A，缓存 8,589,934,592 EU。矿机仓不参与生产配方的输入输出。重复安装矿机仓时暂停挖矿。
4. 打开千载终端，从左侧选择「脉冲挖矿」或按 M 进入独立工作台。在「挖矿控制」直接选择策略与矿板档位，用减号和加号调整功耗上限，再确认启用。上限可降到 0。关闭工作台后，只要主机正常运行且区块已加载，就能继续挖矿。暂停、缺电或缺算力均保留进度。
5. 「星图收藏」按固定编号列出 27 张星图，可选中查看三处星位的来源、购买或切换投影。「星铢兑换」提供智能调谐、星环光谱、星核外观和星图陈列。开始挖矿和消费前可取消，回执来自服务端。账户随主机负责人共享，访客看不到余额和私人收藏。
6. 工作台内按 1、2、3 切页，Tab 或 Shift+Tab 切换焦点，Enter 或空格执行。星图页可用方向键选图。「说明」可使用翻页按钮或滚轮。Esc 先退出确认或说明，再返回原终端页。Alt+4 仍打开「算力与资源」，保留算力、发电和接口三个标签。

## 从 CWU 到星铢

服务端在所有维度本刻作业结束后取用 GTL 共享池。可用量来自上刻真正完成的生产，扣除外部使用、待兑现的分配和保留量。矿板把剩余 CWU 与仓内 EU 转成矿算力 H/t。每刻取矿板吞吐、可付 CWU、可付 EU 和当前格剩余 H 的最小整数值。两项支付都完成才推进游标，最后一刻只扣实际工作量。

| 科研 | 可用矿板 | 新增档位 | 单板 H/t | CWU/H | EU/H |
| --- | ---: | --- | ---: | ---: | ---: |
| c1 | 1 | 标准 | 16 | 64 | 131,072 |
| c4 | 2 | 高密度 | 32 | 1,024 | 262,144 |
| c5 | 3 | 沿用已有档位 | — | — | — |
| c6 | 4 | 极限 | 64 | 16,384 | 524,288 |

每块 12 格，每格 1,600 H。03 格捕获需 4 倍 CWU，07 格需 4 倍 EU，11 格两项各翻倍。每块完成得 12 星铢，每累计 1,600 H 强化工作量再得 1 星铢，零头带入下一块。星铢只用于游戏内消费。

以两块高密度矿板、131,072 CWU/t 余量、33,554,432 EU/t 稳定供电为例，假设起始无余量，20 TPS 且没有停机。

| 策略 | 何时强化 | 每块耗时 | 每块耗电 EU | 星铢 | 收录星图 |
| --- | --- | ---: | ---: | ---: | --- |
| 节电 | 全部跳过 | 15 秒 | 5,033,164,800 | 12 | 否 |
| 满速 | 保持常态吞吐时捕获 | 15 秒 | 5,452,595,200 | 13 | 否 |
| 追脉 | 降速捕获，连 1 H 都无法强化时按常态运行 | 17.5 秒 | 6,710,886,400 | 15 | 是 |

同一块三个星位各强化至少 1,280 H 即可收录星图。每个星位按强化 H 最多的实际生产来源着色，平局依次取发电金、合成紫、纯演算蓝。三色三位共 27 种，重复收录仍照常结算星铢。

## 消费和存档

- 已收录的星图每张 300 星铢可投影。星环光谱 1,200，星核外观 6,000。拥有至少两份投影后，花 12,000 解锁星图陈列，每 1,200 刻轮换一次。选定单张时停止轮播。
- 解锁 x 后，24 星铢购买 16 次智能调谐。等离子体发电优先节料，氘氚合成优先提速，纯演算优先增算。燃料棒沿用手动设置。仅在实际接纳的批次改变调谐时消耗一次，预览、失败或与手动相同时不扣。手动档保留，已接纳批次读取锁定快照。
- 主机的 `MillenniumMining` 保存策略、功耗、开关、外观选择和逐格工作量。矿机仓的 `MillenniumMiningBoards` 保存实体矿板。拆除主机不会将挖矿进度复制进掉落物。世界的 `data/gt_shanhai_millennium_pulse.dat` 按负责人 UUID 保存星铢、权益、收藏与各生产序列已付块号。跨维度共用。还原备份时须同时还原区块和世界数据，账本不匹配时停止结算。
- 协议只允许从当前主机菜单提交操作与修订号。服务端复核身份、编辑权、距离、世界、已加载实体和账户条件。公开投影只同步外观字节。回放时禁止支付。未知或损坏的挖矿存档保留原数据并停用。

## 实现与验证

[主机结算](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumMining.java)负责 GTL 预留、独立扣电和设置校验。[脉冲计算](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/PulseMining.java)管理工作量，[世界账本](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/PulseLedger.java)管理发放和消费。[终端](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/millennium/MillenniumMiningPage.kt)显示服务端采样。[世界同步](../src/main/java/com/dishanhai/gt_shanhai/network/MillenniumSyncPacket.java)供实景和终端观测共用。

2026-12-25 的基线为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 加工作区既有变更，加载既有隔离包，SHA-256 为 `21210ec79c9274be706e0ce382c90a5490e48d0c6700cc105ae0ef9ebd286e6d`。简中，1920×1080，主机终端 Alt+4。原「算力、发电、接口」保留，在末尾增加「挖矿、星图」，配套简中、繁中、英文。GUI Scale 4、2 的原图分别在 `build/pulse25/before/game/screenshots/resources-60.png` 和 `resources-125.png`。

### 5.0.0 原资源页验收记录

- 隔离构建目录为 `build/pulse25/final`。JDK 21，Forge 47.4.16，`-PgtStructureBackend=FULL_NATIVE releaseJar fullTest` 通过。JVM 共 4,665 项，4,659 项通过，6 项跳过（加载补丁 1 项，轨道终端 GL 5 项）。千载与调度相关 645 项全部通过。另有 Rust 19 项、Python 70 项、KubeJS 12 项通过，原生结构核对 30 份。独立运行 `python -B .github/check_guidance_text.py` 为 0 错误，检查器单测 6 项通过，三语各 117 个相关键与占位符相符。
- 对实际重混淆后的 `libs/gt_shanhai-5.0.0.jar` 单独执行 `verifyModJar` 通过。SHA-256 为 `651a1cd9fb52153fd2135f7dff715184ef4f35e3e709c9351201d4744c253212`，含协议 55 与 JEI「采掘组件」的矿机仓和矿板。复核文件在 `build/pulse25/full2.log`、`verify.log`，运行副本下的 `run-*.json` 和 `game/classes.log` 记录进程、包摘要和实际加载位置。
- 离线 Forge 单人集成服 `run6` 使用旧测试世界副本。首次加载时 Forge 为三个新增注册项另分配数字 ID。两份工程配方均可在配方管理器找到。测试夹具预设 c4、两块矿板与燃料，向矿机仓注入测试电力，用独立序列结算 25 个节电块预置 300 星铢。实际主机通过菜单请求启用高密度追脉，发电提供 262,144 CWU/t。断电窗口第 200 和 229 刻均停在第 03 格 640 H，复电后继续。完成首块实扣 6,710,886,400 EU，余额升至 315，收录金金金星图 01。购买星环光谱返回余额不足且余额不变。购买投影后余额为 15。暂停存盘，区块 NBT 与世界账本核对通过，第二块进度为第 04 格 256 H。
- `ui7` 使用同一候选包。测试脚本模拟客户端窗口激活，按下并松开 Alt+4，再点击真实终端的「挖矿」、启用和确认按钮，收到服务端确认并显示 64 H/t。调整档位、策略、限电和购买使用菜单网络请求。GUI Scale 4 核对确认提示、取消入口、等待供电和 12 格进度，GUI Scale 2 核对 65,536 CWU/t、16,777,216 EU/t、星图 1/27 及购买后「投影中」。截图在 `build/pulse25/ui7/game/screenshots/`，包括 `confirm.png`、`receipt.png`、`mining4.png`、`cut.png`、`charts4.png`、`mining2.png`、`charts2.png`、`purchased.png`。
- `resume7` 从已关服的 `run6` 存档副本启动。账本有效，恢复星图 01、余额 15、两块矿板、功耗上限与第 04 格 256 H。切到生存后，脚本调用实际矿机仓主手交互，空手取出再装回，板数 2 → 1 → 2。投影开关经服务端响应，客户端实景样式编号 1 → 0 → 1。启用节电再切满速，关服后读回第 06 格 1,472 H，已付块号仍为 1，未重复发放。重启后实景、节电和满速截图在 `build/pulse25/resume7/game/screenshots/` 的 `restored.png`、`save.png`、`fast.png`。
- 待验收范围包括多人专服跨维度并发购买、真实线缆及多外部消费者争用、实际合成两件设备、购买二次确认的手动操作、智能调谐跨批实机、其余投影组合、第三方光影、旁白与繁中及英文界面。上述测试在隔离副本运行，未向实际实例部署。

### 5.0.0 独立工作台验收记录

2026-12-25，基线仍为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 与既有工作区变更。改版前加载上节的 `651a1cd9fb52153fd2135f7dff715184ef4f35e3e709c9351201d4744c253212`，从 Alt+4 进入「挖矿」「星图」。简中 1920×1080，GUI Scale 4 和 2 的基线为 `build/pulse25/ui7/game/screenshots/` 中的 `mining4.png`、`charts4.png`、`mining2.png`、`charts2.png`。

- [终端入口](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/millennium/MillenniumShell.kt)负责打开工作台和返回原页。[独立工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/millennium/MillenniumMiningDesk.kt)与[布局](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/millennium/MillenniumMiningLayout.kt)负责挖矿控制、星图收藏和星铢兑换。矿机仓提示从「每台主机一仓，最多四块矿板。在『算力与资源』设置挖矿。」改为「每台主机一仓，最多四块矿板。在千载终端选择『脉冲挖矿』。」三语同步调整入口并各新增 20 个键，137 个相关键及占位符一致。无新增世界观设定。
- 首轮回归发现侧栏文字测试固定使用旧图标偏移，改用实际布局尺寸检查文字。首次隔离运行发现 JEI 物品会盖住工作台，现单独处理工作台与确认层的绘制深度。复测核对两档缩放下的文字、按钮、确认层和 JEI 边栏。
- JDK 21、Forge 47.4.16、FULL_NATIVE 的 `releaseJar fullTest` 通过。JVM 共 4,673 项，4,667 项通过，6 项跳过，千载与调度相关 653 项全部通过。Rust 19 项、Python 70 项、KubeJS 12 项通过，核对 30 份原生结构。指引文本检查 0 错误。`verifyModJar` 通过，构建与核验日志分别为 `build/pulse25/deskbuild2.log` 和 `build/pulse25/deskVerify.log`。
- 候选包 `build/pulse25/final/libs/gt_shanhai-5.0.0.jar` 的 SHA-256 为 `00044046b4bde7d19193f1dc2eee8bb5a731421d605dff46022f8c12e69ba81f`。与上节版本比对的 117 个千载服务端及同步相关类字节一致，仍用协议 55。`build/pulse25/desk2/` 下的 `run-*.json`、`game/classes.log` 和 `game/stdout.log` 记录加载来源、交互和正常退出。
- 离线 Forge 集成服使用 `run6` 存档副本、测试电力和额外 7,200 星铢测试余额。客户端自动点击侧栏入口，查看说明，调整策略、档位和功耗，取消后重新确认启用，核对运行与暂停。两次通过界面确认购买星环光谱和星核外观，服务端回执余额依次为 7,215 → 6,015 → 15，实景样式 1 → 33 → 97。按 M、2、3、1、Esc 后回到「算力与资源」。关服读回账本余额 15、两项外观权益和一份投影，主机停在第 06 格 1,024 H。
- 同分辨率与语言下的 22 张截图保存在 `build/pulse25/desk2/game/screenshots/`。两档缩放对应文件名末尾的 4 和 2，包含 `active`、`charts`、`store`、`buyConfirm`、`buyReceipt`。二次确认已完成自动点击验收。人工操作、多人专服并发、真实线缆、实际合成、智能调谐跨批、其余投影组合、第三方光影、旁白及繁中和英文实机版式仍待验收。未部署到实际实例。
