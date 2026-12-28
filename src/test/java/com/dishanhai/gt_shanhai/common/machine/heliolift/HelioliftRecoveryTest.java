package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import org.gtlcore.gtlcore.api.machine.computation.ComputationScheduler;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftRecoveryTest {
    @TempDir Path root;

    @BeforeAll static void detectVersion() { SharedConstants.tryDetectVersion(); }

    private static Station prepare(HelioliftStore store, Tier tier, int slots) {
        store.begin();
        var s = bind(store.ledger, tier);
        store.changed();
        commission(store, s, slots);
        return s;
    }

    private static void commission(HelioliftStore store, Station s, int slots) {
        var a = s.account;
        while (a.getUnlocked() < slots) {
            assertTrue(a.upgrade(Math.min(slots, a.getPrice().nextLimit(a.getUnlocked()))));
            while (a.getMode() == HelioliftAccount.Mode.UPGRADE) {
                fund(a);
                for (int i = 0; i < 20 && a.getMode() == HelioliftAccount.Mode.UPGRADE; i++) {
                    assertTrue(HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, null) > 0);
                }
            }
        }
        assertTrue(a.start(false));
    }

    @Test void disabledWorldDoesNotWriteOrIssueOnRead() throws Exception {
        try (var store = HelioliftStore.open(root)) {
            assertFalse(store.ledger.enabled);
            assertFalse(store.isDirty());
            assertEquals(0L, store.sequence());
            store.seal();
        }
        try (var files = Files.list(root)) { assertEquals(0, files.count()); }
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void exactPartialPaymentAndCleanShutdownAt239ThenExport(Tier tier) throws Exception {
        long step;
        UUID project;
        UUID world;
        var price = HelioliftTariff.of(tier);
        try (var store = HelioliftStore.open(root)) {
            var s = prepare(store, tier, price.getSlots());
            var a = s.account;
            world = store.ledger.world;
            project = s.id;
            for (int i = 0; i < 239; i++) {
                fund(a);
                assertEquals(price.getPower(), HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, FULL));
            }
            assertFalse(a.needsOutput());
            step = a.getLastStep();
            store.checkpoint();
            assertThrows(IOException.class, () -> HelioliftStore.open(root));
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            assertEquals(world, store.ledger.world);
            var star = store.ledger.project(project);
            var s = star.station;
            var a = s.account;
            int before = a.getFree();
            assertEquals(0, HelioliftWork.advance(store, s, step, s.site.all, FULL));
            assertEquals(0, HelioliftWork.advance(store, s, step + 1, 0, FULL));
            assertFalse(store.isDirty());
            assertEquals(price.getPower(), HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, FULL));
            assertEquals(price.getSlots(), a.getDone());
            assertEquals(before, a.getFree());
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.EXPORT, 1));
            var pipe = new HelioliftPorts.Connection(store, s, 20);
            long previous = store.sequence();
            assertEquals(64, pipe.collect(LiftProduct.IRON, Integer.MAX_VALUE, true));
            assertEquals(previous, store.sequence());
            assertEquals(32, pipe.collect(LiftProduct.IRON, 32, false));
            assertEquals(0, pipe.collect(LiftProduct.IRON, -2, false));
            assertEquals(previous + 1, store.sequence());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var a = store.ledger.project(project).station.account;
            assertEquals(price.getSlots() * 64L - 32, a.pending(LiftProduct.IRON));
            assertEquals(32L, a.exported(LiftProduct.IRON));
            assertEquals(price.getPower() * 240, a.getRunningEu());
            assertEquals(price.getSlots(), a.getStarted());
            a.check();
        }
    }

    private static final HelioliftWork.Computation FULL = new HelioliftWork.Computation() {
        @Override public long quote() { return 352; }
        @Override public boolean commit(long amount) { return true; }
    };

    enum FirstGrant { FULL, DECLINED, MISMATCH }

    /** GTL's real scheduler and transaction implementation, with a finite source instead of a live optical network. */
    @ParameterizedTest @EnumSource(FirstGrant.class)
    void twoStationsSharingOneGtlSchedulerCannotBothSpendTheSameQuote(FirstGrant grant) throws IOException {
        var scheduler = new ComputationScheduler();
        var source = new ComputationSource() {
            long remaining = 352;
            long rolledBack;
            int requests;
            @Override public long gtlcore$computationCapacity() { return 352; }
            @Override public long gtlcore$availableComputation() { return remaining; }
            @Override public boolean gtlcore$canBridgeComputation() { return true; }
            @Override public Receipt gtlcore$withdrawComputation(long amount) {
                assertTrue(amount > 0 && amount <= remaining);
                boolean first = requests++ == 0;
                if (first && grant == FirstGrant.DECLINED) return null;
                long actual = first && grant == FirstGrant.MISMATCH ? amount - 1 : amount;
                remaining -= actual;
                return new Receipt(actual, () -> {
                    rolledBack += actual;
                    remaining += actual;
                });
            }
        };
        scheduler.advance(1);
        var sources = List.<ComputationSource>of(source);
        class Circuit implements HelioliftWork.Computation {
            // Both stations saw the same supply before either began to withdraw.
            final long firstQuote = scheduler.available(this, sources);
            int attempts;
            @Override public long quote() { return attempts == 0 ? firstQuote : scheduler.available(this, sources); }
            @Override public boolean commit(long amount) {
                attempts++;
                try {
                    if (scheduler.offer(this, sources, amount, amount) != amount) return false;
                    try (var tx = scheduler.withdraw(this, amount)) {
                        if (tx == null || tx.amount() != amount) return false;
                        tx.commit();
                        return true;
                    }
                } finally {
                    scheduler.forget(this);
                }
            }
        }
        try (var store = HelioliftStore.open(root)) {
            var first = prepare(store, Tier.O, 96);
            assertTrue(store.ledger.issue("second", "beta", "O"));
            var other = store.ledger.get("second");
            assertTrue(store.ledger.bind(other, 0, new HelioliftSite(WORLD, CENTER.east(512), Tier.O), OWNER));
            store.changed();
            var second = other.station;
            commission(store, second, 96);
            var left = new Circuit();
            var right = new Circuit();
            assertEquals(352, left.firstQuote);
            assertEquals(352, right.firstQuote);
            fund(first.account);
            fund(second.account);
            if (grant == FirstGrant.MISMATCH) {
                var before = first.account.save();
                // A broken receipt is a provider contract violation. GTL rolls back our test supply
                // and throws. No general proof of the remote outcome is available to the station.
                assertThrows(IllegalStateException.class,
                        () -> HelioliftWork.advance(store, first, store.sequence() + 1, 255, left));
                assertEquals(351, source.rolledBack);
                assertEquals(352, source.remaining);
                assertTrue(first.exchange.busy());
                assertEquals(352, first.exchange.outstanding().quantity());
                assertEquals(0, HelioliftWork.advance(store, first, store.sequence() + 1, 255, left));
                assertEquals(1, source.requests);
                assertEquals(before, first.account.save());
                store.checkpoint();
                assertFalse(store.isDirty());
                assertThrows(IOException.class, store::seal);
                return;
            }
            assertTrue(HelioliftWork.advance(store, first, store.sequence() + 1, 255, left) > 0);
            assertTrue(HelioliftWork.advance(store, second, store.sequence() + 1, 255, right) > 0);
            assertEquals(0, source.rolledBack);
            assertEquals(0, source.remaining);
            assertEquals(grant == FirstGrant.DECLINED ? 95 : 96, first.account.getActive());
            assertEquals(grant == FirstGrant.DECLINED ? 9 : 8, second.account.getActive());
            assertEquals(352L, first.account.getComputationSpent() + second.account.getComputationSpent());
            assertEquals(2, first.account.getPacks());
            assertEquals(1, second.account.getPacks());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var a = store.ledger.get("sol").station.account;
            var b = store.ledger.get("second").station.account;
            assertEquals(104, a.getActive() + b.getActive());
            assertEquals(352, a.getComputationSpent() + b.getComputationSpent());
        }
    }

    @Test void failedQuotesShrinkAndOnlySuccessfulGrantCounts() throws IOException {
        try (var store = HelioliftStore.open(root)) {
            var s = prepare(store, Tier.O, 96);
            fund(s.account);
            var source = new HelioliftWork.Computation() {
                int attempts;
                @Override public long quote() { return attempts == 0 ? 352 : 192; }
                @Override public boolean commit(long amount) {
                    attempts++;
                    assertEquals(attempts == 1 ? 352 : 192, amount);
                    return attempts == 2;
                }
            };
            assertEquals(188_743_680L, HelioliftWork.advance(store, s, store.sequence() + 1, 255, source));
            assertEquals(56, s.account.getActive());
            assertEquals(192L, s.account.getComputationSpent());
            assertEquals(2, s.exchange.watermark());
            assertFalse(s.exchange.busy());
            assertEquals(20_971_520L, HelioliftWork.advance(store, s, store.sequence() + 1, 255, null));
            assertEquals(56, s.account.getStarted());
            assertEquals(192L, s.account.getComputationSpent());
            assertEquals(2, s.account.progress(0));
            assertEquals(1, s.account.progress(8));
            store.checkpoint();
            store.seal();
        }
    }

    @Test void unconfirmedComputeDoesNotPayOrRetry() throws IOException {
        try (var store = HelioliftStore.open(root)) {
            var s = prepare(store, Tier.AB, 9);
            fund(s.account);
            store.checkpoint();
            var before = s.account.save();
            var unreliable = new HelioliftWork.Computation() {
                @Override public long quote() { return 4; }
                @Override public boolean commit(long amount) { throw new IllegalStateException("Unknown provider result"); }
            };
            assertThrows(IllegalStateException.class,
                    () -> HelioliftWork.advance(store, s, store.sequence() + 1, 255, unreliable));
            assertTrue(s.exchange.busy());
            assertEquals(0L, HelioliftWork.advance(store, s, store.sequence() + 1, 255, FULL));
            assertEquals(before, s.account.save());
            assertThrows(IOException.class, store::seal);
        }
        assertThrows(IOException.class, () -> HelioliftStore.open(root));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void interruptedSaveOrReplacingOneFileCannotRecreateAFreeStar(int fault) throws IOException {
        var seal = root.resolve(HelioliftStore.NAME + ".wal");
        var snapshot = root.resolve(HelioliftStore.NAME + ".dat");
        try (var store = HelioliftStore.open(root)) {
            store.begin();
            bind(store.ledger, Tier.STANDARD);
            store.changed();
            store.checkpoint();
            store.seal();
        }
        byte[] initial = Files.readAllBytes(snapshot);
        if (fault < 3 || fault == 6) {
            try (var store = HelioliftStore.open(root)) {
                store.begin();
                var s = store.ledger.get("sol").station;
                assertTrue(s.account.upgrade(1));
                if (fault == 1) store.intent(s, Flow.SUPPLY, TITANIUM.ordinal(), 1, 0);
                if (fault == 2 || fault == 6) {
                    new HelioliftPorts.Connection(store, s, 0).supply(TITANIUM, 4, false);
                    store.checkpoint();
                }
                if (fault == 6) store.seal();
            }
        }
        if (fault == 3) Files.write(seal, new byte[]{1});
        if (fault == 4) Files.write(snapshot, new byte[]{1, 2, 3});
        if (fault == 5) Files.write(root.resolve(HelioliftStore.NAME + ".dat.new"), initial);
        if (fault == 6) Files.write(snapshot, initial);
        byte[] left = Files.readAllBytes(snapshot), right = Files.readAllBytes(seal);
        assertThrows(IOException.class, () -> HelioliftStore.open(root));
        assertArrayEquals(left, Files.readAllBytes(snapshot));
        assertArrayEquals(right, Files.readAllBytes(seal));
    }

    @Test void repeatedReceiptNoOpConflictingReceiptFencedAndPendingRetainsCapacity() {
        var book = new HelioliftLedger(UUID.randomUUID());
        var s = bind(book, Tier.STANDARD);
        install(s, 1);
        assertTrue(s.account.start(false));
        for (int i = 0; i < 240; i++) {
            fund(s.account);
            s.account.tick(s.account.getLastStep() + 1, 63, 0, n -> false);
        }
        assertThrows(IllegalArgumentException.class,
                () -> s.exchange.begin(s, Flow.PRODUCT, LiftProduct.IRON.ordinal(), 64));
        assertTrue(book.control(book.get("sol"), OWNER, book.get("sol").revision, Control.EXPORT, 1));
        var t = s.exchange.begin(s, Flow.PRODUCT, LiftProduct.IRON.ordinal(), 64);
        assertEquals(64, s.exchange.inFlight(LiftProduct.IRON));
        assertEquals(64, s.account.pending(LiftProduct.IRON));
        var loaded = HelioliftLedger.load(book.save());
        var star = loaded.get("sol");
        var copy = star.station;
        assertTrue(copy.exchange.busy());
        assertFalse(loaded.control(star, OWNER, star.revision, Control.UNBIND, 0));
        assertFalse(loaded.control(star, OWNER, star.revision, Control.PAUSE, 0));
        var other = new HelioliftExchange.Ticket(UUID.randomUUID(), t.connection(), t.number(), t.flow(), t.key(), t.quantity());
        assertFalse(copy.exchange.finish(copy, other, 64));
        assertTrue(copy.exchange.finish(copy, t, 32));
        assertTrue(copy.exchange.finish(copy, t, 32));
        assertEquals(32L, copy.account.exported(LiftProduct.IRON));
        assertEquals(32L, copy.account.pending(LiftProduct.IRON));
        assertFalse(copy.exchange.finish(copy, t, 64));
        assertTrue(copy.exchange.busy());
        assertEquals(32L, copy.account.exported(LiftProduct.IRON));
        assertTrue(HelioliftLedger.load(loaded.save()).get("sol").station.exchange.busy());
    }

    @Test void simulatedSupplyOverfillAndRefundArePhysicalAndGenerationBound() throws IOException {
        try (var store = HelioliftStore.open(root)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            var star = store.ledger.get("sol");
            var line = new HelioliftPorts.Connection(store, s, 2);
            assertEquals(0, line.supply(TITANIUM, 12, false));
            assertTrue(s.account.upgrade(1));
            assertEquals(64, line.supply(TITANIUM, Long.MAX_VALUE, true));
            assertEquals(0, s.account.balance(TITANIUM));
            assertEquals(0L, s.exchange.watermark());
            assertEquals(64, line.supply(TITANIUM, Long.MAX_VALUE, false));
            assertEquals(4, line.supply(SENSOR, 64, false));
            assertEquals(0, line.supply(SENSOR, 1, false));
            assertEquals(0, line.refund(TITANIUM, 1, false));
            s.account.pause();
            assertEquals(0, line.refund(TITANIUM, 1, false));
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            assertEquals(11, line.refund(TITANIUM, 11, true));
            assertEquals(64, line.refund(TITANIUM, Long.MAX_VALUE, false));
            assertEquals(0, line.refund(TITANIUM, 11, false));
            assertEquals(0, s.account.balance(TITANIUM));
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.RELINK, 0));
            assertFalse(s.refund);
            assertTrue(s.account.upgrade(1));
            assertEquals(0, line.supply(TITANIUM, 1, false));
            var renewed = new HelioliftPorts.Connection(store, s, 3);
            store.ledger.enabled = false;
            assertEquals(0, renewed.supply(TITANIUM, 1, false));
            store.ledger.enabled = true;
            assertEquals(1, renewed.supply(TITANIUM, 1, false));
            store.checkpoint();
            store.seal();
        }
    }

    @Test void duplicateReceiptAfterRestartIsReadOnlyAndAnAbandonedGenerationCannotSpend() throws IOException {
        HelioliftExchange.Ticket receipt;
        try (var store = HelioliftStore.open(root)) {
            store.begin();
            var s = bind(store.ledger, Tier.AB);
            assertTrue(s.account.upgrade(1));
            receipt = store.intent(s, Flow.SUPPLY, TITANIUM.ordinal(), 64, 0);
            store.finish(s, receipt, 23);
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var star = store.ledger.get("sol");
            var s = star.station;
            long before = store.sequence();
            store.finish(s, receipt, 23);
            assertEquals(23, s.account.balance(TITANIUM));
            assertEquals(before, store.sequence());
            assertFalse(store.inSession());
            assertFalse(store.isDirty());
            store.begin();
            s.account.pause();
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            var line = new HelioliftPorts.Connection(store, s, 0);
            assertEquals(23, line.refund(TITANIUM, 64, false));
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.UNBIND, 0));
            assertTrue(store.ledger.bind(star, star.revision, s.site, OWNER));
            assertThrows(IllegalStateException.class, () -> store.finish(s, receipt, 23));
            assertEquals(0, star.station.account.balance(TITANIUM));
            assertEquals(0, star.station.exchange.watermark());
            store.changed();
            store.checkpoint();
            store.seal();
        }
    }

    @Test void gtEnergyAcceptsWholePacketsAndRefundsOnlyActualAmperage() throws IOException {
        try (var store = HelioliftStore.open(root)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            assertTrue(s.account.upgrade(1));
            var link = new HelioliftPorts.Connection(store, s, 1);
            var h = new HelioliftPorts.Energy(() -> link);
            assertEquals(0, h.acceptEnergyFromNetwork(Direction.WEST, 1024L, 1));
            assertEquals(0, h.acceptEnergyFromNetwork(Direction.EAST, Long.MAX_VALUE, Long.MAX_VALUE));
            assertEquals(64L, h.acceptEnergyFromNetwork(Direction.EAST, 1_048_576, Long.MAX_VALUE));
            assertEquals(0L, h.acceptEnergyFromNetwork(Direction.EAST, 1, 1));
            assertEquals(0, h.changeEnergy(Long.MIN_VALUE));
            assertEquals(0, h.changeEnergy(-1));
            assertEquals(6_710_886_400L, h.getEnergyCapacity());
            assertEquals(67_108_864, h.getEnergyStored());
            s.account.pause();
            var star = store.ledger.get("sol");
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            var sink = new IEnergyContainer() {
                long received;
                int attempts, changes;
                @Override public boolean inputsEnergy(Direction side) { return side == Direction.WEST; }
                @Override public long getInputAmperage() { return 4; }
                @Override public long getInputVoltage() { return 2048; }
                @Override public long changeEnergy(long amount) { return 0; }
                @Override public long getEnergyCapacity() { return 4096; }
                @Override public long getEnergyStored() { return received; }
                @Override public long acceptEnergyFromNetwork(Direction side, long volts, long amps) {
                    attempts++;
                    assertEquals(Direction.WEST, side);
                    assertEquals(2048, volts);
                    assertEquals(4, amps);
                    long accepted = Math.min(amps, (getEnergyCapacity() - received) / volts);
                    received += accepted * volts;
                    return accepted;
                }
                void setChanged() {
                    assertEquals(4096, received);
                    assertNotNull(s.exchange.outstanding());
                    assertEquals(Flow.REFUND, s.exchange.outstanding().flow());
                    assertEquals(0, s.account.refunded(EU));
                    changes++;
                }
            };
            HelioliftWork.returnEnergy(store, s, sink, sink::setChanged);
            assertEquals(1, sink.changes);
            assertEquals(4096, s.account.refunded(EU));
            assertEquals(67_108_864 - 4096, h.getEnergyStored());

            // A full receiver still advertises its amperage but accepts no further packets.
            HelioliftWork.returnEnergy(store, s, sink, sink::setChanged);
            assertEquals(2, sink.attempts);
            assertEquals(1, sink.changes);
            assertEquals(4096, sink.getEnergyStored());
            assertEquals(4096, s.account.refunded(EU));
            assertFalse(s.exchange.busy());
            store.checkpoint();
            store.seal();
        }
    }
}
