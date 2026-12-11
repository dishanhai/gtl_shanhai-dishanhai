package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosTransitionCoordinatorTest {
    @Test fun routeCommitsOnlyAtZeroAndMostRecentWins() {
        val t=ChaosTransitionCoordinator()
        val delivered=mutableListOf<String>()
        t.request("B","A",0,false,false,208) { delivered += "B" }
        assertEquals(1f,t.frame(0))
        assertTrue(t.frame(60) in 0f..1f)
        t.request("C","A",60,false,false,208) { delivered += "C" }
        assertTrue(delivered.isEmpty())
        assertEquals(0f,t.frame(112))
        assertEquals(listOf("C"),delivered)
        assertTrue(t.frame(220) in 0f..1f)
        assertEquals(1f,t.frame(320))
        assertTrue(t.settled(320))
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
