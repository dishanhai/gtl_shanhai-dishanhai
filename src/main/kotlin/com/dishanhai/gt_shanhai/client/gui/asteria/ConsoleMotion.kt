package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import kotlin.math.abs
import kotlin.math.roundToInt

/** The orbit moves only the observer. Machine ticks and the preview timeline own the rings. */
internal class ConsoleCamera {
    data class Pose(val yaw: Float, val pitch: Float, val zoom: Float)

    private val aim = InterruptibleAnimation(Spring.PANEL, 1f)
    private var clock = 0L
    private var orbitMillis = 0L
    private var from = Pose(7f, 19f, .86f)
    var shown = from
        private set
    private var goal = from
    private var held: Pose? = null
    private var moved = false
    var spin = true
    var angle = -1
        private set
    init { focus(0) }

    private fun to(pose: Pose, duration: Long) {
        from = shown
        val arc = Math.IEEEremainder((pose.yaw - shown.yaw).toDouble(), 360.0).toFloat()
        goal = Pose(shown.yaw + arc, pose.pitch.coerceIn(-89f,89f), pose.zoom.coerceIn(.6f,2f))
        aim.snapTo(0f)
        aim.blendTo(1f, clock, 0, duration, SMOOTHSTEP)
    }

    fun focus(index: Int, observation: Boolean = false) {
        angle = -1
        to(when (index) {
            1 -> Pose(18f,42f,1f)
            2 -> Pose(-92f,42f,1f)
            4 -> Pose(21f,14f,1f)
            else -> if (observation) Pose(-65f,17f,1.06f) else Pose(18f,25f,1f)
        }, 360L)
    }

    fun preset(index: Int) {
        spin = false
        angle = index
        to(when (index) {
            0 -> Pose(0f,0f,1f)
            1 -> Pose(-90f,0f,1f)
            else -> Pose(0f,89f,1f)
        }, 380L)
    }

    fun turn(yaw: Float, pitch: Float) {
        spin = false
        angle = -1
        to(goal.copy(yaw = goal.yaw + yaw, pitch = goal.pitch + pitch), 125L)
    }

    fun zoom(delta: Float) = to(goal.copy(zoom = goal.zoom + delta), 145L)
    fun resetZoom() = to(goal.copy(zoom = 1f), 180L)

    fun grab() {
        held = shown
        moved = false
    }

    fun drag(dx: Double, dy: Double) {
        val base = held ?: return
        if (!moved && dx*dx + dy*dy < 4.0) return
        moved = true
        shown = base.copy(yaw = base.yaw - (dx * .42).toFloat(),
            pitch = (base.pitch + (dy * .36).toFloat()).coerceIn(-89f,89f))
    }

    /** A cancelled drag also restores an interrupted transition at the exact press sample. */
    fun release(cancel: Boolean): Boolean {
        val base = held ?: return false
        held = null
        if (cancel) shown = base
        else if (moved) {
            goal = shown
            aim.snapTo(1f)
            spin = false
            angle = -1
        }
        return !moved && !cancel
    }

    fun advance(ms: Long, reduced: Boolean, active: Boolean) {
        if (held != null) return
        if (reduced) {
            aim.snapTo(1f)
            shown = goal
            orbitMillis = 0
        } else if (active) {
            clock += ms
            if (aim.running()) {
                val t = aim.sample(clock)
                fun mix(a: Float, b: Float) = a + (b - a) * t
                shown = if (!aim.running()) goal else Pose(mix(from.yaw,goal.yaw), mix(from.pitch,goal.pitch),
                    mix(from.zoom,goal.zoom))
            } else if (spin) {
                angle = -1
                // Limit idle redraws of the full voxel mesh. Manual gestures still sample every frame.
                orbitMillis += ms
                if (orbitMillis >= 33) {
                    shown = shown.copy(yaw = (shown.yaw + .004f * orbitMillis) % 360f)
                    goal = shown
                    orbitMillis = 0
                }
            }
        }
    }
}

/** A new destination takes over the motion already on screen without jumping across the gutter. */
internal class ConsolePageMotion {
    private val route = MillenniumMotion.Cue<Page>(190L)
    private var page: Page? = null
    private var from = 0
    private var offset = 0

    fun frame(target: Page, nowMs: Long, reduced: Boolean): Int {
        val previous = page
        if (target != previous) {
            from = when {
                previous == null -> 0
                offset != 0 -> offset
                target.ordinal < previous.ordinal -> -6
                else -> 6
            }
            page = target
        }
        offset = (from * (1f - route.frame(target, nowMs, reduced))).roundToInt()
        return offset
    }
}

/** Only highlight a change between two known samples. Never interpolate the reading itself. */
internal class ReadingChange<T : Any> {
    private val cue = MillenniumMotion.Cue<T>(450L)
    private var known = false

    fun frame(value: T?, nowMs: Long, reduced: Boolean): Float {
        if (value == null) {
            known = false
            cue.reset()
            return 0f
        }
        val strength = 1f - cue.frame(value, nowMs, reduced || !known)
        known = true
        return strength
    }
}

/** Per-menu UUK tracks. Only the drawing rectangles travel, never the control identity. */
internal class ConsoleMotion {
    val nav = MillenniumMotion(210L)
    val part = MillenniumMotion(195L)
    val touch = MillenniumMotion.Touch()
    val drawer = MillenniumMotion.Panel(230L, 185L)
    val milestone = MillenniumMotion(180L)
    val filter = MillenniumMotion(165L)
    val phase = ReadingChange<String>()
    val delivered = ReadingChange<Long>()
    val notice = MillenniumMotion.Cue<Long>(175L)
    private val route = ConsolePageMotion()
    private val sheet = MillenniumMotion.Cue<String>(190L)
    private var last: Page? = null
    var now = 0L
        private set
    val millis get() = now / 1_000_000L
    var lift = 0
        private set
    var dialogReveal = 0f
        private set
    val dialogLift get() = (10 * (1f - dialogReveal)).roundToInt()

    fun frame(ms: Long, page: Page, dialog: String?, side: Boolean, reduced: Boolean) {
        now += ms * 1_000_000
        touch.beginConfigured(now, reduced)
        drawer.frame(side, reduced, now)
        if (page != last) {
            milestone.reset()
            filter.reset()
            delivered.frame(null, millis, reduced)
            last = page
        }
        lift = route.frame(page, millis, reduced)
        if (dialog == null) {
            sheet.reset()
            dialogReveal = 0f
        } else dialogReveal = sheet.frame(dialog, millis, reduced)
    }
}

internal class ModelClicks {
    private var last = -1000L
    private var x = 0.0
    private var y = 0.0

    fun reset() { last = -1000L }

    fun doubleClick(now: Long, px: Double, py: Double): Boolean {
        if (now - last in 0L..310L && abs(x-px) <= 5 && abs(y-py) <= 5) {
            reset()
            return true
        }
        last = now
        x = px
        y = py
        return false
    }
}
