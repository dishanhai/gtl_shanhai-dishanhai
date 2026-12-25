package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarDispatchTest {
    private static final class Source implements ComputationSource {
        long remaining = 256;
        public long gtlcore$computationCapacity() { return 256; }
        public long gtlcore$availableComputation() { return remaining; }
        public boolean gtlcore$canBridgeComputation() { return true; }
        public Receipt gtlcore$withdrawComputation(long amount) {
            if (remaining < amount) return null;
            remaining -= amount;
            return new Receipt(amount, () -> remaining += amount);
        }
    }

    @Test void visualExportCountsOnlyNetPaymentsEvenAcrossSharedAndNamedRoutes() {
        var dispatch = new StellarDispatch();
        var source = new Source();
        dispatch.quote("mine", 1, () -> dispatch.available(1, source.remaining));
        assertNull(dispatch.withdraw(1, source, 257));
        assertEquals(0, dispatch.drainExport());
        var rolledBack = dispatch.quote("mine", 1, () -> dispatch.withdraw(1, source, 128));
        assertNotNull(rolledBack);
        rolledBack.refund().run();
        assertEquals(0, dispatch.drainExport());
        assertNotNull(dispatch.withdraw(2, source, 8));
        assertNotNull(dispatch.quote("mine", 2, () -> dispatch.withdraw(2, source, 64)));
        assertNotNull(dispatch.withdraw(3, source, 12));
        assertEquals(72, dispatch.drainExport());
        assertEquals(0, dispatch.drainExport());
        source.remaining = Long.MAX_VALUE;
        assertNotNull(dispatch.withdraw(4, source, Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, dispatch.drainExport());
    }

    @Test void localMiningConsumesSupplyWithoutLightingExternalRoutes() {
        var dispatch = new StellarDispatch();
        var source = new Source();
        dispatch.quote("star", 2, () -> dispatch.available(2, source.remaining));
        assertTrue(dispatch.configure("star", 64, 64, 256));
        assertNotNull(dispatch.withdraw(2, source, 32));
        assertNotNull(dispatch.withdraw(2, source, 160));
        dispatch.localPayment(2, 160);
        assertEquals(0, dispatch.available(2, source.remaining));
        assertEquals(64, source.remaining);
        assertEquals(32, dispatch.drainExport());
        assertNotNull(dispatch.quote("star", 2, () -> dispatch.withdraw(2, source, 64)));
        assertEquals(64, dispatch.drainExport());
    }

    @Test void keepsReservedWorkOutOfGenericDemandAndRefundsAReplacedRoute() {
        var rules = new StellarDispatch();
        var source = new Source();
        for (String consumer : new String[]{"star", "a", "b"}) rules.quote(consumer, 11, () -> rules.available(11, 256));
        assertTrue(rules.configure("star", 64, 64, 256));
        assertTrue(rules.configure("a", 0, 128, 256));
        assertTrue(rules.configure("b", 0, 64, 256));
        assertEquals(192, rules.available(11, 256));
        assertNull(rules.withdraw(11, source, 193));
        var receipt = rules.quote("a", 11, () -> rules.withdraw(11, source, 128));
        assertNotNull(receipt);
        assertNull(rules.quote("a", 11, () -> rules.withdraw(11, source, 1)));
        assertEquals(64, rules.available(11, source.remaining));
        receipt.refund().run();
        assertEquals(256, source.remaining);
        assertEquals(128L, (long)rules.quote("a", 11, () -> rules.available(11, source.remaining)));
        assertNotNull(rules.quote("star", 11, () -> rules.withdraw(11, source, 64)));
        assertEquals(192, rules.available(11, source.remaining));
        assertEquals(0L, (long)rules.quote("star", 11, () -> rules.available(11, source.remaining)));
        assertEquals(64L, (long)rules.quote("star", 12, () -> rules.available(12, 256)));
        assertEquals(192, rules.available(12, 256));
    }

    @Test void limitsSurviveReloadButASpentTickNeverDoes() {
        var rules = new StellarDispatch();
        assertFalse(rules.configure("spoof", 1, 4, 256));
        rules.quote("a", 1, () -> 0);
        rules.quote("b", 1, () -> 0);
        assertTrue(rules.configure("a", Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE));
        assertFalse(rules.configure("b", 1, 64, Long.MAX_VALUE));
        assertFalse(rules.configure("a", 5, 4, Long.MAX_VALUE));
        var saved = new CompoundTag();
        rules.save(saved);
        var restored = new StellarDispatch();
        restored.load(saved);
        assertEquals(0, restored.available(2, Long.MAX_VALUE));
        assertEquals(256L, (long)restored.quote("a", 2, () -> restored.available(2, 256)));
        assertTrue(restored.configure("a", 0, Long.MAX_VALUE, 0));
        assertEquals(Long.MAX_VALUE, restored.available(2, Long.MAX_VALUE));
        saved.getCompound("MillenniumDispatch").putInt("Schema", 99);
        restored.load(saved);
        assertEquals(0, restored.available(3, 256));
        var preserved = new CompoundTag();
        restored.save(preserved);
        assertEquals(saved, preserved);
        saved.putString("MillenniumDispatch", "future-format");
        restored.load(saved);
        assertEquals(0, restored.available(4, 256));
        restored.save(preserved);
        assertEquals(saved, preserved);
    }

    @Test void exceptionalAndNestedOffersRestoreOriginalIdentity() {
        var rules = new StellarDispatch();
        rules.quote("a", 1, () -> 0);
        assertTrue(rules.configure("a", 64, 64, 256));
        assertThrows(IllegalStateException.class, () -> rules.quote("a", 1, () -> {
            assertEquals(64, rules.available(1, 256));
            assertEquals(192L, (long)rules.quote("b", 1, () -> rules.available(1, 256)));
            assertEquals(64, rules.available(1, 256));
            throw new IllegalStateException();
        }));
        assertEquals(192, rules.available(1, 256));
    }

    @Test void failedNetworkProbeRestoresTheOuterQuotaWithoutOverflowingWideLimits() {
        var rules = new StellarDispatch();
        var host = new Source();
        rules.quote("wide", 1, () -> 0);
        rules.quote("small", 1, () -> 0);
        assertTrue(rules.configure("wide", 1, Long.MAX_VALUE, 256));
        assertTrue(rules.configure("small", 0, 8, 256));
        var shared = new Source();
        shared.remaining = rules.available(1, host.remaining);
        var prior = rules.selectNetwork("wide", 1, shared, () -> 63);
        try {
            assertEquals(Long.MAX_VALUE, rules.available(1, Long.MAX_VALUE));
            assertThrows(IllegalStateException.class, () -> rules.selectNetwork("small", 1, shared, () -> {
                assertEquals(255, rules.available(1, 256));
                throw new IllegalStateException();
            }));
            assertNull(rules.withdraw(1, host, 65));
            assertNotNull(rules.withdraw(1, host, 64));
        } finally {
            rules.restore(prior);
        }
        assertEquals(192, rules.available(1, host.remaining));
    }
}
