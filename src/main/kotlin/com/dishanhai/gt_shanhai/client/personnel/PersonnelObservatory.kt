// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.client.renderer.preview.ObservatorySky
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.sin

internal class PersonnelObservatory : AutoCloseable {
    enum class View(val slogan: String, val archive: Float = 0f, val ceremony: Float = 0f, val open: Float = 0f) {
        OBSERVATION("public", open = 1f), ONBOARDING("onboarding", ceremony = .42f),
        PHILOSOPHY("onboarding", archive = .44f, ceremony = .55f, open = .4f),
        PROFILE("profile", ceremony = .35f), CREDENTIAL("onboarding", ceremony = 1f),
        INITIALIZATION("services", archive = .32f), ACCEPTANCE("onboarding", ceremony = 1f, open = .76f),
        TRAINING("training"), ENGINEERING("engineering", archive = .32f), SERVICES("services"),
        REPORTS("reports", archive = .77f), RECALL("reports", archive = 1f, open = .55f),
        HONORS("honors", archive = .29f, ceremony = .85f), CHRONICLE("chronicle", archive = .94f),
        NOTES("notes", archive = .66f)
    }

    val glass = StellarSceneGlass()
    private var last = 0L
    private var seconds = 0f
    private var pointerX = 0f
    private var pointerY = 0f
    private var archive = 0f
    private var ceremony = 0f
    private var open = 0f
    private var view: View? = null
    private var previousSlogan: View? = null
    private var sloganChanged = 0L
    private var lastQuality: ArchiveQuality? = null
    private var animated = false
    private var contrast = false

    fun draw(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int, next: View, reduced: Boolean, terminal: Boolean = false) {
        if (w < 1 || h < 1) return
        val now = D.now()
        val preferences = UiPreferences.configured()
        val config = CultureDisplayConfig.get()
        val quality = ArchiveQuality.current().let { if (it == ArchiveQuality.AUTO) ArchiveQuality.HIGH else it }
        val motion = config.personnelBackgroundPercent() / 100f
        val running = !reduced && quality != ArchiveQuality.LOW && motion > 0f &&
            ShanhaiUiClientConfig.ArchiveEffect.SHADER.enabled()
        val refresh = view != next || quality != lastQuality || running != animated || contrast != preferences.highContrast()
        if (next != view) {
            previousSlogan = view
            sloganChanged = now
            view = next
        }
        lastQuality = quality
        animated = running
        contrast = preferences.highContrast()
        val delta = (now - last).coerceIn(0, 66)
        val blend = if (last == 0L || !running) 1f else (1 - kotlin.math.exp(-delta / 177.0)).toFloat()
        last = now
        val hover = running && config.observatoryParallax() && mx in 0 until w && my in 0 until h
        val px = if (hover) (mx / w.toFloat() - .5f) * .039f * motion else 0f
        val py = if (hover) (my / h.toFloat() - .5f) * .035f * motion else 0f
        pointerX += (px - pointerX) * blend
        pointerY += (py - pointerY) * blend
        archive += (next.archive - archive) * blend
        ceremony += (next.ceremony - ceremony) * blend
        open += (next.open - open) * blend
        if (running) seconds += delta / 1000f * motion
        val budget = when (quality) {
            ArchiveQuality.LOW -> 400_000
            ArchiveQuality.MEDIUM -> 720_000
            ArchiveQuality.MAX -> 2_073_600
            else -> 1_296_000
        }
        val blur = if (quality != ArchiveQuality.LOW && preferences.useBackdropBlur()) config.personnelBlurPercent() else 0
        val sky = when (next) {
            View.ONBOARDING, View.PROFILE, View.CREDENTIAL, View.ACCEPTANCE -> AstralScene.ORIGIN
            View.PHILOSOPHY -> AstralScene.UNION
            View.HONORS, View.REPORTS, View.RECALL, View.CHRONICLE -> AstralScene.MEMORIAL
            View.ENGINEERING -> AstralScene.HARVESTER
            else -> AstralScene.OBSERVATORY
        }
        glass.appearance(mx / w.toFloat(), my / h.toFloat(), hover, contrast, now)
        glass.drawScene(g, w, h, budget, blur, 100, quality >= ArchiveQuality.HIGH,
            0, 0, now, if (running) quality.rate else -1, refresh) {
            if (!ObservatorySky.draw(g, w, h, seconds, pointerX, pointerY, archive, ceremony, open, quality.ordinal, terminal, sky)) {
                g.fillGradient(0, 0, w, h, AstralPalette.DEEP_SPACE, AstralPalette.SPACE_ALLOY)
                val deck = h * 9 / 10
                g.fillGradient(0, deck, w, h, 0xff263848.toInt(), 0xff0a1420.toInt())
                g.fill(0, deck, w, deck + 1, 0xff826c4e.toInt())
            }
            val light = if (running) (.65 + .07 * sin(seconds * .5)).toFloat() else .65f
            val mark = (h * .049f).coerceIn(12f, 28f)
            val left = (w - mark) / 2
            val top = maxOf(1f, h * .013f - pointerY * h * .25f)
            if (!terminal) {
                D.box(g, (left - mark * .45f).toInt(), top.toInt(), (mark * 1.9f).toInt(), (mark * .78f).toInt(),
                    0xff0c1723.toInt(), 0x746e6657, 3f)
                BrandClient.drawMark(g, BrandRegistry.GROUP, left + mark * .10f, top - mark * .015f,
                    mark * .80f, 1f, light + open * .14f, BrandClient.Tone.MONO_LIGHT, false)
            }
        }
    }

    fun slogan(g: GuiGraphics, font: Font, x: Int, y: Int, width: Int, reduced: Boolean) {
        if (!CultureDisplayConfig.get().care()) return
        val current = view ?: return
        val previous = previousSlogan
        val progress = if (reduced || previous == null || previous.slogan == current.slogan) 1f
            else ((D.now() - sloganChanged) / 520f).coerceIn(0f, 1f)
        val displayed = if (progress < .5f && previous != null) previous else current
        val opacity = if (progress < .5f) 1f - progress * 2 else progress * 2 - 1
        // Minecraft's font renderer treats alpha values below four as unspecified.
        if (opacity > .035f) D.label(g, font, text("slogan." + displayed.slogan), x, y, width,
            D.alpha(if (contrast) D.TEXT else D.BODY, opacity))
    }

    fun control(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, selected: Boolean,
                focused: Boolean, hover: Float, pressed: Boolean, enabled: Boolean, primary: Boolean) {
        val shape = StellarSceneGlass.Geometry(x, y, w, h, D.CONTROL_RADIUS)
        val emphasis = if (enabled) .23f * hover + if (selected || primary) .25f else 0f else 0f
        glass.panel(g, shape, if (primary || selected) Material.FROSTED else Material.CLEAR,
            emphasis - if (pressed) .33f else 0f)
        if (focused) shape.outline(g, 0f, 1f, D.TEXT)
    }

    fun terminalControl(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, selected: Boolean,
                        focused: Boolean, hover: Float, pressed: Boolean, enabled: Boolean, primary: Boolean) {
        val shape = StellarSceneGlass.Geometry(x, y, w, h, D.CONTROL_RADIUS)
        when {
            !enabled -> glass.panel(g, shape, Material.DISABLED_GLASS, 0f)
            primary -> glass.panel(g, shape, Material.ENERGY_GLASS, .32f * hover - if (pressed) .3f else 0f)
            selected || hover > .025f || pressed -> D.box(g, x, y, w, h,
                D.alpha(0xff3a677b.toInt(), if (pressed) .25f else .22f * hover + if (selected) .28f else 0f),
                0, D.CONTROL_RADIUS)
        }
        if (focused) shape.outline(g, 0f, 1f, D.TEXT)
    }

    override fun close() = glass.close()

    companion object {
        fun text(key: String): Component = Component.translatable("gt_shanhai.personnel.observatory.$key")
    }
}
