# 混沌演算星环材质重构

[材质动画补充](motion/README.md)收录设备六面逐帧预览、Forge 对照及静态覆盖包的使用方法。

[结构材质与运行状态](state/README.md)收录新甲板、陶瓷、装甲、球壳框架，以及实际运行状态驱动的播放和 Builder 复验。

[材质连接纹路](links/README.md)收录导管跨接、结构连接边缘及最新交付的完整验收记录。

本轮重做 28 种注册方块的像素表面和模型。生成包含 165 张基础纹理、52 张发光遮罩及 245 个方块模型。每张 PNG 为 16 × 16 RGBA，全部使用硬像素，沿用深空合金、铂灰、数据青、金雾及物质紫。星环工程继续使用 149,762 个非空气坐标及 54,752 个净空谓词。

## 机械结构

- 星环装甲用叠接护板，承力梁用连续斜腹杆，球壳框架用开槽弦杆，球壳接头用同心锁盘，环接头用双向铰座，戴森节点外壳用装甲与检视孔，交换板用分列换能面。甲板把行走导向线移至单侧，降低反复出现的小格。
- 转化器用两侧交汇的换能通道与分级整流件，抽取器用收束入口、轴向线圈与外送接头。逻辑芯片、网络交换与同步器分别以引脚、分配口与同步环区分。
- 并行处理器的四组晶体与捕获器的收束栅口分开绘制。解构器采用逐级变窄的滤槽，存储阵列采用三个盘位，约束器采用多层机械环，稳定器采用阶梯标尺与场接口，相位晶体采用斜切晶面和内缩底座。
- 控制器正面保留终端屏、操作区和集团像素徽记。徽记沿用集团工程标的双弧、法则菱形和金色中心。背部数据口随朝向旋转。[集团工程徽记](../../../../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/group/mark-engineering.svg)

## 矩阵和输运接口

矩阵按暴露面的 UV 读取四条边在世界中的邻接。四个连接位覆盖独立、内部、边缘和角落。顶部、底部、侧面与维护面分别绘制。维护面在方块朝向的反面，矩阵连成面后保持连续的导线。

三类导管从六向邻接选择封帽、轴向延伸或设备过渡法兰。在六个方向生成同一套物理接口范围，截面为 `[5,11) × [5,11)`，端口发光中心为 `(7,7)、(8,7)、(7,8)、(8,8)`。可连接设备由介质和对应面决定。旧施工归档的抽取器使用相邻真空能导管校准模型轴，新摆放抽取器支持六向朝向。Forge 在区块网格重建时读取邻接。Builder 版 Litematic 额外记录各面状态，资源包通过 multipart 模型读取这些状态。原始 Litematic、CTS 施工归档和工程占用范围仍可独立校验。

## 图集

| 范围 | 证据 |
| --- | --- |
| 原始像素与放大图 | [16 px 原图](atlas-native-16.png) · [原图坐标](atlas-index.json) · [4× 最近邻图集](atlas-nearest.png) · [改前改后](before-after.png) |
| 设备识别 | [六面 UV](device-six-faces.png) · [两个轴测角度](device-isometric.png) · [灰度六面](device-grayscale.png) · [遮罩叠加](emissive-overlays.png) |
| 连续铺设 | [矩阵 3 × 3](matrix-3x3.png) · [矩阵 8 × 8](matrix-8x8.png) · [矩阵 16 × 16](matrix-16x16.png) · [结构材质三种尺寸](structural-tiling.png) |
| 管线路由 | [数据](connections-data_bus.png) · [真空能](connections-vacuum_duct.png) · [物质](connections-matter_duct.png) |
| 结构组合 | [算力集群](compute-cluster.png) · [星环装甲](star-ring-armor.png) · [承力梁](load-bearing-truss.png) · [戴森壳与节点](dyson-shell.png) |
| 全结构离屏绘制 | [纯基础材质](whole-material-only.png) · [含静态发光](whole-static-emission.png) |

离屏组合使用实际 149,762 格坐标及导出的模型与 PNG。Forge 图使用隔离实例的游戏画面，视野和 GUI Scale 与取样基线一致。

## Forge 实机

Forge 47.4.16 / Minecraft 1.20.1 / JDK 21.0.11。画面为 1440 × 900，GUI Scale 2，渲染距离 23 区块。同机位近、中、远景距源核原点约 45、175、300 格。两个候选实例安装同一个 `releaseJar` 制品。关闭动效的实例通过测试专用资源包将两支混沌演算 Shader 的输出 Alpha 置零，保留基础模型与常态遮罩。

| 状态 | 近景 | 中景 | 远景 |
| --- | --- | --- | --- |
| 休眠 `dormant` | [近](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/dormant-near.png) | [中](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/dormant-medium.png) | [远](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/dormant-far.png) |
| 运行 `limit` | [近](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/active-near.png) | [中](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/active-medium.png) | [远](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/after/active-far.png) |
| 运行且关闭动效 | [近](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/effects-off/active-near.png) | [中](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/effects-off/active-medium.png) | [远](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/effects-off/active-far.png) |

[Forge 近景前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/dormant-near-comparison.png) · [中景前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/dormant-medium-comparison.png) · [运行远景前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge/active-far-comparison.png) · [截图元数据](forge-capture.json)

首轮候选实机出现紫黑缺失纹理。Forge 1.20.1 的面纹理读取模型内部的纹理键，已改用 `#纹理键` 并加入未绑定引用反例。最终候选重新打包并逐字节比对 546 个生成资源。旧 CTS 施工归档和普通 Litematic 的哈希相同，新 Builder Litematic 逐坐标核对通过。[结构和资源验证](structure-verification.json)

## 检测结果

| 项目 | 改前 | 改后 |
| --- | ---: | ---: |
| 基础纹理 / 发光遮罩 | 83 / 29 | 165 / 52 |
| 完全重复分组 / 多余文件 | 21 / 56 | 0 / 0 |
| 跨设备近似疑点 | 430 | 0 |
| 同设备近似变体 / 共用输运截面 | 10 / 0 | 601 / 14 |

完全重复按解码后的可见 RGBA 判定。同一设备共用的相同像素与跨设备共用的发光像素由模型引用同一资源。近似检测比较灰度梯度及四个旋转角度，阈值 0.84，仅供审阅。14 组跨设备近似均为统一端口、导管截面或与矩阵直接配合的接口。尺寸、资源引用、遮罩 UV 和 3,672 个连接与 UV 用例作为硬检查，包含三类介质的 729 种六向组合、六向旋转、非同类端帽以及矩阵的三种铺设尺寸。[逐项报告](validation.json) · [ZIP 文件清单](changed-files.md)

## 复现

在仓库根目录执行。审阅脚本使用 Pillow 和 NumPy，资源编译与硬检查使用 Python 标准库。

```powershell
python -B tools/chaos/compile.py --preset orbital --runtime build/chaos-orbital/binary --output build/chaos-orbital --litematic --builder-litematic
python -B tools/chaos/orbital_assets.py build/chaos-orbital/assets/assets/gt_shanhai --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip
python -B tools/chaos/verify.py build/chaos-orbital --orbital --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip
python -B tools/chaos/orbital_material_review.py --before build/chaos-material-review/before.zip --after build/chaos-orbital/chaos-orbital-builder-assets.zip --forge-assets build/chaos-orbital/assets/assets/gt_shanhai --output technical-docs/universe-united/chaos-computation/orbital/material-review
```

本轮源文件包括 `tools/chaos/orbital_materials.py`、`tools/chaos/orbital_assets.py`、`tools/chaos/orbital_material_layout.py`、`tools/chaos/orbital_asset_checks.py`、`tools/chaos/orbital_material_review.py`、`tools/chaos/compile.py`、`tools/chaos/verify.py`、`chaos-structure.gradle`、`ChaosDeviceBlock.java`、`OrbitalMaterialModels.java` 与两份 `src/test/kubejs/chaos_material_*.js` 截图夹具。

## 待验收

本轮的 Builder 显示问题已在后续版本经资源包管理器复验。[Builder 实测](state/README.md)
