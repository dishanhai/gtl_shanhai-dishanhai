// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos

import net.minecraft.nbt.CompoundTag

/** Independent clocks for the actual DYSON, CAUSAL, COMPUTATION and EXPANSION receipts. */
class OrbitalDrives private constructor(private val stages: Array<OrbitalKinematics>) {
    fun at(stage: Int) = stages[stage - 4]

    fun drive(tick: Long, stage: Int, energized: Boolean, load: Int, fault: Boolean) {
        for (i in stages.indices) {
            stages[i] = stages[i].drive(tick, energized && stage >= i + 4, load, fault, INERTIA[i])
        }
    }

    fun save() = CompoundTag().apply { for (i in stages.indices) put((i + 4).toString(), stages[i].save()) }

    companion object {
        private val INERTIA = doubleArrayOf(1.0, .82, .68, 1.36)
        @JvmStatic fun legacy(epoch: Long, active: Boolean, stage: Int, load: Int) =
            OrbitalDrives(Array(4) { i -> OrbitalKinematics.legacy(epoch, active && stage >= i + 4, load) })

        @JvmStatic fun read(tag: CompoundTag) =
            OrbitalDrives(Array(4) { i -> OrbitalKinematics.read(tag.getCompound((i + 4).toString())) })
    }
}
