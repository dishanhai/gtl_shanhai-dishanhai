# 寰宇初启 · 星之火接入与极简开屏修复

## 基线与根因

工作区基于 `2381f577`。用户现有 PCL 增强版配置为 `brandIntro = "MINIMAL"` 和 `earlyWindowControl = false`，进入 Minecraft 原版资源加载覆盖层。旧版将极简模式编码为负数质量值，用同一个条件跳过了整片背景与动态效果。分段进度仍由原着色器绘制，用户在约 99% 时看到的蓝黑底和进度条与该分支一致。

使用修改前的 Forge 主包与极简偏好，在 105 个模组、简体中文、GUI Scale 2 的隔离实例复现到 99.9%。旧包 SHA-256 为 `69f0aa82537b36d2359bb0f191df8bd1c1e44567c21face7c7cfad9531ba252a`。

## 构图与实现

- 保留原有主 LOGO、正式字标、标题、轨道构筑与真实进度的原位。以原有主徽的中心和尺寸定位右侧《星之火》，根据右边可用宽度等比缩小，背景合成边界止于主徽右侧。
- 开屏与首帧回退都以纯黑为底。原有星图和雾光改用低亮度暖金，正式徽记与进度沿用原有配色。[共享着色器](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh) 按原画亮度合成光丝与星尘，避免画作边界形成色块。《星之火》保留缓慢视差、核心脉冲、局部折射和尘埃漂移。
- [主模组渲染](../../src/main/java/com/dishanhai/gt_shanhai/client/loading/GenesisPass.java) 从类路径准备原画，在渲染线程上传纹理并随加载场景释放。[Forge 早期服务](../../src/earlyGenesis/java/com/dishanhai/earlygenesis/EarlyGenesisPass.java) 在自己的 OpenGL 生命周期中使用同一原画与着色器。两份包由 [Gradle](../../build.gradle#L1308) 组装。游戏动效不依赖视频解码。
- 极简模式以静止方式显示右侧《星之火》，并持续更新现有标题和任务进度。减少动效、关闭背景运动及原生加载完成继续由现有配置和回调控制。

## 恒星清晰度与右侧尺寸

提高三颗恒星亮核、光球颗粒和星体边缘的对比度。星图节点与连线分别着色，并增加少数清晰的暖白星点。2560 × 1600 离屏取样中，三颗恒星核心区域的 8 位亮度 P90 分别从 25.3、18.5、37.1 升至 126.6、75.0、133.6。两个星图主节点的亮度峰值分别从 39.1、40.3 升至 149.1、152.1。暗区亮度中位数为 0，P95 为 1。[增强前实机画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/dim-stars-overlay.png)

《星之火》在宽屏以同一中心等比放大 10%。2560 × 1600 离屏图腾发光区域高度由 476 增至 524 像素。560 × 900 时按主徽右侧的实际宽度限幅，2560 × 1080 时发光区域高度为 353 像素。三个尺寸的主徽保留区在极简背景对照中逐像素相同，减少动效下的重复取样也相同。

## 实机与构建验收

Forge 47.4.16、JDK 21、105 个模组、简体中文、GUI Scale 2。早期窗口为 1440 × 900，游戏内覆盖层为 2560 × 1600 级。实际加载的 JAR 与构建制品哈希相同。两组测试均进入标题界面并退出。

| 入口 | 结果与证据 |
| --- | --- |
| Forge 早期服务 → 游戏内资源加载 | [早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/forge-early.png)中的主徽居中。《星之火》和暖金星图在[游戏内 99.9%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/overlay-99-9.png)及[系统就绪 100%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/overlay-100.png)均可见。 |
| 关闭早期窗口，Minecraft 原版覆盖层，极简模式 | [旧版 99.9%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/baseline-minimal.png)可复现空背景。定稿[极简 100%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-of-the-stars-20261204/minimal-complete.png)持续显示静止图腾。 |

`releaseJar` 和 `earlyGenesisJar` 成功生成。定向回归 83 项通过、1 项因缺少可选 JEI 优化器夹具跳过。最终纯着色器调整保留了两份包内已通过定向回归的 JVM 类字节。两个包共用同一正式徽记网格、原画和背景着色器主体。

| Forge 制品 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.5.Alpha.4.jar` | `692e69b37f7bb25371f5dd2110df71a73677dbe0869a97d854db9d5775e3fc94` |
| `gt_shanhai-early-genesis-4.9.5.Alpha.4.jar` | `2a5d9413ffa41e61efae272455ff05318e7d331a1969e947a0aca39842d378b9` |

本轮交付到项目构建目录。用户正式 PCL 实例的安装和配置未改动。物理 4K／DPI、其它 GPU 与长时间性能复验见[加载体验待办](../../TODO.md#加载体验引擎)。
