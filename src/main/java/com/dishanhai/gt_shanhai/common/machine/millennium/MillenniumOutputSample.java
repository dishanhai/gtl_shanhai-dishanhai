package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import net.minecraft.nbt.CompoundTag;
import java.math.BigInteger;

/** Only completed server ticks may be reported, whether the menu or the machine ticks first. */
final class MillenniumOutputSample {
    // An observation may follow the current tick's write. Keep that slot in addition to the completed window.
    private static final int WINDOW = 20;
    private final long[] ticks = new long[WINDOW + 1], eu = new long[WINDOW + 1], cwu = new long[WINDOW + 1];
    private final BigInteger[] wireless = new BigInteger[WINDOW + 1];
    private long first = -1;
    private long peakEu, peakCwu;
    private float synthesis;

    void begin(long tick) {
        java.util.Arrays.fill(ticks, -1);
        first = tick;
    }

    void record(long tick, long generated, long calculated) {
        record(tick, generated, calculated, BigInteger.ZERO);
    }

    void record(long tick, long generated, long calculated, BigInteger credited) {
        if (first < 0 || tick < first) begin(tick);
        int slot = Math.floorMod(tick, ticks.length);
        ticks[slot] = tick;
        eu[slot] = generated;
        cwu[slot] = calculated;
        wireless[slot] = credited;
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
        int slot = Math.floorMod(tick, ticks.length);
        boolean recorded = first >= 0 && tick >= first && ticks[slot] == tick;
        if (recorded && wireless[slot].signum() > 0) view.putString("CurrentWirelessEU", wireless[slot].toString());
        else view.remove("CurrentWirelessEU");
        view.putLong("CurrentEU", tick < 0 ? -1 : recorded ? eu[slot] : 0);
        view.putLong("CurrentCwu", tick < 0 ? -1 : recorded ? cwu[slot] : 0);
    }

    /** Count actual production only. Idle ticks contribute zero. Never extrapolate from the current recipe. */
    void readWindow(CompoundTag view, long now) {
        if (first < 0 || now <= first) return;
        int length = (int) Math.min(WINDOW, now - first);
        BigInteger energy = BigInteger.ZERO, computation = BigInteger.ZERO;
        for (long tick = now - length; tick < now; tick++) {
            int slot = Math.floorMod(tick, ticks.length);
            if (ticks[slot] != tick) continue;
            energy = energy.add(wireless[slot].signum() > 0 ? wireless[slot] : BigInteger.valueOf(eu[slot]));
            computation = computation.add(BigInteger.valueOf(cwu[slot]));
        }
        view.putInt("WindowTicks", length);
        view.putString("WindowEU", energy.toString());
        view.putString("WindowCwu", computation.toString());
    }
}
