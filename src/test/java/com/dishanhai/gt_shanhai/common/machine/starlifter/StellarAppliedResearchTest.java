package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StellarAppliedResearchTest {
    @Test
    void exactEnergyBudgetCapsAutomaticBatchesAndRejectsUnfundedFullBatches() {
        var energyPerJob = new BigInteger("9000000000000000000000");
        var budget = energyPerJob.multiply(BigInteger.TWO).add(ONE);
        var automatic = StellarOperationalBudget.request(64, Long.MAX_VALUE, budget, energyPerJob);
        assertEquals(2, automatic.getBudgeted());
        assertEquals("budget", automatic.limit(StellarBatchLedger.Limit.REQUEST));
        assertEquals("output", automatic.limit(StellarBatchLedger.Limit.OUTPUT));
        assertEquals(64, StellarOperationalBudget.request(64, Long.MAX_VALUE, ZERO, energyPerJob).getBudgeted());
        assertEquals(0, StellarOperationalBudget.request(64, Long.MAX_VALUE, ONE, energyPerJob).getBudgeted());

        var recipe = new StellarBatchLedger.Recipe<>(Map.of(), Map.of("matter", ONE), energyPerJob, ONE, ONE);
        var stock = new StellarBatchLedger<String>(Map.of(), Map.of(), energyPerJob.multiply(BigInteger.TEN), 0);
        var target = new StellarBatchLedger.Target(new StellarReserve(BigInteger.valueOf(100)), 1, ONE);
        var research = new StellarResearchLedger();
        var predicted = stock.predict(recipe, automatic.getBudgeted(), 3, BigInteger.TEN, List.of(target), research,
                StellarStarPriority.BALANCED);
        assertEquals(0, predicted.result().parallel());
        assertEquals(0, stock.execute(1, recipe, automatic.getBudgeted(), 3, BigInteger.TEN, List.of(target), research).parallel());
        assertEquals(0, stock.sequence());
        assertEquals(2, stock.execute(1, recipe, automatic.getBudgeted(), 1, BigInteger.TEN, List.of(target), research).parallel());
        assertEquals(energyPerJob.multiply(BigInteger.valueOf(8)), stock.energy());
    }

    @Test
    void fullBatchIsRejectedBeforeTransferWithTheCorrectLimit() {
        assertEquals("capacity", StellarOperationalBudget.request(2, 3, ZERO, ONE).admissionLimit(3));
        assertEquals("capacity", StellarOperationalBudget.request(2, 3, ONE, ONE).admissionLimit(3));
        assertEquals("budget", StellarOperationalBudget.request(3, 3, ONE, ONE).admissionLimit(3));
        assertNull(StellarOperationalBudget.request(3, 3, ZERO, ONE).admissionLimit(3));
        assertNull(StellarOperationalBudget.request(0, 0, ZERO, ONE).admissionLimit(0));
    }

    @Test
    void telemetryOnlyCreditsWholeSettledBatchesAndPreservesExactAmounts() {
        var experiments = new StellarExperimentBook();
        var energy = new BigInteger("100000000000000000000000000");
        assertTrue(experiments.start(StellarExperimentBook.Protocol.ENERGY, "gt_shanhai:harvest"));
        experiments.advance(1, 2, 2);
        experiments.settle(1, 2, energy, ONE, ZERO, ONE);
        assertEquals(0, experiments.snapshot().getCompound("run").getLong("batches"));
        batch(experiments, 2, 2, 2, energy);
        assertTrue(experiments.pause());
        batch(experiments, 7, 2, 2, energy);
        assertTrue(experiments.resume());
        batch(experiments, 12, 2, 2, energy);
        var report = experiments.snapshot().getCompound("completed").getCompound("energy");
        assertEquals(2, report.getLong("batches"));
        assertEquals(4, report.getLong("workTicks"));
        assertEquals(energy.multiply(BigInteger.TWO).toString(), report.getString("energy"));
        assertEquals("2", report.getString("items"));
        assertEquals("6", report.getString("fluids"));
        assertEquals(experiments.snapshot(), StellarExperimentBook.load(experiments.save()).snapshot());
    }

    @Test
    void stabilityResetsAfterTickGapsFailedSettlementAndReload() {
        var experiments = new StellarExperimentBook();
        assertTrue(experiments.start(StellarExperimentBook.Protocol.STABILITY, "gt_shanhai:harvest"));
        batch(experiments, 1, 80, 1, ONE);
        assertEquals(80, experiments.snapshot().getCompound("run").getLong("bestStreak"));
        experiments = StellarExperimentBook.load(experiments.save());
        batch(experiments, 81, 80, 1, ONE);
        experiments.interrupt();
        batch(experiments, 161, 80, 1, ONE);
        batch(experiments, 242, 80, 1, ONE);
        assertFalse(experiments.snapshot().getCompound("completed").contains("stability"));
        batch(experiments, 322, 80, 1, ONE);
        assertEquals(160, experiments.snapshot().getCompound("completed").getCompound("stability").getLong("bestStreak"));
        assertTrue(experiments.start(StellarExperimentBook.Protocol.STABILITY, "gt_shanhai:harvest"));
        assertTrue(experiments.cancel());
        assertTrue(experiments.snapshot().getCompound("completed").contains("stability"));
    }

    @Test
    void aBatchWithRepeatedOrSkippedClockSamplesKeepsReceiptsAndCountsDistinctWorkTicks() {
        var experiments = new StellarExperimentBook();
        assertTrue(experiments.start(StellarExperimentBook.Protocol.ENERGY, "gt_shanhai:harvest"));
        experiments.advance(10, 1, 3);
        experiments.advance(10, 2, 3);
        experiments.advance(12, 3, 3);
        experiments.settle(12, 1, BigInteger.TEN, ONE, ZERO, ZERO);
        var report = experiments.snapshot().getCompound("run");
        assertEquals(1, report.getLong("batches"));
        assertEquals(2, report.getLong("workTicks"));
        assertEquals(1, report.getLong("bestStreak"));
        assertEquals("10", report.getString("energy"));
    }

    @Test
    void observedBatchCanWaitForItsCatalystAtTheSettlementPass() {
        var experiments = new StellarExperimentBook();
        assertTrue(experiments.start(StellarExperimentBook.Protocol.ENERGY, "gt_shanhai:harvest"));
        experiments.advance(9, 1, 2);
        experiments.advance(10, 2, 2);
        experiments.awaitSettlement(12);
        experiments.awaitSettlement(16);
        experiments.settle(20, 1, BigInteger.TEN, ONE, ZERO, ZERO);
        var report = experiments.snapshot().getCompound("run");
        assertEquals(1, report.getLong("batches"));
        assertEquals(2, report.getLong("workTicks"));

        experiments.advance(21, 1, 2);
        experiments.settle(24, 1, BigInteger.TEN, ONE, ZERO, ZERO);
        assertEquals(1, experiments.snapshot().getCompound("run").getLong("batches"));
    }

    private static void batch(StellarExperimentBook book, long first, int duration, long parallel, BigInteger energy) {
        for (int step = 1; step <= duration; step++) book.advance(first + step - 1, step, duration);
        book.settle(first + duration - 1, parallel, energy, ONE, BigInteger.valueOf(3), ONE);
    }
}
