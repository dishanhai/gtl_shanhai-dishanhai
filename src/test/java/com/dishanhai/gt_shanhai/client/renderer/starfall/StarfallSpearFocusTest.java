package com.dishanhai.gt_shanhai.client.renderer.starfall;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearOptics.frame;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearFocusTest {
    private static final double TURN = 2 * Math.PI;
    private static final double BIG_TICKS = 20 * 499.0 / 24;
    private static final double SMALL_TICKS = BIG_TICKS / 3;

    private static StarfallSpearFocus at(double ticks) {
        long whole = (long) Math.floor(ticks);
        return StarfallSpearFocus.sample(whole, (float) (ticks - whole), false);
    }

    @Test
    void portsStartAtTheirConstructionAnchorsAndMoveTowardsTheStar() {
        assertEquals(new StarfallSpearFocus(0, 0, 0, 0), at(0));
        // The four legs of a two-revolution clip last 124, 125, 125, 125 source frames.
        for (int i : new int[]{0, 31, 62, 124, 249, 374, 499}) {
            double fraction = switch (i) {
                case 31 -> .15625;
                case 62 -> .5;
                case 124, 374 -> 1;
                default -> 0;
            };
            var big = at(i * 20.0 / 12);
            var small = at(i * 20.0 / 36);
            assertEquals(-.347064 * fraction, big.bigOffset(), 1e-6);
            assertEquals(-.173532 * fraction, small.smallOffset(), 1e-6);
        }
    }

    @Test
    void bothHousingsSpinForwardsThroughTheOldClockWrapAndAllReversals() {
        double big = 0, small = 0;
        var previous = at(4700);
        for (int i = 1; i <= 2495 * 4; i++) {
            var current = at(4700 + i * .25);
            double da = Math.IEEEremainder(current.bigAngle() - (double) previous.bigAngle(), TURN);
            double db = Math.IEEEremainder(current.smallAngle() - (double) previous.smallAngle(), TURN);
            assertEquals(.25 * TURN / BIG_TICKS, da, 1.1e-6);
            assertEquals(.25 * TURN / SMALL_TICKS, db, 1.1e-6);
            assertTrue(current.bigOffset() <= 0 && current.bigOffset() >= -.347065);
            assertTrue(current.smallOffset() <= 0 && current.smallOffset() >= -.173533);
            assertTrue(Math.abs(current.bigOffset() - previous.bigOffset()) < .00064);
            assertTrue(Math.abs(current.smallOffset() - previous.smallOffset()) < .00095);
            big += da;
            small += db;
            previous = current;
        }
        assertEquals(6, big / TURN, 1e-6);
        assertEquals(18, small / TURN, 1e-6);
        assertEquals(at(4700), previous);
    }

    @Test
    void partialTicksSurviveLongWorldTimesAndPulseStateChanges() {
        for (long tick : new long[]{-1, 0, 2494, 4800, 4_000_000_000L, Long.MAX_VALUE - 1}) {
            var focus = at(Math.floorMod(tick, 2495) + .375);
            assertEquals(focus, frame(tick, .375f, -1, false).focus());
            assertEquals(focus, frame(tick, .375f, tick - 31, false, 5, 550, 1, null).focus());
            assertNotEquals(focus, frame(tick, .75f, -1, false).focus());
            assertEquals(at(0), frame(tick, .375f, tick - 31, true, 6, 1000, 4, null).focus());
        }
    }
}
