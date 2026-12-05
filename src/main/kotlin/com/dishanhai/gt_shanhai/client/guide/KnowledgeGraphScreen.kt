package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.astral.AstralBackdrop
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess.text
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphCamera
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphGeometry.Box
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphGeometry.Point
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphMotion
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphPlayback
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphTopology
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextSelection
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GraphDocument
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideNote
import com.dishanhai.uge.GuideTextTheme
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.util.BitSet
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

internal class KnowledgeGraphScreen(
    private val document: GuideId,
    private val state: State,
    private val sharedSelection: () -> String?,
    private val selectAnchor: (String) -> Unit,
    private val goToAnchor: (String) -> Unit,
    private val annotation: (GraphDocument.Node) -> String? = { null },
    private val openAnnotation: (GraphDocument.Node) -> Unit = {},
    private val follow: (String) -> Boolean = { false }
) : KnowledgeComponentScreen(Component.literal(state.graph.title)), GuideContextApi.HoverTarget {
    class State(val graph: GraphDocument) {
        val topology = GraphTopology(graph.nodes.size, graph.edges.map { GraphTopology.Link(it.from, it.to, it.bidirectional) })
        val camera = GraphCamera(MIN_ZOOM, 4.0)
        val folded = BitSet()
        var selected = -1
        var focusRequested = false
        var mode = graph.layout
        var inspector = true
        var fitted = false
        var full = false
        var query = ""
        var grid = true
        var map = true
        var trace = false
        var typeFilter: String? = null
        var positions = emptyMap<String, Point>()

        fun restore(previous: State) {
            mode = previous.mode
            inspector = previous.inspector
            full = previous.full
            grid = previous.grid
            map = previous.map
            trace = previous.trace
            query = previous.query
            typeFilter = previous.typeFilter
            positions = previous.positions
            val former = previous.graph.nodes.getOrNull(previous.selected)?.id
            selected = graph.nodes.indexOfFirst { it.id == former }
            val foldedIds = previous.folded.stream().mapToObj { previous.graph.nodes[it].id }.toList().toSet()
            graph.nodes.forEachIndexed { i, node -> if (node.id in foldedIds) folded.set(i) }
            if (previous.fitted) {
                val pose = previous.camera.pose()
                camera.place(pose.x(), pose.y(), pose.scale())
                fitted = true
            }
        }
    }

    private val graph get() = state.graph
    private val topology get() = state.topology
    private val camera get() = state.camera
    override var full: Boolean
        get() = state.full
        set(value) { state.full = value }
    private lateinit var scene: KnowledgeGraphScene
    private var sourceBuild = GuideResources.latestBuild
    private var contrast = false
    private var geometry: KnowledgeGraphScene.Geometry? = null
    private var layoutMode: GraphDocument.Layout? = null
    private var visible = topology.visible(state.folded)
    private var matches = BitSet()
    private var results = emptyList<Int>()
    private var searchCursor = 0
    private var resultOpen = state.query.isNotBlank()
    private lateinit var searchCorpus: List<String>
    private var view = Box(0.0, 0.0, 1.0, 1.0)
    private var fitViewport = view
    private val viewportMotion = GraphMotion.Viewport(180)
    private var viewportWidth = 0
    private var viewportHeight = 0
    private var panel: Box? = null
    private var inspectorFocus: AbstractWidget? = null
    private var mapArea: Box? = null
    private var projection: KnowledgeGraphScene.MapProjection? = null
    private var dragging = false
    private var draggingMap = false
    private var moved = false
    private var textSelection: KnowledgeGraphScene.Selection? = null
    private var selectingText = false
    private var dragStart: GraphCamera.Pose? = null
    private var dragTime = 0L
    private var dragVX = 0.0
    private var dragVY = 0.0
    private var lastFrame = 0L
    private var lastNode = -1
    private var lastClick = 0L
    private var closingAt = 0L
    private var traceNode = -1
    private var trace: GraphTopology.Trace? = null
    private var inspectorScroll = 0
    private var inspectorRows = emptyList<FormattedCharSequence>()
    private var inspectorOwner = -2
    private var inspectorWidth = 0
    private var maxInspectorScroll = 0
    private val choiceRows = mutableListOf<Pair<Box, Int>>()
    private val searchRows = mutableListOf<Pair<Box, Int>>()
    private var searchBounds: Box? = null
    private var searchField: UiTextField? = null
    private var zoomField: UiTextField? = null
    private var openLink: ArchiveButton? = null
    private var connections: ArchiveButton? = null
    private var status: Component? = null
    private var statusUntil = 0L
    private val playback = GraphPlayback(topology, graph.nodes.map {
        when (it.type) {
            "parallel" -> GraphPlayback.Mode.PARALLEL
            "merge" -> GraphPlayback.Mode.MERGE
            "decision" -> GraphPlayback.Mode.CHOICE
            else -> GraphPlayback.Mode.SEQUENCE
        }
    })
    private var playSpeed = 1
    private var nextStep = 0L
    private val zoomKey = "$document#${graph.id}="
    private var zoomSaveDue = 0L

    override fun init() {
        font = KnowledgeTypography.font
        if (!::scene.isInitialized && state.selected < 0) {
            sharedSelection()?.let { anchor -> state.selected = graph.nodes.indexOfFirst { it.anchor == anchor } }
        }
        val margin = if (full) 5 else (width / 38).coerceIn(7, 22)
        val fieldW = (width / 3).coerceIn(62, 172)
        val inspectorW = (width / 3).coerceIn(142, 238)
        val showPanel = state.inspector && state.selected >= 0
        val dockPanel = width >= 300
        val span = width - 2 * margin
        val unit = if (span >= 410) 21 else 18
        val compactTools = span < unit * 20 + 16
        val top = 47
        val bottom = (height - 24).coerceAtLeast(top + 12)
        val right = width - margin - if (showPanel && dockPanel) inspectorW + 7 else 0
        val time = D.now()
        fitViewport = Box(margin.toDouble(), top.toDouble(), right.coerceAtLeast(margin + 1).toDouble(), bottom.toDouble())
        viewportMotion.target(fitViewport, time, D.reduced() || viewportWidth != width || viewportHeight != height)
        viewportWidth = width
        viewportHeight = height
        view = viewportMotion.sample(time)
        panel = if (showPanel) {
            val panelRight = width - margin
            val panelLeft = if (!dockPanel) (panelRight - inspectorW).coerceAtLeast(margin + 4) else right + 7
            Box(panelLeft.toDouble(), top.toDouble(), panelRight.toDouble(), bottom.toDouble())
        } else null
        var x = margin
        val y = 23
        val extra = mutableListOf<Pair<Component, () -> Unit>>()
        fun group() { x += 4 }
        fun tool(key: String, icon: String? = null, glyph: String = "", toggle: () -> Boolean = { false },
                 action: () -> Unit): ArchiveButton {
            val label = text(key)
            val control = ArchiveButton(font, x, y, unit - 1, 18, label, { D.CYAN }, toggle, action).also {
                it.flat = true
                it.icon = icon?.let { name -> "ukn_$name" }
                it.visibleText = glyph.takeIf(String::isNotEmpty)?.let(Component::literal)
                it.tooltip = Tooltip.create(label)
            }
            x += unit
            return addRenderableWidget(control)
        }
        tool("graph.back", "close", action = ::beginClose)
        tool("graph.fit", "workspace", action = ::fitAll)
        tool(if (full) "graph.window" else "graph.fullscreen", "fullscreen", toggle = { full }, action = ::toggleFullscreen)
        fun secondary(key: String, icon: String? = null, glyph: String = "",
                      toggle: () -> Boolean = { false }, menuLabel: Component = text(key), action: () -> Unit) {
            if (compactTools) extra += menuLabel to action
            else tool(key, icon, glyph, toggle, action).tooltip = Tooltip.create(menuLabel)
        }
        secondary("graph.minimap", glyph = "▣", toggle = { state.map }) { state.map = !state.map }
        secondary("graph.layout", glyph = "⇥", menuLabel = text("graph.layout.current", layoutName()), action = ::changeLayout)
        secondary("graph.grid", glyph = "#", toggle = { state.grid }) { state.grid = !state.grid }
        if (!compactTools) group()
        tool("graph.inspector", "contents", toggle = { panel != null }) {
            if (state.selected < 0) {
                state.inspector = true
                select(topology.roots().first(), true)
            } else {
                state.inspector = !state.inspector
                rebuildWidgets()
            }
            if (state.inspector) inspectorFocus?.let(::setFocused)
        }
        secondary("graph.trace", glyph = "⇢", toggle = { state.trace }) { state.trace = !state.trace }
        secondary("graph.fold", glyph = "±") { fold(state.selected) }
        secondary("graph.filter", glyph = "≡", toggle = { state.typeFilter != null }, action = ::cycleFilter)
        if (!compactTools) group()
        secondary("graph.play", "demonstration", toggle = { playback.running() }) { setPlaying(!playback.running()) }
        secondary("graph.pause", "pause") { setPlaying(false) }
        secondary("graph.step", "step", action = ::step)
        secondary("graph.reset", "reset") { playback.reset() }
        secondary("graph.speed", glyph = "×$playSpeed",
            menuLabel = text("graph.speed").append(" ×$playSpeed")) {
            playSpeed = if (playSpeed >= 4) 1 else playSpeed * 2
            rebuildWidgets()
        }
        group()
        openLink = tool("graph.read", "document", action = ::readSelection)
        connections = tool("graph.connections", "mindmap") {
            graph.nodes.getOrNull(state.selected)?.takeIf { annotation(it) != null }?.let(openAnnotation)
        }
        secondary("graph.copy_link", glyph = "↗", action = ::copyLink)
        secondary("graph.export", glyph = "↓", action = ::export)
        secondary("notes.title", "history", action = ::editNote)
        if (compactTools) {
            val anchor = KnowledgeConnectionsScreen.MenuAnchor(x, y, y + 18)
            tool("graph.more_tools", glyph = "…") {
                ForgeHooksClient.pushGuiLayer(minecraft, KnowledgeConnectionsScreen(
                    listOf(KnowledgeConnectionsScreen.Entry(graph.title, extra)), text("graph.more_tools"), anchor))
            }
        }
        searchField = addRenderableWidget(D.field(font, width - margin - fieldW, 3, fieldW, 17, text("graph.search")).also {
            it.value = state.query
            it.setOnChange { next ->
                state.query = next
                searchCursor = 0
                resultOpen = next.isNotBlank() || state.typeFilter != null
                updateSearch()
            }
        })
        zoomField = addRenderableWidget(D.field(font, width - margin - 43, height - 20, 43, 16, text("graph.zoom"), 6))
        inspectorFocus = panel?.let { bounds ->
            addRenderableWidget(object : AbstractWidget(bounds.left().toInt(), bounds.top().toInt(),
                bounds.width().toInt(), bounds.height().toInt(), text("graph.inspector")) {
                override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) = Unit
                override fun updateWidgetNarration(output: NarrationElementOutput) {
                    defaultButtonNarrationText(output)
                    graph.nodes.getOrNull(state.selected)?.title?.let {
                        output.add(net.minecraft.client.gui.narration.NarratedElementType.USAGE, Component.literal(it))
                    }
                }
            })
        }
        if (!::searchCorpus.isInitialized) {
            searchCorpus = graph.nodes.mapIndexed { i, node ->
                (listOfNotNull(node.title, node.id, node.type, node.anchor, node.reference, annotation(node)) + node.details.values +
                    topology.outgoing(i).flatMap { edge -> listOfNotNull(graph.edges[edge].label, graph.edges[edge].condition) })
                    .joinToString("\n").lowercase(Locale.ROOT)
            }
        }
        prepareScene()
        updateSearch()
    }

    private fun prepareScene() {
        val build = GuideResources.latestBuild
        val highContrast = UiPreferences.configured().highContrast()
        if (!::scene.isInitialized || sourceBuild !== build || contrast != highContrast) {
            sourceBuild = build
            val library = GuideResources.library
            contrast = highContrast
            val theme = library.documents[document]?.let { library.textTheme(it, highContrast) } ?: GuideTextTheme.EMPTY
            scene = KnowledgeGraphScene(graph, topology, font, theme)
            geometry = null
            layoutMode = null
            textSelection = null
        }
    }

    private fun layoutName() = text("graph.mode.${state.mode.name.lowercase(Locale.ROOT)}")
    private fun changeLayout() {
        val modes = GraphDocument.Layout.entries
        state.mode = modes[(state.mode.ordinal + 1) % modes.size]
        status(text("graph.layout.current", layoutName()))
        rebuildWidgets()
    }

    private fun filtering() = state.query.isNotBlank() || state.typeFilter != null
    private fun updateSearch() {
        val tokens = state.query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter(String::isNotBlank)
        val type = state.typeFilter
        results = if (filtering()) graph.nodes.indices.filter { i ->
            (type == null || graph.nodes[i].type == type) && tokens.all(searchCorpus[i]::contains)
        } else emptyList()
        matches.clear()
        results.forEach(matches::set)
        searchCursor = searchCursor.coerceIn(0, maxOf(0, results.lastIndex))
    }

    private fun cycleFilter() {
        val types = graph.nodes.map(GraphDocument.Node::type).distinct()
        state.typeFilter = types.getOrNull(types.indexOf(state.typeFilter) + 1)
        resultOpen = filtering()
        updateSearch()
        status(state.typeFilter?.let { text("graph.filter.active", typeName(it), results.size) } ?: text("graph.filter.clear"))
    }

    private fun fold(index: Int) {
        if (index < 0 || topology.outgoing(index).isEmpty()) return
        state.folded.flip(index)
        visible = topology.visible(state.folded)
        if (state.selected >= 0 && !visible[state.selected]) select(index)
    }

    private fun fitAll() {
        val data = geometry ?: return
        var area: Box? = null
        for ((i, box) in data.layout.nodes().withIndex()) if (visible[i]) area = area?.union(box) ?: box
        for ((i, edge) in graph.edges.withIndex()) if (visible[edge.from] && visible[edge.to] && !state.folded[edge.from]) {
            val box = data.routing.routes()[i].bounds()
            area = area?.union(box) ?: box
        }
        camera.fit(area ?: data.routing.bounds(), fitViewport, MIN_ZOOM, 1.3, D.reduced())
        saveCameraLater()
    }

    private fun fitSelection(branch: Boolean) {
        val data = geometry ?: return
        val selected = state.selected.takeIf { it >= 0 } ?: return
        var area = data.layout.nodes()[selected]
        if (branch) topology.trace(selected).downstream().stream().filter { visible[it] }
            .forEach { area = area.union(data.layout.nodes()[it]) }
        camera.fit(area, fitViewport, if (branch) MIN_ZOOM else .66, 1.5, D.reduced())
        saveCameraLater()
    }

    private fun restoreOrFit(data: KnowledgeGraphScene.Geometry, replacing: Boolean) {
        if (state.focusRequested && state.selected >= 0) {
            state.focusRequested = false
            topology.entryPath(state.selected).forEach(state.folded::clear)
            visible = topology.visible(state.folded)
            if (state.fitted) {
                camera.center(data.layout.nodes()[state.selected].center(), D.reduced())
                return
            }
        }
        if (state.fitted) {
            if (replacing) {
                val point = data.layout.nodes()[state.selected.takeIf { it >= 0 } ?: topology.roots().first()].center()
                camera.center(point, D.reduced())
            }
            return
        }
        val stored = Config.knowledgeGraphZooms().firstOrNull { it.startsWith(zoomKey) }?.removePrefix(zoomKey)
            ?.split(',')?.map { it.toDoubleOrNull() }
        val zoom = stored?.firstOrNull()?.takeIf { it in MIN_ZOOM..4.0 }
        val storedX = stored?.getOrNull(1)?.takeIf { it.isFinite() }
        val storedY = stored?.getOrNull(2)?.takeIf { it.isFinite() }
        val bounds = data.routing.bounds()
        val fit = minOf((view.width() - 24) / bounds.width(), (view.height() - 24) / bounds.height())
        val minimum = if (graph.kind == GraphDocument.Kind.ARCHIVE) MIN_ZOOM
            else (1.55 / minecraft!!.window.guiScale).coerceIn(.65, 1.05)
        val start = when {
            state.selected >= 0 -> data.layout.nodes()[state.selected].center()
            fit >= minimum -> bounds.center()
            else -> {
                val root = data.layout.nodes()[topology.roots().first()]
                when (state.mode) {
                    GraphDocument.Layout.LAYERED, GraphDocument.Layout.TREE ->
                        Point(root.left() + (view.width() / 2 - 18) / minimum, root.center().y())
                    GraphDocument.Layout.VERTICAL ->
                        Point(root.center().x(), root.top() + (view.height() / 2 - 18) / minimum)
                    else -> root.center()
                }
            }
        }
        camera.place(storedX ?: start.x(), storedY ?: start.y(), zoom ?: fit.coerceIn(minimum, 1.22))
        state.fitted = true
    }

    private fun saveCameraLater() { zoomSaveDue = Util.getMillis() + 620 }
    private fun persistCamera() {
        if (zoomSaveDue == 0L || !state.fitted) return
        zoomSaveDue = 0L
        val pose = camera.pose()
        val values = Config.knowledgeGraphZooms()
        val updated = (listOf("$zoomKey${camera.requestedScale()},${pose.x()},${pose.y()}") +
            values.filterNot { it.startsWith(zoomKey) }).take(128)
        if (updated != values) Config.knowledgeGraphZooms(updated)
    }

    private fun select(index: Int, center: Boolean = false) {
        val initial = state.selected
        state.selected = index
        if (index >= 0) {
            graph.nodes[index].anchor?.let(selectAnchor)
            if (center) {
                topology.entryPath(index).forEach(state.folded::clear)
                visible = topology.visible(state.folded)
                geometry?.layout?.nodes()?.get(index)?.center()?.let { camera.center(it, D.reduced()) }
            }
        }
        if (initial != index) {
            inspectorScroll = 0
            inspectorOwner = -2
            if (state.inspector && (initial < 0 || index < 0)) rebuildWidgets()
        }
    }

    private fun locate(index: Int) {
        select(index, true)
        resultOpen = false
        setFocused(null)
        if (camera.pose().scale() < .7) fitSelection(false)
        saveCameraLater()
    }

    private fun nextResult(direction: Int) {
        if (results.isEmpty()) return
        val current = results.indexOf(state.selected)
        searchCursor = if (current < 0) { if (direction > 0) 0 else results.lastIndex }
            else Math.floorMod(current + direction, results.size)
        locate(results[searchCursor])
    }

    private fun status(value: Component) {
        status = value
        statusUntil = Util.getMillis() + 2100
    }

    private fun typeName(type: String) = Component.translatableWithFallback("gt_shanhai.ukn.graph.type.$type", type)

    private fun setPlaying(play: Boolean) {
        playback.running(play)
        nextStep = 0L
        if (play) status(text("graph.demo"))
    }

    private fun step() {
        val advanced = playback.step()
        val active = playback.nextNode()
        if (active.isPresent) select(active.asInt, true)
        if (playback.choices().isNotEmpty() && !state.inspector) {
            state.inspector = true
            rebuildWidgets()
        }
        status(text(when {
            !advanced && playback.choices().isEmpty() -> "graph.demo.end"
            playback.choices().isNotEmpty() -> "graph.demo.choose"
            else -> "graph.demo"
        }))
    }

    override fun tick() {
        val time = Util.getMillis()
        if (!dragging && !draggingMap && zoomSaveDue != 0L && time >= zoomSaveDue) persistCamera()
        if (playback.running() && time >= nextStep) {
            step()
            nextStep = time + 950 / playSpeed
        }
    }


    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val topScreen = minecraft?.screen
        if (topScreen is KnowledgeGraphScreen && topScreen !== this) return
        val now = D.now()
        view = viewportMotion.sample(now)
        val left = view.left().toInt()
        val top = view.top().toInt()
        val right = view.right().toInt()
        val bottom = view.bottom().toInt()
        val mx = mouseX.toDouble()
        val my = mouseY.toDouble()
        val reduced = D.reduced()
        val sky = when (graph.kind) {
            GraphDocument.Kind.ARCHIVE -> AstralScene.MEMORIAL
            GraphDocument.Kind.ORGANIZATION -> AstralScene.UNION
            else -> AstralScene.KNOWLEDGE
        }
        backdrop.draw(g, width, height, sky, now, reduced, .60f)
        g.fill(0, 0, width, top - 3, D.HEADER)
        D.label(g, font, title, left + 2, 8, width - left * 2 - (width / 3).coerceIn(62, 172) - 8, D.TEXT, 1.08f)
        g.hLine(left, right - 1, top - 1, D.LINE)
        prepareScene()
        val previousPositions = if (layoutMode == null) state.positions else emptyMap()
        val future = scene.layout(state.mode, previousPositions)
        if (layoutMode != state.mode && future.isDone && !future.isCompletedExceptionally) {
            val replacing = geometry != null
            geometry = future.getNow(null)
            layoutMode = state.mode
            geometry?.let {
                state.positions = graph.nodes.mapIndexed { i, node -> node.id to it.layout.nodes()[i].center() }.toMap()
                restoreOrFit(it, replacing)
            }
        }
        camera.update(if (lastFrame == 0L) 0.0 else (now - lastFrame) / 1000.0, reduced)
        lastFrame = now
        var hovered = -1
        val data = geometry
        if (data != null) {
            scene.mount(view, camera.pose())
            if (!overlayAt(mx, my)) hovered = scene.hit(data, visible, mx, my)
            val traced = if (state.trace) hovered.takeIf { it >= 0 } ?: state.selected else -1
            if (traced != traceNode) {
                traceNode = traced
                trace = traced.takeIf { it >= 0 }?.let(topology::trace)
            }
            ArchivePerformance.measure(ArchivePerformance.Stage.GRAPH) {
                g.drawManaged {
                    scene.draw(g, data, visible, state.folded, matches, filtering(), state.selected, hovered, trace,
                        playback, state.grid, now, reduced, textSelection)
                }
            }
            val end = minOf(right - 7.0, panel?.left()?.minus(6) ?: right - 7.0)
            val compactOverview = graph.kind == GraphDocument.Kind.ARCHIVE && width < 460 && camera.pose().scale() < .35
            if (state.map && !compactOverview && end - left > 78 && view.height() > 74 && (panel == null || width >= 460)) {
                val mapWidth = minOf(112.0, view.width() * .25).coerceAtLeast(64.0)
                val mapHeight = minOf(53.0, view.height() * .32)
                val area = Box(maxOf(left + 6.0, end - mapWidth), bottom - 7 - mapHeight, end, bottom - 7.0)
                mapArea = area
                projection = scene.minimap(g, data, area, state.selected)
            } else {
                mapArea = null
                projection = null
            }
        }
        if (data == null || layoutMode != state.mode) {
            val message = text(if (future.isCompletedExceptionally) "graph.layout_failed" else "graph.loading")
            g.drawCenteredString(font, message, (left + right) / 2, if (data == null) (top + bottom) / 2 else top + 4, D.BODY)
        }
        val selected = graph.nodes.getOrNull(state.selected)
        openLink?.active = selected?.let { it.anchor != null || it.reference != null } == true
        connections?.active = selected?.let(annotation) != null
        drawInspector(g, selected, mx, my)
        val message = when {
            Util.getMillis() < statusUntil -> status ?: title
            playback.choices().isNotEmpty() -> text("graph.demo.choose")
            playback.nextNode().isPresent -> text("graph.demo")
            filtering() -> text("graph.results", results.size, graph.nodes.size)
            selected != null -> Component.literal(selected.title)
            else -> text("graph.controls")
        }
        val stats = text("graph.stats", visible.cardinality(), zoomPercent(camera.pose().scale()))
        val statsRight = width - left - 48
        val statsWidth = font.width(stats)
        D.label(g, font, message, left, bottom + 7, (statsRight - statsWidth - left - 7).coerceAtLeast(0), D.BODY)
        D.label(g, font, stats, statsRight - statsWidth, bottom + 7, statsWidth, D.MUTED)
        if (focused !== zoomField) {
            val current = "${zoomPercent(camera.requestedScale())}%"
            if (zoomField?.value != current) zoomField?.value = current
        }
        super.render(g, mouseX, mouseY, partialTick)
        drawSearch(g, mx, my)
        if (hovered >= 0 && hovered != state.selected && !resultOpen && camera.pose().scale() < .64) {
            val rows = font.split(Component.literal(graph.nodes[hovered].title), 245)
            val tooltip = if (rows.size <= 8) rows else rows.take(7) + text("graph.more_title").visualOrderText
            com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips.renderLines(g, font, tooltip, mouseX, mouseY,
                com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.TECHNOLOGY)
        }
        if (closingAt != 0L) {
            val progress = ((now - closingAt) / 125f).coerceIn(0f, 1f)
            g.fill(0, 0, width, height, D.alpha(D.SPACE, progress))
            if (progress == 1f) {
                val client = minecraft
                if (client != null && client.screen === this) client.tell {
                    if (client.screen === this && closingAt != 0L) onClose()
                }
            }
        }
    }

    private fun drawSearch(g: GuiGraphics, mx: Double, my: Double) {
        searchRows.clear()
        searchBounds = null
        if (!resultOpen || !filtering()) return
        val right = width - view.left().toInt()
        val left = maxOf(view.left().toInt(), right - 236)
        val top = view.top().toInt() + 2
        val rows = minOf(7, maxOf(1, ((view.height() - 32) / 19).toInt()))
        val start = (searchCursor - rows / 2).coerceIn(0, maxOf(0, results.size - rows))
        val shown = results.subList(start, minOf(results.size, start + rows))
        searchBounds = Box(left.toDouble(), top.toDouble(), right.toDouble(), (top + 20 + shown.size * 19).toDouble())
        g.fill(left, top, right, top + 20 + shown.size * 19, D.HEADER)
        D.label(g, font, text("graph.results", results.size, graph.nodes.size), left + 7, top + 6, right - left - 34, D.CYAN)
        val clear = Box((right - 22).toDouble(), top.toDouble(), right.toDouble(), (top + 19).toDouble())
        D.label(g, font, Component.literal("×"), right - 15, top + 6, 12, D.TEXT)
        searchRows += clear to -1
        for ((slot, index) in shown.withIndex()) {
            val y = top + 19 + slot * 19
            val area = Box(left.toDouble(), y.toDouble(), right.toDouble(), (y + 19).toDouble())
            searchRows += area to index
            if (area.contains(mx, my) || start + slot == searchCursor) g.fill(left, y, right, y + 18, 0xff21364a.toInt())
            D.label(g, font, Component.literal(graph.nodes[index].title), left + 7, y + 5, right - left - 65)
            D.label(g, font, Component.literal(graph.nodes[index].id), right - 55, y + 5, 49, D.MUTED)
        }
        g.renderOutline(left, top, right - left, 20 + shown.size * 19, D.LINE)
    }

    private fun drawInspector(g: GuiGraphics, selected: GraphDocument.Node?, mx: Double, my: Double) {
        choiceRows.clear()
        val bounds = panel ?: return
        val l = bounds.left().toInt()
        val t = bounds.top().toInt()
        val r = bounds.right().toInt()
        val b = bounds.bottom().toInt()
        val span = r - l - 20
        g.fill(l, t, r, b, D.HEADER)
        g.renderOutline(l, t, r - l, b - t, if (focused === inspectorFocus) D.TEXT else D.DIVIDER)
        D.label(g, font, text("graph.inspector"), l + 8, t + 8, span, D.CYAN)
        if (selected == null) {
            D.label(g, font, text("graph.select"), l + 8, t + 28, span, D.MUTED)
            return
        }
        val choices = if (playback.nextNode().orElse(-1) == state.selected) playback.choices() else emptyList()
        var contentY = t + 24
        if (choices.isNotEmpty()) {
            D.label(g, font, text("graph.demo.choose"), l + 8, contentY, span, D.GOLD)
            contentY += 13
            for (edge in choices.take(maxOf(0, (b - contentY - 23) / 13))) {
                val y = contentY
                val area = Box((l + 6).toDouble(), y.toDouble(), (r - 6).toDouble(), (y + 13).toDouble())
                choiceRows += area to edge
                g.fill(l + 6, y, r - 6, y + 12, if (area.contains(mx, my)) 0xff2c4355.toInt() else 0xff192b3b.toInt())
                val data = graph.edges[edge]
                D.label(g, font, Component.literal(data.label.ifBlank { graph.nodes[data.to].title }), l + 9, y + 2, span - 2)
                contentY += 13
            }
            contentY += 3
        }
        if (inspectorOwner != state.selected || inspectorWidth != span) {
            inspectorOwner = state.selected
            inspectorWidth = span
            inspectorRows = inspectorContent(selected).flatMap { font.split(it, span.coerceAtLeast(1)) }
        }
        val available = (b - contentY - 5).coerceAtLeast(0)
        maxInspectorScroll = (inspectorRows.size * 12 - available).coerceAtLeast(0)
        inspectorScroll = inspectorScroll.coerceIn(0, maxInspectorScroll)
        if (available == 0) return
        g.enableScissor(l + 3, contentY, r - 3, b - 3)
        try {
            val start = inspectorScroll / 12
            for (i in start until minOf(inspectorRows.size, start + available / 12 + 2)) {
                g.drawString(font, inspectorRows[i], l + 8, contentY + i * 12 - inspectorScroll,
                    if (i == 0) D.TEXT else D.BODY, false)
            }
        } finally {
            g.disableScissor()
        }
        if (maxInspectorScroll > 0) {
            val thumbHeight = (available * available / (available + maxInspectorScroll)).coerceIn(minOf(8, available), available)
            val thumbTop = contentY + (available - thumbHeight) * inspectorScroll / maxInspectorScroll
            g.fill(r - 6, contentY, r - 4, contentY + available, D.LINE)
            g.fill(r - 6, thumbTop, r - 4, thumbTop + thumbHeight, D.MUTED)
        }
    }

    private fun inspectorContent(node: GraphDocument.Node): List<Component> = buildList {
        add(Component.literal(node.title))
        add(text("graph.node.identity", typeName(node.type), node.id))
        for ((key, value) in node.details) add(text("graph.node.detail",
            Component.translatableWithFallback("gt_shanhai.ukn.graph.detail.$key", key), value))
        val incoming = topology.incoming(state.selected)
        val outgoing = topology.outgoing(state.selected)
        if (incoming.isNotEmpty()) add(text("graph.node.incoming", incoming.joinToString(" · ") { graph.nodes[graph.edges[it].from].title }))
        if (outgoing.isNotEmpty()) add(text("graph.node.outgoing", outgoing.joinToString(" · ") {
            val edge = graph.edges[it]
            listOf(edge.label, edge.condition.orEmpty(), graph.nodes[edge.to].title).filter(String::isNotBlank).distinct().joinToString(" → ")
        }))
        node.reference?.let { add(Component.literal(it)) }
        annotation(node)?.let { add(Component.literal(it)) }
        nodeNotes(node).forEach { add(text("graph.node.detail", text("notes.title"), it.body)) }
    }

    private fun searchOverlayAt(x: Double, y: Double) = resultOpen && searchBounds?.contains(x, y) == true

    private fun overlayAt(x: Double, y: Double) = panel?.contains(x, y) == true ||
        mapArea?.contains(x, y) == true || searchOverlayAt(x, y)

    override fun hoveredKnowledge(x: Int, y: Int): GuideContextApi.Target? {
        if (overlayAt(x.toDouble(), y.toDouble())) return null
        val i = geometry?.let { scene.hit(it, visible, x.toDouble(), y.toDouble()) } ?: -1
        val node = graph.nodes.getOrNull(i) ?: return null
        val semantic = node.anchor ?: node.id
        val id = runCatching { GuideId(document.namespace, "${document.path}/$semantic") }.getOrNull()
        return GuideContextApi.Target(Component.literal(node.title), id?.let { setOf(ContextKey("semantic", it)) }.orEmpty(), node.id)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (closingAt != 0L) return true
        val search = searchRows.firstOrNull { resultOpen && it.first.contains(x, y) }
        if (search != null && button == 0) {
            if (search.second < 0) clearSearch() else locate(search.second)
            return true
        }
        if (searchOverlayAt(x, y)) return true
        val choice = choiceRows.firstOrNull { it.first.contains(x, y) }
        if (choice != null && button == 0) {
            if (playback.choose(choice.second)) select(graph.edges[choice.second].to, true)
            return true
        }
        if (super.mouseClicked(x, y, button)) return true
        if (panel?.contains(x, y) == true) return true
        if (button == 0 && mapArea?.contains(x, y) == true) {
            dragStart = camera.pose()
            draggingMap = true
            projection?.world(x, y)?.let { camera.center(it, true) }
            return true
        }
        if (!view.contains(x, y)) return true
        if (button == 1) fold(geometry?.let { scene.hit(it, visible, x, y) } ?: -1)
        if (button == 0) {
            setFocused(null)
            resultOpen = false
            textSelection = null
            val data = geometry
            if (hasShiftDown() && data != null) {
                val index = scene.hit(data, visible, x, y)
                val caret = if (index >= 0) scene.caret(data, index, x, y) else null
                if (caret != null) {
                    select(index)
                    selectingText = true
                    textSelection = KnowledgeGraphScene.Selection(index, RichTextSelection(caret, caret))
                    return true
                }
            }
            dragging = true
            moved = false
            dragStart = camera.pose()
            dragTime = Util.getMillis()
            dragVX = 0.0
            dragVY = 0.0
        }
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (selectingText && button == 0) {
            val current = textSelection
            val data = geometry
            if (current != null && data != null) scene.caret(data, current.node, x, y)?.let {
                textSelection = current.copy(range = RichTextSelection(current.range.anchor(), it))
            }
        } else if (draggingMap && button == 0) {
            projection?.world(x, y)?.let { camera.center(it, true) }
        } else if (dragging && button == 0) {
            camera.pan(dx, dy)
            val time = Util.getMillis()
            val delta = (time - dragTime).coerceIn(9L, 100L)
            dragVX = dragVX * .38 + (dx * 1000 / delta).coerceIn(-1400.0, 1400.0) * .62
            dragVY = dragVY * .38 + (dy * 1000 / delta).coerceIn(-1400.0, 1400.0) * .62
            dragTime = time
            if (dx != 0.0 || dy != 0.0) moved = true
        } else super.mouseDragged(x, y, button, dx, dy)
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        if (selectingText && button == 0) {
            selectingText = false
            return true
        }
        if (draggingMap && button == 0) {
            draggingMap = false
            dragStart = null
            saveCameraLater()
            return true
        }
        if (!dragging || button != 0) {
            super.mouseReleased(x, y, button)
            return true
        }
        dragging = false
        dragStart = null
        if (moved) {
            if (!D.reduced() && Util.getMillis() - dragTime < 100) camera.coast(dragVX, dragVY)
            saveCameraLater()
        } else if (view.contains(x, y) && !overlayAt(x, y)) {
            val data = geometry
            val index = data?.let { scene.hit(it, visible, x, y) } ?: -1
            val now = Util.getMillis()
            if (index >= 0 && data != null) scene.inlineAt(data, index, x, y)?.let {
                if (!follow(it)) status(text("unavailable"))
                return true
            }
            select(index)
            if (index >= 0 && index == lastNode && now - lastClick in 0L..260L) {
                lastClick = 0L
                if (graph.nodes[index].reference != null) readSelection() else fitSelection(false)
            } else {
                lastClick = now
                lastNode = index
            }
        }
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (closingAt != 0L) return true
        if (searchOverlayAt(x, y)) {
            if (delta.isFinite()) searchCursor = (searchCursor - delta.roundToInt()).coerceIn(0, maxOf(0, results.lastIndex))
        } else if (panel?.contains(x, y) == true) {
            inspectorScroll = (inspectorScroll - (delta * 29).roundToInt()).coerceIn(0, maxInspectorScroll)
        } else if (state.fitted && view.contains(x, y) && !overlayAt(x, y) && delta.isFinite()) {
            camera.zoom(x - view.center().x(), y - view.center().y(),
                camera.requestedScale() * 1.16.pow(delta.coerceIn(-12.0, 12.0)), D.reduced())
            saveCameraLater()
        }
        return true
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (closingAt != 0L) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) closingAt = 0L
            return true
        }
        val ctrl = modifiers and GLFW.GLFW_MOD_CONTROL != 0
        val shift = modifiers and GLFW.GLFW_MOD_SHIFT != 0
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (selectingText || textSelection != null) {
                selectingText = false
                textSelection = null
            } else if (!cancelPan()) {
                if (resultOpen) resultOpen = false else beginClose()
            }
            return true
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_F) {
            setFocused(searchField)
            searchField?.isFocused = true
            resultOpen = true
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_F3 && filtering()) {
            nextResult(if (shift) -1 else 1)
            return true
        }
        if (focused === searchField && resultOpen && keyCode in listOf(GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_UP)) {
            searchCursor = (searchCursor + if (keyCode == GLFW.GLFW_KEY_DOWN) 1 else -1).coerceIn(0, maxOf(0, results.lastIndex))
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (focused === zoomField) {
                val zoom = zoomField?.value?.trim()?.removeSuffix("%")?.toDoubleOrNull()
                if (zoom != null && zoom.isFinite()) {
                    camera.zoom(0.0, 0.0, (zoom / 100).coerceIn(MIN_ZOOM, 4.0), D.reduced())
                    saveCameraLater()
                }
                setFocused(null)
                return true
            }
            if (focused === searchField) {
                results.getOrNull(searchCursor)?.let(::locate)
                return true
            }
        }
        if (inspectorFocus != null && focused === inspectorFocus) {
            val jump = when (keyCode) {
                GLFW.GLFW_KEY_UP -> inspectorScroll - 12
                GLFW.GLFW_KEY_DOWN -> inspectorScroll + 12
                GLFW.GLFW_KEY_PAGE_UP -> inspectorScroll - (panel!!.height().toInt() - 29).coerceAtLeast(12)
                GLFW.GLFW_KEY_PAGE_DOWN -> inspectorScroll + (panel!!.height().toInt() - 29).coerceAtLeast(12)
                GLFW.GLFW_KEY_HOME -> 0
                GLFW.GLFW_KEY_END -> maxInspectorScroll
                else -> null
            }
            if (jump != null) {
                inspectorScroll = jump.coerceIn(0, maxInspectorScroll)
                return true
            }
        }
        if (focused !is UiTextField) {
            if (ctrl && keyCode == GLFW.GLFW_KEY_C) {
                val selection = textSelection
                val content = if (selection == null) graph.nodes.getOrNull(state.selected)?.let {
                    inspectorContent(it).joinToString("\n") { row -> row.string }
                } else scene.title(selection.node).block.copy(selection.range)
                if (!content.isNullOrEmpty()) minecraft!!.keyboardHandler.clipboard = content
                return true
            }
            if (keyCode == GLFW.GLFW_KEY_HOME) {
                if (state.selected >= 0) fitSelection(shift) else fitAll()
                return true
            }
            if (keyCode in GLFW.GLFW_KEY_RIGHT..GLFW.GLFW_KEY_UP && focused !is ArchiveButton) {
                camera.pan(when (keyCode) { GLFW.GLFW_KEY_LEFT -> 36.0; GLFW.GLFW_KEY_RIGHT -> -36.0; else -> 0.0 },
                    when (keyCode) { GLFW.GLFW_KEY_UP -> 36.0; GLFW.GLFW_KEY_DOWN -> -36.0; else -> 0.0 })
                saveCameraLater()
                return true
            }
        }
        super.keyPressed(keyCode, scanCode, modifiers)
        return true
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        super.charTyped(codePoint, modifiers)
        return true
    }

    private fun clearSearch() {
        state.query = ""
        state.typeFilter = null
        resultOpen = false
        searchField?.value = ""
        updateSearch()
    }

    private fun readSelection() {
        val node = graph.nodes.getOrNull(state.selected) ?: return
        node.reference?.let {
            if (!follow(it)) status(text("unavailable"))
            return
        }
        val anchor = node.anchor ?: return
        if (!GuideResources.library.canOpen(GuideDestination(document, anchor))) {
            status(text("unavailable"))
            return
        }
        if (full) full = false
        ForgeHooksClient.popGuiLayer(minecraft)
        goToAnchor(anchor)
    }

    private fun beginClose() {
        if (full || D.reduced()) onClose() else closingAt = D.now()
    }

    private fun copyLink() {
        val node = graph.nodes.getOrNull(state.selected) ?: return
        minecraft!!.keyboardHandler.clipboard = nodeLink(node)
        status(text("graph.copied"))
    }

    private fun nodeLink(node: GraphDocument.Node): String {
        val protocol = if (graph.kind == GraphDocument.Kind.MINDMAP) "node" else "flow"
        return "$protocol:$document/${graph.id}#${node.id}"
    }

    private fun nodeNotes(node: GraphDocument.Node) = GuidePrivateNotes.forDocument(document.toString())
        .filter { it.anchor == graph.id && it.reference == nodeLink(node) }

    private fun editNote() {
        val node = graph.nodes.getOrNull(state.selected) ?: return
        val note = nodeNotes(node).maxByOrNull { it.modifiedAt } ?: GuideNote(
            document = document.toString(), anchor = graph.id, node = null, quote = null, body = "", reference = nodeLink(node))
        ForgeHooksClient.pushGuiLayer(minecraft, GuideNoteEditor(note, { inspectorOwner = -2 }))
    }

    private fun export() {
        val json = com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
        minecraft!!.keyboardHandler.clipboard = json.toJson(mapOf("type" to "uge:flowchart", "id" to graph.id,
            "title" to graph.title, "graph" to graph.schema()))
        status(text("graph.exported"))
    }

    private val backdrop = AstralBackdrop()

    private fun cancelPan(): Boolean {
        val origin = dragStart ?: return false
        camera.place(origin.x(), origin.y(), origin.scale())
        dragging = false
        draggingMap = false
        dragStart = null
        return true
    }

    override fun removed() {
        cancelPan()
        backdrop.close()
        persistCamera()
    }

    private fun zoomPercent(scale: Double): String {
        val percent = scale * 100
        return if (percent >= 10) percent.roundToInt().toString() else ((percent * 10).roundToInt() / 10.0).toString()
    }

    private companion object {
        const val MIN_ZOOM = .001
    }
}
