package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.client.gui.millennium.fittedEm
import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.Util
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.Locale

internal fun ui(name: String, vararg args: Any) = Component.translatable("gt_shanhai.starfall.ui.$name", *args)
internal fun tr(key: String) = Component.translatable(key)
internal fun literal(value: Any) = Component.literal(value.toString())
internal fun quantity(value: Number) = String.format(Locale.ROOT, "%,d", value)
internal fun nodeId(sector: Int, id: Int) = "S" + sector.toString().padStart(2, '0') + "-" +
    (id + 1).toString().padStart(2, '0')
internal fun address(sector: Int, target: Target): String = nodeId(sector, target.system()) +
    if (target.planet() >= 0) " P" + (target.planet() + 1) else ""
internal fun spectrum(index: Int) = StarfallView.SPECTRA.getOrNull(index)?.toString() ?: "—"

internal enum class Face { TAB, TOOL, PRIMARY, DANGER, NODE, OPTION, ICON }

internal class StarfallCanvas(val g: GuiGraphics, private val font: Font, private val type: TerminalTypography,
                             private val layout: StarfallLayout, private val mx: Int, private val my: Int) {
    private val prefs = UiPreferences.configured()
    val high = prefs.highContrast()
    val reduced = prefs.reducedMotion() || high
    val time = if (reduced) 0.0 else Util.getMillis() / 1000.0
    val text = if (high) -1 else StellarStyle.STAR.text
    val muted = if (high) text else StellarStyle.STAR.muted
    val accent = if (high) -1 else 0xffb8d8ff.toInt()
    val lilac = if (high) text else StellarStyle.MINE.accent
    val amber = StellarStyle.STAR.warm
    val plate = if (high) 0xff000000.toInt() else 0xff101c2e.toInt()
    val deep = if (high) 0xff000000.toInt() else 0xff091120.toInt()
    val line = if (high) 0xff94abd1.toInt() else 0xff34465d.toInt()
    var tooltip: Component? = null

    fun rule(x: Int, y: Int, width: Int, color: Int = line) = g.fill(x, y, x + width, y + 1, color)
    private fun hot(box: Box) = layout.project(box).contains(mx.toDouble(), my.toDouble())

    fun label(b: Box, value: Component, ink: Int = text, role: Role = Role.BODY,
              em: Int = role.em(layout.width, layout.height, b.height), align: Int = 0): Boolean {
        if (b.width <= 0 || b.height <= 0) return true
        val size = type.fittedEm(font, value, b.width, role, em, 9)
        val run = minOf(type.width(font, value, size, role), b.width)
        val clipped = type.draw(g, font, value, b.x + (b.width - run) * align / 2,
            b.y + (b.height - size) / 2, run, size, ink, role)
        if (clipped && hot(b)) tooltip = value
        return clipped
    }

    fun paragraph(b: Box, value: Component, ink: Int = text, em: Int = 11, center: Boolean = false) {
        var size = em
        var lines = type.wrap(font, value, b.width, size)
        while (size > 9 && lines.size * (size + 3) > b.height + 3) {
            lines = type.wrap(font, value, b.width, --size)
        }
        val n = minOf(lines.size, (b.height + 3) / (size + 3))
        val top = if (center) b.y + (b.height - (size + 3) * n + 3) / 2 else b.y
        for (i in 0 until n) type.row(g, font, lines[i], b.x, top + (size + 3) * i, ink, size)
        if (lines.size > n && hot(b)) tooltip = value
    }

    fun pair(box: Box, key: Component, value: Component, tone: Int = accent, em: Int = 11) {
        val right = type.width(font, value, em, Role.BODY).coerceAtMost(box.width * 2 / 3)
        val name = box.copy(width = box.width - right - 5)
        label(name, key, muted, Role.LABEL, 10)
        label(Box(name.right + 5, box.y, right, box.height), value, tone, Role.BODY, em, 2)
    }

    fun icon(id: String, b: Box, color: Int): Boolean {
        val side = minOf(b.width, b.height)
        return TerminalIcons.drawIfPresent(g, "millennium/$id", b.x + (b.width - side) / 2,
            b.y + (b.height - side) / 2, side, color, layout.scale)
    }

    fun key(b: Box, face: Face, message: Component, icon: String?, selected: Boolean, active: Boolean,
            hover: Boolean, focus: Boolean, down: Boolean, hint: Component?, sub: Component?) {
        val over = active && (hover || focus)
        val dy = if (down && !reduced) 1 else 0
        val action = face == Face.PRIMARY || face == Face.DANGER
        val tone = TerminalActionStyle.action(active, face == Face.DANGER, over, down)
        val color = when {
            action -> tone.ink
            !active -> muted
            selected || over -> text
            face == Face.TAB || face == Face.NODE -> muted
            else -> accent
        }
        when {
            action -> tone.paint(g, b.x, b.y, b.width, b.height, 4f)
            face == Face.NODE -> {
                if (over || down) b.plate(g, 0x215b8abf, if (down) accent else 0)
                label(b.strip(b.height - 13 + dy, 13), message, color, Role.LABEL, 10, 1)
            }
            else -> {
                val fill = when {
                    down -> 0xff375577.toInt()
                    selected -> 0xff2a405f.toInt()
                    over -> 0xff223751.toInt()
                    face == Face.TAB -> 0
                    else -> deep
                }
                val rim = if (selected || over) accent else if (high || face != Face.TAB) line else 0
                if (fill != 0 || rim != 0) b.plate(g, fill, rim)
                if (selected) rule(b.x + 5, b.bottom - 2, b.width - 10, accent)
            }
        }
        if (face != Face.NODE) {
            val area = b.moved(0, dy)
            val iconOnly = face == Face.ICON
            val side = minOf(if (sub == null) 14 else 18, b.height - 6, b.width - 6)
            val em = if (action || face == Face.TAB || sub != null) 12 else 11
            val role = if (selected || action || sub != null) Role.ACTION else Role.BODY
            val want = type.width(font, message, em, role)
            val show = icon != null && (iconOnly || want + side + 15 <= b.width)
            val start = if (iconOnly) (b.width - side) / 2 else if (sub != null) 7 else (b.width - side - 4 - want) / 2
            val drawn = show && this.icon(icon!!, Box(area.x + start, area.y, side, area.height), color)
            if (!iconOnly || !drawn) {
                val left = if (drawn) start + side + 4 else 5
                val body = Box(area.x + left, area.y, area.width - left - 5, area.height)
                val upper = if (sub == null) body else body.strip((body.height - 29) / 2, 15)
                val clip = label(upper, message, color, role, em, if (drawn) 0 else 1)
                if (sub != null) label(body.strip((body.height - 29) / 2 + 15, 14), sub, muted, Role.LABEL,
                    10, if (drawn) 0 else 1)
                if (clip && (hover || focus)) tooltip = message
            }
            if (down) g.fill(b.x + 5, b.bottom - 4, b.right - 5, b.bottom - 2, color)
            if (!active) rule(b.x + 2, b.y + 2, minOf(8, b.width - 4), if (high) text else muted)
        }
        if (focus) TerminalActionStyle.focus(g, b.x, b.y, b.width, b.height, 4f)
        if ((hover || focus) && hint != null) tooltip = hint
    }
}
