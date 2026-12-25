# 千载星辰配方与物品档案

## 2026-12-25 天气栏避让与动态背景

入口为准星指向千载星辰方块，按住 Jade 详情键比较批次读数。基线为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 加已有改动。旧包和现场条件见下方遥测验收。同一隔离存档的三语截图中，1920 × 1080、GUI Scale 4 时，英文缺料提示盖住左侧天气栏 60 像素，繁中高对比运行面板盖住 80 像素。

### 边界与读数

- [客户端兼容入口](../src/main/java/com/dishanhai/gt_shanhai/mixin/PlayerInfoHudBoundsMixin.java)只观察 SHCLIB 实际交给 UUK 绘制的玩家信息栏矩形。[边界记录](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/PlayerInfoHudBounds.java)最多保留一帧，以适应两个 HUD 的渲染顺序。打开界面、切换世界或变更窗口尺寸与缩放时，旧边界失效。
- [布局](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeLayout.java)从 Jade 算出的实际位置出发，保留准星及底部空间。若与信息栏的间隔不足 6 个 GUI 单位，比较四侧候选位置，优先选择不重叠且移动距离短的位置。屏幕过窄时尽量减少重叠。背景、正文和附加诊断一起移动。玩家的锚点、信息栏设置和其他系列保持原样。
- [遥测面板](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadePanel.java)在详情中将上刻实际读数、本批额定和近期合计按发电与算力两列右对齐。第一行强调本机实产。进度、刻数和余量共用一行，数字过长时按测量宽度换行。英文简版将「Power · last tick」「CWU · last tick」改为「EU last tick」「CWU last tick」，单位沿用 EU/t 和 CWU/t。保留 Jade 朗读、原生坐标、延迟、耗时倍率和服务端采样口径。

### 星空与降级

[背景着色器](../src/main/resources/assets/gt_shanhai/shaders/core/millennium_jade_sky.fsh)使用独立的无纹理矩形。星带、弧线和掠过的星点集中于标题，底边仅保留微弱的色带。背景周期为 14.4 秒，图标周期仍为 4.8 秒。背景强度和整体透明度分别响应系列选项和 Jade 的淡入淡出。关闭 Jade 动画、静态质量或减少动态效果时固定相位。高对比模式与背景加载失败时使用 UUK 底板。

早期试验包曾与终端星空重名，已弃用。最终 Jade 资源使用 `millennium_jade_sky`，终端的 `millennium_sky` 顶点、片元和配置三份资源与上版实机包字节一致。[专项测试](../src/test/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeTest.java)检查两套着色器的输入和命名，以及边界避让。独立 OpenGL 3.3 测试在 RTX 4060 Laptop 上以 96 个相位采集两个周期，周期重复结果一致，未测试游戏性能。

### 构建与复验

GTSH Forge 5.0.0 主包 `build/mj24/out/libs/gt_shanhai-5.0.0.jar`，SHA-256 为 `46ffab9b7e779b88a2f258d2d5744f717b1e864982cd57f96151e73e5932461b`，含并行工作区改动，协议 55。首轮全量测试遇到并行新增矿机仓的 JEI 归类与期望数量不一致。并行改动补齐后重跑 `releaseJar`、`fullTest` 及产物的 `verifyModJar` 均通过。JVM 共 4,665 项，失败 0、跳过 6，Jade 专项 15 项全部通过。本轮未修改网络协议或部署到现用实例。

在 1920 × 1080、GUI Scale 4 下，用石头对照图定位 SHCLIB 右边界，再用各场景截图中的 Jade 左边框测量间距。下表单位为物理像素，负数表示遮挡，零表示贴边。编译使用 SH-Better-UI 1.0.18 dev，隔离客户端使用 SH-Better-UI 1.0.19、SHCLIB 0.4.2 和 Jade 11.13.3。

| 语言与配色 | 发电 | 缺料 | 装甲 | 科研接收舱 | 主控详情 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 简中 | 100 → 88 | 120 → 108 | 120 → 120 | 120 → 120 | 236 → 176 |
| 英文 | 0 → 24 | −60 → 24 | −60 → 24 | −44 → 24 | 132 → 24 |
| 繁中高对比 | −80 → 24 | −60 → 24 | −60 → 24 | −60 → 24 | 104 → 24 |

英文简版发电面板的 Jade 实际缩放从 0.818 提升至 1.000，详情从 0.509 提升至 0.635。繁中详情从 0.574 提升至 0.684。简中详情截图在 118 / 600 刻时，近 20 刻中有 19 刻产出，合计 1.9E20 EU 和 9,728 CWU。后续在 124 / 600 刻读取到 2E20 EU 和 10,240 CWU。本批额定始终为 1E19 EU/t 和 512 CWU/t。截图与下次读数的采样时刻有别。

三套隔离客户端的实拍目录为 `build/mj24/{jadeMovie,jadeSkyEn,jadeSkyTw}/game/screenshots/`。已核对主包哈希、运行时类来源与 Jade 插件注册。三次退出码均为 0。各 27 个场景，每场景 4 帧，共 324 张，覆盖 13 个方块、运行与暂停恢复、缺料、详情、GUI Scale 2 和 4、Jade 1.7 倍及开关。各语言的 13 个图标及运行主控均有帧间变化。关闭动画后，装甲图标与背景在抽检中保持静止。高对比模式下的标题背景保持纯色。简中另录 288 张连续截图，按每秒 20 帧合成 14.4 秒片段，逐帧确认面板边界稳定。该片段只用于演示。

边界检测按实际截图复核。简中待机主控的前两帧有任务通知短暂覆盖右上角，改用完整左边和通知下方的双侧边框定位，保留对图标和标题的检查。星核网架标题间隙有亮度变化，单独比对浅色字形后未发现文字位移。原有 ModernFix 的 BufferBuilder 退出警告仍在。自定义 HUD 位置、极窄窗口与多人专服仍待验收。

## 2026-12-25 千载星辰 Jade 遥测

入口为准星指向主控或专用仓室，按住 Jade 详情键查看第二层读数。基线为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 加工作区改动，Forge 47.4.16、Jade 11.13.3、简中、1920 × 1080、GUI Scale 4。调整前的主控发电和详情图在 `build/mj24/layout/game/screenshots/jade-{running,controlDetail}.png`。原面板显示上刻产出、整数进度和接口安装说明。

### 读数含义

| 显示 | 来源与限制 |
| --- | --- |
| 上刻发电、上刻算力 | [主控](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumControllerMachine.java)读取上一个完整游戏刻。有线按实际推进的 GT 配方输出计，无线按电网入账计。算力为本机产入共用缓冲的量，下游使用量未知。切换批次时，上刻产出可能属于上一批。 |
| 本批、余下工作刻 | 已扣料配方的进度和时长。百分比截取一位小数，100.0% 仍可能等待出料。剩余工作刻不含暂停与等待时间。 |
| 燃料、本批额定 | 沿用生产终端计算。以本批锁定的燃料与时长确认档位、策略和供电路径。当前计划和下一批设定不参与计算。 |
| 近若干刻合计 | [产出采样](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumOutputSample.java)按游戏刻保存最近 20 个完整刻和正在写入的刻。刚成型时只显示已有的完整刻数。合计可以跨批次，空闲刻计零，发电量和算力均按大整数求和。 |
| 运行受阻 | [Jade 数据](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeData.java)只接受已知原因码。计划损坏优先于满进度推断，缺算力输出接口与缺料各自显示。未开始的计划不生成批次读数。 |
| 仓室状态 | 燃料仓、算力发射仓和科研接收舱读取本仓的安装状态。科研接收舱只报告是否保存无线配对，不探测发射端、网络连通性或可用算力。 |

[面板](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadePanel.java)将原「上刻产出」分为两列。主控成型后有遥测时，按住详情键显示额定和合计，未成型时保留接口说明。三语资源沿用原有计量单位与档位名称。数据继续通过 Jade 的可选标签发送，缺少新字段时不补造数值。未新增存档字段、查询物料库存或传输接收端坐标。

### 遥测验收

GTSH 5.0.0 的 Forge 主包为 `build/mj24/out/libs/gt_shanhai-5.0.0.jar`，SHA-256 为 `21210ec79c9274be706e0ce382c90a5490e48d0c6700cc105ae0ef9ebd286e6d`，协议 54，包含工作区其他改动。`releaseJar fullTest` 与 `verifyModJar` 通过。JVM 共 4,629 项，失败 0、跳过 6，其中 [Jade 专项](../src/test/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeTest.java) 12 项、[排程及采样](../src/test/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumScheduleTest.java) 14 项通过。三语指引检查 0 错误。

隔离存档用主控的排程入口创建缺料任务，再向输入总线放入龙反物质燃料棒。主控实际推进一批 600 刻的配方。脚本通过 `setWorkingEnabled` 暂停和恢复，通过 Jade 按键状态切换详情。简中运行详情为 120 / 600 刻、20.0%、余 480 刻。上刻产出为 1E19 EU/t 和 512 CWU/t，连续 20 刻的合计为 2E20 EU 和 10,240 CWU。

简中服务端在 147 / 600 刻暂停，上刻读数归零时，20 刻窗口还留有 11 刻产出。随后合计也归零，批次进度与额定值不变。恢复后在 162 / 600 刻采样，窗口计入 14 个已完成的工作刻，得到 1.4E20 EU 和 7,168 CWU。当前正在写入的刻不参与合计。

首轮实测发现暂停和缺料提示重复。面板只合并 GT 同一提供者中与当前原因完全匹配的单条通用提示。带有具体材料、其他参数或并列信息的提示继续显示。复验核对了简版及详情页的提示来源。

最终验收截图在 `build/mj24/{telemetryFinal,telemetryAimEn,telemetryContrastTw}/game/screenshots/`。简中、英文、繁中高对比各 27 组，每组 4 帧。三次均确认主包哈希、相关类的加载来源和 Jade 插件注册，退出码均为 0。检查覆盖 13 个方块、缺料、运行、暂停、恢复、未成型、详情、石头对照、GUI Scale 2 和 4、Jade 1.7 倍及系列开关。三份 `*-motion.log` 共 324 次边界测量，面板均在视口内。各语言下，13 个图标及运行中的主控图标均有变化，关闭 Jade 动画后装甲图标保持静止。

主包内 `text_binary/lang.bin.xz` 的 14 个遥测键在简中、繁中和英文下均与源文件一致。旧版与本版的图标着色器及其配置文件逐字节一致。英文首轮的科研接收舱末帧因视角偏移拍到石头，固定视角后重新采集。繁中首轮仅修改测试副本的旧版 TOML，运行时仍为普通配色。另一个隔离副本启用 UUK 模块设置后，`UiPreferences.configured().highContrast()` 返回真。繁中燃料棒名称和 GTL 倍率提示沿用依赖提供的英文。

在此分辨率和缩放下，英文与繁中的部分简版面板仍会盖住左侧 SHCLIB 英文天气行末尾。保留玩家配置的 Jade 锚点和外部 HUD 布局。基线和本轮客户端退出时都出现了 ModernFix 的 BufferBuilder 提示，尚未定位来源。多人专服同步、实体按键与旁白、已安装到摘星者的科研接收舱、满输出等待和有线发电的实机读数待验。没有替换现用实例的模组。

## 2026-12-24 千载星辰系列 Jade

本次排版调整以同日手绘着色器版本为对照。提交基线为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 加工作区改动。入口是准星指向方块及按住 Jade 详情键，基线使用 `build/mj24/hand/game/screenshots/` 下的 `jade-running.png`、`jade-armor.png`、`jade-controlDetail.png`。分辨率 1920 × 1080，简中，GUI Scale 4。调整前铭文在首行，详情中的模式列表和延迟等信息单独占六行。

准星指向世界中的主控、球壳、控制舱或专用仓室。源码基线为 `b907bfa357ccfdfc26fadf413520dc3580cac8da` 加工作区已有改动。用户图一显示通用灰底、主机状态和「执枢御星」，图二为摘星者专属面板。原图的实际 JAR 和缩放未知。

隔离对照使用 Forge 47.4.16、Jade 11.13.3、简中、GUI Scale 4 和同一份 AsteriaQA 存档的独立副本。基线主包 SHA-256 为 `e34a09b0ca765c6579ab8cc8c1890a670771408aa8ae8a0c6affdbf282e010d4`，截图目录为 `build/mj24/base/game/screenshots/`。

### 显示范围

[工程系列提供者](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/EngineeringSeriesJadeProvider.java)沿用「工程系列信息」开关。识别使用[物品档案](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/MillenniumDossier.java)的注册名集合，覆盖[内置方块标签](../src/main/resources/data/gt_shanhai/tags/blocks/millennium_stars.json)中的主机、八种球壳及星核部件、控制舱外壳和三种仓室。微缩模型、通用 GT 仓室、伪装目标和已由动态球壳接管的方块不进入面板。摘星者已接管的科研接收舱沿用其兼容信息页。

[系列面板](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadePanel.java)将名称和工况或分类放在首行。主控第二行显示结构阶段和当前批次的模式。若当前设定与本批不同，另列新设定。部件第二行说明用途。例如「千载星辰·外层装甲」显示为「外层装甲」，页脚写「千载星辰 · 重甲覆星」。物品自定义名称保留原文，Jade 朗读使用全名。

[读数排版](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeLayout.java)将上刻发电量与算力对齐，数字放大，单位保留正文字号。右栏按批次总时长预留宽度，分度尺横贯两栏。空间不足时，先将批次移到下一行，再将两个读数分行。只有可核验的批次显示分度尺。页脚右侧的「按住 左Shift 查看工程详情」缩为「左Shift  工程详情」，随 Jade 键位变化，朗读保留完整提示。

按住 Jade 详情键可以查看安装说明。主控已有可靠读数时，原生模式列表由标题下的模式信息接替。坐标、延迟和倍率在详情中尽量同行，空间不足时保留原生排列。第三方诊断和知识中枢入口仍由各自的提供者绘制。

### 图标与动作

[绘制入口](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeArt.java)复用现有顶点着色器，每次只提交一个 48 × 40 的矩形。[片元着色器](../src/main/resources/assets/gt_shanhai/shaders/core/millennium_jade.fsh)在局部坐标中计算笔压、曲线、色块、遮挡和动作，无图像采样。主周期 4.8 秒，短动作每 2.4 秒重复，局部笔触按 10 Hz 更新。星体遮挡和刻度进度各有独立依据，只有分度尺代表加工进度。

| 部位 | 图案与动作 |
| --- | --- |
| 主控、星核、日冕层 | 卫星沿斜轨绕行，星核四角星伸展，日冕各束错峰舒展 |
| 外层装甲、板缘框架、反射内衬、信标灯 | 甲板逐层抬落，铜扣沿框架开合，凹面镜扫光，双灯先后点亮 |
| 五边形枢纽、星核网架 | 枢纽轮辐微转，网架和中心星光反向摆动 |
| 控制舱外壳、等离子体燃料仓 | 两扇舱门错开，火焰从底部伸展 |
| 算力发射仓、科研接收舱 | 波纹向外传递，星光落向打开的书页 |

Jade 关闭动画、系列设为静态、启用减动或低性能模式时显示静帧。着色器不可用或宽度不足时保留原生方块图标，关闭系列开关时回到常规 Jade。材质仅用于准星提示，未替换世界方块和背包物品的贴图。

### 数据与兼容

[服务端读数](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeData.java)走 Jade 现有数据通道，仅对真实主控读取 `hudReadings()`。发电和算力来自上一完整游戏刻的产出采样，新增标签为「上刻产出」「上刻產出」和「Last tick」。无线发电保留大整数，产出的算力不代表下游已接收的算力。缺少有效数据时保留 GT 行和待同步提示。该面板不发起库存扫描、算力调度、配方搜索或写入。未新增专属部门或工程编号。

多人环境的系列外观由客户端提供，实时读数需要服务端的同版 Jade 数据提供者。已知计划阻塞原因复用生产终端的译文，未识别的原因码不展示。没有更改 GTSH 网络协议和存档格式。

### 验收

独立 GPU 检查使用 RTX 4060 Laptop 和 OpenGL 3.3，链接实际顶点和片元着色器。每枚图标以 192 × 160 像素采集两个周期，每周期 96 帧。13 枚共 2,496 帧，逐周期画面一致，边缘透明、接缝、减动静帧和整体透明度检查通过。此检查用于验证图案，未测游戏帧率。

排版调整前的 Forge 5.0.0 主包保留在 `build/mj24/hand/game/mods/gt_shanhai-5.0.0.jar`，SHA-256 为 `7e514cc01365cb5e766264b9d41480f4dd5052fdc96edbacdb1bb97dbce86294`。使用已有工作区构建，含其他未提交改动。协议 54。`releaseJar fullTest` 和 `verifyModJar` 通过，JVM 共 4,622 项，失败 0、跳过 6。六项 [Jade 专项测试](../src/test/java/com/dishanhai/gt_shanhai/integration/jade/provider/MillenniumJadeTest.java)全部通过，包括三语键、方块与图案映射、异常数据和已扣料批次。

隔离客户端加载同一主包，截图见 `build/mj24/hand/game/screenshots/`。简中、1920 × 1080 下共 22 组 88 张。核对全部 13 个目标、石头对照、未成型、已成型待机、发电、展开详情、GUI Scale 2 和 4、Jade 1.7 倍窄宽、关停再开启工程系列。运行截图读数为 1E19 EU/t、512 CWU/t、70 / 600 刻。对比第 13、22、34、40 刻的图标，13 枚均有变化，标题对照稳定。关闭 Jade 动画后，装甲四帧的前景强差分为 0。记录见 `build/mj24/motion.log`。客户端正常退出，未替换用户实例。

### 排版复验

排版调整后的 Forge 5.0.0 主包保存在 `build/mj24/layout/game/mods/gt_shanhai-5.0.0.jar`，SHA-256 为 `13cbe790e26b9dd908283d983a332bb687f300bbe7561c68de2c0dc6dda291b9`，协议 54，包含工作区其他改动。`releaseJar fullTest` 和 `verifyModJar` 通过。JVM 共 4,624 项，失败 0、跳过 6。Jade 专项 8 项通过，新增三语部件短名与读数列宽边界检查。指引检查 0 错误。

1920 × 1080、GUI Scale 4 下，简中主控运行面板为 872 × 424 像素，装甲面板为 832 × 264 像素。展开主控时，原生的坐标、延迟和倍率合并为一行。相同高度下，面板从约 488 像素宽增至 608 像素宽，Jade 对详情页的缩放约为 0.70。英文和繁中的倍率提示较长，这三项保留各自行。繁中的 GTLCore 倍率提示沿用英文原文。

隔离客户端分别使用简中、英文和繁中。三次均核对主包哈希、类加载来源和 Jade 注册，退出码均为 0。截图位于 `build/mj24/{layout,layoutEn,layoutTw}/game/screenshots/`，每种语言检查 22 组共 88 张。三种语言均通过 13 个目标方块的名称、铭文、用途、主控读数、详情、显示开关及石头对照检查。三组 `*-motion.log` 记录面板边界、标题稳定性、图标差异和动画关停检查。264 份测量均在视口内。未替换用户实例中的模组。

英文与繁中在该测试配置下，左侧 SHCLIB 信息栏的英文天气行与顶部居中的 Jade 面板有局部重叠。保留 Jade 原有锚点和信息栏设置。待验收项包括多人专服读数、高对比与旁白、其他 HUD 组合，以及已装入摘星者的科研接收舱联动。

## 2026-12-19 恒星发电分类基线

源码基线为 `9bbbc1fbb2681ac4b45c4798213ee4026deb7210` 加本地四档发电与其他工作区改动。用户从 JEI 打开「恒星发电」，第 3/12 页的演算有算力、混沌只有发电读数，第 6/12 页的Ⅱ档星辉在Ⅰ档镍之前。两张原图 SHA-256 依次为 `eac4d28c0024d6985da0830a3d902001106a5b6f1b207095f23b25482c6ba957`、`ea00dba104d9b307ea24ca49e8ac503fd40ef4e3d23f55f986812b750563c918`，按槽宽推算 GUI Scale 4。隔离基线采用 `build/ms-dossier-1217/candidate87/screenshots/generation.png`，简中，2560×1600，GUI Scale 4。原图实际加载包未知。

### 发电与演算读数

内置的 28 种发电和 2 种纯演算沿用 JEI 的物品、流体槽和翻页。自绘部分包括标题、输送指示、每批投入量、发电功率、算力、单批电量及档位标记。原先「配方发电」和「无线电网」下只列功率与电量，现在蓝色行标出安装发射仓后的最低额定算力。整机当前实际供给以终端为准。悬停档位可查看完整批次、观测量和算力倍率。燃料棒直接使用物品名称和原有样式。

| 配方 | JEI 算力下限（CWU/t） | 同步至终端的口径 |
| --- | ---: | --- |
| Ⅰ 档 | 256 | 发电基础算力 |
| 纯演算 | 1,024 | 需光路扩容及算力发射仓，只供算力 |
| Ⅱ 档 | 512 | 发电基础算力 × 2 |
| Ⅲ 档 | 768 | 发电基础算力 × 3，含可保留主环的旧档 |
| Ⅳ 档 | 524,288 | Ⅵ 阶已完成「星环联算」，最低基数 131,072，乘 4 |

标准功率和最低算力使用不同计量单位。观测量沿用 1、3、6、12 倍权重。每刻算力保持不变时，节能能延长单批供给时间。增算调谐的最大值保持为 9,223,372,036,854,775,807 CWU/t，避免长整数溢出。

同一分类中，普通列表按Ⅰ档、纯演算、Ⅱ档、Ⅲ档、Ⅳ档排列。每档按标准功率、时长升序，外部配方在末尾保留相对顺序。筛选和收藏仍由 JEI 处理。未修改已有配方 ID。三语系列说明已同步，简中由「等离子体发电、物质合成与算力共享」调整为「用等离子体或燃料棒发电，也可合成物质、共享算力」。用量、接线和收支详见[恒星发电](millennium-generation.md)。

### 协议 53 实机检查

隔离客户端加载 [协议 53 候选包](millennium-generation.md#协议-53-验收2026-12-19)，简中，2560×1600，GUI Scale 4。使用 JEI 原生翻页核对 15 页、30 个条目的 ID、槽位和用量，另检查氦、氦演算、混沌、中子反物质棒与奇异湮灭棒的输入和说明悬停。第 4 页上方为Ⅰ档镍，下方为氦演算。第 15 页依次为永恒暗物质棒和奇异湮灭棒，两项均显示最低 524,288 CWU/t，功率分别为 1E50、1E60 EU/t。原图见 `build/stellar22/cwu/candidate3/screenshots/`。其他缩放、键盘操作、筛选及英文、繁中完整流程待验收。

## 改动前

2026-12-17，Forge 1.20.1 / 47.4.16。源码基线为 `d3d064ff4b993bfd596fb827d6b074f6a9cd2387` 加工作区已有的 5.0.Alpha.6 改动，包括星核危险区。用户的六张原图及摘要保存在本地 `build/msui17/before/`。完整画面为 2560 × 1600、简中，按 18 格点的槽位推算 GUI Scale 4。原图的实际加载包与缩放设置未知。

- 图 1、2 从配方查看器打开恒星发电和恒星合成。旧页为通用灰底，纯流体配方留有空物品槽，发电箭头右侧留空。
- 图 3 为 GTCEu 共用多方块结构信息页，保留原有预览与部件条操作。图 4 为摘星者恒星解构配方的星空主题与自适应槽位。
- 图 5 悬停千载星辰主机，原提示为三段文字。图 6 及补充录像为摘星者工程档案，包含默认页、Shift、Ctrl、翻页与部件切换。
- 隔离对照使用先前的 Forge 主包，SHA-256 为 `d8f1d5f953f3b8a85821e1ad97d576aa595f11075438255b7a2ddf75f377da79`。与用户截图分别记录。

## 验收范围

核对五条内置配方的输入、输出、悬停区域及功率。检查千载星辰主机和相关部件的三语排版、工程信息、窄窗口分页、默认提示回退和摘星者对照。未查到千载星辰专属的机构署名和工程编号，抬头使用机名、用途与既有铭文。配方注册名可在全屏按钮的提示中查看。

## 首轮接入与文案

按用户补充的要求，取摘星者的槽位和阅读交互作参考。千载星辰的[专属场景](../src/main/resources/assets/gt_shanhai/shaders/include/millennium_recipe.glsl)使用山谷、六边形银色球壳和两道倾斜金属环。发电用暖色晨光，合成用青绿天光。[配方卡片](../src/main/java/com/dishanhai/gt_shanhai/client/gui/recipe/EngineeringRecipeCard.java)以细边玻璃区分物料和底部参数，用六边形箭头表示传输方向。场景编号 8、9 独立于摘星者的 0、1。

常规页面与全屏预览复用 [AdaptiveRecipeUI](../src/main/java/com/dishanhai/gt_shanhai/integration/jei/AdaptiveRecipeUI.java)。在 [GTCEu 配方模板目录](../src/main/resources/assets/gtceu/ui/recipe_type/) 按原配方 ID 提供两份未压缩 NBT。根节点 `adaptive_centered` 使单行配方的箭头随槽位一起下移，双行保留物品在上、流体在下的排列。其他模板沿用原位置。

| 基础配方 | 实际投入 | 产出 | 耗时 |
| --- | --- | --- | --- |
| 氦发电 | 氦等离子体 16,384 mB | 8,388,608 EU/t | 160 刻 |
| 氧发电 | 氧等离子体 16,384 mB | 8,388,608 EU/t | 192 刻 |
| 氘 | 氦等离子体 4,096 mB、氢 16,000 mB | 氘 4,000 mB | 100 刻 |
| 氚 | 氧等离子体 4,096 mB、氘 8,000 mB | 氚 2,000 mB | 100 刻 |
| 科研接收舱 | GT 算力数据靶仓、五边形枢纽各 1 个，氦等离子体 8,192 mB | 科研接收舱 1 个 | 200 刻 |

发电右栏读取配方额定输出。JEI 列出基础用量与耗时，当前批次的实际参数以终端为准。未改变物料、产量、配方 ID、研究规则、网络协议或存档。

[物品提示](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/MillenniumDossier.java) 共用现有的分页、按键绑定与原生回退。主机和 17 个相关部件采用独立的石墨色玻璃面板，铭文与名称并列在[球壳剖面或接口示意图](../src/main/java/com/dishanhai/gt_shanhai/client/gui/starlifter/MillenniumTooltipArt.java)右侧。壳板与网架取自 [MillenniumGeometry](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumGeometry.java)，展示原理，不读取世界或运行进度。空间允许时优先避开悬停的背包格。微缩模型、Jade 和第三方附加行保留原入口。

| 原简中提示 | 修订后的信息 |
| --- | --- |
| 成型后球壳与赤道环自动旋转。星核周围请留出 147 格半径。 | 按结构预览搭建第一壳层。主机上下各留 121 格，星心在主机后方 128 格。双斜环的 187 格是终阶空间建议。第四壳层前须避开耀斑，与星心保持至少 16 格距离，创造模式进入危险范围会立即死亡。 |
| 右击选择发电或合成，软锤启停。 | 右击主机，在「运行控制」中选择发电或合成并确认。用软锤启停。已扣料批次按原方案完成，下一批切换。 |
| 主机周围八格可自由安装物品总线、流体仓、动力输出仓和算力发射仓。空位用控制舱外壳填满。 | 保留八格与填充要求。增加发电电压、流体与物品输出空间提示，区分千载星辰端的发射仓与摘星者端的接收舱。 |
| 两种模式均消耗等离子体。初始共享算力为 256 CWU/t，配方推进后下一刻可用。右击主机，打开「控制」中的科技树可升级。 | 说明各发射仓共享下一刻的额度，余量不累积。科技树使用本机观测数据。按最低运行阶段计算的恒星研究点加成只适用于摘星者能获得研究点的批次。 |

简中、繁中、英文的数值来自本次工作区的运行规则。核对 [机内研究](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumTech.java)、[建设阶段](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumWork.java)和[星核风险](../src/main/java/com/dishanhai/gt_shanhai/common/machine/millennium/MillenniumHazard.java)时包含原工作区的危险区调整。

## 2026-12-18 验收

主包为 Forge 1.20.1 的 `gt_shanhai-5.0.Alpha.6.jar`，位于本地 `build/msui17/forge/libs/`，SHA-256 为 `fa635f5ba187555546854939f7491011561e1110d7d649cc3bf71e8f5211257b`。包中包含构建时工作区原有的其它变更。两个 RTUI、场景着色器与源码逐字节核对，Kotlin for Forge 4.12.0 仍为独立依赖。

- `check_guidance_text.py` 检查 11,796 个语言键、106 份 UKN 资源、93 页 GuideME，零错误。另核对三种语言各 85 个相关键的唯一性与占位符。定向测试 476 项通过，含模拟字体下 18 种提示的分页、改键与窄列宽度。
- `fullTest` 通过。JVM 测试通过 4,219 项，跳过 6 项，分别来自 `ShanhaiLoadingJeiWaitPatchTest` 和 `OrbitalTerminalLifecycleGlTest`。Rust 通过 19 项，Python 通过 39 项，KubeJS 检查通过。主包和原资源包分别通过 `verifyModJar`，各核对 2,031 个必要类与 14 个 Mixin 配置。构建清单与两个包同目录。
- `engineeringRecipeGpuProbe` 在 RTX 4060 Laptop 的隐藏 OpenGL 3.3 上下文编译、链接、绘制。两类背景各测 1,200 帧，1080p 发电与合成 GPU 耗时 P95 分别为 0.973 和 0.969 毫秒。该数字只覆盖离屏背景绘制。另按 2560 × 1600、GUI Scale 4 的 JEI 卡片区域检查星心与右侧物品栏的亮度差。
- 最初的参考版沿用了摘星者的视觉。按反馈改用独立场景、槽位外观、标题与插图。第一次实拍发现快捷栏悬停格被覆盖，改为在原定位遮挡时用实际格子再次定位。独立场景首轮实拍又发现，缩放 4 时右侧物品栏会遮住星心。常规页据左侧余宽决定球壳中心和半径，全屏页单独避让底栏。

- 科研接收舱的氦等离子体在普通页显示 8.2 B，全屏预览曾显示 8 B。全屏重建槽位后没有经过 GTCEu 的 `GTRecipeWidget.addSlots`，千载星辰现在为这些新槽位重新绑定配方内容和数量角标。

### 隔离客户端

在独立测试存档中以简体中文、2560 × 1600 和 GUI Scale 4、2 检查 JEI 和生存背包。对照图集保存在本地 `build/msui17/compare.html`。旧包有 7 张可对照画面，旧包的 Shift 状态在截图前被窗口重置，未用于比较。

- 在第 2/2 页打开科研接收舱配方。普通页和全屏预览都显示 4 个槽位，氦等离子体角标均为单个 8.2 B。两处用鼠标坐标查询 JEI 均命中，读数和悬停提示均为 8,192 mB。测试直接调用全屏按钮对应的预览构造与切屏流程，关闭时走原生 `onClose`，返回同一页和同一配方。未实测物理鼠标点击该按钮。
- 测试向隔离窗口派发 Shift、Ctrl 按键，调用 Forge 翻页事件处理器验证 Shift 详情的 PgDn 和 PgUp。GUI Scale 4 下主机装配说明分两页，能翻至第二页再返回。
- 主机与部件共 11 个悬停画面中，面板目标区域与所指格的交集均为零。摘星者沿用原定位，在缩放 4 的对照画面仍覆盖所指格。GTCEu 的多方块结构页能按千载星辰主机匹配。
- 记录见本地 `build/ms-dossier-1217/candidate5/capture.json`。已核对加载来源与主包摘要，24 张候选画面和 7 张旧包对照的 SHA-256 与分辨率均匹配。测试存档已保存，客户端正常退出。

待验收项目包括繁中和英文的实际字体与资源包覆盖、旁白、高对比、减动、实体键盘改键、不同 JEI 书签布局和第三方着色器。未在正式整合包实例或多人服务器部署。

## 2026-12-18 配方页第二轮重构

本轮的界面基线为前述主包 `fa635f5b…1257b`，源码基于 `d3d064ff4b993bfd596fb827d6b074f6a9cd2387` 和上轮未提交实现。工作区已有独立的星体与全息菜单等改动。原图在 `build/ms-dossier-1217/candidate5/screenshots/`，从 JEI 打开恒星发电、恒星合成及科研接收舱全屏预览，简中 2560 × 1600、GUI Scale 4 和 2。保留上轮物品提示与自适应槽位交互。

### 结构视角和配方信息

用户选择了深空星图，并指定以千载星辰的结构案例为主体。原来的山谷、合拢球壳与两道交错圆环退出配方页。[结构纹理](../src/main/java/com/dishanhai/gt_shanhai/client/gui/recipe/MillenniumRecipeAtlas.java)在资源加载时取第一壳层的 126 块板和星核光笼。按每块板的原始顶点、法线与五边形枢纽标志生成纹理，光笼前后杆件分别存入空白角落。绘制时分别采样半球前后两次交点，保留开口与通透板缝。复用工程配方的星图烘焙和减动设置。日冕、集能环和蓝紫双束等离子流用于区分工艺，均为配方插图，不代表实际建造进度或能源流量。

[配方卡](../src/main/java/com/dishanhai/gt_shanhai/client/gui/recipe/MillenniumRecipeCard.java)将原先贴在底部的耗时移到右上角。发电按实际燃料命名，产出区保留精确 EU/t 和总电量，去掉第二行近似功率。合成直接显示产物名。名称取自对应的物品或流体，过长时截短并保留悬停全名。投入与产出的槽位按实际数量分别居中，混合配方的输出对准两排输入的中线。

[全屏预览](../src/main/java/com/dishanhai/gt_shanhai/integration/jei/AdaptiveRecipePreview.java)把整张 JEI 配方移到右侧，将左侧空间留给结构。五条配方均可在模板内显示，沿用原生槽位和数量角标。JEI 接收屏幕坐标，直接转发给 LDLib 的指针事件扣除配方原点。其它设备仍使用各自原有的预览规则。

### 第二轮验证

首个深空星图包 `8d2d44a0…ae5de` 在隔离客户端中可以正确查到配方与流体用量，但两档缩放下的流体槽中心都是底色。LDLib 在 `TankWidget` 中立即绘制流体，配方卡随后提交的实心底板会将它遮住。修复后只在原生流体贴图外侧的一像素区域画边框，保留悬停、按下和数量角标。

修复包位于本地 `build/msui18/forge/libs/`。Forge 1.20.1 主包 `gt_shanhai-5.0.Alpha.6.jar` 的 SHA-256 为 `aa5028ee4b778a3fdb2bc67af3297ae1f6443df17e85534d189a90d96dbdfcfa`。构建时包含工作区其它尚未提交的改动。

- `fullTest` 通过。JVM 测试 4,239 项通过，6 项跳过，跳过项目仍属上文的加载与轨道终端测试。另有 19 项 Rust、12 项 KubeJS 和 39 项 Python 测试通过。检查 11,829 个语言键、106 份 UKN 资源及 93 页 GuideME，零错误。
- [结构纹理测试](../src/test/java/com/dishanhai/gt_shanhai/client/gui/recipe/MillenniumRecipeAtlasTest.java)核对板心、板缝和光笼投影。布局测试涵盖单行与混合配方的居中、320 至 1,920 逻辑像素宽度的全屏卡片边界。
- [离屏测试](../src/test/java/com/dishanhai/gt_shanhai/client/loading/EngineeringRecipeGpuProbe.java)初次加载卡片类触发 LDLib 的游戏运行时依赖。把纯布局计算移入场景类后，普通页和全屏页的星核对比度断言通过。RTX 4060 Laptop 上 1080p 每种场景测 1,200 帧，发电和合成背景绘制的 GPU 耗时 P95 分别为 0.900 和 0.885 毫秒。这是隔离绘制计时，未测整合包帧率。
- 主包和原资源包分别通过 `verifyModJar`，各核对 2,047 个必要类与 14 个 Mixin 配置。两份 RTUI、着色器配置、主片元程序和千载星辰着色器源码均与包内资源逐字节一致。

### 隔离客户端复验

在独立存档中加载修复包。简中 2560 × 1600、GUI Scale 4 和 2 下执行 34 步，记录在本地 `build/ms-dossier-1217/candidate7/capture.json`。已核对所加载主包及九组新旧 PNG 的摘要与尺寸。可在 `build/msui18/compare.html` 中切换前后画面。

- 在缩放 4 的 10 处和缩放 2 的 8 处流体槽中心各取 20 × 20 像素。首个星图包每处都有 400 个底色像素，修复后各为零。两档缩放下逐项核对氦、氧、氘、氚、氢的流体颜色，输入输出均可见。
- 发电页的氧和氦配方各显示一处 8,388,608 EU/t。合成页第二页的科研接收舱使用四个槽位，普通页与全屏页均只显示一份 8.2 B 角标，悬停均命中 8,192 mB。脚本模拟 JEI 全屏入口，原生关闭后仍是第 2/2 页的同一配方。未实测物理鼠标点击全屏按钮。
- 存档已保存，客户端退出码为 0。退出时 ModernFix 报了一次 BufferBuilder 回收警告，在原始对照包与上轮包也各有一次，来源未确认。其它待验收项沿用首轮记录。
