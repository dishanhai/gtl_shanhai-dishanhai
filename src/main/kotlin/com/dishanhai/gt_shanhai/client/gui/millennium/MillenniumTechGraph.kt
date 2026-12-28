package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.resources.ResourceLocation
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

// Matte editorial ink for the research board. Cosmic branch hues remain visible,
// while selection and action feedback share one restrained clay accent.
internal const val TECH_BASE = 0xff141413.toInt()
internal const val TECH_PAPER = 0xff191919.toInt()
internal const val TECH_PANEL = 0xff1f1f1f.toInt()
internal const val TECH_CLAY = 0xffd97757.toInt()

// 保留旧节点的资源名。星核后的六项使用终端已经提供的独立图标。
internal fun techIcon(id: String) = "millennium/" + when (id) {
    "g5" -> "orbit"
    "g6" -> "system"
    "c5" -> "data"
    "c6" -> "observe"
    "s5" -> "resources"
    "s6" -> "work"
    else -> id
}

private fun linkDepth(rank: Char) = when (rank) {
    '1' -> 0
    '4' -> 2
    'x' -> 3
    '5' -> 4
    else -> 1
}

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
    val from = if (MillenniumSky.previousTheme() == 1) 158 else 86
    val to = if (bright) 158 else 86
    val shade = from + ((to - from) * MillenniumSky.transition()).toInt()
    val paper = if (MillenniumGlass.reduceTransparency) TECH_PAPER else TECH_BASE
    g.fill(box.x, box.y, box.right, box.bottom,
        if (MillenniumGlass.reduceTransparency) paper else paper.opacity(shade))
}

internal val techGold get() = TECH_CLAY
private val dial = polygon(120)

internal fun chartState(tech: MillenniumTech?, work: MillenniumWork?, id: String) = when {
    work?.node() != id -> tech?.status(id) ?: "unknown"
    work.running() -> "working"
    else -> "held"
}

/** Decorative light has a wall clock separate from research progress and selection playback. */
internal class MillenniumChartLight private constructor(private val now: Long) {
    companion object {
        fun frame(now: Long, reduced: Boolean, contrast: Boolean) =
            if (reduced || contrast) null else MillenniumChartLight(now)
    }

    private fun turn(period: Long) = (now % period) * (2 * PI / period)
    val dialAngle = turn(24_000L)
    val focusAngle = turn(6_400L)
    val coreAngle = -turn(4_800L)
    val spindleAngle = turn(58_000L)
    val breath = .5 + .5 * sin(turn(3_600L))

    // A glint is confined to solid prerequisites on the selected path. Skip the entire
    // effect while a real pulse or a stalled job owns the graph.
    fun glint(met: Boolean, hot: Boolean, dim: Boolean, busy: Boolean, rank: Char, extended: Boolean = false): Double? {
        if (!met || !hot || dim || busy) return null
        val period = if (extended) 7_600L else 4_800L
        return ((now + period - linkDepth(rank) * 1_400L) % period / 1_400.0).takeIf { it in 0.0..1.0 }
    }
}

private val atlasSky = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "textures/gui/millennium/research_sky.png")

/** One texture layer shared by both views. The active terminal owns the surrounding sky and opacity. */
internal fun drawResearchDust(g: GuiGraphics, opacity: Float) {
    if (opacity <= 0f) return
    g.flush()
    RenderSystem.enableBlend()
    RenderSystem.defaultBlendFunc()
    RenderSystem.setShaderColor(1f, 1f, 1f, opacity)
    try {
        g.blit(atlasSky, 0, 0, g.guiWidth(), g.guiHeight(), 0f, 0f, 1440, 900, 1440, 900)
    } finally {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
        RenderSystem.disableBlend()
    }
}

/** Tapered, feathered strokes in the same GUI batch as ResearchInk. */
internal class ChartLines(g: GuiGraphics) {
    private val matrix = g.pose().last().pose()
    private val buffer = g.bufferSource().getBuffer(RenderType.gui())

    private fun vertex(x: Double, y: Double, color: Int) {
        buffer.vertex(matrix, x.toFloat(), y.toFloat(), 0f).color(color).endVertex()
    }

    fun stroke(x: Double, y: Double, nx: Double, ny: Double, color: Int, width: Double) {
        val length = hypot(nx - x, ny - y)
        if (length < .01) return
        val dx = (ny - y) * width / length
        val dy = (x - nx) * width / length
        val edge = color.opacity(0)
        vertex(x + dx, y + dy, edge)
        vertex(x, y, color)
        vertex(nx, ny, color)
        vertex(nx + dx, ny + dy, edge)
        vertex(x, y, color)
        vertex(x - dx, y - dy, edge)
        vertex(nx - dx, ny - dy, edge)
        vertex(nx, ny, color)
    }

    fun glow(x: Double, y: Double, radius: Double, color: Int) {
        val edge = color.opacity(0)
        for (i in badge.indices step 2) {
            val j = (i + 2) % badge.size
            vertex(x, y, color)
            vertex(x + radius * badge[j], y + radius * badge[j + 1], edge)
            vertex(x + radius * badge[i], y + radius * badge[i + 1], edge)
            vertex(x, y, color)
        }
    }

    // 线性渐变直接写入节点顶点，让斜边、内衬和图标在放大时保持同心。
    fun face(shape: DoubleArray, x: Double, y: Double, r: Double, color: Int) {
        fun point(i: Int) {
            val alpha = (126 - shape[i] * 55 - shape[i + 1] * 108).toInt()
            vertex(x + shape[i] * r, y + shape[i + 1] * r, color.opacity(alpha))
        }
        for (i in 2 until shape.size - 2 step 2) {
            point(0)
            point(i + 2)
            point(i)
            point(i)
        }
    }
}

private fun ResearchInk.chart(a: MillenniumTechLayout, lines: ChartLines, contrast: Boolean) {
    if (contrast) return
    val u = a.unit
    if (a.engineering) {
        val x = a.projectX(26 / 960.0)
        for (lane in "gcs") {
            val y = a.allNodes.first { it.id[0] == lane }.y.toDouble()
            val color = techColor(lane).opacity(if (lane in a.lanes) 88 else 25)
            line(x, y - 68 * u, x, y + 68 * u, color, (2 * u).coerceIn(.7, 1.6))
        }
        return
    }
    val x = a.centerX
    val y = a.projectY(414 / 810.0)
    // 同一套 3° 刻度投影到四层椭圆。扇区之间的缺口用于区分支路，不表示进度。
    val pen = u.coerceIn(.45, 1.25)
    for ((index, lane) in "gsc".withIndex()) {
        val color = techColor(lane)
        val alpha = if (lane in a.lanes) 1.0 else .33
        for (i in -18..18) {
            val j = (index * 40 + i + 120) % 120 * 2
            val k = (j + 2) % dial.size
            val dx = dial[j] * u * 1.2
            val dy = dial[j + 1] * u
            val major = i % 3 == 0
            val end = if (major) 358 else 352
            line(x + dx * 348, y + dy * 348, x + dx * end, y + dy * end,
                color.opacity(((if (major) 145 else 72) * alpha).toInt()), if (major) pen * 1.6 else pen)
            if (i == 18) continue
            fun arc(radius: Int, tint: Int, width: Double, length: Double = 1.0) {
                val ex = dx + (dial[k] * 1.2 * u - dx) * length
                val ey = dy + (dial[k + 1] * u - dy) * length
                lines.stroke(x + dx * radius, y + dy * radius, x + ex * radius, y + ey * radius,
                    color.opacity((alpha * tint).toInt()), pen * width)
            }
            arc(336, 100, 1.15)
            arc(342, 51, .9)
            arc(233, 33, 1.0)
            arc(176, 74, 1.1, .33)
        }
    }
    val cy = a.projectY(420 / 810.0)
    val violet = 0xffbcbfff.toInt()
    lines.glow(x, cy, 168 * u, violet.opacity(36))
    outline(ring, x, cy, 111 * u, violet.opacity(49), pen)
    for (i in ring.indices step 2) {
        val dx = ring[i] * u
        val dy = ring[i + 1] * u
        line(x + dx * 115, cy + dy * 115, x + dx * 119, cy + dy * 119, violet.opacity(74), pen)
    }
    outline(outerOrbit, x, cy, u, violet.opacity(82), pen, -19 * PI / 180)
    outline(innerOrbit, x, cy, u, violet.opacity(41), pen, -19 * PI / 180)
}

private val outerOrbit = DoubleArray(ring.size) { ring[it] * if (it % 2 == 0) 164 else 48 }
private val innerOrbit = DoubleArray(ring.size) { ring[it] * if (it % 2 == 0) 158 else 44 }

private fun ResearchInk.chevron(x: Double, y: Double, dx: Double, dy: Double, color: Int, unit: Double) {
    val length = hypot(dx, dy)
    if (length < .01) return
    val ux = dx / length * unit
    val uy = dy / length * unit
    line(x - 4 * ux - 6 * uy, y - 4 * uy + 6 * ux, x + 3 * ux, y + 3 * uy, color, 2.6 * unit)
    line(x - 4 * ux + 6 * uy, y - 4 * uy - 6 * ux, x + 3 * ux, y + 3 * uy, color, 2.6 * unit)
}

/** 轨道、依赖、节点在同一 GUI 批次内按遮挡顺序提交。 */
internal fun drawTechLinks(g: GuiGraphics, layout: MillenniumTechLayout, tech: MillenniumTech?,
                           selected: String, pulse: MillenniumPulse?, work: MillenniumWork?, links: Boolean,
                           unfold: Float, focus: Float, light: MillenniumChartLight?, idle: Boolean) {
    val wires = ResearchInk(g)
    val lines = ChartLines(g)
    val contrast = MillenniumGlass.reduceTransparency
    wires.chart(layout, lines, contrast)
    // 旁注仅用细实线和圆点，区别于带方向的依赖路径。
    for (node in layout.allNodes) {
        val label = node.callout ?: continue
        val left = label.right < node.x
        val end = if (left) label.right + 1.0 else label.x - 1.0
        val bend = end + if (left) 8.0 else -8.0
        val y = label.y + label.height * .5
        val active = node.id == selected
        val color = when {
            node !in layout.nodes -> if (contrast) M_MUTED else M_MUTED.opacity(55)
            active -> M_GOLD
            contrast -> M_TEXT
            else -> techColor(node.id[0]).opacity(174)
        }
        val pen = if (active || contrast) 1.0 else .65
        wires.line(node.x.toDouble(), node.y.toDouble(), bend, y, color, pen)
        wires.line(bend, y, end, y, color, pen)
        wires.fill(badge, end, y, if (active) 1.7 else 1.05, color)
    }
    val unit = layout.unit.coerceIn(.32, .78)
    val chain = if (links) MillenniumTech.before(selected).mask() or (MillenniumTech.node(selected)?.bit() ?: 0) else 0
    for (dest in layout.allNodes) {
        val node = requireNotNull(MillenniumTech.node(dest.id))
        for (id in node.prerequisites()) {
            val source = layout.allNodes.first { it.id == id }
            val met = tech?.has(id) == true
            val hot = node.bit() and chain != 0
            val lane = if (id == "x") dest.id.first() else id.first()
            val color = when {
                hot && met -> M_GOOD
                hot -> M_GOLD
                else -> techColor(lane)
            }
            val dim = lane !in layout.lanes
            val c = color.opacity(when { contrast -> 255; dim -> 36; hot -> 255; met -> 206; else -> 145 })
            val weight = when {
                contrast -> if (hot) 1.7 else 1.15
                hot -> maxOf(1.15, 3 * unit)
                met -> maxOf(.88, 2.3 * unit)
                else -> maxOf(.72, 1.8 * unit)
            }
            val x = source.x.toDouble()
            val y = source.y.toDouble()
            val dx = dest.x - x
            val dy = dest.y - y
            val extension = dest.id.last() in "56"
            val flow = when {
                dim || !met || work == null || pulse == null -> null
                !extension -> pulse.flow(id, dest.id)
                dest.id != pulse.id -> null
                else -> ((pulse.phase - .08) / .52).takeIf { it in 0.0..1.0 }
            }
            val glint = light?.glint(met, hot, dim, !idle || pulse != null || unfold < 1f, id.last(),
                selected.lastOrNull() == '5' || selected.lastOrNull() == '6')
            val head = flow ?: glint
            val distance = hypot(dx, dy)
            val steps = (distance / (6.5 * unit)).toInt().coerceIn(14, 96)
            var px = x
            var py = y
            val arrow = when {
                !layout.engineering && dx == 0.0 && dy > 0 -> {
                    // 垂直连线避开上方标题，空间不足时只画依赖线。
                    val start = source.cell.bottom
                    val gap = dest.cell.y - start
                    if (gap < 4) -1 else ((start + gap * .5 - y) * steps / dy).toInt()
                }
                layout.engineering || dest.id != "x" -> steps / 2
                id == "g4" -> (steps * .54).toInt()
                else -> (steps * .43).toInt()
            }
            // Trace prerequisites outwards in chart order. The dim line and its
            // arrow remain legible throughout, independent of the research state.
            val reach = if (unfold == 1f) 1.0 else unfold * 1.5 - linkDepth(id.last()) * .125
            for (i in 1..steps) {
                val t = i.toDouble() / steps
                val v = if (layout.engineering) t * t * (3 - 2 * t) else t
                val u = if (layout.engineering) t * 1.5 - v * .5 else t
                val nx = x + dx * u
                val ny = y + dy * v
                if (met || i % 2 == 0) {
                    val drawn = reach >= t || contrast
                    val ink = if (drawn) c else c.opacity(minOf(73, c ushr 24))
                    if (hot && !contrast && drawn && !dim)
                        lines.stroke(px, py, nx, ny, color.opacity(if (met) 49 else 24), 11 * unit)
                    if (contrast) wires.line(px, py, nx, ny, ink, weight)
                    else lines.stroke(px, py, nx, ny, ink, weight)
                    if (drawn && !contrast && !dim && unfold < 1f && reach - t < .09)
                        wires.line(px, py, nx, ny, M_TITLE, weight + .45)
                }
                if (i == arrow) wires.chevron(nx, ny, nx - px, ny - py, c, unit)
                // Trace the actual wire, including its bend in the engineering projection.
                // The last grade sends light out from the core, reversing the trailing edge.
                if (flow != null && pulse != null && !contrast && (met || i % 2 == 0)) {
                    val point = t - .5 / steps
                    val tail = if (extension && pulse.grade == 6) pulse.trail(1 - flow, 1 - point, distance)
                        else pulse.trail(flow, point, distance)
                    if (tail > 0.0) {
                        wires.line(px, py, nx, ny, color.opacity((tail * 72).toInt()), weight + 2.8 * tail)
                        wires.line(px, py, nx, ny, M_TITLE.opacity((tail * 215).toInt()), weight + .4)
                    }
                }
                if (head != null && head <= t && (i == 1 || head > (i - 1.0) / steps)) {
                    val f = head * steps - i + 1
                    val cx = px + (nx - px) * f
                    val cy = py + (ny - py) * f
                    if (!contrast) lines.glow(cx, cy, 7.0, color.opacity(136))
                    if (flow != null) {
                        wires.fill(badge, cx, cy, 3.4, color)
                        wires.fill(badge, cx, cy, 1.8, M_TITLE)
                    } else lines.glow(cx, cy, 2.2, M_TITLE)
                }
                px = nx
                py = ny
            }
        }
    }
    val ink = wires
    for (node in layout.allNodes) {
        val state = chartState(tech, work, node.id)
        val selectedNode = selected == node.id
        val dim = node !in layout.nodes
        val accent = techColor(node.id[0])
        val done = state == "done"
        val color = when {
            dim -> if (contrast) M_MUTED else M_MUTED.opacity(97)
            selectedNode || done -> accent
            contrast -> M_MUTED
            else -> 0xff59708e.toInt()
        }
        val x = node.x.toDouble()
        val y = node.y.toDouble()
        val r = node.radius.toDouble()
        val shape = nodeShape(node.id)
        if (node.id == "x") {
            ink.core(lines, x, y, r, light, contrast)
        } else {
            if (!contrast && !dim && (selectedNode || work?.node() == node.id)) {
                val alpha = 71 + ((light?.breath ?: .5) * 32).toInt()
                lines.glow(x, y, r * 1.78, accent.opacity(alpha))
            }
            ink.fill(shape, x, y, r, if (contrast) M_SURFACE else 0xff060f22.toInt())
            if (!contrast && !dim) {
                val face = when {
                    selectedNode -> 0xff4a526a.toInt()
                    done -> 0xff304c55.toInt()
                    else -> 0xff243348.toInt()
                }
                ink.fill(shape, x, y, r * .88, 0xff0b1526.toInt())
                lines.face(shape, x, y, r * .88, face)
                if (done || selectedNode) ink.fill(shape, x, y, r * .86, accent.opacity(if (selectedNode) 51 else 26))
                ink.outline(shape, x, y, r * .88, color.opacity(110), (r * .024).coerceIn(.48, .9))
            }
            val pen = when {
                contrast -> 1.35
                selectedNode -> (r * .06).coerceIn(1.0, 1.9)
                else -> (r * .036).coerceIn(.7, 1.35)
            }
            ink.outline(shape, x, y, r, color, pen)
        }
        if (selectedNode) ink.reticle(x, y, r, focus, light, contrast)
        if (work?.node() == node.id)
            ink.outline(ring, x, y, r - 1.9, if (work.running()) M_GOOD else M_WARN, 1.4,
                trim = work.fraction().toDouble())
        val flash = if (node.id.last() in "56" && node.id != pulse?.id) 0.0 else pulse?.light(node.id) ?: 0.0
        if (flash > 0.0 && pulse != null && !dim && work != null) {
            val highlight = accent.opacity((flash * 255).toInt())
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
                if (!contrast) ink.fill(shape, x, y, r, accent.opacity((flash * 80).toInt()))
                ink.outline(shape, x, y, r + flash * 4, highlight, 1.9)
            }
        }
        val bx = node.badgeX.toDouble()
        val by = node.badgeY.toDouble()
        val br = (r * .48).coerceIn(3.5, 6.4)
        ink.fill(badge, bx, by, br, M_SURFACE)
        when (state) {
            "done", "ready" -> {
                val fill = if (done) M_GOOD else M_GOLD
                ink.fill(badge, bx, by, br - .5, if (dim && !contrast) fill.opacity(140) else fill)
            }
            "short", "held" -> ink.outline(badge, bx, by, br - .5, M_WARN, .85)
            else -> ink.outline(badge, bx, by, br - .5, color, .76)
        }
    }
    g.flush()
}

private fun ResearchInk.core(lines: ChartLines, x: Double, y: Double, r: Double,
                             light: MillenniumChartLight?, contrast: Boolean) {
    // 星核贴图由图标层绘制。这里仅遮住前置线，保留贴图边缘的透光层次。
    fill(ring, x, y, r * .96, if (contrast) M_SURFACE else 0xff080f21.toInt())
    if (contrast) {
        outline(ring, x, y, r, M_TEXT, 1.35)
        return
    }
    val pen = (r * .018).coerceIn(.48, .9)
    val phase = light?.spindleAngle ?: 0.0
    val halo = if (light == null) 90 else 90 + (19 * sin(light.coreAngle)).toInt()
    lines.glow(x, y, r * 1.46, stellarTint(6).opacity(halo))
    outline(ring, x, y, r * .92, 0x77b3a9ff, pen)
    val alpha = if (light == null) 185 else 185 + (22 * sin(light.dialAngle)).toInt()
    val edge = 0xfff6dbff.toInt().opacity(alpha)
    for (i in 0..3) {
        val angle = phase + i * PI / 2
        outline(ring, x, y, r * .98, edge, pen, angle, 1)
        outline(ring, x, y, r * .98, edge, pen, angle + .17, 6)
        outline(ring, x, y, r * .98, edge, pen, angle + 1.1, 3)
    }
    val c = cos(phase) * r
    val s = sin(phase) * r
    for (i in ring.indices step 2) {
        val dx = c * ring[i] - s * ring[i + 1]
        val dy = s * ring[i] + c * ring[i + 1]
        line(x + dx * .8, y + dy * .8, x + dx * .84, y + dy * .84, 0x77e6c6ff, pen)
    }
}

private fun ResearchInk.reticle(x: Double, y: Double, r: Double, focus: Float,
                                 light: MillenniumChartLight?, contrast: Boolean) {
    // 聚焦只移动标尺，不改变命中区域。留出下方的标签与右下角的状态标记。
    val extent = r * (1 + .22 * (1 - focus))
    val alpha = if (light == null) 255 else 239 + (16 * sin(light.focusAngle)).toInt()
    val color = if (contrast) techGold else 0xffffd692.toInt().opacity((alpha * (.1 + .9 * focus)).toInt())
    val pen = if (contrast) 1.4 else (r * .052).coerceIn(.92, 1.7)
    for (i in 0..3) {
        outline(ring, x, y, extent * 1.18, color, pen, 28 * PI / 180 + i * PI / 2, 7)
    }
    line(x, y - extent * 1.32, x, y - extent * 1.16, color, pen)
    line(x - extent * 1.32, y, x - extent * 1.16, y, color, pen)
    line(x + extent * 1.32, y, x + extent * 1.16, y, color, pen)
}

private fun nodeShape(id: String) = when (id.last()) { 'x' -> ring; '4', '6' -> oct; else -> hex }

/** Paint after this frame's clipped target is bound, so a drag cancels pressure immediately. */
internal fun drawNodeTouch(g: GuiGraphics, node: MillenniumTechLayout.NodeBox, hot: Boolean, down: Boolean, touch: Float) {
    if (!hot && !down && touch < .01f) return
    val ink = ResearchInk(g)
    val shape = nodeShape(node.id)
    val x = node.x.toDouble()
    val y = node.y.toDouble()
    val radius = node.radius.toDouble()
    val level = if (down) 2f else touch
    ink.fill(shape, x, y, radius, M_TITLE.opacity((level * 34).toInt()))
    ink.outline(shape, x, y, radius, M_TITLE.opacity(if (hot || down) 255 else (level * 120).toInt()),
        if (down) 1.85 else 1.1)
}
