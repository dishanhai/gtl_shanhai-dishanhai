# 混沌演算材质连接纹路

甲板的导槽、陶瓷的膨胀槽、装甲的搭接纹和壳架的槽梁在 16 × 16 UV 上闭合拼接。装甲与壳架共用两像素高的侧向搭扣，装甲上下边另有同位锁片。矩阵沿现有的内部、边缘、角落、顶部、底部和维护变体连续铺设。[结构拼接图](structural-links.png) · [矩阵 3 × 3](matrix-3x3.png) · [8 × 8](matrix-8x8.png) · [16 × 16](matrix-16x16.png)

数据、真空能和物质导管各自使用原介质色的两像素线路，走到枢纽、转角、分支和设备法兰。枢纽的闭合外壁根据实际相邻支路绘制跨接线，中心汇合点按需要出现。开放面保留物理通道，孤立端帽保持闭合。法兰仍依照中心端口的原有 UV 和兼容范围工作。[Builder 接线前后对照](ducts-before-after.png) · [俯视](builder-links-top.png) · [仰视](builder-links-underside.png) · [完整巨构](builder-orbital.png)

Forge 的 `OrbitalMaterialModels` 和 Builder multipart 使用同一个六面连接约定。生成工具只在适用的封闭面增加跨接线，贴面的短折边把外侧导轨接到中心外壳。动画进入支路时，公共缝线的 RGBA 像素保持固定。数据总线、真空能导管、物质导管与设备的测试包含六个方向以及不同设备朝向。[数据总线](connections-data_bus.png) · [真空能导管](connections-vacuum_duct.png) · [物质导管](connections-matter_duct.png)

## 验证

3,672 项连接和 UV 检查、13,194 项跨接走线检查、4 个 Orbital 单测均通过。检查包含三种介质各 729 种六向组合、跨接肩部与折边坐标、动画全帧的缝线像素、四种结构材质的重复铺设及装甲与壳架的混铺边缘。335 个模型、168 张基础纹理和 57 张发光遮罩，完整精灵完全重复为 0 组。17 组近似项为三种介质和矩阵共用的接口轮廓。Forge 发布 JAR 与 746 项生成资源逐字节一致。[自动验证、资源清单及哈希](validation.json)

Builder 重载新版 ZIP 后，用配套 Litematic 加载 149,762 格全结构，并从俯视、等轴测和下方采样 118 格结构与管路样件。[Builder 验证](builder-links.json)

Forge 47.4.16 实机复验了休眠、演算和停机。控制器、蓝图上的交换器和矩阵随站点切换，独立交换器始终使用静态帧。探针读取到三通的跨接发光四边形为 31 个，封闭的独立端帽为 0 个。[Forge 渲染状态](forge-state.png) · [实机模型取样记录](forge-links.json)

着色与纹理由 `tools/chaos/orbital_materials.py` 管理。部件模型和 UV 由 `orbital_assets.py` 生成，`orbital_material_layout.py` 选择接线部件，`orbital_asset_checks.py` 与 `verify.py` 核对模型、导管连接和 Builder 实际 blockstate 条件。[上一轮的运行联动与静态覆盖说明](../state/README.md)
