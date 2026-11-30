// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.uge.GuideDocument
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D

internal class ArchiveFacets<T>(entries: List<FacetedSearch.Entry<T>>, queried: List<FacetedSearch.Entry<T>>,
                                val describe: (Facet) -> Candidate, val label: (T) -> Component) {
    data class Candidate(val name: Component, val detail: Component? = null, val ink: Int = D.CYAN,
                         val icon: ((GuiGraphics, Int, Int) -> Unit)? = null)

    val search = FacetedSearch(queried)
    private val keys = entries.flatMapTo(linkedSetOf()) { it.facets() }
    val isEmpty get() = keys.isEmpty()
    val candidates by lazy {
        keys.associateWith(describe).toList().sortedWith(compareBy({ it.first.dimension() }, { it.second.name.string }))
    }

    fun open(selected: Set<Facet>, apply: (Set<Facet>) -> Unit) {
        ForgeHooksClient.pushGuiLayer(net.minecraft.client.Minecraft.getInstance(), Picker(this, selected, apply))
    }

    private class Picker<T>(private val model: ArchiveFacets<T>, private var applied: Set<Facet>,
                            private val apply: (Set<Facet>) -> Unit) : Screen(text("title")) {
        private lateinit var list: ArchivePane
        private var pending = applied
        private var instant = false
        private var query = ""
        private var hovered: Facet? = null
        private var pointer: Facet? = null
        private var preview: List<T> = emptyList()
        private var pendingPreview: List<T> = emptyList()
        private var matches = 0
        private var left = 0
        private var span = 0

        override fun init() {
            span = (width - 20).coerceAtMost(580)
            left = (width - span) / 2
            list = ArchivePane(font, title, { D.CYAN }, true)
            addRenderableWidget(D.field(font, left, 28, span, 18, text("search")).also { input ->
                input.value = query
                input.setOnChange { query = it; refresh() }
            })
            list.place(left, 65, span, (height - 132).coerceAtLeast(1))
            addRenderableWidget(list)
            val slot = span / 4
            fun button(i: Int, label: Component, run: () -> Unit) =
                addRenderableWidget(D.button(font, left + i * slot, height - 24, slot - 3, 19, label, action = run))
            button(0, text(if (instant) "instant" else "pending")) {
                instant = !instant
                if (instant) commit()
                rebuildWidgets()
            }
            button(1, text("clear")) { pending = emptySet(); changed() }
            button(2, text("apply")) { commit(); onClose() }
            button(3, Component.translatable("gui.back"), ::onClose)
            refresh()
        }

        private fun commit() {
            if (applied == pending) return
            applied = pending
            apply(pending)
        }

        private fun changed() {
            if (instant) commit()
            refresh()
        }

        private fun toggle(key: Facet) = if (key in pending) pending - key else pending + key

        private fun refresh() {
            val counts = model.search.counts(pending)
            pendingPreview = model.search.results(pending)
            matches = pendingPreview.size
            hovered = null
            preview = emptyList()
            val w = list.contentWidth
            val rows = buildList {
                var dimension = ""
                for ((facet, candidate) in model.candidates) {
                    val heading = text("dimension.${facet.dimension()}")
                    if (query.isNotBlank() && listOf(candidate.name.string, candidate.detail?.string.orEmpty(),
                            heading.string, facet.value()).none { it.contains(query.trim(), ignoreCase = true) }) continue
                    if (dimension != facet.dimension()) {
                        dimension = facet.dimension()
                        add(ArchivePane.Block("facet:$dimension", 16, emptyList()) { g, x, y, _, _, _ ->
                            D.label(g, font, heading, x + 2, y + 2, w - 4, D.MUTED)
                        })
                    }
                    val count = counts[facet] ?: 0
                    val state = if (facet in pending) "✓" else "○"
                    val rowHeight = if (candidate.detail == null) 23 else 33
                    val action = ArchivePane.Action(facet, candidate.name, 0, 0, w, rowHeight - 2) {
                        pending = toggle(facet)
                        changed()
                    }
                    add(ArchivePane.Block(facet, rowHeight, listOf(action)) { g, x, y, mx, my, now ->
                        val over = list.isMouseOver(mx.toDouble(), my.toDouble()) && action.contains((mx - x).toDouble(), (my - y).toDouble())
                        if (over || list.isActionFocused(action)) pointer = facet
                        list.hover(action, g, x, y, mx, my, now, candidate.ink, facet in pending, false)
                        val countText = Component.literal("$state  $count")
                        val countWidth = font.width(countText) + 5
                        val icon = candidate.icon
                        icon?.invoke(g, x + 4, y + (rowHeight - 17) / 2)
                        val inset = if (icon == null) 6 else 25
                        D.label(g, font, candidate.name, x + inset, y + 5, w - inset - countWidth, D.TEXT)
                        candidate.detail?.let { D.label(g, font, it, x + inset, y + 18, w - inset - 4, D.MUTED, .9f) }
                        D.label(g, font, countText, x + w - countWidth, y + 5, countWidth, candidate.ink)
                    })
                }
            }
            list.replace(rows)
        }

        override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            g.fill(0, 0, width, height, 0xef0b1725.toInt())
            D.box(g, left - 4, 5, span + 8, height - 10, D.HEADER, D.LINE)
            g.drawCenteredString(font, title, width / 2, 12, D.TEXT)
            D.label(g, font, text("state", applied.size, pending.size, matches), left, 51, span, D.CYAN)
            pointer = null
            super.render(g, mx, my, partial)
            if (hovered != null) {
                D.label(g, font, text("preview", preview.size), left, height - 63, span, D.CYAN)
                val names = preview.take(3).joinToString("  ·  ") { model.label(it).string }
                D.label(g, font, Component.literal(names), left, height - 51, span, D.BODY)
            } else if (matches == 0 && pending.isNotEmpty()) {
                D.label(g, font, text("conflict"), left, height - 63, span, D.GOLD)
                val selected = pending.joinToString("  ·  ") { model.describe(it).name.string }
                D.label(g, font, Component.literal(selected), left, height - 51, span, D.BODY)
            } else {
                val names = pendingPreview.take(3).joinToString("  ·  ") { model.label(it).string }
                D.label(g, font, Component.literal(names), left, height - 51, span, D.BODY)
            }
        }

        override fun tick() {
            if (pointer != hovered) {
                hovered = pointer
                preview = hovered?.let { model.search.results(toggle(it)) }.orEmpty()
            }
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
