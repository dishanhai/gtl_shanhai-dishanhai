# 世线板 · ULV 至永恒

[16 倍静图](preview/Worldline-16x.png) · [透明总览](preview/Worldline-16x-transparent.png) · [新旧静图](preview/Before-After.png) · [新旧动图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/worldline-boards/preview/Before-After.gif) · [新版动图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/worldline-boards/preview/Worldline.gif)

每组对照左侧为原版，右侧为重绘。四行从左到右依次为 ULV、LV、MV、HV ／ EV、IV、LuV、ZPM ／ UV、UHV、UEV、UIV ／ UXV、OpV、MAX、ET。ET 对应文件名中的 `eternal`。

## 文件用途

| 目录 | 内容 |
| --- | --- |
| `static-16/` | 16 张 16×16 透明单帧 PNG。与动画第 0 帧一致。 |
| `large-256/` | 每件单独放大 16 倍，保留透明背景和像素边界。 |
| `animated/kubejs/assets/dishanhai_item/textures/item/` | 16 张动画帧表及配套的 16 份原始 `.png.mcmeta`。每张纵排 16 个 16×16 帧，6 tick 换帧并插值。 |
| `preview/` | 放大图和 Forge 三行箱子界面裁片。页首链接的两组归档 GIF 在 20 tick/s 下模拟板体插值和等级字着色器，96 帧一轮，时长 4.8 秒。GIF 调色板有色差，取色请用 PNG。 |

动画版需成对使用 PNG 与同名配置。静态版单独使用，避免沿用动画配置。等级字面及暗边已经绘入每帧，字面流光由现有 GTSH 客户端的 `WorldlineGrade` 提供。交付包仅包含材质、预览与说明，未改动注册、模型、着色器或日常实例。

## 图形取舍

统一从上方斜看芯片，左上受光，近侧保留压暗的封装厚度。四根引脚沿右下边缘逐级错开，亮面、折弯和暗端各占独立像素。板体扫光经过上盖和针脚，晶核在扫光经过时变亮。左上角使用原等级字形、位置、颜色及右下投影。

| 电压 | 造型与材质 |
| --- | --- |
| ULV · LV · MV · HV | ULV 用铜绕线露出暗色骨架。LV 采用灰壳、黄铜卡扣和翠色窗口。MV 改用蓝钢与黄绿晶核。HV 的银白双轨夹住蓝色长窗。 |
| EV · IV · LuV · ZPM | EV 用绿扣固定淡紫壳，IV 用紫色压条横跨蓝色上盖。LuV 的暖芯嵌在玫瑰色护板中，ZPM 用斜向绿光分开两片冷银护板。 |
| UV · UHV · UEV · UIV | UV 与 UHV 分用暗红和紫红壳，蓝色窗口两侧的支架宽度不同。UEV 用青色拱环包住黄绿芯，UIV 以金色环面衬红芯。 |
| UXV · OpV · MAX · ET | UXV 采用铜梁和绿甲，OpV 用紫色双弧围住凹槽。MAX 用蓝灰护带压住红壳与品红芯。永恒用冰蓝与金色棱面收束成星芒。 |

LV 至 OpV 参考 GTCEu 1.4.4 的同阶力场发生器和电机，MAX 参考 GTLcore 1.2.3.3-fix5 的力场发生器。ULV 和永恒分别取意于电压线圈与永恒催化剂。封装透视与引脚参考 GTL 的处理器、印刷电路板和通用电路。以上材质名称只描述外观。

## 核验记录

工作区基线为 `master` 的 `b907bfa357ccfdfc26fadf413520dc3580cac8da`，另有未提交改动。原版来自 `build/wlq9/candidate` 的 KJS 资源，重绘在 `build/wlq9/art25` 的隔离副本验收。两者使用同一 GTSH 5.0.0 候选 JAR，SHA-256 为 `5614225901bc7c1308369a06f166e173e82f9a256b0a454314e8ac3e1bd5a8e5`。本轮没有重编译模组。

- 256 帧均只有全透明和全不透明像素，各阶逐帧轮廓固定。逐点核对 390 个字面像素与 331 个投影像素，合计 11,536 次比对，均与原版一致。单件放大图与透明总览逐像素匹配单帧图。
- Minecraft 1.20.1 Forge 简中客户端，1920×1080，原版三行箱子界面。GUI Scale 4 和 2 各取 15 帧，16 阶均可见，390 个等级字面像素均有动态。静态区无额外变化，红石、钻石对照不变。UHV ×64 和永恒 ×16 的堆叠数可读。客户端退出码为 0。
- 实机截图见 [原版 4](preview/Forge-Before-GUI4.png)、[重绘 4](preview/Forge-After-GUI4.png)、[原版 2](preview/Forge-Before-GUI2.png)、[重绘 2](preview/Forge-After-GUI2.png)。每档约采样 2.8 秒，未覆盖完整一轮。JEI、手持、掉落物、第三方光影、高对比度和减少动效未在本轮复验。
