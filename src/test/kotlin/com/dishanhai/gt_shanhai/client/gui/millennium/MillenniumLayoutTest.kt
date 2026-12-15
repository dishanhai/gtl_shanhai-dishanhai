package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumLayoutTest {
    @Test
    fun widerNativeToastsSuppressOnlyCoveredRailTargets() {
        for (w in listOf(320, 480, 640, 720)) for (h in listOf(240, 270, 450, 480)) {
            val base = MillenniumLayout(w, h)
            for (width in listOf(160, 176, 224, 272, w - 24, w)) for (rows in 1..5) {
                val toast = WorkbenchArea(w - width, 0, width, rows * 32)
                val layout = MillenniumLayout(w, h, toast)
                assertEquals(base.content, layout.content)
                assertEquals(!layout.navigation.overlaps(toast), layout.hasRail)
                if (layout.canExpand) assertFalse(layout.expandedRail.overlaps(toast))
                for ((i, tab) in layout.tabs.withIndex()) {
                    assertEquals(if (layout.hasRail) i else -1, layout.hit(tab.x + .5, tab.y + .5))
                }
                assertEquals(8, layout.hit(layout.back.x + .5, layout.back.y + .5))
            }
        }
    }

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
        val widths = listOf(320, 321, 329, 330, 347, 348, 419, 420, 425, 426, 427, 469, 470, 479,
            480, 524, 525, 539, 540, 559, 560, 600, 640, 720, 900, 960, 1080, 1440)
        val heights = listOf(240, 263, 264, 270, 279, 280, 290, 295, 339, 340, 450, 480, 530, 531, 562, 563, 600, 674, 675, 900)
        for (width in widths) for (height in heights) {
            val view = WorkbenchArea(0, 0, width, height)
            val base = MillenniumLayout(width, height)
            for (rows in 0..5) {
                val toast = if (rows > 0) WorkbenchArea(width - 160, 0, 160, rows * 32) else null
                val frame = if (toast == null) base else MillenniumLayout(width, height, toast)
                val why = "$width × $height / $rows"
                fun check(vararg group: WorkbenchArea) {
                    for ((index, b) in group.withIndex()) {
                        assertTrue(b.width > 0 && b.height > 0 && view.contains(b), "$why outside: $b")
                        assertFalse(toast?.overlaps(b) == true, "$why toast: $b")
                        for (next in index + 1 until group.size)
                            assertFalse(b.overlaps(group[next]), "$why intersect: $b and ${group[next]}")
                    }
                }
                assertEquals(base.content, frame.content)
                assertSame(frame.panel, frame.content)
                assertTrue(view.contains(frame.content))
                assertTrue(frame.content.width >= 250 && frame.content.height >= 156)
                check(frame.bar, frame.navigation, frame.dock)
                check(frame.header, frame.pageTitle, frame.state)
                assertTrue(frame.header.width >= 60 && frame.state.width >= 136)
                assertTrue(frame.pageTitle.width >= 50, "$why pageTitle: ${frame.pageTitle}")
                for (b in listOf(frame.header, frame.pageTitle, frame.state)) assertTrue(frame.bar.contains(b))
                assertEquals(8, frame.tabs.size)
                assertEquals(if (frame.twoColumn) 4 else 8, frame.tabs.map { it.y }.distinct().size)
                assertTrue(frame.tabs.all { frame.navigation.contains(it) && it.width >= 22 && it.height >= 20 })
                check(*frame.tabs)
                if (frame.twoColumn) {
                    check(frame.bar, frame.expandedRail, frame.railToggle, frame.dock)
                    assertTrue(frame.expandedTabs.all { frame.expandedRail.contains(it) && it.width >= 72 })
                    for ((i, cell) in frame.expandedTabs.withIndex())
                        assertEquals(i, frame.hit(cell.x + .5, cell.y + .5, true))
                }
                check(frame.bar, frame.appearance, frame.dock)
                val dock = listOf(frame.sky, frame.report, frame.secondary, frame.action, frame.back)
                check(*dock.toTypedArray())
                for (b in dock) {
                    assertTrue(frame.dock.contains(b) && b.height >= 22 && b.width >= 46)
                    assertEquals(frame.back.y, b.y)
                }
                assertTrue(frame.report.width >= 61 && frame.action.width >= 78)
                for ((i, b) in (frame.tabs + frame.back).withIndex()) {
                    assertEquals(i, frame.hit(b.x.toDouble(), b.y.toDouble()))
                    assertEquals(i, frame.hit(b.right - .01, b.bottom - .01))
                    assertEquals(-1, frame.hit(b.right.toDouble(), b.y.toDouble()))
                    assertEquals(-1, frame.hit(b.x.toDouble(), b.bottom.toDouble()))
                }
                if (toast != null) {
                    assertTrue(frame.modelBlocked(toast.x + .5, toast.y + .5))
                    assertEquals(-1, frame.hit(toast.x + .5, toast.y + .5))
                }
                if (frame.deferSheet) {
                    assertNotNull(toast)
                    continue // no invisible command can be armed while a sheet is deferred
                }
                check(frame.workspace, frame.navigation, frame.bar, frame.dock)
                assertTrue(frame.workspace.height >= 146 && frame.table.width >= 230, why)
                assertTrue(frame.workspace.contains(frame.table) && frame.workspace.contains(frame.drawer))
                assertTrue(frame.workspace.contains(millenniumReportArea(frame.workspace)))
                if (frame.sideBySide) assertFalse(frame.drawer.overlaps(frame.table))
                val overview = mutableListOf(frame.overviewOpen, frame.overviewInfo, frame.signature)
                if (frame.showStructure) overview.add(frame.overviewStructure)
                check(*overview.toTypedArray())
                for (b in overview) assertTrue(frame.workspace.contains(b), "$why overview $b")
                check(frame.tools, frame.dock, frame.details, frame.bar, frame.navigation)
                if (frame.twoColumn) check(frame.railToggle, frame.tools, frame.details)
                assertTrue(frame.observationDock.contains(frame.dock))
                assertEquals(!frame.toolsTop, frame.observationDock.contains(frame.tools))
                assertTrue(frame.tools.width >= if (frame.compact) 210 else 288)
                assertTrue(frame.details.width >= 76 && frame.details.height >= 112, "$why details: ${frame.details}")
                if (frame.detailsOnRight) assertTrue(frame.details.width >= 142 && frame.details.right == frame.workspace.right)
                val cx = frame.content.x + frame.content.width * .5
                val cy = frame.content.y + frame.content.height * .5
                val coreAtMaxZoom = minOf(frame.content.width, frame.content.height) * .15
                for (area in listOf(frame.overviewInfo, frame.details)) {
                    assertTrue(area.right <= cx - coreAtMaxZoom || area.x >= cx + coreAtMaxZoom,
                        "$why would cover the enlarged core after returning from inspection: $area")
                }
                assertFalse(frame.details.contains(cx, cy) || frame.overviewInfo.contains(cx, cy), why)
                if (toast?.contains(cx, cy) != true) assertFalse(frame.modelBlocked(cx, cy), why)
            }
        }
    }

    @Test
    fun modelDoesNotPayTwiceForItsDockOrForOpeningTheInspector() {
        val narrow = MillenniumLayout(320, 240)
        assertEquals(WorkbenchArea(48, 24, 266, 174), narrow.content)
        assertEquals(WorkbenchArea(58, 32, 258, 174), narrow.workspace)
        assertEquals(WorkbenchArea(58, 32, 94, 147), narrow.details)
        assertFalse(narrow.sideBySide)
        assertTrue(narrow.tools.bottom < narrow.sky.y)
        assertTrue(narrow.railToggle.bottom < narrow.observationDock.y)
        assertTrue(narrow.twoColumn && narrow.tabs.all { it.width == 22 && it.height == 22 })
        val short = MillenniumLayout(480, 270)
        assertEquals(WorkbenchArea(48, 24, 426, 204), short.content)
        assertFalse(short.sideBySide)
        assertEquals(418, short.table.width)
        val wide = MillenniumLayout(640, 480)
        assertEquals(WorkbenchArea(164, 34, 464, 402), wide.content)
        assertEquals(WorkbenchArea(164, 34, 544, 372), MillenniumLayout(720, 450).content)
        assertTrue(wide.sideBySide && wide.tabs.all { it.width >= 46 })
        assertSame(wide.dock, wide.observationDock)
        assertTrue(wide.toolsTop && wide.detailsOnRight)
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
    @Test
    fun batchBodyAvoidsTheDefaultStarWithMarginWithoutChangingTheLens() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)) {
            val a = MillenniumLayout(w, h)
            val scene = a.content
            val cx = scene.x + scene.width / 2.0
            val cy = scene.y + scene.height / 2.0
            val core = minOf(scene.width, scene.height) * .03725 * 1.35 + 8
            for (docked in listOf(false, true)) {
                if (docked && !a.sideBySide) continue
                val sheet = a.batchSheet(docked)
                assertTrue(sheet.width >= 230 && sheet.height >= 153)
                assertTrue(a.workspace.contains(sheet))
                if (docked) assertFalse(sheet.overlaps(a.drawer))
                val top = sheet.y + 5 + 22 + 3 + (if (docked) 16 else 22) + 2
                assertTrue(top + 4 * 24 + 5 <= sheet.bottom)
                val window = a.batchWindow(sheet, top)
                if (w >= 640) {
                    assertTrue(sheet.right <= cx - core)
                    assertNull(window)
                } else {
                    assertNotNull(window)
                    assertTrue(window!!.x <= cx - core && window.right >= cx + core)
                    assertTrue(window.y <= cy - core && window.bottom >= cy + core)
                    assertTrue(window.x - sheet.x >= 96 && sheet.right - window.right >= 96)
                    assertTrue(window.y > sheet.y + 5 + 22 + 3)
                }
                assertSame(scene, a.content)
            }
        }
    }

    @Test
    fun zoomedBatchProtectsBothSidesOrUsesASingleContinuousCompactSurface() {
        val sizes = listOf(320 to 240, 480 to 270, 640 to 480, 720 to 450)
        for ((w, h) in sizes) for (zoom in listOf(.75f, 1f, 1.728f, 4f)) {
            val frame = MillenniumLayout(w, h)
            val a = frame.content
            val cx = a.x + a.width / 2.0
            val cy = a.y + a.height / 2.0
            val guard = minOf(a.width, a.height) * .03725 * 1.35 * zoom + 8
            val sheet = frame.batchSheet(frame.sideBySide, zoom)
            val drawer = frame.batchDrawer(zoom)
            assertTrue(frame.workspace.contains(sheet) && frame.workspace.contains(drawer))
            val top = sheet.y + 5 + 22 + 3 + (if (frame.sideBySide) 16 else 22) + 2
            val window = frame.batchWindow(sheet, top, zoom)
            when {
                frame.sideBySide -> {
                    assertTrue(sheet.width >= 180 && drawer.width >= 138)
                    assertTrue(sheet.right <= cx - guard && drawer.x >= cx + guard)
                    assertNull(window)
                }
                window != null -> {
                    assertTrue(window.x <= cx - guard && window.right >= cx + guard)
                    assertTrue(window.y <= cy - guard && window.bottom >= cy + guard)
                }
                else -> {
                    assertTrue(zoom > 1f)
                    assertTrue(sheet.x < cx - guard && sheet.right > cx + guard)
                    assertTrue(sheet.y < cy - guard && top + 4 * 24 + 5 > cy + guard)
                }
            }
        }
    }
}
