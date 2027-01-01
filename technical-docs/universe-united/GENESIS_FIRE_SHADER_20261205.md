# 寰宇初启 · 星之火 Shader 复刻

## 基线

以工作区基底 `2381f577` 的 PNG 版为对照。原版 Forge 主包 SHA-256 为 `692e69b37f7bb25371f5dd2110df71a73677dbe0869a97d854db9d5775e3fc94`，早期服务包为 `2a5d9413ffa41e61efae272455ff05318e7d331a1969e947a0aca39842d378b9`。[原版实机记录](GENESIS_FIRE_OF_THE_STARS_20261204.md)

截图的构图重点为不对称双旋臂、细长纵轴、菱形高光、暗金光丝和右侧星图。保留 GTSH 载入界面的主徽、标题、原生进度及星之火版位，以补充截图校准纵向暖光、横向星尘与环心星核。

## 实现

- [生成器](genesis-opening-concept/gen_genesis_fire_mesh.py) 从设计原画提取高误差区的几何采样点，生成非均匀网格。定稿包含 79,627 个三角面。网格保存二维顶点坐标及顶点发光强度，空间索引缩小每个片元的候选面范围。
- [共享 GLSL](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh) 在运行时对向量面执行重心插值，并按时间计算局部偏移、流光、星尘和亮度。OpenGL 中的整数表用于传递三角面数据。游戏运行不读取原画 PNG。生成时仍引用[设计源文件](genesis-opening-concept/fire-of-the-stars.png)。
- [游戏内覆盖层](../../src/main/java/com/dishanhai/gt_shanhai/client/loading/GenesisPass.java) 与 [Forge 早期窗口](../../src/earlyGenesis/java/com/dishanhai/earlygenesis/EarlyGenesisPass.java) 使用同一份网格和 Shader。旧 PNG 已从运行资源移除。极简、减少动效和关闭背景动画时，Shader 的背景时间保持为零。

更新原画后可在仓库根目录重新生成网格。此工具使用 Python、NumPy、SciPy 和 Pillow。Gradle 打包直接使用仓库中的网格。

```bash
python -B technical-docs/universe-united/genesis-opening-concept/gen_genesis_fire_mesh.py \
  technical-docs/universe-united/genesis-opening-concept/fire-of-the-stars.png \
  src/main/resources/assets/gt_shanhai/shaders/loading/genesis/fire-mesh.bin
```

## 离屏对照

RTX 4060 Laptop GPU，同一画幅、同一主徽位置。每个画幅分别检查完整动画、极简和减少动效。三个画幅的主徽区变化均为零，减少动效下不同时间输入的输出逐像素一致。以下亮区高度取右侧红通道大于 85 的像素，误差按任一版本通道峰值超过 15 的像素计算。

| 物理画幅 | 原版→新版亮区高度 | 亮区 RGB 平均绝对误差 / 255 |
| --- | --- | --- |
| 2560 × 1600 | 524 → 522 px | 4.50 |
| 560 × 900 | 57 → 56 px | 4.40 |
| 2560 × 1080 | 353 → 353 px | 4.47 |

[同位置裁切对照，左为原版，右为新版](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-shader-20261205/artwork-comparison.png)。在 2560 × 1600 离屏完整背景通道中，GPU 用时中位数约为原版 0.52 ms、新版 1.16 ms。细纹会受网格拟合及片元采样影响。

## Forge 构建与实机

Forge 47.4.16、JDK 21、105 个模组、简体中文、GUI Scale 2。两组隔离启动均载入至 100%，进入整合包启动提示，并正常退出。

| 入口 | 截图 |
| --- | --- |
| Forge 早期服务，1440 × 900 | [早期视窗](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-shader-20261205/forge-early.png) |
| 游戏内覆盖层，完整模式 | [加载完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-shader-20261205/overlay-100.png) |
| 关闭早期窗口，极简模式 | [加载完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-shader-20261205/minimal-100.png) |

`releaseJar`、`earlyGenesisJar` 构建成功。84 项定向测试中 83 项通过，1 项跳过。两个 JAR 内网格与源码逐字节一致，均无运行时原画 PNG。

| 实机使用的制品 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.6.Alpha.1.jar` | `9e02488245f852caed56c09349e9470f618d0227ec963d911ea231936b3f54b0` |
| `gt_shanhai-early-genesis-4.9.6.Alpha.1.jar` | `ff2f129359afcf95dc2481e4f9fa94a773f543cf7bb0b158675681b9e901c08b` |

本轮使用隔离实例。其他 GPU、物理 4K／DPI 和长时间采样沿用[加载体验待办](../../TODO.md#加载体验引擎)。
