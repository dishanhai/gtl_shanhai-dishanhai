# 恒星铸造厂的双排环舱

本次以用户提供的蓝白恒星附图为准，保留原有夸特材质。工坊条目 [Star Wars: Dawn of the Kuat](https://steamcommunity.com/sharedfiles/filedetails/?id=2461014769) 中的 `StarForge` 使用三臂塔形网格。它与附图的独立环舱不同。附图对应的原模组尚未确认，本文按实测几何描述本次调整。

## 实机基线

- 开发基准为 `2b62c5e0451a9efd2f0f3737cfa02ba9e26094df`。实际加载的旧版重映射 JAR 的 SHA-256 为 `f4278447dde677e67af5bff3413ca3a1963d43eae77b9581fd60b413d0e4431f`。基线用此包的字节标识，未将它视作完整提交的干净构建。
- 在隔离的 Forge 1.20.1 / 47.4.16 测试世界，以旁观者观察北向 `gt_shanhai:stellar_foundry`。主控为 (3000,145,2987)，光球中心为 (3000.5,190.5,3000.5)。位置 (2986.76,245.88,2902.73)，偏航 −8°，俯角 30°。午夜、晴天、简中、1920 × 1080、GUI Scale 4、视场角 46°、视距 13 区块。
- `build/k29/initial8/game/screenshots/compare.png` 为游戏原始截图，SHA-256 为 `4bf65ebbdd721ccd4332c8008dff7bb10cabfabdbee2f5e20b187baf726841e6`。内置服和客户端均确认成型。客户端抛出 `Empty foundry model gt_shanhai:block/stellar_foundry/starforge`，遮罩未启用，仍可见方块，中央空白。
- 旧 OBJ 共 15,017 个面，没有一面绑定 `usemtl`。旧渲染器向独立纹理管理器传入精灵名，且只绘制日冕，遗漏光球表面。三项应分别检查。

## 结构与资源

- 成型后由 `StellarFoundryMesh` 将一个独立长舱烘焙到上下两排，每排 10 舱，间隔 36°。上排纬度 +24.8°，下排 −24°，中心挂距 36.2 格，光球半径 34 格。舱体长轴沿经线，进光面朝向球心，舱背离光球至少 0.4 格。下方保留可操作的主控与十个仓口位置，图标按实际 GT 部件能力选择。
- 成型外观与施工格网分开。原格网为 89 × 84 × 89，13,262 个实方块位置中包括一个主控和十个可换仓口。12 个建设扇区和并行上限沿用原配置。未改结构 JSON、配方、主控判定、碰撞和存档格式。
- 在源码根目录运行 `python -B tools/stellar_foundry/import_starforge.py`，需 Python 3.10+ 与 NumPy。指定 `--output` 可把两个 OBJ、两个模型 JSON、舱体 MTL 和来源记录输出到单独的资源目录。重建的六个文件逐字节相同。接口继续使用 `foundry.mtl`，两模型通过 `cast_steel` 精灵传递 UV。旧 `blender.py` 用于压头预览。
- 原工坊网格 `gfx/models/planets/starforge/starforge.mesh` 的 SHA-256 为 `2572a03f2ff8e5e52ad9f78f532bb4c96beaf67292bafda5e13da0af7ee4b2ef`。保留仓库中由 `SE_Starforge_Diff.dds`、`SE_Starforge_Norm.dds` 和 `SE_Starforge_Spec.dds` 转成的三张 PNG，原始摘要见基准提交，现用 PNG 摘要见 `models/obj/stellar_foundry/starforge-source.json`。
- 旧目录下的方块贴图会被本次实例的 TextureScaler 2.0.3 缩放。三图原字节迁至 `assets/gt_shanhai/textures/model/stellar_foundry/starforge_{diffuse,normal,specular}.png`，由 `tools/pack_runtime_assets.py` 写入 `runtime/client.pack`。资源包如需覆盖这三张图，请沿用文件名并切换到新目录。实机重载前后三图来源均为 `gt_shanhai_runtime_assets`，均为 1024 × 1024。

## 光照与材质

`StellarFoundryRenderer` 先绘制带真实球面深度的蓝白光球，再以预乘混合绘制日冕，最后画实体舱和接口。保留雾、生产状态、减少动效及资源重载处理。首次缺图时检查纹理管理器最终缓存对象，在发布方块遮罩前退出。重载释放旧缓冲和遮罩，恢复纹理后重新构建。`OrbitMeshState` 在绘制后还原纹理绑定、活动单元和混合方程。

`foundry_starforge` 用有符号 UV2 短整型以 1/2048 格精度传递舱体局部坐标，结合原法线图 GA、窗光 B、高光图和 GGX 反射，区分有曲率的板面、板缝、承力梁、接头和凹槽。正面两片装甲使用不同的原图窗口，近处叠加来自同一法线图的细节，拉远时按像素覆盖范围淡出。格栅叶片和倒角使用实体网格。`foundry_alloy` 加深仓口接触阴影，保留中心符号。

以首个通过完整实机流程的材质对照包 `3d1685335698ebfa299b06ee92c73cc4b0f667f9a11185f2ab80d5731a9f005b` 为前图。近景位置 (3005.9,208.98,2952)，偏航 21.1°，俯角 15.6°。对实机原始 PNG 的同一多边形取样，避开恒星和灯轨。亮度按 8 位 RGB 加权，跨度为第 95 百分位减第 5 百分位。

| 近景区域 | 原中位亮度 | 新中位亮度 | 原跨度 | 新跨度 |
| --- | ---: | ---: | ---: | ---: |
| 左舱板 | 126.09 | 127.76 | 24.23 | 106.72 |
| 右舱板 | 131.09 | 123.76 | 42.09 | 136.15 |
| 右邻舱侧壁 | 107.80 | 109.46 | 12.86 | 59.66 |
| 正中凹槽 | 68.43 | 26.54 | 41.38 | 62.32 |

附图按估计球心 (512,512)、半径 387 像素对齐实机的 (960,540)、半径 397.5 像素。全景正前舱采样区 RGB 中位数为 90 / 125 / 174，附图为 92 / 126 / 174。右前舱反光比附图更亮，下排偏暗，天空和服务接口也有差异。画面按游戏视角验收，附图未提供可验证的相机参数和背面。

## 验收记录

GTSH 5.0.1.Alpha.2，Forge 1.20.1 / 47.4.16，Gradle 8.8，JDK 21.0.11。编译依赖为 SHBUI 1.0.18 dev、SHCLIB 0.4.2。实机依赖为 SHBUI 1.0.19、SHCLIB 0.4.2、Kotlin for Forge 4.12.0、Embeddium 0.3.31、Oculus 1.8.0，外部光影包关闭。均使用离线隔离副本。此前一次 8 GiB 堆在重载时耗尽，验收使用 10 GiB 堆。

- [x] 单舱 1,024 个四边面，接口 1,932 个四边面。两者共 235 个闭合组件、5,912 个非退化三角形。四向 44 个中心位置离线核对相符。结构二进制与 JSON 的全部元数据和 7,476 行格网一致。
- [x] JDK 17 和 21 分别在 RTX 4060 Laptop、OpenGL 3.2、GLSL 150 上检查三组程序、六个阶段。编译、链接和验证通过，GL 与 GLFW 错误均为零。独立 JDK 21 探针有 LWJGL 3.3.1 的 JNI 版本警告。
- [x] 定向 24 项通过，核验 31 套结构。`FULL_NATIVE fullTest` 通过 5,872 项 JVM、19 项 Rust、12 项 KubeJS 和 100 项 Python 测试及 JNI 探针。首次缺少邻接 SHBUI 源码及后续缺少旧版 GTLAdditions 3.6.9Custom 的测试依赖均已补齐，未更改测试条件。文案检查零错误，仍有存量复核提示。
- [x] `BUILD_NATIVE check releaseJar verifyModJar` 成功，JVM 5,870 项通过，两项要求打包 JNI 库的测试按条件跳过，均已在 FULL_NATIVE 下通过。实机使用不内置 GTBSS DLL 的 `gt_shanhai-5.0.1.Alpha.2.jar`，SHA-256 为 `c524cb40edf9efc6217661a365fca423af0a7a5a93a537812b27bf24b787a6b1`。同配置复构建的 ZIP 时间戳有差异，全部 10,615 个条目内容相同。交付保留实测原包及独立 KFF。
- [x] 同一候选包的两次 Forge 客户端和内置服验收，分别保存 24 和 5 张 1920 × 1080 原图，核验类来源、97 项依赖、实际相机、截图及 JAR 摘要。北向同机位覆盖晴天昼夜、背面、近景、重载、生产、拆解及重组。单格装甲换成石头再复原时，隐藏格数从 13,262 到 0 再回到 13,262。接口恢复后采样区像素差为 0。减少动效的两帧中央区域平均绝对通道差为 0，正常动效为 15.42。
- [x] 独立缺图场景临时屏蔽法线图，内置服和客户端保持成型，所有方块可见。取消屏蔽并重载后恢复三图、光球、舱体和完整遮罩。正常场景没有铸造厂加载错误。旧包与候选包退出时均观察到 ModernFix 的 BufferBuilder 警告，未归因。
- [x] 12 种生产配方已注册。实跑电路 1 单并行两批，每批消耗 16 个 `tritanium_bolt`、4,608 mB 铌钛、576 mB 聚苯并咪唑和 419,430,400 EU，交付 64 个 `asteria_plating`，两批共 128 个。未逐一运行另外 11 种配方。

## 尚未覆盖

- [ ] 专用服务器联机、外部光影包和其他 GPU 上的表现。
- [ ] 南、东、西三个朝向的实际交互。当前仅有四向离线几何核对和北向实机画面。

本地验收目录为 `staging/stellar-foundry-20261229/`，其中 `compare.html` 可拖动对照附图、装甲和接口，`validated.json`、`checks/missing.json` 和 `checks/finish.json` 记录实际运行及材质取样。未部署到日常实例。
