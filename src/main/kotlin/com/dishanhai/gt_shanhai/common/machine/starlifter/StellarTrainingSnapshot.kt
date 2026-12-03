package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.core.BlockPos
import java.util.UUID

/** One read of the simulation and the controls used for display, teaching and replay validation. */
internal data class StellarTrainingSnapshot(
    val instance: UUID,
    val revision: Long,
    val task: StellarTrainingGoal?,
    val completed: Set<String>,
    val phase: StellarTrainingEngine.Phase,
    val target: BlockPos?,
    val selected: BlockPos?,
    val selectionSize: Int,
    val current: StellarTrainingStructure.Part?,
    val expected: StellarTrainingStructure.Part?,
    val tool: StellarTrainingStructure.Part,
    val diagnosticsClear: Boolean,
    val scanRevision: Long?,
    val replayCue: String?
) {
    val selectedTarget get() = target != null && target == selected && selectionSize == 1
    val matches get() = target != null && current == expected
    val verified get() = diagnosticsClear && revision == scanRevision

    fun placementIssue(upgrade: Boolean): String? = when {
        !selectedTarget || expected == null -> "placement_target"
        tool.symbol != expected.symbol -> "placement_type"
        tool.tier != expected.tier + if (upgrade) 1 else 0 -> "placement_tier"
        current == tool -> "placement_same"
        upgrade && current != expected -> "placement_verify_first"
        else -> null
    }
}
