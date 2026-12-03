package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.LINEAR
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import kotlin.math.hypot
import kotlin.math.roundToLong

/** One interruptible track, independent of packet delivery, graph preparation and presentation events. */
internal class StellarResearchStartup : AutoCloseable {
    enum class State { CLOSED, INITIALIZING, REVEALING, INTERACTIVE, CLOSING }
    enum class Mode(val duration: Long, val topology: Double, val docked: Double) {
        PROTOCOL(1680, .43, .34), RESTORE(360, .13, .76), STILL(120, 0.0, 0.0)
    }

    private val track = motion().animation(Spring.PANEL, 0f)
    var state = State.CLOSED
        private set
    var mode = Mode.RESTORE
        private set
    var position = 0f
        private set
    var completed = false
        private set
    val active get() = state == State.INITIALIZING || state == State.REVEALING
    val expanded get() = if (mode == Mode.STILL) 1.0 else ease(section(0.0, mode.docked))
    val graph get() = section(mode.topology, .94)
    val protocol get() = mode == Mode.PROTOCOL

    fun open(now: Long, first: Boolean, reduced: Boolean) {
        if (state == State.CLOSING) sample(now)
        val reversing = state == State.CLOSING
        if (!reversing) {
            completed = false
            mode = if (reduced) Mode.STILL else if (first) Mode.PROTOCOL else Mode.RESTORE
            position = 0f
            track.snapTo(position)
        }
        state = initialState()
        track.blendTo(1f, now, 0, ((1.0 - position) * mode.duration).roundToLong().coerceAtLeast(1), LINEAR)
    }

    fun sample(now: Long): Float {
        position = track.sample(now, false).coerceIn(0f, 1f)
        state = when {
            state == State.CLOSING -> if (position <= 0f) State.CLOSED else State.CLOSING
            state == State.CLOSED -> State.CLOSED
            position >= 1f -> State.INTERACTIVE
            else -> initialState()
        }
        if (state == State.INTERACTIVE) completed = true
        return position
    }

    fun collapse(now: Long) {
        if (state == State.CLOSED || state == State.CLOSING) return
        sample(now)
        state = State.CLOSING
        track.blendTo(0f, now, 0, ((if (mode == Mode.STILL) 120 else 270) * position)
            .roundToLong().coerceAtLeast(1), LINEAR)
    }

    fun skip(): Boolean {
        if (!active) return false
        track.snapTo(1f)
        position = 1f
        state = State.INTERACTIVE
        completed = true
        return true
    }

    fun reset() {
        track.snapTo(0f)
        position = 0f
        state = State.CLOSED
        completed = false
    }

    fun section(start: Double, end: Double) = ((position - start) / (end - start)).coerceIn(0.0, 1.0)

    private fun initialState() = if (position < mode.topology) State.INITIALIZING else State.REVEALING

    override fun close() = track.close()

    companion object {
        fun ease(t: Double) = t * t * (3 - 2 * t)

        fun nodeDelay(node: StellarResearchGraph.Node, graph: StellarResearchGraph, view: ResearchArea,
                      x: Double, y: Double): Double {
            if (graph.layers.layer(node.id) == 0) return 0.0
            val distance = (hypot((x - view.cx) / view.width, (y - view.cy) / view.height) * 1.5).coerceAtMost(1.0)
            val stagger = (distance * .80 + node.branch.ordinal * .025).coerceAtMost(1.0)
            return graph.layers.fraction(node.id) * .59 + stagger * (.40 / graph.layers.depth).coerceAtMost(.075)
        }
    }
}

/** Computed with the graph, once per definition set. Unresolved vertices share a bounded last layer. */
internal class StellarResearchLayers(prerequisites: Map<String, List<String>>) {
    private val ranks = HashMap<String, Int>(prerequisites.size)
    val depth: Int

    init {
        val dependents = HashMap<String, MutableList<String>>()
        val remaining = HashMap<String, Int>()
        val ready = ArrayDeque<String>()
        for ((id, parents) in prerequisites) {
            remaining[id] = parents.size
            if (parents.isEmpty()) ready.addLast(id)
            for (parent in parents) dependents.getOrPut(parent, ::ArrayList).add(id)
        }
        var deepest = 0
        while (ready.isNotEmpty()) {
            val id = ready.removeFirst()
            val rank = ranks.getOrDefault(id, 0)
            ranks[id] = rank
            deepest = maxOf(deepest, rank)
            for (child in dependents[id].orEmpty()) {
                ranks[child] = maxOf(rank + 1, ranks.getOrDefault(child, 0))
                val count = remaining.getValue(child) - 1
                remaining[child] = count
                if (count == 0) ready.addLast(child)
            }
        }
        for ((id, count) in remaining) if (count > 0) ranks[id] = deepest + 1
        depth = ranks.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    }

    fun layer(id: String) = ranks.getOrDefault(id, depth)
    fun fraction(id: String) = layer(id).toDouble() / depth
}
