package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.client.gui.GuiGraphics
import kotlin.math.roundToInt

/** Presentation follows the current hit regions, including clipped and projected targets. */
internal object StellarTrainingFocus {
    fun draw(g: GuiGraphics, area: ResearchArea, targets: List<ResearchArea>, strong: Boolean,
             pulse: Double, origin: ResearchArea? = null, chamfered: Boolean = false,
             context: List<ResearchArea> = emptyList()) {
        val highlights = targets.mapNotNull(area::intersect).distinct()
        val main = highlights.firstOrNull() ?: return
        val bevel = chamfered && main == targets.first() && main.width >= 5 && main.height >= 4
        if (strong) {
            val shade = (((pulse * 28).roundToInt() + 112) shl 24) or 0x080d14
            val opening = if (bevel) listOf(
                main.copy(right = main.right - 3),
                main.copy(left = main.right - 3, right = main.right - 1, top = main.top + 1),
                main.copy(left = main.right - 1, top = main.top + 3)
            ) else listOf(main)
            for (covered in shadeRegions(area, opening + highlights.drop(1) + context)) {
                g.fill(covered.left.roundToInt(), covered.top.roundToInt(),
                    covered.right.roundToInt(), covered.bottom.roundToInt(), shade)
            }
        }
        for ((index, highlight) in highlights.withIndex()) {
            val x = highlight.left.roundToInt()
            val y = highlight.top.roundToInt()
            val w = highlight.right.roundToInt() - x
            val h = highlight.bottom.roundToInt() - y
            if (w < 1 || h < 1) continue
            if (index == 0 && bevel) {
                val color = 0xff9de6ef.toInt()
                g.fill(x, y, x + w - 3, y + 1, color)
                g.fill(x + w - 3, y + 1, x + w - 1, y + 2, color)
                g.fill(x + w - 2, y + 2, x + w - 1, y + 3, color)
                g.fill(x + w - 1, y + 3, x + w, y + h, color)
                g.fill(x, y, x + 1, y + h, color)
                g.fill(x, y + h - 1, x + w, y + h, color)
            } else g.renderOutline(x, y, w, h, if (index == 0) 0xff9de6ef.toInt() else 0xff6498a5.toInt())
        }
        if (origin != null && origin.left >= main.right + 10) {
            val target = main
            val y = target.cy.roundToInt()
            val start = target.right.toInt() + 2
            val end = origin.left.toInt() - 3
            val color = 0xff8cd5e2.toInt()
            val elbow = end - 2
            for (x in start + 8 until elbow step 4) g.fill(x, y, x + 2, y + 1, color)
            for (row in minOf(y, origin.cy.toInt()) until maxOf(y, origin.cy.toInt()) step 4)
                g.fill(elbow, row, elbow + 1, row + 2, color)
            StellarResearchVectors.control(g, "locate", start.toDouble(), y - 4.0, 8.0, color, 0.0, pulse.coerceIn(.75, 1.0))
        }
    }

    /** Fill the gaps between visible regions once, including where those regions overlap. */
    internal fun shadeRegions(area: ResearchArea, openings: List<ResearchArea>): List<ResearchArea> {
        val holes = openings.mapNotNull(area::intersect).sortedBy(ResearchArea::top)
        val columns = (listOf(area.left, area.right) + holes.flatMap { listOf(it.left, it.right) }).distinct().sorted()
        return buildList {
            for ((left, right) in columns.zipWithNext()) {
                var top = area.top
                for (hole in holes) {
                    if (left < hole.left || right > hole.right) continue
                    if (top < hole.top) add(ResearchArea(left, top, right, hole.top))
                    top = maxOf(top, hole.bottom)
                }
                if (top < area.bottom) add(ResearchArea(left, top, right, area.bottom))
            }
        }
    }
}

/** A clock for a replay. The owner resolves each cue against the current view before applying it. */
internal class StellarTrainingPlayback(val cues: List<String>) {
    var index = 0
        private set
    var playing = true
    var speed = 1
        private set
    var fraction = 0.0
        private set
    private var ticks = 0

    fun changeSpeed() {
        speed = when (speed) { 1 -> 2; 2 -> 4; else -> 1 }
    }

    fun tick(reduced: Boolean, ready: Boolean): Boolean {
        if (!playing || !ready) return false
        val duration = if (reduced) 6 else 14
        ticks += speed
        fraction = (ticks.toDouble() / duration).coerceAtMost(1.0)
        return ticks >= duration
    }

    fun advance() {
        seek(index + 1)
    }

    fun seek(node: Int) {
        index = node.coerceIn(0, cues.size)
        ticks = 0
        fraction = 0.0
    }

    val cue get() = cues.getOrNull(index)
}
