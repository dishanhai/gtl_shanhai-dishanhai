
package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.gui.chaos.ChaosPreviewMotion.Kind
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure.View
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosPreviewMotionTest {
    private val reset=View(-.53f,.42f,1f,-1,0f,0f,0f,0f,0f,0f)

    @Test fun entryHasVisibleBeginningsAndEndsWithoutLooping() {
        val motion=ChaosPreviewMotion()
        val initial=motion.begin(ChaosPreviewMotion.intro(reset),reset,Kind.INTRO,100L,false)
        assertTrue(initial.zoom()<=.76f)
        assertEquals(Kind.INTRO,motion.running)
        val middle=motion.sample(340L,false)!!
        assertTrue(middle.zoom() in .82f.. .95f)
        assertTrue(middle.yaw() in initial.yaw()..reset.yaw())
        assertEquals(reset,motion.sample(580L,false))
        assertNull(motion.running)
        assertNull(motion.sample(900L,false))
    }

    @Test fun focusActuallyMovesPivotAndRetargetsFromPresentedFrame() {
        val m=ChaosPreviewMotion()
        val focus=View(-.53f,.42f,1.19f,22,0f,0f,0f,-13f,4f,8f)
        val first=m.begin(reset,focus,Kind.FOCUS,0L,false)
        assertEquals(22,first.selected())
        assertEquals(0f,first.cx())
        val last=m.sample(225L,false)!!
        assertEquals(-6.5f,last.cx(),.001f)
        assertEquals(last.cx(),last.gx())
        val interrupt=m.begin(last,reset,Kind.RESET,226L,false)
        assertEquals(last.cx(),interrupt.cx())
        assertEquals(last.zoom(),interrupt.zoom())
        assertEquals(-1,interrupt.selected())
        assertEquals(reset,m.sample(700L,false))
        m.begin(reset,focus,Kind.FOCUS,800L,false)
        m.stop()
        assertNull(m.sample(1250L,false))
    }

    @Test fun reducedMotionSnapsAndNeverStartsBracketOrCameraSweep() {
        val m=ChaosPreviewMotion()
        assertEquals(reset,m.begin(ChaosPreviewMotion.intro(reset),reset,Kind.INTRO,100L,true))
        assertNull(m.running)
        m.begin(ChaosPreviewMotion.intro(reset),reset,Kind.INTRO,200L,false)
        assertEquals(reset,m.sample(220L,true))
        assertNull(m.running)
        assertEquals(0f,ChaosPreviewMotion.pulse(220L,200L,true))
        assertTrue(ChaosPreviewMotion.pulse(220L,200L,false)>.85f)
        assertEquals(0f,ChaosPreviewMotion.pulse(510L,200L,false))
    }

    @Test fun routingAdjustsViewportScaleAndKeepsSavedPoseAndSelection() {
        val m=ChaosPreviewMotion()
        val from=ChaosPreviewMotion.route(reset,294,354)
        assertTrue(from.zoom() in .83f.. .84f)
        val target=View(-.22f,.54f,1.25f,7,8f,9f,10f,8f,9f,10f)
        val first=m.begin(from,target,Kind.ROUTE,20L,false)
        assertEquals(from.zoom(),first.zoom())
        assertEquals(7,first.selected())
        assertEquals(target,m.sample(370L,false))
        assertEquals(reset,ChaosPreviewMotion.route(reset,122,122))
    }
}

