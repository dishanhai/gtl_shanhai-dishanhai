# 寰宇联合集团配方界面

摘星工程、恒星解构、归墟三类配方和黑洞遏制场三类配方共用一套集团界面。归墟配方页可以在克尔黑洞与假想白洞间切换，普通模式和全屏预览沿用同一个选择。白洞是对同一配方的工程模型展示，归墟设备的白洞解锁、切换和服务端配方继续由原有系统处理。

## 配方主题

| 接入范围 | 配方类型 | 档案 | 场景 |
| --- | --- | --- | --- |
| 归墟摘星模块 | `star_lifting` | `UUHI-STC-001` | 恒星表面、四层采集环、工程辐条、轨道输运节点与微弱背景折射 |
| 摘星者主机 | `stellar_deconstruction` | `UUHI-STC-014` | 恒星剖面、分层边界、剖切线、磁约束场和等离子体输运 |
| 归墟视界枢核 | `guixu_matter_decompression`、`guixu_energy_extraction`、`guixu_paradigm_simplification` | `UUHI-SGE-001` | 不对称吸积盘、偏心视界、弯曲光环和曲率网格 |
| 亚稳态黑洞遏制场 | `black_hole_compressor`、`black_hole_neutronium_compressor`、`black_hole_event_horizon_blast` | `UUHI-SGE-002` | 共享克尔黑洞场景，显示独立档案编号 |
| 归墟假想白洞模型 | 复用枢核三种配方 | `UUHI-WHE-001` | 高亮核心、径向外传波、轴向喷流与外侧扰动环 |

## 架构与变更

| 文件或资源 | 职责 |
| --- | --- |
| `EngineeringRecipeTheme.java` | 将实际 GTCEu 配方类型 ID 关联到工程部门、档案、分类、场景和白洞模型能力。注册仅发生在客户端。 |
| `StarLiftingJeiPageMixin.java`、`JeiRecipeGuiLayoutsAccessor.java` | 在 JEI 页面绘制原生框架的位置合成全视口背景。以可见第一条配方作为背景载荷来源，按可见卡片范围衰减亮度和细节。品牌区根据翻页按钮、首卡和末卡的实际边界定位。 |
| `AdaptiveRecipePreview.java` | 全屏预览扩展到集团配方。沿用既有滚动网格；普通固定布局在全屏页内居中，保持原始控件尺寸。归墟两种预览都提供视界模型切换。 |
| `AdaptiveRecipeWidgetMixin.java`、`StarLiftingJeiCardMixin.java`、`EngineeringRecipeCard.java` | 在 GTCEu 原生控件和配方扩展回调完成后应用材质。集团卡片以矢量槽位、暗色卡底与细边框替代原生灰框。共用物品、流体、配方转移、JEI 焦点与 Tooltip 逻辑。 |
| `EngineeringRecipeScene.java`、`RecipeSceneMotion.kt` | 普通、全屏和返回操作共享相位、主题权重与入场进度。用 UUK 的动画时钟、时间窗口和减弱动效偏好。嵌入其他页面的控件使用相同渲染入口和自身的场景时间。 |
| `EngineeringRecipePass.java`、`engineering_recipe.{vsh,fsh,json}` | Forge 着色器注册时建立共享程序。第一次可见时烘焙 1536 × 1536 静态星空图集，之后由同一个程序按物理像素合成星云、空间曲率、动态结构和坐标网。场景共用 `stellar_photosphere.glsl` 中的恒星表面函数。 |
| `engineering/uug.svg`、`engineering/uuhi.svg`、`horizon_model.svg`、`lang/*.json` | 集团和重工标识沿用 `EngineeringMarks` 的缓存矢量路径。新增视界模型图标与简中、繁中、英文文本。空间紧张的 JEI 布局可通过全屏按钮 Tooltip 读取完整档案。 |

槽位使用轮廓与端口位置区分物品输入、输出、催化剂、流体和供能。供能沿用 GTCEu 的电压信息位，有电压文本时显示金色仪表边框。输入与输出之间具有空隙时，连接线沿槽区边缘绘制。遍历和材质分配只在创建或重排控件时发生。悬停和按压反馈绘制在原始物品、流体和数字的下方。

首次呈现的空间底色、身份、坐标、结构、槽位和档案文字使用重叠的入场窗口。连续翻页或切换主题只更新目标权重和短脉冲，反向切换沿当前可见权重回退。普通与全屏之间有显式交接，布局初始化较慢时也保留开场进度和轨道相位。减弱动效时即时稳定显示，冻结相位、视差和流线传播。场景亮度读取配方的实际输入和输出 `EU/t`，按两者较大的绝对值做对数归一化。槽位连线和背景流动均是配方工艺示意。

## 渲染预算

星空图集固定占用约 9 MiB 的 RGBA8 颜色附件，跨普通、全屏、尺寸变化和主题切换复用。资源重载后复用附件重新烘焙。颗粒、辉光与光球细节按延迟读取的 GPU 时间渐进调整，窗口缩放只更新视口和遮罩。坐标网、视界边缘和工程轨道用片元导数计算像素覆盖，标识与槽位按原生 GUI 分辨率输出。场景相位以双精度累积，传给着色器前收敛到 64 秒周期。页面退出后没有后台渲染或动画更新。

## 离屏验证

```powershell
.\gradle-install\gradle-8.8\bin\gradle.bat test --tests '*EngineeringRecipeIdentityLayoutTest' --tests '*RecipeSceneMotionTest' --tests '*AdaptiveRecipeUITest' --tests '*RecipeButtonSvg*Test' engineeringRecipeGpuProbe --offline --console=plain
```

探针在隐藏 OpenGL 上下文中编译生产着色器，烘焙共享星空，再运行主题合成。每组采样 1,200 帧，输出 GPU p99、p99.9、最慢 1% 和 0.1% 的平均耗时，以及 CPU 提交耗时。窗口缩放场景在已分配的不同物理像素目标间切换，同时改变 GUI Scale。GPU 结果衡量背景合成，用于定位瞬时波动。整帧还包含 Minecraft、JEI、物品与其他模组的渲染。

实测设备为 GeForce RTX 4060 Laptop GPU，OpenGL 3.3，驱动 621.24。9 项定向测试全部通过，覆盖入场、反向切换、慢速布局交接、减弱动效、自适应滚动命中和 SVG 网格。离屏探针完成 8,400 帧，验证四主题的画面输出、视界与辐射核心的亮度差、内容遮罩和全视口覆盖。生产资源经过 `reobfJar` 打包核对。测试报告使用独立输出目录，避开共享工作区中其他 Gradle 进程占用的默认报告文件。

| 场景 | GPU p99 | GPU p99.9 | GPU 最慢 1% / 0.1% 平均 | CPU 提交 p99 |
| --- | ---: | ---: | ---: | ---: |
| 720p 入场 | 0.762 ms | 1.486 ms | 1.148 / 1.779 ms | 0.154 ms |
| 720p 配方与主题切换 | 0.891 ms | 1.533 ms | 1.172 / 1.623 ms | 0.131 ms |
| 普通 720p 与全屏 1080p 切换 | 1.002 ms | 1.505 ms | 1.272 / 1.530 ms | 0.218 ms |
| 2560 × 1080 与 900 × 1440 切换 | 1.009 ms | 1.481 ms | 1.321 / 1.619 ms | 0.216 ms |
| 1080p 持续绘制 | 1.445 ms | 1.650 ms | 1.563 / 1.725 ms | 0.193 ms |
| 1080p 减弱动效 | 1.328 ms | 1.773 ms | 1.563 / 1.858 ms | 0.140 ms |
| 4K 低特效预算 | 2.727 ms | 3.456 ms | 3.033 / 3.482 ms | 0.111 ms |

静态图集冷烘焙 1.013 ms，首次合成 1.695 ms。离屏着色器编译和链接耗时 362.990 ms。客户端将该工作放在着色器注册阶段，配方操作只更新参数。4K 的背景合成峰值为 3.507 ms。CPU 提交峰值出现在配方与主题切换组，为 4.396 ms。

原始 CSV 和四张生产着色器截图保存于 `build/reports/engineering-recipe/`。后续客户端测试可使用工程现有的 `-Dgt_shanhai.starLifter.profile=<CSV 路径>`。如需逐帧捕获切换，设置 `-Dgt_shanhai.starLifter.profileStride=1`，查看 `EngineeringRecipe.Open`、`Switch`、`Mode`、`Resize`、`Steady` 阶段与整帧间隔数据。

### 恒星解构白底与品牌重叠回归

普通和全屏共用同一张星空图集。原烘焙顶点用 GUI 的朝下 UV 直接构造裁剪坐标，绕序与 GUI 合成相反。开启背面剔除时，烘焙整张四边形被丢弃，采样读到白色清屏底色。着色器现在同步翻转烘焙的裁剪坐标和图集 UV，保留采样方向。探针使用客户端相同绕序、白色清屏值和启用的背面剔除。修复前在图集边角读到白色，修复后四角均为不透明深色。

JEI 普通页面先在翻页栏与首张卡之间放置品牌区，也可使用最后一张卡下方。空间紧张时只显示图标和档案编号，若两处都放不下，可通过全屏按钮的 Tooltip 查看完整档案。全屏预览根据两个槽区的实际高度调整取景，使用输出区下方的留白显示工程主体。新增 `stellar-deconstruction-jei.png` 与 `stellar-deconstruction-fullscreen.png` 按反馈截图的 2560 × 1600 画布及 GUI Scale 4 布局离屏渲染，仅包含背景和内容遮罩。

2026-11-29 在同一 RTX 4060 Laptop GPU 上复跑 8,400 帧。普通与全屏切换的 GPU p99／p99.9 为 0.902／1.454 ms，1080p 持续绘制为 1.304／1.609 ms，4K 低特效预算为 2.313／2.897 ms。本次 CSV 与离屏截图保存在同一报告目录。Forge 内的实际布局和整帧性能仍待验收。

## 新主题接入

1. 在 `EngineeringRecipeTheme.install()` 注册客户侧已存在的 `GTRecipeType`，填写档案编号、部门、工程分类和着色器场景 ID。同一设备的几个配方可以共享一条主题记录。
2. 在三种语言资源中提供部门与分类名称。通用标识、星空、遮光、槽位和动画会由配方界面自动接入。
3. 新的工程物理表现可在 `engineering_recipe.fsh` 添加函数并在 `engineering()` 按场景 ID 分发。四个活动通道用于混合可见主题，场景 ID 的实际取值可以继续扩展。验证新表现的内容区可读性、宽高比、反向切换以及 GPU 预算。

Forge 实例、实际 JEI 与 Jade 交互、可选配方查看器和整帧的 1% Low／0.1% Low 留待前两项任务完成交接后的客户端验收。
