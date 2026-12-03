// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.guide.KnowledgeTypography
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.uge.GuideDocument
import com.dishanhai.uge.guideSearchMatches
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import kotlin.math.roundToInt

internal class ArchiveFacets<T : Any>(entries: List<FacetedSearch.Entry<T>>, queried: List<FacetedSearch.Entry<T>>,
                                val describe: (Facet) -> Candidate, val terms: List<String> = emptyList(),
                                val card: (T) -> Card) {
    data class Candidate(val name: Component, val detail: Component? = null, val ink: Int = D.CYAN,
                         val icon: ((GuiGraphics, Int, Int) -> Unit)? = null)

    data class Card(val title: Component, val code: String, val summary: Component,
                    val category: Component, val access: Component, val open: (() -> Unit)?,
                    val ink: Int = D.CYAN)

    val search = FacetedSearch(queried)
    private val keys = entries.flatMapTo(linkedSetOf()) { it.facets() }
    val isEmpty get() = keys.isEmpty()
    val candidates by lazy {
        keys.associateWith(describe).toList().sortedWith(compareBy({ it.first.dimension() }, { it.second.name.string }))
    }

    fun open(selected: Set<Facet>, apply: (Set<Facet>) -> Unit) {
        ForgeHooksClient.pushGuiLayer(net.minecraft.client.Minecraft.getInstance(), Picker(this, selected, apply))
    }

    private class Picker<T : Any>(private val model: ArchiveFacets<T>, selected: Set<Facet>,
                            private val apply: (Set<Facet>) -> Unit) : Screen(text("title")) {
        private lateinit var list: ArchivePane
        private lateinit var results: ArchivePane
        private lateinit var applyButton: ArchiveButton
        private lateinit var clearButton: ArchiveButton
        private lateinit var restoreButton: ArchiveButton
        private lateinit var searchField: UiTextField
        private val applied = AppliedFilterState(selected.toSet())
        private var draft = DraftFilterState(applied.conditions)
        private val preview = PreviewFilterState(model.search, draft)
        private val displayedCount = Spring(Spring.INDICATOR, preview.matches.size.toFloat())
        private val collapsed = mutableSetOf<String>()
        private val resultRows = mutableMapOf<T, ArchivePane.Block>()
        private val optionRows = mutableMapOf<Facet, ArchivePane.Block>()
        private val conditionRows = mutableMapOf<Facet, ArchivePane.Block>()
        private val groupRows = mutableMapOf<String, ArchivePane.Block>()
        private val groups = model.candidates.groupBy { it.first.dimension() }
        private var lastCount = -1
        private var query = ""
        private lateinit var layout: ArchiveLayout.FilterWorkbench
        private var disabledHover = false
        private var compactResults = false
        private var compactPreview: Component? = null

        override fun init() {
            font = KnowledgeTypography.font
            layout = ArchiveLayout.filterWorkbench(width, height)
            val (left, span, panelTop, footer, conditionWidth, conditionHeight, resultX, resultTop, resultWidth, resultHeight, tabbed) = layout
            val newLayout = !::list.isInitialized || list.width != conditionWidth || results.width != resultWidth
            if (!::list.isInitialized) {
                list = ArchivePane(font, text("conditions"), { D.CYAN }, true).also { it.animateRows = true }
                results = ArchivePane(font, text("results"), { D.CYAN }, true).also { it.animateRows = true }
            }
            if (newLayout) {
                optionRows.clear()
                conditionRows.clear()
                groupRows.clear()
                resultRows.clear()
            }
            val tabWidth = if (tabbed) (span / 5).coerceIn(1, 76) else 0
            if (tabbed) {
                for ((i, openResults) in listOf(false, true).withIndex()) {
                    val tab = ArchiveButton(font, left + i * tabWidth, panelTop - 22, tabWidth - 3, 18,
                        text(if (openResults) "results_tab" else "conditions_tab"), { D.CYAN },
                        { compactResults == openResults }) {
                        compactResults = openResults
                        updatePaneVisibility()
                    }
                    addRenderableWidget(tab)
                }
            }
            val fieldWidth = conditionWidth - 2 * tabWidth
            val restoreWidth = (fieldWidth / 3).coerceIn(1, 92)
            searchField = addRenderableWidget(D.field(font, left + 2 * tabWidth, panelTop - 22,
                fieldWidth - restoreWidth - 4, 18, text("search")).also { input ->
                input.value = query
                input.setOnChange { query = it; refreshConditions() }
            })
            restoreButton = addRenderableWidget(D.button(font, left + conditionWidth - restoreWidth, panelTop - 22,
                restoreWidth, 18, text("restore"), action = { change(DraftFilterState(applied.conditions)) }))
            list.place(left, panelTop, conditionWidth, conditionHeight)
            results.place(resultX, resultTop, resultWidth, resultHeight)
            addRenderableWidget(list)
            addRenderableWidget(results)
            val slot = (span / 4).coerceAtLeast(1)
            clearButton = addRenderableWidget(D.button(font, left, footer, slot - 3, 20, text("clear")) {
                change(DraftFilterState(emptySet()))
            }).also { it.flat = false }
            addRenderableWidget(D.button(font, left + slot, footer, slot - 3, 20, text("cancel"), action = ::onClose))
                .flat = false
            applyButton = addRenderableWidget(D.button(font, left + 2 * slot, footer, span - 2 * slot, 20,
                text("apply_count", preview.matches.size)) {
                onClose()
                if (draft.conditions != applied.conditions) apply(draft.conditions)
            }).also { it.role = ArchiveButton.Role.PRIMARY }
            lastCount = -1
            refreshConditions()
            refreshResults()
            updatePaneVisibility()
        }

        private fun updatePaneVisibility() {
            list.visible = !layout.tabbed || !compactResults
            searchField.visible = list.visible
            restoreButton.visible = list.visible
            results.visible = !layout.tabbed || compactResults
        }

        private fun change(next: DraftFilterState) {
            if (draft == next) return
            draft = next
            preview.update(draft)
            displayedCount.setTarget(preview.matches.size.toFloat(), D.now())
            refreshConditions()
            refreshResults()
        }

        private fun refreshConditions() {
            clearButton.active = draft.conditions.isNotEmpty()
            restoreButton.active = draft.conditions != applied.conditions
            val term = query.trim()
            list.replace(buildList {
                if (draft.conditions.isNotEmpty()) {
                    add(caption(list, "selected", text("selected"), D.CYAN))
                    for (facet in draft.conditions) add(conditionRows.getOrPut(facet) { condition(facet) })
                }
                for ((dimension, candidates) in groups) {
                    val heading = text("dimension.$dimension")
                    val visible = if (term.isEmpty()) candidates else candidates.filter { (facet, value) ->
                        listOf(value.name.string, value.detail?.string.orEmpty(), heading.string, facet.value())
                            .any { it.contains(term, ignoreCase = true) }
                    }
                    if (visible.isEmpty()) continue
                    add(groupRows.getOrPut(dimension) { group(dimension, heading) })
                    if (dimension !in collapsed || term.isNotEmpty()) {
                        for ((facet, value) in visible) add(optionRows.getOrPut(facet) { option(facet, value) })
                    }
                }
            }, keepAnchor = list.offset > 1)
        }

        private fun caption(pane: ArchivePane, id: String, label: Component, ink: Int) =
            ArchivePane.Block(id, 16, emptyList()) { g, x, y, _, _, _ ->
                D.label(g, font, label, x + 1, y + 2, pane.contentWidth - 2, ink)
            }

        private fun condition(facet: Facet): ArchivePane.Block {
            val action = ArchivePane.Action("chosen:$facet", text("remove", model.describe(facet).name), 0, 0,
                list.contentWidth, 18) { change(draft.toggle(facet)) }
            return ArchivePane.Block(action.id, 21, listOf(action)) { g, x, y, mx, my, now ->
                list.hover(action, g, x, y, mx, my, now, selected = true, flatChrome = false)
            }
        }

        private fun group(dimension: String, heading: Component): ArchivePane.Block {
            val w = list.contentWidth
            val action = ArchivePane.Action("facet:$dimension", heading, 0, 0, w, 21) {
                if (!collapsed.add(dimension)) collapsed.remove(dimension)
                refreshConditions()
            }.also { it.available = { query.isBlank() } }
            return ArchivePane.Block(action.id, 24, listOf(action)) { g, x, y, mx, my, now ->
                list.hover(action, g, x, y, mx, my, now, drawLabel = false, flatChrome = false)
                val glyph = if (dimension in collapsed && query.isBlank()) "›" else "⌄"
                D.label(g, font, Component.literal(glyph).append("  ").append(heading), x + 6, y + 6, w - 12, D.TEXT)
            }
        }

        private fun option(facet: Facet, candidate: Candidate): ArchivePane.Block {
            val w = list.contentWidth
            val h = if (candidate.detail == null) 23 else 33
            var highlightedQuery: String? = null
            var label = candidate.name
            val action = ArchivePane.Action(facet, candidate.name, 0, 0, w, h - 2) {
                change(draft.toggle(facet))
            }.also { it.available = { facet in draft.conditions || preview.counts.getOrDefault(facet, 0) > 0 } }
            return ArchivePane.Block(facet, h, listOf(action)) { g, x, y, mx, my, now ->
                val count = preview.counts.getOrDefault(facet, 0)
                val selected = facet in draft.conditions
                val enabled = action.isAvailable()
                list.hover(action, g, x, y, mx, my, now, candidate.ink, selected, false, enabled = enabled)
                val countText = Component.literal("${if (selected) "✓" else "○"}  $count")
                val countWidth = font.width(countText) + 5
                candidate.icon?.invoke(g, x + 4, y + (h - 17) / 2)
                val inset = if (candidate.icon == null) 6 else 25
                if (query != highlightedQuery) {
                    highlightedQuery = query
                    label = highlight(candidate.name, listOf(query.trim()))
                }
                D.label(g, font, label, x + inset, y + 5, w - inset - countWidth, if (enabled) D.TEXT else D.MUTED)
                candidate.detail?.let { D.label(g, font, it, x + inset, y + 18, w - inset - 4, D.MUTED, .9f) }
                D.label(g, font, countText, x + w - countWidth, y + 5, countWidth, if (enabled) candidate.ink else D.MUTED)
                if (!enabled && list.isMouseOver(mx.toDouble(), my.toDouble()) &&
                    action.contains((mx - x).toDouble(), (my - y).toDouble())) disabledHover = true
            }
        }

        private fun refreshResults() {
            compactPreview = if (layout.tabbed) {
                preview.matches.firstOrNull()?.let { text("preview_summary", preview.matches.size, model.card(it).title) }
                    ?: text("empty")
            } else null
            results.replace(buildList {
                add(caption(results, "matching", text("results"), D.CYAN))
                if (preview.matches.isEmpty()) add(caption(results, "empty", text("empty"), D.GOLD))
                for (match in preview.matches) add(resultRows.getOrPut(match) { result(match) })
            })
        }

        private fun result(match: T): ArchivePane.Block {
            val w = results.contentWidth
            val card by lazy { model.card(match) }
            val title by lazy { highlight(card.title, model.terms) }
            val summary by lazy { font.split(highlight(card.summary, model.terms), (w - 12).coerceAtLeast(1)).take(2) }
            val action = ArchivePane.Action(match, text("view_entry"), 3, 45, (w - 6).coerceIn(1, 86), 17) {
                card.open?.let { open -> onClose(); open() }
            }.also { it.available = { card.open != null } }
            return ArchivePane.Block(match, 68, listOf(action)) { g, x, y, mx, my, now ->
                D.box(g, x, y, w, 64, D.WELL, D.LINE)
                D.label(g, font, title, x + 6, y + 6, w - 12)
                D.label(g, font, Component.literal(card.code).append("  ·  ").append(card.category),
                    x + 6, y + 17, w - 12, D.MUTED)
                for ((i, line) in summary.withIndex()) g.drawString(font, line, x + 6, y + 27 + 9 * i, D.BODY, false)
                if (card.open != null) {
                    results.hover(action, g, x, y, mx, my, now, card.ink, flatChrome = false)
                }
                val accessX = if (card.open == null) 6 else action.width + 9
                D.label(g, font, card.access, x + accessX, y + 50, w - accessX - 5, card.ink)
            }
        }

        override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            val (left, span, panelTop, footer) = layout
            val now = D.now()
            if (D.reduced()) displayedCount.snap(displayedCount.target()) else displayedCount.update(now)
            val count = displayedCount.value().roundToInt().coerceAtLeast(0)
            if (count != lastCount) {
                applyButton.message = text("apply_count", count)
                lastCount = count
            }
            g.fill(0, 0, width, height, 0xb2050b14.toInt())
            D.box(g, left - 4, 4, span + 8, height - 8, D.HEADER, D.LINE)
            D.label(g, font, title, left, 11, span / 2)
            val status = text(if (draft.conditions == applied.conditions) "snapshot" else "draft", draft.conditions.size)
            D.label(g, font, status, left + span / 2, 11, span - span / 2, D.GOLD)
            val summary = compactPreview?.takeUnless { compactResults }
            D.label(g, font, summary ?: text("combination"), left, 25, span, if (summary == null) D.MUTED else D.CYAN, .94f)
            if (panelTop >= 64 && model.terms.isNotEmpty())
                D.label(g, font, text("search_scope", model.terms.joinToString(" ")), left, 35, span, D.CYAN, .9f)
            g.fill(left, footer - 3, left + span, footer - 2, D.LINE)
            disabledHover = false
            super.render(g, mx, my, partial)
            if (disabledHover) g.renderTooltip(font, text("disabled"), mx, my)
        }

        override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
            isDragging = false
            return focused?.mouseReleased(x, y, button) == true
        }

        override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
        override fun isPauseScreen() = false
    }

    companion object {
        fun text(key: String, vararg args: Any): Component = Component.translatable("gt_shanhai.ukn.facet.$key", *args)

        fun highlight(source: Component, terms: List<String>): Component {
            if (terms.none { it.isNotBlank() }) return source
            val value = source.string
            val matches = guideSearchMatches(value, terms)
            if (matches.isEmpty()) return source
            val output = Component.empty()
            var end = 0
            for (match in matches) {
                if (match.last < end) continue
                if (match.first > end) output.append(value.substring(end, match.first))
                output.append(Component.literal(value.substring(maxOf(end, match.first), match.last + 1))
                    .withStyle { it.withColor(D.GOLD and 0xffffff).withUnderlined(true) })
                end = match.last + 1
            }
            return output.append(value.substring(end))
        }

        fun documentFacets(document: GuideDocument): Set<Facet> = buildSet {
            val fields = mapOf("department" to "department", "knowledge_level" to "knowledge_level",
                "revision" to "revision", "organization" to "group", "archive_type" to "archive_type",
                "updated" to "updated", "updated_at" to "updated")
            fields.forEach { (key, dimension) ->
                (document.metadata[key] as? String)?.takeIf { it.isNotBlank() }?.let { add(Facet(dimension, it)) }
            }
            (document.metadata["tags"] as? List<*>)?.filterIsInstance<String>()?.forEach { add(Facet("tag", it)) }
            document.indexes.forEach { add(Facet("technical_category", it.category)) }
            document.origin?.provider?.let { add(Facet("source", it)) }
        }

        fun describeDocument(facet: Facet): Candidate {
            if (facet.dimension() == "favorite" || facet.dimension() == "private_note")
                return Candidate(text("dimension.${facet.dimension()}"), text(facet.value()))
            val department = if (facet.dimension() == "department") BrandRegistry.find(facet.value().substringAfter(':')) else null
            if (department != null) return Candidate(department.label().copy().append("  ${department.code}"),
                D.ui("department.${department.id}"), 0xff000000.toInt() or department.highlight) { g, x, y ->
                BrandClient.draw(g, department, x.toFloat(), y.toFloat(), 17f)
            }
            return Candidate(D.code(facet.value()))
        }
    }
}
