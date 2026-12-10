package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.TEN;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StellarHarvestInterlockTest {
    private static final StellarBatchLedger.Recipe<String> RECIPE = new StellarBatchLedger.Recipe<>(
            Map.of("input", ONE), Map.of("output", ONE), ONE, ONE, StellarResearchLedger.SCALE);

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
