package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.function.Predicate;

/** Only a loaded, operating controller and its online owner may advance an order. */
final class MillenniumAssembly {
    private final MillenniumControllerMachine host;
    private final ServerLevel level;
    private final ServerPlayer owner;
    private final List<ItemBusPartMachine> inputs = new ArrayList<>();
    private MillenniumTerminalSupply terminals;

    private MillenniumAssembly(MillenniumControllerMachine host, ServerLevel level, ServerPlayer owner) {
        this.host = host;
        this.level = level;
        this.owner = owner;
        for (var part : host.getParts()) {
            if (part.self() instanceof ItemBusPartMachine bus && !(bus instanceof IGridConnectedMachine)
                    && bus.getInventory().getHandlerIO() == IO.IN && !bus.isInValid()
                    && MillenniumStructure.port(MillenniumStructure.symbolAt(host.getPos(), host.getFrontFacing(), bus.getPos()))) {
                // Count physical inputs here. Recheck access before reading any slot in take().
                inputs.add(bus);
            }
        }
    }

    static void tick(MillenniumControllerMachine host, ServerLevel level) {
        if (MillenniumCreativeBuild.active(host)) return;
        var ledger = host.archive();
        var job = ledger.work();
        boolean retry = job.state().equals("material");
        if (retry ? !ledger.supplyRetryDue(level.getGameTime()) : !job.running() && !job.state().equals("offline")) return;
        var owner = level.getServer().getPlayerList().getPlayer(ledger.owner());
        if (owner == null || !owner.isAlive() || owner.level() != level || !host.canResearch()) {
            // A material retry may not silently regain an operator who logged out or lost access.
            ledger.hold(retry ? "paused" : "offline", ledger.cursor(), "", 0);
            return;
        }
        ledger.online();
        if (!ledger.access(owner, host).equals("write")) {
            ledger.hold("blocked", ledger.cursor(), "", 0);
            return;
        }
        if (!job.building() || job.target() > 4) {
            ledger.advance(0);
            return;
        }
        new MillenniumAssembly(host, level, owner).build(ledger, job);
    }

    static int end(int size, int duration, int ticks, int cursor) {
        // After a move or repaired gap recheck from the start, without ever doing a whole layer in one tick.
        return Math.min(size * (ticks + 1) / duration, cursor + (size + duration - 1) / duration);
    }

    private void build(MillenniumArchive ledger, MillenniumWork job) {
        var plan = MillenniumStructure.additions(job.target());
        int cursor = ledger.cursor();
        int due = plan.size() * (job.ticks() + 1) / job.duration();
        int end = end(plan.size(), job.duration(), job.ticks(), cursor);
        for (; cursor < end; cursor++) {
            var cell = plan.get(cursor);
            BlockPos pos = cell.world(host.getPos(), host.getFrontFacing());
            if (!host.canResearch() || !level.hasChunkAt(pos)) {
                ledger.hold("offline", cursor, "", 0);
                return;
            }
            BlockState wanted = DShanhaiBlocks.MILLENNIUM_SHELL.get(cell.symbol()).get().defaultBlockState();
            BlockState found = level.getBlockState(pos);
            if (found == wanted) continue;
            Item item = wanted.getBlock().asItem();
            if (!found.isAir() || !level.getWorldBorder().isWithinBounds(pos)
                    || !MachineEditAccess.allowed(owner, pos) || !owner.mayUseItemAt(pos, Direction.UP, new ItemStack(item))) {
                ledger.hold("blocked", cursor, "", 0);
                return;
            }
            var supply = take(item);
            if (supply == Refusal.MATERIAL) {
                if (ledger.work().state().equals("material") && cursor == ledger.cursor()) return;
                int remaining = remaining(plan, cursor, host.getPos(), host.getFrontFacing(),
                        level::hasChunkAt, at -> level.getBlockState(at) == wanted);
                if (remaining == 0) ledger.hold("offline", cursor, "", 0);
                else ledger.hold("material", cursor, cell.name(), remaining);
                return;
            }
            if (!(supply instanceof Payment payment) || !place(pos, wanted, payment)) {
                ledger.hold("blocked", cursor, "", 0);
                return;
            }
            ledger.supplyAvailable();
        }
        ledger.supplyAvailable();
        if (cursor < due) {
            ledger.delivered(cursor);
            return;
        }
        if (cursor == plan.size() && !host.certifyLayer(job.target())) {
            // A previously delivered block may have been removed before the last tick.
            ledger.hold("blocked", 0, "", 0);
            return;
        }
        ledger.advance(cursor);
    }

    /** Only report observable gaps. A later unloaded cell is checked when construction reaches it. */
    static int remaining(List<MillenniumStructure.Cell> plan, int cursor, BlockPos host, Direction front,
                         Predicate<BlockPos> loaded, Predicate<BlockPos> installed) {
        char symbol = plan.get(cursor).symbol();
        int missing = 0;
        for (int i = cursor; i < plan.size(); i++) {
            var cell = plan.get(i);
            if (cell.symbol() != symbol) continue;
            BlockPos at = cell.world(host, front);
            if (loaded.test(at) && !installed.test(at)) missing++;
        }
        return missing;
    }

    private sealed interface Supply {}
    private sealed interface Payment extends Supply {}
    private record Local(ItemBusPartMachine bus, int slot, ItemStack stack) implements Payment {}
    private record Network(MillenniumTerminalSupply.Receipt receipt) implements Payment {}
    enum Refusal implements Supply {
        MATERIAL, BLOCKED;

        static Refusal shortage(boolean installed, boolean inspected) {
            return installed && !inspected ? BLOCKED : MATERIAL;
        }
    }

    static Map<Item, Long> available(MillenniumControllerMachine host, ServerLevel level,
                                     ServerPlayer owner, Map<Item, Long> demand) {
        if (demand.isEmpty()) return Map.of();
        var assembly = new MillenniumAssembly(host, level, owner);
        var stock = new LinkedHashMap<Item, Long>();
        for (var bus : assembly.inputs) {
            // An unobservable input can contain what we intend to order. Do not guess.
            if (!assembly.accessible(bus)) return null;
            var inv = bus.getInventory();
            for (int i = 0; i < inv.getSlots(); i++) {
                var stack = inv.getStackInSlot(i);
                if (stack.isEmpty() || stack.hasTag() || !demand.containsKey(stack.getItem())) continue;
                var item = stack.getItem();
                long left = demand.get(item) - stock.getOrDefault(item, 0L);
                if (left <= 0) continue;
                var simulated = inv.extractItemInternal(i, (int) Math.min(left, stack.getCount()), true);
                if (simulated.is(item) && !simulated.hasTag()) stock.merge(item, (long) simulated.getCount(), Long::sum);
            }
        }
        return stock;
    }

    private boolean accessible(ItemBusPartMachine bus) {
        return !bus.isInValid() && level.hasChunkAt(bus.getPos()) && bus.isWorkingEnabled()
                && MachineEditAccess.allowed(owner, bus.getPos()) && MetaMachine.getMachine(level, bus.getPos()) == bus;
    }

    private Supply take(Item item) {
        boolean inspected = false;
        for (var bus : inputs) {
            if (!accessible(bus)) continue;
            inspected = true;
            var storage = bus.getInventory();
            for (int i = 0; i < storage.getSlots(); i++) {
                var stack = storage.getStackInSlot(i);
                if (!stack.is(item) || stack.hasTag()) continue;
                var paid = storage.extractItemInternal(i, 1, false);
                if (paid.isEmpty()) continue;
                var payment = new Local(bus, i, paid);
                if (paid.is(item) && !paid.hasTag() && paid.getCount() == 1) return payment;
                refund(payment);
                return Refusal.BLOCKED;
            }
        }
        // Defer even inspecting the player's terminals until the physical buses cannot deliver.
        if (terminals == null) terminals = new MillenniumTerminalSupply(owner);
        var paid = terminals.take(item);
        return paid == null ? Refusal.shortage(!inputs.isEmpty(), inspected) : new Network(paid);
    }

    private void refund(Payment payment) {
        ItemStack rest;
        if (payment instanceof Network network) {
            var receipt = network.receipt();
            if (receipt.restore()) return;
            rest = receipt.key().toStack(1);
            // Creative inventory.add may void a full-inventory remainder. Do not let a rejected refund vanish.
            var inventory = owner.getInventory();
            int slot = inventory.getSlotWithRemainingSpace(rest);
            if (slot < 0) slot = inventory.getFreeSlot();
            if (slot >= 0) inventory.add(slot, rest);
        } else {
            var local = (Local) payment;
            var bus = local.bus();
            rest = local.stack();
            if (!bus.isInValid() && level.hasChunkAt(bus.getPos()) && MetaMachine.getMachine(level, bus.getPos()) == bus) {
                rest = bus.getInventory().insertItemInternal(local.slot(), rest, false);
            }
        }
        if (!rest.isEmpty()) {
            BlockPos dock = host.getPos().relative(host.getFrontFacing());
            Containers.dropItemStack(level, dock.getX(), dock.getY(), dock.getZ(), rest);
        }
    }

    private boolean place(BlockPos pos, BlockState state, Payment paid) {
        boolean accepted = false;
        try {
            accepted = placeChecked(level, owner, pos, state);
            return accepted;
        } finally {
            // If a rollback failed and the paid block remains, it is counted on resumption, never duplicated.
            if (!accepted && level.getBlockState(pos) != state) refund(paid);
        }
    }

    static boolean placeChecked(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (!level.getBlockState(pos).isAir() || level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos, flags);
        if (!level.setBlock(pos, state, flags)) return false;
        boolean accepted = false;
        try {
            accepted = !ForgeEventFactory.onBlockPlace(owner, snapshot, Direction.UP) && level.getBlockState(pos) == state;
            return accepted;
        } finally {
            if (!accepted && level.getBlockState(pos) == state) snapshot.restore(true, false);
        }
    }
}
