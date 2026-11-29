# 寰宇联合集团品牌视觉系统

归档日期 2026-11-29。适用 GTSH 4.9.5.Alpha.1、Minecraft 1.20.1、Forge 47.4.16。

## 标志与归属

| 品牌 | 资源目录 | 轮廓与负空间 | 强调色 | 工程与设备 |
| --- | --- | --- | --- | --- |
| 寰宇联合集团 CUG | `group` | 四段寰宇球面、中央四向星芒、轴端坐标与前后双段轨道 | `#DCE6EF` | 寰宇初启 |
| 寰宇联合重工 CUHI | `heavy_industries` | 两扇斜切骨架包围中央梁和菱形工业核心，侧槽留出接缝 | `#83ACC4` | 永恒格雷科技车间与配套模块 |
| 空想技术中心 ITC | `imagination_technology` | 两道折叠维度框交错，对接处错位，中央保留原初星芒 | `#C2A8F1` | 原初系列、太虚熔炼炉 |
| 恒星工程事业部 SED | `stellar_engineering` | 球形恒星核心、两级分段戴森环、轴端定位与径向收束端点 | `#E6BA72` | 摘星者及其设备、归墟摘星模块、恒星解构 |
| 深空资源开发部 DRD | `deep_space_resources` | 轴对齐的双层晶格、三块内部留白、对向提取轨迹 | `#75C9BE` | 星云虹吸装置、深空资源工程 |
| 轨道构筑局 OCB | `orbital_construction` | 四分段椭圆巨构、长支撑轴、中央定位星与模块接口 | `#8AA9F2` | 以太相引擎、引力波天线发射器 |
| 视界研究院 HRI | `horizon_research` | 双曲率透镜、中央空心奇点、两侧引力曲线 | `#A4A8ED` | 归墟观测核心、克尔奇点、彭罗斯围护、黑洞与白洞工程 |

独立标志共用 `0 0 1024 1024` 坐标系，轴线穿过 `(512,512)`。以 4 个设计单位作为定位格，圆弧端点保留小数，按轮廓重量做光学微调。主结构厚度约 47–104 单位，次结构约 20–40 单位。四向星芒、坐标端点、结构轴与轨道可各自承担定位功能。小尺寸轮廓重新加粗主梁、扩大空隙、合并或移除细部。

主色采用铂银 `#C8D3DE`、冷白 `#F0F5FA` 和深宇宙黑 `#080E17`。深色界面用铂银和部门强调色，浅色界面用宇宙黑和压暗的强调色。正式单色组合可用纯冷白或宇宙黑。深浅色主题由绘制时着色，同一套几何适用于发布公告、工程档案和适配其他界面。

## 资源清单与再生成

资源根目录为 [branding/cosmos_union](../src/main/resources/assets/gt_shanhai/branding/cosmos_union)。每个目录提供以下文件，总计 **42 个 SVG、7 个动画定义和 1 个注册表**。

| 文件 | 用途 |
| --- | --- |
| `mark.svg` | 完整图形与展示版，顶部语义分组供动画复用 |
| `mark-compact.svg` | 16–48 物理像素标志 |
| `wordmark-zh.svg`、`wordmark-en.svg` | 中英文标准字标，已转曲 |
| `lockup-horizontal.svg`、`lockup-vertical.svg` | 两种可独立打开、可置入宣传物料的中英组合 |
| `animation.json` | 稳定组标识、出现区间、遮罩、位移、旋转、缩放、锁定和退出 |
| [brand_registry.json](../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json) | 稳定 ID、父级、三语名称、色彩、设备、配方与工程 |

两种组合以 `mark.svg` 和同一套字形参数离线生成。中文采用 Noto Sans SC 620 字重与 90 单位字距，英文采用 580 字重与 125 单位字距。英文标准字标使用全大写，注册表保留正式英文拼写。构建只读取 SVG 路径，项目发行包不携带字体。字体来源为 [Noto Sans CJK](https://github.com/notofonts/noto-cjk)，轮廓按 [SIL Open Font License 1.1](https://github.com/notofonts/noto-cjk/blob/main/Sans/LICENSE) 使用。

```powershell
py src/test/python/cosmos_union_wordmarks.py C:/Windows/Fonts/NotoSansSC-VF.ttf
```

离线生成依赖 Python FontTools。本次转曲使用 Noto Sans SC 2.04。修改图形先编辑正式 SVG，随后重跑脚本同步两个组合。编号、注册 ID、资源命名空间和固有工程代号沿用现有数据。CUHI 是品牌简称，既有 `UUHI-...` 工程档案编号与机器产品型号仍用于查询。

## 代码与接入

| 位置 | 实现 |
| --- | --- |
| [BrandRegistry.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/branding/BrandRegistry.kt) | 读取内置声明，按机器、工程和实际配方类型 ID 查询。GTCEu 把这些配方类型注册到 `gtceu`，GTSH SVG 则归属 `gt_shanhai`。原初系列继承 ITC，显式归属优先。多部门共用且没有显式归属的类型保留原展示。 |
| [BrandArtwork.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/branding/BrandArtwork.kt)、[BrandClient.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/branding/BrandClient.kt) | 复用已有 JSVG 和 Java2D 矢量栅格化。按窗口像素和 GUI 姿态计算物理边长，以 48 px 选择简化版，再取分辨率档。解析和像素准备放在线程池，渲染线程上传并绘制纹理。在换档期间临时使用已有版本。资源重载释放旧纹理并使旧准备任务失效，主题色在提交绘制时应用。 |
| [BrandAnimation.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/branding/BrandAnimation.kt) | 实际时间推进、反向续播、缩短、跳过与静态模式。检查面板 300 ms、常规终端 900 ms、工程界面规格 1650 ms、集团开屏标准播放 2700 ms。资源就绪可提前交接，跳过和快速模式可提前结束。 |
| [ShanhaiLoadingRenderer.java](../src/main/java/com/dishanhai/gt_shanhai/client/loading/ShanhaiLoadingRenderer.java)、[StellarBrandBoot.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarBrandBoot.java) | 集团开屏与摘星者自检。开屏主标以舞台高度 75% 为布局上限，以 39% 不透明度叠加，露出后方轨道与网格。启动文案继续使用现有字体回退路径，正式中英字标优先使用矢量轮廓。 |
| [BrandMachinePanel.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/branding/BrandMachinePanel.kt)、[OmegaConsole.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/primordial/OmegaConsole.kt) | LDLib 通用机控标牌、原初及归墟机控。摘星者沿用既有终端入口。 |
| [EngineeringRecipeTheme.java](../src/main/java/com/dishanhai/gt_shanhai/client/gui/recipe/EngineeringRecipeTheme.java)、[AdaptiveRecipePreview.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jei/AdaptiveRecipePreview.java) | 工程主题页、JEI 普通配方页与全屏预览读取统一身份。小空间使用紧凑品牌行。 |
| [StellarEngineeringArchive.java](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.java)、[StellarResearchWorkspace.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt) | 工程档案和科技树显示集团、部门身份，保留技术示意图和产品编号。 |
| [PrimordialJadeIdentity.java](../src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/PrimordialJadeIdentity.java)、[BrandInspection.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/branding/BrandInspection.kt) | 通用 Jade 和物品 Tooltip 查询归属，现有摘星者遥测与档案式提示把标志接到同一绘制入口。 |

动画以静态路径为准。CUG 从轴端定位、星芒激活到轨道扫掠；CUHI 先落主轴再左右组装；ITC 以两维度框的倾斜和错向揭示折叠；SED 点燃核心后逐圈锁定；DRD 先定位节点再扫描晶格；OCB 分组对接上下环段；HRI 放缩透镜并向中央收束。锁定后只绘制静态底色和强调层。运动可反向接续，图案不做循环自转。

## 验证记录

- `build brandLoadingGpuProbe --console=plain --no-daemon` 在 JDK 21 完成。JUnit 2821 项，2820 通过，1 项跳过，Rust 6 项通过。发布 JAR 中检出 42 个品牌 SVG。
- [BrandArtworkTest.java](../src/test/java/com/dishanhai/gt_shanhai/client/branding/BrandArtworkTest.java) 通过 JSVG 解析所有文件，验证 16、24、32、48、64、128、256、512、1024 px 的单色轮廓均可区分，并逐像素对照 1024 px 锁定轮廓和正式 SVG 的覆盖率。产出 [视觉校样](../build/reports/cosmos-union/brand-proof.png)。
- [离屏开屏报告](../build/reports/brand-loading-v2/gpu.csv) 覆盖 1080p、1440p、2160p、竖屏和减少动效配置，每组 300 帧。此探针测量开屏背景 GL 通道。五组 CPU P95 为 0.053–1.687 ms，GPU P95 为 0.207–3.141 ms。
- 使用正式重映射 JAR 启动隔离 Forge 整合包。实机 2560 × 1600 下在 98% 首次资源加载阶段看到新版开屏，背景轨道和网格可从标志下透出；观察到 100% 交接主菜单和双语字标。日志记录正常退出。测试副本位于 `tmp/cug-forge-smoke`。
- 机器终端、配方、Jade、Tooltip 的实机逐入口交互，客户端资源热重载、GUI Scale 矩阵与长时间缓存回收仍列在 [TODO](../TODO.md)。
