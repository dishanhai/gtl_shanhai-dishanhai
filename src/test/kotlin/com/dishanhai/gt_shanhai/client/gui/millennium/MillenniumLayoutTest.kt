package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumLayoutTest {
    private val sizes = listOf(320 to 240, 480 to 270, 640 to 360, 640 to 400, 640 to 480, 720 to 450, 960 to 540)

    @Test fun miningUsesItsOwnRowAndDoesNotStealANumberedShortcutOrATool() {
        for ((w, h) in sizes + listOf(427 to 240, 540 to 303, 1920 to 1080))
            for (window in listOf(false, true)) for (fold in listOf(false, true)) {
                val f = MillenniumLayout(w, h, windowed = window, railFolded = fold)
                for (progress in listOf(0f, .5f, 1f)) {
                    val rail = f.railAt(progress)
                    val numbered = f.tabsAt(rail).toList() + f.quick(rail, 0)
                    val mining = f.quick(rail, 3)
                    val research = f.quick(rail, 1)
                    val upgrade = f.quick(rail, 2)
                    assertTrue(rail.contains(mining) && mining.width >= 45 && mining.height >= 17)
                    assertTrue(numbered.all { it.bottom < mining.y })
                    assertTrue(mining.bottom < research.y && mining.bottom < upgrade.y)
                    assertTrue(rail.bottom < f.dock.y)
                    assertEquals(-1, f.hit(mining.x + .5, mining.y + .5, progress > 0f, f.tabsAt(rail)))
                    if (f.twoColumn) {
                        assertEquals(research.x, mining.x)
                        assertTrue(mining.right >= upgrade.right)
                        assertEquals(research.y, upgrade.y)
                    }
                }
            }
    }

    @Test fun miningDockRestoresKeyboardFocusWithoutReplayingAnOldClick() {
        val f = MillenniumLayout(480, 270)
        val box = f.quick(f.navigation, 3)
        val dock = MillenniumDock()
        val title = net.minecraft.network.chat.Component.literal("M")
        var opens = 0
        val enter = MillenniumDockAction("rail:mining", title, { opens++ })
        dock.bind(box, enter)
        assertEquals(title, dock.step(false))
        val origin = dock.bookmark(-1)
        dock.activate()
        assertEquals(1, opens)
        dock.restore(origin.second)
        dock.activate()
        assertEquals(1, opens)
        dock.bind(box, enter)
        assertTrue(dock.focused(box))
        assertTrue(dock.press(box.x + .5, box.y + .5))
        dock.cancel()
        dock.bind(box, enter)
        dock.release(box.x + .5, box.y + .5)
        assertEquals(1, opens)
    }

    @Test fun normalAndInsetViewsKeepTwoLabelsAndTwoToolsBelowTheModel() {
        for (height in listOf(360, 400)) {
            val home = MillenniumLayout(640, height)
            assertTrue(home.overviewModel.width >= 398)
            assertTrue(home.overviewModel.height >= height - 120)
            assertTrue(home.navigation.height <= 220)
            for (i in 0..20) {
                val a = MillenniumLayout(640, height, windowAmount = i / 20f)
                assertTrue(a.hasUtilities)
                val (task, readings, inspector, power) = a.commands
                assertTrue(task.width >= 100 && task.height >= 19)
                assertTrue(power.width in 72 until task.width)
                assertTrue(listOf(readings, inspector).all { it.width == it.height && it.height >= 19 })
                assertTrue(a.taskBar.width < 260)
                assertTrue(a.utilities.zip(a.headerTools.drop(1)).all { (tool, header) -> tool.x == header.x })
                assertTrue(a.utilities.none(a.taskBar::overlaps))
                assertTrue(a.context.height >= 10 && a.location.height >= 10)
                assertTrue(a.tabs.all { it.height >= 17 && it.width >= 66 })
                assertTrue(a.navigation.bottom < a.dock.y)
                assertFalse(a.overviewKpis.overlaps(a.overviewModel))
                assertFalse(a.overviewInfo.overlaps(a.overviewModel))
            }
        }
    }

    @Test fun narrowProjectionPreservesTheScaleAndToolCoordinates() {
        for ((w, h) in sizes + (427 to 240)) {
            val a = MillenniumLayout(w, h)
            assertEquals(a.overviewModel.moved(0, if (w < 560) 8 else 0), a.overviewFrame)
            assertEquals(a.workspace.y, a.overviewModel.y)
        }
    }

    @Test fun nativeToastsHaltCoveredInputButNeverMoveTheSharedSceneAnchor() {
        for ((w, h) in sizes) {
            val base = MillenniumLayout(w, h)
            for (width in listOf(160, 176, 224, 272, w - 24, w)) for (rows in 1..5) {
                val toast = WorkbenchArea(w - width, 0, width, rows * 32)
                val f = MillenniumLayout(w, h, toast)
                assertEquals(base.sceneAnchor, f.sceneAnchor)
                assertEquals(base.content, f.content)
                assertEquals(!f.navigation.overlaps(toast), f.hasRail)
                if (f.canExpand) assertFalse(f.expandedRail.overlaps(toast))
                f.tabs.forEachIndexed { i, tab ->
                    val covered = !f.hasRail || toast.contains(tab.x + .5, tab.y + .5)
                    assertEquals(if (covered) -1 else i, f.hit(tab.x + .5, tab.y + .5))
                }
                assertTrue(f.modelBlocked(toast.x + .5, toast.y + .5))
                assertEquals(-1, f.hit(toast.x + .5, toast.y + .5))
                assertEquals(-1, f.hit(f.close.x + .5, f.close.y + .5))
            }
        }
    }

    @Test fun deficitDistinguishesMissingAndZeroWithoutAssumingAPaidBatch() {
        assertNull(millenniumNextDeficit(-1, 0))
        assertNull(millenniumNextDeficit(0, -1))
        assertEquals(0L, millenniumNextDeficit(0, 0))
        assertEquals(0L, millenniumNextDeficit(2, 4))
        assertEquals(3L, millenniumNextDeficit(5, 2))
        assertEquals(Long.MAX_VALUE, millenniumNextDeficit(Long.MAX_VALUE, 0))
    }

    @Test fun compactAndWideGeometryKeepThePaintedTargetsDistinct() {
        val widths = listOf(320, 321, 329, 330, 347, 348, 419, 420, 425, 426, 427, 469, 470, 479,
            480, 524, 525, 539, 540, 559, 560, 600, 640, 720, 900, 960, 1080, 1440)
        val heights = listOf(240, 263, 264, 270, 279, 280, 290, 295, 339, 340, 450, 480, 530, 531, 562, 563, 600, 674, 675, 900)
        for (w in widths) for (h in heights) for (rows in 0..5) {
            val view = WorkbenchArea(0, 0, w, h)
            val toast = if (rows > 0) WorkbenchArea(w - 160, 0, 160, rows * 32) else null
            val f = MillenniumLayout(w, h, toast)
            val why = "$w × $h / $rows"
            fun check(group: List<WorkbenchArea>) {
                for ((i, b) in group.withIndex()) {
                    assertTrue(b.width > 0 && b.height > 0 && view.contains(b), "$why outside: $b")
                    assertFalse(toast?.overlaps(b) == true, "$why toast: $b")
                    for (j in i + 1 until group.size)
                        assertFalse(b.overlaps(group[j]), "$why intersect: $b and " + group[j])
                }
            }
            assertTrue(view.contains(f.sceneAnchor))
            val icons = listOf(f.secondary, f.dockObservation, f.observationInspect, f.dockSettings, f.sky)
            val dock = listOf(f.action) + icons
            check(dock)
            check(f.commands + if (f.hasUtilities) f.utilities else emptyList())
            assertTrue(f.commands.last().x > f.action.right, "Repeated power click can confirm at $why")
            assertTrue(f.shortDock.contains(f.reviewCancel) && !f.action.overlaps(f.reviewCancel))
            assertFalse(f.shortDock.overlaps(f.sky))
            check(listOf(f.action, f.secondary, f.settingAction))
            assertTrue(f.settingAction.contains(f.sky) && f.settingAction.width >= 63)
            assertTrue(f.commands.first().width > f.commands.last().width)
            assertTrue(dock.zipWithNext().all { (first, next) -> first.right < next.x }, why)
            assertTrue(icons.all { it.height == it.width && it.width in 18..26 })
            assertTrue(dock.all { f.dock.contains(it) } && f.action.width >= 88)
            assertFalse(f.dock.overlaps(f.close))
            assertEquals(-1, f.hit(f.observationInspect.x + .5, f.observationInspect.y + .5))
            assertEquals(7, f.tabs.size)
            assertEquals(if (f.twoColumn) 4 else 7, f.tabs.map { it.y }.distinct().size)
            assertTrue(f.tabs.all { f.navigation.contains(it) && it.width >= 20 && it.height >= 17 }, why)
            assertTrue(f.tabs.none(f.railToggle::overlaps), why)
            if (f.hasRail) {
                check(f.tabs.toList())
                for ((i, box) in f.tabs.withIndex()) {
                    assertEquals(i, f.hit(box.x + .5, box.y + .5))
                    assertEquals(i, f.hit(box.right - .01, box.bottom - .01))
                    assertEquals(-1, f.hit(box.right.toDouble(), box.y.toDouble()))
                    assertEquals(-1, f.hit(box.x.toDouble(), box.bottom.toDouble()))
                }
            }
            if (f.canExpand) {
                check(f.expandedTabs.toList())
                f.expandedTabs.forEachIndexed { i, box -> assertEquals(i, f.hit(box.x + .5, box.y + .5, true)) }
            }
            if (!f.deferHeader) {
                check(listOf(f.bar, f.dock))
                check(f.headerTools)
                assertTrue(f.headerTools.all { f.bar.contains(it) })
                assertTrue(f.bar.contains(f.state) && f.bar.contains(f.header))
                assertFalse(f.headerTools.any(f.state::overlaps))
            }
            if (!f.deferSheet) {
                assertTrue(f.workspace.contains(f.table) && f.workspace.contains(f.drawer), why)
                if (f.sideBySide) assertFalse(f.drawer.overlaps(f.table), why)
                assertFalse(f.workspace.overlaps(f.dock))
            }
        }
    }

    @Test fun sceneHasNoFrameAndObservationUsesOnlyItsUncoveredInputRegion() {
        for ((w, h) in sizes) {
            val f = MillenniumLayout(w, h)
            val anchor = f.sceneAnchor
            val lens = f.observationModel
            assertTrue(anchor.width >= w * .85 && anchor.height >= h * .72)
            assertTrue(f.workspace.contains(f.overviewModel))
            assertTrue(f.workspace.contains(f.overviewInfo))
            assertEquals(f.workspace.right, f.overviewInfo.right)
            assertTrue(lens.right < f.details.x)
            assertFalse(f.tools.overlaps(lens) || f.tools.overlaps(f.details))
            assertFalse(lens.overlaps(f.details) || lens.overlaps(f.dock))
            assertFalse(f.observationDeferred, "$w × $h")
            val x = anchor.x + anchor.width * .5
            val y = anchor.y + anchor.height * .5
            val reach = minOf(anchor.width, anchor.height) * .03725 * 1.35 * 4
            assertTrue(x + reach < f.details.x, "$w × $h $x $reach")
            assertFalse(f.modelBlocked(x, y))
            assertTrue(f.modelBlocked(f.details.x + .5, f.details.y + .5))
            assertTrue(f.modelBlocked(f.tools.x + .5, f.tools.y + .5))
            if (w >= 560) {
                assertTrue(f.dock.width < w * .41)
                assertTrue(f.inspector.width <= w * .27)
            }
        }
    }

    @Test fun railNeverRebindsAHeldPressAndFullscreenHasASeparateShortcut() {
        for ((w, h) in sizes) {
            val f = MillenniumLayout(w, h)
            val opened = mutableListOf<Int>()
            val input = MillenniumInput(opened::add)
            for (from in f.tabs.indices) for ((i, target) in f.tabs.withIndex()) {
                if (from == i) continue
                input.sync(from)
                val index = f.hit(target.x + target.width / 2.0, target.y + target.height / 2.0)
                assertTrue(input.press(index))
                assertTrue(input.drag(-1))
                assertTrue(input.release(-1))
                assertTrue(input.press(index))
                assertTrue(input.release(index))
                assertEquals(i, opened.last())
            }
            assertEquals(42, opened.size)
            assertFalse(input.press(f.hit(f.close.x + .5, f.close.y + .5)))
            input.sync(1)
            assertTrue(input.press(0))
            input.cancel()
            assertFalse(input.release(0))
            assertTrue(input.key(GLFW_KEY_TAB, 0))
            assertEquals(1, input.focused)
            assertTrue(input.key(GLFW_KEY_DOWN, 0))
            assertTrue(input.key(GLFW_KEY_ENTER, 0))
            assertEquals(43, opened.size)
            assertEquals(2, opened.last())
            assertTrue(input.key(GLFW_KEY_2, 0, f.tabs))
            assertEquals(MillenniumOpsPage.OBSERVATION.ordinal, opened.last())
            assertEquals(-1, input.focused)
        }
    }

    @Test fun denseWorkKeepsAContinuousViewportBeforeItsRightCards() {
        for ((w, h) in sizes) {
            val a = MillenniumLayout(w, h)
            val sheet = if (a.sideBySide) a.table else a.workspace
            assertTrue(sheet.width >= 230 && sheet.height >= 148)
            assertTrue(a.workspace.contains(sheet))
            if (a.sideBySide) assertTrue(sheet.right < a.inspector.x && !sheet.overlaps(a.drawer))
            else assertSame(a.workspace, sheet)
            val top = sheet.y + 34
            for (i in 0..3) for (x in sheet.x + 5 until sheet.right - 5)
                assertTrue(sheet.contains(x + .5, top + 24 * i + .5))
        }
    }

    @Test fun diagnosticCardsLeaveTheCoreFreeAndTheObservationToolsStartAtTheLeft() {
        for ((w, h) in sizes + listOf(560 to 320, 1440 to 900)) {
            val a = MillenniumLayout(w, h)
            assertEquals(a.bar.x, a.tools.x)
            assertTrue(a.tools.width <= 226 && a.tools.width <= w * .70)
            assertFalse(a.tools.overlaps(a.observationModel))
            if (!a.sideBySide) continue
            val top = a.diagnosticBrief
            val lower = a.diagnosticEvidence
            assertEquals(a.inspector.x, top.x)
            assertEquals(top.x, lower.x)
            assertEquals(top.width, lower.width)
            assertTrue(top.bottom < lower.y)
            assertTrue(a.inspector.contains(top) && a.inspector.contains(lower))
            val centerX = a.sceneAnchor.x + a.sceneAnchor.width / 2
            assertTrue(a.inspector.x > centerX + 42)
            assertTrue(lower.height >= 145)
        }
    }
}
