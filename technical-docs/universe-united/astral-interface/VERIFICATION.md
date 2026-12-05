# 星空界面验证记录

## 环境

- 工作区起点 `2381f577`，含任务前已有的大量源码与资源变动。基线按当时实际工作区的类、资源和正式重混淆产物锁定。
- Forge 1.20.1，Forge 47.4.16，JDK 21.0.11，SH-Better-UI 1.0.18，SH-Common-Lib 0.4.1。使用同一个 `Observatory-Verification` 存档的两个隔离副本，简体中文，窗口 1440 × 900，GUI Scale 2，120 FPS 上限，关闭 VSync。
- 使用 Windows 11、Intel Core i9-14900HX、NVIDIA GeForce RTX 4060 Laptop GPU，OpenGL 驱动 621.24。两个客户端共用整合包与启动参数。离屏场景通过实际绘制目标和逐场景 GUI Scale 定义，帧时间计量使用固定窗口。
- 基线 Forge JAR 为 35,015,641 字节，SHA-256 `ca7793c677f72467f52d85b73fcaab931d6d45b9878a00f6f940b7bf8e2482d4`。校验基线的 Shader、类签名和资源清单，确认无星空预设和候选 uniform。基线构建的 raw JAR 形成后继续使用项目的重混淆打包入口。

## 采集方式

`src/test/kubejs/astral_interface_acceptance.js` 放进隔离客户端的 `kubejs/client_scripts` 后，使用测试存档进游戏执行。脚本从普通知识和集团入口出发，用独立的 `TextureTarget`、正交投影和实际的 `Screen.render` 生成 PNG。每次检查绘制后仍绑定离屏目标，并恢复投影、GUI Scale、窗口尺寸表示和主渲染目标。归墟天体样本直接绘制纪念界面的实际光学背景。SVG 的 JSVG 渲染用于核对设计稿可读性，另列于设计目录。

测试实例分别用 `-Dshdt.frameCapture=<独立文件>` 和 `-Dgt_shanhai.starLifter.profile=<独立文件>` 导出帧和阶段数据。额外使用 `-Dgtsh.astral.warmArchive=true` 执行单一阅读页复跑，等待约 16 秒后记录约 16 秒。候选可同时开启 `-Dgtsh.astral.controls=true`，在性能窗口结束后拍摄控件状态。

性能采样使用 SHDT 帧记录和 `StarLifterProfile` 的阶段标记。对知识中枢、品牌图谱和知识关系图各取约 5 秒窗口。窗口开始前等待界面打开，结束后再作离屏输出。每轮保留样本数和 P50/P95/P99。GPU 阶段值来自时间戳查询，CPU 帧统计来自 `RenderTick`，整帧间隔来自 `FrameStartInterval`。短样本可以发现可见变化，长时间泄漏、多设备和多人服务器的判断需要独立采样。

## Forge 客户端离屏输出

首轮两个客户端均正常退出。基线有 48 项断言及 11 张 PNG。最终候选有 67 项断言及 23 张 PNG。检查包括 FBO 还原、不同宽度下的页脚命中区域、键盘进入归墟分支、Esc 回到集团、资源重载后继续使用图谱、打开原生知识和员工界面。PNG 尺寸和 SHA-256 见[基线清单](evidence/baseline-captures.json)与[候选清单](evidence/candidate-captures.json)。

| 入口 | 本轮候选证据 |
| --- | --- |
| 寰宇万象 | [1280 × 720，Scale 2](evidence/candidate/astral-atlas-1280x720-s2.png)、[3440 × 1440，Scale 3](evidence/candidate/astral-atlas-3440x1440-s3.png)、[3840 × 2160，Scale 4](evidence/candidate/astral-atlas-3840x2160-s4.png)、[720 × 420，Scale 3](evidence/candidate/astral-atlas-compact-720x420-s3.png) |
| 图谱与档案 | [知识关系图，2560 × 1440](evidence/candidate/astral-knowledge-graph-2560x1440-s3.png)、[文明档案，1920 × 1080](evidence/candidate/astral-civilization-archive-1920x1080-s3.png) |
| 员工终端与公共空间 | [员工终端](evidence/candidate/astral-personnel-1280x720-s2.png)、[观星台](evidence/candidate/astral-observatory-1920x1080-s3.png) |
| 归墟纪念 | [实际档案](evidence/candidate/astral-guixu-memorial-1920x1080-s3.png)、[黑洞](evidence/candidate/astral-guixu-optics-black.png)、[白洞](evidence/candidate/astral-guixu-optics-white.png)、[双视界](evidence/candidate/astral-guixu-optics-cover.png) |
| 动效与偏好 | [低动效静态星野](evidence/candidate/astral-atlas-static-low-1280x720-s2.png)、[资源重载后](evidence/candidate/astral-atlas-reload-1280x720-s2.png)、[序章第一幕](evidence/candidate/astral-opening-1.png)、[集团形成](evidence/candidate/astral-opening-6.png)、[界面交接](evidence/candidate/astral-opening-8.png) |

序章 8 张 PNG 从实际播放位置采样。日志记录各幕采样时间，并验证键盘跳过、返回同一图谱和低动效播放后的快速返回。参见[实机断言](evidence/candidate-assertions.txt)。

候选复跑另外通过 27 项断言，采集四张控件状态图。按下后移出按钮再放开取消操作，在命中区域释放仅打开一次标识墙。高对比模式释放星野颜色目标。四次隔离客户端均以状态码 0 退出，确认对应进程已结束。[悬停](evidence/candidate-warm/astral-atlas-hover.png)、[按下](evidence/candidate-warm/astral-atlas-pressed.png)、[标识墙](evidence/candidate-warm/astral-atlas-wall.png)、[高对比](evidence/candidate-warm/astral-atlas-high-contrast.png)、[复跑断言](evidence/candidate-warm-assertions.txt)

## 摘星模型离屏验证

`stellarSpectrumGpuProbe` 使用当前生产 Shader 和摘星模型，在隐藏 OpenGL 3.3 上下文用相同相机、曝光和四环装配渲染八个恒星阶段。任务成功完成，阶段渲染剖析写入 9,034 个样本，GPU 查询无丢失。示例为[黄矮星](evidence/stellar-spectrum/02-yellow-dwarf.png)、[蓝巨星](evidence/stellar-spectrum/04-blue-giant.png)和[最终阶段](evidence/stellar-spectrum/08-universal-source.png)。[探针配置](evidence/stellar-spectrum/scene.txt)记录固定相机和时间，另有[探针性能采样](evidence/stellar-spectrum/performance.csv)。这些图的作用是验证天体与星环渲染。设备内的认证和采集状态需要另外进游戏核对。

## 性能首轮对照

| 界面 | FPS 基线 → 候选 | 帧耗时 P95 / P99 基线 → 候选，ms | CPU 渲染 P95 基线 → 候选，ms |
| --- | --- | --- | --- |
| 知识中枢阅读页 | 84.76 → 67.16 | 19.556 / 72.418 → 46.278 / 106.963 | 15.339 → 16.289 |
| 品牌图谱 | 114.59 → 116.51 | 11.502 / 12.308 → 10.846 / 11.756 | 6.423 → 4.906 |
| 知识关系图 | 115.32 → 115.64 | 11.365 / 12.774 → 10.717 / 12.359 | 4.073 → 3.551 |

品牌图谱及知识图谱的星野采样 GPU P95 为 0.078 和 0.079 ms，采样分别为 10 与 9 帧。常规高画质捕捉的最大颜色目标记录为 2,453,716 字节。阅读页的初轮帧耗时变差，窗口起始含刚完成进世界的长帧。该窗口仅记录一次候选阅读背景捕捉。首轮比较包含进世界后的其他活动，首开尾延迟仍需进一步定位。[性能数据](evidence/performance-summary.json)

### 阅读页预热复跑

| 指标 | 基线 | 候选 |
| --- | --- | --- |
| 采样时长 / 帧间隔样本数 | 16.037 s / 1,890 | 16.043 s / 1,886 |
| FPS | 117.85 | 117.56 |
| 帧耗时 P50 / P95 / P99 | 8.346 / 10.294 / 11.124 ms | 8.347 / 10.481 / 11.401 ms |
| CPU 渲染 P95 | 3.436 ms | 3.563 ms |
| 背景呈现 GPU P95，均为 472 个样本 | 0.018 ms | 0.017 ms |

稳定期整帧 P95 增加 0.187 ms，P99 增加 0.277 ms。两轮预热窗口内均未记录背景重捕捉。数据保留在[预热汇总](evidence/performance-warm.json)、[基线阶段样本](evidence/baseline-warm-archive-sample.csv)和[候选阶段样本](evidence/candidate-warm-archive-sample.csv)。资源记录中的颜色目标字节用于核对单个采样面。显存总量、JVM 分配、MSPT 和首次开启分段时间尚待采集。

## 构建及资源

| 验证 | 结果 |
| --- | --- |
| Forge `releaseJar check` | 正式重混淆 JAR 成功。3,166 项 JVM 测试，3,165 通过，1 跳过。8 项 Rust 测试和 26 个结构包验证通过。 |
| Forge `verifyModJar` | 直接对客户端安装件的同哈希 JAR 复验。1,791 项必要类、14 个 Mixin 配置和正式 JAR 内资源通过核对。 |
| NeoForge 1.21.1 `check jar` | 独立 UGE 指南 1.0.0 构建通过，模块无 JVM 测试源。 |
| 叙事与设计 | 文案资源校验 0 错误，6 项校验脚本测试通过。14 份独立 SVG 经过 XML 引用核对及 JSVG 2.2.0 光栅化。 |

Forge 候选 `build/astral-ui/candidate/libs/gt_shanhai-4.9.5.Alpha.4.jar` 为 **35,025,027 字节**，比基线增加 **9,386 字节**（0.027%）。条目数由 6,139 增至 6,143。模组资产增加 3,790 字节原始数据和 1,064 字节压缩数据，其中场景 JSON 为 1,571 字节。其余主要来自 Shader。沿用现有品牌、音频和 SHBUI 依赖。14 份设计稿合计 470,491 字节，位于工程文档目录。

候选 SHA-256 为 `bad0ec941422ffe65cba4cab4a72c6d56c1b8f72ac03db0f4fbfafa917aa28ac`。NeoForge 指南 JAR 为 2,079,618 字节，SHA-256 为 `a64f7343a1c79e1f7864aaa359f4ea9c82935331740d2f9b0a403aae6b4df9f0`。

## 验收边界

- 生产管线的场景截图、SVG 设计稿及已有工程渲染器的探针图各有独立证据。运行控制、结构、研究门槛与持久化仍走业务模块。
- 独立 NeoForge 1.21.1 指南构建有对应 JAR。Forge 的集团设施、星空控制台和工程终端是该加载器尚无的模块。
- 待复验包含多语言、低规格设备、完整设备联动、六档映射、第三方叠层、长期资源回收及多用户专服。逐项见项目 `TODO.md` 的星空界面条目。
