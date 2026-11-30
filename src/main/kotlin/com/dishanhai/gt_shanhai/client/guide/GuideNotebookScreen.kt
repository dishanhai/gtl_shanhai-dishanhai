// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveFacets
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideNote
import com.dishanhai.uge.GuideNoteColor
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal class GuideNotebookScreen(private val jump: (GuideNote) -> Unit, private val openReference: (GuideDestination) -> Unit,
                                   private val changed: () -> Unit) :
    Screen(text("workspace")) {
    private lateinit var list: ArchivePane
    private var query = ""
    private var filters = emptySet<Facet>()
    private var status: Component = Component.empty()
    private var notes = GuidePrivateNotes.all()
    private var loading = GuidePrivateNotes.loading()
    private var pendingTransfer = false
    private var left = 0
    private var span = 0

    override fun init() {
        span = (width - 24).coerceAtMost(670)
        left = (width - span) / 2
        list = ArchivePane(font, title, { D.GOLD }, true)
        val filterWidth = minOf(108, span / 3)
        addRenderableWidget(D.field(font, left, 31, span - filterWidth - 4, 19, text("search"), 120).also { input ->
            input.value = query
            input.setOnChange { next -> query = next; refresh() }
        })
        addRenderableWidget(D.button(font, left + span - filterWidth, 31, filterWidth, 19,
            ArchiveFacets.text("open", filters.size)) {
            val (entries, queried) = candidates()
            ArchiveFacets(entries, queried, ::describe) { Component.literal(it.body.ifBlank { it.excerpt }) }
                .open(filters) { filters = it; refresh() }
        })
        list.place(left, 56, span, (height - 103).coerceAtLeast(1))
        addRenderableWidget(list)
        val w = span / 3
        addRenderableWidget(D.button(font, left, height - 24, w - 3, 19, text("export")) {
            if (!pendingTransfer) {
                pendingTransfer = true
                GuidePrivateNotes.export { export ->
                    pendingTransfer = false
                    val client = Minecraft.getInstance()
                    if (client.screen === this) status = if (export == null) text("error") else {
                        client.keyboardHandler.clipboard = export
                        text("exported")
                    }
                }
            }
        })
        addRenderableWidget(D.button(font, left + w, height - 24, w - 3, 19, text("import")) {
            if (!pendingTransfer) {
                pendingTransfer = true
                GuidePrivateNotes.import(Minecraft.getInstance().keyboardHandler.clipboard) { added ->
                    pendingTransfer = false
                    if (added != null && added > 0) {
                        notes = GuidePrivateNotes.all()
                        refresh()
                        changed()
                    }
                    status = if (added == null) text("import_error") else text("imported", added)
                }
            }
        })
        addRenderableWidget(D.button(font, left + w * 2, height - 24, w, 19, Component.translatable("gui.back"), action = ::onClose))
        refresh()
    }

    private fun candidates(): Pair<List<FacetedSearch.Entry<GuideNote>>, List<FacetedSearch.Entry<GuideNote>>> {
        val library = GuideResources.library
        val entries = notes.sortedByDescending { it.modifiedAt }.map { note ->
            val doc = library.documents[GuideId.parse(note.document)]
            FacetedSearch.Entry(note, buildSet {
                if (doc != null) {
                    addAll(ArchiveFacets.documentFacets(doc))
                    doc.indexes.filter { it.key.type == "item" || it.key.type == "block" }
                        .forEach { add(Facet("product", it.key.target.toString())) }
                }
                add(Facet("document", note.document))
                add(Facet("color", (note.color ?: GuideNoteColor.GOLD).name.lowercase(Locale.ROOT)))
                add(Facet("annotation", note.kind.name.lowercase(Locale.ROOT)))
                note.tags.orEmpty().forEach { add(Facet("tag", it)) }
            })
        }
        val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return entries to entries.filter { entry ->
            val note = entry.value()
            val doc = library.documents[GuideId.parse(note.document)]
            val source = doc?.title ?: note.document
            val indexed = listOf(source, note.document, note.anchor.orEmpty(), note.body, note.excerpt,
                note.reference.orEmpty(), entry.facets().joinToString(" ") { describe(it).name.string })
            terms.all { term -> indexed.any { it.contains(term, ignoreCase = true) } }
        }
    }

    private fun describe(facet: Facet): ArchiveFacets.Candidate = when (facet.dimension()) {
        "document" -> ArchiveFacets.Candidate(Component.literal(GuideResources.library.documents[GuideId.parse(facet.value())]
            ?.title ?: facet.value()))
        "color" -> ArchiveFacets.Candidate(text("color.${facet.value()}"))
        "annotation" -> ArchiveFacets.Candidate(text("type.${facet.value()}"))
        else -> ArchiveFacets.describeDocument(facet)
    }

    private fun refresh() {
        val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.forLanguageTag(Minecraft.getInstance().languageManager.selected.replace('_', '-')))
            .withZone(ZoneId.systemDefault())
        val matches = FacetedSearch(candidates().second).results(filters)
        val rows = matches.map { note ->
            val doc = GuideResources.library.documents[GuideId.parse(note.document)]
            row(note, doc?.title ?: note.document, date)
        }
        list.replace(rows)
        status = if (loading) text("loading") else text("results", rows.size, filters.size)
    }

    override fun tick() {
        val snapshot = GuidePrivateNotes.all()
        val pending = GuidePrivateNotes.loading()
        if (notes !== snapshot || loading != pending) {
            notes = snapshot
            loading = pending
            refresh()
        }
    }

    private fun row(note: GuideNote, source: String, date: DateTimeFormatter): ArchivePane.Block {
        val w = list.contentWidth
        val jumpWidth = minOf(80, w / 4)
        val destination = note.reference?.let { reference ->
            runCatching { GuideDestination(GuideId.parse(reference.substringBefore('#')),
                reference.substringAfter('#', "").ifBlank { null }) }.getOrNull()
        }?.takeIf(GuideResources.library::canOpen)
        val detailsWidth = if (destination == null) 0 else jumpWidth
        val ink = 0xff000000.toInt() or (note.color ?: GuideNoteColor.GOLD).rgb
        val headline = Component.literal(note.body.ifBlank { note.excerpt }.substringBefore('\n'))
        val timestamps = if (note.createdAt > 0) date.format(Instant.ofEpochMilli(note.createdAt)) +
            if (note.modifiedAt > note.createdAt) " · " + date.format(Instant.ofEpochMilli(note.modifiedAt)) else ""
        else ""
        val details = Component.literal(listOf(source, text("type.${note.kind.name.lowercase(Locale.ROOT)}").string,
            note.tags.orEmpty().joinToString(", "), timestamps)
            .filter { it.isNotBlank() }.joinToString("  ·  "))
        val edit = ArchivePane.Action(note.id, headline, 0, 0, w - jumpWidth - detailsWidth - 4, 20) {
            ForgeHooksClient.pushGuiLayer(minecraft, GuideNoteEditor(note, { refresh(); changed() }))
        }
        val origin = ArchivePane.Action("origin:${note.id}", text("source"), w - jumpWidth, 0, jumpWidth, 20) {
            onClose()
            jump(note)
        }
        val related = destination?.let { target ->
            ArchivePane.Action("reference:${note.id}", text("related"), w - 2 * jumpWidth, 0, jumpWidth - 2, 20) {
                onClose()
                openReference(target)
            }
        }
        return ArchivePane.Block(note.id, 34, listOfNotNull(edit, related, origin)) { g, x, y, mx, my, now ->
            list.hover(edit, g, x, y, mx, my, now, ink)
            list.hover(origin, g, x, y, mx, my, now)
            related?.let { list.hover(it, g, x, y, mx, my, now) }
            D.label(g, font, details, x + 7, y + 22, w - 14, D.MUTED, .91f)
        }
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xef0b1725.toInt())
        D.box(g, left - 5, 5, span + 10, height - 10, D.HEADER, D.LINE)
        g.drawCenteredString(font, title, width / 2, 14, D.TEXT)
        D.label(g, font, status, left, height - 39, span, D.MUTED)
        super.render(g, mx, my, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false

    companion object {
        private fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.notes.$key", *args)
    }
}
