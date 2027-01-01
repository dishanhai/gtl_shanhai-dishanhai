# 文明历史与世界线 · 知识中枢验收

## 验收入口

- `/ukn gt_shanhai:worldview_index#overview` 打开文明历史档案目录。
- `/ukn gt_shanhai:worldview_index#worldline_map` 打开世界线图谱。
- `/ukn gt_shanhai:worldview_index#cosmology_map` 打开正反宇宙拓扑。
- [客户端夹具](../../../../../src/test/kubejs/worldview_archive_acceptance.js)在独立 Forge 世界中依次验证链接、节点定位、缩放、拖动取消、全屏、减弱动效、返回锚点和观星台跳转。
- [JVM 资源测试](../../../../../src/test/kotlin/com/dishanhai/uge/WorldviewGraphTest.kt)验证两张图的三语拓扑、27 个节点的公开档案目标、搜索深链接及 UGB 往返。

## 实现位置

三语索引中的公开档案链接、图谱节点、边、布局坐标和本地化文案都由 [worldview_index.md](../../../../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/worldview_index.md) 提供。世界线图使用独立节点表示五条分支，只有「桥与门」继续连到星火主线。拓扑图区分宇宙中心、桥、门、容量和建造历史。

[档案目录](../../../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)将公开索引加入快捷入口，沿用既有检索、收藏和阅读历史。[图谱窗口](../../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt)在历史图谱首次打开时适配全图。[图谱渲染](../../../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScene.kt)按实际设备像素决定在历史概览显示标题。

## 预验收

Windows 客户端、JDK 21.0.11、Forge 47.4.16、Minecraft 1.20.1、简体中文。测试使用旧版 GTSH 和新增档案源资源包，旧包缺两篇人文档案。夹具加载隔离的旧存档并完成保存退出。[日志](preliminary.log)

12 项检查通过。覆盖目录打开、两张图和 27 个节点加载、键盘定位《桥与门》和正宇宙中心、指针锚定缩放、节点打开档案及返回图谱锚点。

[目录 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/preliminary/worldview-archive-wide.png) · [世界线 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/preliminary/worldview-worldlines-wide.png) · [桥与门 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/preliminary/worldview-worldlines-bridge-and-gate.png) · [宇宙拓扑 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/preliminary/worldview-cosmology-narrow.png) · [中心定位 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/preliminary/worldview-cosmology-focus.png)

图谱首开计时从命令发出到客户端 tick 第一次观察到几何就绪，包含渲染、调度和轮询。稳定阶段开启内置图谱 CPU 计时约 2.5 秒。摘星者工艺流程用作同机参照，场景与图谱内容存在差异。整帧环形记录包含启动和其他渲染工作。

| 视图 | 节点数 | 首次观察就绪 | 图谱 CPU 样本数 | 图谱 CPU P50 / P95 / P99 |
| --- | ---: | ---: | ---: | ---: |
| 摘星者工艺流程 | 16 | 4501 ms | 74 | 0.79 / 2.53 / 3.51 ms |
| 世界线 | 15 | 1232 ms | 76 | 0.26 / 0.48 / 0.51 ms |
| 正反宇宙拓扑 | 12 | 500 ms | — | — |

预验收截图显示旧版工具栏将历史图谱归为“工艺流程”，默认视野需手动调成全图。后续实现让内置历史图谱的首次视野适配全图，并在目录使用“知识图谱”。

## 发行包首轮

夹具使用 SH-Better-UI 1.0.18、SH-Common-Lib 0.4.1 和 GTSH 发行包，读取包内资源。GTSH SHA-256 为 `DF55214339017DC001794F3C261EFB5670D286A84B79469A725BE7C34CB172C8`。配备 NVIDIA GeForce RTX 4060 Laptop GPU 的客户端完成 19 项断言，涵盖宽屏与窄屏首开全图、拖动取消、全屏、减弱动效、125% 文本比例和观星台打开文明历史。隔离服务器保存后退出。[日志](release-first.log)

| 视图 | 节点数 | 首次观察就绪 | 图谱 CPU 样本 | 图谱 CPU P50 / P95 / P99 | 客户端帧时间 P50 / P95 / P99 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 摘星者工艺流程 | 16 | 2657 ms | 342 | 0.32 / 0.70 / 1.17 ms | 5.76 / 9.22 / 13.35 ms |
| 世界线 | 15 | 591 ms | 400 | 0.28 / 0.55 / 0.82 ms | 5.38 / 8.28 / 8.65 ms |
| 正反宇宙拓扑 | 12 | 499 ms | — | — | — |

此轮观察到低缩放下原有细节阈值隐藏了全图标签。归档图谱已按设备像素保留可显示标题。内置 SVG 原生解析器也报告了标题节点解析错误，现由三语档案标题提供对应说明。12 张 SVG 已通过 SH-Better-UI 1.0.18 的生产解析器，且未产生诊断。[解析日志](../svg-loader.log)

观星台返回断言在当前档案关闭动画结束前读取终端字段。夹具现等待实际切回员工终端，再核对观察状态和焦点。

## 最终发行包实机验收

使用冻结的 Forge 发行包，SHA-256 为 `C7A5F2BAD45F57CA5E4BCF3AD6244C568566F1690812E295BD18B7BF909D329E`。夹具读取包内档案和 SVG，打开隔离的既有存档。23 项断言全部通过，服务端完成保存并退出，客户端 JVM 已退出。[最终日志](release.log)

- 两张图在游戏内通过生产 SVG 解析且无诊断。世界线首开覆盖五个分支并显示标题，正反宇宙拓扑在窄屏包含两侧宇宙。
- 键盘分别定位《桥与门》和正宇宙中心。指针缩放保持锚点，取消拖动恢复相机，图节点可打开档案，返回恢复图谱锚点。窄屏开启 125% 文本比例，核验全屏与减弱动效下的返回。
- 员工终端可打开观星台，观星台历史入口直达文明档案索引。关掉档案后，观察会话和原按钮焦点均恢复。

[档案目录 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-archive-wide.png) · [世界线全图 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-worldlines-wide.png) · [桥与门定位 1440×900](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-worldlines-bridge-and-gate.png)

[档案 125% 文本 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-archive-narrow-font125.png) · [拓扑全图 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-cosmology-narrow.png) · [拓扑节点定位 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-cosmology-focus.png) · [拓扑全屏 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-cosmology-fullscreen.png) · [观星台 960×540](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/worldview-20261203/ukn/release/worldview-observatory.png)

1440×900 使用 GUI 比例 2，960×540 使用比例 3。两张宽屏图谱各采样约 2.5 秒，客户端帧时间均为 240 条。数据来自同机参照及独立客户端实测，反映该组窗口尺寸、语言和场景负载。

| 视图 | 首次观察就绪 | 图谱 CPU 样本 | 图谱 CPU P50 / P95 / P99 | 客户端帧时间 P50 / P95 / P99 |
| --- | ---: | ---: | ---: | ---: |
| 摘星者工艺流程 | 2417 ms | 294 | 0.37 / 0.82 / 1.35 ms | 6.74 / 12.62 / 14.13 ms |
| 世界线 | 507 ms | 325 | 0.38 / 0.66 / 1.35 ms | 6.94 / 12.32 / 19.23 ms |
| 正反宇宙拓扑 | 534 ms | — | — | — |

三语索引及节点跳转已自动验证。上述客户端截图与交互采样采用简体中文。独立 GPU 耗时、显存、长期占用及跨设备差异仍缺测量。
