// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

internal object GuixuArchiveTheme {
    const val SPACE = GuixuMaterials.SPACE
    const val SHADOW = 0xff141019.toInt()
    const val GOLD = GuixuMaterials.GOLD
    const val WHITE = GuixuMaterials.TEXT
    const val LINK = GuixuMaterials.CYAN
    const val GLASS = GuixuMaterials.GLASS
    const val TEXT = GuixuMaterials.TEXT
    const val MUTED = GuixuMaterials.MUTED
    const val RULE = GuixuMaterials.RULE
    private val reading = ResourceLocation("gt_shanhai", "archive_reading")
    private val display = ResourceLocation("gt_shanhai", "archive_display")

    fun typeset(text: Component, title: Boolean): Component = text.copy().withStyle {
        it.withFont(if (title) display else reading)
    }

    fun displayScale(font: Font, text: Component, displayText: Component, readingScale: Float): Float =
        readingScale * font.width(typeset(text, false)).coerceAtLeast(1) / font.width(displayText).coerceAtLeast(1)

    enum class Surface(val opacity: Float) {
        NAVIGATION(.68f), READING(.78f), DATA(.74f), FLOATING(.96f)
    }

    fun paint(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int, surface: Surface,
              highContrast: Boolean, opacity: Float = surface.opacity) {
        if (width <= 0 || height <= 0) return
        val color = if (highContrast) 0xff0b1016.toInt() else ArchiveDesign.alpha(GLASS, opacity)
        g.fill(x, y, x + width, y + height, color)
    }
}
