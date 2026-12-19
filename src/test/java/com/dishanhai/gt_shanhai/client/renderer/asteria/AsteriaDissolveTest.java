package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaDissolveTest {
    @Test void cachedPixelsTrackTheSameCurveAtIrregularFrameRates() {
        var fade = new AsteriaFirmament.Dissolve();
        for (int step : new int[]{1, 16, 42, 71, 112}) {
            fade.begin(1000);
            double visible = 0;
            for (int ms = 0; ms < 350; ms += step) {
                float alpha = fade.sample(1000 + ms);
                assertTrue(alpha >= 0 && alpha <= 1);
                visible += (1 - visible) * alpha;
                double t = ms / 350.;
                assertEquals(t * t * (3 - 2 * t), visible, 1e-5);
            }
            assertTrue(fade.due(1350));
            assertEquals(1f, fade.sample(1350));
            assertFalse(fade.partial());
        }
    }

    @Test void aNewTargetStartsAtTheLastCompositeAndReducedMotionSnaps() {
        var fade = new AsteriaFirmament.Dissolve();
        fade.begin(10);
        assertFalse(fade.due(51));
        assertTrue(fade.due(52));
        assertEquals(.5f, fade.sample(185));
        fade.begin(190);
        assertEquals(0f, fade.sample(190));
        assertEquals(.5f, fade.sample(365));
        fade.finish();
        assertEquals(1f, fade.sample(370));
        assertFalse(fade.due(4000));
        fade.begin(4001);
        assertEquals(1f, fade.sample(5));
    }
}
