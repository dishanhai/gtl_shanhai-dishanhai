# 摘星者 · 恒星等离子体谱析

## 配方和运行阶段

Forge 1.20.1，山海 5.0.Alpha.8。配方类型为 `gtceu:stellar_plasma_spectroscopy`。保留 `gt_shanhai:stellar_deconstruction/plasma/heavy_quark_degenerate_matter` 作为唯一配方 ID。普通恒星采集仍可单独选择。

天然恒星从运行阶段 T4 开放谱析。每批需要 16 个 `kubejs:quantum_chromodynamic_charge`、640 B 时空和下表所列的原始恒星物质等离子体。取消蒸馏水和 1 号电路。各组产量独立，达到下一档后仍产出先前各组的全部产物。

| 运行阶段 | 原始恒星物质等离子体 | 本档新增 | 每种新增产量 | 合计种数 | 耗时 | EU/t |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| T4–T7 | 160 B | 7 | 819.2 B | 7 | 8 秒 | 503316480 |
| T8–T12 | 160 B | 13 | 409.6 B | 20 | 12 秒 | 1006632960 |
| T13 | 320 B | 7 | 204.8 B | 27 | 16 秒 | 2013265920 |
| Ω | 640 B | 8 | 102.4 B | 35 | 24 秒 | 4026531840 |

Ω 档先满足 640 B 原始恒星物质等离子体的输入要求，产物中另含 102.4 B 同种流体。重夸克简并物质等离子体也在 Ω 档，每批产出 102.4 B。

## 实现与兼容

- `StellarPlasmaSpectrum` 与 `StellarEvolutionRuntime` 从完整配方生成各运行档的用量、耗时、功率和产物，保持原有天然恒星、单并行和无研究点规则。`StellarEvolutionConfig` 保留对统一配方设置更高门槛的能力。
- `StellarEvolutionSavedData` 将旧选项和待切换选项归到保留的 ID。旧单产物谱析的未完成进度在迁移时归零一次，避免用旧进度领取整批产物。保留库存、能量、上次回执和普通采集进度。请同步更新客户端和服务端，终端批次数据使用协议 49。
- `DShanhaiRecipeTypes`、`ShanhaiJEIPlugin`、`EngineeringRecipeTheme` 和 `stellar_plasma_spectroscopy.rtui` 接入摘星者图标与星空主题。`AdaptiveRecipeUI` 按 Ω 档展示全部可搜索槽位，另列各档用量、耗时和种数。`StellarJadeProvider` 按运行阶段显示。`StellarWorkbench` 中可逐项查看产物，切换时选择整条谱析配方。
- 简中、繁中、英文补全 JEI 标题键 `gtceu.stellar_plasma_spectroscopy`。原画面显示截断的键名，简中现为「恒星等离子体谱析」。原单独选产物的提示改为「每批同时产出已开放的全部产物」。未新增世界观设定。

## 验收记录

基线为 master `9bbbc1fbb2681ac4b45c4798213ee4026deb7210` 加工作区已有改动。用户提供的简中 JEI 画面从重夸克简并物质等离子体进入第 7/12 页，显示禁用图标、原始标题键和灰色通用卡片。按 18 单位槽位宽 72 像素推测 GUI Scale 为 4，原实例与 JAR 未核实。第二张画面为摘星者恒星采集的星空界面。原图校验值和本地基线 JAR 信息见工作区 `build/plasma18/baseline.txt`。

`FULL_NATIVE fullTest` 通过。JUnit 4433 项通过、6 项跳过，涵盖谱析、旧存档、主题和布局的 6 个测试类共 29 项全部通过。另有 66 项 Python 测试通过，文本检查覆盖 12201 个语言键，零错误。将打包结果与 35 份原始配方逐项比对，全部产物及数量一致。

`BUILD_NATIVE releaseJar verifyModJar` 通过。隔离 Forge 47.4.16 客户端实际加载的 5.0.Alpha.8 主包 SHA-256 为 `3c7db76f3d506a269e1a9e445f4429c47f8ac8c0f1350b3a6825c369e345630b`。测试实例关闭了无关的多方块结构预览，未修改正式实例。简中 1920×1200、GUI Scale 2、3、4 均显示 1/1 页，3 个输入和 35 个输出全部可命中。Scale 3 点击全屏、悬停重夸克简并物质、关闭返回及悬停原料均通过。首轮客户端检查完成并正常退出，服务端脚本因变量名冲突未执行结算。截图在工作区 `build/plasma18/jei/after1/screenshots/`。

第二轮通过独立测试模组，从集成服务端读取已注册的配方，并以临时库存执行 `StellarBatchLedger.execute`。T3 未开放，T4、T7、T8、T12、T13、Ω、再回 T4 的流体用量、爆弹数量、时长、耗电和产物均通过检查。每档仅放入 15 个爆弹时不扣料、不耗电、无产出。客户端 8 张截图及三档缩放的槽位检查再次通过，退出码 0。结果见工作区 `build/plasma18/jei/after2/capture.json`，测试模组未打入发布包。

实测环境中 `gtceu:raw_star_matter_plasma` 的流体标题显示为「原始恒星混合物等离子体」，阶段说明采用「原始恒星物质等离子体」，指向同一注册项。

待验收项目包括英文与繁中长文本，终端和 Jade 的现场切换、多人同步、实际端口扣料及回流。
