package com.shanhai.common.luck.enchant;

/**
 * {@code EnchantmentMenu} 上被 mixin 追加的<b>5 个 DataSlot 的只读视图</b>（duck 接口）。
 *
 * <h2>为什么要 duck 接口</h2>
 * {@code AbstractContainerMenu} 的 {@code dataSlots} 是 <b>private 且没有 getter</b>，
 * 所以"面板要读的那个数"只能由 menu 自己给。mixin（{@code ShanhaiEnchantmentMenuLuckMixin}）
 * 把 5 个 {@code DataSlot} 挂在 {@code EnchantmentMenu} 上并实现本接口，
 * 客户端与服务端两侧都能 {@code (ShanhaiEnchantLuckMenu) (Object) menu} 读到同一份值
 * （原版 {@code ClientboundContainerSetDataPacket} 负责把它们同步过去，<b>零新增网络包</b>）。
 *
 * <h2>5 个槽的含义（值都是 small int ⇒ 装得进 DataSlot 的 short 通道）</h2>
 * <pre>
 *   power    -1 = 这次会话没武装；否则 = 书架等级（vanilla 那个 float 的 (int) 截断）
 *   status   {@link ShanhaiEnchantLuck#STATUS_UNARMED} / {@code READY} / {@code OK} / {@code 1000+n}（失败原因）
 *   row      应用成功时"玩家该点第几行"（0/1/2），-1 = 未定
 *   index    玩家选中的附魔在"可附魔列表"里的下标
 *   level    玩家选中的目标等级
 * </pre>
 */
public interface ShanhaiEnchantLuckMenu {

    /** 书架等级（{@code -1} = 未武装 ⇒ 面板不画）。 */
    int shanhai$power();

    /** 状态码（见 {@link ShanhaiEnchantLuck}）。 */
    int shanhai$status();

    /** 应用成功时的那一行（0/1/2）；{@code -1} = 未定。 */
    int shanhai$row();

    /** 选中的附魔下标（{@link ShanhaiEnchantLuck#available(net.minecraft.world.item.ItemStack)} 的下标）。 */
    int shanhai$selectedIndex();

    /** 选中的目标等级。 */
    int shanhai$selectedLevel();

    /** 写选中项（服务端在收到按钮点击时写；客户端只用来本地即时反馈）。 */
    void shanhai$select(int index, int level);
}
