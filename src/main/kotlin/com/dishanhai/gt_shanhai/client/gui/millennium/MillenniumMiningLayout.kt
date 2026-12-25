package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

internal enum class MiningTab(val key: String) { RUN("run"), ATLAS("atlas"), STORE("store") }

/** Body and controls use GUI pixels, including the minimum 320 × 240 terminal scale. */
internal class MillenniumMiningLayout(val width: Int, val height: Int) {
    val small = width < 560 || height < 340
    val narrow = width < 400
    val gap = if (small) 5 else (height / 50).coerceIn(7, 14)
    val pad = if (small) 6 else (width / 64).coerceIn(10, 20)
    private val side = maxOf(gap, (width - 1090) / 2)
    private val span = width - side * 2
    val header = WorkbenchArea(side, gap, span, if (small) 26 else (height / 13).coerceIn(33, 45))
    val footer = WorkbenchArea(side, height - header.bottom, span, header.height)
    val back = header.copy(x = header.right - if (narrow) 36 else if (small) 56 else 78,
        width = if (narrow) 36 else if (small) 56 else 78).inset(2)
    val name = header.copy(width = if (narrow) 72 else if (small) 100 else minOf(190, span / 4))
    private val tabs = header.copy(x = name.right + gap, width = back.x - name.right - 2 * gap).inset(1)
    fun tab(index: Int) = tabs.section(index, 3, 2)

    val body = WorkbenchArea(side, header.bottom + gap, span, footer.y - header.bottom - gap * 2)
    val panel = body.copy(width = (body.width * .424f).toInt().coerceIn(153, 436))
        .let { it.copy(x = body.right - it.width) }
    val map = body.copy(width = panel.x - body.x - gap)
    val inner = map.inset(pad)
    val line = if (small) 14 else 21
    val mapTitle = inner.copy(height = line)
    val pulseHeight = if (small) 32 else (body.height / 7).coerceIn(42, 67)
    val dial = inner.copy(y = mapTitle.bottom, height = inner.height - line - pulseHeight - 2)
    fun pulse(index: Int) = inner.copy(y = inner.bottom - pulseHeight, height = pulseHeight).section(index, 3, gap)

    val buttons = panel.inset(pad)
    private val bar = if (small) 21 else (body.height / 10).coerceIn(26, 36)
    val primary = buttons.copy(y = buttons.bottom - bar, height = bar)
    private val controls = buttons.copy(height = primary.y - gap - buttons.y)
    fun group(index: Int) = controls.band(index, 5, 2)
    fun choice(group: Int, index: Int): WorkbenchArea {
        val area = group(group)
        val title = minOf(line, area.height / 2)
        return area.copy(y = area.y + title, height = area.height - title).section(index, 3, 2)
    }
    val help = footer.copy(width = if (small) 51 else 86).inset(2)
    val wallet = footer.copy(x = footer.right - minOf(148, span / 4), width = minOf(148, span / 4))
    val hint = footer.copy(x = help.right + gap, width = wallet.x - help.right - gap * 2)
    private val book = inner.copy(y = mapTitle.bottom + gap, height = inner.height - line - gap)
    val columns = when {
        book.width >= 222 -> 9
        book.width >= 168 -> 6
        else -> 5
    }
    fun chart(id: Int) = book.band(id / columns, (26 / columns) + 1, if (small) 2 else 5)
        .section(id % columns, columns, if (small) 2 else 4)
    fun product(index: Int) = book.band(index / 2, 2, gap).section(index % 2, 2, gap)
    val detail = buttons.copy(height = primary.y - gap - buttons.y)
    val confirmation = centered(380, 172)
    val guide = centered(530, 398)
    private fun centered(w: Int, h: Int): WorkbenchArea {
        val fitW = minOf(span, w)
        val fitH = minOf(height - gap * 2, h)
        return WorkbenchArea((width - fitW) / 2, (height - fitH) / 2, fitW, fitH)
    }
}

internal fun WorkbenchArea.section(index: Int, count: Int, space: Int = 0): WorkbenchArea {
    val left = (width + space) * index / count
    val right = (width + space) * (index + 1) / count
    return copy(x = x + left, width = right - left - space)
}

internal fun WorkbenchArea.band(index: Int, count: Int, space: Int = 0): WorkbenchArea {
    val top = (height + space) * index / count
    val bottom = (height + space) * (index + 1) / count
    return copy(y = y + top, height = bottom - top - space)
}
