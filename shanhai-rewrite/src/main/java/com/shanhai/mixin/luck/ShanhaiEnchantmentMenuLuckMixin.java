package com.shanhai.mixin.luck;

import com.shanhai.common.luck.enchant.ShanhaiEnchantLuck;
import com.shanhai.common.luck.enchant.ShanhaiEnchantLuckMenu;
import com.shanhai.common.luck.ShanhaiLuckState;
import com.shanhai.mixin.luck.ShanhaiEnchantMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 附魔台那条功能的<b>服务端半个身子</b>：追加 5 个 {@code DataSlot} + 在 {@code clickMenuButton} 里
 * 认领我们自己的按钮号。
 *
 * <h2>一、为什么是 5 个 DataSlot（而不是新开一个网络包）</h2>
 * 取证结论：{@code ClientboundContainerSetDataPacket} 的 value 是 <b>short</b>（只能装小整数），
 * 但它走的是<b>原版现成通道</b>（{@code AbstractContainerMenu#addDataSlot} + {@code broadcastChanges}）
 * ⇒ <b>零新增网络包</b>。上行也一样：复用 {@code ServerboundContainerButtonClickPacket}，
 * 客户端用 {@code MultiPlayerGameMode#handleInventoryButtonClick} 发（原版三行附魔按钮走的就是它）。
 *
 * <h2>二、按钮号约定（{@code buttonId} 是 <b>byte</b> ⇒ 只能 0..127）</h2>
 * <pre>
 *   0,1,2     原版三行附魔（原样放行，绝不拦）
 *   4 + i     选中"可附魔列表"第 i 项（i ∈ [0,55]，与 {@link ShanhaiEnchantLuck#MAX_ENTRIES} 对齐）
 *   60 + L    把目标等级设成 L（L ∈ [1,20]）
 *   127       应用（= 搜种子 + 写回）
 * </pre>
 * 三行原版按钮的 {@code costs[]} 与点击流程<b>一个字节都没动</b>：我们只认 {@code id >= 3}。
 *
 * <h2>三、为什么在构造器 TAIL 里加槽</h2>
 * 原版 {@code EnchantmentMenu} 在构造器最后已经 {@code addDataSlot} 了 10 个（costs×3 / seed /
 * enchantClue×3 / levelClue×3）。我们的 5 个必须是<b>第 11..15 个</b>，客户端那边的 menu 由同一个
 * 构造器构造 ⇒ 下标天然一致（客户端读的就是同一批 DataSlot 的镜像值）。
 * ⚠️ 只对 3 参构造器注入：2 参那个委托给 3 参那个，两处都注入就会装两遍 10 个槽。
 */
@Mixin(EnchantmentMenu.class)
public abstract class ShanhaiEnchantmentMenuLuckMixin implements ShanhaiEnchantLuckMenu {

    /**
     * 拿 {@code enchantSlots} / {@code access}（都是 {@code private} 字段）。
     *
     * <p>🔴 <b>不能用 {@code @Shadow}</b>（2026-11-29 冒烟实测）：本类的 refmap 里
     * <b>没有字段映射</b>（只生成了方法映射），于是 {@code @Shadow} 拿原始名
     * {@code enchantSlots} 去 SRG 类里找 ⇒
     * 「{@code @Shadow field enchantSlots was not located in the target class EnchantmentMenu}」
     * ⇒ 整个 mixin <b>apply failed</b>（附魔功能整体失效）。
     * ✅ 走已经存在的 {@link ShanhaiEnchantMenuAccessor}（它的 refmap 里有
     * {@code enchantSlots→f_39449_} / {@code access→f_39450_}）。
     */
    @Unique
    private Container shanhai$enchantSlotsRef() {
        return ((ShanhaiEnchantMenuAccessor) (Object) this).shanhai$enchantSlots();
    }

    @Unique
    private ContainerLevelAccess shanhai$accessRef() {
        return ((ShanhaiEnchantMenuAccessor) (Object) this).shanhai$access();
    }

    /**
     * 拿到父类的 {@code addDataSlot}（{@code protected}）。
     *
     * <p>🔴 <b>不能用 {@code @Shadow}</b>（2026-11-29 冒烟实测）：它定义在父类
     * {@code AbstractContainerMenu} 上，而 {@code @Shadow} <b>只对目标类自己的方法</b>生效 ⇒ 判
     * 「{@code @Shadow method addDataSlot ... was not located in the target class EnchantmentMenu}」，
     * 整个 mixin <b>apply failed</b>（附魔功能整体失效）。
     * 也不能直接 {@code this.shanhai$addDataSlot(...)}（mixin 编译期不继承目标类）。
     * ⇒ 走 {@link ShanhaiAbstractContainerMenuInvoker} 强转。
     */
    @Unique
    private DataSlot shanhai$addDataSlot(DataSlot slot) {
        return ((ShanhaiAbstractContainerMenuInvoker) (Object) this).shanhai$invokeAddDataSlot(slot);
    }

    /** 这个 menu 属于谁（构造器里从 {@code Inventory#player} 抓；客户端那份是 ClientPlayer）。 */
    @Unique
    private Player shanhai$owner;

    @Unique
    private DataSlot shanhai$powerSlot;
    @Unique
    private DataSlot shanhai$statusSlot;
    @Unique
    private DataSlot shanhai$rowSlot;
    @Unique
    private DataSlot shanhai$indexSlot;
    @Unique
    private DataSlot shanhai$levelSlot;

    // ================================================================ 构造：挂 5 个槽

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("TAIL"), require = 0)
    private void shanhai$initSlots(int id, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
        this.shanhai$owner = inventory == null ? null : inventory.player;
        this.shanhai$powerSlot = this.shanhai$addDataSlot(DataSlot.standalone());
        this.shanhai$statusSlot = this.shanhai$addDataSlot(DataSlot.standalone());
        this.shanhai$rowSlot = this.shanhai$addDataSlot(DataSlot.standalone());
        this.shanhai$indexSlot = this.shanhai$addDataSlot(DataSlot.standalone());
        this.shanhai$levelSlot = this.shanhai$addDataSlot(DataSlot.standalone());
        this.shanhai$powerSlot.set(-1);
        this.shanhai$statusSlot.set(ShanhaiEnchantLuck.STATUS_UNARMED);
        this.shanhai$rowSlot.set(-1);
        this.shanhai$indexSlot.set(0);
        this.shanhai$levelSlot.set(1);
    }

    // ================================================================ 每次重算报价时刷新"武装状态"

    /**
     * {@code slotsChanged} TAIL：把"这次会话有没有武装"与"书架等级"写进 DataSlot。
     *
     * <p>只在<b>服务端</b>那份算（客户端那份由 {@code DataSlot} 同步过来，重复算反而会打架）。
     * 原版的报价/列表计算在这之前已经做完，我们<b>不参与、不修改</b>。
     */
    @Inject(method = "slotsChanged", at = @At("TAIL"), require = 0)
    private void shanhai$refreshArmedState(Container container, CallbackInfo ci) {
        if (!(this.shanhai$owner instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (this.shanhai$powerSlot == null) {
            return;
        }
        if (container != this.shanhai$enchantSlotsRef()) {
            return;
        }
        final BlockPos pos = this.shanhai$pos();
        final boolean armed = pos != null
                && ShanhaiLuckState.isEnchantArmed(serverPlayer, pos)
                && ShanhaiLuckState.hasSampler(serverPlayer);
        if (!armed) {
            this.shanhai$powerSlot.set(-1);
            this.shanhai$statusSlot.set(ShanhaiEnchantLuck.STATUS_UNARMED);
            this.shanhai$rowSlot.set(-1);
            return;
        }
        final int power = this.shanhai$powerOf(pos);
        this.shanhai$powerSlot.set(power);
        this.shanhai$statusSlot.set(ShanhaiEnchantLuck.STATUS_READY);
        this.shanhai$rowSlot.set(-1);
    }

    // ================================================================ 按钮

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true, require = 0)
    private void shanhai$onClickMenuButton(Player player, int buttonId, CallbackInfoReturnable<Boolean> cir) {
        if (buttonId < 3) {
            return;                     // 原版三行：原样放行
        }
        cir.setReturnValue(this.shanhai$handleOwnButton(player, buttonId));
    }

    /** 认领 {@code id >= 3} 的按钮（永远返回 {@code true}：等价于"这个点击被处理了"）。 */
    @Unique
    private boolean shanhai$handleOwnButton(Player player, int buttonId) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;                // 客户端没有权威；服务端会自己走一遍
        }
        if (this.shanhai$powerSlot == null) {
            return true;
        }
        final int power = this.shanhai$powerSlot.get();
        if (power < 0) {
            this.shanhai$statusSlot.set(ShanhaiEnchantLuck.FAIL_BASE + ShanhaiEnchantLuck.FAIL_NOT_ARMED);
            serverPlayer.displayClientMessage(Component.literal("§d概率场§7：这次附魔台会话没有武装 —— "
                    + "请手持概率场采样器对附魔台 §fshift 右键§7 一次"), false);
            return true;
        }
        // 60 + L：改目标等级
        if (buttonId >= 60 && buttonId < 60 + 32) {
            final int level = buttonId - 60;
            this.shanhai$levelSlot.set(Math.max(1, Math.min(20, level)));
            this.shanhai$statusSlot.set(ShanhaiEnchantLuck.STATUS_READY);
            return true;
        }
        // 127：应用
        if (buttonId == 127) {
            this.shanhai$apply(serverPlayer);
            return true;
        }
        // 4 + i：选中第 i 项（选中的同时把等级顶到它的最高级，玩家再按 ◀▶ 调）
        final int index = buttonId - 4;
        if (index >= 0) {
            final ItemStack stack = this.shanhai$enchantSlotsRef().getItem(0);
            final var entries = ShanhaiEnchantLuck.available(stack);
            if (index < entries.size()) {
                this.shanhai$indexSlot.set(index);
                this.shanhai$levelSlot.set(entries.get(index).maxLevel());
                this.shanhai$statusSlot.set(ShanhaiEnchantLuck.STATUS_READY);
            }
        }
        return true;
    }

    /** 应用：搜种子 + 写回 + 复核（全部实现在 {@link ShanhaiEnchantLuck#apply}）。 */
    @Unique
    private void shanhai$apply(ServerPlayer player) {
        final int index = this.shanhai$indexSlot.get();
        final int level = this.shanhai$levelSlot.get();
        final ShanhaiEnchantLuck.Result result =
                ShanhaiEnchantLuck.apply(player, (EnchantmentMenu) (Object) this, index, level);
        this.shanhai$statusSlot.set(result.status());
        this.shanhai$rowSlot.set(result.row());
        if (result.status() == ShanhaiEnchantLuck.STATUS_OK) {
            player.displayClientMessage(Component.literal("§d概率场§a：已就绪 —— 请点 §f第 "
                    + (result.row() + 1) + " 行§a（那一行就是目标附魔）"), false);
        } else {
            final int reason = ShanhaiEnchantLuck.reasonOf(result.status());
            player.displayClientMessage(Component.literal("§d概率场§c：没有修改 —— "
                    + ShanhaiEnchantLuck.reasonText(reason)), false);
        }
    }

    // ================================================================ 位置 / 书架等级

    /** 附魔台的方块坐标（拿不到 ⇒ {@code null}）。 */
    @Unique
    private BlockPos shanhai$pos() {
        final BlockPos[] box = {null};
        try {
            this.shanhai$accessRef().execute((level, pos) -> box[0] = pos);
        } catch (Throwable ignored) {
            return null;
        }
        return box[0];
    }

    /** 书架等级（world 里现算；拿不到按 0）。 */
    @Unique
    private int shanhai$powerOf(BlockPos pos) {
        final int[] box = {0};
        try {
            this.shanhai$accessRef().execute((level, at) -> box[0] = ShanhaiEnchantLuck.computePower(level, at));
        } catch (Throwable ignored) {
            return 0;
        }
        return box[0];
    }

    // ================================================================ duck 接口实现

    @Override
    public int shanhai$power() {
        return this.shanhai$powerSlot == null ? -1 : this.shanhai$powerSlot.get();
    }

    @Override
    public int shanhai$status() {
        return this.shanhai$statusSlot == null ? ShanhaiEnchantLuck.STATUS_UNARMED : this.shanhai$statusSlot.get();
    }

    @Override
    public int shanhai$row() {
        return this.shanhai$rowSlot == null ? -1 : this.shanhai$rowSlot.get();
    }

    @Override
    public int shanhai$selectedIndex() {
        return this.shanhai$indexSlot == null ? 0 : this.shanhai$indexSlot.get();
    }

    @Override
    public int shanhai$selectedLevel() {
        return this.shanhai$levelSlot == null ? 1 : this.shanhai$levelSlot.get();
    }

    @Override
    public void shanhai$select(int index, int level) {
        if (this.shanhai$indexSlot != null) {
            this.shanhai$indexSlot.set(Math.max(0, index));
        }
        if (this.shanhai$levelSlot != null) {
            this.shanhai$levelSlot.set(Math.max(1, level));
        }
    }
}
