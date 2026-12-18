# GTSH 5.0 发布说明与主菜单公告

## 内容与分发

[README](../README.md) 原来指向 4.9.4 协议 23 的附件并写明内置 Kotlin for Forge。新版介绍 5.0 的千载星辰、裂陨、生产计划和升级操作。本次验收的预发布构建是 5.0.Alpha.7，协议 48（同名的 `fcb66e78` 源码为协议 46），Kotlin for Forge 由双端独立安装。正式发布前用最终 JAR 的清单复核构建名、协议、前置和整合包底版。没有预设发布日期、附件名或新标签。

[5.0 发布稿](../docs/release/gt-shanhai-v5.0.0.md) 使用仓库相对路径展示动图。粘贴到 GitHub Release 时，将横幅改为已发布提交下的原始文件地址，或用 GitHub 上传的附件地址。版本记录使用实际发布构建。4.9.5 正式标签为 `gt_shanhai-v4.9.5`，协议 34。原本只在本机配置目录中的[长稿](../docs/release/gt_shanhai-v4.9.5.md)保留了配方、问题链接和贡献者署名，游戏内改为操作摘要，保留归墟断供后果。

[公告目录](../config/gt_shanhai/changelog/)随整合包的配置分发。将 `Update-5.0.0.md` 和 `Update-4.9.5.md` 放入客户端 `config/gt_shanhai/changelog/`。SH Common Lib 0.4.1 按文件名中的三段版本排序，5.0 显示为最新，4.9.5 在「历史更新」中。不要打包 `changelog_seen.txt`。公告阅读器采用中英两段正文，繁中沿用中文段落。无需修改共享库或存档。

## 公告：星空排版

- [星空着色器](../src/main/resources/assets/gt_shanhai/shaders/core/announcement_print.fsh)在图案生成时调低正文区域的亮度。标题、目录和页脚直接绘制在星空上，无玻璃板和背板采样。5.0 沿用千载星辰、银河和裂陨，历史公告沿用月夜。高对比模式使用原生纯色界面。
- 仅在 GTSH 外观页将「液态玻璃（默认）」和「通透液态玻璃」显示为「静夜（默认）」和「繁星」。沿用共享库的三档设置和保存回执，不迁移已有配置。没有改变已读文件、关闭动作和历史公告内容。
- [公告标题](../src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/AnnouncementTypeface.java)仅在 ModernUI 验证本机宋体可用且支持标题全部字符时选用该字体，其他情况沿用原字体。标题在分行前测量，搜索、复制和链接共用正文坐标。目录序号由可见行及起始索引计算，不写入原文。
- [操作图标](../src/main/resources/assets/gt_shanhai/shaders/core/announcement_icons.fsh)沿用原有 13 个槽位和动画时间，另加星轨标题印记。小尺寸优先保持链环、经线和铃口的间隙。未改共享库的图标目录或其他界面。

原任务在含其他工作区改动的隔离 Forge 客户端中，核验了宽窄屏、章节跳转、搜索、语言切换、历史、高对比与减少动态效果。这些画面不是本 PR 独立构建的实机记录。繁中仍有部分共享控件回退为英文。此处不改 5.0 或 4.9.5 的公告原文。

## 手绘印刷动效

[片元着色器](../src/main/resources/assets/gt_shanhai/shaders/core/announcement_print.fsh) 直接计算深空星野、星系旋臂、星环、陨石、流星和纸张网点，沿用现有二维顶点程序。没有贴图采样。手绘编辑插画为横幅，两个局部特写为章节图标。每秒 10 帧，48 帧循环。使用 Python、ModernGL、Pillow 和 OpenGL 3.2 或以上环境，在根目录执行 `python -B .github/artwork/5.0/render.py` 可重建三个 GIF。仅 Markdown 使用 GIF。

[客户端绘制](../src/main/java/com/dishanhai/gt_shanhai/client/gui/AnnouncementPrint.java)通过现有公告面板钩子接入。宽屏在快捷链接与搜索栏之间绘制，窄屏缩至标题右侧。空间不足、高对比度或着色器不可用时省略插画。减少动效或关闭公告动画后保持静帧。插画不接收输入，原正文、目录及已读文件由共享库管理。升级共享库时需重新核对标题高度、两行按钮尺寸和搜索框位置。

## 验收记录

- 初始检出 `530e58c5`，另有未提交改动。README 原版离线预览位于 `build/release50/before.png`，远程徽章未加载。开发期间工作区另有赞助模块提交，游戏基线以实际加载包为准。
- Forge 47.4.16 隔离基线使用 5.0.Alpha.7，SHA-256 为 `1cd568332c5178e6765a7b2dcb317bc2982fec3d675f25bd92ed56d8ee81785d`。主菜单未读公告入口，简中，2560 × 1600，GUI Scale 4。使用本地 5.0 排版样张和原 4.9.4 历史记录，在 `build/release50/qa/base2/screenshots/` 保留原图。已确认切换英文、返回历史和打开旧版。
- [专项测试](../src/test/java/com/dishanhai/gt_shanhai/client/gui/ChangelogCompatibilityTest.java)覆盖公告解析、目录顺序、已读记录、面板钩子和标题栏避让。文案检查使用 `python -B .github/check_guidance_text.py`。
- 星空动效首轮使用已构建的候选，仅替换本次公告片元着色器。核对 97 个依赖和实际加载来源后，简中客户端首次弹出 5.0，切换英文和回看 4.9.5 成功。两个时刻的横幅像素有变化。截图在 `build/release50/qa/run1/screenshots/`。
- 完整重建期间，另一路工作中的 `AsteriaFirmament` 缺少 `GL_BLEND_COLOR` 导入。该处在工作区更新后全量构建恢复。使用 `build/release50/qa/run2/` 的繁中客户端和减少动效设置复测，横幅同一区域两帧无差异。SH Common Lib 0.4.1 在繁中环境显示英文按钮，1440 × 1000、GUI Scale 4 下的 4.9.5 页第二行「简体中文」和「Announcement Appearance」位置重复。GTSH 仅在这两版公告重建控件时检查同坐标同宽按钮，将重叠的后一个按钮移到空闲右列。
- 修正版通过 Forge 1.20.1 的 `releaseJar fullTest`（FULL_NATIVE）。JVM 4,414 项通过，5 项 OrbitalTerminalLifecycleGlTest 跳过，零失败。Rust 19 项、Node 12 项、Python 66 项通过，文案检查零错误。测试和打包含工作区同期改动。主包为 `build/release50/forge/libs/gt_shanhai-5.0.Alpha.7.jar`，SHA-256 为 `0eccf189e8100159fc41e7c65d38a560bc3cc46df438273a372c26af2477db17`。JAR 中公告着色器与源文件一致。两份公告配置另放在 `build/release50/GTSH-5.0-changelog.zip`。
- 修正版在 `build/release50/qa/run3/` 完成繁中客户端复验。实际加载的 JAR 与上述构建逐字节相同，两份公告也与源文件一致。主菜单首次打开 5.0，切换英文，经历史更新打开 4.9.5。2560 × 1600 下减少动效的横幅区域两帧一致。在 1440 × 1000、GUI Scale 4 下，第二行两按钮左边界分别为 16 和 182，宽度均为 162。以坐标点击左侧切回中文，右侧进入外观设置。截图和事件在 `screenshots/` 与 `capture.json`，临时客户端均正常退出。
- 推送前将中英文的协议 48 明确限定为本次预发布构建。下述待验收项及公告措辞微调未再启动客户端复验。待验收项包括读屏、高对比度、第三方字体和正式整合包分发。未发布 GitHub Release，未部署正式实例。
