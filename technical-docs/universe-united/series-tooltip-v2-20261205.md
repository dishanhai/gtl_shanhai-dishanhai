# 寰宇联合集团系列 Tooltip V2

## P0 源码审查

审查基线为 GTSH `2381f577` 及当时的工作树。旧版对照来自同日 Forge 验收包的原始截图，简体中文、GUI Scale 2、背包与 JEI。该截图记录的候选 SHA-256 为 `1ecada45c55357318603c258fa74b153242e667a17688c045e24fde7b62a7cd5`。本轮构建及现场截图按实际加载包记录。[旧版 JEI 展开图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-20261205/jei-expanded-device.png) · [基线包与同日旧验收](series-tooltip-20261205.md)

| 入口 | 审查结果 | V2 处理 |
| --- | --- | --- |
| 原生物品及 JEI 单件 | Forge `GatherComponents` 收集第三方行，`Pre` 进入 UUK `TooltipSurface`。旧系列页眉紧跟原版名称，自身再显示系列短名与分类。 | 同一页眉测量部门、原生正式名称、英文名、工程等级与真实编号。第三方组件在语义区块末尾以原生 `ClientTooltipComponent` 绘制。 |
| 摘星者 | `StarLifterTooltip` 持有四重星环档案和交互，原生图像附加行、自定义名称及极小尺寸可触发已有回退。 | 主机沿用档案，零部件默认走共用紧凑悬停，按住实际绑定的详情或结构键可回到原有多页档案。采集窗使用独立磁场收束代理。 |
| 归墟 | `GuixuTooltip` 组装档案等级、铭文、槽位和授权。旧系列代码再添加制造文字与按键提示。 | 使用 `EngineeringCatalog` 和归墟读数。默认显示核心用途和关键槽位。使用统一的详情绑定打开扩展容量、增益和挂载说明。 |
| 混沌演算 | 主控是 `OrbitalControllerMachine.ControllerBlock`。旧分类及物品详情只检查 `ChaosDeviceBlock`，主控落入通用系列图形，正文停留在注册时的检修提示。 | `ChaosDeviceBlock.deviceOf` 用于主控与各注册零部件。新增正式工程用途、等级、铭文和结构说明。检修文字位于操作区。 |
| 以太相 | 注册的成型说明和配方来自 `AetherophasicEnginePreviewMachine`，现场结算刻由设备给出。正式研发归属仍待确认。 | 沿用现有功能与装配资料，采用青绿色相位主题及控制器、相位、结构和输运代理。 |
| JEI 系列格 | `SeriesOverlay` 使用 `SeriesGridSource` 计算实际分类及过滤数。目录装饰原裁剪范围含关闭按钮及分类行。 | 系列格复用 UUK 页眉和计数行，装饰限制在标题右侧区域。JEI 紧凑别名读取 `IIngredientManager`，搜索索引仍从原始注册入口获得。 |
| Jade 与终端 | Jade 独立承载实时数据，原生页眉包含方块名称。归墟挂载和摘星者终端各有原有控制。 | 归墟、以太相、混沌演算的系列 Jade 行共用材质适配。摘星者沿用已有遥测面板，终端提示采用系列材质。 |

## 资料与输入

- 归墟显示目录中的 `ITC-GX-*`、分类、制造组织和技术授权。摘星者显示目录提供的型号、修订和实际物品级别。混沌演算及以太相有注册 ID，未登记的正式工程编号及修订在页眉省略。
- 混沌演算主控铭文为「以宇宙为源，以万物为介质，以因果为逻辑。万物皆可演算，未来仍由文明选择。」简体、繁体和英文资源承载同一含义。原有检修、启停和认证说明继续保存在各自的操作层级。
- Shift、Ctrl 读取 GTSH 绑定。内容超过普通物品悬停可用高度时沿用已存在的档案翻页键。分页保留第三方行及其组件；超过单页高度的原生图片保留平台路径。D/G 的输入及入口由原工程档案与指南处理。
- 原版兼容模式保留设备内容及既有提供器，静态模式保留识别图形。隔离实例的 `gtlcore-1.2.3.3-fix4.jar` 由 `JeiMeInventoryTooltip.TooltipListener` 和 `MeInventoryAmountProvider` 接入 JEI、Jade。两者读取 `MeInventoryAmountClient` 的服务端响应，使用可选精确数量；系列层保留这些原生组件及其数值。

## 源码与设计

- `SeriesTooltipCatalog` 提供所属系列、实际注册分类、工程身份和代理资源；`SeriesTooltipContent` 组织已有数据；`SeriesTooltips` 在 UUK 集成面测量并绘制；`SeriesTooltipPages` 使用实际组件行高进行分页。
- `SeriesTooltipArt` 在资源重载阶段准备有限 SVG 图元。混沌主控的三个机械转子在各自投影轴运动，戴森节点绕局部轴转动，戴森壳片沿有限行程展开。其他混沌设备沿用 28 项独立资源。
- [V2 四主机可编辑设计 SVG](../../design/tooltip/series-v2.svg) · [布局、运行状态、Jade、JEI 与设备矢量源](../../design/tooltip/README.md)

## 验收范围

首轮 V2 实机加载 Forge 47.4.16 正式包，GTSH 产物 SHA-256 为 `36a67a84c22557400b945a50dee52fc7e4a797e5a873c4210aa2a9075d458817`。隔离存档逐项核对了 28 个混沌设备的注册 ID。JEI 四系列的分类总数与当前筛选结果一致，分别为 14、9、9、28；展开混沌目录后实际悬停到主控，显示紧凑搜索别名。完成了 GUI Scale 2、4、32 次快速切换及原版兼容模式用例。[实机日志](verification/series-tooltip-v2-20261205/inventory-jei.txt) · [展开目录与主控](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/jei-expanded-device.png)

[四系列对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/four-series-default.jpg) · [T0～T3 对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/effect-levels.jpg) · [28 个设备的实机图集](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/chaos-device-captures.jpg) · [101 个实际游戏帧的悬停录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/hover-switches.mp4)

首轮 SHDT 短时实机采样结果以毫秒计。正文和第三方组件的原生绘制时间仍包含在合成阶段。[原始阶段数据](verification/series-tooltip-v2-20261205/shdt-tooltip.csv)

| 阶段 | 样本数 | CPU 中位数／P95 | GPU 中位数／P95 |
| --- | ---: | ---: | ---: |
| 布局 | 1,515 | 0.012／0.022 | — |
| 页眉文本 | 1,515 | 0.042／0.101 | — |
| 装饰 | 1,515 | 0.015／0.034 | — |
| 矢量 | 1,515 | 0.018／0.042 | 0.001／0.002 |
| 合成 | 1,515 | 0.244／0.542 | — |

最终候选 `4.9.6.Alpha.1` SHA-256 为 `86c9aa569f67484729f444a8972433823a2f6af3416a3f8166e0e84ef7416b9a`。11 项定向测试通过。`releaseJar` 与针对正式产物的 `verifyModJar` 通过。指引扫描覆盖 9,658 个语言键、106 个 UKN 资源和 93 个 GuideME 页面，零错误。隔离 Forge 客户端以退出码 0 结束。

720 × 420 窗口使用实际 GUI Scale 2。JEI 报告 FTB 快捷按钮的占用范围后，归墟详情重新分页并避开按钮；实际 Page Down 事件从第 1 页进入第 2 页。在同一候选的常规窗口使用 Ctrl 展开混沌主控归属。通过客户端配置展开了归墟工程详情，夹具未成功送达 Shift 保持状态。动态、静态与原版兼容三个模式均保存了 720 × 420 实机画面。[候选实机日志](verification/series-tooltip-v2-20261205/final-forge.txt) · [归墟第一页](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/narrow-guixu-page-1.png) · [归墟第二页](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/narrow-guixu-page-2.png) · [混沌 Ctrl](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/chaos-ctrl.png) · [动态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/narrow-chaos-light.png) · [静态](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/narrow-chaos-static.png) · [原版兼容](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/series-tooltip-v2-20261205/narrow-chaos-vanilla.png)

最终候选的 SHDT 短时采样每阶段 545 个。矢量 CPU／GPU P95 分别为 0.042／0.002 ms，合成 CPU P95 为 0.574 ms。[最终候选阶段数据](verification/series-tooltip-v2-20261205/final-shdt-tooltip.csv)

双视界和混沌演算的长时间遥测、真实 AE2 联机与断线库存、D/G 实际打开目标、全部终端提示、实际高 DPI 和资源重载仍需要逐项复验。Ctrl 目前提供系列归属与混沌主控的结构分支说明，独立可交互拓扑待接入。归墟第二页中的耗电系数仍按现有档案格式显示计算值的浮点尾数。

## 混沌演算专项迭代

以工作树所在的 `2381f577` 和现有 Forge 包 `724a4607665270b559a9843d5eaf42325d925eba54c71e78e05c26aa77cd6a5d` 为对照。重新在隔离客户端记录了简中、GUI Scale 2、1440 × 900 的背包主控和展开目录。展开目录顶部黑矩形对应 UUK `SearchField` 的默认 `EditBox` 底板。底部输入框属于 JEI 全局筛选。

| 文件 | 调整 |
| --- | --- |
| [SeriesTooltips.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltips.java) | 使用 GUI 逻辑宽度的 65% 作为系列卡片上限，并按层级限制正文宽度。页眉按字体测量部门、正式名称、英文名和类别。移除重复的短横线，为实际出现的工程详情、结构归属提供独立分区。 |
| [SeriesTooltipCatalog.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipCatalog.java) · [ChaosItemDetails.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/ChaosItemDetails.java) | 将普通部件归入 T1，演算矩阵、因果逻辑、关键能源和时空设备归入 T2，主控制中枢归入 T3。T2 默认提供已有子系统分类与部件用途。T 级在这里决定悬停信息密度。 |
| [SeriesTooltipContent.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipContent.java) · [SeriesTooltipPages.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipPages.java) | 根据修饰键分别显示工程详情与结构归属。分页保留有空间容纳的标题和首条内容，第三方组件维持原有类型及顺序。项目制造文字使用系列色。 |
| [DShanhaiAttributionAPI.java](../../src/main/java/com/dishanhai/gt_shanhai/api/DShanhaiAttributionAPI.java) | 系列主题启用时，官方添加或修改署名使用系列色，并保留对应本地化键与归属规则。 |
| [SeriesTooltipInput.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipInput.java) · [SeriesTooltipOptions.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipOptions.java) · [ShanhaiTooltips.java](../../src/main/java/com/dishanhai/gt_shanhai/client/gui/ShanhaiTooltips.java) | 与 SHCLIB HUD 共用 UUK `UiShortcutKeycaps`，依已绑定的键位组装原生富文本。共享低性能设置将系列主题切到静态，JEI 悬停应用单独的动效设置。 |
| [SeriesOverlay.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/jei/series/SeriesOverlay.kt) · [三语资源](../../src/main/resources/assets/gt_shanhai/lang) | 系列内搜索采用 UUK Liquid Glass 输入样式，给页首底线留出间距。三语新增两个分区标题，原有翻页与高级提示继续走原生组件。 |
| [混沌组件 SVG](../../src/main/resources/assets/gt_shanhai/tooltip/chaos_computation) | 为承力合金、装甲、梁、陶瓷、检修平台、星环接头和戴森壳接头补充结构演示。数据总线增加固定方向箭头。图层参数由已有 SVG 缓存加载。演示状态源于客户端动画时间。 |
| [SeriesTooltipAssetsTest.java](../../src/test/java/com/dishanhai/gt_shanhai/client/gui/tooltip/SeriesTooltipAssetsTest.java) · [Forge 验收夹具](../../src/test/kubejs/series_tooltip_acceptance.js) | 逐个校验动态图层。客户端夹具核对截图对应物品，增加修饰键、屏幕边界、搜索、关闭、英文资源重载和实际 AE2 库存入口。 |

原文中的 `工程详情`、`结构归属` 保留原义，原先连续显示的按键名称替换成随映射变化的键帽。主控原有铭文、说明及操作文字继续使用既有键。结构、能源与队列的真实状态仍由设备界面和 Jade 读取。

中间候选在 720 × 420、GUI Scale 2 下的默认主控由三页压缩至一页，Shift + Ctrl 由七页压缩至四页。高窗口仍采用完整示意图区。实机四角使用相同 Forge 原生物品 Tooltip 入口与四个独立锚点。第一次四角夹具在 Rhino 的 `renderTooltip` 重载选择中出错，改用实际 Forge JAR 的签名后覆盖四个锚点。

「工程系列 Tooltip」配置中的「背景特效强度」设为 0 可关闭背景装饰。「静态主题」和共享低性能模式保留工程示意图与信息，并停止示意图与悬停装饰的动画。「轻量动态」保留低强度原理演示，「设备动态图形」控制整个插图区域的显隐。

### 正式候选复验

Forge 1.20.1／47.4.16。GTSH `4.9.6.Alpha.1` 的实机加载包 SHA-256 为 `503c07619c127b24912f88a50251cfc4382cf2e53488948880e8ac036d8f349c`。JDK 21 与 Gradle 8.8 执行 8 项定向测试、`releaseJar` 和 `verifyModJar` 均通过。包内 28 个组件及两个共享图案的 SVG 与源码字节一致。指引扫描覆盖 9,667 个语言键、106 个 UKN 资源及 93 个 GuideME 页面，零错误。

- 背包逐个核对 28 个注册 ID 对应的画面，主控在 GUI Scale 2 的默认、Shift、Ctrl、组合键均命中预期。窗口覆盖 720 × 420、1440 × 900 及 1600 × 1000，GUI Scale 2 和 4，并记录四角、简中、英文重载、减少动画、共享低性能和原版兼容的画面。[28 个组件](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/chaos-device-captures.jpg) · [窄窗组合键](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/controller-both.png) · [英文主控](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/controller-en-us.png)
- JEI 验证展开、切换到「控制」分类、局部搜索过滤成零项、关闭目录和连续 32 次悬停切换。截图保留 JEI 搜索别名及 GTSH 系列色署名。回放由实机连续抓取的 98 帧编码。[JEI 分类与别名](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/jei-series-control.png) · [悬停录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/hover-switches.mp4)
- AE2 15.4.10 的真实 ME Chest 写入 12,345 个主控，客户端收到相同数量。在 GUI Scale 4 从原生库存槽打开系列卡片，Page Down 后可见注册 ID、AE2 的 `Stored: 12,345` 和 `Serial: 1`。候选客户端及其内置服务器正常保存并退出。[AE2 库存明细](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/chaos-tooltip-v2-follow-up/controller-ae2-stock-page-2.png) · [实机日志](verification/chaos-tooltip-v2-follow-up/forge.txt)
- 固定悬停 30.04 秒，889 个合成阶段样本的 CPU P95 为 0.308 ms，矢量 GPU P95 为 0.002 ms。JEI 连续切换阶段的合成 CPU P95 为 0.211 ms，矢量 GPU P95 为 0.001 ms。30 个进程工作集样本位于 8,519.3–8,690.3 MiB。该内存采样对应整个整合包进程。[性能与原始数据](verification/chaos-tooltip-v2-follow-up/performance.md)

专服重连、AE2 零库存和断线、EMI、高 DPI、超高原生图像组件，以及比本轮更长的堆和显存采样仍待复验。[待验收项](../../TODO.md#寰宇联合集团-tooltip)
