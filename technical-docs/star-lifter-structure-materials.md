# 摘星者 T2–T4 结构材质

适用 Forge 1.20.1、GTCEu 1.4.4、GTSH 4.9.5.Alpha.1。

## 美术继承

以工作区的 T1 原贴图为母版。保留蓝紫色壳体、角部固定点、横向导槽、琥珀色能源触点和蓝色采集光学件。T2 体现恒星工程的规则构造，T3 通过错层和双路表现相位工程，T4 把承力与传导拆成局部锚点和离散功能单元。三档共 33 张底图，沿用 Minecraft 原有的 16×16 像素网格。

| 部件 | 资源名 | T2 寰宇联合重工 | T3 时空工程中心 | T4 空想技术中心 |
| --- | --- | --- | --- | --- |
| 承力梁 | `beam` | 双轨加宽，沿用 T1 缩进斜撑 | 两道斜向承力面交错 | 三组离散锚点由暗框承托 |
| 装甲 | `armor` | 带四角固定点的晶片 | 两层错开的相位护面 | 两块虚空屏障由暗缝分隔 |
| 陶瓷屏蔽板 | `ceramic` | 四片绝缘砖 | 偏置叠合屏蔽片 | 阶梯状人工物质 |
| 接合件 | `socket` | 四向集中的十字接头 | 双键交叠互锁 | 节点沿错位缝合线排列 |
| 输运导管 | `conduit` | T1 横槽延伸为连续箭形单路 | 双轨反向传输 | 中空导槽内离散跃迁 |
| 磁耦合件 | `magnet` | 成对蓝色磁极 | 四极向引力中心收束 | 以十字轴对准坐标锁 |
| 采集窗 | `extractor` | 蓝框内三道琥珀采集槽 | 偏置透镜开口 | 由阶梯轮廓界定空间截面 |
| 控制节点外壳 | `terminal` | 单芯封装 | 三芯相位矩阵 | 分布式节点阵列 |
| 预留接口 | `interface` | 三槽能源触点 | 双段相位适配 | 四个可重构接口 |
| 内侧锁梁 | `inner_latch` | 双柱间的向心约束 | 交错引力键 | 沿旧柱位布置恒星锚点 |
| 本体控制面 | `controller` | 恒星晶核 | 分层时空计算晶核 | 空想规律干涉节点 |
| 恒星表面 | `stellar` | G 型暖金色样板 | 白色主序星样板 | O 型蓝巨星蓝白色样板 |

恒星表面逐级使用同一张 T1 首帧的明暗图，只换光谱色。巨构的星面、日冕及原图回退路径共享光谱色，使用实际绑定恒星的谱型。整机没有谱型记录时按上表展示等级样板。不同谱型共用星面细胞的尺度，升级不触发恒星像素重构。

## 资源与渲染入口

- 底图位于 `src/main/resources/assets/gt_shanhai/textures/block/star_lifter/<资源名>_<2|3|4>.png`。`beam_cap`、`conduit_cap`、`inner_latch_cap`、`terminal_cap` 供对应模型的顶底面使用。接口沿用 `interface_top`、`interface_bottom`，主控沿用 `controller_side`、`controller_top`、`controller_bottom`。歧管 `manifold` 沿接合件构造分流。装甲和陶瓷用既有 `_seam` 权重模型。
- `models/block/star_lifter/` 继续由 `stellar_tier` 方块状态和现有物品模型选材。新模型在原边界内绘制真实台阶、侧壁和凹槽。锁梁沿用原有 10×10 截面与 UV 裁切。采集窗和磁耦合件的方块没有水平朝向状态，星环设备沿原支架方向安装。
- `ring/` 中的梁、装甲和导管使用环向接缝。固定梁和导管保留 T1 横向轴，锁梁采用竖向重复。梁与装甲组成低亮度骨架，陶瓷在远景降采样时仍保留独立明度，采集窗及核心占主要亮区。
- `emission/` 的 RGB 分别标记 Flow、Node、State，Alpha 标记有效像素。无线路的梁、装甲和陶瓷只使用底图。输入使用现有 Minecraft 方块图集，`StarLifterMaterialRender` 上传精灵地址表，按空间地址复用已安装设备的等级和过渡记录。主机 T1 使用原 GTCEu 面板，升级主机用中心状态灯和对应的核心贴图。
- `star_lifter_observation` 与 `star_lifter_rig` 共用信号逻辑。按采集窗、磁耦合与锁梁、导管、接合件、控制节点设置相位延迟。T2 使用单向连续脉冲，T3 两轨反向错相，T4 在已绘制的锚点上分段迁移，高画质在采集或晶核的局部像素组加入干涉。纹素位置固定。基础渲染保持 Nearest 放大、图集 Mipmap、导数采样和距离衰减。保留原环体 VBO、设备实例化以及局部场效果。
- 动态读取现有的 `StarLifterVisualState.stage()`、负载、保护、环相位和升级快照。离线无信号，自检及扫描通过状态像素，启动阶段逐步充能，待机仅保留状态灯，运行和高负载驱动流光，故障集中在状态像素，停机按余量衰减，升级沿既有地址顺序替换纹素。客户端动画质量 OFF 仍可检查各级静态底图。
- 重新绘制资源使用 `python src/test/python/generate_star_lifter_materials.py --full`。生成器只写 T2–T4。资源地址、环带 UV 和关动效表现可通过 `starLifterMaterialGpuProbe` 检查。

## 三维构造

- `generate_star_lifter_relief.py` 将整数纹素坐标中的凹槽和凸缘合并成几何面。它同时生成普通方块使用的模型 JSON，以及固定舱室观察和 GT 主控面板共用的 `star_lifter_relief.json`。T2、T3、T4 的轴向凹凸深度比例依次为 0.50、0.75、1.00 像素每级台阶。装甲和端盖使用单层凹口，其余功能面按部件使用实体压条、凸缘、井槽或核心座。
- `StarLifterTerminalPreview` 把固定舱室的几何上传到共用 VBO。观察 Shader 读取该位置的目标材质等级，T1 部件展平，进入 T2–T4 后按材质等级下沉。世界发光覆盖只绘制实际功能面的地板，UV 与深度对齐。主控的中心灯面留在外壳平面。
- 星环设备保留现有的实例化布局，T2 采集器输运构造使用有间隙的两条实体导轨，T4 的支承盖分为多块实体锚板。变更只触及可见网格。服务器结构模板、原有碰撞箱和环体碰撞使用的几何继续沿用原入口。恒星方块和光球不应用凹凸模型。

## 预览与验证

见 [Forge 三维部件](../build/reports/star-lifter-structure-materials/forge-relief-comparison.png)、[Forge 整环对比](../build/reports/star-lifter-structure-materials/forge-ring-comparison.png)、[同一采集窗有无凹槽对比](../build/reports/star-lifter-structure-materials/relief-depth-comparison.png)、[四档静态材质](../build/reports/star-lifter-structure-materials/block-materials.png)、[发光遮罩](../build/reports/star-lifter-structure-materials/signal-masks.png)和[部件动态对比](../build/reports/star-lifter-structure-materials/block-motion.gif)。

- 26 项摘星者结构、碰撞、几何、材质索引和视觉状态定向测试通过。两组 GPU 探针通过，覆盖各面发光对齐、开启与关闭动画、混合等级、升级过程、光谱色与 OpenGL 状态。
- Forge 1.20.1 发布 JAR 构建通过，重混淆产物与发布包 SHA-256 一致。检查 JAR 内的升级贴图、模型和 Shader，同时核对 46 个一级文件、33 个凹凸模型的可见边界和纹理引用，以及承力梁、导管和锁梁的重复边缘。恒星换色前后的纹素亮度顺序一致。
- 隔离 Forge 存档在 Oculus 光影关闭时实拍三档方块、主控及星环。T1 镜头使用已成型并在执行采集批次的实际机组，T2–T4 星环等级、恒星谱型和升级遥测由客户端测试夹具提供。T4 待机、关闭材质动画、T3→T4 重构均有截图。
- RTX 4060 Laptop GPU，1600×900 固定 T4 镜位交替开关材质动画三轮，两个状态各采集 470 个帧间隔。关闭和高档的帧时中位分别为 33.37、33.36 ms，P95 分别为 36.56、35.45 ms。星环绘制的 GPU 中位分别为 0.107、0.253 ms。这组整帧统计代表该实例约 30 FPS 的测试条件。[Forge 帧时](../build/reports/star-lifter-structure-materials/forge-performance.csv) · [单环 GPU 探针](../build/reports/star-lifter-structure-materials/gpu/gpu.csv)
- 游戏截图验证版之后收紧了锁梁侧面的遮挡规则，并将 T3 的反向输运与空间效果开关解耦。发布包检查覆盖最终锁梁模型和 Shader，长时间真实晋升机组复测记入项目待办。
- 较宽的测试曾出现两个与材质无关的失败。音效测试仍按一级运行后旋转取样，当前一级环静止。另一项失败来自同期改动的档案历史修订计数，期望 32，得到 33。修正了归档页面 `scroll.resize` 调用的 `Int` 到 `Double` 参数类型错误。
