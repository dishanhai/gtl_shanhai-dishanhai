package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.millennium.ChartLines
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.Fate
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private fun Int.alpha(a: Int) = (this and 0xffffff) or (a.coerceIn(0, 255) shl 24)

/** Reuse the stellar research renderer. All orbital strokes share a single GUI buffer. */
internal object StarfallSky {
    private fun ring(n: Int, tilt: Double = 1.0) = DoubleArray(n * 2) {
        val t = it / 2 * 2.0 * PI / n
        if (it % 2 == 0) cos(t) else sin(t) * tilt
    }
    private val dot = ring(20)
    private val circle = ring(80)
    private val orbit = ring(80, .28)
    private val gate = ring(68, .39)
    private val diamond = ring(4)
    private val spectra = intArrayOf(0xff9eb5ff.toInt(), 0xffb9d0ff.toInt(), 0xffe4ebff.toInt(),
        0xfffff6ef.toInt(), 0xffffe9ce.toInt(), 0xffffc8a4.toInt(), 0xffffa699.toInt())
    private const val WHITE = 0xfff3f8ff.toInt()
    private const val BLUE = 0xffb4d4ff.toInt()
    private const val LILAC = 0xffc8b5ff.toInt()
    private const val NIGHT = 0xff081020.toInt()
    private const val ALERT = 0xffffc981.toInt()
    private val Box.cx get() = x + width * .5
    private val Box.cy get() = y + (height - 13) * .5

    fun sector(g: GuiGraphics, layout: StarfallLayout, view: StarfallView, selected: Int,
               targets: Set<Target>, seconds: Double, high: Boolean) {
        val ink = ResearchInk(g)
        val light = ChartLines(g)
        val nodes = view.nodes()
        for (id in 1 until nodes.size) {
            val a = layout.node(id - 1)
            val b = layout.node(id)
            val open = nodes[id].known() && nodes[id - 1].known()
            val sealed = nodes[id - 1].sealed() || nodes[id].sealed()
            val color = if (sealed) ALERT else BLUE
            if (open && !sealed) {
                light.stroke(a.cx, a.cy, b.cx, b.cy, color.alpha(68), 2.4)
                ink.line(a.cx, a.cy, b.cx, b.cy, color.alpha(if (high) 240 else 145), .84)
            } else {
                for (step in 0..8) {
                    val start = step / 9.0
                    val end = (step + .48) / 9.0
                    val dx = b.cx - a.cx
                    val dy = b.cy - a.cy
                    ink.line(a.cx + dx * start, a.cy + dy * start, a.cx + dx * end, a.cy + dy * end,
                        color.alpha(if (high || sealed) 226 else 96), .88)
                }
            }
        }
        for (n in nodes) {
            val box = layout.node(n.id())
            val x = box.cx
            val y = box.cy
            val radius = ((box.height - 13) * .38).coerceIn(9.0, 17.0)
            val chosen = n.id() == selected
            val locked = targets.any { it.system() == n.id() }
            ink.fill(dot, x, y, radius * .62, NIGHT)
            if (n.known()) {
                val color = when (n.fate()) {
                    Fate.NORMAL -> spectra.getOrElse(n.spectrum()) { WHITE }
                    Fate.BLACK_HOLE, Fate.SHROUD -> LILAC
                    else -> BLUE
                }
                val base = if (n.fate() == Fate.BLACK_HOLE) NIGHT else color
                val r = radius * if (chosen) .39 else .31
                if (!high) {
                    light.glow(x, y, radius * 1.56, color.alpha(if (chosen) 138 else 95))
                    light.stroke(x - 2.9 * r, y, x + 2.9 * r, y, color.alpha(169), .96)
                    light.stroke(x, y - r * 2.1, x, y + r * 2.1, color.alpha(153), .85)
                }
                ink.fill(dot, x, y, r, base)
                if (n.fate() == Fate.BLACK_HOLE) ink.outline(dot, x, y, r, color, .8)
                else ink.fill(dot, x - r * .18, y - r * .19, r * .62, WHITE)
                if (n.rings() > 0) {
                    ink.outline(dot, x, y, radius * .7, LILAC, .82)
                    for (i in 0 until min(n.rings(), 8)) {
                        val t = i * 2 * PI / min(n.rings(), 8) - PI / 2
                        ink.mark(x + cos(t) * radius * .7, y + sin(t) * radius * .7, 1.3, WHITE)
                    }
                }
                if (n.locked() || n.crisis()) ink.fill(diamond, x + radius + 4, y - 4, 3.0, ALERT)
                if (n.fleet()) ink.arrow(x + radius + 4, y + 3, 0.0, -1.0, BLUE)
            } else {
                ink.outline(diamond, x, y, 4.8, BLUE.alpha(if (high) 240 else 156), .98)
                ink.mark(x, y, .9, BLUE)
            }
            if (chosen) {
                for (part in 0..3) ink.outline(circle, x, y, radius, WHITE, 1.14,
                    part * PI * .5 + seconds * .16, trim = .142)
            }
            if (locked) ink.outline(diamond, x, y, radius + 2.0, WHITE, 1.15)
        }
        g.flush()
    }

    /** Before a receipt there is only a distant body, with no predicted flash or damage.
     * A replay and reduced-motion mode use the exact same hit and final state as the live view. */
    fun impact(g: GuiGraphics, box: Box, program: Program, hit: StarfallView.Hit?,
               elapsed: Double, high: Boolean, seconds: Double) {
        val ink = ResearchInk(g)
        val light = ChartLines(g)
        val x = box.x + box.width * .67
        val y = box.y + box.height * .50
        val r = min(box.width * .16, box.height * .29)
        val t = elapsed.coerceIn(0.0, 1.0)
        val intercepted = hit?.intercepted() == true
        val shield = intercepted || hit != null && program == Program.SHIELD
        val dark = !intercepted && hit?.fate() == Fate.BLACK_HOLE
        val shroud = !intercepted && hit?.fate() == Fate.SHROUD
        val cracked = hit != null && !intercepted && program == Program.CRACK
        val tint = if (shield || shroud) LILAC else BLUE
        val gateX = box.x + box.width * .18
        val radius = r * if (dark) .66 else 1.0
        ink.outline(orbit, x, y, r * 1.61, tint.alpha(115), .68, -.23)
        if (!high) light.glow(x, y, r * 1.73, tint.alpha(127))
        ink.fill(circle, x, y, radius, NIGHT)
        if (!dark) {
            light.face(circle, x, y, radius, tint)
            for (i in 0..4) ink.outline(circle, x, y, radius * (1 - i * .047),
                WHITE.alpha(if (high) 176 else 88 - i * 14), .84, 3.05, trim = .27 - .02 * i)
        }
        ink.outline(circle, x, y, radius, tint, .87)
        if (dark || shroud) {
            for (i in 0..4) ink.outline(orbit, x, y, r * (1.14 + i * .106),
                tint.alpha(210 - i * 25), 1.03, -.24 + .028 * i)
        }
        if (cracked) {
            for (i in 0..8) {
                val a = i * PI * 2 / 9 + .4
                val dx = cos(a)
                val dy = sin(a)
                val kinkX = x + r * .51 * dx
                val kinkY = y + r * .48 * dy
                ink.line(x - r * .46, y, kinkX, kinkY, WHITE, 1.17)
                ink.line(kinkX, kinkY, x + r * cos(a + .24), y + r * sin(a + .24), WHITE, .85)
                ink.fill(diamond, x + dx * r * (1.06 + .32 * t), y + dy * r * (1.06 + .32 * t),
                    r * (.021 + i % 3 * .015), BLUE)
            }
        }
        if (shield) {
            ink.outline(circle, x, y, r * 1.31, LILAC, 1.32)
            for (i in 0..7) ink.outline(circle, x, y, r * 1.39, WHITE, .82,
                i * PI / 4 + seconds * .11, trim = .075)
        }
        if (!intercepted && hit?.fate() == Fate.PULSAR) {
            light.stroke(x - r * .4, y + r * 1.66, x + r * .4, y - r * 1.66, WHITE, r * .19)
        }
        for (i in 0..3) {
            val size = r * (.49 + i * .108)
            ink.outline(gate, gateX - i * 1.5, y, size, BLUE.alpha(238 - i * 39), 1.18, PI / 2)
        }
        if (hit != null) {
            val endX = x - r * if (intercepted) 1.31 else if (cracked) .46 else .87
            val flash = if (high) 0.0 else sin(t * PI)
            val color = if (intercepted) LILAC else BLUE
            light.stroke(gateX, y, endX, y, color.alpha(168), r * (.1 + flash * .12))
            ink.line(gateX, y, endX, y, WHITE, 1.32 + flash)
            light.glow(gateX, y, r * .54, WHITE.alpha(162))
            light.glow(endX, y, r * (.47 + flash * .62), WHITE)
            ink.mark(endX, y, 1.96, WHITE)
            if (intercepted) {
                for (sign in listOf(-1, 1)) light.stroke(endX, y, endX - r * .78,
                    y + sign * r * .86, LILAC.alpha(215), r * .054)
            }
            if (flash > .05) ink.outline(circle, endX, y, r * t * 1.24,
                WHITE.alpha((flash * 122).toInt()), .84)
        }
        g.flush()
    }
}
