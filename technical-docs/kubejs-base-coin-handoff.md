# KubeJS 物品迁移 · Forge 1.20.1

14 项已迁入 Java：铜、白铜、银、金、铂、锇、硅岩、中子 8 种 GT 币，以及引力波介质、发生天线、振动弦、人造中子星、强相互作用水滴、引力扭曲透镜。

保留 `dishanhai:*` 物品 ID、原名称、稀有度、堆叠上限、Tooltip、模型、贴图和动画配置。不改配方、标签、商店或存档。高阶币和依赖脚本行为的物品保留在 KubeJS。

| 模组与脚本 | 物品注册来源 |
| --- | --- |
| 新 GTSH + 新版脚本，或不装原注册脚本 | Java |
| 新 GTSH + 原版脚本 | KubeJS 注册原脚本已有的 ID，Java 补齐剩余项 |
| 旧 GTSH | 使用原版脚本 |

KubeJS 在 Forge 注册事件前已收集脚本的物品声明，Java 会避让能实际注册的旧声明。原生物品在有 KubeJS 标签页时仍归该标签页，否则归山海标签页。

## 怎么换

压缩包内的 `kubejs/startup_scripts/山海的物品注册.js` 已从对应的原始脚本中实际删除 14 项定义和旧 Tooltip 行，不包含保留兜底定义。它须与新 GTSH JAR 配套。将该脚本放入**新版整合包**，替换同名文件；不要将旧副本一起放在 `startup_scripts` 内。两端均需完全重启，不能只 `/reload`。换回旧 JAR 时，同步恢复原脚本。

也可从同一版原脚本生成新的副本：

```
python src/test/fixtures/pack-gt-coins/migrate_pack_items.py "原目录/山海的物品注册.js" "新版/kubejs/startup_scripts/山海的物品注册.js"
```

脚本验证三个删除区段；发现定制内容会停止，不覆盖现有文件。

## 验证

`PackMigratedItemsTest` 覆盖全部 16,384 种新旧注册组合，以及名称、模型、材质、稀有度、堆叠和动画配置。真实 Forge 注册探针见 `src/test/fixtures/pack-gt-coins/registry_probe.js`，仅在隔离测试包使用，不随整合包发布。
