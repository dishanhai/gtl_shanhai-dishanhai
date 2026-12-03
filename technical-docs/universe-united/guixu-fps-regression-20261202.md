# 归墟档案与世界场景帧时排查

2026-12-02，Forge 1.20.1，Java 21，RTX 4060 Laptop GPU。

## 现场记录

- 档案封面的截图读数为 16 FPS。原实例在 09:40:44–46 仍连续提交世界黑洞透镜，窗口分辨率为 2560×1601。封面背景本身也在绘制独立的黑洞和白洞。
- 世界截图前一秒，黑洞合成矩形覆盖整个 2560×1601 窗口。09:40:57 的渲染器读数为 GPU 34.66 ms、渲染线程 28.79 ms。GPU 时间包含世界颜色、深度拷贝及黑洞合成。09:40:46 内置服务端同时记录落后 88 tick。
- 事后采样时同时有多个整合包进程运行。两份 12 秒 JFR 捕获了 JEI 初始化和 KubeJS 工作线程，采样时原截图实例已经退出，无法据此归因截图瞬间的整机 CPU 占用。

## 改动

- [GameRenderer 注入](../../src/main/java/com/dishanhai/gt_shanhai/mixin/ShanhaiBlackHoleGameRendererMixin.java)在纪念档案为当前屏幕且没有加载覆盖层时，关闭该帧的原版世界与 HUD 绘制。档案有覆盖整个窗口的不透明底色。正常屏幕渲染和世界 tick 保持原流程。
- [世界黑洞合成](../../src/main/resources/assets/gt_shanhai/shaders/core/guixu_blackhole.fsh)将同一像素的视线和投影深度传给光学合成及背景采样。吸积盘、阴影、前景遮挡和素材使用原参数。
- [归墟主机诊断日志](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/hostfx/GuixuHostFxRenderer.java)通过五秒节流检查后才格式化参数和准备藏块对账。[全息面板](../../src/main/java/com/dishanhai/gt_shanhai/client/renderer/hostfx/HostFxGlassArText.java)记录一次启动自检完成，切换主机或复位时重新测量。

## 定向验证

- 用工程现有开发 JAR 和 Forge 映射编译三个改动的 Java 类。运行归墟 AR、主机渲染和档案集成测试，61 项通过。Forge Renamer 完成这三个类的生产映射。
- 2560×1601 OpenGL 探针各预热 32 帧，记录稳定、接近和掠视三条路线各 72 帧。三张输出图的 RGB 逐像素相同。两轮运行期间系统负载有变化，GPU 数字用作离屏记录。
- `world-moire` 与 `grazing-depth` 探针通过。前景边界拒绝的采样点保持原色，最大红通道误差为 0/255。偏轴视角下，近景遮住黑影，远景仍可见黑影。

| 机位 | 原 GPU P95 | 改后 GPU P95 |
| --- | ---: | ---: |
| 稳定 | 20.068 ms | 17.591 ms |
| 接近 | 26.224 ms | 21.581 ms |
| 掠视 | 17.668 ms | 13.872 ms |

- 工作区完整定向构建在 `StellarEngineeringArchive.kt` 的 `commandBounds` 坐标和宽高访问处报错，发生在 `compileKotlin` 阶段。客户端对照仅用原实例 JAR 和本次局部改动构成隔离候选包。

## Forge 客户端验收

以原存档的独立副本启动 Forge。Java 探针对实际界面入口计数。采样窗口为 2560×1601，设置的帧率上限为 120。

前台测试在 `kubejs:void` 验证世界继续运行和切屏恢复，黑洞中心为空。档案打开后的 12 秒内，世界渲染为 0 次，世界时间前进 240 tick，封面整帧 P95 为 9.126 ms。关闭后 6 秒内恢复 607 次世界渲染。

在原截图所在的 `kubejs:flat` 先面向归墟控制器，确认主机发布中心后再移到截图附近。世界黑洞以 `lens-after-composite`、`depth=ok` 绘制，合成矩形占满画面。此次窗口失焦。世界整帧 P95 为 41.948 ms，全屏透镜在稳定片段的 GPU 读数约为 29–39 ms。档案打开后 12 秒内世界渲染为 0 次，世界继续 240 tick，关闭后 6 秒内恢复 166 次绘制。

同次运行中，世界窗口结束前取 14 条 CPU 样本，档案窗口结束前取 10 条。游戏进程占整机 CPU 的中位数分别为 7.39% 和 1.27%，两段整机中位数分别为 62.77% 和 32.55%。这组数据对照同一候选包的两个运行阶段。近景世界仍有明显渲染开销，正式包的前台帧时 A/B 待补。
