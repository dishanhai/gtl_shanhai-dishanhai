# 寰宇联合工程档案 MAX 改造

日期为 2026-11-30，运行目标为 Minecraft 1.20.1 Forge。档案仍通过摘星者终端右上区域的工程档案入口打开。返回时弹出 Forge GUI 层，回到原控制器终端。

## 实现位置

| 文件 | 职责 |
| --- | --- |
| [StellarEngineeringArchive.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt) | 工作台外壳、真实遥测读取、档案可见性、页面与阅读位置、显示设置 |
| [ArchiveDesign.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveDesign.kt) | Cosmos Union 颜色与间距、UUK 圆角材质与弹簧、控件焦点、裁剪和滚动锚点 |
| [ArchivePages.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt) | 集团拓扑、产品索引及设备关系、运行中心、文明图解和正文 |
| [ArchiveProjection.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveProjection.kt) | 摘星者相机、投影模式、蓝图、扫描、部件定位、注册部件模型 |
| [ArchiveBackground.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveBackground.kt) | 页面权重、背景 Shader、AUTO 帧时间策略 |
| [StellarOperatingHistory.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOperatingHistory.kt) | 本地观察记录、稳定事件 ID、类别与真实世界刻 |
| [StarLifterTerminalPreview.java](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterTerminalPreview.java) | 共享结构网格和材质，档案专用预览缓冲 |

旧工程档案 Screen 已由 Kotlin 工作台接管。集团视觉身份沿用品牌清单与 SVG。产品编号、文字和设备联系来自工程目录，文明章节、级别和解锁规则继续走原资源监听与门槛判断。结构认证、工程验证与恒星工程授权取自现有同步组及认证函数。投影展示目录结构，现场可运行级别在记录页呈现。

## 渲染与交互

- 工作台使用稳定的品牌和导航区域。切页保留背景混合权重并推动内容区轻量位移。首次打开约 1.5 秒后结束启动表现，输入可立即跳过。
- 宽布局并排呈现目录、详情与投影。紧凑布局按索引、详情与投影视图切换，文字继续按可用宽度换行。控件支持键盘焦点与旁白。
- 旗舰投影复用摘星者结构、相机、固定锚定构件和星环参数。拖动、滚轮和键盘操作使用现有相机。爆炸位移同时用于绘制与拾取。技术蓝图采用星环内外包络和已注册姿态的正交投影，按设备像素选择曲线采样步长。实际模型、技术蓝图和注册部件模型各有标签。
- SVG 由品牌资源准备器按实际设备像素选择栅格档位。工程图路径复用批量矢量描边，3D 投影至少使用当前显示所需的像素尺寸。MAX 可按显存预算和分辨率提升采样。
- 渲染仅访问可见内容块。记录布局按事件 ID 缓存，滚动以首个可见事件及其偏移为锚点，仅新观察到的事件触发入场。日志最多保留 512 条，时间以服务器世界刻显示。读到已有的科研等级快照后，后续可观察的科技等级上升也进入时间轴。首次同步的旧等级用作基线。
- 背景独立于正文。AUTO 在连续采样窗口内评估帧时间及输出像素数，优先改变背景更新频率、装饰层与预览开销。稳定背景按质量档位复用帧缓存，控件文字及工程图分别渲染。退出投影或终端归还相应帧缓冲，模型和图标继续由既有缓存复用。
- 显示设置持久化在已有客户端 UI 配置的 `starLifter.archive` 段。LOW 使用静态缓存，MEDIUM 和 HIGH 分别以 12 Hz 和 24 Hz 更新背景，MAX 以最高 60 Hz 推进实时背景并允许投影超采样。默认 AUTO。背景 Shader、减少动效与启动序列可独立设置。

## 验证记录

- Forge 开发态 `compileKotlin compileJava` 通过。
- 全量 `build` 执行 2,839 项 Java 测试，其中 1 项失败、1 项跳过。失败项为 `StarLifterRingPassTest.tiltedRingPassesAStationaryListener`。当前工作区的星环静态等级逻辑使该测试夹具保持零转动相位。该测试直接调用星环通过检测，档案的投影路径未参与。
- 同次构建中的 8 项 Rust 测试与 5 份 GTBSS 结构校验通过。档案测试验证既有产品编号、认证、文明门槛及同刻事件 ID。
- 最终 `releaseJar` 和 21 项档案定向测试通过。三种语言的 97 个工作台词条及其参数数量已逐键核对。发行包为 `build/libs/gt_shanhai-4.9.5.Alpha.1.jar`，SHA-256 为 `D220AEFAF52E64303CDAC3FF53AAACB19B472FC5205C6F9030B897C5C40890F5`。
- Forge 开发态 `runClient` 在 Bootstrap 阶段被 VoxelRegion 的 `ServerEntityManagerMixin` 映射错误拦截。生产映射验收使用隔离的本地整合包副本。

### Forge 游戏内验收

- Minecraft 1.20.1、Forge 47.4.16、Java 21.0.11，RTX 4060 Laptop GPU。通过隔离存档中的成型摘星者控制器打开原终端，再使用其档案按钮。测试环境为 2560 × 1601 帧缓冲、GUI Scale 2 和简体中文。
- 集团六个部门标记及品牌宣言、13 个可见设备、摘星者实际结构投影、真实遥测状态、文明目录与图解均已截图检查。当前夹具的现场数据为已成型、科研 T1、可运行 T1、工程授权已确认、采集结算 0、共振未绑定。
- 游戏内交互脚本验证导航、投影缩放和拖拽、透视和爆炸视图、快速连续切页、档案关闭后回原终端。AUTO 与 MAX 均拍摄画面。该轮观察到 AUTO 的投影使用 1072 × 1205 和 2× MSAA，MAX 使用 2144 × 2410 超采样。短采样区间的 160 个投影 GPU 查询中位数为 0.191 ms，P95 为 0.939 ms。采样包含切换过程，未作为两档位的独立性能对照。
- 含截图的切页及投影窗口中，435 个整帧间隔的 P95 为 8.62 ms，峰值为 39.62 ms。记录和文明切换及退出窗口中，299 个间隔的 P95 为 8.75 ms，峰值为 84.88 ms。峰值需以关闭截图采集的重复实测继续归因。
- 最终发行包在 720 × 520 的窗口以 GUI Scale 2 打开四页。用 `009` 搜索并打开 `UUHI-STC-009`，清空搜索后切回旗舰，检查正交矢量蓝图和 180 × 145 × 178 方块标注。记录页完成滚动，文明页完成目录跳转。显示设置切换背景 Shader 与减少动效后，实测 GUI Scale 1 重排、Tab 获取焦点和 Esc 返回终端。两个验收会话均已退出。
- 验收尚待覆盖持续结算时的滚动锚点、真实高 DPI／超宽屏和 MAX／AUTO 长时对照。ModernFix 的退出缓冲警告在档案打开前终止的对照轮也出现，当前记录无法据此确认档案资源泄漏或排除长期泄漏。
- 日志和截图存放在本地 `tmp/cosmos-union-archive-qa`。窗口工具激活全屏副本曾在 GLFW 事件循环中崩溃，改用隔离实例内的游戏事件驱动交互，完成后退回终端并让客户端正常退出。
