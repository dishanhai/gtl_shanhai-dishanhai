# 寰宇联合集团 · UKN 输入与知识工作空间重构

适用版本为 Minecraft 1.20.1、Forge 47.4.16、Jade 11.13.3。前期验证使用 SH-Better-UI 1.0.14，最终工作区将依赖声明升至 1.0.15。验证使用独立测试存档。

## 原因与实现

| 范围 | 实现与行为 |
| --- | --- |
| 原生光标与返回栈 | Forge 47.4.16 的 `pushGuiLayer` 直接写 `Minecraft.screen` 并初始化组件，跳过 `Minecraft.setScreen` 中的 `MouseHandler.releaseMouse` 和按键释放。`KnowledgeScreens` 在世界使用原生入口，从活动界面使用 Forge 叠层。世界索引选择器进入档案时替换首层。容器和机器界面仍由原 Forge 叠层恢复。 |
| 上下文 | `KnowledgeAccessContextManager` 每客户端刻解析活动目标，记录来源 Screen、世界身份、物品槽身份与内容、语义键和代际。任何活动 Screen 都终止世界解析。未命中 GUI 目标、文本输入、确认框、失焦及资源重载都会使旧目标失效。索引查询按语义键缓存，资源版本和扩展注册变更清缓存。 |
| 快捷键 | 采用 Forge `KeyMapping` 和独立冲突上下文，游戏选项可重新绑定、解除和重置。旧的默认 K 一次性迁移至 Alt+Home，旧配置显式选择的 Shift+D 或 D 转入标准绑定。当前整合包中 Oculus 使用 K，JEI 使用 U，多个模组使用 G，Alt+Home 在测试实例的绑定中没有重合。第三方绕过 Forge 注册的绑定需要实测。 |
| 长按 | `KnowledgeHold` 使用单调时钟和同一套状态机。在目标、修饰键、阈值或绑定变化时取消当前按压，释放主键后才允许下一次。普通世界 D 输入由 Minecraft 自己处理。高频渲染回调只呈现状态。 |
| 目标提示 | 物品提示追加至 Forge Tooltip 的测量与排版阶段。世界提示支持 Jade 底部、左右安全区、顶部侧边和百分比位置，可切换极简、按住显示或隐藏模式。HUD 使用 UUK 的 GUI 坐标与定位，考虑热栏和准星、状态图标、聊天区域、BossBar、Jade 与通过 `registerHudRegions` 注册的边界。启用 F3 时隐藏独立提示。Jade 已绘制入口时抑制重复 HUD。 |
| 配方查看器 | 保留 JEI 的配方和物品解析，补充 EMI 悬停与配方来源及 REI 悬停物品解析。两种可选 API 在 Forge 客户端注册时检查，API 不可用时记录原因。依赖接口分别核对了 EMI 1.1.22 与 REI 12.1.785。 |
| 工作空间 | `StellarEngineeringArchive` 采用分层导航、顶部搜索与历史收藏、可拖拽侧栏、宽屏目录及窄窗口独立目录。`ArchiveGuidePage` 提供档案头、实际物品图标、引用、分级标题和声明驱动的视图导航。归档信息集中在文档头，三语摘星者文档共享原有锚点和索引。 |
| 多模态与滚动 | 保留图、流程、蓝图、标注及采集演示。产品结构加入同一投影实例的全屏切换，照常恢复拖动前状态。正文和左右导航共用 UUK 的 `VerticalScroll`、`SmoothVerticalScroll` 与可见块裁切，滚动条支持拖动取消。富文本字号缩放同时变换命中、链接与选择坐标。 |
| 大数遥测 | GTLAdditions 无线能源终端通过 Jade 发送的 `totalEu` 原本为无损字节数组，但展示分支对余额和电压等效量做了 `doubleValue()`。新增客户端适配，在余额超过 53 位及等效量变为非有限值时使用原始 `BigInteger` 生成紧凑表达。归墟能源链路原本已使用 `BigInteger` / `BigDecimal`，补充 `1e309` 与 `2.5e309` 的回归断言。 |

## 验证记录

- 对照版 `4.9.5.Alpha.3` 在独立 Forge 存档中实际复现。`/ukn` 返回接受且档案 Screen 存在，`MouseHandler.isMouseGrabbed()` 仍为 `true`，GLFW 模式为 `212995`（`GLFW_CURSOR_DISABLED`）。日志位于 `tmp/ukn-rework-baseline-v2/logs/latest.log`。
- 首轮改动实机验证了 `/ukn` 显示原生指针、Esc 恢复世界鼠标捕获、导图深链接、全屏和同实例恢复。保存了 1152×740、1280×720 和 1920×1080 的界面截图。该轮脚本在世界目标造景时遇到 Rhino 的 `Vec3` 字段与方法名称冲突，后续上下文验证使用显式方法。
- 在 `candidate-v5` 完成 32 项 Forge 客户端断言。实测覆盖准星目标、Jade 底部提示、进入背包后清除世界提示、空索引物品拦截回退、有效物品 Tooltip、多索引数字键选择、返回原背包、持键不重复打开、目标切换取消、聊天输入、普通 D 右移，以及世界重绑长按和 Esc 恢复。夹具在真实游戏窗口中驱动 Forge 扫描码与原生鼠标回调。日志位于 `tmp/ukn-rework-candidate-v5/logs/kubejs/client.log`。
- 实机截图中的两条知识入口均可读。`ukn-world.png` 显示 Jade 底部一行并且没有独立 HUD 重复项，`ukn-inventory-tooltip.png` 显示原 Tooltip 底部一行且完整留在 820×600 的窗口内。截图保存于 `tmp/ukn-rework-candidate-v5/screenshots/`。
- 1.0.15 配套发布包复跑通过 34 项实机断言，增加了三维结构工作空间的全屏进入与恢复。截图已检查 820×600、1280×720、1920×1080、2560×1440、2560×1080。测试桌面将请求的 2560×1600 和 3840×2160 限制到 2560×1570 和 3840×1570。两次实际宽高记录在日志中。最终日志与截图位于 `tmp/ukn-rework-profile-candidate/`，实例正常保存并退出。
- 配套 1.0.15 的构建通过 31 项指定 JVM 测试。覆盖 UKN 长按、指南编译和解析、三语档案、富文本、JSON、SVG、二进制和大数格式。`releaseJar` 后单独运行 `verifyModJar` 核对实际发布包，检查覆盖 1737 个类和 14 份 Mixin 配置。产物为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`。
- 简体、繁体、英文各有 166 个 UKN 本地化键，三份键集合一致。

### 配套构建

Forge 按 `mods.toml` 拒绝在 1.0.14 上载入要求 1.0.15 的最终快照。构建 1.0.15 时发现 `DynamicSvg.Playback.setRate` 调用了 Java 21 的 `Math.clamp`，而 Forge 模块编译目标为 Java 17。配套修复使用同样的 `[-8, 8]` 边界和有限值条件，便于正式包使用原来的 Java 17 目标。

SH-Better-UI 的 `devJar` 和 `verifyLibraryJar` 均通过，测试实例使用 `sh_better_ui-forge-1.20.1-1.0.15.jar`。SVG 资源回归使用与实际客户端相同的标准指南组件注册表。

### 同存档帧时间抽样

两版均以同一整合包存档和操作脚本记录客户端 `FrameTimer`。每项帧时间各取 120 帧，所有数值单位为毫秒。命令耗时是从发起命令到夹具观察到 Screen 的间隔，包含客户端任务调度。

| 指标 | 对照 Alpha.3 / UUK 1.0.14 | 候选 Alpha.4 / UUK 1.0.15 |
| --- | ---: | ---: |
| 首次打开 | 829.9 | 1128.2 |
| 热重开 | 43.0 | 47.1 |
| 档案静止 P95 / P99 | 8.51 / 31.37 | 13.63 / 659.80 |
| 档案滚动 P95 / P99 | 5.24 / 6.18 | 6.83 / 35.45 |

候选实例在首次取样前报告了 90% 堆占用和集成服落后。紧接着的二次热打开耗时为 53.9 毫秒，随后 100 个静止帧的 P95 / P99 为 6.56 / 7.12 毫秒。单次对照的候选结果偏慢，波动明显。两版 UUK 不同，当前样本不足以定位尖峰或确认性能改善。独立的首次文档布局、缓存命中、HUD、索引、GPU 和反复开关后的内存仍待专项采样。

## 配方查看器接口来源

- EMI 的悬停目标、配方来源与搜索焦点使用 1.20.1 对应 API。[EMI 1.1.22 API 源码](https://raw.githubusercontent.com/emilyploszaj/emi/1.1.22%2B1.20.1/xplat/src/main/java/dev/emi/emi/api/EmiApi.java)
- REI 的悬停条目使用 `ScreenRegistry`，搜索状态使用 `REIRuntime`。对照发布的 Forge API 12.1.785 产物验证签名。[REI 官方 Maven 配置](https://github.com/shedaniel/RoughlyEnoughItems#maven)

## 后续验收范围

- 完整物理组合键、Alt+Tab、按键冲突界面、世界切换、连接重建，覆盖不同窗口管理方式和硬件。
- 单独安装 EMI、REI 并确认其原生 Tooltip 串接与搜索焦点。添加第三方小地图占用桥接，并验证 Jade 在不同缩放和隐藏状态下的实际布局。对无线能源终端使用超过 Double 范围的真实电网数据验收。
- 在可以输出 1600p 和 3840×2160 的环境复验两种完整尺寸，并以多档 GUI Scale 检查长文档和大量索引。为跨多视图状态同步、导航节点按需实例化、动态富文本局部更新和更多渲染及音效细项补足实现。重复帧时间采样并定位尖峰，单独记录冷／热布局、HUD、GPU 占用及反复开关后的内存。
