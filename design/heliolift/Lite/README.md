# 举星者 · 缩小版

[打开实时着色器](Heliolift.html) · [Builder 编辑动图](Auto-Connect.webp) · [连接材质样册](Connections.png) · [环带特写](Builder/Close.png) · [18 秒环绕](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/heliolift/Lite/Orbit.mp4)

[![O 型举星者与实时渲染控件](Shader.png)](Heliolift.html)

## 在 Builder 中编辑

1. 解压交付包，在 Builder 的「资源包 → 管理」中导入 [Heliolift-Builder.zip](../Heliolift-Builder.zip)。已关联同路径的旧包时，只需重新加载该项。其他资源包保持原样。
2. 打开[常规型](Standard.litematic)、[AB 型](AB.litematic)或 [O 型](O.litematic)。在环带上选一块钛甲、铜板或磁轨，移开后观察原位两侧，再把它放回。
3. 增删、移动和撤销时，Builder 会即时更新周围的接缝。直接保存即可，无须运行脚本、另存后重算或重新导入资源包。原版替换蓝图仍使用原版纹理。

## 自动连接

[![同一机位下，补齐、移动与移除四个方块时的接缝](Auto-Connect.png)](Auto-Connect.webp)

钛甲与铜板相接处去掉双重包边，散热鳍延伸，磁轨和标位灯沿邻块接通。原图中央的铆钉、划痕与扣件保持不变。同一方块 ID 的不同 `panel` 可相接，换成其他材料则沿边界收口。连接由每个面的八邻域决定。斜角须两条相邻直边都连通。同种材料在邻格前方形成台阶时收边，薄饰条等不同材料盖住邻格时，下层仍可接续。

Builder 0.4.1 读取 38 张 `_connected.png` 图集，每张为 128 × 128，按 8 × 8 排列 16 像素贴片，使用其中 47 种接缝形状。这些图集覆盖 18 类材料。蓝图仅保留纹样属性 `panel`，不再存储 `link`。参见 [Builder 连接规则](https://github.com/IAFEnvoy/BuilderMCP/blob/v0.4.1/src/connected-textures.js#L111-L281)和[编辑刷新逻辑](https://github.com/IAFEnvoy/BuilderMCP/blob/v0.4.1/src/viewport.js#L351-L370)。

三档的坐标、方块 ID、纹样、数量和分区均与上版一致。下表的「已连接」按至少一个外露面有接缝的方块计数。单独打开 O 型分件时，边缘会按当前邻居收口。拼回整机后，跨分区的接缝也会自动恢复。

| 规格 | 方块数 | 已连接 | 通畅光路 |
| --- | ---: | ---: | ---: |
| 常规 | 29,130 | 21,152 | 6 |
| AB | 45,141 | 34,029 | 8 |
| O | 60,662 | 48,059 | 8 |

MC Pixel Workbench 可打开[材质源目录](../Heliolift/)，选取 `heliolift_alloy.png` 等基础贴图，在「连接材质预览」中检查整墙、内角与外角。[Heliolift-CTM.zip](../Heliolift-CTM.zip) 是 LDLib 格式源包，含 16 × 16 母版、32 × 32 连接图集与引用文件。两包的资源同名，Builder 只加载前述 Builder 专用包。

## 实时着色器

双击 [Heliolift.html](Heliolift.html)，在支持 WebGL 2 的浏览器中离线打开。页面内置三档蓝图和原始像素材质，文件在本机处理。Builder 内负责即时接缝，光效在这个独立窗口显示。

- **查看光路**　选择「光束」查看[聚焦孔近景](Beam.png)。红白束芯、螺旋细丝与等离子颗粒从球壳流向采集器。两端聚焦孔和沿途空气格共同决定是否出光。拆掉接口或堵住路径，只熄灭对应通道。球壳与环架会遮挡背后的光束。
- **检查结构**　切换全景、环带、光束或蜂巢镜头。O 型可单独隐藏球壳、环架与采集器。关闭着色器可检查原色与接缝，单独把等离子束降至零可保留其余照明。实物蓝图没有增加束芯或激光鞘。
- **跟随编辑**　在支持文件句柄的浏览器中，点「载入蓝图」选择 Builder 另存的专用 `.litematic`。保持预览可见，同一文件保存后会在下一次轮询时重新载入，间隔约 1.4 秒。切换内置规格或点「停止跟随」即可停止。拖入文件或普通文件选择器只读取一次快照。未保存的编辑仅在 Builder 内可见。
- **异常恢复**　文件尚未写完时保留上次有效画面。连续读取失败三次会停止跟随，待文件完整后重新选择。支持本套专用蓝图的 Litematic v5 至 v7，最多 12 万个方块，总边长每轴最多 384 格，分区坐标在 −511 至 511 之间。压缩文件上限 8 MiB，解压后上限 24 MiB。不支持原版替换蓝图、初版巨型蓝图或其他模组结构。
- **操控与出图**　拖动旋转，滚轮或双指缩放，右键或 Shift 拖动平移。画布聚焦时用方向键旋转、加减键缩放、Home 复位、空格暂停。按 H 隐藏控件，H 或 Esc 返回。相机按钮导出无界面 PNG。系统开启减少动态效果时默认暂停，预览隐藏时停绘。

[无光束](O-hull.png) · [完整照明](O.png) · [磁轨特写](Ring.png) · [手动连接版的同机位对照记录](Connected-Compare.png)

## 环带上的同材质变体

![O 型赤道环在相同视角下的前后对照](Ring-Compare.png)

请配套使用本版蓝图与资源包。每块的纹样由蓝图内的 `panel` 属性指定，重开后保持一致。旧蓝图缺省时显示基础纹样。原版替换蓝图保留原有方块，不包含专用纹样。

| 方块 | 纹样 |
| --- | --- |
| 标位灯 | 圆形透镜、短灯、双灯、窄灯条 |
| 铜质热屏蔽 | 中心铆钉、整板、横扣、竖槽 |
| 龙骨、钛甲、镍边、赤铜护肩 | 每类三种，沿不同装甲层错开接缝与反光 |
| 磁轨、冷凝鳍、换热栅 | 每类三种，保持轨线、百叶及栅片的方向 |

[变体样册](Panels.png)按行列出同一方块的所有纹样。上图记录连接前的变体调整。原有 20 个方块 ID 不变，9 类方块新增 20 张贴图。常规、AB、O 型分别有 7,783、12,394、16,293 个位置采用非默认纹样。O 型环架分件内有 725 对共面的相邻红灯与 760 对共面的相邻铜件，每对使用不同纹样。

## 16 × 16 基础材质

![十二种方块重绘前后对照，左侧为初稿，右侧为新版](Compare.png)

沿用《方纹淡彩》3.15 的分面与用色方法，在原始像素网格上重画 20 个方块面。龙骨以斜撑承接暗槽，钛甲采用错缝搭接，镍边用横扣收束。冷凝鳍横排，换热栅竖排。护肩降低重复亮边的反差，气闸留出深色中缝，便于和聚焦孔区分。三色辉线共用一张纹样母版。

基础贴图和新增变体都经过原尺寸、灰阶、半幅平移与 3 × 3 平铺检查。[20 种基础方块样册](../Materials.png)与变体样册来自 Builder 的实际方块渲染。

## 规格与放置

| 规格 | 专用蓝图 | Java 1.20.1 原版替换 | X × Y × Z | 方块数 | 相比初版减少 | 最低点放 Y=64 时的星心 / 最高点 |
| --- | --- | --- | --- | ---: | ---: | --- |
| 常规型 | [Standard](Standard.litematic) | [原版](Vanilla/Standard.litematic) | 127 × 121 × 127 | 29,130 | 92.75% | 124 / 184 |
| AB 型 | [AB](AB.litematic) | [原版](Vanilla/AB.litematic) | 155 × 149 × 145 | 45,141 | 92.51% | 138 / 212 |
| O 型 | [O](O.litematic) | [原版](Vanilla/O.litematic) | 185 × 177 × 173 | 60,662 | 92.15% | 152 / 240 |

蓝图原点在星心，Y 轴向上。安装时将星心放在表中的对应高度，或按实际地形和维度限高调整。O 型上下各占 88 格。若以星心 Y=64 放置，底端会到 Y=-24。

三档均保留实体蜂巢球壳、球面接收座、机械外环、采集塔、喷口和标位灯。内部只留维持连通所需的支撑。光束通道留空，激光鞘和束芯没有实体方块。空心球壳与外环在空间上分离，各自按方块面连通。

## 环带细节

[Builder 近景](Builder/Ring.png) · [带光照的近景](Ring.png)

![赤道环上沿圆周排布的装甲、格栅和灯组](Builder/Ring.png)

沿主环可看到带银边的分段装甲，两段装甲之间以铜色锁扣连接。暗色散热格栅夹着红色磁轨，红白导航灯沿弧线交替排列。O 型在赤道环两侧保留连续双轨。常规、AB、O 三档分别调整 5,008、8,408、10,952 个环面方块的材质。逐格对照确认，细化前后的方块坐标、球壳、接收座、塔架和原有灯位完全一致。

## O 型分件

只需整机时请使用 [O.litematic](O.litematic)。分件均保留星心原点，合并时仅粘贴非空气方块。若编辑器按最小角定位，分别采用下表偏移，坐标顺序为 X、Y、Z。

| 分件 | 方块数 | 相对整机最小角的偏移 |
| --- | ---: | --- |
| [实体蜂巢球与球面接收座](Parts/Shield.litematic) | 28,334 | 37, 33, 35 |
| [18 段环架](Parts/Rings.litematic) | 26,216 | 6, 5, 0 |
| [8 座采集器](Parts/Collectors.litematic) | 6,112 | 0, 0, 3 |

## 显示效果与验证

- [常规型实景](Builder/Standard.png) · [AB 型实景](Builder/AB.png) · [O 型实景](Builder/O.png) 均由 Builder MCP 载入专用蓝图后截取。三档数量、尺寸及数据版本 3465 均已复核。
- [常规型](Standard.png) · [AB 型](AB.png) · [O 型](O.png) 为离线三维预览。[光束着色器](field.frag)只在两端实体接口之间绘制光束，使用机械结构和球壳的深度遮挡。[渲染脚本](render.py)从 Litematic 回读方块。星空、辉光和流动光束均为预览效果。
- 三档分别以 401,537、602,883、772,480 块的初版为减量基准。缩小后，三档机械外壳的 16,273、25,460、32,328 块均逐格核对坐标。实体球壳检查覆盖中心留空、表面密闭和蜂巢材质。两种束流方块均为零。O 型三分件可无重叠重组整机。
- 本目录是独立蓝图设计。三档各使用 16 个方块 ID、36 种基础纹样，束芯与等离子鞘仅供旧蓝图兼容使用。资源包不会在 Minecraft 注册新方块，原版替换蓝图只使用原版方块。未改动摘星者、Forge 渲染入口、游戏存档或部署环境。
- 原型参考 [Star Lifters](https://steamcommunity.com/sharedfiles/filedetails/?id=1091233084) 与 [《更多巨构 3.X 详解》举星者分集](https://www.bilibili.com/video/BV1Vf4y137p4/?p=27)。蓝图尺寸与采集器规格为本次设计。

## 从源文件复核

日常编辑不需要 Python。下面的可选命令在解压目录运行，使用 Python 3.12、NumPy、SciPy、Pillow、nbtlib 和 Node.js 22 以上版本。离线出图需要 ModernGL 和 OpenGL 3.3，影片还需 imageio-ffmpeg。工作副本可用以下命令检查三档结构、连接图集、分件、光路与内置蓝图。

```sh
python -B tools/verify_connections.py
python -B Lite/verify_lite.py
node Lite/Live/check.cjs
```

修改材质时，可直接编辑 [PNG 及对应的 _ctm 图集](../Heliolift/assets/gt_shanhai/textures/block/)。如果改动的是[字符画母版](../tools/tiles/)或[连接边缘](../tools/ctm.py)，先在副本中运行 `python -B tools/materials.py`。该命令会覆盖源贴图并重建 LDLib 源包，手绘 PNG 请先备份。

- 运行 `python -B tools/relink.py --out Native` 可从源贴图重新打包 Builder 材质，并输出随包六份蓝图。输出目录必须尚不存在。换用新材质时，在工作副本中将生成的 `Native/Heliolift-Builder.zip` 放到根目录对应位置，再执行下方预览构建命令。
- 如需从旧版蓝图中永久清除 `link`，可一次性运行 `python -B tools/relink.py --input Edited.litematic --out Clean`。仅此迁移脚本要求 Java 1.20.1、Litematic v6、正尺寸分区及本包方块。新蓝图已清除该属性。
- 预览与影片共用 [GLSL 着色器](Live/)和[束流片元程序](field.frag)。[实时预览构建脚本](Live/build.py)和[离线渲染脚本](render.py)均从整机蓝图读取真实几何，从专用包读取图集。以下命令会更新对应输出。

```sh
python -B Lite/Live/build.py
python -B Lite/render.py Standard
python -B Lite/render.py AB
python -B Lite/render.py O
python -B Lite/render.py O movie
```

[geometry.py](geometry.py) 用于从仓库内的初版结构重新生成缩小版外形，依赖初版蓝图及仓库的 `tools/asteria`。查看、编辑、更新材质、复核和渲染随包蓝图无需运行它。
