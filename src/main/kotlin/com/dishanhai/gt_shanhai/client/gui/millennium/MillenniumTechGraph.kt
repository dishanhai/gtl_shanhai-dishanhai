package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import net.minecraft.client.gui.GuiGraphics
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchArea
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchMaterials
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.sin

private fun polygon(n: Int, angle: Double = -PI / 2) = DoubleArray(n * 2) {
    val a = (it / 2) * 2 * PI / n + angle
    if (it % 2 == 0) cos(a) else sin(a)
}
private val hex = polygon(6, 0.0)
private val oct = polygon(8, PI / 8)
private val ring = polygon(72)
private val badge = polygon(16)

private val stellarTints = intArrayOf(0xffa0b6e2.toInt(), 0xffcadcfb.toInt(), 0xffab9ee9.toInt(),
    0xffdce4f4.toInt(), 0xffc9b6f9.toInt(), 0xffe0d5ff.toInt())
internal fun stellarTint(grade: Int) = stellarTints[grade - 1]

/** Small keyed symbols for the star catalogue. Grade numbers and labels remain visible without colour. */
internal fun stellarSymbol(g: GuiGraphics, x: Double, y: Double, grade: Int) {
    val ink = ResearchInk(g)
    val color = stellarTint(grade)
    ink.fill(badge, x, y, 6.8, color)
    ink.fill(badge, x - 1, y - 1, 5.0, 0xff1a2339.toInt())
    ink.fill(badge, x - 1, y - 1, 4.0, color)
    ink.fill(badge, x - 2, y - 2, 1.6, M_TITLE)
    if (grade == 4) ink.outline(badge, x, y, 8.8, color, .76)
    if (grade >= 5) ink.line(x - 9, y + 3.5, x + 9, y - 3.5, color, 1.2)
    if (grade == 6) ink.line(x - 8, y - 5.0, x + 8, y + 5.0, color, 1.2)
    g.flush()
}

/** A schematic of the committed installation and the proposed orbit. Dashed paths are pending. */
internal fun orbitPreview(g: GuiGraphics, x: Double, y: Double, radius: Double, stage: MillenniumEvolution) {
    val ink = ResearchInk(g)
    val current = 0xffb7ccfb.toInt()
    val planned = 0xffc1adff.toInt()
    val r = radius / 1.9
    fun orbit(level: Int, scale: Double, incline: Double, elevation: Double) {
        if (stage.target < level) return
        val u = cos(incline)
        val v = sin(incline)
        val added = level > stage.grade
        val progress = if (!added) 1.0 else stage.work.fraction().toDouble()
        var px = 0.0
        var py = 0.0
        for (i in 0..72) {
            val j = (i % 72) * 2
            val a = ring[j] * scale * r
            val b = ring[j + 1] * scale * r * .26
            val nx = x + u * a - v * b
            val ny = y + v * a + u * b + elevation * r
            val built = i <= progress * 72
            if (i > 0 && (built || i % 3 != 0)) {
                ink.line(px, py, nx, ny, if (built) current else planned, if (added) 1.25 else .85)
            }
            px = nx
            py = ny
        }
    }
    for (layer in 1..minOf(stage.grade, 4)) {
        val size = r * when (layer) { 1 -> 1.0; 2 -> .70; 3 -> .50; else -> .35 }
        ink.outline(ring, x, y, size, if (layer == stage.grade) current else M_MUTED, .72)
    }
    ink.fill(badge, x, y, r * .115, stellarTint(stage.grade))
    if (stage.grade == 6) {
        val hue = if (stage.work.profile() == "off") stellarTint(6) else techColor(stage.work.profile().first())
        for (pole in listOf(-1, 1)) {
            val base = y + pole * r * 1.08
            ink.line(x - r * .28, base, x + r * .28, base, hue, 1.5)
            ink.mark(x, base + pole * 1.5, 1.8, hue)
        }
    }
    orbit(5, 1.21, 0.0, 0.0)
    orbit(5, .91, 0.0, -.66)
    orbit(5, .91, 0.0, .66)
    orbit(6, 1.36, .59, 0.0)
    orbit(6, 1.49, -.59, 0.0)
    g.flush()
}

private fun Int.opacity(value: Int) = (this and 0xffffff) or (value shl 24)

internal fun shadeTechBackdrop(g: GuiGraphics, layout: MillenniumTechLayout, bright: Boolean) {
    val box = layout.frame
    // Change the chart's contrast with the sky rather than stepping it on the first frame.
    val from = if (MillenniumSky.previousTheme() == 1) 140 else 64
    val to = if (bright) 140 else 64
    val shade = from + ((to - from) * MillenniumSky.transition()).toInt()
    g.fill(box.x, box.y, box.right, box.bottom,
        if (MillenniumGlass.reduceTransparency) M_SURFACE else 0x050e1d.opacity(shade))
}

internal val techGold = 0xffffcf83.toInt()
private val dial = polygon(120)
private val orbits = arrayOf(.47 to .44, .45 to .42, .37 to .35, .21 to .195, .11 to .102)

private fun ResearchInk.chart(a: MillenniumTechLayout) {
    val color = 0x556996b4
    if (a.engineering) {
        for (i in 1..2) {
            val y = a.projectY(.32 * i)
            line(a.projectX(.03), y, a.projectX(.97), y, color, .6)
        }
        return
    }
    val x = a.projectX(.50)
    val y = a.projectY(.51)
    for ((k, orbit) in orbits.withIndex()) {
        val rx = orbit.first * a.graph.width * a.scale
        val ry = orbit.second * a.graph.height * a.scale
        for (i in 0 until 120) {
            val j = i * 2
            val next = (j + 2) % dial.size
            val x0 = x + rx * dial[j]
            val y0 = y + ry * dial[j + 1]
            if (k == 0) {
                val length = if (i % 10 == 0) 6 else if (i % 5 == 0) 3 else 1
                line(x0, y0, x0 - length * dial[j], y0 - length * dial[j + 1], 0x7792bad0, .62)
            }
            if (k % 2 != 0 || i % 2 == 0)
                line(x0, y0, x + rx * dial[next], y + ry * dial[next + 1], color, .63)
        }
    }
    line(x, a.projectY(.04), x, a.projectY(.97), color, .5)
    line(a.projectX(.02), a.projectY(.25), a.projectX(.98), a.projectY(.77), color, .5)
    line(a.projectX(.02), a.projectY(.77), a.projectX(.98), a.projectY(.25), color, .5)
}

/** Draw wires, original workbench plates, then outlines. All nodes share a batch in each pass. */
internal fun drawTechLinks(g: GuiGraphics, layout: MillenniumTechLayout, tech: MillenniumTech?,
                           selected: String, dock: MillenniumDock, mx: Int, my: Int,
                           pulse: MillenniumPulse?, inProgress: String?, links: Boolean, unfold: Float = 1f) {
    val wires = ResearchInk(g)
    wires.chart(layout)
    val contrast = MillenniumGlass.reduceTransparency
    val chain = if (links) MillenniumTech.before(selected).mask() or (MillenniumTech.node(selected)?.bit() ?: 0) else 0
    for (dest in layout.allNodes) {
        val node = requireNotNull(MillenniumTech.node(dest.id))
        for (id in node.prerequisites()) {
            val source = layout.allNodes.first { it.id == id }
            val met = tech?.has(id) == true
            val hot = node.bit() and chain != 0
            val color = when {
                hot && met -> 0xff9ce7fa.toInt()
                hot -> 0xffedb888.toInt()
                met -> techColor(id.first())
                else -> 0xff819abb.toInt()
            }
            val dim = layout.filter != '*' && layout.filter != id[0]
            val c = color.opacity(when { dim -> 53; hot || contrast -> 255; met -> 210; else -> 169 })
            val weight = if (hot) 1.55 else if (contrast) 1.15 else .86
            val x = source.x.toDouble()
            val y = source.y.toDouble()
            val dx = dest.x - x
            val dy = dest.y - y
            val flow = pulse?.flow(id, dest.id)
            val steps = (hypot(dx, dy) / 3.8).toInt().coerceIn(12, 96)
            var px = x
            var py = y
            val arrow = if (!layout.engineering && id == "g4") steps * 65 / 100 else steps / 2
            // Trace prerequisites outwards in chart order. The dim line and its
            // arrow remain legible throughout, independent of the research state.
            val reach = if (unfold == 1f) 1.0 else
                unfold * 1.40 - (id.last() - '1').coerceIn(0, 3) * .125
            for (i in 1..steps) {
                val t = i.toDouble() / steps
                val v = if (layout.engineering) t * t * (3 - 2 * t) else t
                val u = if (layout.engineering) t * 1.5 - v * .5 else t
                val nx = x + dx * u
                val ny = y + dy * v
                if (met || i % 2 == 0) {
                    val drawn = reach >= t || contrast
                    wires.line(px, py, nx, ny, if (drawn) c else c.opacity(minOf(73, c ushr 24)), weight)
                    if (drawn && !contrast && !dim && unfold < 1f && reach - t < .09)
                        wires.line(px, py, nx, ny, M_TITLE, weight + .45)
                }
                if (i == arrow) wires.arrow(nx, ny, nx - px, ny - py, c)
                if (flow != null && flow <= t && (i == 1 || flow > (i - 1.0) / steps)) {
                    val f = flow * steps - i + 1
                    val cx = px + (nx - px) * f
                    val cy = py + (ny - py) * f
                    if (!contrast) wires.fill(badge, cx, cy, 6.0, color.opacity(72))
                    wires.fill(badge, cx, cy, 3.4, color)
                    wires.fill(badge, cx, cy, 1.8, M_TITLE)
                }
                px = nx
                py = ny
            }
        }
    }
    g.flush()
    if (StellarResearchMaterials.ready && !contrast) {
        val atlas = StellarResearchMaterials.batch(g)
        for (node in layout.allNodes) {
            val x = node.x.toDouble()
            val y = node.y.toDouble()
            val r = node.radius * 1.04
            val tile = when (node.id.last()) { 'x' -> 3; '4' -> 2; else -> 1 }
            atlas.frame(ResearchArea(x - r, y - r, x + r, y + r), tile, -1)
        }
        g.flush()
    }
    val ink = ResearchInk(g)
    for (node in layout.allNodes) {
        val state = if (inProgress == node.id) "working" else tech?.status(node.id) ?: "unknown"
        val selectedNode = selected == node.id
        val hover = node.cell.contains(mx.toDouble(), my.toDouble())
        val dim = node !in layout.nodes
        val accent = techColor(node.id[0])
        val color = when {
            dim -> M_MUTED.opacity(97)
            selectedNode -> techGold
            state == "done" -> M_ACCENT
            state == "locked" || state == "unknown" -> 0xff829cba.toInt()
            state == "short" -> M_WARN
            else -> techColor('c')
        }
        val x = node.x.toDouble()
        val y = node.y.toDouble()
        val r = node.radius.toDouble()
        val shape = when (node.id.last()) { 'x' -> ring; '4' -> oct; else -> hex }
        val wash = when {
            dock.down(node.cell) -> 126
            selectedNode -> 60
            hover -> 57
            state == "done" -> 40
            else -> 9
        }
        ink.fill(shape, x, y, r, if (contrast || !StellarResearchMaterials.ready) M_SURFACE else 0x93071324.toInt())
        ink.fill(shape, x, y, r, color.opacity(wash))
        ink.outline(shape, x, y, r, if (hover) M_TITLE else color, if (selectedNode || contrast) 1.35 else .95)
        if (state == "done" || selectedNode) ink.outline(shape, x, y, r - 2, color.opacity(147), .65)
        if (selectedNode) {
            ink.outline(oct, x, y, r + 3, techGold, 1.12)
            for (i in 0 until 72) {
                if (i % 18 >= 9 || ring[2 * i + 1] * (r + 5) > r) continue
                val j = 2 * i
                val k = (j + 2) % ring.size
                ink.line(x + ring[j] * (r + 5), y + ring[j + 1] * (r + 5),
                    x + ring[k] * (r + 5), y + ring[k + 1] * (r + 5), techGold, .88)
            }
        }
        val light = pulse?.light(node.id) ?: 0.0
        if (light > 0.0 && pulse != null) {
            val highlight = accent.opacity((light * 255).toInt())
            if (pulse.grade == 1) {
                val end = (pulse.phase * 9).coerceAtMost(6.0)
                for (i in 0 until 6) {
                    val t = (end - i).coerceIn(0.0, 1.0)
                    if (t == 0.0) break
                    val j = i * 2
                    val k = (j + 2) % 12
                    val rr = r + 2.5
                    val cx = x + hex[j] * rr
                    val cy = y + hex[j + 1] * rr
                    ink.line(cx, cy, cx + (hex[k] - hex[j]) * rr * t, cy + (hex[k + 1] - hex[j + 1]) * rr * t, highlight, 2.0)
                }
            } else {
                if (!contrast) ink.fill(shape, x, y, r, accent.opacity((light * 80).toInt()))
                ink.outline(shape, x, y, r + light * 4, highlight, 1.9)
            }
        }
        val bx = x + node.radius * 3 / 4
        val by = y + node.radius * 2 / 3
        val br = (r * .48).coerceIn(3.5, 6.4)
        ink.fill(badge, bx, by, br, M_SURFACE)
        if (state == "done") ink.fill(badge, bx, by, br - .5, M_ACCENT)
        else ink.outline(badge, bx, by, br - .5, color, .76)
    }
    g.flush()
}
