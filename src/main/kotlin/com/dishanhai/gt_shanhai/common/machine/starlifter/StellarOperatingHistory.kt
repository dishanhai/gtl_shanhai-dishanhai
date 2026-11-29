package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import java.util.WeakHashMap

/** Recent transitions observed by this client while a controller is loaded. */
internal class StellarOperatingHistory {
    data class Entry(val worldTick: Long, val text: Component)

    private val entries = ArrayDeque<Entry>(24)
    private var structure: String? = null
    private var operation: String? = null
    private var link: String? = null
    private var stage = -1
    private var batches = -1L
    var revision = 0L
        private set

    fun observe(tick: Long, status: CompoundTag, diagnostics: CompoundTag, network: CompoundTag,
                evolution: CompoundTag, progress: CompoundTag) {
        val currentStructure = when {
            status.getBoolean("formed") -> "formed"
            diagnostics.getBoolean("unloaded") -> "unloaded"
            else -> "unformed"
        }
        val currentOperation = if (status.getBoolean("work")) status.getString("state") else "stopped"
        val currentLink = network.getString("state")
        val currentStage = StellarEngineering.readStage(evolution, "stage")
        val currentBatches = maxOf(progress.getLong("completed"), evolution.getLong("batch"))
        if (currentStructure != structure) {
            record(tick, "structure", Component.translatable(EngineeringCatalog.TEXT + "probe.structure.$currentStructure"))
        }
        if (currentOperation != operation && currentOperation.isNotEmpty()) {
            record(tick, "operation", Component.translatable(StarLifterTerminal.TEXT + "state.$currentOperation"))
        }
        if (currentLink != link && currentLink.isNotEmpty()) {
            record(tick, "link", Component.translatable(StarLifterTerminal.TEXT + "link.$currentLink"))
        }
        if (stage != currentStage && currentStage >= 0) {
            record(tick, "milestone", if (currentStage == 14) "Ω" else "T$currentStage")
        }
        if (batches >= 0 && currentBatches > batches) record(tick, "settled", currentBatches)
        structure = currentStructure
        operation = currentOperation
        link = currentLink
        stage = currentStage
        batches = currentBatches
    }

    private fun record(tick: Long, event: String, payload: Any) {
        if (entries.size == 24) entries.removeLast()
        entries.addFirst(Entry(tick, Component.translatable(EngineeringCatalog.TEXT + "archive.event.$event", payload)))
        revision++
    }

    fun newestFirst(): List<Entry> = entries.toList()

    companion object {
        private val histories = WeakHashMap<StarLifterControllerMachine, StellarOperatingHistory>()

        @JvmStatic
        fun of(machine: StarLifterControllerMachine): StellarOperatingHistory =
            histories.getOrPut(machine) { StellarOperatingHistory() }
    }
}
