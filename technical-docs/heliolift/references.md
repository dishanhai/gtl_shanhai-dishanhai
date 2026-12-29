# 举星者的图像、视频与光谱数据

[返回 GTSH 举星者说明](../heliolift.md) · [蓝图和材质的制作记录](../../design/heliolift/README.md#来源与制作记录)

GTSH 终端将现场观测与原作资料分开。光谱、选址和下表数值只供对照，不参与 Minecraft 的建造检查、恒星占位、供电或矿物结算。

## 工坊图像

Elowiny 等人的 [Gigastructural Engineering & More](https://steamcommunity.com/sharedfiles/filedetails/?id=1121692237) 在巨构清单中列出 Star Lifter。Lex 与 Chaincat 的 [Star Lifters 独立版](https://steamcommunity.com/sharedfiles/filedetails/?id=1091233084) 说明它已并入《更多巨构》。下表采用合并后的开发版数据。

- [正面原图](https://images.steamusercontent.com/ugc/863988249676358616/6A2367B348E65B7397BB5F7BA98E35BDE2C50CEC/)适合核对球壳、外环之间的径向连接和灯位。
- [斜视原图](https://images.steamusercontent.com/ugc/863988249676358178/5F4FD3A8A35092D28C940D6C30D585E48285C453/)适合核对前景环带怎样遮住球壳，以及远侧环带在哪里露出。

本次核对了两张 1600 × 900 的工坊原图。正面可见前景纵环切过亮带，斜视可见远侧环带在球壳后消失。终端按 GTSH 蓝图绘制真实外露面，近侧遮挡随视角变化。物品提示和 Jade 共用简化的环壳徽章。此页只提供出处和观察提示，未收录第三方图像、视频或模型。

## 视频索引

本次核对了哔哩哔哩公开页面的作者、标题、分集与时长。按[项目已有的画面记录](../heliolift.md#画面参考)定位到前两部视频，实际查看了第一部的预览分镜和约 00:54 的完工近景、第二部约 00:36 的建造片段。后两部仅作索引。

| 作者 | 视频与定位 | 时长 | 可供复核的内容 |
| --- | --- | ---: | --- |
| 爱迪の书架 | [群星 更多巨构3.X 详解 · P27 举星者，00:53](https://www.bilibili.com/video/BV1Vf4y137p4/?p=27&t=53) | 01:01 | 暗色球心、蜂巢边缘的断续亮带与前景外环。另有[公开预览分镜](https://bimp.hdslb.com/videoshotpvhdboss/431018825_d70ccb-0001.jpg)。 |
| 漫谈ABC | [群星巨构之举星者，00:35](https://www.bilibili.com/video/BV1PWEXzpEEF/?t=35) | 01:53 | 建造阶段的裸露恒星，抽取束从恒星向接收端收窄。 |
| ZyR1237 | [超级巨构：举星者 · P10](https://www.bilibili.com/video/BV1h4411F72x/?p=10) | 02:46 | 补充分集，未指定镜头。 |
| bili_316178999 | [抽取恒星质量——举星者（Stellaris）](https://www.bilibili.com/video/BV1cX4y1K7dP/) | 01:12 | 补充短片，未指定镜头。 |

## 第五阶段的月度参考值

数据取自《更多巨构》提交 `6341b761`。[模组描述文件](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/descriptor.mod#L1-L7)标明开发版 **3.41.10**，支持《群星》**4.6 系列**（`v4.6.*`）。[第五阶段脚本](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/inline_scripts/megastructures/star_lifter/star_lifter_5.txt#L14-L20)按星类读取[矿物产出](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/scripted_variables/giga_scripted_variables.txt#L764-L771)和[能源维护费](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/scripted_variables/giga_scripted_variables.txt#L801-L808)。

表中列出七种光谱的基础值，不计其他修正。M 指普通 M 型，另列的 M 型巨星未纳入。左栏按 GTSH 的三份蓝图归组。

| GTSH 蓝图 | 光谱 | 矿物／月 | 维护能源／月 |
| --- | :---: | ---: | ---: |
| 常规型 | F | 2,500 | 187.5 |
| 常规型 | G | 2,000 | 150 |
| 常规型 | K | 1,500 | 112.5 |
| 常规型 | M | 1,000 | 75 |
| AB 型 | A | 3,000 | 225 |
| AB 型 | B | 5,000 | 375 |
| O 型 | O | 10,000 | 750 |

## 选址说明

本项目的选址示意只选单恒星星系，排除黑洞、中子星和脉冲星。举星者独占恒星位，与戴森球等恒星巨构互斥。

上述开发版的[建造规则](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/megastructures/zz_e_star_lifter.txt#L65-L82)要求恒星上没有既有巨构或异常，排除褐矮星，另有[常规恒星清单](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/scripted_triggers/z_giga_stars_triggers.txt#L141-L181)和 O 型专门科技条件。多星系统按[近双星与主星判定](https://github.com/Pouchkinn-s-Gigastructures/Gigastructures/blob/6341b76165b528c8714901b5d98f2ee7acbc3e7f/common/scripted_triggers/giga_scripted_triggers.txt#L178-L218)筛选。不能据此把本项目的单恒星约定推广到《更多巨构》所有版本。
