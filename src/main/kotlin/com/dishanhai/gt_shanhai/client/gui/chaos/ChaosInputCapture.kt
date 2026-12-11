package com.dishanhai.gt_shanhai.client.gui.chaos

/** A mouse-up belongs only to the surface pressed in this screen/session and interaction generation. */
internal class ChaosInputCapture {
    private val held = mutableMapOf<Int,String>()
    var generation = 0L
        private set

    fun press(button: Int, surface: String?) {
        held.remove(button)
        if (surface != null) held[button] = surface
    }
    fun owns(button: Int, surface: String): Boolean = held[button] == surface
    fun release(button: Int, surface: String?): Boolean =
        held.remove(button)?.let { it == surface } ?: false
    fun invalidate() { generation++; held.clear() }
}

/** A missing or stale sample is not evidence of a recovered machine. */
internal class ChaosFaultEdge {
    private var fault=false
    fun observe(evidence: String, freshMachine: Boolean): Boolean {
        if(evidence=="fault") {
            if(fault)return false
            fault=true
            return true
        }
        if(freshMachine && evidence!="unknown" && evidence!="stale" && evidence!="link")fault=false
        return false
    }
}
