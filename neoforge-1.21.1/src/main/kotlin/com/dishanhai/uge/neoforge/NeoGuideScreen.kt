package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext
import com.dishanhai.uge.*
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import java.util.Locale

internal class NeoGuideScreen(private val parent: Screen?, private val library: GuideLibrary,
                              private var destination: GuideDestination) :
    Screen(Component.translatable("gt_shanhai.ukn.title")) {
    private data class Row(val offset: Int, val text: NativeRichTextBlock, val source: GuideRichContent)
    private val rows = mutableListOf<Row>()
    private val history = ArrayDeque<Pair<GuideDestination, Int>>()
    private var scroll = 0
    private var extent = 0
    private var documentTitle = ""
    private val left get() = (width / 18).coerceIn(8, 60)
    private val top = 36

    override fun init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.back")) { onClose() }
            .bounds(left, 8, 86, 20).build())
        layout(destination.anchor)
    }

    private fun layout(anchor: String?) {
        val doc = library.documents[destination.document] ?: return
        documentTitle = doc.title
        val theme = library.textTheme(doc, false)
        val bodyWidth = (width - left * 2).coerceAtLeast(1)
        rows.clear()
        extent = 0
        scroll = 0
        fun add(node: GuideNode) {
            if (node.stableId() == anchor && anchor != null) scroll = extent
            when (node.kind) {
                GuideKind.PARAGRAPH, GuideKind.HEADING, GuideKind.CODE_BLOCK -> {
                    val source = GuideRichContent.lower(node, RichStyle.EMPTY, null, theme, emptyMap(), "",
                        Component.translatable("gt_shanhai.ukn.unavailable").string, { part, action ->
                            part.semantics.annotations.firstNotNullOfOrNull { library.annotation(it.id) }
                                ?: action?.target?.let { expression -> link(expression, part.origin)?.let(library::preview)?.title }
                        }) { expression -> link(expression, node.origin)?.let(library::preview)?.title }
                    val block = NativeRichTextBlock.prepare(source.document,
                        RichTextContext(Locale.ROOT, source.values, emptyMap()), font, bodyWidth, NativeRichTextBlock.Align.LEFT)
                    rows += Row(extent, block, source)
                    extent += block.layout().height() + 6
                }
                else -> node.children.forEach(::add)
            }
        }
        doc.body.forEach(::add)
        scroll = scroll.coerceIn(0, maxScroll())
    }

    private fun link(expression: String, origin: GuideResourceOrigin?) =
        runCatching { library.resolveLink(expression, destination.document, origin?.resource).destinations.firstOrNull() }.getOrNull()

    private fun annotation(x: Double, y: Double): GuideRichContent.Annotation? {
        if (y < top || y >= height - 5) return null
        val local = y - top + scroll
        val row = rows.lastOrNull { it.offset <= local } ?: return null
        val hit = row.text.layout().hitTest(x - left, local - row.offset).orElse(null) ?: return null
        return row.source.annotations[hit.node().id()]
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (button == 0) {
            val mark = annotation(x, y)
            val target = mark?.action?.target?.let { link(it, mark.origin) }
            if (target != null) {
                history.addLast(destination to scroll)
                destination = target
                layout(target.anchor)
                return true
            }
        }
        return super.mouseClicked(x, y, button)
    }

    private fun maxScroll() = (extent - (height - top - 5)).coerceAtLeast(0)

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        scroll = (scroll - (vertical * 30).toInt()).coerceIn(0, maxScroll())
        return true
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xff0b1725.toInt())
        g.drawString(font, font.plainSubstrByWidth(documentTitle, (width - left * 2 - 97).coerceAtLeast(1)),
            left + 96, 14, 0xffd0eaff.toInt())
        g.enableScissor(left, top, (width - left).coerceAtLeast(left), (height - 5).coerceAtLeast(top))
        try {
            for (row in rows) {
                val y = top + row.offset - scroll
                if (y >= height) break
                if (y + row.text.layout().height() > top) row.text.draw(g, left, y, 0xffd0eaff.toInt())
            }
        } finally { g.disableScissor() }
        super.render(g, mouseX, mouseY, partial)
        annotation(mouseX.toDouble(), mouseY.toDouble())?.tooltip?.let {
            g.renderTooltip(font, font.split(Component.literal(it), 240), mouseX, mouseY)
        }
    }

    override fun onClose() {
        val prior = history.removeLastOrNull()
        if (prior == null) minecraft?.setScreen(parent)
        else {
            destination = prior.first
            layout(null)
            scroll = prior.second.coerceIn(0, maxScroll())
        }
    }

    override fun isPauseScreen() = false
}
