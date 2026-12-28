package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanGrid.Area
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchArea
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchCamera
import kotlin.math.roundToInt

/** Fixed actions surround the chart. At small GUI sizes only the capacity rail folds into the footer. */
internal class HelioliftBranchLayout(val desk: HelioliftDesk) {
    private fun u(n: Int) = desk.u(n)
    private val w = desk.width
    private val h = desk.height
    private val pad = desk.margin
    val inset = u(if (desk.narrow) 5 else 8)
    val wide = w >= u(550) && h >= u(291)
    val compact = h < u(214) || w < u(385)
    val top = Area(0, 0, w, u(if (wide) 34 else if (compact) 22 else 27))
    val bottom = Area(0, h - u(if (wide) 23 else 21), w, u(if (wide) 23 else 21))
    private val gap = u(if (wide) 7 else 4)
    private val start = top.bottom + gap
    private val height = bottom.y - start - gap
    private val railWidth = (w * .164).roundToInt().coerceIn(u(94), u(148))
    private val rightWidth = (w * if (wide) .27 else .33).roundToInt()
        .coerceIn(u(if (wide) 154 else 106), u(228))
    val rail = if (wide) Area(pad, start, railWidth, height) else null
    val detail = Area(w - pad - rightWidth, start, rightWidth, height)
    private val left = rail?.let { it.right + gap } ?: pad
    val bar = Area(left, start, detail.x - gap - left, u(if (wide) 20 else 16))
    private val routeH = u(if (wide) 20 else 16)
    val legend = if (height >= u(165)) Area(left, detail.bottom - routeH, bar.w, routeH) else null
    val route = legend ?: Area(left, bottom.cy - routeH / 2, bar.w, routeH)
    val chart = Area(left, bar.bottom + u(1), bar.w, (legend?.y ?: detail.bottom) - bar.bottom - u(1))
    private val actionHeight = u(if (wide) 21 else if (compact) 15 else 17)
    val expand = if (rail != null)
        Area(rail.x + inset, rail.bottom - inset - actionHeight, rail.w - inset * 2, actionHeight)
    else Area(detail.x, bottom.cy - actionHeight / 2, detail.w, actionHeight)
    val action = Area(detail.x + inset, detail.bottom - inset - actionHeight, detail.w - inset * 2, actionHeight)
    val secondary = action.copy(y = action.y - actionHeight - u(3))
    val tools = u(if (wide) 18 else 15)
    val zoomBar = Area(bar.right - tools * 3 - u(if (wide) 32 else 24), bar.cy - tools / 2,
        tools * 3 + u(if (wide) 32 else 24), tools)
    val projectionWidth = minOf(u(81), (zoomBar.x - bar.x - u(4)) / 2)

    fun projection(index: Int) = Area(bar.x + projectionWidth * index, bar.y, projectionWidth, bar.h)
    fun tool(index: Int) = Area(if (index == 0) zoomBar.x else zoomBar.right - (3 - index) * tools,
        zoomBar.y, tools, tools)

    /** The terminal can also show a small, non-zooming diagram before the owner binds this station. */
    data class Point(val x: Int, val y: Int, val radius: Int, val label: Area, val hit: Area) {
        fun target(clip: Area, mini: Boolean): Area? =
            hit.clip(clip)?.takeIf { (!mini || it == hit) && it.w >= 4 && it.h >= 4 }
    }
    class Chart(
        val area: Area, d: HelioliftDesk, val engineering: Boolean,
        pose: StellarResearchCamera.Pose = HOME, val mini: Boolean = false
    ) {
        val zoom = pose.scale
        val size = if (area.w >= d.u(310) && area.h >= d.u(172)) 10 else 8
        private val stride = area.w / 5.0
        private val pitch = area.h / 5.0
        val labelHeight = if (!mini && pitch < d.u(21)) 0 else d.u(size + 2)
        private val gap = if (labelHeight == 0) 1 else d.u(2)
        private val half = minOf(d.u(45), (stride * .47).toInt())
        private val base = if (mini) minOf(d.u(27), (stride * .307).roundToInt(),
            (area.h - labelHeight - d.u(8)) / 8).coerceAtLeast(5)
        else minOf(d.u(23), (stride * .304).toInt(), ((pitch - labelHeight - gap - 1) * .47).toInt())
            .coerceAtLeast(4)
        private val lift = if (mini) (area.h - labelHeight - d.u(4)) * .5 - base * 1.36 else pitch
        val stepX = stride * zoom
        val stepY = lift * zoom
        val cx = area.cx - pose.x * zoom
        val cy = area.cy - pose.y * zoom - labelHeight * .5
        // The two outer arcs trace the hot and cold routes. Keep ordering independent of the saved node ids.
        private val branchStep = area.w / 7.0
        private val arch = if (engineering) .0 else minOf(pitch * .14, maxOf(.0, pitch - labelHeight - gap - 2 * base))
        private val smallRadius = minOf((base * .68).roundToInt().coerceAtLeast(4), (branchStep * .32).toInt())
        val nodes: Map<Node, Point> = (if (mini) Node.MAINS else Node.entries).associateWith { node ->
            val col = when (node) {
                SEPARATION -> -2
                SMELTING, RECONSTRUCTION -> -1
                ALLOYS, SPACETIME -> if (engineering) 0 else 1
                CONFINEMENT -> if (engineering) 1 else 2
                RING -> if (engineering) 2 else 0
                else -> (if (node in UPPER) UPPER else LOWER).indexOf(node) - 3
            }
            val row = when (node) {
                SEPARATION, CONFINEMENT, RING -> .0
                SMELTING, ALLOYS -> -lift
                RECONSTRUCTION, SPACETIME -> lift
                else -> (2 * lift - arch * col * col / 9.0) * if (node in UPPER) -1 else 1
            }
            val x = (cx + col * if (node.specialty()) branchStep * zoom else stepX).roundToInt()
            val y = (cy + row * zoom).roundToInt()
            val radius = when {
                node.specialty() -> smallRadius.toDouble()
                node == RING && !engineering -> base * if (mini) 1.16 else 1.19
                else -> base.toDouble()
            }
            val r = (radius * zoom).roundToInt()
            val hw = ((if (node.specialty()) minOf(d.u(44), (branchStep * .47).toInt()) else half) * zoom).toInt()
            val label = Area(x - hw, y + r + gap, hw * 2, labelHeight)
            Point(x, y, r, label, Area(label.x, y - r, label.w, label.bottom - (y - r)))
        }
    }

    val view = ResearchArea(chart.x.toDouble(), chart.y.toDouble(), chart.right.toDouble(), chart.bottom.toDouble())

    companion object {
        private val UPPER = listOf(ION_SORT, CERAMICS, MICROFAB, SUPERCONDUCTOR, PHOTONICS, PLASMA, PULSAR)
        private val LOWER = listOf(ISOTOPE, CRYOGENICS, CRYSTAL, GRAVITY, WORMHOLE, SINGULARITY, COSMOGENESIS)
        val HOME = StellarResearchCamera.Pose(0.0, 0.0, 1.0)
        /** Same ancestry for both projections. The highlighted path must include both arms of a merge. */
        fun ancestry(selected: Node): Int {
            var bits = selected.bit()
            for (node in Node.entries.asReversed()) if (node.finished(bits))
                for (parent in node.parents()) bits = bits or parent.bit()
            return bits
        }
    }
}

/** Local planning only. Count a shared ancestor once, even where two branches converge. */
internal class HelioliftRoute(val goal: Node, capacity: Int, completed: Int) {
    val path = HelioliftBranchLayout.ancestry(goal)
    private val pending = path and completed.inv()
    val total = path.countOneBits()
    val left = pending.countOneBits()
    val done = total - left
    val slots = Node.entries.sumOf { node -> if (node.finished(pending)) beams.getValue(node) else 0 }
    // Choose among nodes whose prerequisites are complete. Prefer sample-free separation,
    // then the matrix supply line once the second milestone is open.
    val next = Node.entries.asSequence().filter { it.finished(pending) && it.available(it.slots(), completed) }
        .minByOrNull { node ->
            when {
                capacity < node.slots() -> 100 + node.slots()
                node == Node.ION_SORT -> 0
                node == Node.RECONSTRUCTION -> 1
                else -> node.slots()
            }
        }

    companion object {
        val recipes = Node.entries.associateWith { it.recipes() }
        private val beams = recipes.mapValues { it.value.first().beams() }
    }
}
