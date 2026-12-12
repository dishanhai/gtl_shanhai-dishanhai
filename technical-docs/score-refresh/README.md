# GTSH 场景配乐：重制与复核

本次为 13 个循环和 1 个单次事件制作音频，合计 14 分 28 秒。与基线 `21931931` 相比，
新增混沌演算工作台一曲，另外 13 首保持原采样率、帧数和资源路径。归墟纪念曲、
入职仪式、结算短句、环境床及界面提示音不在本次重制范围。

| 场景 | 秒 | 重新编配的重点 |
|---|---:|---|
| 混沌演算 · 工作台《折光星历》 | 120 | 72 BPM，36 小节；玻璃泛音、弓弦长线、3+3+2 拨音分三段展开，再退回开头。不是解算成功的提示。 |
| 混沌演算 · 首次解算《双星测时》 | 32 | 一次性乐句。保留原拍速与主题，补上相互应答的声部，收敛鼓击和终止峰值。 |
| 摘星者、科研、档案、归墟、入职等候 | 92 / 84.706 / 88.889 / 76.8 / 30 | 逐曲处理浑浊频段、句尾和伴奏；由工程原有立体声导出重新剪辑，科研、档案、等候不再是单声道。 |
| 观测舱 A / B | 各 96 | 复用原周期和弦；A 用长弧线、B 用错拍短句，首尾约四秒共享 A/E 空五度，便于交接。 |
| stars_end、aetherophasic、荣誉厅 | 32 × 2 / 28 × 2 / 32 | 分开等待和工作状态的音区、节奏密度与动态，保留结算提示的空间。 |

## 离线制作

从仓库根目录运行，目标路径须为独立的临时目录。工具使用 Python 3.10+、NumPy、
SciPy、SoundFile 及支持 Vorbis 的 libsndfile。它们不参与游戏启动或模组构建。

```sh
python -B technical-docs/score-refresh/render.py scratch/sounds
python -B technical-docs/chaos-score/render_field_score.py --assets scratch/field
```

第一条生成 13 首循环曲，支持 `--section chaos|scenes|observatory|engineering` 分组。
`scenes` 读取本仓库历史提交 `76ccee5699d2b6c1845b332768a6c9363809d2fb`
中对应的五个 44.1 kHz 立体声 Ogg，需本地具备此 Git 对象。它们是既有有损导出，
并非无损母带。保持当前短版长度，剪短处只折入原循环末尾 420 ms 的余响。
其余曲目用项目内乐谱与合成器生成，不引用外部采样库。第二条还会生成八个音效；
重制配乐只取 `first_solution.ogg`，不要覆盖其他音效。旧的整库生成器不能用于覆盖新版配乐。

## 验证

```sh
python -B technical-docs/score-refresh/check.py src/main/resources/assets/gt_shanhai
python -B technical-docs/chaos-score/check_audio_bank.py src/main/resources
```

单独检查尚未接入播放事件的音频分支时，第一条加 `--audio-only`。默认同时检查
`sounds.json` 流式资源绑定。对解码结果验证采样率、帧数、立体声、音峰、各场景
K 加权门控综合响度；循环曲另查接点两侧各 250 ms 的逐样本变化 P99、首尾各秒的
电平差；单次解算则检查自然收尾。不同编码器或 Ogg 序列号可能产生不同文件哈希，
复现时以同一环境下的解码 PCM 为准。离线测量不代表游戏实际混音、客户端音量或设备听感。
