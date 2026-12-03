# 寰宇联合集团 · 深空公共观测设施第三阶段

从员工终端底栏进入观星台。M 循环切换自然观景、科学观测、静默沉浸。← 和 → 切换天体，P 切换投影，F 聚焦，R 复位，Esc 返回进入前的员工终端页面。底栏提供模式、档案、投影和返回入口。Tab 可到达投影设备和档案。静默沉浸时点击可恢复控件。

[舱体 SVG](observatory-phase3-cabin.svg) · [三种模式 SVG](observatory-phase3-ui.svg) · [第二阶段实录与基线](../verification/observatory-phase2-20261203/REPORT.md)

## 渲染入口与资源生命周期

| 位置 | 职责 |
| --- | --- |
| [PersonnelScreen.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelScreen.kt) | 进入、退出、键鼠、控件排版和阅读位置恢复，沿用 UUK 控件与员工终端焦点。 |
| [PublicObservatory.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PublicObservatory.kt) | 从主题权重推导窗口位置、视半径、环境光、相机和轨道，管理投影功率、动画、命中和更新节拍。 |
| [PublicObservatoryPass.java](../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/PublicObservatoryPass.java) | Forge 装载生产 Shader，管理七层线性附件与静态网格，恢复游戏渲染状态，并将缓存和附件生命周期写入 SHDT 捕获。 |
| [public_observatory.fsh](../../../src/main/resources/assets/gt_shanhai/shaders/core/public_observatory.fsh) · [public_observatory.vsh](../../../src/main/resources/assets/gt_shanhai/shaders/core/public_observatory.vsh) | 天体光照、光球和环面采样、实体舱体及投影、玻璃透射、预乘透明合成。 |
| [UniverseAmbience.kt](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/UniverseAmbience.kt) | 复用环境混音入口，独立控制舱内循环、配乐和设备反馈。 |

远域底色和星系、固定星场、星云、天体、玻璃、实体舱体、投影按由远到近的次序合成。三个远场使用独立视差读取缓存色面。固定星场无需随时钟刷新，星云随天体主题变化更新。天体、舱室与投影各自限频。七个 RGBA16F 色面继续复用，舱体和投影各带深度缓冲，退出时与静态网格一起释放。末端执行统一曝光、色调映射和 sRGB 编码。文字在游戏 GUI 输出，品牌 SVG 按物理像素使用既有缓存。

## 光照与舱体

同一窗口光照上下文提供光源位置、表观辐照和适应曝光。共享光谱档案为恒星提供颜色。承力梁、窗框、侧柱和设备用各自的法线、材料反射率与光源方向计算高光。陶瓷平台使用固定遮蔽、光池接触阴影和有方向性的反射。玻璃的反光集中在窗缘。曝光随主题缓慢收敛。

| 材料 | 金属度 | 粗糙度 | 拉丝方向响应 | 用途 |
| --- | ---: | ---: | ---: | --- |
| 深空结构合金 | .86 | .43 | .65 | 承力梁、侧柱、设备外壳 |
| 拉丝钛合金 | .92 | .31 | .82 | 窗台压边、倒角、镜环 |
| 陶瓷复合材料 | .08 | .62 | .25 | 平台、内壁与检修盖 |
| 光学玻璃 | .03 | .15 | .12 | 窗缘与密封 |
| 香槟金标识合金 | .88 | .36 | .62 | 实体铭牌与低亮窄槽 |
| 低亮度光导 | .08 | .25 | .36 | 发射腔内透镜与光学阵列 |

## 天体与科学读数

白色主序星使用摘星者的白色主序光谱。红超巨星使用大尺度对流、带扰动的轮廓和外层团块。蓝超巨星具有亮蓝白光球、偏蓝冠层和随高度弯曲的恒星风。活动区、磁场辅助线、日珥和短时喷发灵活配合恒星类型。片元采样随视半径和画质过滤湍流与细颗粒。

巨行星的纬向喷流以不同速度旋转。局部风暴使用连续的球面采样。带环行星由径向密度、环缝、半透明散射和双向解析阴影表现。卫星独立推进轨道，在与行星和星环重叠的像素用视深度决定遮挡。投影使用当前主题、旋转、缩放与扫描参数，关闭时保留实体发射台。

科学面板以窗口归一化坐标标注目标。恒星温度取自加载的摘星者光谱模型，以波长形式的维恩位移定律计算黑体峰值。物理半径读取摘星者共享的半径档案，按模型半径显示，与窗口构图、视半径、曝光和光晕范围分别控制。紧凑窗口优先显示目标、坐标与光谱资料，模型半径随可用高度显示。宇宙坐标、距离和实测光谱需要观测档案提供。

## 画质与配置

员工终端背景画质提供轻量、均衡、高质量和极致四档。自动档从均衡开始，持续偏慢时降到轻量，恢复后回到均衡。像素预算按实际 framebuffer 与各级上限分配。极致档提高预算与更新频率。渲染各档使用单采样线性缓冲。

| 配置 | 默认 | 控制范围 |
| --- | --- | --- |
| `corporateCulture.observatory.projectorEnabled` | `true` | 会话的初始投影状态，P 在本次会话可切换 |
| `corporateCulture.observatory.ambienceVolumePercent` | `55` | 独立舱内通风和低频设备声 |
| `corporateCulture.observatory.feedbackVolumePercent` | `55` | 投影操作和科学模式确认声 |
| `corporateCulture.personnelTerminal.musicVolumePercent` | `65` | 两首 96 秒配乐，约 92 秒开始交叉淡化 |
| `corporateCulture.observatory.layerPixelBudgetPercent` | `100` | 50–150，各层预算比例，最高到物理窗口像素数 |
| `corporateCulture.observatory.animatedLayerRateLimit` | `90` | 15–120，周期性天体、星云及投影色面的刷新限幅 |
| `corporateCulture.personnelTerminal.observatoryParallax` | `true` | 鼠标视差开关，减少动效时回到中心 |

配乐、环境音和反馈可分别归零。群星寄语沿用关怀开关。可选广播和文明档案保留既有触发与阅读入口。长时间无操作时逐步淡出控件与投影。

## 平台与验证入口

观星台随 Forge 1.20.1 GTSH 发行包提供。`neoforge-1.21.1` 的源集合和模组声明只导入 UGE 指南组件。观星台入口、着色器注册和员工终端由 Forge 主模组提供。

[第三阶段实机与性能记录](../verification/observatory-phase3-20261203/REPORT.md) · [Forge 验收夹具](../../../src/test/kubejs/public_observatory_acceptance.js) · [OpenGL 离屏探针](../../../tools/preview/observatory_probe.py) · [音频生成器](../gen_observatory_audio.py)
