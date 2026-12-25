package com.dishanhai.gt_shanhai.client.gui.millennium

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.PI

class MillenniumTechProjectionTest {
    private fun MillenniumTechLayout.node(id: String) = allNodes.single { it.id == id }

    @Test
    fun compactOrbitLabelsHaveDistinctVisibleTargetsEvenAfterPanningAndFiltering() {
        val camera = MillenniumTechCamera()
        fun chart(filter: Char = '*') = MillenniumTechLayout(480, 270, null, filter, camera = camera)
        val start = chart()
        assertEquals(10, start.allNodes.count { it.callout != null })
        assertEquals(5, start.allNodes.count { it.callout != null && it.x < start.centerX })
        fun verify(layout: MillenniumTechLayout) {
            for (node in layout.allNodes) {
                val label = node.callout ?: continue
                assertTrue(layout.graph.contains(label))
                assertTrue(label.width >= 74)
                for (other in layout.allNodes) {
                    assertFalse(other.cell.overlaps(label), "$label with $other")
                    if (other != node) assertFalse(other.callout?.overlaps(label) == true)
                }
                val target = layout.calloutAt(label.x + label.width * .5, label.y + label.height * .5)
                assertEquals(node.takeIf { it in layout.nodes }, target)
            }
        }
        verify(start)
        verify(chart('c'))
        camera.scale(start.graph, start.centerX, start.centerY, .1)
        verify(chart())
        camera.move(start.graph, 27.0, -8.0)
        verify(chart('s'))
        camera.scale(start.graph, start.centerX, start.centerY, 8.0)
        assertTrue(chart().allNodes.none { it.callout != null })
        camera.reset()
        assertEquals(start.allNodes, chart().allNodes)
    }

    @Test
    fun compactHoverReadoutFitsBetweenLabelsAndKeepsTheCoreClear() {
        val camera = MillenniumTechCamera()
        fun chart(engineering: Boolean = false) = MillenniumTechLayout(480, 270, null, '*', engineering, camera = camera)
        val start = chart()
        assertTrue(requireNotNull(start.nodeHint).width >= 110)
        for (engineering in listOf(false, true)) {
            camera.reset()
            for (step in 0..6) {
                val layout = chart(engineering)
                val slot = layout.nodeHint
                if (slot != null) {
                    assertTrue(layout.graph.contains(slot))
                    assertTrue(slot.height >= 14)
                    for (node in layout.allNodes) {
                        assertFalse(slot.overlaps(node.cell), "$slot overlaps $node")
                        assertFalse(node.callout?.overlaps(slot) == true, "$slot overlaps $node")
                    }
                }
                camera.scale(layout.graph, layout.centerX, layout.centerY, 1.16)
                camera.move(layout.graph, step * 8.0, step * -6.0)
            }
        }
    }

    @Test
    fun engineeringColumnsUseSpareWidthWithoutStretchingIconsOrMovingTheWheelAnchor() {
        val camera = MillenniumTechCamera()
        fun chart() = MillenniumTechLayout(480, 270, null, '*', engineering = true, camera = camera)
        val start = chart()
        assertTrue(start.node("g6").x - start.node("g1").x > start.graph.width * .80)
        assertTrue(start.node("g5").cell.width >= 70)
        assertTrue(start.allNodes.none { it.callout != null })
        val x = start.projectX(.74)
        val y = start.projectY(.36)
        camera.scale(start.graph, x, y, 1.16)
        val zoomed = chart()
        assertEquals(x, zoomed.projectX(.74), .001)
        assertEquals(y, zoomed.projectY(.36), .001)
        assertTrue(zoomed.node("g5").radius < zoomed.node("g5").cell.width / 5)
    }

    @Test
    fun atlasMaintainsAspectRatioAndMirroredBranchesWhenSidePanelsMove() {
        for (immersive in listOf(false, true)) {
            val a = MillenniumTechLayout(640, 360, null, '*', immersive = immersive)
            val unit = minOf(a.graph.width / 960.0, a.graph.height / 810.0)
            assertEquals(a.centerX, a.node("x").x.toDouble(), .501)
            assertEquals(a.centerY + 15 * unit, a.node("x").y.toDouble(), .501)
            assertEquals(a.centerY - 332 * unit, a.node("g1").y.toDouble(), .501)
            for ((left, right) in listOf("g2" to "g3", "c1" to "s1", "c2" to "s3", "c3" to "s2", "c4" to "s4",
                "c5" to "s5", "c6" to "s6")) {
                assertEquals(a.node(left).y, a.node(right).y)
                assertEquals(a.centerX, (a.node(left).x + a.node(right).x) * .5, .501)
            }
            assertEquals(736 * unit, (a.node("s1").x - a.node("c1").x).toDouble(), 1.001)
            assertEquals("g5", a.move("x", 0, 1))
            assertEquals("g6", a.move("g5", 0, 1))
        }
    }

    @Test
    fun everyVisibleNodeIsReachableWithArrowsFromTheCoreAndBack() {
        val directions = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        for ((w, h) in listOf(320 to 240, 390 to 1334, 480 to 270, 640 to 360, 960 to 540, 1920 to 1080))
            for (line in listOf(false, true)) for (branch in "*gcs") {
                val chart = MillenniumTechLayout(w, h, null, branch, line)
                val ids = chart.nodes.map { it.id }.toSet()
                val links = ids.associateWith { id -> directions.map { (dx, dy) -> chart.move(id, dx, dy) } }
                fun reachable(reverse: Boolean): Set<String> {
                    val visited = mutableSetOf("x")
                    val todo = ArrayDeque<String>()
                    todo.add("x")
                    while (todo.isNotEmpty()) {
                        val at = todo.removeFirst()
                        val targets = if (reverse) ids.filter { at in links.getValue(it) } else links.getValue(at)
                        for (next in targets) if (visited.add(next)) todo.add(next)
                    }
                    return visited
                }
                assertEquals(ids, reachable(false), "$w × $h / $branch / $line")
                assertEquals(ids, reachable(true), "$w × $h / $branch / $line")
                if (line && chart.graphical && branch != '*') {
                    assertEquals("x", chart.move(branch + "4", 1, 0))
                    assertEquals(branch + "5", chart.move("x", 1, 0))
                    assertEquals(branch + "6", chart.move(branch + "5", 1, 0))
                }
            }
    }

    @Test
    fun resizingAndRestoringAFocusedChartRetainsItsWorldCenterThroughListMode() {
        for (engineering in listOf(false, true)) {
            val camera = MillenniumTechCamera()
            fun view(w: Int, h: Int, full: Boolean = false) =
                MillenniumTechLayout(w, h, null, 'c', engineering, immersive = full, camera = camera)
            val start = view(1920, 1080)
            val source = start.node("c1")
            camera.scale(start.graph, start.centerX, start.centerY, 1.42)
            camera.move(start.graph, (start.centerX - source.x) * camera.zoom, (start.centerY - source.y) * camera.zoom)
            val bookmark = camera.bookmark()
            fun verify(chart: MillenniumTechLayout) {
                assertTrue(chart.graphical)
                val node = chart.node("c1")
                val area = chart.graph
                assertTrue(area.contains(node.cell), "$node outside $area")
                assertEquals(area.x + area.width * .5, node.x.toDouble(), 1.5)
                assertEquals(area.y + area.height * .5, node.y.toDouble(), 1.5)
                assertEquals(1.42, chart.scale)
            }
            verify(view(640, 360))
            val beforeList = camera.bookmark()
            assertFalse(view(427, 240).graphical)
            assertEquals(beforeList, camera.bookmark())
            verify(view(480, 270))
            verify(view(960, 540, true))
            camera.reset()
            camera.restore(bookmark)
            verify(view(640, 360))
        }
    }

    @Test
    fun minimumZoomRechecksSmallScreensWithoutOverlappingHitAreas() {
        for (engineering in listOf(false, true)) {
            val camera = MillenniumTechCamera()
            fun view(w: Int, h: Int) = MillenniumTechLayout(w, h, null, '*', engineering, camera = camera)
            val wide = view(1280, 720)
            camera.scale(wide.graph, wide.centerX, wide.centerY, .01)
            assertEquals(.7, camera.zoom)
            val compact = view(480, 270)
            assertEquals(camera.minimum(compact.graph), compact.scale)
            for (step in 0..12) {
                camera.move(compact.graph, step * .17, -step * .41)
                val nodes = view(480, 270).allNodes
                for ((i, node) in nodes.withIndex()) {
                    assertTrue(node.cell.bottom - node.y - node.radius >= 11)
                    for (other in nodes.drop(i + 1))
                        assertFalse(node.cell.overlaps(other.cell), "$node overlaps $other")
                }
            }
        }
    }

    @Test
    fun spindleMakesOneSlowTurnAndRespectsMotionSettings() {
        fun angle(ms: Long) = requireNotNull(MillenniumChartLight.frame(ms, false, false)).spindleAngle
        assertEquals(PI, angle(29_000), .00001)
        assertEquals(angle(1_000), angle(59_000), .00001)
        assertEquals(null, MillenniumChartLight.frame(1_000, true, false))
        assertEquals(null, MillenniumChartLight.frame(1_000, false, true))
    }
}
