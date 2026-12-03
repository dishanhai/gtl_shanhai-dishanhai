package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.kernel.api.graph.GraphGeometry
import com.dishanhai.sh_better_ui.kernel.api.graph.GraphTopology
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.hypot

internal data class ResearchArea(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    fun intersect(other: ResearchArea): ResearchArea? {
        val intersection = ResearchArea(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))
        return intersection.takeIf { it.width > 0 && it.height > 0 }
    }
    val width get() = right - left
    val height get() = bottom - top
    val cx get() = (left + right) * .5
    val cy get() = (top + bottom) * .5

    fun contains(x: Double, y: Double) = x >= left && x < right && y >= top && y < bottom
    fun overlaps(other: ResearchArea) =
        left <= other.right && right >= other.left && top <= other.bottom && bottom >= other.top

    fun union(other: ResearchArea) = ResearchArea(minOf(left, other.left), minOf(top, other.top),
        maxOf(right, other.right), maxOf(bottom, other.bottom))

    fun expand(padding: Double) = ResearchArea(left - padding, top - padding, right + padding, bottom + padding)

    fun blend(target: ResearchArea, amount: Double) = ResearchArea(
        left + (target.left - left) * amount, top + (target.top - top) * amount,
        right + (target.right - right) * amount, bottom + (target.bottom - bottom) * amount
    )
}

internal class StellarResearchGraph private constructor(
    private val definitions: List<Definition>, val stages: List<Stage>, val view: View,
    private val projections: ConcurrentHashMap<View, StellarResearchGraph>,
    val layers: StellarResearchLayers = StellarResearchLayers(definitions.associate { it.id to it.dependencies }),
    private val definitionIndex: Map<String, Int> = definitions.mapIndexed { i, node -> node.id to i }.toMap(),
    private val topology: GraphTopology? = definitions.takeIf { it.isNotEmpty() }?.let { nodes ->
        GraphTopology(nodes.size, nodes.flatMapIndexed { i, node ->
            node.dependencies.mapNotNull { id -> definitionIndex[id]?.let { GraphTopology.Link(it, i) } }
        })
    }
) {
    enum class View { STELLAR, ENGINEERING, ROUTE }

    constructor(tag: CompoundTag) : this(readDefinitions(tag), readStages(tag), View.STELLAR, ConcurrentHashMap()) {
        projections[view] = this
    }

    enum class Branch(val color: Int, val icon: String) {
        CORE(0xfff0d39e.toInt(), "ring"), PARALLEL(0xff66e5e1.toInt(), "shared_io"),
        ENERGY(0xff73aaff.toInt(), "power"), MINING(0xff65e5ad.toInt(), "extraction"),
        INFORMATION(0xffffd278.toInt(), "chart"), SPACETIME(0xffbc9aff.toInt(), "orthographic"),
        GRAVITY(0xffff8cb9.toInt(), "locate"), RESOURCES(0xffffa370.toInt(), "star"),
        CERTIFICATION(0xfff3ce79.toInt(), "diagnostic");

        val angle get() = (if (this == CERTIFICATION) 6.5 else (ordinal - 1).toDouble()) * 2 * PI / 7 - PI / 2

        companion object {
            fun of(effect: String) = when (effect) {
                "parallel" -> PARALLEL
                "energy" -> ENERGY
                "yield" -> MINING
                "research" -> INFORMATION
                "transfer", "speed" -> SPACETIME
                "synergy" -> GRAVITY
                "network", "depth" -> RESOURCES
                else -> CORE
            }
        }
    }

    data class Definition(val id: String, val technology: StellarEvolutionRules.Technology?, val promotes: Int,
                          val kind: StellarEngineeringCertification.Kind, val stage: Int, val tier: Int,
                          val dependencies: List<String>, val role: String) {
        val branch get() = if (kind.engineeringNode) Branch.CERTIFICATION else if (promotes > 0) Branch.CORE
            else Branch.of(technology!!.effect()).let { if (it == Branch.CORE) Branch.RESOURCES else it }
    }
    data class Stage(val value: Int, val tier: Int, val coverage: Int, val capacity: Long,
                     val cost: String, val prerequisite: String)

    class Node(val definition: Definition, val branch: Branch, val x: Double, val y: Double, val radius: Double) {
        val id get() = definition.id
        val tech get() = definition.technology
        val promotes get() = definition.promotes
        val kind get() = definition.kind
        val stage get() = definition.stage
        val tier get() = definition.tier
        val dependencies get() = definition.dependencies
        val growth get() = tech?.growth() ?: 0
        val engineeringNode get() = kind.engineeringNode
        val effect get() = tech?.effect() ?: "certification"
        val bounds = ResearchArea(x - radius, y - radius, x + radius, y + radius)
    }

    class Edge(val from: Node, val to: Node, val principal: Boolean, view: View) {
        val promotion = from.promotes > 0 && to.promotes == from.promotes + 1
        val guide = promotion || view != View.STELLAR && (
                from.kind == StellarEngineeringCertification.Kind.SYSTEM_CERTIFICATION &&
                to.kind == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT ||
                from.kind == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT &&
                to.kind == StellarEngineeringCertification.Kind.OPERATION_PERMISSION)
        val crossBranch = from.branch != to.branch
        private val dx = to.x - from.x
        private val dy = to.y - from.y
        private val distance = hypot(dx, dy)
        private val first = (from.radius / distance).coerceAtMost(.24)
        private val last = 1 - (to.radius / distance).coerceAtMost(.24)
        private val bend = if (view == View.STELLAR && crossBranch) .11 else .0
        private val layered = view == View.ENGINEERING && dy != 0.0
        private val samples = if (layered || bend != 0.0) 12 else 1
        val x = DoubleArray(samples + 1) {
            val t = first + (last - first) * it / samples
            from.x + dx * t - dy * bend * 4 * t * (1 - t)
        }
        val y = DoubleArray(x.size) {
            val t = first + (last - first) * it / samples
            from.y + dy * (if (layered) t * t * (3 - 2 * t) else t) + dx * bend * 4 * t * (1 - t)
        }
        val bounds = ResearchArea(x.min(), y.min(), x.max(), y.max())
        private val lengths = DoubleArray(x.size).also { lengths ->
            for (i in 1..x.lastIndex) lengths[i] = lengths[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        }

        fun position(fraction: Double): Double {
            val distance = lengths.last() * fraction.coerceIn(0.0, 1.0)
            var i = lengths.binarySearch(distance)
            if (i >= 0) return i.toDouble()
            i = (-i - 2).coerceIn(0, lengths.lastIndex - 1)
            return i + (distance - lengths[i]) / (lengths[i + 1] - lengths[i])
        }

        fun sample(coordinates: DoubleArray, fraction: Double): Double {
            val at = position(fraction)
            val i = at.toInt()
            return coordinates[i] + (coordinates[minOf(i + 1, coordinates.lastIndex)] - coordinates[i]) * (at - i)
        }

        fun distanceAt(index: Int) = lengths[index]
    }

    companion object {
        private fun readStages(tag: CompoundTag) = tag.getList("stages", Tag.TAG_COMPOUND.toInt()).map { item ->
            val stage = item as CompoundTag
            Stage(stage.getInt("stage"), stage.getInt("tier"), stage.getInt("coverage"), stage.getLong("capacity"),
                stage.getString("cost"), stage.getString("prerequisite"))
        }

        private fun readDefinitions(tag: CompoundTag) = tag.getList("nodes", Tag.TAG_COMPOUND.toInt()).map { item ->
            val node = item as CompoundTag
            val kind = node.getString("kind").takeIf(String::isNotEmpty)?.let(StellarEngineeringCertification.Kind::valueOf)
                ?: StellarEngineeringCertification.Kind.RESEARCH
            val stage = node.getInt("stage")
            val tier = node.getInt("tier")
            val dependencies = node.getList("dependencies", Tag.TAG_STRING.toInt()).map(Tag::getAsString)
            val technology = if (kind.engineeringNode) null else StellarEvolutionRules.Technology(stage, tier,
                node.getString("base").toBigInteger(), dependencies, node.getInt("growth"), node.getString("effect"), node.getInt("bonus"))
            Definition(node.getString("id"), technology, node.getInt("promotes"), kind, stage, tier, dependencies, node.getString("role"))
        }.sortedWith(compareBy(Definition::stage, Definition::id))
    }

    val orbits = DoubleArray(4)
    val nodes = when (view) {
        View.STELLAR -> stellarLayout()
        View.ENGINEERING -> engineeringLayout()
        View.ROUTE -> routeLayout()
    }
    val byId = nodes.associateBy(Node::id)
    val researchCount = definitions.count { it.technology != null }
    val children = nodes.flatMap { node -> node.dependencies.map { it to node.id } }
        .groupBy({ it.first }, { it.second })
    val bounds = nodes.map(Node::bounds).reduceOrNull(ResearchArea::union)?.expand(if (view == View.ROUTE) 75.0 else 38.0)
        ?: ResearchArea(-50.0, -50.0, 50.0, 50.0)
    val omega = nodes.firstOrNull { it.promotes == 14 }
    private val byStage = nodes.groupBy(Node::stage)
    private val nodeIndex = Index(nodes, Node::bounds)
    private val primary = nodes.distinctBy { Triple(it.branch, it.stage, it.kind) }.toHashSet()
    private val edges = nodes.flatMap { node ->
        node.dependencies.mapNotNull { byId[it]?.let { parent ->
            Edge(parent, node, node in primary && parent in primary, view)
        } }
    }
    private val edgeIndex = Index(edges, Edge::bounds)
    private val principalIndex = Index(edges.filter { it.principal || it.promotion }, Edge::bounds)
    private val guideIndex = Index(edges.filter(Edge::guide), Edge::bounds)
    private val incoming = edges.groupBy { it.to.id }
    private val outgoing = edges.groupBy { it.from.id }

    fun edge(from: String, to: String) = incoming[to]?.firstOrNull { it.from.id == from }
    fun allEdges() = edges

    fun project(target: View): StellarResearchGraph = projections[target] ?: projections.computeIfAbsent(target) {
        StellarResearchGraph(definitions, stages, it, projections, layers, definitionIndex, topology)
    }

    fun landmark(stage: Int): Node? = byStage[stage]?.firstOrNull { it.promotes > 0 }
        ?: byStage[stage]?.firstOrNull { !it.engineeringNode } ?: nodes.firstOrNull { it.promotes == stage }

    fun stageNodes(stage: Int): List<Node> = byStage[stage].orEmpty()

    fun visibleNodes(area: ResearchArea, output: MutableList<Node>) = nodeIndex.query(area, output)
    fun visibleEdges(area: ResearchArea, output: MutableList<Edge>) = visibleEdges(area, output, false)
    fun visibleEdges(area: ResearchArea, output: MutableList<Edge>, overview: Boolean) =
        (if (overview) principalIndex else edgeIndex).query(area, output)

    fun focusEdges(id: String, stage: Int, distant: Boolean = false): List<Edge> {
        val next = outgoing[id].orEmpty()
        if (distant) {
            return incoming[id].orEmpty().sortedBy { kotlin.math.abs(it.from.stage - stage) }.take(2) +
                    next.sortedBy { kotlin.math.abs(it.to.stage - stage) }.take(2)
        }
        val limited = if (next.size <= 12) next else next.sortedBy { kotlin.math.abs(it.to.stage - stage) }.take(12)
        return incoming[id].orEmpty() + limited
    }

    fun visibleGuidedEdges(area: ResearchArea, output: MutableList<Edge>, focused: List<Edge>) {
        guideIndex.query(area, output)
        focused.filterTo(output) { !it.guide && it.bounds.overlaps(area) }
    }

    fun addEmphasizedEdges(area: ResearchArea, output: MutableList<Edge>, ids: Set<String>, guided: Boolean = false) {
        for (id in ids) for (edge in incoming[id].orEmpty()) {
            val omitted = if (guided) !edge.guide && edge !in output else !edge.principal && !edge.promotion
            if (omitted && edge.bounds.overlaps(area)) output.add(edge)
        }
    }

    fun ancestry(id: String): Set<String> {
        val index = definitionIndex[id] ?: return setOf(id)
        return buildSet {
            checkNotNull(topology).ancestors(index).stream().forEach { node ->
                val definition = definitions[node]
                add(definition.id)
                definition.dependencies.filterNot(definitionIndex::containsKey).forEach(::add)
            }
        }
    }

    private fun node(definition: Definition, x: Double, y: Double): Node {
        val radius = when {
            definition.kind.engineeringNode -> 18.0
            definition.promotes == 14 -> 30.0
            definition.promotes > 0 && definition.promotes % 4 == 0 -> 23.0
            definition.promotes > 0 -> 17.0
            (definition.technology?.growth() ?: 0) > 0 -> 19.0
            else -> 16.0
        }
        return Node(definition, definition.branch, x, y, radius)
    }

    private fun engineeringLayout(): List<Node> {
        val graph = topology ?: return emptyList()
        return definitions.groupBy { graph.rank(definitionIndex.getValue(it.id)) }.flatMap { (rank, layer) ->
            layer.sortedWith(compareBy({ it.promotes == 0 }, Definition::branch, Definition::id))
                .mapIndexed { index, definition -> node(definition, rank * 172.0, (index - (layer.size - 1) * .5) * 84.0) }
        }
    }

    private fun routeLayout(): List<Node> = definitions.groupBy(Definition::stage).flatMap { (stage, group) ->
        val ranked = group.sortedWith(compareBy({ it.promotes == 0 }, Definition::branch, Definition::kind, Definition::id))
        ranked.mapIndexed { index, definition -> node(definition, stage * 168.0, index * 84.0) }
    }

    private fun stellarLayout(): List<Node> {
        val order = ArrayList<Definition>(definitions.size)
        val coordinates = DoubleArray(definitions.size * 2)
        fun place(definition: Definition, radius: Double, angle: Double) {
            coordinates[order.size * 2] = radius
            coordinates[order.size * 2 + 1] = angle
            order.add(definition)
        }
        val core = definitions.filter { it.promotes > 0 }.sortedBy(Definition::promotes)
        for ((index, node) in core.withIndex()) {
            val angle = index * .76 - PI / 2
            val radius = (core.size - 1 - index) * 26.0
            place(node, radius, angle)
        }

        val sectors = definitions.filter { it.promotes == 0 }.groupBy(Definition::stage)
        var radius = maxOf(276.0, core.size * 26.0 + 125)
        for (stage in 0..14) {
            val clusters = sectors[stage].orEmpty().groupBy(Definition::branch)
            var rows = 1
            for ((branch, cluster) in clusters) {
                var index = 0
                var row = 0
                while (index < cluster.size) {
                    val distance = radius + row * 84
                    val count = minOf(cluster.size - index, (distance * .42 / 82).toInt().coerceAtLeast(1))
                    for (slot in 0 until count) {
                        val angle = branch.angle + (slot - (count - 1) * .5) * 82 / distance
                        val definition = cluster[index++]
                        place(definition, distance, angle)
                    }
                    row++
                }
                rows = maxOf(rows, row)
            }
            radius += rows * 84
            if (stage % 4 == 3 || stage == 14) orbits[stage / 4] = radius - 42
        }
        if (order.isNotEmpty()) StarLifterRust.researchLayout(coordinates)
        return order.mapIndexed { index, definition ->
            val x = coordinates[index * 2]
            val y = coordinates[index * 2 + 1]
            // The last two spiral steps need more room for the Ω core and its predecessor.
            val separation = if (definition.promotes in 1..13) 1.0 + 65.0 / hypot(x, y).coerceAtLeast(1.0) else 1.0
            node(definition, x * separation, y * separation)
        }
    }

    private class Index<T>(private val items: List<T>, area: (T) -> ResearchArea) {
        private fun ResearchArea.box() = GraphGeometry.Box(left, top, right, bottom)
        private val index = GraphGeometry.Index(items.map { area(it).box() })

        fun query(bounds: ResearchArea, output: MutableList<T>) {
            output.clear()
            index.visit(bounds.box()) { output.add(items[it]) }
        }
    }
}
