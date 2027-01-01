# GTSH 加载体验

## 入口与初始化边界

| 场景 | 实际入口 | 状态来源 | GPU 资源归属 |
| --- | --- | --- | --- |
| 寰宇初启，Forge 独立窗口 | `GenesisWindow`，Forge `ImmediateWindowProvider` | `StartupNotificationManager` 的活动计量器 | Forge 早期服务拥有 OpenGL 程序、网格和字形纹理。交接只交还 GLFW 窗口句柄 |
| 寰宇初启，Minecraft 覆盖层 | `ShanhaiLoadingOverlayMixin` 和 `ShanhaiVanillaLoadingOverlayMixin` | 原生 `ReloadInstance` 及成功、失败回调 | `GenesisPass` 和启动字形由 Minecraft 渲染线程创建。原生覆盖层退出时释放 |
| 文明通告 | `ChangelogClientEvents` 从主菜单打开 `FullscreenAnnouncements` | 现有 Markdown、语言、版本历史及已读记录 | UUK 管理控件和材质。GTSH 在玻璃面板前绘制摘星者背景，并在离开公告界面时释放背景 |
| 世界重构 | `WorldOpenFlows`、Forge 屏幕事件、玩家登录事件 | 现有数据包、配方和结构处理、同步、地形与接入回调 | `StarHarvesterBackdrop` 按世界会话拥有运动状态，沿用同一 OpenGL 后端和资源重载机制 |

Forge 47.4.16 在 ModLauncher 的 SERVICE 层发现早期服务。`earlyGenesisJar` 生成独立 JAR，游戏主 JAR 由 `releaseJar` 生成。两个 JAR 各自拥有运行时 GPU 对象。早期 JAR 读取构建期编译的六层正式 SVG 几何、标准色、着色器和三语字形。客户端覆盖层仍可通过 `GenesisPass` 对相同矢量图执行独立遮罩、变形和材质绘制。`CompileEarlyGenesisAssets` 使用 `GenesisMark` 的现有 JSVG 解析与三角化入口。[Forge 早期窗口接口](https://raw.githubusercontent.com/MinecraftForge/MinecraftForge/1.20.x/fmlloader/src/main/java/net/minecraftforge/fml/loading/ImmediateWindowProvider.java)

早期后端用 GLFW 主线程创建窗口，用单个节流线程按当前物理帧缓冲尺寸绘制。渲染线程只在提交帧时持有上下文。交接结束定时任务、释放早期 GL 对象和尺寸回调，并让 Minecraft 创建自己的 `LoadingOverlay`。使用 Forge 的 `NoVizFallback.loadingOverlay` 工厂连接 GAME 层。Forge 留有完整资源重载与错误处理流程。

## 配置与组装

Forge 1.20.1 使用 Java 21 和 Forge 47.4.16。将 `gt_shanhai-early-genesis-<version>.jar` 与常规 GTSH 包放入测试实例 `mods`，然后在该实例的 `config/fml.toml` 选用服务。

```toml
earlyWindowControl = true
earlyWindowProvider = "gt_shanhai_genesis"
```

`earlyWindowProvider = "fmlearlywindow"` 使用 Forge 的默认早期窗口。`config/gt_shanhai/client/loading_animation.json` 中的 `startup` 和 `reduceMotion` 同时应用于早期服务和游戏内开屏。`world` 控制世界加载画面，`worldDetails` 打开资源 ID、阶段耗时及技术分页，`announcementAnimation` 控制公告开关动效。三项均保留既有配置文件及旧字段兼容。公告外观仍从共享公告设置修改，恒星、星环、泛光和帧率预算继续通过摘星者背景设置控制。

## 状态与表现

- `ShanhaiLoadingState` 合并同值任务更新，并发布带会话 ID 的不可变快照。技术界面可读取首次观察时间和最近一次有效变化。活动阶段按已有任务边界选择，重量级配方计量继续沿用既有采样频率。世界主进度条表示当前选中的真实计量器，界面接入以前没有总体百分比。
- 数据处理、配方与同步、区块与进入世界分别驱动摘星者初始化、校准、采集和同步状态。可计量工作调节能量输运强度。正式加载直接进入对应状态，报告页仍可使用原来的演示与实时设备遥测。快速路径沿原生完成事件交接，低帧率按实际经过时间取样。
- `LoadingSurfaceTransition` 复用 UUK 的 `InterruptibleAnimation`。从当前帧反向收束玻璃和背景，关闭由 `UiScreen` 归还焦点。正文和按钮保持原生布局与输入坐标。公共公告组件继续使用 ULK Markdown、UUK 控件、图标、滚动裁剪和主题。GTSH 通过已有 `drawPanel` 扩展点加上场景背景和局部材质过渡。
- 世界终端在宽屏给星环预留空间。常规模式隐藏资源 ID，技术详情模式使用实际换行宽度、滚动分页和裁剪。背景合成后再绘制正文。开屏字形定位使用物理像素网格，字形大小由逻辑窗口换算。正式 SVG 和恒星的抗锯齿分别沿用物理像素覆盖边与深度边缘过滤。

## 验证入口

```powershell
./gradle-install/gradle-8.8/bin/gradle.bat --offline releaseJar earlyGenesisJar
./gradle-install/gradle-8.8/bin/gradle.bat --offline test --tests 'com.dishanhai.gt_shanhai.client.loading.*' --tests '*ChangelogCompatibilityTest'
./gradle-install/gradle-8.8/bin/gradle.bat --offline starHarvesterLoadingGpuProbe
```

截至本轮截图，隔离整合包为 106 个模组、1280 × 800、GUI Scale 2、简体中文。

| 证据 | 覆盖 |
| --- | --- |
| [Forge 独立窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/loading-experience/forge-early.png) | 原生 SERVICE 层执行截图。测试 JAR 仅增加一次帧缓冲读取 |
| [公告首屏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/loading-experience/announcement.png) | 双栏目录、正式公告内容和原有赞助者信息。截图摄于搜索框和主按钮外观定稿前 |
| [公告查找](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/loading-experience/announcement-search.png) | 查找 Fumo，高亮定位，保留跨行选区。用复制后粘贴回本地输入框核实选区 |
| [版本筛选](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/loading-experience/announcement-history.png) | 以 `4.8.0` 匹配版本及正文，返回后恢复正文位置、查询和历史按钮焦点 |
| [世界加载](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/loading-experience/world-loading.png) | 技术详情、真实配方计量、恒星与星环遮挡，随后实际进入隔离存档 |

### 自动化检查

- GTSH 使用 `build -x test` 生成 Forge 发行包和早期服务包。8 项 Rust 测试与 5 个结构的 GTBSS 校验通过。加载和公告定向 JVM 测试 82 项通过，1 项因缺少可选夹具跳过。
- 全量 JVM 测试 2,936 项，2,934 项通过，1 项跳过，1 项失败。`StarLifterRingPassTest.tiltedRingPassesAStationaryListener` 第 45 行关于环体音效触发的断言返回 `false`。
- SH-Common-Lib 的 Forge `build` 和 NeoForge 1.21.1 `compileJava` 通过。GTSH 仓库独立的 NeoForge UGE 模块通过 `assemble`。NeoForge 公告交互仍待实机验证。
- 在定稿包继续选用 `gt_shanhai_genesis` 的条件下，将 `startup` 改为 `false`。实际出现 Forge 原生红色早期画面并进入原生覆盖层。随后退出测试实例。

### GPU 对照

同一台 RTX 4060 Laptop、NVIDIA 621.24、OpenGL 3.3。每组 150 帧，使用相同生产几何、材质、状态时钟和帧缓冲，分别加载旧版和新版星环合成着色器。CPU 列记录提交耗时，单位为 ms。

| 场景 | GPU P95 / P99，旧 → 新 | CPU 提交 P95，旧 → 新 |
| --- | ---: | ---: |
| 1280 × 720 高 | 1.383 / 2.492 → 1.182 / 2.167 | 0.382 → 0.260 |
| 1280 × 720 最高 | 2.715 / 3.440 → 1.741 / 2.391 | 0.454 → 0.289 |
| 1280 × 720 自适应 | 0.417 / 1.421 → 1.005 / 1.520 | 0.360 → 0.358 |
| 2560 × 1080 高 | 4.054 / 4.409 → 3.878 / 4.184 | 0.332 → 0.321 |

本次自适应档尾帧上升，仍需在两种着色器间交替重复采样。探针验证了竖屏、超宽、CPU 和 GPU 压力、减少动效及 10 次 GPU 资源重建。整卡空闲显存采样包含驱动缓存和桌面负载。它能说明探针运行期间的可用显存变化，无法归因到单个场景。[旧着色器原始数据](verification/loading-experience/gpu-baseline.csv) · [新着色器原始数据](verification/loading-experience/gpu-current.csv)

### 实例对照

从同一隔离实例模板、同一存档开始，使用 Forge 47.4.16、Java 21、相同的模组集、1280 × 800、GUI Scale 2、简体中文和原生 Quick Play。基线使用模板已有的 GTSH 4.9.5.Alpha.4 包、SH-Common-Lib 和默认早期窗口，定稿使用本轮构建的三个包。每组各启动一次。

| 指标 | 旧包 | 本轮包 |
| --- | ---: | ---: |
| ModernFix 总启动 | 126.742 s | 90.244 s |
| ModernFix 启动并进入存档 | 174.952 s | 146.251 s |
| GTSH 启动报告耗时 | 74.391 s | 49.075 s |
| GTSH 世界报告耗时 | 79.720 s | 75.587 s |
| GTSH 启动采样堆峰值 | 3.47 GiB | 4.10 GiB |
| GTSH 世界采样堆峰值 | 5.52 GiB | 5.30 GiB |

GTSH 报告覆盖入口可观察的窗口，启动和世界数据准备可重叠。两个实例均实际进入存档，旧包的世界报告误记为 `cancelled`，新版报告记为 `ready`。旧包与当前工作区存在其他源码差异，单次结果也包含系统调度和整合包负载，尚不能确定独立动画的性能影响。本轮未采集可配对归因的整机平均帧耗时、GPU 利用率、显存峰值和 Draw Call。[运行对照原始记录](verification/loading-experience/runtime-comparison.csv)

| Forge 实测包 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.5.Alpha.4.jar` | `F913CA8DCC0AAA29DAA1B3FCDC6D361416F1B5611603620AE4E370EFEE625D1E` |
| `gt_shanhai-early-genesis-4.9.5.Alpha.4.jar` | `39B8F8310243118CE42E92F885FC4CA8AADB29413AE5D0D02ABE9A70AF1203C9` |
| `sh-common-lib-forge-1.20.1-0.4.1.jar` | `C9AE1117FEFC6BD82A8A1AAB09DF59B7D566A7F1426D6E1609DA47D866F38737` |

## 剩余验收

本轮复用了现有的正式矢量徽标、摘星者材质和通用字体服务。扩展通用动态 SVG 的遮罩及渐变、公告富媒体与分类、物理 DPI 和硬件矩阵仍需独立验证。Forge 早期服务适配了本项目的 Forge 47.4.16。NeoForge 有独立的入口和加载目标，本次未把 Forge SERVICE 实现复制到 NeoForge。详见 [TODO](../../TODO.md)。

## 源码索引

| 范围 | 位置 |
| --- | --- |
| 早期服务与生成任务 | `build.gradle` 中的 `configureEarlyGenesis()`、`src/earlyGenesis`、`src/genesisAssets` |
| 状态、输入和生命周期 | `ShanhaiLoadingState`、`ShanhaiLoadingClient`、`ChangelogClientEvents`、`ShanhaiAnnouncementBackgroundMixin` |
| 布局、字形与过渡 | `ShanhaiLoadingRenderer`、`ShanhaiLoadingLayout`、`ShanhaiLoadingFont`、`ShanhaiLoadingRichText`、`LoadingSurfaceTransition` |
| 摘星者 | `StarHarvesterBackdrop`、`StarHarvesterMotion`、`shaders/loading/star_harvester/composite.fsh`。移除世界画面的演示字标及设备状态文案调用 |
| 统一设置 | `ShanhaiLoadingPreferences`、`DShanhaiConfigScreen`、`en_us`、`zh_cn`、`zh_tw` |
| 共享公告 | SH-Common-Lib 的 `FullscreenAnnouncements`、`AnnouncementText`、`AnnouncementOutline` 和双语公告资源。快捷链接原先在正文首段展开的代码已删除 |
| 自动验证 | `BrandMotionTest`、`ShanhaiLoadingStateTest`、`StarHarvesterMotionTest`、`StarHarvesterLoadingGpuProbe` |
