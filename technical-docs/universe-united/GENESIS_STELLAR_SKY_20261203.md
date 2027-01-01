# 寰宇初启 · 开屏恒星与星图

## 设计与基线

- 对照基线基于 `2381f577` 和工作区已有的开屏审计改动。采用上一轮 Forge 47.4.16 隔离客户端的 1440 × 900、GUI Scale 2、简体中文截图与制品。对照画面见[早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/early-stable.png)和[加载完成](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/overlay-complete.png)。
- 参考图中的金色四芒星、细星图连线与星尘分布在两翼。右侧是主金色恒星，左上是蓝白恒星，左下是较远的橙红恒星。中央显示正式徽记与启动信息。

## 实现

- [`screen.fsh`](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh) 为三个光球绘制颗粒纹理、临边昏暗和柔化的恒星冕。短边构图保证圆形比例，中央与进度栏区域用平滑遮罩淡出侧翼效果。早期窗口和游戏加载覆盖层使用同一着色器，所有新增效果随原有背景通道绘制。
- 质量档位控制第二层表面颗粒和金尘。减少动效沿用固定时间和低效果档位，静止显示恒星和星图。极简路径沿用基础渐变。

## 验证

- Gradle 8.8、JDK 21 执行加载模块与 `BrandArtworkTest` 的定向回归，并构建 Forge 主包及早期窗口包。84 项测试中 83 项通过，1 项缺少可选优化器夹具而跳过。两份制品中的背景着色器主体和源码一致，徽记网格在两包内逐字节一致。
- Forge 47.4.16、106 个模组、1440 × 900、GUI Scale 2、简体中文，从[早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/early-stable.png)进入[资源加载覆盖层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/overlay-stable.png)，达到原生加载成功后的 [100%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/overlay-complete.png) 并进入标题界面。两个入口的恒星位置和金色星图一致。
- 相同制品以减少动效重启，分时采集的两张早期帧 SHA-256 一致。[游戏覆盖层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/overlay-reduced.png)在着色器就绪后显示静止的恒星和星图，随后进入标题界面。首个加载帧仍可出现纯色资源回退。所有隔离测试客户端均已退出。
- RTX 4060 Laptop 的离屏 OpenGL 检查覆盖 1440 × 900、560 × 900、2560 × 1080。三个光球和金色节点、连线均达到可见阈值。中央 30% 宽度的背景像素与旧版逐像素相同，极简路径全帧与旧版相同，静止画面可重复。
- 同一适配器与场景交替提交旧版和候选着色器。预热后各取 100 帧，1440 × 900 的背景通道 GPU P50／P95 从 0.066／0.393 ms 升至 0.096／0.748 ms，3840 × 2160 从 0.305／0.979 ms 升至 0.605／1.358 ms。数据仅覆盖离屏背景通道。物理 4K／DPI、其它 GPU 与实机整页性能仍见[加载体验待办](../../TODO.md#加载体验引擎)。

| Forge 制品 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.5.Alpha.4.jar` | `a598f49bfa86eec94a3aaacef3eeb5282871a02d48d37b80db6bb9bff4712df6` |
| `gt_shanhai-early-genesis-4.9.5.Alpha.4.jar` | `a496fa51832f38c238e661f8d464ce21a814d31f8f0ffa472e30a1396cdfd4dc` |

## 主徽两侧星芒

共用着色器在主徽水平中线两侧各绘制一颗金色四芒星。星芒与主徽直径同步缩放，在徽记成形时淡入，并沿用减少动效的固定时间。极简背景和未显示正式徽记的路径维持原有表现。

以本页前一版着色器为基线，RTX 4060 Laptop 离屏对照覆盖 1440 × 900、560 × 900、2560 × 1080，检查了常规与减少动效使用的两个细节档。两颗星芒均可见，星芒范围外的背景像素和极简全帧与基线一致。

增量构建的 Forge 主包与早期窗口包包含通过 GPU 检查的同一着色器。定向回归 83 项通过，1 项因缺少可选优化器夹具跳过。Forge 47.4.16、1440 × 900、GUI Scale 2、简体中文核对了[早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/mark-flares-early.png)与[资源加载覆盖层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/mark-flares-overlay.png)，加载达到 100% 并进入标题界面，测试客户端已退出。

## 右侧金色四芒星

参考图右下的四芒星具有细长的纵向尖芒、收短的横向尖芒、内凹的过渡和向右下扩散的暗金余辉。开屏在主徽右侧略低的位置重绘这颗星，使用偏琥珀色的轮廓和金黄星芯。亮度低于上版星芒，保留主徽为画面的主要焦点。减少动效使用同一轮廓与静止余辉。

以两侧星芒版本作为基线，RTX 4060 Laptop 离屏检查覆盖 1440 × 900、560 × 900 与 2560 × 1080 的常规及低效果档。旧位置的星芒消失，右侧新星芒的峰值亮度增量低于旧版。1440 × 900 常规档中，按红色通道峰值增量的三分之一测得横向 15 像素、纵向 32 像素，参考图同一阈值测得 15 与 35 像素。新旧星芒范围以外及极简路径的像素保持一致。

Forge 主包与早期窗口包构建成功，打包着色器与 GPU 检查一致。定向回归 83 项通过，1 项因缺少可选优化器夹具跳过。1440 × 900、GUI Scale 2、简体中文的[早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/right-compass-early.png)与[游戏内加载页](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-stellar-sky-20261203/right-compass-overlay.png)均显示一颗右侧四芒星。两张实机图的星芒区域亮度峰值分别约为 175 和 171，主徽区域均约为 225，按 8 位 RGB 加权计算。加载达到 100% 并进入标题界面，测试客户端已退出。
