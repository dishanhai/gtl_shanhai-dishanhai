package com.dishanhai.gt_shanhai.common.branding

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.branding.BrandPlayback
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.resources.ResourceLocation

object BrandMachinePanel {
    private const val HEADER = 20

    /** Reserve space above the existing widget tree on both sides of the LDLib UI. */
    @JvmStatic fun attach(content: Widget, id: ResourceLocation): Widget {
        val brand = BrandRegistry.forMachine(id) ?: return content
        val mark = BrandRegistry.markForMachine(id) ?: brand
        val width = content.size.width
        val panel = WidgetGroup(0, 0, width, content.size.height + HEADER)
        content.setSelfPosition(0, HEADER)
        panel.addWidget(content)
        panel.addWidget(Plate(width, brand, mark).setClientSideWidget())
        return panel
    }

    private class Plate(width: Int, private val brand: BrandRegistry.Brand,
                        private val mark: BrandRegistry.Brand) : Widget(0, 0, width, HEADER) {
        private val motion = BrandPlayback(BrandPlayback.Use.DAILY)
        private var started = false

        override fun drawInBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
            val now = BrandLoading.now()
            val reduced = BrandLoading.reducedMotion() || UiPreferences.configured().reducedMotion()
            if (!started) {
                started = true
                motion.play(now, if (reduced) BrandPlayback.Motion.STATIC else BrandPlayback.Motion.FULL)
            }
            if (reduced) motion.skip()
            val x = positionX
            val y = positionY
            g.fill(x, y, x + size.width, y + HEADER, 0xf0080e17.toInt())
            val progress = motion.progress(now)
            val side = 16f
            BrandClient.drawMark(g, BrandRegistry.GROUP, x + 3f, y + 1f, side, progress, 1f,
                BrandClient.Tone.INDUSTRIAL, false)
            BrandClient.drawMark(g, mark, x + 23f, y + 1f, side, progress, 1f,
                BrandClient.Tone.INDUSTRIAL, false)
            val font = net.minecraft.client.Minecraft.getInstance().font
            val labels = brand.label().copy()
            if (mark != brand) labels.append(" · ").append(mark.label())
            if (size.width > 51) g.drawString(font, font.plainSubstrByWidth(labels.string, size.width-46),
                x + 43, y + 6, 0xffc4cfda.toInt(), false)
        }
    }
}
