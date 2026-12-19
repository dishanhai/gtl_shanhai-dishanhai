package com.dishanhai.gt_shanhai.common.machine.millennium;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.shop.ShopAutoCraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Counts a construction site's usable deficit. It never consumes or places a block. */
final class MillenniumBuildQuote {
    static boolean eligible(int installed, int selected) {
        return selected >= 2 && selected <= 4 && selected > installed;
    }

    record Need(Map<Item, Long> open, int unloaded, int blocked) {}
    record Stock(Map<AEKey, BigInteger> missing, Map<AEKey, BigInteger> reserved, List<Component> notes) {}

    static Need survey(MillenniumControllerMachine host, ServerLevel level, ServerPlayer player, int grade) {
        Map<Item, Long> open = new LinkedHashMap<>();
        int unloaded = 0, blocked = 0;
        for (var cell : MillenniumStructure.additions(grade)) {
            var pos = cell.world(host.getPos(), host.getFrontFacing());
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) { blocked++; continue; }
            if (!level.hasChunkAt(pos)) { unloaded++; continue; }
            var wanted = DShanhaiBlocks.MILLENNIUM_SHELL.get(cell.symbol()).get().defaultBlockState();
            var found = level.getBlockState(pos);
            if (found == wanted) continue;
            var item = wanted.getBlock().asItem();
            if (!found.isAir() || !MachineEditAccess.allowed(player, pos)
                    || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(item))) {
                blocked++;
                continue;
            }
            open.merge(item, 1L, Long::sum);
        }
        return new Need(open, unloaded, blocked);
    }

    static long residual(long want, long available) {
        return Math.max(0L, want - Math.min(want, Math.max(0L, available)));
    }

    static Stock account(Need need, Map<Item, Long> local,
                         List<MillenniumTerminalSupply.Connection> network, IGrid submit) {
        Map<AEKey, BigInteger> shortages = new LinkedHashMap<>();
        Map<AEKey, BigInteger> retain = new LinkedHashMap<>();
        var keys = new LinkedHashMap<AEKey, Long>();
        need.open.forEach((item, amount) -> keys.put(AEItemKey.of(item), residual(amount, local.getOrDefault(item, 0L))));
        var pending = new LinkedHashMap<AEKey, BigInteger>();
        for (var connection : network) {
            var grid = connection.grid();
            for (var row : keys.entrySet()) {
                long remaining = row.getValue();
                if (remaining == 0) continue;
                long stock = connection.available((AEItemKey) row.getKey(), remaining);
                long left = residual(remaining, stock);
                row.setValue(left);
                if (submit == grid && left < remaining)
                    retain.put(row.getKey(), BigInteger.valueOf(remaining - left));
            }
            ShopAutoCraft.pendingNetworkOutputs(grid, keys.keySet()).forEach((key,value) -> pending.merge(key,value,BigInteger::add));
        }
        for (var row : keys.entrySet()) {
            long left = row.getValue();
            BigInteger after = BigInteger.valueOf(left).subtract(pending.getOrDefault(row.getKey(), BigInteger.ZERO));
            if (after.signum() > 0) shortages.put(row.getKey(), after);
        }
        var notes = new ArrayList<Component>();
        if (need.unloaded > 0) notes.add(label("unknown_cells", need.unloaded));
        if (need.blocked > 0) notes.add(label("blocked_cells", need.blocked));
        return new Stock(shortages, retain, List.copyOf(notes));
    }

    static Component label(String id, Object... args) {
        return Component.translatable("gt_shanhai.millennium.ui.order." + id, args);
    }
}
