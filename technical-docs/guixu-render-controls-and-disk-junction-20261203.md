# 归墟渲染参数与克尔吸积盘接合修正

## 渲染参数面板

归墟工作台用客户端动作 `1` 同步选中的槽位。LDLib 也用 `1` 把点击和输入分发给子控件。展开参数面板后，按钮仍可显示悬停提示，工作台却会把它们的网络消息当成槽位选择。工作台改用动作 `2` 同步槽位，动作 `1` 交还给 LDLib。多人游戏的客户端和服务端应使用同一套归墟工作台代码。[GuixuWorkbench.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/guixu/GuixuWorkbench.kt#L191)

在 Forge 47.4.16 的隔离工程存档中，通过枢核原生菜单打开渲染参数，点击六个开关和洞径步进按钮。集成服务端回读确认七项变化全部生效。[guixu_render_controls_acceptance.js](../src/test/kubejs/guixu_render_controls_acceptance.js) · [实测日志](../tmp/guixu-render-controls-051056/render-controls-after.log)

## 克尔吸积盘

轻量解析渲染原先在背侧亮弧靠近赤道盘时额外加宽。侧视时亮带会向两侧折回，在盘面交界处形成明显的接缝。现在用观察倾角和弧面纬度连续收束宽度，在接合处降低窄条纹的反差，并按前景盘的透射率合成背侧辐射。改动覆盖兼容档和关闭光线追踪后的解析路径。[guixu_kerr_exterior.glsl](../src/main/resources/assets/gt_shanhai/shaders/include/guixu_kerr_exterior.glsl#L86)

1200×840 离屏探针对照 65° 与 86° 机位的盘面，另检查 11.5 至 4100 个引力半径内的解析路径和阴影边界。新增回归采样 86° 机位下、亮弧与赤道盘接合处外侧的像素，检查亮带是否外扩。[GuixuKerrGpuProbe.java](../src/test/java/com/dishanhai/gt_shanhai/client/renderer/blackhole/GuixuKerrGpuProbe.java)

原着色器的接合区平均红通道为 205.4/255，触发外扩断言。修正后为 18.5/255，通过回归，近景阴影过渡在两版均为 1 原生像素。归墟与克尔的 387 项定向测试通过。定向运行临时排除了编译参数类型不匹配的摘星者图鉴测试，不影响该测试的项目源码。
