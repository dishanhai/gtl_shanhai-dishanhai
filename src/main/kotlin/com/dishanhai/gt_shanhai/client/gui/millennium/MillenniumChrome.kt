package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import kotlin.math.roundToInt

/** One shared face per region, over the current frame of the original scene. */
internal fun WorkbenchArea.glass(g: GuiGraphics, dense: Boolean = false) =
    MillenniumGlass.draw(g, this, if (dense) 1 else 0, 0f)

internal fun WorkbenchArea.smoke(g: GuiGraphics) = glass(g)

internal fun WorkbenchArea.lens(g: GuiGraphics, motion: MillenniumMotion, cell: WorkbenchArea = this,
                                pressure: Float = 0f, ink: Float = 1f) {
    val opacity = motion.weight(cell) * ink
    if (opacity > 0f) MillenniumGlass.draw(g, this, 2, pressure, opacity)
}

/** A one-framebuffer-pixel edge around the cached glyphs, not a second panel or a GUI-scaled blur. */
private const val SHADOW = 0xde050a17.toInt()
private inline fun GuiGraphics.outline(color: Int, shade: () -> Unit) {
    if (color == M_SURFACE || MillenniumGlass.reduceTransparency) return
    val px = 1f / Minecraft.getInstance().window.guiScale.toFloat().coerceAtLeast(1f)
    val pose = pose()
    pose.pushPose()
    try {
        pose.translate(-px, 0f, 0f)
        shade()
        pose.translate(px * 2, 0f, 0f)
        shade()
        pose.translate(-px, -px, 0f)
        shade()
        pose.translate(0f, px * 2, 0f)
        shade()
    } finally {
        pose.popPose()
    }
}

internal fun TerminalTypography.ink(g: GuiGraphics, font: Font, source: Component, x: Int, y: Int,
                                    width: Int, em: Int, argb: Int, role: TerminalTypography.Role): Boolean {
    g.outline(argb) {
        val shadow = (SHADOW and 0xffffff) or ((argb ushr 24) * (SHADOW ushr 24) / 255 shl 24)
        draw(g, font, source, x, y, width, em, shadow, role)
    }
    return draw(g, font, source, x, y, width, em, argb, role)
}

internal fun TerminalTypography.inkRow(g: GuiGraphics, font: Font, line: FormattedCharSequence,
                                       x: Int, y: Int, color: Int, em: Int = 10) {
    g.outline(color) { row(g, font, line, x, y, SHADOW, em) }
    row(g, font, line, x, y, color, em)
}

/** Compare at the same face and size that will be drawn. Keep a legible floor; never stretch text. */
internal fun TerminalTypography.fittedEm(font: Font, source: Component, room: Int,
                                         role: TerminalTypography.Role, preferred: Int, floor: Int = 10): Int {
    var em = preferred
    while (em > floor && width(font, source, em, role) > room) em--
    return em
}

// An odd GUI-unit gap represents two full pixels at scale 4. Integer GUI division loses both.
internal fun centeredInkOffset(space: Int, scale: Float): Float =
    (space.coerceAtLeast(0) * .5f * scale).roundToInt() / scale

internal fun TerminalTypography.cellInk(g: GuiGraphics, font: Font, source: Component, slot: WorkbenchArea,
                                        em: Int, color: Int, role: TerminalTypography.Role,
                                        center: Boolean = false, right: Boolean = false,
                                        measured: Int = if (center || right) width(font, source, em, role) else 0,
                                        scale: Float = Minecraft.getInstance().window.guiScale.toFloat().coerceAtLeast(1f)): Boolean {
    if (slot.width <= 0 || slot.height <= 0) return true
    val room = (slot.width - measured).coerceAtLeast(0)
    val dx = when {
        right -> room.toFloat()
        center -> centeredInkOffset(room, scale)
        else -> 0f
    }
    val dy = centeredInkOffset(slot.height - em, scale)
    val x = slot.x + dx.toInt()
    val y = slot.y + dy.toInt()
    // TerminalTypography right-aligns tabular numbers inside its available width.
    // Once centred here, give it just the measured run, including any translated units.
    val width = if (center && role == TerminalTypography.Role.FIGURE && measured in 1..slot.width)
        measured else slot.right - x
    val shiftX = dx - dx.toInt()
    val shiftY = dy - dy.toInt()
    if (shiftX == 0f && shiftY == 0f) return ink(g, font, source, x, y, width, em, color, role)
    val pose = g.pose()
    pose.pushPose()
    try {
        pose.translate(shiftX, shiftY, 0f)
        return ink(g, font, source, x, y, width, em, color, role)
    } finally {
        pose.popPose()
    }
}

/** Fade only complete rail labels. A short reversal must never show a column of severed glyphs. */
internal fun WorkbenchArea.railInk(fullWidth: Int, measured: Int, ink: Int): Int {
    if (width >= fullWidth) return ink
    val start = measured + 30 // icon, gap and right inset
    if (width < start) return 0
    val ramp = minOf(12, fullWidth - start + 1)
    val alpha = minOf(255, (width - start + 1) * 255 / ramp)
    return (ink and 0xffffff) or (alpha shl 24)
}

internal inline fun WorkbenchArea.clipped(g: GuiGraphics, draw: () -> Unit) {
    g.enableScissor(x, y, right, bottom)
    try { draw() } finally { g.disableScissor() }
}

/** The reflected strip extends along the upper bevel. Text, focus and target retain their bounds. */
internal fun WorkbenchArea.reflection(g: GuiGraphics, light: Float) {
    if (light <= 0f || width < 12 || MillenniumGlass.reduceMotion) return
    val reach = (light.coerceAtMost(1f) * (width - 8) * .5f).toInt()
    if (reach < 1) return
    val cx = x + width / 2
    val alpha = (light * 104).toInt().coerceAtMost(190)
    g.fill(cx - reach, y + 1, cx + reach, y + 2, (alpha shl 24) or 0xe6e6ff)
    if (light > 1f) g.fill(cx - reach, bottom - 2, cx + reach, bottom - 1,
        (((light - 1f) * 189).toInt() shl 24) or 0xbac5ff)
}

internal fun WorkbenchArea.control(g: GuiGraphics, hover: Boolean, down: Boolean, active: Boolean = false,
                                   light: Float = if (hover) 1f else 0f) {
    val level = light.coerceAtMost(1f)
    // Each row sits on the region's sampled glass. This coating reads as a button
    // without replacing that softened scene with a filled rectangle.
    val alpha = if (active) 52 else 15
    val face = if (MillenniumGlass.reduceTransparency) (if (down) 0xff26354f.toInt() else 0xff162237.toInt())
        else if (down) 0x70465365 else ((alpha + (29 * level).toInt()) shl 24) or 0xe4f1ff
    val edge = if (active) 0xb6d6e6ff.toInt() else ((50 + (98 * level).toInt()) shl 24) or 0xe1e9f2
    plate(g, face, edge)
    reflection(g, light)
}

/** One shared strip. Highlight the current action without covering the scene. */
internal fun WorkbenchArea.dockItem(g: GuiGraphics, hover: Boolean, down: Boolean, light: Float) {
    if (hover || down || light > 0f || MillenniumGlass.reduceTransparency) {
        control(g, hover, down, light = light)
    } else {
        g.fill(x - 1, y + height / 4, x, bottom - height / 4, M_LINE)
    }
}

internal fun WorkbenchArea.tab(g: GuiGraphics, hover: Boolean, down: Boolean, selected: Boolean,
                               accent: Int = M_ACCENT) {
    when {
        down && !selected -> plate(g, 0x76455e8a)
        hover && !selected -> plate(g, 0x185f80ae, 0x669abce7)
    }
    if (selected) {
        val half = (width / 4).coerceIn(8, 16)
        val center = x + width / 2
        g.fill(center - half, bottom - 2, center + half, bottom, accent)
    }
}

internal const val M_GLASS_EDGE = 0xe0c6dcff.toInt()

internal fun WorkbenchArea.primary(g: GuiGraphics, hover: Boolean, down: Boolean,
                                   light: Float = if (hover) 1f else 0f, opacity: Float = 1f,
                                   edge: Int = M_GLASS_EDGE) {
    // Read the same pre-UI scene in the actual button mask; never sample the surrounding text.
    // The glass pass supplies a dark, opaque bed without a usable source or on reduced transparency.
    MillenniumGlass.draw(g, this, 1, if (down) .32f else 0f, opacity)
    val tint = when {
        down -> 0x404c6f
        MillenniumGlass.reduceTransparency -> 0x354680
        else -> 0x7f8ee0
    }
    val coat = if (MillenniumGlass.reduceTransparency) 255 else 99 + (light.coerceIn(0f, 1f) * 34).toInt()
    val rim = (((edge ushr 24) * opacity).toInt() shl 24) or (edge and 0xffffff)
    plate(g, ((coat * opacity).toInt() shl 24) or tint, rim)
    reflection(g, light * opacity)
}

/** Light catches the advancing bevel, never the text bed. No flash at either endpoint. */
internal fun WorkbenchArea.seam(g: GuiGraphics, fromRight: Boolean, progress: Float) {
    if (progress <= 0f || progress >= 1f || width < 3 || height < 16) return
    val glow = 4f * progress * (1f - progress)
    val edge = if (fromRight) x + 1 else right - 2
    val lip = if (fromRight) edge + 1 else edge - 1
    val length = minOf(40, (height - 12) / 2)
    val top = y + 6 + ((height - 12 - length) * progress).toInt()
    g.fill(edge, y + 6, edge + 1, bottom - 6, ((138 * glow).toInt() shl 24) or 0xa5afff)
    g.fill(lip, top, lip + 1, top + length, ((92 * glow).toInt() shl 24) or 0x9287ff)
    g.fill(edge, top, edge + 1, top + length, ((242 * glow).toInt() shl 24) or 0xf3f4ff)
}
