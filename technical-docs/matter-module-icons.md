# 物质模块图标

## 资源与加载

Forge 1.20.1 客户端的 `MatterModuleModels` 读取 `PrimordialOmegaEngineModuleBase.registeredModuleIds()`，按物品 ID 加载 17 个 `gt_shanhai:item/matter_module/<物品路径>` 模型。KubeJS 继续负责注册。其资源包优先于模组资源，所以新图保存在 GTSH 自己的命名空间。

模型烘焙时只检查对应的 `dishanhai:<物品路径>#inventory`。原模型为平面、使用默认 KJS 粒子贴图且新模型的贴图有效时，换成新的 `minecraft:item/generated` 模型。默认贴图位于 `dishanhai_item:item/`，其中 `wzcz1`、`wzcz3`、`create_mk` 分别使用旧名 `wzmk1`、`wzmk3`、`czmk`。未注册的物品、立体模型、自定义渲染器和改用其他粒子贴图的模型跳过。资源包如需更改图像，请覆盖新路径的 PNG 和动画配置。

确认稿 `GTSH-16px.zip` 的 SHA-256 为 `52c48b48e84d961e350e9110c93a45f2ef18b5bb1f973073425b62f8b22e24ff`。按预览动画的帧时长每 50 毫秒采样一次，入门级重复帧也保留对应时长。每张 16×1280 的 PNG 纵排 80 帧，透明轮廓固定，原版图集每 tick 顺序播放一帧，不插值，正常速度下每 4 秒循环。没有运行时着色器或额外渲染层。

## 对照条件

开发起点为 `master` 的 `b907bfa357ccfdfc26fadf413520dc3580cac8da`，工作区已有其他修改。基线为已有的 GTSH 5.0.0，SHA-256 为 `5614225901bc7c1308369a06f166e173e82f9a256b0a454314e8ac3e1bd5a8e5`，与当前工作树版本不同。

使用独立的简中 Forge 客户端和同一份测试存档副本。1920×1080，原版三行箱子界面，前 17 格按等级顺序放置，另放钻石、两组堆叠模块和红石。GUI Scale 4、2 各采样 15 张截图。对照数据在本地 `build/mm16a/baseline/`，原始截图在 `game/screenshots/`。

## 验收结果

Forge 47.4.16，Minecraft 1.20.1，JDK 21。候选包 `build/mm16a/gt_shanhai-5.0.1.Alpha.1.jar` 包含工作区原有改动。构建产物、留存副本与隔离客户端加载的 JAR 的 SHA-256 均为 `2b23f78a05a074f620b5f8721b4401270168d1d573b2fb6eba9e20553f16cca9`。类加载日志确认了模型处理类和两个订阅入口的来源。基线和候选的注册脚本、截图脚本以及 34 份 KJS 原资源逐文件相同。

- `releaseJar`、`verifyEasterEggPackaging`、独立 `verifyModJar` 和 `fullTest` 均通过。JVM 4,668 项通过、6 项跳过，包含新增的 `MatterModuleAssetsTest`。Rust 19 项、Python 70 项、KubeJS 12 项和 30 个结构校验通过。
- 解包复核 17 个模型、17 份动画元数据及 1,360 帧，解码 RGBA 与预览按时长展开后的帧完全相同。
- 两个客户端均退出 0。两档缩放下 17 个图标均有动态，红石和钻石在两轮中保持一致。槽位裁片见 `build/mm16a/candidate/board4.png` 和 `board2.png`。两组日志均有整合包报错及关闭时的 ModernFix BufferBuilder 警告，未发现本组模型加载报错。
- 原始截图与贴图的通道最大差值为 3/255，超过初检设定的 2/255。单独使用基线钻石、红石与原版纹理估算亮度系数 0.98801826。将包内帧按该系数取整，透明处使用实测槽底，再按每格 16×16 网格中心采样。30 张候选截图中，每张都能找到同一个时间点使全部 17 个图标同时匹配，最大差值为 0。见 `candidate/review.json` 和 `candidate/calibrated.json`。截图为短时抽样，完整循环通过包内逐帧比对验证。

## 待验收

JEI 列表、第一人称手持、世界掉落物、第三方光影及资源重载尚未分别实测。没有改动日常游戏实例。
