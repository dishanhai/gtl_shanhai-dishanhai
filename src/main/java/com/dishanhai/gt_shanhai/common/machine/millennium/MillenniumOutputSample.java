package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import net.minecraft.nbt.CompoundTag;
import java.math.BigInteger;

/** Only completed server ticks may be reported, whether the menu or the machine ticks first. */
final class MillenniumOutputSample {
    private long latest = -1, previous = -1, eu, cwu, previousEu, previousCwu;
    private long peakEu, peakCwu;
    private BigInteger wireless = BigInteger.ZERO, previousWireless = BigInteger.ZERO;
    private float synthesis;

    void record(long tick, long generated, long calculated) {
        record(tick, generated, calculated, BigInteger.ZERO);
    }

    void record(long tick, long generated, long calculated, BigInteger credited) {
        previousWireless = wireless;
        wireless = credited;
        previous = latest;
        previousEu = eu;
        previousCwu = cwu;
        latest = tick;
        eu = generated;
        cwu = calculated;
        // Only the renderer uses a bounded light intensity.
        peakEu = Math.max(peakEu, credited.signum() == 0 ? generated
                : credited.bitLength() > 63 ? Long.MAX_VALUE : credited.longValueExact());
        peakCwu = Math.max(peakCwu, calculated);
    }

    void synthesizing(int progress, int duration) {
        if (duration > 0) synthesis = Math.max(synthesis, .25f + .75f * Math.clamp((float) progress / duration, 0f, 1f));
    }

    StellarLoad drain(long sent) {
        var result = StellarLoad.production(peakEu, peakCwu, synthesis, sent);
        peakEu = peakCwu = 0;
        synthesis = 0;
        return result;
    }

    void read(CompoundTag view, long now) {
        long tick = now - 1;
        BigInteger credit = tick == latest ? wireless : tick == previous ? previousWireless : BigInteger.ZERO;
        if (tick >= 0 && credit.signum() > 0) view.putString("CurrentWirelessEU", credit.toString());
        else view.remove("CurrentWirelessEU");
        view.putLong("CurrentEU", tick < 0 ? -1 : tick == latest ? eu : tick == previous ? previousEu : 0);
        view.putLong("CurrentCwu", tick < 0 ? -1 : tick == latest ? cwu : tick == previous ? previousCwu : 0);
    }
}
