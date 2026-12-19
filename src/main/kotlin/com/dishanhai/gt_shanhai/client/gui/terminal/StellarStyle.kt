package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.gui.GuiGraphics

/** The same visual roles in both native menus and the production overlay. */
internal enum class StellarStyle(val accent: Int) {
    STAR(0xffffc479.toInt()),
    MINE(0xffd8d4ff.toInt());

    val text = 0xfff1f5ff.toInt()
    val muted get() = if (this == MINE) 0xffd6e5f7.toInt() else 0xffa9bdd7.toInt()
    val good get() = if (this == MINE) 0xff98f7df.toInt() else 0xff72e5ce.toInt()
    val warm get() = if (this == MINE) 0xffffda96.toInt() else 0xffffc479.toInt()
    val panel = 0xff111d32.toInt()
    val base = 0xff090f20.toInt()
    val line = 0x426684ab
    val alert get() = if (this == MINE) 0xffffc4c6.toInt() else 0xffff9c9c.toInt()

    // Limit the brightest star behind a label without dimming the entire scene or its glyphs.
    fun surface(high: Boolean) = when {
        high -> base
        this == MINE -> 0xac03080f.toInt()
        else -> panel
    }

    fun tint(alpha: Int) = (alpha shl 24) or (accent and 0xffffff)

    fun panel(g: GuiGraphics, b: WorkbenchArea, high: Boolean = false) {
        b.plate(g,surface(high),if (high) muted else if (this == MINE) 0x63839dbb else line)
    }

    fun marker(g: GuiGraphics, b: WorkbenchArea) {
        val inset = (b.height / 5).coerceIn(1, 7)
        g.fill(b.x + 1, b.y + inset, b.x + 3, b.bottom - inset, accent)
    }

    fun selection(g: GuiGraphics, b: WorkbenchArea, high: Boolean = false) {
        b.plate(g, if (high) base else if (this == MINE) 0xb8394163.toInt() else tint(35), if (high) accent else 0)
        marker(g, b)
    }
}
