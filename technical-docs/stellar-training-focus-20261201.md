# 恒星工程实训操作指引

## 现场现象

结构认证开始时，实训台显示「选择目标节点」。进入科技树后，如果目标还没有出现在视口，指引会亮起搜索框，步骤也仍然显示「选择目标节点」。员工无法从这两处得知要输入的名称。实训台与科技树共用的遮罩另有一处问题。只有第一个动作框能透出原画面，任务说明、并行调节的其他可用控件以及关联读数会和背景一起变暗。

## 修正范围

| 位置 | 变化 |
| --- | --- |
| [实训台与任务文本](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt) | 目标名称来自课程节点和科技树已有翻译。认证实训台先给出「选择『T0 综合结构认证』节点」。并行调节等步骤同时标记允许操作的控件，保留任务说明、相关遥测和可用的停机入口。说明按面板宽度换行，超出可见高度时可滚动阅读。 |
| [科技树指引](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt) | 节点离开视口时显示「在搜索框输入『T0 综合结构认证』，定位目标节点」。科研练习给出「星核矩阵」并同时标记可见目标节点，图谱通用搜寻课提供同一名称作为示例。指引可换行，与过滤、提示、演示和暂停控件分开。窄窗口中的详情栏从指引下方开始，详情、结构诊断和返回科技图的指引跟随当前入口。 |
| [焦点遮罩](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingPresentation.kt) | 遮罩按所有需要保留的可见区域计算。框线区分主操作和相关操作，任务说明及读数留在正常亮度。相交或相邻区域共用一次遮罩，超出可见范围的部分裁切。 |
| [简中](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json)、[繁中](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json)、[英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json) | 搜寻步骤从「使用搜索」补充输入对象。新增查看详情、返回实训台和图谱手势相关提示。节点名称沿用各语言的界面标签。 |

课程目标、模拟回执及独立考核仍使用原有事件及完成条件。本次没有新增世界观设定。

## 验证

- 文案脚本扫描 8,982 个语言键、40 个知识中枢资源和 93 个 GuideME 页面，0 个错误。文案脚本的 6 项单元测试通过。
- [遮罩回归测试](../src/test/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingFocusTest.kt)逐点核对相交、相邻和裁切区域，检查每处背景绘制一次、每处重点区域保留原亮度。
- 使用 JDK 21 和 Gradle 8.8 编译并重新混淆 Forge 1.20.1 验证包。38 项定向测试通过，覆盖实训课程、会话、施工视口、遮罩、结构认证、正式科研布局和三语资源包。课程测试改用内置文本包读取语言文件，并检查搜索指引中的节点名占位符。
- Forge 47.4.16 隔离客户端的简中实机测试通过 8 项断言。确认目标离开视口时搜索框及认证名称可见，输入完整名称能选中认证节点并进入结构诊断，两个并行控件可操作，实训前后正式科研账本一致。在 GUI 缩放 2 和 4 的画面中核对了[认证搜索](../tmp/stellar-training-focus-qa/client/screenshots/focus-certification-search-narrow.png)、[科研目标与搜索框同时高亮](../tmp/stellar-training-focus-qa/client/screenshots/focus-research-search.png)及[并行说明的完整换行](../tmp/stellar-training-focus-qa/client/screenshots/focus-parallel-controls.png)。客户端和集成服务端正常退出。
- 最后一轮常规构建遇到配方迁移编译缺少 `MigratedKubeJsRecipes`。隔离验证包使用上一次成功生成且哈希一致的配方归档，验证时仅跳过 `compileGTRecipeArchive`。验证包 SHA-256 为 `301D9C74039DACD741AC7EF98D4331AE73E6E92E80E70E73C5C8E7E028FBE2FE`。
