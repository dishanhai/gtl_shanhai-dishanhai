# 寰宇联合集团员工终端重构

2026 年 12 月 2 日。适用于 GTSH 4.9.5.Alpha.4、Minecraft 1.20.1、Forge 47.4.16、Java 21、SH-Better-UI 1.0.17 与 SH-Common-Lib 0.4.1。使用 `/shpersonnel` 或控制绑定中的员工服务中心快捷键打开终端。专案延续[员工接入与成长](../personnel-onboarding-20261201.md)及[员工培训与报告续作](PERSONNEL_CAREER_FOLLOWUP_20261202.md)。异步首读、连接回执、动态导航、提示音和分期图表见[员工终端续作](PERSONNEL_TERMINAL_FOLLOWUP_20261202.md)。

## 员工操作

- 新存档欢迎画面使用既有摘星者着色器和集团矢量标识。背景低频更新并随指针轻微偏移。完整演出在实际档案已送达、页面仍空闲时自动进入认证。可随时跳过演出、提前继续或延期。等待、拒绝、读取失败和恢复均有实际连接回执。减少动效或静态质量档位显示静态星空。
- 入职、员工档案、实操、工程履历和服务继续使用原五个入口。导航复用 UUK 焦点和命中几何，选中项高亮。实操标出已处理步骤数，日志中的现场通过、界面观察和跳过继续分列。新公告计数来自当前连接真实送达的公告，在公告页查看后清除。
- 入职页展示实时阶段轨道与当前操作。凭证可展开和复制完整编号，详情显示当前游戏账户、部门、职级、首次接入时间、培训进度与档案格式。员工编号及相应收据来自当前存档的服务器档案。凭证上的星轨、防伪纹样和印章属于展示层。正式身份、培训和工程资格继续由各自原业务校验。
- 宣言正文仍由简中 UKN 原文维护。三语增加六个主题索引、跳转到原章节的链接、对应 SVG 和阅读寄语。原章节与正文保留。选择、复制、私人标记、私人笔记、进度、续读和全屏沿用 UKN 工作台。
- 员工档案直接进入实操凭证、荣誉、年度报告、私人笔记和工程记录。工程履历可按资格、里程碑和荣誉筛选。编年史进一步按已有工程引用筛选，展开记录可查看原始回执和有对应资料的 UKN 工程入口。历史荣誉的达成时间与补录时间独立呈现，勋章可全屏查看。
- 实操显示正在进行的课程与对应目标。暂停后保留实际状态。摘星科技树、结构预览、模拟实训、实际控制器、UKN 和 JEI 使用已有操作入口。界面只对实际可操作的现场控件显示高亮。正式签发动画在收到对应会话的新服务端凭证时播放。
- 服务页可重新核验身份、同步档案、重新载入客户端档案缓存、访问培训记录和知识中枢，并查阅本次打开期间发生的终端异常。不可用的依赖显示实际原因。设置提供动效、文本缩放、声音与背景质量。沿用 UUK 高对比度偏好。

## 数据与运行边界

| 责任 | 代码与变更 |
| --- | --- |
| 客户端布局及会话 | `PersonnelScreen.kt` 使用原 ArchivePane、ArchiveButton、集团品牌与 UUK 模糊。加入阶段、凭证、服务页、真实状态及资料返回时的阅读位置。 `ArchiveDesign.kt` 可在文字前放置矢量图标，可为单个操作设定圆角命中范围。 |
| 场景和采样 | `StarHarvesterBackdrop.java` 复用摘星者背景。完整档位的最长边为 740 像素、24 FPS，均衡档位为 580 像素、12 FPS，高刷新档位为 36 FPS。 `PersonnelScreen.kt` 向既有帧诊断记录终端、着色背景、模糊和控件的阶段样本。 |
| 服务端身份和同步 | `PersonnelService.kt`、`PersonnelProfile.kt`、`PersonnelSnapshotSync.kt` 维护本人身份、状态回执、版本检查、写入及增量。登录初次发送完整档案，`refresh_delta` 协商后发送顶层字段增量。包间基准不含临时路由、错误或动作回执。旧客户端继续接收完整档案。 |
| 恢复及幂等 | 档案不可用时，显式重试允许后台读取经维护恢复的档案文件。在服务端线程、同一档案上下文及同一连接中应用。原损坏或较新版本的档案保留。重复动作返回当前真实结果，已完成步骤及时间不重复写入。凭证签发或结业经过原原子写入路径。写入失败的内存回执进入待同步状态，重新同步确认写入后才显示并播放签发效果。 |
| 现有课程接入 | `PersonnelTraining.kt`、`PersonnelCareerScreen.kt`、`PersonnelProgress.kt`、`StarLifterTerminalView.java`、`StellarResearchWorkspace.kt`、`StellarWorkbench.kt` 使用已加载的真实资料、模拟页面或现场控件。原站点的人员、距离、区块和业务条件继续由服务端检查。 |
| 成长档案 | `PersonnelCareerScreen.kt` 延用真实荣誉、成长报告及编年史，在现有证据基础上新增勋章全屏和工程筛选。年度统计取员工日志中实际归档的记录。 |
| 三语与视觉资源 | `lang/{zh_cn,zh_tw,en_us}.json`、三语 `humanistic_declaration.md`、`guide/shared/blueprints/declaration_*.svg`。`CultureClient.kt` 和 `CultureScreen.kt` 复用公告事件。`GuideCompilerTest.kt`、`PersonnelTrainingPresentationTest.kt` 及员工同步测试校核新路由、图文和凭据合同。 |

普通首次读档仍走 Forge SavedData 的同步登记。异步只适用于显式恢复读取，以及已有的报告汇总。运行时测得的已归档采集记录覆盖首批和阶段推进，历史补录、安全存档分段、REI／EMI 槽位追踪和以太相个人终局凭据的剩余接入条件见[项目 TODO](../../../TODO.md)。

## 验收

使用回环地址、复制的测试世界及隔离客户端。基线与候选版比较采用同样的分辨率、存档种子和采样流程。

- 末次 `build originalResourcesJar verifyModJar --offline` 通过。JVM 共 3,050 项，3,049 项通过、1 项跳过、0 失败。8 项 Rust 测试通过，26 套结构通过。独立核验 Forge 重映射发行包及保留原始资源版。使用 [Forge 发行包](../../../build/libs/gt_shanhai-4.9.5.Alpha.4.jar) 的 SHA-256 为 `f009ac7824eec78245834edb9c410c68cdb9478359ca4559c03d01def6672dd9`。
- 文案检查通过 9,636 项语言键、40 份 UKN 资源及 93 篇 GuideME，0 错误。检查器 6 项测试通过。JVM 验证涵盖宣言原章节锚点、六份主题 SVG、增量字段替换及删除、异常拒写、旧档迁移、档案隔离、课程收据及未落盘时抑制签发反馈。
- 主流程 Forge 实机确认欢迎画面、减少动效、真实身份、宣言独立阅读和确认、签发与初始化、暂停后重连、凭证独立展开与复制、工作台取出真实合成产物后记录培训凭据。其余跳过的现场步骤未取得现场凭据。合成场景使用隔离数据包配方，产物为低压机器外壳。
- 使用末轮归档保护候选 `f009ac78…` 在旧摘星者存档副本实测。原始科研与结构等级收据可用，迁移没有代为授予原档缺少的结构认证。对隔离档案暂时施加 Windows 文件共享锁后，真实签发请求返回拒绝和待归档状态，原文件字节继续保留。释放共享锁并点击重新同步，服务端确认写入，员工编号及原签发时间一致。停机回读 NBT 校核了签发结果。另有[迁移实机截图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/migration.png)与[全屏凭证](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/credential.png)。
- 原配置下第二次重连停在 JEI 运行时注册。线程转储显示 JEIOptimizer 正等待并行索引，工作线程停在 JECharacters 4.6.11 的 `Match.searcher` 调用 `WeakHashMap.put`。停机读取确认员工档案已保存。后半段复测只在隔离实例将 JEIOptimizer 改为顺序 `BATCH`，继续加载 JEI。性能比较使用切换前的同配置数据。
- [全动效欢迎](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/welcome.png)、[认证与宣言摘要](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/authentication.png)、[UKN 宣言读屏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/declaration.png)和 [9 秒交互录像](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/personnel-terminal-20261202/authentication-flow.mp4)取自实际 Forge 客户端。录屏包含打开宣言、返回确认、签发和进入实操，无音轨。

### 1440 × 900 欢迎画面实机采样

同一台 RTX 4060 Laptop GPU 按完整和减少动效各采一段七秒窗口。基线 JAR 的 SHA-256 为 `d4537cdafd5552bfa1e3550b86201786dc0e1cc93c5961c539bd0dea09bb2443`。带终端阶段采样的候选包为 `109d538a3938363e93d0ac96fd4fd1ba84b66d7ddb18f2ecb500132fd6e3e41d`。

| 指标 | 原版完整 | 候选完整 | 原版减少动效 | 候选减少动效 |
| --- | ---: | ---: | ---: | ---: |
| 帧间隔 P95（毫秒） | 13.295 | 13.149 | 11.040 | 10.865 |
| 帧间隔 P99（毫秒） | 15.044 | 18.096 | 11.713 | 11.407 |
| 1% low（FPS） | 36.18 | 14.31 | 81.14 | 86.25 |
| 终端渲染线程 P95（毫秒） | — | 1.605 | — | 0.761 |

候选完整版的背景与模糊 GPU P95 分别为 1.723 和 0.931 毫秒。首次完整动效的慢帧尾部增加，窗口同时包含整合包的进世界工作。减少动效的帧间隔长尾下降。渲染分段数据适用于此次设备与配置，尚需多轮冷启与低端机对照才能建立稳定基线。
