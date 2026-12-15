package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumInputTest {
    @Test
    fun returningFromAnOverlayRestoresFocusButNeverTheOldHandler() {
        val opened = mutableListOf<Int>()
        val input = MillenniumInput(opened::add)
        input.sync(3)
        input.key(GLFW_KEY_TAB, 0)
        input.key(GLFW_KEY_DOWN, 0)
        val bookmark = input.focused
        input.cancel()
        input.restore(-1)
        assertEquals(-1, input.focused)
        input.restore(bookmark)
        assertEquals(4, input.focused)
        assertTrue(opened.isEmpty())
        input.key(GLFW_KEY_ENTER, 0)
        assertEquals(listOf(4), opened)

        val dock = MillenniumDock()
        val label = Component.literal("Inspect")
        val box = MillenniumLayout(320, 240).action
        dock.bind(box, MillenniumDockAction("hydrogen", label, { fail<Unit>("outdated intent") }))
        dock.step(false)
        val id = dock.focusId
        dock.restore(id)
        dock.activate()
        dock.bind(box, MillenniumDockAction("helium", label, { fail<Unit>("wrong material") }))
        dock.finish()
        assertFalse(dock.focused)
        dock.restore(id)
        dock.bind(MillenniumLayout(640, 480).action, MillenniumDockAction("hydrogen", label, { opened.add(3) }))
        dock.finish()
        dock.activate()
        assertEquals(listOf(4, 3), opened)
    }

    @Test
    fun liftedControlsKeepOnlyTheLivePressAndCanRestoreTemporarilyClippedFocus() {
        val initial = MillenniumLayout(640, 480).overviewOpen
        val dock = MillenniumDock()
        val calls = mutableListOf<Int>()
        val label = Component.literal("live")
        fun draw(offset: Int) {
            dock.begin()
            dock.bind(initial.moved(0, offset), MillenniumDockAction("observe", label, { calls.add(offset) }))
            dock.finish()
        }
        val x = initial.x + 4.0
        val y = initial.y + 6.0
        draw(0)
        assertTrue(dock.press(x, y))
        draw(3)
        assertTrue(dock.down(initial.moved(0, 3)))
        dock.release(x, y)
        assertEquals(listOf(3), calls)
        draw(0)
        assertTrue(dock.press(x, y))
        draw(8)
        draw(0)
        dock.release(x, y)
        assertEquals(listOf(3), calls)
        dock.step(false)
        dock.begin()
        dock.finish(keepFocus = true)
        dock.activate()
        assertEquals(listOf(3), calls)
        draw(-2)
        assertTrue(dock.focused(initial.moved(0, -2)))
        dock.activate()
        assertEquals(listOf(3, -2), calls)
    }

    @Test
    fun pointerActivationRemembersOnlyTheSourceIdentityUntilRelease() {
        val dock = MillenniumDock()
        val a = MillenniumLayout(320, 240)
        val saved = mutableListOf<Pair<Int, String?>>()
        val label = Component.literal("GT")
        val report = MillenniumDockAction("report", label, { saved.add(dock.bookmark(-1)) })
        fun bind() {
            dock.begin()
            dock.bind(a.action, MillenniumDockAction("locate", label, { fail<Unit>("stale locator") }))
            dock.bind(a.report, report)
            dock.finish()
        }
        val x = a.report.x + 1.0
        val y = a.report.y + 1.0
        bind()
        dock.step(false)
        assertTrue(dock.press(x, y))
        assertFalse(dock.focused)
        bind()
        dock.release(x, y)
        assertEquals(-1 to "locate", saved.single())
        assertEquals(3 to null, dock.bookmark(3))
        bind()
        assertTrue(dock.press(x, y, 2))
        dock.release(x, y)
        assertEquals(2 to null, saved.last())
        for (abort in listOf<() -> Unit>(
            { dock.drag(-1.0, -1.0) }, { dock.cancel() }, { dock.begin(); dock.finish() }
        )) {
            bind()
            dock.press(x, y, 4)
            abort()
            bind()
            dock.release(x, y)
            assertEquals(2, saved.size)
            assertEquals(7 to null, dock.bookmark(7))
        }
    }

    @Test
    fun settingsFitBeforeToastsAndCancelDraggedOrResizedPresses() {
        val input = MillenniumInput { fail<Unit>("Settings must not switch machine pages") }
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val layout = MillenniumLayout(w, h, WorkbenchArea(w - 160, 0, 160, 160))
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
    fun theDockUsesCurrentSnapshotAndCancelsIfTheIntentMovesOrIsRevoked() {
        val dock = MillenniumDock()
        val a = MillenniumLayout(320, 240)
        val title = Component.literal("control")
        val reason = Component.literal("waiting")
        val calls = mutableListOf<String>()
        val old = MillenniumDockAction("enable:1", title, { calls.add("old") })
        val live = MillenniumDockAction("enable:1", title, { calls.add("live") })
        val other = MillenniumDockAction("enable:0", title, { calls.add("other") })
        val denied = MillenniumDockAction("enable:1", title, null, reason)
        fun bind(target: MillenniumDockAction, at: WorkbenchArea = a.action) {
            dock.begin()
            dock.bind(at, target)
            dock.finish()
        }
        val x = a.action.x + .5
        val y = a.action.y + .5
        fun hold() {
            bind(old)
            assertTrue(dock.press(x, y) && dock.down(a.action))
        }
        hold()
        bind(live)
        dock.release(x, y)
        dock.release(x, y)
        assertEquals(listOf("live"), calls)
        for (abort in listOf<() -> Unit>(
            { bind(denied) }, { bind(other) }, { bind(live, a.secondary) },
            { dock.drag(x - 1, y) }, { dock.cancel() }, { dock.begin(); dock.finish() }
        )) {
            hold()
            abort()
            bind(live)
            dock.release(x, y)
            assertEquals(listOf("live"), calls)
        }
        bind(denied)
        assertTrue(dock.press(x, y))
        assertFalse(dock.down(a.action))
        bind(live)
        dock.release(x, y)
        bind(denied)
        assertSame(reason, dock.step(false))
        assertTrue(dock.focused(a.action))
        dock.activate()
        assertEquals(listOf("live"), calls)
        bind(other)
        assertFalse(dock.focused)
        assertSame(title, dock.step(true))
        dock.activate()
        dock.activate()
        assertEquals(listOf("live", "other"), calls)
    }

    @Test
    fun aWheelChangeInvalidatesLastFrameBeforeTheNextKey() {
        val dock = MillenniumDock()
        val box = MillenniumLayout(320, 240).action
        val action = MillenniumDockAction("enable", Component.literal("toggle"), { fail<Unit>("stale row") })
        dock.bind(box, action)
        dock.step(false)
        assertTrue(dock.focused(box))
        dock.begin()
        dock.activate()
        dock.finish()
        assertFalse(dock.focused)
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
