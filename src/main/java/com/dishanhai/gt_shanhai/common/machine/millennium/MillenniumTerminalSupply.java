package com.dishanhai.gt_shanhai.common.machine.millennium;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.items.tools.powered.WirelessTerminalItem;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalAeBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import org.gtlcore.gtlcore.api.pattern.AdvancedBlockPattern;
import org.gtlcore.gtlcore.common.data.GTLItems;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;

/** One server tick only. A successful debit is paired with its own storage and player action source. */
final class MillenniumTerminalSupply {
    private final ServerPlayer owner;
    private final List<Route> routes = new ArrayList<>();
    private final int[] order;
    private int nextSlot;

    MillenniumTerminalSupply(ServerPlayer owner) {
        this.owner = owner;
        this.order = slots(owner.getInventory().selected);
    }

    static int[] slots(int main) {
        if (!Inventory.isHotbarSlot(main)) throw new IllegalArgumentException("Invalid selected slot");
        int[] result = new int[Inventory.INVENTORY_SIZE + 1];
        result[0] = main;
        result[1] = Inventory.SLOT_OFFHAND;
        int next = 2;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) if (i != main) result[next++] = i;
        return result;
    }

    /** Only one block at a time. Nothing is reserved for a later position or left pending between ticks. */
    Receipt take(Item item) {
        var key = AEItemKey.of(item);
        // Opening a universal terminal's host may select its initial module. Only resolve a later
        // terminal after all earlier sources have actually failed to provide this particular block.
        for (int i = 0; i < routes.size() || nextSlot < order.length; ) {
            if (i == routes.size()) {
                int slot = order[nextSlot++];
                var stack = owner.getInventory().getItem(slot);
                if (stack.isEmpty()) continue;
                Route next = resolve(owner, slot, stack, false);
                if (next == null) continue;
                routes.add(next);
            }
            Route route = routes.get(i++);
            if (route.live(owner) && route.account.withdraw(key)) {
                if (route.account.terminal != null) owner.getInventory().setChanged();
                return new Receipt(route.account, key);
            }
        }
        return null;
    }

    List<Connection> connections() {
        var result = new ArrayList<Connection>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<IGrid, Boolean>());
        for (int slot : order) {
            var stack = owner.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            var route = resolve(owner, slot, stack, true);
            if (route != null && route.live(owner) && seen.add(route.grid))
                result.add(new Connection(route, stack.getTag() == null ? null : stack.getTag().copy()));
        }
        return List.copyOf(result);
    }

    record Connection(Route route, CompoundTag tag) {
        IGrid grid() { return route.grid(); }
        IActionSource source() { return route.account().source(); }
        boolean live(ServerPlayer owner) {
            return Objects.equals(tag, route.stack.getTag()) && route.live(owner);
        }
        long available(AEItemKey key, long limit) {
            return route.account().storage().extract(key, limit, Actionable.SIMULATE, source());
        }
    }

    record Receipt(Account account, AEItemKey key) {
        boolean restore() {
            return account.storage.insert(key, 1, Actionable.MODULATE, account.source) == 1;
        }
    }

    record Account(MEStorage storage, IActionSource source, WirelessTerminalMenuHost terminal) {
        boolean withdraw(AEItemKey key) {
            if (terminal != null) {
                return StorageHelper.poweredExtraction(terminal, storage, key, 1, source, Actionable.MODULATE) == 1;
            }
            return storage.extract(key, 1, Actionable.MODULATE, source) == 1;
        }
    }

    private record Route(int slot, ItemStack stack, IGrid grid, IGridNode node, GlobalPos bound,
                         Account account) {
        boolean live(ServerPlayer owner) {
            if (owner.getInventory().getItem(slot) != stack || stack.isEmpty()
                    || !grid.getEnergyService().isNetworkPowered()) return false;
            if (account.terminal != null) {
                var wireless = (WirelessTerminalItem) stack.getItem();
                if (!wireless.hasPower(owner, .5, stack)) return false;
                // AE2 refreshes the nearest in-range access point here. WUT may use its active quantum bridge.
                var access = account.terminal.getActionableNode();
                if (access == null || !access.isOnline() || access.getGrid() != grid) return false;
                var target = access.getLevel();
                return target != null && owner.serverLevel().getServer().getLevel(target.dimension()) == target;
            }
            return permitted(owner, bound) && node.isOnline() && node.getGrid() == grid;
        }
    }

    static BlockPos gtlBinding(CompoundTag root, String dimension) {
        if (root == null || !root.contains("AEMode", Tag.TAG_BYTE) || root.getByte("AEMode") != 1) return null;
        CompoundTag pos = root.getCompound("BoundAE");
        if (!dimension.equals(pos.getString("dim")) || !pos.contains("X", Tag.TAG_INT)
                || !pos.contains("Y", Tag.TAG_INT) || !pos.contains("Z", Tag.TAG_INT)) return null;
        return new BlockPos(pos.getInt("X"), pos.getInt("Y"), pos.getInt("Z"));
    }

    static GlobalPos shanhaiBinding(ItemStack terminal) {
        var root = terminal.getTagElement(ShanhaiUltimateTerminalConfig.ROOT_KEY);
        if (root == null || !root.getCompound("BoundAE").contains("Pos", Tag.TAG_LONG)) return null;
        // The config reader upgrades legacy flags and assigns an id. Never rewrite a carried stack while scanning.
        ItemStack read = terminal.copy();
        return ShanhaiUltimateTerminalConfig.isAeMode(read) ? ShanhaiUltimateTerminalConfig.getBoundAe(read) : null;
    }

    private static Route resolve(ServerPlayer owner, int slot, ItemStack stack, boolean quote) {
        var level = owner.serverLevel();
        if (stack.is(DShanhaiItems.ULTIMATE_TERMINAL.get())) {
            var bound = shanhaiBinding(stack);
            if (bound == null || !permitted(owner, bound)) return null;
            var context = ShanhaiTerminalAeBinding.resolve(owner, stack.copy());
            if (context == null) return null;
            var node = context.host().getActionableNode();
            if (node == null) return null;
            return new Route(slot, stack, context.grid(), node, bound,
                    new Account(context.storage(), context.source(), null));
        }
        if (stack.is(GTLItems.ULTIMATE_TERMINAL.get())) {
            var pos = gtlBinding(stack.getTag(), level.dimension().location().toString());
            if (pos == null) return null;
            var bound = GlobalPos.of(level.dimension(), pos);
            if (!permitted(owner, bound)) return null;
            var block = level.getBlockEntity(pos);
            var node = block == null ? null : AdvancedBlockPattern.getGridNode(block);
            if (node == null || !node.isOnline() || node.getGrid() == null) return null;
            var grid = node.getGrid();
            return new Route(slot, stack, grid, node, bound,
                    new Account(grid.getStorageService().getInventory(), IActionSource.ofPlayer(owner), null));
        }
        if (stack.getItem() instanceof WirelessTerminalItem wireless) {
            // WUT may provide a quantum bridge through its own host. Do not replace the host with a raw grid.
            try {
                var grid = wireless.getLinkedGrid(stack.copy(), level, null);
                var hosted = quote ? stack.copy() : stack;
                if (grid == null || !wireless.hasPower(owner, .5, stack)
                        || !(wireless.getMenuHost(owner, slot, hosted, null) instanceof WirelessTerminalMenuHost host)
                        || host.getItemStack() != hosted || !host.rangeCheck()) return null;
                var storage = host.getInventory();
                if (storage == null) return null;
                return new Route(slot, stack, grid, null, null,
                        new Account(storage, IActionSource.ofPlayer(owner, host), host));
            } catch (IllegalArgumentException | IllegalStateException | NullPointerException invalidTerminal) {
                // Some third-party universal terminals cannot construct a host for a missing module.
                return null;
            }
        }
        return null;
    }

    private static boolean permitted(ServerPlayer owner, GlobalPos bound) {
        ServerLevel level = owner.serverLevel().getServer().getLevel(bound.dimension());
        BlockPos pos = bound.pos();
        return level != null && level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.hasChunkAt(pos) && level.mayInteract(owner, pos)
                && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(owner, level, pos));
    }

    private static class Claims {
        static boolean allows(ServerPlayer owner, ServerLevel level, BlockPos pos) {
            var api = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api();
            if (!api.isManagerLoaded()) return false;
            var manager = api.getManager();
            var claim = manager.getChunk(new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, pos));
            return claim == null || manager.getBypassProtection(owner.getUUID())
                    || claim.getTeamData().canPlayerUse(owner, dev.ftb.mods.ftbchunks.api.FTBChunksProperties.BLOCK_INTERACT_MODE);
        }
    }
}
