package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology.Part
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

internal fun chaosText(key: String, vararg args: Any): MutableComponent =
    Component.translatable("gui.gt_shanhai.chaos_terminal.$key", *args)
internal fun phaseText(state: String): MutableComponent = Component.translatable("gt_shanhai.chaos.orbital.state.$state")

/** Manual requests share the regular poll clock. The server ignores refreshes within ten ticks. */
internal class ChaosRefresh {
    private var last: Long? = null
    var queued = false
        private set

    fun queue() { queued = true }
    fun due(now: Long, cadence: Int): Boolean {
        // Keep one tick of slack over the server's 10-tick limit. Advancing the poll
        // never acknowledges a request or changes the timestamp of the last sample.
        val interval = if (queued) 11 else cadence
        last?.let { if (now - it < interval * 50L) return false }
        last = now
        queued = false
        return true
    }
}

/** Use the actual snapshot's age and flags; a transport heartbeat is not a machine measurement. */
internal class ChaosWorkbenchReadings(private val live: TerminalTelemetry, private val now: Long) {
    val window by lazy(LazyThreadSafetyMode.NONE) { ChaosWindowReadings.from(live, now) }
    val pageData by lazy(LazyThreadSafetyMode.NONE) { ChaosWorkWindowPage(ChaosDataEvidence(live, now, this)) }
    val condition = live.operatorEvidence(now)
    val current = live.valid(now)
    val controllerCurrent = live.controllerCurrent(now)
    val fault = live.number("faultPos")?.takeIf { condition == "fault" }?.let(BlockPos::of)
    val canInspect = condition in NEEDS_INSPECTION
    val phase: Component = when {
        condition == "link" -> chaosText(if (live.connected) "link.stale" else "link.disconnected")
        condition == "stale" -> chaosText("sampleStale")
        condition == "fault" -> phaseText("fault")
        condition == "structure" -> chaosText("unformed")
        condition == "unknown" -> chaosText("initializing")
        else -> phaseText(live.state())
    }

    val explanation: Component get() = explain(false)
    val compactExplanation: Component get() = explain(true)

    /** A fresh report of a stopped or protected machine is not a missing sample. */
    fun diagnosticHint(): Component = chaosText(when {
        !live.connected || live.gap -> "reopen"
        else -> when (condition) {
            "structure" -> "formHelp"
            "none" -> "shell.noBlocker"
            "disabled" -> "shell.checkStart"
            "supply" -> "shell.checkPower"
            "partial" -> "shell.checkDispatch"
            "stopping", "calibrating" -> "shell.waitPhase"
            "offline" -> "shell.checkChunks"
            "protect", "fault" -> "shell.checkDetails"
            else -> "workbench.refreshHint"
        }
    })

    private fun explain(compact: Boolean): Component {
        if (condition != "none") return when(condition) {
            "supply" -> chaosText(when {
                OrbitalTerminalTopology.isRift(live.data) -> "r63.condition.supply.field"
                OrbitalTerminalTopology.isLegacy(live.data) -> "r63.condition.supply"
                else -> "r63.condition.supply.unidentified"
            })
            "fault" -> faultDescription() ?: chaosText("r63.condition.fault")
            "structure" -> chaosText("workbench.structureReason")
            "stale" -> chaosText("workbench.staleReason")
            else -> chaosText("r63.condition.$condition")
        }
        return when {
            live.state() !in STEADY -> chaosText("workbench.starting")
            !live.data.contains("computing") -> chaosText("workbench.awaiting")
            live.data.getBoolean("computing") -> live.number("branchesProcessed")?.takeIf { it > 0 }?.let {
                chaosText(if (compact) "workbench.be.advanced" else "workbench.advanced",it)
            } ?: chaosText("workbench.advancing")
            live.number("pending") == 0L -> chaosText("workbench.idle")
            else -> chaosText("workbench.notAdvancing")
        }
    }

    fun value(key: String, unit: String = ""): Component {
        val n = live.number(key) ?: return chaosText("workbench.unreported")
        val display = when (unit) {
            "power" -> chaosText("workbench.powerUnit", n.toString())
            "sample" -> chaosText("workbench.sampleUnit", n.toString())
            else -> Component.literal("$n$unit")
        }
        return if (current) display else chaosText("lastValue",display)
    }

    fun flags(key: String): Component = if (!live.data.contains(key)) chaosText("workbench.unreported") else {
        val v = chaosText(if (live.data.getBoolean(key)) "yes" else "no")
        val flagCurrent = if (key == "formed" || key == "enabled") controllerCurrent else current
        if (flagCurrent) v else chaosText("lastValue", v)
    }

    fun count(key: String): Component = if (live.number(key) == null) chaosText("workbench.unreported")
        else Component.literal(live.count(key)).let { if (current) it else chaosText("lastValue", it) }

    fun latest(key: String, unit: String = ""): Component =
        if (current) value(key, unit) else Component.literal("—")

    fun formationText(): Component = chaosText(when {
        live.number("formed")==null -> "structure.unreported"
        !controllerCurrent -> "structure.notCurrent"
        live.data.getBoolean("formed") -> "structure.formed"
        else -> "structure.unformed"
    })

    private fun partEvidence(part: Part, origin: BlockPos?) = ChaosStructureEvidence.state(
        part,live,current,controllerCurrent,origin!=null && fault==OrbitalOrientation.read(live.data).world(origin,part.offset()))

    fun status(part: Part, origin: BlockPos? = null): Component = chaosText(partEvidence(part,origin).detail)

    fun compactStatus(part: Part, origin: BlockPos? = null): Component = chaosText(partEvidence(part,origin).compact)

    fun faultDescription(): Component? {
        if (condition != "fault") return null
        val serialized = live.data.getString("fault")
        if (serialized.isEmpty()) return null
        return runCatching { Component.Serializer.fromJson(serialized) }.getOrNull()
    }

    companion object {
        private val NEEDS_INSPECTION = setOf("link","stale","fault","structure","offline","protect","partial","supply")
        private val STEADY = setOf("stable", "high", "limit")
    }
}
