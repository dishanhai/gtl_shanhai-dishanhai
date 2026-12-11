package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosTransitionCoordinatorTest {
    @Test fun routeCommitsOnlyAtZeroAndMostRecentWins() {
        val t=ChaosTransitionCoordinator()
        val delivered=mutableListOf<String>()
        t.request("B","A",0,false,false,200) { delivered += "B" }
        assertEquals(1f,t.frame(0))
        assertTrue(t.frame(60) in 0f..1f)
        t.request("C","A",60,false,false,200) { delivered += "C" }
        assertTrue(delivered.isEmpty())
        assertEquals(0f,t.frame(120))
        assertEquals(listOf("C"),delivered)
        assertTrue(t.frame(220) in 0f..1f)
        assertEquals(1f,t.frame(320))
        assertTrue(t.settled(320))
    }

    @Test fun routeDoesNotStretchWhenFramesAreSkippedOrNotificationsArrive() {
        val t=ChaosTransitionCoordinator()
        var applies=0
        t.request("B","A",100,false,false,200){ applies++ }
        t.frame(110); t.frame(110) // independently drawn Toast, same frame time
        assertTrue(t.frame(340) in .50f..1f)
        assertTrue(t.settled(420))
        assertEquals(1,applies)
        t.request("C","B",500,false,true,200){applies++}
        assertEquals(1f,t.frame(670));assertEquals(2,applies)
    }

    @Test fun releasesAreBoundToOneSessionGenerationButtonAndSurface() {
        val input=ChaosInputCapture()
        input.press(0,"scene");input.press(1,"key:tools");input.invalidate()
        assertFalse(input.release(0,"key:submit"));assertFalse(input.release(1,"key:tools"))
        input.press(0,"key:machine");assertFalse(input.release(0,"key:submit"))
        input.press(0,"key:submit");assertTrue(input.release(0,"key:submit"));assertFalse(input.release(0,"key:submit"))
        input.press(1,"scene");input.press(0,"scene");assertTrue(input.owns(1,"scene"))
        assertFalse(input.release(1,"key:menu"));assertTrue(input.release(0,"scene"))
        input.press(0,null);assertFalse(input.release(0,"key:machine"))
    }
    @Test fun faultAlertsIncludeUnformedReportedFaultsButNeverRepeatOnMissingOrStaleData() {
        val edge=ChaosFaultEdge()
        assertTrue(edge.observe("fault",false))
        assertFalse(edge.observe("fault",false));assertFalse(edge.observe("link",false))
        assertFalse(edge.observe("stale",false));assertFalse(edge.observe("fault",true))
        assertFalse(edge.observe("none",true));assertTrue(edge.observe("fault",true))
    }
    @Test fun modalAndToolsRetainPaintButNotInputAcrossReverseAndRemoval() {
        for((up,down) in listOf(180L to 140L,180L to 150L)){
            val p=ChaosTransitionCoordinator.Panel<String>(up,down)
            assertNull(p.frame(null,0,false))
            assertEquals(0f,p.frame("old",10,false)!!.alpha)
            val halfway=p.frame("updated",100,false)!!
            assertEquals(.5f,halfway.alpha,.0001f)
            val closing=p.frame(null,100,false)!!
            assertFalse(closing.interactive);assertEquals("updated",closing.content);assertEquals(halfway.alpha,closing.alpha)
            val reverse=p.frame(null,130,false)!!
            assertEquals(reverse.alpha,p.frame("new",130,false)!!.alpha)
            assertEquals(1f,p.frame("new",310,false)!!.alpha)
            assertFalse(p.frame(null,310,true)!!.interactive);assertNull(p.frame(null,420,true))
            p.frame("saved",500,false);p.clear();assertNull(p.frame(null,501,false))
        }
    }

    @Test fun traceEvidenceIsBoundedOrderedAndDisclosesLoss() {
        val trace=ChaosFrameEvidence(2)
        trace.append("a");trace.append("b");trace.append("c")
        val batch=trace.drain().lines()
        assertEquals("# discardedBeforeDrain=1",batch.first())
        assertEquals("2\tb",batch[2]);assertEquals("3\tc",batch[3])
        assertEquals("# discardedBeforeDrain=0",trace.drain().lineSequence().first())
        trace.append("d");assertEquals("4\td",trace.drain().lines()[2])
    }

    @Test fun drawerCanReverseAtThreePointsWithoutPositionOrVelocityReset() {
        for (time in longArrayOf(65,130,195)) {
            val t=ChaosTransitionCoordinator.Track(0f)
            t.to(1f,0,260)
            val before=t.sample(time)
            t.to(0f,time,220)
            assertEquals(before,t.sample(time))
            assertTrue(t.sample(time+1).value >= before.value)
            assertEquals(0f,t.sample(time+220).value)
        }
    }

    @Test fun observationResizeInterpolatesWithoutFirstFrameJump() {
        val track=ChaosTransitionCoordinator.Viewport()
        val a=WorkbenchArea(38,43,277,163)
        val b=WorkbenchArea(5,5,310,225)
        assertEquals(a,track.frame(a,0,308))
        assertEquals(a,track.frame(b,15,308))
        val moving=track.frame(b,160,308)
        assertTrue(moving.width in (a.width+1) until b.width)
        assertEquals(moving,track.frame(a,160,248))
        assertEquals(a,track.frame(a,408,248))
    }
}
