package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import kotlin.math.abs
import kotlin.math.roundToInt

/** In the single pane, a detail action can take the exact place of the just-clicked node. */
internal class MillenniumChartTap(
    layout: MillenniumTechLayout, private val node: String,
    private val x: Double, private val y: Double, private val time: Long,
) {
    private val graph = layout.graph
    private val engineering = layout.engineering

    fun sameSpot(px: Double, py: Double) = abs(px - x) <= 4 && abs(py - y) <= 4

    fun sameChart(layout: MillenniumTechLayout, id: String) = layout.singlePane && graph == layout.graph &&
        engineering == layout.engineering && node == id

    fun repeats(layout: MillenniumTechLayout, id: String, px: Double, py: Double, now: Long) =
        now - time in 0L until 320L && sameSpot(px, py) && sameChart(layout, id)
}

/** Screen-space translation, shared by the hit map and its projected chart. */
internal class MillenniumTechCamera {
    var zoom = 1.0
        private set
    var x = 0.0
        private set
    var y = 0.0
        private set

    data class Bookmark(val zoom: Double, val x: Double, val y: Double)

    fun bookmark() = Bookmark(zoom, x, y)

    fun restore(view: Bookmark) {
        zoom = view.zoom
        x = view.x
        y = view.y
    }

    fun reset() {
        zoom = 1.0
        x = 0.0
        y = 0.0
    }

    fun move(area: WorkbenchArea, dx: Double, dy: Double) {
        val reach = zoom * .48
        x = dx.coerceIn(-area.width * reach, area.width * reach)
        y = dy.coerceIn(-area.height * reach, area.height * reach)
    }

    fun minimum(area: WorkbenchArea) = (.155 * area.height).let { (23 / it).coerceIn(.70, 1.0) }

    fun scale(area: WorkbenchArea, atX: Double, atY: Double, factor: Double) {
        val next = (zoom * factor).coerceIn(minimum(area), 2.6)
        val ratio = next / zoom
        zoom = next
        move(area, x * ratio + (atX - area.x - area.width * .5) * (1 - ratio),
            y * ratio + (atY - area.y - area.height * .5) * (1 - ratio))
    }
}

private val starChart = arrayOf(
    .50 to .09, .30 to .19, .70 to .19, .50 to .315,
    .08 to .76, .13 to .50, .325 to .86, .31 to .60,
    .92 to .76, .675 to .86, .87 to .50, .69 to .60
)

/** The two views project the same identities. Only a very short viewport needs a list. */
internal class MillenniumTechLayout(
    width: Int, height: Int, val notice: WorkbenchArea?, val filter: Char,
    val engineering: Boolean = false, branches: Boolean = true, inspect: Boolean = true,
    immersive: Boolean = false, camera: MillenniumTechCamera = MillenniumTechCamera(),
) {
    val margin = if (width >= 800 && height >= 420) 10 else 4
    private val top = maxOf(margin, (notice?.bottom ?: 0) + 2)
    val frame = WorkbenchArea(margin, top, width - margin * 2, height - top - margin)
    val deferred = frame.height < 192
    val wide = frame.width >= 600 && frame.height >= 295
    val stacked = !wide && frame.height >= 608 && frame.height > frame.width
    val roomy = wide && frame.height >= 420 && frame.width >= 730
    private val gap = if (roomy) 5 else 3
    val header = frame.copy(height = if (roomy) 36 else 26)
    private val gutter = if (roomy) 8 else if (wide) 6 else 4
    val heading = header.inset(if (roomy) 4 else 2).copy(x = header.x + gutter, width = header.width - 2 * gutter)
    val titleHeight = if (roomy) 16 else 12
    val tabs = frame.copy(y = header.bottom + gap, height = if (roomy) 22 else 18)
    private val bar = if (roomy) 23 else 18
    val bottom = frame.copy(y = frame.bottom - bar, height = bar)
    val body = frame.copy(y = tabs.bottom + gap, height = (bottom.y - tabs.bottom - 2 * gap).coerceAtLeast(1))
    val showBranches = branches && !immersive
    val showDetail = (wide || stacked) && inspect && !immersive
    private val side = if (wide) (frame.width * 23 / 100).coerceIn(158, 300) else frame.width
    private val stackedHeight = (body.height * .50).toInt().coerceAtMost(435)
    val detail = if (stacked) body.copy(y = body.bottom - stackedHeight, height = stackedHeight)
        else body.copy(x = frame.right - side, width = side)
    val rail = if (wide) body.copy(width = (frame.width * 14 / 100).coerceIn(94, 210))
        else body.copy(height = if (stacked) 24 else 16)
    private val left = if (showBranches && wide) rail.right + gap else body.x
    private val right = if (wide && showDetail) detail.x - gap else body.right
    private val start = if (showBranches && !wide) rail.bottom + gap else body.y
    private val end = if (stacked && showDetail) detail.y - gap else body.bottom
    val canvas = WorkbenchArea(left, start, right - left, (end - start).coerceAtLeast(1))
    val legend = if (canvas.height >= 242 && canvas.width >= 320) canvas.copy(y = canvas.bottom - 21, height = 21) else null
    val graph = canvas.copy(height = canvas.height - (legend?.height ?: 0))
    val graphical = graph.width >= 300 && graph.height >= 165 && !stacked
    val singlePane = !wide && !stacked

    // Only the service icons collapse. Both projection names and the route to the next
    // available research keep their own space, including on a single-pane chart.
    val projections = tabs.copy(width = (tabs.width * 31 / 100).coerceIn(144, 228))
    private val locateWidth = if (wide) (tabs.width / 5).coerceIn(118, 148) else (tabs.width / 5).coerceIn(58, 86)
    val locate = tabs.copy(x = tabs.right - locateWidth, width = locateWidth)
    private val serviceWidth = minOf(if (roomy) 288 else 252, locate.x - projections.right - 2 * gutter)
    val services = tabs.copy(x = locate.x - gutter - serviceWidth, width = serviceWidth)
    private fun segment(area: WorkbenchArea, index: Int, count: Int): WorkbenchArea {
        val width = area.width - 4
        val start = width * index / count
        return WorkbenchArea(area.x + 2 + start, area.y + 1, width * (index + 1) / count - start - 1, area.height - 2)
    }
    fun projection(index: Int) = segment(projections, index, 2)
    fun service(index: Int) = segment(services, index, 3)

    // Readouts, chart visibility, camera and preferences share one centred strip.
    // Subtract the fixed icon targets first so that the scale readout never drifts.
    private val iconWidth = if (roomy) 26 else 22
    private val toolGap = if (roomy) 6 else 4
    private val viewCount = if (graphical) 3 else 2
    private val fixed = 8 + viewCount * toolGap + 5 * iconWidth +
        if (graphical) iconWidth + 2 * bar + 36 else 0
    private val viewWidth = minOf(if (roomy) 65 else 58, (bottom.width - fixed) / viewCount)
    private val trayWidth = fixed + viewCount * viewWidth
    val tray = bottom.copy(x = bottom.x + (bottom.width - trayWidth) / 2, width = trayWidth)
    private fun tool(x: Int, width: Int) = WorkbenchArea(x, tray.y + 1, width, tray.height - 2)
    fun readout(index: Int) = tool(tray.x + 4 + iconWidth * index, iconWidth)
    fun view(index: Int) = tool(tray.x + 4 + 2 * iconWidth + toolGap + viewWidth * index, viewWidth)
    private val settingsX = tray.right - 4 - 3 * iconWidth
    fun setting(index: Int) = tool(settingsX + iconWidth * index, iconWidth)
    val zoomIn = tool(settingsX - toolGap - bar, bar)
    val zoomLabel = tool(zoomIn.x - 36, 36)
    val zoomOut = tool(zoomLabel.x - bar, bar)
    val fit = tool(zoomOut.x - iconWidth, iconWidth)

    val scale = camera.zoom
    val centerX = graph.x + graph.width * .5 + camera.x
    val centerY = graph.y + graph.height * .5 + camera.y
    fun projectX(fraction: Double) = centerX + (fraction - .5) * graph.width * scale
    fun projectY(fraction: Double) = centerY + (fraction - .5) * graph.height * scale
    val lanes = if (filter == '*') "gcs" else filter.toString()

    data class NodeBox(val id: String, val cell: WorkbenchArea, val radius: Int) {
        val x = cell.x + cell.width / 2
        val y = if (radius > 0) cell.y + radius + 1 else cell.y + cell.height / 2
    }

    private fun coordinate(id: String): Pair<Double, Double> {
        if (id == "x") return if (engineering) .9 to .47 else .5 to .51
        val row = "gcs".indexOf(id[0])
        val k = id[1].digitToInt() - 1
        if (!engineering) return starChart[4 * row + k]
        val y = .155 + row * .315
        return when (k) {
            0 -> .09 to y
            1 -> .35 to y - .08
            2 -> .35 to y + .08
            else -> .60 to y
        }
    }

    private fun position(id: String, index: Int): NodeBox {
        if (!graphical) {
            val h = (graph.height / 7).coerceAtLeast(1)
            val w = graph.width / 2
            return NodeBox(id, WorkbenchArea(graph.x + index % 2 * w, graph.y + index / 2 * h,
                (if (index == 12) graph.width else w) - 1, (h - 1).coerceAtLeast(1)), 0)
        }
        val (u, v) = coordinate(id)
        val spacing = if (engineering) .155 else .195
        // Reserve the unscaled text line first. The two adjacent vertical radii
        // are equal in the engineering view, and 1 : 1.25 at the star's core.
        val diameter = if (engineering) 2.0 else 2.25
        val base = minOf((graph.height * spacing * scale - 13) / diameter, graph.width * .041 * scale, 29 * scale)
        val radius = (base * (if (id == "x") 1.25 else 1.0)).toInt().coerceIn(3, 52)
        val w = (graph.width * .155 * scale).toInt().coerceAtMost(180)
        val h = radius * 2 + 13
        val x = projectX(u).roundToInt()
        val y = projectY(v).roundToInt()
        return NodeBox(id, WorkbenchArea(x - w / 2, y - radius - 1, w, h), radius)
    }

    val allNodes = MillenniumTech.nodes().mapIndexed { i, node -> position(node.id(), i) }
    val nodes = if (filter == '*') allNodes else allNodes.filter { it.id[0] == filter || it.id == "x" }

    fun move(selected: String, dx: Int, dy: Int): String {
        val from = nodes.singleOrNull { it.id == selected } ?: return nodes.first().id
        return nodes.filter { (it.x - from.x) * dx + (it.y - from.y) * dy > 0 }
            .minByOrNull {
                abs(it.x - from.x) * (if (dx == 0) 3 else 1) + abs(it.y - from.y) * (if (dy == 0) 3 else 1)
            }?.id ?: selected
    }
}
