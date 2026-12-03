// Author: dishanhai
package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.client.branding.BrandEvolution.Mode
import com.dishanhai.gt_shanhai.client.branding.BrandEvolution.Preset
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.client.ForgeHooksClient
import java.util.Locale
import kotlin.random.Random

class BrandOpeningScreen private constructor(
    private val requested: Preset, private val mode: Mode, private val welcome: String,
    private val map: BrandCollection.Map, private val returnTo: Screen?
) : Screen(brandText("opening.title")) {
    private var preset = requested
    private var clock = BrandEvolution.clock(requested)
    private var playing = false
    private var ending = Long.MIN_VALUE
    private var soundtrack: Score? = null
    private var muted = false
    private var played = false
    private var closed = false
    private var position = 0f
    private val stars = Random(20261203).let { random -> List(61) {
        floatArrayOf(random.nextFloat(), random.nextFloat(), .23f + random.nextFloat() * .46f)
    } }
    private val options = listOf("skip", "replay", "sound", "back")

    override fun init() {
        val cell = minOf(96, (width-18)/options.size).coerceAtLeast(34)
        for ((index, key) in options.withIndex()) {
            val caption = if (key == "back") Component.translatable("gui.back") else brandText("opening.$key")
            lateinit var button: com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
            button = ArchiveDesign.button(font, (width-cell*options.size)/2+index*cell, height-24, cell-2, 18, caption) {
                when (key) {
                    "skip" -> skip(Util.getMillis())
                    "replay" -> start(Util.getMillis())
                    "sound" -> {
                        muted = !muted
                        button.message = brandText(if (muted) "opening.sound_off" else "opening.sound")
                        soundtrack?.target = if (muted) 0f else 1f
                    }
                    else -> onClose()
                }
            }
            button.flat = false
            button.reduceMotion = ::reduced
            button.tooltip = Tooltip.create(caption)
            if (key == "sound") {
                button.active = BrandEvolution.hasScore(if (reduced()) Preset.REDUCED else requested)
                if (muted) button.message = brandText("opening.sound_off")
            }
            addRenderableWidget(button)
        }
    }

    private fun reduced() = BrandLoading.reducedMotion() || UiPreferences.configured().reducedMotion()

    private fun start(now: Long) {
        stopScore()
        clock.close()
        preset = if (reduced()) Preset.REDUCED else requested
        clock = BrandEvolution.clock(preset)
        clock.restart(now)
        position = clock.value()
        ending = Long.MIN_VALUE
        playing = true
        val audio = CultureDisplayConfig.get()
        if (BrandEvolution.hasScore(preset) && audio.sounds() && audio.personnelVolume() > 0f) {
            soundtrack = Score(preset, muted, audio.personnelVolume()).also { minecraft!!.soundManager.play(it) }
        }
    }

    private fun skip(now: Long) {
        if (ending == Long.MIN_VALUE) ending = now
        soundtrack?.target = 0f
    }

    override fun tick() {
        if (!playing || closed) return
        val now = Util.getMillis()
        if (preset != Preset.REDUCED && reduced()) skip(now)
        if (ending != Long.MIN_VALUE) {
            if (now - ending >= BrandEvolution.transition) onClose()
        } else if (clock.sample(now) >= BrandEvolution.duration || clock.state() ==
            com.dishanhai.sh_better_ui.client.gui.scaled.UiKeyframeAnimation.State.FINISHED) onClose()
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        StarLifterProfile.begin("BrandOpening.Frame", true).use {
            renderOpening(g, mouseX, mouseY, partial)
            g.flush()
        }
    }

    private fun renderOpening(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        val now = Util.getMillis()
        val artTop = if (height >= 160) 55f else 42f
        val artBottom = height - if (height >= 100) 45f else 25f
        val diameter = minOf(width*.85f, (artBottom - artTop)*.97f).coerceAtLeast(16f)
        if (!played) {
            played = true
            start(now)
            BrandEvolution.warm(g, preset, mode, map, diameter)
        }
        val time = clock.sample(now)
        if (ending == Long.MIN_VALUE) position = time
        val alpha = 1f - if (ending == Long.MIN_VALUE) 0f else
            BrandAnimation.ease((now-ending).toFloat()/BrandEvolution.transition)
        val handoff = if (BrandEvolution.act(position) < 7 || preset == Preset.REDUCED) 0f else
            BrandEvolution.handoff(position)
        // The previous Forge GUI layer is rendered below this screen.
        val opacity = alpha * (1f - handoff)
        g.fill(0, 0, width, height, BrandLines.ink(0x080d16, opacity))
        val cx = width/2f
        val cy = (artTop + artBottom) / 2f
        if (preset != Preset.REDUCED) {
            for ((x, y, value) in stars) {
                val px = (x * width).toInt()
                val py = (y * height).toInt()
                g.fill(px, py, px+1, py+1, BrandLines.ink(0x809bb1,
                    opacity * value * (position/1400f).coerceIn(0f, 1f)))
            }
        }
        val atlas = returnTo as? BrandAtlasScreen
        BrandEvolution.draw(g, position, cx, cy, diameter, mode, map, preset == Preset.REDUCED,
            atlas?.brandCenterX() ?: 27f, atlas?.brandCenterY() ?: 17f, atlas?.brandSize() ?: 24f, alpha)
        val act = BrandEvolution.act(position)
        val textInk = BrandLines.ink(0xe2e9f0, opacity)
        if (opacity > .02f) {
            val titleBottom = caption(g, brandText("opening.act.$act"), 9, textInk, if (height >= 160) 1.35f else 1f)
            if (mode == Mode.GENESIS_ARCHIVE && act in 0..3) {
                caption(g, brandText("opening.archive_source"), titleBottom + 2, BrandLines.ink(0xd5b77b, opacity))
            } else if (act == 5) {
                caption(g, brandText("opening.wordmark"), titleBottom + 2, BrandLines.ink(0xd5b77b, opacity))
            }
            if (height >= 100) caption(g, brandText(if (act == 7) "opening.$welcome" else "opening.line.$act"),
                height-43, textInk)
        }
        if (opacity > .15f) super.render(g, mouseX, mouseY, partial)
    }

    private fun caption(g: GuiGraphics, text: Component, top: Int, ink: Int, scale: Float = 1f): Int {
        val rows = font.split(text, ((width-16)/scale).toInt().coerceAtLeast(1)).take(2)
        g.pose().pushPose()
        try {
            g.pose().translate(width/2f, top.toFloat(), 0f)
            g.pose().scale(scale, scale, 1f)
            for ((index, row) in rows.withIndex()) {
                g.drawCenteredString(font, row, 0, index*font.lineHeight, ink)
            }
        } finally {
            g.pose().popPose()
        }
        return top + kotlin.math.ceil(rows.size * font.lineHeight * scale).toInt()
    }

    override fun onClose() {
        if (closed) return
        closed = true
        stopScore()
        val mc = minecraft ?: return
        if (mc.screen === this) {
            if (returnTo != null) ForgeHooksClient.popGuiLayer(mc)
            else mc.setScreen(null)
        }
    }

    override fun removed() {
        closed = true
        clock.close()
        stopScore()
        super.removed()
    }

    private fun stopScore() {
        soundtrack?.let { minecraft?.soundManager?.stop(it) }
        soundtrack = null
    }
    override fun isPauseScreen() = false

    private class Score(preset: Preset, muted: Boolean, private val gain: Float) : AbstractTickableSoundInstance(
        SoundEvent.createVariableRangeEvent(ResourceLocation("gt_shanhai",
            "brand.starfire_${preset.name.lowercase(Locale.ROOT)}")), SoundSource.MUSIC,
        SoundInstance.createUnseededRandom()
    ) {
        var target = if (muted) 0f else 1f
        init {
            relative = true
            attenuation = SoundInstance.Attenuation.NONE
            volume = .001f
        }
        override fun canStartSilent() = true
        override fun tick() {
            volume += (target*.62f*gain - volume)*.34f
        }
    }

    companion object {
        @JvmStatic fun openEpic(archive: Boolean) = open(Preset.EPIC, if (archive) Mode.GENESIS_ARCHIVE else Mode.MAIN)
        @JvmStatic fun openStandard() = open(Preset.STANDARD)
        internal fun onboarding(first: Boolean) = open(Preset.EPIC, welcome = if (first) "welcome" else "return")
        internal fun engineering(project: BrandRegistry.Brand) =
            open(Preset.ENGINEERING, map = BrandCollection.joint(project))

        private fun open(preset: Preset, mode: Mode = Mode.MAIN, welcome: String = "ready",
                         map: BrandCollection.Map = BrandCollection.full) {
            val client = Minecraft.getInstance()
            if (client.screen is BrandOpeningScreen || client.overlay != null) return
            ForgeHooksClient.pushGuiLayer(client, BrandOpeningScreen(preset, mode, welcome, map, client.screen))
        }
    }
}

internal fun brandText(key: String): Component = Component.translatable("gt_shanhai.brand.$key")
