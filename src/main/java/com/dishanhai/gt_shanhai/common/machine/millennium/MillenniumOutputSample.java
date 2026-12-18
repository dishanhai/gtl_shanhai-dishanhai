package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;

/** Only completed server ticks may be reported, whether the menu or the machine ticks first. */
final class MillenniumOutputSample {
    private long latest = -1, previous = -1, eu, cwu, previousEu, previousCwu;

    void record(long tick, long generated, long calculated) {
        previous = latest;
        previousEu = eu;
        previousCwu = cwu;
        latest = tick;
        eu = generated;
        cwu = calculated;
    }

    void read(CompoundTag view, long now) {
        long tick = now - 1;
        view.putLong("CurrentEU", tick < 0 ? -1 : tick == latest ? eu : tick == previous ? previousEu : 0);
        view.putLong("CurrentCwu", tick < 0 ? -1 : tick == latest ? cwu : tick == previous ? previousCwu : 0);
    }
}
