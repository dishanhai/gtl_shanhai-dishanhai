package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import org.apache.logging.log4j.LogManager
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
import net.minecraft.locale.Language
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.math.BigInteger
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import kotlin.math.roundToInt

internal class StellarResearchCanvas {
    enum class Status(val key: String) {
        COMPLETE("complete"), STAGE("stage_locked"), STRUCTURE("structure_locked"), DEPENDENCIES("dependencies"),
        CAPPED("capped"), POINTS("points"), AVAILABLE("available"), REPEATABLE("repeatable");

        val available get() = this == AVAILABLE || this == REPEATABLE
    }

    data class Selection(
        val id: String, val technology: StellarEvolutionRules.Technology, val level: Int, val cost: BigInteger,
        val missing: BigInteger, val maximum: Int, val status: String, val queue: Int, val priority: Int
    )

    private data class Requirements(val stage: Int, val operating: Int, val cap: Long, val potential: Long, val balance: BigInteger)

    private var source: CompoundTag? = null
    private var layout: CompletableFuture<StellarResearchGraph>? = null
    private var projection: CompletableFuture<StellarResearchGraph>? = null
    private var layoutFailed = false
    var failed = false
        private set
    val loading get() = layout != null || projection != null
    private var desiredView = StellarResearchGraph.View.STELLAR
    private var animateProjection = true
    private var transition: Projection? = null
    private var progress = 1.0
    private var moduleOrigins = emptyMap<String, ResearchArea>()
    private var moduleStarted = 0L
    private var moduleProgress = 1.0
    private data class Projection(
        val source: StellarResearchGraph, val origin: StellarResearchCamera.Pose,
        val destination: StellarResearchCamera.Pose, val started: Long
    )
    private val poses = mutableMapOf<StellarResearchGraph.View, StellarResearchCamera.Pose>()
    data class SavedView(val projection: StellarResearchGraph.View, val id: String, val pose: StellarResearchCamera.Pose,
                         val levels: CompoundTag?)
    private var savedView: SavedView? = null
    private var focusOnRefresh = true
    enum class Scope { ALL, LOCAL, STAGE, PREREQUISITES, AVAILABLE }
    var scope = Scope.ALL
    var showAllLinks = false
    var statusFilter: Status? = null
    var graph = StellarResearchGraph(CompoundTag())
        private set
    val camera = StellarResearchCamera()
    private val renderer = StellarResearchGraphRenderer()
    private var searchSuggestions = false
    private var searchCache: Triple<StellarResearchGraph, Language, String>? = null
    private var searchMatches = emptyList<StellarResearchGraph.Node>()
    var searchChoice = 0
        private set
    private val search by lazy {
        EditBox(Minecraft.getInstance().font, 8, 47, 104, 12, label("search")).apply {
            setMaxLength(64)
            setResponder { query ->
                searchChoice = 0
                if (!searchSuggestions) find(query)
            }
        }
    }
    var view = previewArea(114)
        private set
    var selected = ""
        private set
    var branch: StellarResearchGraph.Branch? = null
        private set
    var pathEnabled = true
    var path: Set<String> = emptySet()
        private set
    private var linkedPath: Set<String>? = null
    val visualPath get() = linkedPath ?: path
    var forward: List<String> = emptyList()
        private set
    private var levels = CompoundTag()
    private var queued = emptySet<String>()
    var queuePaused = false
        private set
    private var requirements: Requirements? = null
    private var researchSource: CompoundTag? = null
    private var selectedState: Selection? = null
    private var planned: Plan? = null
    private var statuses = emptyMap<String, Status>()
    private var costs = emptyMap<String, BigInteger>()
    private var totals = emptyMap<StellarResearchGraph.Branch, Triple<Int, Int, Int>>()
    private val hitCandidates = ArrayList<StellarResearchGraph.Node>()
    private var dragButton = -1
    private var lastClick = -1L
    private var lastClicked = ""
    val favorites = linkedSetOf<String>()
    var completed = 0
        private set
    val activeStage get() = requirements?.stage ?: -1

    fun initialize(tag: CompoundTag, first: String) {
        if (!tag.contains("nodes")) return
        if (tag !== source) {
            source = tag
            failed = false
            layoutFailed = false
            layout?.cancel(false)
            projection?.cancel(false)
            projection = null
            if (tag.getList("nodes", Tag.TAG_COMPOUND.toInt()).size >= 500) {
                layout = CompletableFuture.supplyAsync({ StellarResearchGraph(tag) }, Util.backgroundExecutor())
            } else {
                layout = null
                installGraph(StellarResearchGraph(tag), first)
            }
        }
        val pending = layout
        if (pending?.isDone == true) {
            layout = null
            finishGraph(pending, true)?.let { installGraph(it, first) }
        }
        val next = projection
        if (next?.isDone == true) {
            projection = null
            finishGraph(next, false)?.let(::changeProjection)
        }
    }

    private fun finishGraph(task: CompletableFuture<StellarResearchGraph>, initial: Boolean): StellarResearchGraph? =
        try {
            task.join()
        } catch (failure: CompletionException) {
            failed = true
            layoutFailed = initial
            LogManager.getLogger("gt_shanhai:stellar_research").warn("Research graph preparation failed", failure.cause)
            null
        }

    fun retry() {
        if (!failed) return
        failed = false
        if (layoutFailed) source = null
        else project(desiredView, animateProjection)
    }

    private fun installGraph(next: StellarResearchGraph, first: String) {
        graph = next
        poses.clear()
        requirements = null
        researchSource = null
        if (selected !in graph.byId) {
            (graph.byId[first] ?: graph.nodes.firstOrNull())?.let {
                select(it.id)
                focusOnRefresh = true
            }
        } else select(selected)
        if (desiredView != graph.view) project(desiredView)
    }

    fun project(target: StellarResearchGraph.View, animate: Boolean = true) {
        desiredView = target
        animateProjection = animate
        projection?.cancel(false)
        projection = null
        if (!animate) {
            transition = null
            moduleOrigins = emptyMap()
        }
        if (layout != null || layoutFailed) return
        failed = false
        if (graph.view == target) return
        val actual = graph
        if (actual.nodes.size >= 500 && target != StellarResearchGraph.View.STELLAR) {
            projection = CompletableFuture.supplyAsync({ actual.project(target) }, Util.backgroundExecutor())
        } else changeProjection(actual.project(target))
    }

    fun expandModules(boxes: Map<StellarResearchSystems.Module, ResearchArea>, now: Long) {
        if (boxes.isEmpty() || graph.nodes.size > 500 || StarLifterTerminalView.reducedMotion()) return
        moduleOrigins = buildMap {
            for (node in graph.nodes) boxes[StellarResearchSystems.forEffect(node.effect, node.promotes)]?.let { put(node.id, it) }
        }
        moduleStarted = now
        moduleProgress = 0.0
    }

    private fun changeProjection(projected: StellarResearchGraph) {
        val old = graph
        val origin = camera.pose
        poses[graph.view] = camera.pose
        graph = projected
        val previous = poses[graph.view]
        if (previous != null) camera.restore(previous)
        else if (requirements != null) focusResearch(immediate = true, preferred = selected)
        else focusOnRefresh = true
        applySavedView()
        transition = if (animateProjection && old.nodes.isNotEmpty() && !StarLifterTerminalView.reducedMotion())
            Projection(old, origin, camera.pose, motion().nowMs()) else null
        progress = if (transition == null) 1.0 else 0.0
    }

    data class Plan(val technologies: Set<String>, val stages: List<StellarResearchGraph.Stage>, val cost: BigInteger)

    fun researchPlan(): Plan {
        planned?.let { return it }
        val node = graph.byId[selected] ?: return Plan(emptySet(), emptyList(), BigInteger.ZERO)
        val gates = graph.stages.filter { it.value > activeStage && it.value <= node.stage && it.value > 0 }
        val technologies = buildSet {
            for (gate in gates) addAll(graph.ancestry(gate.prerequisite))
            addAll(path)
            removeAll { level(it) > 0 && (it != selected || node.growth == 0) }
            if (status(node.id) == Status.CAPPED) remove(node.id)
        }
        val cost = technologies.fold(BigInteger.ZERO) { total, id -> total + cost(id) } +
                gates.fold(BigInteger.ZERO) { total, gate -> total + gate.cost.toBigInteger() }
        return Plan(technologies, gates, cost).also { planned = it }
    }

    private var certification: CompoundTag? = null
    private var certificateStates = CompoundTag()
    private var observedCertificate = ""
    private var observedCertificateState: StellarEngineeringCertification.State? = null
    private var certificatePulseAt = Long.MIN_VALUE

    fun observeCertification(now: Long): StellarEngineeringCertification.State? {
        val id = selected.takeIf { graph.byId[it]?.engineeringNode == true }.orEmpty()
        val state = if (id.isEmpty()) null else certificate(id)
        val changed = id == observedCertificate && state != observedCertificateState
        if (id != observedCertificate) certificatePulseAt = Long.MIN_VALUE
        if (changed && state == StellarEngineeringCertification.State.CERTIFIED) certificatePulseAt = now
        observedCertificate = id
        observedCertificateState = state
        return state.takeIf { changed }
    }

    fun certificationPulse(id: String, now: Long): Double? =
        if (id == observedCertificate && certificatePulseAt != Long.MIN_VALUE && now - certificatePulseAt in 0..900)
            (now - certificatePulseAt) / 900.0 else null

    @JvmOverloads
    fun refresh(evolution: CompoundTag, research: CompoundTag, certificates: CompoundTag = EMPTY_CERTIFICATES) {
        if (!evolution.contains("research") || !research.contains("levels")) return
        val state = Requirements(evolution.getInt("stage"), evolution.getInt("operating"), evolution.getLong("parallelCap"),
            evolution.getLong("theoretical"), evolution.getString("research").toBigInteger())
        if (requirements == state && research === researchSource && certification === certificates) return
        certification = certificates
        certificateStates = certificates.getCompound("states")
        val nextLevels = research.getCompound("levels")
        if (research !== researchSource) {
            queued = research.getList("queue", Tag.TAG_COMPOUND.toInt()).mapTo(HashSet()) { (it as CompoundTag).getString("id") }
            queuePaused = research.getBoolean("paused")
        }
        if (requirements == null || nextLevels != levels) {
            levels = nextLevels
            costs = graph.nodes.mapNotNull { node ->
                val tech = node.tech ?: return@mapNotNull null
                node.id to if (node.growth == 0 && level(node.id) > 0) BigInteger.ZERO else tech.cost(level(node.id), 1)
            }.toMap()
        }
        researchSource = research
        requirements = state
        selectedState = null
        planned = null
        statuses = graph.nodes.associate { it.id to status(it, state) }
        val counts = Array(StellarResearchGraph.Branch.entries.size) { IntArray(3) }
        completed = 0
        for (node in graph.nodes) {
            val stats = counts[node.branch.ordinal]
            stats[0]++
            if (level(node.id) > 0 && node.growth == 0) stats[1]++
            if (status(node.id).available) stats[2]++
            if (!node.engineeringNode && level(node.id) > 0) completed++
        }
        totals = StellarResearchGraph.Branch.entries.associateWith {
            val values = counts[it.ordinal]
            Triple(values[0], values[1], values[2])
        }
        if (focusOnRefresh && graph.nodes.isNotEmpty()) {
            focusOnRefresh = false
            focusResearch(immediate = true)
        }
        applySavedView()
    }

    fun savedView(): SavedView? = savedView ?: selected.takeIf(String::isNotEmpty)?.let {
        SavedView(graph.view, it, camera.pose, levels.takeIf { requirements != null })
    }

    fun restoreView(value: SavedView) {
        savedView = value
        applySavedView()
    }

    private fun applySavedView() {
        val saved = savedView ?: return
        if (saved.projection != graph.view || requirements == null || graph.nodes.isEmpty()) return
        savedView = null
        if (saved.id in graph.byId) {
            focusOnRefresh = false
            select(saved.id)
            camera.restore(saved.pose)
        }
    }

    fun selection(): Selection? {
        selectedState?.let { return it }
        val node = graph.byId[selected] ?: return null
        val state = requirements ?: return null
        val tech = node.tech ?: return null
        val level = level(node.id)
        val cost = costs[node.id] ?: BigInteger.ZERO
        val status = status(node.id)
        val maximum = if (status.available) tech.affordable(level, useful(node, state), state.balance) else 0
        val queue = researchSource?.getList("queue", Tag.TAG_COMPOUND.toInt()) ?: return null
        val priority = queue.indexOfFirst { (it as CompoundTag).getString("id") == node.id } + 1
        val count = if (priority > 0) queue.getCompound(priority - 1).getInt("levels") else 0
        return Selection(node.id, tech, level, cost, (cost - state.balance).max(BigInteger.ZERO), maximum,
            status.key, count, priority).also { selectedState = it }
    }

    fun status(id: String) = statuses[id] ?: Status.STAGE
    fun certificate(id: String): StellarEngineeringCertification.State =
        StellarEngineeringCertification.State.entries[certificateStates.getByte(id).toInt()]
    fun tasks(id: String) = researchSource?.getCompound("tasks")?.getList(id, Tag.TAG_COMPOUND.toInt()).orEmpty()
        .filterIsInstance<CompoundTag>()
    fun level(id: String) = if (certificateStates.contains(id)) {
        if (certificate(id) == StellarEngineeringCertification.State.CERTIFIED) 1 else 0
    } else levels.getInt(id)
    fun queued(id: String) = id in queued
    fun cost(id: String): BigInteger = costs[id] ?: BigInteger.ZERO
    fun statistics(branch: StellarResearchGraph.Branch) = totals[branch] ?: Triple(0, 0, 0)

    private fun status(node: StellarResearchGraph.Node, state: Requirements): Status = when {
        node.engineeringNode -> when (certificate(node.id)) {
            StellarEngineeringCertification.State.CERTIFIED -> Status.COMPLETE
            StellarEngineeringCertification.State.INVALIDATED, StellarEngineeringCertification.State.FAILED -> Status.STRUCTURE
            StellarEngineeringCertification.State.AVAILABLE -> Status.AVAILABLE
            else -> Status.STAGE
        }
        node.growth == 0 && level(node.id) > 0 -> Status.COMPLETE
        state.stage < node.stage -> Status.STAGE
        state.operating < node.stage -> Status.STRUCTURE
        node.dependencies.any { level(it) == 0 } -> Status.DEPENDENCIES
        tasks(node.id).any { it.getBoolean("blocking") } -> Status.DEPENDENCIES
        level(node.id) == Int.MAX_VALUE || useful(node, state) == 0 -> Status.CAPPED
        (costs[node.id] ?: BigInteger.ZERO) > state.balance -> Status.POINTS
        node.growth == 0 -> Status.AVAILABLE
        else -> Status.REPEATABLE
    }

    private fun useful(node: StellarResearchGraph.Node, state: Requirements) =
        if (node.growth > 0 && node.effect == "parallel")
            StellarEvolutionProgress.usefulParallelLevels(state.potential, state.cap, checkNotNull(node.tech).bonus())
        else Int.MAX_VALUE

    fun drawPreview(g: GuiGraphics, sx: Int, sy: Int, shift: Int, end: Int, mx: Int, my: Int, pending: String) {
        setSearch(8, 47, 109)
        drawSearch(g, mx, my)
        val area = previewArea(end)
        g.fill(8, 61, 153, end, 0xff080f21.toInt())
        render(g, area, sx + shift, sy, mx.toDouble(), my.toDouble(), motion().nowMs(),
            StarLifterTerminalView.reducedMotion(), pending)
    }

    fun render(g: GuiGraphics, area: ResearchArea, sx: Int, sy: Int, mx: Double, my: Double, now: Long,
               reduced: Boolean, pending: String, show: StellarResearchGraphRenderer.Show? = null,
               budget: StellarResearchRenderBudget? = null) {
        view = area
        StarLifterProfile.begin("stellar.research.motion.camera", false).use { camera.advance(now, reduced) }
        transition?.let {
            val t = if (reduced) 1.0 else ((now - it.started) / 530.0).coerceIn(0.0, 1.0)
            progress = t * t * (3 - 2 * t)
            if (t >= 1.0) transition = null
        }
        if (moduleOrigins.isNotEmpty()) {
            val t = if (reduced) 1.0 else ((now - moduleStarted) / 550.0).coerceIn(0.0, 1.0)
            moduleProgress = t * t * (3 - 2 * t)
            if (t >= 1.0) moduleOrigins = emptyMap()
        }
        g.enableScissor(sx + area.left.roundToInt(), sy + area.top.roundToInt(), sx + area.right.roundToInt(),
            sy + area.bottom.roundToInt())
        try {
            StarLifterProfile.begin("StarLifterUI.ResearchGraph", true).use {
                renderer.draw(g, this, mx, my, now, reduced, pending, show, budget)
            }
        } finally {
            g.disableScissor()
        }
    }

    fun hit(x: Double, y: Double): StellarResearchGraph.Node? {
        if (!view.contains(x, y)) return null
        if (morphing) return graph.nodes.asSequence().filter(::shows).filter {
            StellarResearchGraphRenderer.contains(it, (x - screenX(it)) / camera.pose.scale + it.x,
                (y - screenY(it)) / camera.pose.scale + it.y, 3 / camera.pose.scale)
        }.minByOrNull {
            val dx = x - screenX(it)
            val dy = y - screenY(it)
            dx * dx + dy * dy
        }
        val wx = camera.worldX(view, x)
        val wy = camera.worldY(view, y)
        val tolerance = 3 / camera.pose.scale
        graph.visibleNodes(ResearchArea(wx, wy, wx, wy).expand(tolerance), hitCandidates)
        return hitCandidates.asSequence().filter(::shows).filter {
            StellarResearchGraphRenderer.contains(it, wx, wy, tolerance)
        }.minByOrNull { (it.x - wx) * (it.x - wx) + (it.y - wy) * (it.y - wy) }
    }

    val morphing get() = transition != null || moduleOrigins.isNotEmpty()

    fun screenX(node: StellarResearchGraph.Node): Double {
        val end = camera.screenX(view, node.x)
        moduleOrigins[node.id]?.let { return it.cx + (end - it.cx) * moduleProgress }
        val shift = transition ?: return end
        val before = shift.source.byId[node.id] ?: return end
        val start = view.cx + (before.x - shift.origin.x) * shift.origin.scale
        return mix(start + (shift.destination.x - camera.pose.x) * camera.pose.scale, end)
    }

    fun screenY(node: StellarResearchGraph.Node): Double {
        val end = camera.screenY(view, node.y)
        moduleOrigins[node.id]?.let { return it.cy + (end - it.cy) * moduleProgress }
        val shift = transition ?: return end
        val before = shift.source.byId[node.id] ?: return end
        val start = view.cy + (before.y - shift.origin.y) * shift.origin.scale
        return mix(start + (shift.destination.y - camera.pose.y) * camera.pose.scale, end)
    }

    fun edgeX(edge: StellarResearchGraph.Edge, index: Int): Double {
        val end = camera.screenX(view, edge.x[index])
        if (moduleOrigins.isNotEmpty()) {
            val from = moduleOrigins[edge.from.id]?.cx ?: camera.screenX(view, edge.from.x)
            val to = moduleOrigins[edge.to.id]?.cx ?: camera.screenX(view, edge.to.x)
            val at = from + (to - from) * index / edge.x.lastIndex
            return at + (end - at) * moduleProgress
        }
        val shift = transition ?: return end
        val old = shift.source.edge(edge.from.id, edge.to.id) ?: return end
        val at = index.toDouble() / edge.x.lastIndex
        return mix(view.cx + (old.sample(old.x, at) - shift.origin.x) * shift.origin.scale +
            (shift.destination.x - camera.pose.x) * camera.pose.scale, end)
    }

    fun edgeY(edge: StellarResearchGraph.Edge, index: Int): Double {
        val end = camera.screenY(view, edge.y[index])
        if (moduleOrigins.isNotEmpty()) {
            val from = moduleOrigins[edge.from.id]?.cy ?: camera.screenY(view, edge.from.y)
            val to = moduleOrigins[edge.to.id]?.cy ?: camera.screenY(view, edge.to.y)
            val at = from + (to - from) * index / edge.y.lastIndex
            return at + (end - at) * moduleProgress
        }
        val shift = transition ?: return end
        val old = shift.source.edge(edge.from.id, edge.to.id) ?: return end
        val at = index.toDouble() / edge.y.lastIndex
        return mix(view.cy + (old.sample(old.y, at) - shift.origin.y) * shift.origin.scale +
            (shift.destination.y - camera.pose.y) * camera.pose.scale, end)
    }

    private fun mix(from: Double, to: Double) = from + (to - from) * progress

    fun preserveAnchor(previous: ResearchArea, next: ResearchArea) {
        val node = graph.byId[selected] ?: return
        if (next == previous || next.width <= 32 || next.height <= 32) return
        val x = camera.screenX(previous, node.x)
        val y = camera.screenY(previous, node.y)
        if (!previous.contains(x, y)) return
        val dx = next.cx - previous.cx + x - x.coerceIn(next.left + 16, next.right - 16)
        val dy = next.cy - previous.cy + y - y.coerceIn(next.top + 16, next.bottom - 16)
        camera.translate(dx / camera.pose.scale, dy / camera.pose.scale)
    }

    fun setSearch(x: Int, y: Int, width: Int, framed: Boolean = true) {
        searchSuggestions = !framed
        search.x = x
        search.y = y
        search.width = width
        search.setBordered(framed)
    }

    fun drawSearch(g: GuiGraphics, mx: Int, my: Int) {
        search.render(g, mx, my, 0f)
        if (search.value.isEmpty() && !search.isFocused) {
            val font = Minecraft.getInstance().font
            val hint = Language.getInstance().getVisualOrder(font.substrByWidth(label("search"), search.width - 3))
            g.drawString(font, hint, search.x, search.y,
                0xffa8bdd1.toInt(), false)
        }
    }
    fun focusSearch() {
        search.isFocused = true
        search.setCursorPosition(search.value.length)
        search.setHighlightPos(0)
    }

    fun click(mx: Double, my: Double, button: Int): Boolean {
        if (search.mouseClicked(mx, my, button)) {
            search.isFocused = true
            return true
        }
        search.isFocused = false
        if (!view.contains(mx, my)) return false
        if (button == 1) {
            hit(mx, my)?.let { select(it.id) }
            return true
        }
        if (button != 0 && button != 2) return false
        dragButton = button
        camera.begin(motion().nowMs())
        return true
    }

    fun drag(button: Int, dx: Double, dy: Double): Boolean {
        if (dragButton != button) return false
        camera.drag(dx, dy, motion().nowMs())
        return true
    }

    @JvmOverloads
    fun release(mx: Double, my: Double, button: Int, inspect: (() -> Unit)? = null): Boolean {
        if (dragButton != button) return false
        dragButton = -1
        val now = motion().nowMs()
        if (camera.release(now, StarLifterTerminalView.reducedMotion()) && button == 0) {
            hit(mx, my)?.let {
                val double = it.id == lastClicked && lastClick >= 0 && now - lastClick < 310
                select(it.id)
                if (double) {
                    focus(it.id)
                    inspect?.invoke()
                }
                lastClicked = if (double) "" else it.id
                lastClick = now
            }
        }
        return true
    }

    fun wheel(mx: Double, my: Double, amount: Double): Boolean {
        if (!view.contains(mx, my)) return false
        camera.zoom(view, mx, my, amount, StarLifterTerminalView.reducedMotion())
        return true
    }

    fun key(key: Int, scan: Int, modifiers: Int): Boolean {
        if (key == GLFW.GLFW_KEY_F && modifiers and GLFW.GLFW_MOD_CONTROL != 0) {
            focusSearch()
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && camera.cancel()) {
            dragButton = -1
            return true
        }
        if (!search.isFocused) return false
        if (key == GLFW.GLFW_KEY_A && modifiers and GLFW.GLFW_MOD_CONTROL != 0) {
            focusSearch()
            return true
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_TAB) {
            search.isFocused = false
            if (key == GLFW.GLFW_KEY_ENTER) search.value = ""
            return key != GLFW.GLFW_KEY_TAB
        }
        return search.keyPressed(key, scan, modifiers)
    }

    fun searchText(): String = search.value

    fun searching() = searchSuggestions && search.isFocused && search.value.isNotBlank()

    fun searchChoices(): List<StellarResearchGraph.Node> {
        if (!searchSuggestions || !search.isFocused || search.value.isBlank()) return emptyList()
        val query = search.value.trim().lowercase(Locale.ROOT)
        val key = Triple(graph, Language.getInstance(), query)
        if (searchCache != key) {
            searchCache = key
            searchMatches = graph.nodes.mapNotNull { node ->
                val alias = if (node.id == "stellar_core_matrix") label("search_alias.stellar_core_matrix").string else ""
                StellarResearchGuidance.matchScore(query, node.id, name(node.id).string, alias)?.let { it to node }
            }.sortedWith(compareBy({ it.first }, { it.second.id })).take(6).map { it.second }
            searchChoice = 0
        }
        return searchMatches
    }

    fun moveSearchChoice(delta: Int) {
        val count = searchChoices().size
        if (count > 0) searchChoice = Math.floorMod(searchChoice + delta, count)
    }

    fun finishSearch() {
        search.isFocused = false
        search.value = ""
    }

    fun typed(codePoint: Char, modifiers: Int) = search.isFocused && search.charTyped(codePoint, modifiers)

    fun close() {
        search.isFocused = false
        dragButton = -1
        camera.cancel()
    }

    fun releaseGraphPass() = renderer.release()

    fun dispose() {
        close()
        releaseGraphPass()
        if (layout?.cancel(false) == true || layoutFailed) source = null
        layout = null
        projection?.cancel(false)
        projection = null
    }

    fun cycleBranch() {
        val index = (branch?.ordinal ?: -1) + 1
        focusBranch(StellarResearchGraph.Branch.entries.getOrNull(index))
    }

    fun branchTitle(value: StellarResearchGraph.Branch): Component = label("branch." + value.name.lowercase(Locale.ROOT))

    fun branch(): Component = branch?.let(::branchTitle) ?: label("all_branches")

    fun focusBranch(value: StellarResearchGraph.Branch?) {
        if (value != null && branch == value) {
            branch = null
            focusResearch()
            return
        }
        branch = value
        if (value == null) {
            overview()
        } else {
            val group = graph.nodes.filter { it.branch == value }
            if (group.isNotEmpty()) {
                val target = group.firstOrNull { it.stage == activeStage && status(it.id).available }
                    ?: group.firstOrNull { it.stage == activeStage }
                    ?: group.minBy { kotlin.math.abs(it.stage - activeStage) }
                select(target.id)
                camera.focus(target.x, target.y, RESEARCH_SCALE)
            }
        }
    }

    fun overview() {
        branch = null
        statusFilter = null
        scope = Scope.ALL
        camera.fit(view, graph.bounds)
    }

    fun focusResearch(immediate: Boolean = false, preferred: String = "") {
        val current = graph.stageNodes(activeStage)
        val target = graph.byId[preferred] ?: current.firstOrNull { !it.engineeringNode && status(it.id).available && it.promotes == 0 }
            ?: current.firstOrNull { !it.engineeringNode && status(it.id) == Status.POINTS && it.promotes == 0 }
            ?: graph.landmark(activeStage) ?: graph.byId[selected] ?: return
        if (preferred.isEmpty()) {
            branch = null
            scope = Scope.ALL
            statusFilter = null
        }
        select(target.id)
        camera.focus(target.x, target.y, RESEARCH_SCALE, immediate)
    }

    @JvmOverloads
    fun focus(id: String, anchorX: Double? = null) {
        val node = graph.byId[id] ?: return
        if (!shows(node)) {
            branch = null
            scope = Scope.ALL
            statusFilter = null
        }
        select(id)
        val scale = maxOf(RESEARCH_SCALE, camera.pose.scale)
        val offset = if (anchorX == null) 0.0 else (view.cx - anchorX) / scale
        camera.focus(node.x + offset, node.y, scale)
    }

    fun focusRelated(id: String, anchorX: Double?) {
        val origin = selected
        val originatingPath = path
        focus(id, anchorX)
        if (id == origin || id != selected || origin.isEmpty()) return
        val target = when {
            id in originatingPath -> origin
            origin in path -> id
            else -> return
        }
        val start = if (target == origin) id else origin
        val ancestors = if (target == origin) originatingPath else path
        linkedPath = buildSet {
            val route = HashSet<String>()
            val pending = ArrayDeque<String>()
            pending.add(start)
            while (pending.isNotEmpty()) {
                val current = pending.removeLast()
                if (route.add(current)) for (child in graph.children[current].orEmpty()) {
                    if (child in ancestors) pending.add(child)
                }
            }
            addAll(path)
            addAll(route)
        }
    }

    fun focusStage(stage: Int) {
        graph.landmark(stage)?.let { focus(it.id) }
    }

    fun nextAvailable() {
        val visible = graph.nodes.filter { shows(it) && status(it.id).available }
        val index = visible.indexOfFirst { it.id == selected }
        val next = if (visible.isEmpty()) graph.nodes.firstOrNull { status(it.id).available }
            else visible[(index + 1) % visible.size]
        if (next != null) focus(next.id)
    }

    fun navigate(dx: Int, dy: Int) {
        val origin = graph.byId[selected] ?: return
        val candidate = graph.nodes.asSequence().filter(::shows).filter {
            (it.x - origin.x) * dx + (it.y - origin.y) * dy > 1
        }.minByOrNull {
            val x = it.x - origin.x
            val y = it.y - origin.y
            x * x + y * y + 2 * (x * dy + y * dx) * (x * dy + y * dx)
        }
        if (candidate != null) focus(candidate.id)
    }

    fun shows(node: StellarResearchGraph.Node): Boolean {
        if (node.id == selected) return true
        if (pathEnabled && linkedPath?.contains(node.id) == true) return true
        if (branch != null && node.branch != branch && (!pathEnabled || node.id !in path)) return false
        if (statusFilter?.let { status(node.id) != it } == true) return false
        if (graph.view != StellarResearchGraph.View.ENGINEERING) return true
        return when (scope) {
            Scope.ALL -> true
            Scope.LOCAL -> node.id in forward || node.id in graph.byId[selected]?.dependencies.orEmpty()
            Scope.STAGE -> node.stage == graph.byId[selected]?.stage
            Scope.PREREQUISITES -> node.id in path
            Scope.AVAILABLE -> status(node.id).available
        }
    }

    private fun select(id: String) {
        selected = id
        selectedState = null
        planned = null
        linkedPath = null
        path = graph.ancestry(id)
        forward = graph.children[id].orEmpty()
    }

    private fun find(text: String) {
        val query = text.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) return
        (graph.byId[query] ?: graph.nodes.firstOrNull {
            query in it.id || query in name(it.id).string.lowercase(Locale.ROOT)
        })?.let { focus(it.id) }
    }

    companion object {
        private val EMPTY_CERTIFICATES = CompoundTag()
        private const val RESEARCH_SCALE = 1.28
        fun previewArea(bottom: Int) = ResearchArea(8.0, 61.0, 153.0, bottom.toDouble())

        fun name(id: String): Component =
            if (id.substringAfterLast('_').toIntOrNull() != null &&
                (id.startsWith("certification_") || id.startsWith("advancement_") || id.startsWith("permission_") || id.startsWith("cert_"))) {
                val number = id.substringAfterLast('_').toInt()
                val type = id.substringBeforeLast('_')
                val rank = StellarEvolutionCommands.stageName(number)
                if (type.startsWith("cert_")) Component.translatable(StarLifterTerminal.TEXT + "evolution.cert.role",
                    Component.translatable(StarLifterTerminal.TEXT + "evolution.engineering.role." + type.removePrefix("cert_")), rank)
                else Component.translatable(StarLifterTerminal.TEXT + "evolution.cert." + type, rank)
            } else Component.translatableWithFallback(StarLifterTerminal.TEXT + "evolution.tech." + id, id.replace('_', ' '))

        fun label(key: String, vararg values: Any): Component =
            Component.translatable(StarLifterTerminal.TEXT + "evolution.tree." + key, *values)
    }
}
