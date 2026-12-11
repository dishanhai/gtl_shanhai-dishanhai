package com.dishanhai.gt_shanhai.client.gui.chaos;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChaosShiftOpeningTest {
    @Test void runsOncePerConnectionAndSkipDoesNotFireTwice() {
        var connection = new Object();
        var one = new ChaosShiftOpening(connection,"overworld:1");
        assertTrue(one.getShowing());
        assertEquals(0L, one.elapsed(70,false));
        assertEquals(420L, one.elapsed(490,false));
        assertTrue(one.dismiss());
        assertFalse(one.dismiss());
        assertNull(one.elapsed(800,false));
        var quick = new ChaosShiftOpening(connection,"overworld:1");
        assertEquals(0L, quick.elapsed(900,false));
        assertEquals(.5f, quick.chrome(ChaosShiftOpening.QUICK / 2), .0001f);
        assertEquals(319L, quick.elapsed(1219,false));
        assertNull(quick.elapsed(1220,false));
        assertTrue(new ChaosShiftOpening(connection,"end:1").getCeremonial());
        assertTrue(new ChaosShiftOpening(connection,"end:2").getCeremonial());
        assertTrue(new ChaosShiftOpening(new Object(),"end:2").getCeremonial());
    }

    @Test void skipRetainsCurrentFrameAndImmediatelyReleasesLogicalOwnership() {
        var opening=new ChaosShiftOpening(new Object(),"dim:host");
        opening.elapsed(1000,false);
        var before=opening.layers(1999);
        assertTrue(opening.skip(2999,false));assertFalse(opening.getShowing());
        var first=opening.tail(2999);assertTrue(first.getFull());assertEquals(1999,first.getSample());
        assertEquals(before,opening.layers(first.getSample(),true,first.getProgress()));
        assertFalse(opening.skip(3000,false));var midway=opening.tail(3089);
        assertEquals(.5f,midway.getProgress(),.0001f);
        assertNull(opening.tail(3179));assertNull(opening.elapsed(3179,false));
        var a=ChaosShiftOpening.Companion.anchor(new com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea(8,12,160,48));
        assertEquals(14,a.getX());assertEquals(26,a.getY());assertEquals(20,a.getSide());
        assertEquals(45,a.getTextX());assertEquals(14,a.getTextY());assertEquals(119,a.getRoom());assertEquals(13,a.getTextSlot());
    }

    @Test void reducedMotionStopsImmediatelyAndExplicitReplayHasAFiniteLifetime() {
        var intro = new ChaosShiftOpening(new Object(),"overworld:1");
        assertNull(intro.elapsed(990,true));
        intro.replay(1100);
        assertEquals(100L,intro.elapsed(1200,false));
        assertTrue(intro.getCeremonial());
        assertFalse(intro.docked(5119));
        assertTrue(intro.docked(5120));
        assertEquals(0f,intro.chrome(4880));
        assertEquals(5600L,ChaosShiftOpening.DURATION);
        var sequence = intro.layers(5280);
        assertEquals(1f, sequence.getIdentity());
        assertTrue(sequence.getNavigation() > sequence.getContent());
        assertTrue(sequence.getContent() > sequence.getCommands());
        assertTrue(intro.chrome(5300) > 0 && intro.chrome(5300) < 1);
        assertEquals(1f,intro.chrome(ChaosShiftOpening.DURATION));
        assertNull(intro.elapsed(1100+ChaosShiftOpening.DURATION,false));
        assertFalse(intro.getShowing());
    }
}
