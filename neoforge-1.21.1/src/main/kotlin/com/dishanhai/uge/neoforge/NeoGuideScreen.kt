package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext
import com.dishanhai.uge.*
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.Locale

internal class NeoGuideScreen(private val parent: Screen?, private var library: GuideLibrary,
                              private var route: NexusRoute) :
    Screen(Component.translatable("gt_shanhai.ukn.title")) {
    private data class Row(val offset: Int, val text: NativeRichTextBlock, val source: GuideRichContent)
    private val rows = mutableListOf<Row>()
    private val router = NexusRouter<Int>()
    private val destination get() = (route as? NexusRoute.Archive)?.destination
    private lateinit var back: Button
    private lateinit var home: Button
    private lateinit var forward: Button
    private var directory = emptyList<GuideDocument>()
    private var visibleDirectory = emptyList<GuideDocument>()
    private val directoryButtons = arrayListOf<Button>()
    private var scroll = 0
    private var restoreScroll: Int? = null
    private var extent = 0
    private var documentTitle = ""
    private val left get() = (width / 18).coerceIn(8, 60)
    private val top = 49
    private val bodyWidth get() = (width - left * 2).coerceAtLeast(1)
    private val directoryRowHeight = 24
    private val directoryCapacity get() = ((height - top - 5) / directoryRowHeight).coerceAtLeast(1)

    override fun init() {
        back = addRenderableWidget(Button.builder(Component.translatable("gui.back")) { onClose() }
            .bounds(left, 8, 45, 20).build())
        forward = addRenderableWidget(Button.builder(Component.literal("›")) { traverse(false) }
            .tooltip(Tooltip.create(Component.translatable("gt_shanhai.ukn.navigation.forward")))
            .bounds(left + 49, 8, 20, 20).build())
        home = addRenderableWidget(Button.builder(Component.literal("⌂")) { navigate(NexusRoute.Home) }
            .tooltip(Tooltip.create(Component.translatable("gt_shanhai.ukn.workspace.home")))
            .bounds(left + 73, 8, 20, 20).build())
        addRenderableWidget(Button.builder(Component.translatable("gt_shanhai.engineering.workbench.search")) { search(null) }
            .bounds(left + 97, 8, minOf(76, (bodyWidth - 97).coerceAtLeast(1)), 20).build())
        refreshLibrary()
        layout(restoreScroll)
        restoreScroll = null
    }

    override fun resize(client: Minecraft, width: Int, height: Int) {
        restoreScroll = scroll
        super.resize(client, width, height)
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
        if ((modifiers and GLFW.GLFW_MOD_ALT) != 0) {
            if (key == GLFW.GLFW_KEY_LEFT) return traverse(true)
            if (key == GLFW.GLFW_KEY_RIGHT) return traverse(false)
        }
        if (hasControlDown() && (key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_K)) {
            search(if (key == GLFW.GLFW_KEY_F) destination?.document else null)
            return true
        }
        val nextScroll = when (key) {
            GLFW.GLFW_KEY_PAGE_UP -> scroll - (height - top - directoryRowHeight).coerceAtLeast(directoryRowHeight)
            GLFW.GLFW_KEY_PAGE_DOWN -> scroll + (height - top - directoryRowHeight).coerceAtLeast(directoryRowHeight)
            GLFW.GLFW_KEY_HOME -> 0
            GLFW.GLFW_KEY_END -> maxScroll()
            else -> return super.keyPressed(key, scanCode, modifiers)
        }
        scrollTo(nextScroll)
        return true
    }

    private fun layout(savedScroll: Int? = null) {
        rows.clear()
        directory = emptyList()
        extent = 0
        scroll = 0
        forward.active = router.canGoForward
        home.active = route != NexusRoute.Home
        val current = destination
        if (current == null) {
            documentTitle = Component.translatable("gt_shanhai.ukn.workspace.home").string
            directory = library.documents.values.filter(GuideDocument::publiclyReadable)
                .sortedWith(compareBy<GuideDocument> { it.title }.thenBy { it.id })
            scrollTo(savedScroll ?: 0)
            return
        }
        rebuildDirectory()
        val doc = library.documents[current.document]?.takeIf(GuideDocument::publiclyReadable)
        if (doc == null) {
            documentTitle = Component.translatable("gt_shanhai.ukn.unavailable").string
            return
        }
        documentTitle = doc.title
        val theme = library.textTheme(doc, false)
        fun add(node: GuideNode) {
            if (current.anchor != null && node.stableId() == current.anchor) scroll = extent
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
        scrollTo(savedScroll ?: scroll)
    }

    private fun link(expression: String, origin: GuideResourceOrigin?): GuideDestination? {
        val current = destination ?: return null
        return runCatching { library.resolveLink(expression, current.document, origin?.resource).destinations.firstOrNull() }
            .getOrNull()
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
            val label = Component.literal(document.title)
            directoryButtons += addRenderableWidget(Button.builder(label) {
                navigate(NexusRoute.Archive(GuideDestination(document.id)))
            }.tooltip(Tooltip.create(Component.literal(number)))
                .bounds(left, top + i * directoryRowHeight, bodyWidth, directoryRowHeight - 4).build())
        }
        if (focusedDocument != null) {
            val row = visibleDirectory.indexOfFirst { it.id == focusedDocument }
            setFocused(directoryButtons.getOrNull(row) ?: back)
        }
    }

    private fun annotation(x: Double, y: Double): GuideRichContent.Annotation? {
        if (x < left || x >= left + bodyWidth || y < top || y >= height - 5) return null
        val local = y - top + scroll
        val row = rows.lastOrNull { it.offset <= local } ?: return null
        val hit = row.text.layout().hitTest(x - left, local - row.offset).orElse(null) ?: return null
        return row.source.annotations[hit.node().id()]
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (button == 0) {
            val mark = annotation(x, y)
            val target = mark?.action?.target?.let { link(it, mark.origin) }
            if (target != null && navigate(NexusRoute.Archive(target))) return true
        }
        return super.mouseClicked(x, y, button)
    }

    private fun maxScroll() = if (route == NexusRoute.Home) {
        (directory.size - directoryCapacity).coerceAtLeast(0) * directoryRowHeight
    } else (extent - (height - top - 5)).coerceAtLeast(0)

    private fun scrollTo(offset: Int) {
        scroll = offset.coerceIn(0, maxScroll())
        if (route == NexusRoute.Home) rebuildDirectory()
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        if (vertical == 0.0) return false
        val step = if (route == NexusRoute.Home) directoryRowHeight * 3 else 30
        scrollTo(scroll - (vertical * step).toInt())
        return true
    }

    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xff0b1725.toInt())
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        super.render(g, mouseX, mouseY, partial)
        g.drawString(font, font.plainSubstrByWidth(documentTitle, bodyWidth), left, 33, 0xffd0eaff.toInt())
        if (route == NexusRoute.Home) {
            if (directory.isEmpty()) g.drawString(font, Component.translatable("gt_shanhai.engineering.workbench.no_results"),
                left, top, 0xff9db8cc.toInt())
            return
        }
        g.enableScissor(left, top, (width - left).coerceAtLeast(left), (height - 5).coerceAtLeast(top))
        try {
            for (row in rows) {
                val y = top + row.offset - scroll
                if (y >= height) break
                if (y + row.text.layout().height() > top) row.text.draw(g, left, y, 0xffd0eaff.toInt())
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
