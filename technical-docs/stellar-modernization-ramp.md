# 摘星者现代化工程递增提交

## 调度与提交

科研工程工作台的一键升级和 `stellar_evolution … project start` 共用服务端现代化调度。每 20 游戏刻最多提交一批，首批上限 16 步。当前批次全部完成并通过原有的区块与玩家数据提交后，下一批上限依次提高到 32、64、128、256、512。按每秒 20 游戏刻计算，满速可完成 512 次组件等级提升。

缺料、结构暂不可用或部分提交使下一批恢复到 16 步。暂停、卸载和存档重载也从 16 步重新起跑。升档状态只存在于服务端设备实例，存档继续记录工程目标、累计完成步数和状态。每步仍执行原有的施工权限、制造科技、当前阶段和材料检查。

[服务端调度](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarEvolutionRuntime.java)和[材料来源](../src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarUpgradeSupply.java)在同一批内复用已解析的 AE 提供端，模拟查询最多取本批所需数量。材料优先取自背包，再从已授权的 AE 网络按实际施工扣除。右侧详情报价仍读取完整库存。提交至少扣过一次背包材料时才保存玩家数据，同批后续的 AE 扣料不会清除该记录。

## 验证

- Gradle 构建通过。摘星者 JVM 测试 129 项、Rust 测试 8 项通过。回归测试覆盖所有升档、512 封顶和部分提交后回到 16 步。
- [Forge 实景验证脚本](../src/test/kubejs/stellar_modernization_ramp_acceptance.js)从绑定 AE 网络供料，检查真实方块等级、提交步数、缺料和暂停期间的材料库存。在隔离的 `SHDT-TierRoundTrip` 存档安装服务器脚本，并将[真实方块坐标](../src/test/kubejs/fixtures/stellar_modernization_positions.json)放到 `kubejs/config`。启动前设备为 Ω 级，主控和测试坐标为Ⅳ级，已绑定的商店终端在线。
- 首轮 Forge 实测批次为 16、32、64、128、256、512。补料并恢复后为 16、32、44。逐步核对材料库存，磁盘读回 `COMPLETE`、`Steps=1100`。512 步所在的整个服务端 Tick 为 131.2 ms，包含综合整合包逻辑和同步区块存盘。该值会随服务器负载、区块分布和磁盘性能变化。
- 省去纯 AE 批次的玩家存盘后，混合供料验证使用背包 8 件和 AE 1,092 件，仍准确完成 1,100 步。该轮 512 步所在的服务端 Tick 为 76.1 ms。本轮客户端同时在运行科研工作台，单次采样用于定位开销。
- 最终发布包再次通过混合供料回归，磁盘读回第 14 阶段、Ⅳ级、`UseAe=1`、`COMPLETE`、`Steps=1100`。该轮 512 步所在的服务器 Tick 为 37.1 ms，同一轮较早的 Tick 也有超过 50 ms 的样本。
