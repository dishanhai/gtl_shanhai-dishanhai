# 摘星者终端渲染内核与流体筛选修复

2026-12-01 · Forge 1.20.1／47.4.16 · GTSH 4.9.5.Alpha.4

## 崩溃证据

PCL 的 `7273-141642/RawOutput.log` 记录了 15:21:17 至 15:21:20 的世界保存、JEI 卸载、渲染异常和崩溃报告写入。对应实例的 `latest.log` 和 `debug.log` 跨越了启动、纹理资源注册和进入世界的过程，两份日志及 `crash-2026-12-01_15.21.19-client.txt` 均记录了同一个致命异常。

`GameRenderer → LDLib ModularUIGuiContainer → StarLifterTerminal.Frame.drawInBackground → StellarWorkbench.draw → extraction → StellarWorkbenchResources.draw → collect`。Render Thread 在处理流体投入或产出时，Kotlin 报 `NullPointerException: stacks must not be null`。旧发行包的 `collect` 字节码先读取公开字段 `FluidIngredient.stacks`，随后执行 Kotlin 的非空断言。实例中的 GTCEu 1.4.4 把惰性展开实现在 `FluidIngredient.getStacks()` 中。该 getter 会解析流体变体和标签、填充缓存并返回数组。

当次崩溃报告的 GL 调试消息为空。日志里的纹理动画帧警告发生在资源重载阶段。另有 11 月 30 日的 `hs_err_pid42432.log`，记录了 Java 25 的 Render Thread 原生访问冲突。栈从 SH-Better-UI 1.0.16 的 HUD 文本绘制经 Minecraft 批次提交进入 LWJGL `GL20C.glUniform1i`。该报告有独立的时间、版本及调用栈，原生根因待单独复现。当前证据只支持本次采集页的 JVM 崩溃归因。

## 变更范围

| 文件 | 实施 |
| --- | --- |
| `StellarWorkbenchResources.kt` | 显式调用 `getStacks()`，让 GTCEu 初始化空缓存和解析流体变体。可见行、精确数量及 JEI 操作继续读取同一条目。 |
| `StellarSceneGlass.java`、`stellar_scene_glass.fsh` | 玻璃遮罩、圆角命中、内描边和外焦点环由同一组范围与半径派生。沿用 SH-Better-UI 的浮点圆角渲染。玻璃复用 UI 之前捕获的颜色及两级共享模糊，高亮区域增加遮光。关闭时恢复调用方的帧缓冲绑定。Shader 重载后首帧重新采集。 |
| `StellarWorkbench.kt`、`StellarResearchControls.kt`、`ArchiveDesign.kt` | 工作台分开维护选中、按下和键盘焦点。选中描边与键盘焦点环可同时显示。按压过渡微缩内容，命中范围持续使用静止轮廓。圆角外释放取消操作。科研以及知识中枢使用相同的圆角绘制入口。 |
| `StellarWorkbenchScene.kt`、`StellarWorkbench.kt` | 诊断视图按实际工作区计算全结构初始构图，默认使用实心结构来消除自动半透明产生的点阵噪声，工具栏可主动开启透明观察。定位使用同一视口的正交投影和设备同步坐标，定位时暂停鼠标视差。服务端移除原故障坐标或报告另一个坐标时，相机平滑返回全结构视图。 |
| `star_lifter_observation.fsh`、`stellar_photosphere.glsl` | 一级星环导管以轨道自身的像素足迹计算覆盖，近处保留像素量化。光球丝状纹理按采样足迹衰减，沿用既有粒化、光谱、日冕与工程联动。 |
| `star_lifter_terminal_display_client.js` | 复制已注册配方并检查缓存冷态，再用真实工作台切换到流体筛选。扩展圆角命中、鼠标与 Tab 焦点、移出释放以及对应截图的检查。 |

## 验证记录

采用独立的 Forge 存档副本和 Gradle 输出目录。原 PCL 实例用于读取日志与崩溃包。游戏截图来自副本中的运行画面。离屏对照以当前生产渲染程序和同一套视图参数运行。

- 旧发行包在隔离 Forge 客户端打开原 LDLib 菜单，点击全屏，进入开采并切换到流体筛选。脚本确认缓存未展开后，同一渲染路径再次抛出 `stacks must not be null`。见 `baseline-repro/cold-stdout.log` 第 5219、5355 行。
- Forge 发行包通过 `releaseJar` 生成。反编译确认工作台调用 `FluidIngredient.getStacks()`。首轮实机加载包 SHA-256 为 `3AA77378F6D23436B63D3F95D9D192D5425C29E61EF161E5FC1ADF25461BFCA4`，冷缓存路径通过并完整显示 24 项流体产出。首轮全脚本共 102 条断言，包含 4 次实际全屏切换和 5 次关闭释放。
- 加入诊断透明切换与按压过渡后，第二轮复验再次通过冷缓存和圆角状态断言。进入诊断时，新增按钮把 `components.svg` 部件图集交给了 16 单位图标解析器并触发渲染异常。对应报告为 `candidate-final/crash-reports/crash-2026-12-01_15.55.46-client.txt`。对照和透明观察改用由生产解析器验证过的 `overview.svg` 与 `orthographic.svg`。
- 文案检查覆盖 7,713 个语言键、40 份 UKN 资源与 93 页 GuideME，错误数为 0。Rust 摘星者测试 8 项通过。GTBSS 核对 5 套结构。
- 全量 `build` 在独立的 `compileGenesisAssetsJava` 停止，`CompileEarlyGenesisAssets` 引用了当前工作区缺失的 `GenesisMark`。全量 JVM 测试在 `compileTestKotlin` 报告未解析类型，包含指南、文化、摘星者及 UGE 测试。末次重新打包又遇到工作区同期 GTBSS 改动，旧 `black_hole_containment.mb` 的元数据未通过格式校验。
- 三轮复验包沿用已启动的 Forge 包，替换经重新映射的 `StellarWorkbench` 类，其余 ZIP 条目逐项校验。此后同期文化界面改动增加了 `StarLifterTerminalView.workbenchPersonality()`，继续单独替换工作台类会产生方法签名不兼容。最终隔离包使用同一次重映射的全部类，复用五份已校验的 GTBSS 二进制，并补回这次编译配置排除的 20 个原有 `.mb` 资源。SHA-256 为 `359E5FC0AA56F5836FE784255997328FB156F78CE902E451EA1A6895DCA3C70F`。相关原始日志保留在专项输出目录。
- 独立编译摘星者机器和观测包的测试源码后，193 项 JVM 测试通过。真实 OpenGL 探针通过了八种既有光谱、独立日冕形态、正交与 MSAA 深度遮挡、四级星环材质和 32 次交替网格重建。重建测试检查了 staging 复用与中断恢复，区域拷贝测试检查了颜色／深度以及读写缓冲绑定恢复。
- 在隔离存档中移除主控下方的固定终端块。真实主控同步 `602, 202, 514`、预期方块和实为空气，点击右栏坐标触发相机聚焦并绘制标记。放回原方块后结构重新成型。测试把复检回执放在改动结构之前核对，因为结构失效会重置工作台请求状态。
- 第三轮完整 Forge 复验记录 100 项不同的断言信息并正常完成。覆盖冷缓存流体、四种圆角交互画面及选中、GUI Scale 2／4、实心与透明诊断、真实缺块及恢复、四次物理全屏切换、实际资源包重载、重载后的场景重新采集、五轮释放场景及模糊纹理、科技树、认证、实训与知识中枢。该轮加载包 SHA-256 为 `49BBB8FC76AE181EACF326E063C0FC4B418BD2C276D25F4DEB6B88BD3420B111`。日志见[完整游戏复验](../tmp/stellar-terminal-kernel-20261201/candidate-release/logs/latest.log)。
- 最终隔离包通过 21 项定向实机断言。再次拆装实际终端块，点击服务端报告的位置并看到轮廓标记。放回后相机自动取消故障焦点，平滑恢复到居中的完整四环。随后完成四次物理全屏切换、资源包重载及五轮场景附件释放，未记录对应的 OpenGL 错误。实机进程、记录进程和显存采样脚本均已退出。[定向复验日志](../tmp/stellar-terminal-kernel-20261201/candidate-repair/logs/latest.log) · [隔离复验包](../tmp/stellar-terminal-kernel-20261201/candidate-repair/mods/gt_shanhai-4.9.5.Alpha.4.jar)
- ModernFix 在基线和新版实例退出时均报出通用的 BufferBuilder 最终回收警告。当前证据可确定工作台纹理释放和区域缓冲绑定恢复。通用警告的持有方与长时原生内存趋势仍待定位。

## GPU 所有权

每个工作台的 `StellarSceneGlass` 拥有自己的场景颜色与两级模糊附件，工作台关闭时释放。关闭动作发生在界面生命周期，通过原 LDLib 容器的关闭监听释放工作台及相机。预览附件和 HDR 由 `StarLifterTerminalPreview.Storage` 按使用场景持有。Shader 由 Forge 注册事件和 Minecraft 资源重载管理。模型上传与释放在 Render Thread 执行。资源监听器通过 RenderSystem 队列提交跨线程的网格重载。Rust 星环计算经现有 WASM 桥接，玻璃与预览缓冲由 JVM 渲染侧持有。

## 性能

离屏对照使用 NVIDIA RTX 4060 Laptop、1280×720、相同相机、四级安装和相同生产程序。对照组仅从旧发行包换回 `star_lifter_observation.fsh` 和 `stellar_photosphere.glsl`。每工况记录 25 次 GPU 样本。

| 工况 | GPU P50 修改前／后 | GPU P95 修改前／后 |
| --- | ---: | ---: |
| 完整场景，关闭辉光 | 0.612／0.580 ms | 1.480／1.414 ms |
| 完整场景，启用辉光 | 0.625／0.624 ms | 1.739／1.921 ms |
| 扩散型日冕 | 0.665／0.666 ms | 1.592／1.123 ms |
| 磁环型日冕 | 0.557／0.548 ms | 1.182／1.294 ms |

样本显示全辉光中位耗时接近、P95 上升。对照范围是离屏 Shader 组合。原始数据见[修改前](../tmp/stellar-terminal-kernel-20261201/gpu-before/performance-stages.csv)与[修改后](../tmp/stellar-terminal-kernel-20261201/gpu-after/performance-stages.csv)。

首轮 Forge 的恒星工程页在 1440×900、GUI Scale 2、30 FPS 上限时取得 259 帧。平均 28.72 FPS，1% Low 为 12.13 FPS，P50／P95／P99 为 33.66／44.52／64.90 ms。SHDT 分段样本中，工作台布局平均 0.076 ms CPU，场景颜色平均 3.947 ms GPU，共享模糊平均 0.025 ms GPU。每次更新执行两次模糊绘制，面板分段平均 44 次提交、88 个三角形。显卡进程专用内存 4 个样本的均值为 853.93 MiB。在该短窗口内，其他构建进程也在运行。该帧时和显存样本用于记录所见工况。原始数据见[SHDT 与 JFR 输出](../tmp/stellar-terminal-kernel-20261201/candidate)。

最终复验从打开工作台到重载后第五次关闭记录 HotSpot NMT、JFR 与进程显存。NMT 总提交量较基线少 8 MiB，Java 堆提交量维持 6,144 MiB，采样时已使用堆从约 5,454 MiB 到 5,646 MiB。这个短样本包含重载、JIT 和同一进程中的其他模组。长时间压力验收继续保留。原始记录见[NMT](../tmp/stellar-terminal-kernel-20261201/candidate-repair/native-after-cycles.txt)和[JFR](../tmp/stellar-terminal-kernel-20261201/candidate-repair/validation.jfr)。

## 实际渲染图

- [四级完整四环](../tmp/stellar-terminal-kernel-20261201/gpu-after/full-installations/portraits/04-blue-giant.png) · [八种光谱](../tmp/stellar-terminal-kernel-20261201/gpu-after/full-installations/comparison-2x4.png) · [日冕形态](../tmp/stellar-terminal-kernel-20261201/gpu-after/morphologies.png) · [光球近景与辉光](../tmp/stellar-terminal-kernel-20261201/gpu-after/corona-and-bloom.png)
- [近距离星环及工程材质](../tmp/stellar-terminal-kernel-20261201/material-probe/build/reports/star-lifter-structure-materials/gpu) · [运行工况离屏渲染](../tmp/stellar-terminal-kernel-20261201/gpu-after/operating-states.png)
- [实心诊断](../tmp/stellar-terminal-kernel-20261201/candidate-repair/screenshots/stellar-workbench-diagnostic.png) · [透明观察](../tmp/stellar-terminal-kernel-20261201/candidate-repair/screenshots/stellar-workbench-diagnostic-transparent.png) · [实机缺块位置与标记](../tmp/stellar-terminal-kernel-20261201/candidate-repair/screenshots/stellar-workbench-diagnostic-location.png) · [修复后复位](../tmp/stellar-terminal-kernel-20261201/candidate-repair/screenshots/stellar-workbench-diagnostic-repaired.png)
- [普通与选中](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-control-idle-and-selected.png) · [悬停](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-control-hover.png) · [按下](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-control-pressed.png) · [键盘焦点](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-control-keyboard-focused.png)
- [全屏玻璃界面](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-star-scale2.png) · [红矮星实机](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-spectrum-red-dwarf.png) · [蓝巨星实机](../tmp/stellar-terminal-kernel-20261201/candidate-release/screenshots/stellar-workbench-spectrum-blue-giant.png)

## 待验收

剩余验收需要具备真实采集投入、共鸣链路与多故障的测试存档，以及退出后重进、长时运行、物理高 DPI 和第三方光影测试。现行主控协议提供首个已知空间异常。多点诊断、无坐标条目直达设置、工作台专用剖面、更多独立光谱预设和各环独立运行反馈仍待扩展。详细待办见[项目待办](../TODO.md#摘星者恒星工程全屏工作台)。
