# 摘星者科技树与实训引导

Forge 1.20.1 的验收入口为摘星者主控 → 全屏科技树 → 科技或认证详情，以及全屏科技树 → 工程实训 → 综合工程实习。对照工作区基线提交为 `2381f5772b8a`，含已有未提交改动。用户提供的两张全屏对照图为 2560 × 1600 简体中文，GUI Scale 未知。三张补充图展示了 T4 运算模块的认证与备料详情。

## 搜索

在正式科技树和课程内的模拟科技树输入名称、节点 ID 或名称加阶段。输入「运算T4」可找到「运算模块 · T4 认证」。候选显示当前会话状态，数据足够时补充前置、点数差额或待升级组件。支持方向键、回车和鼠标选择。选择后才定位画布并打开详情。科研收益仍从选中节点详情读取。

简中课程说明将「恒星核心矩阵」改为「星核矩阵」，繁中做对应修正。旧称作为搜索别名保留。英文现有名称为 Stellar Core Matrix。搜词和界面逻辑见 [StellarResearchCanvas.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchCanvas.kt) 与 [StellarResearchGuidance.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchGuidance.kt)。

## 认证与实训

- 认证详情首屏给出一个推荐动作。工程实际等待供料且有备料读数时显示「查看备料」。可定位的前置节点或组件提供对应跳转。覆盖率和达标组件缺口使用选中认证的实时读数。
- 满足的条件默认折叠。已经通过的「满足任一条件」分组内，未采用的分支可在展开时查看。搜索联想和认证提示只使用当前路径仍有效的卡点。
- 综合工程实习默认给出目标和目的页。初始指引为「前往『结构诊断』。扫描待修复结构，确认初始异常」。扫描事件更新进度。课程总览和已完成步骤可分别展开，主动提示仍按原课程规则计分。
- 科技树详情栏可拖动左边缘调宽度。实训任务栏在并排布局拖动分隔线调宽度，在底部布局拖动上边缘调高度。拖动中按 Esc 可恢复原尺寸。

界面改动见 [StellarResearchWorkspace.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt) 和 [StellarTrainingDesk.kt](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarTrainingDesk.kt)。新增界面文案采用现有三语资源，认证和实训分别沿用各自的同步读数与进度事件。

## 验证

- Forge 定向 JVM 回归 57 项通过。覆盖搜索词排序、旧称、满足任一路径后的条件树过滤，以及研究工作台、认证和实训会话。
- `python -B .github/check_guidance_text.py` 检查 9,337 个语言键、106 项 UKN 资源与 93 页 GuideME，报告零错误。
- `releaseJar` 已完成。候选为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`，`verifyModJar` 已核对必要类和 Mixin 配置。
- Forge 47.4.16 隔离客户端安装同一候选，SHA-256 为 `ECDBA9DA41E17E82B5A23E8262C4936F4F01E31D9A71A4DE57252117B4B44DEB`。简中、GUI Scale 4，在 1920 × 1080 和 1120 × 940 分别检查分栏和底部任务栏布局。21 项不同断言通过，涵盖键盘与鼠标接受候选、旧称、默认折叠与展开、实训扫描推进、两种拖动方向、Esc 取消，以及窄窗拖动后五项终端操作完全可见。客户端退出码为 0，集成服正常存盘并停止。[实机日志](../tmp/stellar-research-guidance-20261204/verified.out.log)
- 实测夹具中的 T4 运算模块已满足条件，缺料推荐在 Ω 项目上观察。用户原图中 T3 存档的 T4 组件缺口、繁中与英文窄窗、系统输入法预编辑和专服只读角色仍待复验。1120 × 940、GUI Scale 4 时，旧实训页脚按钮的部分长标签依然会截断，可悬停查看完整标签。见 [TODO](../TODO.md)。

[正式搜索与备料推荐](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/search-completion.png) · [折叠认证条件](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/certification-folded.png) · [实训简短指路](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/assessment-direction.png) · [模拟搜索](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/simulated-search.png) · [窄窗任务栏](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/assessment-compact-resize.png)
