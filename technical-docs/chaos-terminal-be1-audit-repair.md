# 混沌演算终端 BE‑1 审计修复

## 源码与制品

- 选定界面基线：`00865801ebd4c23605f2c6eecf40e77dd7a4b7e5`（BE‑1）。
- 修复源码：`ac1e9df072f92142a1e097f64c2b8885e787df31`。
- 隔离 Forge 候选 SHA‑256：`93aacda8ed68a5948c0aeb25d886e6339d45791d30de37d59b42f702a564139f`。在此前验证过的 BE‑1 候选上定向编译 Java 21 / Kotlin 2.2.21，并用 Forge Renamer 做 SRG 重映射；不是新跑完整发布 Gradle。
- 8,261 个 ZIP 条目与原 BE‑1 完全相同，其中包括 D 版星空的八个 shader/include/星表资源。没有修改网络协议、服务器机器代码、控制权限或产能；没有合并星空种子候选。没有推送、安装到原游戏实例或发布。

## 修复

| 优先级 | 修复 | 代码入口 |
|---|---|---|
| P1 | 预览的帧缓冲创建、调整尺寸和销毁均独立保留调用方 READ/DRAW FBO 与活动 2D 纹理；不恢复已经被销毁或重新分配的私有对象。内外嵌套目标的异常退出也恢复借用状态。 | `RenderTargetBindings.java`，`OrbitalTerminalViewport.java`、`OrbitalTerminalTargets.java`，`ChaosWorkbenchScene.kt` |
| P2 | 总览控制回执在操作区域上方显示，使用原本的服务端验证和回执文本。确认请求不代表已经生产；超时明确未确认且无自动重发。 | `ChaosWorkbenchScreen.kt` |
| P2 | 近期权威包中的成形状态与启用许可，区别于已过时/不存在的机器采样。计算台不把未报告的值当成 0，也不把当前成形“否”误写成历史。 | `TerminalTelemetry.java`、`ChaosWorkbenchReadings.kt`、`ChaosWorkbenchScreen.kt` |
| P2 | 故障定位先清轨道筛选、切面、隔离、锚点图和列表滚动，再切页、恢复三维机位及聚焦真实故障对象。 | `ChaosWorkbenchScreen.kt` |
| P2 | 锁定、下一天体、复位和普通进入全屏须等当前种子与视窗的真实合成帧；全屏返回始终可用。 | `ChaosWorkbenchScene.kt`、`ChaosWorkbenchScreen.kt` |
| P3 | 当前终端会话的减少动效选择不再被画面重建覆盖，关闭终端后仍依全局设置。 | `ChaosWorkbenchScreen.kt` |

## 测试

- 原版在同一 RTX 4060 Laptop 隐藏 OpenGL 上可复现：释放私有预览后两个独立调用方 FBO 都变成 0，并清空借用纹理；新版本保留。实际 OpenGL 2/2，包括一次真实调整尺寸后主动让作用域异常退出，检查未恢复淘汰 ID、独立读写 FBO 及活动纹理正确、无 GL 错误。
- 定向无窗口 JVM 28/28，涵盖未成形最新快照、过期数值、空心跳、真零和未报告、拒绝/冲突/过期/限流/超时不重发、真实结构网格及 D 星表。文案检查 0 错误。
- 完整 GUI 轮 B：Forge 1.20.1 / 47.4.16，RTX 4060 Laptop，默认 LDR，简体中文，1440×900 和 640×480（GUI Scale 2），真实进档点击主控。90 步通过，包括原 58 项主流程、真实 STOP→APPLIED、START→APPLIED、拒绝与 revision 冲突的服务端及客户端同 ID 回执、全屏画质 OFF 仍可退出、恢复画质重新形成当前帧、另一个现实未成形主控显示当前“否”及不可观测。实机截图显示已接受启动请求时机器仍可处于停机流程。已核对独立存档，非原实例。
- B 中两项 GUI Scale 3 失败源于测试脚本将 Rhino 的 Double 传给原生整数配置，未触发目标缩放；真实从 640×480 返回 1440×900 后减少动效保持住。
- 专项轮 C 19/19：同一个候选，从实际 Window 的 GUI Scale 2→3→2（实际逻辑 720×450→480×300→720×450），界面显示动效关闭，切换后保持。隔离世界挪掉一个本来完好的捕获端口后，服务端报告真实方块故障；点击“定位部件”跳回轨道三维页，原有主控筛选、切面及锚点图被重置，选中真正的捕获端口 `capture_0`，图上显示“筛选：全部”和“捕获端口”。B/C 游戏进程都正常退出；3,276 次合计焦点检查，零次进入前台。
- 两轮实际游戏均未见 GL INVALID 或渲染类链接错误；这不是长期性能 A/B。

## 验收中发现并追加修复的三语问题

工程档案 → 工具 → 默认玻璃材质曾直接显示语言键。BE‑1 的按钮调用是 `materialFlat` 或 `materialGlass`，原资源和原 JAR 实测都缺后者；现有分层键并非这个控件请求的键。

独立提交 `3f5877918d107ab2a5ed28a36227fbdc9868f968` 仅在三语新增 `materialGlass`：简中“材质：光学玻璃”、繁中“材質：光學玻璃”、英文“Surface: optical glass”。原纯色项不变。

经过真实 `CompileGtsTextAssets` 编译、GTL1/XZ 数据回读及标准 `TextAssetPack.openBuiltin("lang/{locale}.json")` 读路径，旧 JAR 3/3 缺键，新 JAR 3/3 正确并保留对照纯色项。最终隔离资源补丁 JAR（未重新启动游戏）SHA‑256 为 `1c7ae603bca0ed642edc924c029da9dacfbdb52323454d8020cb27c6717338ad`；与实机候选相比只替换 `assets/gt_shanhai/text_binary/lang.bin.xz`，无源码类差异，也没有把 JSON 写回 JAR。文案检查 10,270 个键、106 个知识中枢资源、93 个 GuideME 页面，零错误。

## 限制

- 默认 LDR，没有开启 Oculus 光影包；未验证 Oculus 最终合成、独立专服、多客户端或长时间性能。只陈述已测结果。
- 超时与“不重发”是定向状态机测试，未在人为破坏真实网络的情况下声称复现。读写 FBO 故障由真实独立 GPU 上重现；未在真实世界中把一台未成形主控在线建成完整机器。
- 实机截图均为实际 Forge 捕获，未贴入渲染示意图。发布、安装和主工作区操作不在此轮范围。
