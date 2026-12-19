package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MillenniumResearchChartTest {
    @Test
    fun researchRecipeOriginCanNestWithoutOverwritingThePriorJobOrFocus() {
        val job = MillenniumOpsPage.JOB.ordinal
        val io = MillenniumOpsPage.IO.ordinal
        val chart = MillenniumTechLayout(960, 540, null, 's', engineering = true)
        val camera = MillenniumTechCamera()
        camera.scale(chart.graph, chart.centerX + 30, chart.centerY - 25, 1.5)
        camera.move(chart.graph, 22.0, -17.0)
        val research = MillenniumTechBoard.Bookmark("s3", 's', true, true, false,
            false, true, false, 16, camera.bookmark(), "recipe:s3")
        val priorJob = MillenniumWorkspace.Cursor(2).apply { selected = "product:output"; first = 9 }
        val routes = MillenniumRouteHistory<Pair<MillenniumTechBoard.Bookmark?, MillenniumWorkspace.Cursor>>()
        assertNull(routes.visit(job, job, true) { research to priorJob.bookmark() })
        assertNull(routes.visit(job, io, true) { null to MillenniumWorkspace.Cursor(3) })
        priorJob.reset("another", true)
        camera.reset()
        assertEquals(3, routes.back()!!.state.second.filter)
        val back = routes.back()!!
        assertEquals(job, back.page)
        assertEquals(2, back.state.second.filter)
        assertEquals("product:output", back.state.second.selected)
        assertEquals(9, back.state.second.first)
        assertNull(routes.back())

        val restored = back.state.first!!
        camera.restore(restored.view)
        assertEquals(1.5, camera.zoom)
        assertEquals(22.0, camera.x)
        assertEquals(-17.0, camera.y)
        assertEquals('s', restored.filter)
        assertTrue(restored.engineering)
        assertTrue(restored.detail)
        assertFalse(restored.branches)
        assertEquals(16, restored.offset)
        assertEquals("s3", restored.node)
        val dock = MillenniumDock()
        dock.restore(restored.focus)
        assertEquals("recipe:s3", dock.focusId)
        var calls = 0
        dock.activate()
        assertEquals(0, calls)
        dock.bind(WorkbenchArea(4, 4, 40, 18), MillenniumDockAction("recipe:s3", Component.empty(), { calls++ }))
        dock.finish()
        dock.activate()
        assertEquals(1, calls)

        val originalKeyboardFocus = "filter:s"
        val link = WorkbenchArea(4, 4, 40, 18)
        dock.restore(originalKeyboardFocus)
        dock.bind(link.copy(x = 50), MillenniumDockAction(originalKeyboardFocus, Component.empty(), {}))
        dock.finish()
        var captured: String? = null
        dock.bind(link, MillenniumDockAction("recipe:s3", Component.empty(), {
            captured = dock.bookmark(-1).second
        }))
        assertTrue(dock.press(7.0, 7.0))
        assertNull(dock.focusId) // The pre-press keyboard target remains in the origin, not focusId.
        dock.release(7.0, 7.0)
        assertEquals(originalKeyboardFocus, captured)
    }

    @Test
    fun onlyGradeSixListsPolarEquipmentWhileGradeFiveStillHasTheRingAssembly() {
        for (grade in 1..6) {
            val work = com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork.idle(grade, "off")
            assertEquals(work.hasInclinedBelts(), stagePolarEquipment(grade).isNotEmpty(), "grade $grade")
            if (grade == 5) assertTrue(work.hasRingAssembly())
        }
        assertEquals(listOf("stellar.poles", "stellar.device.1", "stellar.device.2",
            "stellar.device.3", "stellar.device.4"), stagePolarEquipment(6))
    }

    @Test
    fun compactRepeatedClicksBelongToTheNodeEvenWhereTheDetailPlacesPauseOrResume() {
        val a = MillenniumTechLayout(480, 270, null, '*')
        val line = MillenniumTechLayout(480, 270, null, '*', engineering = true)
        val wide = MillenniumTechLayout(960, 540, null, '*')
        val inner = a.detail.inset(6)
        val primary = inner.copy(y = inner.bottom - 17, height = 17)
        for (id in listOf("c3", "s2")) {
            val node = a.nodes.single { it.id == id }
            val x = node.x.toDouble()
            val y = node.cell.bottom - 6.0
            assertTrue(node.cell.contains(x, y))
            assertTrue(primary.contains(x, y))
            val tap = MillenniumChartTap(a, id, x, y, 100L)
            assertTrue(tap.repeats(a, id, x + 2, y - 1, 419L))
            assertFalse(tap.repeats(line, id, x, y, 200L))
            assertFalse(tap.repeats(wide, id, x, y, 200L))
            assertFalse(tap.repeats(a, "x", x, y, 200L))
            assertFalse(tap.repeats(a, id, a.tabs.x + 5.0, a.tabs.y + 5.0, 200L))
            assertFalse(tap.sameSpot(x + 5, y))
            for (command in listOf("pause", "resume")) {
                val dock = MillenniumDock()
                var count = 0
                val action = MillenniumDockAction(command, Component.empty(), { count++ })
                fun click(time: Long) {
                    dock.bind(primary, action)
                    if (tap.repeats(a, id, x, y, time)) dock.cancel() else dock.press(x, y)
                    dock.begin()
                    dock.bind(primary, action)
                    dock.release(x, y)
                }
                click(240L)
                assertEquals(0, count)
                click(420L)
                assertEquals(1, count)
            }
        }
    }

    private fun verify(a: MillenniumTechLayout, fit: Boolean) {
        val ids = MillenniumTech.nodes().map { it.id() }
        assertEquals(ids, a.allNodes.map { it.id })
        assertEquals(19, a.allNodes.size)
        assertEquals(21, a.allNodes.sumOf { requireNotNull(MillenniumTech.node(it.id)).prerequisites().size })
        if (a.showDetail) assertFalse(a.detail.overlaps(a.canvas))
        if (a.showBranches) assertFalse(a.rail.overlaps(a.canvas))
        for (node in a.allNodes) {
            if (fit) assertTrue(a.graph.contains(node.cell), "$node outside " + a.graph)
            assertTrue(node.cell.contains(node.x.toDouble(), node.y.toDouble()))
            for (other in a.allNodes) if (other !== node)
                assertFalse(node.cell.overlaps(other.cell), "$node over $other at " + a.scale)
        }
    }

    @Test
    fun researchGroupsKeepTheirPaintedTargetsSeparateInBothChartAndListModes() {
        fun check(area: WorkbenchArea, cells: List<WorkbenchArea>) {
            for (cell in cells) {
                assertTrue(area.contains(cell), "$cell outside $area")
                assertTrue(cell.width >= 18 && cell.height >= 16, "small target $cell")
            }
            assertTrue(cells.zipWithNext().all { (left, right) -> left.right <= right.x }, cells.toString())
        }
        for (width in listOf(320, 321, 427, 480, 607, 608, 640, 738, 960, 1920)) {
            for (height in listOf(240, 270, 320, 360, 400, 540, 900)) {
                val a = MillenniumTechLayout(width, height, null, '*')
                val desktop = a.atlas
                if (desktop != null) {
                    check(a.header, desktop.topTargets)
                    check(a.bottom, desktop.footTargets)
                    check(requireNotNull(a.legend), desktop.legendTargets)
                    assertFalse(a.header.overlaps(a.canvas))
                    assertFalse(a.header.overlaps(a.rail))
                    assertFalse(a.bottom.overlaps(a.detail))
                    assertTrue(a.header.contains(desktop.input))
                    assertFalse(desktop.input.overlaps(desktop.line))
                    assertFalse(desktop.input.overlaps(desktop.rules))
                    assertTrue(desktop.hints.contains(desktop.next))
                    assertTrue(desktop.camera.contains(desktop.percent))
                    assertTrue(desktop.percent.width >= 34)
                    continue
                }
                check(a.tabs, listOf(a.projections, a.services, a.locate))
                check(a.projections, listOf(a.projection(0), a.projection(1)))
                check(a.services, (0..2).map(a::service))
                assertTrue(a.bottom.contains(a.tray))
                assertTrue(kotlin.math.abs(a.tray.x - a.bottom.x - (a.bottom.right - a.tray.right)) <= 1)
                val tools = mutableListOf(a.readout(0), a.readout(1), a.view(0), a.view(1))
                if (a.graphical) {
                    tools.addAll(listOf(a.view(2), a.fit, a.zoomOut, a.zoomLabel, a.zoomIn))
                    assertEquals(a.zoomOut.right, a.zoomLabel.x)
                    assertEquals(a.zoomLabel.right, a.zoomIn.x)
                    assertTrue(a.zoomLabel.width >= 34)
                }
                tools.addAll((0..2).map(a::setting))
                check(a.tray, tools)
                if (width >= 640) assertTrue(a.tray.width < a.bottom.width * .75)
            }
        }
    }

    @Test
    fun aChangingWorkOrderDoesNotTransferThePressToTheOppositeAction() {
        val dock = MillenniumDock()
        val box = WorkbenchArea(4, 4, 150, 20)
        var sent: String? = null
        fun frame(command: MillenniumProposal) {
            dock.begin()
            dock.bind(box, MillenniumDockAction("order:$command", Component.empty(), { sent = command.action }))
            dock.finish()
        }
        val pause = MillenniumProposal("pause", "c2", 3, 42)
        val resume = pause.copy(action = "resume")
        frame(pause)
        assertTrue(dock.press(12.0, 10.0))
        frame(resume)
        dock.release(12.0, 10.0)
        assertNull(sent)
        frame(resume)
        assertTrue(dock.press(12.0, 10.0))
        frame(resume)
        dock.release(12.0, 10.0)
        assertEquals("resume", sent)
    }

    @Test
    fun compactToolsReserveTheReceiptLineAndLeaveTheStageSwitcherOutsideTheTitle() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 640 to 400, 960 to 540, 1920 to 1080)) {
            val chart = MillenniumTechLayout(w, h, null, '*')
            assertTrue(chart.header.contains(chart.heading))
            assertTrue(chart.heading.height - chart.titleHeight >= 10)
            assertTrue(chart.tabs.height >= 18 && chart.bottom.height >= 18)
            if (chart.wide) {
                assertTrue(chart.graph.width >= chart.frame.width * .58, "$w × $h")
                assertTrue(chart.detail.width >= 158)
            } else {
                assertTrue(chart.singlePane)
                assertEquals(w == 480, chart.graphical)
            }
            for (windowed in listOf(false, true)) {
                val stage = MillenniumStageLayout(MillenniumLayout(w, h, windowed = windowed))
                assertTrue(stage.header.contains(stage.title) && stage.header.contains(stage.switch))
                assertFalse(stage.title.overlaps(stage.switch))
                assertTrue(stage.switch.width >= 96 && stage.switch.height >= 16)
                assertTrue(stage.model.y > stage.header.bottom && stage.model.bottom < stage.strip.y)
                if (w == 640 && !windowed) assertTrue(stage.stages.all { it.width >= 52 && it.height >= 36 })
            }
        }
    }

    @Test
    fun bothProjectionsFitEveryBranchAndTheCoreIncludingToastAndCompactSizes() {
        val sizes = listOf(320 to 240, 390 to 1334, 480 to 270, 598 to 332, 640 to 360, 640 to 400, 640 to 480,
            960 to 540, 1200 to 340, 720 to 920, 1380 to 550, 1920 to 1080)
        for ((w, h) in sizes) for (line in listOf(false, true)) for (side in listOf(false, true)) {
            for (notice in listOf(null, WorkbenchArea(w - 165, 0, 165, 32))) {
                val camera = MillenniumTechCamera()
                fun project() = MillenniumTechLayout(w, h, notice, 's', line, side, side, camera = camera)
                val chart = project()
                assertFalse(chart.deferred)
                assertEquals(listOf("s1", "s2", "s3", "s4", "x", "s5", "s6"), chart.nodes.map { it.id })
                verify(chart, true)
                if (!chart.graphical) continue
                val graph = chart.graph
                for (factor in listOf(.02, 1.16, 1.42, 5.0)) {
                    camera.scale(graph, chart.centerX, chart.centerY, factor)
                    verify(project(), false)
                }
            }
        }
    }

    @Test
    fun mapNavigationUsesOnlyTheFocusedBranchWithoutDiscardingOtherGlyphs() {
        val star = MillenniumTechLayout(960, 540, null, 'g')
        val line = MillenniumTechLayout(960, 540, null, 'g', engineering = true)
        fun MillenniumTechLayout.node(id: String) = allNodes.single { it.id == id }
        assertEquals(star.node("g1").x, star.node("x").x)
        assertTrue(star.node("g1").y < star.node("x").y)
        assertTrue(line.node("g1").x < line.node("g4").x)
        assertEquals("x", star.move("g4", 0, 1))
        assertEquals("g2", line.move("g3", 0, -1))
        assertEquals("g3", line.move("g2", 0, 1))
        assertEquals("g1", star.move("s1", 0, 1))
        assertTrue(line.allNodes.contains(line.node("s1")))
        val full = MillenniumTechLayout(960, 540, null, 'g', immersive = true)
        assertTrue(full.graph.width > star.graph.width)
        assertFalse(full.showDetail)
        assertFalse(full.showBranches)
        val phone = MillenniumTechLayout(390, 1334, null, '*')
        assertTrue(phone.stacked)
        assertTrue(phone.showDetail)
        assertFalse(phone.graphical)
        assertTrue(phone.graph.bottom < phone.detail.y)
    }

    @Test
    fun zoomKeepsThePointUnderTheMouseAndResetReturnsToTheWholeDiagram() {
        val camera = MillenniumTechCamera()
        fun view() = MillenniumTechLayout(960, 540, null, '*', camera = camera)
        val original = view()
        val x = original.projectX(.69)
        val y = original.projectY(.6)
        camera.scale(original.graph, x, y, 1.16)
        val zoomed = view()
        assertEquals(x, zoomed.projectX(.69), .001)
        assertEquals(y, zoomed.projectY(.60), .001)
        camera.scale(original.graph, x, y, 100.0)
        assertEquals(2.6, camera.zoom)
        camera.move(original.graph, 1e6, -1e6)
        assertTrue(camera.x < original.graph.width * camera.zoom * .5)
        assertTrue(-camera.y < original.graph.height * camera.zoom * .5)
        camera.scale(original.graph, x, y, .001)
        assertEquals(camera.minimum(original.graph), camera.zoom)
        camera.reset()
        assertEquals(original.allNodes, view().allNodes)
    }
}
