package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumLayoutTest {
    @Test
    fun stockChecksPreserveUnknownAndRealZeroWithoutAssumingTheBatchHasNotPaid() {
        assertNull(millenniumNextDeficit(-1, 0))
        assertNull(millenniumNextDeficit(0, -1))
        assertEquals(0L, millenniumNextDeficit(0, 0))
        assertEquals(0L, millenniumNextDeficit(2, 4))
        assertEquals(3L, millenniumNextDeficit(5, 2))
        assertEquals(Long.MAX_VALUE, millenniumNextDeficit(Long.MAX_VALUE, 0))
    }

    @Test
    fun allPagesFitAtBothDensityBreaksAndTheSmallestWindow() {
        for (width in listOf(320, 321, 329, 330, 347, 348, 419, 420, 425, 426, 427, 469, 470, 479, 480, 524, 525, 539, 540, 559, 560, 600, 640, 720, 900, 960, 1080, 1440))
            for (height in listOf(240, 270, 279, 280, 290, 295, 339, 340, 450, 480, 530, 531, 562, 563, 600, 674, 675, 900)) {
                val view = WorkbenchArea(0, 0, width, height)
                val frame = MillenniumLayout(width, height)
                val controls = frame.tabs + frame.back
                val toast = WorkbenchArea(width - 160, 0, 160, 160)
                val surfaces = controls + frame.header + frame.pageTitle + frame.state + frame.action + frame.report + frame.details + frame.sky
                assertTrue(view.contains(frame.bar) && view.contains(frame.observationDock))
                assertFalse(frame.bar.overlaps(toast) || frame.observationDock.overlaps(toast))
                assertTrue(frame.header.width >= 60 && frame.state.width >= 136)
                assertTrue(frame.bar.contains(frame.header) && frame.bar.contains(frame.state))
                assertTrue(frame.bar.contains(frame.pageTitle) && frame.pageTitle.width >= 54)
                assertEquals(8, frame.tabs.size)
                assertTrue(frame.tabs.all { frame.navigation.contains(it) && it.width >= 34 })
                assertEquals(if (frame.twoColumn) 4 else 8, frame.tabs.map { it.y }.distinct().size)
                assertTrue(frame.navigation.bottom <= frame.observationDock.y)
                assertTrue(frame.returnOrigin.y >= frame.navigation.bottom && frame.returnOrigin.height >= 20)
                assertTrue(frame.returnOrigin.bottom <= frame.observationDock.y)
                assertFalse(frame.returnOrigin.overlaps(frame.details) || frame.returnOrigin.overlaps(toast))
                for (target in controls + frame.report + frame.action + frame.sky)
                    assertTrue(target.width >= 24 && target.height >= 20 && !target.overlaps(toast))
                for (cell in listOf(frame.sky, frame.report, frame.action, frame.back))
                    assertTrue(frame.dock.contains(cell) && cell.y == frame.back.y && cell.height == frame.back.height)
                assertTrue(frame.sky.width >= 78 && frame.report.width >= 80 && frame.action.width >= 80)
                assertTrue(frame.observationDock.contains(frame.tools) && frame.observationDock.contains(frame.dock))
                assertFalse(frame.tools.overlaps(frame.sky) || frame.tools.overlaps(frame.back))
                assertTrue(frame.tools.width >= if (frame.compact) 260 else 352)
                assertTrue(frame.workspace.height >= 156 && view.contains(frame.workspace))
                assertTrue(frame.table.width >= 230 && frame.workspace.contains(frame.table))
                assertTrue(frame.workspace.contains(frame.drawer))
                if (frame.sideBySide) assertFalse(frame.drawer.overlaps(frame.table))
                assertFalse(frame.workspace.overlaps(frame.bar) || frame.workspace.overlaps(frame.dock))
                assertFalse(frame.workspace.overlaps(frame.navigation))
                assertFalse(millenniumReportArea(frame.workspace).overlaps(frame.navigation))
                assertTrue(frame.content.width >= 250 && frame.content.height >= 156)
                assertSame(frame.panel, frame.content)
                assertTrue(view.contains(frame.content))
                assertTrue(frame.details.height >= if (frame.compact) 82 else 101)
                assertTrue(frame.details.width >= 86)
                assertFalse(frame.details.overlaps(toast))
                if (frame.detailsOnRight) {
                    assertTrue(frame.details.width >= 142 && frame.details.height >= 140)
                    assertEquals(frame.workspace.right, frame.details.right)
                }
                assertFalse(frame.details.overlaps(frame.observationDock) || frame.details.overlaps(frame.bar))
                assertFalse(frame.details.overlaps(frame.navigation))
                val cx = frame.content.x + frame.content.width * .5
                val cy = frame.content.y + frame.content.height * .5
                assertFalse(frame.details.contains(cx, cy) || frame.modelBlocked(cx, cy))
                for ((i, rect) in surfaces.withIndex()) {
                    assertTrue(view.contains(rect))
                    assertTrue(surfaces.drop(i + 1).none(rect::overlaps))
                }
                for ((i, rect) in controls.withIndex()) {
                    assertFalse(rect.overlaps(WorkbenchArea(width - 160, 0, 160, 160)))
                    assertEquals(i, frame.hit(rect.x.toDouble(), rect.y.toDouble()))
                    assertEquals(i, frame.hit(rect.right - 0.01, rect.bottom - 0.01))
                    assertEquals(-1, frame.hit(rect.right.toDouble(), rect.y.toDouble()))
                    assertEquals(-1, frame.hit(rect.x.toDouble(), rect.bottom.toDouble()))
                }
            }
    }

    @Test
    fun modelDoesNotPayTwiceForItsDockOrForOpeningTheInspector() {
        val narrow = MillenniumLayout(320, 240)
        assertEquals(WorkbenchArea(48, 24, 266, 174), narrow.content)
        assertEquals(WorkbenchArea(84, 40, 230, 168), narrow.workspace)
        assertEquals(WorkbenchArea(74, 40, 86, 132), narrow.details)
        assertFalse(narrow.sideBySide)
        assertTrue(narrow.tools.bottom < narrow.sky.y)
        assertEquals(WorkbenchArea(258, 214, 54, 22), narrow.back)
        val short = MillenniumLayout(480, 270)
        assertEquals(WorkbenchArea(48, 24, 426, 204), short.content)
        assertFalse(short.sideBySide)
        assertEquals(390, short.table.width)
        val wide = MillenniumLayout(640, 480)
        assertEquals(WorkbenchArea(164, 34, 464, 402), wide.content)
        assertEquals(WorkbenchArea(164, 34, 544, 372), MillenniumLayout(720, 450).content)
        assertTrue(wide.sideBySide && wide.tabs.all { it.width >= 46 })
        assertSame(wide.dock, wide.observationDock)
        assertTrue(wide.detailsOnRight)
        assertTrue(wide.details.x > wide.content.x + wide.content.width / 2 && wide.details.bottom < wide.sky.y)
        assertEquals(534, MillenniumLayout(600, 600).content.height)
        assertFalse(MillenniumLayout(640, 530).compact)
        assertTrue(MillenniumLayout(640, 531).compact)
    }

    @Test
    fun leftInspectorLeavesAHaloAroundTheDefaultCoreOnSquareWindows() {
        val square = MillenniumLayout(420, 420)
        assertFalse(square.detailsOnRight)
        assertEquals(WorkbenchArea(48, 24, 366, 354), square.content)
        // Default projection radius is ~13.2 GU; leave at least one whole guide pixel.
        assertTrue(square.details.right <= 231 - 15)
    }

    @Test
    fun drawingAndRailUseTheSameTargetsAndNoReleaseAfterResize() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val frame = MillenniumLayout(w, h)
            val opened = mutableListOf<Int>()
            val input = MillenniumInput(opened::add)
            for (from in frame.tabs.indices) for (i in frame.tabs.indices) {
                if (from == i) continue
                input.sync(from)
                val target = frame.tabs[i]
                val index = frame.hit(target.x + target.width / 2.0, target.y + target.height / 2.0)
                assertTrue(input.press(index))
                assertTrue(input.drag(frame.hit(w / 2.0, h / 2.0)))
                assertTrue(input.release(-1))
                assertTrue(input.press(index))
                assertTrue(input.release(index))
                assertEquals(i, opened.last())
            }
            assertEquals(56, opened.size)
            val back = frame.hit(frame.back.x + 1.0, frame.back.y + 1.0)
            assertTrue(input.press(back) && input.release(back))
            assertEquals(8, opened.last())
            input.sync(1)
            assertTrue(input.press(0))
            input.cancel()
            assertFalse(input.release(0))
            assertTrue(input.key(GLFW_KEY_TAB, 0))
            assertEquals(1, input.focused)
            assertTrue(input.key(GLFW_KEY_DOWN, 0))
            assertTrue(input.key(GLFW_KEY_ENTER, 0))
            assertEquals(58, opened.size)
            assertEquals(2, opened.last())
        }
    }
}
