package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command
import net.minecraft.nbt.CompoundTag

/** Routes the shared workbench to one state provider for its entire lifetime. */
internal class StellarResearchSource private constructor(
    private val live: StarLifterTerminalSync?, private val simulation: StellarTrainingSession?
) {
    constructor(sync: StarLifterTerminalSync) : this(sync, null)
    constructor(session: StellarTrainingSession) : this(null, session)

    fun group(key: String): CompoundTag = simulation?.group(key) ?: requireNotNull(live).group(key)

    fun observationTick(liveTick: Double) = simulation?.observationTick() ?: liveTick

    fun response(command: Command): StarLifterTerminalSync.Response? =
        if (simulation == null) live?.response(command) else simulation.response(command)

    fun submit(command: Command, priority: Boolean, id: String, amount: Int, position: Long): Boolean =
        simulation?.submit(command, priority, id, amount, position) ?: requireNotNull(live)
            .submit(command, priority, id, amount, position)

    fun pendingResearch(): String = live?.pendingResearch().orEmpty()
    fun consumeWorkspaceActivation(): Boolean = live?.consumeWorkspaceActivation() ?: false

    fun researchComparison(id: String, mode: Int, scenario: Int = 0, portfolio: List<String> = emptyList()) {
        if (simulation == null) live?.researchComparison(id, mode, scenario, portfolio)
        else simulation.inspectNode(id, mode != 0)
    }
}

