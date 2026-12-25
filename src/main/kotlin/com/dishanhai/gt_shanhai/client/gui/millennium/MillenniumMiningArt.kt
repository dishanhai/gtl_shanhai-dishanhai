package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseMining
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal object MillenniumMiningArt {
    private const val STEP = 2 * PI / PulseMining.CELLS
    private val numbers = List(PulseMining.CELLS) { Component.literal((it + 1).toString().padStart(2, '0')) }
    private fun shape(sides: Int) = DoubleArray(2 * sides) {
        val angle = (it / 2) * 2 * PI / sides
        if (it % 2 == 0) sin(angle) else -cos(angle)
    }
    private val diamond = shape(4)
    private val hexagon = shape(6)
    private val disc = shape(16)
    private fun Int.alpha(a: Int) = (this and 0xffffff) or (a shl 24)

    fun sourceColor(index: Int): Int = when (index) {
        0 -> M_GOLD
        1 -> techColor('s')
        2 -> techColor('c')
        else -> M_MUTED
    }

    fun backdrop(g: GuiGraphics, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        g.fillGradient(0, 0, width, height, 0xff101931.toInt(), 0xff080d1c.toInt())
        val ink = ResearchInk(g)
        val count = (width.toLong() * height / 870).coerceIn(48, 1100).toInt()
        // 固定星位。切换标签、滚动列表和刷新遥测都不会改变背景。
        for (i in 1..count) {
            val x = width * (i * .754877666 % 1)
            val y = height * (i * .569840296 % 1)
            val color = if (i % 7 == 0) M_GOLD else M_MUTED
            if (i % 19 == 0) ink.fill(disc, x, y, 1.8, color.alpha(23))
            ink.mark(x, y, if (i % 5 == 0) .53 else .34, color.alpha(50 + i * 29 % 80))
        }
        g.flush()
    }

    private fun ResearchInk.star(x: Double, y: Double, r: Double, kind: Int, color: Int, faint: Boolean) {
        val face = when (kind) { 1 -> hexagon; 2 -> disc; else -> diamond }
        fill(disc, x, y, r * 1.75, color.alpha(if (faint) 10 else 26))
        fill(disc, x, y, r * 1.20, color.alpha(if (faint) 18 else 52))
        val light = color.alpha(if (faint) 100 else 255)
        if (kind <= 0) {
            line(x - r * 1.45, y, x + r * 1.45, y, light, r * .21)
            line(x, y - r * 1.65, x, y + r * 1.65, light, r * .21)
        }
        fill(face, x, y, r, light)
        if (kind == 1) fill(face, x, y, r * .63, M_SURFACE)
        fill(disc, x, y, r * .34, M_TITLE.alpha(if (faint) 85 else 248))
    }

    fun constellation(g: GuiGraphics, box: WorkbenchArea, id: Int, muted: Boolean) {
        if (id !in 0 until PulseLedger.CHARTS || box.width < 9 || box.height < 7) return
        val colors = miningColors(id)
        val ink = ResearchInk(g)
        val r = minOf(box.width * .078, box.height * .135, 8.0)
        val span = minOf(box.width * .33, box.height * .67)
        val middle = box.x + box.width * .5
        fun x(i: Int) = middle + (i - 1) * span
        fun y(i: Int): Double {
            val offset = (colors[i] + i * 2) % 3 - 1
            return box.y + box.height * .5 + offset * minOf(box.height * .215, span * .48)
        }
        for (i in 0..1) {
            ink.line(x(i), y(i), x(i + 1), y(i + 1), M_MUTED.alpha(if (muted) 58 else 180),
                (r * .24).coerceIn(.6, 1.25))
        }
        for (i in 0..2) ink.star(x(i), y(i), r, colors[i], sourceColor(colors[i]), muted)
        g.flush()
    }

    /** 进度只读服务端已结算的工作量。时间只控制当前刻度的微光。 */
    fun dial(f: MillenniumBenchFrame, area: WorkbenchArea, tag: CompoundTag, now: Long) {
        if (area.width < 90 || area.height < 70) return
        val cx = area.x + area.width * .5
        val cy = area.y + area.height * .5
        val em = (minOf(area.height, area.width) / 17).coerceIn(8, 12)
        val limit = area.width * .5 - 2 * em - 7
        val ry = minOf(area.height * .5 - em - 7, limit)
        val rx = minOf(limit, ry * 1.28 + 9)
        val cell = tag.getInt("Cell")
        val fraction = (tag.getInt("Progress").toDouble() / PulseMining.HASHES).coerceIn(0.0, 1.0)
        val status = tag.getString("Status")
        val active = status == "running"
        val light = if (!active || MillenniumGlass.reduceMotion || MillenniumGlass.reduceTransparency) .5
            else .5 + .5 * sin(now % 2800 * (2 * PI / 2800))
        val ink = ResearchInk(f.g)
        val stroke = (ry * .066).coerceIn(2.0, 5.5)
        fun arc(start: Double, sweep: Double, inset: Double, color: Int, weight: Double) {
            val steps = (sweep * ry / 2).roundToInt().coerceAtLeast(3)
            var x = cx + (rx - inset) * sin(start)
            var y = cy - (ry - inset) * cos(start)
            for (j in 1..steps) {
                val angle = start + sweep * j / steps
                val nx = cx + (rx - inset) * sin(angle)
                val ny = cy - (ry - inset) * cos(angle)
                ink.line(x, y, nx, ny, color, weight)
                x = nx
                y = ny
            }
        }
        // 两条细轨与刻度独立，避免把装饰线误作挖矿进度。
        arc(0.0, 2 * PI, stroke + 2, M_MUTED.alpha(76), .65)
        if (ry >= 50) arc(0.0, 2 * PI, stroke + 6, M_MUTED.alpha(36), .5)
        for (n in 0 until PulseMining.CELLS * 5) {
            val a = n * STEP / 5 + STEP * .5
            val major = n % 5 == 0
            val inset = stroke + if (major) 4.5 else 2.5
            ink.line(cx + (rx - stroke) * sin(a), cy - (ry - stroke) * cos(a),
                cx + (rx - inset) * sin(a), cy - (ry - inset) * cos(a),
                M_MUTED.alpha(if (major) 158 else 73), if (major) 1.0 else .57)
        }
        val tones = IntArray(PulseMining.CELLS)
        for (i in numbers.indices) {
            val position = i + 1
            val pulse = position % 4 == 3
            val source = if (pulse && tag.getInt("Enhanced" + position / 4) > 0)
                tag.getInt("Source" + position / 4) else -1
            val angle = i * STEP
            val start = angle - STEP * .445
            val sweep = STEP * .89
            val selected = position == cell
            val color = when {
                source >= 0 -> sourceColor(source)
                selected -> M_GOLD
                position < cell -> M_GOOD
                else -> M_MUTED
            }
            tones[i] = if (selected) M_GOLD else color
            if (selected) arc(start, sweep, 0.0, M_GOLD.alpha(35 + (light * 46).toInt()), stroke + 4)
            arc(start, sweep, 0.0, color.alpha(if (position < cell) 230 else if (selected) 100 else 65), stroke)
            if (selected && fraction > 0) arc(start, sweep * fraction, 0.0, color, stroke)
            val x = cx + rx * sin(angle)
            val y = cy - ry * cos(angle)
            if (pulse) {
                val r = stroke * .5 + 1.55
                val reached = tag.getInt("Enhanced" + position / 4) >= PulseMining.THRESHOLD
                ink.fill(disc, x, y, r + 1, M_SURFACE)
                ink.star(x, y, r, -1, color, !reached && !selected)
                if (!reached) ink.fill(diamond, x, y, r * .54, M_SURFACE)
            } else if (selected) {
                ink.fill(diamond, x, y, stroke * .52 + 1.4, M_TITLE)
            }
        }
        f.g.flush()
        for (i in numbers.indices) {
            val a = i * STEP
            val x = (cx + (rx + em + 5) * sin(a)).roundToInt()
            val y = (cy - (ry + em * .5 + 5) * cos(a)).roundToInt()
            val box = WorkbenchArea(x - em, y - em / 2 - 1, em * 2, em + 2)
            f.text(box, numbers[i], tones[i], em, Role.LABEL, center = true)
        }
        val width = ((rx - stroke - 5) * 1.63).toInt()
        val fontSize = (ry * .34).roundToInt().coerceIn(12, 26)
        val caption = if (status.isBlank()) millenniumWorkLabel("unknown") else pulseText("status." + status)
        val small = (ry * .15).roundToInt().coerceIn(8, 12)
        val lines = if (f.type.width(f.font, caption, small, Role.BODY) <= width) listOf(caption) else {
            val text = caption.string
            val mid = text.length / 2
            val split = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - mid) } ?: mid
            listOf(Component.literal(text.take(split)), Component.literal(text.drop(split).trimStart()))
        }
        val h = fontSize + 4 + lines.size * (small + 2)
        val side = minOf((ry * .50).toInt(), 58, (ry * 1.10).toInt() - h).takeIf { it >= 14 } ?: 0
        val top = (cy - (side + h) * .5).roundToInt()
        if (side > 0) drawMillenniumStar(f.g, WorkbenchArea(cx.toInt() - side / 2, top, side, side), 6)
        val rate = WorkbenchArea(cx.toInt() - width / 2, top + side, width, fontSize + 2)
        val value = if (status.isBlank()) millenniumWorkLabel("unknown") else pulseText("rate", tag.getInt("Hashes"))
        f.text(rate, value, M_TITLE, fontSize, Role.FIGURE, center = true)
        for ((i, line) in lines.withIndex()) {
            val slot = rate.copy(y = rate.bottom + 2 + i * (small + 2), height = small + 2)
            f.text(slot, line, if (active) M_GOOD else M_MUTED, small, center = true)
            if (lines.size > 1 && f.hot(slot)) f.hint = caption
        }
    }
}
