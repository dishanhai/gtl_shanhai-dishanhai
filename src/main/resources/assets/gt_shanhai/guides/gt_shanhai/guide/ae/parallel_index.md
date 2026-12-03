---
navigation:
  title: 并行
  parent: ae/index.md
  position: 10
categories:
  - gt_shanhai
  - ae2
item_ids:
  - gt_shanhai:divergence_engine
  - gt_shanhai:super_parallel_core
---

# 并行

* <ItemLink id="gt_shanhai:divergence_engine" />
* <ItemLink id="gt_shanhai:super_parallel_core" />
* [<ItemLink id="gt_shanhai:recipe_thread_hatch" />](recipe_thread_hatch.md)：独立配方批次扩展仓，让多批配方独立计时、分别完成。

<Row gap="20">
<ItemImage id="gt_shanhai:divergence_engine" scale="4" />
<ItemImage id="gt_shanhai:super_parallel_core" scale="4" />
<BlockImage id="gt_shanhai:recipe_thread_hatch" scale="4" />
</Row>

## 说明

并行不是“配置多台机器”，而是让同一台机器在同一时间处理更多配方。

跨配方线程则是另一层并发。它影响的是机器能同时挂起多少条不同配方路径，不等于单个配方的并行数。简单说，并行管“一个配方能跑多少份”，线程管“能同时跑多少种配方”。

这两件东西都不负责物项转运，也不是仓室。它们只是在终局合成里，把“同一时刻能干多少活”往上抬。

## 并行定义

`并行` 指的是一台机器在同一配方上同时推进的份数。并行越高，同一个配方一次能消耗更多输入、产出更多产物，适合吞吐瓶颈而不是逻辑瓶颈。

在实现上，`并行` 由并行部件往控制器里“报数”决定，控制器把这些值汇总起来，最终作为这台机器的并行上限。它不是库存，也不是缓存，而是一个直接参与配方判定的能力值。

`跨配方线程` 指的是机器可以同时处理多少条不同配方路线。它更像“同时开几个工位”，不是把单个配方做得更快，而是让多个配方一起跑。

各部件向控制器提供线程额度，控制器累加后得到额外线程数。线程数描述可同时处理的配方线路，并行数描述同一配方可同时执行的份数。

所以它们不是一回事：

* 并行高，单个配方吞吐更强。
* 线程高，不同配方切换和同时推进更灵活。

## 核心部件

### <ItemLink id="gt_shanhai:divergence_engine" />

<ItemLink id="gt_shanhai:divergence_engine" /> 是可调并行和线程的控制件。它不是仓室，而是一个插在多方块里的并行/线程调参件。

* 槽 0 放 `太初并行子` 时，机器会启用并行调节，每个物品提供 `+32` 并行。
* 槽 1 放 `太初世线之种` 时，机器会启用线程调节，每个物品提供 `+8` 线程。
* 没有对应物品时，对应能力就回到基础值。

分别设置同一配方的并行份数与同时使用的配方线程数。产物倍率由相应设备或模块单独控制。

在控制器里，它会作为 `IParallelHatch` 和 `IThreadModifierPart` 参与最终汇总，所以它既能影响并行上限，也能影响跨配方线程。

### <ItemLink id="gt_shanhai:super_parallel_core" />

<ItemLink id="gt_shanhai:super_parallel_core" /> 是分子装配机用的超级并行核心，不是通用仓室，也不是普通并行模块。

它的职责更直接：只要分子装配机的控制器里装了它，相关逻辑就会把并行限制放开到 `Long.MAX_VALUE` / `Integer.MAX_VALUE` 级别，并把显示里的上限改成“无限”。换句话说，它不是慢慢加并行，而是直接解除分子装配机的并行上限门槛。

这意味着它的目标不是通用生产，而是专门给分子装配机做极限合成用的。装上它后，机器就不再受普通整数上限的束缚。

### <ItemLink id="gt_shanhai:recipe_thread_hatch" />

<ItemLink id="gt_shanhai:recipe_thread_hatch" /> 是负责开启**独立配方批次（多线程并行）**的专用仓室，可装在并行仓或物品输入仓位（完整机制与界面说明见[配方线程仓](recipe_thread_hatch.md)）。

* 不同于把多条配方捆绑成同一进度条的**跨配方合并**，独立配方批次会让每一批配方拥有独立的计时槽，快配方跑完立刻结算产出，不被慢配方拖慢。
* 放入已注册的原初线程增强物品即可按 `1 + 倍率 × 数量` 扩展批次容量，配置物不消耗，也不会覆盖宿主原本的并行仓。

<Column gap="2" fullWidth={true}>

> 左边是 <ItemLink id="gt_shanhai:divergence_engine" />，中间是 <ItemLink id="gt_shanhai:super_parallel_core" />，右边是 <ItemLink id="gt_shanhai:recipe_thread_hatch" />。\
> 前者管单配方并行和跨配方线程，中间管分子装配机的无限并行，后者管多批次独立计时与结算。\
> 先确认瓶颈是**同一配方的并行份数**、**可合并的配方线路数**，还是**各批次的独立计时**。

</Column>

## 适合场景

* 运行能力不足时，先核对并行和线程上限。
* 提高单一配方的并行份数。
* 让多条配方线路同时处理。
* 扩展分子装配机时，查阅超级并行核心条目。
