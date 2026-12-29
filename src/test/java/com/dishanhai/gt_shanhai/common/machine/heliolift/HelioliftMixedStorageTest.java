package com.dishanhai.gt_shanhai.common.machine.heliolift;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.storage.MEInventoryHandler;
import appeng.me.storage.NetworkStorage;
import appeng.util.prioritylist.PrecisePriorityList;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches.Attached;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Inventory;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Network;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.gtlcore.gtlcore.integration.ae2.throughput.ThroughputStorageView;
import org.gtlcore.gtlcore.mixin.ae2.storage.MEInventoryHandlerDisplayAccessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftMixedStorageTest {
    private static final String IRON = "minecraft:iron_ingot";
    private static final String WATER = "minecraft:water";

    private static IMachineBlockEntity holder(int x) {
        return (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (obj, method, args) ->
                        method.getName().equals("pos") ? new BlockPos(x, 0, 0) : null);
    }

    private static ItemBusPartMachine bus(int x, int amount) {
        var out = new ItemBusPartMachine(holder(x), 0, IO.OUT);
        if (amount > 0) out.getInventory().insertItemInternal(0, new ItemStack(Items.IRON_INGOT, amount), false);
        return out;
    }

    private static Attached local(TieredIOPartMachine... parts) {
        return new Attached(List.of(parts), () -> true, ignored -> true);
    }

    private static KeyCounter counts(long iron, long water) {
        var keys = new KeyCounter();
        keys.add(AEItemKey.of(Items.IRON_INGOT), iron);
        keys.add(AEFluidKey.of(Fluids.WATER), water);
        return keys;
    }

    private static MEStorage storage(KeyCounter keys) {
        return new MEStorage() {
            @Override public Component getDescription() { return Component.empty(); }
            @Override public void getAvailableStacks(KeyCounter result) { result.addAll(keys); }
        };
    }

    private static Network network(KeyCounter keys, BooleanSupplier ready, Function<BlockPos, KeyCounter> mounted) {
        var storage = storage(keys);
        return new Network((n, mode, scale) -> n, storage, IActionSource.empty(),
                new Inventory(storage, () -> null, (inventory, pos) -> mounted.apply(pos)), ready);
    }

    // AE supplies the actual mount and filter behavior. JUnit has no GTL mixin transformation.
    private static final class Grid extends NetworkStorage implements ThroughputStorageView {
        final List<MEStorage> children = new ArrayList<>();

        Grid(MEStorage... initial) {
            for (var child : initial) mount(0, child);
        }

        @Override public void mount(int priority, MEStorage inventory) {
            super.mount(priority, inventory);
            children.add(inventory);
        }

        @Override public List<MEStorage> gtlcore$getChildStorages() { return children; }
    }

    private static final class Bus extends MEInventoryHandler implements ThroughputStorageView,
            MEInventoryHandlerDisplayAccessor {
        Bus(MEStorage delegate) {
            super(delegate);
            setExtractFiltering(true, true);
        }

        @Override public List<MEStorage> gtlcore$getChildStorages() { return List.of(getDelegate()); }
        @Override public boolean gtlcore$allowsDisplayExtraction() { return true; }
        @Override public boolean gtlcore$filtersDisplayExtraction() { return true; }
        @Override public boolean gtlcore$filtersDisplayContents() { return true; }
        @Override public boolean gtlcore$canDisplay(AEKey key) { return canExtract(key); }
    }

    private static HelioliftIndustrialBridge bridge(Grid root, Bus hatch, boolean direct) {
        var inventory = new Inventory(root, () -> null, (output, pos) -> {
            var visible = new KeyCounter();
            output.addMounted(visible, hatch, direct);
            return visible;
        });
        var network = new Network((n, mode, scale) -> n, root, IActionSource.empty(), inventory, () -> true);
        return new HelioliftIndustrialBridge(null, network, null, local(bus(1, 40)));
    }

    @ParameterizedTest @EnumSource(value = Policy.class, names = {"STOCK", "PRIORITY"})
    void aHatchBehindAnInterfaceCountsOnceAndCannotHideAStockDeficit(Policy policy) {
        var hatch = new Bus(storage(counts(40, 0)));
        var subnet = new Grid(hatch);
        var root = new Grid(new Bus(subnet));
        var link = bridge(root, hatch, false);
        assertEquals(40, link.stock(IRON, false));
        var f = new HelioliftIndustrialFixture(HelioliftLayout.Tier.STANDARD);
        var recipe = HelioliftRecipe.find("refractory_metals");
        f.start(new Plan("subnet", List.of(new Order(recipe.id(), List.of(new Group(1, 1), new Group(1, 2)),
                policy, 0, 60))));
        f.link.sent.put(recipe.outputs().getFirst().id(), link.stock(IRON, false));
        f.tick(f.s.site.all);
        assertEquals(1, f.s.industry.started());
        assertEquals(1, f.link.debits);
    }

    @Test void directAndNestedMountsRespectDisplayFiltersAndRebuildAfterInvalidation() {
        var hatch = new Bus(storage(counts(40, 0)));
        var direct = new Grid(hatch, storage(counts(15, 0)));
        var linked = bridge(direct, hatch, true);
        hatch.setAllowExtraction(false);
        assertEquals(40, hatch.getAvailableStacks().get(AEItemKey.of(Items.IRON_INGOT)));
        assertEquals(55, linked.stock(IRON, false));
        hatch.setAllowExtraction(true);
        var middle = new Bus(direct);
        var root = new Grid(new Bus(new Grid(middle)), storage(counts(7, 0)));
        var nested = bridge(root, hatch, false);
        direct.mount(0, new Bus(root)); // A cyclic interface must stop where AE's read guard stops.
        assertEquals(62, nested.stock(IRON, false));
        middle.setAllowExtraction(false);
        nested.output().inventory().invalidate();
        assertEquals(47, nested.stock(IRON, false));
    }

    @Test void anIndependentBusCannotOffsetStockAndAmbiguousAliasesWaitForAConsistentReading() {
        var hatch = new Bus(storage(counts(40, 0)));
        var subnet = new Grid(hatch);
        var root = new Grid(storage(counts(65, 0)));
        var link = bridge(root, hatch, false);
        assertEquals(105, link.stock(IRON, false));
        var alternative = new Bus(subnet);
        root.mount(0, new Bus(subnet));
        root.mount(0, alternative);
        link.output().inventory().invalidate();
        assertEquals(-1, link.stock(IRON, false));
        alternative.setAllowExtraction(false);
        link.output().inventory().invalidate();
        assertEquals(105, link.stock(IRON, false));
    }

    @Test void overlappingPathsOnlySuspendTheKeysVisibleThroughBothFilters() {
        var hatch = new Bus(storage(counts(40, 1_000)));
        var subnet = new Grid(hatch);
        var secondary = new Bus(subnet);
        var iron = AEItemKey.of(Items.IRON_INGOT);
        var filter = new KeyCounter();
        filter.add(iron, 1);
        secondary.setPartitionList(new PrecisePriorityList(filter));
        var link = bridge(new Grid(new Bus(subnet), secondary), hatch, false);
        var inventory = link.output().inventory();
        assertEquals(-1, inventory.mounted(BlockPos.ZERO, iron));
        assertEquals(1_000, inventory.mounted(BlockPos.ZERO, AEFluidKey.of(Fluids.WATER)));
    }

    @Test void absentAndUnobservableAreDistinctEvenWithAnEmptyBusAndAnAuthorizedExport() {
        var physical = local(bus(1, 0));
        var plain = new HelioliftIndustrialBridge(null, null, null, physical);
        var disconnected = new HelioliftIndustrialBridge(null, null, null, physical, true);
        assertEquals(0, plain.stock(IRON, false));
        assertEquals(-1, plain.stock(WATER, true));
        assertEquals(-1, disconnected.stock(IRON, false));
        assertEquals(5, disconnected.insert(IRON, false, 5));
        assertEquals(-1, disconnected.stock(IRON, false));
        assertEquals(5, plain.stock(IRON, false));
        var off = network(counts(15, 0), () -> false, p -> counts(0, 0));
        assertEquals(-1, new HelioliftIndustrialBridge(null, off, null, physical).stock(IRON, false));
    }

    @Test void independentAndFilteredOutputsAreAddedAndMultipleViewsOfOneHatchAreRemoved() {
        var local = local(bus(1, 20), bus(2, 30), bus(3, 4));
        // Both buses on hatch 1 expose the same twenty, hatch 2 is filtered out, hatch 3 is independent.
        var grid = network(counts(53, 1_000), () -> true, p -> counts(p.getX() == 1 ? 40 : 0, 0));
        var link = new HelioliftIndustrialBridge(null, grid, null, local);
        assertEquals(13 + 20 + 30 + 4, link.stock(IRON, false));
        assertEquals(1_000, link.stock(WATER, true));
        assertEquals(1, link.insert(IRON, false, 1));
        assertEquals(13 + 21 + 30 + 4, link.stock(IRON, false));
    }

    @Test void mixedFluidsUseMilliBucketsAndOnlySubtractTheVisibleShare() {
        var out = new FluidHatchPartMachine(holder(1), 1, IO.OUT, 4_000, 1);
        assertEquals(3_000, out.tank.fillInternal(FluidStack.create(Fluids.WATER, 3_000), false));
        var grid = network(counts(10, 1_500), () -> true, p -> counts(0, 1_000));
        var link = new HelioliftIndustrialBridge(null, grid, null, local(out));
        assertEquals(3_500, link.stock(WATER, true));
        assertEquals(10, link.stock(IRON, false));
    }

    @Test void lostAccessFailedReadAndTopologyChangesRemainUnknown() {
        var out = bus(1, 20);
        var healthy = network(counts(20, 0), () -> true, p -> counts(20, 0));
        var denied = new Attached(List.of(out), () -> true, ignored -> false);
        assertEquals(-1, new HelioliftIndustrialBridge(null, healthy, null, denied).stock(IRON, false));
        var missing = network(counts(20, 0), () -> true, p -> { throw new IllegalStateException(); });
        assertEquals(-1, new HelioliftIndustrialBridge(null, missing, null, local(out)).stock(IRON, false));
        var stale = network(counts(19, 0), () -> true, p -> counts(20, 0));
        assertEquals(-1, new HelioliftIndustrialBridge(null, stale, null, local(out)).stock(IRON, false));
        var active = new AtomicBoolean(true);
        var lost = network(counts(20, 0), active::get, p -> {
            active.set(false);
            return counts(0, 0);
        });
        assertEquals(-1, new HelioliftIndustrialBridge(null, lost, null, local(out)).stock(IRON, false));
    }

    @Test void saturatedTotalsDoNotWrapAndMutationInvalidatesBothSnapshots() {
        var reads = new AtomicInteger();
        var network = network(counts(Long.MAX_VALUE, 0), () -> true, pos -> {
            reads.incrementAndGet();
            return counts(0, 0);
        });
        var link = new HelioliftIndustrialBridge(null, network, null, local(bus(1, 1)));
        assertEquals(Long.MAX_VALUE, link.stock(IRON, false));
        assertEquals(Long.MAX_VALUE, link.stock(IRON, false));
        assertEquals(1, reads.get());
        assertEquals(1, link.insert(IRON, false, 1));
        assertEquals(Long.MAX_VALUE, link.stock(IRON, false));
        assertEquals(2, reads.get());
    }

    @ParameterizedTest @EnumSource(value = Policy.class, names = {"STOCK", "PRIORITY"})
    void unknownOrSufficientInventoryCannotSpendInputsQuotaOrPower(Policy policy) {
        var f = new HelioliftIndustrialFixture(HelioliftLayout.Tier.STANDARD);
        var recipe = HelioliftRecipe.find("refractory_metals");
        var product = recipe.outputs().getFirst().id();
        var order = new Order(recipe.id(), List.of(new Group(1, 1), new Group(1, 2)), policy, 0, 60);
        f.start(new Plan("hatches", List.of(order)));
        int free = f.star.free();

        // Feed the real bridge quotes through the fixture's simulated registry under the modded product ID.
        var empty = local(bus(0, 0));
        var offline = new HelioliftIndustrialBridge(null, null, null, empty, true);
        var full = new HelioliftIndustrialBridge(null, network(counts(20, 0), () -> true, p -> counts(0, 0)),
                null, local(bus(1, 40)));
        for (var route : List.of(offline, full)) {
            f.link.sent.put(product, route.stock(IRON, false));
            f.tick(f.s.site.all);
            assertEquals(0, f.s.industry.started());
            assertEquals(0, f.link.debits);
            assertTrue(f.link.taken.isEmpty());
            assertEquals(free, f.star.free());
        }
        var physical = new HelioliftIndustrialBridge(null, null, null, empty);
        f.link.sent.put(product, physical.stock(IRON, false));
        f.tick(f.s.site.all);
        assertEquals(1, f.s.industry.started());
        assertEquals(1, f.link.debits);
        assertEquals(free - 1, f.star.free());
    }
}
