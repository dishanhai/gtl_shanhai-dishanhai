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
                if (ratio == null || job == null) {
                    glyph(c.x + 8, c.y + c.height / 2, M_MUTED, true)
                    val sync = op == "pending" || op == "unavailable" || job != null
                    ink(ui(if (sync) "view_batch_unknown" else "view_batch_empty"),
                        c.cell(18, 0, c.width - 18, c.height), M_MUTED, Role.BODY)
                } else {
                    val h = c.height - 15
                    val track = c.cell(0, h, c.width, 4)
                    val stamp = ui("progress", job.progress(), job.duration())
                    ink(ui("paid_progress"), c.cell(0, 0, c.width / 2, h - 1), M_MUTED, Role.LABEL, 9)
                    ink(stamp, c.cell(c.width / 2, 0, c.width / 2, h - 1), M_TITLE, Role.FIGURE, 11,
                        right = true, exact = true)
                    bar(track, ratio)
                    for (i in 0..4) {
                        val x = track.x + (track.width - 1) * i / 4
                        rect(x, track.bottom + 1, x + 1, track.bottom + if (i % 2 == 0) 7 else 4, M_MUTED)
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
                    rect(c.x + half, c.y + 2, c.x + half + 1, c.bottom - 2, RULE)
                    reading(capacity.name, capacity.value, c.cell(half + 6, 0, c.width - half - 6, c.height),
                        figures = true)
                } else {
                    ink(ui("available"), c.cell(0, 0, half, 12), M_ACCENT, Role.LABEL, 9)
                    ink(ui("occupied"), c.cell(half, 0, half, 12), M_MUTED, Role.LABEL, 9, right = true)
                    bar(c.cell(0, 13, c.width, 5), share)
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
                    if (i != 0) rect(c.x + l, c.y + 2, c.x + l + 1, c.bottom - 1, RULE)
                    reading(row.name, row.value, c.cell(l + 4, 0, r - l - 8, c.height - 2),
                        if (key == "measured") M_MUTED else M_TITLE, figures = true)
                }
            }
            STRUCTURE_ANCHOR -> {
                val anchor = rows.firstOrNull { it.key == "anchor" } ?: return
                val facing = rows.firstOrNull { it.key == "facing" }
                val x = c.x + 18
                val y = c.y + c.height / 2
                outline(WorkbenchArea(x - 9, y - 9, 19, 19), RULE)
                rect(x - 14, y, x - 4, y + 1, M_MUTED)
                rect(x + 5, y, x + 15, y + 1, M_MUTED)
                rect(x, y - 14, x + 1, y - 4, M_MUTED)
                rect(x, y + 5, x + 1, y + 15, M_MUTED)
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
            firstInGroup: Boolean, index: Int, tone: Int, evidenceColumn: Boolean): Boolean {
        if (b.height < 12 || b.width < 28) return false
        val c = b.cell(5, 2, b.width - 10, b.height - 4)
        val head = (c.height / 2).coerceAtLeast(11)
        val y = b.y + b.height / 2
        val hue = if (row.warn) M_WARN else if (on) M_ACCENT else M_MUTED
        fun labeled(l: Int = 0, r: Int = 0, h: Int = head, exact: Boolean = true) {
            ink(row.name, c.cell(l, 0, c.width - l - r, h), tone, Role.ACTION)
            ink(row.value, c.cell(l, h, c.width - l - r, c.height - h), M_TEXT, Role.BODY,
                exact = exact)
        }

        when (view) {
            BATCH_TIMELINE -> {
                rect(c.x + 5, b.y, c.x + 6, b.bottom, RULE)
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
                return false
            }
            OUTPUT_LEDGER -> {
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
                rect(c.x, y, c.x + 5, y + 1, hue)
                rect(c.x, b.y, c.x + 1, b.bottom, RULE)
                val top = if (firstInGroup && row.group != null) 12 else 1
                ink(row.name, c.cell(9, top, c.width - 9, c.height - top), tone, Role.ACTION, 11)
            }
            COMPUTE_BUDGET -> {
                rect(c.x, y - 2, c.x + 2, y + 3, hue)
                return false
            }
            POWER_REGISTER -> {
                val split = c.width / 2
                val first = index <= 2
                if (first) rect(b.x + 3, b.y + 2, b.x + 5, b.bottom - 2, hue)
                ink(row.name, c.cell(5, 0, split - 8, c.height), tone, Role.LABEL, 9)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), if (row.key == "measured") M_MUTED else M_TITLE,
                    Role.FIGURE, 11, right = true, exact = true)
            }
            SOURCE_LINKS -> {
                val center = c.x + 8
                rect(center, b.y, center + 1, b.bottom, RULE)
                rect(center, y, center + 16, y + 1, M_MUTED)
                glyph(center, y, hue)
                labeled(l = 19)
            }
            CANDIDATE_HATCHES -> {
                outline(b.inset(1), if (on) M_ACCENT else RULE)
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
                    rect(v.right, ty, v.right + 4, ty + 1, RULE)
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
                val split = c.width * 48 / 100
                val amount = c.cell(split + 10, 0, c.width - split - 10, c.height)
                rect(c.x + split, y, c.x + split + 6, y + 1, hue)
                rect(c.x + split + 4, y - 2, c.x + split + 5, y + 3, hue)
                ink(row.name, c.cell(2, 0, split - 5, c.height), tone, Role.ACTION)
                ink(row.value, amount, if (row.warn) M_WARN else M_TITLE, Role.FIGURE, 11,
                    right = true, exact = true)
            }
            LOCATION_CHECK -> {
                outline(WorkbenchArea(c.x, y - 4, 9, 9), hue)
                rect(c.x + 4, y - 6, c.x + 5, y + 7, hue)
                rect(c.x - 1, y, c.x + 10, y + 1, hue)
                ink(row.name, c.cell(15, 0, c.width - 15, head), M_MUTED, Role.LABEL, 9)
                ink(row.value, c.cell(15, head, c.width - 15, c.height - head), tone, Role.FIGURE, 12,
                    exact = true)
            }
            DIAGNOSIS_CHECK -> {
                outline(WorkbenchArea(c.x, c.y + 2, 16, c.height - 4), hue)
                ink(Component.literal((index + 1).toString()), c.cell(0, 2, 16, c.height - 4),
                    hue, Role.LABEL, 9, center = true)
                labeled(l = 22)
            }
            STRUCTURE_ANCHOR -> {
                val split = c.width * 45 / 100
                ink(row.name, c.cell(4, 0, split - 6, c.height), M_MUTED, Role.LABEL, 9)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), tone, Role.ACTION,
                    right = true, exact = true)
            }
            SHELL_TREE -> {
                val indent = if (row.key == "core") 9 else 3 + (index % 4) * 4
                rect(c.x, b.y, c.x + 1, b.bottom, RULE)
                rect(c.x, y, c.x + indent + 4, y + 1, hue)
                glyph(c.x + indent + 4, y, hue, row.key != "core")
                val split = c.width * 57 / 100
                ink(row.name, c.cell(indent + 11, 0, split - indent - 11, c.height), tone, Role.ACTION)
                ink(row.value, c.cell(split, 0, c.width - split, c.height), M_TEXT, Role.FIGURE, 11,
                    right = true, exact = true)
            }
            LIVE_FACE, DESIGN_FACE -> {
                val planned = view == DESIGN_FACE
                outline(b.inset(1), if (index == 4) M_ACCENT else if (on) M_TEXT else RULE, dashed = planned)
                val coordinates = !planned && b.height >= 29
                val label = b.inset(3)
                ink(row.name, label.copy(height = if (coordinates) label.height - 11 else label.height),
                    if (index == 4) M_ACCENT else tone, Role.ACTION, 10, center = true)
                if (coordinates) ink(row.value, b.cell(3, b.height - 15, b.width - 6, 12),
                    M_MUTED, Role.LABEL, 9, center = true, exact = true)
            }
            EVIDENCE_STACK -> {
                val source = if (firstInGroup) row.group ?: row.cells.getOrNull(1) else row.cells.getOrNull(1)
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
                if (wide && source != null)
                    ink(source, c.cell(nameWidth, 0, c.width - nameWidth, head), M_MUTED, Role.LABEL, 9, right = true)
            }
            MACHINE_COMMANDS -> {
                // Two rails: settled reading on the right, command/evidence type on the left.
                val action = row.key == "enable" || row.key == "mode" || row.key == "direction"
                val left = c.width / 2
                rect(c.x + left, c.y, c.x + left + 1, c.bottom, RULE)
                if (action) rect(c.x, y - 5, c.x + 2, y + 6, hue)
                val kind = ui(if (action) "view_command" else "actual")
                reading(kind, row.name, c.cell(5, 0, left - 10, c.height), tone)
                ink(row.value, c.cell(left + 6, 0, c.width - left - 6, c.height), M_TITLE,
                    Role.ACTION, 11, right = true, exact = true)
            }
            TERMINAL_PREFERENCES -> {
                val rail = c.width * 45 / 100
                val box = c.cell(c.width - rail, 1, rail, c.height - 2)
                outline(box, if (on) hue else RULE)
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
