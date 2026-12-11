package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosTransitionCoordinatorTest {
    @Test fun routeCommitsOnlyAtZeroAndMostRecentWins() {
        val t=ChaosTransitionCoordinator()
        val delivered=mutableListOf<String>()
        t.frame(0)
        t.request("B","A",false,false,200) { delivered += "B" }
        assertEquals(1f,t.frame(0))
        t.frame(30)
        assertTrue(t.frame(60) in 0f..1f)
        t.request("C","A",false,false,200) { delivered += "C" }
        assertTrue(delivered.isEmpty())
        t.frame(90)
        assertEquals(0f,t.frame(120))
        assertEquals(listOf("C"),delivered)
        for(frame in 140L..320L step 20L) t.frame(frame)
        assertEquals(1f,t.frame(320))
        assertTrue(t.settled())
    }

    @Test fun stallsNeverSkipHandoffOrUnseenArrivalFrames() {
        for(stall in listOf(180L,224L)) {
            val t=ChaosTransitionCoordinator()
            var applied=0
            t.frame(0)
            t.request("B","A",false,false,200){ applied++ }
            for(frame in 20L..100L step 20L) t.frame(frame)
            assertEquals(0f,t.frame(100+stall))
            assertEquals(1,applied)
            assertFalse(t.settled())
            val sample=t.frame(120+stall)
            assertTrue(sample in .001f.. .02f)
            assertEquals(sample,t.frame(120+stall)) // duplicate draw at the same timestamp
            val after=t.frame(120+2*stall)
            assertTrue(after in .05f.. .2f)
            assertFalse(t.settled())
            assertEquals(1,applied)
        }
    }

    @Test fun normal60And120HzKeepNominalRouteAndFullscreenDurations() {
        for(fps in listOf(60,120)) for(incoming in listOf(200L,240L,300L)) for(reduced in listOf(false,true)) {
            val t=ChaosTransitionCoordinator()
            var commits=0
            var handoff=-1L
            var time=0L
            t.frame(time)
            t.request("B","A",false,reduced,incoming){ commits++ }
            for(frame in 1..fps) {
                time=(frame*1000L+fps/2)/fps
                val sample=t.frame(time)
                if(commits==1 && handoff<0) { handoff=time; assertEquals(0f,sample) }
                if(t.settled()) break
            }
            val interval=(1000L+fps-1)/fps
            val leave=if(reduced)50L else 120L
            val enter=if(reduced)60L else incoming
            assertEquals(1,commits)
            assertTrue(handoff in leave..leave+interval)
            assertTrue(time in leave+enter-2..leave+enter+2*interval)
        }
    }

    @Test fun stalledFullscreenPreservesViewportAndCanReverseInPlace() {
        val t=ChaosTransitionCoordinator()
        val a=WorkbenchArea(38,43,277,163)
        val b=WorkbenchArea(0,0,320,240)
        var target=a
        fun draw(wall:Long):WorkbenchArea {
            t.frame(wall)
            return t.observation.frame(target,t.displayMillis,300)
        }
        assertEquals(a,draw(0))
        t.request("full","window",false,false,300){target=b}
        for(f in 20L..120L step 20L) draw(f)
        assertEquals(a,draw(120))
        val partial=draw(344)
        assertTrue(partial.height in a.height until a.height+12)
        assertFalse(t.settled())
        t.request("window","full",false,false,240){target=a}
        assertEquals(partial,draw(344))
        for(f in 360L..760L step 16L) draw(f)
        assertEquals(a,draw(760))
        assertTrue(t.settled())

        var delivered=false
        t.request("full","window",false,false,300){delivered=true}
        draw(800)
        t.request("window","window",false,false,240){}
        for(f in 820L..1020L step 20L) draw(f)
        assertFalse(delivered)
        assertEquals(a,draw(1020))
        assertTrue(t.settled())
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
