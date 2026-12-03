package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.LINEAR
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.uge.GuideId
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.client.ForgeHooksClient
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D

/** A short presentation layer over the existing reader. The document remains selected underneath. */
internal class HumanisticDeclarationOpening(
    private val documentTitle: Component, private val officialTitle: Component, private val still: Boolean
) : Screen(documentTitle) {
    private val playback = if (still) null else motion().animation(Spring.PANEL, 0f)
    private var started = false
    private var controlsTop = 0
    private var accessText = emptyList<FormattedCharSequence>()
    private var titleText = emptyList<FormattedCharSequence>()
    private var finalTitleText = emptyList<FormattedCharSequence>()
    private var groupText = emptyList<FormattedCharSequence>()
    private var officialText = emptyList<FormattedCharSequence>()
    private var introduction = emptyList<List<FormattedCharSequence>>()

    override fun init() {
        val maxWidth = (width - 24).coerceIn(1, 420)
        accessText = font.split(text("opening_access"), maxWidth)
        titleText = font.split(documentTitle, maxWidth)
        finalTitleText = font.split(text("opening_title"), maxWidth)
        groupText = font.split(BrandRegistry.GROUP.label(), maxWidth)
        officialText = font.split(officialTitle, maxWidth)
        introduction = INTRODUCTION.map { font.split(text(it), maxWidth) }

        val skipLabel = text(if (still) "opening_read" else "opening_skip")
        val autoLabel = text("opening_disable")
        val showAuto = Config.declarationAutoplay()
        val available = (width - 12).coerceAtLeast(1)
        val skipWidth = (font.width(skipLabel) + 24).coerceAtMost(available)
        val autoWidth = (font.width(autoLabel) + 24).coerceAtMost(available)
        val stacked = showAuto && skipWidth + autoWidth + 8 > available
        controlsTop = height - if (stacked) 49 else 26
        val left = if (!showAuto || stacked) (width - skipWidth) / 2
            else (width - skipWidth - autoWidth - 8) / 2
        val skip = addRenderableWidget(ArchiveButton(font, left, controlsTop, skipWidth, 18, skipLabel, { D.CYAN }) {
            onClose()
        })
        if (showAuto) addRenderableWidget(ArchiveButton(font, if (stacked) (width - autoWidth) / 2 else left + skipWidth + 8,
            if (stacked) controlsTop + 22 else controlsTop, autoWidth, 18, autoLabel, { D.CYAN }) {
            Config.setDeclarationAutoplay(false)
            onClose()
        })
        setInitialFocus(skip)
        if (!started) {
            started = true
            playback?.blendTo(1f, D.now(), 0, DURATION, LINEAR)
            if (!still) NexusSound.play(NexusCue.IDENTITY)
        }
    }

    override fun tick() {
        if (playback?.sample(D.now())?.let { it >= 1f } == true) onClose()
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val progress = playback?.sample(D.now())?.coerceIn(0f, 1f) ?: .84f
        val seconds = if (still) DURATION / 1000.0 else progress * DURATION / 1000.0
        val opacity = ((1f - progress) / .1f).coerceIn(0f, 1f)
        val artBottom = (controlsTop - 7).coerceAtLeast(1)
        g.fillGradient(0, 0, width, height, D.alpha(0xfa08111c.toInt(), opacity), D.alpha(0xfa111e2d.toInt(), opacity))
        val artWidth = minOf(width, artBottom * 2)
        if (Config.ArchiveEffect.VECTOR.enabled()) GuideResources.vector(ART)?.draw(g, seconds,
            (width - artWidth) / 2f, 0f, artWidth.toFloat(), artBottom.toFloat(), 0, 0, width, artBottom,
            mapOf("opening.opacity" to opacity))
        val logoSize = (artBottom / 4).coerceIn(14, 48).toFloat()
        val logoY = (artBottom * .11f).coerceAtLeast(2f)
        if (still) BrandClient.draw(g, BrandRegistry.GROUP, (width - logoSize) / 2f, logoY, logoSize)
        else NexusArtwork.mark(g, (width - logoSize) / 2f, logoY, logoSize, seconds, opacity)

        fun centered(lines: List<FormattedCharSequence>, top: Int, color: Int, reveal: Float = 1f): Int {
            var lineY = top
            if (opacity * reveal > .025f) for (line in lines) {
                val x = (width - font.width(line)) / 2
                g.drawString(font, line, x, lineY, D.alpha(color, opacity * reveal), false)
                lineY += font.lineHeight + 3
            }
            return top + lines.size * (font.lineHeight + 3) + 4
        }
        g.enableScissor(0, 0, width, artBottom)
        try {
            val availableText = artBottom - (logoY + logoSize).toInt()
            val top = (logoY + logoSize).toInt() + minOf(14, (availableText / 6).coerceAtLeast(0))
            when {
                progress < .19f -> {
                    val next = centered(titleText, top, D.TEXT)
                    centered(accessText, next, D.MUTED)
                }
                progress < .70f -> {
                    val required = introduction.sumOf { it.size * (font.lineHeight + 3) + 4 }
                    if (required > artBottom - top) {
                        val active = ((progress - .19f) / .1275f).toInt().coerceIn(0, introduction.lastIndex)
                        centered(introduction[active], top, D.TEXT)
                    } else {
                        var row = top
                        introduction.forEachIndexed { index, lines ->
                            val reveal = ((progress - .19f - index * .095f) / .09f).coerceIn(0f, 1f)
                            row = centered(lines, row, D.TEXT, reveal)
                        }
                    }
                }
                else -> {
                    val name = centered(groupText, top, D.MUTED)
                    val subtitle = centered(finalTitleText, name, D.TEXT)
                    centered(officialText, subtitle, D.CYAN)
                }
            }
        } finally {
            g.disableScissor()
        }
        super.render(g, mx, my, partial)
    }

    override fun isPauseScreen() = false

    override fun onClose() {
        val client = minecraft ?: return
        if (client.screen === this) ForgeHooksClient.popGuiLayer(client)
    }

    override fun removed() {
        playback?.close()
        if (!still) NexusSound.stop()
        super.removed()
    }

    companion object {
        val DOCUMENT = GuideId("gt_shanhai", "humanistic_declaration")
        val ART = GuideId("gt_shanhai", "guide/shared/blueprints/humanistic_declaration.svg")
        const val COVER_ANCHOR = "declaration-cover"
        const val COVER_BLOCK = "declaration-archive-header"
        private const val DURATION = 3680L
        private val INTRODUCTION = listOf("opening_explore", "opening_understand", "opening_create", "opening_meaning")
        fun readingAnchor(document: GuideId, anchor: String) =
            if (document == DOCUMENT && anchor == COVER_ANCHOR) COVER_BLOCK else anchor

        fun text(key: String): Component = Component.translatable("gt_shanhai.ukn.declaration.$key")
    }
}
