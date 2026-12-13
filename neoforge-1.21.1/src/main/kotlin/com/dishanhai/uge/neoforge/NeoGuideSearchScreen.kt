package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.gui.scaled.UiVerticalScrollBar
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideLibrary
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.concurrent.CompletableFuture
import kotlin.math.roundToInt

internal class NeoGuideSearchScreen(private val reader: NeoGuideScreen, private var library: GuideLibrary,
                                    private val document: GuideId?) :
    Screen(Component.translatable("gt_shanhai.engineering.workbench.search")) {
    private lateinit var style: NeoGuideStyle
    private lateinit var bar: UiVerticalScrollBar
    private val viewport = VerticalScroll()
    private val visibleRows get() = ((height - RESULTS_TOP - NeoGuideStyle.BOTTOM) / ROW_HEIGHT).coerceAtLeast(1)
    private val buttons = arrayListOf<Button>()
    private lateinit var field: UiTextField
    private var visible = emptyList<GuideLibrary.Result>()
    private var results = emptyList<GuideLibrary.Result>()
    private var firstRow = 0
    private var selected = 0
    private var dragSelection: Int? = null
    private var query = ""
    private var generation = 0
    private var due: Long? = null
    private var task: CompletableFuture<GuideLibrary.SearchResults>? = null
    private var failure = false

    override fun init() {
        style = NeoGuideStyle(font, width)
        addRenderableWidget(style.tool("gui.back", style.left, 44, action = ::onClose))
        field = UiTextField(font, Bounds(style.left + 49, 6, (style.span - 49).coerceAtLeast(1), 20), scope(),
            96, UiPreferences.configured())
        field.setHint(scope())
        field.setValue(query)
        field.setOnChange(::queue)
        field.setOnSubmit { results.getOrNull(selected)?.let(::open) }
        addRenderableWidget(field)
        bar = addRenderableWidget(UiVerticalScrollBar(Bounds(style.right + 3, RESULTS_TOP, 5, visibleRows * ROW_HEIGHT),
            title, viewport, 1.0) {
            // UUK restores the offset on cancellation. Keep the matching selection until release.
            if (viewport.dragging() && dragSelection == null) dragSelection = selected
            scrollTo(viewport.offset().roundToInt(), dragSelection ?: selected)
            if (!viewport.dragging()) dragSelection = null
        })
        if (query.isBlank()) results = suggestions()
        resizeResults()
    }

    override fun setInitialFocus() {
        setInitialFocus(field)
    }

    override fun setFocused(listener: GuiEventListener?) {
        if (focused === listener) return
        super.setFocused(listener)
        val row = buttons.indexOfFirst { it === listener }
        if (row >= 0) selected = firstRow + row
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (button == 0) dragSelection = null
        return super.mouseReleased(x, y, button)
    }

    private fun scope(): Component = document?.let { library.preview(GuideDestination(it)) }?.let {
        Component.translatable("gt_shanhai.ukn.navigation.find_in", it.title)
    } ?: Component.translatable("key.gt_shanhai.ukn_search")

    private fun suggestions(): List<GuideLibrary.Result> {
        if (document == null) return library.documents.values.asSequence().filter { it.publiclyReadable }
            .sortedWith(compareBy({ it.title }, { it.id })).mapNotNull { library.preview(GuideDestination(it.id)) }.toList()
        val doc = library.documents[document]?.takeIf { it.publiclyReadable } ?: return emptyList()
        return (doc.headings.map { it.anchor } + doc.graphs.keys)
            .mapNotNull { library.preview(GuideDestination(document, it)) }
    }

    private fun queue(value: String) {
        query = value
        generation++
        task?.cancel(false)
        task = null
        firstRow = 0
        selected = 0
        results = if (query.isBlank()) suggestions() else emptyList()
        failure = false
        due = if (query.isBlank()) null else Util.getMillis() + 125
        resizeResults()
    }

    override fun tick() {
        val latest = GuideNeoForge.Resources.build?.library
        if (latest != null && latest !== library) {
            library = latest
            field.message = scope()
            field.setHint(scope())
            queue(query)
        }
        if (due?.let { Util.getMillis() >= it } != true) return
        due = null
        val client = minecraft ?: return
        val ticket = generation
        val input = query
        val snapshot = library
        val work = CompletableFuture.supplyAsync({
            snapshot.searchPublic(input, documents = document?.let(::setOf))
        }, Util.backgroundExecutor())
        task = work
        work.whenCompleteAsync({ matches, error ->
            if (ticket == generation && client.screen === this && GuideNeoForge.Resources.build?.library === snapshot) {
                task = null
                failure = error != null
                results = matches?.hits.orEmpty()
                resizeResults()
            }
        }, client)
    }

    private fun resizeResults() {
        dragSelection = null
        viewport.resize(visibleRows.toDouble(), results.size.toDouble())
        bar.visible = viewport.maxOffset() > 0
        if (!bar.visible && focused === bar) setFocused(field)
        firstRow = firstRow.coerceIn(0, viewport.maxOffset().toInt())
        if (selected >= firstRow + visibleRows) firstRow = selected - visibleRows + 1
        viewport.scrollTo(firstRow.toDouble())
        rebuildRows()
    }

    private fun scrollTo(row: Int, preferred: Int = selected) {
        val start = row.coerceIn(0, viewport.maxOffset().toInt())
        if (start == firstRow) return
        firstRow = start
        selected = preferred.coerceIn(firstRow, firstRow + visibleRows - 1)
        viewport.scrollTo(firstRow.toDouble())
        rebuildRows()
    }

    private fun moveSelection(delta: Int, page: Boolean = false) {
        if (results.isEmpty()) return
        val next = (selected + delta).coerceIn(0, results.lastIndex)
        if (selected == next) return
        selected = next
        firstRow = if (page) (firstRow + delta).coerceIn(0, viewport.maxOffset().toInt())
            else firstRow.coerceIn((selected - visibleRows + 1).coerceAtLeast(0), selected)
        viewport.scrollTo(firstRow.toDouble())
        rebuildRows()
        minecraft?.narrator?.sayNow(buttons[selected - firstRow].message)
    }

    private fun rebuildRows() {
        val focusedResult = visible.getOrNull(buttons.indexOfFirst { it === focused })
        if (focusedResult != null) setFocused(null)
        buttons.forEach(::removeWidget)
        buttons.clear()
        visible = results.drop(firstRow).take(visibleRows)
        visible.forEachIndexed { index, result ->
            val doc = library.documents.getValue(result.id)
            val number = when {
                result.anchor in doc.graphs -> {
                    val graph = Component.translatable("gt_shanhai.ukn.navigation.graph").string
                    if (document == null) "$graph · ${doc.title}" else graph
                }
                document != null -> Component.translatable("gt_shanhai.ukn.navigation.section").string
                result.anchor.isNotEmpty() -> doc.title
                else -> doc.metadata["archive"] as? String ?: ""
            }
            val excerpt = if (result.anchor.isEmpty() && result.excerpt.isBlank()) {
                doc.metadata["subtitle"] as? String ?: doc.headings.firstNotNullOfOrNull {
                    library.preview(GuideDestination(doc.id, it.anchor))?.excerpt?.takeIf(String::isNotBlank)
                }.orEmpty()
            } else result.excerpt
            buttons += addRenderableWidget(style.row(RESULTS_TOP + index * ROW_HEIGHT, ROW_HEIGHT,
                result.title, number, excerpt.replace(WHITESPACE, " ").trim(), { index + firstRow == selected }) { open(result) })
        }
        if (focusedResult != null) {
            val row = visible.indexOfFirst { it.id == focusedResult.id && it.anchor == focusedResult.anchor }
            setFocused(buttons.getOrNull(row) ?: field)
        }
    }

    private fun open(result: GuideLibrary.Result) {
        val destination = GuideDestination(result.id, result.anchor.ifBlank { null })
        if (!library.canOpen(destination)) return
        reader.selectSearchResult(destination)
        onClose()
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        if (y < RESULTS_TOP || vertical == 0.0 || results.size <= visibleRows) return super.mouseScrolled(x, y, horizontal, vertical)
        scrollTo(firstRow + if (vertical > 0) -1 else 1)
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_ESCAPE && viewport.dragging()) {
            bar.keyPressed(key, scanCode, modifiers)
            setDragging(false)
            setFocused(field)
            return true
        }
        if (focused === field && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            moveSelection(if (key == GLFW.GLFW_KEY_UP) -1 else 1)
            return true
        }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_PAGE_UP) {
            if (focused !== field) setFocused(field)
            moveSelection(if (key == GLFW.GLFW_KEY_PAGE_DOWN) visibleRows else -visibleRows, page = true)
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        style.background(g, height)
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        super.render(g, mouseX, mouseY, partial)
        val heading = if (query.isNotBlank()) scope() else Component.translatable(
            if (document == null) "gt_shanhai.ukn.navigation.knowledge" else "gt_shanhai.ukn.navigation.contents")
        val count = if (results.isEmpty()) "" else "${selected + 1} / ${results.size}"
        style.caption(g, heading.string, count)
        if (visible.isEmpty()) {
            val key = when {
                failure -> "gt_shanhai.ukn.unavailable"
                due != null || task != null -> "gt_shanhai.ukn.searching"
                else -> "gt_shanhai.engineering.workbench.no_results"
            }
            g.drawString(font, Component.translatable(key), style.left, RESULTS_TOP, style.muted)
        }
    }

    override fun removed() {
        generation++
        task?.cancel(false)
        task = null
    }

    override fun onClose() { minecraft?.setScreen(reader) }

    override fun isPauseScreen() = false

    companion object {
        private const val RESULTS_TOP = NeoGuideStyle.TOP
        private const val ROW_HEIGHT = 32
        private val WHITESPACE = Regex("\\s+")
    }
}
