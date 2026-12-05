# Forge 实机帧与机械性能

使用 Forge 47.4.16、Minecraft 1.20.1、Java 21 的隔离整合包副本和已认证的 Chaos-Verification 存档。加载的 GTSH 4.9.6.Alpha.1 产物 SHA-256 为 `00fc0911a19839cacd1a8f6fed078ce38f4af3cc9b09ae0ab4feafe231b5b9b3`。实例内保留模板的旧安装文件名，按内容哈希核对。GUI Scale 2，世界帧缓冲 1440 × 900，MEDIUM，HDR 和 Bloom 关闭。

服务端通过自动操作重新校验建筑，从物质捕获口接收样本，操作控制器并在 160 个游戏刻内经过八个阶段到达运行态。客户端等到本次启动后的计算回执，再从相对建筑原点 (152,98,152)、yaw 135、pitch 24.865 取样。记录为原始世界帧；时间、照明与方块纹理动画正常推进。

| 现场取样 | 文件 | 观察结果 |
|---|---|---|
| 关闭机械和能量场 | [静态建筑](kinetic-architecture.png) | 固定桥梁、定子、外壳和主体可见 |
| 开启机械，关闭能量场 | [第 1 帧](kinetic-opaque-0.png)、[第 2 帧](kinetic-opaque-1.png)、[第 3 帧](kinetic-opaque-2.png) | 相同负载 100、相同驱动基准 1262360，相隔 20、21 刻；上层转轨和附件可辨 |
| 完整场 | [世界全景](kinetic-fields.png)、[计算环近景](compute-tracks.png) | 悬离定子的双轨装甲、金属侧面与下部设施同场显示 |
| 配置切换 | [缩略图对照](forge-comparison.jpg) | 相同镜头下查看机械、世界建筑和能量场 |

近景复验使用同一 SHA-256 在第二个全新认证存档副本运行。固定摄像机位于相对原点 (67,35,36)，yaw 111、pitch 40，对准 Y22.8 的演算环。关闭能量场、HDR 和 Bloom 后，先拍摄[关闭机械](kinetic-track-10.png)，再以 15 个游戏刻间距拍摄三帧，[实机旋转序列](compute-motion.webp) 中可跟踪相邻装甲接缝沿双轨反向移动。对应原图为[第 22 刻](kinetic-track-22.png)、[第 37 刻](kinetic-track-37.png)、[第 52 刻](kinetic-track-52.png)。两轮有效实机均正常退出。首次试拍遇到 Rhino 方法映射及局部变量重宣告错误，修复夹具后在新副本重拍。归档图像取自两轮修复后的运行。

SHDT 从世界渲染线程读取分段 CPU 时间及 GPU 时间戳。单站采样来自真实认证场地。双实例窗口在客户端额外插入同一回执的偏移副本，以相同姿态增加绘制量。两个窗口分别包含 32、31 个采样帧，每帧合计当帧各实例开销。基准场景在测量期间切换日照和物理场地负载，能量场在两窗口均关闭。

| 中位数 | 单站 | 双实例 |
|---|---:|---:|
| 机械实例数 / 不透明批次 | 185 / 11 | 370 / 23 |
| 运动计算 CPU | 3.55 µs | 3.50 µs |
| 扫掠界限与裁剪 CPU | 24.95 µs | 28.80 µs |
| 实例矩阵 CPU | 29.45 µs | 42.20 µs |
| 不透明绘制 CPU | 44.45 µs | 47.30 µs |
| 不透明绘制 GPU | 34.82 µs | 62.46 µs |
| 不透明绘制 GPU 第 95 百分位 | 35.84 µs | 347.65 µs |

本次记录到一次共享网格上传，顶点缓冲 3,999,888 字节。绘制阶段仍逐批上传运动矩阵。全流程包含 1,914 项有实际绘制的透明机械场采样，7 批为中位数，CPU、GPU 中位数分别为 20.2 和 1.024 µs。此统计覆盖各镜头和运行状态。分阶段原始数据及时间窗可从 [机械 SHDT](shdt-kinetic.csv) 和 [回执及统计](metrics.json) 复算。

复跑需要 V4 的认证模板目录和同名 .args 启动文件、候选 Forge JAR、JDK 21。以下脚本只接受新的实例目录，复制模板后安装测试夹具，完成后检查退出码及拍摄完成标记。输出位于新实例 screenshots、logs 目录及实例旁边的 CSV。

```bash
python -B tools/chaos/kinetic_forge.py build/chaos-effects/v4-ordinary-equal-fps build/chaos-kinetic/new-run build/chaos-kinetic/forge-build/libs/gt_shanhai-4.9.6.Alpha.1.jar 'C:/Program Files/Java/jdk-21.0.11/bin/java.exe'
```
