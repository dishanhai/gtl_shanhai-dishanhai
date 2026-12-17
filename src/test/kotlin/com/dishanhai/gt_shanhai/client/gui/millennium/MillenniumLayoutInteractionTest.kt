package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW.*

class MillenniumLayoutInteractionTest {
    private fun ms(value: Long) = value * 1_000_000
    private val sizes = listOf(320 to 240, 640 to 480)

    @Test
    fun globalPortsDropRecipeScopeButContextBackAndManualFiltersKeepTheirMeaning() {
        val plasma = "fluid" to net.minecraft.resources.ResourceLocation("gtceu", "helium_plasma")
        for (side in 1..2) {
            val port = MillenniumWorkspace.Cursor().apply {
                locate = plasma
                direction = side
                remember("port:11", 3, plasma)
                first = 2
                expanded = true
            }
            val trail = MillenniumRouteHistory<MillenniumWorkspace.Cursor>()
            assertNull(trail.visit(IO.ordinal, STRUCTURE.ordinal, true, port::bookmark))
            assertTrue(port.leaveMaterialScope())
            assertNull(port.locate)
            assertNull(port.selected)
            assertNull(port.cargo)
            assertFalse(port.expanded)
            assertEquals(0, port.direction)
            assertEquals(0, port.filter)
            assertEquals(0, port.first)
            val restored = requireNotNull(trail.back()).state
            assertEquals(plasma, restored.locate)
            assertEquals("port:11", restored.selected)
            assertEquals(side, restored.direction)
            assertEquals(2, restored.first)
            assertTrue(restored.expanded)
            port.filter = 2
            port.direction = side
            port.remember("tank:2", 1, plasma)
            assertFalse(port.leaveMaterialScope())
            assertEquals(2, port.filter)
            assertEquals(side, port.direction)
            assertEquals("tank:2", port.selected)
            assertEquals(plasma, port.cargo)
        }
    }

    @Test
    fun flowOnlySuppressesCatalogWhenTheVisibleBackLinkIsTheSameCatalog() {
        for (tab in 0..3) for (external in listOf(false, true)) {
            val cursor = MillenniumWorkspace.Cursor(tab)
            val flow = tab in 1..2
            assertFalse(cursor.catalogIsBack(external))
            cursor.recipe = net.minecraft.resources.ResourceLocation("gt_shanhai", "millennium_generation/helium")
            assertEquals(flow && !external, cursor.catalogIsBack(external))
            cursor.origin = 3
            assertEquals(flow, cursor.catalogIsBack(external))
            cursor.origin = 0
            assertFalse(cursor.catalogIsBack(external))
            assertEquals(0, cursor.backTab)
        }
    }

    @Test
    fun repeatedModeClickCanNeverClearTheLockAtTheOldSite() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 960 to 540))
            for (page in listOf(JOB, CONTROL)) for (gap in listOf(80L, 150L, 250L, 400L)) repeat(5) {
                val layout = MillenniumLayout(w, h)
                val cursor = MillenniumWorkspace.Cursor().apply { selected = "mode" }
                val dock = MillenniumDock()
                val route = MillenniumMotion.Pages()
                var target: Int? = null
                var sent = 0
                var lock = true
                fun frame(now: Long) {
                    route.frame(page.ordinal, false, ms(now))
                    route.present(page.ordinal, true)
                    assertTrue(route.accepts(page.ordinal))
                    val reviewing = millenniumModeStage(target, 0, true) == "confirm"
                    val site = requireNotNull(cursor.switchSite(page, layout, reviewing))
                    dock.begin()
                    dock.bind(site, MillenniumDockAction("mode:$reviewing", Component.literal("mode"), {
                        if (reviewing) {
                            sent++
                            lock = false
                        } else target = 1
                    }))
                    dock.finish()
                }
                fun click(cell: WorkbenchArea): Boolean {
                    val x = cell.x + cell.width / 2.0
                    val y = cell.y + cell.height / 2.0
                    val hit = dock.press(x, y)
                    dock.release(x, y)
                    return hit
                }
                frame(1000)
                assertEquals(layout.settingAction, cursor.switchSite(page, layout, false))
                assertTrue(click(layout.settingAction))
                assertEquals(1, target ?: -1)
                frame(1000 + gap)
                assertFalse(click(layout.settingAction))
                assertFalse(click(layout.sky))
                assertEquals(0, sent)
                assertTrue(lock)
                assertTrue(click(layout.action))
                dock.release(layout.action.x + 2.0, layout.action.y + 2.0)
                assertEquals(1, sent)
                assertFalse(lock)
                assertNull(cursor.switchSite(OVERVIEW, layout, true))
                cursor.filter = 1
                assertNull(cursor.switchSite(page, layout, true))
            }
    }

    @Test
    fun onlyCurrentCompleteFrameCanArmCommandsEvenAcrossReversalsAndReducedMotion() {
        for ((w, h) in sizes) for (source in MillenniumOpsPage.entries)
            for (destination in MillenniumOpsPage.entries) {
                if (source == destination) continue
                val route = MillenniumMotion.Pages()
                val start = source.ordinal
                val end = destination.ordinal
                route.frame(start, false, ms(1))
                route.present(start, true)
                assertTrue(route.accepts(start))
                route.invalidate()
                assertFalse(route.accepts(start))
                assertFalse(route.accepts(end))
                route.frame(end, false, ms(5))
                val turn = MillenniumMotion.Pages.DURATION_MS
                assertTrue(turn in 140..180)
                for (t in listOf(5L, 16L, 92L, turn + 3)) {
                    route.frame(end, false, ms(t))
                    route.present(end, true)
                    assertFalse(route.accepts(start))
                    assertFalse(route.accepts(end), "$w x $h, $source -> $destination at $t ms")
                }
                route.invalidate()
                route.frame(start, false, ms(turn + 4))
                for (t in listOf(turn + 4, turn + 23, turn * 3 / 2, 2 * turn + 3)) {
                    route.frame(start, false, ms(t))
                    route.present(start, true)
                    assertFalse(route.accepts(start))
                    assertFalse(route.accepts(end))
                }
                route.frame(start, false, ms(2 * turn + 6))
                assertFalse(route.accepts(start))
                route.present(start, false)
                assertFalse(route.accepts(start))
                route.present(start, true)
                assertTrue(route.accepts(start))
                route.invalidate()
                route.frame(end, true, ms(2 * turn + 7))
                assertFalse(route.accepts(end))
                route.present(end, true)
                assertTrue(route.accepts(end))
            }
    }

    @Test
    fun pressStartedOnADisabledCommandCannotSubmitOnTheFirstSteadyFrame() {
        for ((w, h) in sizes) {
            val bounds = MillenniumLayout(w, h).action
            for (id in listOf("enable", "mode")) {
                var called = 0
                val dock = MillenniumDock()
                val desc = Component.literal(id)
                val x = bounds.x + 1.0
                val y = bounds.y + 1.0
                dock.bind(bounds, MillenniumDockAction(id, desc, null, desc))
                assertNotNull(dock.step(false))
                dock.activate()
                assertEquals(0, called)
                assertTrue(dock.press(x, y))
                dock.begin()
                dock.bind(bounds, MillenniumDockAction(id, desc, { called++ }))
                dock.finish()
                dock.release(x, y)
                assertEquals(0, called)
                dock.step(false)
                dock.activate()
                assertEquals(1, called)
            }
        }
    }

    @Test
    fun aNewPreviewDoesNotInheritThePreviousReadback() {
        for (old in listOf("matched", "changed", "mismatch", "timeout", "unavailable")) {
            assertEquals(old, millenniumReceiptForHeader(old, false))
            assertNull(millenniumReceiptForHeader(old, true))
            assertEquals(old, millenniumReceiptForHeader(old, false)) // cancelling did not erase it
        }
        assertNull(millenniumReceiptForHeader(null, true))
        assertEquals("pending", millenniumReceiptForHeader("pending", true))
    }

    @Test
    fun closingSheetsKeepAnIdentityNotAStaleCommand() {
        val area = WorkbenchArea(12, 12, 80, 20)
        for (key in listOf("tab:4", "lookup")) {
            var runs = 0
            val dock = MillenniumDock()
            dock.bind(area, MillenniumDockAction(key, Component.literal("old"), { fail<Unit>("retired") }))
            dock.step(false)
            val cursor = dock.bookmark(-1)
            dock.cancel()
            dock.restore(cursor.second)
            repeat(12) {
                dock.begin()
                dock.finish(keepFocus = true)
                assertEquals(key, dock.focusId)
                dock.activate()
            }
            assertEquals(0, runs)
            dock.bind(area, MillenniumDockAction(key, Component.literal("new"), { runs++ }))
            dock.finish()
            assertTrue(dock.focused(area))
            dock.activate()
            assertEquals(1, runs)
            dock.begin()
            dock.finish()
            assertNull(dock.focusId)
        }
    }

    @Test
    fun focusUsesTheVisibleGridAndConsumesEdgeArrows() {
        val narrow = MillenniumLayout(320, 240)
        val wide = MillenniumLayout(640, 480)
        for (tiles in listOf(narrow.tabs, narrow.expandedTabs, wide.tabs)) {
            val paired = tiles[0].y == tiles[1].y
            val opened = mutableListOf<Int>()
            val input = MillenniumInput(opened::add)
            assertTrue(input.key(GLFW_KEY_TAB, 0, tiles))
            assertEquals(0, input.focused)
            assertTrue(input.key(GLFW_KEY_DOWN, 0, tiles))
            assertEquals(if (paired) 2 else 1, input.focused)
            assertTrue(input.key(GLFW_KEY_RIGHT, 0, tiles))
            assertEquals(if (paired) 3 else 1, input.focused)
            assertTrue(input.key(GLFW_KEY_RIGHT, 0, tiles))
            assertEquals(if (paired) 3 else 1, input.focused)
            assertTrue(opened.isEmpty())
            assertTrue(input.key(GLFW_KEY_ENTER, 0, tiles))
            assertEquals(listOf(if (paired) 3 else 1), opened)
        }
    }

    @Test
    fun anUnpinnedPortIsTheFirstVisiblePortButExplicitIdentitySurvivesScrollAndResize() {
        val rows = (0..7).map {
            MillenniumWorkspace.Row("port:$it", Component.literal("P$it"), Component.literal("1, 40, $it"))
        }
        val cursor = MillenniumWorkspace.Cursor()
        for (first in listOf(0, 1, 4, 7)) {
            cursor.first = first
            cursor.fitWindow(cursor.explicitIndex(rows), 1, 2, rows.size - 2)
            assertEquals(cursor.first, cursor.visibleIndex(IO, rows))
        }
        val actual = rows[4]
        cursor.remember(actual.key, 4, null)
        cursor.first = 1
        cursor.fitWindow(cursor.explicitIndex(rows), 1, 3, rows.size - 3)
        assertSame(actual, rows[cursor.visibleIndex(IO, rows)])
        assertFalse(cursor.visibleIndex(IO, rows) in cursor.first until cursor.first + 3)
        val reordered = listOf(rows[6], actual) + rows.filterNot { it === actual || it === rows[6] }
        cursor.restore(reordered, false)
        assertSame(actual, reordered[cursor.visibleIndex(IO, reordered)])
        assertEquals(-1, cursor.visibleIndex(IO, emptyList()))
    }

    @Test
    fun preferenceTipsNeverCoverTheirOwnControlsOrDock() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 640 to 480, 960 to 540)) {
            for (toast in listOf(null, WorkbenchArea(w - 156, 0, 156, 36))) {
                val a = MillenniumLayout(w, h, toast)
                val zone = a.preferenceHintSpace()
                assertFalse(zone.overlaps(a.appearance))
                assertFalse(zone.overlaps(a.dock))
                assertFalse(toast?.overlaps(zone) ?: false)
                for (i in 0..3) assertFalse(zone.overlaps(a.appearance.optionAt(i)))
                assertTrue(zone.x >= 0 && zone.right <= w && zone.width >= 180 && zone.height >= 28)
                if (toast == null && w == 320) assertEquals(a.appearance.bottom, zone.y)
                if (toast == null && w == 640 && h == 360) {
                    assertEquals(a.bar.right, a.appearance.right)
                    assertEquals(a.appearance.x, zone.right)
                    assertFalse(zone.overlaps(a.overviewInfo))
                }
            }
        }
    }

    @Test
    fun hintsStayOutOfTheRailAndReadoutsEvenWhenTheReadingBandIsFull() {
        for ((w, h) in sizes) {
            val base = MillenniumLayout(w, h)
            val withToast = MillenniumLayout(w, h, WorkbenchArea(w - 156, 0, 156, 36))
            for (a in listOf(base, withToast)) for (rail in listOf(a.navigation, a.railAt(1f))) {
                val readout = a.workspace
                val possible = a.hintSpace(false, readout.bottom, rail)
                assertTrue(possible.isNotEmpty())
                for (box in possible) {
                    assertFalse(box.overlaps(readout))
                    assertFalse(box.overlaps(rail))
                    if (a.canExpand) assertFalse(box.overlaps(a.railToggle))
                    assertFalse(box.overlaps(a.dock))
                    assertFalse(a.notice?.overlaps(box) ?: false)
                }
                for (box in a.hintSpace(true, 0, rail)) {
                    assertFalse(box.overlaps(a.tools))
                    assertFalse(a.notice?.overlaps(box) ?: false)
                    assertFalse(box.overlaps(a.observationDetails))
                    assertFalse(box.overlaps(a.observationDock))
                }
            }
        }
    }

    @Test
    fun overviewHelpNeverCoversObservationOrSummaryActions() {
        for ((w, h) in sizes + (640 to 400)) {
            val a = MillenniumLayout(w, h)
            // Overview draws its own cards without registering a table or a drawer.
            val bottom = a.hintReadingBottom(OVERVIEW, 0)
            assertTrue(bottom >= a.overviewKpis.bottom)
            val bands = a.hintSpace(false, bottom, a.navigation)
            assertTrue(bands.isNotEmpty())
            assertTrue(bands.none { it.overlaps(a.overviewModel) || it.overlaps(a.overviewKpis) || it.overlaps(a.overviewInfo) })
        }
    }

    @Test
    fun compactInspectionReplacesItsWorkspaceWhileObservationKeepsItsAperture() {
        val narrow = MillenniumLayout(320, 240)
        val wide = MillenniumLayout(640, 480)
        assertEquals(narrow.workspace, narrow.drawer)
        assertFalse(wide.table.overlaps(wide.drawer))
        for (a in listOf(narrow, wide)) {
            val center = a.observationModel.x + a.observationModel.width / 2.0
            assertFalse(a.observationDetails.contains(center, a.observationModel.y + a.observationModel.height / 2.0))
            assertFalse(a.overviewOpen.overlaps(a.overviewInfo))
        }
    }

    @Test
    fun heldActivationsAreSpentEvenWhenAPageCannotReceiveTheOriginalPress() {
        val input = MillenniumInput { fail<Unit>("Resize or resuming focus cannot invoke a command") }
        for (key in listOf(GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER)) repeat(20) {
            assertTrue(input.firstPress(key))
            input.cancel(true)
            input.sync(CONTROL.ordinal)
            repeat(4) { assertFalse(input.firstPress(key)) }
            input.resume { it == key }
            assertFalse(input.firstPress(key))
            input.keyUp(key)
            assertTrue(input.firstPress(key))
            input.resume { false }
        }
        repeat(5) { assertTrue(input.firstPress(GLFW_KEY_DOWN)) }
    }

    @Test
    fun concurrentOpeningKeysDoNotLeakRepeatsAcrossTheHandoff() {
        val input = MillenniumInput { fail<Unit>("Intro must not navigate") }
        assertTrue(input.firstPress(GLFW_KEY_LEFT_SHIFT, opening = true))
        assertTrue(input.firstPress(GLFW_KEY_G, opening = true))
        assertTrue(input.firstPress(GLFW_KEY_ESCAPE, opening = true))
        assertFalse(input.firstPress(GLFW_KEY_ESCAPE))
        assertFalse(input.firstPress(GLFW_KEY_G))
        input.keyUp(GLFW_KEY_ESCAPE)
        assertTrue(input.firstPress(GLFW_KEY_ESCAPE))
        input.resume { it == GLFW_KEY_G }
        assertTrue(input.firstPress(GLFW_KEY_LEFT_SHIFT))
        assertFalse(input.firstPress(GLFW_KEY_G))
        input.keyUp(GLFW_KEY_G)
        assertTrue(input.firstPress(GLFW_KEY_G))
    }

    @Test
    fun contextualDiagnosticAndStructureLinksUnwindRatherThanLoop() {
        val route = MillenniumRouteHistory<String>()
        assertNull(route.visit(OVERVIEW.ordinal, DIAGNOSTICS.ordinal, false) { "overview" })
        repeat(20) {
            assertNull(route.visit(DIAGNOSTICS.ordinal, STRUCTURE.ordinal, true) { "evidence" })
            assertEquals("evidence", route.visit(STRUCTURE.ordinal, DIAGNOSTICS.ordinal, true) { "anchor" })
            assertEquals(OVERVIEW.ordinal, route.previous?.page)
        }
        assertEquals("overview", route.back()?.state)
        assertNull(route.back())
    }
}
