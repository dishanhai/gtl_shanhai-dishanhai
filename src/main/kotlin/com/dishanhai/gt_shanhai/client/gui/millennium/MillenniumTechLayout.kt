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

// 星轨和节点始终等比投影。工程图只放宽工序列之间的间距。
private fun WorkbenchArea.chartUnit() = minOf(width / 960.0, height / 810.0)
private fun WorkbenchArea.columnUnit(engineering: Boolean) =
    if (engineering) minOf(width / 960.0, chartUnit() * 2.4) else chartUnit()

/** Screen-space translation, shared by the hit map and its projected chart. */
internal class MillenniumTechCamera {
    var zoom = 1.0
        private set
    var x = 0.0
        private set
    var y = 0.0
        private set

    private var unit = 0.0
    private var columns = 0.0
    data class Bookmark(val zoom: Double, val x: Double, val y: Double, val unit: Double = 0.0, val columns: Double = unit)

    fun bookmark() = Bookmark(zoom, x, y, unit, columns)

    fun restore(view: Bookmark) {
        zoom = view.zoom
        x = view.x
        y = view.y
        unit = view.unit
        columns = view.columns
    }

    fun reset() {
        zoom = 1.0
        x = 0.0
        y = 0.0
        unit = 0.0
        columns = 0.0
    }

    // 保留画面中心对应的图上坐标。列表没有相机，短暂切到列表不能覆盖之前的图幅。
    fun rebase(area: WorkbenchArea, engineering: Boolean) {
        val next = area.chartUnit()
        val nextColumns = area.columnUnit(engineering)
        if (next <= 0.0 || unit == next && columns == nextColumns) return
        val oldX = columns * zoom
        val oldY = unit * zoom
        zoom = zoom.coerceIn(minimum(area), 2.6)
        columns = nextColumns
        unit = next
        move(area, if (oldX > 0.0) x * columns * zoom / oldX else x,
            if (oldY > 0.0) y * unit * zoom / oldY else y)
    }

    fun move(area: WorkbenchArea, dx: Double, dy: Double) {
        unit = area.chartUnit()
        if (columns == 0.0) columns = unit
        val reachX = 960 * columns * zoom * .48
        val reachY = 810 * unit * zoom * .48
        x = dx.coerceIn(-reachX, reachX)
        y = dy.coerceIn(-reachY, reachY)
    }

    fun minimum(area: WorkbenchArea) = (23 / (125 * area.chartUnit())).coerceIn(.70, 1.0)

    fun scale(area: WorkbenchArea, atX: Double, atY: Double, factor: Double) {
        val next = (zoom * factor).coerceIn(minimum(area), 2.6)
        val ratio = next / zoom
        zoom = next
        move(area, x * ratio + (atX - area.x - area.width * .5) * (1 - ratio),
            y * ratio + (atY - area.y - area.height * .5) * (1 - ratio))
    }
}

// 三条支路沿原星轨汇入星核，再由相邻扇区之间的空隙向外展开。
private val starChart = arrayOf(
    arrayOf(480 to 73, 269 to 167, 691 to 167, 480 to 226, 480 to 594, 480 to 719),
    arrayOf(112 to 603, 121 to 351, 300 to 697, 295 to 495, 295 to 333, 90 to 196),
    arrayOf(848 to 603, 660 to 697, 839 to 351, 665 to 495, 665 to 333, 870 to 196)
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
    val header = frame.copy(height = if (wide) (height * 8 / 100).coerceIn(30, 52) else 26)
    private val gutter = if (roomy) 8 else if (wide) 6 else 4
    val heading = header.inset(if (roomy) 4 else 2).copy(x = header.x + gutter, width = header.width - 2 * gutter)
    val titleHeight = if (roomy) 17 else 12
    val tabs = frame.copy(y = header.bottom + gap, height = if (roomy) 22 else 18)
    private val bar = if (wide) (height * 6 / 100).coerceIn(22, 37) else 18
    val bottom = frame.copy(y = frame.bottom - bar, height = bar)
    private val bodyTop = (if (wide) header else tabs).bottom + gap
    val body = frame.copy(y = bodyTop, height = (bottom.y - gap - bodyTop).coerceAtLeast(1))
    val showBranches = branches && !immersive
    val showDetail = (wide || stacked) && inspect && !immersive
    private val side = if (wide) (frame.width * 23 / 100).coerceIn(158, 300) else frame.width
    private val stackedHeight = (body.height * .50).toInt().coerceAtMost(435)
    private val inset = if (wide) gap else 0
    val detail = if (stacked) body.copy(y = body.bottom - stackedHeight, height = stackedHeight)
        else WorkbenchArea(frame.right - side - inset, body.y + inset, side, body.height - 2 * inset)
    val rail = if (wide) body.copy(width = (frame.width * 14 / 100).coerceIn(94, 210))
        else body.copy(height = if (stacked) 24 else 16)
    private val left = if (showBranches && wide) rail.right + gap else body.x
    private val right = if (wide && showDetail) detail.x - gap else body.right
    private val start = if (showBranches && !wide) rail.bottom + gap else body.y
    private val end = if (stacked && showDetail) detail.y - gap else body.bottom
    val canvas = WorkbenchArea(left, start, right - left, (end - start).coerceAtLeast(1))
    private val legendH = if (roomy) 30 else 21
    val legend = if ((wide || canvas.height >= 242) && canvas.width >= 320)
        canvas.copy(y = canvas.bottom - legendH, height = legendH) else null
    val graph = canvas.copy(height = canvas.height - (legend?.height ?: 0))
    val graphical = graph.width >= 300 && graph.height >= 165 && !stacked
    val singlePane = !wide && !stacked
    val atlas = if (wide) MillenniumAtlas(header, bottom, requireNotNull(legend), rail.width, roomy) else null

    // Compact windows retain a second toolbar because a projection switch would displace the search field.
    val projections = tabs.copy(width = (tabs.width * 31 / 100).coerceIn(144, 228))
    private val locateWidth = if (wide) (tabs.width / 5).coerceIn(118, 148) else (tabs.width / 4).coerceIn(58, 124)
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

    // Compact layout only. Desktop camera controls live below the chart.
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

    init { if (graphical) camera.rebase(graph, engineering) }
    val scale = camera.zoom
    val unit = graph.chartUnit() * scale
    private val columns = graph.columnUnit(engineering) * scale
    val centerX = graph.x + graph.width * .5 + camera.x
    val centerY = graph.y + graph.height * .5 + camera.y
    fun projectX(fraction: Double) = centerX + (fraction - .5) * 960 * columns
    fun projectY(fraction: Double) = centerY + (fraction - .5) * 810 * unit
    val lanes = if (filter == '*') "gcs" else filter.toString()

    data class NodeBox(val id: String, val cell: WorkbenchArea, val radius: Int, val callout: WorkbenchArea? = null) {
        val x = cell.x + cell.width / 2
        val y = if (radius > 0) cell.y + radius + 1 else cell.y + cell.height / 2
        val badgeX = x + if (radius < 11) radius else radius * 3 / 4
        val badgeY = y + radius * 2 / 3
    }

    private fun coordinate(id: String): Pair<Int, Int> {
        if (id == "x") return if (engineering) 551 to 388 else 480 to 420
        val row = "gcs".indexOf(id[0])
        val k = id[1].digitToInt() - 1
        if (!engineering) return starChart[row][k]
        val y = 128 + row * 260
        return when (k) {
            0 -> 79 to y
            1 -> 237 to y - 65
            2 -> 237 to y + 65
            3 -> 393 to y
            4 -> 719 to y
            else -> 883 to y
        }
    }

    private val coreIndex = MillenniumTech.nodes().indexOfFirst { it.id() == "x" }

    // 矮而宽的星图将外围十项标注移到轨道两侧。引线跟随星图平移，出界后恢复节点下的短签。
    private fun callout(id: String, cell: WorkbenchArea): WorkbenchArea? {
        if (engineering || unit > .38 || !graph.contains(cell)) return null
        val margin = (graph.width - 960 * unit).toInt() / 2
        val width = minOf(124, margin - 20)
        if (width < 74) return null
        val row = when (id) {
            "g2", "g3" -> 78
            "c6", "s6" -> 211
            "c2", "s3" -> 371
            "c1", "s1" -> 557
            "c3", "s2" -> 723
            else -> return null
        }
        val left = cell.x < centerX
        val edge = 480 * unit + 10
        val x = if (left) centerX - edge - width else centerX + edge
        val y = projectY(row / 810.0)
        return WorkbenchArea(x.roundToInt(), y.roundToInt() - 11, width, 22).takeIf { graph.contains(it) }
    }

    private fun position(id: String, index: Int): NodeBox {
        if (!graphical) {
            // 星核单独占一行，分隔前置研究与后续研究。较矮的列表使用三列。
            val columns = if (graph.height >= 170) 2 else 3
            val rows = 1 + (MillenniumTech.nodes().size - 1) / columns
            val slot = if (index <= coreIndex) index else index + columns - 1
            val row = slot / columns
            val column = slot % columns
            val left = column * graph.width / columns
            val right = if (id == "x") graph.width else (column + 1) * graph.width / columns
            val top = row * graph.height / rows
            val bottom = (row + 1) * graph.height / rows
            return NodeBox(id, WorkbenchArea(graph.x + left, graph.y + top, right - left - 1,
                (bottom - top - 1).coerceAtLeast(1)), 0)
        }
        val (u, v) = coordinate(id)
        // 用最窄的同列间隔约束直径。留出 11 个 GUI 单位的标签和上下各 1 单位的边距。
        val spacing = if (engineering) 130 else 125
        val radius = if (id == "x") (64 * unit).roundToInt().coerceIn(8, 78)
            else minOf((43 * unit).roundToInt(), ((spacing * unit - 13) / 2).toInt()).coerceIn(3, 52)
        val w = ((if (engineering) 151 else 172) * columns).toInt().coerceAtMost(180)
        val h = radius * 2 + 13
        val x = projectX(u / 960.0).roundToInt()
        val y = projectY(v / 810.0).roundToInt()
        val cell = WorkbenchArea(x - w / 2, y - radius - 1, w, h)
        return NodeBox(id, cell, radius, callout(id, cell))
    }

    val allNodes = MillenniumTech.nodes().mapIndexed { i, node -> position(node.id(), i) }
    val nodes = if (filter == '*') allNodes else allNodes.filter { it.id[0] == filter || it.id == "x" }

    fun calloutAt(x: Double, y: Double) = nodes.firstOrNull { it.callout?.contains(x, y) == true }

    // 紧凑投影的默认指针提示会遮住星核。只在两翼实际留出的空行内放置节点提示。
    val nodeHint: WorkbenchArea? by lazy {
        if (!singlePane || !graphical) return@lazy null
        val width = minOf(164, graph.width / 4)
        val obstacles = allNodes.flatMap { listOfNotNull(it.cell, it.callout) }.sortedBy { it.y }
        var best: WorkbenchArea? = null
        for (x in listOf(graph.x + 5, graph.right - width - 5)) {
            var top = graph.y + 3
            fun gap(end: Int) {
                val height = end - top - 2
                if (height >= 14 && height > (best?.height ?: 0))
                    best = WorkbenchArea(x, top + 1, width, height)
            }
            for (box in obstacles) {
                if (box.right <= x || box.x >= x + width || box.y >= graph.bottom - 3) continue
                gap(box.y)
                top = maxOf(top, box.bottom)
            }
            gap(graph.bottom - 3)
        }
        best?.let { it.copy(y = it.y + (it.height - 14) / 2, height = 14) }
    }

    fun move(selected: String, dx: Int, dy: Int): String {
        val from = nodes.singleOrNull { it.id == selected } ?: return nodes.first().id
        val candidates = nodes.filter { (it.x - from.x) * dx + (it.y - from.y) * dy > 0 }
        // 列表不跳过满行星核。筛选工程图后，左右箭头按列经过星核，避免跨过前置节点。
        if (!graphical && dy != 0) return candidates.minWithOrNull(compareBy<NodeBox>(
            { abs(it.y - from.y) }, { abs(it.x - from.x) }))?.id ?: selected
        if (graphical && engineering && filter != '*' && dx != 0) return candidates.minWithOrNull(
            compareBy<NodeBox>({ abs(it.x - from.x) }, { abs(it.y - from.y) }))?.id ?: selected
        return candidates.minByOrNull {
                abs(it.x - from.x) * (if (dx == 0) 3 else 1) + abs(it.y - from.y) * (if (dy == 0) 3 else 1)
            }?.id ?: selected
    }
}
