// Author: dishanhai
package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring

/** A loading surface can change direction while its current frame is visible. */
class LoadingSurfaceTransition(initial: Float) : AutoCloseable {
    private val track = InterruptibleAnimation(Spring.PANEL, initial)

    fun target(now: Long, opacity: Float, duration: Long) {
        if (duration == 0L) track.snapTo(opacity)
        else track.blendTo(opacity, now, 0, duration, InterruptibleAnimation.BlendCurve.SMOOTHSTEP)
    }

    fun value(now: Long): Float = track.sample(now).coerceIn(0f, 1f)

    override fun close() = track.close()
}
