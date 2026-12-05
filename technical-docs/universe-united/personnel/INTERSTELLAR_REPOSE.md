# 员工休息室·群星间歇

> 我们为文明摘取群星，也为每一位摘星者留下一盏灯。

## 实施路径

1. 以现有 Forge 观星台为渲染参照。基线发行包为 `9cd81d920bed13f23943e6ad069f4e253b031f03d72d5dc3310306a765d38f05`，基线场景为员工终端 → 公共观星，1440 × 900、GUI Scale 2。静置与交互指标、实际客户端画面和 GLSL 离屏输出见[第三阶段验收](../verification/observatory-phase3-20261203/REPORT.md)。休息室为新增入口。
2. 复用观星台多层渲染、恒星光谱、天体材质和 HDR 合成。为休息室增加暖色舱体与家具实例，通过独立资源会话、像素预算和 SHDT 命名空间验证开合。
3. 由终端、知识中枢首页和观星台以 Forge GUI layer 打开。对象、面板、导航和工具提示复用 UUK 与现有档案控件。返回时恢复原界面的状态。
4. 文明档案链接现有 UKN 正文。留言为公开休息室文案，荣誉读取已同步的持久化档案。饮品只在当前界面反馈。音轨由统一环境音管理器按场景淡入淡出。
5. 从实际 GLSL 与运行时参数生成离屏图，再在 Forge 发行候选验证入口、焦点、音频和资源回收。独立核查 NeoForge 指南边界。

## 舱室和入口

[舱室空间线框](interstellar-repose-layout.svg) · [界面设计稿](interstellar-repose-ui.svg) · [渲染、性能与兼容性报告](../verification/interstellar-repose/REPORT.md)

全景窗保留实时星场、星云、行星和恒星，使用观星台的天体光谱与材质。暖琥珀顶灯照亮钛合金墙、低反射地板和织物座椅。舱内家具由 90 个有独立位置、尺寸、材质和深度的实例组成。由内向外是台灯及矮桌、中央双座、生态区与饮品站、侧墙公共便笺和个人荣誉、远处观景窗。静谧舱与荣誉展柜的磨砂表面使用低反射局部材质。

| 对象 | 操作 |
| --- | --- |
| 全景窗 | 选日常、深夜、恒星晨曦、静谧、蓝星怀念、群星纪念，调整质量、视差和减少动效。 |
| 中央座椅 | 就座或起身。视线沿相同路径回到站立高度。 |
| 生态休憩区 | 阅读舱内生态短文，可进入人文宣言。 |
| 文明记忆角 | 阅读围绕语言、文学、音乐、艺术、园艺与个人记忆的短文，按意愿转入公开 UKN 原档。 |
| 饮品供应站 | 选择温茶、清水或温奶，确认在舱内显示。 |
| 个人静谧舱 | 进入低亮度沉浸视图。Esc 或角落返回先退出静谧。 |
| 员工留言墙 | 阅读集团公开便笺。 |
| 荣誉展示区 | 按当前客户端收到的 `honorArchive` 展示已归档荣誉。档案不可用、尚未写入或无记录时显示空态。 |
| 矮桌台灯旁 | 选择音乐、随环境选曲、暂停音乐，独立调整音乐与环境声音量。 |

按 Tab 可访问附着于物体的控件，键盘焦点与鼠标悬停共享清晰轮廓。左下角也能打开舱内导航。返回遵循当前层级，收起局部面板后回到对象或舱内导航。读完世界观档案返回休息室时保留原面板。由终端、观星台或知识中枢进入时保留来源页和入口焦点。

## 主要动画与微交互

| 交互 | 动效与连续性 |
| --- | --- |
| 开门、关门 | UUK `FLUID_PANEL` 弹簧控制曝光显现和纵向镜头位移。退出还在过渡时再按 Esc 可反向。关闭结束后移除 GUI layer 并释放五层目标和两个顶点缓冲。 |
| 指针与就座 | UUK `HOVER` 控制小幅镜头视差，前后景按深度偏移。就座使用独立 `FLUID_PANEL` 目标，重复按下随当前进度反向。 |
| 悬停、按下、键盘焦点 | 共用档案按钮的悬停弹簧和按下状态。轮廓使用现有圆角几何，Tooltip 使用 UUK 按对象追踪。移出后释放按键会取消动作。 |
| 面板展开、收起 | `ArchivePane.revealPanel` 从右侧裁切显现，动画过程中沿当前揭示进度继续或反向。面板打开期间，场景物体的输入暂时让给面板。 |
| 环境、照明 | 以同一个 UUK 弹簧插值当前的天体权重、取景、色温相关参数、曝光和灯光。连续切换以前一帧值为起点，局部场景缓存按参数变化更新。 |
| 静谧 | UUK `PANEL` 混合比例驱动灯光、窗外亮度和标题淡出，并进入座位高度。音量平滑降低。退出恢复之前选择的环境，并把焦点还给静谧舱。 |
| 音频与场景切换 | 主曲和空间底噪分别管理当前声部与退出声部。返回同一声部时可从还在淡出的流继续。各声部归零后停止，并由游戏音频管理器回收。 |

减少动效由 UUK 和休息室偏好共同生效，过渡可以直接到达目标，停止环境时钟与指针视差。视差也可以独立关闭。两项偏好与音乐、环境音量保存在现有客户端配置组 `corporateCulture.interstellarRepose`。

## 文化资源和边界

蓝星、追随者各分支、共同体、集团和正反宇宙的文字依据[世界观正典](../WORLDVIEW_CANON.md)与三语 UKN 原档。家具、饮品和面板短文是本休息室的呈现。留言采用集团公共便笺；两处轻量彩蛋共用现有幽默偏好，源码留在三语 JSON，出包沿用项目文本编译。寄语由人文关怀偏好控制。荣誉区域仅展示已有档案文字，房间内事件没有新荣誉记录、库存变更、联机消息或服务端 Tick。

两首原创短曲《灯下》《夜窗》用钢琴、柔弦、合成铺底与受控低频组合，环境底噪为周期性空气与舱内机械声。三件 Ogg 按需流式解码。可用 [配乐生成脚本](../../../tools/preview/repose_score.py) 复现音符、音色、循环长度和编码。

## 架构与代码变更

| 位置 | 职责与依赖 |
| --- | --- |
| [InterstellarReposeScreen](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/InterstellarReposeScreen.kt) | Forge GUI layer、场景交互、焦点和返回。使用现有 ArchiveButton、ArchivePane、UUK 动效和 Tooltip。 |
| [ReposeEnvironments](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/ReposeEnvironments.kt) | 随客户端资源重载异步准备六套环境；主线程替换成功读入的配置。 |
| [ReposeBackdrop](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/ReposeBackdrop.kt) | 复用观星台 HDR 分层与天体；控制会话内连续过渡、四档预算、按耗时自动降级和 SHDT。 |
| [PublicObservatoryPass](../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/PublicObservatoryPass.java) | 两类场景各自持有纹理、深度与网格资源。休息室只申请深空、星场、星云、天体及舱体。 |
| [舱体着色](../../../src/main/resources/assets/gt_shanhai/shaders/include/repose_cabin.glsl) 与[实例几何](../../../src/main/resources/assets/gt_shanhai/shaders/include/repose_cabin_geometry.glsl) | 用观星台着色器契约完成家具实体遮挡、材料与舱室照明。 |
| [PersonnelScreen](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/PersonnelScreen.kt)、[NexusLanding](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/NexusLanding.kt)、[StellarEngineeringArchive](../../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt) | 仅在入口处开子层和保存来源位置。沿用知识中枢公开内容路由。 |
| [UniverseAmbience](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/UniverseAmbience.kt) 与 [CultureDisplayConfig](../../../src/main/java/com/dishanhai/gt_shanhai/config/CultureDisplayConfig.java) | 在现有音频状态管理和客户端偏好内注册三条流。 |
