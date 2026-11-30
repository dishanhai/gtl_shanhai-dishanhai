package com.dishanhai.gt_shanhai.common.machine.starlifter

/** Isolated training state for the Star Lifter's ordinary capture path. Values are in recipe work ticks. */
internal class StellarCaptureSandbox(val capacity: Long, val duration: Int) {
    init { require(capacity > 0 && duration > 0) }

    enum class Stage { INSPECT, STRUCTURE, CONFIGURE, READY, WORKING, POWER, RESERVE, OUTPUT, COMPLETE }
    enum class Action { INSPECT, FORM, POWER, OUTPUT, START, STEP, RUN, LOWER, RAISE }
    data class Snapshot(
        val stage: Stage,
        val reserve: Long,
        val progress: Int = 0,
        val parallel: Int = 1,
        val powered: Boolean = true,
        val routeOpen: Boolean = true
    )

    private val initial = Snapshot(Stage.INSPECT, capacity)
    private val history = ArrayDeque<Snapshot>()
    var state = initial
        private set
    val canUndo get() = history.isNotEmpty()

    fun accepts(action: Action): Boolean = when (action) {
        Action.INSPECT -> state.stage == Stage.INSPECT
        Action.FORM -> state.stage == Stage.STRUCTURE
        Action.START -> state.stage == Stage.CONFIGURE
        Action.LOWER -> state.stage == Stage.CONFIGURE && state.parallel > 1
        Action.RAISE -> state.stage == Stage.CONFIGURE && state.parallel < 64
        Action.POWER, Action.OUTPUT -> state.stage in setOf(Stage.CONFIGURE, Stage.READY, Stage.WORKING, Stage.POWER, Stage.OUTPUT)
        Action.STEP, Action.RUN -> state.stage in setOf(Stage.READY, Stage.WORKING, Stage.POWER, Stage.OUTPUT)
    }

    fun execute(action: Action): Boolean {
        if (!accepts(action)) return false
        val next = when (action) {
            Action.INSPECT -> state.copy(stage = Stage.STRUCTURE)
            Action.FORM -> state.copy(stage = Stage.CONFIGURE)
            Action.START -> state.copy(stage = Stage.READY)
            Action.LOWER -> state.copy(parallel = state.parallel - 1)
            Action.RAISE -> state.copy(parallel = state.parallel + 1)
            Action.POWER -> state.copy(powered = !state.powered)
            Action.OUTPUT -> state.copy(routeOpen = !state.routeOpen)
            Action.STEP -> work(1)
            Action.RUN -> work(duration)
        }
        if (next == state) return false
        if (history.size == 128) history.removeFirst()
        history.addLast(state)
        state = next
        return true
    }

    private fun work(steps: Int): Snapshot {
        if (state.progress == duration) return settle(state)
        if (state.reserve < state.parallel) return state.copy(stage = Stage.RESERVE)
        if (!state.powered) return state.copy(stage = Stage.POWER)
        val ticks = minOf(steps.toLong(), (duration - state.progress).toLong(), state.reserve / state.parallel)
        val active = state.copy(stage = Stage.WORKING, progress = state.progress + ticks.toInt(),
            reserve = state.reserve - ticks * state.parallel)
        return when {
            active.progress == duration -> settle(active)
            active.reserve < active.parallel -> active.copy(stage = Stage.RESERVE)
            else -> active
        }
    }

    private fun settle(snapshot: Snapshot): Snapshot =
        snapshot.copy(stage = if (snapshot.routeOpen) Stage.COMPLETE else Stage.OUTPUT)

    fun undo() { history.removeLastOrNull()?.let { state = it } }

    fun reset() {
        history.clear()
        state = initial
    }
}
