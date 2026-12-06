# GTSH 项目协作规则

## 终端命令

- Windows 上，搜索、Git、构建和测试的终端命令统一交给 Git for Windows 的 Bash 执行。
- Codex 终端沿用默认启动器。命令写成单次调用 `& 'C:/Program Files/Git/bin/bash.exe' --noprofile --norc -c 'git status --short'`。把管道、重定向和连续操作都写在 `-c` 参数内。Bash 脚本中的 ASCII 单引号在外层写成两个，例如 `-c 'git grep -l -F -- ''摘星者'''`。
- 在 Codex 的 `/hooks` 中审查并信任本仓库的 `PreToolUse` hook。启用后，Windows 上不符合该启动格式的终端调用会在执行前被拒绝。遇到启动失败时，先报告错误并检查 Git for Windows 的安装路径。

## 构建与验收

- 使用 [开发交付流程](technical-docs/development-delivery.md) 选择 Forge 主模组或 NeoForge 指南的构建入口。打包、回归、实机与部署分别记录。
- 视觉改动动手前记录原版提交、入口、GUI Scale 和基线画面。使用实际加载的候选 JAR 复验，并将待验收项保存在受版本控制的专案文档中。

## 用户可见文本

- 新增或调整知识中枢、科技树、实训、结构认证、设备、Tooltip、Jade、通知及翻译时，先阅读[叙事与写作规范](technical-docs/universe-united/NARRATIVE_STYLE_GUIDE.md)、[世界观与术语](technical-docs/universe-united/WORLDVIEW_TERMINOLOGY.md)和[指引与工程文档规范](technical-docs/universe-united/GUIDANCE_CONTENT_STANDARD.md)。
- 正式操作使用「您」或省略主语。组织和实训称「员工」「新入职员工」，重要文明叙事称「联合者」。致谢、关怀和文明寄语可用「你」。这些称谓与权限和职级无关。兼容性说明可使用准确的游戏术语，私人笔记和用户内容保留原文。
- 依据已确认世界观与运行结果写作。禁止杜撰机构、权限、贡献、完成记录、诊断或链接。按真实状态区分模拟、预览、现场操作、服务端核验及归档。改写文本时保留设备逻辑、条件、数值、稳定 ID、动态参数、链接和富文本结构。
- 新增致谢沿用统一资源和事件机制。完成致谢由成功回执触发，重试致谢由实际重新开展触发。按事件选择署名和展现级别，重要文书引用可核验的贡献记录。
- 官方叙事与交互遵循[人文宣言](technical-docs/universe-united/HUMANISTIC_DECLARATION.md)、[文明核心价值观](technical-docs/universe-united/CIVILIZATION_VALUES.md)、[技术与工程伦理](technical-docs/universe-united/TECHNOLOGY_ETHICS.md)和[人文关怀文案规范](technical-docs/universe-united/HUMANISTIC_CONTENT_STANDARD.md)。尊重个体尊严、选择、劳动与时间，允许质疑、暂停、另行探索及退出。宣言公开自由阅读，关怀可关闭，离线状态不能作为催促返场的理由。简中 UKN 是宣言正文的唯一原文来源，内容及译文保持相同立场。
- 提交前运行 `python -B .github/check_guidance_text.py` 和受影响的项目测试，并逐条审阅上下文、语义、三语版式和交互。项目专案应记录修正范围、原文与新文、未确认设定及验证结果。
