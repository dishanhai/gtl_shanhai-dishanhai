package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.network.chat.Component

internal fun millenniumWorkLabel(key: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.work." + key, *args)

/** Each reading keeps its unit. Reserve the actual source caption before giving the number the remaining space. */
internal data class BudgetColumns(val name: Int, val reading: Int, val source: Int) {
    companion object {
        fun fit(room: Int, label: Int, reading: Int, source: Int): BudgetColumns? {
            val minName = label + 9
            val minSource = source + 6
            val minReading = reading + 6
            if (minName + minReading + minSource > room) return null
            val end = maxOf(minSource, room / 4).coerceAtMost(room - minReading - minName)
            val start = maxOf(minName, room / 4).coerceAtMost(room - minReading - end)
            return BudgetColumns(start, room - start - end, end)
        }
    }
}

/** A page presentation, not another route. Cursor indices and action IDs stay owned by the workspace. */
internal enum class MillenniumWorkView(val comfortable: Int, val compact: Int, val feature: Int = 0) {
    BATCH_TIMELINE(30, 26, 45), INPUT_MATRIX(32, 26), OUTPUT_LEDGER(32, 26),
    RECIPE_DIRECTORY(36, 29),
    COMPUTE_BUDGET(26, 23, 49), POWER_REGISTER(27, 25, 49), SOURCE_LINKS(36, 32),
    CANDIDATE_HATCHES(52, 42), ITEM_TRAY(40, 34), FLUID_RACK(44, 37), STOCK_CHECK(35, 28),
    STRUCTURE_ANCHOR(30, 24, 61), SHELL_TREE(31, 25), LIVE_FACE(54, 35), LOCATION_CHECK(33, 27),
    DESIGN_FACE(46, 28),
    EVIDENCE_STACK(35, 30), DIAGNOSIS_CHECK(34, 28),
    MACHINE_COMMANDS(36, 29), TERMINAL_PREFERENCES(32, 26);

    val face: Boolean get() = this == LIVE_FACE || this == DESIGN_FACE

    /** Optional figures shrink away before consuming the last usable reading/selection. */
    fun featureHeight(room: Int, minimumRow: Int): Int {
        if (feature == 0 || room < minimumRow + 30) return 0
        return minOf(feature, room - minimumRow - 4)
    }

    fun columns(width: Int, measuredValue: Int, anchoredHatches: Boolean): Int = when {
        face -> 3
        this == ITEM_TRAY -> (width / maxOf(58, measuredValue + 10)).coerceIn(1, 8)
        this == CANDIDATE_HATCHES && anchoredHatches && width >= 320 -> 2
        else -> 1
    }

    fun rowHeight(remaining: Int, compactViewport: Boolean, dense: Boolean, required: Int = 1): Int {
        val nominal = if (compactViewport || dense) compact else comfortable
        // View the whole front face together. Scrolling part of it can change the spatial meaning.
        if (face) return minOf(nominal, remaining / 3).coerceAtLeast(1)
        return minOf(remaining, maxOf(nominal, required)).coerceAtLeast(1)
    }

    fun rowBox(area: WorkbenchArea, index: Int, columns: Int, height: Int): WorkbenchArea {
        val left = area.x + area.width * (index % columns) / columns
        val right = area.x + area.width * (index % columns + 1) / columns
        val top = area.y + index / columns * height
        return WorkbenchArea(left, top, right - left - 1, minOf(height, area.bottom - top).coerceAtLeast(0))
    }
}

private val workViews = MillenniumOpsPage.entries.associateWith { page -> when (page) {
    JOB -> listOf(MillenniumWorkView.BATCH_TIMELINE, MillenniumWorkView.INPUT_MATRIX,
        MillenniumWorkView.OUTPUT_LEDGER, MillenniumWorkView.RECIPE_DIRECTORY)
    RESOURCES -> listOf(MillenniumWorkView.COMPUTE_BUDGET, MillenniumWorkView.POWER_REGISTER,
        MillenniumWorkView.SOURCE_LINKS)
    IO -> listOf(MillenniumWorkView.CANDIDATE_HATCHES, MillenniumWorkView.ITEM_TRAY,
        MillenniumWorkView.FLUID_RACK, MillenniumWorkView.STOCK_CHECK)
    STRUCTURE -> listOf(MillenniumWorkView.STRUCTURE_ANCHOR, MillenniumWorkView.SHELL_TREE,
        MillenniumWorkView.LIVE_FACE, MillenniumWorkView.LOCATION_CHECK, MillenniumWorkView.DESIGN_FACE)
    DIAGNOSTICS -> listOf(MillenniumWorkView.EVIDENCE_STACK, MillenniumWorkView.DIAGNOSIS_CHECK)
    CONTROL -> listOf(MillenniumWorkView.MACHINE_COMMANDS, MillenniumWorkView.TERMINAL_PREFERENCES)
    OVERVIEW, OBSERVATION -> emptyList()
} }

internal fun millenniumWorkView(page: MillenniumOpsPage, tab: Int): MillenniumWorkView? =
    workViews.getValue(page).getOrNull(tab)
