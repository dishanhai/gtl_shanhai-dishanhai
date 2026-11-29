# 寰宇联合工程体系

寰宇联合集团（UUG）负责跨部门工程标准与档案。寰宇联合重工（UUHI）负责摘星者的制造与现场集成。玩家可从摘星者终端标题栏的档案图标进入集团、产品和运行记录页。集团页公开组织与方向。产品页显示当前控制器、玩家已接触的设备和成型装置的组成件。

## 设计规范

集团标识使用轨道包围恒星，重工标识由承载外框与两层机械装配线构成。品牌资源位于 `assets/gt_shanhai/engineering/`。横向、纵向、紧凑、反白、单色、微型和铭牌形态见 `brand_variants.svg`，认证、许可、警告、能源网络及检修符号见 `symbols.svg`。终端开机和 Jade 标识沿同一套矢量折线绘制，读取资源时缓存路径长度。

| 色彩 | 色值 | 用途 |
| --- | --- | --- |
| 深空黑 | `#080E17` | 背景、机械凹槽 |
| 工业钛灰 | `#202B38` | 面板、基础金属 |
| 星铂银 | `#DCE6EF` | 主文字、标识外框、铭牌 |
| 寰宇蓝 | `#5AD7F5` | 正常运行、信息与能量导轨 |
| 恒星金 | `#F1BE75` | 恒星侧机械部件、许可与当前型号 |
| 异常红 | `#F15B65` | 故障与危险状态 |

工程铭牌用于终端、档案与物品提示。摘星者方块和动态环体沿用原有世界材质。

## 目录与扩展

`engineering/catalog.json` 定义组织隶属、系列归属和产品关系。产品编号使用 `制造商-系列-三位序号`，修订号独立记为 `Rxx`。产品索引使用实际注册 ID，既有配方、方块状态与存档可继续使用这些 ID。目录只读，无需周期轮询。新增产品时，补上对应注册 ID、工程档案正文、类别与许可翻译。SGE、WHE 等现有系列可以在目录中接入实现后的设备。

摘星者的科研标识使用 `STC-TECH-` 加数据包内稳定的技术 ID。科研账户、开采点数、结构等级、前置和并行计算仍由既有演化系统负责。企业档案从终端已有快照取数据。运行日志在客户端保留当前已加载控制器最近 24 次已观察到的状态变化，结算总数与科研进度继续读取存档中的数据。

| 认证 | 授予依据 |
| --- | --- |
| 工程验证 | 已结算至少一个实际开采批次 |
| 结构认证 | 当前多方块结构可用 |
| 恒星工程授权 | 恒星演化科研账户已激活 |
| 空间工程授权 | 空间共振链路正在工作 |
| 奇点级工程认证 | 空间链路正在工作，且现场运行阶段达到 T12 |
| 终极工程认证 | 现场达到 Ω 或角色取得 Ω 星火传承 |

物品只显示出厂身份和适用的作业许可。安装状态与动态认证从机组、账户或链路的现场记录得出。原生物品提示能保留其他模组和高级物品提示的内容。

## 运行控制

首次打开终端播放完整启动演出。集团轨道背景过渡到重工线框，自检读取真实终端同步、结构状态、装配端口、恒星储量、共振链路与科研授权。玩家可跳过演出。关闭操作会释放输入并收拢已显示的终端画面。现有全屏监控、科技树和工作台继续从终端进入。

终端渲染页的「企业终端音量」可调至 0%，对应 `ui-client.toml` 的 `starLifter.engineeringVolume`。研究音量仍可在科研工作台内单独调整。集团、重工与恒星背景共用一个已注册 Shader，根据现有画质与客户端帧时减载。减少动效会抑制背景时间推进。

## 实现位置

| 入口 | 文件 | 职责 |
| --- | --- | --- |
| 企业目录 | `common/engineering/EngineeringCatalog.kt`、`engineering/catalog.json` | 校验组织隶属及型号唯一性，以注册 ID 索引十三件摘星者设备 |
| 认证与记录 | `StellarEngineering.java`、`StellarOperatingHistory.kt` | 将已同步的结构、科研、链路和结算记录映射到认证及运行日志 |
| 终端与档案 | `StarLifterTerminalView.java`、`StellarEngineeringArchive.java` | 打开集团、产品、记录页，并从档案返回同一个终端 |
| 品牌动画与 Shader | `StellarBrandBoot.java`、`EngineeringMarks.java`、`StarLifterTerminalSky.java`、`star_lifter_terminal_sky.fsh` | 路径绘制、启动自检、返回动画和渲染预算 |
| 物品与 Jade | `EngineeringTooltip.java`、`StarLifterTooltip.java`、`StellarEvolutionJadeProvider.java` | 读取产品目录并保留原生提示入口，在遥测可用时展示对应认证 |
| 科技树 | `StellarResearchWorkspace.kt` | 在原有科技详情展示稳定的技术编号 |

## 构建与实机验收

Forge 1.20.1 发布构建 `4.9.5.Alpha.1` 通过。JUnit 2,794 项中 2,793 项通过，1 项跳过。Rust 测试 6 项通过。两个语言文件的 94 个工程翻译键一致。

发布 JAR 中的 12 个恢复资源已与原版贴图和模型核对，先前新增的五个贴图不在包内。用相同发布 JAR 打开隔离存档并捕获了旧材质下的世界、集团启动、重工自检、终端和三页工程档案。未成型装置的自检报告结构异常及其依赖检查的等待状态，记录页没有签发认证。

实机截图暴露了档案滚动范围传参顺序问题，随后按 UUK 的「视口高度、内容高度」顺序修正。最终发布 JAR 重新构建，目录及物品档案的 8 项针对性测试通过，12 个材质资源再次校验通过。

[恢复后的终端](../tmp/engineering-brand-qa/restored-materials/screenshots/after-04-terminal.png) · [集团开机](../tmp/engineering-brand-qa/restored-materials/screenshots/after-01-group-boot.png) · [重工自检](../tmp/engineering-brand-qa/restored-materials/screenshots/after-03-self-check.png) · [产品档案](../tmp/engineering-brand-qa/restored-materials/screenshots/after-06-products.png) · [运行记录](../tmp/engineering-brand-qa/restored-materials/screenshots/after-07-records.png) · [Jade](../tmp/engineering-brand-qa/restored-materials/screenshots/after-jade.png)

### SHDT 帧时对照

同一隔离存档、机位、2560 × 1601 分辨率和 GUI Scale 4，使用 RTX 4060 Laptop GPU。旧本地发布包设为 30 FPS，恢复材质的候选包由 ModernUI 的后台上限限制为 30 FPS。开机统计 4.2 秒，终端稳定状态统计 10 秒。采集后修正了档案滚动范围，截图与性能数据来自该修正之前的恢复材质构建。

| 阶段 | 帧数 | P95 帧时 | P99 帧时 | 最大帧时 | 1% low | 0.1% low |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 开机，基线 | 123 | 36.06 ms | 47.27 ms | 108.95 ms | 12.80 FPS | 9.18 FPS |
| 开机，候选 | 122 | 37.46 ms | 50.81 ms | 93.42 ms | 13.87 FPS | 10.70 FPS |
| 终端，基线 | 296 | 35.66 ms | 36.22 ms | 122.05 ms | 15.22 FPS | 8.19 FPS |
| 终端，候选 | 296 | 35.82 ms | 36.81 ms | 100.03 ms | 17.26 FPS | 10.00 FPS |

背景 GPU 阶段开机中位数从 0.374 ms 降至 0.101 ms，P95 从 0.487 ms 增至 0.818 ms。稳定终端的背景 GPU 中位数从 0.614 ms 降至 0.100 ms，P95 从 0.636 ms 增至 0.748 ms。候选档案的背景 GPU P95 为 0.135 ms。集成服务端的 Tick P99 从 19.87 ms 增至 23.99 ms，超过 50 ms 的 Tick 从 1 次增至 2 次。

JFR 在候选开机窗口记录三次 GC 暂停，最长 55.19 ms。两轮稳定终端窗口均无 GC 暂停。短样本的 0.1% low 由单个最慢帧决定。该对照使用两个本地构建，结果仅适用于此场景和限帧条件。完整前台和长时验证见 [待办](../TODO.md)。

[基线 SHDT 结果](../tmp/engineering-brand-qa/baseline-30/shdt-stage-report.md) · [候选 SHDT 结果](../tmp/engineering-brand-qa/restored-materials/shdt-stage-report-30.md) · [候选帧间隔](../tmp/engineering-brand-qa/restored-materials/restored-materials-frames.csv) · [配对统计](../tmp/engineering-brand-qa/metrics.json)
