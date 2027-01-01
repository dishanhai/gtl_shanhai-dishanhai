# 文明视觉识别与开屏验收

## 交付物

| 证据 | 内容 |
| --- | --- |
| [开屏实录](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/brand-evolution-20261203/starfire-forge.mp4) | 最终包在 Forge 中采集的 320 张 1440 × 900 帧。按[采集节拍](film-timing.csv)输出为 16 秒、30 FPS。后期拼入同一发行 OGG，实机声音另由 OpenAL 播放状态验证。 |
| [集团最高徽记](group-mark-ceremonial.png) · [集合徽记](full_collection.png) · [蓝星](blue_star-mark.png) · [共同体](community-mark.png) · [摘星四环](star_harvester-mark.png) | JSVG 离屏输出。 |
| [物理像素矩阵](native-pixel-sizes.png) · [横排和竖排](bilingual-lockups.png) · [深浅与材质](material-comparison.png) | 全部独立标识的 16、24、32、48、64、96、128、256、512 像素和材质对照。 |
| [观星台基线](baseline-observatory.png) · [观星台候选](candidate-observatory.png) · [知识中枢星图](candidate-knowledge-atlas.png) · [品牌墙](candidate-brand-wall.png) · [归墟分支](candidate-guixu-atlas.png) | Forge 1.20.1／47.4.16，1440 × 900，简体中文，GUI Scale 2。 |
| [以太相引擎机控铭牌](candidate-industrial-plate.png) · [控制器正面铭牌](candidate-world-plate.png) · [创世纪纪念模式](candidate-genesis-archives.png) · [重载后星图](candidate-atlas-after-reload.png) | 从运行中的隔离存档或加载器界面捕获。 |
| [资源体积](archive-sizes.csv) · [帧时间](profile-summary.csv) · [进程内存](process-memory.csv) · [图片哈希](screenshot-sha256.csv) | JAR 条目原始大小和压缩大小，Windows 进程工作集与私有字节，以及 OpenGL 时间戳。 |

## 验证口径

使用 JDK 21、显式选定的 SHBUI Forge 1.0.18 开发及运行包、SHCLIB Forge 0.4.1 和同一个存档夹具。在 RTX 4060 Laptop GPU 上使用现有帧时间探针。两次观星台使用不同完整发布基线，背景、星体和场景渲染随早先工作一并变化。两套帧时间和进程内存可作为运行环境参考。单独观测品牌开屏的 CPU／GPU 通道见 `BrandOpening.Frame`。录屏开启时的整帧读回开销包含在 `FrameStartInterval`。

三段配乐独立解码的时长为 16.00、6.00 和 2.60 秒，峰值分别为 −7.3、−7.2 和 −15.6 dBFS。首个恢复到游戏界面的画面取自客户端自身，音轨由播放器单独渐弱和释放。

### Forge 构建与资源

- Forge 成品 `4.9.5.Alpha.4` 的 SHA-256 为 `C06190326F627158AC5B22119B5A2CB24296898DEFA11AFA3C009E5999864721`，与隔离客户端安装件一致。
- 实机配对的 SHBUI Forge 1.0.18 的 SHA-256 为 `EB59C9A9FC27DF494B4D22B5677F44C6B08AC0AAED7725D61AA0B6C4921376D9`。旧夹具中的同名运行包缺少 Tooltip 类型类，已在隔离环境换成对应运行包。
- `check releaseJar` 成功，JUnit 3,138 项中 3,137 通过、1 项跳过。Rust 8 项通过。发行 JAR 校验覆盖 1,787 个必要类和 14 份 Mixin 配置。项目三语和指引扫描零错误。
- 158 个 SVG 和 25 份 JSON 在独立目录逐字节复生，并核对内联 ID、无外部引用及 JSVG 实际渲染。JAR 的品牌 SVG 压缩体积约 0.52 MB，三段配乐合计约 0.10 MB。

### 帧时间和内存

最终包完整开屏的 CPU P95 为 1.066 ms，GPU P95 为 0.383 ms。录制期间整帧起始间隔 P95 为 19.027 ms。观星台候选的场景通道 CPU／GPU P95 分别为 0.679 ms 和 0.636 ms。工作集和私有字节由实际进程采集，含整合包、存档与其他渲染器。基线与候选的完整原始测量见同目录 CSV。

### 实机检查

实机通过完整、标准、工程和低动效预设，核对历史纪念模式、音轨启动、静音、跳过、返回知识中枢、品牌墙、归墟三分支和资源重载。以太相引擎控制器在隔离存档中实际放置，验证正面铭牌和对应机控。取景脚本首轮在读取 Rhino 包装后的控制器朝向时中止，修订取值后，用同一 JAR 复验该段并正常退出。通过记录见 [Forge 客户端断言](forge-assertions.txt)，构建与签名检查见[构建日志](forge-build.log)及[发行包验证](forge-verify.log)。

基线和候选的退出日志均出现 ModernFix 的 BufferBuilder 清理警告。长时开关、重复资源重载及其他设备的世界内铭刻仍待专项验收。

实现、迁移与已知限制见[项目专案](../../brand-evolution-20261203.md)。未完成的验收见[项目 TODO](../../../../TODO.md#寰宇联合集团文明视觉识别)。
