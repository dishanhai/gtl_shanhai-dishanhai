package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth
import kotlin.math.roundToInt

internal object ArchiveLayout {
    const val GAP = 8
    const val MIN_PANE = 112
    const val MAX_PANE = 360
    const val MIN_READER = 376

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
        val budget = width - readerWidth - GAP
        val minimum = (MIN_PANE * interfaceScale).roundToInt()
        val left = if (navigation >= minimum && budget >= minimum) navigation.coerceAtMost(budget) else 0
        val remaining = budget - left - if (left > 0) GAP else 0
        val right = if (inspector >= minimum && remaining >= minimum) inspector.coerceAtMost(remaining) else 0
        return Panes(left, right)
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
