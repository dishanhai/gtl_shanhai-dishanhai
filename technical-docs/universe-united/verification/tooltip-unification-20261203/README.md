# Tooltip 实机验收

验收使用 Forge 1.20.1、JDK 21 和复制出的整合包存档。旧版与候选均从同一处物品栏和同一台摘星者终端进入。截图由 Minecraft 帧缓冲区直接保存。精确详情使用夹具中的 50 位整数，复制后逐字符比对，并还原验收前的剪贴板。

| 场景 | 证据 |
| --- | --- |
| 原始终焉引擎 | [原版渲染](omega-before.png) · [Ω 工程材质](omega-after.png) |
| 摘星者 | [默认档案](dossier-overview.png) · [控制节点外壳](control-shell.png) |
| 后续恢复原版预览 | [实机页眉](star-lifter-original-preview-header.png) · [恢复记录](star-lifter-preview.md) |
| 分页与按键基线 | [旧版 GUI Scale 4](pagination-before.png) · [新版首屏](pagination-after.png) · [下一页](pagination-next.png) · [最新英文包 GUI Scale 2 首屏](english-first-page.png) · [英文下一页](english-dossier.png) |
| 720 × 420 窗口 | [窄窗分页](dossier-narrow.png)。可以完整看到面板边缘，面板仍占用部分物品栏与配方浏览区域。 |
| 操作、图标、状态与诊断 | [操作说明](terminal-action.png) · [禁用原因](terminal-disabled.png) · [图标](terminal-icon.png) · [状态](terminal-status.png) · [诊断](terminal-diagnostic.png) |
| 超长恒星储量 | [悬停读数](terminal-value.png) · [精确详情](terminal-exact.png) |
| JEI | [从摘星者终端打开的实际配方页](jei-recipe.png)。 |
| Jade | [摘星者控制节点外壳](jade-world-target.png)。原有部门页脚已合并，图中仍可见第三方浮层与 Jade 上沿的重叠。 |
| 性能 | [帧时、CPU、GPU、分配、堆与显存采样](performance.md) |

分页检查在 Shift 层触发 Minecraft 的真实按键事件。输入消费取 Forge 事件返回值，显示结果由截图确认。最终实机在各延迟 245 ms 后分别触发 PgDn 与 PgUp，两次均切页。指针移动至其他槽位后，在下一次渲染前触发 PgDn，事件正常放行。禁用案例在隔离客户端暂时停止向终端提供 JEI 运行时，复原后退出。

简体中文与英语均有实机证据。切换语言的夹具在重载整合包资源时耗尽 Java 堆，英文改用独立实例启动。三语版式已有定向测量测试，繁体中文实机重载仍待验证。
