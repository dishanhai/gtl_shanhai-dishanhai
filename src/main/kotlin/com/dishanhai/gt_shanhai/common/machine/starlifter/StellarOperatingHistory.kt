package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.util.WeakHashMap

/** Recent transitions observed by this client while a controller is loaded. */
internal class StellarOperatingHistory {
    enum class Kind(val key: String, val priority: Boolean = false) {
        STRUCTURE("structure", true), OPERATION("operation"), LINK("link"), MILESTONE("milestone", true),
        SETTLED("settled"), AUTHORIZATION("authorization", true), UNLOCK("unlock", true), FAULT("fault", true)
    }
    data class Entry(val sequence: Long, val worldTick: Long, val kind: Kind, val payload: Component) {
        val text: Component = Component.translatable(EngineeringCatalog.TEXT + "archive.event." + kind.key, payload)
    }

    private val entries = ArrayDeque<Entry>()
    private var structure: String? = null
    private var operation: String? = null
    private var link: String? = null
    private var stage = -1
    private var batches = -1L
    private var certifications: Set<EngineeringCatalog.Certification>? = null
    private var legacy: String? = null
    private var technologies: CompoundTag? = null
    var revision = 0L
        private set

    @JvmOverloads
    fun observe(tick: Long, status: CompoundTag, diagnostics: CompoundTag, network: CompoundTag,
                evolution: CompoundTag, progress: CompoundTag, research: CompoundTag? = null) {
        val currentStructure = when {
            status.getBoolean("formed") -> "formed"
            diagnostics.getBoolean("unloaded") -> "unloaded"
            else -> "unformed"
        }
        val currentOperation = if (status.getBoolean("work")) status.getString("state") else "stopped"
        val currentLink = network.getString("state")
        val currentStage = StellarEngineering.readStage(evolution, "stage")
        val currentBatches = maxOf(progress.getLong("completed"), evolution.getLong("batch"))
        val grants = StellarEngineering.certifications(status.getBoolean("formed"), currentBatches, currentStage,
            StellarEngineering.readStage(evolution, "operating"), currentLink, evolution.getBoolean("legacyOmega"))
        val currentLegacy = when {
            evolution.getBoolean("legacyOmega") -> "omega_legacy"
            evolution.getBoolean("legacy") -> "legacy"
            else -> ""
        }
        if (currentStructure != structure) {
            record(tick, Kind.STRUCTURE, Component.translatable(EngineeringCatalog.TEXT + "probe.structure.$currentStructure"))
        }
        if (currentOperation != operation && currentOperation.isNotEmpty()) {
            val kind = when (currentOperation) {
                "unformed", "suspend", "depleted" -> Kind.FAULT
                else -> Kind.OPERATION
            }
            record(tick, kind, Component.translatable(StarLifterTerminal.TEXT + "state.$currentOperation"))
        }
        if (currentLink != link && currentLink.isNotEmpty()) {
            record(tick, Kind.LINK, Component.translatable(StarLifterTerminal.TEXT + "link.$currentLink"))
        }
        if (stage != currentStage && currentStage >= 0) {
            record(tick, Kind.MILESTONE, Component.literal(if (currentStage == 14) "Ω" else "T$currentStage"))
        }
        if (batches >= 0 && currentBatches > batches) record(tick, Kind.SETTLED, Component.literal(currentBatches.toString()))
        certifications?.let { previous ->
            for (grant in grants) if (grant !in previous) {
                record(tick, Kind.AUTHORIZATION, StellarEngineering.certification(grant))
            }
        }
        if (legacy != null && legacy != currentLegacy && currentLegacy.isNotEmpty()) {
            record(tick, Kind.UNLOCK, Component.translatable(EngineeringCatalog.TEXT + "archive.$currentLegacy"))
        }
        if (research != null && research.contains("levels", Tag.TAG_COMPOUND.toInt())) {
            val levels = research.getCompound("levels")
            val previous = technologies
            if (previous != levels) {
                if (previous != null) for (id in levels.allKeys.sorted()) {
                    val level = levels.getInt(id)
                    if (level > previous.getInt(id)) {
                        val technology = Component.translatable(StarLifterTerminal.TEXT + "evolution.tech.$id")
                        record(tick, Kind.UNLOCK, Component.translatable(EngineeringCatalog.TEXT +
                            "workbench.technology_level", technology, level))
                    }
                }
                technologies = levels.copy()
            }
        }
        structure = currentStructure
        operation = currentOperation
        link = currentLink
        stage = currentStage
        batches = currentBatches
        certifications = grants
        legacy = currentLegacy
    }

    private fun record(tick: Long, event: Kind, payload: Component) {
        if (entries.size == 512) entries.removeLast()
        revision++
        entries.addFirst(Entry(revision, tick, event, payload))
    }

    fun newestFirst(): List<Entry> = entries.toList()

    fun latest(): Entry? = entries.firstOrNull()

    companion object {
        private val histories = WeakHashMap<StarLifterControllerMachine, StellarOperatingHistory>()

        @JvmStatic
        fun of(machine: StarLifterControllerMachine): StellarOperatingHistory =
            histories.getOrPut(machine) { StellarOperatingHistory() }
    }
}
