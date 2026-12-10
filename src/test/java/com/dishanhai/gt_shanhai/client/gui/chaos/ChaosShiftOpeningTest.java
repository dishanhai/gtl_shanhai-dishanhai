package com.dishanhai.gt_shanhai.client.gui.chaos;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChaosShiftOpeningTest {
    @Test void runsOncePerConnectionAndSkipDoesNotFireTwice() {
        var connection = new Object();
        var one = new ChaosShiftOpening(connection);
        assertTrue(one.getShowing());
        assertEquals(0L, one.elapsed(70,false));
        assertEquals(420L, one.elapsed(490,false));
        assertTrue(one.dismiss());
        assertFalse(one.dismiss());
        assertNull(one.elapsed(800,false));
        assertFalse(new ChaosShiftOpening(connection).getShowing());
        assertTrue(new ChaosShiftOpening(new Object()).getShowing());
    }

    @Test void reducedMotionOrFaultStopsImmediatelyAndExplicitReplayHasAFiniteLifetime() {
        var intro = new ChaosShiftOpening(new Object());
        assertNull(intro.elapsed(990,true));
        intro.replay(1100);
        assertEquals(100L,intro.elapsed(1200,false));
        assertNull(intro.elapsed(1100+ChaosShiftOpening.DURATION,false));
        assertFalse(intro.getShowing());
    }
}
