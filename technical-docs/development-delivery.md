# GTSH 开发交付

## 从入口复现

记录任务入口、预期与实际结果，以及受影响的模组和加载器。界面改动先记录原版提交或已有 JAR 的 SHA-256，并保存基线截图。实机对照沿用同一存档副本、入口、语言、GUI Scale 和窗口尺寸。多人或多任务并行时分开工作树、Gradle 项目缓存、构建输出和游戏实例。当前主工作树中的构建入口可增量使用。

## 本地构建和部署

从 GTSH 5.0.Alpha.1 起，Forge 的 `releaseJar` 在主包旁单独输出 `kotlinforforge-4.12.0-all.jar`。两种 CI 制品均附带此文件，整合包候选将它放入必加模组目录并按构建清单核对 SHA-256。客户端与专用服务端都需要 Kotlin for Forge `[4.12,5)`。部署脚本只替换主包，首次升级请先将独立前置放入各自的 `mods`，避免重复安装。GTLAdditions 3.6.2Custom 自带的 4.11.0 低于下限。

主 Forge 工程只使用根目录的 `build.gradle` 与 `settings.gradle`。资源编译、发布打包和回归测试在构建脚本中按职责分段；NeoForge 指南继续使用自己的 Gradle 工程。

在 Windows 上设置 `JAVA_HOME` 为 JDK 21。新检出可运行 `.\gradlew.bat --version`，Wrapper 会下载并校验 Gradle 8.8。Forge 还需要 Rust 工具链和 `rustup target add wasm32-unknown-unknown`。默认构建运行 `check` 和 Forge JAR 校验。需要使用已有离线 Gradle 安装时，可以通过 `-GradleCommand` 指定。

Forge 的可复现输入是已选定的 SHBUI Forge dev JAR 与 SHCLIB Forge 运行 JAR。共享库从源码准备时，在相邻目录检出对应的两个提交，再在 Git Bash 运行 `bash .github/build-forge.sh --dependencies-only`。此入口与 CI 复用同一套 Wrapper、依赖准备及产物选择，打印 SHBUI 开发包、运行包和 SHCLIB 运行包路径。使用无旧构建产物的共享库工作树，避免 1 个角色对应多个 JAR。NeoForge 指南使用明确选择的 NeoForge 1.21.1 SHBUI JAR。请将准备好的产物路径传给对应入口。

```powershell
.\build-local.ps1 -Target Forge -UiJar $forgeUiDevJar -CommonJar $forgeCommonJar
.\build-local.ps1 -Target NeoForge -UiJar $neoForgeUiJar
```

`build_mod.bat` 调用相同构建入口。`簡易構建.bat` 和 `-CompileOnly` 跳过回归。两种 Forge 产物分别在 `build/local/compile-only/libs` 和 `build/local/regression-passed/libs`。NeoForge 指南的默认构建产物位于 `neoforge-1.21.1/build/local/build-verified/libs`，快速构建位于该模块的 `build/local/compile-only/libs`。脚本在 JAR 旁生成 `<JAR>.build-manifest.txt`，记录加载器、检查状态和 JAR SHA-256。

从资源管理器双击 `簡易構建.bat` 或 `gradlew.bat` 时，窗口会显示退出码并等待按键。直接双击 `gradlew.bat` 会显示 Gradle 帮助。命令行及构建脚本可照常传入任务和参数，并直接读取退出码。交互窗口用绿色显示成功、红色显示失败、青色标记测试阶段，普通提示沿用终端颜色。重定向日志保留文字状态。

部署单独选择版本化 Forge JAR 与已经存在的实例 `mods` 目录。默认要求清单的回归状态为 `regression-passed`，并核对清单中的 JAR 名称、加载器及 SHA-256。CI 下载件用 `-Manifest` 指向同一制品的 `build-manifest.txt`。隔离测试实例可显式传 `-TestInstance` 安装快速构建，旧 JAR 还需传入已知的 `-Sha256`。先以 `-WhatIf` 校验目标，关闭实例后执行复制。脚本在目标目录暂存并校验内容，然后替换现有文件并保留 `.bak`。实例已有版本化安装名时，用 `-InstalledName` 指定。发现同目录其他 GTSH JAR 时停止。

```powershell
.\build_mod_deploy.bat -Jar $forgeJar -ModsDirectory $mods -WhatIf
.\build_mod_deploy.bat -Jar $forgeJar -ModsDirectory $mods
```

## CI 与复跑


### Full automated regression

Run the same entry used by the Forge push, pull request and manual workflows:

```powershell
.\gradlew.bat -PgtStructureBackend=FULL_NATIVE fullTest --console=plain
```

`./gradlew -PgtStructureBackend=FULL_NATIVE fullTest --console=plain` on Linux.
Requires JDK 21 on `PATH`, Python 3.11+, Node.js 20+, and Rust with
`wasm32-unknown-unknown`. The Forge dependencies are the same as for build.
Install the Python test dependencies with `python -m pip install -r tools/qa/requirements.txt`
using the interpreter Gradle will run. Use `-PtestPython=...` or `-PtestNode=...`
for custom executable paths.
Gradle runs Java/Kotlin, the Star Lifter Rust suite, GTBSS Rust and JNI
verification, structure/compiler round trips, both Python regression trees,
guidance/resource validation, and the KubeJS Node harness. JVM XML and HTML
reports are under `build/test-results/test` and `build/reports/tests/test`;
other suites print their own failure details to the Gradle/Actions log.
The native probe runs only with a JNI-enabled GTBSS backend. The CI entry
selects `FULL_NATIVE` explicitly and packages the existing `BUILD_NATIVE`
distribution only after the tests pass.

GPU probes, Forge/Oculus and multiplayer acceptance, and the KubeJS scene
fixtures under `src/test/kubejs` require their own runtime and are not
reported as passing by the headless entry.


- Forge 开发 CI 优先使用仓库变量 `GTSH_FORGE_SHBUI_REF`、`GTSH_FORGE_SHCLIB_REF` 指定的两个完整提交 SHA。两项均为空时解析兼容公开发行件。手动工作流可填入同一 GTSH 修订的 `build-manifest.txt` 所记录的两个共享库提交复跑。手动选择 `public` 会直接核验公开发行件，开发提交不参与解析。
- Forge 制品通过项目回归和归档校验才上传。失败时保留 Gradle 测试报告。NeoForge 指南工作流使用显式 SHBUI 提交，独立构建并记录该加载器的制品。手动工作流需先进入默认分支。
- CI 清单里的 `client_smoke=not-run` 由实机报告补充。对外发布或部署前，核对任务要求的兼容性、运行环境和实际证据。

## Forge 整合包发布候选

以实际完整包的目录为暂存区，在同一个暂存区放入本仓库的安装器、同版 KubeJS、配置和资源包，以及同一次 Forge 构建的 GTSH、SHBUI、SHCLIB 运行 JAR 与配套 `shanhai_dev.jar`。`--pack-base` 填写实际 GTL 底包的版本或可追溯标识。下面的入口需要 Python 3.11 以上。

```powershell
python -B .github/forge_candidate.py prepare $stage --build-manifest $ciManifest --pack-base $gtlBase
python -B .github/forge_candidate.py record $stage --side client --instance $client --log $clientLog --result passed --scenario '安装、启动及进入测试世界'
python -B .github/forge_candidate.py record $stage --side dedicated-server --instance $server --log $serverLog --result passed --scenario '专服启动、客户端握手及重进世界'
python -B .github/forge_candidate.py pack $stage $candidateZip
```

先 `prepare` 锁定源提交、网络协议、完整安装文件和 SHA-256，再用这个候选分别安装到隔离客户端与专服。执行真实场景后，根据结果填 `passed` 或 `failed`，并传入对应那次运行的日志。记录时核对实例上的必装 JAR 和 KubeJS。两个通过记录须对应同一个候选才能生成 ZIP。安装包包含清单及验收摘要，原始日志留在候选暂存区。暂存内容有变化时使用新的暂存区重新生成候选和实测证据。

### 当前交付阻塞

- [ ] 将 GTSH 所需的 SHBUI Tooltip API 提交提供给 Actions，然后配置 Forge 开发提交组合并跑通一轮远端 CI。2026-12-03 核对时，SHBUI 1.0.18 来自本地工作树，公开 Forge 发行件最高为 1.0.14。SHCLIB 0.4.1 的可访问源码提交为 `44651c10dd09c87a6b48bced23da5ae94f84003e`。
- [ ] 用同一完整的 Forge 安装候选完成客户端安装与独立专服联机验证，并保留两个结果及日志。

## 实机证据

用游戏的 F2 保存原始 PNG。视觉缺陷记录“原版 / 修正后”，页码、状态、实际按键等交互单独记录。对每张候选截图从同一个实例目录读取已安装 JAR 的哈希，与构建清单核对。记录脚本输出 JSON，可放入任务的验收目录或附在对应评审中。

```powershell
.\tools\qa\Record-VisualAcceptance.ps1 -Instance $instance -Screenshot $png `
    -Loader 'Forge 1.20.1' -GuiScale 4 -Language zh_cn `
    -Scenario '生存背包 · Shift 档案 · 摘星者星环预览' -Baseline $baselineRef -Result passed
```

摘星者 Tooltip 的最小验收从生存背包打开物品档案。分别从默认状态和 Shift 工程页观察预览，在同一槽位用 PgUp、PgDn 翻页，再移动至邻槽核对按键放行。以 GUI Scale 2 和 4 截图，必要时补最窄支持窗口。滚轮、减少动效和与 JEI/EMI 的共存按改动范围执行。

已有验收记录中的待复验项随本页保留。

- [ ] 摘星者在 720 × 420 窗口的槽位遮挡和 Jade 顶部叠层。
- [ ] 含 EMI 的整合实例启动后的物品栏位交互，以及繁体中文实际资源重载。
- [ ] NeoForge 指南在真实客户端打开、悬停和资源重载。
- [ ] Tooltip 复杂过渡、其他第三方叠层和同环境长时间性能采样。

摘星者验收场景和兼容记录见 [物品工程档案](star-lifter-item-tooltip.md#兼容性实测)。

## 流程改动验证

- GitHub 工作流 YAML、Bash 和 PowerShell 语法检查通过。11 项 Python 流程与文案检查测试通过。项目文案校验记录零错误。
- Forge 的显式依赖参数通过隔离目录中的实际 Gradle 依赖检查。模拟 Gradle 回归失败时，打包脚本停止且无可上传制品目录。通过路径生成两种 JAR 的清单，并记录三个依赖 JAR 的哈希。
- 在 Windows PowerShell 验证三个批处理入口。使用现有 Forge JAR 和临时实例验证了预览、错误哈希拒绝、文件替换、回滚副本、重复安装拦截以及从截图生成证据记录。
- NeoForge 指南使用本地 SHBUI 1.0.14 在隔离目录通过 Gradle `check jar`。此轮尚未运行远程 Actions 或启动游戏客户端。

### 2026-12-03 交付流程复审修正

- 空缓存中的 Wrapper 完成 Gradle 8.8 下载与校验。三份工作流 YAML、Bash 和 PowerShell 语法通过检查。16 项 Python 流程测试与 6 项 KubeJS 盔甲测试通过，指引资源扫描报告零错误。模拟 CI 覆盖仅准备依赖、回归失败停止出包，以及两种 JAR 分别生成与实际哈希一致的清单。
- 回归首轮发现摘星者三语指南已有 `history` 锚点，编译测试依然使用旧章节表。同步精确章节断言后，定向复验通过。使用本机 SHBUI Forge 1.0.18 和 SHCLIB Forge 0.4.1 的全量 Forge 复跑共有 3,125 项 JVM 测试，3,124 项通过，1 项跳过，零失败。8 项 Rust 测试、26 个结构包及正式 JAR 完整性验证通过，JAR 清单写入网络协议 33。
- Forge 4.9.5.Alpha.4 正式 JAR 位于 `build/local/regression-passed/libs`，SHA-256 为 `b379ff5ee582d33b3f499dff7736cd6b0987f15ef9297d9603b12dcd2daf883f`。部署入口用该构建清单通过 `-WhatIf`。临时实例还验证了无清单和快速包被默认拒绝、错误哈希拒绝，以及通过回归的清单可以完成替换与回滚备份。
- NeoForge 1.21.1 指南在 `build-verified` 目录成功生成 1.0.0 JAR。该模块本轮无测试源。整合包打包自动化测试使用独立夹具。远端 CI 和完整候选的实际客户端与专服检查仍见[当前交付阻塞](#当前交付阻塞)。
