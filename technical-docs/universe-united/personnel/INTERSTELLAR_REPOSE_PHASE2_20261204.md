# 群星间歇 · 员工休息室第二阶段

Forge 1.20.1。由员工终端、公共观星台或全域知识中枢首页进入。休息室内可自由就座、读档、选曲、取饮品或返回。饮品只在场景显示。员工留言墙同时提供集团公开便笺及本机私人留言入口，私人留言沿用知识中枢的本机工作区存储。

[舱室平面和剖面 SVG](interstellar-repose-phase2-layout.svg) · [离屏与实机验收](../verification/interstellar-repose-phase2/REPORT.md)

## 前置审查

基线 `2381f5772b8ac1f406366d01052bf8c823758fc2` 工作区的实际第一阶段候选 JAR SHA-256 为 `69f0aa82537b36d2359bb0f191df8bd1c1e44567c21face7c7cfad9531ba252a`。从该候选提取着色器和预设，以日常全景、1440 × 900 复跑隐藏 OpenGL 上下文，保留旧版 Forge GUI Scale 2 的实机截图。两代摄像机的构图对照使用相同入口、场景状态、像素尺寸与时钟。第一阶段没有可复现的三维镜头世界坐标。

第一阶段的地面、舱壁、窗框主要由全屏片段遮罩绘制。90 个盒体通过屏幕位置及伪深度组织，与地面接触和窗框遮挡没有使用同一坐标。舱内颜色含较大环境基底、暖色玻璃反射与局部填光，最后统一接受窗外曝光和软肩色调映射。休息室分支中没有独立室内雾程，HDR 附件为线性 RGBA16F，合成器原本只做一次 sRGB 编码，GL framebuffer sRGB 在该 pass 内关闭。这次保留线性色彩约定，将室内和天体曝光独立映射后按透明覆盖合成，室内反差来自实际法线、遮挡、局部照度与接触阴影。

## 建筑、家具和材质

- 视点从偏右的通道进入，前景左侧是围绕低台的模块化沙发，独立休憩椅位于茶几对面。中景左右分别是书柜、生态设施、饮品供应与静谧座位。后景由弧形深窗台、深窗框、竖向承力构件与透明玻璃围合。顶板的横梁、边墙受力节点和纵向凹槽共同界定舱内尺度。
- 盒体倒圆、桌面和容器回转轮廓、植株叶片和窗框都来自网格。坐垫和靠背分别建模，包边沿织物表面排列；书架和饮品站有嵌入背板、局部灯具与有厚度的层板。法线随倒圆和回转面插值。叶片轮廓由折脊、逐段收尖和定向摆动组成。
- 材质继续用观星台的 `CabinMaterial` 参数，支持近似金属度、粗糙度、拉丝方向、双色反射、植被逆光透射与受控自发光。基于空间坐标的暖光照射舱顶、侧壁、桌面和凹柜，天体方向联动窗外位置。地面使用家具占地接触遮蔽，再叠加近窗天光。中高档亮边扩散只采半径约 2.2 输出像素的四个附件像素，并对超阈值亮度设上限。高频织纹、木纹与金属细纹按片段覆盖率衰减。低档保留所有几何、对象、品牌牌匾和灯光布局。
- 三个牌匾从集团正式 `group`、`knowledge_nexus`、`community` SVG 原样栅格化。默认全景里的舱内寄语继续使用已有三语 `repose.motto`，仍受人文关怀开关控制。文明记忆角链接蓝星、追随者、共同体及集团历史原档。新增文字只涉及环境、视角返回和私人留言入口。

## 场景状态和架构边界

| 位置 | 职责 |
| --- | --- |
| [InterstellarReposeScreen](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/InterstellarReposeScreen.kt) | 保持三个 Forge GUI layer 入口与返回链；组合 UUK 动效、悬停提示、键盘焦点和原有局部档案面板。 |
| [ReposeCamera](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/ReposeCamera.kt) 与 [视点资源](../../../src/main/resources/assets/gt_shanhai/repose/camera.json) | 定义全景、就座、静谧座位、文明记忆、饮品、生态与沉浸观星。相机位置、方向和镜头开角以 UUK 弹簧直接重定向。画面使用同一透视契约生成标签投影和指针射线。 |
| [ReposeMesh](../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/ReposeMesh.java) 与 [网格生成器](../../../tools/preview/repose_cabin_mesh.py) | 同一套几何先用包围盒缩小拾取范围，再对实渲三角形取最近命中。31,430 个三角形及材质编号通过一块静态缓冲提交，深度、RGBA16F 附件与着色器架构沿用观星台。 |
| [ReposeBackdrop](../../../src/main/kotlin/com/dishanhai/gt_shanhai/client/personnel/ReposeBackdrop.kt) 与 [预设资源](../../../src/main/resources/assets/gt_shanhai/repose/environments.json) | 接续插值天体权重、天空、室内暖光、环境光、局部灯光和材质反射。静置舱体每秒重绘 6 或 9 次，视角、照明、悬停变化需要时刷新；减少动效时释放静置帧刷新预算。 |
| [PublicObservatoryPass](../../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/PublicObservatoryPass.java) 与 [舱内材质](../../../src/main/resources/assets/gt_shanhai/shaders/include/repose_cabin.glsl) | 负责真实深度、光学合成、共享恒星及离屏统计。退出回收五个渲染面、舱体深度、两个顶点缓冲和专用牌匾纹理。 |

鼠标按下和释放都核对实际命中。Tab 沿用原有导航顺序，关面板还焦给对象或舱内导航。关门和镜头切换可逆。沉浸观星关闭覆盖层，Esc 返回原来的环境和窗边焦点；静谧座位仍保留明确返回键。预设含日常休憩、深空静夜、恒星晨曦、静谧、蓝星怀念、群星纪念及沉浸观星。画质沿用已有低、中、高、最高和自动，兼容第一阶段的用户设置。现有 `UniverseAmbience` 继续负责曲目、舱内环境声和中断淡入淡出。

网格和牌匾可用 `py -3.12 -B tools/preview/repose_cabin_mesh.py` 重建，牌匾生成依赖 Pillow 和 `resvg-py`。运行时沿用发布资源，个人笔记仍走现有工作区存储与编辑器。本轮完整休息室属于 Forge 主模组，NeoForge 模块仍是 UGE 指南宿主。

固定舱室采用预合批网格和 GPU 深度、视锥裁剪，CPU 拾取以物件包围盒筛选。分档控制离屏像素、动画频率及材质高频细节。沙发模块共享生成逻辑，本轮的固定舱体没有增加独立的 GPU 实例缓冲或几何 LOD 维护路径。
