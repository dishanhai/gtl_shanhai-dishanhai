# 摘星者 · 第114号营销事故 · V2

Forge 1.20.1 客户端可以通过 `/shstarharvester preview` 观看。摘星者终端的集团徽标连续点击 114 次可主动播放。符合条件的进档会按默认 10% 抽取，已有客户端配置中的 `probability` 优先。广告中的奖励、职级、广播和数值都是本地演出道具。

## 画面与可编辑资源

| 资源 | 内容 |
| --- | --- |
| [标题 SVG](../../src/main/resources/assets/gt_shanhai/textures/gui/culture/skeleton/marketing_title.svg) | 三语轮廓、金属渐变、内外描边、裂纹与厚阴影。开场冲击约 430 毫秒，后续流光按 UUK 时钟采样。 |
| [装饰 SVG](../../src/main/resources/assets/gt_shanhai/textures/gui/culture/skeleton/marketing_trim.svg) | 皇冠、高爆印章、装备边框、金翅膀、集团旗帜、绿火光晕、按钮和双向火环。 |
| [骷髅 Blockbench](blockbench/star-harvester/skeleton_dancer.bbmodel) | 16 个关节组，含独立的骨盆、脊柱、胸腔、礼帽和两侧脚。 |
| [地牢 Blockbench](blockbench/star-harvester/crypt_courtyard.bbmodel) | 双扇铁闸、透视石阶、两层后方拱顶及四盏远处火焰。静态照明烘焙在地牢贴图中，客户端添加低强度雾气、动态绿光和火星。 |
| [资源编译入口](../../build.gradle#L1024) | `compileGtsTextAssets` 光栅化两套 SVG，将透明图集写入 `catalog.bin`。图集经现有资源包以常规纹理路径提供给客户端。 |
| [模型导出](gen_skeleton_models.py) | 将已保存的 Blockbench 项目导出为 GSH2 网格 BIN 和地牢 PNG。 `--skeleton-only` 可单独快速导出骨骼。 |
| [声音和标题生成](gen_skeleton_opening.py) | `--fonts` 从 Noto Serif SC／TC 可变字体（SIL OFL 1.1）更新标题轮廓。 `--audio-only` 生成配乐与效果音。Windows SAPI 生成原创广告的三语配音。 |

## 骷髅舞蹈时间线

开屏后 180 毫秒切入标题，500 毫秒装备入场，1.5 秒三人从台阶升起。约 2.5 秒提交原创配乐播放指令，同时把本帧定为第 0 拍。约 3.5 秒主按钮可操作。音轨每 32 拍循环，编舞每 64 拍循环。

| 拍点 | 动作 |
| --- | --- |
| 0–8 | 叉腰扭胯，脚部接地，随拍点头和独立抖帽。 |
| 8–16 | 连续屈膝，脊柱和胸腔反向补偿。 |
| 16–20 | 两侧交替抬腿，非摆动腿使用固定的脚踝目标。 |
| 20–24 | 双向滑步，脚部与移动台位一起滑移。 |
| 24–26 | 三人同时停下，转向玩家。 |
| 26–28 | 两侧忘记动作，中央继续跳。 |
| 28–32 | 两侧加速追上拍点，延迟逐渐归零。 |
| 32–36 | 三人恢复合舞。 |
| 36–48 | 中央独舞，两侧停下观看。 |
| 48–52 | 三人合舞，为摔倒演出预留站位。 |
| 52–55 | 全员同拍倒地。 |
| 55–58 | 全员重新站起。 |
| 58–64 | 交替抬腿，接回开头循环。 |
| 34 秒无操作 | 转入坐姿休息，输入恢复后接回当前拍点。 |

两侧表演常规采样偏移 ±0.095 拍，约 ±39.6 毫秒。同步定格和倒地走共同拍点。十连点定格优先于循环动作。中央的片元颜色由网格绑定姿态的三个空间坐标计算，运动时色带随骨骼走。帽子和墨镜保留各自材质。

## 装备特效演示

光柱、法阵、紫电和展开金翅膀衬托 8 个真实物品模型。左侧是摘星者采集、装甲、磁体和梁组件，右侧是归墟的两种矩阵及两种连接模块。悬停装备框时暂缓模型摆动，悬停槽位会放大对应模型。点击装备框触发一次模拟掉落。点击主按钮触发全屏金币和装备喷落。所有展示栈从注册物品创建，+999 和稀有度由画面绘制。

福利左右各有 UUK 滚动状态和独立裁切，鼠标滚轮停留在当前列表。展示包含空想级采集器、无限并行体验卡、董事长体验卡、自选恒星兑换券、宇宙所有权碎片、集团终身加班豁免券、归墟至尊体验资格、永久带薪休假体验卡（有效期0.1秒）。滚动、剩余时间条、领取和回收均在当前画面运行。

## 彩蛋事件清单

事件占用同一条提示通道。更高优先级可以替换当前提示。装备悬停说明在舞台中段，事件提示在画面底端。市场部撤回结束后切入集团公告。

| 事件 | 触发 | 优先级 | 冷却 | 单场上限 |
| --- | --- | ---: | ---: | ---: |
| 骷髅投诉 | 第 3、13 次点中央骷髅 | 3 | 12 秒 | 2 |
| 外包员工讨薪 | 第 5 次点中央骷髅或空闲 26 秒 | 4 | 18 秒 | 2 |
| 董事长体验 | 点击董事长按钮 | 5 | 6 秒 | 2 |
| 董事长撤职 | 1.45 秒董事长任期结束 | 7 | 6 秒 | 2 |
| 装备虚假宣传 | 悬停装备区 1.45 秒 | 3 | 12 秒 | 2 |
| 爆率造假 | 连续操作装备或印章 3 次，间隔不超过 460 毫秒。每 6.7 秒另有 23% 随机检定。 | 4 | 16 秒 | 2 |
| 三人定格 | 第 10、20 次点中央骷髅 | 6 | 10 秒 | 2 |
| 高爆印章脱落 | 点击印章 | 5 | 15 秒 | 2 |
| 福利到账 | 点击福利面板的领取按钮 | 5 | 4 秒 | 4 |
| 福利回收 | 虚假奖励到账 1.15 秒后 | 6 | 4 秒 | 4 |
| 神装大爆 | 按下并在主按钮金属圆盘内释放 | 9 | 单次 | 1 |
| 广告紧急撤回 | 主按钮演出约 2.28 秒后 | 10 | 单次 | 1 |

挂机 20 秒以上或印章落下 6 秒内，主按钮文案变为「代领加班费」。半透明集团水印置于中央门楣。低动效选项固定火环和雾气，减少粒子与法阵采样，CPU 插值保留中央骨架色带。连续慢帧也会触发同一降级路径。

## 纠正公告文案

V1 公告介绍第 114 号项目来源，末尾提示市场营销部正在接受内部调查。V2 的台词以玩家已看到的虚假福利和广告撤回为上下文，并加入演职人员劳动合同附注。 [简中](../../src/main/resources/assets/gt_shanhai/lang/zh_cn.json) · [繁中](../../src/main/resources/assets/gt_shanhai/lang/zh_tw.json) · [英语](../../src/main/resources/assets/gt_shanhai/lang/en_us.json)

> 检测到未经授权的集团宣传内容。  
> 第114号营销实验项目已被紧急终止。  
> 请勿相信挂机赠送恒星、击杀骷髅获得科研点或免费晋升董事长的宣传信息。  
> 相关市场营销人员正在接受入职培训。  
> 感谢您的理解，员工。  
> ——寰宇联合集团·品牌管理委员会  
> 三名骷髅演职人员已获得正式劳动合同。

## 动画与音效同步

- PCM 解码验证命令为 `python -B technical-docs/universe-united/gen_skeleton_opening.py --verify-score`。单声道 22,050 Hz，294,000 个样本，32 拍循环长 13.333333 秒。解码后逐拍与原鼓音相关检测，最大偏差 0.771 毫秒。
- JVM 验证实际提交播放指令的那一帧成为第 0 拍，随后第 24 拍定格和第 52 拍倒地。音频设备的端到端物理延迟需通过独立音频采集测量。

## 性能和资源占用

- 地牢 `960 × 540`，标题图集 `1000 × 420`，装饰图集 `1024 × 544`。以 RGBA8 基层纹理计算，专属纹理合计约 5.71 MiB。原版物品模型和纹理共享游戏资源。
- GSH2 网格包含 16 个关节组、7,672 个三角面，BIN 399,364 字节。三人共用同一份网格，每人只提交可见朝向的三角面。低效果略过细节组。
- 发行包的三张图像合计 880,124 字节，其中两套 SVG 派生图集在 BIN 中占 404,326 字节。20 个单声道 OGG 合计 379,109 字节。底层资源包保留图集的编码字节，开屏关闭会卸载它们的 GPU 纹理。
- 场景全量模式最多同时生成 66 个环境粒子、34 个装备火星、28 个金币和 4 个掉落模型。网格共用一个专用着色器，光效使用图集和批次几何。开屏自身无需分配离屏缓冲。
- 退出广告阶段时关闭动画轨道、释放三张专属纹理和网格／Shader，停止广告音轨并清空待处理事件。退出通告时再停止信号音。

实测使用 i9-14900HX、RTX 4060 Laptop GPU 和原整合包依赖。每组取客户端 `FrameTimer` 最近 240 帧，耗时包含游戏场景和其他客户端工作。1600 × 1000 全效果样本出现约 59 毫秒的长帧。降低动效后 1024 × 768 样本的 P95 为 14.39 毫秒。两个样本同时改变了分辨率与效果设置。

| 场景 | GUI Scale | P50 | P95 | P99 |
| --- | ---: | ---: | ---: | ---: |
| 打开广告前，1280 × 720 | 2 | 9.82 ms | 18.77 ms | 24.85 ms |
| 全效果，1280 × 720 | 2 | 19.07 ms | 27.51 ms | 34.35 ms |
| 全效果，1600 × 1000 | 4 | 20.65 ms | 29.61 ms | 59.36 ms |
| 减少动效，1024 × 768 | 2 | 9.42 ms | 14.39 ms | 15.83 ms |

## 构建与资源校验

- JDK 21、Forge 47.4.16、Minecraft 1.20.1、SH-Better-UI 1.0.17。完整实机验收版本的隔离 Gradle `releaseJar` 构建通过。该发行包、重新混淆产物和安装到验收实例的副本 SHA-256 相同，为 `a0e314824d84b468fda741b3b8b9c70caea6c8c7816a0f44b49d64f716419847`。
- 30 项 JVM 定向测试通过。检查时序、脚踝接地解算、按钮曲面命中、事件优先级和限次、徽标计数、动画退出、三语键和发行包的 BIN 图集。开屏测试 12 项，文化事件和资源包测试 18 项。
- 10% 概率调整后重新构建了发行包。使用包内 Forge 配置验证，缺省值和新生成配置均为 `0.10`，原来保存的有效值继续优先。
- `python -B .github/check_guidance_text.py` 检查 9,823 个语言键，报告 0 错误。

## 离屏渲染截图

从 Forge 客户端主渲染目标直接提取 PNG。实机资源语言为简中，覆盖三种窗口分辨率和 GUI Scale 2／4。独占全屏和音频设备端到端延迟没有实机样本。

| 分辨率 | 相片 |
| --- | --- |
| 1280 × 720 | [正常开屏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/opening-1280x720.png) · [装备说明](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/equipment-tooltip-1280x720.png) · [装备掉落](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/equipment-drop-1280x720.png) |
| 1600 × 1000 | [正常开屏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/opening-large-1600x1000.png) · [三人倒地](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/ensemble-fall-1600x1000.png) · [金币和神装](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/jackpot-1600x1000.png) · [纠正公告](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/brand-correction-1600x1000.png) |
| 1024 × 768 | [减少动效](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/marketing-114-v2/reduced-motion-1024x768.png) |

## 正常退出与强制跳过

三次从正式客户端指令启动，验收驱动记录 32 条通过检查。八个展位解析出注册物品，中央 RGB Shader 正常链接，原创配乐在 Minecraft 声音管理器中处于播放。主按钮圆外点击被拒绝，按住拖出圆盘再释放可以取消。领取和掉落前后库存一致。 [验收脚本](../../src/test/kubejs/skeleton_opening_v2_acceptance.js) · [实机结果](verification/marketing-114-v2/runtime-results.txt)

- 正常退出实测点击开始打工、播放掉落和信号中断、进入纠正公告。原配乐已停止，网格已释放，关闭通告后回到原员工终端页面，开屏音频总线清空。
- 强制跳过实测在播放期间和首帧按 Esc。第一次按下即停止广告，第二次跳过纠正公告并归还控制权。减少动效模式使用 CPU 骨骼着色。验收客户端退出码为 0。
