package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private fun polygon(n: Int) = DoubleArray(n * 2) {
    val a = (it / 2) * 2 * PI / n - PI / 2
    if (it % 2 == 0) cos(a) else sin(a)
}
private val hex = polygon(6)
private val triangle = polygon(3).also { points -> for (i in points.indices) points[i] = -points[i] }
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

/** Leave the model visible without lifting the backdrop beneath the labels and controls. */
internal fun shadeTechBackdrop(g: GuiGraphics, layout: MillenniumTechLayout, bright: Boolean) {
    val box = layout.frame
    val model = layout.model
    val shade = if (bright) 146 else 96
    if (MillenniumGlass.reduceTransparency || model == null) {
        g.fill(box.x, box.y, box.right, box.bottom,
            if (MillenniumGlass.reduceTransparency) M_SURFACE else 0x050717.opacity(shade))
        return
    }
    val buffer = g.bufferSource().getBuffer(RenderType.gui())
    val pose = g.pose().last().pose()
    fun vertex(x: Int, y: Int, alpha: Int) {
        buffer.vertex(pose, x.toFloat(), y.toFloat(), 0f).color(5, 7, 23, alpha).endVertex()
    }
    val fade = model.width / 4
    val xs = intArrayOf(box.x, model.right - fade / 2, model.right + fade, box.right)
    val ys = intArrayOf(box.y, model.y, model.y + fade, model.bottom - fade, model.bottom, box.bottom)
    fun alpha(x: Int, y: Int) = if (x < 2 && y in 2..3) shade / 6 else shade
    for (x in 0 until xs.lastIndex) for (y in 0 until ys.lastIndex) {
        vertex(xs[x], ys[y], alpha(x, y))
        vertex(xs[x], ys[y + 1], alpha(x, y + 1))
        vertex(xs[x + 1], ys[y + 1], alpha(x + 1, y + 1))
        vertex(xs[x + 1], ys[y], alpha(x + 1, y))
    }
    g.flush()
}

/** One vertex batch for the curved dependency paths, node faces and selection outlines. */
internal fun drawTechLinks(g: GuiGraphics, layout: MillenniumTechLayout, tech: MillenniumTech?,
                           selected: String, dock: MillenniumDock, mx: Int, my: Int,
                           pulse: MillenniumPulse?, inProgress: String?) {
    val model = layout.model ?: return
    val ink = ResearchInk(g)
    val contrast = MillenniumGlass.reduceTransparency
    val x0 = model.x + model.width * .5
    val y0 = model.y + model.height * .5
    val r0 = model.width * .49
    ink.outline(ring, x0, y0, r0, M_LINE, .7)
    for (i in 0 until 72) {
        val length = if (i % 6 == 0) 3 else 1
        val x = ring[2 * i]
        val y = ring[2 * i + 1]
        ink.line(x0 + x * r0, y0 + y * r0, x0 + x * (r0 + length), y0 + y * (r0 + length), M_MUTED, .45)
    }

    // Highlight the entire prerequisite chain, without turning an unfinished link solid.
    val chain = MillenniumTech.before(selected).mask() or (MillenniumTech.node(selected)?.bit() ?: 0)
    fun link(x: Double, y: Double, dest: MillenniumTechLayout.NodeBox, color: Int, complete: Boolean,
             source: MillenniumTechLayout.NodeBox? = null) {
        val core = dest.id == "x"
        val dx = dest.x - x - dest.radius * .84
        val dy = dest.y - y
        val illuminated = (requireNotNull(MillenniumTech.node(dest.id)).bit() and chain) != 0
        val c = when {
            complete -> if (illuminated || contrast) color else color.opacity(182)
            illuminated || contrast -> M_MUTED
            else -> 0xff566889.toInt()
        }
        val weight = when {
            illuminated -> if (contrast) 1.8 else 1.24
            contrast -> 1.1
            else -> .79
        }
        // Horizontal tangents keep the paths clear of the labels under each node.
        // On the long routes into the core, turn inside the gap between columns.
        val route = core && dy != 0.0
        val bend = when {
            source == null -> layout.graph.x + layout.graph.width * (if (dy < 0) .232 else .25)
            route -> (source.cell.right + dest.cell.x) * .5
            else -> x + dx * .5
        }.coerceIn(x, x + dx)
        // Smoothstep advances at most 3*t² of the vertical distance. On steep links,
        // reach the clear lane before advancing a radius toward either caption.
        val rise = abs(dy)
        val steep = rise > 0 && (source == null || route || rise >= dest.radius * 1.54)
        fun span(room: Double) = minOf(.5, sqrt(room / (3 * rise)))
        val start = when {
            !steep -> .5
            source == null -> span(if (dy > 0) model.height * .13 - 2 else maxOf(1.0, rise - 23))
            dy > 0 -> span(source.radius - 3.0)
            else -> .5
        }
        val finish = if (steep && dy < 0) span(dest.radius - 3.0) else .5
        val pulseAt = pulse?.flow(source?.id, dest.id)
        val steps = if (dy == 0.0 && complete && pulseAt == null) 2 else if (steep) 44 else 20
        val arrow = if (route) (steps * start * .38).toInt().coerceAtLeast(1) else steps / 2
        var px = x
        var py = y
        for (i in 1..steps) {
            val t = i.toDouble() / steps
            val u = 1 - t
            val nx = if (steep) {
                val left = maxOf(0.0, 1 - t / start)
                val right = maxOf(0.0, 1 - u / finish)
                bend + (x - bend) * left * left + (x + dx - bend) * right * right
            } else x * u * u * u + 3 * u * t * bend + (x + dx) * t * t * t
            val ny = y + dy * (t * t * (3 - 2 * t))
            if (complete || i % 4 < 2) {
                if (illuminated && complete && !contrast) ink.line(px, py, nx, ny, c.opacity(40), 3.5)
                ink.line(px, py, nx, ny, c, weight)
            }
            if (source != null && i == arrow && dx >= 20)
                ink.arrow(nx, ny, nx - px, ny - py, c)
            if (pulseAt != null && pulseAt <= t && (pulseAt > (i - 1.0) / steps || i == 1)) {
                val a = pulseAt * steps - i + 1
                val cx = px + (nx - px) * a
                val cy = py + (ny - py) * a
                if (!contrast) ink.fill(badge, cx, cy, 6.0, color.opacity(72))
                ink.fill(badge, cx, cy, 3.4, color)
                ink.fill(badge, cx, cy, 1.8, M_TITLE)
            }
            px = nx
            py = ny
        }
    }

    for (node in layout.nodes) {
        val inputs = requireNotNull(MillenniumTech.node(node.id)).prerequisites()
        for (id in inputs) {
            val from = layout.nodes.firstOrNull { it.id == id } ?: continue
            link(from.x + from.radius * .84, from.y.toDouble(), node, techColor(id[0]), tech?.has(id) == true, from)
        }
        if (inputs.isEmpty()) {
            val a = if (layout.filter != '*') 0.0 else when (node.id[0]) { 'g' -> -.83; 's' -> .83; else -> 0.0 }
            link(x0 + r0 * cos(a), y0 + r0 * sin(a), node, techColor(node.id[0]), true)
        }
    }

    for (node in layout.nodes) {
        val state = if (inProgress == node.id) "working" else tech?.status(node.id) ?: "unknown"
        val selectedNode = selected == node.id
        val hover = node.cell.contains(mx.toDouble(), my.toDouble())
        val locked = state == "locked" || state == "unknown"
        val accent = techColor(node.id[0])
        val color = if (locked) M_MUTED else accent
        val x = node.x.toDouble()
        val y = node.y.toDouble()
        val r = node.radius.toDouble()
        val wash = when {
            dock.down(node.cell) -> 126
            selectedNode -> if (locked) 36 else 84
            hover -> 48
            state == "done" -> 55
            else -> 4
        }
        if (node.id == "x") {
            val tint = if (selectedNode) accent else color
            // Open the bottom arc above the name.
            for (i in 0 until 72) {
                if (ring[i * 2 + 1] * (r + 4) > r - 1) continue
                val j = (i + 1) % 72
                ink.line(x + ring[i * 2] * (r + 4), y + ring[i * 2 + 1] * (r + 4),
                    x + ring[j * 2] * (r + 4), y + ring[j * 2 + 1] * (r + 4),
                    if (contrast) tint else tint.opacity(if (selectedNode) 192 else 108),
                    if (i % 3 == 0) 1.1 else .42)
            }
        }
        if (!contrast && (selectedNode || hover)) ink.fill(hex, x, y, r + 2, accent.opacity(32))
        ink.fill(hex, x, y, r, M_SURFACE)
        ink.fill(hex, x, y, r, color.opacity(wash))
        ink.outline(hex, x, y, r, if (selectedNode) M_TITLE else color, if (selectedNode || contrast) 1.3 else .86)
        if (!locked || selectedNode)
            ink.outline(hex, x, y, r - 2.5, color.opacity(if (contrast) 210 else 115), .56)
        val light = pulse?.light(node.id) ?: 0.0
        if (light > 0.0 && pulse != null) {
            val inkColor = accent.opacity((light * 255).toInt())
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
                    ink.line(cx, cy, cx + (hex[k] - hex[j]) * rr * t,
                        cy + (hex[k + 1] - hex[j + 1]) * rr * t, inkColor, 2.0)
                }
            } else {
                if (!contrast) ink.fill(hex, x, y, r, accent.opacity((light * 80).toInt()))
                ink.outline(hex, x, y, r + light * 4, inkColor, 1.9)
            }
        }
        if (selectedNode) {
            val space = y - r - layout.nodes.maxOf {
                if (it.x == node.x && it.y < node.y) it.cell.bottom else layout.graph.y
            }
            if (space >= 10) ink.fill(triangle, x, y - r - 8, 2.9, accent)
            for (i in 0 until 6) {
                val p = i * 2
                if (i == 3 || i == 0 && space < 5) continue
                val cx = x + (r + 3.6) * hex[p]
                val cy = y + (r + 3.6) * hex[p + 1]
                val arm = (r * .29).coerceIn(4.0, 7.0)
                for (direction in -1..1 step 2) {
                    val end = (p + direction * 2 + 12) % 12
                    ink.line(cx, cy, cx + (hex[end] - hex[p]) * arm,
                        cy + (hex[end + 1] - hex[p + 1]) * arm, accent, 1.35)
                }
            }
        }
        val bx = x + node.radius * 3 / 4
        val by = y + node.radius * 2 / 3
        val done = state == "done"
        ink.fill(badge, bx, by, 6.7, M_SURFACE)
        if (done) ink.fill(badge, bx, by, 5.7, accent)
        else ink.outline(badge, bx, by, 5.6, if (state == "short") M_WARN else color, .75)
    }
    g.flush()
}
