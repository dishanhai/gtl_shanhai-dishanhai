package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.common.item.StarfallItems;
import com.dishanhai.gt_shanhai.common.item.StarfallRecovery.Result;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** A live work window supplies the calculation. Only the operator's inventory changes. */
final class StarfallForecast {
    private StarfallForecast() {}

    static boolean processing(OrbitalComputation orbit, long sample, long now) {
        return sample >= 0 && now >= sample && now - sample < OrbitalComputation.WINDOW_TICKS
                && orbit.getEnabled() && orbit.getComputing();
    }

    static Result issue(ServerPlayer player, BlockPos pos) {
        if (!ChaosConstruction.processingSamples(player.serverLevel(), pos)) return Result.IDLE;
        var inventory = player.getInventory();
        return exchange(inventory.items, inventory.selected, StarfallItems.RELIC.get(), StarfallItems.PREDICTION.get());
    }

    static Result exchange(List<ItemStack> slots, int selected, Item relic, Item prediction) {
        var held = slots.get(selected);
        if (!held.is(relic)) return Result.DENIED;
        var product = new ItemStack(prediction);
        if (held.getCount() == 1) {
            slots.set(selected, product);
            return Result.FORECAST;
        }
        int free = -1;
        for (int i = 0; i < slots.size(); i++) {
            var other = slots.get(i);
            if (other.isEmpty() && free < 0) free = i;
            if (ItemStack.isSameItemSameTags(product, other) && other.getCount() < other.getMaxStackSize()) {
                other.grow(1);
                held.shrink(1);
                return Result.FORECAST;
            }
        }
        if (free < 0) return Result.FULL;
        slots.set(free, product);
        held.shrink(1);
        return Result.FORECAST;
    }
}
