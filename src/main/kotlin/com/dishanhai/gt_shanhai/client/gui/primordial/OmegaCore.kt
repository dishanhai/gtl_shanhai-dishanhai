package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipePass
import com.dishanhai.gt_shanhai.client.gui.recipe.RecipeSceneMotion
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import com.dishanhai.uge.GuideId
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.exp

/** Only animation time and angular velocity belong to the view. The machine owns the target. */
internal class OmegaCore {
    private val playback = DynamicSvg.Playback()
    private val shaderMotion = RecipeSceneMotion()
    private var previous = -1L
    private var speed = 0.0
    private var energy = 0.0
    private val binding = mutableMapOf<String, Any>()

    fun draw(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, now: Long, reduced: Boolean,
             reading: OmegaMonitor.Reading) {
        val target = when (reading.state) {
            "running", "loaded" -> .45 + .9 * (reading.running.toDouble() / reading.capacity.coerceAtLeast(1)).coerceIn(0.0, 1.0)
            "idle" -> .055
            else -> 0.0
        }
        val dt = if (previous < 0 || now - previous > 250) 0L else (now - previous).coerceAtLeast(0)
        speed = if (previous < 0 || reduced) target else speed + (target - speed) * (1 - exp(-dt / 260.0))
        val charge = when (reading.state) {
            "running", "loaded" -> 1.0
            "idle" -> .44
            "waiting" -> .26
            "low_power", "low_resources", "blocked" -> .16
            else -> .06
        }
        energy = if (previous < 0 || reduced) charge else energy + (charge - energy) * (1 - exp(-dt / 210.0))
        if (target == 0.0 && speed < .002) speed = 0.0
        previous = now
        playback.setRate(speed)
        val time = playback.sample(reduced)
        val vector = GuideResources.vector(CORE)
        binding["charge"] = energy
        binding["lock"] = (1 - speed * 14).coerceIn(0.0, 1.0)
        val drawn = vector?.draw(g, time, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), x, y, x + w, y + h, binding) == true
        if (!drawn) {
            shaderMotion.sample(now, OmegaConsole.SCENE, reading.state, reduced, 0f, 0f, energy.toFloat(),
                timeScale = speed.toFloat())
            shaderMotion.advanceBootTo(1.0)
            EngineeringRecipePass.drawPrimordial(g, x, y, w, h - 9, shaderMotion, .5f, .5f)
        }

        val lit = when (reading.state) {
            "fault", "blocked" -> OmegaSkin.CRITICAL
            "low_power", "low_resources", "waiting" -> OmegaSkin.WARNING
            "running", "loaded" -> OmegaSkin.ENERGY
            else -> OmegaSkin.EDGE
        }
        val usable = w - 12
        val occupied = if (reading.capacity > 0) (reading.running.toDouble() / reading.capacity * usable).toInt() else 0
        g.fill(x + 6, y + h - 3, x + w - 6, y + h - 2, OmegaSkin.EDGE)
        if (occupied > 0) g.fill(x + 6, y + h - 3, x + 6 + occupied.coerceAtMost(usable), y + h - 2, lit)
        for (index in OmegaProtocol.entries.indices) {
            val protocol = OmegaProtocol.entries[index]
            val light = when {
                reading.blocked.any { it.substringAfter(':') == protocol.path } -> OmegaSkin.CRITICAL
                reading.active.any { it.substringAfter(':') == protocol.path } -> OmegaSkin.ENERGY
                protocol.path in reading.protocols -> OmegaSkin.WARNING
                else -> OmegaSkin.EDGE
            }
            val node = x + w / 2 - 12 + index * 6
            g.fill(node, y + h - 8, node + 3, y + h - 6, light)
        }
    }

    companion object {
        private val CORE = GuideId("gt_shanhai", "guide/shared/blueprints/omega_core.svg")
    }
}
