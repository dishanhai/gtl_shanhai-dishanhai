# 混沌演算｜首次全域同步的消息边界

## 实机发现

在 Windows、Forge 47.4.16 / Minecraft 1.20.1 的隔离 SEALED 存档中，从朝东主控进入终端。候选代码 `4e56369e`，JAR SHA-256 为 `0d3f28358aabee6d19b2bd2f50b50164137d68efec2bf4a2081767f8d043eb76`。本轮覆盖 1440 × 900（GUI Scale 2）、1280 × 960（GUI Scale 4）；当地时间 2026-12-12 11:37:00.044 的客户端聊天日志确认了下列简中原句。现有终端截图不含这条聊天消息，不能当作修后文案的截图。

## 运行依据与改动范围

- `ChaosConstruction.java:1245–1260`：`layout().rift()` 走 `advanceRift`，其余走旧路径。首次达成后，向主控 64 格内玩家显示同一翻译键。接收者不一定是建造者。
- `OrbitalComputation.kt` 的 `advanceSample`：RIFT、SEALED 跳过戴森阶段；旧布局才检查戴森供能。首次完成启动且结算未处于保护状态时才置位，当次供能可满足需求，但不保证有队列或已完成演算。此处指当次采样，不是持续满载的承诺。
- 仅修正 `gt_shanhai.chaos.orbital.first_sync` 的三个文本值。描述共同已证实的条件，致谢指向参与建设的员工，不以收件人身份断言贡献。不改邻近范围、事件、控制、引导、结构、存档、参数、容器及客户端视觉。历史布局仍按原逻辑运行。

### zh_cn（69 → 66 字符）

原文：联合者，混沌演算工程已完成首次全域同步。源核约束、抽取接口、戴森节点与演算集群已接入。万物皆可演算，未来仍由文明选择。感谢你的付出，员工。

新文：联合者，混沌演算工程已完成首次全域同步。源核约束已建立，供能满足当前需求。万物皆可演算，未来仍由文明选择。感谢每一位参与建设的员工。

### zh_tw（69 → 66 字符）

原文：聯合者，混沌演算工程已完成首次全域同步。源核約束、抽取介面、戴森節點與演算叢集已接入。萬物皆可演算，未來仍由文明選擇。感謝你的付出，員工。

新文：聯合者，混沌演算工程已完成首次全域同步。源核約束已建立，供能滿足目前需求。萬物皆可演算，未來仍由文明選擇。感謝每一位參與建設的員工。

### en_us（258 → 251 字符）

原文：Fellow Union Citizen, Chaos Computation has completed its first global synchronization. Confinement, extraction ports, Dyson nodes and computation clusters are connected. All things can be computed. The future remains ours to choose. Thank you for your work.

新文：Fellow member, Chaos Computation has completed its first global synchronization. Core confinement is active and power meets current demand. All things can be computed. The future remains ours to choose. We thank everyone who helped build this project.

待验证实机的字体与换行；字符数不是实际像素宽度。没有增加新的世界观设定、权限或额外贡献记录。

## 定向验证

- 现有轨道结算相关 JUnit 21/21 通过，属于开屏回归的子集，不另加总。JVM 直接驱动服务端结算类，顺序覆盖未加载、零供能、恢复、失去供能及开关再启动。LEGACY 第 1600 Tick、RIFT 与 SEALED 第 1540 Tick 各收到一次触发；三者任务完成数都为 0。返回时旧布局戴森路由掩码为 16777215、交付 24；后两者均为 0，约束场消耗为 2。这是测试输入的结果，不是所有存档的固定时间。
- `python -B .github/check_guidance_text.py` 校验 10,515 个语言键、106 个知识库资源和 93 页 GuideME，0 错误；脚本测试 6/6。繁中原有 3,221 项回退及其他项目的措辞提醒不在此次修正范围，本键三语均直接存在。
- 从开屏版 `e5ca78ca` 的资源复现旧语言二进制后，再编译三项改动。核对新旧内容，仅一个键在三语各变化一次。合成候选 JAR `0372413d1c32ea16273ef3aaf1e32ce9e81d629a35065f6bf640465ac1f27e0f` 的 8,495 项均通过 CRC，其中 8,494 项原始本地记录逐字节相同，仅 `assets/gt_shanhai/text_binary/lang.bin.xz` 改变。此为隔离的资源增量候选，不是全量发布构建。
- 待在未完成过首次同步的独立模板验收新提示、聊天区换行、事件只播一次和不影响机器状态；再进入已经完成同步的存档不应重播。不得用个人存档触发或清除已初始化标记。
