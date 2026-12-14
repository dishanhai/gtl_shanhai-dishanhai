package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumMotionTest {
    private val layouts = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)
        .map { (width, height) -> MillenniumLayout(width, height) }
    private fun ms(t: Int) = (1000L + t) * 1_000_000L

    @Test
    fun drawerReversesFromBothDirectionsWithoutStaleOcclusion() {
        val drawer = MillenniumMotion.Panel()
        // Smoothstep reaches 25%, 50%, 75% at these fractions of the full travel time.
        for (percent in listOf(0.32635, 0.5, 0.67365)) {
            drawer.reset()
            assertEquals(0f, drawer.frame(true, false, ms(0)))
            val at = (260 * percent).toInt()
            val opened = drawer.frame(true, false, ms(at))
            assertTrue(opened > 0f && opened < 1f)
            assertEquals(opened, drawer.frame(false, false, ms(at)))
            assertTrue(drawer.frame(false, false, ms(at + 60)) in 0f..<opened)
            assertEquals(0f, drawer.frame(false, false, ms(at + 240)))
            assertFalse(drawer.moving)

            assertEquals(1f, drawer.frame(true, true, ms(500)))
            assertEquals(1f, drawer.frame(false, false, ms(501)))
            val back = 501 + (240 * percent).toInt()
            val closed = drawer.frame(false, false, ms(back))
            assertTrue(closed > 0f && closed < 1f)
            assertEquals(closed, drawer.frame(true, false, ms(back)))
            assertTrue(drawer.frame(true, false, ms(back + 60)) > closed)
            assertEquals(1f, drawer.frame(true, false, ms(back + 260)))
            assertFalse(drawer.moving)
        }
    }

    @Test
    fun reversalAfterStalledFrameUsesTheDisplayedPoseNotAnUnseenEndpoint() {
        val panel = MillenniumMotion.Panel()
        panel.frame(true, false, ms(0))
        val shown = panel.frame(true, false, ms(130))
        assertEquals(shown, panel.frame(false, false, ms(600)))
        val fading = panel.frame(false, false, ms(640))
        assertTrue(fading > 0f && fading < shown)
        assertEquals(fading, panel.frame(true, false, ms(910)))
        assertEquals(1f, panel.frame(true, false, ms(1200)))
        panel.reset()
        panel.frame(true, false, ms(1201))
        assertEquals(0f, panel.frame(false, false, ms(1202)))
        assertFalse(panel.moving)
    }

    @Test
    fun renderingAndInputShareOnlyTheVisibleStrip() {
        for (frame in layouts) {
            val drawer = MillenniumMotion.Panel()
            val area = frame.observationDetails
            val right = frame.detailsOnRight
            assertNull(drawer.visible(area, right))
            drawer.frame(true, false, ms(0))
            assertEquals(0.5f, drawer.frame(true, false, ms(130)), 0.001f)
            val clip = requireNotNull(drawer.visible(area, right))
            assertTrue(area.contains(clip))
            assertEquals((area.width + 1) / 2, clip.width)
            if (right) assertEquals(area.right, clip.right) else assertEquals(area.x, clip.x)
            assertEquals(area.height, clip.height)
            assertEquals(1f, drawer.frame(true, true, ms(131)))
            assertSame(area, drawer.visible(area, right))
            assertEquals(0f, drawer.frame(false, true, ms(132)))
            assertNull(drawer.visible(area, right))
            assertFalse(drawer.moving)
        }
    }

    @Test
    fun movingLensCannotDisplaceHotSpotsAndNeverCrossesTheRailOnResize() {
        val motion = MillenniumMotion()
        for (frame in layouts.reversed()) {
            motion.frame(frame, 7, -1, false, ms(0))
            assertTrue(frame.navigation.contains(motion.lens))
            motion.frame(frame, 7, -1, false, ms(220))
            assertEquals(frame.tabs[7], motion.lens)
            motion.frame(frame, 0, -1, false, ms(221))
            motion.frame(frame, 0, -1, false, ms(331))
            val interrupted = motion.lens
            assertNotEquals(frame.tabs[7], interrupted)
            assertNotEquals(frame.tabs[0], interrupted)
            motion.frame(frame, 2, -1, false, ms(331))
            assertEquals(interrupted, motion.lens)
            frame.tabs.forEachIndexed { i, hit ->
                assertEquals(i, frame.hit(hit.x + 0.5, hit.y + 0.5))
            }
            motion.frame(frame, 2, -1, false, ms(551))
            assertSame(frame.tabs[2], motion.lens)
            assertFalse(motion.moving)
        }
    }

    @Test
    fun reflowMapsTheLastPoseAndKeepsTheRemainingTravelTime() {
        val motion = MillenniumMotion()
        val grid = WorkbenchArea(500, 70, 160, 40)
        val smaller = WorkbenchArea(72, 40, 80, 20)
        val a = grid.copy(width = 40)
        val b = a.copy(x = 620)
        val target = smaller.copy(x = 132, width = 20)
        motion.frame(a, false, ms(0))
        motion.frame(b, false, ms(1))
        assertEquals(a.copy(x = 560), motion.frame(b, false, ms(111)))
        motion.rebase(grid, smaller)
        val half = target.copy(x = 102)
        assertEquals(half, motion.lens)
        assertEquals(half, motion.frame(target, false, ms(111)))
        assertTrue(motion.moving)
        assertEquals(target, motion.frame(target, false, ms(221)))
        assertFalse(motion.moving)
        motion.rebase(smaller, grid)
        assertEquals(b, motion.lens)
        assertFalse(motion.moving)
    }

    @Test
    fun reducedMotionInterruptsPressAndTaskTravelAndResetOwnsNoState() {
        val frame = layouts.first()
        val motion = MillenniumMotion()
        motion.frame(frame, 0, 2, false, ms(0))
        motion.frame(frame, 1, 2, false, ms(80))
        assertEquals(1f, motion.pressure)
        motion.frame(frame, 1, -1, false, ms(81))
        motion.frame(frame, 1, -1, false, ms(161))
        assertEquals(2, motion.pressIndex)
        assertEquals(0.5f, motion.pressure, 0.001f)
        motion.frame(frame, 7, 3, true, ms(162))
        assertSame(frame.tabs[7], motion.lens)
        assertEquals(-1, motion.pressIndex)
        assertEquals(0f, motion.pressure)
        assertFalse(motion.moving)
        val tab = WorkbenchArea(0, 0, 52, 21)
        motion.frame(tab, false, ms(163))
        assertTrue(motion.moving)
        motion.reset()
        assertFalse(motion.ready || motion.moving)
        assertSame(tab, motion.frame(tab, false, ms(164)))
        assertSame(tab, motion.frame(tab, false, ms(9000)))
        assertFalse(motion.moving)
    }
}
