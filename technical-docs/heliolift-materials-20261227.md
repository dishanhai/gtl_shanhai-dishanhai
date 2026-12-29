# 举星者方块材质 · 5.0.1.Alpha.2

2026-12-27，Minecraft 1.20.1，Forge 47.4.16。重绘了 18 种实体材料的 38 张面板、38 张连接图集和 5 张主机贴图。各图保留原来的尺寸、颜色集合和不透明度。方块 ID、面板编号、朝向、发光规则、蓝图和结构判定保持不变。

![43 张独立面，每组左侧为原版，右侧为重绘](heliolift/blocks-1227.png)

## 在世界中看变化

在 JEI 选择对应型号的「举星者主机」，通过多方块结构信息定位控制器。进入已建成的结构后，从赤道东侧平台面向西观察。常规型、AB 型和 O 型主机仍为琥珀、冰蓝和紫罗兰色，星环下方分别有一、二、三道识别灯。整行灯位像素沿用原版。

- 龙骨的斜撑、交叉撑和横梁留出不同的负形。钛甲沿折面分色，镍边的接扣与横梁对齐。
- 冷凝鳍沿水平方向展开，换热栅的竖片在连接处保持同列。热屏蔽的方形铆座、横槽和竖槽各有独立轮廓。
- 磁轨保留连续的红芯，标位灯以弧形高光区分圆灯和长灯。三色辉线共用四段弧形的外圈与方形亮芯。

![隔离客户端同机位原始裁切，左列原版，右列重绘](heliolift/blocks-live-1227.png)

上排取自三档已成型的赤道东塔。其余为独立测试展墙，热屏蔽中间有意留空一格，用于观察内角。左右两列分别来自内置原图和重绘图的 Forge JAR，图片未经调色。画面里的光照会改变像素亮度，判定原色板是否保留时，直接比较各张 PNG 解码后的 RGB 集合。

## 维护入口

| 位置 | 本次变更 |
| --- | --- |
| [面板母版](../design/heliolift/tools/tiles/)和[连接纹理参数](../design/heliolift/tools/ctm.py#L52) | 修改 38 份字符画的像素行，沿用各自的色板。调整 9 种材料的接缝截面或覆盖宽度。 |
| [材质源目录](../design/heliolift/Heliolift/assets/gt_shanhai/textures/block/) | 重新生成 38 张单面和 38 张 32 × 32 的连接角片。设计专用的离子束芯和等离子鞘保持原样。 |
| [CTM 源包](../design/heliolift/Heliolift-CTM.zip)、[Builder 包](../design/heliolift/Heliolift-Builder.zip)和[离线预览](../design/heliolift/Lite/Heliolift.html) | 两包各替换 76 张 PNG。离线预览仅更新内嵌图集，同步[设计文件摘要](../design/heliolift/SHA256SUMS)。 |
| [模组方块材质](../src/main/resources/assets/gt_shanhai/textures/block/) | 38 张 `heliolift_*.png` 为单面。[连接图集](../src/main/resources/assets/gt_shanhai/textures/block/heliolift_ctm/)沿用 128 × 128 的 8 × 8 格布局。 |
| [主机材质](../src/main/resources/assets/gt_shanhai/textures/block/heliolift/) | 三张独立正面供东西两面使用。南北共用侧面，上下共用顶面。气闸贴图同时供 [stellar_lift_coupler](../src/main/resources/assets/gt_shanhai/blockstates/stellar_lift_coupler.json) 使用。 |

面板由 [materials.py](../design/heliolift/tools/materials.py) 生成，再经 [resources.py](../tools/heliolift/resources.py) 安装。主机 5 张贴图由模型直接引用，单独维护。[连接渲染器](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/heliolift/HelioliftConnections.java#L71)按相同方块判断邻接，允许不同面板拼合。终端示意模型、物品组件和摘星者 `star_lifter` 不在本次重绘范围。

## 复核记录

开始时的提交为 `0dc0789b1acdb31c29396fd60485822b11692926`，工作区已有改动。先记录东塔原画面及 81 张原始材质。随后固定 `0d7599fc746af5f8d4b3fa0d974498c154ba068b` 上的工作区副本，核对原图不变，在同一副本分别构建原版和重绘版。两个运行包的 11,451 个归档条目中仅这 81 张 PNG 内容不同。后续并行的生产、规划和终端代码变更未包含在这组对照中。

| 用途 | 运行包 SHA-256 |
| --- | --- |
| 最初参考画面 | `c37e469a24b09a9c1d3fe07a77d50ad28f2949bf10066cb320a2784aef8ece75` |
| 同源码原版 | `019b86f3181d5b19bb0c5f0e578ee816a87f23ff846dabe3423720b494af6d7b` |
| 同源码重绘版 | `137c796d01a771e1555e6b4fbdf55c59ae0ef26263c1bb163849fa150b3796e3` |

43 张单面共改变 4,776 / 11,008 个像素，单张平均亮度差绝对值最多 0.66 / 255。38 张连接图集对应最大值 1.17 / 255。这里用 8 位 RGB 的加权值 `0.2126 R + 0.7152 G + 0.0722 B` 比较像素分布，颜色集合不变不代表各色所占面积相等。

从仓库根目录运行以下只读检查。

```bash
python -B tools/heliolift/resources.py --check
python -B tools/heliolift/layout.py --check
python -B design/heliolift/tools/verify_connections.py
node design/heliolift/Lite/Live/check.cjs
(cd design/heliolift && sha256sum -c --quiet SHA256SUMS)
```

- 169 项安装资源和 322 项设计文件通过校验。6 个面各覆盖 256 种邻接输入，38 × 47 个有效图块与源角片一致，35,152 对接边吻合。每张图集其余 17 个槽位均保留对应的重绘单面。离线预览核对了 40 × 47 个位置。使用原生成器在空目录重建，两个设计 ZIP 均可逐字节复现。
- 使用 JDK 21.0.11、Gradle 8.8、SHBUI 1.0.18-dev 与 SHCLIB 0.4.1 打包。运行包和原始资源版的 81 张 PNG 条目逐字节相同。安装包中的 PNG 解码结果与工作区逐像素相同。
- 在固定副本上以 `FULL_NATIVE` 执行 `fullTest`、`testGtl40` 和 `verifyModJar`，最终退出码为 0。主测试集 5,293 项、GTL 4.0 专项 29 项全部通过，均无跳过。其中举星者测试分别为 520 和 4 项。另通过 Rust 19 项、Python 83 项和 KubeJS 12 项。专项使用 GTLCore 1.2.3.4、内嵌 CGSE 0.5.0 和 GTLAdditions 3.6.10Custom-fix3，未提供可选增强核心。
- 首轮全量回归中，`RuntimeAssetPackTest` 和 `StellarGlassUiCompatibilityTest` 从固定的 `build/` 路径读取资源，未找到自定义构建输出目录中的 `client.pack` 和 `mods.toml`。只在隔离副本中将两组实际构建产物复制到测试读取的位置，5,493 个文件逐字节核对一致。未修改测试或断言。主测试集完整复跑，专项沿用首轮通过且输入未变的结果。

### 隔离实机

- 三轮离线实机均从同一初始存档复制，分别使用原版 JAR、重绘版 JAR、原版 JAR 加独立资源包。97 个依赖完全一致，包括 GTCEu 1.4.4、GTLCore 1.2.3.3-fix5、GTLAdditions 3.6.9Custom-fix1、SHBUI 1.0.19、SHCLIB 0.4.2 和 Embeddium 0.3.31。分辨率 1920 × 1080，简体中文，GUI 缩放 3，未开启外部光影。O 型主机正面机位为 `(892.65, 173, 800.5)`，偏航 90°，俯角 1.65°。
- 每轮保存 65 帧，24 个隐藏 HUD 的世界机位一致。逐轮核对加载的类来源、安装包和截图摘要。14 个重点机位另经[项目记录脚本](../tools/qa/Record-VisualAcceptance.ps1)核对。每轮均完成 177 个临时样本的放置、客户端确认、清除及复原，退出时恢复初始设置。
- 对同位置的 218 对方块面，按相机和方块坐标取每个纹素中心，比较各通道去均值后的图案相似度。51 对取自单块和主机样本，覆盖 43 张独立面。134 对连片样本覆盖 34 张面板、15 个图集槽位。另有 33 对来自东塔实装。每个样本都更接近自身版本。对靠近地板的三块钛甲，另用每面 92 个不变像素拟合光照梯度，检查其余 164 个像素，重绘版单通道最大误差小于 1 / 255。
- 常规型、AB 型和 O 型分别匹配 29,130、45,141、60,662 格结构部件，光路分别为 6、8、8 条。主机交互、缺件与复原、光路遮挡与恢复、区块卸载与重载均通过。测试使用集成服务端，未改动日常实例。

### 独立资源包

`GTSH-Heliolift-1.20.1.zip` 使用资源包格式 15，SHA-256 为 `5a10d5b4f569684b4f70d37cd5e83473995dc69b9997bb70687b306ca2e0f009`。包内 81 张方块 PNG 与工作区逐字节一致。第三轮从资源管理器重载日志确认已选择此包，从类来源和 JAR 摘要确认模组仍为原版。218 个方块面的图案均更接近重绘版。

另将第三轮与第二轮的实机截图相互比较。55,808 个纹素中心中，21,669 处 RGB 完全相同，全部采样点的单通道平均绝对差为 0.36 / 255，最大为 2 / 255。两轮画面未达到逐像素完全相同，原先没有改色的位置也有明暗差。各面去均值后的 RGB 余弦相似度最低为 0.99593。

### 尚未覆盖

未在外部光影包、独立专服或日常整合包中复测。历史 Builder 截图和影片保存原有记录。
