// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass
import com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass.Layer
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import net.minecraft.client.gui.GuiGraphics
import org.joml.Vector3f
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin

/** One render session owns the five sampled surfaces and the instanced cabin mesh. */
internal class ReposeBackdrop : AutoCloseable {
    private enum class Quality(val stars: Int, val cloud: Int, val bodies: Int, val cabin: Int, val bodyHz: Int) {
        LOW(120_000, 65_000, 170_000, 310_000, 12),
        MEDIUM(260_000, 135_000, 390_000, 680_000, 24),
        HIGH(490_000, 230_000, 660_000, 1_290_000, 30),
        MAX(860_000, 360_000, 1_150_000, 2_074_000, 45)
    }

    private val pass = PublicObservatoryPass(true)
    private val blend = Spring(Spring.FLUID_PANEL, 1f)
    private val start = FloatArray(28)
    private val values = FloatArray(28)
    private val moon = FloatArray(4)
    private val mix = FloatArray(15)
    private val tint = FloatArray(3)
    private val optics = floatArrayOf(.37f, .4f, .45f, .85f)
    private var target: ReposeEnvironments.Frame? = null
    private var lastFrame = 0L
    private var clock = 0f
    private var frameMs = 16f
    private var auto = Quality.MEDIUM
    private var lastTier = 0L
    private var painted = false
    private var dirty = true
    private var lastCamera: ReposeCamera.Pose? = null
    private var lastQuiet = Float.NaN
    private var lastHighlight = 0
    private var lastPour = 0f

    fun pause() {
        lastFrame = 0L
    }

    fun draw(g: GuiGraphics, width: Int, height: Int, frame: ReposeEnvironments.Frame?, camera: ReposeCamera.Pose?,
             quiet: Float, aperture: Float, highlighted: Int, pour: Float, still: Boolean, now: Long): Boolean {
        if (frame == null || camera == null || !PublicObservatoryPass.available()) {
            g.fillGradient(0, 0, width, height, 0xff141412.toInt(), 0xff292018.toInt())
            return false
        }
        val delta = if (lastFrame == 0L) 0L else (now - lastFrame).coerceIn(0L, 100L)
        lastFrame = now
        val quality = quality(delta, now)
        if (!still) clock += delta * .00065f
        if (frame !== target) {
            if (target == null) frame.values.copyInto(values)
            values.copyInto(start)
            blend.snap(if (target == null || still) 1f else 0f)
            target = frame
            dirty = true
        }
        val moving = !blend.settled()
        val amount = reposeSpring(blend, 1f, now, still)
        if (moving || dirty) for (i in values.indices) values[i] = start[i] + (frame.values[i] - start[i]) * amount
        values.copyInto(mix, 0, 10, 25)
        values.copyInto(tint, 0, 7, 10)
        optics[1] = values[3]
        optics[3] = values[2]
        val aspect = width / height.toFloat()
        val key = Vector3f(values[4] * 1.24f - .012f, (.5f - values[5]) * .79f - .058f, 1f)
        val screenBody = camera.projectDirection(key, aspect)
        val cx = ((screenBody?.x ?: 2f) - .5f) * aspect
        val cy = screenBody?.y ?: 2f
        val radius = min(values[6] * .40f / camera.lens, aspect * .26f)
        val phase = .82f + clock * .070f
        val orbitalSin = sin(phase)
        moon[0] = -2.37f * cos(phase)
        moon[1] = -.711f * orbitalSin
        moon[2] = -2.26f * orbitalSin
        moon[3] = min(.028f / radius, .14f)
        optics[2] = .40f * (mix[0] + mix[5])
        val light = values[0] * (1f - quiet * .22f)
        val oldCamera = lastCamera
        val movement = oldCamera == null || camera.eye != oldCamera.eye || camera.yaw != oldCamera.yaw ||
            camera.pitch != oldCamera.pitch || camera.lens != oldCamera.lens
        val lighting = moving || dirty || quiet != lastQuiet || highlighted != lastHighlight || pour != lastPour
        StarLifterProfile.begin("Repose.Scene", true).use {
            pass.begin(g, width, height, quality.ordinal, cx, cy, radius, moon, mix, tint, optics,
                0f, 0f, 0f, 0f, 0f, values[2], values[1], camera.yaw * 1.35f, -camera.pitch, aperture, 0f)
            try {
                pass.reposeView(camera.eye, camera.yaw, camera.pitch, camera.lens, key,
                    light, quiet, values[25], values[26], values[27], highlighted, pour)
                pass.capture(Layer.DEEP_SPACE, 4096, 0, now, false, 0f, 0f, 0f, 0f, 0f)
                pass.capture(Layer.STARS, quality.stars, 0, now, false, 0f, 0f, 0f, 0f, 0f)
                pass.capture(Layer.NEBULA, quality.cloud, if (still) 0 else 4, now, moving || dirty,
                    clock, 0f, 0f, 0f, 0f)
                pass.capture(Layer.BODIES, quality.bodies, if (still) 0 else quality.bodyHz, now,
                    movement || moving || dirty, clock, 0f, 0f, 0f, 0f)
                pass.capture(Layer.CABIN, quality.cabin, if (still) 0 else if (quality == Quality.LOW) 6 else 9,
                    now, movement || lighting, clock, 0f, 0f, 0f, 0f)
                pass.present()
            } finally {
                pass.end()
            }
        }
        if (!painted) StarLifterProfile.mark("Repose.FirstScene")
        dirty = false
        painted = true
        lastCamera = camera
        lastQuiet = quiet
        lastHighlight = highlighted
        lastPour = pour
        return true
    }

    private fun quality(delta: Long, now: Long): Quality {
        val configured = ArchiveQuality.current()
        if (configured != ArchiveQuality.AUTO) return Quality.entries[configured.ordinal]
        if (delta > 0) {
            frameMs += (delta - frameMs) * .045f
            if (now - lastTier >= 3_000L) {
                val next = when {
                    frameMs > 26f -> (auto.ordinal - 1).coerceAtLeast(0)
                    frameMs < 14f -> (auto.ordinal + 1).coerceAtMost(Quality.HIGH.ordinal)
                    else -> auto.ordinal
                }
                if (next != auto.ordinal) {
                    auto = Quality.entries[next]
                    lastTier = now
                }
            }
        }
        return auto
    }

    override fun close() = pass.close()
}

internal fun reposeSpring(spring: Spring, target: Float, now: Long = D.now(), still: Boolean): Float {
    if (still) spring.snap(target)
    else {
        if (spring.destination() != target) spring.setTarget(target, now)
        spring.update(now)
    }
    return spring.value()
}
