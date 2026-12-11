# 混沌演算全局重构：P01–P04 / G06

基线 `6ba5bc78`。这一批只改工作台表现、客户端读取和归档查询；未改变配方、机器逻辑、结构块、宇宙生成或摘星者。未启动或安装游戏。

| 蓝图 | 代码入口 | 有效证据 | 仍待验证或不支持 |
| --- | --- | --- | --- |
| P01 / C036–C046 / C119–C137 | `ChaosWorkbenchScreen.overview/operatorReading`，`ChaosWorkbenchReadings`，`window` | 同一会话的阶段、条件和采样窗分别显示；未上报／上次／真零不混用；窄版主结论独占一行，可换行 | 三语实际字体和长阶段容量、主操作状态并发、启停回执、多工况宽窄实机 |
| P02 / C100、C104–C106、C254–C260、C291 | `ChaosWorkbenchScreen.observe/details`，`OrbitalTerminalViewport` | 查询从当帧既有光学射线得出且不改变目录锁／相机。目录可锁、可解除；投影标注必须通过同帧可见射线。原初核心保护区可独立于选中对象查询。仅暴露本地标注显隐，不提供伪造的独立渲染图层 | 实际远近星体遮挡、shader/Oculus 可用性、宽窄全屏反向和 GPU 视口连续性；目录锁无新增服务器动作 |
| P03 / C007、C020、C090–C094、C101、C113、C116、C261 | `ChaosWorkbenchScreen.partRows/partFacts/applyGroup`，`ChaosStructureEvidence` | 真实锚点按归档类型分组，显示原始稳定ID；整机分支、端口及吞吐量不归为单节点；按帧布局生成鼠标命中行；没有独立节点控制 | 筛选菜单交给公共 Shell；三语滚动与键盘焦点、宽窄布局、无读取信息和断线实机 |
| P04 / C002、C027、C030–C032、C041–C051、C100–C112、C248–C250、C273–C276 | `ChaosWorkbenchScreen.engineering/drawCorePlan`，`OrbitalCoreSection`，`OrbitalTerminalStructure`/`OrbitalTerminalMesh` | 新封闭层用实际归档推导 Y+32 工作层、取可见墙跨度、6 个 C/R 房位、4 个本层锚点和唯一入口。门位相对归档方向由坐标推导，展示前按真实朝向变换；旧 Rift 不补出封闭剖面。分组、截面、隔离、Pick 共享已递交的模块集合，渲染切换前禁止拾取旧几何 | 上层图为归档范围、不是实体测绘；未提供任意块远程控制。实机 T15 全部仍需复查 （含归档失败、投影和旋转后定位） |

定向验证：隔离 JDK 21 / Kotlin 2.2.21 对以上改动及对应 Screen 编译通过；JUnit `OrbitalCoreSectionTest`、`OrbitalTerminalMeshTest` 合计 6/6。测试加载实际 3 版归档数据；四朝向、唯一出入口、旧开放结构、双模块近远同轴、切面与空集合受覆盖。前后帧时序、实机画面、性能和完整构建均未验收；不能根据这些单测宣称无雪花、不会跳变或完成 T15。`OrbitalTerminalLifecycleGlTest` 已调整已提交模块集合断言，不属于上述 6 项。

## 接棒范围：P05、P06

| 蓝图 | 实现及证据来源 | 已覆盖 | 仍待验证 |
| --- | --- | --- | --- |
| P05 / C052–C053、C090–C099 | `ChaosWorkWindowPage.energy/energyBuffer/currentSpend`，`ChaosWorkbenchScreen.resourceFlow/windowBand`，服务端 `OrbitalWorkWindow` 及独立控制器快照 | 四项读数以宽 4 列／窄 2×2 展示。分开陈列配置抽取上限、作业缓存、窗前→窗后和实际窗口支出；仅有同窗完整当前支出才画比例。旧轨道输运量子与内部能量明示不同单位，重复的路由支出不加总 | 宽窄视觉、预热供能、真零读数、历史窗和实际运行窗口复拍 |
| P06 / C054–C060、C088–C089、C090–C102、C118、C261–C263 | `ChaosWorkWindowPage.branches/head/settled`，`ChaosWorkbenchScreen.schedule/scheduleDetails/sampleChart`；真实工作窗、队首游标、控制回执和同会话采样缓存 | 算力／供能／请求／实际分列，区分队列空、游标未上报和 0/64；记录本窗结算、队列变化、窗口起止、相关端口和最后一次算法版本。负载图只连接相邻机器窗口，少于两点不画趋势；不新增调度行为 | 真实换样和游标归零、稀疏图表 hover、长计数、多语言和所有控制回执实机。详细回执沿用关联请求与现有证据，不新增持久历史 |

`ChaosWorkWindowPageTest` 5/5 覆盖缺失／历史／真实零、预热、当前缓冲、Long 精度、队首三种状态及图表缺口；这些 NBT 是明确的测试夹具，不是当前机器工况。追加本批后，小内存隔离 Java/Kotlin 编译和上述两个归档／拾取测试共计 11/11；未完整构建、未打开 Forge、无性能对照。
