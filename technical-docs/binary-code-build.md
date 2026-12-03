# 代码 BIN 构建（Forge 1.20.1）

- `gradle binaryCodeBuild`：在 `build/distributions/` 生成 `*-binary-code.zip`。从重映射后的原资源版取出项目的 JVM 字节码，以确定性 TAR 二进制容器存为 `gtsh-code-v1.bin`；包外层压缩。资源路径与内容保持原样，包括材质、音频、语言、配方、Mixin 配置和内嵌依赖。Rust 原生产物或 WASM 已经是二进制，仍沿用原本的加载路径。
- `gradle restoreBinaryCodeJar`：将 BIN 中的字节码放回标准 `.class` 路径，在 `build/libs/` 产出 `*-binary-code-restored.jar`。也可用 `-PbinaryCodeArchive=<ZIP路径>` 还原已有的分发包，无需重新编译模组。
- `gradle verifyBinaryCodeBuild`：对照原资源版验证资源逐项不变，并比较还原前后所有文件的 SHA-256。验证命令使用本地构建产物，不带 `-PbinaryCodeArchive`。

分发 ZIP 不直接装入 `mods/`。Forge、JVM 和 Mixin 仍通过标准 JAR 加载代码，不需要额外的运行时加载器。默认 `build` 和现有发布包不变；同一实例只安装一个 GTSH 主模组 JAR。
