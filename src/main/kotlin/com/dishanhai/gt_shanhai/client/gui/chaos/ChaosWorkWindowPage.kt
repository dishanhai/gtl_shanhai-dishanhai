package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.network.chat.Component

/** P05 and P06 use one authority: the validated machine work window, never a client-derived delta. */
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

    /** Spend shares only; extracted energy and before/after values are not balanced here.
     * Never include a stale or partial ledger in the graph. */
    fun currentSpend(): List<Int>? {
        val fields=listOf("confinementSpent","fieldSpent","workSpent")
        return fields.map { window.quantity(it) ?: return null }
    }
}
