# 世界加载页的历史赞助者流星

> **历史记录，旧版发布与名单规则不适用于新版。** 当前授权、隐私、站点迁移及客户端设置见[星光致谢](starlight-credits.md)。请勿按本页旧步骤发布。

## 基线

- 文字残影和图标锯齿基于 `65417412517aec86a4a2a6f0ab7f655f072532f0` 的未提交工作树。Forge 1.20.1，简中「02 / 进入世界」，千载星辰与极光背景。用户原图存于 `build/loading-aa/baseline-text.png` 和 `build/loading-aa/baseline-icon.png`。配方 ID、计数及阶段标题留有旧字形，两个 MAX 太阳外缘有台阶，深色笔画发虚。由面板宽 972 像素和太阳宽 136 像素推算 GUI Scale 4，原图裁过，窗口尺寸、实例配置和加载的 JAR 未确认。

- 同屏修复基于 `2eaf10ace13495d204c902f512cf03147eaccf28` 的未提交工作树，旧包 SHA-256 为 `ab4ece329499444b26a7d89c318d5451abb53327cda5c0de19ded313d85f6432`。进入世界时由 `ShanhaiLoadingRenderer.render` 调用 `SponsorMeteor.draw`。旧包隔离 Forge 简中 2560 × 1600、GUI Scale 4 的基线图为 `build/sponsor-sync/qa/run3/screenshots/live-3-LevelLoadingScreen-33419.png`。用户录屏（1364 × 500 的局部画面，未确认缩放）中同一时刻只有一位，约 7 秒、10 秒更换后仍有图案下半截缺失。验收覆盖连续绘制、旧深度、同屏人数和边缘裁剪。

- 分档特效的对照基于 `2eaf10ace13495d204c902f512cf03147eaccf28` 工作树中已有的未提交流星。进入世界经 `ShanhaiLoadingRenderer` 调用 `SponsorMeteor.draw`。上一版候选包的隔离 Forge 简中、2560 × 1600、GUI Scale 4 定时采样为 `build/sponsor-1218/qa/run3/screenshots/sample-motion-1500.png`，SHA-256 为 `3625f81c525ab5250d31ba0920cd71306bd7225254dd47cd83828533fc9acd55`。此前所有档位采用相同的金色直线尾迹。

- Forge 1.20.1，工作树基于 `d3d064ff4b993bfd596fb827d6b074f6a9cd2387`，含其他开发中的修改。
- 用户提供的“02 / 进入世界”截图保存在本地 `build/sponsor-1218/baseline.png`，SHA-256 为 `581c4599d30cce47477a2951d32cde91658c406b68e0bbeaa3f3d64640b0dde7`。分辨率 2560 × 1600，简中，按面板边界推算 GUI Scale 4。原图未提供 JAR 哈希或存档。
- 原画面左侧展示进度，右侧为千载星辰和星空，没有赞助者文字。验收时检查流星可读时长、进度遮挡、轮换和减动模式。

## 名单口径

2026-12-18 通过 Chrome 核对爱发电「发电记录」，14 笔成功订单来自 13 个账号，实付合计 488 元。按账号合并，保留昵称、下单日期、累计实付分和所选档位。多月订单使用整单实付，自选发电保留自选标识。两笔重复赞助的档位相同。日期按后台显示的自然日记录，月度有效期另计。发布前核实个人展示意愿及匿名要求。

## 展示与更新

- [内置名单](../src/main/resources/assets/gt_shanhai/loading/sponsors.json) 仍随 JAR 分发，保留原始单档 `tier`。在线名单为独立全量快照，按账号一行，仅含 `name`、`dates`、`totalFen`、`tiers`。游戏不连接爱发电，在线结果不会叠加到内置金额，也不会改写本地资源。
- [SponsorRoster](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorRoster.java) 在每次进入世界时分组。历史档位含 MAX 的排最前，其次为未选 MAX 但累计实付达到 66 元的账号，再排其他账号。三组各自随机打乱，同次加载顺序固定。门槛参照内置 MAX 记录，使用实付分比较。金额达标只改变展示顺序和特效强度，不改变实际套餐或图案。
- [SponsorMeteor](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorMeteor.java) 从首个可绘制帧起每 5.4 秒轮换一组，相邻流星错开 140 毫秒进出场。按名单循环，同组不重复。减动时固定首组和光效。全部账号一屏放下时保留整组。名单缺失时略过流星。
- GUI 尺寸 640 × 400、侧边面板时，右侧上方两条、下方一条。较宽时可并列三条，较窄时按可用宽度减少列数。居中面板上方 320 × 52 的区域可容纳两条。图案底色、笔触及尾迹统一用 `guiOverlay`，文字用 `SEE_THROUGH`，避免等待循环复用主目标时残留的深度遮住笔画。绘制不清除主目标的深度。轨迹按列宽和曲率预留边缘空间。
- [ShanhaiLoadingRenderer](../src/main/java/com/dishanhai/gt_shanhai/client/loading/ShanhaiLoadingRenderer.java) 在背景缓存之后绘制。右侧不足 184 个 GUI 单位时，[布局](../src/main/java/com/dishanhai/gt_shanhai/client/loading/ShanhaiLoadingLayout.java) 在高度至少 220 的窗口预留顶部 52 单位。两处都放不下时优先显示进度。启动、公告和游戏内工程回执不触发此展示。
- 原文为空，新增简中「历史赞助者  %1$s」「%1$s  ·  累计 ¥%2$s」及五档名称。繁中和英文沿用 `gt_shanhai.sponsor.*` 同组语言键，昵称保持原文。无新增世界观设定。

## 同步说明已迁移

旧版单开关发布流程已停用。请按[星光致谢的上线和撤回步骤](starlight-credits.md#真实授权同步和-pages-上线顺序)核对授权、环境和站点配置。以下仅记录旧客户端行为。

## 数据与离线行为

- [平台接口](https://guide.afdian.com/creator/developer) 由 [api.py](../tools/afdian/api.py) 签名分页请求。订单按订单号去重，赞助者按账号 ID 配对。仅计成功常规赞助的正数实付 `total_amount`，转换为分再加总。售卖、零元兑换及失败交易不计，多月订单不再乘月份。分页缺失、账号关联失败、异常金额或空结果保留上一次发布。
- [sync.py](../tools/afdian/sync.py) 优先取订单支付或创建时间，按 UTC+8 转日期。接口未保证逐单时间，缺失时展示账号首次和最近赞助日期，可能包含兑换记录。不使用订单号推算日期。超过两天仅显示首末日期。
- 按平台订单倒序去重档位，优先使用订单附带的方案名，其次按 `plan_id` 关联赞助方案目录。空 ID 为自选，已下架且无名称的显示「档位未知 / 方案未知 / Unknown tier」。新方案保留原名。服务端不以金额猜测档位，不发布订单号、账号 ID、留言、收货信息或头像。
- [客户端](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorRoster.java) 启动预取，每 15 分钟在后台刷新。连接限 3 秒，总等待限 8 秒，最多 512 KiB，拒绝重定向。失败、禁用或数据无效时使用 JAR 内名单。每次进入世界首次绘制时固定名单，更新留到下一次。编辑 `config/gt_shanhai/client/loading_animation.json` 加入 `"sponsorFeedUrl": ""` 后重启可关闭联网。省略该键默认使用上述 Pages 地址。

## 手绘流星

[点缀插画](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorIllustration.java) 使用现有矢量画笔。取最近一笔正实付的档位决定图案，其他历史档位按顺序列出，位置不足时优先保留金额。奶茶为杏橙奶茶杯，高级为青绿纸飞机，超级为紫色环形星球，MAX 为金色太阳，自选为粉色羽毛笔。新档或未知档为蓝色星芒。累计实付达到 15、30、66、100 元时，尾迹逐级增长、增亮，星屑数从 3 增至 11。减动模式固定时间和署名。

## 原版流星验证

- 本地 Forge 5.0.Alpha.6 构建使用 JDK 21、SH-Better-UI 1.0.18 和 SH-Common-Lib 0.4.1。产物 `build/sponsor-1218/forge/libs/gt_shanhai-5.0.Alpha.6.jar`，SHA-256 为 `d04333bb1eb9bb6a46f3032a8133e9c8da8653ec0c55c6fb947abf3e537c73e1`。`releaseJar` 与单独针对候选的 `verifyModJar` 通过，包内名单与源码一致。
- [加载页专项测试](../src/test/java/com/dishanhai/gt_shanhai/client/loading/SponsorMeteorTest.java) 覆盖金额及日期、三语模板、完整轮换、减动、窄窗口与原图尺寸。首次加载模块测试跳过 JEI Optimizer 实包检测，用隔离副本的 1.1.3-15.49 再跑后 90 项全部通过。文案扫描零错误，文案检查器的 6 项测试通过。
- 隔离 Forge 47.4.16 测试在合成世界运行。前两次采集分别遇到 Rhino 变量重声明和带标题栏的实际高度为 1570，修正采集脚本后复用相同哈希的包。第三次用简中、2560 × 1600、GUI Scale 4，确认两处渲染类来自该包，客户端保存后退出。实际进世界的 5 帧含 1 帧原版泥土过渡及 4 帧自定义加载页。本轮随机出现摘星者。进入世界后额外指定时间采样 18 帧，覆盖 13 个不同署名、入场和退场、双日期及减动。减动 1.5 秒和 7 秒的字幕区域像素一致。截图索引在本地 `build/sponsor-1218/review.html`。未部署到正式实例。

## 自动同步和手绘特效验证

- Forge 1.20.1，JDK 21、SH-Better-UI 1.0.18 和 SH-Common-Lib 0.4.1。候选包 `build/sponsor-sync/forge/libs/gt_shanhai-5.0.Alpha.6.jar`，SHA-256 为 `ab4ece329499444b26a7d89c318d5451abb53327cda5c0de19ded313d85f6432`。本次构建用进程级 `GRADLE_OPTS=-Djava.io.tmpdir=C:/jtmp` 修正 Windows 临时目录转义。已通过 `releaseJar`、指定候选的 `verifyModJar`、加载模块 101 项测试、Python 51 项回归（含 12 项爱发电测试）及文案扫描。包内保留原始离线名单。未运行全库 `fullTest`。
- `build/sponsor-sync/qa/run2` 使用本机 HTTPS 返回由服务端代码从合成数据生成的六人快照，收到一次 GET，返回 200。隔离 Forge 47.4.16 实际进入合成世界，4 帧中包含 1 帧原版过渡和 3 帧奶茶档样例。进入后定时采样覆盖六款图案，MAX 与高级合计 106.99 元。1.5 秒与 7 秒减动截图的右上区域逐像素相同。初版线框存在接缝，已改为连续尾迹并增加插画底色及墨线。
- `build/sponsor-sync/qa/run3` 使用同一候选包，保留默认配置并隔离外网。日志确认下载失败回退，采集到 5 帧进入世界画面，进入后定时采样覆盖 13 个内置署名，含双日期、同档不同金额。两次实机的包哈希和加载类来源均已核验，保存并正常退出。截图索引为 `build/sponsor-sync/review.html`。
- 仅本地核对工作流结构和模拟支付数据。未在 GitHub 配置密钥、启用 Pages、发布名单或部署到正式实例。

## 同屏和优先顺序验证

- 沿用工作树已有的 Forge 1.20.1 版本 5.0.Alpha.7、JDK 21、SH-Better-UI 1.0.18 和 SH-Common-Lib 0.4.1。添加手绘星空前的候选包副本为 `build/meteor-group/qa/run2/mods/gt_shanhai.jar`，SHA-256 为 `61672bbc918bb29a9ad2592a8a5f6b822b67bf54497691dce6d03f54ed857ea9`。通过 `releaseJar`、指定候选的 `verifyModJar` 和加载模块 107 项测试，零跳过。文案扫描 11,830 个语言键，零错误。此次未改文案、名单、服务端或网络协议。未运行全库 `fullTest`。含动态手绘星空的候选包见[世界加载](millennium-stars/世界加载.md)。
- 旧包在 3 GiB 堆的第一次试跑中于配方注册阶段耗尽内存，未完成定时采样。后续用 6 GiB 堆和独立目录运行。候选包 `build/meteor-group/qa/run2` 在隔离 Forge 47.4.16 的合成世界实测，简中、2560 × 1600、GUI Scale 4，已核对包哈希、类来源和内置名单，确认断网回退。实际进世界采集到 3 帧，千载星辰背景下可同时看到三条流星及双日期。进入后另采集 23 帧指定时刻画面，前五组覆盖全部 13 人。首组为两个 MAX 档及累计 90 元的超级档，次组首位为累计 88 元的自选档。客户端保存后正常退出。
- 深度对照在减动模式下先清空深度，再对照从屏幕顶部第 140 像素以下、横坐标 1040 起的区域写入 0.49 深度。对比两次完整渲染的 RGB，左侧面板阴影的 8 像素宽边缘有变化，流星区域（横坐标 1048 至 2559，全高）为零差异。减动 1.5 秒与 7 秒同区域亦为零差异。对照索引在 `build/meteor-group/review.html`。测试仅操作隔离目录，未部署。

- 旧包改用相同 6 GiB 堆复跑（`run3`），正常退出。在同样的预填深度下复现羽毛笔下半截和文字被遮住，流星区域变化 15,613 像素。这是对残留深度的受控复现，用户录屏中实际的深度写入者未确认。

## 配方残影与插画抗锯齿

等待单人世界数据包时，`renderWhileWaiting` 会连续复用主渲染目标。背景合成不检查深度，后续 GUI 批次可以重新开启深度测试。旧字形写入的深度会使下一帧的半透明面板局部缺失，露出字形轮廓的星空。`ShanhaiLoadingRenderer.render` 仅在加载仍活跃且整页完全不透明时重置深度，退出时恢复写入开关。进入世界后的 HUD 淡出不清除深度。

`SponsorIllustration` 保留六种插画的轮廓、配色和尾迹。原填色用硬边三角扇，线段整幅渐隐。现用连续实心笔画和边缘抗锯齿，按窗口像素与流星栏的缩放生成图集。同一尺寸复用图集，退出时释放。尾迹仍逐帧绘制，图标整体参与淡入淡出。

上述机制取代此前图案全走 `guiOverlay`、整页从不清深度的方案。没有改动名单、任务文字和进度数据。

- Forge 1.20.1 版本 5.0.Alpha.7，候选包 `build/loading-aa/forge/libs/gt_shanhai-5.0.Alpha.7.jar`，SHA-256 为 `e1131c109c179408400f8f75cc026cac488100c2e26a23b14afa6690c404395e`。构建时裂陨源码正在改写，首次缺失 `AsteriaTelemetry`，第二次仍读取到变动中的注册表。最终固定当前 Java 工作副本，裂陨渲染、设备和 AsteriaSky 取自基线提交，测试取基线 Java 测试及本轮相关测试。通过 `releaseJar`、`verifyModJar` 和加载、工程配方、归墟模板共 131 项测试，零跳过。随后用包含并行改动的 10 个相关 Java 类增量编译重跑相同 131 项，全部通过。文案扫描零错误。未验证整个并行工作树的最终打包和全库回归。
- 隔离 Forge 47.4.16，简中 2560 × 1600、GUI Scale 4，`build/loading-aa/qa/run4` 核对候选包哈希和 7 个类的加载来源。实进合成世界采集 4 帧。另在同一客户端定时绘制千载星辰极光背景，用同一配方和时刻比较干净帧、预填 0.49 深度和连续绘制 8 条旧配方后的整帧 RGB，差异均为 0 像素。减动模式 1.5 秒和 7 秒对照也一致。插画测试覆盖六款、38 / 76 / 125 / 152 像素的边缘透明度、实心墨线和图集间距。原用户实例未改动。

## 待验收

- [ ] 英文及繁中、窄屏实机、第三方字体、高对比、旁白与多人连接。现有过渡帧未测量持续时间。
- [ ] 用真实爱发电账号核对首次全量同步、下一笔新增赞助、历史档位覆盖及公开名单，核实 Pages 最终地址和客户端更新。
