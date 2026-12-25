# 千载星辰科技树 · 玩家心智模型与编辑式界面修订

日期：2026-12-20  
范围：GTSH Forge 1.20.1 的千载星辰科技树、三语研究名称、桌面端科技树面板和离线设计原型。

## 目标与基线

本轮以玩家先回答「我想改善哪一种工作」为路径组织原则。研究节点的稳定 ID、前置关系、费用、作业门槛和服务端存档语义保持不变。视觉基线是仓内 `design/millennium-research/index.html` 离线原型，真实游戏控制页在 GUI Scale 2、4 的现场截图仍待补录。

## 命名与路径

三条支路改用结果导向的名称。

| 支路 | 起点 | 两个分支 | 汇合 |
| --- | --- | --- | --- |
| 发电节料 | 发电节料基础 | 氦燃料回收、氧燃料回收 | 发电回热汇合 |
| 算力供给 | 算力链路扩容 | 发电增算、合成增算 | 算力共享汇合 |
| 合成效率 | 合成节拍基础 | 氘合成加速、氚合成加速 | 等离子回收汇合 |

详情面板把直接前置和作业门槛放在效果说明之前，玩家可以先判断下一步是否可达，再阅读数值变化。起始节点显示可直接研究状态。路线提示沿用既有稳定 ID，不改变旧档案的解锁记录。

## 编辑式界面修订

- 面板使用温暖的深色纸面、陶土色焦点和低对比边界，减少霓虹渐变与厚重阴影。
- 标题使用衬线字，操作和数值使用无衬线字，形成标题、路径、结果的阅读层次。
- 选中支路、键盘焦点和操作按钮均保留可见焦点环，窄屏和高对比模式继续沿用原入口。
- 设计原型、Atlas 资源和三语资源同步使用同一组玩家可理解名称。

## 受影响文件

- `MillenniumTechBoard.kt` 和 `MillenniumTechGraph.kt`
- `src/main/resources/assets/gt_shanhai/lang/{zh_cn,zh_tw,en_us}.json`
- `design/millennium-research/index.html`
- `design/millennium-research/README.md`
- `design/millennium-research/atlas/{atlas.js,assets.js}`

## 已验证与待验收

- 三语 JSON 可解析。
- `python -B .github/check_guidance_text.py` 完成，错误数为 0。输出中的历史文案提示属于既有审阅项。
- 定向 Gradle 测试通过，覆盖 `MillenniumTechTest`、`MillenniumTechBoardTest`、`MillenniumTechProjectionTest`、`MillenniumResearchChartTest` 和 `MillenniumTechMediaTest`。
- 尚未在真实 Minecraft 客户端加载候选 JAR，GUI Scale 2、4 的截图、键盘操作和服务端回执仍需现场验收。
