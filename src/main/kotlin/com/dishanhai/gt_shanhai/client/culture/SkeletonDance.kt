// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Three performers sample the same score. Only deliberately synchronized cues ignore the offset. */
internal object SkeletonDance {
    enum class Action { RISE, HIPS, KNEES, LEGS, SLIDE, STARE, FORGOT, CATCH_UP, SOLO, FALL, RECOVER, REST }

    data class Pose(
        val action: Action, val slide: Float = 0f, val sink: Float = 0f, val hips: Float = 0f,
        val chest: Float = 0f, val spine: Float = 0f, val head: Float = 0f, val hat: Float = 0f,
        val leftLift: Float = 0f, val rightLift: Float = 0f, val arms: Float = 0f,
        val fall: Float = 0f, val facing: Float = 0f,
    )

    fun pose(beat: Float, dancer: Int, idleMs: Long, stare: Boolean, reduced: Boolean): Pose {
        if (beat < 0) return Pose(Action.RISE)
        if (stare) return Pose(Action.STARE)
        if (idleMs >= 34_000) {
            val rest = smooth((idleMs - 34_000) / 650f)
            return Pose(Action.REST, sink = 8.5f * rest, chest = -.15f * rest, head = .18f * rest, arms = -.61f * rest)
        }
        val bar = beat % 64
        if (bar in 52f..<58f) {
            val down = if (bar < 53.5f) smooth((bar - 52) / 1.5f) else 1 - smooth((bar - 55) / 3f)
            val direction = if (dancer > 0) -1 else 1
            return Pose(if (bar < 55) Action.FALL else Action.RECOVER, sink = (if (reduced) 3f else 13f) * down,
                fall = direction * down * if (reduced) .17f else 1.48f, arms = .58f * down)
        }
        if (bar in 24f..<26f) return Pose(Action.STARE)
        val drift = if (dancer == 0 || reduced) 0f else dancer * .095f
        if (dancer != 0 && bar in 26f..<28f) return Pose(Action.FORGOT, head = dancer * -.26f)
        val action = when {
            bar < 8 -> Action.HIPS
            bar < 16 -> Action.KNEES
            bar < 20 -> Action.LEGS
            bar < 24 -> Action.SLIDE
            bar < 32 && dancer != 0 -> Action.CATCH_UP
            bar in 36f..<48f && dancer == 0 -> Action.SOLO
            bar in 36f..<48f -> Action.STARE
            bar < 52 -> Action.HIPS
            else -> Action.LEGS
        }
        val catch = if (action == Action.CATCH_UP) (bar - 32f) * .30f else 0f
        val p = (beat + drift + catch) * TAU
        val sway = sin(p / 2)
        if (action == Action.STARE) return Pose(action, head = dancer * .11f)
        val strength = if (reduced) .28f else 1f
        val squat = if (action == Action.KNEES) 3.1f else 1.55f
        val step = when (action) { Action.SOLO -> 5.1f; Action.LEGS, Action.CATCH_UP -> 3.7f; else -> 0f }
        return Pose(action,
            slide = when (action) {
                Action.SLIDE -> sin((bar - 20) * PI.toFloat() / 2) * 8
                Action.SOLO -> sin((bar - 36) * PI.toFloat() / 3) * 4
                else -> 0f
            } * strength,
            sink = (.7f + (.5f + .5f * cos(p)) * squat + abs(sway) * .35f) * strength,
            hips = sway * .27f * strength, chest = -sway * .18f * strength, spine = sway * .12f * strength,
            head = sin(p) * .21f * strength, hat = sin(p + .65f) * .13f * strength,
            leftLift = sin(p / 2).coerceAtLeast(0f) * step * strength,
            rightLift = (-sin(p / 2)).coerceAtLeast(0f) * step * strength,
            arms = (if (action == Action.SOLO) .56f + .31f * sin(p) else .055f * sin(p)) * strength,
            facing = (if (action == Action.SOLO) sin(p / 4) * .78f else sway * .18f) * strength)
    }

    // The knee is the intersection of the thigh and shin lengths, bent towards the camera.
    fun knee(hip: org.joml.Vector3f, ankle: org.joml.Vector3f, upper: Float, lower: Float,
             result: org.joml.Vector3f, axis: org.joml.Vector3f, bend: org.joml.Vector3f) {
        axis.set(ankle).sub(hip)
        val distance = axis.length()
        axis.div(distance)
        val reach = distance.coerceIn(.4f, upper + lower - .001f)
        val along = (upper * upper - lower * lower + reach * reach) / (2 * reach)
        val height = sqrt((upper * upper - along * along).coerceAtLeast(0f))
        bend.set(0f, 0f, 1f).fma(-axis.z, axis).normalize()
        result.set(hip).fma(along, axis).fma(height, bend)
    }

    private fun smooth(value: Float): Float = value.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private const val TAU = (2 * PI).toFloat()
}
