# GTSH 世界观扩展专案

本次扩展以用户确认的逐光剧情为历史基准。五个结局保留独立世界线，GTSH 的原创延伸从「桥与门」承接《逐光：星火》，经对冲纪元进入寰宇联合时期。设定规范列出各项证据边界，包括旧编年与新主历史的关系、拂晓陈述、桥的物理承载和未知事项。[世界观基准](WORLDVIEW_CANON.md) · [三语术语及机构对照](WORLDVIEW_TERMINOLOGY.md)

## 交付范围

| 入口 | 内容与改动 |
| --- | --- |
| 全域知识中枢 → 文明历史 | 简中、繁中和英文各 22 篇公开档案。包括七篇原创短文、最高宪章、无限演化宣言、永久标语，以及来源有别的阵营陈述、理论推演和待研究记录。[简中目录](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/worldview_index.md) |
| 世界线与宇宙拓扑 | 使用既有 UGE 流程图和 UUK 图谱交互。两图共 27 个节点，支持检索定位、放大、平移、键盘操作及档案跳转。大撕裂的回边连回共同起点。12 张原创 SVG 用于图谱说明和历史档案，其中壁垒几何只用 24 个示意单元。[矢量资源](../../src/main/resources/assets/gt_shanhai/guide/shared/blueprints/worldview) |
| 集团文化 → 隐藏科研档案 | 四条历史通信在既有回执提交后获得阅读资格。档案按玩家及所在存档保留，可反复打开。公开索引只解释访问方式；正文和事件规则由 EECC 编译。[通信入口](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/worldview_transmissions.md) |
| 工程、培训和观星台 | 摘星工程联系首次对冲的供给缺口，归墟保留黑洞、白洞、双视界的实验边界，原初及以太相保留实际装置和成功结算的含义。科技树、Jade、物品说明、入职、荣誉和观星台沿用已有入口，增补世界观文案、选读链接及证据口径。[摘星](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/star_lifter.md) · [归墟](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/guixu.md) · [原初](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/primordial_omega_engine.md) · [以太相](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/aetherophasic_engine.md) |

待研究事项新增七项理论研究方向。时序、星火、信息与意识、创世、文明连续性、超宇宙桥接和宇宙规律均列出研究对象及待核验条件。[三语档案的简中入口](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/worldview_open_questions.md#research-directions)

## 档案构建

公开档案清单按稳定文档 ID 验证三语正文、来源、世界线、可见性、相关档案和图示引用。目录收录共同起点、各平行分支及 GTSH 延伸；权限不参与来源判定。默认发行资源使用既有 `GTC1` 和 `GTM1` BIN，构建执行回读比较。原始资源版保留 Markdown、JSON 和语言文件供编辑。知识中枢沿用已有重载工作线程、文档缓存、渲染布局及 SVG 生命周期。[清单](../../src/main/resources/assets/gt_shanhai/worldview/catalog.json) · [构建检查](../../src/build/java/ValidateWorldviewCatalog.java)

隐藏档案正文、三语词条和规则存入原有 EECC 分区。客户端只有在服务端同步档案授予记录后才显示内容。BIN 降低直接查阅和普通搜索的便利性；发行包中的资源可以被分析和还原。

## 服务端回执与旧存档

| 档案 | 授予所需信号 |
| --- | --- |
| 来自蓝星的留言 | 通过现场工程认证 |
| 无数世界线中的回声 | 摘星科研实际消耗研究点 |
| 希望仍在 | 首次核验该站点的全部结构与系统认证 |
| 星火仍在燃烧 | 摘星研究站点进入完整有限科技树状态 |

四条规则均使用玩家范围、确定触发和单一档案授予。自动科研在员工离线或远离站点时，按实际结算为站点负责员工归档。异步认证核验通过时可以记录发起认证的员工。旧存档可依据此前已保存的文化回执恢复资格，并保留原回执的游戏刻。缺少历史回执时，按后续真实事件授予。历史回看只读，现有科技树、认证、配方与入职状态沿各自原协议保存。员工报告继续显示有证据的数据，尚没有把普通历史档案浏览计入员工存档。

## 验证记录

文案和引用检查覆盖 8,922 个语言键、106 份知识中枢资源和 93 页 GuideME，共 0 项错误，规则测试 6 项通过。12 张 SVG 通过目标版本的生产解析器载入并取得有效尺寸，诊断为空。独立图谱测试检验三语引用、拓扑关系、检索深链接和 UGB 往返。[文案检查](verification/worldview-20261203/guidance.log) · [SVG 生产解析日志](verification/worldview-20261203/svg-loader.log)

Forge 编译经过 JDK 21 和项目的 Gradle 8.8 入口。44 项定向测试全部通过，覆盖知识图谱、员工流程、文化事件、归墟档案及通信的解锁、隔离、重复提交和存档恢复。最终版资源修正后再次运行 4 项世界观专项测试，全部通过。共享输出在并行构建期间出现一次 ZIP 读取中断。最终运行包取已通过 EECC 校验的重混淆输出，复制到 `build/worldview-release` 后独立核验。原始资源版使用同一运行代码，两份包的 4,639 个类文件逐一比对一致，所有 ZIP 条目通过 CRC 检查。[定向测试结果](verification/worldview-20261203/targeted-results.json) · [最终专项测试](verification/worldview-20261203/final-worldview-tests-rerun.log) · [重混淆与共享输出日志](verification/worldview-20261203/package-recheck.log)

22 个公开档案在三语中全部通过 UGE 预编译，共得到 66 个 UGB。发行 JAR 内三语档案正文、SVG 和 EECC 与当前源文件或编译产物逐字节比对。原始资源版公开的文档和档案清单也通过比对。[UGB 日志](verification/worldview-20261203/ugb.log) · [冻结 JAR 内容与哈希](verification/worldview-20261203/packaging.txt) · [冻结包 EECC 验证](verification/worldview-20261203/eecc-frozen.log) · [原始资源版构建](verification/worldview-20261203/original-resources-final.log)

Forge 47.4.16 简中客户端加载冻结包及隔离存档，23 项交互断言通过。两张图的插图均通过客户端原生加载检查。实测覆盖 1440×900、960×540、125% 文本、键盘定位、缩放、拖动取消、观星台往返及焦点恢复。隔离存档保存完成，测试 JVM 正常退出。[Forge 客户端验收与八张截图](verification/worldview-20261203/ukn/README.md)

## 性能与资源体积

| 资源 | 修改前工作区产物 | 本轮构建产物 | 变化 |
| --- | ---: | ---: | ---: |
| `markdown.bin` | 506,996 B | 705,328 B | +198,332 B |
| `catalog.bin` | 516,801 B | 525,971 B | +9,170 B |
| `lang.bin` | 1,387,359 B | 1,395,067 B | +7,708 B |
| `easter_eggs.bin` | 196,098 B | 201,338 B | +5,240 B |
| Forge 发行 JAR | 35,793,758 B | 36,421,003 B | +627,245 B |
| 原始资源 JAR | 36,125,455 B | 36,808,200 B | +682,745 B |

参考产物取自开始前的本地 Forge 构建。最新 JAR 还吸收了工作区同期的观星台改动，整包差值覆盖两个工作范围。EECC 独立检查量测 48 次热读取。旧产物平均 1.53 ms，新产物两轮平均 1.74 ms 和 2.39 ms。堆保留估计值分别为旧产物约 560 KB、新产物约 564 KB。读取与堆估计均受构建负载及缓存状态影响。新图谱在旧发行包中没有同输入基线。实机对照使用相同主机上的既有图谱，原生 GPU 占用和长期内存趋势待复测。
