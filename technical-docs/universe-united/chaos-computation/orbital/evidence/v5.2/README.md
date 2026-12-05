# V5.2 验收记录

离屏使用 RTX 4060 Laptop、800 × 600 和固定镜头。生产机械批绘读取同一网格、轴、材质和位姿层级。`motion-v52.csv` 和 `motion-gyro.csv` 由服务端状态机求值。选择性隔离部件时只切换提交范围，保留原始坐标。Forge 帧来自真实认证存档，视口 1440 × 900、GUI Scale 2。

| 序号 | 交付证据 |
| --- | --- |
| 1 | [星环纯实体](01-three-rotors.png) · [中性画面](debug-solid.png) · [材质](debug-albedo.png) · [法线](debug-normals.png) · [深度](debug-depth-attachment.png) · [线框](debug-wireframe.png) |
| 2 | [定子](02-stator-only.png) · [转子](02-rotor-only.png) · [同机位叠加](02-stator-and-rotors.png) |
| 3 | [三重星环时序 MP4](03-rings-authoritative.mp4) · [实机固定相机位移](forge/forge-compute-motion.jpg) |
| 4 | [壳面收拢](05-panel-parked.png) · [同机位展开](06-panel-deployed.png) |
| 5 | [三个扇区的姿态切换、保护与重启 MP4](05-shell-authoritative.mp4) |
| 6 | [单座戴森节点三轴纯实体](08-dyson-gimbal.png) · [近景法线](debug-node-normals.png) |
| 7 | [完整转圈与充能 MP4](07-gyro-full-revolution.mp4) · [无发光与充能同相位双视图](07-gyro-authoritative.webp) |
| 8 | [六向有截面抽取](08-six-way-extraction.png) · [固定座与转子局部气隙](08-rotor-coupling.png) |
| 9 | [三维捕获流 MP4](09-matter-capture.mp4) · [24 张生产着色器原帧](facilities-hdr/installation/motion) |
| 10 | [全域纯机械低档远景](11-far-kinetic.png) |
| 11 | [全域机械与特效](14-full-field.png) · [单星系正视](facilities-hdr/01-front.png) · [尘埃近景](facilities-hdr/06-dust.png) |
| 12 | [生产批绘与原建筑](12-production-opaque.png) · [Forge 白昼实机](forge/chaos-fbo-running-day.png) · [午夜远景](forge/chaos-fbo-far-midnight.png) |
| 13 | [关闭特效的 LDR、HDR Bloom 关和开、差值](13-hdr-ldr-comparison.jpg) · [线性高亮提取](bloom/extracted.png) · [线性扩散缓冲](bloom/sum.png) |
| 14 | [同相位三档 LOD](15-lod.png) · [同相位三档 LOD 动作 MP4](14-lod-authoritative.mp4) |
| 15 | [实机 SHDT 摘要](forge/metrics.json) · [实机时间戳 CSV](forge/forge.csv.stages.csv) · [离屏分场景 SHDT](offscreen-shdt-summary.json) |

## 运行阶段和实机对照

四路轨迹记录休眠、解锁、启动、加速、同步、稳定运行、高负载、保护、减速和停泊锁定。第二次启动在稳定运行前被中断。短轨迹有 3,844 条采样，长轨迹按 4 个服务器刻取一帧，并保持足够的稳态时长覆盖三根轴的整周。

Forge 已安装候选 SHA-256 `b7d366aa325eeccd445c1ee784b8747962ec96b427c7b8432226493c84a37cc7`。原场地 160 个服务器刻到达运行状态。固定机位纯实体三帧取自 1262362、1262382、1262402 刻，负载 100，驱动段起点均为 1262360。近景四帧按同一摄像机比较原建筑及三个位姿。客户端完成流程并退出，复核存档的 206,473 个位置，零不匹配。[真实回执和时间窗](forge/metrics.json)

## 性能

表中时间为机械不透明阶段，单位为毫秒。两站回执是给同一真实回执添加偏移后的渲染负载，用于衡量共享网格的批绘开销。

| 条件 | 样本 | 实例 / 绘制批次 | CPU P95 | GPU P95 |
| --- | ---: | ---: | ---: | ---: |
| 离屏普通档轴测，LDR | 61 | 185 / 11 | 0.0205 | 0.0430 |
| Forge 已认证单站，普通档纯实体 | 32 | 185 / 11 | 0.0391 | 0.0440 |
| Forge 同屏双回执，普通档纯实体 | 32 | 370 / 22 | 0.0697 | 0.0829 |

共享顶点缓存为 4,260,384 字节。实机每站每帧提交 11,840 字节模型矩阵，普通轴测没有重复上传网格。离屏 SHDT 记录 10,724 行样本，GPU 时间戳零缺失。离屏运行器将日志出口指到独立日志系统，沿用 SHDT 计时和 CSV 写入代码。两类测量的工作负载不同，表内数值对应分段 GPU 时间。

[运行与构建报告](../../V5.2.md) · [资源和镜头清单](manifest.json) · [MP4 解码核验](videos.json)
