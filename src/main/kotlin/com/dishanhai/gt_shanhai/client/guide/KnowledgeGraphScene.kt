package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchArea
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphCamera
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphGeometry.Box
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphGeometry.Point
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphLayout
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphMotion
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphNodeTypes
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphPlayback
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphRouting
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphTopology
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextSelection
import com.dishanhai.sh_better_ui.kernel.api.text.TextReadabilityPalette
import com.dishanhai.uge.GraphDocument
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideKind
import com.dishanhai.uge.GuideNode
import com.dishanhai.uge.GuideRichContent
import com.dishanhai.uge.GuideTextTheme
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.locale.Language
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import java.util.BitSet
import java.util.concurrent.CompletableFuture
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Minecraft text and item measurement stays on the render thread. Arrangement and routing use those immutable dimensions. */
internal class KnowledgeGraphScene(
    private val graph: GraphDocument,
    private val topology: GraphTopology,
    private val font: Font,
    theme: GuideTextTheme
) {
    data class Label(val block: NativeRichTextBlock, val rich: GuideRichContent, val width: Int, val height: Int)
    data class Caption(val rows: List<FormattedCharSequence>, val width: Int, val height: Int)
    data class Geometry(val layout: GraphLayout.Result, val routing: GraphRouting.Result)
    data class Selection(val node: Int, val range: RichTextSelection)
    private data class NodeText(val title: Label, val type: GraphNodeTypes.Type, val subtitle: FormattedCharSequence,
                                val detail: FormattedCharSequence?, val item: ItemStack?, val vector: GuideId?)

    private val landmarkTitles = when (graph.kind to graph.id) {
        GraphDocument.Kind.ARCHIVE to "cosmology_map" -> setOf("positive", "negative", "bridge", "gate")
        GraphDocument.Kind.ARCHIVE to "worldline_map" -> setOf("voyage", "bridge_and_gate", "starfire", "union")
        else -> emptySet()
    }.let { ids -> graph.nodes.mapIndexedNotNull { i, node ->
        if (node.id in ids) i to Component.literal(node.title) else null
    }.toMap() }

    private val nodes = graph.nodes.map { node ->
        val type = GraphNodeTypes.type(node.type)
        val rich = GuideRichContent.lower(node.richLabel ?: GuideNode(GuideKind.TEXT, node.title), RichStyle.EMPTY, null,
            theme, emptyMap(), "", "") { null }
        val sample = NativeRichTextBlock.prepare(rich.document, null, font, 224, NativeRichTextBlock.Align.LEFT, 2)
        val longest = sample.layout().lines().maxOfOrNull { row ->
            row.fragments().maxOfOrNull { it.bounds().x() + it.bounds().width() } ?: 0
        } ?: 0
        val usable = longest.coerceIn(54, 224)
        val block = if (usable == 224) sample else NativeRichTextBlock.prepare(rich.document, null, font, usable,
            NativeRichTextBlock.Align.LEFT, 2)
        val subtitle = Component.translatableWithFallback("gt_shanhai.ukn.graph.type.${type.id()}", type.id()).visualOrderText
        val detail = sequenceOf(node.details["status"], node.details["condition"], node.details["description"], node.reference)
            .filterNotNull().firstOrNull()?.let {
                val content = Component.literal(it.substringBefore('\n'))
                if ('\n' !in it && font.width(content) <= usable) content.visualOrderText
                else Language.getInstance().getVisualOrder(FormattedText.composite(
                    font.substrByWidth(content, usable - font.width("…")), FormattedText.of("…")))
            }
        val item = node.details["item"]?.let(ResourceLocation::tryParse)
            ?.let { ForgeRegistries.ITEMS.getValue(it) }?.defaultInstance?.takeUnless(ItemStack::isEmpty)
        val vector = node.details["svg"]?.let { runCatching { GuideId.parse(it) }.getOrNull() }
        NodeText(Label(block, rich, usable, block.layout().height()), type, subtitle, detail, item, vector)
    }
    private val captions = graph.edges.map { edge ->
        val label = edge.label.ifBlank { edge.condition.orEmpty() }
        val rows = if (label.isBlank()) emptyList() else font.split(Component.literal(label), 152)
        Caption(rows, if (rows.isEmpty()) 0 else rows.maxOf(font::width) + 14, rows.size * 11 + 6)
    }
    private val measured = graph.nodes.mapIndexed { i, node ->
        val label = nodes[i].title
        val previewWidth = if (nodes[i].item != null || nodes[i].vector != null) 24 else 0
        val height = (label.height + if (nodes[i].detail == null) 30 else 39).coerceAtLeast(44)
        GraphLayout.Node((label.width + 34 + previewWidth).toDouble(), height.toDouble(),
            node.group, node.position?.let { Point(it.x, it.y) })
    }
    private val routeSettings = graph.edges.mapIndexed { i, edge ->
        fun port(index: Int, id: String?, default: GraphRouting.Side): GraphRouting.Port =
            graph.nodes[index].ports.firstOrNull { it.id == id }?.let {
                GraphRouting.Port(GraphRouting.Side.valueOf(it.side), it.offset)
            } ?: GraphRouting.Port(default, .5)
        GraphRouting.Edge(port(edge.from, edge.fromPort, nodes[edge.from].type.output()),
            port(edge.to, edge.toPort, nodes[edge.to].type.input()),
            GraphRouting.Style.valueOf(edge.style.name), captions[i].width.toDouble(), captions[i].height.toDouble())
    }
    private val jobs = mutableMapOf<GraphDocument.Layout, CompletableFuture<Geometry>>()
    private val palette = TextReadabilityPalette()
    private val detail = Array(graph.nodes.size) { GraphCamera.Detail.OVERVIEW }
    private val titleOpacity = FloatArray(graph.nodes.size)
    private val annotationOpacity = FloatArray(graph.nodes.size)
    private val detailOpacity = FloatArray(graph.nodes.size)
    private val visibleOpacity = FloatArray(graph.nodes.size)
    private val sampled = LongArray(graph.nodes.size)
    private var firstFrame = 0L
    private var view = Box(0.0, 0.0, 1.0, 1.0)
    private var camera = GraphCamera.Pose(0.0, 0.0, 1.0)
    private var mapGeometry: Geometry? = null
    private var mapWidth = 0
    private var mapHeight = 0
    private var mapDots = emptyList<Triple<Int, Int, Int>>()

    fun layout(mode: GraphDocument.Layout, previous: Map<String, Point>): CompletableFuture<Geometry> = jobs.getOrPut(mode) {
        val retained = graph.nodes.mapIndexedNotNull { i, node -> previous[node.id]?.let { i to it } }.toMap()
        CompletableFuture.supplyAsync({
            val strategy = GraphLayout.Mode.valueOf(mode.name)
            val layout = GraphLayout.arrange(topology, measured, strategy, retained)
            Geometry(layout, GraphRouting.route(topology, layout, routeSettings, strategy))
        }, Util.backgroundExecutor())
    }

    fun title(index: Int) = nodes[index].title

    fun caret(geometry: Geometry, index: Int, x: Double, y: Double): RichTextSelection.Position? {
        if (titleOpacity[index] < .65f) return null
        val box = geometry.layout.nodes()[index]
        return nodes[index].title.block.caret(wx(x) - box.left() - 24, wy(y) - box.top() - 10)
    }

    private fun sx(x: Double) = (view.left() + view.right()) / 2 + (x - camera.x()) * camera.scale()
    private fun sy(y: Double) = (view.top() + view.bottom()) / 2 + (y - camera.y()) * camera.scale()
    private fun wx(x: Double) = camera.x() + (x - (view.left() + view.right()) / 2) / camera.scale()
    private fun wy(y: Double) = camera.y() + (y - (view.top() + view.bottom()) / 2) / camera.scale()
    private fun screen(box: Box) = Box(sx(box.left()), sy(box.top()), sx(box.right()), sy(box.bottom()))

    private data class Landmark(val index: Int, val title: Component, val bounds: Box)

    private fun landmarkScale(guiScale: Double) = (12.0 / (font.lineHeight * guiScale)).coerceAtLeast(.66).toFloat()

    private fun landmarks(geometry: Geometry, visible: BitSet, guiScale: Double): List<Landmark> {
        if (landmarkTitles.isEmpty() || font.lineHeight * camera.scale() * guiScale >= 11.0) return emptyList()
        val scale = landmarkScale(guiScale)
        val height = (font.lineHeight * scale).roundToInt() + 6.0
        return buildList {
            for ((index, title) in landmarkTitles) {
                if (!visible[index] || visibleOpacity[index] < .18f) continue
                val node = screen(geometry.layout.nodes()[index])
                if (!view.contains(node.center().x(), node.center().y())) continue
                val span = minOf(ceil((font.width(title) * scale).toDouble()) + 10.0, view.width() - 4.0)
                if (span <= 10) continue
                val left = (node.center().x() - span / 2).coerceIn(view.left() + 2, view.right() - span - 2)
                val area = listOf(node.bottom() + 3, node.top() - height - 3).firstNotNullOfOrNull { top ->
                    val candidate = Box(left, top, left + span, top + height)
                    candidate.takeIf { top >= view.top() && candidate.bottom() <= view.bottom() &&
                        none { it.bounds.intersects(candidate) } }
                } ?: continue
                add(Landmark(index, title, area))
            }
        }
    }

    fun hit(geometry: Geometry, visible: BitSet, x: Double, y: Double): Int {
        if (!view.contains(x, y)) return -1
        val guiScale = Minecraft.getInstance().window.guiScale
        landmarks(geometry, visible, guiScale).firstOrNull { it.bounds.contains(x, y) }?.let { return it.index }
        var result = -1
        val point = Point(wx(x), wy(y))
        geometry.layout.index().visit(Box.segment(point, point)) {
            if (visible[it] && visibleOpacity[it] >= .18f) result = maxOf(it, result)
        }
        return result
    }

    fun inlineAt(geometry: Geometry, index: Int, x: Double, y: Double): String? {
        if (titleOpacity[index] < .65f) return null
        val box = geometry.layout.nodes()[index]
        val label = nodes[index].title
        val localX = wx(x) - box.left() - 24
        val localY = wy(y) - box.top() - 10
        val row = label.block.layout().visibleLines(localY, Math.nextUp(localY)).firstOrNull() ?: return null
        val fragment = row.fragments().firstOrNull { localX >= it.bounds().x() && localX < it.bounds().x() + it.bounds().width() }
            ?: return null
        return label.rich.annotations[fragment.node().id()]?.action?.target
    }

    fun mount(bounds: Box, pose: GraphCamera.Pose) {
        view = bounds
        camera = pose
    }

    fun draw(g: GuiGraphics, geometry: Geometry, visible: BitSet, folded: BitSet, matches: BitSet, filtering: Boolean,
             selected: Int, hovered: Int, trace: GraphTopology.Trace?, playback: GraphPlayback,
             grid: Boolean, now: Long, reduced: Boolean, selection: Selection?) {
        if (firstFrame == 0L) firstFrame = now
        val guiScale = Minecraft.getInstance().window.guiScale
        val zoom = camera.scale()
        // Overview titles stay visible for archive maps when they still have enough device pixels.
        val archiveTitles = graph.kind == GraphDocument.Kind.ARCHIVE && font.lineHeight * zoom * guiScale >= 6.5
        val landmarkLabels = landmarks(geometry, visible, guiScale)
        val world = Box(wx(view.left()), wy(view.top()), wx(view.right()), wy(view.bottom())).inflate(8 / zoom)
        val clip = ResearchArea(view.left(), view.top(), view.right(), view.bottom())
        val preferences = UiPreferences.configured()
        palette.update(null, CANVAS, SELECTED_FILL)
        g.enableScissor(view.left().toInt(), view.top().toInt(), view.right().toInt(), view.bottom().toInt())
        try {
            if (grid) grid(g)
            geometry.layout.index().visit(world) { i ->
                val box = geometry.layout.nodes()[i]
                val before = sampled[i]
                val delay = minOf(topology.rank(i), 8) * 24
                val dt = if (before == 0L || now - before > 200) 1f else ((now - before) / 105f).coerceIn(.07f, 1f)
                val reveal = if (visible[i] && (reduced || now - firstFrame >= delay)) 1f else 0f
                visibleOpacity[i] = GraphMotion.opacity(visibleOpacity[i], reveal, dt, reduced)
                sampled[i] = now
                detail[i] = GraphCamera.detail(detail[i], zoom, minOf(box.width(), box.height()) * zoom)
                val showTitle = landmarkLabels.none { it.index == i } && (archiveTitles || detail[i].ordinal >= 1)
                titleOpacity[i] = GraphMotion.opacity(titleOpacity[i], if (showTitle) 1f else 0f, dt, reduced)
                annotationOpacity[i] = GraphMotion.opacity(annotationOpacity[i], if (detail[i].ordinal >= 2) 1f else 0f, dt, reduced)
                detailOpacity[i] = GraphMotion.opacity(detailOpacity[i], if (detail[i].ordinal >= 3) 1f else 0f, dt, reduced)
            }
            val ink = ResearchInk(g)
            geometry.routing.index().visit(world) { i ->
                val edge = graph.edges[i]
                if (!visible[edge.from] || !visible[edge.to] || folded[edge.from]) return@visit
                val route = geometry.routing.routes()[i]
                val emphasized = trace?.links()?.get(i) == true || playback.traversed(i)
                val feedback = topology.feedback(i) || edge.relation == GraphDocument.Relation.FEEDBACK
                if (!emphasized && zoom < .10 && feedback) return@visit
                val rgb = when {
                    playback.latestLink() == i -> 0xff85f1cf.toInt()
                    emphasized -> 0xff74d9ec.toInt()
                    edge.relation == GraphDocument.Relation.ENERGY -> 0xff64bfeb.toInt()
                    edge.relation == GraphDocument.Relation.MATERIAL -> 0xff84c99c.toInt()
                    graph.nodes[edge.from].decision -> 0xffd2a263.toInt()
                    else -> 0xff6c8ba7.toInt()
                }
                val quiet = trace != null && !emphasized || filtering && !matches[edge.from] && !matches[edge.to]
                val reveal = edgeReveal(edge, now, reduced)
                if (reveal <= 0) return@visit
                val normalOpacity = (zoom * 5).coerceIn(.22, .94).toFloat()
                val color = D.alpha(rgb, if (emphasized) .98f else if (quiet) normalOpacity * .5f else normalOpacity)
                val dashed = feedback || edge.relation in DASHED
                val thickness = if (emphasized) 1.9 else (zoom * 3.4).coerceIn(.38, 1.35)
                val points = route.points()
                for (j in 1 until points.size) {
                    val fraction = (reveal * (points.size - 1) - (j - 1)).coerceIn(0.0, 1.0)
                    if (fraction <= 0) break
                    val a = points[j - 1]
                    val b = if (fraction == 1.0) points[j] else a.interpolate(points[j], fraction)
                    val x = sx(a.x())
                    val y = sy(a.y())
                    val tx = sx(b.x())
                    val ty = sy(b.y())
                    ink.edge(clip, x, y, tx, ty, color, thickness, dashed)
                    if (j == points.lastIndex && fraction == 1.0 && zoom >= .36 && view.contains(tx, ty))
                        ink.arrow(tx, ty, tx - x, ty - y, color)
                    if (j == 1 && edge.bidirectional && fraction == 1.0 && zoom >= .36 && view.contains(x, y))
                        ink.arrow(x, y, x - tx, y - ty, color)
                }
                if (emphasized && !reduced && playback.latestLink() == i && playback.running() && reveal == 1.0) {
                    val progress = (now % 1350) / 1350.0 * (points.size - 1)
                    val segment = progress.toInt()
                    val point = points[segment].interpolate(points[segment + 1], progress - segment)
                    if (world.contains(point.x(), point.y())) ink.mark(sx(point.x()), sy(point.y()), 1.8, rgb)
                }
                val label = route.label()
                val anchor = route.labelAnchor()
                if (label != null && anchor != null && zoom >= .60 && reveal >= .96 && label.intersects(world)) {
                    val center = label.center()
                    val end = Point(anchor.x().coerceIn(label.left(), label.right()), anchor.y().coerceIn(label.top(), label.bottom()))
                    if (center.distance(anchor) > 8)
                        ink.edge(clip, sx(anchor.x()), sy(anchor.y()), sx(end.x()), sy(end.y()), D.alpha(rgb, .62f), .9, false)
                }
            }
            g.flush()
            if (zoom >= .60) geometry.routing.index().visit(world) { i ->
                val edge = graph.edges[i]
                if (!visible[edge.from] || !visible[edge.to] || folded[edge.from]) return@visit
                val label = geometry.routing.routes()[i].label() ?: return@visit
                if (!label.intersects(world) || edgeReveal(edge, now, reduced) < .96) return@visit
                val quiet = trace != null && !trace.links()[i] || filtering && !matches[edge.from] && !matches[edge.to]
                drawCaption(g, label, captions[i], guiScale, if (quiet) D.MUTED else D.TEXT)
            }
            geometry.layout.index().visit(world) { i ->
                val fade = visibleOpacity[i]
                if (fade < .015f) return@visit
                val item = nodes[i]
                val box = geometry.layout.nodes()[i]
                val selectedNode = i == selected || playback.active(i)
                val found = filtering && matches[i]
                val related = trace == null || trace.upstream()[i] || trace.downstream()[i]
                val dimmed = !related || filtering && !found && !selectedNode
                val accent = when {
                    i == selected -> 0xff8de6f6.toInt()
                    playback.active(i) -> 0xff85f1cf.toInt()
                    trace?.cycle()?.get(i) == true -> 0xffe3a478.toInt()
                    found -> D.GOLD
                    else -> item.type.rgb() or 0xff000000.toInt()
                }
                val bg = when {
                    selectedNode -> SELECTED_FILL
                    i == hovered -> HOVER_FILL
                    else -> NODE_FILL
                }
                val border = D.alpha(accent, fade * if (selectedNode || found || i == hovered) 1f else if (dimmed) .28f else .6f)
                panel(g, screen(box), D.alpha(bg, fade), border, item.type.shape(), selectedNode)
                val titleAlpha = titleOpacity[i] * fade
                val x = sx(box.left())
                val y = sy(box.top())
                val marker = if (folded[i]) "+" else item.type.marker()
                if (zoom >= .34) {
                    if (titleAlpha >= .03f) at(g, x + zoom * 8, y + zoom * 10, guiScale) {
                        g.drawString(font, marker, 0, 0, D.alpha(accent, fade), false)
                    } else g.drawCenteredString(font, marker, sx(box.center().x()).roundToInt(),
                        (sy(box.center().y()) - 4).roundToInt(), accent)
                }
                if (titleAlpha < .03f) return@visit
                at(g, x + zoom * 24, y + zoom * 10, guiScale) {
                    val color = if (dimmed) DIM_TEXT else D.TEXT
                    if (selection?.node == i) item.title.block.draw(g, 0, 0, color, selection.range, 0xff365979.toInt())
                    else if (titleAlpha >= .98f) item.title.block.drawReadable(g, 0, 0, color, preferences, palette)
                    else item.title.block.draw(g, 0, 0, D.alpha(color, titleAlpha))
                    val baseline = item.title.height + 5
                    val subtitle = annotationOpacity[i] * fade
                    if (subtitle > .03f) g.drawString(font, item.subtitle, 0, baseline, D.alpha(accent, subtitle), false)
                    val details = detailOpacity[i] * fade
                    if (details > .03f && item.detail != null)
                        g.drawString(font, item.detail, 0, baseline + 11, D.alpha(D.BODY, details), false)
                }
                if (zoom >= .95 && item.item != null) at(g, sx(box.right() - 23), y + zoom * 11, guiScale) {
                    g.renderItem(item.item, 0, 0)
                }
            }
            if (zoom >= .80) {
                val ports = ResearchInk(g)
                geometry.routing.index().visit(world) { i ->
                    val edge = graph.edges[i]
                if (!visible[edge.from] || !visible[edge.to] || folded[edge.from] || edgeReveal(edge, now, reduced) < .96) return@visit
                    val route = geometry.routing.routes()[i]
                    val selectedEdge = selected == edge.from || selected == edge.to || playback.latestLink() == i
                    val color = if (selectedEdge) 0xff83dbea.toInt() else 0xff7696ad.toInt()
                    for (endpoint in listOf(route.points().first(), route.points().last())) {
                        if (world.contains(endpoint.x(), endpoint.y()))
                            ports.mark(sx(endpoint.x()), sy(endpoint.y()), if (selectedEdge) 1.8 else 1.1, color)
                    }
                }
            }
            val labelScale = landmarkScale(guiScale)
            for ((index, title, bounds) in landmarkLabels) {
                val x = bounds.left().roundToInt()
                val y = bounds.top().roundToInt()
                val w = bounds.width().roundToInt()
                val h = bounds.height().roundToInt()
                val accent = when {
                    index == selected || index == hovered -> D.CYAN
                    filtering && matches[index] -> D.GOLD
                    else -> D.DIVIDER
                }
                D.box(g, x, y, w, h, D.HEADER, accent, 3f)
                D.label(g, font, title, x + 5, y + 3, w - 10,
                    if (filtering && !matches[index] && index != selected) D.MUTED else D.TEXT, labelScale)
            }
        } finally {
            g.disableScissor()
        }
        if (selected >= 0 && titleOpacity[selected] > .95f && zoom >= .95) {
            val item = nodes[selected]
            val box = geometry.layout.nodes()[selected]
            val svg = item.vector?.takeIf { item.item == null && box.intersects(world) }?.let(GuideResources::vector)
            if (svg != null) {
                val seconds = if (!reduced && svg.animated() && playback.running()) (now - firstFrame) / 1000.0 else 0.0
                svg.draw(g, seconds, sx(box.right() - 25).toFloat(), sy(box.top() + 10).toFloat(),
                    (20 * zoom).toFloat(), (20 * zoom).toFloat(), view.left().toInt(), view.top().toInt(),
                    view.right().toInt(), view.bottom().toInt())
            }
        }
    }

    private fun panel(g: GuiGraphics, box: Box, fill: Int, border: Int, shape: GraphNodeTypes.Shape, selected: Boolean) {
        val l = box.left().roundToInt()
        val t = box.top().roundToInt()
        val r = maxOf(l + 1, box.right().roundToInt())
        val b = maxOf(t + 1, box.bottom().roundToInt())
        if (r - l <= 8 || b - t <= 8) {
            g.fill(l, t, r, b, border)
            return
        }
        val radius = when (shape) {
            GraphNodeTypes.Shape.CAPSULE -> 11f
            GraphNodeTypes.Shape.NOTE -> 1f
            GraphNodeTypes.Shape.CUT_CORNERS -> 6f
            else -> 3f
        } * camera.scale().toFloat()
        D.box(g, l, t, r - l, b - t, fill, border, radius)
        if (r - l > 12 && b - t > 12) {
            if (selected || shape == GraphNodeTypes.Shape.DOUBLE) g.fill(l + 4, t + 5, l + 6, b - 5, border)
            if (shape == GraphNodeTypes.Shape.NOTE) g.fill(l + 5, b - 4, r - 5, b - 3, border)
        }
    }

    private fun drawCaption(g: GuiGraphics, label: Box, caption: Caption, guiScale: Double, color: Int) {
        val bounds = screen(label)
        val x = bounds.left().roundToInt()
        val y = bounds.top().roundToInt()
        D.box(g, x, y, bounds.width().roundToInt(), bounds.height().roundToInt(), 0xff142130.toInt(), 0xff3f5770.toInt(), 3f)
        at(g, bounds.left() + 7 * camera.scale(), bounds.top() + 3 * camera.scale(), guiScale) {
            caption.rows.forEachIndexed { i, line -> g.drawString(font, line, 0, i * 11, color, false) }
        }
    }

    private inline fun at(g: GuiGraphics, x: Double, y: Double, pixelScale: Double, draw: () -> Unit) {
        g.pose().pushPose()
        try {
            g.pose().translate((x * pixelScale).roundToInt() / pixelScale, (y * pixelScale).roundToInt() / pixelScale, 0.0)
            g.pose().scale(camera.scale().toFloat(), camera.scale().toFloat(), 1f)
            draw()
        } finally {
            g.pose().popPose()
        }
    }

    private fun grid(g: GuiGraphics) {
        var step = 36 * camera.scale()
        while (step < 20) step *= 2
        while (step > 72) step /= 2
        val l = view.left().toInt()
        val t = view.top().toInt()
        val r = view.right().toInt()
        val b = view.bottom().toInt()
        var x = sx(0.0)
        x -= floor((x - l) / step) * step
        while (x < r) {
            g.vLine(x.roundToInt(), t, b - 1, 0xff101b29.toInt())
            x += step
        }
        var y = sy(0.0)
        y -= floor((y - t) / step) * step
        while (y < b) {
            g.hLine(l, r - 1, y.roundToInt(), 0xff101b29.toInt())
            y += step
        }
    }

    private fun edgeReveal(edge: GraphDocument.Edge, now: Long, reduced: Boolean): Double =
        if (reduced) 1.0 else ((now - firstFrame - minOf(topology.rank(edge.from), 8) * 24) / 150.0).coerceIn(0.0, 1.0)

    data class MapProjection(val x: Double, val y: Double, val scaleX: Double, val scaleY: Double) {
        fun world(x: Double, y: Double) = Point((x - this.x) / scaleX, (y - this.y) / scaleY)
    }

    fun minimap(g: GuiGraphics, geometry: Geometry, area: Box, selected: Int): MapProjection {
        val bounds = geometry.layout.bounds().inflate(12.0)
        val sx = (area.width() - 6) / bounds.width()
        val sy = (area.height() - 6) / bounds.height()
        val uniform = minOf(sx, sy)
        val scaleX = minOf(sx, 4 * uniform)
        val scaleY = minOf(sy, 4 * uniform)
        val origin = MapProjection(area.center().x() - bounds.center().x() * scaleX,
            area.center().y() - bounds.center().y() * scaleY, scaleX, scaleY)
        val left = area.left().toInt()
        val top = area.top().toInt()
        val right = area.right().toInt()
        val bottom = area.bottom().toInt()
        if (mapGeometry !== geometry || mapWidth != right - left || mapHeight != bottom - top) {
            mapGeometry = geometry
            mapWidth = right - left
            mapHeight = bottom - top
            val used = mutableSetOf<Pair<Int, Int>>()
            mapDots = geometry.layout.nodes().mapIndexedNotNull { i, box ->
                val point = box.center()
                val x = (origin.x + point.x() * scaleX - left).roundToInt()
                val y = (origin.y + point.y() * scaleY - top).roundToInt()
                if (used.add(x to y)) Triple(i, x, y) else null
            }
        }
        g.fill(left, top, right, bottom, 0xff101c29.toInt())
        g.enableScissor(left, top, right, bottom)
        try {
            for ((i, x, y) in mapDots) g.fill(left + x, top + y, left + x + 2, top + y + 2,
                if (i == selected) D.CYAN else 0xff708da4.toInt())
            val x = (origin.x + wx(view.left()) * scaleX).roundToInt()
            val y = (origin.y + wy(view.top()) * scaleY).roundToInt()
            val r = (origin.x + wx(view.right()) * scaleX).roundToInt()
            val b = (origin.y + wy(view.bottom()) * scaleY).roundToInt()
            g.renderOutline(x, y, (r - x).coerceAtLeast(1), (b - y).coerceAtLeast(1), D.CYAN)
        } finally {
            g.disableScissor()
        }
        g.renderOutline(left, top, right - left, bottom - top, D.LINE)
        return origin
    }

    companion object {
        const val CANVAS = 0xff0a1320.toInt()
        private const val NODE_FILL = 0xff142234.toInt()
        private const val SELECTED_FILL = 0xff20374b.toInt()
        private const val HOVER_FILL = 0xff1a2d40.toInt()
        private const val DIM_TEXT = 0xff9aafbf.toInt()
        private val DASHED = setOf(GraphDocument.Relation.FEEDBACK, GraphDocument.Relation.WAITING,
            GraphDocument.Relation.ASYNC, GraphDocument.Relation.OPTIONAL)
    }
}
