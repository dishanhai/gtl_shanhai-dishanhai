# 泛文明命运共同体 · 星火徽记重构

## 视觉基准

按用户标注，图 1、3 是原图，图 2 是改动前的 Shader。像素对照和材质提取使用用户提供的图 3（1280 × 800 WebP）。徽记中心登记在 (640, 400)，画幅校准范围为 y=40–760。FPS 和上下黑边在提取前裁除。字幕按覆盖区与中性色识别，受遮挡像素用邻域重建。原图的对应字幕区域从对照统计中排除。

最初的 Shader 通过 79,627 个彩色三角面拟合既有设计图。改动前的 Forge 早期服务 JAR SHA-256 为 `5b21d7182d8f011138657b546a6af9635b978d716e2de8b1888fce3c05ba0d04`，包内 Shader 与对应工作树一致，Git 基底为 `2381f577`。第一轮新方案用全程序化的样条、切面和纤维直接生成发光体，画出了规则切面和近乎完整的环形边缘，用户否决了还原效果。第三张图的晶体边界、旋臂内部亮暗、纵向光丝和横向星尘成为本轮校准依据。

## 实现

[路径拟合](genesis-opening-concept/emblem_paths.py) 使用非对称三次样条定义双旋臂、横向喷流和上肩连接。横纵坐标共用一个比例，半宽沿弧长调整。 [材质提取](genesis-opening-concept/bake_emblem_reference.py) 在样条支持区内按暖色信号求出主体覆盖率，保留旋臂之间的暗腔及断续外缘。节点位置、亮度梯度、切面和高频光丝来自原图中未被覆盖的区域。中心用实际可见的三颗晶星及周围的暗金结构参与合成。

材质场为 1280 × 720 × 3 层 RGBA8 纹理数组。各层分别存放主体辐射和覆盖率、空间辐射和横截面深度、弧长和切面／纤维／节点的权重。[徽记 Shader](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/emblem.glsl) 据此计算内部输运、晶面明暗、纤维位移、节点呼吸、星图闪烁和尘带。在固定时间零点以原图的曝光作为合成目标，动态状态下保持投影轮廓和暗腔稳定。原图画幅之外平滑收边，经典／窄版开屏仅采样徽记表面分量。

[合成 Shader](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh) 先在缩小的 `R11F_G11F_B10F` 目标中写出局部亮部，再沿 mip 链采样三个尺度，并增加横向扩散。游戏内加载覆盖层与 Forge 早期服务共用 Shader 和材质场，各自持有当前 GL 上下文的资源。[游戏内加载 Pass](../../src/main/java/com/dishanhai/gt_shanhai/client/loading/GenesisPass.java) · [Forge 早期窗口 Pass](../../src/earlyGenesis/java/com/dishanhai/earlygenesis/EarlyGenesisPass.java)

| 档位 | 策略 |
| --- | --- |
| Low | 保留原图主体、四向延伸、亮暗和节点。增加纹理滤波，简化动态丝线与粒子，辉光用约 1/6 长宽 |
| Medium | 收紧滤波，增加方向星尘，辉光用约 1/4 长宽 |
| High | 完整材质采样，增加沿弧长的亚像素纤维流动 |
| Ultra | 更细的 mip 采样，增加另一层速度不同的稀薄粒子 |
| Reference | 离屏以 Ultra 材质及两倍画幅渲染，辉光长宽减半 |

两处启动入口沿用 `loading_animation.json` 的画质、雾光、星尘与动效开关。雾光同时控制 Bloom。极简使用固定 Low 材质。固定噪声种子、投影尺寸和弧长／节点参数见源码。纹理数组过滤时保持各层独立，GPU 上传后只在尺寸变化时重建辉光缓冲。

## 对照与复跑

- [交互对照](verification/genesis-fire-rebuild-20261205/compare.html) 提供左右分割滑杆、并排、透明叠加、轮廓、亮度差和单层预览。
- [原图、首次重绘与修订](verification/genesis-fire-rebuild-20261205/rework-comparison.png) · [改动前后](verification/genesis-fire-rebuild-20261205/before-after.png) · [关闭 Bloom](verification/genesis-fire-rebuild-20261205/bloom-off.png)
- [各渲染层](verification/genesis-fire-rebuild-20261205/layers.png) · [五档画质](verification/genesis-fire-rebuild-20261205/quality.png) · [6 秒连续录屏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-rebuild-20261205/motion.mp4)
- [动画 0 秒](verification/genesis-fire-rebuild-20261205/time-0.png) · [17 秒](verification/genesis-fire-rebuild-20261205/time-17.png) · [3600 秒](verification/genesis-fire-rebuild-20261205/time-3600.png)
- [局部 RGB 误差、亮度分位数及暖色面积](verification/genesis-fire-rebuild-20261205/comparison.json)。像素指标只反映可见区域的登记结果。原图暗腔、纵轴和喷流分别取样。

材质烘焙需要 Python、NumPy、SciPy 和 Pillow。原图路径作为命令参数传入。发行包读取烘焙的数据。使用 JDK 21 和已缓存 LWJGL 3.3.1 的 Git Bash 环境复跑开发者探针。

```bash
python -B technical-docs/universe-united/genesis-opening-concept/bake_emblem_reference.py \
  "/path/to/reference.webp" src/main/resources/assets/gt_shanhai/shaders/loading/genesis/fire-field.bin

bash technical-docs/universe-united/genesis-opening-concept/probe-emblem.sh \
  "/path/to/gt_shanhai-early-genesis-4.9.6.Alpha.1.jar" "./build/emblem-check" capture
```

`capture` 输出全套分层，`profile` 输出 GPU 时间查询，`stress` 连续渲染，`video` 输出自下而上的 RGB24。单帧示例为 `frame 1280 800 3 1 geometry`。传入原图与采集目录可生成像素对照和局部统计。[GL 探针](genesis-opening-concept/GenesisEmblemProbe.java) · [对照脚本](genesis-opening-concept/compare_emblem.py)

## 量化与 GPU 验证

最终 JAR 的固定 3 秒画面以原图的 8 位通道测量。环心平均 RGB 绝对误差为 0.73，右旋臂为 0.91，右喷流为 1.27。中间区域的字幕遮挡继续从统计中排除。相同画幅下 Low、Medium、High、Ultra 的几何遮罩逐像素一致。关闭动效后，0 秒与 900 秒的输出逐像素一致。180 帧连续采集的环心区域有 214,904 个相邻帧红通道变化样本，变化达到 12 个色阶的样本为 0。

RTX 4060 Laptop GPU，OpenGL 3.3，NVIDIA 驱动 621.24。每组先预热 120 帧。旧版 180 帧，新版 240 帧。总耗时为逐帧 GPU 分项和的中位数。FPS 按探针同步墙钟帧时换算。

| 物理画幅 | 改动前 GPU P50 | 修订版 GPU P50 | 修订版发光提取 / mip 链 / 合成 P50 | 修订版 GPU P95 / P99 | 离屏 FPS |
| --- | ---: | ---: | ---: | ---: | ---: |
| 560 × 900 | 0.058 ms | 0.078 ms | 0.004 / 0.016 / 0.057 ms | 0.092 / 0.095 ms | 4,025 |
| 1280 × 800 | 0.328 ms | 0.132 ms | 0.006 / 0.021 / 0.105 ms | 0.137 / 0.139 ms | 2,084 |
| 2560 × 1080 | 0.740 ms | 0.191 ms | 0.006 / 0.014 / 0.170 ms | 0.232 / 0.236 ms | 2,188 |
| 2560 × 1600 | 1.388 ms | 0.319 ms | 0.008 / 0.014 / 0.296 ms | 0.333 / 0.336 ms | 1,704 |
| 3840 × 2160 | — | 0.588 ms | 0.014 / 0.015 / 0.559 ms | 0.978 / 1.195 ms | 925 |

材质场基级为 10.55 MiB，含 5 级 mip 约 14.06 MiB。1280 × 800 High 的辉光目标和 mip 链约 0.33 MiB，3840 × 2160 High 约 2.64 MiB。以上按纹理格式与尺寸计算，驱动额外分配和整合包驻留另计。查看 [各画质与尺寸汇总](verification/genesis-fire-rebuild-20261205/gpu-summary.json)、[High 逐帧](verification/genesis-fire-rebuild-20261205/high-1280x800.csv) 和 [Bloom 关闭逐帧](verification/genesis-fire-rebuild-20261205/off-1280x800.csv)。

生产覆盖层探针覆盖 9 组画幅与 GUI Scale 1–4，检查实际主徽、纹理单元 1 和 2、目标帧缓冲及 GL 错误。低档竖窗复验了启动完成时的局部亮光。1080p 组仍记录到约 50 ms 的 GPU P99，需要实机冷启动重复采样；1440p、4K 等其他组详见[生产绘制帧时](verification/genesis-fire-rebuild-20261205/production-overlay-gpu.csv)。

2560 × 1600 High 连续渲染 120 秒，共采 188,526 帧。GPU P50／P95／P99 为 0.350／0.373／0.382 ms，最大值 0.444 ms。同步墙钟帧时 P99 为 1.670 ms，最大值 9.364 ms。系统报告的 GPU 可用显存从 5,247,012 KiB 变为 5,246,468 KiB。两次可用显存读数受 WDDM 全局驻留影响。[长时间逐帧数据](verification/genesis-fire-rebuild-20261205/stress.csv.gz)

## 构建制品

Forge 1.20.1，JDK 21。运行 `releaseJar`、`earlyGenesisJar` 及定向测试，83 项通过、1 项跳过。两个 JAR 内材质与源码资源逐字节一致，压缩后各 924,766 字节。用同一 WebP 重烘焙得到相同材质。材质 SHA-256 为 `d8ccfb761745b877bd01634c9b6838a169d103debd0516ab3919fbde3378cfb3`。

独立纹理上传探针在非默认行距、层距、跳过像素、跳过行、跳过层和 PBO 绑定下验证了两层数据起点。上传后调用者的解包状态全部恢复。

| 实际加载制品 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.6.Alpha.1.jar` | `82f9c30044df2f6c78ddbd7413d0b5ba8c1cdb8b601fa0b1947ff10e7a038de7` |
| `gt_shanhai-early-genesis-4.9.6.Alpha.1.jar` | `dde9c89ef27c1a0dd838fb557b76a7ada924c5ae46c66c9ed8a118512fdf5f92` |

隔离客户端为 Forge 47.4.16、105 个模组、简体中文、GUI Scale 2。完整启动加载主包和早期服务，捕获 [1280 × 800 早期窗口](verification/genesis-fire-rebuild-20261205/forge-early.png) 和 [2560 × 1601 游戏内覆盖层](verification/genesis-fire-rebuild-20261205/forge-overlay.png)。极简启动加载同一主包并关闭早期窗口。[极简覆盖层](verification/genesis-fire-rebuild-20261205/forge-minimal.png) 两次启动均进入标题界面，进程退出码为 0。核对过隔离实例中实际加载的 JAR 哈希。

## 当前限制

- 原图左喷流与字幕相交的像素由邻域修补，原始被遮住的细线仍需无字源图才能恢复。
- 参考材质来自 1280 × 800 图像。物理 4K 下的采样和线条过滤可以减少锯齿，细节上限仍由原始图像确定。原图内原有的散射作为空间材质参与合成。运行时 Bloom 可以独立关闭。
- 图层权重由可见图像推算，旋臂边缘少量亮度仍会出现在空间分量里。投影合成保持这些边缘。
- 双旋臂采用参考投影和切面深度近似。窄版开屏保留为主徽右侧的小尺寸徽记。更多显卡、显示 DPI、三语及实际整合包长时间帧时需要再采样。
