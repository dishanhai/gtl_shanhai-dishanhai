package com.dishanhai.gt_shanhai.common.machine.primordial.module.generator;

import com.dishanhai.gt_shanhai.api.machine.SelectableRecipeTypeSetMachine;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.*;

class PrimordialGeneratorInterlockTest {
    @Test
    void oversizedAcceptedCircuitPausesBeforeSetupOrProgressButDoesNotHoldPaidOutput() throws Exception {
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var unsafe = (Unsafe) field.get(null);
        var arm = (Arm) unsafe.allocateInstance(Arm.class);
        var logic = (Logic) unsafe.allocateInstance(Logic.class);
        logic.arm = arm;
        arm.balance = BigInteger.ZERO;
        control(arm, "riskDecision", (byte) 1);
        for (int n = 12; n <= OmegaArmatureCircuit.MAX_CIRCUIT; n++) {
            control(arm, "circuitNumber", n);
            assertFalse(arm.canStartGeneratingRecipe());
            assertEquals("gt_shanhai.primordial.grid.circuit", arm.gridBlockKey());
            assertTrue(logic.pausedAt(7));
            assertFalse(logic.pausedAt(200));
        }
        assertEquals(0, arm.energyCalls, "must refuse before building a giant high-tier power");
        control(arm, "circuitNumber", 1);
        arm.balance = BigInteger.TEN.pow(65_535).subtract(BigInteger.ONE);
        assertFalse(arm.canStartGeneratingRecipe());
        assertEquals("gt_shanhai.primordial.grid.full", arm.gridBlockKey());
        assertTrue(logic.pausedAt(8));
        assertFalse(logic.pausedAt(200));
        arm.balance = BigInteger.ZERO;
        assertTrue(arm.canStartGeneratingRecipe());
        assertFalse(logic.pausedAt(8));
    }

    private static void control(Arm arm, String name, Object value) throws ReflectiveOperationException {
        var field = PrimordialOmegaVoidInductionArmature.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(arm, value);
    }

    private static class Arm extends PrimordialOmegaVoidInductionArmature {
        BigInteger balance;
        int energyCalls;
        Arm() { super(null); }
        @Override public boolean isFormed() { return true; }
        @Override public boolean hasProxies() { return true; }
        @Override protected boolean canModuleWork() { return true; }
        @Override public long getOffsetTimer() { return 1L; }
        @Override public boolean hasDarkEnergyMultiplierMounted() { return false; }
        @Override public BigInteger getWirelessGridEnergy() { return balance; }
        @Override public BigInteger getGeneratedEuPerTick() {
            energyCalls++;
            return super.getGeneratedEuPerTick();
        }
    }

    private static class Logic extends PrimordialOmegaVoidInductionArmatureLogic {
        Arm arm;
        Logic() { super(null); }
        @Override public SelectableRecipeTypeSetMachine getMachine() { return arm; }

        boolean pausedAt(int elapsed) {
            duration = 200;
            progress = elapsed;
            boolean paused = threadPauseReason() != null;
            assertEquals(elapsed, progress);
            return paused;
        }
    }
}
