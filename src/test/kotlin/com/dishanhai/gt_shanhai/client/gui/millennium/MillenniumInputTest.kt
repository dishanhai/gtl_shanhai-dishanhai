package com.dishanhai.gt_shanhai.client.gui.millennium

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumInputTest {
    @Test
    fun settingsFitBeforeToastsAndCancelDraggedOrResizedPresses() {
        val input = MillenniumInput { fail<Unit>("Settings must not switch machine pages") }
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val layout = MillenniumLayout(w, h)
            val box = layout.appearance
            assertTrue(box.right <= w - 160)
            assertTrue(box.y >= layout.bar.bottom && box.bottom <= layout.observationDock.y)
            input.toggleOptions()
            for (i in 0..3) {
                val row = box.optionAt(i)
                assertTrue(box.contains(row))
                val x = row.x + 1.0
                val y = row.y + 1.0
                input.pressOption(box, x, y)
                assertEquals(i, input.optionPressed)
                input.dragOption(box, box.right + 1.0, y)
                input.releaseOption(box, x, y)
                assertNull(input.optionPressed)
                assertTrue(input.optionsOpen)
                input.pressOption(box, x, y)
                input.cancel(keepOptions = true)
                input.releaseOption(box, x, y)
                assertTrue(input.optionsOpen)
                assertEquals(i, input.option)
            }
            input.pressOption(box, w - 1.0, h - 1.0)
            input.releaseOption(box, w - 1.0, h - 1.0)
            assertFalse(input.optionsOpen)
            assertFalse(input.captured)
        }
    }

    @Test
    fun localPreferencesAreIndependentAndNeverSendAnAction() {
        val input = MillenniumInput { fail<Unit>("Presentation is not a GT command") }
        val tier = MillenniumGlass.quality
        val still = MillenniumGlass.reduceMotion
        val opaque = MillenniumGlass.reduceTransparency
        input.toggleOptions()
        assertTrue(input.optionKey(GLFW_KEY_RIGHT, 0))
        assertNotEquals(tier, MillenniumGlass.quality)
        assertTrue(input.optionKey(GLFW_KEY_LEFT, 0))
        assertEquals(tier, MillenniumGlass.quality)
        assertTrue(input.optionKey(GLFW_KEY_TAB, 0))
        assertTrue(input.optionKey(GLFW_KEY_SPACE, 0))
        assertEquals(!opaque, MillenniumGlass.reduceTransparency)
        assertEquals(still, MillenniumGlass.reduceMotion)
        assertTrue(input.optionKey(GLFW_KEY_DOWN, 0))
        assertTrue(input.optionKey(GLFW_KEY_KP_ENTER, 0))
        assertEquals(!still, MillenniumGlass.reduceMotion)
        assertTrue(input.optionKey(GLFW_KEY_ENTER, 0))
        assertTrue(input.optionKey(GLFW_KEY_TAB, GLFW_MOD_SHIFT))
        assertTrue(input.optionKey(GLFW_KEY_ENTER, 0))
        assertEquals(still, MillenniumGlass.reduceMotion)
        assertEquals(opaque, MillenniumGlass.reduceTransparency)
        assertTrue(input.optionKey(GLFW_KEY_END, 0))
        assertTrue(input.optionKey(GLFW_KEY_ENTER, 0))
        assertFalse(input.optionsOpen)
    }

    @Test
    fun tabAndArrowsMoveFocusWithoutSendingAnAction() {
        val opened = mutableListOf<Int>()
        val input = MillenniumInput(opened::add)
        assertEquals(-1, input.focused)
        assertFalse(input.key(GLFW_KEY_ENTER, 0))
        assertTrue(input.key(GLFW_KEY_TAB, 0))
        assertEquals(0, input.focused)
        assertTrue(input.key(GLFW_KEY_TAB, GLFW_MOD_SHIFT))
        assertEquals(8, input.focused)
        assertTrue(input.key(GLFW_KEY_DOWN, 0))
        assertEquals(0, input.focused)
        assertTrue(input.key(GLFW_KEY_UP, 0))
        assertEquals(8, input.focused)
        assertTrue(input.key(GLFW_KEY_HOME, 0))
        assertEquals(0, input.focused)
        assertTrue(input.key(GLFW_KEY_END, 0))
        assertEquals(8, input.focused)
        assertTrue(opened.isEmpty())
        assertTrue(input.key(GLFW_KEY_KP_ENTER, 0))
        assertEquals(listOf(8), opened)
        assertFalse(input.key(GLFW_KEY_ESCAPE, 0))
    }

    @Test
    fun externalNavigationAndReentryStartAtTheActualPage() {
        val opened = mutableListOf<Int>()
        val input = MillenniumInput(opened::add)
        input.sync(2)
        assertTrue(input.key(GLFW_KEY_TAB, GLFW_MOD_SHIFT))
        assertEquals(1, input.focused)
        assertTrue(input.key(GLFW_KEY_SPACE, 0))
        assertTrue(input.key(GLFW_KEY_ENTER, 0))
        assertEquals(listOf(1), opened)
        input.cancel()
        assertFalse(input.key(GLFW_KEY_SPACE, 0))
        assertTrue(input.key(GLFW_KEY_TAB, 0))
        assertEquals(1, input.focused)
        assertTrue(input.key(GLFW_KEY_TAB, 0))
        assertEquals(2, input.focused)
        assertTrue(input.key(GLFW_KEY_ENTER, 0))
        assertEquals(listOf(1, 2), opened)
        assertTrue(input.key(GLFW_KEY_1, 0))
        assertTrue(input.key(GLFW_KEY_2, 0))
        assertTrue(input.key(GLFW_KEY_3, 0))
        assertEquals(listOf(1, 2, 0, 7, 5), opened)
        val reopened = MillenniumInput(opened::add)
        assertTrue(reopened.key(GLFW_KEY_TAB, 0))
        assertEquals(0, reopened.focused)
    }

    @Test
    fun otherKeysAndInvalidHitsAreLeftToThePage() {
        val input = MillenniumInput { fail<Unit>() }
        for (key in intArrayOf(GLFW_KEY_ESCAPE, GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_I,
            GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN, GLFW_KEY_R, GLFW_KEY_4, GLFW_KEY_F6, GLFW_KEY_E)) {
            assertFalse(input.key(key, 0))
        }
        for (mod in intArrayOf(GLFW_MOD_SHIFT, GLFW_MOD_CONTROL, GLFW_MOD_ALT, GLFW_MOD_SUPER)) {
            assertFalse(input.key(GLFW_KEY_2, mod))
        }
        for (index in intArrayOf(-1, 9, Int.MAX_VALUE)) {
            assertFalse(input.press(index))
            assertFalse(input.release(index))
            assertFalse(input.drag(index))
        }
        assertEquals(-1, input.focused)
        assertEquals(-1, input.pressed)
    }

    @Test
    fun onlyReleaseOnTheSameTargetCanChangePage() {
        for (start in 0..8) for (over in -1..8) for (end in -1..8) {
            val opened = mutableListOf<Int>()
            val input = MillenniumInput(opened::add)
            assertTrue(input.press(start))
            assertEquals(start, input.pressed)
            assertTrue(input.drag(over))
            assertTrue(input.drag(start))
            assertEquals(if (start == over) start else -1, input.pressed)
            assertTrue(input.captured)
            assertTrue(opened.isEmpty())
            assertTrue(input.release(end))
            assertFalse(input.captured)
            assertEquals(-1, input.pressed)
            assertFalse(input.release(end))
            assertEquals(if (start == over && over == end && start != 0) listOf(start) else emptyList(), opened)
        }
    }

    @Test
    fun pointerEscapeLossAndPageChangeDiscardThePendingClick() {
        val input = MillenniumInput { fail<Unit>() }
        assertTrue(input.press(3))
        assertFalse(input.key(GLFW_KEY_SPACE, 0))
        assertTrue(input.key(GLFW_KEY_ESCAPE, 0))
        assertFalse(input.key(GLFW_KEY_ESCAPE, 0))
        assertFalse(input.release(3))
        assertTrue(input.press(2))
        input.cancel()
        assertFalse(input.release(2))
        assertTrue(input.press(2))
        input.sync(1)
        assertFalse(input.release(2))
        assertFalse(input.captured)
        assertEquals(-1, input.focused)
        assertEquals(-1, input.pressed)
    }
}
