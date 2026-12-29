# 坠星天矛 · 远端命中预演

打开 [Starfall-Impact.blend](Starfall-Impact.blend)，在场景菜单中切换「星系 · 恒星命中」和「行星 · 穿透大气」。两套 Eevee 场景均为 20 fps，时间线 0–121 帧，资源内嵌。可停在第 11 帧看恒星爆闪，第 37 帧看行星暗核与冲击波。

## 独立时钟

下表为常规动效。第 1 帧对应接收端本地第 0 刻。命中端时钟与矛体各自播放，尚未定义两端之间的传播时间。

| 游戏刻 | Blender 帧 | 恒星 | 行星 |
| ---: | ---: | --- | --- |
| −1 | 0 | 原始目标 | 原始目标 |
| 0 | 1 | 虫洞出束 | 开始展开虫洞 |
| 10 | 11 | 抵达，爆闪和波前展开 | 虫洞继续展开 |
| 20 | 21 | 维持照射 | 出束、爆闪、形成暗核 |
| 80 | 81 | 开始衰退 | 开始衰退 |
| 100 | 101 | 恢复原画 | 恢复原画 |

## 实时着色器

[片元程序](starfall_impact.fsh)与[程序定义](starfall_impact.json)使用 GLSL 150。顶点程序为项目现有的 `gt_shanhai:heliolift_chart`，路径是 `src/main/resources/assets/gt_shanhai/shaders/core/heliolift_chart.vsh`。传入覆盖视口的 `POSITION_TEX` 四边形，左上角 UV 为 (0, 0)，右下角为 (1, 1)。输出为不透明的完整画面，包含背景和目标星体，无采样器。

| 参数 | 类型 | 约定 |
| --- | --- | --- |
| `ModelViewMat`、`ProjMat` | mat4 | 顶点在裁剪空间时使用单位矩阵 |
| `Viewport` | vec2 | 当前绘制区域的实际像素宽、高 |
| `Impact` | vec3 | 本地经过的游戏刻，可带小数。第二项 0 为恒星、1 为行星。第三项 0 为常规、1 为减少动效 |

负刻和第 100 刻起只显示原始目标。减少动效时光束整体渐显，暂停云层、波前与涡流，取消峰值爆闪。暗核只在行星上出现。实时预演与 Eevee 各自绘制，保留相同的常规出束、命中与复位时点。

设计目录没有注册游戏资源、发射事件或网络消息，没有目标选择、伤害、毁星和存档写入。后续实装需另行决定触发时点、视角和目标来源。

## 在 Blender 5.3 中复核

在此目录使用后台模式。第一条命令只检查现有工程，第二条从脚本生成新工程，目标文件须不存在。

```sh
blender --background --factory-startup --disable-autoexec Starfall-Impact.blend --python-exit-code 3 --python impact_check.py
blender --background --factory-startup --disable-autoexec --python-exit-code 3 --python impact_scene.py -- new.blend
```

给检查命令追加 `-- --out previews --percent 100 --samples 24 --frames system:11 planet:37` 可渲染两张全尺寸关键帧。使用新的输出目录以免与现有图重名。
