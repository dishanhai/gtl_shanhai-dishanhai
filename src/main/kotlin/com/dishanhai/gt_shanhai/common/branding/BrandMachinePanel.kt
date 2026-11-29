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
        val width = content.size.width
        val panel = WidgetGroup(0, 0, width, content.size.height + HEADER)
        content.setSelfPosition(0, HEADER)
        panel.addWidget(content)
        panel.addWidget(Plate(width, brand).setClientSideWidget())
        return panel
    }

    private class Plate(width: Int, private val brand: BrandRegistry.Brand) : Widget(0, 0, width, HEADER) {
        private val motion = BrandPlayback(BrandPlayback.Use.TERMINAL)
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
            BrandClient.drawIdentity(g, brand, x + 3, y + 1, size.width - 6, motion.progress(now))
        }
    }
}
