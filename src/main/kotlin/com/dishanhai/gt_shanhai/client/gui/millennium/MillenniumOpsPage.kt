package com.dishanhai.gt_shanhai.client.gui.millennium

import net.minecraft.network.chat.Component

/** Stable intent, not the translated caption, joins press to release across a fresh machine snapshot. */
internal class MillenniumDockAction(
    val id: String, val label: Component, val run: (() -> Unit)?, val reason: Component? = null,
    val description: Component? = null,
)

/** The display order is also the focus order. The native GT panel is not a ninth task domain. */
internal enum class MillenniumOpsPage(val key: String) {
    OVERVIEW("overview"), JOB("job"), RESOURCES("resources"), IO("io"),
    STRUCTURE("structure"), DIAGNOSTICS("diagnostics"), CONTROL("control"), OBSERVATION("observation");

    // The overview action can link directly to the current catalogue only after the machine returns
    // its detailed snapshot. An observation opened from a task only needs that task's return link.
    fun needsDetails(origin: Int?) = when (this) {
        OVERVIEW, JOB, IO, STRUCTURE, DIAGNOSTICS -> true
        OBSERVATION -> origin == null || origin == OVERVIEW.ordinal
        else -> false
    }
}
