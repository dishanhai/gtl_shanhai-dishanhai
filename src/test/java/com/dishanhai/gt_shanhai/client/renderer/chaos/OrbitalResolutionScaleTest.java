package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrbitalResolutionScaleTest {
    @Test
    void aBriefStallAndTheDeadBandLeaveTheScaleUnchanged() {
        SampleClock clock = new SampleClock();
        assertEquals(1, clock.frames(30, 31), 1e-9);
        assertEquals(1, clock.frames(180, 15), 1e-9);
    }

    @Test
    void sustainedLoadReducesScaleOneStepAtATimeThenRecoversMoreSlowly() {
        SampleClock clock = new SampleClock();
        assertEquals(.9375, clock.frames(90, 31), 1e-9);
        assertEquals(.875, clock.frames(80, 31), 1e-9);
        assertEquals(.6, clock.frames(500, 31), 1e-9);
        assertEquals(.6, clock.frames(135, 8), 1e-9);
        assertEquals(.6625, clock.frames(70, 8), 1e-9);
        assertEquals(1, clock.frames(1200, 8), 1e-9);
    }

    @Test
    void aPauseOrInterruptedFrameCannotCountAsPressure() {
        SampleClock clock = new SampleClock();
        assertEquals(1, clock.frames(55, 31), 1e-9);
        clock.now += 4_000_000_000L;
        assertEquals(1, clock.frames(40, 31), 1e-9);
        assertEquals(1, clock.scale.pause(.6, 1), 1e-9);
        assertEquals(1, clock.frames(50, 31), 1e-9);
        assertEquals(.9375, clock.frames(35, 31), 1e-9);
        assertEquals(.9375, clock.scale.pause(.6, 1), 1e-9);
    }

    @Test
    void fixedAndChangedBoundsApplyToBothAxesWithoutEmptyTargets() {
        SampleClock clock = new SampleClock();
        assertEquals(.65, clock.scale.pause(.65, .65), 1e-9);
        assertEquals(936, OrbitalResolutionScale.pixels(1440, .65));
        assertEquals(585, OrbitalResolutionScale.pixels(900, .65));
        assertEquals(578, OrbitalResolutionScale.pixels(889, .65));
        assertEquals(1, OrbitalResolutionScale.pixels(1, .5));
        assertEquals(.8, clock.scale.pause(.8, .95), 1e-9);
        clock.scale.reset();
        assertEquals(.95, clock.scale.pause(.8, .95), 1e-9);
    }

    private static final class SampleClock {
        final OrbitalResolutionScale scale = new OrbitalResolutionScale();
        long now = 1_000_000_000L;

        double frames(int count, int workMillis) {
            double current = 0;
            for (int frame = 0; frame < count; frame++) {
                now += 20_000_000L;
                current = scale.update(now, workMillis * 1_000_000L, 60, .6, 1);
            }
            return current;
        }
    }
}
