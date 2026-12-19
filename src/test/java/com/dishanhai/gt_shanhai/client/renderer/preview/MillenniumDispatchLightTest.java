package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumDispatchLightTest {
    @Test
    void producingWithoutAnActualWithdrawalNeverLightsTheTransmitter() {
        var producing = StellarLoad.production(Long.MAX_VALUE, Long.MAX_VALUE, 1f, 0);
        for (var load : new StellarLoad[]{StellarLoad.NONE, producing}) {
            assertEquals(0f, MillenniumRenderer.dispatchPhase(load, 9.5, false));
            assertEquals(0f, load.transferLight(9.5, false));
        }
    }

    @Test
    void bothClampsPeakWithTheReceiverEvenAfterLongWorldUptime() {
        var star = StellarLoad.production(0, Long.MAX_VALUE, 0f, Long.MAX_VALUE);
        var mine = StellarLoad.mining(Long.MAX_VALUE, Long.MAX_VALUE, 0);
        double start = (1L << 34) * StellarLoad.PULSE_TICKS;
        assertEquals(0f, MillenniumRenderer.dispatchPhase(star, start, false));
        assertEquals(1f, star.transferLight(start, false), 1e-6f);
        for (int step = 0; step < StellarLoad.PULSE_TICKS * 4; ++step) {
            double tick = start + step * .25;
            assertEquals(step * .25 / StellarLoad.PULSE_TICKS, MillenniumRenderer.dispatchPhase(star, tick, false), 1e-6);
            assertEquals(mine.transferLight(tick, false), star.transferLight(tick, false));
            assertEquals(0f, MillenniumRenderer.dispatchPhase(star, tick, true));
            assertEquals(star.transferLight(start, true), star.transferLight(tick, true));
        }
    }
}
