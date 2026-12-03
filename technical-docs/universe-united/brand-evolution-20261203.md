# 寰宇联合集团文明视觉识别与星火开屏

## 改造前基线

工作区基准提交 `2381f577`，已有未提交的三语署名、观星台、归墟和知识中枢改动。Forge 1.20.1 公共观星台基线 JAR 位于 `tmp/observatory-qa-candidate-3/client/mods`，SHA-256 为 `48234DD19857C6132F98A2A9D1EFD05467D0E686107F110C4DA087492075266F`。源实例选项为简体中文、GUI Scale 2、窗口模式。

- 观星台、员工终端和荣誉画面取自该隔离实例的 `client/screenshots`。加载、公告与知识中枢另有[加载画面](verification/loading-experience/)和[世界观档案画面](verification/worldview-20261203/ukn/)可供定性比较。其构建和帧时间环境各有记录。
- 原标识使用 `branding/cosmos_union` 七组 SVG、独立字标和装配轨道。沿用稳定资源命名空间、局部揭示语义和按物理像素选择的缓存档位。现有 `GenesisPass`、`brand_loading`、真实资源进度与加载退出机制分别承担场景、效果与加载职责。

## 实施与验证入口

| 顺序 | 源码与入口 | 验收 |
| --- | --- | --- |
| 1 | 扩展 `BrandRegistry`，离线生成正式 SVG 和身份层 | SVG 解析、几何计数、来源、归属、三语和九个尺寸 |
| 2 | 从同一几何源导出对应点，使用 UUK 播放时钟采样 | 八幕过渡、两种历史模式、工程与低动效预设 |
| 3 | 在观星台、员工认证、知识中枢、机控和公告复用登记 | 正常入口、键盘、返回、重载及原有游戏状态 |
| 4 | 独立 Forge 构建与隔离实例 | 校验 JAR、核对 SHA、截图、录屏、帧时间与退出结果 |

正式法定名称以现行三语术语表为准。开屏的「UNIVERSAL UNION」仅用作演出副题。H0/H1 的历史和族群关系取自[世界观基准](WORLDVIEW_CANON.md)，图案属于 GTSH 原创档案设计。旧设备归属与工程视觉关系各有字段和读取入口。

## 徽记与资源

- [登记表](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json)保留七个既有机构 ID、机器和配方归属。摘星工程、原初机器和以太相引擎通过独立的机器／工程标识索引与旧归属并存。归墟的三个系列通过图谱关系连接。以太相引擎的既有品牌署名保留，未确认的正式研发归属没有写入图谱。
- [正式 SVG](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/)包含二十二个独立标识、全域集合、转曲字标和单双语展示用组合。集团系列可选用典礼、标准、工程、96 逻辑像素微型、单色和创始纪元金版。各子标提供标准、微型、单色、横排、竖排与本地揭示轨道。集团完整母徽保留二十四个纪念单元，微型和工业版保留双宇宙、规律框架、轴端与星火。
- [图形生成源](../../tools/generate_civilization_brand.py)同时导出 [Morph 对应数据](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/evolution_geometry.json)。开口路径逐点对应，八芒星从共同体延续到集团核心。序列装配只绘制二十四个记忆单元。集团 SVG 和动态星图使用同一套轨道半径、尺寸及组合顺序。
- [动画预设](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/opening.json)登记 16 秒、6 秒、2.6 秒、260 毫秒和 250 毫秒五个时间映射。游戏内电影由 SHBUI 的 `UiKeyframeAnimation` 播放，几何由 GTSH 客户端按时间采样。首次欢迎页面提供主动播放。重播和跳过无需完成认证或等待游戏数据。Forge 初始化继续使用原资源加载生命周期及真实加载进度，正式组徽由同一资源键取得。
- [原创配乐](../../tools/generate_civilization_score.py)用合成大提琴、弦乐、铜管、键盘、钟声及机械定位音色组成。完整、标准和工程三种有声预设各有按同一时间轴编排的 OGG。客户端走 Minecraft MUSIC 音量、现有文化声音开关及员工终端音量。静音/跳过通过该音轨自身渐弱，页面移除停止实例。
- 标识沿用 JSVG 解析及异步覆盖缓存。按 GUI 像素档选择 96 逻辑像素微型资源或标准资源。切换档位时复用已准备纹理；资源重载使旧任务和纹理失效。动态路径走 GUI 批次，不引入 HDR、光追或开放式粒子模拟。

生成 SVG 需要项目已有字标字体 Noto Sans SC 可变 TTF 和 Python FontTools。配乐生成使用 NumPy 和 SoundFile。现有 Gradle 文本编译负责三语语言包，构建保留 JSON、SVG 和 OGG 资源。

```powershell
py -B tools/generate_civilization_brand.py C:/Windows/Fonts/NotoSansSC-VF.ttf
py -B tools/generate_civilization_score.py
python -B .github/check_guidance_text.py
```

## 旧资源和接入迁移

| 旧资源、入口或消费者 | 当前行为 |
| --- | --- |
| 原集团、重工、恒星、空想、资源、轨道、视界七组 `branding/cosmos_union` SVG 和 `animation.json` | 继续使用原路径和 ID，替换正式轮廓、字标组合和分层揭示。Jade、Tooltip、研究树、机器资料和结构预览继续读统一资源。 |
| `ShanhaiLoadingRenderer`、`GenesisPass`、`brand_loading.fsh`、`BrandMotion` | 加载动效保留自身 GPU 器件、进度和快速交接，加载画面使用新母徽。历史开屏只在 Minecraft 界面和资源就绪后开始。 |
| `ChangelogClientEvents` | 主菜单保留更新公告入口，增加主动播放标准版并返回公告的入口；未读更新仍按原逻辑出现。 |
| `PersonnelScreen`、`PersonnelCareerScreen`、`StellarTrainingDesk`、`TerminalReportScreen` | 欢迎页加入历史回放入口，集团页加入集合图谱。荣誉页用创始纪元金版。已有训练、身份和报告仍使用原数据与认证链。 |
| `StellarEngineeringArchive` / `ArchivePages`、`StellarResearchWorkspace` | 知识中枢集团页进入集合图谱。图谱支持径向、品牌墙、分支、键盘与鼠标。产品卡按项目识别图形，机构与现有工程档案的链接保持原指向。 |
| `PublicObservatory` | 原顶部双语铭板改为工业合金单色集合徽记，随观星视角轻移。旧观星着色器及星体观察交互按原配置运行。 |
| `StellarBrandBoot`、`StarLifterTerminalView`、`GuixuWorkbench` | 工程标题与摘星自检使用母标和工程标联合署名。归墟标题取消 `guixu_compact.svg` 的活动引用，保留旧示意资产供历史归档；设备状态与探针照旧。 |
| `GuixuMemorialScreen` | 归墟档案使用创始纪元金配色的联合署名。档案条目沿用现有工程记录。 |
| `BrandMachinePanel`、`BrandInspection`、`PrimordialJadeIdentity` | 现有机控使用短时铭牌，署名在部门和设备标识间保留关系。物品和世界内 Jade 保留旧归属文本，使用对应工程微型图形。 |
| 机器材质与方块实体 | `AetherophasicEngineRenderer` 在控制器正面近距绘制合金铭牌，使用微型母标和以太相引擎标。铭牌可见性独立于成型状态。现有日冕、机器状态及结构逻辑按原入口运行。 |
| PNG 物品图标、结构蓝图、配方场景、`sounds/nexus/logo.ogg` | 这些资源承担设备、结构、配方或旧加载声音。保留原功能和资源路径。独立历史配乐位于 `sounds/brand`。 |

基线客户端截图和源码引用清单见[验收目录](verification/brand-evolution-20261203/)。其中源码清单包括仍通过既有资源键自动迁移的消费者。

## 复审补齐

| 入口 | 实现与资源 |
| --- | --- |
| 知识中枢 → 寰宇万象 | 径向星图新增拖动、视区裁切、缩放与归中。短按释放激活徽记，拖动中按 Esc 恢复原位置。进入工程分支时保留上一层的缩放与平移状态，返回时恢复。键盘焦点移到视区外的徽记时，视口随焦点调整。 |
| 集合 SVG | 1024 画布中的集团中心改用典礼版母徽。生成器从登记表导出直属部门、恒星工程、空想技术及归墟四张分支图。图中的连接线表达工程与视觉关系，行政归属仍由独立字段和正式档案确定。 |
| 历史开屏 | 跳过时保留最后显示的几何，随背景和音轨渐退。字幕和副标题按实际换行定位，徽记在专用区域内缩放。低动效预设仅预取当前集合需要的标识。 |
| 文明历史 → 待研究事项 | 三语补齐七项理论研究方向，逐项列出研究对象及待核验条件。宇宙拓扑图标明虚构示意用途。 |

分支资源来自[视觉登记表](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json)，离屏结果见[集合徽记对照](verification/brand-evolution-20261203/follow-up/collections.png)。完整集合与新增四张分支图通过 JSVG 2.2.0 解析及实际渲染。集团最高徽记保留二十四个希望壁垒纪念单元。沿用原 `full_collection.svg` 路径，新增导出位于 `branding/cosmos_union/collections`。

本轮 JDK 21 复跑通过 Forge `check releaseJar` 及 `verifyModJar`。JVM 测试 3,144 项，3,143 项通过、1 项跳过，另有 8 项 Rust 测试和 26 个结构包通过。三语文案扫描覆盖 9,075 个语言键、106 份知识中枢资源及 93 页 GuideME，零错误。发行 JAR 的 SHA-256 为 `41548B51161E8C28B919BA6D5479454485B3987E6972CF025B074D88DCF2E2A4`。

全域集合与四张分支 SVG 按 JAR 条目压缩大小合计增加 23,509 B，Markdown BIN 增加 1,363 B。整包增加 65,590 B，包含同期工作区的其他改动。[资源尺寸](verification/brand-evolution-20261203/follow-up/brand-full-review-package.csv)
