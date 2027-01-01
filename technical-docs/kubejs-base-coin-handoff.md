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

## 2026-12-28 材质替换与归属

按自选编号替换本体 `G01–G46`、`P01–P08` 和 KJS 的 `K01–K31`、`K36–K37`、`K42–K73`。简易黑洞提取模块使用自己的模型贴图和动画。山海私货 KJS 主文件目录接收 66 张附属候选 PNG。替换前的贴图和动画配置可在[材质替换前的备份](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/assets/%E5%A4%87%E4%BB%BD/%E6%9D%90%E8%B4%A8%E6%9B%BF%E6%8D%A2-01a2bb14)中按原路径查阅。仓库快照保存了 170 张 PNG 和 151 份动画配置，共 321 份文件。

`K32–K35`、`K39–K41` 接收原 GTSH 版像素，分别为人造中子星、引力波发生天线、引力波介质、引力波振动弦、太虚晶核、太虚尘埃和太虚液滴。这 7 张 PNG 和 4 份 `.png.mcmeta` 仅由 KJS 资源目录提供，保留原物品 ID、模型和 `dishanhai_item:item/` 资源键。运行时缺少配套 KJS 资源会显示缺失纹理。迁移前的 GTSH 和 KJS 资源均在备份中可追溯。

当时的源码和发行包验收逐文件核对了本地 322 份原件备份、91 张 JAR 内 PNG 的完整 RGBA，以及 KJS 的 73 张 PNG 和 70 份动画配置。Forge 1.20.1 的 `releaseJar`、`verifyModJar`、`verifyEasterEggPackaging` 和 `fullTest` 通过。JVM 5,641 项通过，30 项跳过。

隔离 Forge 客户端加载了该候选 JAR。资源管理器回读的 143 份 KJS 文件与交付字节一致，7 张迁移图均来自 `KubeJS Resource Pack [assets]`。主菜单探针尝试读取烘焙模型时还未取得模型对象。背包、JEI、手持及机器待机和运行状态的 2×、4× 画面仍需复验。
