package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation
import net.minecraft.network.chat.Component

/** All pages read the same validated machine window and controller snapshot. */
internal class ChaosWorkWindowPage(val evidence: ChaosDataEvidence) {
    val window get() = evidence.window
    val stamp: Component get() = window.tick?.let { tick -> window.period()?.let { period ->
        chaosText("data.windowStamp",tick.toString(),period)
    } } ?: window.note()

    data class Metric(val label: String, val reading: ChaosDataReading<Int>) {
        fun rendered(): Component = reading.label { Component.literal(it.toString()) }
    }

    private fun metric(label: String, key: String) = Metric(label,window.evidence(key))
    fun energy(rift: Boolean) = listOf(metric("ops.draw","drawInternal"),metric("ops.confinement","confinementSpent"),
        metric(if(rift) "ops.fieldRift" else "ops.fieldRoute","fieldSpent"),metric("ops.branchWork","workSpent"))
    fun branches() = listOf(metric("ops.capacity","capacityBranches"),metric("ops.supply","supplyBranches"),
        metric("ops.request","requestedBranches"),metric("ops.advanced","processedBranches"))

    fun transition(first: String,last: String): Component {
        val a=window.evidence(first); val b=window.evidence(last)
        val from=a.value; val to=b.value
        if(from==null || to==null || a.validity!=b.validity || a.tick!=b.tick)
            return chaosText("workbench.unreported")
        return ChaosDataReading(from to to,a.validity,ChaosDataSource.WINDOW,a.tick).label {
            chaosText("ops.transition",it.first,it.second)
        }
    }

    fun energyBuffer() = evidence.number("bufferEnergy").label { chaosText("workbench.powerUnit",it.toString()) }
    fun capacity() = metric("ops.sourceCeiling","sourceCeilingInternal").rendered()
    fun settled() = metric("ops.settled","completedSamples").rendered()
    fun head() = evidence.head()
    fun setting() = evidence.flag("enabled").label { chaosText(if (it) "shell.enabled" else "shell.disabled") }
    fun settingLabel() = chaosText("field", chaosText("shell.setting"), setting())

    fun headLabel(head: ChaosDataEvidence.Head?): Component = when {
        head == null && evidence.number("pending").validity == ChaosDataValidity.STALE -> chaosText("structure.notCurrent")
        head == null -> chaosText("workbench.unreported")
        !head.waiting -> chaosText("data.queueEmpty")
        head.cursor == null -> chaosText("data.cursorUnreported")
        else -> chaosText("data.cursorRatio", head.cursor, OrbitalComputation.BRANCHES)
    }

    /** Missing or expired windows keep their own explanation, never a fabricated zero. */
    fun overview(): List<Pair<String, Component>> = buildList {
        if (window.state == ChaosWindowReadings.State.SETTLED) {
            add("ops.advanced" to window.reading("processedBranches"))
            add("ops.settled" to window.reading("completedSamples"))
        } else add("ops.sampling" to chaosText("ops.short." + window.state.key))
        add("workbench.be.pending" to evidence.number("pending").label { Component.literal(it.toString()) })
    }

    /** Spend shares only; extracted energy and before/after values are not balanced here.
     * Never include a stale or partial ledger in the graph. */
    fun currentSpend(): List<Int>? {
        val fields=listOf("confinementSpent","fieldSpent","workSpent")
        return fields.map { window.quantity(it) ?: return null }
    }
}
