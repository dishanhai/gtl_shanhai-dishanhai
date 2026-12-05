# 寰宇联合集团工程 Tooltip 设计源

- [V2 四系列主机工程档案](series-v2.svg)
- [四系列矢量对照](series-comparison.svg)
- [混沌演算 28 项注册设备代理](chaos-device-atlas.svg)
- [T0 至 T3 工程效果](effect-levels.svg)
- [五种运行状态的配色示意](operating-states.svg)
- [标准](common/group_frame.svg)、[紧凑](common/compact_frame.svg)、[警告](common/warning_frame.svg)和[展开](common/expansion_layout.svg)布局
- 混沌演算的[控制器](chaos_computation/controller_tooltip.svg)、[Jade](chaos_computation/jade_compact.svg)和[JEI 聚合](chaos_computation/series_collection.svg)布局

可直接编辑的运行时矢量源位于 Forge 资源目录。

| 系列 | 资源目录 |
| --- | --- |
| 摘星者 | [四重星环与恒星日冕](../../src/main/resources/assets/gt_shanhai/tooltip/star_harvester) |
| 归墟 | [双视界、黑洞、白洞和克尔视界](../../src/main/resources/assets/gt_shanhai/tooltip/guixu) |
| 以太相 | [相位网格和折叠结构](../../src/main/resources/assets/gt_shanhai/tooltip/aetherphase) |
| 混沌演算 | [设备、控制器和系列底片](../../src/main/resources/assets/gt_shanhai/tooltip/chaos_computation) |

运行时代理使用 `0 0 64 48` 视口、带显式颜色的矩形、椭圆、圆、凸多边形和折线。每组允许配置 `data-spin`（度／秒）、`data-phase`（度）、`data-depth`（投影倾斜幅度）和 `data-flow`（发光轮转速率）。`data-axis` 设置转子的投影纵横比，`data-pivot-x/y` 设置局部转轴，`data-slide-x/y` 设置部件展开行程。游戏资源重载时统一转换为共享网格。需要更改设备归属时，在既有 JEI 工程系列清单登记真实注册项。

布局图中的标签用于展示信息位置。件数、负载、故障和收据由游戏运行时填充。
