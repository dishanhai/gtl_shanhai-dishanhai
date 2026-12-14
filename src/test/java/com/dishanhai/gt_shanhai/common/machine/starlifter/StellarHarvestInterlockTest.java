package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.TEN;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StellarHarvestInterlockTest {
    private static final StellarBatchLedger.Recipe<String> RECIPE = new StellarBatchLedger.Recipe<>(
            Map.of("input", ONE), Map.of("output", ONE), ONE, ONE, StellarResearchLedger.SCALE);

    @Test
    void millenniumBonusUsesTheLowestPaidOperatingStageOfTheBatch() {
        var site = new StellarEvolutionSavedData.Site(UUID.randomUUID(), UUID.randomUUID(), new StellarBatchLedger<>());
        for (int stage = 0; stage <= 14; stage++) {
            int expected = stage < 8 ? 0 : stage < 10 ? 20 : stage < 12 ? 50 : 80;
            assertEquals(expected, site.millenniumBonus(stage));
            site.advanceProgress(stage);
            assertEquals(expected, site.millenniumBonus(14));
            site.resetProgress();
        }
        site.advanceProgress(7);
        site.advanceProgress(14);
        assertEquals(0, site.millenniumBonus(14));
        site.resetProgress();
        site.advanceProgress(14);
        site.advanceProgress(10);
        assertEquals(50, site.millenniumBonus(12));
        assertEquals(20, site.millenniumBonus(9));
        assertEquals(50, site.millenniumBonus(12), "A preview must not change the paid stage");
        assertEquals(2, site.progress);
        site.resetProgress();
        assertEquals(80, site.millenniumBonus(14));
    }

    @Test
    void confirmedReserveBlockDoesNotTurnIntoBufferWaitBetweenTransfers() {
        var reserve = depletedOpenLayers();
        var targets = List.of(new StellarBatchLedger.Target(reserve, 2));
        for (var provisional : List.of(StellarBatchLedger.Limit.ENERGY, StellarBatchLedger.Limit.INPUT)) {
            var stock = new StellarBatchLedger<String>(
                    provisional == StellarBatchLedger.Limit.ENERGY ? Map.of("input", ONE) : Map.of(),
                    Map.of(), provisional == StellarBatchLedger.Limit.INPUT ? ONE : ZERO, 0);
            for (long transfer : List.of(100L, 104L, 108L)) {
                var intake = stock.intake(RECIPE, 1, TEN, targets);
                assertEquals(0, intake.parallel());
                assertEquals(StellarBatchLedger.Limit.RESERVE, intake.limit());
                assertEquals(provisional, stock.bufferBlock(RECIPE, 1));
                String actual = intake.limit().name().toLowerCase(Locale.ROOT);
                for (int beforeNextProbe = 0; beforeNextProbe <= StellarEvolutionRuntime.TRANSFER_PERIOD; beforeNextProbe++) {
                    long tick = transfer + beforeNextProbe;
                    assertEquals("reserve", StellarEvolutionRuntime.stableHarvestLimit(actual, transfer, tick, ""));
                    assertEquals("reserve", StellarEvolutionRuntime.stableHarvestLimit(
                            actual, transfer, tick, provisional.name().toLowerCase(Locale.ROOT)));
                }
            }
            assertEquals(0, stock.sequence());
            assertEquals(BigInteger.valueOf(130_300_000), reserve.remaining());
            assertEquals(ZERO, reserve.accessible(2));
        }
    }

    @Test
    void remoteOpenReserveAllowsARealSettlementEvenWhenTheHomeDisplayIsEmpty() {
        var home = depletedOpenLayers();
        var remote = new StellarReserve(BigInteger.valueOf(100));
        var stock = new StellarBatchLedger<String>(Map.of("input", ONE), Map.of(), ONE, 0);
        var selected = List.of(new StellarBatchLedger.Target(home, 2), new StellarBatchLedger.Target(remote, 2, TEN));
        assertNull(stock.admissionBlock(RECIPE, 1, TEN, selected));
        var intake = stock.intake(RECIPE, 1, TEN, selected);
        assertEquals(1, intake.parallel());
        var research = new StellarResearchLedger();
        var result = stock.execute(1, RECIPE, 1, 1, TEN, intake, research, StellarStarPriority.BALANCED);
        assertEquals(1, result.parallel());
        assertEquals(TEN, research.available());
        assertEquals(ZERO, home.accessible(2));
        assertEquals(ONE, remote.extracted());
        assertEquals("", StellarEvolutionRuntime.stableHarvestLimit("", 104, 104, ""));
    }

    @Test
    void actualAdmissionRenewsAReserveBlockAcrossAMissedTransferButNotAfterRecovery() {
        var home = depletedOpenLayers();
        var site = new StellarEvolutionSavedData.Site(new UUID(0L, 1L), new UUID(0L, 2L), new StellarBatchLedger<>());
        var confirmed = new StellarEvolutionRuntime.HarvestBlock(site, site.harvestRecipe, 76, "reserve");
        var targets = List.of(new StellarBatchLedger.Target(home, 2));
        var stock = new StellarBatchLedger<String>(Map.of(), Map.of(), ZERO, 0);
        assertEquals(StellarBatchLedger.Limit.INPUT, stock.bufferBlock(RECIPE, 1));
        for (long tick = 77; tick <= 83; tick++) {
            if (tick != 80) {
                confirmed = confirmed.recheck(stock.admissionBlock(RECIPE, 1, TEN, targets), tick);
                assertNotNull(confirmed);
                assertTrue(confirmed.matches(site));
            }
            assertEquals("reserve", StellarEvolutionRuntime.stableHarvestLimit(confirmed.limit(), confirmed.tick(), tick, ""));
        }
        assertEquals(BigInteger.valueOf(130_300_000), home.remaining());
        assertEquals(ZERO, home.accessible(2));

        // A valid selected remote target restores admission even if the home is unchanged and the input buffer is empty.
        var recovered = List.of(new StellarBatchLedger.Target(home, 2),
                new StellarBatchLedger.Target(new StellarReserve(TEN), 2));
        assertNull(confirmed.recheck(stock.admissionBlock(RECIPE, 1, TEN, recovered), 84));
        assertNull(confirmed.recheck(stock.admissionBlock(RECIPE, 1, ZERO, targets), 84));
        assertFalse(confirmed.matches(new StellarEvolutionSavedData.Site(site.owner, site.home, new StellarBatchLedger<>())));
    }

    @Test
    void actualBufferShortageSurvivesAMissedTransferAndClearsWhenSupplied() {
        var site = new StellarEvolutionSavedData.Site(new UUID(0L, 1L), new UUID(0L, 2L), new StellarBatchLedger<>());
        for (var kind : List.of(StellarBatchLedger.Limit.INPUT, StellarBatchLedger.Limit.ENERGY)) {
            var stock = new StellarBatchLedger<String>(kind == StellarBatchLedger.Limit.INPUT ? Map.of() : Map.of("input", ONE),
                    Map.of(), kind == StellarBatchLedger.Limit.ENERGY ? ZERO : ONE, 0);
            var reason = kind.name().toLowerCase(Locale.ROOT);
            var confirmed = new StellarEvolutionRuntime.HarvestBlock(site, site.harvestRecipe, 76, reason);
            for (long tick = 77; tick <= 83; tick++) {
                if (tick != 80) {
                    confirmed = confirmed.recheck(stock.bufferBlock(RECIPE, 1), tick);
                    assertNotNull(confirmed);
                }
                assertEquals(reason, StellarEvolutionRuntime.stableHarvestLimit(confirmed.limit(), confirmed.tick(), tick, ""));
            }
            assertNull(confirmed.recheck(kind == StellarBatchLedger.Limit.INPUT
                    ? StellarBatchLedger.Limit.ENERGY : StellarBatchLedger.Limit.INPUT, 83));
            if (kind == StellarBatchLedger.Limit.INPUT) stock.depositInput("input", 1);
            else stock.depositEnergy(1);
            assertNull(confirmed.recheck(stock.bufferBlock(RECIPE, 1), 84));
        }
    }

    @Test
    void anExpiredOrFutureProbeCannotClaimABlocker() {
        assertEquals("", StellarEvolutionRuntime.stableHarvestLimit("reserve", 100, 105, ""));
        assertEquals("energy", StellarEvolutionRuntime.stableHarvestLimit("reserve", 100, 105, "energy"));
        assertEquals("", StellarEvolutionRuntime.stableHarvestLimit("reserve", 100, 99, ""));
        assertEquals("output", StellarEvolutionRuntime.stableHarvestLimit("output", 104, 104, "reserve"));
    }

    private static StellarReserve depletedOpenLayers() {
        var deep = BigInteger.valueOf(130_300_000);
        return new StellarReserve(List.of(TEN, TEN, ZERO, deep), List.of(ZERO, ZERO, ZERO, deep));
    }
}
