package com.dishanhai.gt_shanhai.client.gui.chaos

/** Captured from the dispatched action, not the currently focused (possibly rebuilt) widget. */
internal data class ChaosArchiveInvocation(val actionId: String, val toolOffset: Int? = null) {
    data class Return(val focus: String, val offset: Int? = null)

    fun restore(direct: Boolean, overflow: Boolean): Return = when {
        direct -> Return(actionId)
        overflow -> Return("tool.$actionId",toolOffset ?: 0)
        else -> Return("tools")
    }
}
