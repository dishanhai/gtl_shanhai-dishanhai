package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea;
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
        assertEquals(new ChaosShiftOpening.Layers(.5f,.5f,.5f,.5f), quick.layers(ChaosShiftOpening.QUICK / 2));
        assertEquals(319L, quick.elapsed(1219,false));
        assertNull(quick.elapsed(1220,false));
        assertTrue(new ChaosShiftOpening(connection,"end:1").getCeremonial());
        assertTrue(new ChaosShiftOpening(connection,"end:2").getCeremonial());
        assertTrue(new ChaosShiftOpening(new Object(),"end:2").getCeremonial());
    }

    @Test void skipRetainsCurrentFrameAndImmediatelyReleasesLogicalOwnership() {
        var opening=new ChaosShiftOpening(new Object(),"dim:host");
        opening.elapsed(1000,false);
        // The input may be delivered while the render queue is stalled.
        assertEquals(1821L, opening.elapsed(2821,false));
        var before=opening.layers(1821);
        assertTrue(opening.skip(2999,false));assertFalse(opening.getShowing());
        var first=opening.tail(2999);assertTrue(first.getFull());assertEquals(1821,first.getSample());
        assertEquals(before,opening.layers(first.getSample(),true,first.getProgress()));
        assertFalse(opening.skip(3000,false));var midway=opening.tail(3089);
        assertEquals(.5f,midway.getProgress(),.0001f);
        assertNull(opening.tail(3179));assertNull(opening.elapsed(3179,false));
        var a=ChaosShiftOpening.Companion.anchor(new WorkbenchArea(8,12,160,48));
        assertEquals(14,a.getX());assertEquals(26,a.getY());assertEquals(20,a.getSide());
        assertEquals(45,a.getTextX());assertEquals(14,a.getTextY());assertEquals(119,a.getRoom());assertEquals(13,a.getTextSlot());
    }

    @Test void reducedMotionStopsImmediatelyAndExplicitReplayHasAFiniteLifetime() {
        var intro = new ChaosShiftOpening(new Object(),"overworld:1");
        assertNull(intro.elapsed(990,true));
        intro.replay(1100);
        assertEquals(100L,intro.elapsed(1200,false));
        assertTrue(intro.getCeremonial());
        assertFalse(intro.docked(4839));
        assertTrue(intro.docked(4840));
        assertEquals(0f,intro.layers(4360).getIdentity());
        assertEquals(5600L,ChaosShiftOpening.DURATION);
        var sequence = intro.layers(4990);
        assertEquals(1f, sequence.getIdentity());
        assertTrue(sequence.getNavigation() > sequence.getContent());
        assertTrue(sequence.getContent() > sequence.getCommands());
        assertTrue(intro.layers(5300).getCommands() > 0 && intro.layers(5300).getCommands() < 1);
        assertEquals(new ChaosShiftOpening.Layers(1f,1f,1f,1f), intro.layers(ChaosShiftOpening.DURATION));
        assertNull(intro.elapsed(1100+ChaosShiftOpening.DURATION,false));
        assertFalse(intro.getShowing());
    }

    @Test void groupDoesNotDisappearAndBothLegendsReachTheSameNativeAnchors() {
        var intro = new ChaosShiftOpening(new Object(),"shared-header");
        for (int[] gui : new int[][] {{320,240}, {480,270}, {720,450}, {960,540}, {1280,540}}) {
            int w=gui[0], h=gui[1];
            var header=ChaosShellLayout.INSTANCE.solve(w,h,false,false,104,false).getHeader();
            var anchor=ChaosShiftOpening.Companion.anchor(header);
            var p=intro.pose(w,h,anchor,0,0,52,48);
            for (long t=1; t<=4840; ++t) {
                var n=intro.pose(w,h,anchor,t,0,52,48);
                assertTrue(n.getCrest()>=.14f && n.getCrest()<=1f);
                if (t>=550) assertEquals(1f,n.getGroup());
                assertTrue(n.getX()>=0 && n.getY()>=0);
                assertTrue(Math.abs(n.getX()-p.getX())<1 && Math.abs(n.getY()-p.getY())<1);
                assertTrue(Math.abs(n.getTextX()-p.getTextX())<1 && Math.abs(n.getTextY()-p.getTextY())<1);
                if (n.getTitle()>.035f) {
                    // The lockup must move beside the crest before moving up through its height.
                    assertTrue(n.getTextX()>=n.getX()+n.getSide() || n.getTextY()>=n.getY()+n.getSide());
                    assertTrue(n.getGroupY()>=n.getTextY()+n.getTitleEm()-.01f);
                }
                p=n;
            }
            assertEquals(anchor.getX(),p.getX(),.0001f);
            assertEquals(anchor.getY(),p.getY(),.0001f);
            assertEquals(anchor.getSide(),p.getSide(),.0001f);
            assertEquals(anchor.getTextX(),p.getTextX(),.0001f);
            assertEquals(anchor.getTextY(),p.getTextY(),.0001f);
            assertEquals(anchor.getTextX(),p.getGroupX(),.0001f);
            assertEquals(header.getY()+16,p.getGroupY(),.0001f);
            assertEquals(anchor.getTextSlot(),p.getTitleEm(),.0001f);
            assertEquals(8f,p.getGroupEm());
            assertEquals(p,intro.pose(w,h,anchor,636,1f,52,48));
        }
    }

    @Test void skippingAtAnyBeatResolvesBothLinesBeforeTheVerticalLift() {
        var intro = new ChaosShiftOpening(new Object(), "interrupt");
        for (int[] gui : new int[][] {{320,240}, {480,270}, {720,450}, {1280,540}}) {
            int w=gui[0], h=gui[1];
            var anchor=ChaosShiftOpening.Companion.anchor(ChaosShellLayout.INSTANCE.solve(w,h,false,false,104,false).getHeader());
            var dock=intro.pose(w,h,anchor,4840,0,52,48);
            for (int t=0; t<4840; t+=41) {
                for (int tick=0; tick<=180; ++tick) {
                    float p=tick/180f;
                    var n=intro.pose(w,h,anchor,t,p*p*(3-2*p),52,48);
                    if (n.getTitle()>.035f) {
                        assertTrue(n.getGroupY()>=n.getTextY()+n.getTitleEm()-.01f);
                        assertTrue(n.getTextX()>=n.getX()+n.getSide() || n.getTextY()>=n.getY()+n.getSide());
                    }
                    if (n.getGroup()>.035f)
                        assertTrue(n.getGroupX()>=n.getX()+n.getSide() || n.getGroupY()>=n.getY()+n.getSide());
                    if (tick==180) assertEquals(dock,n);
                }
            }
        }
    }

    @Test void realMeshPublicationNeverPopsOrDelaysTheUi() {
        var intro=new ChaosShiftOpening(new Object(),"late-publication");
        assertEquals(0L,intro.elapsed(100,false));
        assertEquals(0f,intro.meshInk(5699,false,false,5599L,0));
        assertNull(intro.elapsed(5700,false));
        assertEquals(0f,intro.meshInk(5710,true,false,null,0));
        assertEquals(.5f,intro.meshInk(5880,true,false,null,0),.0001f);
        assertEquals(1f,intro.meshInk(6050,true,false,null,0));
        assertEquals(1f,new ChaosShiftOpening(new Object(),"reduce").meshInk(100,false,true,null,0));
        float last=0;
        for (long t=0;t<5600;t++) {
            float now=intro.exposure(t,0);
            assertTrue(now>=last && now<=1f);
            assertEquals(1f,intro.exposure(t,1),.0001f);
            last=now;
        }
        assertEquals(1f,last);
    }

    @Test void quickReturnEndsOnTimeEvenWhenFirstUploadIsLate() {
        var connection = new Object();
        var first = new ChaosShiftOpening(connection,"host");
        first.elapsed(0,false);
        first.elapsed(160,false);
        assertTrue(first.dismiss());
        var revisit=new ChaosShiftOpening(connection,"host");
        assertFalse(revisit.getCeremonial());
        assertEquals(0L,revisit.elapsed(0,false));
        assertEquals(0f,revisit.meshInk(0,false,false,null,0));
        assertNull(revisit.elapsed(320,false));
        assertFalse(revisit.getShowing());
        assertEquals(0f,revisit.meshInk(800,false,false,null,0));
        assertEquals(0f,revisit.meshInk(817,true,false,null,0));
        assertEquals(.5f,revisit.meshInk(897,true,false,null,0),.0001f);
        assertEquals(1f,revisit.meshInk(977,true,false,null,0));
        assertNull(revisit.tail(977));
    }

    @Test void quickReturnNeverDimsAWarmMeshOrDelaysReducedMotion() {
        var connection = new Object();
        new ChaosShiftOpening(connection,"host");
        var warm=new ChaosShiftOpening(connection,"host");
        assertFalse(warm.getCeremonial());
        assertEquals(0L,warm.elapsed(0,false));
        assertEquals(1f,warm.meshInk(0,true,false,null,0));
        assertEquals(1f,warm.meshInk(78,true,false,null,0));
        assertEquals(319L,warm.elapsed(319,false));
        assertNull(warm.elapsed(320,false));
        var reduced=new ChaosShiftOpening(connection,"host");
        assertEquals(0f,reduced.meshInk(0,false,false,null,0));
        assertNull(reduced.elapsed(1,true));
        assertEquals(1f,reduced.meshInk(1,true,true,null,0));
        assertEquals(1f,reduced.meshInk(2,true,false,null,0));
    }

    @Test void silhouetteMovesOnlyThePlacedFrameAndKeepsItsPickingInverse() {
        var intro=new ChaosShiftOpening(new Object(),"no-camera-sweep");
        for(int[] gui:new int[][]{{320,240},{720,450}}) {
            var layout=ChaosShellLayout.INSTANCE.solve(gui[0],gui[1],false,false,104,false);
            var view=ChaosShellLayout.INSTANCE.overview(layout.getWorkspace()).getScene();
            var frame=new ChaosArchiveChoreography().present(layout.getWorkspace(),view,0,false,365);
            float last=gui[0];
            for(long t=0;t<=5600;t+=10) {
                var stage=intro.silhouette(frame,gui[0],t,0);
                assertSame(frame.getRaster(),stage.getRaster());
                assertTrue(stage.screenX(.5f)<=last+.0001f);
                last=stage.screenX(.5f);
                assertEquals(.26,stage.u(stage.screenX(.26f)),.00001);
                assertEquals(.59,stage.v(stage.screenY(.59f)),.00001);
                assertTrue(stage.contains(last,stage.screenY(.5f)));
                assertSame(frame,intro.silhouette(frame,gui[0],t,1f));
            }
            assertSame(frame,intro.silhouette(frame,gui[0],4860,0));
        }
    }

    @Test void replayAndReduceMotionCancelAnOutstandingSkipTail() {
        var opening=new ChaosShiftOpening(new Object(),"hot-replay");
        opening.elapsed(100,false);
        assertTrue(opening.skip(120,false));
        assertNotNull(opening.tail(121));
        opening.replay(122);
        assertNull(opening.tail(122));
        assertEquals(0L,opening.elapsed(122,false));
        assertTrue(opening.skip(130,false));
        assertNull(opening.elapsed(140,true));
        assertNull(opening.tail(140));
        assertFalse(opening.skip(160,false));
    }
}
