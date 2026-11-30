package com.dishanhai.gt_shanhai.common.machine.starlifter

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
    val layers: StellarResearchLayers = StellarResearchLayers(definitions.associate { it.id to it.technology.prerequisites() })
) {
    enum class View { STELLAR, ENGINEERING, ROUTE }

    constructor(tag: CompoundTag) : this(readDefinitions(tag), readStages(tag), View.STELLAR, ConcurrentHashMap()) {
        projections[view] = this
    }

    enum class Branch(val color: Int, val icon: String) {
        CORE(0xfff0d39e.toInt(), "ring"), PARALLEL(0xff66e5e1.toInt(), "shared_io"),
        ENERGY(0xff73aaff.toInt(), "power"), MINING(0xff65e5ad.toInt(), "extraction"),
        INFORMATION(0xffffd278.toInt(), "chart"), SPACETIME(0xffbc9aff.toInt(), "orthographic"),
        GRAVITY(0xffff8cb9.toInt(), "locate"), RESOURCES(0xffffa370.toInt(), "star");

        val angle get() = (ordinal - 1) * 2 * PI / 7 - PI / 2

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

    data class Definition(val id: String, val technology: StellarEvolutionRules.Technology, val promotes: Int)
    data class Stage(val value: Int, val tier: Int, val coverage: Int, val capacity: Long,
                     val cost: String, val prerequisite: String)

    class Node(val definition: Definition, val branch: Branch, val x: Double, val y: Double, val radius: Double) {
        val id get() = definition.id
        val tech get() = definition.technology
        val promotes get() = definition.promotes
        val bounds = ResearchArea(x - radius, y - radius, x + radius, y + radius)
    }

    class Edge(val from: Node, val to: Node, val principal: Boolean, view: View) {
        val promotion = from.promotes > 0 && to.promotes == from.promotes + 1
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
            Definition(node.getString("id"), StellarEvolutionRules.Technology(
                node.getInt("stage"), node.getInt("tier"), node.getString("base").toBigInteger(),
                node.getList("dependencies", Tag.TAG_STRING.toInt()).map(Tag::getAsString),
                node.getInt("growth"), node.getString("effect"), node.getInt("bonus")), node.getInt("promotes"))
        }.sortedWith(compareBy({ it.technology.stage() }, Definition::id))
    }

    val orbits = DoubleArray(4)
    val nodes = when (view) {
        View.STELLAR -> stellarLayout()
        View.ENGINEERING -> engineeringLayout()
        View.ROUTE -> routeLayout()
    }
    val byId = nodes.associateBy(Node::id)
    val children = nodes.flatMap { node -> node.tech.prerequisites().map { it to node.id } }
        .groupBy({ it.first }, { it.second })
    val bounds = nodes.map(Node::bounds).reduceOrNull(ResearchArea::union)?.expand(if (view == View.ROUTE) 75.0 else 38.0)
        ?: ResearchArea(-50.0, -50.0, 50.0, 50.0)
    val omega = nodes.firstOrNull { it.promotes == 14 }
    private val byStage = nodes.groupBy { it.tech.stage() }
    private val nodeIndex = Index(nodes, Node::bounds)
    private val primary = nodes.distinctBy { it.branch to it.tech.stage() }.toHashSet()
    private val edges = nodes.flatMap { node ->
        node.tech.prerequisites().mapNotNull { byId[it]?.let { parent ->
            Edge(parent, node, node in primary && parent in primary, view)
        } }
    }
    private val edgeIndex = Index(edges, Edge::bounds)
    private val principalIndex = Index(edges.filter { it.principal || it.promotion }, Edge::bounds)
    private val incoming = edges.groupBy { it.to.id }

    fun edge(from: String, to: String) = incoming[to]?.firstOrNull { it.from.id == from }
    fun allEdges() = edges

    fun project(target: View): StellarResearchGraph = projections[target] ?: projections.computeIfAbsent(target) {
        StellarResearchGraph(definitions, stages, it, projections, layers)
    }

    fun landmark(stage: Int): Node? = byStage[stage]?.firstOrNull { it.promotes > 0 }
        ?: byStage[stage]?.firstOrNull() ?: nodes.firstOrNull { it.promotes == stage }

    fun stageNodes(stage: Int): List<Node> = byStage[stage].orEmpty()

    fun visibleNodes(area: ResearchArea, output: MutableList<Node>) = nodeIndex.query(area, output)
    fun visibleEdges(area: ResearchArea, output: MutableList<Edge>) = visibleEdges(area, output, false)
    fun visibleEdges(area: ResearchArea, output: MutableList<Edge>, overview: Boolean) =
        (if (overview) principalIndex else edgeIndex).query(area, output)

    fun addEmphasizedEdges(area: ResearchArea, output: MutableList<Edge>, ids: Set<String>) {
        for (id in ids) for (edge in incoming[id].orEmpty()) {
            if (!edge.principal && !edge.promotion && edge.bounds.overlaps(area)) output.add(edge)
        }
    }

    fun ancestry(id: String): Set<String> {
        val seen = mutableSetOf<String>()
        val pending = ArrayDeque<String>()
        pending.add(id)
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            if (seen.add(current)) byId[current]?.tech?.prerequisites()?.let(pending::addAll)
        }
        return seen
    }

    private fun node(definition: Definition, x: Double, y: Double): Node {
        val tech = definition.technology
        val branch = if (definition.promotes > 0) Branch.CORE else Branch.of(tech.effect()).let {
            if (it == Branch.CORE) Branch.RESOURCES else it
        }
        val radius = when {
            definition.promotes == 14 -> 30.0
            definition.promotes > 0 && definition.promotes % 4 == 0 -> 23.0
            definition.promotes > 0 -> 17.0
            tech.growth() > 0 -> 19.0
            else -> 16.0
        }
        return Node(definition, branch, x, y, radius)
    }

    private fun engineeringLayout(): List<Node> {
        val definitionsById = definitions.associateBy(Definition::id)
        val incoming = definitions.associate { it.id to it.technology.prerequisites().count(definitionsById::containsKey) }.toMutableMap()
        val dependents = definitions.flatMap { tech -> tech.technology.prerequisites().map { it to tech.id } }
            .groupBy({ it.first }, { it.second })
        val ranks = mutableMapOf<String, Int>()
        val ready = ArrayDeque(definitions.filter { incoming.getValue(it.id) == 0 }.map(Definition::id))
        while (ready.isNotEmpty()) {
            val id = ready.removeFirst()
            val next = ranks.getOrDefault(id, 0) + 1
            for (child in dependents[id].orEmpty()) {
                ranks[child] = maxOf(next, ranks.getOrDefault(child, 0))
                val remaining = incoming.getValue(child) - 1
                incoming[child] = remaining
                if (remaining == 0) ready.addLast(child)
            }
        }
        return definitions.groupBy { ranks.getOrDefault(it.id, 0) }.flatMap { (rank, layer) ->
            layer.sortedWith(compareBy({ it.promotes == 0 }, { Branch.of(it.technology.effect()) }, Definition::id))
                .mapIndexed { index, definition -> node(definition, rank * 172.0, (index - (layer.size - 1) * .5) * 84.0) }
        }
    }

    private fun routeLayout(): List<Node> = definitions.groupBy { it.technology.stage() }.flatMap { (stage, group) ->
        val ranked = group.sortedWith(compareBy({ it.promotes == 0 }, { Branch.of(it.technology.effect()) }, Definition::id))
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

        val sectors = definitions.filter { it.promotes == 0 }.groupBy { it.technology.stage() }
        var radius = maxOf(276.0, core.size * 26.0 + 125)
        for (stage in 0..14) {
            val clusters = sectors[stage].orEmpty().groupBy {
                val branch = Branch.of(it.technology.effect())
                if (branch == Branch.CORE) Branch.RESOURCES else branch
            }
            var rows = 1
            for ((branch, cluster) in clusters) {
                var index = 0
                var row = 0
                while (index < cluster.size) {
                    val distance = radius + row * 84
                    val count = minOf(cluster.size - index, (distance * .60 / 82).toInt().coerceAtLeast(1))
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

    private class Index<T>(items: List<T>, private val area: (T) -> ResearchArea) {
        private class Cell<T>(val bounds: ResearchArea, val items: List<T>, val left: Cell<T>?, val right: Cell<T>?)
        private val root = if (items.isEmpty()) null else build(items)

        private fun build(items: List<T>): Cell<T> {
            val bounds = items.map(area).reduce(ResearchArea::union)
            if (items.size <= 12) return Cell(bounds, items, null, null)
            val ordered = if (bounds.width >= bounds.height) items.sortedBy { area(it).cx } else items.sortedBy { area(it).cy }
            val middle = items.size / 2
            return Cell(bounds, emptyList(), build(ordered.subList(0, middle)), build(ordered.subList(middle, items.size)))
        }

        fun query(bounds: ResearchArea, output: MutableList<T>) {
            output.clear()
            collect(root, bounds, output)
        }

        private fun collect(cell: Cell<T>?, bounds: ResearchArea, output: MutableList<T>) {
            if (cell == null || !cell.bounds.overlaps(bounds)) return
            for (item in cell.items) if (area(item).overlaps(bounds)) output.add(item)
            collect(cell.left, bounds, output)
            collect(cell.right, bounds, output)
        }
    }
}
