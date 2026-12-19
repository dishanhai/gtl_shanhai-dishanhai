package com.dishanhai.gt_shanhai.client.jei.series

import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips
import com.dishanhai.gt_shanhai.client.jei.series.SeriesOverlay.Companion.text
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import kotlin.math.min

/** Snapshot the filtered counts and measure the whole card once per hover state. */
internal class SeriesSummary(val state: State) {
    data class State(
        val series: SeriesRegistry.Definition, val counts: Map<String, Int>, val matched: Int, val total: Int,
        val expanded: Boolean, val shortcut: Component?, val style: SeriesTooltipCatalog.Style,
        val theme: TooltipTheme, val limit: Int, val height: Int, val font: Font, val language: Language,
        val themed: Boolean, val proxy: Boolean
    )

    private val fallback = mutableListOf<Component>()
    private val rows = mutableListOf<ClientTooltipComponent>()

    init {
        with(state) {
            val summary = if (matched == total) text("total", total) else text("filtered", matched, total)
            val title = series.title.copy().withStyle(ChatFormatting.BOLD)
                .append(Component.literal("   ").append(summary).withStyle { it.withBold(false).withColor(style.light() and 0xffffff) })
            val description = Component.translatable(series.key + ".description")
            val actions = text(if (expanded) "left_close" else "left_open").copy()
                .append("   ·   ").append(text("right_menu"))
            if (shortcut != null) actions.append("   ·   ").append(text("toggle_key", shortcut))
            val entries = series.categories.mapNotNull { category ->
                counts[category.id]?.let { category.title to it.toString() }
            }
            fallback.add(title)
            fallback.add(description)
            for ((label, count) in entries) {
                fallback.add(Component.translatable("gt_shanhai.tooltip.series.category_count", label, count))
            }
            fallback.add(actions)
            if (themed) {
                val widest = entries.maxOfOrNull { (label, count) -> font.width(label) + font.width(count) + 12 } ?: 0
                val width = min(limit, (widest * 2 + 12).coerceIn(188, 236))
                val columns = if (entries.size > 1 && width >= widest * 2 + 12) 2 else 1
                rows.add(SeriesTooltips.collectionHeader(font, style, title, description, width, height, theme))
                val cellWidth = (width - (columns - 1) * 12) / columns
                for ((index, group) in entries.chunked(columns).withIndex()) {
                    val cells = group.map { (label, count) ->
                        Cell(font.split(label, (cellWidth - font.width(count) - 10).coerceAtLeast(1)), count)
                    }
                    rows.add(Band(cells, cellWidth, width, index, font.lineHeight, theme, style.light()))
                }
                rows.add(Footer(font.split(actions, width), width, font.lineHeight, theme))
            }
        }
    }

    fun draw(g: GuiGraphics, x: Int, y: Int) {
        if (rows.isEmpty() || !SeriesTooltips.draw(g, state.font, rows, x, y, DefaultTooltipPositioner.INSTANCE, state.theme)) {
            g.renderComponentTooltip(state.font, fallback, x, y)
        }
    }

    private data class Cell(val label: List<FormattedCharSequence>, val count: String)

    private class Band(val cells: List<Cell>, val cellWidth: Int, val span: Int, val index: Int,
                       val line: Int, val theme: TooltipTheme, val accent: Int) : ClientTooltipComponent {
        private val size = cells.maxOf { it.label.size } * line + 4
        override fun getWidth(font: Font) = span
        override fun getHeight() = size
        override fun renderImage(font: Font, x: Int, y: Int, g: GuiGraphics) {
            if (index % 2 == 0) g.fill(x, y, x + span, y + size, 0x0dffffff)
            if (cells.size == 2) g.fill(x + span / 2, y + 2, x + span / 2 + 1, y + size - 2, 0x36ffffff)
            for ((i, cell) in cells.withIndex()) {
                val left = x + i * (cellWidth + 12)
                for ((row, part) in cell.label.withIndex()) {
                    g.drawString(font, part, left + 3, y + 2 + row * line, theme.body(), false)
                }
                g.drawString(font, cell.count, left + cellWidth - 3 - font.width(cell.count), y + 2, accent, false)
            }
        }
    }

    private class Footer(val actions: List<FormattedCharSequence>, val span: Int, val line: Int,
                         val theme: TooltipTheme) : ClientTooltipComponent {
        override fun getWidth(font: Font) = span
        override fun getHeight() = actions.size * line + 6
        override fun renderImage(font: Font, x: Int, y: Int, g: GuiGraphics) {
            g.fill(x, y + 2, x + span, y + 3, theme.edge())
            for ((i, part) in actions.withIndex()) g.drawString(font, part, x, y + 6 + i * line, theme.secondary(), false)
        }
    }
}
