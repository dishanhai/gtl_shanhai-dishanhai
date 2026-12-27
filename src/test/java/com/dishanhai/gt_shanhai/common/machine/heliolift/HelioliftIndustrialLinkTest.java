package com.dishanhai.gt_shanhai.common.machine.heliolift;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Inventory;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Network;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialBridge.Wireless;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigInteger;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static java.math.BigInteger.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real AE2 keys, counters and powered transfer helper with controllable endpoint storage and EU receipts. */
class HelioliftIndustrialLinkTest {
    private static final String WATER = "minecraft:water";
    private static final String IRON = "minecraft:iron_ingot";
    private static final long BATCH = 32_000_000_000L;

    @ParameterizedTest @EnumSource(HelioliftLayout.Tier.class)
    void bothExternalNodesAndTheirCableRunsClearTheWholeShellAndAllOpticalPaths(HelioliftLayout.Tier tier) {
        var site = new HelioliftSite(new ResourceLocation("minecraft:overworld"), BlockPos.ZERO, tier);
        int x = tier == HelioliftLayout.Tier.STANDARD ? -17 : 0;
        int z = switch (tier) { case STANDARD -> 57; case AB -> 72; case O -> 85; };
        for (var port : List.of(Port.MATERIAL, Port.PRODUCT)) {
            var node = site.ports.get(port).relative(port.outside);
            assertEquals(new BlockPos(x, 0, port == Port.MATERIAL ? z : -z), node);
            for (int offset = 0; offset + z <= tier.depth() / 2 + 1; offset++) {
                var cell = node.relative(port.outside, offset);
                assertEquals(-1, site.layout.find(cell));
                assertFalse(site.ports.containsValue(cell));
                for (var beam : site.layout.beams()) assertFalse(beam.path().contains(cell));
            }
        }
    }

    @Test
    void disconnectedLinksDistinguishUnknownInventoryFromKnownEmptyAndRejectAliases() {
        var link = HelioliftIndustrialLink.connect(null, null, null);
        assertTrue(link.registered(IRON, false));
        assertTrue(link.registered(WATER, true));
        assertFalse(link.registered(IRON, true));
        assertFalse(link.registered("minecraft:empty", true));
        for (var invalid : new String[]{null, "", "iron_ingot", ":iron_ingot", "minecraft:air",
                "minecraft:absent_heliolift_product", "minecraft:BAD"}) {
            assertFalse(link.registered(invalid, false));
        }
        assertEquals(-1, link.stock(IRON, false));
        assertEquals(-1, link.available(WATER, true));
        assertFalse(link.accepts(WATER, true, BATCH));
        assertEquals(0, link.extract(WATER, true, BATCH));
        assertEquals(0, link.insert(IRON, false, BATCH));
        assertEquals(ZERO, link.energy());
        assertFalse(link.debit(ONE));
        assertThrows(IllegalStateException.class, () -> link.refund(ONE));
    }

    @Test
    void fluidQuantitiesStayInMillibucketsAndQuotesDoNotConsumePowerOrMaterials() {
        var input = new Store(AEFluidKey.of(Fluids.WATER), BATCH);
        var output = new Store(AEFluidKey.of(Fluids.WATER), 0);
        var link = new HelioliftIndustrialBridge(input.route(), output.route(), null);
        assertEquals(1_000, AEFluidKey.AMOUNT_BUCKET);
        assertEquals(BATCH, link.available(WATER, true));
        assertEquals(0, link.stock(WATER, true));
        assertEquals(0, input.writes);
        assertEquals(0d, input.spent);
        assertEquals(BATCH, link.extract(WATER, true, BATCH));
        assertEquals(BATCH, link.insert(WATER, true, BATCH));
        assertEquals(0, link.available(WATER, true));
        assertEquals(BATCH, link.stock(WATER, true));
        assertEquals(1, input.writes);
        assertEquals(1, output.writes);
        assertEquals((double) BATCH / input.key.getAmountPerOperation(), input.spent);
        assertEquals(input.spent, output.spent);
    }

    @Test
    void outputQuoteChecksPowerAndSpaceWithoutReservingGoodsOrInvalidatingStock() {
        var output = new Store(AEFluidKey.of(Fluids.WATER), 7);
        var link = new HelioliftIndustrialBridge(null, output.route(), null);
        assertEquals(7, link.stock(WATER, true));
        assertFalse(link.accepts(WATER, true, 0));
        assertFalse(link.accepts(WATER, true, -1));
        assertFalse(link.accepts(WATER, false, BATCH));
        output.space = 0;
        assertFalse(link.accepts(WATER, true, BATCH));
        output.space = 1;
        output.power = 0;
        assertFalse(link.accepts(WATER, true, BATCH));
        output.power = 1;
        assertTrue(link.accepts(WATER, true, BATCH));
        assertEquals(7, link.stock(WATER, true));
        assertEquals(1, output.scans);
        assertEquals(0, output.writes);
        assertEquals(0d, output.spent);
        assertEquals(1d, output.power);
        output.connected = false;
        assertFalse(link.accepts(WATER, true, BATCH));
    }

    @Test
    void unavailableOrRevokedOutputSimulationFailsClosed() {
        var output = new Store(AEItemKey.of(Items.IRON_INGOT), 0) {
            @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
                assertEquals(Actionable.SIMULATE, mode);
                if (amount == 1) throw new IllegalStateException("unavailable");
                if (amount == 2) return amount + 1;
                connected = false;
                return amount;
            }
        };
        var link = new HelioliftIndustrialBridge(null, output.route(), null);
        assertFalse(link.accepts(IRON, false, 1));
        assertFalse(link.accepts(IRON, false, 2));
        assertFalse(link.accepts(IRON, false, BATCH));
        assertEquals(0d, output.spent);
    }

    @Test
    void onlyCountActualReceiptsWhenTheGridPartiallyAcceptsLargeItemBatches() {
        var input = new Store(AEItemKey.of(Items.IRON_INGOT), BATCH);
        var output = new Store(AEItemKey.of(Items.IRON_INGOT), 5);
        var link = new HelioliftIndustrialBridge(input.route(), output.route(), null);
        input.canCommit = BATCH - 13;
        output.canCommit = 3_000_000_000L;
        assertEquals(BATCH, link.available(IRON, false));
        assertEquals(BATCH - 13, link.extract(IRON, false, BATCH));
        assertEquals(13, link.available(IRON, false));
        assertEquals(output.canCommit, link.insert(IRON, false, BATCH - 13));
        assertEquals(output.canCommit + 5, link.stock(IRON, false));
        assertEquals(0, link.extract(IRON, false, -1));
        assertEquals(0, link.insert(IRON, false, 0));
        assertEquals(1, input.writes);
        assertEquals(1, output.writes);
    }

    @Test
    void lostConnectionAndPowerLimitOnlyTheAffectedPort() {
        var input = new Store(AEItemKey.of(Items.IRON_INGOT), BATCH);
        var output = new Store(AEItemKey.of(Items.IRON_INGOT), 9);
        var link = new HelioliftIndustrialBridge(input.route(), output.route(), null);
        input.power = 130;
        output.connected = false;
        assertEquals(130, link.available(IRON, false));
        assertEquals(130, link.extract(IRON, false, BATCH));
        assertEquals(0, link.available(IRON, false));
        assertEquals(-1, link.stock(IRON, false));
        assertEquals(0, link.insert(IRON, false, BATCH));
        input.connected = false;
        output.connected = true;
        assertEquals(-1, link.available(IRON, false));
        assertEquals(0, link.extract(IRON, false, BATCH));
        assertEquals(9, link.stock(IRON, false));
        assertEquals(BATCH, link.insert(IRON, false, BATCH));
    }

    @Test
    void mixedNetworkReadsOneLiveSnapshotAndRechecksAfterEitherDirectionWrites() {
        var store = new Store(AEItemKey.of(Items.IRON_INGOT), 17);
        var link = new HelioliftIndustrialBridge(store.route(), store.route(), null);
        assertEquals(17, link.stock(IRON, false));
        assertEquals(0, link.stock(WATER, true));
        assertEquals(1, store.scans);
        assertEquals(BATCH, link.insert(IRON, false, BATCH));
        assertEquals(BATCH + 17, link.stock(IRON, false));
        assertEquals(2, store.scans);
        assertEquals(BATCH, link.extract(IRON, false, BATCH));
        assertEquals(17, link.stock(IRON, false));
        assertEquals(3, store.scans);
        store.exact = true;
        var next = new HelioliftIndustrialBridge(null, store.route(), null);
        assertEquals(17, next.stock(IRON, false));
        assertEquals(3, store.scans);
    }

    @Test
    void endpointRevokedDuringSimulationCannotCommitToTheOldGrid() {
        var store = new Store(AEItemKey.of(Items.IRON_INGOT), 5) {
            @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource actor) {
                if (mode == Actionable.SIMULATE) connected = false;
                return super.extract(key, amount, mode, actor);
            }
        };
        var link = new HelioliftIndustrialBridge(store.route(), null, null);
        assertEquals(0, link.extract(IRON, false, 5));
        assertEquals(0d, store.spent);
        assertEquals(0, store.writes);
        assertEquals(-1, link.available(IRON, false));
    }

    @Test
    void aPowerQuoteCannotSubstituteForTheActualNetworkDebit() {
        var store = new Store(AEFluidKey.of(Fluids.WATER), BATCH);
        var network = new Network((requested, mode, multiplier) -> mode == Actionable.SIMULATE
                ? requested : store.power, store, store.source, new Inventory(store, () -> null), () -> true);
        var link = new HelioliftIndustrialBridge(network, network, null);
        store.power = 0;
        assertEquals(BATCH, link.available(WATER, true));
        assertEquals(0, link.extract(WATER, true, BATCH));
        assertEquals(0, link.insert(WATER, true, BATCH));
        assertEquals(0, store.writes);
        store.power = 2;
        assertEquals(250, link.extract(WATER, true, BATCH));
        assertEquals(250, link.insert(WATER, true, BATCH));
        assertEquals(BATCH, link.stock(WATER, true));
    }

    @Test
    void uncertainMutationsAndImpossibleReceiptsEscalateWithoutRetry() {
        var output = new Store(AEItemKey.of(Items.IRON_INGOT), 0) {
            @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
                long accepted = super.insert(key, amount, mode, source);
                if (mode == Actionable.SIMULATE) return accepted;
                if (writes == 1) throw new IllegalStateException("lost receipt");
                return accepted + 1;
            }
        };
        var link = new HelioliftIndustrialBridge(null, output.route(), null);
        assertThrows(IllegalStateException.class, () -> link.insert(IRON, false, 2));
        assertEquals(1, output.writes);
        assertThrows(IllegalStateException.class, () -> link.insert(IRON, false, 3));
        assertEquals(2, output.writes);
        assertEquals(5, link.stock(IRON, false));
    }

    @Test
    void ninetySixSlotsCanRefundOnlyTheirOwnChargePreservingOtherSpending() {
        var cost = TEN.pow(32).multiply(BigInteger.valueOf(96));
        var balance = new AtomicReference<>(cost.add(TEN));
        var link = new HelioliftIndustrialBridge(null, null, new Wireless(balance::get, balance::set));
        assertFalse(link.debit(cost.add(TEN).add(ONE)));
        assertFalse(link.debit(ZERO));
        assertFalse(link.debit(ONE.negate()));
        assertTrue(link.debit(cost));
        assertEquals(TEN, link.energy());
        balance.set(ONE);
        assertThrows(IllegalStateException.class, () -> link.refund(cost.add(ONE)));
        link.refund(cost.subtract(ONE));
        link.refund(ONE);
        assertEquals(cost.add(ONE), balance.get());
        assertThrows(IllegalStateException.class, () -> link.refund(ONE));
    }

    @Test
    void unavailableCorruptOrReplacedAccountsAreNeverRepairedOrCredited() {
        var last = TEN.pow(65_535).subtract(ONE);
        var balance = new AtomicReference<>(TEN);
        var link = new HelioliftIndustrialBridge(null, null, new Wireless(balance::get, balance::set));
        assertTrue(link.debit(ONE));
        for (var invalid : new BigInteger[]{null, ONE.negate(), last.add(ONE)}) {
            balance.set(invalid);
            assertEquals(ZERO, link.energy());
            assertFalse(link.debit(ONE));
            assertThrows(IllegalStateException.class, () -> link.refund(ONE));
            assertSame(invalid, balance.get());
        }
        balance.set(last);
        assertThrows(IllegalStateException.class, () -> link.refund(ONE));
        assertSame(last, balance.get());
    }

    @Test
    void unconfirmedWirelessWriteIsNeverReportedAsSuccess() {
        var link = new HelioliftIndustrialBridge(null, null, new Wireless(() -> TEN, ignored -> {}));
        assertThrows(IllegalStateException.class, () -> link.debit(ONE));
        assertThrows(IllegalStateException.class, () -> link.refund(ONE));
    }

    private static class Store implements MEStorage {
        final AEKey key;
        final KeyCounter inventory = new KeyCounter();
        final IActionSource source = IActionSource.empty();
        boolean connected = true;
        boolean exact;
        int scans;
        long space = Long.MAX_VALUE;
        long canCommit = Long.MAX_VALUE;
        double power = Double.POSITIVE_INFINITY;
        double spent;
        int writes;

        Store(AEKey key, long amount) {
            this.key = key;
            inventory.set(key, amount);
        }

        Network route() {
            return new Network((requested, mode, multiplier) -> {
                double cost = Math.min(requested, power);
                if (mode == Actionable.MODULATE) {
                    spent += cost;
                    power -= cost;
                }
                return cost;
            }, this, source, new Inventory(this, () -> exact ? inventory : null), () -> connected);
        }

        @Override public Component getDescription() { return Component.empty(); }

        @Override public void getAvailableStacks(KeyCounter stacks) {
            scans++;
            stacks.addAll(inventory);
        }

        @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource actor) {
            assertEquals(this.key, key);
            assertSame(source, actor);
            long accepted = Math.min(inventory.get(key), amount);
            if (mode == Actionable.SIMULATE) return accepted;
            writes++;
            accepted = Math.min(accepted, canCommit);
            inventory.remove(key, accepted);
            return accepted;
        }

        @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource actor) {
            assertEquals(this.key, key);
            assertSame(source, actor);
            if (mode == Actionable.SIMULATE) return Math.min(amount, space);
            writes++;
            long accepted = Math.min(amount, canCommit);
            inventory.add(key, accepted);
            return accepted;
        }
    }
}
