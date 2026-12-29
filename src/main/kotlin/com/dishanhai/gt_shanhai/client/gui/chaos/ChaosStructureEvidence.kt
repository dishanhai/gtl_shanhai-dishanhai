package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology.Part
import net.minecraft.core.BlockPos

/** The archive gives locations, not guarantees about individual blocks or inventories. */
internal object ChaosStructureEvidence {
    enum class State(val detail: String, val compact: String) {
        NO_SENSOR("unmeasured", "structure.unmeasured"),
        UNREPORTED("workbench.unreported", "structure.unreported"),
        NOT_CURRENT("structure.notCurrent", "structure.notCurrent"),
        NOT_RETAINED("notRetained", "structure.notRetained"),
        RETAINED("retained", "structure.retained"),
        RECORDED("workingSample", "structure.recorded"),
        CONTROLLER_FORMED("structure.formed", "structure.formed"),
        CONTROLLER_UNFORMED("structure.unformed", "structure.unformed"),
        EXACT_FAULT("structure.exactFault", "structure.exactFault"),
    }

    fun anchorAt(parts: List<Part>, origin: BlockPos, position: BlockPos?, orientation: OrbitalOrientation = OrbitalOrientation.NORTH): Part? =
        position?.let { orientation.local(origin,it) }?.let { offset -> parts.firstOrNull { it.offset()==offset } }

    fun state(part: Part, live: TerminalTelemetry, current: Boolean,
              controllerCurrent: Boolean, exactFault: Boolean): State {
        if (exactFault) return State.EXACT_FAULT
        if (part.id()=="controller") {
            if (live.number("formed")==null) return State.UNREPORTED
            if (!controllerCurrent) return State.NOT_CURRENT
            return if (live.data.getBoolean("formed")) State.CONTROLLER_FORMED else State.CONTROLLER_UNFORMED
        }
        val field = part.field() ?: return State.NO_SENSOR
        if (part.bit()<0) return State.NO_SENSOR
        val available = live.number(field) ?: return State.UNREPORTED
        if (!current) return State.NOT_CURRENT
        val bit = 1 shl part.bit()
        if (available.toInt() and bit==0) return State.NOT_RETAINED
        val active = OrbitalTerminalTopology.activeMask(part,live.data)
        // Cluster 31 occupies the sign bit. All 32 bits set is a valid full-load receipt.
        return if ((active>=0 || part.group()=="cluster") && active and bit!=0) State.RECORDED else State.RETAINED
    }
}
