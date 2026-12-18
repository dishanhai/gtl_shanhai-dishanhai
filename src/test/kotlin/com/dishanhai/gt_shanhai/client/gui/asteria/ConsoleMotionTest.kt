package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConsoleMotionTest {
    @Test fun reversingPagesResumesTheLastPaintedOffsetAndStopsWhenMotionIsDisabled() {
        val motion = ConsolePageMotion()
        assertEquals(0,motion.frame(Page.HOME,0,false))
        val start = motion.frame(Page.PARALLEL,20,false)
        val forward = motion.frame(Page.PARALLEL,95,false)
        assertTrue(forward in 1 until start)
        // A stall before the new page is painted must not introduce an unseen endpoint.
        assertEquals(forward,motion.frame(Page.VIEW,610,false))
        assertEquals(forward,motion.frame(Page.IO,610,false))
        assertEquals(0,motion.frame(Page.IO,810,false))
        assertTrue(motion.frame(Page.HOME,830,false) < 0)
        assertEquals(0,motion.frame(Page.HOME,840,true))
        assertEquals(0,motion.frame(Page.HOME,850,false))
        assertEquals(0,motion.frame(Page.MINING,860,true))
        assertEquals(0,motion.frame(Page.MINING,870,false))
    }

    @Test fun telemetryHighlightsOnlyObservedChangesAndNeverReplaysOnReconnect() {
        val change = ReadingChange<Long>()
        assertEquals(0f,change.frame(null,0,false))
        assertEquals(0f,change.frame(0,10,false))
        assertEquals(1f,change.frame(1,20,false))
        val decay = change.frame(1,245,false)
        assertTrue(decay > 0f && decay < 1f)
        assertEquals(0f,change.frame(1,470,false))
        assertEquals(1f,change.frame(Long.MAX_VALUE,480,false))
        assertEquals(0f,change.frame(null,490,false))
        assertEquals(0f,change.frame(2,500,false))
        assertEquals(0f,change.frame(3,510,true))
        assertEquals(0f,change.frame(3,520,false))
    }

    @Test fun travellingPageNeverClipsTheHeaderOrTheReplayTimeline() {
        for ((w,h) in listOf(320 to 240,640 to 400,720 to 504,854 to 480,480 to 800)) {
            val route = ConsolePageMotion()
            route.frame(Page.HOME,0,false)
            for ((i,page) in listOf(Page.VIEW,Page.HOME,Page.PARALLEL,Page.VIEW).withIndex()) {
                for (ms in 0L..200L step 10L) {
                    val offset = route.frame(page,i*250L+ms,false)
                    val l = ConsoleLayout(w,h,false,true,offset,observation=page==Page.VIEW)
                    assertTrue(l.main.y > 54)
                    assertTrue(l.main.bottom < if (page==Page.VIEW) l.timeline.y else l.dock.y)
                    assertFalse(l.main.overlaps(l.navigation))
                }
            }
        }
    }

    @Test fun entranceBuildsOpposedRingsAndLandsInTheHeaderAfterResize() {
        for ((w,h) in listOf(320 to 240,640 to 400,854 to 480,1280 to 800)) {
            val layout = ConsoleLayout(w,h,false,true)
            val early = OpeningFrame(layout,900)
            assertTrue(early.main>0 && early.tilt==0f && early.reading==0f)
            val reading = OpeningFrame(layout,1800)
            assertEquals(1f,reading.tilt)
            assertEquals(1f,reading.reading)
            assertTrue(reading.groupX+reading.side < reading.x)
            assertTrue(reading.titleY + 65 < layout.h-37)
            assertEquals(1f,OpeningFrame(layout,OpeningFrame.REVEAL.toLong()).cover)
            val handoff = OpeningFrame(layout,2550)
            val home = OpeningFrame(layout,2710)
            assertTrue(handoff.size > home.size && handoff.size < reading.size)
            assertEquals(layout.emblem.x.toFloat(),home.x-home.size/2,.001f)
            assertEquals(layout.emblem.y.toFloat(),home.y-home.size/2,.001f)
            assertEquals(1f,OpeningFrame(layout,2799).icon)
            assertEquals(0f,OpeningFrame(layout,2800).icon)
        }
    }

    @Test fun introSkipHoldsUntilTheNextPaintAndReducedMotionBypassesIt() {
        val intro = MillenniumMotion.Entrance()
        intro.frame(3000,false)
        intro.frame(3280,false)
        intro.pause()
        intro.frame(8200,false)
        assertEquals(280L,intro.elapsed)
        intro.requestSkip()
        assertTrue(intro.active)
        intro.frame(8220,false)
        assertFalse(intro.active)
        assertFalse(MillenniumMotion.Entrance().apply { frame(1000,true) }.active)
    }

    @Test fun observationHasItsOwnCameraAndFullWidthScrubber() {
        val c = ConsoleCamera()
        c.advance(0,true,true)
        val home = c.shown
        c.focus(0,observation=true)
        c.advance(180,false,true)
        assertTrue(c.shown.yaw in -64f..17f)
        c.advance(180,false,true)
        assertNotEquals(home,c.shown)
        c.preset(2)
        c.advance(400,false,true)
        assertEquals(89f,c.shown.pitch)
        assertFalse(c.spin)
        for ((w,h) in listOf(320 to 240,640 to 400,640 to 360,1280 to 720)) {
            val overview = ConsoleLayout(w,h,false,true)
            val view = ConsoleLayout(w,h,false,true,observation=true)
            assertTrue(view.scene.width>overview.scene.width && view.scene.height>overview.scene.height)
            assertTrue(view.timeline.contains(view.seek))
            assertFalse(view.timeline.overlaps(view.gesture))
            for (i in 0..4) {
                val b = view.observationPart(i)
                assertTrue(view.main.contains(b))
                assertFalse(view.gesture.overlaps(b))
                assertTrue(b.right < view.main.right-128)
            }
        }
    }

    @Test fun idleOrbitStopsOnManualControlOrReducedMotion() {
        val c = ConsoleCamera()
        c.advance(360,false,true)
        val initial = c.shown
        c.advance(100,false,true)
        assertTrue(c.shown.yaw > initial.yaw)
        val orbit = c.shown
        c.advance(100,true,true)
        c.advance(100,false,false)
        assertEquals(orbit,c.shown)
        c.grab()
        c.drag(41.0,-900.0)
        assertEquals(-89f,c.shown.pitch)
        c.release(false)
        val manual = c.shown
        assertFalse(c.spin)
        c.advance(500,false,true)
        assertEquals(manual,c.shown)
    }

    @Test fun interruptionStartsAtTheLastPaintedPoseAndCancelRestoresIt() {
        val c = ConsoleCamera()
        c.focus(2)
        c.advance(140,false,true)
        val pose = c.shown
        c.grab()
        c.drag(-260.0,10.0)
        assertNotEquals(pose,c.shown)
        c.advance(900,false,true)
        c.release(true)
        assertEquals(pose,c.shown)
        c.focus(4)
        c.advance(0,false,true)
        assertEquals(pose,c.shown)
        c.advance(400,false,true)
        assertEquals(21f,c.shown.yaw,.001f)
        c.zoom(8f)
        c.advance(55,false,true)
        assertTrue(c.shown.zoom in 1.01f..1.99f)
        c.zoom(-5f)
        c.advance(0,true,true)
        assertEquals(.6f,c.shown.zoom)
    }

    @Test fun doubleClickNeedsTwoNearbyReleases() {
        val m = ModelClicks()
        assertFalse(m.doubleClick(0,100.0,60.0))
        assertFalse(m.doubleClick(311,100.0,60.0))
        assertFalse(m.doubleClick(400,121.0,60.0))
        assertTrue(m.doubleClick(500,122.0,60.0))
        assertFalse(m.doubleClick(520,122.0,60.0))
        m.reset()
        assertFalse(m.doubleClick(600,122.0,60.0))
    }

    @Test fun animatedPanelAndSeekUseThePaintedCoordinates() {
        for (w in listOf(320,640,1280)) for (i in 0..10) {
            val l = ConsoleLayout(w,400,false,true,0,i/10f)
            assertFalse(l.main.overlaps(l.side))
            assertTrue(l.side.contains(l.seek))
            assertEquals(.5,l.fraction(l.seek.x+l.seek.width*.5))
            assertEquals(0.0,l.fraction(-100.0))
            assertEquals(1.0,l.fraction(l.w+300.0))
            assertFalse(l.gesture.overlaps(l.part(4)))
            assertTrue(l.main.contains(l.part(4)))
        }
    }
}
