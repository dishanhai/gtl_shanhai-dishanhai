# UUK / UGE 富文本接入

日期为 2026-11-30。消费端是 GTSH 4.9.5.Alpha.1、Forge 1.20.1，提供方是 SH-Better-UI 1.0.14。交互入口为 `/ukn gt_shanhai:star_lifter#structure`、`#telemetry` 和 `#stellar_knowledge`，以及原有机器终端的工程档案按钮。

## 内容和平台边界

- UGE 在 CommonMark 行内 AST 上编译 Span、区块、`@rich`、主题和类型化动作。源码诊断保留原始位置。既有表格、列表、脚注、章节 ID、Markdown 链接、搜索和工程组件沿用原入口。实际语法和三语样例见 [UGM 语法](../../docs/guide/UGM_SPEC.md) 和 `assets/gt_shanhai/guide/documents/<locale>/star_lifter.md`。
- `GuideRichContent` 生成现有 UUK `RichDocument`、`TextRun`、`BindingText` 和行内对象。它记录每个段落实际引用的数值。档案按文档、段落、列宽、字体、语言和数据缓存测量结果。遥测变化只重新测量受影响的富文本段落，滚动复用现有段落几何。
- `NativeRichTextBlock` 把 UUK 的 `RichTextLayout`、原生字体度量、行内对象处理与选择几何接给现有原生控件。档案正文、标题、表格、思维导图节点、加载任务和 Jade 标题使用这条路径。早期 Forge 开屏仍有字体资源就绪前的随包字形路径，进度值来自已有加载任务状态。
- `RichTextComponents` 接受原版 `Component` 或 `FormattedCharSequence`。前者保留逻辑文本语义，后者保留回调产生的视觉顺序、完整 Unicode 码点及原版样式。视觉序列投影返回视觉顺序及重新计算的 UTF-16 索引。可信的原生点击和悬停元数据由宿主解释，序列导入不会分派任何动作。Jade 已裁切的标题正向接入该入口。
- 资源主题支持全局、部门、文档和高对比覆盖。摘星者遥测展示用真实状态区分，并在右键复制时使用原始 `Long` 或 `BigInteger`，缩写格式只影响显示。当前右键设计是直接复制并在悬停时提示。选择区域使用 UUK 字素边界。视觉序列只提供视觉顺序索引，调用方需要逻辑索引时应保留原始 Component 或文档。

## 自动化与性能

- SH-Better-UI 的 Forge 内核测试通过 564 项，定向富文本和 Markdown 测试通过 42 项，发布包通过完整性校验。NeoForge 1.21.1 的内核和序列互转测试通过，NeoForge 26.1.2 和 26.2 的原生富文档视图测试通过。
- GTSH 定向指南、加载、知识入口和摘星者工程测试合计 106 项，其中 105 项通过，1 项按测试条件跳过实际 JEI 优化器字节码检查。Forge 发布包构建通过。
- SH-Better-UI 的 `richTextBenchmark` 在 Windows 11 x86-64、Java 17.0.18、512 MiB JVM 堆、4 个活动处理器配置下运行。度量使用固定测试字宽，首次样本计入 JVM 冷启动后首次布局调用开销。后续每项预热 150 次、采样 400 次。

| 工作负载 | 均值 | P95 | P99 | 平均分配 |
| --- | ---: | ---: | ---: | ---: |
| 3,000 段文本 run 的首次布局 | 33.949 ms | — | — | — |
| 同一文档热布局 | 2.783 ms | 2.996 ms | 3.497 ms | 5,491,248 B |
| 复用布局的可见行查找，每视口 | 0.051 µs | 0.092 µs | 0.114 µs | 24 B |
| 4,000 节点含 1,000 图像的热布局 | 3.918 ms | 5.731 ms | 6.397 ms | 5,846,312 B |
| `Long` 绑定格式化并重排一个段落 | 37.385 µs | 68.000 µs | 139.500 µs | 3,808 B |

可见行查找为复用现有布局的滚动工作负载。分配量为线程分配计数。表中时延为 CPU 样本，GPU Atlas、真实绘制耗时、Draw Call、驻留内存、整帧百分位和文字特效组合仍待独立测量。完整输出见 SH-Better-UI 的 `build/urte-benchmark-final.log`。

## Forge 客户端

在隔离 Forge 47.4.16 实例加载两个发布包。简体中文下，用 1280 × 840、GUI Scale 2 打开结构章节，确认按文字范围命中模型链接、同一行的留白不响应，并打开真实三维模型。将窗口切到 720 × 520 后打开遥测章节，核对公共入口的无数据提示。保持 720 × 520 切到 GUI Scale 1，确认重新排版和目录恢复。保留了四张截图，实例在最后一张截图后正常退出。

复测脚本为 [`urte_acceptance.js`](../../src/test/kubejs/urte_acceptance.js)。证据位于 `tmp/urte-forge-024857/client-final-stdout.log` 和该目录的 `screenshots`。试验实例中的 JAR 散列与构建产物一致。

| 发布包 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.5.Alpha.1.jar` | `25DC0B61FBBB278B9E9E9C68980A00F120D0D81642DA6214EDE10EA21351DE7E` |
| `sh_better_ui-forge-1.20.1-1.0.14.jar` | `FE1ED66F65657503E0F146C3EC9A501A2B36BD3FFCF70680B4D5A67A7DE6FC63` |

## 继续验收

后续功能和验收矩阵见 [项目待办](../../TODO.md)。
