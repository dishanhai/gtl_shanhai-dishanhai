# 混沌演算 · 星环工程

**寰宇联合集团 · 空想技术中心**\
**CHAOS COMPUTATION**

万物皆可演算，未来仍由文明选择。

星环工程围绕混沌源核布置三重演算星环、八座戴森节点、24 片开放式球壳、32 组演算集群和四座物质捕获漏斗。六向抽取轴留在源核边界之外。八个扇区承担分布式演算，员工可从检修廊查看主控制中枢和附近设备。此版本使用 Forge 1.20.1 主模组入口。

![按实际方块坐标绘制的离屏轴测](evidence/isometric.png)

当前源码、HDR 管线审查、固定机位对照与 Forge 实测见[混沌演算 V4](V4.md)。渲染基线见[V3](V3.md)和[V2](V2.md)，早期证据见[第二阶段实现与验收](PHASE2.md)。

独立天体与原初白洞专项的候选基线、实机及完整场景离屏证据、逐阶段 GPU 时间和待验项目见[第三阶段工程记录](../../../chaos-phase3-independent-celestials.md)。

## 施工与运行

从东侧径向检修廊登上梯井，经检修桥进入源核上方的中央主控区。中央台阶通往上层主机，西翼是数据仓，东翼是样本仓。[中央主控区及坐标](CENTRAL-CONTROL.md) · [旧东侧布局的存档实测](HOST-WORLD.md)

1. 先放置混沌演算主控制中枢。源核位于主控下方 38 格，须留出源核四周 X/Z ±128 格及 Y ±112 格的工程空间。蓝图沿世界坐标布置，主控朝向可独立调整。主控允许放置的施工高度为维度最低建造高度加 150 至最高建造高度减 74。
2. 在 JEI 的 GT 多方块结构页查看蓝图，或对未成形主控空手潜行右键，在世界内查看预览。持山海终极终端右键主控开始施工，也可持 GT 终端潜行右键。施工直接补齐空位并保留已有方块，结束后核验结构。错块、缺块或材料短缺时，查看回执给出的坐标，修正后再次右键。生存模式使用背包材料，山海终极终端启用 AE 模式后可从已绑定的在线网络补料。持山海终极终端左键核验，空手右键查看进度或读数。
3. 认证成功后，空手潜行右键启动或暂停。启动经过约束自检、边界校准、抽取、节点、三重星环与集群同步。必要区块不可用时，停止结算并等待加载。破坏结构后修复并复验。
4. 在四座漏斗入口下缘登记点投料。东侧入口的登记点为 `(+126,−11,0)`，其余入口沿四向旋转。投料类型由 `gt_shanhai:chaos_feedstock` 物品标签控制，默认紫水晶碎片。链接已认证且解构装置可用时，接受一个样本。控制器显示排队数、完成数、最近一次演算保留的路径数。

管理员可从源核坐标执行 `/shanhai chaos build orbital <x> <y> <z>`，可追加阶段 1 至 8。同一维度可登记多处星环工程。施工按图纸核对实际方块及预留空位，遇到不符时给出坐标。场地内使用 `/shanhai chaos status`、`pause`、`resume` 和 `check`。场地范围交叠时，这些命令选择主控制中枢离命令执行位置最近的工程。

[GT 主控接入与验证](GT-CONTROLLER.md)

## 结构计数与构建

正式星环版共有 **152,691** 个实体方块和 **55,767** 个净空谓词，包围盒为 257 × 225 × 257。所有主体方块与主控区保持六邻接连通。源核净空、四座物质捕获漏斗和设备锚点通过生成校验。

| 阶段 | 实际保留方块 |
| --- | ---: |
| 源核约束与抽取 | 12,691 |
| 因果基准环 | 11,432 |
| 混沌演算环 | 24,637 |
| 寰宇扩展环 | 27,084 |
| 戴森节点 | 15,288 |
| 开放式戴森壳与连接 | 20,396 |
| 演算集群 | 25,496 |
| 漏斗、极轴、主控舱、仓室与维护 | 15,667 |

星环半径为 37、62、88 格。球节点以 91 格为中心间距，球壳半径约 110 格，纬度为 −46°、0°、46°。球壳经度半宽选取 7.5°，并由离散换能面、纵横筋和背部散热条构成。四级漏斗沿主轴逐步收束。接合保留覆盖关系，用实际体素连通和方块量约束布局。

结构源为 `tools/chaos/structure/orbital.json` 与 `orbital.py`。JSON 导出包含坐标、方块谓词、归属阶段、模块和设备锚点。Gradle 将正式星环导出为带谓词的 GT 结构 JSON，再由 GTBSS 编译为发布用 BIN。Forge 读取器异步把 BIN 链接为原施工区段，随后由服务端解析方块谓词。格式与入口见[GTBSS 结构](GTBSS.md)。`orbital-anchors.tsv` 将各模块注册位置和实际矩阵方块数量传给运行逻辑。离线交叉检查逐坐标比较 JSON、CTS 和可编辑 Litematic。

当前布局的归档与验证结果见[中央主控区记录](CENTRAL-CONTROL.md)。[旧东侧布局统计](evidence/facility-structure-statistics.json)记录了变更前的基线。

## 材质和场景

28 种方块使用 168 张 16 × 16 基础纹理、57 张同尺寸发光遮罩和 51 个动画精灵。Forge 主模组内置材质与模型，矩阵阵列和三类导管根据世界中的相邻方块选择拼接形态。场地通过认证并进入实际演算后，设备播放各自的动画。休眠、同步、停机与保护阶段使用静态指示灯。多人游戏的客户端和服务端须使用相同的 GTSH 网络协议。Builder 中将资源包与 `chaos-orbital-builder.litematic` 配对使用。[材质专项重构](material-review/README.md) · [连接纹路与验证](material-review/links/README.md) · [Forge 接入记录](FORGE-INTEGRATION.md)

| 蓝图 | 文件 |
| --- | --- |
| 总体 | [轴测](blueprints/architecture/overview_isometric.svg) · [俯视](blueprints/architecture/top_view.svg) · [正视](blueprints/architecture/front_view.svg) · [侧视](blueprints/architecture/side_view.svg) · [剖面](blueprints/architecture/cross_section.svg) · [分解](blueprints/architecture/exploded_view.svg) |
| 局部 | [三重星环](blueprints/architecture/star_ring_layout.svg) · [算力集群](blueprints/architecture/compute_cluster.svg) · [戴森节点](blueprints/architecture/dyson_node.svg) · [球壳面板](blueprints/architecture/dyson_shell.svg) · [捕获漏斗](blueprints/architecture/matter_capture.svg) · [源核约束](blueprints/architecture/microcosm_confinement.svg) |
| 像素资源 | [完整材质图集](material-review/atlas-native-16.png) · [定向设备六面](material-review/device-six-faces.png) · [连续铺设](material-review/matrix-16x16.png) · [发光遮罩](material-review/emissive-overlays.png) |
| 源核示意 | [工程总览](blueprints/microcosm/microcosm_overview.svg) · [内部宇宙](blueprints/microcosm/internal_cosmic_structure.svg) · [层级](blueprints/microcosm/layer_cross_section.svg) · [抽取](blueprints/microcosm/energy_extraction.svg) · [状态](blueprints/microcosm/operating_states.svg) |
| 提示示意 | [物品](blueprints/tooltip/item_tooltip.svg) · [Jade](blueprints/tooltip/jade_tooltip.svg) · [源核](blueprints/tooltip/microcosm_tooltip.svg) · [展开](blueprints/tooltip/expanded_tooltip.svg) · [异常](blueprints/tooltip/warning_tooltip.svg) |
| 离屏体素图 | [正视](evidence/front.png) · [侧视](evidence/right.png) · [俯视](evidence/top.png) · [约束](evidence/stage-s01.png) · [节点](evidence/stage-s05.png) · [开放球壳](evidence/stage-s06.png) · [阵列](evidence/stage-s07.png) · [极轴与捕获](evidence/stage-s08.png) |

服务端保存每座场地的种子、待处理样本、分支游标、结果、故障和首次同步标记。一个样本评估 64 条固定点演化分支，保存经过实际计算的结果。抽取消耗先支付约束成本，再供演算分支使用，单位独立于 GT EU。默认每抽取口每秒至多提供 12 单位，每个样本贡献每秒 4 条分支的需求，可通过世界服务器配置 `gt_shanhai-chaos-orbital.toml` 调整。设备安装数量以已认证的矩阵谓词为据。方块设备无独立 Tick，服务端以控制器和设备锚点汇总。

客户端从控制器的已同步状态渲染。源核包含三维纤维、宇宙墙、星系团和独立实例化星系。薄层时空场的波纹关联已确认的抽取口。屏幕投影尺寸与画质共同决定 LOD，实体深度遮挡源核和外围效果。世界卸载及资源重载释放缓冲。沿抽取轴、三环、戴森节点、球壳和捕获漏斗的光流受服务端阶段及通路状态控制。减少动效模式冻结连续运动。

物品说明进入项目现有 UUK Tooltip 路径，Shift 展开设备详情，Ctrl 展示工程归属。Jade 控制器读取服务器快照，普通设备使用自身用途和模块状态。无可用快照时显示等待数据。源核标记给出独立说明。项目支持简中、繁中和英文。

## 复现

```powershell
python -B tools/chaos/compile.py --preset orbital --runtime build/chaos-orbital/binary --output build/chaos-orbital --litematic --builder-litematic
python -B tools/chaos/orbital_assets.py build/chaos-orbital/assets/assets/gt_shanhai --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip
python -B tools/chaos/verify.py build/chaos-orbital --orbital --builder-pack build/chaos-orbital/chaos-orbital-builder-assets.zip
python -B tools/chaos/render.py build/chaos-orbital/offscreen --preset orbital
python -B tools/chaos/orbital_blueprints.py technical-docs/universe-united/chaos-computation/orbital/blueprints
```

与旧施工布局的历史证据可在[方块工程记录](../CONSTRUCTION.md)查看。
