package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchQuality

internal class StellarResearchRenderBudget {
    // The first seven values carry the Rust controller's state. The remaining four hold its current limits.
    private val state = DoubleArray(11)
    private var lastStart = 0L
    private var cpuMs = 0.0
    private var previousPreset: ResearchQuality? = null
    private var frameMs = 0.0

    val quality get() = state[3].toInt()
    val skyWidth get() = state[7].toInt()
    val skyHeight get() = state[8].toInt()
    val motes get() = state[9].toInt()
    val softNodes get() = state[10].toInt()
    val startupLight get() = quality == 0 || frameMs > 45.0

    fun update(preset: ResearchQuality, start: Long, settled: Boolean, gpuMs: Double, fps: Int, width: Int,
               height: Int, background: Boolean) {
        if (previousPreset != preset) {
            reset()
            previousPreset = preset
        }
        val elapsed = if (lastStart == 0L || !settled) 0.0 else (start - lastStart) / 1_000_000.0
        if (elapsed > 0.0) frameMs += (elapsed.coerceAtMost(100.0) - frameMs) * .25
        StarLifterRust.researchBudget(state, preset.ordinal, elapsed, cpuMs, gpuMs, fps, width, height, background)
        lastStart = if (settled) start else 0L
    }

    fun submitted(start: Long, end: Long) {
        cpuMs = (end - start) / 1_000_000.0
    }

    fun reset() {
        state.fill(0.0)
        cpuMs = 0.0
        lastStart = 0L
        frameMs = 0.0
    }
}
