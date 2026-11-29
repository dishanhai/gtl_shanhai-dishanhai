package com.dishanhai.gt_shanhai.client.gui.recipe

import com.dishanhai.sh_better_ui.client.gui.scaled.UiLayeredMotion
import kotlin.math.abs
import kotlin.math.exp

/** Presentation time advances only while visible. Every retarget starts from the current blend. */
class RecipeSceneMotion @JvmOverloads constructor(private val bootSeconds: Double = 1.05) {
    private var previous = Long.MIN_VALUE
    private var boot = 0.0
    private var recipeAge = 1.0
    private var selection: Any? = null
    private var selectedTheme = -1
    private var load = 0f
    var phase = 0.0
        private set
    var pointerX = 0f
        private set
    var pointerY = 0f
        private set
    val weights = FloatArray(4)
    val sceneIds = IntArray(weights.size) { -1 }
    private var selectedChannel = 0

    @JvmOverloads
    fun sample(
        now: Long, theme: Int, recipe: Any?, reduced: Boolean, x: Float, y: Float, targetLoad: Float,
        continuing: Boolean = false, timeScale: Float = 1f,
    ) {
        val gap = if (previous == Long.MIN_VALUE) Long.MAX_VALUE else (now - previous).coerceAtLeast(0)
        val entering = gap >= 1600 && !continuing
        val dt = if (entering || gap > 160) 0.0 else gap / 1000.0
        previous = now
        if (entering) {
            boot = 0.0
            sceneIds.fill(-1)
            weights.fill(0f)
        }
        if (entering || selectedTheme != theme || selection != recipe) recipeAge = 0.0
        if (entering || selectedTheme != theme) {
            selectedChannel = sceneIds.indexOf(theme)
            if (selectedChannel < 0) {
                selectedChannel = weights.indices.minBy { weights[it] }
                sceneIds[selectedChannel] = theme
                weights[selectedChannel] = 0f
            }
        }
        selectedTheme = theme
        selection = recipe
        if (reduced) {
            boot = 1.0
            recipeAge = 1.0
        } else {
            boot = (boot + dt / bootSeconds).coerceAtMost(1.0)
            recipeAge = (recipeAge + dt / .38).coerceAtMost(1.0)
            phase = (phase + dt * timeScale / 64.0) % 1.0
        }
        val blend = if (entering || reduced) 1f else (1 - exp(-dt / .105)).toFloat()
        for (i in weights.indices) weights[i] = approach(weights[i], if (i == selectedChannel) 1f else 0f, blend)
        load = approach(load, targetLoad, blend)
        pointerX = approach(pointerX, if (reduced) 0f else x, blend)
        pointerY = approach(pointerY, if (reduced) 0f else y, blend)
    }

    fun sky() = layer(0.0, .42)
    fun identity() = layer(.14, .55)
    fun coordinates() = layer(.22, .69)
    fun structure() = layer(.31, .91)
    fun slots() = layer(.37, .94)
    fun data() = layer(.54, 1.0)
    fun pulse() = (1 - UiLayeredMotion.window(recipeAge, 0.0, 1.0)).toFloat()
    fun load() = load
    fun bootProgress() = boot.toFloat()
    fun advanceBootTo(progress: Double) { boot = maxOf(boot, progress.coerceAtMost(1.0)) }

    private fun layer(start: Double, end: Double) = UiLayeredMotion.window(boot, start, end).toFloat()

    private fun approach(current: Float, target: Float, blend: Float): Float {
        val value = current + (target - current) * blend
        return if (abs(value - target) < .001f) target else value
    }
}
