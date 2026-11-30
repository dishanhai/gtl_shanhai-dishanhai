package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.api.structure.GTStructureNative
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess.text
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchArea
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.uge.GraphDocument
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideKind
import com.dishanhai.uge.GuideNode
import com.dishanhai.uge.GuideRichContent
import com.dishanhai.uge.GuideTextTheme
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.fml.loading.FMLPaths
import java.util.concurrent.CompletableFuture
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal class KnowledgeGraphScreen(
    private val document: GuideId,
    private val state: State,
    private val sharedSelection: () -> String?,
    private val selectAnchor: (String) -> Unit,
    private val goToAnchor: (String) -> Unit,
    private val annotation: (GraphDocument.Node) -> String? = { null },
    private val openAnnotation: (GraphDocument.Node) -> Unit = {}
) : KnowledgeComponentScreen(Component.literal(state.graph.title)), GuideContextApi.HoverTarget {
    class State(val graph: GraphDocument) {
        var radial = graph.layout == GraphDocument.Layout.RADIAL
        var inspector = true
        val layout get() = layouts.getOrPut(graph) { mutableMapOf() }.getOrPut(radial) {
            val radialLayout = radial
            CompletableFuture.supplyAsync({
                val edges = IntArray(graph.edges.size * 2)
                graph.edges.forEachIndexed { i, edge ->
                    edges[i * 2] = edge.from
                    edges[i * 2 + 1] = edge.to
                }
                GTStructureNative.guideGraphLayout(FMLPaths.GAMEDIR.get().resolve("cache/gt_shanhai/structures/native"),
                    graph.nodes.size, edges, radialLayout)
            }, Util.backgroundExecutor())
        }
        val folded = mutableSetOf<Int>()
        var selected = -1
        var centerX = 0.0
        var centerY = 0.0
        var zoom = 1.0
        var fitted = false
        var full = false
        var query = ""

        companion object {
            private val layouts = java.util.WeakHashMap<GraphDocument, MutableMap<Boolean, CompletableFuture<FloatArray?>>>()
        }
    }

    private val graph get() = state.graph
    override var full: Boolean
        get() = state.full
        set(value) { state.full = value }
    private var geometry: FloatArray? = null
    private var visible = BooleanArray(graph.nodes.size) { true }
    private val opacity = Array(graph.nodes.size) { Spring(Spring.STAGGER) }
    private val amount = FloatArray(graph.nodes.size)
    private val outgoing = graph.edges.groupBy(GraphDocument.Edge::from)
    private val roots = graph.nodes.indices - graph.edges.map(GraphDocument.Edge::to).toSet()
    private var view = ResearchArea(0.0, 0.0, 0.0, 0.0)
    private var dragging = false
    private var moved = false
    private var lastClick = 0L
    private var lastNode = -1
    private var link: ArchiveButton? = null
    private var connections: ArchiveButton? = null
    private data class NodeLabel(val width: Int, val folded: Boolean, val block: NativeRichTextBlock)
    private val labels = arrayOfNulls<NodeLabel>(graph.nodes.size)
    private var labelLibrary = GuideResources.library
    private var contrast = false
    private var labelTheme: GuideTextTheme? = null
    private val zoomKey = "$document#${graph.id}="
    private var zoomToSave: Double? = null
    private var zoomSaveDue = 0L
    private val hasInspector get() = state.inspector && full && width >= 478

    override fun init() {
        val margin = if (state.full) 5 else (width / 24).coerceIn(9, 40)
        val tools = if (graph.layout == GraphDocument.Layout.RADIAL) 7 else 6
        val tool = minOf(22, ((width - margin * 2) / tools).coerceAtLeast(12))
        view = ResearchArea(margin.toDouble(), 49.0, (width - margin - if (hasInspector) 148 else 0).toDouble(),
            (height - 27).coerceAtLeast(50).toDouble())
        fun button(index: Int, label: Component, icon: String, action: () -> Unit) =
            addRenderableWidget(D.button(font, margin + index * tool, 25, tool - 2, 19, label, "ukn_$icon", action))
        button(0, text("graph.fit"), "workspace") {
            if (fit()) scheduleZoomSave(null)
        }
        button(1, text(if (full) "graph.window" else "graph.fullscreen"), "fullscreen") { toggleFullscreen() }
        link = button(2, text("graph.read"), "document", ::readSelection)
        connections = button(3, KnowledgeConnectionsScreen.text("title"), "mindmap") {
            graph.nodes.getOrNull(state.selected)?.takeIf { annotation(it) != null }?.let(openAnnotation)
        }
        button(4, Component.translatable("gui.back"), "close", ::onClose)
        if (full && width >= 478) button(5, text("navigation.inspector"), "contents") {
            state.inspector = !state.inspector; rebuildWidgets()
        }
        if (graph.layout == GraphDocument.Layout.RADIAL) button(6,
            text(if (state.radial) "graph.layout.tree" else "graph.layout.radial"), "space") {
            state.radial = !state.radial
            state.fitted = false
            rebuildWidgets()
        }
        if (width >= 200) addRenderableWidget(D.field(font, width / 2, 5, width / 2 - margin, 17,
            text("graph.search")).also {
            it.value = state.query
            it.setOnChange { state.query = it }
        })
        sharedSelection()?.let { anchor ->
            val index = graph.nodes.indexOfFirst { it.anchor == anchor }
            if (index >= 0) state.selected = index
        }
        updateVisible()
    }

    private fun updateVisible() {
        if (state.folded.isEmpty()) {
            visible.fill(true)
            return
        }
        // Folding follows reachable graph paths. A node with another expanded parent remains visible.
        visible.fill(false)
        val queue = ArrayDeque((roots.ifEmpty { listOf(0) }))
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (visible[node]) continue
            visible[node] = true
            if (node !in state.folded) outgoing[node]?.forEach { queue.add(it.to) }
        }
    }

    private fun layout() = state.layout.let { if (it.isDone && !it.isCompletedExceptionally) it.getNow(null) else null }

    private fun fit(storedZoom: Double? = null): Boolean {
        val points = geometry ?: return false
        val included = graph.nodes.indices.filter { visible[it] }
        val xs = included.map { points[it * 2].toDouble() }
        val ys = included.map { points[it * 2 + 1].toDouble() }
        val left = xs.min()
        val right = xs.max()
        val top = ys.min()
        val bottom = ys.max()
        state.centerX = (left + right) / 2
        state.centerY = (top + bottom) / 2
        state.zoom = storedZoom ?: minOf((view.width - 9.0) / (right - left + 143),
            (view.height - 9.0) / (bottom - top + 44)).coerceIn(MIN_ZOOM, 1.6)
        state.fitted = true
        return true
    }

    private fun storedZoom() = Config.knowledgeGraphZooms().firstOrNull { it.startsWith(zoomKey) }
        ?.removePrefix(zoomKey)?.toDoubleOrNull()?.takeIf { it in MIN_ZOOM..MAX_ZOOM }

    private fun scheduleZoomSave(zoom: Double?) {
        zoomToSave = zoom
        zoomSaveDue = Util.getMillis() + ZOOM_SAVE_DELAY
    }

    private fun saveZoom() {
        if (zoomSaveDue == 0L) return
        zoomSaveDue = 0L
        val saved = Config.knowledgeGraphZooms()
        val otherGraphs = saved.filterNot { it.startsWith(zoomKey) }
        val updated = (listOfNotNull(zoomToSave?.let { zoomKey + it }) + otherGraphs).take(128)
        if (updated != saved) Config.knowledgeGraphZooms(updated)
    }

    override fun tick() {
        if (zoomSaveDue != 0L && Util.getMillis() >= zoomSaveDue) saveZoom()
    }

    private fun screenX(value: Float) = view.left + view.width * .5 + (value - state.centerX) * state.zoom
    private fun screenY(value: Float) = view.top + view.height * .5 + (value - state.centerY) * state.zoom
    private fun halfWidth() = (62 * state.zoom).coerceIn(9.0, 120.0)
    private fun halfHeight() = (13 * state.zoom).coerceIn(6.0, 22.0)

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val left = view.left.toInt()
        val top = view.top.toInt()
        val right = view.right.toInt()
        val bottom = view.bottom.toInt()
        g.fill(0, 0, width, height, if (full) D.SPACE else D.alpha(D.SPACE, .94f))
        g.fill(0, 0, width, 46, D.HEADER)
        D.label(g, font, title, left, 9, width / 2 - left - 4, D.TEXT, 1.08f)
        D.box(g, left, top, right - left, bottom - top, D.WELL, D.LINE, 5f)
        geometry = layout()
        val points = geometry
        if (points != null) {
            if (!state.fitted) fit(storedZoom())
            drawGraph(g, points, hit(mouseX.toDouble(), mouseY.toDouble()))
        } else g.drawCenteredString(font, text(if (state.layout.isDone) "graph.native_unavailable" else "graph.loading"),
            width / 2, (top + bottom) / 2, 0xffaac0d4.toInt())
        link?.active = graph.nodes.getOrNull(state.selected)?.anchor != null
        val selectedNode = graph.nodes.getOrNull(state.selected)
        connections?.active = selectedNode?.let(annotation) != null
        if (hasInspector) {
            val panelLeft = right + 7
            val span = width - panelLeft - 7
            D.box(g, panelLeft, top, span, bottom - top, D.HEADER, D.LINE, 5f)
            D.label(g, font, text("navigation.inspector"), panelLeft + 7, top + 8, span - 14, D.CYAN)
            if (selectedNode != null) {
                val content = listOfNotNull(selectedNode.title, annotation(selectedNode)).joinToString("\n")
                val maxLines = ((bottom - top - 29) / 11).coerceAtLeast(0)
                font.split(Component.literal(content), span - 14).take(maxLines).forEachIndexed { i, line ->
                    g.drawString(font, line, panelLeft + 7, top + 24 + i * 11, D.BODY, false)
                }
            }
        }
        val selected = selectedNode?.title
        val footer = selected?.let { Component.literal(it) } ?: text("graph.controls")
        val stats = text("graph.stats", visible.count { it }, (state.zoom * 100).roundToInt())
        val statsWidth = font.width(stats)
        D.label(g, font, footer, left, bottom + 7, right - left - statsWidth - 8, D.BODY)
        D.label(g, font, stats, right - statsWidth, bottom + 7, statsWidth, D.MUTED)
        super.render(g, mouseX, mouseY, partialTick)
        val hovered = graph.nodes.getOrNull(hit(mouseX.toDouble(), mouseY.toDouble()))
        if (hovered != null) {
            val description = annotation(hovered)
            if (description != null || font.width(hovered.title) > 2 * halfWidth() - 8) {
                g.renderTooltip(font, font.split(Component.literal(listOfNotNull(hovered.title, description).joinToString("\n")),
                    235), mouseX, mouseY)
            }
        }
    }

    private fun drawGraph(g: GuiGraphics, points: FloatArray, hover: Int) {
        val library = GuideResources.library
        val highContrast = UiPreferences.configured().highContrast()
        if (labelLibrary !== library || contrast != highContrast || labelTheme == null) {
            labels.fill(null)
            labelLibrary = library
            contrast = highContrast
            labelTheme = library.documents[document]?.let { library.textTheme(it, highContrast) } ?: GuideTextTheme.EMPTY
        }
        val labelHalf = halfWidth()
        val heightHalf = halfHeight()
        val now = D.now()
        val reduced = D.reduced()
        for (index in amount.indices) {
            val target = if (visible[index]) 1f else 0f
            val track = opacity[index]
            if (reduced) track.snap(target)
            else {
                if (track.target() != target) track.setTarget(target, now)
                if (!track.settled()) track.update(now)
            }
            amount[index] = track.value().coerceIn(0f, 1f)
        }
        g.enableScissor(view.left.toInt() + 1, view.top.toInt() + 1, view.right.toInt() - 1, view.bottom.toInt() - 1)
        val ink = ResearchInk(g)
        val labels = mutableListOf<Triple<String, Double, Double>>()
        for (edge in graph.edges) {
            val reveal = minOf(amount[edge.from], amount[edge.to])
            if (reveal < .015f || edge.from in state.folded && visible[edge.to]) continue
            val fx = screenX(points[edge.from * 2])
            val fy = screenY(points[edge.from * 2 + 1])
            val tx = screenX(points[edge.to * 2])
            val ty = screenY(points[edge.to * 2 + 1])
            val dx = tx - fx
            val dy = ty - fy
            val fraction = maxOf(abs(dx) / labelHalf, abs(dy) / heightHalf)
            if (fraction <= 2) continue
            val inset = 1 / fraction
            val end = 1 - inset
            val highlighted = edge.from == state.selected || edge.to == state.selected
            val condition = graph.nodes[edge.from].decision
            val color = D.alpha(when {
                highlighted -> D.CYAN
                condition || graph.id == "stellar_operation" -> D.GOLD
                graph.id == "stellar_power" -> D.CYAN
                else -> 0xff6486a3.toInt()
            }, reveal * if (highlighted) 1f else .65f)
            val startX = fx + dx * inset
            val startY = fy + dy * inset
            val endX = fx + dx * end
            val endY = fy + dy * end
            val bend = (endX - startX) * .54
            var lastX = startX
            var lastY = startY
            val segments = if (state.zoom < .4) 4 else 8
            for (step in 1..segments) {
                val t = step.toDouble() / segments * reveal
                val u = 1 - t
                val x = u * u * u * startX + 3 * u * u * t * (startX + bend) +
                    3 * u * t * t * (endX - bend) + t * t * t * endX
                val y = startY + (endY - startY) * t * t * (3 - 2 * t)
                if (!condition || step % 2 == 0) ink.edge(view, lastX, lastY, x, y, color,
                    if (highlighted) 1.7 else .9, false)
                if (step == segments && reveal > .95f && graph.layout == GraphDocument.Layout.LAYERED)
                    ink.arrow(x, y, x - lastX, y - lastY, color)
                lastX = x
                lastY = y
            }
            if (reveal > .9f && edge.label.isNotBlank() && state.zoom >= .48 && view.contains((fx + tx) / 2, (fy + ty) / 2))
                labels += Triple(edge.label, (fx + tx) / 2, (fy + ty) / 2)
        }
        g.flush()
        labels.forEach { (label, x, y) -> g.drawCenteredString(font, label, x.roundToInt(), y.roundToInt() - 10, 0xffc4d4df.toInt()) }
        for ((index, node) in graph.nodes.withIndex()) {
            val reveal = amount[index]
            if (reveal < .015f) continue
            val x = screenX(points[index * 2])
            val y = screenY(points[index * 2 + 1])
            if (x + labelHalf < view.left || x - labelHalf > view.right ||
                y + heightHalf < view.top || y - heightHalf > view.bottom) continue
            val left = (x - labelHalf).roundToInt()
            val top = (y - heightHalf).roundToInt()
            val w = (2 * labelHalf).roundToInt()
            val h = (2 * heightHalf).roundToInt()
            val searchMatch = state.query.isNotBlank() && node.title.contains(state.query.trim(), ignoreCase = true)
            val root = index in roots
            val accent = when {
                state.selected == index || searchMatch -> 0xff8cdff1.toInt()
                hover == index -> 0xffc4d8ee.toInt()
                node.decision -> 0xffc8a068.toInt()
                root -> D.GOLD
                else -> 0xff547996.toInt()
            }
            D.box(g, left, top, w, h, D.alpha(if (root) D.PANEL else D.HEADER, reveal), D.alpha(accent, reveal),
                if (root) 5f else 3f)
            if (w >= 42) drawNodeLabel(g, index, node, left, top, w, h, reveal)
            else if (w >= 16) g.fill(x.roundToInt() - 1, y.roundToInt() - 1, x.roundToInt() + 2, y.roundToInt() + 2,
                D.alpha(accent, reveal))
        }
        g.disableScissor()
    }

    private fun drawNodeLabel(g: GuiGraphics, index: Int, node: GraphDocument.Node, x: Int, y: Int, width: Int, height: Int,
                              opacity: Float) {
        val folded = index in state.folded
        val cached = labels[index]
        val block = if (cached != null && cached.width == width && cached.folded == folded) cached.block else {
            val source = node.richLabel ?: GuideNode(GuideKind.TEXT, node.title)
            val content = GuideRichContent.lower(source, RichStyle.EMPTY, null, labelTheme ?: GuideTextTheme.EMPTY, emptyMap(),
                if (folded) "+ " else "", "") { null }
            NativeRichTextBlock.prepare(content.document, null, font, width - 8, NativeRichTextBlock.Align.CENTER)
                .also { labels[index] = NodeLabel(width, folded, it) }
        }
        val count = minOf(block.layout().lines().size, (height - 4) / font.lineHeight)
        val ink = D.alpha(if (node.decision) 0xfff2d6a9.toInt() else D.TEXT, opacity)
        g.enableScissor(x + 4, y + 1, x + width - 4, y + height - 1)
        try {
            val top = y + (height - count * font.lineHeight) / 2
            repeat(count) { block.drawLine(g, it, x + 4, top + it * font.lineHeight, ink) }
        } finally {
            g.disableScissor()
        }
    }

    private fun hit(x: Double, y: Double): Int {
        val points = geometry ?: return -1
        if (!view.contains(x, y)) return -1
        return graph.nodes.indices.reversed().firstOrNull { visible[it] && amount[it] >= .1f &&
            abs(screenX(points[it * 2]) - x) <= halfWidth() && abs(screenY(points[it * 2 + 1]) - y) <= halfHeight() } ?: -1
    }

    override fun hoveredKnowledge(x: Int, y: Int): GuideContextApi.Target? {
        val node = graph.nodes.getOrNull(hit(x.toDouble(), y.toDouble())) ?: return null
        val semantic = node.anchor ?: node.id
        val id = runCatching { GuideId(document.namespace, "${document.path}/$semantic") }.getOrNull()
        return GuideContextApi.Target(Component.literal(node.title),
            id?.let { setOf(ContextKey("semantic", it)) }.orEmpty(), node.id)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (!view.contains(x, y)) return super.mouseClicked(x, y, button)
        val index = hit(x, y)
        if (button == 1 && outgoing[index]?.isNotEmpty() == true) {
            if (!state.folded.remove(index)) state.folded.add(index)
            updateVisible()
            return true
        }
        if (button != 0) return false
        setFocused(null)
        dragging = true
        moved = false
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (!dragging || button != 0) return super.mouseDragged(x, y, button, dx, dy)
        moved = moved || dx != 0.0 || dy != 0.0
        state.centerX -= dx / state.zoom
        state.centerY -= dy / state.zoom
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (!dragging || button != 0) return super.mouseReleased(x, y, button)
        dragging = false
        if (!moved && view.contains(x, y)) {
            val node = hit(x, y)
            val now = Util.getMillis()
            if (lastNode == node && now - lastClick in 0L..270L) {
                lastClick = 0
                toggleFullscreen()
            } else {
                state.selected = node
                graph.nodes.getOrNull(node)?.anchor?.let(selectAnchor)
                lastNode = node
                lastClick = now
            }
        }
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (!view.contains(x, y)) return super.mouseScrolled(x, y, delta)
        if (!state.fitted) return true
        val before = state.zoom
        state.zoom = (before * 1.17.pow(delta)).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (state.zoom == before) return true
        val change = 1 / before - 1 / state.zoom
        state.centerX += (x - view.left - view.width * .5) * change
        state.centerY += (y - view.top - view.height * .5) * change
        scheduleZoomSave(state.zoom)
        return true
    }

    private fun readSelection() {
        val anchor = graph.nodes.getOrNull(state.selected)?.anchor ?: return
        if (full) full = false
        ForgeHooksClient.popGuiLayer(minecraft)
        goToAnchor(anchor)
    }

    override fun removed() = saveZoom()

    private companion object {
        const val MIN_ZOOM = .07
        const val MAX_ZOOM = 3.5
        const val ZOOM_SAVE_DELAY = 600L
    }
}
