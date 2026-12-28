package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchLayout.Chart
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanGrid.Area
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchCamera.Pose
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.math.ceil

class HelioliftBranchLayoutTest {
    private val parents = linkedMapOf(
        SEPARATION to emptyList(),
        SMELTING to listOf(SEPARATION),
        RECONSTRUCTION to listOf(SEPARATION),
        ALLOYS to listOf(SMELTING),
        SPACETIME to listOf(RECONSTRUCTION),
        CONFINEMENT to listOf(ALLOYS, SPACETIME),
        RING to listOf(CONFINEMENT),
        ION_SORT to listOf(SEPARATION),
        ISOTOPE to listOf(ION_SORT, RECONSTRUCTION),
        CERAMICS to listOf(SMELTING),
        MICROFAB to listOf(CERAMICS, ION_SORT),
        CRYOGENICS to listOf(RECONSTRUCTION),
        CRYSTAL to listOf(CRYOGENICS, ISOTOPE),
        SUPERCONDUCTOR to listOf(ALLOYS),
        PHOTONICS to listOf(SUPERCONDUCTOR, MICROFAB),
        GRAVITY to listOf(SPACETIME),
        WORMHOLE to listOf(GRAVITY, CRYSTAL),
        PLASMA to listOf(CONFINEMENT, PHOTONICS),
        SINGULARITY to listOf(CONFINEMENT, WORMHOLE),
        PULSAR to listOf(RING, PLASMA),
        COSMOGENESIS to listOf(PULSAR, SINGULARITY)
    )
    private val upper = listOf(ION_SORT, CERAMICS, MICROFAB, SUPERCONDUCTOR, PHOTONICS, PLASMA, PULSAR)
    private val lower = listOf(ISOTOPE, CRYOGENICS, CRYSTAL, GRAVITY, WORMHOLE, SINGULARITY, COSMOGENESIS)

    @Test fun highlightedPathIncludesAllPrerequisitesAndNeverTheOtherArmBeforeTheMerge() {
        assertEquals(parents.keys.toList(), Node.entries)
        assertEquals(parents.keys.take(7), Node.MAINS)
        assertEquals((upper + lower).toSet(), Node.SPECIALTIES.toSet())
        fun path(node: Node): Int = parents.getValue(node).fold(node.bit()) { mask, parent ->
            mask or path(parent)
        }
        for ((node, direct) in parents) {
            assertEquals(direct, node.parents(), node.name)
            assertEquals(path(node), HelioliftBranchLayout.ancestry(node), node.name)
        }
        assertEquals(127, HelioliftBranchLayout.ancestry(RING))
        assertEquals((1 shl 21) - 1, HelioliftBranchLayout.ancestry(COSMOGENESIS))
    }

    private fun Area.encloses(a: Area) = x <= a.x && y <= a.y && right >= a.right && bottom >= a.bottom

    private fun assertTargets(frame: Area, targets: List<Area>, context: String) {
        for ((i, a) in targets.withIndex()) {
            val message = "$context, target $i $a in $frame"
            assertTrue(a.w > 0 && a.h > 0 && frame.encloses(a), message)
            for (j in 0 until i) assertNull(a.clip(targets[j]), "$message, overlaps $j")
            for (x in doubleArrayOf(a.x.toDouble(), a.right - .01))
                for (y in doubleArrayOf(a.y.toDouble(), a.bottom - .01))
                    assertTrue(a.contains(x, y), message)
            assertFalse(a.contains(a.x - .01, a.cy.toDouble()), message)
            assertFalse(a.contains(a.cx.toDouble(), a.y - .01), message)
            assertFalse(a.contains(a.right.toDouble(), a.cy.toDouble()), message)
            assertFalse(a.contains(a.cx.toDouble(), a.bottom.toDouble()), message)
        }
    }

    @ParameterizedTest
    @CsvSource(
        "320,174", "320,180", "360,240", "480,270", "499,174", "500,174", "509,300", "510,300",
        "640,360", "660,368", "854,480", "960,540", "1920,1080", "427,240", "640,400", "1280,800",
        "624,390", "320,640", "800,1280", "1280,320", "384,214", "385,213", "385,214",
        "549,291", "550,290", "550,291", "429,245", "430,244", "430,245", "1366,768", "3440,1440"
    )
    fun bothProjectionsFitAllTwentyOneTargetsAndLeaveTheFixedControlsFree(width: Int, height: Int) {
        val desk = HelioliftDesk(width, height)
        val layout = HelioliftBranchLayout(desk)
        val frame = Area(0, 0, width, height)
        val context = "$width × $height"
        with(layout) {
            assertEquals(width >= desk.u(550) && height >= desk.u(291), rail != null)
            assertEquals(width < desk.u(385) || height < desk.u(214), compact)
            assertTargets(frame, listOfNotNull(top, bottom, rail, bar, chart, legend, detail), context)
            assertEquals(chart.x.toDouble(), view.left)
            assertEquals(chart.y.toDouble(), view.top)
            assertEquals(chart.right.toDouble(), view.right)
            assertEquals(chart.bottom.toDouble(), view.bottom)
            val modes = listOf(projection(0), projection(1))
            val zoom = listOf(tool(0), tool(1), tool(2))
            assertTargets(bar, modes + zoomBar, context)
            assertTargets(zoomBar, zoom, context)
            assertTargets(detail, listOf(secondary, action), context)
            assertTrue((rail ?: bottom).encloses(expand))
            assertTrue(frame.encloses(route))
            assertNull(route.clip(chart))
            assertNull(route.clip(expand))
            assertNull(route.clip(detail))
            // The percentage sits between minus and plus. The reset button directly follows plus.
            assertTrue(tool(0).right < tool(1).x)
            assertEquals(tool(1).right, tool(2).x)
            assertEquals(projection(0).right, projection(1).x)
            val controls = modes + zoom + listOf(secondary, action, expand)
            for (engineering in listOf(true, false)) {
                val graph = Chart(chart, desk, engineering)
                assertHome(graph)
                assertTargets(frame, controls + graph.nodes.values.map { it.hit }, "$context engineering=$engineering")
            }
        }
    }

    private fun assertHome(graph: Chart, preview: Boolean = false) = with(graph) {
        val context = "$area engineering=$engineering preview=$preview"
        val expected = if (preview) Node.MAINS else Node.entries
        assertEquals(expected.toSet(), nodes.keys, context)
        assertEquals(Node.MAINS, nodes.keys.filterNot { it.specialty() }, context)
        assertTargets(area, nodes.values.map { it.hit }, context)
        for ((node, p) in nodes) {
            val message = "$context $node $p"
            assertTrue(p.hit.w >= 4 && p.hit.h >= 4, message)
            assertEquals(p.hit, p.target(area, preview), message)
            assertTrue(p.radius > 0 && p.hit.contains(p.x.toDouble(), p.y.toDouble()), message)
            if (node.specialty()) {
                if (p.label.w > 0 && p.label.h > 0) assertTrue(p.hit.encloses(p.label), message)
                continue
            }
            assertTrue(p.hit.x <= p.x - p.radius && p.x + p.radius <= p.hit.right, message)
            assertTrue(p.hit.y <= p.y - p.radius && p.label.y > p.y + p.radius, message)
            assertTrue(p.hit.encloses(p.label) && p.label.cx == p.x, message)
            for (parent in parents.getValue(node)) {
                val from = nodes.getValue(parent)
                if (engineering || node != RING) assertTrue(from.hit.right <= p.hit.x, message)
                else assertTrue(p.hit.right <= from.hit.x, message)
            }
        }
        fun x(n: Node) = nodes.getValue(n).x
        fun y(n: Node) = nodes.getValue(n).y
        assertEquals(y(SMELTING), y(ALLOYS), context)
        assertEquals(y(RECONSTRUCTION), y(SPACETIME), context)
        assertEquals(x(SMELTING), x(RECONSTRUCTION), context)
        assertEquals(x(ALLOYS), x(SPACETIME), context)
        assertTrue(y(SMELTING) < y(SEPARATION) && y(SEPARATION) < y(RECONSTRUCTION), context)
        assertEquals(y(SEPARATION), y(CONFINEMENT), context)
        assertEquals(y(CONFINEMENT), y(RING), context)
        assertTrue(engineering || area.cx == x(RING), context)
        if (!preview) {
            // The arcs cross branch boundaries. Their screen order is independent of prerequisite order.
            for (arc in listOf(upper, lower)) for ((left, right) in arc.zipWithNext())
                assertTrue(x(left) < x(right), "$context $left before $right")
            for (node in upper) assertTrue(y(node) < y(SEPARATION), "$context $node")
            for (node in lower) assertTrue(y(node) > y(SEPARATION), "$context $node")
        }
    }

    @Test fun partialTreeTargetsRequireFourUnitsOnEachAxisButMiniTargetsRequireTheWholeNode() {
        val desk = HelioliftDesk(320, 174)
        val graph = Chart(HelioliftBranchLayout(desk).chart, desk, false)
        for ((node, point) in graph.nodes) {
            val a = point.hit
            assertEquals(a, point.target(a, true), node.name)
            for (n in 0..4) {
                for (cut in listOf(a.copy(w = n), a.copy(x = a.right - n, w = n),
                    a.copy(h = n), a.copy(y = a.bottom - n, h = n), a.copy(w = n, h = n))) {
                    assertEquals(if (n == 4) cut else null, point.target(cut, false), "$node $cut")
                    assertEquals(cut.takeIf { it == a }, point.target(cut, true), "$node $cut")
                }
            }
            assertNull(point.target(a.copy(x = a.right), false), node.name)
            assertNull(point.target(a.copy(y = a.bottom), false), node.name)
        }
    }

    @ParameterizedTest
    @CsvSource("320,174", "427,240", "624,390", "640,400", "1280,800", "360,720", "1280,320")
    fun zoomAndPanClipHitsBeforeTheToolbarAndSidePanels(width: Int, height: Int) {
        val desk = HelioliftDesk(width, height)
        val layout = HelioliftBranchLayout(desk)
        val frame = layout.chart
        for (engineering in listOf(true, false)) {
            val home = Chart(frame, desk, engineering)
            var clipped = 0
            var hidden = 0
            for (factor in listOf(1.0, 1.25, 1.5, 2.0, 2.5)) for (direction in -1..1) {
                val pose = Pose(direction * frame.w * .10, -direction * frame.h * .2, factor)
                val graph = Chart(frame, desk, engineering, pose)
                val context = "$frame engineering=$engineering $pose"
                val centered = Chart(frame, desk, engineering, Pose(0.0, 0.0, factor))
                assertEquals(parents.keys, graph.nodes.keys, context)
                assertEquals(home.stepX * factor, graph.stepX, .001, context)
                assertEquals(home.stepY * factor, graph.stepY, .001, context)
                val active = graph.nodes.mapNotNull { (node, point) ->
                    if (node.specialty()) {
                        // Each arc may have its own scale geometry, but panning moves the entire chart together.
                        val center = centered.nodes.getValue(node)
                        assertEquals(center.x - pose.x * factor, point.x.toDouble(), 1.0, "$context $node")
                        assertEquals(center.y - pose.y * factor, point.y.toDouble(), 1.0, "$context $node")
                    } else {
                        val start = home.nodes.getValue(node)
                        val x = frame.cx + (start.x - frame.cx - pose.x) * factor
                        val y = home.cy + (start.y - home.cy - pose.y) * factor
                        // Both the reference point and its projection have already been rounded to GUI units.
                        val rounding = (factor + 1.0) * .5
                        assertEquals(x, point.x.toDouble(), rounding, "$context $node")
                        assertEquals(y, point.y.toDouble(), rounding, "$context $node")
                    }
                    val hit = point.hit
                    val left = maxOf(hit.x, frame.x)
                    val top = maxOf(hit.y, frame.y)
                    val w = minOf(hit.right, frame.right) - left
                    val h = minOf(hit.bottom, frame.bottom) - top
                    val target = point.target(frame, false)
                    if (w < 4 || h < 4) {
                        assertNull(target, context)
                        hidden++
                    } else {
                        assertEquals(Area(left, top, w, h), target, context)
                        if (target != hit) clipped++
                    }
                    target
                }
                assertTargets(frame, active, context)
                for (target in active) for (fixed in listOfNotNull(layout.bar, layout.rail, layout.detail, layout.legend))
                    assertNull(target.clip(fixed), context)
            }
            assertTrue(clipped > 0 && hidden > 0, "$frame engineering=$engineering")
        }
    }

    @ParameterizedTest
    @CsvSource("320,174", "360,240", "427,240", "440,250", "510,300", "624,390", "960,540", "1280,800")
    fun scrollingTheSixRowPreviewOnlyExposesWholeNodes(width: Int, height: Int) {
        val desk = HelioliftDesk(width, height)
        val grid = HelioliftPlanGrid(desk)
        fun span(start: Int, rows: Int): Area {
            val first = grid.cell(start)
            return first.copy(h = grid.cell(start + rows - 1).bottom - first.y)
        }
        val window = span(2, grid.capacity)
        // Three lines of introduction after the two fixed rows. Wrapping changes the first row.
        for (start in listOf(5, 7)) for (engineering in listOf(true, false)) {
            val original = Chart(span(start, 6), desk, engineering, mini = true)
            assertHome(original, preview = true)
            val seen = mutableSetOf<Node>()
            var partiallyVisible = false
            for (offset in 0..start + 4) {
                val graph = Chart(span(start - offset, 6), desk, engineering, mini = true)
                assertEquals(Node.MAINS, graph.nodes.keys.toList())
                val targets = graph.nodes.mapNotNull { (node, point) ->
                    val before = original.nodes.getValue(node).hit
                    assertEquals(before.copy(y = before.y - offset * grid.pitch), point.hit)
                    val target = point.target(window, true)
                    if (window.encloses(point.hit)) {
                        assertEquals(point.hit, target)
                        seen += node
                    } else {
                        if (point.hit.clip(window) != null) partiallyVisible = true
                        assertNull(target)
                    }
                    target
                }
                assertTargets(window, targets, "$width × $height start=$start offset=$offset")
                if (offset == start - 2) assertEquals(7, targets.size)
                if (offset == start + 4) assertTrue(targets.isEmpty())
            }
            assertTrue(partiallyVisible)
            assertEquals(Node.MAINS.toSet(), seen)
        }
    }

    @Test fun adjacentPhysicalPixelsOnEitherSideOfSharedControlsRemainDistinctAtEveryGuiScale() {
        for ((w, h) in listOf(1279 to 695, 1280 to 720, 1440 to 2560, 2496 to 1560, 2560 to 1600)) {
            for (scale in 1..4) {
                val desk = HelioliftDesk((w + scale - 1) / scale, (h + scale - 1) / scale)
                val layout = HelioliftBranchLayout(desk)
                val context = "$w × $h scale=$scale"
                val neighbors = listOf(layout.projection(0) to layout.projection(1), layout.tool(1) to layout.tool(2))
                for ((left, right) in neighbors) {
                    val pixel = ceil(right.x.toDouble() * w / desk.width - .5)
                    val before = (pixel - .5) * desk.width / w
                    val after = (pixel + .5) * desk.width / w
                    val y = right.cy.toDouble()
                    assertTrue(left.contains(before, y) && !right.contains(before, y), context)
                    assertTrue(right.contains(after, y) && !left.contains(after, y), context)
                    assertFalse(layout.view.contains(after, y), context)
                }
                for (engineering in listOf(true, false)) {
                    val graph = Chart(layout.chart, desk, engineering)
                    assertHome(graph)
                    for ((node, point) in graph.nodes) {
                        val a = point.hit
                        assertPixels(a.x, a.right, w, desk.width, "$context $node x") {
                            a.contains(it, point.y.toDouble())
                        }
                        assertPixels(a.y, a.bottom, h, desk.height, "$context $node y") {
                            a.contains(point.x.toDouble(), it)
                        }
                    }
                }
            }
        }
    }

    private fun assertPixels(from: Int, to: Int, physical: Int, gui: Int, context: String, hit: (Double) -> Boolean) {
        fun firstPixel(edge: Int) = ceil(edge.toDouble() * physical / gui - .5)
        fun center(pixel: Double) = (pixel + .5) * gui / physical
        val first = firstPixel(from)
        val past = firstPixel(to)
        assertFalse(hit(center(first - 1)), context)
        assertTrue(hit(center(first)), context)
        assertTrue(hit(center(past - 1)), context)
        assertFalse(hit(center(past)), context)
    }
}
