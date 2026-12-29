package com.dishanhai.gt_shanhai.common.machine.starlifter;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpectroscopyTest {
    private static final String SAMPLE = "neutron", PLASMA = "dense_neutron_plasma";
    private static final BigInteger YIELD = BigInteger.valueOf(102_400);
    private static final StellarBatchLedger.Recipe<String> BASE = new StellarBatchLedger.Recipe<>(
            Map.of("charge", ONE), Map.of(PLASMA, YIELD, "other", ONE), BigInteger.TEN, ONE, ZERO);

    @Test
    void onlyDenseNeutronIsDoubledAndTheStockRecipeStaysImmutable() {
        var enhanced = StarfallSpectroscopy.enrich(BASE, SAMPLE, PLASMA);
        assertEquals(Map.of("charge", ONE, SAMPLE, ONE), enhanced.inputs());
        assertEquals(Map.of(PLASMA, YIELD.add(YIELD), "other", ONE), enhanced.outputs());
        assertEquals(BASE.outputUnits().add(YIELD), enhanced.outputUnits());
        assertEquals(BASE.energy(), enhanced.energy());
        assertEquals(BASE.reserve(), enhanced.reserve());
        assertEquals(BASE.researchRate(), enhanced.researchRate());
        assertSame(BASE.reserveCost(), enhanced.reserveCost());
        assertEquals(Map.of("charge", ONE), BASE.inputs());
        assertEquals(YIELD, BASE.outputs().get(PLASMA));
        assertThrows(IllegalArgumentException.class, () -> StarfallSpectroscopy.enrich(enhanced, SAMPLE, PLASMA));
        assertThrows(IllegalArgumentException.class, () -> StarfallSpectroscopy.enrich(BASE, SAMPLE, "unknown"));
        assertNotEquals(StellarPlasmaSpectrum.Group.CORE, StellarPlasmaSpectrum.unlocked(13));
        assertEquals(StellarPlasmaSpectrum.Group.CORE, StellarPlasmaSpectrum.unlocked(14));
    }

    @Test
    void failedAdmissionAndReloadPreserveTheDepositUntilOneSuccessfulSettlement() {
        var stock = new StellarBatchLedger<String>();
        var targets = List.of(new StellarBatchLedger.Target(new StellarReserve(BigInteger.TEN), StellarReserve.DEPTHS));
        var research = new StellarResearchLedger();
        var enhanced = StarfallSpectroscopy.enrich(BASE, SAMPLE, PLASMA);
        stock.depositInput(SAMPLE, 1);
        stock.depositInput("charge", 3);
        assertEquals(StellarBatchLedger.Limit.ENERGY,
                stock.execute(1, enhanced, 1, enhanced.outputUnits(), targets, research).limit());
        stock.depositEnergy(30);
        assertEquals(StellarBatchLedger.Limit.OUTPUT,
                stock.execute(1, enhanced, 1, BASE.outputUnits(), targets, research).limit());
        assertTrue(stock.hasInput(SAMPLE));
        assertEquals(0, stock.sequence());
        var restored = new StellarBatchLedger<>(stock.inputs(), stock.outputs(), stock.energy(), stock.sequence());
        var capacity = enhanced.outputUnits().add(BASE.outputUnits()).add(BASE.outputUnits());
        assertEquals(1, restored.execute(1, BASE, 1, capacity, targets, research).parallel());
        assertTrue(restored.hasInput(SAMPLE));
        var prediction = restored.predict(enhanced, 1, 1, capacity, targets, research, StellarStarPriority.BALANCED);
        assertEquals(prediction.result(), restored.execute(2, enhanced, 1, capacity, targets, research));
        assertFalse(restored.hasInput(SAMPLE));
        assertEquals(StellarBatchLedger.Limit.SEQUENCE, restored.execute(2, enhanced, 1, capacity, targets, research).limit());
        assertEquals(StellarBatchLedger.Limit.INPUT, restored.execute(3, enhanced, 1, capacity, targets, research).limit());
        assertEquals(1, restored.execute(3, BASE, 1, capacity, targets, research).parallel());
        assertEquals(YIELD.multiply(BigInteger.valueOf(4)), restored.outputs().get(PLASMA));
        assertEquals(BigInteger.valueOf(3), restored.outputs().get("other"));
        assertEquals(ZERO, restored.energy());
        assertEquals(ZERO, research.earned());
        assertTrue(restored.inputs().isEmpty());
    }

    @Test
    void rollbackCannotRemoveUnrelatedStockOrASecondDeposit() {
        var stock = new StellarBatchLedger<String>();
        stock.depositInput("charge", 16);
        stock.depositInput(SAMPLE, 1);
        stock.undoSingleDeposit(SAMPLE);
        assertEquals(Map.of("charge", BigInteger.valueOf(16)), stock.inputs());
        assertThrows(IllegalStateException.class, () -> stock.undoSingleDeposit(SAMPLE));
        stock.depositInput(SAMPLE, 2);
        assertThrows(IllegalStateException.class, () -> stock.undoSingleDeposit(SAMPLE));
        assertEquals(BigInteger.TWO, stock.inputs().get(SAMPLE));
    }
}
