// Author: dishanhai
package com.dishanhai.gt_shanhai.client.astral

import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.client.renderer.preview.ObservatorySky
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.GuiGraphics

/** A screen-owned sky surface. Layout, input and foreground painting stay with the screen. */
internal class AstralBackdrop : AutoCloseable {
    private val surface = StellarSceneGlass()
    private var scene: AstralScene? = null
    private var quality: ArchiveQuality? = null
    private var quiet = 0f
    private var animated = false
    private var lastFrame = 0L
    private var seconds = 0f

    fun draw(g: GuiGraphics, width: Int, height: Int, next: AstralScene, now: Long,
             reduced: Boolean, quiet: Float = 0f) {
        if (width <= 0 || height <= 0) return
        val preferences = UiPreferences.configured()
        if (preferences.highContrast() || !ArchiveEffect.SHADER.enabled()) {
            if (scene != null) close()
            ObservatorySky.drawAstral(g, 0, 0, width, height, next, -1, 0f, 0f, 0f, quiet)
            return
        }
        val detail = ArchiveQuality.current().let { if (it == ArchiveQuality.AUTO) ArchiveQuality.HIGH else it }
        val moving = detail != ArchiveQuality.LOW && !reduced && !preferences.reducedMotion() &&
            !ShanhaiLoadingPreferences.reduceMotion() && ArchiveEffect.ENVIRONMENT.enabled()
        val changed = scene != next || quality != detail || moving != animated || this.quiet != quiet
        if (scene != next) seconds = 0f
        if (moving && lastFrame != 0L) seconds += (now - lastFrame).coerceIn(0, 80) / 1000f
        lastFrame = now
        scene = next
        quality = detail
        animated = moving
        this.quiet = quiet
        val budget = when (detail) {
            ArchiveQuality.LOW -> 230_400
            ArchiveQuality.MEDIUM -> 409_600
            ArchiveQuality.MAX -> 921_600
            else -> 614_400
        }
        surface.drawScene(g, width, height, budget, 0, 100, false, 0, 0, now,
            if (moving) 8 else -1, changed) {
            ObservatorySky.drawAstral(g, 0, 0, width, height, next, detail.ordinal, seconds, 0f, 0f, quiet)
        }
    }

    override fun close() {
        surface.close()
        scene = null
        lastFrame = 0L
    }
}
