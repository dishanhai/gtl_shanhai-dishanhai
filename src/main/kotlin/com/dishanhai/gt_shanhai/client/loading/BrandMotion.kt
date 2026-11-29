package com.dishanhai.gt_shanhai.client.loading

import kotlin.math.exp
import kotlin.math.max

/** Render-thread playhead. The task owner drives readiness independently of presentation. */
class BrandMotion {
    enum class Intro(val durationMs: Long) { FULL(2400), SHORT(1400), QUICK(520), SKIP(0), MINIMAL(0) }
    enum class Quality { FULL, STANDARD, LOW, REDUCED }
    enum class Stage(val start: Float, val label: String) {
        UNINITIALIZED(0f, "void"), ORIGIN_IGNITION(.01f, "ignition"),
        REFERENCE_FIELD_CREATION(.17f, "reference"), DIMENSIONAL_CONVERGENCE(.43f, "convergence"),
        CIVILIZATION_MANIFESTATION(.79f, "manifestation"), STABLE_INITIALIZATION(1f, "stable"),
        GENESIS_COMPLETE(1f, "complete"), TRANSITION_TO_GAME(1f, "transition");
    }

    private var last = 0L
    private var duration = 0L
    private var cursor = 0.0
    private var speed = 1.0
    private var finishingAt = -1L
    private var finishingFrom = 0f
    private var visualMillis = 0L
    private var progressAt = 0L
    private var progress = -1f
    private var pointerAt = 0L
    private var pointerMovedAt = 0L
    private var previousX = .5f
    private var previousY = .5f
    var pointerX = .5f
        private set
    var pointerY = .5f
        private set
    var pointerStrength = 0f
        private set

    fun begin(now: Long, intro: Intro) {
        last = now
        duration = intro.durationMs
        cursor = 0.0
        speed = 1.0
        finishingAt = -1L
        visualMillis = 0
        progress = -1f
        progressAt = now
        pointerAt = now
        pointerMovedAt = now
        previousX = .5f
        previousY = .5f
        pointerX = .5f
        pointerY = .5f
        pointerStrength = 0f
    }

    fun speed(now: Long, multiplier: Double) {
        sample(now)
        speed = multiplier
    }

    fun skip() {
        cursor = duration.toDouble()
        if (finishingAt >= 0) finishingFrom = 1f
    }

    fun pause(paused: Boolean) { speed = if (paused) 0.0 else 1.0 }

    fun seconds(): Double = visualMillis / 1000.0

    fun construction(now: Long, complete: Boolean, still: Boolean): Float {
        if (still) return 1f
        val step = (now - last).coerceAtLeast(0)
        if (speed != 0.0) visualMillis += step
        val current = advance(now, step)
        if (!complete && finishingAt < 0) return current
        if (finishingAt < 0) {
            finishingFrom = current
            finishingAt = now
        }
        val t = ((now - finishingAt) / 200f).coerceIn(0f, 1f)
        val resolve = 1f - (1f - t) * (1f - t) * (1f - t)
        return finishingFrom + (1 - finishingFrom) * resolve
    }

    fun contraction(now: Long): Float = if (finishingAt < 0) 0f
        else ramp((now - finishingAt) / 320f, .08f, 1f)

    fun progress(now: Long, actual: Float, complete: Boolean, still: Boolean): Float {
        val step = (now - progressAt).coerceAtLeast(0)
        progressAt = max(progressAt, now)
        val target = when {
            complete -> 1f
            !actual.isFinite() || actual < 0 -> -1f
            else -> actual.coerceAtMost(.999f)
        }
        progress = when {
            still || target < 0 || progress < 0 || progress > target -> target
            complete && target - progress < .003f -> target
            else -> progress + (target - progress) * (1 - exp(-step / (if (complete) 64.0 else 115.0))).toFloat()
        }
        return progress
    }

    fun pointer(now: Long, x: Float, y: Float, active: Boolean) {
        val amount = (1 - exp(-(now - pointerAt).coerceAtLeast(0) / 100.0)).toFloat()
        pointerAt = max(pointerAt, now)
        if (active && (x != previousX || y != previousY)) pointerMovedAt = now
        previousX = x
        previousY = y
        val moving = active && now - pointerMovedAt < 140
        pointerStrength += ((if (moving) 1 else 0) - pointerStrength) * amount
        pointerX += ((if (active) x else .5f) - pointerX) * amount
        pointerY += ((if (active) y else .5f) - pointerY) * amount
    }

    fun sample(now: Long): Float = advance(now, (now - last).coerceAtLeast(0))

    private fun advance(now: Long, step: Long): Float {
        last = maxOf(last, now)
        if (duration == 0L) return 1f
        cursor = (cursor + step * speed).coerceIn(0.0, duration.toDouble())
        return (cursor / duration).toFloat()
    }

    companion object {
        @JvmStatic @JvmOverloads fun stage(value: Float, complete: Boolean = false, handoff: Boolean = false): Stage {
            if (handoff) return Stage.TRANSITION_TO_GAME
            if (complete) return Stage.GENESIS_COMPLETE
            for (i in Stage.STABLE_INITIALIZATION.ordinal downTo 1) if (value >= Stage.entries[i].start) return Stage.entries[i]
            return Stage.UNINITIALIZED
        }
        @JvmStatic fun ramp(value: Float, from: Float, to: Float): Float {
            val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
    }
}
