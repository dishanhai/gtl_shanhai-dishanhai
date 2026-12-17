package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkView.*
import com.dishanhai.gt_shanhai.client.gui.millennium.millenniumWorkLabel as ui
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

/** Paint the readings, not the background. The shared surface supplies all optical material. */
internal class MillenniumWorkArt(
    private val g: GuiGraphics,
    private val text: (Component, WorkbenchArea, Int, Role, Int, Boolean, Boolean, Boolean) -> Unit,
    private val motion: MillenniumWorkMotion,
) {
    private fun rect(x: Int, y: Int, right: Int, bottom: Int, color: Int) {
        if (right > x && bottom > y) g.fill(x, y, right, bottom, color)
    }

    private fun outline(b: WorkbenchArea, color: Int, dashed: Boolean = false) {
        if (b.width < 3 || b.height < 3) return
        if (!dashed) {
            rect(b.x, b.y, b.right, b.y + 1, color)
            rect(b.x, b.bottom - 1, b.right, b.bottom, color)
            rect(b.x, b.y + 1, b.x + 1, b.bottom - 1, color)
            rect(b.right - 1, b.y + 1, b.right, b.bottom - 1, color)
        } else {
            // Independent of card size: three drawn pieces per edge.
            for (i in 0..2) {
                val x = b.x + (b.width - 2) * i / 2
                rect(x, b.y, minOf(x + 4, b.right), b.y + 1, color)
                rect(x, b.bottom - 1, minOf(x + 4, b.right), b.bottom, color)
            }
            for (i in 0..2) {
                val y = b.y + 1 + (b.height - 3) * i / 2
                rect(b.x, y, b.x + 1, minOf(y + 4, b.bottom - 1), color)
                rect(b.right - 1, y, b.right, minOf(y + 4, b.bottom - 1), color)
            }
        }
    }

    private fun ink(v: Component, b: WorkbenchArea, color: Int = M_TEXT, role: Role = Role.BODY,
                    size: Int = 10, right: Boolean = false, center: Boolean = false, exact: Boolean = false) {
        if (b.width > 1 && b.height > 7) text(v, b, color, role, size, right, center, exact)
    }

    private fun glyph(x: Int, y: Int, color: Int, open: Boolean = false) {
        rect(x - 1, y - 3, x + 2, y - 2, color)
        rect(x - 3, y - 1, x - 2, y + 2, color)
        rect(x + 3, y - 1, x + 4, y + 2, color)
        rect(x - 1, y + 3, x + 2, y + 4, color)
        if (!open) rect(x - 1, y - 1, x + 2, y + 2, color)
    }

    private fun bar(b: WorkbenchArea, value: Float, tone: Int = M_ACCENT) {
        rect(b.x, b.y, b.right, b.bottom, M_LINE)
        val end = b.x + (b.width * value.coerceIn(0f, 1f)).roundToInt()
        rect(b.x, b.y, end, b.bottom, tone)
    }

    /** A passing highlight on the frame, separate from any progress or capacity scale. */
    private fun edge(b: WorkbenchArea, phase: Float, reverse: Boolean = false) {
        if (phase <= 0f || phase >= 1f || b.width < 12) return
        val reach = minOf(26, b.width / 5)
        val x = b.x + ((if (reverse) 1f - phase else phase) * b.width).toInt()
        val alpha = (phase * (1f - phase) * 700).toInt()
        for (i in 1..3) {
            val half = i * reach / 3
            rect(maxOf(b.x + 2, x - half), b.y, minOf(b.right - 2, x + half), b.y + 1,
                (alpha / i shl 24) or 0xb8d6ff)
        }
    }

    private fun brackets(b: WorkbenchArea, phase: Float) {
        if (phase <= 0f || phase >= 1f) return
        val color = ((phase * (1f - phase) * 840).toInt() shl 24) or 0xc6c1ff
        val w = minOf(20, b.width / 2)
        val h = minOf(13, b.height / 2)
        val dx = (w * phase).roundToInt()
        val dy = (h * phase).roundToInt()
        rect(b.x, b.y, b.x + dx, b.y + 1, color)
        rect(b.x, b.y, b.x + 1, b.y + dy, color)
        rect(b.right - dx, b.bottom - 1, b.right, b.bottom, color)
        rect(b.right - 1, b.bottom - dy, b.right, b.bottom, color)
    }

    /** Start at the header even for an empty service. A sweep can never stand in for
     * a filling meter, a material transfer, or a completed check. */
    fun enter(page: MillenniumOpsPage, area: WorkbenchArea) {
        val t = motion.reveal()
        if (area.height < 8 || area.width < 24 || t <= 0f || t >= 1f) return
        val glow = t * (1f - t) * 4f
        val rim = ((148 * glow).toInt() shl 24) or 0xbccaff
        val light = ((34 * glow).toInt() shl 24) or 0x8dafff
        val mid = area.x + area.width / 2
        val reach = (area.width * .5f * t).roundToInt()
        val y = area.y + ((area.height - 1) * t).roundToInt()
        fun edgeLight(left: Int, right: Int, top: Int) {
            if (left >= right) return
            rect(left, top, right, top + 1, rim)
            if (!MillenniumGlass.reduceTransparency)
                g.fillGradient(left, top + 1, right, minOf(top + 22, area.bottom), light, 0x008dafff)
        }
        when (page) {
            MillenniumOpsPage.JOB -> {
                val x = area.x + (area.width * t).roundToInt()
                edgeLight(maxOf(area.x, x - 80), x, area.y)
            }
            MillenniumOpsPage.RESOURCES -> {
                edgeLight(area.x, area.x + reach, area.y)
                edgeLight(area.right - reach, area.right, area.y)
            }
            MillenniumOpsPage.IO -> {
                val size = (t * area.height).roundToInt()
                rect(area.x, area.y, area.x + 1, area.y + size, rim)
                rect(area.right - 1, area.bottom - size, area.right, area.bottom, rim)
                brackets(area, t)
            }
            MillenniumOpsPage.STRUCTURE -> {
                val half = minOf(22, (area.height * t * .5f).roundToInt())
                edgeLight(mid - reach, mid + reach, area.y)
                rect(mid - reach, area.y, mid - reach + 1, area.y + half, rim)
                rect(mid + reach - 1, area.y, mid + reach, area.y + half, rim)
            }
            MillenniumOpsPage.DIAGNOSTICS -> {
                rect(area.x, y, area.x + 5, y + 1, rim)
                rect(area.right - 5, y, area.right, y + 1, rim)
                if (!MillenniumGlass.reduceTransparency)
                    g.fillGradient(area.x, maxOf(y - 28, area.y), area.right, y, 0x008dafff, light)
            }
            MillenniumOpsPage.CONTROL -> {
                edgeLight(mid - reach, mid, area.y)
                edgeLight(mid + 1, mid + reach, area.y)
            }
            else -> Unit
        }
    }

    private fun WorkbenchArea.cell(x: Int, y: Int, w: Int, h: Int): WorkbenchArea =
        WorkbenchArea(this.x + x, this.y + y, minOf(w, width - x), minOf(h, height - y))

    private fun reading(name: Component, value: Component, b: WorkbenchArea, tone: Int = M_TEXT,
                        figures: Boolean = false) {
        ink(name, b.cell(0, 0, b.width, 11), M_MUTED, Role.LABEL, 9)
        ink(value, b.cell(0, 12, b.width, b.height - 12), tone,
            if (figures) Role.FIGURE else Role.BODY, if (figures) 12 else 10, exact = true)
    }

    fun feature(view: MillenniumWorkView, b: WorkbenchArea, s: Snapshot, rows: List<MillenniumWorkspace.Row>) {
        if (b.height < 25 || b.width < 70) return
        val c = b.inset(5)
        when (view) {
            BATCH_TIMELINE -> {
                val job = s.job()
                val op = s.millenniumOperation()
                val ratio = job?.let { millenniumRatio(it.progress().toLong(), it.duration().toLong()) }
                    ?.takeIf { op != "pending" && op != "unavailable" }
                if (ratio == null) {
                    glyph(c.x + 8, c.y + c.height / 2, M_MUTED, true)
                    val sync = op == "pending" || op == "unavailable" || job != null
                    ink(ui(if (sync) "view_batch_unknown" else "view_batch_empty"),
                        c.cell(18, 0, c.width - 18, c.height), M_MUTED, Role.BODY)
                } else {
                    val cards = if (c.height >= 61 && c.width >= 246) c.height - 33 else 0
                    val h = c.height - cards - 15
                    val track = c.cell(0, h, c.width, 4)
                    val stamp = ui("progress", job.progress(), job.duration())
                    ink(ui("paid_progress"), c.cell(0, 0, c.width / 2, h - 1), M_MUTED, Role.LABEL, 9)
                    ink(stamp, c.cell(c.width / 2, 0, c.width / 2, h - 1), M_TITLE, Role.FIGURE, 11,
                        right = true, exact = true)
                    bar(track, ratio)
                    motion.highlight(g, track.x, track.y, (track.width * ratio).roundToInt(), track.height)
                    for (i in 0..4) {
                        val x = track.x + (track.width - 1) * i / 4
                        rect(x, track.bottom + 1, x + 1, track.bottom + if (i % 2 == 0) 7 else 4, M_MUTED)
                    }
                    if (cards > 0) {
                        val fuel = job.millenniumPaidFuel()
                        val product = job.outputs().firstOrNull()
                        fun card(index: Int, title: Component, value: Component, tone: Int) {
                            val x = c.width * index / 3
                            val box = c.cell(x, 33, c.width * (index + 1) / 3 - x - 2, cards)
                            rect(box.x, box.y, box.right, box.bottom, ZEBRA)
                            rect(box.x, box.y + 3, box.x + 1,
                                box.y + 3 + ((cards - 6) * motion.reveal(index)).roundToInt(), tone)
                            val content = box.cell(6, (cards - 27) / 2, box.width - 10, 27)
                            reading(title, value, content, tone, figures = true)
                        }
                        if (fuel != null) card(0, ui("paid_fuel"), quantity(fuel.amount(), "fluid"), M_TEXT)
                        else card(0, ui("inputs"), Component.literal(job.millenniumTerms(false).toString()), M_TEXT)
                        if (job.eut() > 0) card(1, ui("rated_output"), quantity(job.eut(), "eut"), 0xffffd496.toInt())
                        else if (product != null) card(1, ui("outputs"), quantity(product.amount(), product.kind()), 0xffffd496.toInt())
                        card(2, Component.translatable("gt_shanhai.millennium.ui.readings.shared"),
                            quantity(s.ratedCwu().toLong(), "cwu"), M_ACCENT)
                    }
                }
            }
            COMPUTE_BUDGET -> {
                val occupied = s.millenniumAllocated()?.takeUnless { s.unloaded() ||
                    s.phase() == "pending" }
                val share = occupied?.let { millenniumRatio(s.available(), s.capacity()) }
                val half = c.width / 2
                if (share == null) {
                    // The heading already explains why there is no percentage. Keep the two
                    // real readings visible here, with the same names, values and units as the table.
                    if (c.height < 23) return
                    val available = rows.firstOrNull { it.key == "supply" } ?: return
                    val capacity = rows.firstOrNull { it.key == "capacity" } ?: return
                    reading(available.name, available.value, c.cell(0, 0, half - 5, c.height), M_ACCENT, figures = true)
                    val distance = ((c.height / 2 - 2) * motion.reveal()).roundToInt()
                    rect(c.x + half, c.y + c.height / 2 - distance, c.x + half + 1,
                        c.y + c.height / 2 + distance, RULE)
                    reading(capacity.name, capacity.value, c.cell(half + 6, 0, c.width - half - 6, c.height),
                        figures = true)
                } else {
                    ink(ui("available"), c.cell(0, 0, half, 12), M_ACCENT, Role.LABEL, 9)
                    ink(ui("occupied"), c.cell(half, 0, half, 12), M_MUTED, Role.LABEL, 9, right = true)
                    bar(c.cell(0, 13, c.width, 5), share)
                    // Two opposed cursors meet at the actual boundary. The split itself
                    // never moves away from the latest available/capacity reading.
                    val reveal = motion.reveal()
                    val x = c.x + ((c.width - 1) * share).roundToInt()
                    val left = c.x + ((x - c.x) * reveal).roundToInt()
                    val right = c.right - 1 - ((c.right - 1 - x) * reveal).roundToInt()
                    rect(left, c.y + 12, left + 1, c.y + 16, M_TITLE)
                    rect(right, c.y + 15, right + 1, c.y + 19, M_TITLE)
                    ink(quantity(s.available(), "cwu"), c.cell(0, 19, half, c.height - 19),
                        M_ACCENT, Role.FIGURE, 11, exact = true)
                    ink(quantity(requireNotNull(occupied), "cwu"), c.cell(half, 19, half, c.height - 19),
                        M_TEXT, Role.FIGURE, 11, right = true, exact = true)
                }
            }
            POWER_REGISTER -> {
                // Keep all three bases visible. Where a large number cannot fit, the full-width
                // ledger below and its inspector still carry the exact, unbroken unit.
                for ((i, key) in powerRows.withIndex()) {
                    val row = rows.firstOrNull { it.key == key } ?: continue
                    val l = c.width * i / 3
                    val r = c.width * (i + 1) / 3
                    if (i != 0) rect(c.x + l, c.bottom - 1 - ((c.height - 3) * motion.reveal(i)).roundToInt(),
                        c.x + l + 1, c.bottom - 1, RULE)
                    reading(row.name, row.value, c.cell(l + 4, 0, r - l - 8, c.height - 2),
                        if (key == "measured") M_MUTED else M_TITLE, figures = true)
                }
            }
            STRUCTURE_ANCHOR -> {
                val anchor = rows.firstOrNull { it.key == "anchor" } ?: return
                val facing = rows.firstOrNull { it.key == "facing" }
                val x = c.x + 18
                val y = c.y + c.height / 2
                val radius = minOf(14, (c.height - 1) / 2)
                val lock = ((1f - motion.reveal()) * 5).roundToInt()
                val r = minOf(radius, 9 + lock)
                outline(WorkbenchArea(x - r, y - r, 2 * r + 1, 2 * r + 1), RULE)
                rect(x - radius, y, x - 4 - lock, y + 1, M_MUTED)
                rect(x + 5 + lock, y, x + radius + 1, y + 1, M_MUTED)
                rect(x, y - radius, x + 1, y - 4 - lock, M_MUTED)
                rect(x, y + 5 + lock, x + 1, y + radius + 1, M_MUTED)
                glyph(x, y, M_ACCENT)
                val half = c.height / 2
                ink(anchor.value, c.cell(38, 0, c.width - 38, half), M_TITLE, Role.FIGURE, 12, exact = true)
                if (facing != null)
                    ink(ui("front_face", facing.value), c.cell(38, half, c.width - 38, c.height - half),
                        M_MUTED, Role.LABEL, 9)
            }
            else -> Unit
        }
    }

    /** Returns false for the shared exact-column primitives (matrix, budget ledger, item slot). */
    fun row(view: MillenniumWorkView, b: WorkbenchArea, row: MillenniumWorkspace.Row, on: Boolean,
            firstInGroup: Boolean, index: Int, tone: Int, evidenceColumn: Boolean, reveal: Float): Boolean {
        if (b.height < 12 || b.width < 28) return false
        val c = b.cell(5, 2, b.width - 10, b.height - 4)
        val head = (c.height / 2).coerceAtLeast(11)
        val y = b.y + b.height / 2
        val hue = if (row.warn) M_WARN else if (on) M_ACCENT else M_MUTED
        val extent = (b.height * reveal).roundToInt()
        fun labeled(l: Int = 0, r: Int = 0, h: Int = head, exact: Boolean = true) {
            ink(row.name, c.cell(l, 0, c.width - l - r, h), tone, Role.ACTION)
            ink(row.value, c.cell(l, h, c.width - l - r, c.height - h), M_TEXT, Role.BODY,
                exact = exact)
        }

        when (view) {
            BATCH_TIMELINE -> {
                rect(c.x + 5, b.y, c.x + 6, b.y + extent, RULE)
                glyph(c.x + 5, y, hue, row.fill == null)
                if (row.key == "job" || row.key == "paid") labeled(l = 14)
                else {
                    val split = c.width / 2
                    ink(row.name, c.cell(14, 0, split - 18, c.height), M_MUTED, Role.LABEL, 9)
                    ink(row.value, c.cell(split, 0, c.width - split, c.height), tone, right = true, exact = true)
                }
            }
            INPUT_MATRIX -> {
                if (index % 2 == 0) rect(b.x + 2, b.y, b.right, b.bottom, ZEBRA)
                edge(b, reveal)
                return false
            }
            OUTPUT_LEDGER -> {
                edge(b, reveal, reverse = true)
                val amount = row.cells.firstOrNull() ?: row.value
                val source = row.cells.getOrNull(1)
                rect(c.x, c.y, c.x + 5, c.y + 1, hue)
                if (source == null) reading(row.name, amount, c.cell(9, 0, c.width - 9, c.height), tone)
                else {
                    val wide = c.width >= 154
                    val left = if (wide) c.width * 52 / 100 else c.width
                    ink(row.name, c.cell(9, 0, left - 9, head), tone, Role.ACTION)
                    if (wide) ink(source, c.cell(9, head, left - 9, c.height - head), M_MUTED, Role.LABEL, 9)
                    ink(amount, c.cell(if (wide) left else 9, if (wide) 0 else head, if (wide) c.width - left else c.width - 9,
                        if (wide) c.height else c.height - head), M_TITLE, Role.FIGURE, 11, right = true, exact = true)
                }
            }
            RECIPE_DIRECTORY -> {
                if (firstInGroup && row.group != null) {
                    rect(c.x, b.y, c.right, b.y + 1, RULE)
                    ink(row.group, c.cell(9, 0, c.width - 9, 11), M_ACCENT, Role.LABEL, 9)
                }
                rect(c.x, y, c.x + (5 * reveal).roundToInt(), y + 1, hue)
                rect(c.x, b.y, c.x + 1, b.y + extent, RULE)
                val top = if (firstInGroup && row.group != null) 12 else 1
                ink(row.name, c.cell(9, top, c.width - 9, c.height - top), tone, Role.ACTION, 11)
            }
            COMPUTE_BUDGET -> {
                val h = (2 * reveal).roundToInt()
                rect(c.x - 3, y - h, c.x - 1, y + h + 1, hue)
                return false
            }
            POWER_REGISTER -> {
                val split = c.width / 2
                val first = index <= 2
                if (first) rect(b.x + 3, b.bottom - 2 - ((b.height - 4) * reveal).roundToInt(), b.x + 5, b.bottom - 2, hue)
                ink(row.name, c.cell(5, 0, split - 8, c.height), tone, Role.LABEL, 9)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), if (row.key == "measured") M_MUTED else M_TITLE,
                    Role.FIGURE, 11, right = true, exact = true)
            }
            SOURCE_LINKS -> {
                val center = c.x + 8
                rect(center, b.bottom - extent, center + 1, b.bottom, RULE)
                rect(center, y, center + (16 * reveal).roundToInt(), y + 1, M_MUTED)
                glyph(center, y, hue)
                labeled(l = 19)
            }
            CANDIDATE_HATCHES -> {
                outline(b.inset(1), if (on) M_ACCENT else RULE)
                brackets(b.inset(1), reveal)
                // A socket outline is an interface address, not voltage or live flow.
                val socket = WorkbenchArea(c.x + 2, c.y + 3, 14, 14)
                if (!TerminalIcons.drawIfPresent(g, "millennium/locate_port", socket.x, socket.y, socket.width, hue)) {
                    outline(socket, hue)
                    rect(socket.x + 3, socket.y + 5, socket.right - 3, socket.y + 8, hue)
                }
                val line = if (c.height >= 34) c.height / 3 else head
                val caption = if (row.cargo == null) row.name else ui("view_hatch", index + 1, row.name)
                ink(caption, c.cell(21, 0, c.width - 21, line), tone, Role.ACTION)
                ink(row.value, c.cell(21, line, c.width - 21, line), M_TITLE, exact = true)
                val field = if (row.cargo != null) row.cells.getOrNull(1) else row.cells.firstOrNull()
                if (field != null) ink(field, c.cell(21, line * 2, c.width - 21, c.height - line * 2),
                    M_MUTED, Role.LABEL, 9, exact = true)
            }
            ITEM_TRAY -> {
                outline(b.inset(1), if (on) hue else RULE)
                brackets(b.inset(1), reveal)
                return false
            }
            FLUID_RACK -> {
                val v = WorkbenchArea(c.x, c.y + 1, 13, c.height - 2)
                outline(v, hue)
                row.fill?.let { fill ->
                    val pixels = ((v.height - 4) * fill).roundToInt().coerceAtLeast(0)
                    rect(v.x + 2, v.bottom - 2 - pixels, v.right - 2, v.bottom - 2, LIQUID)
                }
                for (i in 1..3) {
                    val ty = v.y + v.height * i / 4
                    val notch = (4f * (3f * reveal - (3 - i)).coerceIn(0f, 1f)).roundToInt()
                    rect(v.right, ty, v.right + notch, ty + 1, RULE)
                }
                if (reveal > 0f && reveal < 1f) {
                    val line = v.bottom - 1 - ((v.height - 1) * reveal).roundToInt()
                    rect(v.x - 1, line, v.x + 2, line + 1, M_TITLE)
                }
                val lane = c.width - 22
                ink(row.name, c.cell(22, 0, lane * 2 / 3, head), tone, Role.ACTION)
                row.cells.getOrNull(0)?.let { ink(it, c.cell(22 + lane * 2 / 3, 0, lane / 3, head),
                    M_MUTED, Role.LABEL, 9, right = true) }
                ink(row.value, c.cell(22, head, lane / 2, c.height - head), M_TITLE, Role.FIGURE, 11, exact = true)
                row.cells.getOrNull(2)?.let { ink(ui("view_tank_capacity", it), c.cell(22 + lane / 2, head,
                    lane - lane / 2, c.height - head), M_MUTED, Role.LABEL, 9, right = true, exact = true) }
            }
            STOCK_CHECK -> {
                edge(b, reveal)
                val split = c.width * 48 / 100
                val amount = c.cell(split + 10, 0, c.width - split - 10, c.height)
                rect(c.x + split, y, c.x + split + 6, y + 1, hue)
                rect(c.x + split + 4, y - 2, c.x + split + 5, y + 3, hue)
                ink(row.name, c.cell(2, 0, split - 5, c.height), tone, Role.ACTION)
                ink(row.value, amount, if (row.warn) M_WARN else M_TITLE, Role.FIGURE, 11,
                    right = true, exact = true)
            }
            LOCATION_CHECK -> {
                val spread = ((1f - reveal) * 4).roundToInt()
                outline(WorkbenchArea(c.x - spread, y - 4 - spread, 9 + 2 * spread, 9 + 2 * spread), hue)
                rect(c.x + 4, y - 6, c.x + 5, y + 7, hue)
                rect(c.x - 1, y, c.x + 10, y + 1, hue)
                ink(row.name, c.cell(15, 0, c.width - 15, head), M_MUTED, Role.LABEL, 9)
                ink(row.value, c.cell(15, head, c.width - 15, c.height - head), tone, Role.FIGURE, 12,
                    exact = true)
            }
            DIAGNOSIS_CHECK -> {
                val tag = WorkbenchArea(c.x, c.y + 2, 16, c.height - 4)
                outline(tag, hue)
                brackets(tag, reveal)
                ink(Component.literal((index + 1).toString()), c.cell(0, 2, 16, c.height - 4),
                    hue, Role.LABEL, 9, center = true)
                labeled(l = 22)
            }
            STRUCTURE_ANCHOR -> {
                edge(b, reveal)
                val split = c.width * 45 / 100
                ink(row.name, c.cell(4, 0, split - 6, c.height), M_MUTED, Role.LABEL, 9)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), tone, Role.ACTION,
                    right = true, exact = true)
            }
            SHELL_TREE -> {
                val indent = if (row.key == "core") 9 else 3 + (index % 4) * 4
                rect(c.x, b.y, c.x + 1, b.y + extent, RULE)
                rect(c.x, y, c.x + ((indent + 4) * reveal).roundToInt(), y + 1, hue)
                glyph(c.x + indent + 4, y, hue, row.key != "core")
                val split = c.width * 57 / 100
                ink(row.name, c.cell(indent + 11, 0, split - indent - 11, c.height), tone, Role.ACTION)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), M_TEXT, Role.FIGURE, 11,
                    right = true, exact = true)
            }
            LIVE_FACE, DESIGN_FACE -> {
                val planned = view == DESIGN_FACE
                val color = if (index == 4) M_ACCENT else if (on) M_TEXT else RULE
                rect(b.x + 1, b.y + 1, b.right - 1, b.bottom - 1, if (index == 4) 0x3052d2dc else ZEBRA)
                outline(b.inset(1), color, dashed = planned)
                brackets(b.inset(1), reveal)
                val coordinates = !planned && b.height >= 29
                val label = b.inset(3)
                val art = when (index) {
                    0, 2 -> "materials"
                    1 -> "coil"
                    4 -> "terminal"
                    6, 8 -> "network"
                    else -> "chambers"
                }
                val side = (b.height - if (coordinates) 33 else 21).coerceIn(0, 20)
                val margin = if (side >= 11 && TerminalIcons.drawIfPresent(g, art, b.x + (b.width - side) / 2,
                    b.y + 5, side, if (index == 4) M_ACCENT else M_TEXT)) side + 3 else 0
                ink(row.name, label.copy(y = label.y + margin, height = label.height - margin - if (coordinates) 11 else 0),
                    if (index == 4) M_ACCENT else tone, Role.ACTION, 11, center = true)
                if (coordinates) ink(row.value, b.cell(3, b.height - 15, b.width - 6, 12),
                    M_MUTED, Role.LABEL, 9, center = true, exact = true)
            }
            EVIDENCE_STACK -> {
                val source = if (firstInGroup) row.group ?: row.cells.getOrNull(1) else row.cells.getOrNull(1)
                if (reveal < 1f) {
                    val line = b.y + minOf(extent, b.height - 1)
                    rect(c.x + 4, b.y, c.x + 5, line, RULE)
                    rect(c.x - 1, line, c.x + 10, line + 1, hue)
                }
                glyph(c.x + 4, y, hue, !row.warn)
                if (evidenceColumn) {
                    val origin = row.cells.getOrNull(1)
                    val first = firstInGroup && row.group != null
                    val room = c.width - 14
                    val split = room * 57 / 100
                    val line = if (first) requireNotNull(row.group) else row.name
                    ink(line, c.cell(13, 0, if (origin == null) room else split, 11),
                        if (first) M_ACCENT else tone, if (first) Role.LABEL else Role.BODY, if (first) 9 else 10)
                    origin?.let { ink(it, c.cell(15 + split, 0, room - split - 2, 11),
                        M_MUTED, Role.LABEL, 9, right = true) }
                    if (first) ink(row.name, c.cell(13, 10, room, 10), tone, Role.BODY, 10)
                    val valueY = if (first) 20 else 12
                    ink(row.value, c.cell(13, valueY, room, c.height - valueY),
                        M_TITLE, Role.BODY, 10, exact = true)
                    return true
                }
                val wide = c.width >= 235 && source != null
                if (!wide && firstInGroup && source != null && c.height >= 23) {
                    val split = c.width / 2
                    ink(source, c.cell(13, 0, c.width - 13, 11), M_ACCENT, Role.LABEL, 9)
                    ink(row.name, c.cell(13, 12, split - 16, c.height - 12), tone, Role.BODY)
                    ink(row.value, c.cell(split, 12, c.width - split, c.height - 12), M_TITLE,
                        Role.BODY, right = true, exact = true)
                    return true
                }
                val nameWidth = if (wide) c.width * 3 / 5 else c.width
                ink(row.name, c.cell(13, 0, nameWidth - 13, head), tone, Role.BODY)
                ink(row.value, c.cell(13, head, c.width - 13, c.height - head), M_TITLE, Role.BODY,
                    exact = true)
                if (wide)
                    ink(source, c.cell(nameWidth, 0, c.width - nameWidth, head), M_MUTED, Role.LABEL, 9, right = true)
            }
            MACHINE_COMMANDS -> {
                val icon = when (row.key) {
                    "enable" -> "force"
                    "mode" -> "repeat"
                    "direction" -> "mirror"
                    "research" -> "cal"
                    "construction" -> "build"
                    "active" -> "order"
                    else -> "scan"
                }
                val box = b.inset(1)
                rect(box.x, box.y, box.right, box.bottom, ZEBRA)
                outline(box, if (on) M_ACCENT else M_LINE)
                // A pair opens from the seam. No check mark or success colour on press.
                edge(box, reveal, reverse = index % 2 == 0)
                val side = if (c.height >= 41) 17 else 13
                val lead = if (c.width >= 104 && TerminalIcons.drawIfPresent(g, icon,
                    c.x + 4, y - side / 2, side, if (on) M_ACCENT else M_TEXT)) side + 10 else 5
                val action = row.action?.first ?: row.disabledLabel
                val actionH = if (action != null && c.height >= 46) 16 else 0
                val body = c.cell(lead, 1, c.width - lead - 4, c.height - actionH - 2)
                val top = maxOf(10, body.height / 2)
                ink(row.name, body.copy(height = top), if (on) M_ACCENT else M_MUTED, Role.LABEL)
                ink(row.value, body.cell(0, top, body.width, body.height - top), tone, Role.ACTION, 11, exact = true)
                if (action != null && actionH > 0) ink(action, c.cell(lead, c.height - actionH,
                    c.width - lead - 4, actionH), if (row.denied != null) M_MUTED else M_ACCENT, Role.LABEL, 9)
            }
            TERMINAL_PREFERENCES -> {
                val rail = c.width * 45 / 100
                val box = c.cell(c.width - rail, 1, rail, c.height - 2)
                outline(box, if (on) hue else RULE)
                brackets(box, reveal)
                ink(row.name, c.cell(3, 0, c.width - rail - 9, c.height), tone, Role.ACTION)
                ink(row.value, box.inset(3), M_ACCENT, Role.LABEL, 9, center = true, exact = true)
            }
        }
        return true
    }

    private companion object {
        const val RULE = 0x998d9bb8.toInt()
        const val ZEBRA = 0x251c2a47
        const val LIQUID = 0xc9ada9ff.toInt()
        val powerRows = listOf("power", "limit", "measured")
    }
}
