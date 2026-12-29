# GTSH 5.0 安装文件检查

Forge 1.20.1 主模组在 [GTDishanhaiMod](../src/main/java/com/dishanhai/gt_shanhai/GTDishanhaiMod.java) 构造时执行一次[检查](../src/main/java/com/dishanhai/gt_shanhai/InstallationCheck.java)。旧版平铺配置先按原规则迁移，检查完成后才加载多方块和配方配置，避免默认文件掩盖漏装。检查本身只读，不写存档、不补文件，不读取或比较外部文件的内容、大小、摘要和版本。空文件算存在，同名目录和改名备份不算。后续加载器仍可能拒绝无法解析的文件。

## 缺失时如何处理

| 内容 | 客户端 | 专用服务端 |
| --- | --- | --- |
| 任务主文件 `config/ftbquests/quests/chapters/dishanhai_ftb.snbt`、22 张随包奖励表 | 阻止启动 | 阻止启动 |
| KubeJS 注册脚本 2 份、服务端配方和规则脚本 6 份 | 阻止启动 | 阻止启动 |
| 商店商品、阶段提交条件、兑换表、货币汇率和货币阶段 5 份 | 阻止启动 | 阻止启动 |
| 配方诊断脚本、396 份 SDA 导出、21 份配方规则与预设、商店排序与任务导航、多方块注册配置 | 提醒 | 提醒 |
| JEI 展示脚本、500 份 KubeJS 材质等资源、18 份更新日志 | 提醒 | 跳过 |

客户端检查 976 份文件，其中 36 份关键，940 份只提醒。专服跳过 519 份客户端文件。任务、配方注册与交易规则会影响进度或结算。`山海_配方验证API.js` 提供诊断命令，配方库有独立的验证函数。商店导航和排序只影响查找与展示。SDA 数据可能随盘清空而删除，缺失时请先核对实际用途，避免覆盖存档里的自定义数据。个人界面偏好、Forge 自动生成的通用配置、说明、备份和素材压缩包均不在清单中。

Forge 继续按 [mods.toml](../src/main/resources/META-INF/mods.toml) 处理硬前置，可能早于本检查停止加载。检查另外用 Forge 的模组 ID 确认 `ftbquests`、`kubejs`、`gtmthings`、`wildcard_pattern`、`extendedae_plus_gtladd` 和仅客户端使用的 `jei`。这些附加检查只提醒，不根据 JAR 文件名、版本或目录中的优化模组设限。

缺少关键文件时，Forge 加载错误会包含缺少的数量、首个相对路径及补齐后重启的提示。完整路径按严重程度写入本机 `logs/latest.log`，可搜索 `[GTSH] Missing`。错误出现时游戏语言资源尚未就绪，使用 JVM 默认语言选择内置简中、繁中或英文。只有提醒时，[客户端](../src/main/java/com/dishanhai/gt_shanhai/client/ClientInit.java) 在首次进世界且加载画面结束后发送一次本机摘要。专服只写日志，双方不传输检查结果。新提示对应三语资源中的 `gt_shanhai.installation.*`，原有提示保持不变。

## 更新清单

[内置清单](../src/main/resources/gt_shanhai.installation.json) 根据指定的「山海的神人私货」5.0.0 分发目录生成。游戏仅使用 JAR 中的相对路径，按实例的游戏目录、Forge 配置目录和 `ShanhaiConfigPaths.root()` 定位。新增文件不会触发缺失提示。发布新版时，使用完整分发目录更新清单，审阅移除、改名和分级后重新构建，尤其注意不要从已经缺少脚本或奖励表的实例生成清单。

```bash
python -B .github/forge_candidate.py installation-list "$stage" src/main/resources/gt_shanhai.installation.json
python -B -m unittest discover -s .github -p 'test_*forge_candidate.py'
bash gradlew -PgtStructureBackend=FULL_NATIVE test --tests '*InstallationCheckTest' --tests '*ShanhaiConfigPathsMigrationTest'
```

清单生成工具只枚举路径。新增的启动脚本和服务端脚本默认仅提醒。只有确认影响注册、配方或规则的脚本才加入[生成工具](../.github/forge_candidate.py)的 `REQUIRED_SCRIPTS`。分发目录缺少其中任何一个脚本时，生成工具会保留原清单并报错。已有的发布候选冻结和制品校验仍独立执行。更新分发基准时同步审阅 [JVM 回归](../src/test/java/com/dishanhai/gt_shanhai/InstallationCheckTest.java) 中的固定数量和示例路径。

## 5.0.1.Alpha.2 验证

基于 `755db314` 及当时工作区改动的独立快照，使用 Forge 47.4.16、SHBUI 1.0.18 开发包和 SHCLIB 0.4.2 构建。首轮快照漏带仓库的公告测试资料，3 项既有测试失败。补入原版 `config/gt_shanhai/changelog` 后，完整 `fullTest`、`releaseJar` 和针对成品的 `verifyModJar` 通过。JVM 5,810 项中 33 项跳过，0 失败。Python 86 项通过。文案检查 0 错误。

- 直接从成品加载检查器，在零字节占位文件目录分别运行客户端和专服分支，均无缺项。再逐一用同名加 `.bak` 的备份替代 36 个必需文件，两端共 72 次均只识别出正确的关键缺项。恢复关键文件后，客户端缺少全部 940 份可选文件、专服缺少全部 421 份可选文件时都允许继续。JVM 测试另覆盖自定义内容、同名目录、非默认配置路径、模组 ID 和三语错误提示。
- 离线 Forge 客户端实际加载 `gt_shanhai-5.0.1.Alpha.2.jar`，SHA-256 为 `660f57836f2da5432a9defe2030a7368e7cb085259c2d11c5c5befc22031b1fe`。测试运行使用 SHBUI 1.0.19 和 SHCLIB 0.4.2。缺少任务主文件、配方诊断脚本、396 份 SDA 和 18 份更新日志时，Forge 在构造阶段停止加载。日志列出任务主文件相对路径，正确区分 1 个关键缺项和 415 个非关键缺项。
- 恢复上述任务主文件，仍缺少 415 个非关键文件。简体中文客户端以 1280 × 800、GUI Scale 3 启动并进入离线超平坦世界。日志中的缺失路径与预期逐一相符，聊天记录出现一次「[GTSH] 未找到 415 个非关键文件。可继续游戏，详情见 logs/latest.log。」，观察 10 秒未重复。早期测试曾因测试存档缺少实验性设置标记、临时脚本错误及 7 GiB 堆下 JEI 注册配方耗尽内存而重试。最终测试使用独立存档，无辅助脚本，仅隔离 JVM 使用 8 GiB 堆并启用字符串去重。
- 专用服务器实机、多人联机、实际缺前置启动、繁中及英文实机显示尚未验证。测试只涉及本地隔离副本，未替换分发目录或常用实例的文件。
