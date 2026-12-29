package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.BLUE
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.CYAN
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.FAINT
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.GOLD
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.NAVY
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftBranchChart.VIOLET
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanGrid.Area
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanPanel.Cell
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftEnergy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Pace
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchCamera
import net.minecraft.Util
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW.*
import java.util.Locale
import kotlin.math.roundToInt

/** All actions are planner cells. In particular neither view of the graph may submit a server command. */
internal class HelioliftTreeSheet(
    val branches: HelioliftBranches, val preview: Boolean, val limits: Component,
    val stage: Cell, val reason: Component, val charge: Component?, val research: Cell,
    val guide: Cell?, val program: Component?, val current: Component, val feedback: Component?,
    val inspect: (Node) -> Unit
)

/** Only this immutable state invalidates a still capture. Panning and zooming leave the nebula fixed. */
internal data class HelioliftTreeSky(val x: Int, val y: Int, val engineering: Boolean, val group: Int, val completed: Int) {
    val progress get() = completed.toFloat() / Node.entries.size
}

/** Camera state stays with the machine while navigating the catalogue and quote pages. */
internal class HelioliftTreeBoard {
    private val camera = StellarResearchCamera().apply { restore(HelioliftBranchLayout.HOME) }
    private var engineering = false
    private var held = -1
    private var chart: HelioliftBranchLayout.Chart? = null
    val pose get() = camera.pose
    private var lastPose = pose
    private var layout: HelioliftBranchLayout? = null

    fun sky(group: Int, completed: Int) = layout?.chart?.let {
        HelioliftTreeSky(it.cx, it.cy, engineering, group, completed)
    }

    fun reset() {
        camera.restore(HelioliftBranchLayout.HOME)
        held = -1
        lastPose = pose
        chart = layout?.let { HelioliftBranchLayout.Chart(it.chart, it.desk, engineering, pose) }
    }

    fun resize(d: HelioliftDesk) {
        layout = HelioliftBranchLayout(d)
        reset()
    }

    fun cancel(): Boolean {
        held = -1
        return camera.cancel()
    }

    fun press(x: Double, y: Double, button: Int, empty: Boolean): Boolean {
        // A second button must not change the camera behind a still-visible target.
        if (camera.dragging) return true
        if (layout?.chart?.contains(x, y) != true || pose.scale <= 1.0 ||
            button != GLFW_MOUSE_BUTTON_MIDDLE && !(button == GLFW_MOUSE_BUTTON_LEFT && empty)) return false
        held = button
        camera.begin(Util.getMillis())
        return true
    }

    fun drag(button: Int, dx: Double, dy: Double): Boolean {
        if (!camera.dragging || held != button) return false
        if (dx.isFinite() && dy.isFinite()) {
            val view = requireNotNull(layout).view
            camera.drag(dx.coerceIn(-view.width, view.width), dy.coerceIn(-view.height, view.height), Util.getMillis())
        }
        return true
    }

    fun release(button: Int): Boolean {
        if (!camera.dragging || held != button) return false
        camera.release(Util.getMillis(), true)
        held = -1
        bound()
        return true
    }

    private fun bound() {
        val a = layout?.view ?: return
        val scale = pose.scale.coerceIn(1.0, 2.5)
        val dx = a.width * .5 * (1 - 1 / scale)
        val dy = a.height * .5 * (1 - 1 / scale)
        camera.restore(StellarResearchCamera.Pose(pose.x.coerceIn(-dx, dx), pose.y.coerceIn(-dy, dy), scale))
    }

    fun zoom(x: Double, y: Double, delta: Double): Boolean {
        val a = layout ?: return false
        if (camera.dragging || !a.chart.contains(x, y) || !delta.isFinite() || delta == 0.0) return false
        // The chart leaves half a label below its origin. Keep the point under the cursor fixed.
        val ox = x - a.chart.cx
        val oy = y - a.chart.cy + requireNotNull(chart).labelHeight * .5
        camera.zoom(a.view, a.view.cx + ox, a.view.cy + oy, delta.coerceIn(-3.0, 3.0), true, 1.0)
        if (camera.pose.scale > 2.5) {
            val extra = 1 / camera.pose.scale - 1 / 2.5
            camera.restore(StellarResearchCamera.Pose(camera.pose.x + ox * extra, camera.pose.y + oy * extra, 2.5))
        }
        bound()
        return true
    }

    fun shortcut(key: Int): Boolean {
        val a = layout ?: return false
        return when (key) {
            GLFW_KEY_HOME -> { reset(); true }
            GLFW_KEY_EQUAL, GLFW_KEY_KP_ADD -> zoom(a.view.cx, a.view.cy, 1.0)
            GLFW_KEY_MINUS, GLFW_KEY_KP_SUBTRACT -> zoom(a.view.cx, a.view.cy, -1.0)
            else -> false
        }
    }

    private fun currentChart(): HelioliftBranchLayout.Chart {
        val a = requireNotNull(layout)
        if (pose != lastPose || chart == null) {
            chart = HelioliftBranchLayout.Chart(a.chart, a.desk, engineering, pose)
            lastPose = pose
        }
        return requireNotNull(chart)
    }

    /** Keep the user's zoom. Only move the camera if the requested prerequisite is clipped. */
    fun reveal(node: Node): Area {
        val frame = requireNotNull(layout).chart
        val hit = currentChart().nodes.getValue(node).hit
        if (hit.clip(frame) == hit) return hit
        camera.restore(StellarResearchCamera.Pose(pose.x + (hit.cx - frame.cx) / pose.scale,
            pose.y + (hit.cy - frame.cy) / pose.scale, pose.scale))
        bound()
        return requireNotNull(currentChart().nodes.getValue(node).target(frame, false))
    }

    fun draw(c: HelioliftCanvas, sheet: HelioliftTreeSheet, header: List<Cell>, bind: BranchTarget,
             follow: (Node) -> Unit, changed: () -> Unit) {
        val a = requireNotNull(layout)
        val painter = Painter(c, a, sheet, bind)
        painter.frame(header)
        painter.projections(engineering, pose.scale, { engineering = it; reset(); changed() }, {
            if (it == 0.0) reset() else zoom(a.view.cx, a.view.cy, it)
            changed()
        })
        HelioliftBranchChart.draw(c, currentChart(), a.chart, sheet.branches, bind)
        if (painter.showRoute) painter.route(follow) else painter.legend()
        painter.capacity()
        painter.inspector(follow)
    }

    private class Painter(val c: HelioliftCanvas, val a: HelioliftBranchLayout,
                          val data: HelioliftTreeSheet, val bind: BranchTarget) {
        private val d = c.d
        private val g = c.g
        private val p = c.palette
        private val bright = if (p.contrast) -1 else 0xffedf2fc.toInt()
        private val dim = if (p.contrast) p.dim else FAINT
        private val edge = if (p.contrast) p.edge else 0xff334461.toInt()
        private val muted = if (p.contrast) p.dim else 0xff9daec7.toInt()
        private val m = data.branches
        private val selected = m.selected
        private val state = m.state(selected)
        val showRoute = m.tracking && (a.legend != null || data.feedback == null)
        private val next = HelioliftUpgrades.next(m.capacity)
        private fun u(n: Int) = d.u(n)
        private fun small(key: String, vararg args: Any) = planText("tree.$key", *args)

        private fun label(text: Component, box: Area, size: Int, ink: Int, role: Role = Role.BODY, end: Boolean = false) {
            if (box.w <= 0 || box.h < u(size)) return
            val x = if (end) box.right - minOf(box.w, c.width(text, size, role)) else box.x
            c.text(text, x, box.cy - u(size) / 2 + 1, box.right - x, size, ink, role)
            if (over(box) && c.width(text, size, role) > box.w) c.hover = text
        }

        private fun lines(text: Component, box: Area, size: Int, ink: Int): Int {
            if (box.w <= 0 || box.h <= 0) return 0
            val pitch = u(size + 3)
            val all = c.letters.wrap(c.font, text, box.w, u(size))
            val n = minOf(box.h / pitch, all.size)
            for (i in 0 until n) c.letters.row(g, c.font, all[i], box.x, box.y + pitch * i, ink, u(size))
            if (n < all.size && over(box)) c.hover = text
            return n * pitch
        }

        private fun over(b: Area) = b.contains(c.mx.toDouble(), c.my.toDouble())

        private fun rule(x: Int, y: Int, w: Int) = g.fill(x, y, x + w, y + 1, edge)

        private fun tool(box: Area, cell: Cell, icon: String? = null, glyphOnly: Boolean = false,
                         tab: Boolean = false, strong: Boolean = cell.primary) {
            val t = bind(box, cell)
            val hot = cell.enabled && (t.hot || t.focused)
            val main = strong && cell.enabled
            val color = when {
                !cell.enabled -> muted
                main -> NAVY
                cell.selected -> GOLD
                hot -> -1
                else -> bright
            }
            val tint = when {
                main && t.down -> BLUE
                main && hot -> -1
                main -> if (p.contrast) -1 else GOLD
                t.down -> 0xff405579.toInt()
                cell.selected -> GOLD.inkAlpha(30)
                hot -> BLUE.inkAlpha(42)
                else -> 0x50061426
            }
            if (tab) {
                if (cell.selected || hot || t.down) g.fillGradient(box.x, box.y, box.right, box.bottom,
                    tint.inkAlpha(3), tint)
                if (cell.selected) g.fill(box.x + u(3), box.bottom - u(1), box.right - u(3), box.bottom, GOLD)
            } else c.box(box.x, box.y, box.w, box.h, 3, tint, if (hot) BLUE else if (main) 0 else edge)
            val size = if (box.h < u(19) || d.narrow) 8 else if (tab) 10 else 9
            val role = if (main || cell.selected) Role.ACTION else Role.BODY
            val span = if (glyphOnly) 0 else c.width(cell.label, size, role)
            val side = minOf(u(if (tab) 12 else 11), box.h - u(4))
            val mark = icon != null && (glyphOnly || span + side + u(9) <= box.w)
            val dx = if (!glyphOnly && mark) side + u(4) else 0
            val y = box.cy + if (t.down) 1 else 0
            if (mark) c.glyph(requireNotNull(icon), if (glyphOnly) box.cx - side / 2 else box.cx - (span + dx) / 2,
                y - side / 2, side, if (!cell.enabled || main || cell.selected) color else BLUE)
            if (!glyphOnly) c.center(cell.label, box.x + u(2) + dx, y - box.h / 2, box.w - dx - u(4), box.h, size, color, role)
            if (t.focused) c.box(box.x, box.y, box.w, box.h, 3, 0, if (main) NAVY else -1)
            if (over(box) && (glyphOnly || cell.hint != null || span + u(4) > box.w))
                c.hover = cell.hint?.let { cell.label.copy().append(" · ").append(it) } ?: cell.label
        }

        fun frame(header: List<Cell>) {
            val top = a.top
            val bottom = a.bottom
            if (p.contrast) g.fill(0, 0, d.width, d.height, p.screen)
            else g.fillGradient(0, 0, d.width, d.height, 0x7f071328, 0x59091429)
            for (bar in listOf(top, bottom)) {
                c.pane(bar.x, bar.y, bar.w, bar.h, 1)
                g.fill(bar.x, bar.y, bar.right, bar.bottom, if (p.contrast) p.screen else NAVY.inkAlpha(159))
            }
            rule(0, top.bottom - 1, top.w)
            rule(0, bottom.y, bottom.w)
            val mark = u(if (a.wide) 20 else 14)
            c.glyph("ring", d.margin, top.cy - mark / 2, mark, GOLD)
            val start = d.margin + mark + u(4)
            val brand = if (a.wide) u(97) else if (a.compact) start else u(75)
            if (!a.compact) {
                label(small("brand"), Area(start, if (a.wide) u(2) else 0, brand - start - u(2),
                    if (a.wide) u(17) else top.h), if (a.wide) 13 else 10, bright, Role.TITLE)
                if (a.wide) label(small("tier"), Area(start, u(18), brand - start, u(12)), 8, dim)
            }
            val back = Area(d.width - d.margin - u(if (a.wide) 50 else 36), 0,
                u(if (a.wide) 50 else 36), top.h)
            val tabs = header.dropLast(1)
            val step = minOf(u(if (a.wide) 59 else 43), (back.x - brand) / maxOf(1, tabs.size))
            for ((i, cell) in tabs.withIndex()) {
                val area = Area(brand + step * i, 0, step, top.h)
                if (cell.action == null) label(cell.label, area, 9, dim)
                else tool(area, cell, cell.icon, tab = true)
            }
            val middle = brand + tabs.size * step + u(6)
            val room = back.x - middle - u(6)
            if (room > u(26)) {
                val progress = if (data.preview) small("previewOnly") else small("completed", m.completed.countOneBits())
                val full = if (a.wide && !data.preview) data.current.copy().append("    ").append(progress) else progress
                label(if (c.width(full, 9) <= room) full else progress, Area(middle, 0, room, top.h), 9, dim, end = true)
            }
            g.fill(back.x, u(5), back.x + 1, top.bottom - u(5), edge)
            tool(back, header.last(), header.last().icon, tab = true)
            if (a.legend == null && showRoute) return
            val space = (if (a.wide) d.width - d.margin else a.expand.x - d.pad) - d.margin
            val help = small("keys")
            val width = c.width(help, 8)
            val show = a.wide && space > width + c.width(data.limits, 9) + u(30)
            if (show) label(help, Area(bottom.right - width - d.margin, bottom.y, width, bottom.h), 8, dim)
            val text = data.feedback ?: if (!a.wide && (!data.stage.enabled || !data.stage.primary && !data.preview))
                data.reason else data.limits
            label(text, Area(d.margin, bottom.y, space - if (show) width + u(16) else 0, bottom.h),
                if (a.wide) 9 else 8, if (data.feedback != null) GOLD else bright)
        }

        fun projections(engineering: Boolean, zoom: Double, mode: (Boolean) -> Unit, magnify: (Double) -> Unit) {
            for (i in 0..1) {
                val cell = Cell(small(if (i == 0) "atlas" else "graph"), selected = engineering == (i == 1)) { mode(i == 1) }
                tool(a.projection(i), cell, if (i == 0) "overview" else "link", tab = true)
            }
            val pct = Area(a.tool(0).right, a.bar.y, a.tool(1).x - a.tool(0).right, a.bar.h)
            c.center(plain((zoom * 100).roundToInt().toString() + "%"), pct.x, pct.y, pct.w, pct.h, 8, bright)
            tool(a.tool(0), Cell(small("minus"), enabled = zoom > 1.0) { magnify(-1.0) }, "minus", true)
            tool(a.tool(1), Cell(small("plus"), enabled = zoom < 2.5) { magnify(1.0) }, "plus", true)
            tool(a.tool(2), Cell(small("home"), hint = small("gestures")) { magnify(.0) }, "fit", true)
        }

        /** Read-only breadcrumbs. "Next" navigates to the inspector, never pays for a milestone. */
        fun route(follow: (Node) -> Unit) {
            val b = a.route
            val r = m.route
            val goal = m.cells.getValue(r.goal).label
            val next = r.next
            val ink = if (p.contrast) -1 else CYAN
            val target = b.copy(w = b.w * 30 / 100)
            val right = b.copy(x = b.x + b.w * 64 / 100, w = b.w - b.w * 64 / 100)
            val center = Area(target.right + u(3), b.y, right.x - target.right - u(6), b.h)
            val count = small("route.count", r.done, r.total)
            val amounts = small("route.left", r.left, r.slots)
            val barHeight = u(2)
            val track = center.copy(y = center.bottom - barHeight - u(1), h = barHeight)
            c.box(b.x, b.y, b.w, b.h, 3, if (p.contrast) p.screen else NAVY.inkAlpha(209), 0)
            if (r.goal != selected) {
                tool(target, Cell(small("route.back", goal), hint = m.routeHint) { follow(r.goal) }, "previous")
            } else {
                val name = small("route.goal", goal)
                val shown = if (c.width(name, 8, Role.ACTION) + u(4) <= target.w) name else goal
                label(shown, target.copy(x = target.x + u(3), w = target.w - u(3)), 8, GOLD, Role.ACTION)
                if (over(target)) c.hover = m.routeHint
            }
            val full = count.copy().append("  ·  ").append(amounts)
            val caption = when {
                c.width(full, 8) <= center.w -> full
                c.width(amounts, 8) <= center.w && !data.preview -> amounts
                else -> count
            }
            c.center(caption, center.x, center.y, center.w, center.h - u(3), 8, bright)
            for (i in 0 until r.total) {
                val left = track.x + i * track.w / r.total
                val end = track.x + (i + 1) * track.w / r.total
                val color = if (i < r.done) GOLD else if (i == r.done) ink else edge
                g.fill(left, track.y, maxOf(left + 1, end - 1), track.bottom, color)
            }
            if (over(center)) c.hover = m.routeHint
            when {
                next == null -> label(small("done"), right, 9, GOLD, Role.ACTION, end = true)
                next == selected && selected.available(m.capacity, m.completed) ->
                    tool(right, Cell(small("route.choose", m.cells.getValue(next).label),
                        hint = small("batch"), action = data.research.action), "knowledge")
                else -> {
                    val name = m.cells.getValue(next)
                    val text = if (next.slots() > m.capacity) small("route.need", next.slots(), name.label)
                        else small("route.next", name.label)
                    if (next == selected) label(small("threshold", next.slots()), right, 8, ink, end = true)
                    else tool(right, Cell(text, hint = name.hint) { follow(next) }, "next")
                }
            }
        }

        fun legend() {
            val b = a.legend ?: return
            val states = listOf("done", "open", "locked")
            val step = minOf(u(57), b.w / states.size)
            val x = b.cx - (step * 3) / 2
            val ink = ResearchInk(g)
            for ((i, state) in states.withIndex()) HelioliftBranchChart.badge(ink,
                (x + i * step + u(5)).toDouble(), b.cy.toDouble(), u(4).toDouble(), state, p.contrast)
            g.flush()
            for ((i, state) in states.withIndex())
                label(small(state), Area(x + step * i + u(12), b.y, step - u(12), b.h), 8, dim)
        }

        private fun plate(b: Area, accent: Int): Area {
            c.pane(b.x, b.y, b.w, b.h, 2)
            if (!p.contrast) g.fillGradient(b.x + 1, b.y + 1, b.right - 1, b.bottom - 1,
                0xb20d1e38.toInt(), 0xa9081020.toInt())
            g.fill(b.x + a.inset, b.y, b.x + a.inset + u(21), b.y + u(1), accent)
            return b.inset(a.inset)
        }

        fun capacity() {
            a.rail?.let { panel ->
                val b = plate(panel, GOLD)
                label(small("calibration"), Area(b.x, b.y, b.w, u(14)), 10, bright, Role.TITLE)
                val header = if (data.preview) small("previewOnly") else small("installed", m.capacity)
                label(header, Area(b.x, b.y + u(15), b.w, u(17)), 11, GOLD, Role.ACTION)
                val stops = HelioliftUpgrades.MILESTONES
                val first = b.y + u(38)
                val reserve = if (data.charge == null) 50 else 75
                val pitch = ((a.expand.y - first - u(reserve)) / stops.size).coerceIn(u(15), u(34))
                val axis = b.x + u(6)
                val top = first + pitch / 2
                val last = top + pitch * (stops.size - 1)
                g.fill(axis, top, axis + u(1), last, edge)
                val count = stops.count { it <= m.capacity }
                if (count > 1) g.fill(axis, top, axis + u(1), top + (count - 1) * pitch, GOLD)
                for ((i, n) in stops.withIndex()) {
                    val current = n == next && n > m.capacity && !data.preview
                    val reached = n <= m.capacity
                    val color = if (reached) GOLD else if (current) BLUE else dim
                    val row = Area(b.x, first + pitch * i, b.w, pitch)
                    if (current) g.fill(row.x, row.y, row.right, row.bottom, BLUE.inkAlpha(25))
                    val ink = ResearchInk(g)
                    HelioliftBranchChart.badge(ink, axis + .5, row.cy.toDouble(), u(4).toDouble(),
                        if (reached) "done" else if (current) "open" else "locked", p.contrast)
                    g.flush()
                    val line = Area(axis + u(10), row.y, row.right - axis - u(10), pitch)
                    label(small("capacity", n), line, 9, color, if (current) Role.ACTION else Role.BODY)
                    if (over(row)) c.hover = small("capacityWork", n, n * Pace.BASE.work(),
                        n * Pace.MILLENNIUM.work(), n * Pace.BOTH.work())
                    if (current) c.glyph("next", line.right - u(10), row.cy - u(5), u(10), BLUE)
                }
                val divider = first + pitch * stops.size + u(4)
                rule(b.x, divider, b.w)
                val remaining = Area(b.x, divider + u(6), b.w, a.expand.y - divider - u(9))
                val cost = data.charge
                val space = if (cost != null && remaining.h >= u(48)) u(23) else 0
                if (space > 0 && cost != null) {
                    label(small("energy"), remaining.copy(h = u(10)), 8, dim)
                    label(cost, Area(b.x, remaining.y + u(10), b.w, u(11)), 8, bright)
                }
                lines(data.reason, Area(b.x, remaining.y + space, b.w, remaining.h - space), 8, dim)
            }
            val icon = if (data.preview) "layers" else if (data.stage.primary) "plus" else "previous"
            tool(a.expand, data.stage, if (data.stage.enabled) icon else null)
        }

        fun inspector(follow: (Node) -> Unit) {
            val tone = when (state) { "done" -> GOLD; "open" -> BLUE; else -> VIOLET }
            val b = plate(a.detail, tone)
            val large = a.wide
            val title = m.cells.getValue(selected).label
            val guide = data.guide
            val limit = (if (guide == null) a.action.y else a.secondary.y) - u(3)
            val list = HelioliftBranches.recipes.getValue(selected)
            val beams = list.first().beams()
            var y = b.y
            fun row(height: Int) = Area(b.x, y, b.w, u(height)).also { y = it.bottom }
            fun remaining() = limit - y
            fun space(n: Int) { y += u(n) }
            fun mark(row: Area, status: String, name: Component, color: Int) {
                val ink = ResearchInk(g)
                HelioliftBranchChart.badge(ink, (row.x + u(4)).toDouble(), row.cy.toDouble(),
                    u(4).toDouble(), status, p.contrast)
                g.flush()
                label(name, row.copy(x = row.x + u(12), w = row.w - u(12)), if (large) 9 else 8, color)
            }
            val rank = row(if (large) 15 else 11)
            mark(rank, state, small(state), tone)
            if (large) {
                val number = (selected.ordinal + 1).toString().padStart(2, '0')
                label(small("number", number), rank, 8, dim, end = true)
            }
            val titleSize = if (!large) 10 else if (c.width(title, 15, Role.TITLE) > b.w) 12 else 15
            label(title, row(if (large) 24 else 15), titleSize, bright, Role.TITLE)
            if (large && selected.specialty() && remaining() >= u(166))
                label(small("line", m.cells.getValue(selected.main()).label), row(12), 8, tone)
            label(small("summary", list.size, beams), row(if (large) 15 else 11), if (large) 9 else 8, dim)
            if (large) {
                val power = HelioliftEnergy.UNIFIED_PER_SLOT * beams.toBigInteger()
                label(small("power", String.format(Locale.ROOT, "%,d", power)), row(13), 9, BLUE)
                space(5)
            }
            rule(b.x, y, b.w)
            space(if (large) 6 else 2)
            val need = selected.slots()
            val slots = row(if (large) 16 else 12)
            val enough = m.capacity >= need
            val slotText = when {
                data.preview -> small("threshold", need)
                m.capacity > need -> small("met", need)
                else -> small("progress", m.capacity, need)
            }
            label(slotText, slots, if (large) 10 else 8, if (enough) GOLD else bright, Role.ACTION)
            if (!a.compact) {
                val bar = row(3)
                val n = HelioliftUpgrades.MILESTONES.indexOf(need) + 1
                for (j in 0 until n) {
                    val color = if (m.capacity >= HelioliftUpgrades.MILESTONES[j]) GOLD else edge
                    g.fill(bar.x + bar.w * j / n, bar.y, bar.x + bar.w * (j + 1) / n - u(1), bar.bottom, color)
                }
                space(if (large) 6 else 3)
            }
            val deps = selected.parents()
            val pitch = if (large) 16 else 11
            if (large) label(small("prerequisite"), row(14), 8, dim)
            if (deps.isEmpty()) label(small("root"), row(pitch), if (large) 9 else 8, bright)
            for (node in deps) {
                val source = m.cells.getValue(node)
                val jump = Cell(small("trace", source.label), hint = source.hint) { follow(node) }
                val target = row(pitch)
                val t = bind(target, jump)
                val hot = t.hot || t.focused
                val icon = minOf(u(10), target.h - u(2))
                val ink = if (node.finished(m.completed)) GOLD else BLUE
                if (hot) g.fill(target.x, target.y, target.right, target.bottom, ink.inkAlpha(if (t.down) 80 else 31))
                if (t.focused) c.box(target.x, target.y, target.w, target.h, 2, 0, -1)
                val line = target.copy(w = target.w - icon - u(3), y = target.y + if (t.down) 1 else 0)
                mark(line, m.state(node), source.label, if (hot || p.contrast) -1 else ink)
                c.glyph("next", target.right - icon - u(1), line.cy - icon / 2, icon, if (hot) -1 else ink)
                if (t.hot) c.hover = jump.label.copy().append("  ").append(source.hint ?: source.label)
            }
            if (remaining() >= u(34)) {
                space(5)
                rule(b.x, y, b.w)
                space(5)
                val tip = when {
                    state == "done" -> small("cleared")
                    state == "open" -> small("batch")
                    selected == Node.CONFINEMENT -> small("both")
                    deps.size == 2 -> small("fork")
                    else -> small("batch")
                }
                y += lines(tip, Area(b.x, y, b.w, minOf(remaining(), u(36))), 8, dim)
            }
            val program = data.program
            val reserve = if (program != null && remaining() >= u(16)) u(15) else 0
            if (remaining() - reserve >= u(35)) {
                space(4)
                label(small("examples"), row(12), 8, dim)
                for (recipe in list) {
                    val room = remaining() - reserve
                    if (room < u(13)) break
                    val name = Component.translatable(recipe.translationKey())
                    if (room >= u(24) && c.width(name, 9) > b.w)
                        y += lines(name, Area(b.x, y, b.w, minOf(room, u(26))), 8, bright) + u(1)
                    else label(name, row(13), 9, bright)
                }
            }
            if (reserve > 0 && program != null) label(program, Area(b.x, limit - reserve, b.w, reserve), 8, tone)
            if (guide != null) {
                tool(a.secondary, data.research, "knowledge")
                tool(a.action, guide, "layers")
            } else tool(a.action, data.research, "knowledge")
        }
    }
}
