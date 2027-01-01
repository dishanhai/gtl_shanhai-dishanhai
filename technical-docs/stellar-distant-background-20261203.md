# 工程配方与终端开机的远景恒星

## 范围与基线

基于 `2381f577` 和当前工作区的工程配方及终端界面。用户提供的三张 1280 × 800 参考图依次对应普通 JEI 的摘星工程、恒星解构，以及摘星者终端的全屏开机。参考图原始 GUI Scale 与 JAR 哈希未知。

## 构图与接线

- `distant_stellar_field.glsl` 在四个画面象限各放一颗恒星。左上蓝白、左下暖金、右上银白、右下橙红，半径按视口高度换算并受窄窗宽度限制。光球使用径向边缘暗化和局部颗粒，星冕在各自区域内衰减。
- `engineering_recipe.fsh` 仅在摘星工程和恒星解构的主题权重内混合远景。靠近工程主星或剖面时淡出，沿用原有卡片遮罩以压低物品、端口和正文附近的亮度。场景切换和鼠标视差走现有渲染参数。
- `StellarBrandBoot` 在开机背景请求中开启 `DISTANT_STARS`，`stellar_background.fsh` 随原有开机显现窗口淡入远景，并沿用背景的限亮罩。共享渲染器的默认效果掩码继续适配操作台、研究、档案和实训等调用方。
- 两条链路均在原有背景合成中计算远景。每个像素只选取所在象限的恒星，并在星冕范围外跳过表面计算。低画质使用平滑光球，减少动效保持静态布景。

## 验证

- JDK 21、Gradle 8.8 下 15 项定向测试全部通过，`releaseJar` 重映射与归档校验通过。
- `EngineeringRecipeGpuProbe` 与 `StellarBackgroundGpuProbe` 渲染生产 GLSL。配方探针检查两个主题的侧方光球和遮罩衰减，终端探针逐一检查四颗恒星与中央文字区像素。离屏画质矩阵包括竖向窄窗、超宽和 4K 目标。
- Forge 47.4.16 隔离客户端使用 1280 × 800、GUI Scale 2、简体中文。摘星工程与恒星解构通过 JEI `showRecipes` 打开从项目正式配方资源解析的样本，终端在隔离存档中通过机器交互进入完整开机。三个游戏原始帧均显示四颗远景恒星。配方样本用于核对 JEI 实际渲染与内容遮罩，隔离存档的常规类别索引另有自身的配方输入。测试客户端均已退出。
- 安装件 `gt_shanhai-4.9.5.Alpha.4.jar` 的 SHA-256 为 `a1dde6631fb857155cecd7bee3ea11b1d1284a6abc5261d1edbe59ad1eb57e09`，与构建件一致。原始游戏截图见 [摘星工程](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-distant-background-20261203/star-lifting.png)、[恒星解构](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-distant-background-20261203/stellar-deconstruction.png)和[终端开机](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-distant-background-20261203/terminal-boot.png)。
