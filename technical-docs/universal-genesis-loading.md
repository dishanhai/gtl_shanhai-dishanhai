# 寰宇初启与统一加载动效

本页保存 V1 的入口、局部组件和原始测试记录。当前全屏开屏的结构及新版验收见 [寰宇初启 V2](universe-united/UNIVERSAL_GENESIS_V2.md)。

## 入口与职责

Forge 1.20.1 启用早期窗口时从 `ShanhaiLoadingOverlayMixin` 接入。关闭早期窗口时从 `ShanhaiVanillaLoadingOverlayMixin` 接入。两个入口读取各自的原生资源进度和完成回调，共用 `ShanhaiLoadingClient`。Forge 与 Minecraft 继续管理重载、异常处理、界面切换和覆盖层寿命。

| 层 | 位置 | 职责 |
| --- | --- | --- |
| 加载状态 | `client/loading/ShanhaiLoadingState.java` | 会话、独立任务、已知总量的聚合和完成结果 |
| 动效时间 | `client/loading/BrandMotion.kt` | 单调时钟取样、倍速、暂停、反向与跳过。接受 UUK 时钟 |
| 视觉组件 | `client/loading/BrandLoading.java` | 边界内的轨道、巨构、扫描、共鸣、骨架、连接、局部条与全屏绘制 |
| 全屏开屏 | `client/loading/ShanhaiLoadingRenderer.java` | 集团文字、徽记合成、真实资源计量、校验结果与原生界面交接 |
| 品牌身份 | `engineering/uug.svg`、`engineering/uuhi.svg`、双语语言文件 | 集团与重工正式图形及中英名称 |
| 画面资源 | `shaders/core/brand_loading.fsh`、`EngineeringMarks`、`StellarEngineeringArt` | 解析抗锯齿、轨道光照、径向星光和透镜、SVG 按长度聚合和扫光 |

UUK 提供时钟、缓动、骨架扫光与界面几何类型。基于这些公共 API，GTSH 持有专属 SVG、色板、着色器和任务适配。全效模式增加第四层投影星轨与星场偏折，标准模式保留三层星轨，低性能档减少背景采样及星轨数量，减少动态效果档使用静态构图和进度。集团采用星辉白与寰宇蓝，重工用工程青，恒星专题用恒星金。

`BrandLoading.draw` 接受调用方已有的区域、直接进度、透明度和动效限制。未知进度传 `UNKNOWN`。局部条沿用当前 GUI 缓冲，着色器路径每个区域提交一个四边形。Skeleton 的区域直接取自实际目标容器。资源重载前使用共享缓存采样的矢量星轨，字体图集在工作线程解码，首次使用时在渲染线程上传。覆盖层释放字形图集，Minecraft 着色器生命周期负责换代及关闭。

## 时间轴与任务结果

首次成功启动在当前客户端配置目录写入 `universal_genesis_seen`，标记完整演出的使用。完整、精简和快速预设分别为 4.8 秒、1.8 秒和 0.52 秒。后续启动使用快速预设。F8 跳过构筑，F9 暂停或继续演出。原生任务提前结束时直接进入收束，原生失败回调点亮错误状态。分组任务从 Forge 的在线计量器读取，资源百分比取重载对象的实际进度。自检只显示实际工作，例如着色器成功注册后的渲染管线状态。其他名称使用真实计量器及重工终端的设备检查。

世界会话从初始化进入加载、同步与完成前阶段。可计量任务按已处理条目和总条目聚合，存在未知总量的活动任务时使用不定进度。任务完成、取消和失败由原生事件报告。旧会话回调通过其会话标识失效。资源结果、真实计数与演出时钟各自独立。

## 界面接入

| 界面 | 实际等待来源 |
| --- | --- |
| 寰宇联合重工工程终端及档案 | 控制器初次数据同步、实际设备检查 |
| 摘星者主控、恒星解构、终端内多方块预览 | 本地尚未收到终端快照、待确认的设备命令 |
| 科技树、科技详情 | 图谱数据包、后台图谱和投影、服务端对比与预测回包。后台图谱失败可重试 |
| 全屏配方预览 | JEI 客户端运行时重连，使用已建成的真实输入／输出面板边界呈现骨架。布局失败提供重试 |
| JEI 多方块结构列表 | 注册过程中遍历真实机器定义，保留单条错误容错 |
| 自定义配方区域和局部按钮 | 终端同步与服务端命令应答 |
| Jade 信息面板 | 摘星者遥测等待 |
| 物品提示 | 工程图集实际准备中保留原生内容，追加独立加载提示 |

## 验证与性能

测试入口使用项目 Gradle 8.8 和 JDK 21。

```bash
./gradle-install/gradle-8.8/bin/gradle test --tests 'com.dishanhai.gt_shanhai.client.loading.*' \
  --tests '*StellarTerminalBootTest' --tests '*StarLifterBootTimelineTest' \
  --tests '*DynamicDataNamespaceIndexTest' --tests '*AdaptiveRecipe*' --tests '*MultiblockPreviewRegistration*'
./gradle-install/gradle-8.8/bin/gradle brandLoadingGpuProbe
```

离屏探针使用项目的实际片元着色器及原生顶点着色器。每组取 1,000 帧，GPU 为 RTX 4060 Laptop，OpenGL 3.3，驱动 NVIDIA 621.24。CPU 列为 OpenGL 提交时间，GPU 列为时间查询结果。各组使用物理分辨率和对应的逻辑 GUI 尺寸。

| 场景 | GUI Scale | GPU P95 / P99 / P99.9 | GPU 最大 | CPU P99 |
| --- | ---: | ---: | ---: | ---: |
| 1280 × 720，全特效 | 2 | 0.863 / 1.495 / 1.949 ms | 2.047 ms | 0.043 ms |
| 1920 × 1080，标准 | 3 | 1.422 / 1.877 / 2.294 ms | 2.420 ms | 0.034 ms |
| 900 × 1440，低性能 | 4 | 0.772 / 1.490 / 1.799 ms | 1.955 ms | 0.043 ms |
| 2560 × 1080，减少动态效果 | 1 | 0.955 / 1.612 / 1.977 ms | 2.258 ms | 0.038 ms |
| 1920 × 1080，12 区域同帧 | 3 | 1.475 / 1.928 / 2.356 ms | 2.561 ms | 0.087 ms |

离屏首次编译、链接及 GLSL 读入合计 205.392 ms。探针切换 FBO 尺寸后检查状态，结束时关闭 GL 查询、程序、纹理、缓冲和窗口。原始数据及静帧位于 `build/reports/brand-loading/`。

加载报告记录 `brand.loading.start`、`brand.loading.shader.initialize`、`brand.loading.font.upload`、`brand.loading.resource.first_submission`、`brand.loading.task.complete` 与 `brand.loading.handoff`。开启 `-Dgt_shanhai.starLifter.profile=<路径>` 可用 SHDT 读取实际渲染阶段，加载报告可在主菜单或 `/shloading` 查看。离屏时长用于定位绘制开销。整机低帧须从实机帧间隔计算。

### Forge 整合包

- Forge 47.4.16、Java 21 的重映射发布包通过。JVM 验证 85 项通过、1 项跳过。覆盖两个覆盖层的原生回调、真实计数、未知总量、取消、失败、重试隔离、快慢任务、双语标识，以及 30／60／144／240 Hz 时间取样。交付包为 `build/libs/gt_shanhai-4.9.5.Alpha.1.jar`，SHA-256 为 `ac8f0f87d49670772b7708492b30f6a148634cdb83b4eb0e19930a99840f73e2`。
- 关闭 Forge 早期窗口的中文首次启动进入主菜单。实机开屏在资源计数 97% 时显示正式 SVG 徽记与中英集团名，并在交接后保存首次演出标记。截图采自中文英文副标题更新前，最终语言资源按项目英文资料采用 Universe United Group、Universe United Heavy Industries。[首次开屏](../tmp/universal-genesis-qa/first-startup-97.jpg) · [启动报告](../tmp/universal-genesis-qa/first/latest-startup.json)
- 此次启动报告覆盖 31.397 秒。品牌着色器初始化耗时 119.257 ms，字形图集首次上传耗时 4.489 ms，着色器首次提交耗时 1.068 ms。报告所覆盖整合包进程的观察堆峰值约 2.53 GiB，累计 GC 时间 585 ms，包含其他模组的资源加载。
- 保留首次演出标记后，启用 Forge 早期窗口，以英文和 GUI Scale 2 启动。同一发布包通过 Forge 覆盖层进入隔离摘星者存档。第二轮启动报告覆盖 68.352 秒。两轮配置、语言和后台负载不同，时长仅记录各自场景。
- 英文复启的 JEI 注册了 358 个多方块预览，0 个构建失败。终端自检在未成型夹具上报告了结构故障、上游依赖等待及链路断开。Jade、重工自检与主控终端已捕获实机画面。[Jade](../tmp/universal-genesis-qa/repeat/screenshots/after-jade.png) · [重工自检](../tmp/universal-genesis-qa/repeat/screenshots/after-03-self-check.png) · [摘星者主控](../tmp/universal-genesis-qa/repeat/screenshots/after-04-terminal.png)

英文复启的 SHDT 帧捕获在客户端进入存档后开始。2560 × 1601、GUI Scale 2。1% Low 与 0.1% Low 分别用最慢 1% 和 0.1% 帧时均值的倒数计算。

| 阶段 | 帧间隔样本 | P99 / P99.9 | 最大间隔 | 1% Low / 0.1% Low |
| --- | ---: | ---: | ---: | ---: |
| 进世界后的尾段 | 911 | 134.321 / 724.188 ms | 724.188 ms | 3.80 / 1.38 FPS |
| 摘星者终端开机 | 259 | 65.789 / 227.242 ms | 227.242 ms | 8.10 / 4.40 FPS |
| 摘星者终端稳定 | 665 | 20.262 / 51.300 ms | 51.300 ms | 30.77 / 19.49 FPS |

以上是整合包的整帧间隔，含世界载入、JEI 索引、窗口刷新与其它模组。样本少于 1,000 时，0.1% Low 由单个最慢帧决定。[原始 SHDT 帧数据](../tmp/universal-genesis-qa/client/brand-repeat-frames.csv) · [窗口统计](../tmp/universal-genesis-qa/repeat/frame-summary.json)

第三轮使用减少动效设置进入同一存档，完成工程档案、产品、记录与回到终端，采集 1,986 帧。档案窗口取 153 个帧间隔，P99 为 21.564 ms，最大间隔 29.602 ms。验收之后把加载设置继续透传给终端开合、Jade、物品提示和配方标题过渡。最终发布包编译与 JVM 测试覆盖了接线变更。[工程档案](../tmp/universal-genesis-qa/client/screenshots/after-05-archive.png) · [记录页](../tmp/universal-genesis-qa/client/screenshots/after-07-records.png) · [档案帧时](../tmp/universal-genesis-qa/reduced-frame-summary.json)

主显卡报告 240 Hz 刷新率。离屏逻辑尺寸覆盖 GUI Scale 1–4，时间轴测试使用 30、60、144 和 240 Hz 取样。逐档物理显示、资源故障注入、多设备并发及长时资源留存见项目 [TODO](../TODO.md)。
