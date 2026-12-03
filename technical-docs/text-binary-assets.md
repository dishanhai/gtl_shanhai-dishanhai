# GTSH 内置文字资源二进制

Forge 1.20.1 构建执行 `compileGtsTextAssets`。内置三套语言 JSON、`assets/gt_shanhai/{guide,guides}/` 下的 Markdown 和文化目录 JSON 在源码中维护。BIN 版使用 `assets/gt_shanhai/text_binary/` 下的 `lang.bin`、`markdown.bin` 和 `catalog.bin`。

- `GTL1` 共享翻译键，分别存各语言对应的字符串；缺失项保持缺失，由原版语言系统处理回退。
- `GTM1` 按原资源路径索引 Markdown，保留完整 UTF-8 字节，包括 front matter、链接、空白及换行。它是兼容 GuideME 与 UGE 的二进制资源归档，不是 UGB AST。
- `GTC1` 按原资源路径索引文化目录。构建时校验 JSON 根并执行逐字节往返，运行时复用文化目录的版本和规则校验。更高优先级的资源包可直接覆盖 `assets/gt_shanhai/culture/catalog.json`，随后通过资源重载更新目录。
- 内置包以原资源 ID 在内存中提供资源，不向磁盘解包；外部普通语言 JSON、Markdown、KubeJS 资源仍按原版优先级覆盖。数据包、着色器、模型、材质和 SVG 不受影响。
- 构建时解码比较每条翻译值和每份 Markdown 原字节；`TextAssetPackTest` 验证原生语言和资源管理器能读到内置数据，并检查更高优先级资源覆盖。

## 原始资源对照构建

`originalResourcesJar`（`assemble` 和 `build` 也会执行）额外生成 `gt_shanhai-<版本>-original-resources.jar`。该包复用标准发布版的重映射代码，保留原始结构 JSON、MB、语言 JSON、Markdown、文化目录和原配方 JSON。两个 JAR 是替代品，同一个实例只安装其中一个。
