# 山海人文墨线图标库

## 范围与基线

原入口保持不变，副本存放于两个命名空间的 `editorial_icons`。SHBUI 基线为 `d60bda70`，GTSH 为 `9bbbc1fb` 加当时的工作树，已包含终端和公告改动。启动绘制前以原 SVG 文件生成 16 单位、模拟 2 倍缩放的接触表，位于本地 `build/ink18/{sh,gt}-baseline-16x2.png`。这是离线基线，未启动游戏。SHBUI 的 539 个原图标源和 GTSH 资源目录中原有的 438 份 SVG 哈希均无变化。

| 图标目录 | 条目 | 处理 |
| --- | ---: | --- |
| SHBUI | 539 | 与原目录同名，含键帽与手柄符号 |
| GTSH 终端、JEI 和摘星者 | 160 | 保留相对键，组合图提供概括图标 |
| 摘星者研究 | 177 | 108 个研究键、40 个操作、24 个示意图索引和 5 个材料格 |
| 工程及 Tooltip | 55 | 10 个 omega、6 个工程符号、39 个提示图形 |
| 公告 | 13 | 按 SHBUI 的操作键复用同义图标 |

合计 944 个可寻址条目，同一含义允许共用轮廓。品牌套图、背景、装饰、蓝图正文与字库不属于这套控件。图标无法代替原多格图集的布局、节点绑定或技术图纸。现有页面未切换，旧图集、文本、译名、权限及交互不变。

## 调用与维护

在本次构建的 SHBUI 中使用 `com.dishanhai.sh_better_ui.client.gui.display` 下的独立 API。GTSH 继续按原版本引用 SHBUI，未增加强制 API 依赖，旧的同版本发行件不一定有新类。将目录保存在客户端视图或静态字段中，禁止每帧加载。

```java
private static final EditorialCatalog INK =
        EditorialCatalog.load(GTDishanhaiMod.class, "gt_shanhai");
```

```java
EditorialIcons.draw(gui, INK, "ultimate_terminal/asteria/pick", x, y, 24,
        EditorialIcons.Palette.DARK, elapsedMs, preferences);
```

动效从操作发生时开始计时，560 ms 后停在终帧。省略末两个参数即静态绘制。可通过 `INK.names()` 获取键，通过 `INK.svg(key, false)` 获取静态 SVG 的绝对类路径。JSVG 静态读取需跳过浏览器 CSS，详见 SHBUI 的 `docs/EDITORIAL_ICONS.md`。加载器优先调用 Shader，不需要解析 SVG 或创建图标纹理。

编辑 `tools/editorial-icons` 下的路径源，使用相邻 SHBUI 的共享编译器。若位置不同，给生成命令追加 `--shbui` 和对应源码根目录。常规 Gradle 打包直接读取生成结果。

```sh
python -B tools/editorial-icons/export_gt.py
python -B tools/editorial-icons/export_gt.py --check
python -B ../SH-Better-UI/scripts/editorial/specimen.py --gt . --out build/ink18/index.html --zip build/ink18/Editorial-Icons.zip
```

## 2026-12-18 验收

- GTSH Forge 1.20.1 的 `fullTest` 通过，JVM 4423 项含 6 项跳过。文案校验零错误。`releaseJar verifyModJar` 通过，`build/libs/gt_shanhai-5.0.Alpha.7.jar` 包含工作树其他改动。SHA-256 为 `cd7f878de6fb67cf2ceea87d9cb1de8abff517c6022d07312b203f859c1db25f`。
- SHBUI Forge 1.20.1 的 `test devJar verifyLibraryJar` 通过，2575 项含 7 项跳过。运行包 `build/libs/sh_better_ui-forge-1.20.1-1.0.18.jar` SHA-256 为 `22c297c4ab67480fc39d1011588901c0513795c1cc21b881829bcb4595582888`。四个加载器产物均核对了 1078 份新 SVG 及笔画数据。
- SHBUI NeoForge 1.21.1、26.1.2、26.2 的定向图标测试及 JAR 校验通过。全量测试各有 5 项字体相关失败。1.21.1 包含 Forge 测试预期排除的字体，两个 26 模块的字体测试找不到相对路径文件。未更改字体或断言。
- 两个 Forge 成品包的 1888 份 SVG 均经 JSVG 2.2.0 静态解析和绘制，逐对核对终帧。RTX 4060 离屏验证了 944 个图标的 16、48 px 起始、中段、终帧。与 SVG 相比，单图平均 alpha 差最大为 6.79% 和 1.86%。944 份独立片元源码分别编译链接通过。26 系列仅验证替换游戏矩阵导入后的着色器链接和产物，尚未实测渲染管线。
- Chrome 离线图谱检查涵盖筛选、键盘选择、SVG 和 WebGL 回放、下载、明暗切换、减少动效和 320 px 窄屏。
- 待验收：授权的独立游戏客户端中查看 GUI Scale 2、4 下的键帽和工程小图，核对 F3+T、旁白、高对比度、减少动效、资源包共存、26 系列图形后端及密集绘制开销。未部署。
