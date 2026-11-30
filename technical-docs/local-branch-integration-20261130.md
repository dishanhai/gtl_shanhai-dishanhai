# 2026-11-30 本地分支合并

本次以本地 `master` 为交付分支。先快进至 `origin/master` 的 `f212626f`，再纳入 `fix/star-lifter-review` 的 `1c671fa2` 和 `codex/starlifter-material-evolution` 的 `c38a1af6`。后者在 PR #75 合并之后还有 13 个提交，包含摘星者演化、指南编译、知识网络、GTBSS 和 NeoForge 1.21.1 指南阅读器。

## 冲突处理

- `StellarEvolutionRuntime.java`、`StellarEvolutionSavedData.java` 和 `StellarPortJournal.java` 共用每个传输刻的账本事务。催化电路在推进前重新检查。仓室、无线账户和玩家的变更均保存到恢复记录，写入对应存档后清除记录。旧版数字恒星类型按已有映射迁移至稳定 ID。
- `StellarHudReadout.java` 合入精确余量显示，并保留大整数计算，避免长整型溢出和浮点进位。
- `StellarResearchWorkspace.kt` 沿用现有启动、跳过、焦点和退出流程，在对应事件接入审查分支的音效。`zh_tw.json` 保留知识网络文案并新增科研音效字幕。

## 分支清理依据

- 以下 13 条分支的提交已经可由 `master` 到达。`codex/eaep-recipe-type-search`、`codex/guixu-kerr-spatial-stability`、`codex/guixu-white-hole`、`codex/pattern-generator-warm-orbit`、`codex/sda-merger`、`codex/shop-catalog-performance`、`codex/standard-issue-forms`、`codex/stellar-pattern-tooltip-recipe-id`、`codex/stellar-pattern-warning`、`feat/guixu-penrose-containment`、`feat/shop-button-feedback`、`feat/shop-picker-editor-redesign`、`fix/ci-align-library-builds`。
- 本地旧 `Integrate` 已包含在 `origin/Integrate`。`Claude` 的详情滚动条修复已由主线同坐标的实现覆盖。
- Issue #70 的 GTLAdditions 3.6.2 路径已通过主线实际 JAR 链接检查。新旧版本的双路径实现仍可在 `C:/jtmp/gtsh-issue70/work` 的分离提交 `5faa84c8` 取回。
- `codex/fix-gtladd-pattern-compat` 的工作树含 15 个未提交路径，保留分支及工作树以供继续处理。

## 验证

- Forge 1.20.1 的 Gradle check 通过。JVM 测试共 2913 项，2912 项通过，1 项跳过。摘星者 Rust 测试 8 项通过，GTBSS 校验 5 个结构。
- NeoForge 1.21.1 的 Gradle check 通过，包含 Java、Kotlin 编译和 JAR 打包。该模块没有注册测试用例。
- GTBSS 的 cargo test --offline --locked --features jni 通过 7 项测试。三种语言均包含 17 条科研音效字幕，并核对了声音资源。
- Forge 首轮检查发现科研观察流程过早读客户端配置、两项测试沿用旧挂载与星环规则，以及临时工作树缺少相邻 UI 源码。将音效启动移至客户端采样，按 II 级星环和区块存储挂载更新测试，并补齐相邻源码路径后全量通过。
- Forge 与 NeoForge 游戏内验收见本地 TODO.md。
