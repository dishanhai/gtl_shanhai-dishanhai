# 基础 GT 币：Forge 1.20.1 注册交接

只迁移铜、白铜、银、金、铂、锇、硅岩、中子八种基础币。保留 `dishanhai:<材料>_coin`、原名称、64 堆叠、原纹理路径和每币三行 Tooltip。不改商店汇率、钱包、配方和存档数据。更高阶币仍归原脚本管理。

| 组件组合 | 八种币的注册者 |
| --- | --- |
| 新 GTSH，无旧注册脚本 | Java |
| 新 GTSH，原版整合包脚本 | KubeJS，Java 按 ID 退让 |
| 新 GTSH，已交接的脚本 | Java |
| 旧 GTSH，已交接的脚本 | KubeJS |
| 自定义脚本只注册部分币 | 脚本保留这些 ID，Java 补齐其余 |

KubeJS 2001.6.5-build.26 的 `KubeJS` 构造阶段已经通过 `RegistryInfo.fireRegistryEvent()` 收集脚本 Builder，Forge 随后才发出 `RegisterEvent`。检查 `RegistryInfo.ITEM.objects` 避免依赖监听器顺序；同时尊重实际 Forge 注册表中已有的 ID。KubeJS 不在场时不加载桥接类。原生币有 KubeJS 时进入原标签页，无 KubeJS 时进入山海标签页。

### 整合包制作

先从**原脚本**生成一个独立副本：

```
python src/test/fixtures/pack-gt-coins/migrate_pack_gt_coins.py "原位置/山海的物品注册.js" "输出目录/山海的物品注册.js"
```

将输出用于**新整合包**的 `kubejs/startup_scripts/山海的物品注册.js`，旧版备份放在 `startup_scripts` 以外。该工具不覆盖源文件或已有输出；检测出自定义币定义时中止，不会删除改动。切换脚本或模组后，客户端与服务端均需完全重启，不是 `/reload`。脚本中的旧定义仅在旧 JAR 上启用，支持回退。为兼容回退，保留旧包资源；材质文件在旧包与新 JAR 中同时存在时不会将两份文件节省的空间重复计入。

### 验证

`PackGtCoinsTest` 检查脚本声明八种币的全部 256 种组合，以及模型、纹理与翻译关联。整合包交接工具只接受已核对的八种币原始定义。改版整合包发布前应在服务端及客户端分别验证物品注册、旧存档背包、创造栏、Tooltip 和商店交易。
