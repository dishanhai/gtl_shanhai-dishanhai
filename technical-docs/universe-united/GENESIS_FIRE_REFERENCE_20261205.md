# 星之火构图与四芒星校准

本页记录构图阶段。随后实机发现纵轴在动效中被切成横向色带，最终实现及连续影格对照见[星之火动效修正](GENESIS_FIRE_MOTION_20261205.md)。

以用户提供的 1280 × 800 截图为构图依据。上一轮正式包的主模组 SHA-256 为 `9e02488245f852caed56c09349e9470f618d0227ec963d911ea231936b3f54b0`，早期服务包为 `ff2f129359afcf95dc2481e4f9fa94a773f543cf7bb0b158675681b9e901c08b`。已有标题、品牌与进度保留其运行时内容，参考截图中的对白未写入开屏。[上一轮验收](GENESIS_FIRE_SHADER_20261205.md)

## 还原内容

- 横向画面把星核放在视口中央，采用近全高的图腾，略收紧横臂比例。左侧用渐变压暗，星图连接与轻雾留在右侧。宽度不足或选择经典样式时使用原构图。[Shader](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh)
- 依照原图布置 11 颗图腾钻石及环心星核，再布置右侧星图的 13 个节点。主星使用凹肩、分面明暗和细窄亮脊。星图的长芒比图腾菱星更细，并用淡金细线连接。
- 增加沿纵轴拉长的光丝、水平飘尘和轻微的片层剪切。动效仍随背景动画、星尘、雾光和空间扭曲设置执行。极简与减少动效保持固定时间，画面保留星形细节。
- Forge 早期视窗和游戏内覆盖层把已有标题、徽记和真实进度放进左侧暗区。左栏以原文件中的语言资源绘制，空间不足时收紧字号和显示宽度。[游戏内布局](../../src/main/java/com/dishanhai/gt_shanhai/client/loading/ShanhaiLoadingLayout.java) · [早期窗口](../../src/earlyGenesis/java/com/dishanhai/earlygenesis/EarlyGenesisPass.java)

## 离屏检验

[同画幅前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-reference-20261205/composition-comparison.png) · [1280 × 800 新版完整帧](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-reference-20261205/offscreen-1280x800.png) · [四芒星局部](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-reference-20261205/diamond-detail.png)

使用 RTX 4060 Laptop GPU，固定 3 秒动画时间捕获 Shader 背景，未叠加游戏界面。1280 × 800 的暖金亮区从纵坐标 42 延伸到 756。上端主星、左肩菱星、右上与右下大星的局部峰值分别在 (635, 119)、(583, 307)、(1095, 205) 和 (1058, 679)。图形与截图有轻微相位和亮度差异。

| 物理画幅 | 减少动效跨时刻比较 | 背景 GPU 用时中位数 |
| --- | --- | --- |
| 1280 × 800 | 逐像素一致 | 0.534 ms |
| 560 × 900 | 逐像素一致 | 0.064 ms |
| 2560 × 1080 | 逐像素一致 | 1.025 ms |
| 2560 × 1600 | 逐像素一致 | 1.636 ms |
