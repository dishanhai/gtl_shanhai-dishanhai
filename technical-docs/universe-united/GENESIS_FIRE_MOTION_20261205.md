# 星之火动效修正

## 复现与修改

用户在开启背景动画的 Forge 载入画面标出图腾的连续横向断层。上一版在 GLSL 中用 `floor(q.y * 49.0)` 对纵坐标分段，各段独立平移向量图腾的采样坐标。金色纵轴与旋臂在分界上跳变。图腾底层随之平移，程序绘制的四芒星停在原点附近，两层的高光也会互相错开。复现的主包 SHA-256 为 `d7565609ca348160ea013dce8681c2cc3ff6a0a7199d4da7449cfea4ca4b631f`。[构图版本](GENESIS_FIRE_REFERENCE_20261205.md)

[共享 Shader](../../src/main/resources/assets/gt_shanhai/shaders/loading/genesis/screen.fsh) 固定参考构图中图腾、钻石与星图的采样位置。时间作用于沿旋臂移动的亮度、四芒星的呼吸光和星尘。程序菱星区域轻压原有高光以减少叠影。空间扰动在参考构图内调制局部亮度，经典和窄屏路径仍使用原有坐标扰动。

## 图腾内星形

按用户补充的反馈，图腾内的金色星形使用平面填色。保留凹肩、四向尖端和薄晕光，移除分面阴影与亮脊，并遮住星形内部已有的发光纹理。星形边缘仍与周围的光丝过渡。右侧星图采用原先的较细长芒。[局部对照，左为分面，右为平面填色](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/flat-diamonds-comparison.png)

在第 90 帧量测左肩、上缘和三颗环心星。五颗星的面内红通道标准差由 16.01–25.05 降至 3.39–6.37，取样区域与边缘保留距离。

### 环心复刻

按参考图将环心三颗星单独绘制，左侧宽星、右下长芒和右上小星各自保留不对称尖端和独立的薄晕。压低纵向光丝穿过环心时的亮度，并恢复星间的暗部。1280 × 800 第 90 帧中，星间区域的红通道中位数由 173.5 降至 41，三颗星各自仍有 182、192 和 187 的局部峰值。[环心前后对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/core-comparison.png) · [环心动态对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/core-motion-comparison.mp4) · [新版完整帧](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/core-offscreen-1280x800.png)

## 连续影格对照

RTX 4060 Laptop GPU，1280 × 800，固定构图与构筑进度。从同一时间起点采集 120 帧，30 帧每秒。另以调试通道隔离向量底层，对比时间 0 与 3.42 秒的输出。

| 检查 | 修正前 | 修正后 |
| --- | --- | --- |
| 两个时刻的向量底层差异像素 | 331,971 | 0 |
| 中央图腾区域相邻帧红通道跳变至少 12 的样本 | 7,664 | 0 |
| 中央图腾区域相邻帧红通道有变化的样本 | 6,238,634 | 1,128,151 |

动态取样区间为从左上角计 x=485–839、y=120–659，119 组相邻帧。减少动效模式在相同进度下跨时刻输出逐像素一致。[动态对照视频，左为修正前，右为修正后](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/motion-comparison.mp4) · [完整离屏画面](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-fire-motion-20261205/offscreen-1280x800.png)

环心定稿复跑同一序列，向量底层差异像素为 0，相邻帧红通道有变化的样本为 1,102,511，其中达到 12 的样本为 0。
