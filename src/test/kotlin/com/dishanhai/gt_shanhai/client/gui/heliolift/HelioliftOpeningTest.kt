package com.dishanhai.gt_shanhai.client.gui.heliolift

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class HelioliftOpeningTest {
    @Test fun startsOnFirstPaintAndNeverReplaysAfterHandoff() {
        val o = HelioliftOpening(false)
        o.frame(8_200L, false)
        o.painted(9_700L)
        o.frame(9_700L, false)
        assertEquals(0L, o.elapsed)
        o.painted(10_000L)
        o.frame(11_610L, false)
        assertEquals(1910L, o.elapsed)
        assertFalse(o.opaque)
        o.frame(11_550L, false)
        assertEquals(1910L, o.elapsed)
        o.frame(12_200L, false)
        assertFalse(o.active)
        o.frame(0L, false)
        assertFalse(o.active)
        assertFalse(o.click(GLFW_MOUSE_BUTTON_LEFT))
    }

    @Test fun skipCannotActivateHiddenControlsOrLeakRepeats() {
        for (key in listOf(GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE)) {
            val o = HelioliftOpening(false)
            o.frame(100, false)
            assertFalse(o.press(GLFW_KEY_ESCAPE))
            assertTrue(o.press(GLFW_KEY_I))
            assertTrue(o.press(key))
            assertTrue(o.active)
            assertTrue(o.click(GLFW_MOUSE_BUTTON_LEFT))
            o.frame(101, false)
            assertFalse(o.active)
            assertFalse(o.opaque)
            assertTrue(o.press(key))
            assertTrue(o.press(GLFW_KEY_I))
            assertTrue(o.release(key))
            assertFalse(o.press(key))
            o.lostFocus()
            assertFalse(o.press(GLFW_KEY_I))
        }
        val o = HelioliftOpening(false)
        assertTrue(o.click(GLFW_MOUSE_BUTTON_RIGHT))
        o.frame(120, false)
        assertTrue(o.active)
        assertTrue(o.click(GLFW_MOUSE_BUTTON_LEFT))
        assertTrue(o.active)
        o.frame(121, false)
        assertFalse(o.active)
        assertFalse(o.opaque)
    }

    @Test fun reducedMotionBypassesEvenAMidFlightOpening() {
        assertFalse(HelioliftOpening(true).active)
        val o = HelioliftOpening(false)
        o.frame(10, false)
        o.frame(1050, true)
        assertFalse(o.active)
        o.frame(1060, false)
        assertFalse(o.active)
    }

    @Test fun bothEntrancesDockToTheActualHeaderAtEveryScale() {
        for ((w, h) in listOf(320 to 174, 480 to 270, 640 to 360, 960 to 540, 1280 to 720)) {
            val d = HelioliftDesk(w, h)
            for (anchored in listOf(false, true)) {
                var cover = 1f
                for (t in 0L..HelioliftOpening.DURATION step 10L) {
                    val f = HelioliftOpening.Frame(d, anchored, t)
                    assertTrue(f.cover in 0f..cover)
                    assertTrue(f.x - f.size / 2 >= 0 && f.y - f.size / 2 >= 0)
                    assertTrue(f.x + f.size / 2 <= w && f.y + f.size / 2 <= h)
                    assertTrue(f.detailY + d.u(14) < f.skipY)
                    cover = f.cover
                }
                assertEquals(0f, cover)
                val f = HelioliftOpening.Frame(d, anchored, HelioliftOpening.DURATION)
                assertEquals(d.emblemX.toFloat(), f.x - f.size / 2, .001f)
                assertEquals(d.emblemY(anchored).toFloat(), f.y - f.size / 2, .001f)
                assertEquals(d.emblemSize.toFloat(), f.size, .001f)
            }
        }
    }
}
