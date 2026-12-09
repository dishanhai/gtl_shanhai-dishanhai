package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.client.Minecraft

/** The workbench's live layout and native Toast exclusion for packet-driven screens without an inventory. */
internal object StellarWorkbenchFoundation {
    fun notice(width: Int, client: Minecraft): WorkbenchArea? {
        val footprint = StellarNativeNotice.size(client.toasts)
        val occupied = (footprint ushr 8).coerceAtMost(width)
        return if (occupied == 0) null else WorkbenchArea(width - occupied, 0, occupied, footprint and 255)
    }

    fun layout(width: Int, height: Int, details: Boolean, focus: Boolean, native: WorkbenchArea?): StellarWorkbenchLayout {
        val geometry = StellarWorkbenchLayout.measure(width, height, false, details, 0, focus,
            navigationHeight = 217, dockWidth = if (focus) 414 else 520)
        return native?.let(geometry::excluding) ?: geometry
    }
}
