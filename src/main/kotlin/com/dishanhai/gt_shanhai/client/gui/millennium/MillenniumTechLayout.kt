package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import kotlin.math.abs

/** Every node has one hit area shared by pointer handling, focus and drawing. */
internal class MillenniumTechLayout(width: Int, height: Int, notice: WorkbenchArea?, val filter: Char) {
    val margin = if (width >= 800 && height >= 420) 12 else 5
    private val top = maxOf(margin, (notice?.bottom ?: 0) + 2)
    val frame = WorkbenchArea(margin, top, width - margin * 2, height - top - margin)
    val deferred = frame.height < 192
    val wide = frame.width >= 588 && frame.height >= 322
    val roomy = wide && frame.height >= 420 && frame.width >= 730
    val header = frame.copy(height = if (roomy) 31 else 22)
    val bottom = frame.copy(y = frame.bottom - header.height, height = header.height)
    val body = frame.copy(y = header.bottom + 4, height = (bottom.y - header.bottom - 8).coerceAtLeast(1))
    private val side = if (wide) (frame.width * 28 / 100).coerceIn(184, 314) else frame.width
    val detail = body.copy(x = frame.right - side, width = side)
    val tabs = body.copy(width = if (wide) detail.x - margin - frame.x else frame.width,
        height = if (roomy) 23 else 17)
    val graph = tabs.copy(y = tabs.bottom + 3, height = (body.bottom - tabs.bottom - 3).coerceAtLeast(1))
    val model = if (wide) {
        val side = minOf(graph.width / 4, if (roomy) graph.height * 38 / 100 else graph.height / 3)
        WorkbenchArea(graph.x, graph.y + (graph.height - side) / 2 - 8, side, side)
    } else null
    private val step = (graph.height / 6).coerceAtLeast(1)
    private val radius = minOf((step - 16) / 2, graph.width / 26).coerceIn(9, 28)
    val lanes = if (filter == '*') "gcs" else filter.toString()
    data class NodeBox(val id: String, val cell: WorkbenchArea, val radius: Int) {
        val x = cell.x + cell.width / 2
        val y = if (radius > 0) cell.y + radius + 1 else cell.y + cell.height / 2
    }

    fun lane(index: Int) = graph.y + ((index * 2 + 1) * graph.height / (2 * lanes.length))
    fun group(index: Int) = graph.copy(y = graph.y + index * 3 * rowHeight,
        width = labelWidth - 4, height = rowHeight * if (index == lanes.length) 1 else 3)
    private val labelWidth = (graph.width / 5).coerceIn(60, 110)
    private val rowHeight = (graph.height / (lanes.length * 3 + 1)).coerceAtMost(34)

    val nodes = MillenniumTech.nodes().mapNotNull { node ->
        val id = node.id()
        val branch = lanes.indexOf(id[0])
        val end = id == "x"
        if (!end && branch < 0) return@mapNotNull null
        val part = if (end) 5 else id[1].digitToInt()
        if (wide) {
            val row = if (end) graph.y + graph.height / 2 else lane(branch)
            val half = graph.height / (4 * lanes.length)
            val dy = when (part) { 2 -> -half; 3 -> half; else -> 0 }
            val col = when (part) { 1 -> 32; 2, 3 -> 50; 4 -> 69; else -> 90 }
            val r = if (end) radius + 3 else radius
            val w = graph.width * 17 / 100
            val h = r * 2 + 14
            NodeBox(id, WorkbenchArea(graph.x + graph.width * col / 100 - w / 2,
                row + dy - h / 2, w, h), r)
        } else {
            val row = when (part) { 1 -> 0; 2, 3 -> 1; 4 -> 2; else -> 0 }
            val span = graph.width - labelWidth
            val left = graph.x + labelWidth + if (part == 3) span / 2 + 1 else 0
            val right = if (part == 2) graph.right - span / 2 - 1 else graph.right
            NodeBox(id, WorkbenchArea(left, group(if (end) lanes.length else branch).y + rowHeight * row,
                right - left, rowHeight - 1), 0)
        }
    }

    fun move(selected: String, dx: Int, dy: Int): String {
        val from = nodes.singleOrNull { it.id == selected } ?: return nodes.first().id
        return nodes.filter { (it.x - from.x) * dx + (it.y - from.y) * dy > 0 }
            .minByOrNull {
                abs(it.x - from.x) * (if (dx == 0) 3 else 1) + abs(it.y - from.y) * (if (dy == 0) 3 else 1)
            }?.id ?: selected
    }
}
