package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** The builder and AE preflight accept only a plain part or the exact panel dropped by the block. */
public final class HelioliftMaterials {
    private final Map<BlockState, Long> recovered = new IdentityHashMap<>();
    private final Function<BlockState, Long> stock;

    public HelioliftMaterials(Function<BlockState, Long> stock) {
        this.stock = stock;
    }

    /** Spend each recovered finish once, before pooling the remaining plain parts. */
    public boolean useRecoveredPanel(BlockState state) {
        long available = recovered.computeIfAbsent(state, stock);
        if (available <= 0) return false;
        recovered.put(state, available - 1);
        return true;
    }

    public static boolean isController(String id) {
        if ((GTDishanhaiMod.MOD_ID + ":" + HelioliftControllerMachine.ID).equals(id)) return true;
        for (var tier : HelioliftLayout.Tier.values()) {
            if ((GTDishanhaiMod.MOD_ID + ":" + tier.controllerId()).equals(id)) return true;
        }
        return false;
    }

    public static ItemStack panelStack(BlockState state) {
        if (!(state.getBlock() instanceof HelioliftPanel panel)) return ItemStack.EMPTY;
        return panelStack(panel.asItem(), state.getValue(panel.pattern()));
    }

    static ItemStack panelStack(Item item, int finish) {
        var stack = new ItemStack(item);
        stack.getOrCreateTagElement(BlockItem.BLOCK_STATE_TAG).putString("panel", Integer.toString(finish));
        return stack;
    }
}
