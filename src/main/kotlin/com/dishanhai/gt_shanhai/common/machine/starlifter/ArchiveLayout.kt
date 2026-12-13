package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth
import com.dishanhai.sh_better_ui.kernel.api.layout.WorkspaceColumns
import kotlin.math.roundToInt

internal object ArchiveLayout {
    const val GAP = 8
    const val MIN_PANE = 112
    const val MAX_PANE = 360
    const val MIN_READER = 376

    enum class Navigation { RAIL, TABS, MENU }

    /** Measured in GUI units. A short viewport can fit one row and keeps the full text size. */
    data class Shell(
        val navigation: Navigation, val margin: Int, val title: Int, val control: Int,
        val tool: Int, val footer: Int, val gap: Int
    ) {
        val header get() = if (navigation == Navigation.TABS) title + control + 3 else title
        val bodyTop get() = header + gap
        val routeTop get() = if (navigation == Navigation.RAIL) bodyTop + 4 else title + 1
        val toolTop get() = if (navigation == Navigation.TABS) routeTop else (title - control) / 2
    }

    fun shell(width: Int, height: Int, scale: Float, immersive: Boolean, tabSpan: Int): Shell {
        val short = height < 258 * scale
        val margin = when {
            width < 480 * scale || short -> 6
            width < 960 * scale -> 10
            else -> 16
        }
        val navigation = when {
            immersive || short -> Navigation.MENU
            width >= 960 * scale && height >= 360 * scale -> Navigation.RAIL
            width >= 480 * scale && width - margin * 2 >= tabSpan -> Navigation.TABS
            else -> Navigation.MENU
        }
        val compact = navigation == Navigation.MENU
        return Shell(navigation, margin, ((if (compact) 26 else 33) * scale).roundToInt(),
            (20 * scale).roundToInt(), ((if (compact) 22 else 24) * scale).roundToInt(),
            if (short || immersive) 0 else 17, if (compact) 2 else 6)
    }

    data class SearchPanel(val x: Int, val y: Int, val width: Int, val height: Int)

    fun searchPanel(width: Int, height: Int, scale: Float): SearchPanel {
        val margin = if (height < 245 || width < 440) 6 else 14
        val span = minOf(width - margin * 2, (528 * scale).roundToInt())
        val depth = minOf(height - margin * 2, (338 * scale).roundToInt())
        val top = maxOf(margin, (height - depth) / 3)
        return SearchPanel((width - span) / 2, top, span, depth)
    }

    fun pageStep(height: Int, stickyHeight: Int) = (height - stickyHeight - 8).coerceAtLeast(1)

    data class EraNode(val x: Int, val y: Int, val width: Int, val height: Int) {
        val centerX get() = x + width / 2
        val centerY get() = y + height / 2
    }

    data class EraEdge(val x: Int, val y: Int, val endX: Int, val endY: Int)

    fun eraNodes(width: Int, count: Int): List<EraNode> {
        val columns = (width / 128).coerceIn(1, 3)
        val cell = width / columns
        return List(count) { index ->
            val row = index / columns
            val slot = index % columns
            val column = if (row % 2 == 0) slot else columns - 1 - slot
            EraNode(column * cell + 11, 9 + row * 58, cell - 22, 36)
        }
    }

    fun eraEdge(from: EraNode, to: EraNode): EraEdge = when {
        from.y != to.y -> EraEdge(from.centerX, from.y + from.height + 2, to.centerX, to.y - 3)
        from.x < to.x -> EraEdge(from.x + from.width + 2, from.centerY, to.x - 3, to.centerY)
        else -> EraEdge(from.x - 2, from.centerY, to.x + to.width + 3, to.centerY)
    }

    data class FilterWorkbench(val left: Int, val span: Int, val top: Int, val footer: Int,
                               val conditionWidth: Int, val conditionHeight: Int, val resultX: Int,
                               val resultTop: Int, val resultWidth: Int, val resultHeight: Int, val tabbed: Boolean)

    fun filterWorkbench(width: Int, height: Int): FilterWorkbench {
        val span = (width - 16).coerceIn(1, 768)
        val left = (width - span) / 2
        val horizontal = span >= 500
        val tabbed = !horizontal && height < 245
        val top = if (height >= 245) 64 else 57
        val footer = height - 27
        val depth = footer - top - 6
        val conditions = if (horizontal) (span * .43f).roundToInt() else span
        val conditionHeight = if (horizontal || tabbed) depth else ((depth - GAP) * .46f).roundToInt().coerceAtLeast(1)
        val resultTop = if (horizontal || tabbed) top else top + conditionHeight + GAP
        return FilterWorkbench(left, span, top, footer, conditions, conditionHeight,
            if (horizontal) left + conditions + GAP else left, resultTop,
            if (horizontal) span - conditions - GAP else span, footer - resultTop - 6, tabbed)
    }

    enum class Cover { EXPANDED, STANDARD, COMPACT }

    fun cover(viewport: Int, width: Int, illustrated: Boolean, expanded: Boolean): Cover = when {
        !illustrated || viewport < 215 || width < 244 -> Cover.COMPACT
        expanded && viewport >= 310 && width >= 500 -> Cover.EXPANDED
        else -> Cover.STANDARD
    }

    fun coverBudget(viewport: Int, cover: Cover): Int = when (cover) {
        Cover.EXPANDED -> (viewport * .36f).roundToInt()
        Cover.STANDARD -> (viewport * .29f).roundToInt()
        Cover.COMPACT -> (viewport * .25f).roundToInt()
    }

    fun collapse(offset: Double, coverHeight: Int): Float {
        val progress = (offset / coverHeight.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
        return progress * progress * (3 - 2 * progress)
    }

    data class Panes(val navigation: Int, val inspector: Int)

    fun panes(width: Int, navigation: Int, inspector: Int, interfaceScale: Float,
              readerWidth: Int = (300 * interfaceScale).roundToInt()): Panes {
        val minimum = (MIN_PANE * interfaceScale).roundToInt()
        val columns = WorkspaceColumns.fit(width, navigation, inspector, minimum, readerWidth, GAP)
        return Panes(columns.navigation(), columns.inspector())
    }

    fun contentWidth(available: Int, policy: KnowledgeWidth, preferred: KnowledgeWidth, readingLimit: Int, scale: Float): Int {
        val chosen = if (policy == KnowledgeWidth.AUTO) preferred else policy
        if (chosen == KnowledgeWidth.FULL_WIDTH) return available
        val multiplier = when (chosen) {
            KnowledgeWidth.READING -> 1f
            KnowledgeWidth.STANDARD -> 1.25f
            else -> 1.65f
        }
        return minOf(available, (readingLimit * multiplier * scale).roundToInt()).coerceAtLeast(1)
    }
}
