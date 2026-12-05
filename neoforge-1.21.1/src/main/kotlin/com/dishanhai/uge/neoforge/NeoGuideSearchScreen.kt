package com.dishanhai.uge.neoforge

import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideLibrary
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.concurrent.CompletableFuture

internal class NeoGuideSearchScreen(private val reader: NeoGuideScreen, private var library: GuideLibrary,
                                    private val document: GuideId?) :
    Screen(Component.translatable("gt_shanhai.engineering.workbench.search")) {
    private val left get() = (width / 18).coerceIn(8, 60)
    private val span get() = (width - left * 2).coerceAtLeast(1)
    private val visibleRows get() = ((height - RESULTS_TOP - 7) / ROW_HEIGHT).coerceAtLeast(1)
    private val buttons = arrayListOf<Button>()
    private lateinit var field: UiTextField
    private var visible = emptyList<GuideLibrary.Result>()
    private var results = emptyList<GuideLibrary.Result>()
    private var firstRow = 0
    private var query = ""
    private var generation = 0
    private var due: Long? = null
    private var task: CompletableFuture<GuideLibrary.SearchResults>? = null
    private var failure = false

    override fun init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.back")) { onClose() }
            .bounds(left, 8, 50, 20).build())
        field = UiTextField(font, Bounds(left + 54, 8, (span - 54).coerceAtLeast(1), 20), title,
            96, UiPreferences.configured())
        field.setHint(title)
        field.setValue(query)
        field.setOnChange(::queue)
        field.setOnSubmit { visible.firstOrNull()?.let(::open) }
        addRenderableWidget(field)
        setInitialFocus(field)
        rebuildRows()
    }

    private fun queue(value: String) {
        query = value
        generation++
        task?.cancel(false)
        task = null
        firstRow = 0
        results = emptyList()
        failure = false
        due = if (query.isBlank()) null else Util.getMillis() + 125
        rebuildRows()
    }

    override fun tick() {
        val latest = GuideNeoForge.Resources.build?.library
        if (latest != null && latest !== library) {
            library = latest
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
                rebuildRows()
            }
        }, client)
    }

    private fun rebuildRows() {
        val focusedResult = visible.getOrNull(buttons.indexOfFirst { it === focused })
        if (focusedResult != null) setFocused(null)
        buttons.forEach(::removeWidget)
        buttons.clear()
        firstRow = firstRow.coerceIn(0, (results.size - visibleRows).coerceAtLeast(0))
        visible = results.drop(firstRow).take(visibleRows)
        visible.forEachIndexed { index, result ->
            val label = font.plainSubstrByWidth(result.title, (span - 10).coerceAtLeast(1))
            buttons += addRenderableWidget(Button.builder(Component.literal(label)) { open(result) }
                .bounds(left, RESULTS_TOP + index * ROW_HEIGHT, span, 19).build())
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
        firstRow += if (vertical > 0) -1 else 1
        rebuildRows()
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_PAGE_UP) {
            firstRow += if (key == GLFW.GLFW_KEY_PAGE_DOWN) visibleRows else -visibleRows
            rebuildRows()
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xff0b1725.toInt())
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        super.render(g, mouseX, mouseY, partial)
        val scope = document?.let { library.preview(GuideDestination(it)) }?.title
        if (scope != null) g.drawString(font, font.plainSubstrByWidth(scope, span), left, 37, 0xffd0eaff.toInt())
        if (visible.isEmpty() && query.isNotBlank()) {
            val key = when {
                failure -> "gt_shanhai.ukn.unavailable"
                due != null || task != null -> "gt_shanhai.ukn.searching"
                else -> "gt_shanhai.engineering.workbench.no_results"
            }
            g.drawString(font, Component.translatable(key), left, RESULTS_TOP, 0xffd0eaff.toInt())
        }
        visible.forEachIndexed { index, result ->
            val number = library.documents[result.id]?.metadata?.get("archive") as? String ?: result.id.toString()
            val summary = listOf(number, result.excerpt).filter(String::isNotBlank).joinToString(" · ")
            g.drawString(font, font.plainSubstrByWidth(summary, (span - 8).coerceAtLeast(1)), left + 4,
                RESULTS_TOP + index * ROW_HEIGHT + 22, 0xff9db8cc.toInt())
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
        private const val RESULTS_TOP = 53
        private const val ROW_HEIGHT = 35
    }
}
