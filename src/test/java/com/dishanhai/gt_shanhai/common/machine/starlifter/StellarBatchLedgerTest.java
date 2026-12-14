package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StellarBatchLedgerTest {
    private static final BigInteger MAX = BigInteger.valueOf(Long.MAX_VALUE);
    private static final BigInteger VOLUME = MAX.multiply(MAX);
    private static final StellarBatchLedger.Recipe<String> RECIPE = new StellarBatchLedger.Recipe<>(
            Map.of("water", MAX), Map.of("matter", MAX), MAX, MAX, BigInteger.valueOf(125_000));

    @Test
    void millenniumAddsResearchOnlyForFundedJobsOnRealStars() {
        var recipe = new StellarBatchLedger.Recipe<>(Map.of("water", ONE), Map.of("matter", ONE),
                ONE, ONE, StellarResearchLedger.SCALE);
        var stock = new StellarBatchLedger<>(Map.of("water", BigInteger.TWO), Map.of(), BigInteger.valueOf(3), 0);
        var natural = new StellarReserve(BigInteger.TEN);
        var artificial = new StellarReserve(BigInteger.TEN);
        var targets = List.of(new StellarBatchLedger.Target(natural, 1, BigInteger.valueOf(5)),
                new StellarBatchLedger.Target(artificial, 1, ZERO));
        var research = new StellarResearchLedger();
        var priority = StellarStarPriority.RESEARCH;
        var offline = stock.predict(recipe, 3, 1, VOLUME, targets, research, priority, 80, false);
        assertEquals(StellarBatchLedger.Limit.MILLENNIUM, offline.result().limit());
        assertEquals(0, offline.result().parallel());
        assertEquals(ZERO, offline.researchCredit());
        assertEquals(ZERO, offline.result().extracted());
        var quote = stock.predict(recipe, 3, 1, VOLUME, targets, research, priority, 80, true);
        assertEquals(2, quote.result().parallel());
        assertEquals(BigInteger.valueOf(9), quote.result().research());
        assertEquals(StellarResearchLedger.SCALE.multiply(BigInteger.valueOf(9)), quote.researchCredit());
        var intake = stock.intake(recipe, 3, VOLUME, targets);
        assertEquals(0, stock.execute(1, recipe, 3, 3, VOLUME, intake, research, priority, 80).parallel());
        assertEquals(ZERO, research.earned());
        assertEquals(ZERO, natural.extracted());
        assertEquals(BigInteger.valueOf(3), stock.energy());
        assertEquals(quote.result(), stock.execute(1, recipe, 3, 1, VOLUME, intake, research, priority, 80));
        assertEquals(0, stock.execute(1, recipe, 3, 1, VOLUME, intake, research, priority, 80).parallel());
        assertEquals(BigInteger.valueOf(9), research.earned());
        assertEquals(ONE, stock.energy());
        assertTrue(stock.inputs().isEmpty());
        assertEquals(Map.of("matter", BigInteger.TWO), stock.outputs());
        assertEquals(ONE, natural.extracted());
        assertEquals(ONE, artificial.extracted());
    }

    @Test
    void plasmaNeedsTheLinkButDoesNotReleaseStoredResearchFractions() {
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("plasma", ONE), ONE, ONE, ZERO);
        var stock = new StellarBatchLedger<String>(Map.of(), Map.of(), ONE, 0);
        var targets = List.of(new StellarBatchLedger.Target(new StellarReserve(BigInteger.TEN), 1));
        var research = new StellarResearchLedger(ZERO, ZERO, StellarResearchLedger.SCALE.subtract(ONE), 80);
        var priority = StellarStarPriority.BALANCED;
        assertEquals(0, stock.predict(recipe, 1, 1, ONE, targets, research, priority, 80, false).result().parallel());
        var quote = stock.predict(recipe, 1, 1, ONE, targets, research, priority, 80, true);
        assertEquals(1, quote.result().parallel());
        assertEquals(ZERO, quote.researchCredit());
        var intake = stock.intake(recipe, 1, ONE, targets);
        assertEquals(quote.result(), stock.execute(1, recipe, 1, 1, ONE, intake, research, priority, 80));
        assertEquals(ZERO, research.earned());
        assertEquals(StellarResearchLedger.SCALE.subtract(ONE), research.remainder());
        assertEquals(80, research.millenniumRemainder());
    }

    @Test
    void predictionSharesAdmissionAndResearchAllocationWithoutSpending() {
        var ledger = new StellarBatchLedger<>(Map.of("water", VOLUME), Map.of(), VOLUME, 0);
        var reserve = new StellarReserve(VOLUME.multiply(BigInteger.valueOf(13)));
        var targets = List.of(new StellarBatchLedger.Target(reserve, 1, BigInteger.TWO));
        var research = new StellarResearchLedger();
        var prediction = ledger.predict(RECIPE, Long.MAX_VALUE, 1, VOLUME, targets, research, StellarStarPriority.RESEARCH);
        assertEquals(VOLUME, ledger.energy());
        assertEquals(ZERO, reserve.extracted());
        assertEquals(ZERO, research.earned());
        assertEquals(0, ledger.sequence());
        assertEquals(ledger.execute(1, RECIPE, Long.MAX_VALUE, 1, VOLUME, targets, research, StellarStarPriority.RESEARCH),
                prediction.result());
        assertEquals(Long.MAX_VALUE, prediction.reserve());
    }

    @Test
    void settlesExactLongMaxValueBatchAndRejectsReplay() {
        var ledger = new StellarBatchLedger<>(Map.of("water", VOLUME), Map.of(), VOLUME, 0);
        var star = new StellarReserve(VOLUME.multiply(BigInteger.valueOf(13)));
        var research = new StellarResearchLedger();
        var targets = List.of(new StellarBatchLedger.Target(star, 1));

        assertNull(ledger.admissionBlock(RECIPE, Long.MAX_VALUE, VOLUME, targets));
        var result = ledger.execute(1, RECIPE, Long.MAX_VALUE, VOLUME, targets, research);

        assertEquals(Long.MAX_VALUE, result.parallel());
        assertEquals(Map.of(), ledger.inputs());
        assertEquals(Map.of("matter", VOLUME), ledger.outputs());
        assertEquals(ZERO, ledger.energy());
        var debit = VOLUME.multiply(BigInteger.valueOf(6)).add(BigInteger.valueOf(4)).divide(BigInteger.valueOf(5));
        assertEquals(debit, star.extracted());
        assertEquals(debit, result.extracted());
        assertEquals(star.originalLayers().getFirst().subtract(debit), star.accessible(1));
        assertEquals(VOLUME.divide(BigInteger.valueOf(8)), research.available());
        assertEquals(0, ledger.execute(1, RECIPE, Long.MAX_VALUE, VOLUME, targets, research).parallel());
        assertEquals(Map.of("matter", VOLUME), ledger.outputs());
        assertEquals(debit, star.extracted());

        var sequenceExhausted = new StellarBatchLedger<String>(Map.of(), Map.of(), ZERO, Long.MAX_VALUE);
        assertEquals(StellarBatchLedger.Limit.SEQUENCE, sequenceExhausted.admissionBlock(RECIPE, 1, VOLUME, targets));
    }

    @Test
    void highParallelDebitsEachStarAndFallsBackToTheCheaperBandWhenNeeded() {
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("matter", ONE), ONE, ONE,
                StellarResearchLedger.SCALE);
        var threshold = BigInteger.valueOf(65_536);
        for (long available : new long[]{34_406, 34_407}) {
            var first = new StellarReserve(BigInteger.valueOf(available * 10));
            var second = new StellarReserve(BigInteger.valueOf(344_070));
            var targets = List.of(new StellarBatchLedger.Target(first, 1), new StellarBatchLedger.Target(second, 1));
            var research = new StellarResearchLedger();
            var ledger = new StellarBatchLedger<String>(Map.of(), Map.of(), threshold.multiply(BigInteger.TWO), 0);
            var quote = ledger.predict(recipe, 65_536, 1, threshold, targets, research, StellarStarPriority.BALANCED);
            long expected = available == 34_407 ? 65_536 : 65_535;
            assertEquals(expected, quote.reserve());
            assertEquals(expected, quote.result().parallel());
            var intake = ledger.intake(recipe, 65_536, threshold, targets);
            assertEquals(expected, intake.parallel());
            assertEquals(quote.result().limit(), intake.limit());
            assertEquals(expected == 65_536 ? null : StellarBatchLedger.Limit.RESERVE,
                    ledger.admissionBlock(recipe, 65_536, threshold, targets));
            assertEquals(expected == 65_536 ? StellarBatchLedger.Limit.REQUEST : StellarBatchLedger.Limit.RESERVE,
                    quote.result().limit());
            if (expected == 65_535) {
                assertEquals(0, ledger.execute(1, recipe, 65_536, 65_536, threshold, targets, research).parallel());
                assertEquals(ZERO, first.extracted().add(second.extracted()));
            }
            var result = ledger.execute(1, recipe, 65_536, 1, threshold, intake, research, StellarStarPriority.BALANCED);
            assertEquals(quote.result(), result);
            assertEquals(BigInteger.valueOf(expected == 65_536 ? 68_814 : 65_535), result.extracted());
            assertEquals(result.extracted(), first.extracted().add(second.extracted()));
            assertEquals(BigInteger.valueOf(expected), research.available());
        }
    }

    @Test
    void intakeStopsAtReachableReserveOrOutputAndBufferMustSupportTheMinimum() {
        var ledger = new StellarBatchLedger<String>();
        var recipe = new StellarBatchLedger.Recipe<>(Map.of("water", ONE), Map.of("matter", ONE),
                ONE, ONE, StellarResearchLedger.SCALE);
        var star = new StellarReserve(BigInteger.TEN);
        var targets = List.of(new StellarBatchLedger.Target(star, 1), new StellarBatchLedger.Target(star, 1));
        var available = ledger.intake(recipe, 2, BigInteger.TWO, targets);
        assertEquals(1, available.parallel());
        assertEquals(StellarBatchLedger.Limit.RESERVE, available.limit());
        var blocked = ledger.intake(recipe, 2, ZERO, targets);
        assertEquals(0, blocked.parallel());
        assertEquals(StellarBatchLedger.Limit.OUTPUT, blocked.limit());

        ledger.depositEnergy(1);
        assertEquals(StellarBatchLedger.Limit.INPUT, ledger.bufferBlock(recipe, 1));
        ledger.depositInput("water", 2);
        assertNull(ledger.bufferBlock(recipe, 1));
        assertEquals(StellarBatchLedger.Limit.ENERGY, ledger.bufferBlock(recipe, 2));
        assertEquals(ONE, star.accessible(1));
        assertEquals(0L, ledger.sequence());
    }

    @Test
    void minimumAdmissionReadsLiveReservesAcrossStations() {
        var ledger = new StellarBatchLedger<String>();
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("matter", ONE), ONE, ONE, ZERO);
        var first = new StellarReserve(BigInteger.TEN);
        var second = new StellarReserve(BigInteger.TEN);
        var targets = List.of(new StellarBatchLedger.Target(first, 1), new StellarBatchLedger.Target(second, 1));
        assertNull(ledger.admissionBlock(recipe, 1, VOLUME, targets));
        assertNull(ledger.admissionBlock(recipe, 2, VOLUME, targets));
        first.extract(1, ONE);
        assertNull(ledger.admissionBlock(recipe, 1, VOLUME, targets));
        assertEquals(StellarBatchLedger.Limit.RESERVE, ledger.admissionBlock(recipe, 2, VOLUME, targets));
        second.extract(1, ONE);
        assertEquals(StellarBatchLedger.Limit.RESERVE, ledger.admissionBlock(recipe, 1, VOLUME, targets));
        assertEquals(StellarBatchLedger.Limit.OUTPUT, ledger.admissionBlock(recipe, 1, ZERO, targets));
    }

    @Test
    void automaticAdmissionStopsAtFirstAffordableStar() {
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("matter", ONE), ONE, ONE, ZERO);
        var first = new StellarBatchLedger.Target(new StellarReserve(BigInteger.TEN), 1);
        var visits = new java.util.concurrent.atomic.AtomicInteger();
        var targets = new java.util.AbstractList<StellarBatchLedger.Target>() {
            @Override public int size() { return StellarEvolutionRules.MAX_CONNECTIONS; }
            @Override public StellarBatchLedger.Target get(int index) {
                visits.incrementAndGet();
                return first;
            }
        };

        assertNull(new StellarBatchLedger<String>().admissionBlock(recipe, 1, VOLUME, targets));
        assertEquals(1, visits.get());
    }

    @Test
    void limitsParallelBySharedReserveAndBackpressureWithoutDiscardingRemainders() {
        var first = new StellarReserve(BigInteger.valueOf(130));
        var second = new StellarReserve(BigInteger.valueOf(140));
        var research = new StellarResearchLedger();
        var ledger = new StellarBatchLedger<>(Map.of("water", BigInteger.TEN), Map.of(), BigInteger.TEN, 0);
        var recipe = new StellarBatchLedger.Recipe<>(Map.of("water", ONE), Map.of("matter", BigInteger.TWO),
                ONE, BigInteger.valueOf(3), BigInteger.valueOf(125_000));
        var targets = List.of(new StellarBatchLedger.Target(first, 1), new StellarBatchLedger.Target(second, 1));
        var result = ledger.execute(1, recipe, 10, BigInteger.valueOf(12), targets, research);

        assertEquals(6, result.parallel());
        assertEquals(StellarBatchLedger.Limit.OUTPUT, result.limit());
        assertEquals(0, ledger.execute(2, recipe, 10, BigInteger.valueOf(12), targets, research).parallel());
        assertEquals(1, ledger.flushOutput("matter", 9, requested -> 1));
        assertEquals(0, ledger.execute(2, recipe, 10, BigInteger.valueOf(12), targets, research).parallel());
        assertEquals(1, ledger.flushOutput("matter", 1, requested -> 1));
        assertEquals(1, ledger.execute(2, recipe, 10, BigInteger.valueOf(12), targets, research).parallel());
        assertEquals(BigInteger.valueOf(21), first.extracted().add(second.extracted()));
        assertEquals(BigInteger.valueOf(2), research.available());
        assertEquals(BigInteger.valueOf(625_000), research.remainder());

        var competitor = new StellarBatchLedger<>(Map.of("water", BigInteger.TEN), Map.of(), BigInteger.TEN, 0);
        assertEquals(1, competitor.execute(1, recipe, 10, BigInteger.valueOf(12), targets, research).parallel());
        assertEquals(0, competitor.execute(2, recipe, 10, BigInteger.valueOf(12), targets, research).parallel());
        assertEquals(BigInteger.valueOf(3), research.available());
        assertEquals(BigInteger.valueOf(3), first.accessible(1).add(second.accessible(1)));
        assertEquals(BigInteger.valueOf(140), second.original());
    }

    @Test
    void layerRoundingPreservesOriginalAndUnlockingDoesNotRestoreSpentReserve() {
        var reserve = new StellarReserve(BigInteger.valueOf(101));
        assertEquals(BigInteger.TEN, reserve.accessible(1));
        reserve.extract(1, BigInteger.TEN);
        assertEquals(ZERO, reserve.accessible(1));
        assertEquals(BigInteger.valueOf(25), reserve.accessible(2));
        assertEquals(BigInteger.valueOf(91), reserve.accessible(4));
        assertEquals(reserve.original(), reserve.remaining().add(reserve.extracted()));
        assertThrows(IllegalArgumentException.class, () -> reserve.extract(2, BigInteger.valueOf(26)));
        assertEquals(BigInteger.valueOf(91), reserve.remaining());
    }

    @Test
    void manualBatchDoesNotSpendResourcesWhenFullRequestCannotRun() {
        var ledger = new StellarBatchLedger<>(Map.of("water", VOLUME), Map.of(), VOLUME, 0);
        var star = new StellarReserve(VOLUME.multiply(BigInteger.TEN));
        var research = new StellarResearchLedger();
        var targets = List.of(new StellarBatchLedger.Target(star, 1), new StellarBatchLedger.Target(star, 1));
        var result = ledger.execute(1, RECIPE, Long.MAX_VALUE, Long.MAX_VALUE, VOLUME.subtract(ONE), targets, research);
        assertEquals(0, result.parallel());
        assertEquals(StellarBatchLedger.Limit.OUTPUT, result.limit());
        assertEquals(ZERO, star.extracted());
        assertEquals(ZERO, research.available());
        assertEquals(VOLUME, ledger.energy());
        assertEquals(VOLUME, ledger.inputs().get("water"));
        assertEquals(Map.of(), ledger.outputs());
    }

    @Test
    void parallelCalculationDoesNotNarrowBeforeDivision() {
        var boundaries = List.of(ZERO, ONE, BigInteger.valueOf(64), BigInteger.valueOf(1024),
                BigInteger.valueOf(65_536), BigInteger.valueOf(Integer.MAX_VALUE - 1L),
                BigInteger.valueOf(Integer.MAX_VALUE), BigInteger.valueOf(Integer.MAX_VALUE + 1L),
                ONE.shiftLeft(32), ONE.shiftLeft(53).subtract(ONE), ONE.shiftLeft(53),
                ONE.shiftLeft(53).add(ONE), ONE.shiftLeft(60), MAX.subtract(ONE), MAX, MAX.add(ONE), MAX.multiply(MAX));
        for (var boundary : boundaries) {
            assertEquals(boundary.min(MAX).longValueExact(), StellarBatchLedger.capacity(boundary.multiply(MAX), MAX));
        }
        assertEquals(1, StellarBatchLedger.capacity(MAX.multiply(MAX), MAX.multiply(MAX)));
    }
}
