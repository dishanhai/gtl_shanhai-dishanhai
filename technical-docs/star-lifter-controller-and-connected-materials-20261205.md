# 摘星者高级主控与连接材质

## 主机外观

| 等级 | 主控面板 |
| --- | --- |
| Ⅰ | 保留现有 GTCEu 机壳、面板和运行指示贴图。 |
| Ⅱ | 铜色双柱，侧面三组接点，顶盖纵向散热槽。 |
| Ⅲ | 冷白双横梁与青蓝光学窗口，顶盖横向陶瓷隔片。 |
| Ⅳ | 四角装甲与浅紫十字光学窗口，顶盖采用十字承力结构。 |

高级主控的正面、侧面、顶面、底面与动效遮罩沿用 16×16 贴图和现有资源 ID。正面中央留给 GTCEu 状态灯。世界中的控制器与摘星者材质图集继续读取同一组资源。[贴图生成器](../src/test/python/generate_star_lifter_materials.py) · [主机渲染器](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/machine/StarLifterControllerRenderer.java)

## 方块接缝

二至四级的十二类摘星方块由 Forge 烘焙模型按四条面内边查询相邻状态。同种、同级方块沿共享边拼接，开放边沿用原有外框。内环锁扣的截面窄于一格，只沿竖直方向形成接缝。装甲和陶瓷已有的外观变体继续生效，各变体在共享边使用同一组拼合像素。[模型接入](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterBlockModels.java) · [邻接与贴图坐标](../src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterConnectedModel.java)

原模型负责几何、遮挡、颗粒及物品外观。连接模型只替换放置状态中面板四边的贴图坐标。57 张图集各含 16 种邻接组合，工作图块保持 16×16 原生像素，四周各留 8 像素扩边供 mipmap 采样。安装后由动态星环接管的外壳仍沿用现有渲染流程。

更新主控面板用 `python -B src/test/python/generate_star_lifter_materials.py --controller`。更新连接图集用 `python -B src/test/python/generate_star_lifter_materials.py --connections`，从当前高级方块面图生成。

## 验证

- 基线工作树提交为 `2381f577`。Forge 1.20.1 原包为 `4.9.6.Alpha.1`，SHA-256 为 `303cfbd9c70992c3ea3abd59a44d354983013fbfd44929bb1b71c06c0e8434dc`。160 个摘星者原有方块贴图及元数据与修改前工作树逐项哈希一致。两次实机对照使用同一个存档的独立副本、固定镜头、1920×1080、GUI Scale 4、mipmap 4 和关闭第三方光影的设置。
- 资源检查覆盖 12 张高级主控面图、3 张动效遮罩、57 张连接图集的 912 个图块，包括全开放图块、对向接缝像素及打包内容。145 个原有资源与基线哈希一致，包含一级结构和主控资产。项目文案校验报告 0 个错误。
- Forge `test --tests '*StarLifterMaterialStateTest' releaseJar` 完成，三个测试全部通过。`verifyModJar` 校验成功。候选包与隔离实例所载同名 JAR 的 SHA-256 均为 `5f900ef94c653cba3a2a2e305b5d86ea04f159472641a2af967830ef6fa9fa7a`。
- 两次隔离实机均完成并以退出码 0 退出。对照画面检查了同一镜头下的四级主机、装甲与导管。候选日志核对了四级主控的实际正面贴图，并验证同级、混级、异类、独立方块与拆除两个同级邻块后的贴图选择。主控等级由夹具设定，验证范围为放置后的材质与邻接渲染。两版的方块图集均为 8192×4096，mipmap 4。[Forge 同视角对照](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/star-lifter-materials-20261205/forge-comparison.png)
