package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextSelection
import com.dishanhai.uge.GuideMarkStyle
import com.dishanhai.uge.GuideNoteColor
import net.minecraft.client.gui.GuiGraphics

/** A logical interval is painted once, using the most recent annotation over that interval. */
internal object ArchiveTextMarks {
    data class Mark(val range: IntRange, val style: GuideMarkStyle, val color: GuideNoteColor, val order: Long)
    data class Stroke(val x: Int, val y: Int, val width: Int, val height: Int, val style: GuideMarkStyle, val ink: Int)

    fun layout(block: NativeRichTextBlock, marks: List<Mark>): List<Stroke> {
        if (marks.isEmpty()) return emptyList()
        val ordered = marks.sortedByDescending(Mark::order)
        val cuts = ordered.flatMap { listOf(it.range.first, it.range.last + 1) }.distinct().sorted()
        val runs = buildList<Pair<IntRange, Mark>> {
            for ((start, end) in cuts.zipWithNext()) {
                val mark = ordered.firstOrNull { start in it.range } ?: continue
                val last = lastOrNull()
                if (last?.second == mark && last.first.last + 1 == start) set(lastIndex, (last.first.first until end) to mark)
                else add((start until end) to mark)
            }
        }
        return runs.flatMap { (span, mark) ->
            val from = block.positionAt(span.first) ?: return@flatMap emptyList()
            val to = block.positionAt(span.last + 1) ?: return@flatMap emptyList()
            val ink = mark.color.rgb or 0xff000000.toInt()
            block.selectionBounds(RichTextSelection(from, to)).map { box ->
                Stroke(box.x(), box.y(), box.width(), box.height(), mark.style, ink)
            }
        }
    }

    fun draw(g: GuiGraphics, x: Int, y: Int, marks: List<Stroke>) {
        for ((left, top, width, height, style, ink) in marks) {
            val start = x + left
            val end = start + width
            val bottom = y + top + height
            when (style) {
                GuideMarkStyle.FILL -> g.fill(start, y + top, end, bottom, ArchiveDesign.alpha(ink, .26f))
                GuideMarkStyle.UNDERLINE -> g.fill(start, bottom - 1, end, bottom, ink)
                GuideMarkStyle.DASH -> for (dash in start until end step 4) g.fill(dash, bottom - 1, minOf(dash + 2, end), bottom, ink)
                GuideMarkStyle.EDGE -> g.fill(start, y + top, minOf(start + 1, end), bottom, ink)
            }
        }
    }
}
