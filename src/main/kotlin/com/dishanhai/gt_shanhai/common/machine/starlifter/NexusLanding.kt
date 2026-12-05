package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspaceScreen.Tab
import com.dishanhai.gt_shanhai.client.personnel.reposeText
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import net.minecraft.client.gui.Font
import net.minecraft.network.chat.Component
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block

internal class NexusLanding(private val font: Font, private val pane: ArchivePane) {
    data class Entry(val id: Any, val title: Component, val open: () -> Unit)

    fun home(
        resume: Entry?, recent: List<Entry>, favorites: List<Entry>, related: List<Entry>, categories: List<Entry>,
        search: () -> Unit, personal: () -> Unit, announcements: () -> Unit, repose: () -> Unit,
    ): List<Block> = buildList {
        add(cover("workspace-home", text("home"), text("welcome"), true))
        add(rows("open", listOf(
            Entry("global-search", KnowledgeAccess.text("search"), search),
            Entry("personal", text("personal"), personal),
            Entry("announcements", text("announcements"), announcements),
            Entry("repose", reposeText("entry"), repose),
        ), 3))
        add(section("knowledge-categories", text("categories")))
        add(rows("categories", categories, 2))
        if (resume != null) {
            add(section("continue-heading", text("continue")))
            add(rows("continue", listOf(resume), 1))
        }
        addDocuments("recent", recent)
        addDocuments("favorites", favorites)
        addDocuments("related", related)
    }

    fun personal(
        recent: List<Entry>, favorites: List<Entry>, loading: Boolean, open: (Tab) -> Unit,
    ): List<Block> = buildList {
        add(cover("workspace-personal", text("personal"), text("personal_summary"), false))
        val destinations = Tab.entries.map { tab ->
            val key = when (tab) {
                Tab.FAVORITES -> "favorites"
                Tab.RECENT -> "recent"
                Tab.NOTES -> "notes"
                Tab.PROGRESS -> "progress"
                Tab.TRACE -> "trace"
            }
            Entry(tab, text(key)) { open(tab) }
        }
        add(rows("personal-tools", destinations, 2))
        if (loading) add(section("personal-loading", KnowledgeAccess.text("nexus.loading")))
        addDocuments("recent", recent)
        addDocuments("favorites", favorites)
    }

    private fun MutableList<Block>.addDocuments(key: String, entries: List<Entry>) {
        if (entries.isEmpty()) return
        add(section("$key-heading", text(key)))
        add(rows(key, entries, 1))
    }

    private fun cover(id: String, title: Component, description: Component, branded: Boolean): Block {
        val width = pane.contentWidth
        val logo = if (branded && width >= 185) 35 else 0
        val left = logo + if (logo > 0) 14 else 0
        val scale = if (width >= 380) 2.35f else 1.6f
        val titleLines = font.split(title, ((width - left) / scale).toInt().coerceAtLeast(1))
        val paragraphs = font.split(description, (width - left - 2).coerceAtLeast(1))
        val titleLeading = (font.lineHeight * scale + 4).toInt()
        val body = 7 + titleLeading * titleLines.size
        return Block(id, (body + 15 * paragraphs.size + 18).coerceAtLeast(logo + 16), emptyList()) { g, x, y, _, _, _ ->
            if (logo > 0) BrandClient.draw(g, BrandRegistry.GROUP, x.toFloat(), y + 3f, logo.toFloat())
            val poses = g.pose()
            poses.pushPose()
            poses.translate((x + left).toFloat(), y + 2f, 0f)
            poses.scale(scale, scale, 1f)
            titleLines.forEachIndexed { i, line ->
                g.drawString(font, line, 0, (i * titleLeading / scale).toInt(), D.TEXT, false)
            }
            poses.popPose()
            paragraphs.forEachIndexed { i, line -> g.drawString(font, line, x + left, y + body + i * 15, D.MUTED, false) }
        }
    }

    private fun section(id: String, title: Component): Block =
        Block(id, 24, emptyList()) { g, x, y, _, _, _ ->
            g.fill(x, y + 2, x + pane.contentWidth, y + 3, D.DIVIDER)
            D.label(g, font, title, x, y + 9, pane.contentWidth, D.GOLD, 1.1f)
        }

    private fun rows(id: String, entries: List<Entry>, maxColumns: Int): Block {
        val width = pane.contentWidth
        val columns = (width / 150).coerceIn(1, maxColumns)
        val gap = 7
        val cell = ((width + gap) / columns).coerceAtLeast(1)
        val row = 28
        val actions = entries.mapIndexed { index, entry ->
            Action(id to entry.id, entry.title, index % columns * cell, index / columns * row,
                (cell - gap).coerceAtLeast(1), 24, entry.open).also { it.tooltip = true }
        }
        val height = ((actions.size + columns - 1) / columns) * row + 8
        return Block(id, height, actions) { g, x, y, mx, my, now ->
            actions.forEach { pane.hover(it, g, x, y, mx, my, now, flatChrome = true) }
        }
    }

    private fun text(key: String) = KnowledgeAccess.text("workspace.$key")
}
