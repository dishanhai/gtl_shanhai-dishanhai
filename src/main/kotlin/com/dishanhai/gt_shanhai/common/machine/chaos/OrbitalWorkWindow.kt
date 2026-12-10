package com.dishanhai.gt_shanhai.common.machine.chaos

import net.minecraft.nbt.CompoundTag

/** Last authoritative operation sample. Not a reward, an EU meter, a save record or a client clock. */
internal open class OrbitalWorkWindow(private val tick: Long, private val status: String) {
    open fun encode() = CompoundTag().apply {
        putInt("v", 1)
        putLong("tick", tick)
        putInt("periodTicks", OrbitalComputation.WINDOW_TICKS)
        putString("status", status)
    }

    class Settled(
        tick: Long,
        private val capacityBranches: Int,
        private val supplyBranches: Int,
        private val requestedBranches: Int,
        private val processedBranches: Int,
        private val completedSamples: Int,
        private val sourceCeiling: Int,
        private val extracted: Int,
        private val confinementSpent: Int,
        private val fieldSpent: Int,
        private val bufferBefore: Int,
        private val bufferAfter: Int,
        private val backlogBefore: Int,
        private val backlogAfter: Int,
        private val cursorBefore: Int,
        private val cursorAfter: Int,
    ) : OrbitalWorkWindow(tick, "settled") {
        override fun encode() = super.encode().apply {
            putInt("capacityBranches", capacityBranches)
            putInt("supplyBranches", supplyBranches)
            putInt("requestedBranches", requestedBranches)
            putInt("processedBranches", processedBranches)
            putInt("completedSamples", completedSamples)
            putInt("sourceCeilingInternal", sourceCeiling)
            putInt("drawInternal", extracted)
            putInt("confinementSpent", confinementSpent)
            putInt("fieldSpent", fieldSpent)
            putInt("workSpent", processedBranches) // One internal unit debited per committed branch.
            putInt("bufferBefore", bufferBefore)
            putInt("bufferAfter", bufferAfter)
            putInt("backlogBefore", backlogBefore)
            putInt("backlogAfter", backlogAfter)
            putInt("cursorBefore", cursorBefore)
            putInt("cursorAfter", cursorAfter)
        }
    }
}
