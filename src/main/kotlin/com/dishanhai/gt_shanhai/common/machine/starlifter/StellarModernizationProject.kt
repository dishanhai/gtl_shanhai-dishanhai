package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.nbt.CompoundTag
import java.util.UUID

internal data class StellarModernizationProject @JvmOverloads constructor(
    val targetStage: Int,
    val tier: Int,
    val coverage: Int,
    val role: StellarStructureTiers.Role?,
    val steps: Long,
    val state: State,
    val useAe: Boolean = false,
    val id: UUID = UUID.randomUUID()
) {
    enum class State { ACTIVE, PAUSED, COMPLETE, EXPIRED }

    init {
        require(targetStage in 0..14 && tier in 1..4 && coverage in 0..100 && steps >= 0)
    }

    fun matches(stage: StellarEvolutionRules.Stage) = tier == stage.tier() && coverage == stage.coverage()

    fun matches(stages: List<StellarEvolutionRules.Stage>) = stages.getOrNull(targetStage)?.let(::matches) == true

    fun includes(candidate: StellarStructureTiers.Role) = role == null || role == candidate

    fun isComplete(structure: StellarStructureTiers, stage: StellarEvolutionRules.Stage) =
        role?.let { structure.missing(it, stage) == 0 } ?: structure.certifies(stage)

    fun advance(count: Int) = copy(steps = steps + count)

    fun withState(next: State) = copy(state = next)

    fun save() = CompoundTag().also {
        it.putInt("Version", 1)
        it.putUUID("Id", id)
        it.putInt("Stage", targetStage)
        it.putInt("Tier", tier)
        it.putInt("Coverage", coverage)
        role?.let { role -> it.putString("Role", role.name) }
        it.putLong("Steps", steps)
        it.putString("State", state.name)
        if (useAe) it.putBoolean("UseAe", true)
    }

    fun saveForLedger() = save().apply {
        if (state == State.EXPIRED) {
            // A downgraded server can still read the project without resuming work.
            putString("State", State.PAUSED.name)
            putBoolean("Expired", true)
        }
    }

    companion object {
        @JvmStatic
        fun load(tag: CompoundTag): StellarModernizationProject {
            require(tag.getInt("Version") == 1) { "Unknown stellar modernization project version" }
            val role = tag.getString("Role").takeIf(String::isNotEmpty)?.let(StellarStructureTiers.Role::valueOf)
            return StellarModernizationProject(tag.getInt("Stage"), tag.getInt("Tier"), tag.getInt("Coverage"),
                role, tag.getLong("Steps"), if (tag.getBoolean("Expired")) State.EXPIRED else State.valueOf(tag.getString("State")),
                tag.getBoolean("UseAe"),
                if (tag.hasUUID("Id")) tag.getUUID("Id") else UUID.randomUUID())
        }
    }
}
