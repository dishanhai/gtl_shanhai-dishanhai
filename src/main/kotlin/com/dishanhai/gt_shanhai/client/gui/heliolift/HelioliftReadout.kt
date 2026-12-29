package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import com.dishanhai.gt_shanhai.client.gui.heliolift.StationPage.*
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.gui.tooltip.HelioliftTooltip
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import java.util.Locale
import kotlin.math.roundToInt

internal fun Reading.pathStatus(i: Int): Component = if (!mounted()) label("unmounted")
    else label("status." + channels()[i].status().name.lowercase(Locale.ROOT))

internal fun Reading.pathSummary(i: Int) = label("channel", i + 1, pathStatus(i))

internal fun Reading.summary(): Component {
    val known = channels().size - unknown()
    return if (!mounted() || known <= 0) label("pending") else plain("${clear()} / $known")
}

internal fun Reading.firstFault() = channels().firstFault()

internal enum class ScanTone { FAULT, SCANNING, PARTIAL, MATCHED }

internal data class ScanNotice(val text: Component, val tone: ScanTone)

/** Resolve text and priority together. A blocked beam can coexist with a complete block match. */
internal fun Reading.scanNotice(pass: Scan): ScanNotice {
    val fault = firstFault()
    return when {
        fault >= 0 -> ScanNotice(pathSummary(fault), ScanTone.FAULT)
        !mounted() -> ScanNotice(label("unmounted"), ScanTone.FAULT)
        pass.mismatched() > 0 -> ScanNotice(label("different"), ScanTone.FAULT)
        !pass.complete() -> ScanNotice(label("inProgress"), ScanTone.SCANNING)
        pass.unloaded() > 0 || unknown() > 0 -> ScanNotice(label("partial"), ScanTone.PARTIAL)
        else -> ScanNotice(label("complete"), ScanTone.MATCHED)
    }
}

/** Instrument readings and narration share the same measurements, including off-screen rows. */
internal class HelioliftReadout(
    private val c: HelioliftCanvas, private val page: StationPage, private val layout: HelioliftLayout,
    private val scroll: Int, private val interactive: Boolean, intro: Component, private val beamHover: Int = -1
) {
    private val d = c.d
    private val g = c.g
    private val x = d.left
    private val w = d.span
    private val p = c.palette
    private val compact = d.compact
    private val rowSize = d.rowSize
    private val rowGap = d.rowGap - if (page == PLAN) 2 else 0
    private var clipTop = d.body
    private var y = d.body
    val spoken = intro.copy()
    private fun u(n: Int) = d.u(n)
    private fun visible(h: Int) = y + h > clipTop && y < d.foot
    private fun fits(h: Int) = y >= clipTop && y + h <= d.foot
    private fun pos(at: BlockPos) = plain(at.toShortString())
    private fun say(v: Component) {
        spoken.append(v).append(". ")
    }

    fun draw(reading: Reading?, pass: Scan?, channel: Int, content: HelioliftReadout.() -> Unit): Int {
        c.pane(d.paneX, d.railTop, d.paneWidth, d.foot - d.railTop)
        when (page) {
            SITE -> {
                val site = checkNotNull(reading)
                say(label("paths").append(" ").append(site.summary()))
                channels(site)
                if (d.pinMeter) meter(checkNotNull(pass))
            }
            PATHS -> channels(checkNotNull(reading), channel)
            else -> Unit
        }
        clipTop = d.detailTop(page)
        val area = d.foot - clipTop
        y = clipTop - scroll + (if (page == PATHS) d.pad else 0)
        // The glass and pinned controls are outside the scrolling text clip.
        g.flush()
        g.enableScissor(d.split, clipTop, d.width, d.foot)
        try {
            content()
        } finally {
            g.flush()
            g.disableScissor()
        }
        val limit = (y + scroll - d.foot + if (page == SITE) 0 else d.pad).coerceAtLeast(0)
        if (limit > 0 && area >= u(15)) scrollIndicator(area, scroll, limit)
        return limit
    }

    private fun scrollIndicator(area: Int, scroll: Int, limit: Int) {
        val thumb = (area * area / (area + limit)).coerceIn(u(9), area - u(6))
        val at = clipTop + (area - thumb) * scroll.coerceIn(0, limit) / limit
        // Keep the scroll indicator in the outer margin, clear of the glass edge.
        val rail = d.paneX + d.paneWidth + (d.margin - u(1)) / 2
        g.fill(rail, clipTop, rail + 1, d.foot, p.edge)
        g.fill(rail, at, rail + u(1), at + thumb, if (p.contrast) p.text else p.dim)
    }

    data class Target(val action: Action, val line: Int, val message: Component)
    data class Viewport(val offset: Int, val limit: Int, val targets: List<Target>)
    private data class Printed(
        val row: Row, val text: FormattedCharSequence? = null, val next: Boolean = false,
        val figure: Int = 0, val size: Int = 0
    )

    /** A measured line is the unit of clipping, scrolling, focus and mouse capture. */
    fun drawProduction(reading: Reading, channel: Int, section: Section, ready: Boolean,
                       rows: List<Row>, offset: Int, reveal: Action?): Viewport {
        say(production("source.localBeams").append(" ").append(reading.summary()))
        c.pane(d.paneX, d.railTop, d.paneWidth, d.foot - d.railTop)
        channels(reading, if (page == PATHS) channel else -1, true)
        val top = d.channelEnd(page)
        val header = if (ready) production("source.server").append(" · ").append(production(section.key))
            else production("source.production").append(" · ").append(production("source.readOnly"))
        val inset = if (ready) d.button + u(3) else u(2)
        var room = w - 2 * inset
        if (ready) {
            val idx = plain((section.index + 1).toString() + "/" + section.count)
            val counter = c.width(idx, rowSize, Role.FIGURE) + u(1)
            room -= counter + u(3)
            c.center(idx, d.right - inset - counter, top, counter, d.button, rowSize, p.dim, Role.FIGURE)
        }
        val caption = if (ready && c.width(header, rowSize) > room)
            production("source.shortServer").append(" · ").append(production(section.key)) else header
        c.text(caption, x + inset, top + (d.button - u(rowSize)) / 2 + 1, room, rowSize, p.text)
        say(header)
        g.fill(x, top + d.button, d.right, top + d.button + 1, p.edge)
        val lines = mutableListOf<Printed>()
        val targets = mutableListOf<Target>()
        val edge = u(2)
        for (row in rows) {
            val key = row.action
            val at = lines.size
            val left = edge + if (key == null) 0 else u(6)
            val space = w - edge - left
            val value = row.value
            val size = if (at == 0 && row.tone == Tone.EMPHASIS) rowSize + 2 else rowSize
            if (key != null) targets += Target(key, at, row.message())
            val nameWidth = c.width(row.name, rowSize)
            val figure = if (value != null) c.width(value, size, Role.FIGURE) + 1 else 0
            if (value != null && nameWidth + u(4) + figure <= space) {
                lines += Printed(row, figure = figure, size = size)
            } else {
                fun wrap(v: Component) {
                    for (part in c.letters.wrap(c.font, v, space, u(rowSize)))
                        lines += Printed(row, part, lines.size != at)
                }
                wrap(row.name)
                if (value != null) wrap(value)
            }
        }
        val capacity = d.productionRows(page)
        val limit = (lines.size - capacity).coerceAtLeast(0)
        var first = offset.coerceIn(0, limit)
        if (reveal != null) targets.firstOrNull { it.action == reveal }?.let { target ->
            // Measure the actual wrapped rows. A selected account can be on screen
            // while every one of its newly revealed values is still below the fold.
            val line = target.line
            var end = line + 1
            val expanded = lines.getOrNull(line)?.row?.selected == true
            while (end < lines.size && (lines[end].next || expanded && lines[end].row.action == null)) end++
            first = d.productionOffset(page, first, limit, line, end)
        }
        clipTop = d.productionTop(page)
        g.flush()
        g.enableScissor(d.split, clipTop, d.width, d.foot)
        try {
            var previous: Row? = null
            for (i in first until minOf(lines.size, first + capacity)) {
                val line = lines[i]
                val row = line.row
                if (row !== previous) say(row.message())
                previous = row
                y = d.productionY(page, i - first)
                val color = when (row.tone) {
                    Tone.NORMAL -> p.text
                    Tone.MUTED -> p.dim
                    Tone.EMPHASIS -> p.accent
                    Tone.CAUTION -> p.warning
                    Tone.UNKNOWN -> p.pending
                }
                val h = d.productionPitch
                val key = row.action
                val tx = x + edge + if (key != null) u(6) else 0
                val baseline = y + (h - u(rowSize)) / 2
                if (row.divider && !line.next && i != first) g.fill(x, y - 1, d.right, y, p.edge)
                if (key != null && !line.next) {
                    val hot = interactive && c.mx in x until d.right && c.my in y until y + h
                    if (row.selected || hot) c.box(x, y, w, h, 2, if (row.selected) p.selected else p.hot,
                        if (row.selected) p.accent else p.edge)
                    if (hot) c.hover = row.message()
                    val mid = y + h / 2
                    val mark = if (row.selected) p.accent else p.dim
                    when (key) {
                        is Jump -> c.glyph("next", x + u(1), mid - u(3), u(6), mark)
                        is JobKey, is IndustrialSlot ->
                            c.box(x + u(2), mid - u(2), u(4), u(4), 2, if (row.selected) mark else 0, mark)
                        is PortKey, is SupplyKey, is StockKey -> {
                            g.fill(x + u(2), mid, x + u(6), mid + u(1), mark)
                            if (!row.selected) g.fill(x + u(4), mid - u(2), x + u(5), mid + u(3), mark)
                        }
                    }
                }
                if (line.text != null) {
                    c.letters.row(g, c.font, line.text, tx, baseline, color, u(rowSize))
                } else {
                    val vx = d.right - edge - line.figure
                    c.text(row.name, tx, baseline, vx - tx - u(2), rowSize, if (row.selected) p.accent else p.dim)
                    c.text(row.value!!, vx, y + (h - u(line.size)) / 2, line.figure, line.size, color, Role.FIGURE)
                }
                if (!line.next && row.progress != null) {
                    val py = y + h - 1
                    g.fill(tx, py, d.right - edge, py + 1, meterTrack(p.contrast))
                    g.fill(tx, py, tx + (d.right - edge - tx) * row.progress / HelioliftTariff.DURATION, py + 1, p.accent)
                }
            }
        } finally {
            g.flush()
            g.disableScissor()
        }
        if (limit > 0) scrollIndicator(d.foot - clipTop, first * d.productionPitch, limit * d.productionPitch)
        return Viewport(first, limit, targets)
    }

    // Keep short notes together without changing their line count, the font or the scroll range.
    // Translations with explicit breaks, measurements and fault coordinates keep their full width.
    private fun noteRows(v: Component, size: Int): List<FormattedCharSequence> {
        val rows = c.letters.wrap(c.font, v, w, u(size))
        if (rows.size !in 2..4 || '\n' in v.string) return rows
        val tail = c.font.width(rows.last())
        if (tail * 4 >= c.font.width(rows.first()) * 3) return rows
        val measure = (c.width(v, size) + rows.size - 1) / rows.size + u(size * 2)
        if (measure >= w) return rows
        val balanced = c.letters.wrap(c.font, v, measure, u(size))
        return if (balanced.size == rows.size && c.font.width(balanced.last()) > tail) balanced else rows
    }

    /** Keep the translator's lines intact when the display face would orphan a character. */
    private fun leadSize(v: Component): Int {
        val preferred = if (compact) 11 else 12
        val breaks = v.string.count { it == '\n' }
        if (breaks == 0 && !compact) return preferred
        val lines = if (breaks == 0) 4 else breaks + 1
        for (size in preferred downTo maxOf(9, rowSize))
            if (c.letters.wrap(c.font, v, w, u(size)).size <= lines) return size
        return preferred
    }

    private fun line(v: Component, color: Int = p.text, size: Int = rowSize, gap: Int = 5, note: Boolean = false) {
        say(v)
        val leading = if (d.narrow && page == THEORY) 2 else if (compact) 3 else 6
        val rows = if (note) noteRows(v, size) else c.letters.wrap(c.font, v, w, u(size))
        for (row in rows) {
            if (fits(u(size))) c.letters.row(g, c.font, row, x, y, color, u(size))
            y += u(size + leading)
        }
        y += u(gap)
    }

    private fun pair(key: String, value: Component, color: Int = p.text, large: Boolean = false) {
        val name = label(key)
        val lhs = c.width(name, rowSize)
        val largeSize = if (d.roomy) 14 else 12
        val size = if (large && c.width(value, largeSize, Role.FIGURE) + lhs + u(7) <= w) largeSize else rowSize
        val wide = c.width(value, size, Role.FIGURE)
        if (wide + lhs + u(6) > w) {
            line(name, p.dim, 9, 0)
            line(value, color)
            return
        }
        say(name.copy().append(" ").append(value))
        if (fits(u(size))) {
            val room = minOf(wide + 1, w)
            c.text(name, x, y + u(size - rowSize) / 2, w - room - 1, rowSize, p.dim)
            c.text(value, d.right - room, y, room, size, color, Role.FIGURE)
        }
        y += u(size + rowGap)
    }

    private fun rule() {
        c.rule(x, y, w)
        y += u(if (d.roomy) 11 else if (compact) 6 else 8)
    }

    private fun channels(reading: Reading, selection: Int = -1, local: Boolean = false) {
        val items = reading.channels()
        val pointer = if (interactive) d.channelAt(page, items.size, c.mx.toDouble(), c.my.toDouble()) else null
        if (page == SITE) c.cap(if (local) production("source.localBeams") else label("pathTitle"),
            "link", x, d.body, w, d.siteRail - u(3))
        y = d.channelTop(page)
        for ((i, item) in items.withIndex()) {
            val a = d.channelStart(i, items.size)
            val b = d.channelStart(i + 1, items.size) - d.channelGap
            val picked = i == selection
            val hot = i == pointer || i == beamHover
            val status = if (reading.mounted()) item.status() else Status.UNLOADED
            val signal = p.path(status)
            c.face(a, y, b - a, d.button, picked, hot, socket = true)
            val color = if (status != Status.CLEAR) signal else if (picked || hot) p.text else p.clear
            c.center(plain(channelId(i)), a, y - u(1), b - a, d.button - u(1), 9, color, Role.FIGURE)
            val cy = y + d.button - u(4)
            val mid = (a + b) / 2
            when (status) {
                Status.UNLOADED -> {
                    g.fill(mid - u(4), cy, mid - u(1), cy + u(1), signal)
                    g.fill(mid + u(1), cy, mid + u(4), cy + u(1), signal)
                }
                Status.CLEAR -> g.fill(mid - u(3), cy, mid + u(3), cy + u(1), signal)
                else -> g.fill(mid - u(2), cy - u(1), mid + u(2), cy + u(1), signal)
            }
            if (i == pointer) c.hover = label("inspectPath", i + 1).append(" · ").append(reading.pathStatus(i))
        }
        y = d.channelEnd(page)
        c.rule(x + u(2), y - d.paneGap / 2, w - u(4))
    }

    private fun meter(pass: Scan) {
        val total = pass.total()
        val done = pass.complete()
        val n = if (done) pass.matched() else pass.checked()
        val tone = when {
            pass.mismatched() > 0 -> p.warning
            pass.unloaded() > 0 -> p.pending
            else -> p.accent
        }
        val title = label(if (done) "matched" else "scanning")
        val value = plain(number(n) + " / " + number(total))
        say(title.copy().append(" ").append(value))
        val h = d.meterHeight
        if (visible(h)) {
            val bar = u(if (d.narrow) 11 else 13)
            val size = if (d.narrow) 10 else if (d.roomy) 14 else 12
            val diameter = h - u(4)
            val room = w - diameter - u(8)
            val useDial = c.width(value, size, Role.FIGURE) <= room && c.capWidth(title) <= room
            val dial = useDial && fits(h) && HelioliftInstrument.meter(g, d.right - diameter - u(2), y + u(2),
                diameter, d.scale, n, total, tone)
            if (dial) {
                val pct = plain("${100L * n / total.coerceAtLeast(1)}%")
                val em = if (d.narrow) 7 else 8
                if (c.width(pct, em, Role.FIGURE) <= diameter - u(8))
                    c.center(pct, d.right - diameter - u(2), y + u(2), diameter, diameter, em, tone, Role.FIGURE)
            }
            val start = y + (h - bar - u(size + 3)) / 2
            if (start >= clipTop && start + bar <= d.foot)
                c.cap(title, "orthographic", x, start, if (dial) room else w, bar)
            val top = start + bar + u(3)
            if (top >= clipTop && top + u(size) <= d.foot)
                c.text(value, x + u(2), top, if (dial) room else w - u(4), size, tone, Role.FIGURE)
            if (!dial && (!done || n != total)) {
                val at = y + h - u(2)
                val segments = HelioliftInstrument.SEGMENTS
                val filled = HelioliftInstrument.filledSegments(n, total)
                for (i in 0 until segments) {
                    val a = x + (w + 1) * i / segments
                    val b = x + (w + 1) * (i + 1) / segments - 1
                    g.fill(a, at, b, at + u(1), if (i < filled) tone else p.edge)
                }
            }
            c.rule(x + u(2), y + h + d.paneGap / 2, w - u(4))
        }
        y += h + d.paneGap
    }

    private data class Point(val key: String, val pos: BlockPos, val tone: Int)

    /** Columns share one measurement. At world borders the coordinate takes its own line. */
    private fun positions(rows: List<Point>, site: Boolean) {
        val title = label("position")
        val name = rows.maxOf { c.width(label(it.key), 8) }
        val numbers = rows.map { row -> listOf(plain(row.pos.x), plain(row.pos.y), plain(row.pos.z)) }
        val widths = (0..2).map { i -> numbers.maxOf { c.width(it[i], rowSize, Role.FIGURE) } + u(2) }
        val cap = u(if (d.short) 10 else if (d.narrow) 11 else 13)
        val pitch = u(if (d.short) 10 else if (d.narrow || site && compact) 12 else 15)
        val left = x + u(2)
        val available = w - u(4)
        val room = available - widths.sum()
        val captionWidth = c.width(title, 8) + u(3)
        val inlineTitle = (!site || compact) && captionWidth <= room
        val first = maxOf(name + u(3), available * 27 / 100, if (inlineTitle) captionWidth else 0)
        if (first > room) {
            val captions = rows.map { r -> label(r.key).append("   ").append(pos(r.pos)) }
            notePanel(captions.mapIndexed { i, v -> v to rows[i].tone }, title, "locate")
            return
        }
        val padding = if (site && inlineTitle && d.narrow) u(2) else d.pad
        if (site) {
            y += padding
            if (!inlineTitle) {
                if (fits(cap)) c.cap(title, "locate", x, y, w, cap)
                y += cap
            }
        }
        val extra = room - first
        val cells = widths.mapIndexed { i, size -> size + extra * (i + 1) / 3 - extra * i / 3 }
        fun row(caption: Component?, values: List<Component>, header: Boolean, ink: Int) {
            if (fits(pitch)) {
                if (header && !p.contrast) c.box(left, y, available, pitch, 2, p.accent.inkAlpha(16))
                if (caption != null) c.text(caption, left + u(1), y + (pitch - u(8)) / 2 + 1,
                    first - u(2), 8, if (ink == p.text) p.dim else ink)
                var at = left + first
                for (i in cells.indices) {
                    c.center(values[i], at, y, cells[i], pitch, if (header) 8 else rowSize, ink,
                        if (header) Role.BODY else Role.FIGURE)
                    at += cells[i]
                }
            }
            y += pitch
        }
        val heading = title.takeIf { inlineTitle }
        row(heading, listOf(plain("X"), plain("Y"), plain("Z")), true, p.dim)
        rows.forEachIndexed { i, r ->
            val caption = label(r.key)
            say(caption.copy().append(" ").append(pos(r.pos)))
            row(caption, numbers[i], false, r.tone)
        }
        y += padding + if (site && !inlineTitle) d.paneGap else 0
    }

    private fun notePanel(notes: List<Pair<Component, Int>>, title: Component? = null, icon: String = "archive") {
        if (notes.isEmpty()) return
        val brief = compact && title != null
        val size = if (d.narrow || brief) 8 else 9
        val pitch = u(size + if (brief) 2 else 3)
        val inset = if (brief) u(2) else d.pad
        val lines = notes.flatMap { (v, color) ->
            say(v)
            c.letters.wrap(c.font, v, w - u(6), u(size)).map { it to color }
        }
        val cap = if (title == null) 0 else u(if (brief) 12 else 15)
        // Do not expose a sliver of the next caption before its first line can be read.
        val inkHeight = u(size) + u(1)
        if (y + inset >= clipTop && y + inset + cap + inkHeight <= d.foot) {
            if (y > clipTop) c.rule(x + u(2), y, w - u(4))
            if (title != null) c.cap(title, icon, x, y + inset, w, cap - u(2))
        }
        y += inset + cap
        lines.forEachIndexed { i, (row, color) ->
            if (fits(inkHeight)) c.letters.row(g, c.font, row, x + u(3), y + u(1), color, u(size))
            y += if (i == lines.lastIndex) inkHeight else pitch
        }
        y += inset + d.paneGap
    }

    fun overview(site: Site, reading: Reading, pass: Scan) {
        if (!d.pinMeter) meter(pass)
        val issues = buildList {
            if (!reading.mounted()) add(label("mountHelp") to p.warning)
            else {
                val fault = reading.firstFault()
                if (fault >= 0) {
                    add(reading.pathSummary(fault) to p.warning)
                    reading.channels()[fault].issue()?.let { add(label("issue").append("  ").append(pos(it)) to p.warning) }
                }
                if (reading.unknown() > 0) add(label("unknown", reading.unknown()) to p.pending)
            }
            if (pass.mismatched() > 0) {
                add(label("mismatch", number(pass.mismatched()), pos(pass.issue()!!)) to p.warning)
                add(label("expected", materialName(pass.expected()!!)) to p.text)
            }
            if (pass.unloaded() > 0) add(label("unloaded", number(pass.unloaded())) to p.pending)
        }
        notePanel(issues)
        positions(listOf(Point("center", site.center(), p.text),
            Point("anchor", site.anchor(), if (reading.mounted()) p.text else p.warning)), true)
        if (pass.structure().universal()) {
            val sockets = if (pass.complete() && pass.bayKnown() && pass.unloaded() == 0)
                label("hatches.count", pass.hatches(), pass.structure().hatchCount())
            else label("hatches.partial", pass.hatches())
            notePanel(listOf(sockets to p.accent, label("hatches.hint") to p.dim), label("hatches"), "archive")
        } else notePanel(listOf(label("observation") to p.dim), label("tab.site").append(" · ").append(label("render")))
        y -= d.paneGap
    }

    fun paths(site: Site, reading: Reading, channel: Int) {
        val current = reading.channels()[channel]
        val beam = layout.beams()[channel]
        val color = if (reading.mounted()) p.path(current.status()) else p.warning
        val name = label("pathName", channelId(channel))
        val state = reading.pathStatus(channel)
        val size = if (d.narrow) 10 else 12
        val end = c.width(state, size) + u(2)
        say(reading.pathSummary(channel))
        if (c.width(name, size) + end + u(16) <= w) {
            if (fits(u(size))) {
                c.text(name, x + u(2), y, w - end - u(6), size, color)
                c.text(state, d.right - end, y, end, size, color)
                if (color == p.warning) c.glyph("diagnostic", d.right - end - u(13), y, u(11), color)
            }
            y += u(size + 6)
        } else {
            line(name, color, size, 1)
            line(state, color, rowSize, 3)
        }
        val trace = traceBeam(beam, site.center(), current)
        val count = beam.path().size
        if (reading.mounted()) {
            beamStrip(count, trace, current.status())
            rule()
        }
        val rows = buildList {
            current.issue()?.let { add(Point("issue", it, color)) }
            add(Point("source", site.center().offset(beam.source()), p.text))
            add(Point("sink", site.center().offset(beam.sink()), p.text))
        }
        positions(rows, false)
        rule()
        if (reading.mounted() && current.status() == Status.BLOCKED) {
            line(label("checkAir"), p.dim, rowSize, 0, true)
            if (trace.fault != null && trace.fault + 1 < count) line(label("noAfter"), p.dim, rowSize, 0, true)
        } else line(label(if (reading.mounted()) "pathHelp" else "mountHelp"), p.dim, rowSize, 0, true)
    }

    private fun beamStrip(count: Int, trace: BeamTrace, status: Status) {
        val tone = p.path(status)
        val name = when {
            trace.fault != null -> label("cell", trace.fault + 1, count)
            trace.end != null -> label("checkEnd", label(if (trace.end == 0) "source" else "sink"))
            else -> label("interval", count)
        }
        if (fits(u(12))) {
            val last = label("sink")
            val room = c.width(last, 8) + u(2)
            c.text(label("source"), x, y, w / 2 - u(6), 8, p.dim)
            c.glyph("next", x + (w - u(10)) / 2, y, u(10), p.dim)
            c.text(last, d.right - room, y, room, 8, p.dim)
        }
        y += u(12)
        val h = u(6)
        if (fits(h) && !HelioliftTraceStrip.draw(g, x, y, w, h, count, trace, status, p.contrast)) {
            val checked = HelioliftTraceStrip.completed(count, trace, status)
            for (i in 0 until count + 2) {
                val order = if (i == 0) 0 else if (i == count + 1) 1 else i + 1
                val a = x + i * w / (count + 2)
                val b = x + (i + 1) * w / (count + 2) - u(1)
                val pad = if (i == 0 || i == count + 1 || order == checked) 0 else u(2)
                g.fill(a, y + pad, b, y + h - pad, when {
                    order < checked -> p.clear
                    order == checked -> tone
                    else -> p.edge
                })
            }
        }
        y += h + u(4)
        line(name, tone, rowSize, 3)
    }

    fun plan(part: String, parts: List<String>, stack: ItemStack, detached: Boolean, model: Boolean, locating: Boolean) {
        val name = materialName(part)
        val side = u(18)
        val offset = side + u(5)
        val size = if (c.width(name, 12, Role.TITLE) + offset < w) 12 else 10
        if (c.width(name, size, Role.TITLE) + offset <= w) {
            say(name)
            if (fits(side)) {
                c.item(stack, x, y, side)
                c.text(name, x + offset, y + (side - u(size)) / 2, w - offset, size, p.text, Role.TITLE)
            }
            y += side + u(4)
        } else line(name, p.text, 11)
        pair("amount", plain(number(HelioliftTooltip.count(part, layout))), p.accent, true)
        val partLabel = when {
            !model -> "partCount"
            locating -> "part"
            else -> "partGuide"
        }
        line(label(partLabel, parts.indexOf(part) + 1, parts.size), p.dim, 9, 2)
        rule()
        val tier = layout.tier()
        val width = HelioliftMesh.width(layout)
        val depth = if (layout.universal()) layout.buildDepth() else tier.depth()
        pair("size", plain("$width × ${tier.height()} × $depth"))
        pair("blocks", plain(number(if (layout.universal()) layout.buildSize() + 1 else layout.size())))
        if (layout.universal()) line(label("plan.sockets", layout.hatchCount()), p.dim, 9)
        pair("beams", plain(layout.beams().size))
        rule()
        if (detached) line(label("detached"), p.warning, 9)
        line(HelioliftTooltip.description(part), p.dim, gap = 0, note = true)
        projections(part)
    }

    // Optional drawings use only spare space. Never displace translated text or extend its scroll range.
    private fun projections(part: String) {
        if (!d.roomy) return
        val pitch = (w + d.pad) / 2
        val side = minOf(pitch - d.pad, d.foot - d.pad - (y + scroll) - u(17))
        if (side < u(44)) return
        val start = x + (w - pitch - side) / 2
        val top = y + u(16)
        if (!HelioliftOrthography.draw(g, start, top, side, pitch, layout, part, p.contrast)) return
        c.rule(x, y, w)
        c.center(label("front"), start, y + u(3), side, u(11), 8, p.dim)
        c.center(label("top"), start + pitch, y + u(3), side, u(11), 8, p.dim)
        val hint = label("projections", materialName(part))
        say(hint)
        if (interactive && c.mx in x until d.right && c.my in y until top + side) c.hover = hint
    }

    fun stars(star: ReferenceStar) {
        val energyEnd = d.right - u(4)
        val mineralEnd = energyEnd - maxOf((w * .31f).roundToInt(), c.width(label("energy"), 9) + u(7))
        val barStart = x + u(21)
        val barEnd = mineralEnd - maxOf(c.width(label("minerals"), 9),
            c.width(plain(number(ReferenceStar.O.minerals)), rowSize, Role.FIGURE)) - u(8)
        val pointer = if (interactive) d.starAt(c.mx.toDouble(), c.my.toDouble(), scroll) else null
        fun column(value: Component, end: Int, offset: Int, color: Int, role: Role = Role.FIGURE) {
            val size = if (role == Role.LABEL) 9 else rowSize
            val wide = c.width(value, size, role)
            c.text(value, end - wide, y + offset, wide + 1, size, color, role)
        }
        if (fits(u(9))) {
            c.text(label("type"), x + u(4), y, mineralEnd - x - u(37), 9, p.dim)
            column(label("minerals"), mineralEnd, 0, p.dim, Role.LABEL)
            column(label("energy"), energyEnd, 0, p.dim, Role.LABEL)
        }
        y += u(13)
        val h = d.spectrumPitch
        val offset = (h - u(rowSize)) / 2
        for (s in ReferenceStar.entries) {
            val pick = star == s
            val active = pointer == s
            if (visible(h)) {
                if (pick || active) {
                    c.face(x, y, w, h, pick, active)
                }
                val tone = if (pick) p.accent else p.text
                c.text(plain(s.name), x + u(5), y + offset, u(13), rowSize, tone)
                if (barEnd > barStart) {
                    val mid = y + h / 2
                    val t = mid - u(1)
                    val length = ((barEnd - barStart) * s.minerals / ReferenceStar.O.minerals).coerceAtLeast(1)
                    // The coloured segment, including its dark edge, grows with the reading.
                    g.fill(barStart, mid, barEnd, mid + 1, p.edge)
                    g.fill(barStart - 1, t - 1, barStart + length + 1, t + u(2) + 1, meterTrack(p.contrast))
                    g.fill(barStart, t, barStart + length, t + u(2), s.color)
                }
                column(plain(number(s.minerals)), mineralEnd, offset, tone)
                column(plain(s.upkeep), energyEnd, offset, tone)
            }
            y += h
        }
        say(label("values", star.name, number(star.minerals), star.upkeep))
        y += u(4)
        line(label("reference"), p.dim, rowSize, 0)
    }

    fun theory() {
        val nodes = listOf("source", "tower", "cooling").map { label(it) }
        val arrow = u(11)
        val h = u(if (d.narrow) 17 else 22)
        val widths = nodes.map { c.width(it, rowSize) }
        val gap = (w - widths.sum()) / 2
        if (gap >= arrow + u(4)) {
            if (fits(h)) {
                var start = x
                for ((i, node) in nodes.withIndex()) {
                    c.text(node, start, y + (h - u(rowSize)) / 2, widths[i] + 1, rowSize, p.accent)
                    if (i == nodes.lastIndex) break
                    val a = start + widths[i] + u(4)
                    val b = start + widths[i] + gap - u(4)
                    val mid = y + h / 2
                    g.fill(a, mid, b - arrow / 2, mid + 1, p.edge)
                    if (!c.glyph("next", b - arrow, mid - arrow / 2, arrow, p.dim))
                        c.center(plain("→"), b - arrow, y, arrow, h, 9, p.dim)
                    start += widths[i] + gap
                }
            }
            y += h + u(if (d.narrow) 2 else 4)
        }
        val lead = label("lifting")
        line(lead, p.text, leadSize(lead), if (d.narrow) 3 else 5, note = true)
        rule()
        line(label("selection"), p.accent, rowSize, 4, note = true)
        line(label("excluded"), p.dim, rowSize, 6, note = true)
        line(label("inspired"), p.dim, rowSize, 0, note = true)
    }
}
