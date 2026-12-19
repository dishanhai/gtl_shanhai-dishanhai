package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaParallel.*;
import static org.junit.jupiter.api.Assertions.*;

class AsteriaParallelTest {
    @Test
    void onlyDeliveredBatchesUnlockTheNextNode() {
        long[] targets = {1, 4, 16, 64};
        long base = 1;
        for (long target : targets) {
            assertEquals(base, base(target - 1, 1));
            assertEquals(target, next(target - 1));
            base *= 2;
            assertEquals(base, base(delivered(target - 1), 1));
        }
        assertEquals(0, next(64));
        assertEquals(1, base(-1, -8));
        assertEquals(1, delivered(-1));
        assertEquals(Long.MAX_VALUE, delivered(Long.MAX_VALUE));
    }

    @Test
    void nativeEndPointIsDerivedAndPackOverridesCanExceedIt() {
        long full = base(64, 1);
        assertEquals(16, full);
        assertEquals(4_611_686_018_427_387_903L, capacity(full, Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE - 1, cost(full, capacity(full, Long.MAX_VALUE)));
        assertEquals(Long.MAX_VALUE, capacity(base(64, 2), Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, cost(base(64, 2), Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, base(64, Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, capacity(Long.MAX_VALUE, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> capacity(0, 64));
        assertThrows(IllegalArgumentException.class, () -> cost(0, 1));
    }

    @Test
    void millenniumResearchDrivesNativeMiningCapacityAndFixedBatchQuotes() {
        var c1 = MillenniumTech.before("c1").research("c1");
        var c2 = MillenniumTech.before("c2").research("c2");
        var c3 = MillenniumTech.before("c3").research("c3");
        var c4 = MillenniumTech.before("c4").research("c4");
        var tuned = MillenniumTech.before("x").research("x").tune("c");
        for (boolean synthesis : new boolean[]{false, true}) {
            checkSupply(MillenniumTech.empty().cwu(synthesis), 128, 256);
            checkSupply(c1.cwu(synthesis), 512, 1_024);
            checkSupply((synthesis ? c2 : c3).cwu(synthesis), 512, 1_024);
            checkSupply((synthesis ? c3 : c2).cwu(synthesis), 4_096, 8_192);
            checkSupply(c4.cwu(synthesis), 65_536, 131_072);
            checkSupply(tuned.cwu(synthesis), Long.MAX_VALUE / 2, Long.MAX_VALUE - 1);
        }
    }

    private static void checkSupply(long budget, long expectedLanes, long expectedCost) {
        long base = base(64, 1);
        long lanes = capacity(base, budget);
        assertEquals(expectedLanes, lanes);
        long charge = cost(base, lanes);
        assertEquals(expectedCost, charge);
        assertTrue(charge <= budget);
        // Ordinary drill with ample power and inventory. A fixed order cannot shrink to fit.
        var order = new AsteriaPlan("", "fixed", 1, lanes, Long.MAX_VALUE, 0, "");
        var drill = AsteriaPlan.ORDINARY_DRILLS.getFirst().toString();
        long shortLimit = capacity(base, charge - 1);
        var blocked = AsteriaBatches.evaluate(drill, order, shortLimit, Long.MAX_VALUE, lanes,
                Long.MAX_VALUE, shortLimit, shortLimit, shortLimit);
        assertEquals("cwu", blocked.reason());
        assertEquals(0, blocked.fit());
        var ready = AsteriaBatches.evaluate(drill, order, capacity(base, charge), Long.MAX_VALUE, lanes,
                Long.MAX_VALUE, lanes, lanes, lanes);
        assertEquals("ready", ready.reason());
        assertEquals(lanes, ready.fit());
        // Input-limited admission pays the fitted 32 lanes, even with a tuned star.
        long fitted = fit(lanes, count -> count <= 32);
        assertEquals(32, fitted);
        assertEquals(64, cost(base, fitted));
    }

    @Test
    void fullPrecisionFromAOneLaneControllerToTheFinalTuning() {
        for (long base : new long[]{1, 2, 4, 8, 16}) {
            assertEquals(base, capacity(base, 0));
            assertEquals(base, capacity(base, 63));
            assertEquals(0, cost(base, base));
            assertEquals(64, cost(base, base + 1));
            assertEquals(2 * base, capacity(base, 64));
            assertEquals(8 * base, capacity(base, 256));
            for (int bits : new int[]{16, 32, 48, 54, 60, 62}) {
                long budget = 1L << bits;
                assertEquals(base * (budget / 32), capacity(base, budget));
                assertEquals(budget, cost(base, capacity(base, budget)));
            }
        }
        long exact = (1L << 53) + 7;
        assertEquals(exact, capacity(16, 2 * exact + 1));
        assertEquals(2 * exact, cost(16, exact));
    }

    @Test
    void neverOverdrawOrPayForUnusedComputation() {
        Random random = new Random(531);
        for (int i = 0; i < 4096; i++) {
            long base = random.nextInt(1, 256);
            long budget = random.nextLong() & Long.MAX_VALUE;
            long actual = random.nextLong(capacity(base, budget)) + 1;
            long paid = cost(base, actual);
            assertTrue(paid <= budget);
            assertTrue(capacity(base, paid) >= actual);
            assertTrue(paid == 0 || capacity(base, paid - 1) < actual);
        }
    }

    @Test
    void searchDoesNotOverflowOrIteratePerLane() {
        for (long available : new long[]{1, 2, 13, 1L << 60, Long.MAX_VALUE - 1, Long.MAX_VALUE}) {
            AtomicInteger calls = new AtomicInteger();
            assertEquals(available, fit(Long.MAX_VALUE, count -> {
                assertTrue(calls.incrementAndGet() <= 64);
                assertTrue(count > 1);
                return count <= available;
            }));
        }
        assertEquals(0, fit(0, n -> fail()));
        assertEquals(1, fit(1, n -> fail()));
    }

    @Test
    void rejectsNegativeBudgetOrPhantomWorkOnWire() {
        assertThrows(DecoderException.class, () -> new AsteriaTelemetry.Parallel(0, 1, -1, 0, 0));
        assertThrows(DecoderException.class, () -> new AsteriaTelemetry.Parallel(1, 2, 0, 0, 64));
    }
}
