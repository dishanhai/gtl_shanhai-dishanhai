# 举星者 · Heliolift

[现行缩小版](Lite/README.md)已在 Builder 中启用原生自动连接。移动、增删方块和撤销时接缝即时更新，纹样和数量保持不变。可查看[实际编辑动图](Lite/Auto-Connect.webp)，或直接打开[离线实时着色器](Lite/Heliolift.html)，载入本地蓝图并跟随保存。下方保留大尺寸初版的记录与图片。

[18 秒环绕影片](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/heliolift/Orbit.mp4) · [O 型全景](O.png) · [采集器近景](Collector.png) · [Builder 直接截图](Builder/Array.png) · [20 种方块样册](Materials.png)

![O 型举星者，紫白色蜂巢球壳与八座采集器](O.png)

红色束流从球壳上的聚焦孔向外延伸，穿过三道感应环，抵达外环交点的冷凝塔。O 型在赤道主环两侧各增加一道导轨，塔尖分成四瓣。最外侧的红色菱形是标位灯。球面采用二十面体细分后的对偶网格，以 12 个五边形闭合其余六边形。

## 在 Builder 中打开

1. 在方块库的「资源包 → 管理」中检查 [Heliolift-Builder.zip](Heliolift-Builder.zip)。已加载时可直接打开蓝图。换到另一台电脑时，先解压交付包，使用「导入 ZIP / JAR」选择里面的这份资源包。
2. 打开下表的专用蓝图。首次建议看 O 型。按 F 聚焦，拖动旋转，滚轮缩放。大环与恒星保持同一个中心。
3. 如果只想使用 Minecraft Java 1.20.1 的原版方块，选用「原版替换」列。形状和坐标相同，颜色和发光表现会变化。三档是独立的整机，切换时请另开项目。

| 规格 | 专用蓝图 | 原版替换 | 尺寸 X × Y × Z | 方块数 | 主环 / 采集器 | 画面 |
| --- | --- | --- | --- | ---: | --- | --- |
| F / G / K / M 常规型 | [Standard](Standard.litematic) | [Standard](Vanilla/Standard.litematic) | 253 × 243 × 253 | 401,537 | 3 / 6 | [金色辉线](Standard.png) · [工坊](Builder/Standard.png) |
| A / B 扩建型 | [AB](AB.litematic) | [AB](Vanilla/AB.litematic) | 311 × 299 × 291 | 602,883 | 4 / 8 | [冰蓝辉线](AB.png) · [工坊](Builder/AB.png) |
| O 型 | [O](O.litematic) | [O](Vanilla/O.litematic) | 371 × 355 × 347 | 772,480 | 4 / 8 | [紫白辉线](O.png) · [工坊](Builder/O.png) |

三个规格的尺寸、配色和塔架分级是本蓝图的设计选择。包内的 `gt_shanhai:heliolift_*` 是 Builder 使用的设计标识。资源包只提供模型、材质和名称，无法单独向游戏注册这些方块。游戏端选用原版替换版并使用兼容的蓝图工具。没有修改 GTSH「摘星者」，也没有接入星系判定、耗电、矿物产出或存档。

## 单独编辑 O 型

分件保留相同的星心原点 (0, 0, 0)，Y 轴向上。按坐标合并时只粘贴非空气方块，保持相同朝向和原点。若编辑器将每项移至自身包围盒的最小角，使用表内的偏移将该角对齐至整机最小角。导入整机后无须叠加分件。

| 分件 | 内容 | 方块数 | 最小角偏移 X, Y, Z |
| --- | --- | ---: | --- |
| [Shield](Parts/Shield.litematic) | 空心球壳与导光网格 | 298,972 | 84, 76, 72 |
| [Rings](Parts/Rings.litematic) | 赤道环与三条经环，共 18 段 | 333,463 | 12, 11, 0 |
| [Collectors](Parts/Collectors.litematic) | 赤道六座、两极各一座，含束流和接口 | 140,045 | 0, 0, 7 |

![采集器、导轨、磁束与球壳的连接](Collector.png)

## 材质和预览

MC Pixel Workbench 选择[资源包源目录](Heliolift/)。20 张基础贴图和 20 张变体均为 16 × 16，另有 38 张 32 × 32 的连接图集，位于 [textures/block](Heliolift/assets/gt_shanhai/textures/block/)。初版大尺寸蓝图每档使用 18 种基础方块，三色辉线各选其一。运行 [materials.py](tools/materials.py) 会从字符画母版重建并覆盖 PNG，输出 [LDLib 源包](Heliolift-CTM.zip)。手改 PNG 后，可在副本运行 `python -B tools/relink.py --out Native` 输出新的 Builder 包和缩小版蓝图。日常增删、移动方块无需运行它。源包预览、材质打包与着色器的更新步骤见[缩小版说明](Lite/README.md)。

[Builder 截图](Builder/)为工坊实际显示。带星空的全景、特写和 1920 × 1080 环绕影片从蓝图解码方块面，以原材质离线渲染。辉光、星云和脉动来自预览着色器。初版影片为相机绕行，初版蓝图内的桁架与束流是静态方块。缩小版将光束完全交给着色器绘制。

## 来源与制作记录

- 用户提供的紫白球壳、红光机械环截图是本次配色与构图的主要参考。
- [原作者《Star Lifters》工坊页](https://steamcommunity.com/sharedfiles/filedetails/?id=1091233084)说明其已并入《Gigastructural Engineering & More》。[正面展示](https://images.steamusercontent.com/ugc/863988249676358616/6A2367B348E65B7397BB5F7BA98E35BDE2C50CEC/)用于观察径向连接、环带灯位和网格。[斜视展示](https://images.steamusercontent.com/ugc/863988249676358178/5F4FD3A8A35092D28C940D6C30D585E48285C453/)用于比对机械环的交点和前后遮挡。
- [《群星 更多巨构3.X 详解》P27 举星者](https://www.bilibili.com/video/BV1Vf4y137p4/?p=27)的[公开预览分镜](https://bimp.hdslb.com/videoshotpvhdboss/431018825_d70ccb-0001.jpg)用于观察远景比例和紫色蜂巢。查阅范围为预览帧。未将网络图片、原视频或原模组模型与贴图打入包中。

初始基线为 GTSH `b907bfa357ccfdfc26fadf413520dc3580cac8da`，原目录无本结构，Builder 入口为空白场景，0 块。独立设计交付不涉及 Minecraft GUI Scale。使用 Builder 的新项目标签验证三份专用整机的路径、数据版本 3465、方块数与包围盒，三份均匹配。MC Pixel Workbench 识别 20 张 PNG，Builder 渲染 20 个方块样本。已核对三份原版替换蓝图的区坐标、调色板与位流，未做游戏内粘贴、Forge 构建或部署。

### 从源文件复核

本次使用 Python 3.12，构建和回读依赖 NumPy、SciPy、nbtlib 与 Pillow。离线图像额外依赖 ModernGL 和 OpenGL 3.3，影片还需 imageio-ffmpeg。以下命令在本目录运行，重建操作请使用副本。

```sh
python -B tools/check_blueprint.py O.litematic Heliolift-Builder.zip
python -B tools/construct.py
python -B tools/vanilla.py
python -B tools/preview.py O
python -B tools/preview.py O movie
```

三档结构均按方块面连通。导出时按空间划分为 175、387、544 区，星心基准不变。O 型三份分件回读后无实体重叠，合并结果与整机逐格一致。影片共 540 帧，30 帧每秒，已完整解码。
