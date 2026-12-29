# 恒星铸造厂夸特模型还原

## 目标

将 GTSH 恒星铸造厂的可见总成还原为《Star Wars: Dawn of the Kuat》的
`starforge` 模型，保留现有 GT 多方块结构、控制器位置、配方逻辑和端口接口。
附图对应模型的特征是恒星位于中心，长舱沿极向环列在恒星周围。

## 原始来源

- Steam 工坊 ID：`2461014769`
- 本地来源：`D:/steam/steamapps/workshop/content/281990/2461014769`
- 模型：`gfx/models/planets/starforge/starforge.mesh`
- 材质：`SE_Starforge_Diff.dds`、`SE_Starforge_Norm.dds`、`SE_Starforge_Spec.dds`
- 模型 SHA-256：`2572a03f2ff8e5e52ad9f78f532bb4c96beaf67292bafda5e13da0af7ee4b2ef`

导入脚本为 `tools/stellar_foundry/import_starforge.py`。脚本保留原始三角形拓扑和 UV，
转换 Clausewitz 的 Z 轴手性，并将三张 DDS 转为 Forge 可加载的 PNG。导出的 OBJ 有
15,017 个三角形，Minecraft 坐标包围盒为 `[-23.1269,-77.3849,-25.3842]` 到
`[23.1269,53.7905,14.6727]`。

## 实现

- `StellarFoundryMesh` 直接加载导出的 `starforge.obj`，不再绘制旧的工作台、压头和转子
  组合。原模型包含完整的极向舱列和中心捕获腔。
- `StellarFoundryRenderer` 使用专用 `foundry_starforge` 着色器，直接采样原始漫反射、
  法线和高光图，恒星电晕仍由 GTSH 的现有 corona pass 提供。
- 结构 JSON 的 `radius` 保持原值 `34`，它描述多方块遮罩和清空范围，不能用模型照片球半径
  替换。渲染器单独使用 `STAR_RADIUS=15`，避免改变已有结构摆放和存档兼容性。
- 渲染包围盒扩大到 82 格，以覆盖原模型约 131 格的极向高度。

## 已完成检查

- 导入脚本可运行，并验证四个源文件的 SHA-256。
- JSON 资源可解析。
- OBJ 资源验证为 45,051 个展开顶点、45,051 个 UV、15,017 个面，UV 均为有限值。
- 漫反射、法线、高光 PNG 均为 1024×1024 RGBA。

## 尚未完成

尚未在实际 Forge 客户端中完成资源重载后的屏幕截图验收，也尚未验证带 OptiFine/Oculus
着色器时的观感。构建检查和客户端验收需要在当前实例可用时继续执行。
