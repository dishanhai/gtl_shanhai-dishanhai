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
        var quick = new ChaosShiftOpening(connection);
        assertEquals(0L, quick.elapsed(900,false));
        assertEquals(.5f, quick.chrome(ChaosShiftOpening.QUICK / 2), .0001f);
        assertEquals(319L, quick.elapsed(1219,false));
        assertNull(quick.elapsed(1220,false));
        assertTrue(new ChaosShiftOpening(new Object()).getShowing());
    }

    @Test void reducedMotionStopsImmediatelyAndExplicitReplayHasAFiniteLifetime() {
        var intro = new ChaosShiftOpening(new Object());
        assertNull(intro.elapsed(990,true));
        intro.replay(1100);
        assertEquals(100L,intro.elapsed(1200,false));
        assertTrue(intro.getCeremonial());
        assertFalse(intro.docked(5239));
        assertTrue(intro.docked(5240));
        assertEquals(0f,intro.chrome(4980));
        var sequence = intro.layers(5300);
        assertEquals(1f, sequence.getIdentity());
        assertTrue(sequence.getNavigation() > sequence.getContent());
        assertTrue(sequence.getContent() > sequence.getCommands());
        assertTrue(intro.chrome(5300) > 0 && intro.chrome(5300) < 1);
        assertEquals(1f,intro.chrome(ChaosShiftOpening.DURATION));
        assertNull(intro.elapsed(1100+ChaosShiftOpening.DURATION,false));
        assertFalse(intro.getShowing());
    }
}
