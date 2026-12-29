# GTSH 开发交付

## 从入口复现

记录任务入口、预期与实际结果，以及受影响的模组和加载器。界面改动先记录原版提交或已有 JAR 的 SHA-256，并保存基线截图。实机对照沿用同一存档副本、入口、语言、GUI Scale 和窗口尺寸。多人或多任务并行时分开工作树、Gradle 项目缓存、构建输出和游戏实例。当前主工作树中的构建入口可增量使用。

## 本地构建和部署

从 GTSH 5.0.Alpha.1 起，Forge 的 `releaseJar` 在主包旁单独输出 `kotlinforforge-4.12.0-all.jar`。两种 CI 制品均附带此文件，整合包候选将它放入必加模组目录并按构建清单核对 SHA-256。客户端与专用服务端都需要 Kotlin for Forge `[4.12,5)`。部署脚本只替换主包，首次升级请先将独立前置放入各自的 `mods`，避免重复安装。GTLAdditions 3.6.2Custom 自带的 4.11.0 低于下限。

安装器会先确认主模组更新，随后按冲突 JAR 分别显示现有版本和安装包版本。升级 4.0 底包时，可选择更新 GTSH、保留已有的独立 KFF 4.13.0，并单独决定其他依赖。保留会跳过整个来源 JAR。若多个选择要求同时保留和替换同一个文件，安装器在写入前停止。未选择更新主模组时一并取消脚本更新。重复 ID 仍需选择保留文件，最终依赖检查以实际选择为准。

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

### GTL 增强版 4.0 专项回归

在具备上述 Forge 构建依赖的隔离检出中执行以下命令。`$mods` 指向原版 4.0 的模组目录，`$mainlineMods` 指向新版主线目录，`$starMods` 指向星空版目录。三个专项可以分别运行。常规 `fullTest` 继续覆盖项目的编译依赖。

| 任务 | GTLCore | 内嵌 CGSE | GTLAdditions | GTL-Enhancedcore |
| --- | --- | --- | --- | --- |
| `testGtl40` | 1.2.3.4 | 0.5.0 | 3.6.10Custom-fix3 | 6.9.5，提供时检查 |
| `testGtl40Mainline` | 1.2.3.4-fix1 | 0.5.3 | 3.6.12Custom | 7.5.2，提供时检查 |
| `testGtl40Star` | 1.2.3.4-fix1 | 0.5.3 | 3.6.12Custom_SubSpace | 7.5.2，必需 |

```powershell
.\gradlew.bat --offline -PgtStructureBackend=FULL_NATIVE "-Pgtl40Mods=$mods" testGtl40
.\gradlew.bat --offline -PgtStructureBackend=FULL_NATIVE "-Pgtl40MainlineMods=$mainlineMods" testGtl40Mainline
.\gradlew.bat --offline -PgtStructureBackend=FULL_NATIVE "-Pgtl40StarMods=$starMods" testGtl40Star
python -B -m unittest discover -s .github -p "test_installer.py"
python -B -m unittest discover -s .github -p "test_forge_candidate.py"
```

专项按 SHA-256 验证原件和 Core 中的 CGSE，使用各自的隔离副本并断言类来源。增强核心只读取结构字节码。检查范围包括图合成下单、虚拟供应的实料消费、带侧向地址的快捷上传、并行上限、转化机扣料与交付、亚空间卫星工厂和联合工厂仓位。缺少必需原件或摘要不符会失败。

安装器测试通过 PowerShell 在临时目录运行随包函数，无 PowerShell 的环境会跳过此组。候选包测试使用合成日志。以上检查均不启动游戏。客户端和服务端应使用相同的任务模组组合，尤其是同时安装旧 ME 检测器和新版中继器的实例。

### 样板总成跨进程回归

仅在**专用的一次性本机测试服**中使用 [样板重启脚本](../src/test/kubejs/stellar_pattern_reload_acceptance.js)。脚本会注册测试配方和修改规则、强加载区块、搭建内爆压缩机并投料。请使用全新超平坦世界，勿放进整合包或已有玩家存档。两次启动使用相同的依赖和脚本，记录实际加载的 Core、Add、山海版本与 JAR 摘要。

1. 将脚本放入测试服的 `kubejs/server_scripts/`，在 `kubejs/config/gtsh_pattern_reload.json` 写入 `{"phase":"seed","buffer":"add","delayed":true,"idle":true}`。首次启动应产出一份蓝冰并清空输入。出现 `SEEDED` 后执行 `save-all flush` 和 `stop`，等待 JVM 退出。
2. 保留这份关服存档，在副本中将配置的 `phase` 改为 `verify`，启动待验 JAR。脚本在第 180 tick 检查远端区块尚未加载，再加载并通过在线 AE2 供应器的 `pushPattern` 下单。核对 `EMPTY`、`ACCEPTED`、`RESTORED`、`CONSUMED`、`FRESH`、`DELIVERED`、`SETTLED` 和 `PASS`。两单各消耗 2 个雪球、产出 1 份蓝冰，累计 3 份，编程电路保持 17。保存关服并核对退出状态。此检查不覆盖客户端点击或合成 CPU 自动选路。
3. 每种变体重新准备独立基准。将 `buffer` 改为 `core` 或 `stellar` 分别检查扩展、星律总成。用 `"idle":false` 保存一笔已投料的暂停订单，重启后验证余料再启用主机。此模式可加 `"live":true` 连续刷新两次配方缓存，检查主机复用同一个 ME 处理器，暂停状态和实物保持不变。设置 `"delayed":false` 可覆盖出生区块。
   星律代理使用 `{"phase":"seed","buffer":"stellar","proxy":true,"delayed":true,"live":true}`。只在首次搭建时绑定。重启时仍只修改 `phase`，检查 `PROXY`、`RELOAD1`、`RELOAD2` 和最终交付。
4. 若旧包在远端区块接受原料后出现 `PROBE` 且电路为 `-1`，保存关服。对这个已启用且仍强加载的卡单副本，可用 `{"phase":"verify","buffer":"add","recover":true}` 启动修复包。检查 `AUTOMATIC` 和后续交付，不切换开关、不重插样板。其他总成须匹配原存档的 `buffer`。

## Forge 整合包发布候选

以实际完整包的目录为暂存区，在同一个暂存区放入本仓库的安装器、同版 KubeJS、配置和资源包，以及同一次 Forge 构建的 GTSH、SHBUI、SHCLIB 运行 JAR 与配套 `shanhai_dev.jar`。`--pack-base` 填写实际 GTL 底包的版本或可追溯标识。下面的入口需要 Python 3.11 以上。

```powershell
python -B .github/forge_candidate.py prepare $stage --build-manifest $ciManifest --pack-base $gtlBase
# 在两个隔离实例中安装并完成下述联机验证后，再按实际结果记录。
python -B .github/forge_candidate.py record $stage --side client --instance $client --log "$client/logs/debug.log" --result passed --scenario '客户端进入专服并收到本次验收标记'
python -B .github/forge_candidate.py record $stage --side dedicated-server --instance $server --log "$server/logs/debug.log" --result passed --scenario '专服与客户端握手成功并广播验收标记'
python -B .github/forge_candidate.py pack $stage $candidateZip
```

1. `prepare` 锁定源提交、GTSH 版本、协议及整包文件摘要，并输出该候选独有的 `say GTSH-CHECK-…` 命令。用同一候选安装到不同目录的隔离客户端与独立专服。发布验收要求必装 JAR（含构建清单指定的 KFF）及 KubeJS 逐文件匹配。玩家选择保留其他兼容版本的测试应单独记录。
2. 两端保留 Forge 完整调试日志，客户端加入该专服后在隔离专服控制台执行上述命令，确认两端均记录该标记。每份日志只包含一次启动。单机内置服、普通文本、旧版本和拒绝握手的日志均不能通过。
3. `record` 按真实结果填写 `passed` 或 `failed`。通过记录需匹配实例中的实际加载路径、版本、正确方向的 GTSH 通道协议、连接完成事件及随后出现的共同标记。失败时可传入非空诊断日志，工具会生成新标记，两端均须重新验证。不要把账号、路径或地址写入场景说明。
4. `pack` 重读两份日志并核对候选、摘要及独立运行记录。ZIP 包含清单与验收摘要，实例路径以摘要表示，原始日志留在本地暂存区。文件或候选变化后需重新冻结和验收。日志核验用于防止误用证据，不能鉴别人工伪造的日志。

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
