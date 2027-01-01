# 千载星辰 · 工程终端与科研工作台

[打开交互稿](index.html)　[工程总览](01-home.png)　[星域科技图](02-star.png)　[工程架构图](03-engineering.png)　[结构升级](04-upgrade.png)　[恒星演变](05-star-preview.png)　[缺料停工](06-material.png)　[星核调谐](07-tuning.png)　[六级整机](08-final.png)

[作业](09-job.png)　[输入输出](10-io.png)　[控制](11-control.png)　[紧凑窗口](12-compact.png)　[窄屏列表](13-narrow.png)

**简中交互设计稿，待确认。** 打开本目录的 `index.html` 时，保留相邻目录中的 `../millennium-console/atlas.js`。独立版 `build/ms-tech/millennium-workbench.html` 可离线打开。预演使用本地示例，所有读数、扣料、回执与原面板入口均为模拟。切换左下场景会重置本次操作。模型旋转和装配需要 WebGL 2。

## 试用顺序

1. **工程总览**。默认是Ⅲ级。左栏选择页面，主视口可拖动、滚轮缩放和隔离已建壳层。右侧分别显示恒星、作业、研究，点击小标题可收起。底部三项读数直达相关页面。点击顶部工况可检查条件。按 Ctrl+Enter 切换工作台尺寸，Alt+1 至 Alt+8 切页。
2. **科技树**。默认星图从外向内汇入星核，横向工程图从左往右看。两图共享 13 个节点、15 条依赖、三条支路与同一份选择。点左栏聚焦支路。双击节点放大，拖动画布、滚轮缩放，点「全局」复位。按 / 搜索「氚分离」，可查看还缺的批次并定位到合成配方。点击「下一项」在可研究项之间切换。每次进入科技树会切换已有星空。
3. **结构升级**。选「双路回热」查看每批燃料变化，再点「同步建造」核对第四壳层。底部六级可直接预览，实际等级以顶部状态为准。第 1、4、7、10、13 项研究触发结构升级，支路汇合点不固定触发升级。本次示例为第 7 项，需 72 点，工期 60 刻，完工后启用防护。
4. **施工与调谐**。选择「施工缺料」或「放置受阻」，可从 28 / 60 刻继续。选择「Ⅴ · 最终研究」可预演星环重构和极区设备。选择「Ⅵ · 调谐」可比较不同方案下的下一批参数。按 Esc 返回上一步，F6 切换原面板预演，G 查看 GT 读数。
5. **日常工作**。六个工作页保留 20 个子页。进入「配方核对」，从配方差额定位到实际方位的燃料仓。运行控制中的停机与切换模式保留确认和延迟回读。终端偏好可调整动效、透明度、声音与背景。

## 对照与边界

以本轮起点 `6e10a39c` 加已有改动和[上版总览](../millennium-console/01-home.png)、[上版结构升级](../millennium-console/03-upgrade.png)为基线。原游戏入口为主机总览、控制 → 科技树 → 结构升级。上版实机记录为简中 1920 × 1080，GUI Scale 2 / 4，见上一版 README。本次没有改动 Forge 界面。

- 摘星者参考来自仓内早期 Forge 实拍。总览参考 4.9.6.Alpha.3 的 `build/local/stellar-fx-1212/terminal-final/screenshots/terminal-overview.png`，1920 × 1080，GUI Scale 2。研究界面参考 [GUI Scale 4 节点详情](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/stellar-research-training-guidance-20261204/certification-folded.png)。宽屏排布核对了 `StellarWorkbenchLayout`、`StellarWorkbench`、`StellarResearchWorkspace` 与 `StellarResearchGraphRenderer`。研究视图采用当前千载星辰的淡紫色已研究标记，金色外环表示选择。
- 使用项目内摘星者导航和按钮 SVG、三款研究节点底板、千载星辰的六种材料纹理、13 个专属研究图标、既有交互音效、三张项目星空和已确认的恒星与整机模型。Three.js 许可在图集与单文件中保留。
- 预演仅使用本机观测数据。摘星者的恒星研究点、工程认证、采集与共鸣逻辑均未移入。终端尺寸、检查器和工具按钮为浏览器交互方案。正式接入仍需按 UUK 与原生菜单核对槽位、服务端回执、权限、档案异常、三语排版、真实 GUI Scale、旁白和减动效。
- 验证入口为 `build/ms-tech/workbench-qa/` 下的 `work-check.cjs`、`tech-check.cjs`、`size.cjs`、`proof.cjs`。前两项分别检查日常流程和模拟研究，尺寸检查覆盖 320 × 700 至 1920 × 1080 的 13 个窗口，单文件检查验证离线加载、视图切换、搜索、拖动、缩放和六阶段模型。小于 640 像素宽时节点改为列表，依赖在详情中查看。截图由浏览器在减少动效模式下生成。
