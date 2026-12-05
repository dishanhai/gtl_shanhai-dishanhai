# Forge 主模组发布资源压缩

构建任务 `packReleaseRuntimeAssets` 从 `processResources` 的产物生成发布资源，再由标准 `jar → reobfJar → releaseJar` 入口打包。开发资源目录保留原始文件，生成器和测试继续使用原路径。

- `tools/pack_runtime_assets.py` 将品牌 SVG、混沌动力布局和网格、混沌方块模型、材质及动画元数据装入带索引的 XZ 分块。Forge 客户端资源包按原始资源 ID 提供原始字节，块按需解压并缓存。创世启动标志所在的品牌目录保留独立文件。
- 文本、配方和休憩舱网格通过同一 XZ 解码入口读取，分别按原有生命周期打开。原版资源构建继续排除对应的文本及配方 BIN。
- PNG 保留文件路径、像素和元数据。启动大图采用新的无损滤波编码，其余 PNG 只在原始过滤样本重压缩可减少字节时替换 IDAT。两张无法完整展开过滤样本的七十二变源图沿用原始字节。
- 混沌施工预设及拓扑仍使用已有 `chaos/runtime.bin`，发布包前后逐字节一致。

## 正式 JAR 核对

Forge 1.20.1，GTSH 4.9.6.Alpha.1。同名本地基线 JAR 为 38,358,240 字节，试压后的正式 JAR 为 37,504,196 字节，实际减少 854,044 字节（2.23%）。

- 基线 SHA-256 `8017a6ceb6d88d33a0a8a3bc81a97c087c9f345cd13a517b1ada66eb90ccf0ae`
- 新包 SHA-256 `53cfbf19eeb4564445cf35c6f83c5fa52ba8378292bb8842714e0424604e91ca`
- 核对发布 JAR 中 765 个分块资源及 5 个独立 XZ，恢复后全部与构建输入逐字节一致。45 张 PNG 的像素和非 IDAT 数据一致。完整输出见 `build/runtime-compression/package-verification.json`。
- Gradle `test --tests "*RuntimeAssetPackTest" --tests "*ChaosRuntimeArchiveTest" --tests "*DShanhaiRecipeEnabledConditionTest" --tests "*BrandEvolutionTest" --tests "*GenesisMarkTest" releaseJar` 通过，共 18 项测试。EECC 和 JAR 完整性检查通过。

## Forge 隔离验证

隔离实例沿用相同旧存档、1440×900、GUI Scale 2、MEDIUM。仅夹具的 KubeJS 注册了 GTL-Enhancedcore 缺失的配方校验物品。候选实例额外添加一个仅修改 SVG 注释的覆盖包，用于检查资源优先级。游戏读取确认普通品牌、动力网格、方块模型及动画元数据来自内建压缩包，被覆盖的 SVG 来自外部包。

基线与最终包的等距机位截图有 99.00% 像素完全相同，RGB 平均绝对差 0.227/255。单次启动到进入同一份旧存档，基线 180.91 秒，最终包 173.37 秒。两套实例均加载了旧存档，但原夹具没有进入稳定运转序列。本轮已比较建筑与材质，运行中全部特效及施工跨版本续建沿用上一轮独立记录，在本轮需再次实机覆盖。截图及日志见 `build/runtime-compression/`。

最终包的 Forge 扫描回执为 `packaged=1386 embeddedHits=1386 invalid=0`，与基线一致。单次日志中的配方归档读取记录从 5.49 ms 变为 29.76 ms，统计包括该扫描器的归档加载与解析。
