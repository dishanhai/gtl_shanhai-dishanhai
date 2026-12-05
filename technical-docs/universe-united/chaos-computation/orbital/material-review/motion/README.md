# 混沌演算材质动画

这是逐帧材质初版记录。[结构材质与运行状态](../state/README.md)记录后续 Forge 状态联动和 Builder 编辑器复验。

新增 51 个发光动画精灵、273 张 16 × 16 硬像素帧，覆盖 394 个生成模型面。165 张基础纹理逐字节沿用上一版。Minecraft 方块图集按 `.png.mcmeta` 播放独立周期，驱动同一材质的模型面。材质光路在休眠和运行时均可见，用于表现部件结构。控制器运行状态仍由现有交互和世界特效显示。

| 部件 | 材质动作 |
| --- | --- |
| 逻辑、交换、同步 | 引脚接力、分路端口轮询、同步环旋转刻度 |
| 并行、存储、矩阵 | 独立晶体交错激活、盘位扫描、已连接导线上的局部脉冲 |
| 转化器、抽取器、交换板 | 双路换能扫描、线圈沿轴收束、分段能量回传 |
| 捕获、解构、约束 | 栅口由外向内收束、滤槽逐级推进、约束环径向闭合 |
| 稳定器、相位晶体、控制器 | 标尺校准、晶面高光位移、终端游标与背部链路扫描 |
| 三类输运管路 | 数据分组、真空能双轨、物质双粒子；两种 UV 轴同节拍，接口、拼接像素和端帽常亮状态固定 |

## 交付与复现

- 装入更新后的 Forge JAR 后即可播放。Forge 的资源包列表中启用 `chaos-orbital-static-textures.zip` 可冻结材质并保留常态发光，放在模组资源上方。场景 Shader 仍由原有渲染入口控制。
- Builder 资源包为 `chaos-orbital-builder-assets.zip`，继续配对上一版的 `chaos-orbital-builder.litematic`。这次加入了标准 `png.mcmeta`。编辑器内的导入和播放待复验，本机 Builder 的 MCP 资源包导入开关处于关闭状态。
- [设备六面逐帧图集](material-motion.gif) · [第一帧对照](material-motion-static.png) · [ZIP 文件清单](changed-files.md)

```powershell
python -B tools/chaos/orbital_assets.py build/chaos-orbital/assets/assets/gt_shanhai --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip --static-pack build/chaos-orbital/chaos-orbital-static-textures.zip
python -B tools/chaos/verify.py build/chaos-orbital --orbital --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip
```

## 验证

3,672 项端口与 UV 用例通过。逐帧检查硬 Alpha、索引与时序、可见 UV、接口和拼接边界，模型绑定的 245 个静态首帧与上一版一致。完整精灵序列有 0 组完全重复。数据总线端口、逻辑处理器和独立矩阵有一组相同的首帧，分别用于常亮端口、引脚运动和矩阵演算。静态覆盖包内 51 张 PNG 逐张匹配动画首帧，Forge JAR 内 571 项生成资源与导出文件逐字节一致。缺少元数据、帧索引越界和污染导管边缘三个反例均被拒绝。[自动检查](validation.json) · [打包及反例证据](packaging.json)

Forge 47.4.16、Minecraft 1.20.1，两个回合使用同一个候选 JAR，在固定机位各采 22 帧。默认材质的 18 组样件都捕捉到像素运动。静态覆盖开启后，采样区各 RGB 通道的最大波动为 2/255，各样件超过此幅度的变化均为 0。Builder 资源包严格校验为 0 警告，两个客户端均已退出。[实机动态与静态对照](forge-motion-comparison.gif) · [默认原始截图](forge-animated.png) · [静态原始截图](forge-static.png) · [逐设备采样](forge-motion.json)

相关源文件为 `tools/chaos/orbital_material_motion.py`、`orbital_assets.py`、`orbital_asset_checks.py`、`orbital_material_review.py`、`chaos-structure.gradle` 及两份 `src/test/kubejs/chaos_material_motion_*.js`。
