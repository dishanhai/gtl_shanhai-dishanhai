package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumMotion
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaIntake
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Snapshot
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import kotlin.math.abs
import kotlin.math.roundToInt

/** The orbit moves only the observer. Machine ticks and the preview timeline own the rings. */
internal class ConsoleCamera {
    data class Pose(val yaw: Float, val pitch: Float, val zoom: Float)

    private val aim = InterruptibleAnimation(Spring.PANEL, 1f)
    private val lens = InterruptibleAnimation(Spring.PANEL, 1f)
    private var clock = 0L
    private var from = Pose(7f, 19f, .86f)
    var shown = from
        private set
    private var goal = from
    private var zoomFrom = from.zoom
    private var held: Pose? = null
    private var moved = false
    private var lastMove = 0L
    private var yawSpeed = 0f
    private var pitchSpeed = 0f
    private var coast = 0L
    var spin = true
    var angle = -1
        private set
    init { focus(0) }

    private fun to(pose: Pose, duration: Long) {
        coast = 0
        from = shown
        val arc = Math.IEEEremainder((pose.yaw - shown.yaw).toDouble(), 360.0).toFloat()
        goal = Pose(shown.yaw + arc, pose.pitch.coerceIn(-89f,89f), pose.zoom.coerceIn(.6f,2f))
        setZoom(goal.zoom, duration)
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

    // Wheel input must not restart a preset turn or stop the idle orbit.
    private fun setZoom(value: Float, duration: Long) {
        zoomFrom = shown.zoom
        goal = goal.copy(zoom = value.coerceIn(.6f, 2f))
        lens.snapTo(0f)
        lens.blendTo(1f, clock, 0, duration, SMOOTHSTEP)
    }
    fun zoom(delta: Float) = setZoom(goal.zoom + delta, 145L)
    fun resetZoom() = setZoom(1f, 180L)

    fun grab(now: Long = 0L) {
        coast = 0
        held = shown
        moved = false
        lastMove = now
        yawSpeed = 0f
        pitchSpeed = 0f
    }

    fun drag(dx: Double, dy: Double, now: Long = 0L) {
        val base = held ?: return
        if (!moved && dx*dx + dy*dy < 4.0) return
        moved = true
        val next = base.copy(yaw = base.yaw - (dx * .42).toFloat(),
            pitch = (base.pitch + (dy * .36).toFloat()).coerceIn(-89f,89f))
        if (next == shown) return
        val dt = now - lastMove
        if (dt > 0) {
            val weight = (dt / 30f).coerceAtMost(1f)
            fun velocity(speed: Float, delta: Float): Float {
                if (dt > 100) return 0f
                val sample = (delta / dt).coerceIn(-.15f,.15f)
                return speed + (sample - speed) * weight
            }
            yawSpeed = velocity(yawSpeed,next.yaw - shown.yaw)
            pitchSpeed = velocity(pitchSpeed,next.pitch - shown.pitch)
        }
        lastMove = now
        shown = next
    }

    /** A cancelled drag also restores an interrupted transition at the exact press sample. */
    fun release(cancel: Boolean, now: Long = 0L): Boolean {
        val base = held ?: return false
        held = null
        if (cancel) shown = base
        else if (moved) {
            goal = shown
            aim.snapTo(1f)
            lens.snapTo(1f)
            spin = false
            angle = -1
            val fade = (1f - (now - lastMove) / 75f).coerceIn(0f,1f)
            yawSpeed *= fade
            pitchSpeed *= fade
            coast = if (abs(yawSpeed)+abs(pitchSpeed) > .01f) COAST_MS else 0L
        }
        return !moved && !cancel
    }

    fun advance(ms: Long, reduced: Boolean, active: Boolean) {
        if (held != null) return
        if (reduced) {
            aim.snapTo(1f)
            lens.snapTo(1f)
            shown = goal
            coast = 0
        } else if (active) {
            clock += ms
            if (lens.running()) {
                val t = lens.sample(clock)
                shown = shown.copy(zoom = if (lens.running()) zoomFrom + (goal.zoom - zoomFrom) * t else goal.zoom)
            }
            if (aim.running()) {
                val t = aim.sample(clock)
                fun mix(a: Float, b: Float) = a + (b - a) * t
                shown = if (!aim.running()) goal.copy(zoom = shown.zoom)
                    else Pose(mix(from.yaw,goal.yaw), mix(from.pitch,goal.pitch), shown.zoom)
            } else if (coast > 0) {
                // Integrate a quadratic falloff exactly, so different frame rates land at the same pose.
                fun distance(remaining: Long): Float {
                    val x = remaining.toFloat() / COAST_MS
                    return x*x*x * COAST_MS / 3f
                }
                val left = (coast-ms).coerceAtLeast(0L)
                val step = distance(coast)-distance(left)
                coast = left
                shown = shown.copy(yaw = shown.yaw + yawSpeed*step,
                    pitch = (shown.pitch + pitchSpeed*step).coerceIn(-89f,89f))
                goal = goal.copy(yaw = shown.yaw, pitch = shown.pitch)
            } else if (spin && ms > 0) {
                angle = -1
                // The camera and working rings must sample the same presentation.
                shown = shown.copy(yaw = (shown.yaw + .004f * ms) % 360f)
                goal = goal.copy(yaw = shown.yaw)
            }
        }
    }

    companion object { private const val COAST_MS = 235L }
}

/** Only the model interpolates between four-tick telemetry packets. Never extrapolate a delivery. */
internal class ConsoleLiveModel {
    private var last: Snapshot? = null
    private var start = 0L
    private var span = 0L
    private var startTicks = 0.0
    private var startPhase = 0f
    private val intake = AsteriaIntake()
    private var interpolatePhase = false
    var oreIntake = 0f
        private set
    var ticks = 0.0
        private set
    var phase = 0f
        private set

    fun update(sample: Snapshot?, now: Long, reduced: Boolean) {
        val old = last
        val job = sample?.job()
        if (sample !== old) {
            val previous = old?.job()
            // Finish the previous sample up to this frame before retargeting. Starting at the
            // last painted pose would repeat a frame on every four-tick telemetry boundary.
            if (span > 0 && old != null) advance(old, now)
            span = if (sample != null && old != null &&
                sample.phase() == "working" && old.phase() == "working" &&
                sample.tick() - old.tick() in 1L..4L && sample.miningTicks() - old.miningTicks() in 1L..4L
            ) (sample.tick() - old.tick()) * 50 else 0L
            interpolatePhase = sample != null && old != null && job != null && previous != null &&
                job.id() == previous.id() && job.mode() == previous.mode() && job.duration() == previous.duration() &&
                job.progress() >= previous.progress() && sample.parallel().delivered() == old.parallel().delivered()
            if (sample == null || !sample.formed()) intake.clear()
            else intake.sample(job != null, sample.parallel().delivered().takeIf { it > 0 } ?: -1L,
                job?.duration() ?: 0, now / 50.0)
            start = now
            startTicks = ticks
            startPhase = phase
            last = sample
        }
        if (reduced) span = 0
        oreIntake = if (sample?.formed() == true) intake.amount(now / 50.0, reduced) else 0f
        advance(sample, now)
    }

    private fun advance(sample: Snapshot?, now: Long) {
        val job = sample?.job()
        val t = if (span == 0L) 1.0 else ((now - start).toDouble() / span).coerceIn(0.0,1.0)
        val endTicks = ((sample?.miningTicks() ?: 0L) % 57600L).toDouble()
        // The server may briefly have no recipe after delivery. Empty bay, not a freshly full asteroid.
        val endPhase = if (job == null) {
            if ((sample?.parallel()?.delivered() ?: 0) > 0) 1f else 0f
        } else (job.progress().toFloat() / job.duration().coerceAtLeast(1)).coerceIn(0f,1f)
        val distance = if (endTicks < startTicks) endTicks + 57600.0 - startTicks else endTicks - startTicks
        ticks = if (t == 1.0) endTicks else (startTicks + distance * t) % 57600.0
        phase = if (!interpolatePhase || t == 1.0) endPhase else startPhase + (endPhase - startPhase) * t.toFloat()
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
    val sheet = MillenniumMotion.Panel(205L,145L)
    val sky = MillenniumMotion(210L)
    val contrast = MillenniumMotion.Panel(165L,165L)
    val sample = ReadingChange<Int>()
    val catalog = MillenniumMotion.Cue<Int>(285L)
    val model = ConsoleLiveModel()
    private val release = MillenniumMotion.Cue<Long>(250L)
    private var releaseId: String? = null
    private var sequence = 0L
    private var strength = 0f
    private var last: Page? = null
    var now = 0L
        private set
    val millis get() = now / 1_000_000L
    var lift = 0
        private set
    val dialogReveal get() = sheet.value
    val dialogLift get() = (14 * (1f - dialogReveal)).roundToInt()

    /** A fast click may start and finish between two renders. Keep its mechanical response visible. */
    fun activate(id: String) {
        releaseId = id
        sequence++
    }

    fun impulse(id: String) = if (releaseId == id) strength else 0f

    fun frame(ms: Long, page: Page, dialog: String?, side: Boolean, reduced: Boolean) {
        now += ms * 1_000_000
        touch.beginConfigured(now, reduced)
        strength = 1f - release.frame(sequence, millis, !touch.animatePress)
        if (strength == 0f) releaseId = null
        drawer.frame(side, reduced, now)
        if (page != last) {
            milestone.reset()
            filter.reset()
            catalog.reset()
            delivered.frame(null, millis, reduced)
            last = page
        }
        lift = route.frame(page, millis, reduced)
        sheet.frame(dialog != null, reduced, now)
        if (dialog != "prefs") sky.reset()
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
