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
import kotlin.math.roundToInt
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
        val scale = pane.textScale
        val caption = scale * D.CAPTION_SIZE / D.NAV_SIZE
        val statusY = 9 + (font.lineHeight * scale).roundToInt()
        val nodeHeight = statusY + (font.lineHeight * caption).roundToInt() + 6
        val base = ArchiveLayout.eraNodes(w, entries.size)
        val columns = base.count { it.y == base.first().y }
        val nodes = base.mapIndexed { i, node ->
            node.copy(y = node.y + i / columns * (nodeHeight - node.height), height = nodeHeight)
        }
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
        val titles = actions.map { D.fitLabel(font, it.label, it.width - 15, scale) }
        val summaries = actions.mapIndexed { i, action ->
            D.fitLabel(font, status[i], action.width - if (i == current && readable[i]) 27 else 14, caption)
        }
        val dashed = entries.mapIndexed { i, entry -> !readable[i] || i == future ||
            entry.status == CivilizationArchives.Status.UNKNOWN || entry.status == CivilizationArchives.Status.RESEARCH }
        return Block("civilization-timeline", height + 8, actions) { g, x, y, mx, my, now ->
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
                g.fill(px, py, px + action.width, py + action.height, D.WELL)
                pane.hover(action, g, x, y, mx, my, now, color, active, drawLabel = false, flatChrome = true)
                val shift = if (pane.isActionPressed(action)) 1 else 0
                D.label(g, font, titles[i], px + 7, py + 5 + shift, D.TEXT, scale)
                D.label(g, font, summaries[i], px + 7, py + statusY + shift, color, caption)
                if (active) {
                    val marker = StellarEngineeringArt.vector(g)
                    val cx = px + action.width - 11f
                    val cy = py + statusY + font.lineHeight * caption / 2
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
        val scale = pane.textScale
        val labels = levels.map { D.ui("flow.$it") }
        val columns = (w / (92 * scale)).toInt().coerceIn(1, labels.size)
        val cell = w / columns
        val step = (font.lineHeight * scale).roundToInt() + 3
        val lines = labels.map { font.split(it, ((cell - 30) / scale).toInt().coerceAtLeast(1)) }
        val stride = lines.maxOf { it.size } * step + 12
        val height = ((labels.size + columns - 1) / columns) * stride
        val actions = labels.mapIndexed { i, label ->
            Action("scale-${levels[i]}", label, i % columns * cell, i / columns * stride,
                cell - 2, stride - 2) { selection.select(levels[i]) }
        }
        return Block("civilization-scale", height + 8, actions) { g, x, y, mx, my, now ->
            val emphasis = selection.sample(now)
            for ((i, action) in actions.withIndex()) {
                val active = selection.active(levels[i])
                val px = x + action.left
                val py = y + action.top
                pane.hover(action, g, x, y, mx, my, now, ink, active, drawLabel = false, flatChrome = true)
                // Hover and text may both flush GUI buffers. Bind the marker after drawing the row.
                StellarEngineeringArt.vector(g).diamond(px + 10f, py + action.height / 2f,
                    if (active) 3f + emphasis * 1.5f else 2.5f, D.alpha(ink, if (active) .78f + emphasis * .22f else .52f))
                val top = py + (action.height - lines[i].size * step) / 2 + if (pane.isActionPressed(action)) 2 else 1
                for ((j, label) in lines[i].withIndex()) {
                    D.label(g, font, label, px + 20, top + j * step, if (active) ink else D.TEXT, scale)
                }
            }
        }
    }

    fun relationships(pane: ArchivePane, font: Font, ink: Int, selection: Selection): Block {
        val w = pane.contentWidth
        val scale = pane.textScale
        val step = (font.lineHeight * scale).roundToInt() + 3
        fun lines(label: Component, width: Int) = font.split(label, (width / scale).toInt().coerceAtLeast(1))
            .map { it to (font.width(it) * scale / 2).roundToInt() }
        val center = lines(D.ui("diagram.coexistence"), w - 16)
        val keys = listOf("matter", "information", "law")
        val forms = keys.map { D.ui("flow.$it") }
        val cell = w / forms.size
        val labels = forms.map { lines(it, cell - 14) }
        val nodeHeight = labels.maxOf { it.size } * step + 9
        val middle = w / 2
        val branchY = center.size * step + 20
        val nodeY = branchY + 15
        val actions = forms.mapIndexed { i, label ->
            Action("entity-${keys[i]}", label, i * cell + 3, nodeY, cell - 6, nodeHeight) { selection.select(keys[i]) }
        }
        return Block("civilization-entities", nodeY + nodeHeight + 8, actions) { g, x, y, mx, my, now ->
            for ((i, line) in center.withIndex())
                D.label(g, font, line.first, x + middle - line.second, y + 5 + i * step, ink, scale)
            val art = StellarEngineeringArt.vector(g)
            val edge = D.alpha(ink, .62f)
            val left = x + cell / 2f
            val right = x + cell * 2.5f
            val emphasis = selection.sample(now)
            val by = y + branchY.toFloat()
            art.line(x + middle.toFloat(), by - 12, x + middle.toFloat(), by, edge)
            art.line(left, by, right, by, edge)
            for (i in labels.indices) {
                val cx = x + i * cell + cell / 2f
                val active = selection.active(keys[i])
                val branch = if (active) D.alpha(ink, .62f + emphasis * .38f) else D.alpha(ink, .35f)
                if (active) art.line(x + middle.toFloat(), by, cx, by, branch)
                art.line(cx, by, cx, by + 14, branch)
                art.diamond(cx, by + 8, if (active) 3f else 2f, branch)
            }
            for ((i, label) in labels.withIndex()) {
                val cx = x + i * cell + cell / 2
                val active = selection.active(keys[i])
                pane.hover(actions[i], g, x, y, mx, my, now, ink, active, drawLabel = false, flatChrome = true)
                val top = y + nodeY + (nodeHeight - label.size * step) / 2 + if (pane.isActionPressed(actions[i])) 2 else 1
                for ((line, part) in label.withIndex())
                    D.label(g, font, part.first, cx - part.second, top + line * step, if (active) ink else D.TEXT, scale)
            }
        }
    }
}
