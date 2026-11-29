# 专案变更记录

## 2026-11-29 · 4.9.5.Alpha.1

- [文明档案资源](../../src/main/resources/assets/gt_shanhai/engineering/civilization/) 提供 8 章 56 条记录，主题包括文明起源、八套理论、八项协议、设备档案与无限时代伏笔。
- [资源重载](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/starlifter/CivilizationArchives.kt) 按命名空间读取档案并校验编号与状态。[终端工程档案](../../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.java) 使用已有遥测解锁条目，不新增存档结构。
- 简体、繁体、英文的新增档案翻译键对齐。既有简中与英文工程名称保留注册 ID。现有传承文本使用 `UU-P03-INHERITANCE`，奖励账本及概率沿用生产逻辑。
- [全屏配方预览](../../src/main/java/com/dishanhai/gt_shanhai/integration/jei/AdaptiveRecipePreview.java) 从页面根调用工作区已有的工程配方场景。普通 JEI 和全屏预览共享同一套场景，配方布局在场景上绘制槽位与边框。
- 建档覆盖总体设计、工业、视觉和后续阶段，既有基准见 [工程体系记录](../universal-united-engineering.md)。

### 验证

- Forge 1.20.1 `4.9.5.Alpha.1` 独立构建通过。36 项 JUnit 定向测试全部通过，覆盖文明档案、现有工程目录、采集余额、传承恢复、并行上限与配方布局。
- 发行 JAR 通过 ZIP 完整性检查。8 个档案资源和三语语言文件与源文件逐字节一致，56 条档案均已打包。发行包与同轮 `reobfJar` 一致，SHA-256 为 `8f6863e6e066004f62e31ca048e31e455e00bc1691b80bcf55c475e2e46cbdba`。
- 专案 14 份 Markdown 的 34 个本地链接通过检查，三种语言各 134 个文明键完全对应。
- 隔离 Forge 实例以 `zh_tw` 进入摘星者测试存档。实际右键已成型控制器，打开「工程檔案 → 文明」，确认文明概述、成型后开放的条目、繁中正文和 1/8 到 2/8 的章节切换。游戏退出时完成存档，进程已结束。
- 首次客户端启动在原生 `glfwPollEvents` 崩溃，重试进入游戏。复测发现启动早期字形图集缺少繁中品牌字符，已记入项目待办。全屏配方实机、档案完整键盘操作和 SHDT 性能对照仍待验收。
