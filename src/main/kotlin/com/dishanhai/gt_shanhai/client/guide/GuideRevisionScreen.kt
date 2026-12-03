package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.uge.GuideDocument
import com.dishanhai.uge.GuideKind
import com.dishanhai.uge.GuideNode
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import java.util.concurrent.CompletableFuture

/** Compares the current document with the preceding successful reload of the same source locale. */
internal class GuideRevisionScreen(private val previous: GuideDocument, private val current: GuideDocument) :
    Screen(text("title")) {
    private data class Section(val title: String, val paragraphs: List<String>)
    private data class Change(val id: String, val title: String, val removed: List<String>, val added: List<String>)
    private val changes = CompletableFuture.supplyAsync({ compare() }, Util.backgroundExecutor())
    private var shown: List<Change>? = null
    private lateinit var pane: ArchivePane

    override fun init() {
        font = KnowledgeTypography.font
        val left = if (width > 720) (width - 720) / 2 else 8
        val span = width - 2 * left
        pane = ArchivePane(font, title, { D.CYAN })
        pane.place(left, 37, span, height - 68)
        addRenderableWidget(pane)
        addRenderableWidget(D.button(font, width / 2 - 45, height - 26, 90, 18,
            Component.translatable("gui.back"), action = ::onClose))
        val client = Minecraft.getInstance()
        if (shown == null) changes.thenAcceptAsync({ result ->
            if (client.screen === this) {
                shown = result
                populate(result)
            }
        }, client)
        else populate(requireNotNull(shown))
        setInitialFocus(pane)
    }

    private fun sections(doc: GuideDocument): Map<String, Section> {
        val sections = linkedMapOf<String, Section>()
        var id = ""
        var name = doc.title
        var lines = arrayListOf<String>()
        fun flush() { sections[id] = Section(name, lines) }
        fun visit(node: GuideNode) {
            if (node.kind == GuideKind.HEADING) {
                flush()
                id = node.target
                name = node.plainText()
                lines = arrayListOf()
            } else if (node.kind in prose) {
                node.plainText().takeUnless(String::isBlank)?.let(lines::add)
            } else node.children.forEach(::visit)
        }
        doc.body.forEach(::visit)
        flush()
        return sections
    }

    private fun compare(): List<Change> {
        val old = sections(previous)
        val new = sections(current)
        return (new.keys + old.keys).mapNotNull { id ->
            val a = old[id]
            val b = new[id]
            if (a == b) return@mapNotNull null
            val removed = a?.paragraphs.orEmpty()
            val added = b?.paragraphs.orEmpty()
            val common = removed.zip(added).takeWhile { (x, y) -> x == y }.size
            val end = removed.asReversed().take(removed.size - common).zip(added.asReversed().take(added.size - common))
                .takeWhile { (x, y) -> x == y }.size
            val before = removed.subList(common, removed.size - end)
            val after = added.subList(common, added.size - end)
            Change(id, b?.title ?: a?.title.orEmpty(),
                if (a != null && a.title != b?.title) listOf(a.title) + before else before,
                if (b != null && b.title != a?.title) listOf(b.title) + after else after)
        }
    }

    private fun populate(result: List<Change>) {
        val rows = buildList {
            for (change in result) {
                add(ArchivePane.Block(change.id, 20, emptyList()) { g, x, y, _, _, _ ->
                    D.label(g, font, Component.literal(change.title), x, y + 4, pane.contentWidth, D.TEXT)
                })
                val sides = listOf(change.removed to "−", change.added to "+")
                val dual = pane.contentWidth >= 380
                val span = if (dual) (pane.contentWidth - 12) / 2 else pane.contentWidth
                val count = if (dual) maxOf(change.removed.size, change.added.size)
                    else change.removed.size + change.added.size
                for (row in 0 until count) {
                    val candidates = if (dual) sides.mapIndexedNotNull { column, (lines, sign) ->
                        lines.getOrNull(row)?.let { Triple(column, sign, it) }
                    } else if (row < change.removed.size) listOf(Triple(0, "−", change.removed[row]))
                    else listOf(Triple(0, "+", change.added[row - change.removed.size]))
                    val regions = candidates.map { (column, sign, line) ->
                        val id = listOf(change.id, row, sign)
                        val prepared = RichTextComponents.resolve(UiId("uge", "revision"), Component.literal("$sign  $line"))
                        val block = NativeRichTextBlock.prepare(prepared, font, span, D.TEXT_LEADING)
                        ArchivePane.TextArea(id, block, column * (span + 12), emptyMap()) to if (sign == "+") D.CYAN else D.MUTED
                    }
                    add(ArchivePane.Block(change.id to row, (regions.maxOfOrNull { it.first.content.layout().height() } ?: 0) + 5,
                        emptyList(), regions.map { it.first }) { g, x, y, _, _, _ ->
                        for ((area, ink) in regions)
                            area.content.draw(g, x + area.left, y, ink, pane.selectionFor(area), D.LINE)
                    })
                }
            }
        }
        pane.replace(rows)
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        g.fill(0, 0, width, height, D.SPACE)
        D.label(g, font, title, pane.x, 9, pane.width, D.TEXT)
        val versions = text("compare", previous.metadata["revision"] ?: text("previous"), current.metadata["revision"] ?: text("current"))
        val status = when { shown == null -> text("loading"); shown!!.isEmpty() -> text("empty"); else -> versions }
        D.label(g, font, status, pane.x, 22, pane.width, D.MUTED)
        super.render(g, mx, my, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false

    companion object {
        private val prose = setOf(GuideKind.PARAGRAPH, GuideKind.CELL, GuideKind.CODE_BLOCK)
        fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.revision.$key", *args)
    }
}
