# 寰宇初启开屏渲染审计

## 基线

- 工作区基于 `2381f577`，叠加了已有的品牌资产和加载体验改动。用户提供的是 2560 × 1600 的简中完成帧，GUI Scale 和运行包哈希未知。画面显示 100.0% 与 105 个模组，中央只有参考轨道和接线。
- 隔离实例的旧包 `41548B51161E8C28B919BA6D5479454485B3987E6972CF025B074D88DCF2E2A4` 记录了同类徽记异常，调用栈起点为 `GenesisMark.load(GenesisMark.kt:25)`。

## 问题与处理

| 问题 | 影响与处理 |
| --- | --- |
| 正式徽记在游戏覆盖层缺失 | 旧网格编译器要求 `1024 × 1024`、六层、封闭填充。正式 SVG 为 `512 × 512`，含八层、缩放变换、开放描边与闭合细线。`GenesisMark` 复用 `BrandArtwork` 的 JSVG 图层解释，按覆盖区域生成三角形及抗锯齿边。闭合细线的中空区域保留。 |
| Forge 早期包和游戏覆盖层重复准备同一几何 | 两个制品都取用 `compileEarlyGenesisAssets` 输出的同一份顶点。发布包使用缓冲读取，开发类路径直接通过正式 SVG 构建，便于调试资产变更。 |
| 参考轨道和徽记共用深度测试 | 轨道仅在背景内部做深度遮挡。徽记与星芒作为前景合成，维持正式 SVG 的层叠顺序。 |
| 光效和进度外观 | 字标区保留原有版式。徽记周围加入轮廓光晕、星云丝带、沿轮廓扫光和完成阶段径向施光。进度保留真实计量及成功门槛，未知进度扫光用直接平方计算，避免 GLSL 对负底数 `pow` 的未定义行为。 |
| 两段开屏构图差异 | 早期窗口的徽记焦点、尺寸和进度线位置接近游戏覆盖层。更新绘制间隔为 30 ms 加当帧渲染耗时。减少动效设置在早期服务中也识别新版字段，使用固定构图。 |

### 实现位置

- `BrandArtwork.kt` 与 `GenesisMark.kt` 读取正式 SVG，保留源色、描边宽度、圆角、空洞和图层顺序。
- `GenesisPass.java`、`EarlyGenesisPass.java`、`CompileEarlyGenesisAssets.java` 与 `early-genesis.gradle` 共享构建期网格，独立管理各自的 OpenGL 上下文。
- `mark.vsh`、`mark.fsh` 与 `screen.fsh` 绘制分段构筑、材质高光、星场与可信进度。
- `GenesisMarkTest.java` 将正式 SVG 栅格与静止网格的覆盖对照，检查八层、有限顶点和至少 97% 的交并比。

## 验收

- Gradle 8.8、JDK 21 下执行加载模块和 `BrandArtworkTest` 的定向测试，以及 `earlyGenesisJar`、`releaseJar`。84 项测试中 83 项通过，1 项缺少可选 JEI 优化器夹具而跳过。两个制品中的 `mark.bin` 逐字节相同，包含 37,482 个顶点，SHA-256 为 `56f531ed033e1e3680da8fff28bc65cc835fe1171210748412e92f931df90698`。
- Forge 47.4.16、106 个模组、RTX 4060 Laptop、OpenGL 4.6，1440 × 900、GUI Scale 2、简体中文。首次完整模式从 `gt_shanhai_genesis` 独立窗口进入游戏覆盖层，成功达到系统就绪并进入主菜单。原始帧缓冲证据包括[早期窗口](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/early-stable.png)、[寰宇构轨](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/overlay-formation.png)、[真实加载 91.5%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/overlay-stable.png)与[原生成功后的 100.0%](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/overlay-complete.png)。截图探针只读取帧缓冲。独立窗口和覆盖层与待验 JAR 的安装哈希一致。
- 使用相同的 JAR 和 `universalGenesis.reducedMotion` 再次启动并进入主菜单。早期窗口两张分时截图的徽记与星场区域像素完全一致。资源准备好后，[游戏覆盖层](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/genesis-render-audit-20261203/overlay-reduced.png)使用静止徽记和基础星场，进度继续更新。资源尚未就绪的首帧仍可显示纯色回退。两个测试客户端均已退出。

| 隔离实例使用的 Forge 制品 | SHA-256 |
| --- | --- |
| `gt_shanhai-4.9.5.Alpha.4.jar` | `eea6da13caa270a566c2b6d8bf51300a089bf751b62db92104d12f1e332dea7d` |
| `gt_shanhai-early-genesis-4.9.5.Alpha.4.jar` | `6392fbbe78a8c733b6df1257140dbc3dd66e70118a4ad6ad10578a30c580c55e` |

完成期间的径向光脉冲中段、4K／DPI、其它语言与 GPU、极短启动、异常交接以及关闭截图读回后的对照帧时仍待补验，见[加载体验待办](../../TODO.md#加载体验引擎)。
