# 设计与验收归档

[返回项目首页](../README.md) · [构建指南](development-delivery.md) · [浏览归档快照](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519)

这里收录了早期设计、离线交付包、预演和实测记录。链接固定在 [`6f91a8c2`](https://github.com/dishanhai/gtl_shanhai-dishanhai/commit/6f91a8c2e79d94e89c955b8fc369a2641c42a519)，与 `gt_shanhai-v5.1.0` 标签指向同一提交。每次实测对应的版本和环境以原报告为准。安装游戏请使用[发行页](https://github.com/dishanhai/gtl_shanhai-dishanhai/releases)。

## 设计稿与离线包

| 项目 | 历史文件 | 当前工程 |
| --- | --- | --- |
| 裂陨 | [初版材质](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/Asteria-Pack) · [初版 ZIP](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/Asteria-Pack.zip) · [R2](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R2)（[ZIP](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/Asteria-R2.zip)） · [R3](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R3)（[ZIP](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/Asteria-R3.zip)） · [R4](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R4) | [R5 设计](../design/asteria/R5/README.md) · [实建蓝图与制作输入](asteria-mining.md) |
| 举星者 | [完整设计包](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/Heliolift.zip) · [轻量设计包](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/Heliolift-Lite.zip) | [结构与材质](../design/heliolift/README.md) · [轻量版](../design/heliolift/Lite/README.md) |
| 世线板 | [材质与预览包](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/worldline-boards/Worldline-Boards.zip) · [新旧对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/worldline-boards/preview/Before-After.gif) · [新版动图](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/worldline-boards/preview/Worldline.gif) | [逐帧材质与说明](../design/worldline-boards/README.md) |
| 物品与方块材质 | [替换前的 GTSH 与 KubeJS 原件](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/assets/%E5%A4%87%E4%BB%BD/%E6%9D%90%E8%B4%A8%E6%9B%BF%E6%8D%A2-01a2bb14) · [ME 贴图候选](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/staging/me_stellar_stock_texture_sequences) | [材质归属与迁移](kubejs-base-coin-handoff.md) |

### 动态预演

- **裂陨**　[双环全景](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/ASTERIA.mp4) · [采掘跟拍](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/capture.mp4) · [绕矿体一周](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/ore.mp4) · [指挥桥平台](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/GTSH/bridge-v3/platform.mp4) · [原始校验清单](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/asteria/R5/SHA256SUMS)
- **举星者**　[环绕视角](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/heliolift/Orbit.mp4) · [轻量版环绕视角](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/heliolift/Lite/Orbit.mp4) · [原始校验清单](https://github.com/dishanhai/gtl_shanhai-dishanhai/blob/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/heliolift/SHA256SUMS)
- **千载星辰**　[星核与光球双视角](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/design/millennium-stellar/11-stellar-motion.mp4) · [交互设计](../design/millennium-stellar/README.md)

## 验收截图与录像

| 主题 | 原始资料 |
| --- | --- |
| 举星者 | [世界实录与终端](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/heliolift) · [星空背景](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/heliolift/sky) · [转场与选景](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/heliolift/sky-picker) |
| 坠星天矛 | [展示与分段施工](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/starfall-spear) |
| 混沌演算 | [天体及渲染对照](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-phase3-evidence) · [终端界面](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-terminal-ui-20261212) · [信号](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/chaos-computation-signals-20261212) |
| 轨道设施 | [V5.2](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/evidence/v5.2) · [V6](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/evidence/v6) · [Forge 材质对照](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/chaos-computation/orbital/material-review/forge) |
| 归墟 | [工作台与双视界](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-workbench) · [纪念页](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/guixu-memorial/verification) |
| 寰宇联合 | [开屏、知识中枢、培训与界面验收](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification) · [开屏概念片](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/genesis-opening-concept/fire-of-the-stars.mp4) · [入职终端](https://github.com/dishanhai/gtl_shanhai-dishanhai/tree/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/personnel/onboarding-terminal/evidence) |

## 离线查阅

核对当前的[裂陨清单](../design/asteria/R5/SHA256SUMS)或[举星者清单](../design/heliolift/SHA256SUMS)时，请在新检出的 Git 工作树中进入清单所在目录，执行 `sha256sum -c SHA256SUMS`。Git 会按仓库规则还原文本换行。直接下载的源码 ZIP 中，文本换行可能与校验清单不同。

在包含该提交的本地仓库中，可按原路径导出文件夹。下面的命令会生成包含裂陨 R4 原稿的 ZIP，无需切换分支。导出其他资料时可替换末尾的路径和输出文件名。

```bash
git archive --format=zip --output=asteria-r4-archive.zip 6f91a8c2e79d94e89c955b8fc369a2641c42a519 design/asteria/R4/
```
