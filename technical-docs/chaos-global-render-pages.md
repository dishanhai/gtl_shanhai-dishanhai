# 混沌演算全局重构：P01–P04 / G06

基线 `6ba5bc78`。这一批只改工作台表现、客户端读取和归档查询；未改变配方、机器逻辑、结构块、宇宙生成或摘星者。未启动或安装游戏。

| 蓝图 | 代码入口 | 有效证据 | 仍待验证或不支持 |
| --- | --- | --- | --- |
| P01 / C036–C046 / C119–C137 | `ChaosWorkbenchScreen.overview/operatorReading`，`ChaosWorkbenchReadings`，`window` | 同一会话的阶段、条件和采样窗分别显示；未上报／上次／真零不混用；窄版主结论独占一行，可换行 | 三语实际字体和长阶段容量、主操作状态并发、启停回执、多工况宽窄实机 |
| P02 / C100、C104–C106、C254–C260、C291 | `ChaosWorkbenchScreen.observe/details`，`OrbitalTerminalViewport` | 查询从当帧既有光学射线得出且不改变目录锁／相机。目录可锁、可解除；投影标注必须通过同帧可见射线。原初核心保护区可独立于选中对象查询。仅暴露本地标注显隐，不提供伪造的独立渲染图层 | 实际远近星体遮挡、shader/Oculus 可用性、宽窄全屏反向和 GPU 视口连续性；目录锁无新增服务器动作 |
| P03 / C007、C020、C090–C094、C101、C113、C116、C261 | `ChaosWorkbenchScreen.partRows/partFacts/applyGroup`，`ChaosStructureEvidence` | 真实锚点按归档类型分组，显示原始稳定ID；整机分支、端口及吞吐量不归为单节点；按帧布局生成鼠标命中行；没有独立节点控制 | 筛选菜单交给公共 Shell；三语滚动与键盘焦点、宽窄布局、无读取信息和断线实机 |
| P04 / C002、C027、C030–C032、C041–C051、C100–C112、C248–C250、C273–C276 | `ChaosWorkbenchScreen.engineering/drawCorePlan`，`OrbitalCoreSection`，`OrbitalTerminalStructure`/`OrbitalTerminalMesh` | 新封闭层用实际归档推导 Y+32 工作层、取可见墙跨度、6 个 C/R 房位、4 个本层锚点和唯一入口。门位相对归档方向由坐标推导，展示前按真实朝向变换；旧 Rift 不补出封闭剖面。分组、截面、隔离、Pick 共享已递交的模块集合，渲染切换前禁止拾取旧几何 | 上层图为归档范围、不是实体测绘；未提供任意块远程控制。实机 T15 全部仍需复查 （含归档失败、投影和旋转后定位） |

定向验证：隔离 JDK 21 / Kotlin 2.2.21 对以上改动及对应 Screen 编译通过；JUnit `OrbitalCoreSectionTest`、`OrbitalTerminalMeshTest` 合计 6/6。测试加载实际 3 版归档数据；四朝向、唯一出入口、旧开放结构、双模块近远同轴、切面与空集合受覆盖。前后帧时序、实机画面、性能和完整构建均未验收；不能根据这些单测宣称无雪花、不会跳变或完成 T15。`OrbitalTerminalLifecycleGlTest` 已调整已提交模块集合断言，不属于上述 6 项。
