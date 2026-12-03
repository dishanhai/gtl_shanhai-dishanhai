# 摘星者隐藏开屏 · 寰宇骷髅打金服

当前版见[第114号营销事故 V2](star-harvester-marketing-114-v2.md)。本页保留首版实现与验收记录。

## 入口与设置

- 首版进档时，已完成或已暂缓员工入职的玩家默认有 0.1% 概率看到彩蛋。V2 的当前默认值见上方链接。首个有效员工档案仍处于首次入职时，本次登录直接略过抽取。通过世界加载确认后，彩蛋只在玩家可操作且没有打开其他界面时出现。
- 在摘星者普通终端或全屏工作台连续点击集团徽标 114 次。点击其他位置或相邻两次点击间隔超过 4.5 秒会重新计数。开发预览使用客户端指令 `/shstarharvester preview`。
- 单人存档用 `data/gt_shanhai_skeleton_opening.dat` 记录随机播放。联网世界按员工档案同步的世界 UUID 在客户端记一次。主动预览和徽标入口均可重播。
- 在 `config/gt_shanhai/ui-client.toml` 的 `[corporateCulture.starHarvesterSkeletonOpening]` 段可设置 `enabled`、`probability`（0 到 1）、`volumePercent`（0 到 100）和 `lowEffects`。集团文化的幽默、隐藏交互、音效和动效偏好按各自范围生效。
- Esc 从黑屏开始生效。一次按键立即切断打金服演出并进入短暂信号干扰和纠正通告。再按一次或点击返回即可关闭通告。通告也会自行结束。

## 资源与运行边界

| 位置 | 作用 |
| --- | --- |
| `client/culture/StarHarvesterOpening.kt` | 入口、登录资格、自动记录和界面生命周期 |
| `client/culture/SkeletonOpeningPlayback.kt` | 毫秒时间线、广告互动、提示与纠正演出 |
| `client/culture/SkeletonOpeningScreen.kt`、`SkeletonOpeningArt.kt`、`SkeletonOpeningMesh.kt` | 640 × 360 逻辑画布、原版可导航输入、UUK 时钟与集团通告材质，以及分关节批处理的三角网格 |
| `assets/gt_shanhai/culture/catalog.json` 与 `lang/{zh_cn,zh_tw,en_us}.json` | 可编辑时间线、徽标触发、宣传文案和三语纠正通告。现有文本任务输出 `catalog.bin` 与 `lang.bin` |
| `blockbench/star-harvester/` 与 `gen_skeleton_models.py` | 骷髅和地牢的可编辑 Blockbench 源项目。分别导出游戏骨骼网格和带光照的地牢贴图 |
| `gen_skeleton_opening.py` | 生成原创新作的装备、按钮、144 BPM 合成器配乐、独立音效和三语合成配音 |
| `assets/gt_shanhai/sounds/culture/skeleton/` 与 `sounds.json` | 18 项按需读取的 Ogg Vorbis，使用 Minecraft 音轨生命周期 |

演出开头依次是 0.18 秒金属落标题，0.5 秒装备滑入，1.5 秒骷髅抬升，2.5 秒舞蹈、配乐和福利滚动，3.5 秒出现火焰按钮。前三项互动是演出内的临时提示。两侧装备呼出传说物品说明。第 10 次点骷髅触发三只正面定格。

首屏沿用传奇打金页游构图。后续根据补发的参考图，将三只骷髅的方块造型改成带凹眼窝、上下颌、弧形肋骨、骨盆和分离长骨的网格，配黑色高礼帽和圆框深色墨镜。地牢由有厚度的石阶、柱础、拱门、铁闸和两处绿火构成，静态光照和石材细节从模型烘焙。简中广告、提示和纠正段落沿用需求原文。市场营销部、实验项目和品牌管理委员会归属此次戏仿内容。互动消息和动画全部在客户端生成，与入职、资产、人员权限、科研账本和科技树隔离。

中央骷髅的颜色沿骨架高度在片元着色器中流动。礼帽和墨镜随头部一起转动，使用各自的深色材质。减少动效、低效果选项或持续低帧率时，降低粒子数与法阵采样，省略标记为 `_detail` 的小型骨骼网格，停止快速自旋，使用顶点插值给骨骼上色。所有演出音轨、动画及待处理提示均由单次开屏持有。进入纠正时切断广告音轨和释放广告画面资源，界面关闭或连接结束时清理余下状态。

在 Blockbench 保存源文件后，运行 `python -B technical-docs/universe-united/gen_skeleton_models.py` 导出。脚本使用 NumPy、Pillow、ModernGL 和本地 OpenGL，输出 `models/culture/skeleton_opening.bin` 与 `textures/gui/culture/skeleton/dungeon.png`。关节分组名称与舞蹈运行时绑定一致。正常导出读取已保存的源项目，`--author` 才会重建两份项目。

## 验证

- Forge 1.20.1 `releaseJar` 通过。发行包包含两项 BIN 文本资源、4 张 PNG、3 个着色器文件及 18 项 OGG 资源。
- JVM 定向测试 24 项通过，覆盖时序、开场跳过、广告互动、徽标连续计数、三语键、压缩资源、Blockbench 导出网格、集团文化运行时和 BIN 资源包。文案检查 0 错误。
- 隔离客户端使用发行包播放简中版本。实测开场 Esc、纠正通告、原界面恢复、指令重播、装备说明、董事长卡结束、骷髅定格及打工奖励回收。互动前后库存相同。首轮客户端暴露 Kotlin 按钮构造时对 Forge 受保护旁白字段的访问，已换为显式旁白回调并确认发行字节码。
- 隔离存档将概率设为 100%，确认在暂缓入职且后续界面关闭后自动播放。读取已保存的 NBT 核对 `seen=1`。同一次客户端测试确认 RGB 片元着色器已加载，原创流式配乐处于播放状态。
- Blockbench 5.2.3 原生加载了骷髅与地牢项目。骷髅有 12 个分组、20 个网格，地牢有 3 个场景网格。两份项目均包含可编辑的材质色板。发行包校验确认墨镜和礼帽使用各自的深色材质，头骨仍参加 RGB 渲染。
- 新版发行包在隔离 Forge 客户端以 1280 × 720 实测。重新进入同一存档时，已保存的标记阻止再次随机播放。通过 Forge 鼠标事件和现有徽标处理器核对第 113 次保持原界面、第 114 次打开演出。减少动效模式走 CPU 着色，关闭集团幽默后预览指令受到拦截。客户端退出码为 0。
