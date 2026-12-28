package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;

import java.math.BigInteger;

/** Industrial EU per paid slot-tick. Four unified beams draw one MAX amp, a ring draws two. */
public final class HelioliftEnergy {
    // Persisted tariff. Pin GTCEu 1.4.4 VA[OpV] so a change to the voltage table cannot reprice history.
    public static final BigInteger UNIFIED_PER_SLOT = BigInteger.valueOf(503_316_480L);

    private HelioliftEnergy() {}

    public static BigInteger perSlot(Tier tier, boolean unified) {
        return unified ? UNIFIED_PER_SLOT : HelioliftProgram.power(tier);
    }
}
