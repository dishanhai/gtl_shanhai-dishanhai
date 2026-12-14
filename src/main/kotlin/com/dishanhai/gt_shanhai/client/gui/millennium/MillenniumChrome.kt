package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.GuiGraphics

/** Only surfaces sample the scene. Inset controls and text never feed into another panel. */
internal fun WorkbenchArea.glass(g: GuiGraphics, dense: Boolean = false) =
    MillenniumGlass.draw(g, this, if (dense) 1 else 0, 0f)

internal fun WorkbenchArea.smoke(g: GuiGraphics) = glass(g)

internal fun WorkbenchArea.lens(g: GuiGraphics, pressure: Float = 0f) =
    MillenniumGlass.draw(g, this, 2, pressure)

internal fun WorkbenchArea.control(g: GuiGraphics, hover: Boolean, down: Boolean, active: Boolean = false) {
    val face = when {
        down -> 0xff383c5f.toInt()
        active -> 0xff2c3153.toInt()
        hover -> 0xff243153.toInt()
        else -> 0xff171f35.toInt()
    }
    plate(g, face, if (active || hover) M_ACCENT else 0xff65738f.toInt())
    if (!down && width > 20 && height > 12)
        g.fill(x + 5, y + 1, right - 5, y + 2, if (active) 0x35ebeaff else 0x18d5e1ff)
}

internal fun WorkbenchArea.tab(g: GuiGraphics, hover: Boolean, down: Boolean, selected: Boolean) {
    when {
        down && !selected -> plate(g, 0xff383c5f.toInt())
        hover && !selected -> plate(g, 0xff20293f.toInt())
    }
    if (selected) {
        val half = (width / 4).coerceIn(8, 16)
        val center = x + width / 2
        g.fill(center - half, bottom - 2, center + half, bottom, M_ACCENT)
    }
}

internal fun WorkbenchArea.primary(g: GuiGraphics, hover: Boolean, down: Boolean) {
    plate(g, when {
        down -> 0xffb4afea.toInt()
        hover -> 0xffebeaff.toInt()
        else -> 0xffd4d0ff.toInt()
    }, if (down) M_ACCENT else M_TITLE)
    if (!down && width > 20 && height > 12)
        g.fillGradient(x + 4, y + 1, right - 4, y + height / 2, 0x74ffffff, 0x00ffffff)
}
