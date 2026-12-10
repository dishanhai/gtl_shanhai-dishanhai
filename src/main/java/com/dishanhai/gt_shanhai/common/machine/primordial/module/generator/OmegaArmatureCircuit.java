package com.dishanhai.gt_shanhai.common.machine.primordial.module.generator;

/** Circuit bounds shared by the dedicated slot, input-hatch scan and energy calculation. */
final class OmegaArmatureCircuit {
    static final int MAX_CIRCUIT = 20;

    private OmegaArmatureCircuit() {}

    static boolean isSupported(int circuit) {
        return circuit >= 1 && circuit <= MAX_CIRCUIT;
    }

    static int resolve(int circuit, boolean darkEnergyFallback) {
        return isSupported(circuit) ? circuit : darkEnergyFallback ? 1 : 0;
    }

    static int exponent(int circuit) {
        return isSupported(circuit) ? 128 << (circuit - 1) : 0;
    }
}
