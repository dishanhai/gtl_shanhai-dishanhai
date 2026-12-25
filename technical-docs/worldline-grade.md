# 世线板等级字

## 验收基线

开发起点为 master 的 b907bfa357ccfdfc26fadf413520dc3580cac8da，工作区已有其他改动。基线使用既有 Forge 1.20.1 客户端包 5.0.0，SHA-256 为 `651a1cd9fb52153fd2135f7dff715184ef4f35e3e709c9351201d4744c253212`。该包与开发起点未做源码等价认定。

隔离环境在 1920×1080 的原版三行箱子界面放入 16 阶世线板、红石、钻石和两组堆叠物。GUI Scale 4 与 2 各 15 帧，见 `build/wlq9/baseline/game/screenshots/wl-4-80.png` 和 `wl-2-160.png`。改动前的 KJS 图标将等级色与暗边直接画在 16×16 的格子里。

## 渲染与资源约定

`client/renderer/item/WorldlineGrade.java` 使用 Forge 客户端模型烘焙事件，仅处理 `dishanhai:wl_board_<tier>#inventory` 的 16 个指定模型。保留物品变换和原绘制层，另加两个在烘焙期生成的正反面。多层、自定义渲染器和立体模型沿用原有绘制。没有调整全局物品渲染、配方、注册脚本或服务端代码。

`textures/gui/worldline_grade.png` 纵向排列 16 个 16×16 单元，顺序与 Java 中的 TIERS 相同。单元只取物品图左上 11×5 范围内的字面，暗边和芯片始终由 KJS 提供。若资源包改变字形或位置，需同步更新图集。板体的 16 帧继续使用 6 tick 插值，等级字流光每 2.4 秒扫过一次，相邻等级错开 0.15 秒。字面按像素着色，自发光。减少动效、高对比度、缺少图集或着色器注册失败时保留原贴图上的静态字。

`shaders/core/worldline_grade.json` 与 `worldline_grade.fsh` 复用现有 `star_lifter_tooltip.vsh` 的位置和 UV 透传。独立图集存放 390 个字面像素，其余透明。逐像素检查了新旧 16 阶各 256 帧的字面及阴影。KJS 同步目录仅替换 16 张 PNG，保留 16 个动画配置。

## 构建

Forge 47.4.16，Minecraft 1.20.1，JDK 21。候选 `build/wlb9/candidate/gt_shanhai-5.0.0.jar` 的 SHA-256 为 `5614225901bc7c1308369a06f166e173e82f9a256b0a454314e8ac3e1bd5a8e5`。包内含工作区既有改动。先运行 `releaseJar verifyEasterEggPackaging fullTest -PgtStructureBackend=FULL_NATIVE`，随后单独运行 `verifyModJar` 检查新包。后者单独指定现有包，不依赖打包任务，并行调度可能提前读取旧包。

构建和独立验包均通过。JVM 4667 项通过、6 项跳过、0 项失败。Rust 19 项、Python 70 项、KJS 12 项及 30 个结构检查通过。记录见 `build/wlb9/candidate/pack-test.log`、`verify.log` 和 `totals.json`。

## 隔离实测

同一工作区改动前构建的对照包 SHA-256 为 `0e5fad5692b2b254d406e73fc0fd2c6499257cdbd6fd5bc2c2dcd84bba28d708`，仅用于检查包内容。对比两个构建产物，原有 10119 个文件解压后字节相同，新增三个类、片元程序、程序配置和字形图集。打包过程压缩了 PNG，解码后 RGBA 完全一致。

在独立的简中客户端中核对了模组加载来源及全部 32 份 KJS 资源。实机对照见 `build/wlq9/{baseline,candidate}/verify.json` 和对应的 `game/screenshots`。每档缩放在约 2.8 秒内各取 15 帧，间隔约 200 毫秒。

| 检查项 | GUI Scale 4 | GUI Scale 2 |
| --- | --- | --- |
| 基线有变化的字面像素 | 0 / 390 | 0 / 390 |
| 候选有变化的字面像素 | 390 / 390 | 390 / 390 |
| 同一候选开启减少动效 | 0 / 390 | 0 / 390 |
| 静态区域出现额外动态的像素 | 0 | 0 |
| 字面最大单通道变化量 | 155 | 154 |

截图取样折算回物品的原始 16×16 网格。用同一顶点和片元程序离屏渲染 2400 个毫秒相位，再对每张截图的所有字面像素整体匹配相位，最大单通道误差为 1 / 255。红石和钻石无颜色变化，两组堆叠数字可读。基线和候选在关闭时各有一次 ModernFix 的 BufferBuilder 警告，未归因于本次改动。

在独立副本中回读到 `reducedMotion=true`、`highContrast=false`，两档缩放各 15 帧均为静态等级字。见 `build/wlq9/reduced/verify.json`。三轮客户端均退出 0。基线和普通候选日志均有整合包既有报错，未发现本着色器加载失败。

## 同阶套件材质复验

后续版本只更新了桌面 KJS 的 16 张板体贴图。LV 到 OpV 参考 GTCEu 1.4.4 的同阶力场发生器，MAX 参考 GTLcore 1.2.3.3-fix5，ULV 与 ET 分别取电压线圈和永恒催化剂。保留原有等级字、投影、透明轮廓、四根引脚和动画配置。

以先前的 `build/wlq9/candidate` 为对照，沿用同一 SHA-256 的 GTSH 5.0.0 候选包、入口和窗口设置。新版 `build/wlq9/kit10/verify.json` 记录 GUI Scale 4 和 2 各 15 张截图，16 阶字面均有动态，静态区域无额外变化，红石与钻石对照未变。对应的 `board4.png` 和 `board2.png` 为容器裁片。测试进程退出 0，桌面 32 份资源与隔离副本逐文件相同。本轮未复跑减少动效组。

## 最终选版

用户指定的 1408×1408 对照图与 `WL-Shader-16x.gif` 第一帧的全部 RGB 像素相同。桌面 KJS 在备份后恢复到 `build/wlq9/candidate` 验收使用的板体版本，16 张原始透明 PNG 和 16 份动画配置逐文件一致。已复核 256 帧，未更改着色器或替换实例 JAR。套件试稿仅保留作对照。

## 待验收

JEI 翻页、手持、掉落物、第三方光影、资源重载及高对比度还需单独验收。未替换日常实例 JAR。
