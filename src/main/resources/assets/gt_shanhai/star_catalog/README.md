# 混沌演算终端观测星表

数据来自 David Nash（Astronexus）及 [HYG 项目贡献者](HYG-ACKNOWLEDGMENTS.md)的 HYG v4.4：
[原始项目，固定修订](https://codeberg.org/astronexus/hyg/src/commit/53e3df311869e813ace5f1ad2ec4ce909f13256c/data/hyg)。
本二进制数据衍生版依原始数据的 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) 分发。随附[完整许可文本](CC-BY-SA-4.0.txt)。数据按原许可所述现状提供，不附带保证；许可仅适用于星表数据，不改动游戏代码许可。

变更：排除太阳，保留有效方向且视星等 V≤7.25 的 20,125 个条目，按 V 排序，坐标转弧度并量化光度。每条记录为小端 `<ffffhhI>`：J2000 赤经、赤纬、自行赤经、自行赤纬（毫角秒/年）、千分位 V、千分位 B−V、HYG ID。缺失 B−V 为 −32768。终端以固定 J2000 星图显示，不将自行、背景动效或虚构气体扰动施加到星位。低画质使用 V≤6.5 的 8,920 个实际星点（与旧版原始字节完全相同）。气体是单独的程序化演绎，不是测绘图或实拍。无内嵌天图、纹理或视频。

派生数据 SHA-256：`fac6b292c212e9f129ecba6ec57fe7c26ad9d63ecfc7a31607a0ffb3019a7aef`。

默认档扩展较暗的观测星，未加入合成星点。显示采用固定亮度压缩与像素覆盖，以便小窗看清，并非以新亮度替代观测星等。
