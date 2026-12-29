package com.dishanhai.gt_shanhai.common.machine.heliolift;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches.Attached;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Inventory;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Network;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearchHatch;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.syncdata.managed.MultiManagedStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches.Operation.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

/** GTCEu's real handlers, with the block-entity host and the in-world access checks isolated. */
class HelioliftHatchesTest {
    private static final String IRON = "minecraft:iron_ingot";
    private static final String PURE = "minecraft:water";

    @TempDir Path directory;

    private static IMachineBlockEntity holder() {
        return (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (obj, method, args) -> null);
    }

    private static Attached attached(TieredIOPartMachine... parts) {
        return new Attached(List.of(parts), () -> true, ignored -> true);
    }

    /** No level or async field polling. Only a synchronous block-entity save request reaches this host. */
    private static final class SaveHost extends BlockEntity implements IMachineBlockEntity {
        private int changes;

        SaveHost() { super(BlockEntityType.CHEST, BlockPos.ZERO, Blocks.CHEST.defaultBlockState()); }

        @Override public long getOffset() { return 0; }
        @Override public MultiManagedStorage getRootStorage() { return null; }
        @Override public MetaMachine getMetaMachine() { return null; }
        @Override public void setChanged() { changes++; }
    }

    @Test void computationReceiversAreCheckedAtUseAndStaySeparateFromStorage() {
        var receiver = new MillenniumResearchHatch(new SaveHost());
        var bus = new ItemBusPartMachine(new SaveHost(), 0, IO.IN);
        bus.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 5), false);
        var formed = new AtomicBoolean(true);
        var permitted = new AtomicBoolean(true);
        var local = new Attached(List.of(bus), formed::get, part -> part == bus || permitted.get(), List.of(receiver));
        assertEquals(List.of(receiver), local.receivers());
        assertEquals(5, local.move(AVAILABLE, IRON, false, 10));
        permitted.set(false);
        assertTrue(local.receivers().isEmpty());
        assertEquals(5, local.move(AVAILABLE, IRON, false, 10));
        permitted.set(true);
        formed.set(false);
        assertTrue(local.receivers().isEmpty());
        assertEquals(-1, local.move(AVAILABLE, IRON, false, 10));
    }

    @Test void energyDebitsAndReturnsMarkEachChangedHatchBeforeTheReceipt() {
        var first = new SaveHost();
        var second = new SaveHost();
        var one = new EnergyHatchPartMachine(first, 1, IO.IN, 2);
        var two = new EnergyHatchPartMachine(second, 1, IO.IN, 2);
        one.energyContainer.addEnergy(7);
        two.energyContainer.addEnergy(11);
        var local = attached(one, two);
        assertEquals(18, local.move(AVAILABLE, EU.getId(), false, 100));
        assertEquals(0, first.changes + second.changes);
        assertEquals(18, local.move(TAKE, EU.getId(), false, 100));
        assertEquals(1, first.changes);
        assertEquals(1, second.changes);
        assertEquals(0, local.move(TAKE, EU.getId(), false, 100));
        assertEquals(18, local.move(SPACE, EU.getId(), false, 18));
        assertEquals(18, local.move(PUT, EU.getId(), false, 18));
        assertEquals(2, first.changes);
        assertEquals(1, second.changes);
        assertEquals(18, one.energyContainer.getEnergyStored());
    }

    @Test void mixedTransfersMarkOnlyPhysicalInputsAndOutputsThatActuallyMoved() {
        var items = new SaveHost();
        var fluids = new SaveHost();
        var bus = new ItemBusPartMachine(items, 0, IO.IN);
        var tank = new FluidHatchPartMachine(fluids, 1, IO.OUT, 1_000, 1);
        bus.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 5), false);
        var link = new HelioliftIndustrialBridge(new Grid().route(), new Grid().route(), null, attached(bus, tank));
        assertEquals(18, link.available(IRON, false));
        assertTrue(link.accepts(PURE, true, 10));
        assertEquals(0, items.changes + fluids.changes);
        assertEquals(8, link.extract(IRON, false, 8));
        assertEquals(1, items.changes);
        assertEquals(3, link.insert(PURE, true, 3));
        assertEquals(0, fluids.changes);
        assertEquals(10, link.insert(PURE, true, 10));
        assertEquals(7, tank.tank.getFluidInTank(0).getAmount());
        assertEquals(1, fluids.changes);
        assertEquals(2, link.extract(IRON, false, 2));
        assertEquals(1, items.changes);
    }

    @Test void constructionUsesOnlyPlainStacksAndRefundsOnlyOnExplicitPauseAndConsent() throws IOException {
        var bus = new ItemBusPartMachine(holder(), 1, IO.IN);
        var output = new ItemBusPartMachine(holder(), 0, IO.OUT);
        var power = new EnergyHatchPartMachine(holder(), 1, IO.IN, 2);
        var tagged = new ItemStack(Items.COPPER_INGOT, 9);
        tagged.getOrCreateTag().putBoolean("protected", true);
        bus.getInventory().insertItemInternal(0, tagged, false);
        bus.getInventory().insertItemInternal(1, new ItemStack(Items.COPPER_INGOT, 31), false);
        power.energyContainer.addEnergy(101);
        var local = attached(bus, output, power);
        try (var store = HelioliftStore.open(directory)) {
            var s = bind(store.ledger, Tier.STANDARD);
            var star = store.ledger.get("sol");
            HelioliftHatches.classic(store, s, (op, id, fluid, limit) -> fail("idle station inspected a hatch"));
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.UPGRADE, 1));
            HelioliftHatches.classic(store, s, local);
            assertEquals(31, s.account.balance(COPPER));
            assertEquals(101, s.account.balance(EU));
            assertEquals(0, power.energyContainer.getEnergyStored());
            assertEquals(9, bus.getInventory().getStackInSlot(0).getCount());
            assertTrue(bus.getInventory().getStackInSlot(1).isEmpty());
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.PAUSE, 0));
            power.energyContainer.addEnergy(60);
            HelioliftHatches.classic(store, s, local);
            assertEquals(60, power.energyContainer.getEnergyStored());
            assertEquals(31, s.account.balance(COPPER));
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            HelioliftHatches.classic(store, s, local);
            HelioliftHatches.classic(store, s, local);
            assertEquals(31, output.getInventory().getStackInSlot(0).getCount());
            assertEquals(161, power.energyContainer.getEnergyStored());
            assertEquals(0, s.account.balance(EU));
            assertEquals(0, s.account.balance(COPPER));
            assertEquals(4, s.exchange.watermark());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(directory)) {
            var s = store.ledger.get("sol").station;
            HelioliftHatches.classic(store, s, local);
            assertEquals(4, s.exchange.watermark());
            assertEquals(31, s.account.refunded(COPPER));
            assertEquals(101, s.account.refunded(EU));
        }
    }

    @Test void finalCalibrationDrawIsCappedAtTheUnpaidAmount() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = bind(store.ledger, Tier.STANDARD);
            var a = s.account;
            assertTrue(a.upgrade(1));
            long due = a.getPrice().powerBill(1);
            long step = 0;
            while (a.getPaidConstruction() < due - 17) {
                for (var key : LiftSupply.values()) {
                    long n = a.room(key);
                    if (key == EU) n = Math.min(n, due - 17 - a.imported(EU));
                    if (n > 0) a.deposit(key, n);
                }
                assertTrue(a.tick(++step, s.site.all, 0, ignored -> false) > 0);
            }
            var power = new EnergyHatchPartMachine(holder(), 1, IO.IN, 4);
            power.energyContainer.addEnergy(300);
            HelioliftHatches.classic(store, s, attached(power));
            assertEquals(17, a.balance(EU));
            assertEquals(283, power.energyContainer.getEnergyStored());
            assertEquals(17, a.tick(++step, s.site.all, 0, ignored -> false));
            assertEquals(1, a.getUnlocked());
            assertEquals(0, a.balance(EU));
            a.check();
        }
    }

    @Test void pausedExportOnlyReleasesTheSpaceActuallyAcceptedByThePhysicalBus() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = bind(store.ledger, Tier.STANDARD);
            install(s, 1);
            var a = s.account;
            assertTrue(a.start(false));
            for (int i = 0; i < HelioliftTariff.DURATION; i++) {
                fund(a);
                assertTrue(a.tick(a.getLastStep() + 1, s.site.all, 0, ignored -> false) > 0);
            }
            a.pause();
            var bus = new ItemBusPartMachine(holder(), 0, IO.OUT);
            var inv = bus.getInventory();
            inv.insertItemInternal(0, new ItemStack(Items.RAW_IRON, 60), false);
            HelioliftHatches.classic(store, s, attached(bus));
            assertEquals(64, a.pending(LiftProduct.IRON));
            assertEquals(60, inv.getStackInSlot(0).getCount());
            var star = store.ledger.get("sol");
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.EXPORT, 1));
            HelioliftHatches.classic(store, s, attached(bus));
            assertEquals(60, a.pending(LiftProduct.IRON));
            assertEquals(64, inv.getStackInSlot(0).getCount());
            HelioliftHatches.classic(store, s, attached(bus));
            assertEquals(1, s.exchange.watermark());
            inv.extractItemInternal(0, 64, false);
            HelioliftHatches.classic(store, s, attached(bus));
            assertEquals(0, a.pending(LiftProduct.IRON));
            assertEquals(60, inv.getStackInSlot(0).getCount());
            assertEquals(16, a.pending(LiftProduct.COPPER));
            a.check();
        }
    }

    @Test void ambiguousWritesLeaveAnOutstandingIntentAndAreNeverRetried() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = bind(store.ledger, Tier.STANDARD);
            assertTrue(s.account.upgrade(1));
            var writes = new AtomicInteger();
            HelioliftHatches.Storage local = (op, id, fluid, limit) -> {
                if (!id.equals(COPPER.getId())) return 0;
                if (op == AVAILABLE) return 9;
                assertEquals(TAKE, op);
                assertEquals(9, s.exchange.outstanding().quantity());
                writes.incrementAndGet();
                throw new IllegalStateException("receipt unavailable");
            };
            assertThrows(IllegalStateException.class, () -> HelioliftHatches.classic(store, s, local));
            assertTrue(s.exchange.busy());
            HelioliftHatches.classic(store, s, local);
            assertEquals(1, writes.get());
            assertEquals(0, s.account.balance(COPPER));
            assertThrows(IOException.class, store::seal);
        }
    }

    @Test void fluidQuotesRespectExactTagsOutputLocksAndUnknownInventory() {
        var in = new FluidHatchPartMachine(holder(), 1, IO.IN, 1_000, 4);
        var out = new FluidHatchPartMachine(holder(), 1, IO.OUT, 1_000, 1);
        var tag = new CompoundTag();
        tag.putInt("keep", 1);
        in.tank.setFluidInTank(0, FluidStack.create(Fluids.WATER, 1_000, tag));
        in.tank.setFluidInTank(1, FluidStack.create(Fluids.WATER, 850));
        var connected = new AtomicBoolean(true);
        var link = new HelioliftIndustrialBridge(null, null, null,
                new Attached(List.of(in, out), () -> true, part -> connected.get()));
        assertEquals(850, link.available(PURE, true));
        assertEquals(850, in.tank.getFluidInTank(1).getAmount());
        assertEquals(800, link.extract(PURE, true, 800));
        assertEquals(50, link.available(PURE, true));
        assertEquals(1_000, in.tank.getFluidInTank(0).getAmount());
        out.tank.setLocked(true, FluidStack.create(Fluids.LAVA, 1));
        assertFalse(link.accepts(PURE, true, 500));
        assertEquals(0, link.insert(PURE, true, 500));
        out.tank.setLocked(false);
        assertTrue(link.accepts(PURE, true, 5_000_000_000L));
        assertEquals(0, link.stock(PURE, true));
        assertEquals(2_000, link.insert(PURE, true, 5_000_000_000L));
        assertEquals(2_000, link.stock(PURE, true));
        assertFalse(link.accepts(PURE, true, 1));
        connected.set(false);
        assertEquals(-1, link.stock(PURE, true));
        assertEquals(-1, link.available(PURE, true));
        assertEquals(0, link.extract(PURE, true, 50));
        assertEquals(50, in.tank.getFluidInTank(1).getAmount());
    }

    @Test void aListenerInvalidatingTheMachineStopsTheNextHatchAndKeepsTheActualReceipt() {
        var first = new ItemBusPartMachine(holder(), 0, IO.IN);
        var second = new ItemBusPartMachine(holder(), 0, IO.IN);
        var formed = new AtomicBoolean(true);
        first.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 5), false);
        second.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 7), false);
        first.getInventory().addChangedListener(() -> formed.set(false));
        var local = new Attached(List.of(first, second), formed::get, ignored -> true);
        assertEquals(12, local.move(AVAILABLE, IRON, false, 100));
        assertEquals(5, local.move(TAKE, IRON, false, 9));
        assertEquals(7, second.getInventory().getStackInSlot(0).getCount());
        assertEquals(0, local.move(TAKE, IRON, false, 9));
    }

    @Test void disabledBusesCannotSupplyOrReceiveAndMakeStockUnknown() {
        var in = new ItemBusPartMachine(holder(), 0, IO.IN);
        var out = new ItemBusPartMachine(holder(), 0, IO.OUT);
        var live = new ItemBusPartMachine(holder(), 0, IO.OUT);
        in.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 12), false);
        in.setWorkingEnabled(false);
        out.setWorkingEnabled(false);
        var local = attached(in, out, live);
        assertEquals(-1, local.move(AVAILABLE, IRON, false, 12));
        assertEquals(0, local.move(TAKE, IRON, false, 12));
        assertEquals(12, in.getInventory().getStackInSlot(0).getCount());
        assertEquals(64, local.move(PUT, IRON, false, 90));
        assertTrue(out.getInventory().getStackInSlot(0).isEmpty());
        assertEquals(64, live.getInventory().getStackInSlot(0).getCount());
        assertEquals(-1, local.move(STOCK, IRON, false, Long.MAX_VALUE));
    }

    @Test void revokedAccessBetweenSlotsStopsTheSameBusAndSettlesOnlyWhatAlreadyMoved() {
        var bus = new ItemBusPartMachine(holder(), 1, IO.IN);
        var access = new AtomicBoolean(true);
        var inventory = bus.getInventory();
        inventory.insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 5), false);
        inventory.insertItemInternal(1, new ItemStack(Items.IRON_INGOT, 7), false);
        inventory.addChangedListener(() -> access.set(false));
        var local = new Attached(List.of(bus), () -> true, ignored -> access.get());
        assertEquals(12, local.move(AVAILABLE, IRON, false, 12));
        assertEquals(5, local.move(TAKE, IRON, false, 12));
        assertEquals(7, inventory.getStackInSlot(1).getCount());
        assertEquals(-1, local.move(AVAILABLE, IRON, false, 12));
    }

    @Test void physicalInputsComeFirstAndOnlyTheActualNetworkRemainderGoesToOutputBuses() {
        var in = new ItemBusPartMachine(holder(), 0, IO.IN);
        var out = new ItemBusPartMachine(holder(), 0, IO.OUT);
        in.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 5), false);
        out.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, 60), false);
        var grid = new Grid();
        var local = attached(in, out);
        var link = new HelioliftIndustrialBridge(grid.route(), grid.route(), null, local);
        assertEquals(18, link.available(IRON, false));
        assertEquals(73, link.stock(IRON, false));
        assertEquals(11, link.extract(IRON, false, 11));
        assertEquals(67, link.stock(IRON, false));
        assertTrue(in.getInventory().getStackInSlot(0).isEmpty());
        assertTrue(link.accepts(IRON, false, 20));
        assertEquals(7, link.insert(IRON, false, 20));
        assertEquals(74, link.stock(IRON, false));
        assertEquals(64, out.getInventory().getStackInSlot(0).getCount());
        var onlyLocal = new HelioliftIndustrialBridge(null, null, null, local);
        assertEquals(64, onlyLocal.stock(IRON, false));
        assertFalse(onlyLocal.accepts(IRON, false, 1));
    }

    @Test void invalidOrUncertainReceiptsCannotFallThroughToTheOtherSource() {
        var grid = new Grid();
        var link = new HelioliftIndustrialBridge(grid.route(), null, null, (op, id, fluid, n) ->
                op.simulate ? Long.MAX_VALUE : n + 1);
        assertEquals(Long.MAX_VALUE, link.available(IRON, false));
        assertThrows(IllegalStateException.class, () -> link.extract(IRON, false, 1));
        assertEquals(13, grid.amount);
        var failing = new HelioliftIndustrialBridge(grid.route(), null, null, (op, id, fluid, n) -> {
            throw new IllegalStateException("missing receipt");
        });
        assertThrows(IllegalStateException.class, () -> failing.extract(IRON, false, 2));
        assertEquals(13, grid.amount);
        var bus = new ItemBusPartMachine(holder(), 0, IO.OUT);
        var output = new HelioliftIndustrialBridge(null, grid.route(), null, attached(bus));
        grid.interrupt = true;
        assertThrows(IllegalStateException.class, () -> output.insert(IRON, false, 10));
        assertEquals(16, grid.amount);
        assertTrue(bus.getInventory().isEmpty());
    }

    private static final class Grid implements MEStorage {
        private long amount = 13;
        private boolean interrupt;
        Network route() {
            return new Network((n, mode, multiplier) -> n, this, IActionSource.empty(),
                    new Inventory(this, () -> null), () -> true);
        }

        @Override public Component getDescription() { return Component.empty(); }

        @Override public void getAvailableStacks(KeyCounter stacks) { stacks.add(AEItemKey.of(Items.IRON_INGOT), amount); }

        @Override public long extract(AEKey key, long requested, Actionable mode, IActionSource source) {
            long taken = Math.min(requested, amount);
            if (mode == Actionable.MODULATE) amount -= taken;
            return taken;
        }

        @Override public long insert(AEKey key, long requested, Actionable mode, IActionSource source) {
            if (mode == Actionable.SIMULATE) return requested;
            long accepted = Math.min(3, requested);
            amount += accepted;
            if (interrupt) throw new IllegalStateException("lost grid receipt");
            return accepted;
        }
    }
}
