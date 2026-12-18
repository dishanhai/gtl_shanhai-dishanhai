# 裂陨 ASTERIA · UEV 双星环采矿巨构 R4

[双环全景](ASTERIA.mp4) · [收矿跟拍](capture.mp4) · [材质试铺](materials.html) · [单块与拼接动图](tiles.webp) · [Builder 蓝图](Builder/UEV-R4.litematic)

![作业第 8 秒](ASTERIA.png)

## 看一轮作业

两段无声影片共用同一条 16 秒时间轴，均为每秒 30 帧。全景用固定机位观察自转，近景跟随赤道环的收矿口。[收矿原图](capture.png)和[输送腔特写](chamber.png)取自第 8 秒。

| 时间 | 画面 |
| --- | --- |
| 0 至 2.6 秒 | 双环分别起转。采掘环的八个镜座按视线轮流切割，矿脉由暗金升温。 |
| 2.6 至 5.5 秒 | 矿石碎片解离成银紫色流束。两座收矿口各有两级悬浮聚焦环，先后升起并随主环移动。 |
| 5.5 至 11 秒 | 两路物质从收矿口进入前侧透明舱。双股流束在舱内交织，沿弧段向两侧分送。 |
| 11 至 16 秒 | 切割停止，矿体冷却。剩余物质继续向舱内回收，聚焦环依次收拢，双环减速停稳。 |

主环绕竖轴从 −18° 转至 +18°。采掘环绕自身法线从 +47° 转至 −47°，环面夹角保持 60°。矿体固定，收矿口跟随主环，镜座跟随采掘环。首尾方位不同，影片表现一次完整启停。

## 试铺 16 × 16 材质

用浏览器打开 [materials.html](materials.html)。选择材质后，切换「内凹角」或「连片」，点击「连接已开」比较边界。拖动可铺设或擦除，方向键和空格键也可编辑。动态项可以暂停、逐帧查看或拖动进度。页面内嵌全部贴图，试铺操作只改变当前画布。

![每组左侧为单块，右侧为同材质连续铺设](tiles.webp)

动图把 12 种同时支持动画和连接的材质统一到每帧 150 毫秒，便于横向比较。试铺页和影片按资源包各自的帧时长播放。

| 类别 | 数量 | 材质 ID |
| --- | ---: | --- |
| 动态且连接 | 12 | `conduit`、`chevron`、`alloy`、`iris`、`cell`、`fin`、`vent`、`foil`、`coil`、`optic`、`atrium`、`quartz` |
| 仅动态 | 4 | `gravity`、`helm`、`lode`、`melt` |
| 仅连接 | 8 | `shell`、`skin`、`slate`、`spar`、`carbon`、`plating`、`baffle`、`strip` |
| 独立静态 | 5 | `port`、`rivet`、`basalt`、`stone`、`silica` |

[Asteria-Motion.zip](Asteria-Motion.zip) 是 Java 1.20.1 设计资源包，命名空间为 `asteria_draft`。用 MC Pixel Workbench 编辑[解压目录](Asteria-Motion/)。每种动画有 16 帧，单帧 2 至 6 个游戏刻，禁用插值。连接项用 `.png.mcmeta` 的 `ldlib.connection` 指向同名 `_ctm` 图集。图集每帧为四张 16 × 16 源图组成的 32 × 32 方格，最终每个方块面仍为 16 × 16。连接动画和底图保持同帧。

## 在 Builder 查看

[专用验色包](Builder/ASTERIA-R4-Builder.zip) 配合 [UEV-R4.litematic](Builder/UEV-R4.litematic) 使用，采用独立 ID `asteria_r4`。该蓝图把第 8 秒的贴图和外露面连接保存在 `panel` 方块状态中。它显示静态快照，挪动方块后拼接状态不会随邻居自动重算。[全景截图](Builder/preview.png) · [晶格接缝截图](Builder/cell.png)

下列三份蓝图使用 `asteria_draft`，保留原始方块 ID。含矿体的蓝图分为 208 区，纯双环分为 200 区。双环包围盒为 257 × 303 × 301，环心方块为 (128, 151, 150)，主控为 (100, 164, 68)。

| 设计蓝图 | 方块数 | 状态 |
| --- | ---: | --- |
| [UEV-compact](UEV-compact.litematic) | 777,377 | 第 8 秒参考姿态，聚焦环展开 |
| [UEV-idle-compact](UEV-idle-compact.litematic) | 777,377 | 相同方位，聚焦环收拢 |
| [UEV-rings-compact](UEV-rings-compact.litematic) | 750,746 | 仅双星环，便于检查净空 |

## 分件与运动数据

[parts.zip](parts.zip) 包含四份 JSON 体素列表，每条记录依次为 X、Y、Z 和材质短名。坐标按方块中心计，共同原点为环心。`equator` 是主环，`oblique` 是采掘环，`asteroid` 是矿体，`capture` 是四个悬浮聚焦环。

[motion.json](motion.json) 给出 480 帧的两轴角度、聚焦环高度、供能、升温、捕获和输送强度，以及各激光的镜座编号、出射点、命中点和强度。按右手定则绕 `axes` 中的单位向量旋转。聚焦环先按 `captureBindY` 的顺序替换为当前 `captureY`，再应用主环旋转。激光两端已经是相对环心的场景坐标，直接使用即可。

## 验证范围

两段影片均已完整解码，每段 480 帧，无黑帧或相邻重复帧。双环径向净空保守下界为 5.48 格。按每帧每束统计，1,614 个命中点均落在矿脉或熔隙上。资源检查覆盖 49 张 PNG、256 种邻接掩码、47 种连接布局和 200 对底图与连接帧。试铺页通过脚本交互测试，尚未核验浏览器实显。

本包用于设计评审。影片中的刚体旋转、切割、捕获和排空由三维预演驱动。资源包提供方块模型与贴图，游戏内还需注册方块，接入 LDLib 连接渲染和运行状态控制。本轮未接入 Forge 或部署到游戏实例。
