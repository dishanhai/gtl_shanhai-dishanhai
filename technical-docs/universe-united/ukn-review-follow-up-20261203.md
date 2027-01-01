# 知识中枢界面审视修正

## 范围与基线

覆盖 Forge 1.20.1 的 `/ukn`、控制器运行记录和档案图谱。源码基线为 `master` 的 `2381f577` 与工作树已有改动。视觉参照沿用[文明档案发行包截图](verification/worldview-20261203/ukn/README.md#最终发行包实机验收)，其中宽屏为 1440×900、GUI Scale 2，窄屏为 960×540、GUI Scale 3。参照发行包 SHA-256 为 `C7A5F2BAD45F57CA5E4BCF3AD6244C568566F1690812E295BD18B7BF909D329E`。

## 修正

| 范围 | 行为 | 实现 |
| --- | --- | --- |
| 档案检索 | 精确、模糊、标题和私人笔记命中先应用档案筛选，再限制显示条数。公开正文命中仍参与完整的候选档案计数。 | [ArchiveGuidePage.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)、[GuideLibrary.kt](../../src/main/kotlin/com/dishanhai/uge/GuideLibrary.kt) |
| 搜索与分栏 | 取消搜索恢复发起控件、所在模块和侧栏状态。分栏拖动显示吸附后的栏宽，释放提交，Esc 取消。分栏线和焦点描边提高亮度。 | [StellarEngineeringArchive.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEngineeringArchive.kt)、[ArchiveDesign.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveDesign.kt) |
| 图谱 | 窄屏用一排常用工具，次级工具可从菜单访问。两个文明概览在低缩放下绘制可点击地标。窄屏全图时让出小地图区域。详情可聚焦，方向键、翻页键、Home 和 End 可滚动。 | [KnowledgeGraphScreen.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScreen.kt)、[KnowledgeGraphScene.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/KnowledgeGraphScene.kt) |
| 字体 | UKN 通过 SHBUI 已加载的 PingFang SC 字形测量和绘制正文、控件、搜索输入与图谱。缺少系统字体时沿用 SHBUI 的 `mp_ui` 字体资源。字体样式随文字传给原版与 ModernUI 的文字引擎，图标按组件指定的字体资源绘制。 | [KnowledgeTypography.java](../../src/main/java/com/dishanhai/gt_shanhai/client/guide/KnowledgeTypography.java)、[GuideResources.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/guide/GuideResources.kt) |
| 背景 | 归墟档案保留专属材质。背景着色器控制环境层，档案阅读与减弱动效使用静态环境。 | [GuixuMaterials.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/client/gui/guixu/GuixuMaterials.kt) |
| 目录与专案 | 本页目录排在右栏开头，私人笔记、关联档案与档案资料可展开。集团和产品的关联入口同时显示本地化名称与型号。 | [ArchiveGuidePage.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchiveGuidePage.kt)、[ArchivePages.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt) |
| 运行记录 | 全局搜索定位保留现有时间范围和筛选，目标卡内显示定位来源。目标超出当前范围时标明范围、筛选数量和检索词。 | [ArchivePages.kt](../../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/ArchivePages.kt) |

三语语言资源补充了栏宽、图谱工具和记录定位提示。沿用已有档案、产品和运行记录数据。

## 验证

- Forge `compileKotlin`、`releaseJar` 和 `verifyModJar` 通过。JAR 校验覆盖 1,785 个必要类与 14 个 Mixin 设置，候选 SHA-256 为 `AB66915D556CE787A678EE6F3351716D5E4EB8FDF3A5BB4D07FEEA6A1C8EFF5F`。
- UGE 与知识中枢客户端辅助逻辑共 55 项 JVM 测试通过。检索回归见 [GuideContinuationTest.kt](../../src/test/kotlin/com/dishanhai/uge/GuideContinuationTest.kt) 中，涵盖候选超过 30 条时的范围内精确命中和纠错命中。
- 文案检查覆盖 8,956 个语言键、106 份 UKN 资源和 93 篇 GuideME 页面，0 个错误。文案检查器的 6 项测试通过。
- Forge [文明档案夹具](../../src/test/kubejs/worldview_archive_acceptance.js)增加搜索焦点回归和窄屏图谱详情的键盘操作检查。


## Forge 客户端实机

最终候选使用 Forge 47.4.16、JDK 21.0.11、SH-Better-UI 1.0.18、SH-Common-Lib 0.4.1 和 Skija 0.143.17 Windows 原生伴生包。客户端在隔离存档通过 30 项断言，随后完成存盘和退出。确认选中的字体资源为 `sh_better_ui:system_pingfang`，带显式字体样式和走 UKN 默认字体的文本测量一致。夹具等待旧档案关闭及窄屏尺寸生效后才发送下一条指令。[断言日志](verification/ukn-review-20261203/client-assertions.txt)

- 1440×900、GUI Scale 2 验证档案与世界线总览，搜索取消后恢复到原输入框，并验证图节点打开对应档案。[宽屏档案](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-archive-wide.png) · [世界线总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-worldlines-wide.png)
- 960×540、GUI Scale 3 验证一排工具、窄屏初始总览、无小地图遮挡、键盘聚焦及 Home／End 滚动。截图确认「桥」与「门」的单字地标正常绘制。[窄屏总览](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-cosmology-narrow.png) · [节点详情](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-cosmology-focus.png) · [125% 文本档案](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/ukn-review-20261203/worldview-archive-narrow-font125.png)
- 早期隔离副本的同版 SHBUI 缺少编译期所需的 Tooltip 类，另缺 Skija 原生伴生包。切换到配套运行 JAR 并补齐伴生包后完成最终实测。
- 待验收包括控制器真实运行记录的筛选外定位、归墟环境开关、窄屏繁中与英文，以及图谱悬停提示对邻近地标的避让。已列入 [TODO.md](../../TODO.md#全域知识中枢-v2)。
