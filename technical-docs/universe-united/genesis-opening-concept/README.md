# 星之火 · 寰宇联合集团初始化开屏设计

## 交付文件

| 文件 | 内容 |
| --- | --- |
| [fire-of-the-stars.mp4](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/genesis-opening-concept/fire-of-the-stars.mp4) | 1920 × 1080、30 fps、16 秒的 H.264 无声成片。第 4 秒有关键帧，持续展示时循环播放 4.000–16.000 秒。 |
| [fire-of-the-stars.png](fire-of-the-stars.png) | 1672 × 941 的无字原画，可用于静态版式。 |
| [preview.html](preview.html) | 可调的 WebGL 动效源，与原画一起通过本地静态服务预览。开场播放一次，之后持续循环。系统启用减少动效时定格在第 4 秒。 |

## 构图与光感

参考图用于确定黑金色调、四向轮廓和星图分区。正文区占画面左侧约 40%，有专门的亮度遮罩。图腾的核心位于画面横向约 61%、纵向约 46%，用白金星火、古铜金细丝、断环和镂空结构表现能量实体。右侧文明星图的连线保持在低亮度，节点散布的范围大于图腾本身。

远处星图和近处图腾采用不同的取样偏移。断环周围有小幅折射，亮度沿原画纤维传播。微弱琥珀雾、体积光和逐渐脱离图腾边缘的星尘在不同空间层运动。原画及成片均留白，以便加载界面独立排版宣言、档案与叙事。

## 时间设计

| 时间 | 画面 |
| --- | --- |
| 0.0–0.9 秒 | 从黑场进入。右侧星图开始显现，一簇白金星火在核心凝聚。 |
| 0.9–4.0 秒 | 光由核心向外抵达断环、两翼与纵向尖峰，整枚图腾逐渐可辨。 |
| 4.0–16.0 秒 | 画面保持低频脉冲、视差与星尘漂移，可回到第 4 秒继续播放。 |

## 验证

- Chromium WebGL 离屏渲染核对了黑场、点火、完整图腾和循环。4.000 秒和 16.000 秒的源渲染逐像素一致。1440 × 900 视口中，画面按 16:9 居中。减少动效模式下的两次取样相同。
- FFmpeg 完整解码了 MP4 的 480 帧。成片左侧 40% 的灰度峰值为 27/255。循环接缝处的全帧平均灰度差为 0.483/255。
- 本页记录独立视觉样片。游戏版沿用正式主徽位置，将《星之火》缩小后放在右侧。接入、极简模式修复与运行证据见[星之火开屏验收](../GENESIS_FIRE_OF_THE_STARS_20261204.md)。

## 原画生成记录

使用内置 ImageGen，以会话中的截图为构图与材质参考。生成提示词如下。

```text
Use case: stylized-concept. Generate a production-ready SINGLE cinematic background plate for the opening animation of an original fictional deep-space civilization history archive. Use the attached screenshot ONLY as a reference for the austere black-gold visual language, the four-directional energy silhouette and the distinction between quiet text zone and the right-side constellation network. Recompose from scratch, with NO text, logos, letters, UI, captions, FPS labels, black letterbox bars, or watermarks. True 16:9 widescreen composition. Deep near-black void, sparse faint antique-gold stars and only trace amounts of dust, black space fog, and thin constellation segments. The entire leftmost 40% must remain very dark, spacious and almost empty, with no foreground lights and no energy wing behind the copy area. At x=60%, y=50%, suspend a single ancient superdimensional GOLDEN FOUR-POINT STAR TOTEM. Make it extremely large yet fully framed with breathing room. Central compact restrained soft platinum-white stellar ember, sculptural twisted open ring around it, asymmetric split gaps in that ring, vertically elongated sharp north and south spires, clear shorter east and west energy wings. Its apparent volume is built entirely of energy: interlaced filament webs, branching fractal threads and glowing veins, porous negative spaces and floating angular crystal-like fragments of condensed light, gradually dissolving to fine gold dust. Huge ancient artifact presence, complex highly legible silhouette, asymmetrical details, depth across front and back strands, intentional dark negative cutouts. No solid gold, metal, plating, plastic, or glass. Dark aged gold and bronze-gold base, amber filaments and sparse stellar-gold peaks, with delicately controlled local bloom. The thin star chart occupies the rightmost quarter, an irregular delicate sparse network, lines only just perceptible, with a few small softly glinting nodes; primary totem remains at the center-right. Visually solemn, chthonic, solemn optimism, epic weight of deep time, dignity, astronomical not decorative. Hint of thin volumetric illumination and very faint gravitational refraction near the ring. Preserve rich blacks and warm-gold midtones with crisp local detail. No giant clouds, blue science-fiction, neon, high exposure, strong lens flares, brighter objects near the left, symmetrical HUD, decorative borders, planets or characters. Purpose is clean hero artwork behind live narrative text.
```
