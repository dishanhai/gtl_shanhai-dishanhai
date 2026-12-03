package com.dishanhai.gt_shanhai.client.branding

import kotlin.math.roundToInt

internal data class BrandAnimation(val lock: Float, val exit: Float, val tracks: List<Track>) {
    data class Track(
        val layer: String, val start: Float, val end: Float, val reveal: String,
        val x: Float, val y: Float, val rotation: Float, val scale: Float
    ) {
        fun fraction(progress: Float) = ease((progress - start) / (end - start))
    }

    fun opacity(progress: Float, exiting: Boolean) =
        if (exiting) 1f - ease((progress - exit) / (1f - exit)) else 1f

    companion object {
        fun ease(value: Float): Float {
            val p = value.coerceIn(0f, 1f)
            return p * p * (3f - 2f * p)
        }
    }
}

/** Explicit playback belongs to an open screen or active tooltip. A change of direction keeps the playhead. */
class BrandPlayback(private val use: Use) {
    enum class Use(val millis: Int) { INSPECTION(300), TERMINAL(900), ENGINEERING(1650), STARTUP(2700), DAILY(260) }
    enum class Motion(val rate: Float) { FULL(1f), SHORT(1.5f), STATIC(0f) }

    private var anchor = 0L
    private var position = 0f
    private var target = 0f
    private var duration = 0

    fun play(now: Long, motion: Motion, end: Float = 1f) {
        position = progress(now)
        anchor = now
        target = end.coerceIn(0f, 1f)
        duration = if (motion == Motion.STATIC) 0
        else (use.millis * kotlin.math.abs(target - position) / motion.rate).roundToInt()
    }

    fun progress(now: Long): Float {
        if (duration == 0) return target
        val elapsed = now - anchor
        if (elapsed >= duration) {
            duration = 0
            return target
        }
        return position + (target - position) * (elapsed.coerceAtLeast(0).toFloat() / duration)
    }

    fun skip() {
        target = 1f
        duration = 0
    }
}
