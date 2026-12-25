package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation

/** Prefer the relevant standard job. A duplicated ID must never arm a catalogue action. */
internal fun Snapshot.millenniumStudyRecipe(node: String): ResourceLocation? {
    if (!detailed() || unloaded() || !formed()) return null
    val synthesis = when (node) {
        "s1", "s2", "s3", "s4", "s5", "s6", "c3" -> true
        "g1", "g2", "g3", "g4", "g5", "g6", "c2" -> false
        else -> return null
    }
    val name = when {
        node == "g3" -> "millennium_generation/oxygen"
        node == "g5" || node == "g6" -> "millennium_generation/chaos"
        !synthesis -> "millennium_generation/helium"
        node == "s3" -> "millennium_synthesis/tritium"
        else -> "millennium_synthesis/deuterium"
    }
    val recipe = recipes().singleOrNull { it.id().namespace == "gt_shanhai" && it.id().path == name } ?: return null
    return recipe.id().takeIf { recipe.mode() == (if (synthesis) 1 else 0) }
}

/** Read the paid batch directly. A catalogue entry or a modded input with "plasma" in its path is not a debit. */
internal fun Job.millenniumPaidFuel(): Flow? {
    if (progress() < 0 || id().namespace != "gt_shanhai") return null
    val generation = MillenniumFuel.find(id())
    val kind = if (generation?.rod() == true) "item" else "fluid"
    val fuel = generation?.ingredient() ?: when (id().path) {
        "millennium_generation/compute_helium", "millennium_synthesis/deuterium",
        "millennium_synthesis/research_hatch" -> "gtceu:helium_plasma"
        "millennium_generation/compute_oxygen", "millennium_synthesis/tritium" -> "gtceu:oxygen_plasma"
        else -> return null
    }
    return inputs().singleOrNull {
        it.kind() == kind && it.id().toString() == fuel && it.amount() > 0
    }
}

/** Never draw missing, duplicate or out-of-plane hatches as an installed front. */
internal fun millenniumLiveFront(center: BlockPos, face: Direction, positions: List<BlockPos>): List<Int>? {
    if (positions.size != 8 || !face.axis.isHorizontal) return null
    return millenniumPorts.indices.map { i ->
        if (i == 4) -1 else positions.indexOf(millenniumSocket(center, face, i)).takeIf { it >= 0 } ?: return null
    }
}

/** Headers never scroll away. A fold releases space for the remaining details. */
internal class MillenniumWorkHome(area: WorkbenchArea, folded: BooleanArray) {
    val gap = when {
        area.height >= 300 -> if (area.width >= 184) 6 else 5
        area.height >= 200 -> 4
        else -> 2
    }
    // Tall windows have room for the model. Do not stretch a two-line reading
    // just to fill its column. These limits stay fixed throughout a fold.
    private val titleLimit = (10 + area.width / 16).coerceIn(16, 21)
    val head = (area.height / 14).coerceIn(14, titleLimit).coerceAtMost(((area.height - gap * 2) / 3).coerceAtLeast(0))
    private val stellarLimit = (area.width * 72 / 100).coerceIn(94, 144)
    private val readingLimit = (area.width * 2 / 5).coerceIn(50, 82)
    val padding = (area.width / 26).coerceIn(4, 8)
    val icon = (head - 4).coerceIn(0, 12)
    private val buttonHeight = if (area.height < 160) 14 else minOf(head + 2, 22)
    private val room = (area.height - head * 3 - gap * 2).coerceIn(0, 304)
    // Make room for the live order bar only in the short, full-width KPI layout.
    private val weights = (if (area.height in 160..199) intArrayOf(8, 5, 6) else intArrayOf(9, 5, 5)).apply {
        for (i in indices) if (folded[i]) this[i] = 0
    }
    val groups = buildList {
        var start = area.y
        var weight = 0
        val total = weights.sum().coerceAtLeast(1)
        for (i in weights.indices) {
            val end = room * (weight + weights[i]) / total - room * weight / total
            val height = head + minOf(end, if (i == 0) stellarLimit else readingLimit)
            add(WorkbenchArea(area.x, start, area.width, height))
            weight += weights[i]
            start += height + gap
        }
    }

    /** Lay out against the settled card, then translate the result with its moving header. */
    fun body(index: Int): WorkbenchArea {
        val group = groups[index]
        val height = group.height - head
        val inset = minOf(padding, height / 10)
        return WorkbenchArea(group.x + padding, group.y + head, group.width - 2 * padding, height - inset)
    }

    fun button(body: WorkbenchArea): WorkbenchArea {
        val height = minOf(buttonHeight, body.height)
        return body.copy(y = body.bottom - height, height = height)
    }

    fun hasDetail(index: Int, lineHeight: Int = 10) = body(index).height >= buttonHeight + lineHeight

    companion object {
        fun kpis(box: WorkbenchArea) = List(3) { i ->
            val start = box.width * i / 3
            box.copy(x = box.x + start, width = box.width * (i + 1) / 3 - start)
        }
    }
}
