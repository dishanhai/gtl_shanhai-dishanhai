package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.renderer.preview.ObservatorySky
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.exp

internal class ArchiveBackground : AutoCloseable {
    private val engineeringSky = StellarBackgroundRenderer()
    val glass = StellarSceneGlass()
    var glassReady = false
        private set
    private var sampledWidth = 0
    private var sampledHeight = 0
    private var sampledQuality: ArchiveQuality? = null
    private var sampledExploring = false
    private var sampledMoving = false
    private var sampledContrast = false
    private var sampledQuiet = 0f
    private var sampledPage: StellarBackgroundRenderer.Page? = null
    private var sampledLiveState: StarLifterVisualState? = null
    private var sampledHeading = 0f
    private var sampledReadable: StellarBackgroundRenderer.Readable? = null
    private var engineeringVisible = false
    private var linkedStudyVisible = false
    private var markPending = false
    private var markRetryUntil = 0L
    private var lastDraw = 0L
    private var seconds = 0f
    private var viewX = 0f
    private var viewY = 0f

    fun quality(requested: ArchiveQuality, pixels: Long): ArchiveQuality =
        if (requested != ArchiveQuality.AUTO) requested
        else if (pixels > 5_000_000) ArchiveQuality.MEDIUM else ArchiveQuality.HIGH

    fun draw(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int, quality: ArchiveQuality,
             reduced: Boolean, enabled: Boolean, page: StellarBackgroundRenderer.Page,
             state: StarLifterVisualState, tick: Double, heading: Float, quiet: Float,
             readable: StellarBackgroundRenderer.Readable?, steady: Boolean, live: Boolean, now: Long,
             exploring: Boolean = false) {
        if (w <= 0 || h <= 0) return
        if (!enabled) {
            close()
            g.fillGradient(0, 0, w, h, NexusArchiveTheme.BACKGROUND, NexusArchiveTheme.READING_SURFACE)
            return
        }

        val preferences = UiPreferences.configured()
        val contrast = preferences.highContrast()
        val blur = if (preferences.useBackdropBlur()) StellarSceneOption.BLUR.current() else 0
        val newGlass = steady && !contrast && quality > ArchiveQuality.LOW && blur > 0
        val engineering = !contrast && quality != ArchiveQuality.LOW && page == StellarBackgroundRenderer.Page.CERTIFICATION
        val linkedStudy = !contrast && quality != ArchiveQuality.LOW && live && steady
        if (engineeringVisible && !engineering) engineeringSky.close()
        if (linkedStudyVisible && !linkedStudy) StarLifterTerminalPreview.closeArchive()
        engineeringVisible = engineering
        linkedStudyVisible = linkedStudy
        val moving = steady && !reduced && !contrast && quality != ArchiveQuality.LOW &&
            (exploring || engineering || linkedStudy)
        val liveState = state.takeIf { linkedStudy || engineering }
        val activeHeading = if (liveState != null) heading else 0f
        val engineeringReadable = readable.takeIf { engineering }
        val refresh = !glassReady || sampledWidth != w || sampledHeight != h || sampledQuality != quality ||
            sampledExploring != exploring || sampledMoving != moving || sampledContrast != contrast ||
            sampledQuiet != quiet || sampledPage != page || sampledLiveState != liveState ||
            sampledHeading != activeHeading || sampledReadable != engineeringReadable
        if (newGlass && refresh) {
            sampledWidth = w
            sampledHeight = h
            sampledQuality = quality
            sampledExploring = exploring
            sampledMoving = moving
            sampledContrast = contrast
            sampledQuiet = quiet
            sampledPage = page
            sampledLiveState = liveState
            sampledHeading = activeHeading
            sampledReadable = engineeringReadable
            markRetryUntil = now + 1500L
        }
        if (glassReady && !newGlass) glass.close()
        glassReady = newGlass
        updateCamera(w, h, mx, my, moving && exploring, now)

        val drawSky = Runnable {
            if (contrast) {
                g.fill(0, 0, w, h, NexusArchiveTheme.BACKGROUND)
                return@Runnable
            }
            if (engineering) {
                engineeringSky.draw(g, 0, 0, w, h, mx, my, page, state, tick, heading, 1f, 1f, !moving,
                    quiet, StellarBackgroundRenderer.ALL, quality.ordinal + 1, readable)
            } else {
                val darken = if (exploring) .22f else .87f
                if (quality == ArchiveQuality.LOW ||
                    !ObservatorySky.draw(g, w, h, seconds, viewX, viewY, darken, .55f, .66f, quality.ordinal)
                ) {
                    drawStaticSky(g, w, h)
                }
                drawNetwork(g, w, h, if (exploring) .28f else .075f)
                if (linkedStudy) StarLifterTerminalPreview.drawStudyBackdrop(g, w, h, state, heading, tick, !moving)
            }
            val shade = (if (exploring) .15f else .48f) + quiet * .27f
            g.fill(0, 0, w, h, ArchiveDesign.alpha(NexusArchiveTheme.BACKGROUND, shade))
            drawPlaque(g, w, h, exploring)
        }
        if (glassReady) {
            val budget = when (quality) {
                ArchiveQuality.MEDIUM -> 640_000
                ArchiveQuality.MAX -> 2_073_600
                else -> 1_296_000
            }
            val rate = if (moving) quality.rate else if (markPending && now < markRetryUntil) 12 else -1
            glass.appearance(mx / w.toFloat(), my / h.toFloat(), false, contrast, now)
            glass.drawScene(g, w, h, budget, blur, StellarSceneOption.DENSITY.current(), false,
                state.spectrum(), state.engineeringTier(), now, rate, refresh, drawSky)
        } else drawSky.run()
    }

    private fun updateCamera(w: Int, h: Int, mx: Int, my: Int, moving: Boolean, now: Long) {
        val elapsed = if (lastDraw == 0L) 0L else (now - lastDraw).coerceIn(0L, 65L)
        lastDraw = now
        if (!moving) {
            viewX = 0f
            viewY = 0f
            return
        }
        val blend = (1.0 - exp(-elapsed / 190.0)).toFloat()
        val x = (mx / w.toFloat() - .5f).coerceIn(-.5f, .5f) * .043f
        val y = (my / h.toFloat() - .5f).coerceIn(-.5f, .5f) * .032f
        viewX += (x - viewX) * blend
        viewY += (y - viewY) * blend
        seconds += elapsed / 1000f
    }

    private fun drawStaticSky(g: GuiGraphics, w: Int, h: Int) {
        g.fillGradient(0, 0, w, h, NexusArchiveTheme.BACKGROUND, 0xff233047.toInt())
        val ink = ResearchInk(g)
        for (index in 0 until 26) {
            val x = w * ((index * 37 + 11) % 101) / 101.0
            val y = h * ((index * 23 + 12) % 83) / 106.0
            ink.mark(x, y, if (index % 7 == 0) .66 else .36, 0x6b8fa5b8)
        }
        val deck = (h * .87f).toInt()
        g.fillGradient(0, deck, w, h, 0xff27384b.toInt(), NexusArchiveTheme.BACKGROUND)
        g.fill(0, deck, w, deck + 1, 0x9bc8ae85.toInt())
    }

    private fun drawNetwork(g: GuiGraphics, w: Int, h: Int, opacity: Float) {
        val ink = ResearchInk(g)
        val color = ArchiveDesign.alpha(NexusArchiveTheme.TECHNICAL, opacity)
        val points = NETWORK
        for ((from, to) in LINKS) {
            val a = points[from]
            val b = points[to]
            ink.line(a.first * w, a.second * h, b.first * w, b.second * h, color, .65)
        }
        val node = ArchiveDesign.alpha(NexusArchiveTheme.CIVILIZATION, opacity * 1.55f)
        for ((x, y) in points) ink.mark(x * w, y * h, .9, node)
    }

    private fun drawPlaque(g: GuiGraphics, w: Int, h: Int, exploring: Boolean) {
        val span = minOf(w, h)
        val side = (span * .10f).toInt().coerceIn(16, 52).coerceAtMost(span)
        val top = (h * .76f).toInt().coerceAtMost(h - side)
        val width = (side * 1.6f).toInt().coerceAtMost(w)
        val x = ((w * .78f).toInt() - width / 2).coerceIn(0, w - width)
        val left = x + (width - side) / 2
        NexusArchiveTheme.surface(g, x, top, width, side, NexusArchiveTheme.Material.ARCHIVE_ALLOY)
        markPending = !BrandClient.drawSignature(g, BrandRegistry.GROUP, BrandRegistry.Asset.MONOCHROME,
            left.toFloat(), top + side * .1f, side.toFloat(), side * .8f, BrandClient.Tone.MONO_LIGHT,
            if (exploring) .63f else .34f)
    }

    override fun close() {
        engineeringSky.close()
        glass.close()
        StarLifterTerminalPreview.closeArchive()
        glassReady = false
        engineeringVisible = false
        linkedStudyVisible = false
        lastDraw = 0L
    }

    private companion object {
        val NETWORK = arrayOf(.57 to .26, .67 to .21, .78 to .33, .90 to .26, .91 to .43,
            .82 to .50, .70 to .39, .61 to .53)
        val LINKS = arrayOf(0 to 1, 0 to 6, 1 to 2, 2 to 3, 2 to 4, 2 to 6, 3 to 4, 4 to 5, 5 to 6, 6 to 7)
    }
}
