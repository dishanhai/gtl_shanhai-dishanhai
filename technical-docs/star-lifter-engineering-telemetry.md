# 摘星者 · 恒星工程终端遥测

## 原生基线和可复验入口
- 本地 GTSH/Forge 1.20.1 原始提交 `4379528df3f62ea8d16084e53eb3035a6b8f2cb6`；134 个已有变更/未跟踪路径逐文件 SHA-256 相同的隔离快照 `08fa674084b9002e6c71cf513ed0bb659a27e5fe`。不覆盖原工作区、不改机器配方、结算、准入、判定、权限和绑定规则。
- 主控交互 → `StarLifterControllerMachine.createMainPage` → `StarLifterTerminal` 原 LDLib 容器 → 展开全屏 → `StarLifterTerminalDisplay` → `StellarWorkbench`。总览、恒星、开采、共鸣、诊断、控制、画质和星源页保持。UUK 焦点/操作坞/玻璃/弹窗/布局继续使用；同一菜单保留服务端验证与操作回执。
- 两张参考原图均为摘星者：总览四环梁体标注、恒星视图近距命中。旧版隔离游戏存档中的截图还可追溯到 Alpha.2 `950b069ad5b66cb5c0548681e4b2f9f91d3c1973db47b708c62487cb1bd32282`、中文 GUI Scale 2；不是当前改动前后同版 A/B，也不是本轮候选验收。
- `StarLifterTerminalSync` 菜单内比较 NBT 组，只发变化。进度最多每4 tick复取，结构与共鸣每10 tick，科研大组随页面订阅。原 `StellarTerminalHistory` 的48点为客户端打开期间采到的进度，不是产量。原 `StellarOperatingHistory` 的512条在弱引用客户端缓存，不是权威持久事件。
- `StellarWorkbenchScene`、`StarLifterTerminalPreview` 共享真实材质、恒星着色器、相机矩阵和深度拾取。终端关闭清理独占缓冲，保留共享资源。视界外绝不把屏幕标签当成被观测的三维对象。

## 字段映射（第0阶段）
|字段/范围|分类与权威来源|边界/单位|
|---|---|---|
|工程定位、编号、状态、许可|实值：维度 + 控制器 BlockPos；evolution.star 识别恒星，不等于机型铭牌|区分 UUHI-STC-001/R01 机型、设备坐标键和星体 UUID|
|科研/运行/结构条件/授权|实值：summary.stage, operating, authorizationStage, certifiedStage；progress ledger；status.canControl|未激活不显示虚构 T0，操作只读与机器开采许可分开|
|原始/当前/可开采/已消耗储量|实值/派生：StellarReserve.original/remaining/accessible/extracted；分层原始值和剩余值|自然/人造恒星有限储量；单位 SU，全精度 BigInteger；经典模式不捏造初始储量|
|科研点、累计投入、目标费用、并行、收益|实值/派生：ledger.available/spent、stage.cost、site.lastParallel、configuration.parallel、stages.parallel、comparison 的 trace|最近结算结果可能为 0；不冒充当前可用容量；下一阶段成本不等于完全就绪|
|进度、时长、剩余刻|实值：ActiveHarvest.progress/duration 或 GT recipe logic|刻是模拟时间；不把停机/等待换算成确定墙钟 ETA|
|能耗、输入功率、产量|理论：configuration.recipe.energy × 并行；实值：从本机能源与无线能源取得的收到回执、提交到生产账的 EU、实际端口收货的 items/mB|实际电力不能读库存差推算；配方产物不等于已导出；异单位不能相加|
|累计批次、运行时数、成功/中断、事件|已有 stock.sequence 和上次账本回执；新增有界 Site.TerminalObservations 账户，分别计成功结算/实际推进刻/输出端口回执/观察到的工程事件|老存档记录从安装后起算，不伪造历史；观察空档保持断点|
|增长、趋势、寿命|派生：同域连续权威样本，实际可见周期及本星消耗|停机、样本不足或不连续不预测；多星网络消耗不冒充本星消耗|
|恒星分类/身份/演化|实值：Star.id/typeId/artificial、视觉谱型；真实分类来自规则|质量/半径/温度/光度/磁场没有机器传感器，不据贴图或谱色生成“实测”|
|星环相位/角速度与材质|模拟姿态：StarLifterGeometry.RINGS + 实际展示的 ringTicks；真实材质：StarLifterInstallation.materials 按映射槽和扇区汇总|不把同一个全环负载百分比变成四个独立传感器；标准示意与实物材质分开|
|结构/角色/认证/故障位置|实值：structure group、StellarStructureTiers、StellarEngineeringCertification；服务端首个失败方块坐标、实际/预期类型|聚合角色认证不是每环独立认证，首错不是全量缺件清单|
|共鸣绑定、节点/增益|实值：StellarResonanceLinks.endpoint、原生星源网络目标及规则修正|共鸣可选项不算停机原因；只显示已有操作入口|
|GPU/显存/渲染分段、FPS|FPS 来源 Minecraft；SHDT 分段使用 StarLifterProfile GL 查询；整体设备显存没有通用查询|不能将缓冲附件大小当设备总显存；没有采样则未获取|
|服务器采样、往返延迟、TPS|原生菜单心跳/世界刻，平均服务器 tick ms；客户端接收时间|往返延迟或实际 TPS 无对应观测时不算；MSPT 不是 TPS|

## 运行、同步和可用性

- 原生机内嵌窗口保留机器开停、原生配方与诊断入口。展开后仍处于同一个 LDLib 容器，不额外建立设备控制通道。
- 新账簿属于独立进化工程。没有关联工程的经典模式继续显示原本 GT 配方、进度与结构信息；不借其他恒星的数据补足历史、开采寿命或功率。已标注「未观测」不能理解为数值为零。
- 每个站点存 48 个采样点和 48 条事件，取 100 个已加载世界刻为标准窗口。工程窗口初次订阅读取有界快照；后续按单调序号同步新行。关机、重新载入、观察中断或时间回退不会按时间插值出曲线。服务端每 20 tick 发送来源时刻和 MSPT（有接口时），不是常驻客户端轮询。
- 成本与实际计量分开：先从实际启用的配方取得每作业 EU、配置并行、有效预算并行及需要的模拟 tick 数，然后按 item/mB 分开给预算值。真正的入电、确认消耗、实际导出和本星 SU 减量必须持对应服务器回执。计算单星情境时公用原结算账本的非线性阶梯及舍入；不推断外星参与率。
- 空间标注遵循当前画面相机、实际星环与拾取深度。四个可组合通道分别是星环编号、恒星标识、经安装采样的材质级别和结构系统返回的首个故障位置。恒星量热、磁力线、逐管路能流/物质流及每环独立压力传感器尚无数据，不渲染假值。环速与相位标明视觉模拟。纯净模式不绘制空间标签。
- 可用的终端分段为预览、环体、恒星与合成的真实异步 GPU timer 回执，以及 HUD 与 Shell 的 CPU 提交时间。使用 `-Dgt_shanhai.starLifter.profile=<csv绝对路径>` 打开现有采集；`-Dgt_shanhai.starLifter.profileStride=8` 为采样间隔；可另设 `-Dgt_shanhai.starLifter.profileTerminalOnly=true` 仅采原生全屏页面，并按真实活动页面和密度标记。切换实例丢弃迟到的旧回执，超过两秒不当当前读数。未采到显示「暂无采样」；GPU 显存不可从 FBO 大小反推。
- 原生科技树/认证、配方、共鸣及控制入口仍由底层角色权限检查；只展示已知端点和现有连接，未绑定的可选增益不是机器故障。物理参数如磁场、光度、质量等，既无机制传感器也未定义模拟模型，因此未制造「估计值」。

## 验收状态
真实游戏截图及硬件性能须用隔离实例运行并记录版本、实际视角、状态和 GUI Scale；未通过前不得将开发快照称为发布候选。原有工作台操作、三种信息密度和首次形成/解绑等场景也需单独验收。
