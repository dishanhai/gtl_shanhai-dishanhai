# 摘星者现代化提示与认证条件排版

入口为 Forge 1.20.1 摘星者主控 → 科技树 → 结构认证 → 认证节点的详情栏。基线工作区提交为 `2381f5772b8ac1f406366d01052bf8c823758fc2`。对照使用本次请求中的简体中文 T4 运算模块认证截图，原画面的安装包与 GUI Scale 未知。

## 现代化工程

- 原文「T4 现代化 · 执行中 · 已升级 0 步」会在工程已启用但未施工时出现。工程区改为显示施工对象、目标结构等级和覆盖率、累计步骤、供料来源及服务器最近一批的等待原因。缺少可用材料时显示「等待施工」，并提示检查制造科技与备料清单。暂停、完成与目标过期各提供对应的下一步。
- 等待原因取自服务器已执行的判断，涵盖结构可用性、站点所有者与施工权限、运行阶段、可用材料与制造条件、可施工组件及批次提交结果。材料项是面向下一阶段的查看者库存报价。施工批次依实际工程目标与所有者核验。该读数随新批次、暂停、新工程或卸载更新。
- 等待原因通过 `evolutionEngineering.projectWait` 同步，和现有工程存档、累计进度及操作报价使用独立字段。客户端与服务端均更新至此次构建后，可查看详细原因。

## 认证条件

- 「实时工程条件 · 实测 / 要求」改为「实时认证条件 · 实测 / 门槛」。分组标题保留任一、全部、至少及否定规则，并显示分组实际判定。子条件沿用判定树顺序和缩进。条件名称、判定、实测和门槛分别排版，未达到时显示差额。覆盖率差额使用百分点。
- 条件跳转和故障定位跟随对应条目。下一阶段备料、组件读数、历史回执和认证档案各有区段。原先位于操作前的档案编号、用途与阶段概览放在末尾。
- 简体中文、繁体中文与英文使用同一组动态参数。实训沿用条件排版，工程施工提示只在现场出示。

## 涉及文件

- [认证详情及操作](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt)
- [批次等待原因](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java) · [终端同步数据](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionTerminalData.java)
- 语言文件 [简体中文](../src/main/resources/assets/gt_shanhai/lang/zh_cn.json) · [繁体中文](../src/main/resources/assets/gt_shanhai/lang/zh_tw.json) · [英文](../src/main/resources/assets/gt_shanhai/lang/en_us.json)

## 验证

- Forge 定向 JVM 回归 58 项通过，覆盖认证、现代化批次、终端操作反馈及实训会话。已重新混淆候选并通过 `verifyModJar`。
- `python -B .github/check_guidance_text.py` 检查 9,152 个语言键、106 项 UKN 资源及 93 页 GuideME，报告零错误。
- 在隔离 `SHDT-TierRoundTrip` 的 Forge 47.4.16 客户端安装候选 JAR，SHA-256 为 `55172ce3fc85fe0af60a1270df843a3f1be9b1fa47ce9e4d1446c41142557df1`。简体中文、1920 × 1080、GUI Scale 4。首轮客户端等待断言超时。细化缺料判断后，复验通过实际缺料状态、详情栏暂停、恢复后重新获得等待原因，以及切换到 T4 运算模块并滚动到条件区。客户端退出码为 0，集成服正常存盘并退出。[实测日志](../tmp/stellar-cert-readout-20261203/candidate.out.log)
- 条件组、实测门槛以及暂停状态已逐项检查截图。等待状态在客户端同步断言中通过，打开过渡中的截帧有裁切。[T4 运算模块条件](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-cert-readout-20261203/certification-conditions.png) · [现代化暂停](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-cert-readout-20261203/modernization-paused.png)
- 待复验项已记入 [TODO](../TODO.md)，包括繁中及英文窄窗版式与独立服跨玩家同步。
