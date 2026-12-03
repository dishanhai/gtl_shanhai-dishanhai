// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.gui.starlifter.CivilizationArchives
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.uge.searchExcerpt
import net.minecraft.client.gui.Font
import net.minecraft.network.chat.Component
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

internal object CivilizationVisuals {
    private fun state(key: String) = Component.translatable(CivilizationArchives.TEXT + "status.$key")

    class Selection {
        private var key: String? = null
        private val emphasis = InterruptibleAnimation(Spring.INDICATOR, 1f)

        fun select(next: String) {
            key = next
            emphasis.snapTo(0f)
            emphasis.blendTo(1f, D.now(), 0, D.motionDuration(260f).toLong().coerceAtLeast(1),
                InterruptibleAnimation.BlendCurve.SMOOTHSTEP)
        }

        fun active(value: String) = key == value
        fun sample(now: Long) = emphasis.sample(now, D.reduced())
    }

    fun timeline(pane: ArchivePane, font: Font, chapter: CivilizationArchives.Chapter,
                 entries: List<CivilizationArchives.Entry>, admits: (CivilizationArchives.Entry) -> Boolean): Block {
        val w = pane.contentWidth
        val nodes = ArchiveLayout.eraNodes(w, entries.size)
        val height = nodes.last().y + nodes.last().height + 9
        val readable = entries.map(admits)
        val current = entries.indexOfFirst { it.key == "era_fantasia" }
        val future = entries.indexOfFirst { it.key == "era_infinity" }
        val colors = entries.mapIndexed { i, entry -> when {
            !readable[i] -> D.MUTED
            i == current -> D.CYAN
            i == future || entry.status == CivilizationArchives.Status.RESEARCH -> D.VIOLET
            entry.status == CivilizationArchives.Status.ARCHIVED -> D.GOLD
            else -> D.MUTED
        } }
        val status = entries.mapIndexed { i, entry -> when {
            !readable[i] -> ArchiveFacets.text("locked")
            i == current -> state("current")
            i == future -> state("future")
            else -> state(entry.status.textKey)
        } }
        val actions = entries.mapIndexed { i, entry ->
            val node = nodes[i]
            val key = chapter.entryKey(entry)
            Action("diagram-${entry.key}", if (readable[i]) Component.translatable(key) else D.code(entry.code),
                node.x, node.y, node.width, node.height) { pane.jumpTo(entry.key) }.also {
                it.hint = if (readable[i]) Component.literal(searchExcerpt(Component.translatable("$key.body").string, emptyList()))
                    else Component.translatable(CivilizationArchives.TEXT + "gate.${entry.gate.textKey}")
            }
        }
        val edges = nodes.zipWithNext(ArchiveLayout::eraEdge)
        val dashed = entries.mapIndexed { i, entry -> !readable[i] || i == future ||
            entry.status == CivilizationArchives.Status.UNKNOWN || entry.status == CivilizationArchives.Status.RESEARCH }
        return Block("civilization-timeline", height + 8, actions) { g, x, y, mx, my, now ->
            D.box(g, x, y, w, height, D.WELL, D.LINE)
            val art = StellarEngineeringArt.vector(g)
            for ((i, edge) in edges.withIndex()) {
                val dx = (edge.endX - edge.x).toFloat().sign
                val dy = (edge.endY - edge.y).toFloat().sign
                val distance = abs(edge.endX - edge.x) + abs(edge.endY - edge.y)
                val sx = (x + edge.x).toFloat()
                val sy = (y + edge.y).toFloat()
                val ex = x + edge.endX.toFloat()
                val ey = y + edge.endY.toFloat()
                val ink = D.alpha(colors[i + 1], .75f)
                if (dashed[i + 1]) for (step in 0 until distance - 4 step 6) {
                    val end = (step + 3).coerceAtMost(distance - 4)
                    art.line(sx + dx * step, sy + dy * step, sx + dx * end, sy + dy * end, ink)
                } else art.line(sx, sy, ex, ey, ink)
                art.line(ex, ey, ex - 4 * dx - 2 * dy, ey - 4 * dy - 2 * dx, ink)
                art.line(ex, ey, ex - 4 * dx + 2 * dy, ey - 4 * dy + 2 * dx, ink)
            }
            for ((i, action) in actions.withIndex()) {
                val px = x + action.left
                val py = y + action.top
                val color = colors[i]
                val active = i == current && readable[i]
                D.box(g, px, py, action.width, action.height, D.HEADER, D.alpha(color, if (active) .84f else .36f))
                pane.hover(action, g, x, y, mx, my, now, color, active, drawLabel = false)
                D.label(g, font, action.label, px + 7, py + 6, action.width - 15)
                D.label(g, font, status[i], px + 7, py + 21, action.width - if (active) 27 else 14, color, .9f)
                if (active) {
                    val marker = StellarEngineeringArt.vector(g)
                    val cx = px + action.width - 11f
                    val cy = py + 24f
                    val phase = if (D.reduced()) 0.0 else (now % 3800L) * (Math.PI * 2 / 3800)
                    marker.diamond(cx, cy, (3.6 + .8 * cos(phase)).toFloat(), D.alpha(color, .27f))
                    marker.diamond(cx, cy, 1.6f, color)
                    marker.diamond(cx + (4 * cos(phase)).toFloat(), cy + (4 * sin(phase)).toFloat(), 1f, color)
                }
            }
        }
    }

    fun scale(pane: ArchivePane, font: Font, levels: List<String>, ink: Int, selection: Selection): Block {
        val w = pane.contentWidth
        val labels = levels.map { D.ui("flow.$it") }
        val columns = minOf(labels.size, (w / 112).coerceAtLeast(1))
        val cell = w / columns
        val stride = 32
        val height = ((labels.size + columns - 1) / columns) * stride + 8
        val actions = labels.mapIndexed { i, label ->
            Action("scale-${levels[i]}", label, i % columns * cell + 4, i / columns * stride + 8,
                cell - 8, 24) { selection.select(levels[i]) }
        }
        return Block("civilization-scale", height + 8, actions) { g, x, y, mx, my, now ->
            D.box(g, x, y, w, height, D.WELL)
            val emphasis = selection.sample(now)
            val art = StellarEngineeringArt.vector(g)
            for ((i, action) in actions.withIndex()) {
                val active = selection.active(levels[i])
                val px = x + action.left
                val py = y + action.top
                pane.hover(action, g, x, y, mx, my, now, ink, active, drawLabel = false)
                art.diamond(px + 10f, py + 12f, if (active) 3f + emphasis * 1.5f else 2.5f,
                    D.alpha(ink, if (active) .78f + emphasis * .22f else .52f))
                D.label(g, font, action.label, px + 20, py + 8, action.width - 24, if (active) ink else D.TEXT)
            }
        }
    }

    fun relationships(pane: ArchivePane, font: Font, ink: Int, selection: Selection): Block {
        val w = pane.contentWidth
        val center = D.ui("diagram.coexistence")
        val keys = listOf("matter", "information", "law")
        val forms = keys.map { D.ui("flow.$it") }
        val cell = w / forms.size
        val lines = forms.map { font.split(it, (cell - 16).coerceAtLeast(1)) }
        val nodeHeight = lines.maxOf { it.size } * 10 + 10
        val middle = w / 2
        val h = 56 + nodeHeight + 8
        val actions = forms.mapIndexed { i, label ->
            Action("entity-${keys[i]}", label, i * cell + 4, 56, cell - 8, nodeHeight) { selection.select(keys[i]) }
        }
        return Block("civilization-entities", h + 8, actions) { g, x, y, mx, my, now ->
            D.box(g, x, y, w, h, D.WELL, D.LINE)
            val centerWidth = (font.width(center) + 22).coerceAtMost(w - 16)
            D.box(g, x + middle - centerWidth / 2, y + 7, centerWidth, 20, D.HEADER, ink)
            D.label(g, font, center, x + middle - centerWidth / 2 + 8, y + 13, centerWidth - 16)
            val art = StellarEngineeringArt.vector(g)
            val edge = D.alpha(ink, .62f)
            val left = x + cell / 2f
            val right = x + cell * 2.5f
            val emphasis = selection.sample(now)
            art.line(x + middle.toFloat(), y + 28f, x + middle.toFloat(), y + 40f, edge)
            art.line(left, y + 40f, right, y + 40f, edge)
            for (i in lines.indices) {
                val cx = x + i * cell + cell / 2f
                val active = selection.active(keys[i])
                val branch = if (active) D.alpha(ink, .62f + emphasis * .38f) else D.alpha(ink, .35f)
                if (active) art.line(x + middle.toFloat(), y + 40f, cx, y + 40f, branch)
                art.line(cx, y + 40f, cx, y + 55f, branch)
                art.diamond(cx, y + 48f, if (active) 3f else 2f, branch)
            }
            for ((i, label) in lines.withIndex()) {
                val px = x + i * cell
                val cx = px + cell / 2f
                val active = selection.active(keys[i])
                D.box(g, px + 4, y + 56, cell - 8, nodeHeight, D.HEADER, if (active) ink else D.LINE)
                pane.hover(actions[i], g, x, y, mx, my, now, ink, active, drawLabel = false)
                for ((line, part) in label.withIndex())
                    g.drawString(font, part, (cx - font.width(part) / 2).toInt(), y + 61 + line * 10, D.TEXT, false)
            }
        }
    }
}
