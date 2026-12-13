package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.display.GraphicIcon
import com.dishanhai.sh_better_ui.client.gui.scaled.UiVerticalScrollBar
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext
import com.dishanhai.uge.*
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.roundToInt

internal class NeoGuideScreen(private val parent: Screen?, private var library: GuideLibrary,
                              private var route: NexusRoute) :
    Screen(Component.translatable("gt_shanhai.ukn.title")) {
    private data class Row(val offset: Int, val text: NativeRichTextBlock, val source: GuideRichContent,
                           val inset: Int, val heading: Boolean, val graph: Boolean)
    private val rows = mutableListOf<Row>()
    private val nodeOffsets = mutableMapOf<Pair<String, String>, Int>()
    private val router = NexusRouter<Int>()
    private val destination get() = (route as? NexusRoute.Archive)?.destination
    private lateinit var back: Button
    private lateinit var home: Button
    private lateinit var forward: Button
    private lateinit var contents: Button
    private lateinit var style: NeoGuideStyle
    private lateinit var bar: UiVerticalScrollBar
    private val viewport = VerticalScroll()
    private var directory = emptyList<GuideDocument>()
    private var visibleDirectory = emptyList<GuideDocument>()
    private val directoryButtons = arrayListOf<Button>()
    private var scroll = 0
    private var restoreScroll: Int? = null
    private var extent = 0
    private var documentTitle = ""
    private var archiveNumber = ""
    private val left get() = style.left
    private val top = NeoGuideStyle.TOP
    private val bodyWidth get() = style.span
    private val bodyHeight get() = (height - top - NeoGuideStyle.BOTTOM).coerceAtLeast(1)
    private val directoryRowHeight = 22
    private val directoryCapacity get() = (bodyHeight / directoryRowHeight).coerceAtLeast(1)

    override fun init() {
        style = NeoGuideStyle(font, width)
        back = addRenderableWidget(style.tool("gui.back", left, 40, action = ::onClose))
        forward = addRenderableWidget(style.tool("gt_shanhai.ukn.navigation.forward", left + 43, 23) {
            traverse(false)
        }).also { it.setIcon(GraphicIcon.FORWARD) }
        home = addRenderableWidget(style.tool("gt_shanhai.ukn.navigation.home", left + 69, 44,
            "gt_shanhai.ukn.workspace.home") { navigate(NexusRoute.Home) })
        val searchWidth = 80
        addRenderableWidget(style.tool("gt_shanhai.engineering.workbench.search", style.right - searchWidth, searchWidth,
            "key.gt_shanhai.ukn_search") { search(null) }).setLeadingIcon(GraphicIcon.SEARCH)
        contents = addRenderableWidget(style.tool("gt_shanhai.ukn.navigation.contents", style.right - searchWidth - 75, 72,
            "gt_shanhai.ukn.workspace.find_in_archive") { search(destination?.document) })
        bar = addRenderableWidget(UiVerticalScrollBar(Bounds(style.right + 3, top, 5, bodyHeight), title,
            viewport, directoryRowHeight.toDouble()) { scrollTo(viewport.offset().roundToInt()) })
        refreshLibrary()
        layout(restoreScroll)
        restoreScroll = null
    }

    override fun resize(client: Minecraft, width: Int, height: Int) {
        restoreScroll = scroll
        super.resize(client, width, height)
    }

    override fun setFocused(listener: GuiEventListener?) {
        // Re-clicking a focused scrollbar must not cancel the drag that just started.
        if (focused !== listener) super.setFocused(listener)
    }

    private fun search(scope: GuideId?) {
        restoreScroll = scroll
        minecraft?.setScreen(NeoGuideSearchScreen(this, library, scope))
    }

    internal fun selectSearchResult(next: GuideDestination) {
        refreshLibrary()
        val nextRoute = NexusRoute.Archive(next)
        if (nextRoute == route || navigate(nextRoute, rebuild = false)) restoreScroll = null
    }

    private fun currentVisit() = NexusRouter.Visit(route, scroll)

    private fun canRestore(candidate: NexusRoute): Boolean = when (candidate) {
        NexusRoute.Home -> true
        is NexusRoute.Archive -> library.canOpen(candidate.destination)
        else -> false
    }

    private fun navigate(next: NexusRoute, rebuild: Boolean = true): Boolean {
        if (next == route || !canRestore(next)) return false
        router.opened(currentVisit(), next)
        route = next
        if (rebuild) layout()
        return true
    }

    private fun traverse(back: Boolean): Boolean {
        val visit = router.traverse(back, currentVisit(), ::canRestore)
        if (visit == null) {
            forward.active = router.canGoForward
            return false
        }
        route = visit.route
        layout(visit.state)
        return true
    }

    override fun tick() {
        if (refreshLibrary()) layout(scroll)
    }

    private fun refreshLibrary(): Boolean {
        val snapshot = GuideNeoForge.Resources.build?.library ?: return false
        if (snapshot === library) return false
        library = snapshot
        destination?.let { if (!library.canOpen(it)) route = NexusRoute.Archive(GuideDestination(it.document)) }
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_ESCAPE && viewport.dragging()) {
            setDragging(false)
            return bar.keyPressed(key, scanCode, modifiers)
        }
        if ((modifiers and GLFW.GLFW_MOD_ALT) != 0) {
            if (key == GLFW.GLFW_KEY_LEFT) return traverse(true)
            if (key == GLFW.GLFW_KEY_RIGHT) return traverse(false)
        }
        if (hasControlDown() && (key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_K)) {
            search(if (key == GLFW.GLFW_KEY_F) destination?.document else null)
            return true
        }
        val nextScroll = when (key) {
            GLFW.GLFW_KEY_PAGE_UP -> scroll - pageStep()
            GLFW.GLFW_KEY_PAGE_DOWN -> scroll + pageStep()
            GLFW.GLFW_KEY_HOME -> 0
            GLFW.GLFW_KEY_END -> maxScroll()
            else -> return super.keyPressed(key, scanCode, modifiers)
        }
        scrollTo(nextScroll)
        return true
    }

    private fun pageStep() = if (route == NexusRoute.Home) directoryCapacity * directoryRowHeight
        else (bodyHeight - directoryRowHeight).coerceAtLeast(directoryRowHeight)

    private fun layout(savedScroll: Int? = null) {
        rows.clear()
        nodeOffsets.clear()
        directory = emptyList()
        extent = 0
        scroll = 0
        forward.active = router.canGoForward
        home.active = route != NexusRoute.Home
        archiveNumber = ""
        contents.visible = false
        val current = destination
        if (current == null) {
            documentTitle = title.string
            directory = library.documents.values.filter(GuideDocument::publiclyReadable)
                .sortedWith(compareBy<GuideDocument> { it.title }.thenBy { it.id })
            resizeContent(savedScroll ?: 0)
            return
        }
        rebuildDirectory()
        val doc = library.documents[current.document]?.takeIf(GuideDocument::publiclyReadable)
        if (doc == null) {
            documentTitle = Component.translatable("gt_shanhai.ukn.unavailable").string
            resizeContent(0)
            return
        }
        contents.visible = true
        documentTitle = doc.title
        archiveNumber = doc.metadata["archive"] as? String ?: ""
        val theme = library.textTheme(doc, style.contrast)
        val missing = Component.translatable("gt_shanhai.ukn.unavailable").string
        val locale = Locale.forLanguageTag(requireNotNull(minecraft).languageManager.selected.replace('_', '-'))
        fun paragraph(node: GuideNode, graph: Boolean = false) {
            val heading = node.kind == GuideKind.HEADING
            val inset = if (heading || graph) 8 else 0
            val source = GuideRichContent.lower(node.forStandaloneReader(), RichStyle.EMPTY, null, theme, emptyMap(), "",
                missing, { part, action ->
                    part.semantics.annotations.firstNotNullOfOrNull { library.annotation(it.id) }
                        ?: action?.target?.let { expression -> link(expression, part.origin)?.let(library::preview)?.title }
                }) { expression -> link(expression, node.origin)?.let(library::preview)?.title }
            val block = NativeRichTextBlock.prepare(source.document,
                RichTextContext(locale, source.values, emptyMap()), font, (bodyWidth - inset * 2).coerceAtLeast(1),
                NativeRichTextBlock.Align.LEFT)
            if (heading) extent += 5
            rows += Row(extent, block, source, inset, heading, graph)
            extent += block.layout().height() + when {
                heading -> 9
                graph -> 5
                else -> 7
            }
        }
        fun appendNode(node: GuideNode) {
            val id = node.stableId()
            if (current.anchor != null && id == current.anchor) scroll = extent
            when (node.kind) {
                GuideKind.HEADING -> if (extent > 0 || node.plainText().trim() != doc.title ||
                    node.children.any { it.kind != GuideKind.TEXT }) paragraph(node)
                GuideKind.PARAGRAPH, GuideKind.CODE_BLOCK -> paragraph(node)
                GuideKind.COMPONENT -> {
                    val graph = id?.let(doc.graphs::get)
                    if (graph == null) node.children.forEach(::appendNode)
                    else {
                        graphParagraphs(doc, graph, { expression ->
                            link(expression, null)?.let(library::preview)?.title
                        }) { part, nodeId ->
                            if (nodeId != null) nodeOffsets[graph.id to nodeId] = extent
                            paragraph(part, graph = true)
                        }
                        // Leaves without their own row are shown on the first incoming branch.
                        for (edge in graph.edges) {
                            val source = nodeOffsets.getValue(graph.id to graph.nodes[edge.from].id)
                            nodeOffsets.putIfAbsent(graph.id to graph.nodes[edge.to].id, source)
                        }
                        extent += 4
                    }
                }
                GuideKind.ROW -> {
                    val cells = buildList {
                        node.children.forEachIndexed { index, cell ->
                            if (index > 0) add(GuideNode(GuideKind.TEXT, "   │   "))
                            add(cell)
                        }
                    }
                    paragraph(GuideNode(GuideKind.PARAGRAPH, children = cells))
                }
                else -> node.children.forEach(::appendNode)
            }
        }
        doc.body.forEach(::appendNode)
        resizeContent(savedScroll ?: scroll)
    }

    private data class Target(val destination: GuideDestination, val node: String? = null)

    private fun link(expression: String, origin: GuideResourceOrigin?) = resolve(expression, origin)?.destination

    private fun resolve(expression: String, origin: GuideResourceOrigin?): Target? {
        val current = destination ?: return null
        val link = runCatching { library.resolveLink(expression, current.document, origin?.resource) }
            .getOrNull() ?: return null
        val ref = link.reference
        if (ref.type != ResourceReference.Type.GRAPH_NODE && ref.type != ResourceReference.Type.FLOW_NODE)
            return link.destinations.firstOrNull()?.let { Target(it) }
        val id = ref.id?.takeIf { '/' in it.path } ?: return null
        val owner = GuideId(id.namespace, id.path.substringBeforeLast('/'))
        val doc = library.documents[owner]?.takeIf(GuideDocument::publiclyReadable) ?: return null
        val graph = doc.graphs[id.path.substringAfterLast('/')] ?: return null
        if (ref.fragment != null && graph.nodes.none { it.id == ref.fragment }) return null
        return Target(GuideDestination(owner, graph.id), ref.fragment)
    }


    private fun rebuildDirectory() {
        val focusedDocument = visibleDirectory.getOrNull(directoryButtons.indexOfFirst { it === focused })?.id
        if (focusedDocument != null) setFocused(null)
        directoryButtons.forEach(::removeWidget)
        directoryButtons.clear()
        val first = scroll / directoryRowHeight
        visibleDirectory = directory.asSequence().drop(first).take(directoryCapacity).toList()
        for ((i, document) in visibleDirectory.withIndex()) {
            val number = document.metadata["archive"] as? String ?: document.id.toString()
            directoryButtons += addRenderableWidget(style.row(top + i * directoryRowHeight, directoryRowHeight,
                document.title, number) {
                navigate(NexusRoute.Archive(GuideDestination(document.id)))
            })
        }
        if (focusedDocument != null) {
            val row = visibleDirectory.indexOfFirst { it.id == focusedDocument }
            setFocused(directoryButtons.getOrNull(row) ?: back)
        }
    }

    private fun annotation(x: Double, y: Double): GuideRichContent.Annotation? {
        if (x < left || x >= style.right || y < top || y >= top + bodyHeight) return null
        val local = y - top + scroll
        val row = rows.lastOrNull { it.offset <= local } ?: return null
        if (local >= row.offset + row.text.layout().height() || x < left + row.inset || x >= style.right - row.inset) return null
        val hit = row.text.layout().hitTest(x - left - row.inset, local - row.offset).orElse(null) ?: return null
        return row.source.annotations[hit.node().id()]
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (button == 0) {
            val mark = annotation(x, y)
            val target = mark?.action?.target?.let { resolve(it, mark.origin) }
            if (target != null) {
                val moved = navigate(NexusRoute.Archive(target.destination))
                val anchor = target.destination.anchor
                if (anchor != null && target.node != null) {
                    nodeOffsets[anchor to target.node]?.let {
                        scrollTo(it)
                        return true
                    }
                }
                if (moved) return true
            }
        }
        val previous = route
        val consumed = super.mouseClicked(x, y, button)
        if (previous != route && focused !in children()) setFocused(back)
        return consumed
    }

    private fun resizeContent(offset: Int) {
        if (route == NexusRoute.Home) {
            viewport.resize(directoryCapacity * directoryRowHeight.toDouble(), directory.size * directoryRowHeight.toDouble())
        } else viewport.resize(bodyHeight.toDouble(), extent.toDouble())
        bar.visible = maxScroll() > 0
        if (!bar.visible && focused === bar) setFocused(back)
        scrollTo(offset, force = true)
    }

    private fun maxScroll() = viewport.maxOffset().toInt()

    private fun scrollTo(offset: Int, force: Boolean = false) {
        val previous = scroll
        scroll = offset.coerceIn(0, maxScroll())
        viewport.scrollTo(scroll.toDouble())
        if (route == NexusRoute.Home && (force || previous / directoryRowHeight != scroll / directoryRowHeight))
            rebuildDirectory()
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        if (vertical == 0.0) return false
        val step = if (route == NexusRoute.Home) directoryRowHeight * 3 else 30
        scrollTo(scroll - (vertical * step).toInt())
        return true
    }

    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        style.background(g, height)
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        super.render(g, mouseX, mouseY, partial)
        if (route == NexusRoute.Home) {
            val first = scroll / directoryRowHeight
            val range = if (visibleDirectory.isEmpty()) "" else "${first + 1}–${first + visibleDirectory.size} / ${directory.size}"
            style.caption(g, documentTitle, range)
            if (directory.isEmpty()) g.drawString(font, Component.translatable("gt_shanhai.engineering.workbench.no_results"),
                left, top, style.muted)
            return
        }
        style.caption(g, documentTitle, archiveNumber)
        g.enableScissor(left, top, style.right, top + bodyHeight)
        try {
            for (row in rows) {
                val y = top + row.offset - scroll
                if (y >= top + bodyHeight + 4) break
                val bottom = y + row.text.layout().height()
                if (bottom + 4 <= top) continue
                if (row.heading) {
                    g.fill(left, y - 4, style.right, bottom + 4, 0xff203143.toInt())
                    g.fill(left, y - 4, left + 2, bottom + 4, style.accent)
                } else if (row.graph) g.fill(left, y - 3, left + 1, bottom + 2, style.muted)
                row.text.draw(g, left + row.inset, y, if (row.heading) style.accent else style.ink)
            }
        } finally { g.disableScissor() }
        annotation(mouseX.toDouble(), mouseY.toDouble())?.tooltip?.let {
            g.renderTooltip(font, font.split(Component.literal(it), 240), mouseX, mouseY)
        }
    }

    override fun onClose() {
        if (!traverse(true)) minecraft?.setScreen(parent)
    }

    override fun isPauseScreen() = false
}
