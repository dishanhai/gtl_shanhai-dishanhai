package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.gui.scaled.UiButton
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.network.chat.Component
import java.time.Duration

/** The standalone guide shares a reading column, toolbar and full-width result rows. */
internal class NeoGuideStyle(private val font: Font, private val width: Int) {
    val left = maxOf((width - 580) / 2, (width / 20).coerceIn(12, 32))
    val span = (width - left * 2).coerceAtLeast(1)
    val right = left + span
    val contrast = UiPreferences.configured().highContrast()
    val ink = if (contrast) 0xffffffff.toInt() else 0xffe1eaf1.toInt()
    val muted = if (contrast) 0xffe1edf7.toInt() else 0xffa4bacb.toInt()
    val accent = if (contrast) 0xffffe38a.toInt() else 0xffe8c890.toInt()
    private val line = if (contrast) 0xff778fa1.toInt() else 0xff273746.toInt()

    fun background(g: GuiGraphics, height: Int) {
        g.fill(0, 0, width, height, if (contrast) 0xff000000.toInt() else 0xff090e15.toInt())
        if (!contrast) g.fillGradient(left - 10, 0, right + 10, height, 0xff15202c.toInt(), 0xff0e151f.toInt())
        g.fill(left, TOP - 6, right, TOP - 5, line)
        g.fill(left, TOP - 6, left + 28, TOP - 5, accent)
    }

    fun caption(g: GuiGraphics, title: String, detail: String) {
        val meta = fit(detail, span / 2)
        val room = span - if (meta.isBlank()) 0 else font.width(meta) + 10
        g.drawString(font, fit(title, room), left, 33, ink, false)
        g.drawString(font, meta, right - font.width(meta), 33, muted, false)
    }

    fun tool(key: String, x: Int, w: Int, tooltip: String = key, action: () -> Unit): UiButton {
        val label = Component.translatable(key)
        return UiButton(x, 6, w, 20, label, { action() }).apply {
            setPreview(Component.translatable(tooltip))
            setTooltipDelay(HINT_DELAY)
        }
    }

    fun row(y: Int, height: Int, title: String, number: String, description: String? = null,
            selected: () -> Boolean = { false }, action: () -> Unit): Button {
        val tag = fit(number, span / 3)
        val heading = fit(title, span - 20 - if (tag.isEmpty()) 0 else font.width(tag) + 10)
        val excerpt = description?.let { fit(it, span - 20) }
        val label = Component.literal(if (number.isEmpty()) title else "$title · $number")
        return object : Button(left, y, span, height, label, { action() }, { it.get() }) {
            init {
                if (heading != title || tag != number || excerpt != description) {
                    tooltip = Tooltip.create(if (description.isNullOrEmpty()) label
                        else label.copy().append("\n").append(description))
                    setTooltipDelay(HINT_DELAY)
                }
            }

            override fun renderWidget(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
                val marked = isHoveredOrFocused || selected()
                if (marked) {
                    g.fill(x, y, right, y + height, if (contrast) 0xff163d63.toInt() else 0xff20384c.toInt())
                    g.fill(x, y + 2, x + 2, y + height - 2, accent)
                }
                g.fill(x, y + height - 1, right, y + height, if (isFocused) accent else line)
                val textY = y + if (excerpt.isNullOrEmpty()) (height - font.lineHeight) / 2 else 5
                g.drawString(font, heading, x + 8, textY, ink, false)
                g.drawString(font, tag, right - 8 - font.width(tag), textY, if (marked) accent else muted, false)
                if (!excerpt.isNullOrEmpty()) g.drawString(font, excerpt, x + 8, textY + 13, muted, false)
            }
        }
    }

    private fun fit(value: String, room: Int): String {
        if (font.width(value) <= room) return value
        val ellipsis = "…"
        return font.plainSubstrByWidth(value, (room - font.width(ellipsis)).coerceAtLeast(0)) + ellipsis
    }

    companion object {
        const val TOP = 53
        const val BOTTOM = 8
        private val HINT_DELAY = Duration.ofMillis(450)
    }
}
