package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** A cached scene belongs to its current content and observation viewport, not to the clock alone. */
internal class ChaosSceneRoute {
    private enum class Mode { SKY, ARCHIVE, OBSERVATION }
    private var mode: Mode? = null
    private var observationFrame: WorkbenchArea? = null

    fun changed(model: Boolean, observing: Boolean, frame: WorkbenchArea): Boolean {
        val next = if (model) Mode.ARCHIVE else if (observing) Mode.OBSERVATION else Mode.SKY
        val nextFrame = frame.takeIf { next == Mode.OBSERVATION }
        val refresh = next != mode || nextFrame != observationFrame
        mode = next
        observationFrame = nextFrame
        return refresh
    }
}
