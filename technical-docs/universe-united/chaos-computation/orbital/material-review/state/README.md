# 混沌演算结构材质与运行状态

[材质连接纹路](../links/README.md)是包含导管枢纽跨接和结构接缝的最新版本。

## 结构材质

| 方块 | 调整 |
| --- | --- |
| `deck` 工程维护地板 | 内嵌导向槽横向贯通。交错止滑筋压低明暗差，连续铺装时留下清楚的行走方向。 |
| `ceramic` 时空稳定陶瓷 | 铂灰绝缘件由模压筋、错位支撑与内缩的淡紫伸缩缝组成。 |
| `armor` 星环结构装甲 | 宽护板以错层的折线搭接，深浅两层把装甲接缝压在护板内部。 |
| `shell_frame` 戴森壳承载框架 | 保留原槽梁与连接支件，收窄高亮，补回下沿阴影与固定点。 |

ZIP 内恰有这 4 张 PNG 的内容发生变化。基础贴图均为 16 × 16，原有发光帧、方块 ID、端口坐标及模型几何继续可用。[改前改后与 3 × 3、8 × 8、16 × 16 平铺](structural-before-after.png)

## Forge 状态联动

站点在服务端通过结构认证、加载所需区块并完成启动同步后，进入 `stable`、`high` 或 `limit` 时才播放材质动画。启动同步、休眠、保护和故障使用第零帧。第零帧保留接口及设备常态发光。Forge 继续支持用 `chaos-orbital-static-textures.zip` 固定运行时动画。

服务端每秒检查运行站点集合，只在集合变化时向当前维度发包。玩家登录或切换维度时同步该维度的集合。客户端按 CTS 蓝图中的坐标与设备类型判断成员，只刷新需要切换的已加载区段。连接模型沿用同一份六面 UV，区段绘制时选择运行精灵或第零帧。使用新版需同时更新 Forge 客户端和服务器的 GTSH JAR，网络协议为 36。

相关入口为 `ChaosConstruction` 的站点更新、`OrbitalMaterialPacket`、`OrbitalMaterialLayout` 的 CTS 查表、`OrbitalMaterialPlayback` 与 `OrbitalMaterialModels`。静态发光从 `tools/chaos/orbital_assets.py` 随包生成，`orbital_asset_checks.py` 逐张校验它与对应动画第零帧一致。

隔离 Forge 世界以正式控制器运行至 `limit`，再执行停机。控制器、交换器、矩阵三者的模型均从静态变为动态，再回到静态。旁边单独摆放的交换器一直使用静态发光。[实机状态对照](forge-state-transitions.gif) · [采样记录](forge-state.json)

## Builder 编辑器

通过资源包管理器重载目录中的新版 ZIP。配套 Litematic 在编辑器内显示 149,762 格完整巨构，118 格独立样件检查四种结构面和三类输运的直段、转角、分支、端帽及设备法兰。固定机位取五张样件图，透明轮廓完全一致，1,420 个像素的颜色变化超过 2/255。Builder 播放资源包的帧循环，站点运行状态由 Forge 提供。[完整巨构](builder-orbital.png) · [算力集群](builder-compute.png) · [结构与输运样件](builder-materials.png) · [动画采样](builder-material-motion.gif) · [Builder 验证数据](builder-verification.json)

## 构建与检查

`compileOrbitalAssets`、`releaseJar` 及 4 个 Orbital JUnit 用例通过。测试覆盖工程坐标处的设备、附近孤立方块、把另一类设备替换到蓝图接口位置，以及工程原点和区段边界未对齐的情况。发布 JAR 与 650 项生成资源逐字节一致。3,672 项端口与 UV 检查通过，完整精灵完全重复为 0 组，4 张新结构贴图没有触发近似告警，149,762 格工程与 Builder 配套档案通过逐坐标校验。Builder 资源包严格校验为 0 警告。[前后重复统计](material-comparison.json)
