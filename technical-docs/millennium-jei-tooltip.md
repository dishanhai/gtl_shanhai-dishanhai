# 千载星辰配方与物品档案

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
