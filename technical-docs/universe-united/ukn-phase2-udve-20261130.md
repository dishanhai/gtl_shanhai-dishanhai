# UKN 第二阶段工作空间与共享动态 SVG

适用环境为 Minecraft 1.20.1、Forge 47.4.16、GTSH 4.9.5.Alpha.4 和 SH-Better-UI 1.0.15。UKN 从 `/ukn`、物品长按入口和摘星者终端进入。UUK 的新增 API 随 SH-Better-UI 发布，指南模组通过依赖版本下限校验。

## 工作空间

| 位置 | 行为 |
| --- | --- |
| `ArchiveLayout` 与 `StellarEngineeringArchive` | 根据 Minecraft 的逻辑视口和界面比例分配空间。中央保留可读宽度后才显示侧栏，空间不足时提供整面板导航或目录。左右分隔线跟随指针预览，释放写入当前预设，Esc 取消。 |
| 显示设置 | 标准、专注、工程、沉浸、紧凑五个预设分别保存侧栏。界面比例只改标题、导航、工具和相应布局尺寸。正文字号设定基准，Ctrl + 滚轮锚定指针所在段落并调整阅读倍率，Ctrl + 0 重置。导图按文档与图 ID 保存 0.07×–3.5×，模型单独保存摄像机目标倍率 0.62×–4×。 |
| `ArchiveGuidePage` 与 `ArchivePane` | 中央视口占满剩余空间。AUTO 使用阅读宽度排正文、宽屏排数据表、全宽排媒体；其他四项供显式覆盖。UUK 在同一次测量中计算行距、基线、富文本命中和选区，正文从 14 逻辑单位起。分块居中以后，绘制、链接、选区、标注和滚动锚点使用同一分块坐标。 |
| 档案与导航 | 摘星者通过三语元数据声明工程封面，展示注册物品图标、部门路径、档案编号和版本，并用真实星环轮廓生成预览。技术空间使用内容宽度导航和连续指示器，左栏收录档案，右栏显示章节和反向链接。导图、流程和演示按类型聚合，窄窗口提供溢出入口。 |
| 入口与搜索 | 保留 Forge 世界/GUI 输入边界。搜索绑定可在游戏按键设置调整，默认 Ctrl+K，仅在档案屏消费。搜索面板显示最近档案、会话查询和上下文。全文、标题、配方和对象索引、图节点、拼音、级别与类型标签均复用现有索引或 UUK SearchIndex。有限的语义词纠错排在精确命中之后。 |

## 共享矢量链路

`GuideWorkspace` 将 Markdown、JSON 和 KubeJS 资源交给已有指南资源解析器。相对引用和资源包优先级与文档资源一致。编译后在客户端按资源 ID 与内容哈希共享一份 Skija 场景，同一份蓝图的内嵌与全屏共享播放、缩放、平移和选中部件状态。资源重载只释放内容改变或移除的原生场景。

`DynamicSvg` 供 Forge 原生界面调用。它以现有 UUK 时钟采样，使用 Skija 的原生帧缓冲合成并接受逻辑裁切区域。渲染和点击用同一场景姿态和 ViewBox。交互语义使用既有注释、引用、长按索引和真实模型部件定位。磁耦合示意的金色轮廓用于识别部件。蓝色输运线由终端收到的 `stellar.running` 状态驱动，公开档案缺失遥测时隐藏。

### 资源用法

- Markdown 使用 `:::uge:svg {src="/shared/blueprints/star_lifter_coupling.svg" title="磁耦合示意"}`，下一行用 `:::` 结束。
- JSON 使用 `{"type":"uge:svg","src":"/shared/blueprints/star_lifter_coupling.svg"}`。可在资源路径末尾追加 `#element-id`，让全屏初始选中已有语义部件。
- KubeJS 通过现有 `ClientEvents.highPriorityAssets` 和 `GuideDocuments.svg(event, id, source)` 注册资源。运行时不会回调该脚本生成动画帧。
- `uge:bind-opacity="stellar.running"` 将宿主已有的布尔或归一化数值映射到透明度。字段缺失时沿用资源的静态属性。精确业务数值由原有 URTE 通道保留。

### 兼容矩阵

| 能力 | 当前覆盖 |
| --- | --- |
| 静态图元 | `path`、`rect`、`circle`、`ellipse`、`line`、`polyline`、`polygon`、`g`，基于 ViewBox 居中等比适配 |
| 绘制与拾取 | 填充、描边、线帽、线接合、虚线、线性和静态径向渐变、分项透明度继承、裁切路径、仿射变换。按图层从前向后拾取已绘制区域。 |
| 动画 | `animate`、`animateTransform`、`animateMotion`、`set` 的已实现通道，`values`、`from/to` 和有限／无限重复。可暂停、单步、变速、拖动时间轴，支持低动态模式。 |
| 资源约束 | 限制解压文本大小、节点数和嵌套深度，拒绝脚本、外部资源、事件属性、DTD 和 `foreignObject`。未支持的元素及部分属性写入资源诊断。 |
| 仍需实现 | CSS、`use`/Symbol、文字与文字路径、图像、动态渐变、复杂遮罩和滤镜、路径形变、通用表达式绑定和着色器扩展。静态径向渐变只覆盖中心焦点与 pad 扩展。 |

运行 UDVE 需要 SH-Better-UI 对应平台的 Skija 0.143.17 原生库。缺少该库时，蓝图视图会显示不可用状态。Windows 实机验证通过该项目已有的本机库文件加载 Skija。

## 验证

- 共享目录首轮出现资源被并行构建替换、Kotlin 缓存争用。改用独立的构建输出和 Gradle 项目缓存，GTSH 的 31 项 UKN/UGE 定向 JVM 测试通过，`releaseJar` 与 `verifyModJar` 通过。SH-Better-UI 的 8 项 Skija/SMIL 测试及发行包校验通过。
- 前一阶段对照截图为 `tmp/ukn-rework-candidate/screenshots/ukn-archive-720p.png`。本轮截图及日志位于 `tmp/ukn-rework-phase2`。回归脚本 `src/test/kubejs/ukn_phase2_acceptance.js` 仅安装到一次性客户端存档。发行包和实例中的安装副本 SHA-256 均一致。
- 实际帧缓冲覆盖 1280×720、1920×1080、2560×1440、2560×1080、870×560，GUI Scale 覆盖 2、3、4。系统将两次更高的窗口高度限制为 1570，因此截图分别记录 2560×1570 与 3840×1570。真实 1600p、4K 高度仍待验证。
- 通过 `/ukn`、原生光标释放和恢复、双侧栏拖动与 Esc 取消、搜索命令面板及类型筛选、导图和三维全屏、缩放保存、SVG 几何命中、全屏返回以及低动态单步验收。独立存档中也验证了世界 Jade 入口、物品栏状态互斥、模拟 D 键长按、多索引选择、返回原物品栏和原版 D 键移动。
- 从 9 GiB 堆的隔离实例重启后读回导图和模型倍率，保持 SVG 全屏执行资源热重载，随后核对矢量场景、重开档案及原生光标。首轮 5 GiB 堆在 Forge OBJ 解析时耗尽，崩溃记录留在实例的 `crash-reports`。重启及热重载通过的记录位于 `logs/latest.log`，先前交互矩阵位于 `client-delivery-matrix.log`。
- 同一轮客户端的 100 帧样本中，1920×1080 文档画面 P95 为 9.47 ms、P99 为 17.59 ms，全屏磁耦合图 P95 为 4.72 ms、P99 为 5.52 ms。全屏矢量阶段的一次进程采样为 CPU 23.58%、工作集 7676.6 MiB、GPU 专用显存 932.2 MiB、共享显存 53.4 MiB。以上为整合包进程的短时数据，同工况基线和分项渲染耗时仍待测。原始采样见 `delivery-process-samples.jsonl`。
- 三语本地化各 173 键，SVG 图标图集的 88 个 ID 与槽位一致。完整未覆盖范围见项目 TODO。
