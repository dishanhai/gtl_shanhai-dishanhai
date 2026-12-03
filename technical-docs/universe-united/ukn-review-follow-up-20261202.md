# 知识中枢图谱与上下文修复

- [图谱阅读器](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt)和[档案导航](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt)在目标不可用时保留图谱，并显示已有的本地化状态提示。可用目标沿用原有跳转。
- [思维导图编译](../../src/main/kotlin/com/dishanhai/uge/GraphDocument.kt)先保留显式锚点。自动编号遇到已保留 ID 时追加后缀，避免覆盖节点或生成错误自环。同一章节的重复条目仍可分别显示。
- [上下文查询](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeAccessContextManager.kt)以索引键与完整语义目标识别悬停和缓存。同一 SVG 的不同部件各自读取反向引用。

## 验证

- [思维导图回归](../../src/test/kotlin/com/dishanhai/uge/GuideGraphDocumentTest.kt)在旧产物上复现节点丢失。修复后 Forge 隔离 Gradle 定向测试 47 项通过。
- JVM 探针验证缺失档案和章节的导航返回失败，并验证两个 SVG 部件各自取得对应档案，返回原部件时复用该部件的缓存键。
- 文案检查 0 个错误，检查器测试 6 项通过。新增的[图谱客户端用例](../../src/test/kubejs/ukn_graph_acceptance.js)通过 JavaScript 语法检查，游戏交互仍待复测。
