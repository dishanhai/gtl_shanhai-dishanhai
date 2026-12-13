// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspaceScreen.Tab
import com.dishanhai.gt_shanhai.client.personnel.reposeText
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive.Page
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class NexusLanding(private val font: Font, private val pane: ArchivePane) {
    data class Entry(val id: Any, val title: Component, val position: Float? = null, val open: () -> Unit)

    private data class Section(val key: String, val entries: List<Entry>)
    private data class Link(val action: Action, val title: FormattedCharSequence, val icon: String?)

    private val scale get() = pane.textScale
    private val unit get() = scale * font.lineHeight / D.NAV_SIZE
    private val compact get() = pane.height < 245 * unit
    private val spacious get() = pane.height >= 450 * unit
    private val width get() = minOf(pane.contentWidth, px(580))
    private fun px(size: Int) = (size * unit).roundToInt()
    private fun measure(label: Component, size: Float = scale) = ceil(font.width(label) * size).toInt()
    private fun Block.centered(span: Int) = apply { left = (pane.contentWidth - span) / 2 }
    private fun text(key: String) = KnowledgeAccess.text("workspace.$key")

    fun home(
        resume: Entry?, recent: List<Entry>, favorites: List<Entry>, related: List<Entry>, categories: List<Entry>,
        search: () -> Unit, personal: () -> Unit, announcements: () -> Unit, repose: () -> Unit,
    ): List<Block> = buildList {
        add(searchBox(search))
        if (resume != null) add(continueReading(resume))
        val shortcuts = listOf(
            Entry("personal", text("personal"), open = personal),
            Entry("announcements", text("announcements"), open = announcements),
            Entry("repose", reposeText("entry"), open = repose),
        )
        val documents = listOf(Section("recent", recent), Section("favorites", favorites), Section("related", related))
            .filter { it.entries.isNotEmpty() }
        if (documents.isEmpty()) {
            add(links("categories", categories))
            add(links("open", shortcuts))
        } else {
            add(links("open", shortcuts))
            addSections(listOf(Section("categories", categories)) + documents)
        }
        prependCover("workspace-home", BrandRegistry.NEXUS.label(), text("welcome"))
    }

    fun personal(
        recent: List<Entry>, favorites: List<Entry>, loading: Boolean, open: (Tab) -> Unit,
    ): List<Block> = buildList {
        val destinations = Tab.entries.map { tab ->
            Entry(tab, text(tab.name.lowercase())) { open(tab) }
        }
        add(links("personal-tools", destinations))
        val resume = recent.firstOrNull { it.position != null }
        if (resume != null) add(continueReading(resume, "recent"))
        if (loading) {
            val message = KnowledgeAccess.text("nexus.loading")
            val span = minOf(width, measure(message))
            val line = D.fitLabel(font, message, span, scale)
            add(Block("personal-loading", px(32), emptyList()) { g, x, y, _, _, _ ->
                D.label(g, font, line, x, y + px(12), D.BODY, scale)
            }.centered(span))
        }
        val history = recent.filterNot { it === resume }
        addSections(listOf(Section("recent", history), Section("favorites", favorites)).filter { it.entries.isNotEmpty() })
        prependCover("workspace-personal", text("personal"), text("personal_summary"))
    }

    private fun MutableList<Block>.prependCover(id: String, title: Component, description: Component) {
        val span = width
        val mark = when {
            compact -> 32
            spacious -> px(80)
            else -> px(56)
        }
        val gap = px(if (compact) 4 else 10)
        val available = (span - mark - gap).coerceAtLeast(1)
        val titleScale = minOf(px(if (compact) 17 else 26).toFloat() / font.lineHeight,
            available.toFloat() / font.width(title)).coerceAtLeast(scale)
        val heading = D.fitLabel(font, title, available, titleScale)
        val headingHeight = ceil(font.lineHeight * titleScale).toInt()
        val captionScale = D.CAPTION_SIZE * unit / font.lineHeight
        val lines = if (compact) emptyList() else font.split(description, (available / captionScale).toInt())
        val bodyHeight = headingHeight + if (lines.isEmpty()) 0 else px(6 + lines.size * 14)
        val bodyWidth = maxOf(measure(title, titleScale), lines.maxOfOrNull { ceil(font.width(it) * captionScale).toInt() } ?: 0)
        val content = maxOf(bodyHeight, mark)
        val cover = content + px(if (compact) 3 else 14)
        // Keep the first visit balanced without pushing links off a populated or translated page.
        val spare = pane.height - cover - sumOf { it.height } - 2 * D.GUTTER
        val top = if (compact) 0 else (spare / 3).coerceIn(0, px(132))
        add(0, Block(id, top + cover, emptyList()) { g, x, y, _, _, _ ->
            BrandClient.draw(g, BrandRegistry.NEXUS, x.toFloat(), y + top + (content - mark) * .5f, mark.toFloat())
            val left = x + mark + gap
            val start = y + top + (content - bodyHeight) / 2
            D.label(g, font, heading, left, start, D.TEXT, titleScale)
            lines.forEachIndexed { i, line ->
                D.label(g, font, line, left, start + headingHeight + px(6 + 14 * i), D.BODY, captionScale)
            }
        }.centered(mark + gap + minOf(bodyWidth, available)))
    }

    private fun searchBox(search: () -> Unit): Block {
        val span = width
        val height = if (compact) minOf(px(28), 36) else px(38)
        val icon = px(if (compact) 16 else 20)
        val inset = px(if (compact) 8 else 12)
        val size = D.BODY_SIZE * unit / font.lineHeight
        val label = Component.translatable("key.gt_shanhai.ukn_search")
        val binding = KnowledgeAccess.searchKey.takeUnless { it.isUnbound }?.translatedKeyMessage
        val prompt = if (measure(label, size) + icon + 5 * inset + (binding?.let { measure(it) } ?: 0) <= span)
            label else D.ui("search")
        val shortcut = binding?.takeIf { measure(it) + measure(prompt, size) + icon + 5 * inset <= span }
        val right = if (shortcut == null) 0 else measure(shortcut) + inset
        val available = span - 3 * inset - icon - right
        val title = D.fitLabel(font, prompt, available, size)
        val action = Action("open" to "global-search", label, 0, 0, span, height, search).also {
            it.cornerRadius = D.CONTROL_RADIUS
            it.tooltip = prompt !== label || measure(label, size) > available
        }
        return Block("global-search", height + px(5), listOf(action)) { g, x, y, mx, my, now ->
            NexusArchiveTheme.surface(g, x, y, span, height, NexusArchiveTheme.Material.INTERACTIVE_SURFACE)
            pane.hover(action, g, x, y, mx, my, now, D.BLUE, drawLabel = false, flatChrome = true)
            val center = y + height / 2 + if (pane.isActionPressed(action)) 1 else 0
            StellarResearchVectors.icon(g, "ukn_search", (x + inset).toDouble(), center - icon * .5, icon.toDouble())
            D.label(g, font, title, x + 2 * inset + icon, center - (4 * size).roundToInt(), D.TEXT, size)
            if (shortcut != null) D.label(g, font, shortcut.visualOrderText, x + span - right,
                center - (4 * scale).roundToInt(), D.BODY, scale)
        }.centered(span)
    }

    private fun continueReading(entry: Entry, key: String = "continue"): Block {
        val span = width
        val height = if (compact) minOf(px(26), 33) else px(34)
        val caption = text("continue")
        val inset = px(if (compact) 8 else 12)
        val left = inset + measure(caption) + inset
        val position = entry.position?.let { value ->
            val locale = Locale.forLanguageTag(Minecraft.getInstance().languageManager.selected.replace('_', '-'))
            KnowledgeAccess.text("personal.reading_percent", NumberFormat.getPercentInstance(locale).format(value))
        }
        val detail = position?.takeIf { left + measure(it) + px(120) <= span }
        val right = px(30) + if (detail == null) 0 else measure(detail) + inset
        val available = span - left - right
        val title = D.fitLabel(font, entry.title, available, scale)
        val message = caption.copy().append(" ").append(entry.title)
        if (position != null) message.append(" ").append(position)
        val action = Action(key to entry.id, message, 0, 0, span, height, entry.open).also {
            it.tooltip = measure(entry.title) > available || position != detail
            it.cornerRadius = D.CONTROL_RADIUS
        }
        return Block("continue", height + px(4), listOf(action)) { g, x, y, mx, my, now ->
            if (key == "recent")
                NexusArchiveTheme.surface(g, x, y, span, height, NexusArchiveTheme.Material.INTERACTIVE_SURFACE)
            pane.hover(action, g, x, y, mx, my, now, D.GOLD, drawLabel = false, flatChrome = true)
            val center = y + height / 2 + if (pane.isActionPressed(action)) 1 else 0
            val baseline = center - (4 * scale).roundToInt()
            D.label(g, font, caption.visualOrderText, x + inset, baseline, D.GOLD, scale)
            D.label(g, font, title, x + left, baseline, D.TEXT, scale)
            if (detail != null) D.label(g, font, detail.visualOrderText, x + span - right + inset, baseline, D.BODY, scale)
            val arrow = px(14)
            StellarResearchVectors.control(g, "forward", (x + span - inset - arrow).toDouble(), center - arrow * .5,
                arrow.toDouble(), D.GOLD, action.focus.value().toDouble())
            if (entry.position != null) {
                val bottom = y + height - 2
                g.fill(x + inset, bottom, x + span - inset, bottom + 1, D.LINE)
                g.fill(x + inset, bottom, x + inset + ((span - 2 * inset) * entry.position).roundToInt(), bottom + 1, D.GOLD)
            }
        }.centered(span)
    }

    private fun icon(id: Any): String? = when (id) {
        is Page -> "ukn_${id.icon}"
        Tab.FAVORITES, "personal" -> "ukn_favorites"
        Tab.RECENT -> "ukn_history"
        Tab.NOTES, "announcements" -> "ukn_note"
        Tab.PROGRESS -> "ukn_contents"
        Tab.TRACE -> "ukn_mindmap"
        "repose" -> "ukn_pause"
        else -> null
    }

    private fun link(key: String, entry: Entry, left: Int, top: Int, w: Int, h: Int): Link {
        val icon = icon(entry.id)
        val available = w - px(if (icon == null) 20 else 34)
        val action = Action(key to entry.id, entry.title, left, top, w, h, entry.open).also {
            it.cornerRadius = D.CONTROL_RADIUS
            it.tooltip = measure(entry.title) > available
        }
        return Link(action, D.fitLabel(font, entry.title, available, scale), icon)
    }

    /** 以实际译文宽度断行，避免在窄屏和大字号下挤掉最后一个入口。 */
    private fun links(key: String, entries: List<Entry>): Block {
        val span = width
        val gap = px(if (compact) 2 else 8)
        val height = px(if (compact) 21 else 26)
        val result = mutableListOf<Link>()
        var top = if (key == "open") px(3) else gap
        var first = 0
        val widths = entries.map { minOf(span, measure(it.title) + px(34)) }
        while (first < entries.size) {
            var end = first + 1
            var used = widths[first]
            while (end < entries.size && used + gap + widths[end] <= span) {
                used += gap + widths[end]
                end++
            }
            if (end == entries.lastIndex && end - first >= 3 && widths[end - 1] + gap + widths[end] <= span) {
                end--
                used -= gap + widths[end]
            }
            var left = (span - used) / 2
            for (i in first until end) {
                result += link(key, entries[i], left, top, widths[i], height)
                left += widths[i] + gap
            }
            top += height + px(2)
            first = end
        }
        return block(key, span, top, result)
    }

    private fun MutableList<Block>.addSections(sections: List<Section>) {
        val span = width
        val gap = px(32)
        val row = px(if (spacious) 27 else 23)
        val heading = px(if (compact) 24 else 36)
        for (pair in sections.chunked(if (span >= px(436)) 2 else 1)) {
            val column = if (pair.size == 1) span else (span - gap) / 2
            val titles = pair.map { D.fitLabel(font, text(it.key), column - px(12), scale) }
            val items = pair.flatMapIndexed { index, section ->
                section.entries.mapIndexed { i, entry ->
                    link(section.key, entry, index * (span - column), heading + i * row, column, row - 1)
                }
            }
            add(block(pair.first().key, span, heading + row * pair.maxOf { it.entries.size }, items, titles, column))
        }
    }

    private fun block(
        key: String, span: Int, height: Int, links: List<Link>,
        titles: List<FormattedCharSequence> = emptyList(), column: Int = span,
    ): Block = Block(key, height, links.map(Link::action)) { g, x, y, mx, my, now ->
        titles.forEachIndexed { i, title ->
            val left = x + i * (span - column) + px(6)
            val top = y + links.first().action.top - px(17)
            D.label(g, font, title, left, top, D.GOLD, scale)
            g.fill(left, top + px(13), left + column - px(12), top + px(13) + 1, D.LINE)
        }
        links.forEach { (action, label, icon) ->
            pane.hover(action, g, x, y, mx, my, now, D.BLUE, drawLabel = false, flatChrome = true)
            val left = x + action.left + px(6)
            val center = y + action.top + action.height / 2 + if (pane.isActionPressed(action)) 1 else 0
            val size = px(15)
            if (icon != null) StellarResearchVectors.icon(g, icon, left.toDouble(), center - size * .5, size.toDouble())
            val active = action.focus.value() > .05f
            val color = if (active || titles.isNotEmpty()) D.TEXT else D.BODY
            D.label(g, font, label, left + if (icon == null) 0 else px(20), center - (4 * scale).roundToInt(), color, scale)
            if (icon == null && active) StellarResearchVectors.control(g, "chevron",
                (x + action.left + action.width - size).toDouble(), center - size * .5, size.toDouble(),
                D.BLUE, action.focus.value().toDouble())
        }
    }.centered(span)
}
