// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos

import net.minecraft.nbt.CompoundTag
import kotlin.math.abs

/** One immutable, server-authored motion segment, in world ticks. No client integration or wall clock. */
class OrbitalKinematics private constructor(
    val epoch: Long,
    private val phase: Double, private val initialSpeed: Double,
    private val innerPhase: Double, private val innerSpeed: Double,
    private val initialPanel: Double, private val initialGlow: Double, private val initialLatch: Double,
    private val targetSpeed: Double, private val targetPanel: Double,
    private val targetGlow: Double, private val demand: Double,
    private val delay: Double, private val duration: Double,
    private val trip: Boolean, private val engaged: Boolean
) {
    enum class State { PARKED, UNLOCKING, STARTING, ACCELERATING, SYNCHRONIZING, RUNNING, HIGH_LOAD, PROTECTION, BRAKING, LOCKED }

    data class Sample @JvmOverloads constructor(
        val phase: Double, val speed: Double, val innerPhase: Double, val innerSpeed: Double,
        val deployment: Double, val glow: Double, val load: Double, val state: State,
        val latchOpening: Double = 0.0
    )

    private fun progress(age: Double, lag: Double) = ((age - lag) / duration).coerceIn(0.0, 1.0)
    private fun smooth(u: Double) = u * u * (3 - 2 * u)
    // Integral of the smoothstep speed ramp, followed by constant-speed cruising.
    private fun travel(age: Double, lag: Double, u: Double, speed: Double): Double {
        val ramp = speed * u + (targetSpeed - speed) * u * u * u * (1 - .5 * u)
        return (speed * minOf(age, lag) + duration * ramp + targetSpeed * (age - lag - duration).coerceAtLeast(0.0)) / 1200
    }

    fun sample(tick: Double): Sample {
        val age = (tick - epoch).coerceAtLeast(0.0)
        val u = progress(age, delay)
        val innerDelay = if (delay > 0 && targetSpeed > 0) delay + 18 else delay
        val v = progress(age, innerDelay)
        val latch = if (targetSpeed > 0) {
            initialLatch + (1 - initialLatch) * smooth((age / LATCH_TICKS).coerceIn(0.0, 1.0))
        } else {
            initialLatch * (1 - smooth(((age - duration) / LATCH_TICKS).coerceIn(0.0, 1.0)))
        }
        val state = when {
            !engaged -> State.PARKED
            trip && age < 12 -> State.PROTECTION
            targetSpeed == 0.0 -> if (age < duration || latch > 0.0) State.BRAKING else State.LOCKED
            age < delay -> State.UNLOCKING
            delay > 0 && u < .15 -> State.STARTING
            delay > 0 && u < .65 -> State.ACCELERATING
            delay > 0 && v < 1 -> State.SYNCHRONIZING
            demand >= .75 -> State.HIGH_LOAD
            else -> State.RUNNING
        }
        return Sample(
            phase + travel(age, delay, u, initialSpeed),
            initialSpeed + (targetSpeed - initialSpeed) * smooth(u),
            innerPhase + travel(age, innerDelay, v, innerSpeed),
            innerSpeed + (targetSpeed - innerSpeed) * smooth(v),
            initialPanel + (targetPanel - initialPanel) * smooth(v),
            initialGlow + (targetGlow - initialGlow) * smooth(progress(age, innerDelay + if (delay > 0) 24 else 0)),
            demand, state, latch)
    }

    @JvmOverloads
    fun drive(tick: Long, energized: Boolean, load: Int, fault: Boolean, inertia: Double = 1.0): OrbitalKinematics {
        val requested = if (energized && !fault) load.coerceIn(0, 100) / 100.0 else 0.0
        val speed = if (energized && !fault) 1 + .35 * requested else 0.0
        if (speed == targetSpeed && (!fault || trip || !engaged)) return this
        if (speed == 0.0 && sample(tick.toDouble()).state == State.LOCKED) return this
        val at = sample(tick.toDouble())
        val unlocking = speed > 0 && targetSpeed == 0.0 && (at.speed < .001 || at.latchOpening < 1.0)
        val length = when {
            speed == 0.0 && fault -> 75.0
            speed == 0.0 -> 140.0
            unlocking -> 96.0
            else -> 30.0 + 60.0 * abs(speed - at.speed)
        }
        return OrbitalKinematics(tick, at.phase, at.speed, at.innerPhase, at.innerSpeed,
            at.deployment, at.glow, at.latchOpening, speed, if (speed == 0.0) 0.0 else .68 + .32 * requested,
            if (speed == 0.0) 0.0 else .58 + .42 * requested, requested, if (unlocking) 14.0 else 0.0,
            length * inertia, fault, engaged || speed > 0)
    }

    fun save() = CompoundTag().apply {
        putLong("epoch", epoch)
        putDouble("phase", phase)
        putDouble("speed", initialSpeed)
        putDouble("innerPhase", innerPhase)
        putDouble("innerSpeed", innerSpeed)
        putDouble("panel", initialPanel)
        putDouble("glow", initialGlow)
        putDouble("latch", initialLatch)
        putDouble("target", targetSpeed)
        putDouble("panelTarget", targetPanel)
        putDouble("glowTarget", targetGlow)
        putDouble("demand", demand)
        putDouble("delay", delay)
        putDouble("duration", duration)
        putBoolean("trip", trip)
        putBoolean("engaged", engaged)
    }

    companion object {
        private const val LATCH_TICKS = 12.0
        @JvmStatic fun parked() = OrbitalKinematics(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
            0.0, 0.0, 0.0, 0.0, 0.0, 1.0, false, false)

        /** Legacy operating sites enter at cruising speed and keep their authoritative clock. */
        @JvmStatic fun legacy(tick: Long, active: Boolean, load: Int): OrbitalKinematics {
            if (!active) return parked()
            val demand = load.coerceIn(0, 100) / 100.0
            val speed = 1 + .35 * demand
            val panel = .68 + .32 * demand
            val glow = .58 + .42 * demand
            return OrbitalKinematics(tick.coerceAtLeast(0), 0.0, speed, 0.0, speed, panel, glow, 1.0,
                speed, panel, glow, demand, 0.0, 1.0, false, true)
        }

        @JvmStatic fun read(tag: CompoundTag) = OrbitalKinematics(tag.getLong("epoch"),
            tag.getDouble("phase"), tag.getDouble("speed"), tag.getDouble("innerPhase"), tag.getDouble("innerSpeed"),
            tag.getDouble("panel"), tag.getDouble("glow"),
            if (tag.contains("latch")) tag.getDouble("latch").coerceIn(0.0, 1.0)
            else if (tag.getDouble("target") > 0 || tag.getDouble("panel") > 0) 1.0 else 0.0,
            tag.getDouble("target"), tag.getDouble("panelTarget"),
            tag.getDouble("glowTarget"), tag.getDouble("demand"), tag.getDouble("delay"),
            tag.getDouble("duration").coerceAtLeast(1.0), tag.getBoolean("trip"), tag.getBoolean("engaged"))
    }
}
