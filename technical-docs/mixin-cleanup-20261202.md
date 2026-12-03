# Forge 1.20.1 Mixin 修复与清理

以 Forge 47.4.16、GTCEu 1.4.4、GTLCore 1.2.3.3-fix4 和 GTLAdditions 3.6.2Custom 为验收基线。

| 位置 | 改动与依据 |
| --- | --- |
| `GtlCoreGraphStellarOrderMixin` | 在 `GtlExecutionAdapter.lambda$push$2(J)` 中包裹实际的 `ICraftingProvider.pushPattern` 调用。样板下发期间带入 AE 订单上下文，并在 `finally` 中恢复。增加字节码测试，校验依赖中的调用点恰好匹配一次。 |
| `EBFDisplayMixin`、三语语言资源 | 将注入移到声明 `addDisplayText` 的 GTCEu 父类，只处理带温度旁路维护仓的线圈机器。沿用 GTCEu 热容翻译键，用可本地化的无限值替换原数值。旧实现用已渲染文本的关键词识别热容行，并硬编码简中文案「热容：无限 K」。 |
| `GTLCoreInfinityCellOverflowGuardMixin`、`GTLCoreFastInfinityCellOverflowGuardMixin` | 移除五条已无目标调用的重定向，保留成功插入和提取后的可见库存同步。当前依赖读盘及更新展示时已按 `BigInteger` 或 `Int128` 数据做 long 饱和截断。 |
| `RecipeThreadMultipleLogicMixin` | 移除子类上找不到方法体的 `handleRecipeWorking` 重定向，调用由 `RecipeThreadLogicMixin` 在父类处理。 |
| `ParallelHatchContributionMixin` | 并行、线程和电压各自限定到确认声明相应方法的类。保留原先匹配到的处理器，包括基类电压处理器，继承者继续走基类方法体。 |
| `ShanhaiBlackHoleGameRendererMixin` | 删除描述符已失配的旧合成钩子，沿用清除深度之前的注入以及方法末尾的兜底。 |
| `build.gradle`、Minecraft 目标 Mixin | ForgeGradle 开发客户端和服务端通过 `--mixin.config` 登记配置，开发包和生产包共用 manifest 清单。原本只写了 SRG 名的原版方法增加已核对的开发名，重载按完整描述符匹配。构建同时检查 manifest、配置和类文件。 |

保留现有测试明确覆盖的 GTLCore 旧版图合成兼容分支。当前版通过 `GtlStateReturns` 和 `GraphPlanSummary` 处理相应逻辑。

## 验证记录

- 生产 JAR 和开发 JAR 均核对了 14 份配置及 328 个登记类。29 项定向测试通过。指引文案检查报告 0 个错误。
- 在隔离生产客户端执行启动检查。日志确认图合成适配器、EBF、并行线程和电压、字体以及黑洞渲染的 Mixin 已进入应用阶段，并通过启动脚本加载了图合成适配器。
- 补齐依赖后，开发 `runClient` 和 `runServer` 都登记并准备了 14 份山海配置。客户端随后被 Oculus 的 `AbstractTexture.f_117950_` 字段映射阻塞，开发专服随后被 AE2 的 `MinecraftServer.f_129762_` 字段映射阻塞。开发侧资源映射试验仍遇到 Oculus 的同一错误。
- 实机待验收项包括图合成下发后的告警归因及完整的 EBF 温度旁路交互。
