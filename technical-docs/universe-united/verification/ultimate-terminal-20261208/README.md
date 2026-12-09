# 山海终极终端 · Forge 实机证据

这里是历史候选的验收摘录，不是下载页，也不代表当前整合分支已复跑。两份历史候选 JAR、完整逐帧日志和未列出的画面未上传。以下 SHA-256 是隔离实例实际加载的 JAR 哈希，不是 Actions ZIP 哈希。

| 样本 | 加载的 GTSH JAR SHA-256 | 可核验场景 |
| --- | --- | --- |
| 原版工作区（`4379528d` 加既有本地改动） | `d72ab2643e564dc6ed28f94a12664c2e226e3e4eb15e7855bbefa383c2a42e38` | [原版施工设置](baseline-construction.png) |
| 第一阶段候选 | `e8089b514136306e03a4cf955b0097362535a070f268ede6144ad3cdbf0d19e3` | [施工](phase1-construction.png) · [生存扫描回执](phase1-scan-report.png) · [作为第二阶段受控基线的施工画面](phase2-control-phase1-construction.png) |
| 第二阶段候选 | `97a6c9f38d52202389a9db443348290f8e20c225203506587719c5ebc2b512f7` | [施工](phase2-construction.png) · [GUI Scale 4](phase2-scale4.png) · [生存扫描回执](phase2-scan-report.png) · AE 节点[可用](phase2-ae-available.png)与[移除后不可用](phase2-ae-unavailable.png) |

两阶段使用 Forge 1.20.1 与隔离测试世界。扫描是既有的手持终端左击控制器入口；画面是集成服务端回执，不是新增扫描操作，也不是实际施工或专服验收。AE 两张原图仅证明节点核验状态变化，不证明下单、取料或回收。

## 第二阶段受控性能与动效

- RTX 4060 Laptop GPU、1440 × 900、GUI Scale 2、120 FPS 上限、8 GiB 堆，关 VSync 并取消失焦限帧。同场景顺序对照：[第一阶段汇总](before-controlled-summary.json) → [第二阶段汇总](final-summary.json)。两份汇总的 `fps` 为回调间隔推算，不是显示器实测 FPS。
- 受控样本首开调用 24.00 → 21.55 ms，每包仅一次。施工静置帧间隔 P95 为 10.33 → 10.32 ms；连续切页 P99 为 11.24 → 13.70 ms。后者并未改善。该结果不能替代第一阶段另一次首开回退记录，也不推断整合分支性能。
- [GPU 汇总](final-gpu.md) · [分场景 GPU/CPU CSV](final-stages.csv) · [SHDT 动效补采](motion-recheck-report.md)。动效补采通过 `motion --gate complete`，11 项断言、9 项观察到运动、2 项预期静止，零采样缺口。另有个别长间隔；门控通过不等于无掉帧。

保留原始 PNG 像素，未重制截图。CSV 只转为 UTF-8 供浏览。Git 中的归档字节（文本使用 LF 换行）见 [SHA256SUMS](SHA256SUMS)，更多口径及未验项见[原测试说明](../../../ultimate-terminal-ui.md)。
