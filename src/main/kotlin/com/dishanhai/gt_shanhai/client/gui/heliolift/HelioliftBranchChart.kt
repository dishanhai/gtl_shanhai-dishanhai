package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchLayout.Chart
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchLayout.Point
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanGrid.Area
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanPanel.Cell
import com.dishanhai.gt_shanhai.client.gui.millennium.ChartLines
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumChartLight
import com.dishanhai.gt_shanhai.client.gui.millennium.drawMillenniumStar
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.Util
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class HelioliftTouch(val hot: Boolean, val focused: Boolean, val down: Boolean)
internal typealias BranchTarget = (Area, Cell) -> HelioliftTouch

internal class HelioliftBranches(val capacity: Int, val completed: Int, val cells: Map<Node, Cell>,
                                val destination: Node? = null) {
    companion object {
        val recipes = HelioliftRoute.recipes
        private val compact = Node.entries.associateWith { planText("tree.short.${it.name.lowercase()}") }
    }

    class Caption(val text: Component, val size: Int, val width: Int, val role: Role)
    private var lastChart: Chart? = null
    private var lastLanguage: Language? = null
    private var labels = emptyMap<Node, Caption>()
    // Only the painted caption may be short. Hit testing, narration, the inspector and tooltips use the full name.
    fun captions(c: HelioliftCanvas, chart: Chart): Map<Node, Caption> {
        val language = Language.getInstance()
        if (chart === lastChart && language === lastLanguage) return labels
        labels = chart.nodes.mapValues { (node, pt) ->
            val name = cells.getValue(node).label
            val role = if (node == selected) Role.ACTION else Role.BODY
            val room = pt.label.w
            val size = if (node.specialty() || c.width(name, chart.size, role) > room) 8 else chart.size
            val label = if (c.width(name, size, role) > room) compact.getValue(node) else name
            Caption(label, size, minOf(room, c.width(label, size, role) + c.d.u(5)), role)
        }
        lastChart = chart
        lastLanguage = language
        return labels
    }

    val selected = cells.keys.first { cells.getValue(it).selected }
    val route = HelioliftRoute(destination ?: selected, capacity, completed)
    val path = route.path
    val tracking = destination != null || route.left > 1
    val routeHint = if (tracking) planText("tree.route.details", cells.getValue(route.goal).label, route.left, route.slots)
        else null
    fun state(node: Node) = when {
        node.finished(completed) -> "done"
        node.available(capacity, completed) -> "open"
        else -> "locked"
    }
}

internal fun Int.inkAlpha(a: Int) = (this and 0xffffff) or (a.coerceIn(0, 255) shl 24)

/** Uses the same research ink, star portrait and symbol atlas as the two research terminals.
 * No second world render, scene capture or per-node shader pass is needed for the chart. */
internal object HelioliftBranchChart {
    private fun polygon(n: Int, offset: Double = 0.0) = DoubleArray(n * 2) {
        val a = it / 2 * 2 * PI / n + offset
        if (it % 2 == 0) cos(a) else sin(a)
    }
    private val hex = polygon(6)
    private val oct = polygon(8, PI / 8)
    private val dot = polygon(16)
    private val circle = polygon(72)
    private val dial = polygon(120)
    private val orbit = DoubleArray(circle.size) { circle[it] * if (it % 2 == 0) 1.86 else .53 }
    internal const val BLUE = 0xffa4cfff.toInt()
    internal const val CYAN = 0xff81e6e0.toInt()
    internal const val VIOLET = 0xffc4b4ff.toInt()
    internal const val FAINT = 0xffa0afca.toInt()
    internal const val GOLD = 0xffffd18c.toInt()
    internal const val NAVY = 0xff0a1222.toInt()

    fun tint(node: Node) = when (node.main()) {
        SEPARATION, SMELTING, ALLOYS -> BLUE
        RECONSTRUCTION, SPACETIME, RING -> VIOLET
        else -> 0xffdbd8ff.toInt()
    }

    fun icon(c: HelioliftCanvas, node: Node, x: Int, y: Int, side: Int, color: Int) {
        val symbol = when (node) {
            SEPARATION -> "c3"
            SMELTING -> "g2"
            RECONSTRUCTION -> "c4"
            ALLOYS -> "s4"
            SPACETIME -> "s1"
            CONFINEMENT -> "s3"
            RING -> "orbit"
            ION_SORT -> "io"
            ISOTOPE -> "c1"
            CERAMICS -> "g1"
            MICROFAB -> "control"
            CRYOGENICS -> "g3"
            CRYSTAL -> "c2"
            SUPERCONDUCTOR -> "g4"
            PHOTONICS -> "structure"
            GRAVITY -> "resources"
            WORMHOLE -> "s2"
            PLASMA -> "system"
            SINGULARITY -> "target"
            PULSAR -> "observe"
            COSMOGENESIS -> "overview"
        }
        if (!TerminalIcons.drawIfPresent(c.g, "millennium/" + symbol, x, y, side, color))
            c.glyph(if (node == RING) "ring" else "star", x, y, side, color)
    }

    private fun ResearchInk.sky(a: Chart, effects: ChartLines, light: MillenniumChartLight?) {
        val x = a.cx
        val y = a.cy
        if (a.engineering) {
            val step = a.stepX * .5
            for (i in -6..6) {
                val tint = BLUE.inkAlpha(if (i % 2 == 0) 24 else 12)
                line(x + step * i, a.area.y.toDouble(), x + step * i, a.area.bottom.toDouble(), tint, .6)
                line(a.area.x.toDouble(), y + step * i, a.area.right.toDouble(), y + step * i, tint, .6)
            }
            return
        }
        val rx = a.stepX * 2.0
        val ry = a.stepY / .866
        val unit = (rx / 145).coerceIn(.55, 2.2)
        effects.glow(x, y, minOf(ry * 1.45, rx), VIOLET.inkAlpha(55))
        for (j in dial.indices step 2) {
            val color = if (dial[j + 1] > 0) VIOLET else BLUE
            val k = (j + 2) % dial.size
            val dx = dial[j] * rx
            val dy = dial[j + 1] * ry
            val ex = dial[k] * rx
            val ey = dial[k + 1] * ry
            if (j % 40 in 8..30) {
                val end = if (j % 10 == 0) 1.16 else 1.125
                line(x + dx * 1.09, y + dy * 1.09, x + dx * end, y + dy * end,
                    color.inkAlpha(if (j % 10 == 0) 151 else 72), unit * .78)
                line(x + dx * 1.06, y + dy * 1.06, x + ex * 1.06, y + ey * 1.06, color.inkAlpha(69), unit * .61)
            }
            if (j % 4 == 0) line(x + dx * .62, y + dy * .62, x + ex * .62, y + ey * .62,
                color.inkAlpha(67), unit * .52)
            line(x + dx * .93, y + dy * .93, x + ex * .93, y + ey * .93, color.inkAlpha(42), unit * .51)
        }
        val r = a.nodes.getValue(RING).radius.toDouble()
        if (light != null) {
            // Dust in the astrolabe follows the dial, independent of a server-side completion.
            for (i in 0..2) {
                val a = light.dialAngle + 2 * PI * i / 3
                val px = x + cos(a) * rx * .93
                val py = y + sin(a) * ry * .93
                effects.glow(px, py, 6 * unit, BLUE.inkAlpha(155))
                fill(dot, px, py, 1.1 * unit, -1)
            }
        }
        outline(orbit, x, y, r, VIOLET.inkAlpha(167), .84 * unit, -.31)
        outline(orbit, x, y, r * .92, VIOLET.inkAlpha(53), .51 * unit, -.31)
        outline(circle, x, y, r * 1.37, VIOLET.inkAlpha(59), .59 * unit)
        for (i in 0..3) outline(circle, x, y, r * 1.48, VIOLET.inkAlpha(112), unit * .78,
            (light?.spindleAngle ?: 0.0) + i * PI / 2, 4)
    }

    private fun ResearchInk.wire(a: Chart, effects: ChartLines, parent: Node, child: Node,
                                  color: Int, strong: Boolean, met: Boolean, contrast: Boolean, glint: Double?) {
        val start = a.nodes.getValue(parent)
        val end = a.nodes.getValue(child)
        val dx = (end.x - start.x).toDouble()
        val dy = (end.y - start.y).toDouble()
        val length = hypot(dx, dy)
        if (length < 1.0) return
        val ux = dx / length
        val uy = dy / length
        val from = start.radius * .96
        val to = length - end.radius * .96
        if (to <= from) return
        val u = (start.radius / 16.0).coerceIn(.72, 1.9)
        val weight = (if (strong) 1.35 else if (met) 1.03 else .78) * u + if (contrast) .44 else .0
        val alpha = when {
            contrast || strong -> 255
            met -> 215
            child.specialty() -> 108
            else -> 171
        }
        val ink = color.inkAlpha(alpha)
        // Leave the horizontal corridors clear for the main branches and their labels.
        val lateral = when {
            parent == ION_SORT && child == ISOTOPE -> -a.stepX * .294
            parent == PULSAR && child == COSMOGENESIS -> a.stepX * .294
            else -> 0.0
        }
        val bend = when {
            (parent == ION_SORT && child == MICROFAB) -> a.stepY * .62
            (parent == ISOTOPE && child == CRYSTAL) -> -a.stepY * .36
            (parent == RING && child == PULSAR && !a.engineering) -> a.stepY * .57
            else -> 0.0
        }
        fun x(t: Double) = start.x + ux * t + 4 * lateral * (t / length) * (1 - t / length)
        fun y(t: Double) = start.y + uy * t + bend * (1 - kotlin.math.abs(t * 2 / length - 1))
        fun segment(t: Double, t2: Double) {
            if (strong && met && !contrast) effects.stroke(x(t), y(t), x(t2), y(t2), color.inkAlpha(88), weight * 3.4)
            line(x(t), y(t), x(t2), y(t2), ink, weight)
        }
        if (met) {
            val steps = if (lateral != 0.0) 16 else 1
            if (bend != 0.0) {
                segment(from, length * .5)
                segment(length * .5, to)
            } else for (i in 0 until steps) {
                segment(from + (to - from) * i / steps, from + (to - from) * (i + 1) / steps)
            }
            if (glint != null) {
                val t = from + (to - from) * glint
                effects.glow(x(t), y(t), 6 * u, GOLD.inkAlpha(172))
                fill(dot, x(t), y(t), 1.24 * u, -1)
            }
        } else {
            var t = from
            while (t < to) {
                segment(t, minOf(t + 2.7 * u, to))
                t += 5.5 * u
            }
        }
        if (to - from > 6 && (strong || !child.specialty() || met || contrast)) {
            val mid = if (bend == 0.0) (from + to) * .5 else (from + 2 * to) / 3
            val tx = x(mid + .5) - x(mid - .5)
            val ty = y(mid + .5) - y(mid - .5)
            val scale = u / hypot(tx, ty)
            for (sign in intArrayOf(-1, 1))
                line(x(mid) - 2 * scale * (tx + ty * sign), y(mid) - 2 * scale * (ty - tx * sign),
                    x(mid) + 1.7 * tx * scale, y(mid) + 1.7 * ty * scale, ink, weight.coerceAtLeast(.85))
        }
    }

    private fun ResearchInk.disk(pt: Point, node: Node, model: HelioliftBranches, touch: HelioliftTouch?,
                                 light: MillenniumChartLight?, contrast: Boolean, effects: ChartLines) {
        val x = pt.x.toDouble()
        val y = pt.y.toDouble()
        val r = pt.radius.toDouble()
        val current = model.selected == node
        val hot = touch?.hot == true || touch?.focused == true
        val done = node.finished(model.completed)
        val suggested = model.tracking && model.route.next == node && !current
        val active = node.available(model.capacity, model.completed)
        val shape = when {
            node == RING -> circle
            node.specialty() -> dot
            node == ALLOYS || node == SPACETIME || node == CONFINEMENT -> oct
            else -> hex
        }
        val color = when {
            hot || contrast -> -1
            done -> GOLD
            suggested -> CYAN
            active || current || node.finished(model.path) -> tint(node)
            else -> 0xff607696.toInt()
        }
        val unit = (r / 18.0).coerceIn(.62, 2.0)
        if (!contrast && (current || hot || done || active)) {
            val strength = if (current) 158 + ((light?.breath ?: 0.0) * 37).toInt() else 108
            effects.glow(x, y, r * 1.86, color.inkAlpha(strength))
        }
        fill(shape, x, y, r, NAVY)
        fill(shape, x, y, r * .89, when {
            contrast -> 0xff050913.toInt()
            touch?.down == true -> 0xff51688a.toInt()
            hot || current -> 0xff304766.toInt()
            done -> 0xff3e3540.toInt()
            active -> 0xff233853.toInt()
            else -> 0xff17253b.toInt()
        })
        if (!contrast) effects.face(shape, x, y, r * .86, when {
            current || hot -> 0xff446185.toInt()
            done -> 0xff745234.toInt()
            active -> 0xff365d8b.toInt()
            else -> 0xff223450.toInt()
        })
        outline(shape, x, y, r * .89, color.inkAlpha(112), unit * .55)
        outline(shape, x, y, r, color, if (hot || current || contrast) unit * 1.37 else unit * .91)
        if (suggested) {
            val ink = if (contrast) -1 else CYAN
            // Chevron on the incoming side. The status badge still reflects actual availability.
            val tail = x - 1.52 * r
            val nose = x - 1.16 * r
            line(tail, y - r * .33, nose, y, ink, unit * 1.7)
            line(tail, y + r * .33, nose, y, ink, unit * 1.7)
        }
        if (node == model.destination && !current)
            outline(oct, x, y, r * 1.25, if (contrast) -1 else GOLD, unit * 1.28)
        if (current || touch?.focused == true) {
            val accent = if (touch?.focused == true) -1 else GOLD
            val phase = light?.focusAngle ?: 0.0
            if (current) {
                val extent = r * (1.19 + (light?.breath ?: .0) * .03)
                for (i in 0..3) outline(circle, x, y, extent, GOLD, unit * 1.08, phase + i * PI / 2, 7)
            }
            if (touch?.focused == true) outline(oct, x, y, r * 1.34, -1, unit * 1.11)
            line(x, y - 1.4 * r, x, y - 1.16 * r, accent, unit)
            for (side in intArrayOf(-1, 1)) line(x + side * r * 1.15, y, x + side * r * 1.4, y, accent, unit)
        }
    }

    fun badge(ink: ResearchInk, x: Double, y: Double, radius: Double, state: String, contrast: Boolean) {
        val locked = state == "locked"
        val color = if (contrast) -1 else when (state) { "done" -> GOLD; "open" -> BLUE; else -> FAINT }
        val foreground = if (locked) color else NAVY
        val pen = (radius * .18).coerceAtLeast(.72)
        with(ink) {
            fill(dot, x, y, radius * 1.16, NAVY)
            if (locked) outline(dot, x, y, radius, color, pen * .87) else fill(dot, x, y, radius, color)
            fun stroke(a: Double, b: Double, c: Double, d: Double) =
                line(x + a * radius, y + b * radius, x + c * radius, y + d * radius, foreground, pen)
            when (state) {
                "done" -> { stroke(-.52, .0, -.14, .41); stroke(-.14, .41, .53, -.45) }
                "open" -> { stroke(-.54, .0, .54, .0); stroke(.0, -.54, .0, .54) }
                else -> {
                    outline(hex, x, y - radius * .21, radius * .34, color, pen * .78)
                    rect((x - radius * .45).roundToInt(), y.roundToInt(), (x + radius * .45).roundToInt(),
                        (y + radius * .5).roundToInt(), color)
                }
            }
        }
    }

    fun draw(c: HelioliftCanvas, chart: Chart, clip: Area, model: HelioliftBranches,
             bind: BranchTarget, mini: Boolean = false) {
        val contrast = c.palette.contrast
        val light = MillenniumChartLight.frame(Util.getMillis(), c.reducedMotion || mini, contrast)
        val visible = chart.nodes.filterValues { it.hit.clip(clip) != null }
        val touches = visible.mapValues { (node, point) ->
            point.target(clip, mini)?.let { bind(it, model.cells.getValue(node)) }
        }
        c.g.flush()
        c.g.enableScissor(clip.x, clip.y, clip.right, clip.bottom)
        try {
            val ink = ResearchInk(c.g)
            val effects = ChartLines(c.g)
            if (!contrast && !mini) ink.sky(chart, effects, light)
            for ((node, b) in chart.nodes) for (parent in node.parents()) {
                val a = chart.nodes.getValue(parent)
                if (maxOf(a.x, b.x) + chart.stepX * .30 < clip.x || minOf(a.x, b.x) - chart.stepX * .30 >= clip.right ||
                    maxOf(a.y, b.y) + chart.stepY * .63 < clip.y || minOf(a.y, b.y) - chart.stepY * .63 >= clip.bottom) continue
                val met = parent.finished(model.completed)
                val selected = node.finished(model.path)
                val direct = node == model.selected
                val color = when {
                    direct -> if (met) GOLD else 0xffe3f4ff.toInt()
                    selected -> if (met) GOLD else VIOLET
                    met -> BLUE
                    contrast -> c.palette.dim
                    else -> tint(if (node == CONFINEMENT) parent else node)
                }
                val rank = when (parent.main()) {
                    SEPARATION -> '1'
                    SMELTING, RECONSTRUCTION -> '2'
                    ALLOYS, SPACETIME -> '4'
                    else -> 'x'
                }
                val pulse = light?.glint(met, selected, false, false, rank, node.specialty())
                ink.wire(chart, effects, parent, node, color,
                    direct || selected && (!node.specialty() || node == model.route.next), met, contrast, pulse)
            }
            for ((node, point) in visible) ink.disk(point, node, model, touches[node], light, contrast, effects)
            c.g.flush()
            for ((node, point) in visible) {
                val active = node == model.selected
                val hot = touches[node]?.hot == true
                val color = when {
                    contrast || hot -> -1
                    active || node.finished(model.completed) -> GOLD
                    node.available(model.capacity, model.completed) -> BLUE
                    else -> FAINT
                }
                val size = (point.radius * when {
                    node == RING && !contrast -> 3.04
                    node.specialty() -> 1.23
                    else -> 1.15
                }).roundToInt()
                val x = point.x - size / 2
                val y = point.y - size / 2 + if (touches[node]?.down == true) 1 else 0
                if (node == RING && !contrast) drawMillenniumStar(c.g, WorkbenchArea(x, y, size, size), 6)
                else icon(c, node, x, y, size, if (active) -1 else color)
            }
            val captions = model.captions(c, chart)
            val badges = ResearchInk(c.g)
            for ((node, point) in visible) {
                val r = point.radius.toDouble()
                badge(badges, point.x + r * .76, point.y + r * .62, maxOf(2.35, r * if (node.specialty()) .45 else .35),
                    model.state(node), contrast)
                val a = point.label
                if (a.h > 0) {
                    val width = captions.getValue(node).width
                    badges.rect(a.cx - width / 2, a.y, a.cx - width / 2 + width, a.bottom,
                        if (contrast) c.palette.screen else NAVY.inkAlpha(205))
                }
            }
            c.g.flush()
            for ((node, point) in visible) {
                val cell = model.cells.getValue(node)
                val active = node == model.selected
                val hot = touches[node]?.hot == true
                val color = when {
                    active || node.finished(model.completed) -> GOLD
                    contrast || hot -> -1
                    model.tracking && node == model.route.next -> CYAN
                    node.available(model.capacity, model.completed) -> BLUE
                    else -> 0xffc3cfe4.toInt()
                }
                val area = point.label
                if (area.h > 0) {
                    val caption = captions.getValue(node)
                    c.center(caption.text, area.x, area.y, area.w, area.h, caption.size, color, caption.role)
                }
                if (hot) c.hover = cell.hint ?: cell.label
            }
        } finally {
            c.g.flush()
            c.g.disableScissor()
        }
    }
}
