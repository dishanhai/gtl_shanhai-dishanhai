package com.dishanhai.gt_shanhai.common.machine.primordial.module.generator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OmegaArmatureCircuitTest {
    @Test
    void boundsExponentBeforeAllocatingEnergy() {
        assertEquals(128, OmegaArmatureCircuit.exponent(1));
        assertEquals(67_108_864, OmegaArmatureCircuit.exponent(20));
        for (int invalid : new int[]{-1, 0, 21, 24, 25, 26, 32, Integer.MAX_VALUE}) {
            assertFalse(OmegaArmatureCircuit.isSupported(invalid));
            assertEquals(0, OmegaArmatureCircuit.exponent(invalid));
        }
    }

    @Test
    void fallbackUsesExactlyCircuitOneAndCannotOverrideAValidCircuit() {
        assertEquals(0, OmegaArmatureCircuit.resolve(0, false));
        assertEquals(1, OmegaArmatureCircuit.resolve(0, true));
        assertEquals(1, OmegaArmatureCircuit.resolve(32, true));
        assertEquals(20, OmegaArmatureCircuit.resolve(20, true));
    }
}
