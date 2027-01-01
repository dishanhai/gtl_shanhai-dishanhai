# 裂陨 ASTERIA · R5 露矿版

[双环全景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/ASTERIA.mp4) · [采掘跟拍](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/capture.mp4) · [绕矿体一周](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/ore.mp4) · [矿物特写](ore.png) · [材质试铺](materials.html)

![双星环与放大后的小行星](ASTERIA.png)

## 小行星

新矿体由 83,536 个方块组成，外接尺寸为 56 × 66 × 71 格，坐标顺序为 X、Y、Z。上部露出银灰色矿物，中部的原生金沿主断层延伸，下部紫尖晶石从岩壁凸出。炽热裂隙只沿局部薄层分布。两座大环的外形和尺寸保留。

![银矿、原生金、含金矿脉、熔隙、紫尖晶石](minerals.webp)

上图从左至右为银矿、原生金、含金矿脉、熔隙和紫尖晶石，按相同帧率展示贴图。原贴图每帧 16 × 16 像素，各有 16 帧。试铺页和预演采用各自的播放速度。试铺页默认显示单格原生金，可切换材质、暂停或逐帧看高光。

| 同机位对比 | R4 | R5 |
| --- | ---: | ---: |
| 小行星方块数 | 26,287 | 83,536 |
| 全部外露面中的矿物和熔隙占比 | 11.9% | 30.9% |
| 正面可见矿体面积 | 41,580 平方像素 | 80,205 平方像素 |
| 其中可见矿物和熔隙的面积 | 2,900 平方像素 | 22,242 平方像素 |

对比使用 1920 × 1440 的正交投影，方位角 18°、俯角 29°，横向跨度 345 格。按实体表面计算，未计光束、物质流或辉光。整颗小行星按方块面连通，与主环的保守净距超过 45 格。

## 作业预演

全景和跟拍各 16 秒，每秒 30 帧。主环沿竖轴转过 36°，采掘环沿自身法线反向转过 94°，两环夹角保持 60°。切割光束由八个镜座接力发射。左侧的金矿碎片和右侧的紫晶碎片解离后穿过升起的两级聚焦环，进入透明舱。停机时先断束，物质流排空后两环停稳。单独的 12 秒环绕片用于观察矿体背面，作业片中矿体保持固定。

[收矿近景](capture.png) · [透明舱](chamber.png) · [无辉光的矿体](Builder/offline-ore.png) · [无辉光的全景](Builder/offline.png)

## 蓝图与资源包

- [Builder 蓝图](Builder/UEV-R5.litematic) 使用 [R5 专用验色包](Builder/ASTERIA-R5-Builder.zip)，命名空间为 `asteria_r5`。在方块工坊的资源包管理中导入该 ZIP。此版把第 8 秒的贴图和外露面连接预先保存在方块状态里，移动邻块后不会自动重算。两张无辉光预览由专用 ZIP 和蓝图离线渲染。
- [作业态](UEV-compact.litematic)和[收拢态](UEV-idle-compact.litematic)各 834,626 块、216 区。[纯双环](UEV-rings-compact.litematic)为 750,746 块、200 区。三份蓝图外接尺寸均为 257 × 303 × 301 格，环心方块为 (128, 151, 150)。
- [小行星 Litematic](asteroid.litematic) 和 [Java 结构 NBT](asteroid.nbt) 可单独编辑。将其最小角放在整机蓝图的 (100, 119, 113) 即可对齐。
- 普通蓝图使用 [Asteria-Motion.zip](Asteria-Motion.zip)，命名空间为 `asteria_draft`。MC Pixel Workbench 可直接打开[解压目录](Asteria-Motion/)。共 32 种方块材质，19 种动态，20 种 LDLib 连接，其中 12 种兼有两者。[连接效果动图](tiles.webp)按统一帧率比较单块和多块。
- [分件坐标](parts.zip)中每行依次为 X、Y、Z 和材质短名，共同原点为环心。以 [motion.json](motion.json) 的轴向和逐帧角度按右手定则旋转。聚焦环先按 `captureY` 调整高度，再随主环旋转。激光起止点已换算为相对环心的场景坐标。

三段影片已完整解码，无黑帧和相邻重复帧。按每帧每束统计的 1,614 次切割都首先命中矿物或熔隙。资源校验覆盖 52 张 PNG、256 种邻接掩码和 47 种连接布局。梁架和矿物可按蓝图查验。连续旋转、切割与物质流由三维预演驱动，本版未向游戏注册方块或部署 Forge 模组。
