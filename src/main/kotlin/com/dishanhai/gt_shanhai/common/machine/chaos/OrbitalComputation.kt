// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import kotlin.math.max
import kotlin.math.min

/** One ledger per certified site. Energy units belong to the facility's internal circuit. */
class OrbitalComputation {
    enum class State {
        UNFORMED, DORMANT, INITIALIZING, CONFINEMENT, EXTRACTION, DYSON_SYNC,
        CAUSAL_SYNC, COMPUTATION_SYNC, EXPANSION_SYNC, CLUSTER_SYNC,
        STABLE, HIGH, LIMIT, LOCAL_OFFLINE, PROTECTED, FAULT, SHUTDOWN
    }

    var drives = OrbitalDrives.legacy(0, false, 0, 0)
        private set
    var enabled = false
        private set
    var initialized = false
        private set
    var state = State.UNFORMED
        private set
    var step = 0
        private set
    var energy = 0
        private set
    var load = 0
        private set
    private val samples = ArrayDeque<Int>(MAX_FEED)
    val pending: Int get() = samples.size
    var cursor = 0
        private set
    var completed = 0L
        private set
    var lastPaths = 0
        private set
    // Old paid feed is the prefix of the FIFO: new offers always append with the current kernel.
    private var legacyPending = 0
    var lastKernelVersion = 0
        private set
    val activeKernelVersion: Int get() = when {
        pending == 0 -> 0
        legacyPending > 0 -> LEGACY_KERNEL
        else -> CURRENT_KERNEL
    }
    var throughput = 0
        private set
    var extracted = 0
        private set
    var stateSince = -1L
        private set
    var stageSince = -1L
        private set
    var startupSince = -1L
        private set
    var energized = false
        private set
    var dysonRouteMask = 0
        private set
    var dysonActiveMask = 0
        private set
    val dysonQuanta: Int get() = OrbitalDysonNetwork.delivered(dysonActiveMask)
    val dysonSpent: Int get() = if (dysonActiveMask == 0) 0 else OPERATING_FIELD_COST
    var fieldSpent = 0
        private set
    private enum class Supply { LEGACY_SHELL, RIFT_FIELD, NO_SHELL_MODEL }
    var branchesProcessed = 0
        private set
    val computing: Boolean get() = branchesProcessed > 0
    val operational: Boolean get() = energized && (computing || state in STEADY)
    private val extractorDraw = IntArray(6)
    private val clusterBranches = IntArray(32)
    private var extractorWorkingMask = 0
    private var clusterWorkingMask = 0

    // Sample-local allocations. Never persist or reconstruct them from availability after a reload.
    fun writeDispatch(tag: CompoundTag) {
        tag.putInt("extractorWorkingMask", extractorWorkingMask)
        tag.putInt("clusterWorkingMask", clusterWorkingMask)
        tag.putIntArray("extractorDraw", extractorDraw.copyOf())
        tag.putIntArray("clusterBranches", clusterBranches.copyOf())
    }
    var captureWorkingMask = 0
        private set
    val captureQueuedMask: Int get() = samples.fold(0) { mask, port ->
        if (port >= 0) mask or (1 shl port) else mask
    }
    private var paths = 0
    private var stageTicks = 0
    private var startupComplete = false
    private var lastTick = -1L
    private var continuous = false
    private var shutdownUntil = -1L
    private var lastWindow: OrbitalWorkWindow? = null
    private val research = OrbitalResearchProof()

    // Only the authenticated terminal asks for NBT. World ticks keep one immutable sample, not a history.
    fun workWindowSnapshot(): CompoundTag? = lastWindow?.encode()
    fun researchProofSnapshot(): CompoundTag = research.snapshot(completed)

    fun toggle(gameTick: Long) {
        if (!enabled && completed == Long.MAX_VALUE) return
        clearSample()
        enabled = !enabled
        step = 0
        stageTicks = 0
        startupComplete = false
        startupSince = -1L
        stageSince = -1L
        continuous = false
        if (!enabled) {
            shutdownUntil = gameTick + SHUTDOWN_TICKS
            setState(State.SHUTDOWN, gameTick)
        }
    }

    fun offer(captureSector: Int): Boolean {
        // Every accepted item needs a representable completion, including all items already in the queue.
        if (pending >= MAX_FEED || pending.toLong() >= Long.MAX_VALUE - completed) return false
        require(captureSector in 0..6 && captureSector % 2 == 0)
        samples.addLast(captureSector)
        return true
    }

    /** Advances one server sample. Unavailable intervals never count toward commissioning or work. */
    @JvmOverloads
    fun advance(gameTick: Long, formed: Boolean, loaded: Boolean, fault: Boolean, matrices: Int, seed: Long,
                connectedExtractors: Int, perAxis: Int, branchesPerWorker: Int, certificationPending: Boolean = false,
                dysonRoutes: Int? = null): Boolean = advanceSample(gameTick, formed, loaded, fault, matrices, seed,
        (1 shl connectedExtractors.coerceIn(0, 6)) - 1, -1, perAxis, branchesPerWorker, certificationPending,
        if (dysonRoutes == null) Supply.NO_SHELL_MODEL else Supply.LEGACY_SHELL, dysonRoutes ?: 0)

    /** The Rift uses the same extraction ledger and reserve, not the shell-less simulation overload. */
    fun advanceRift(gameTick: Long, formed: Boolean, loaded: Boolean, fault: Boolean, matrices: Int, seed: Long,
                    connectedExtractors: Int, perAxis: Int, branchesPerWorker: Int,
                    certificationPending: Boolean): Boolean = advanceSample(gameTick, formed, loaded, fault, matrices,
        seed, (1 shl connectedExtractors.coerceIn(0, 6)) - 1, -1, perAxis, branchesPerWorker, certificationPending,
        Supply.RIFT_FIELD, 0)

    /** Physical sites retain the actual anchor indices. A null route set denotes the Rift field. */
    fun advanceInstalled(gameTick: Long, formed: Boolean, loaded: Boolean, fault: Boolean, matrices: Int, seed: Long,
                         extractorMask: Int, clusterMask: Int, perAxis: Int, branchesPerWorker: Int,
                         certificationPending: Boolean, dysonRoutes: Int?): Boolean =
        advanceSample(gameTick, formed, loaded, fault, matrices, seed, extractorMask and 63, clusterMask, perAxis,
            branchesPerWorker, certificationPending, if (dysonRoutes == null) Supply.RIFT_FIELD else Supply.LEGACY_SHELL,
            dysonRoutes ?: 0)

    // Share the actual draw evenly. A buffered window may need fewer units than there are connected axes.
    private fun draw(mask: Int, demand: Int, supply: Int): Int {
        val amount = min(demand, supply)
        if (amount == 0) return 0
        val count = mask.countOneBits()
        val share = amount / count
        var remainder = amount % count
        var ports = mask
        while (ports != 0) {
            val bit = ports.takeLowestOneBit()
            val debit = share + if (remainder-- > 0) 1 else 0
            extractorDraw[bit.countTrailingZeroBits()] = debit
            if (debit > 0) extractorWorkingMask = extractorWorkingMask or bit
            ports = ports xor bit
        }
        return amount
    }

    private fun advanceSample(gameTick: Long, formed: Boolean, loaded: Boolean, fault: Boolean, matrices: Int, seed: Long,
                              extractorMask: Int, clusterMask: Int, perAxis: Int, branchesPerWorker: Int,
                              certificationPending: Boolean, supplyType: Supply, routes: Int): Boolean {
        if (gameTick <= lastTick) return false
        val elapsed = if (continuous && lastTick >= 0L) min(WINDOW_TICKS.toLong(), gameTick - lastTick).toInt() else 0
        lastTick = gameTick
        continuous = formed && loaded && !fault && enabled
        val legacyShell = supplyType == Supply.LEGACY_SHELL
        val riftField = supplyType == Supply.RIFT_FIELD
        dysonRouteMask = if (legacyShell) routes and OrbitalDysonNetwork.SHELL_MASK else 0
        clearSample()
        if (!continuous) {
            lastWindow = OrbitalWorkWindow(gameTick, "inactive")
            setState(when {
                fault -> State.FAULT
                formed && enabled && !loaded -> State.LOCAL_OFFLINE
                !formed -> State.UNFORMED
                gameTick < shutdownUntil -> State.SHUTDOWN
                else -> State.DORMANT
            }, gameTick, preserveDrives = certificationPending && enabled && !fault)
            startupSince = -1L
            stageSince = -1L
            return false
        }
        val supply = extractorMask.countOneBits() * perAxis.coerceIn(0, 16)
        val fieldAvailable = !legacyShell || OrbitalDysonNetwork.receivingNodes(dysonRouteMask) == 0xff
        val fieldCost = if (legacyShell || riftField) OPERATING_FIELD_COST else 0
        if (!startupComplete) {
            val durations = if (initialized) RESTART else COMMISSIONING
            if (step == 0) step = 1
            if (riftField && step == DYSON_STAGE) {
                step++
                stageTicks = 0
            }
            if (step < EXTRACTION_STAGE || supply >= CONFINEMENT_COST &&
                    (step < DYSON_STAGE || fieldAvailable && supply >= CONFINEMENT_COST + fieldCost)) {
                stageTicks += elapsed
            }
            if (stageTicks >= durations[step - 1]) {
                stageTicks = 0
                if (step == STARTUP.size) startupComplete = true else {
                    step++
                    if (riftField && step == DYSON_STAGE) step++
                }
            }
            stageSince = gameTick - stageTicks
            if (!startupComplete) {
                lastWindow = OrbitalWorkWindow(gameTick, "commissioning")
                val skippedTicks = if (riftField && step > DYSON_STAGE) durations[DYSON_STAGE - 1] else 0
                startupSince = stageSince - (if (initialized) RESTART_OFFSETS else COMMISSIONING_OFFSETS)[step - 1] + skippedTicks
                if (step >= EXTRACTION_STAGE) {
                    val fieldOnline = step >= DYSON_STAGE
                    val budget = CONFINEMENT_COST + if (fieldOnline && fieldAvailable) fieldCost else 0
                    extracted = draw(extractorMask, budget, supply)
                    energized = extracted >= budget && (!fieldOnline || fieldAvailable)
                    if (fieldOnline && energized) {
                        if (legacyShell) dysonActiveMask = dysonRouteMask
                        if (riftField) fieldSpent = fieldCost
                    }
                }
                setState(if (step >= EXTRACTION_STAGE && !energized) State.PROTECTED else STARTUP[step - 1], gameTick)
                return false
            }
        }
        startupSince = -1L
        if (stageSince < 0) stageSince = gameTick
        val capacity = if (clusterMask == 0) 0 else matrices.coerceIn(0, BRANCHES)
        val openingEnergy = energy
        val openingQueue = pending
        val openingCursor = cursor
        val requested = min(min(capacity, pending * branchesPerWorker.coerceIn(0, 16)), BRANCHES - cursor)
        val target = CONFINEMENT_COST + if (fieldAvailable) fieldCost + requested else 0
        extracted = draw(extractorMask, max(0, target - energy), supply)
        energy += extracted
        energized = fieldAvailable && energy >= CONFINEMENT_COST + fieldCost
        val confinementSpent = min(energy, CONFINEMENT_COST)
        energy = max(0, energy - CONFINEMENT_COST)
        if (energized) {
            energy -= fieldCost
            if (legacyShell) dysonActiveMask = dysonRouteMask
            if (riftField) fieldSpent = fieldCost
        }
        val work = if (energized) min(requested, energy) else 0
        if (work > 0) {
            branchesProcessed = work
            val port = samples.first()
            val kernel = activeKernelVersion
            if (port >= 0) captureWorkingMask = 1 shl port
            // Keep the branch ordinal stable across partial windows, including the sign bit of cluster 31.
            var remaining = clusterMask
            repeat(cursor % clusterMask.countOneBits()) { remaining = remaining and (remaining - 1) }
            repeat(work) { branch ->
                if (remaining == 0) remaining = clusterMask
                val cluster = remaining.takeLowestOneBit()
                clusterBranches[cluster.countTrailingZeroBits()]++
                clusterWorkingMask = clusterWorkingMask or cluster
                remaining = remaining xor cluster
                if (endsInWindow(seed, completed, cursor + branch, kernel)) paths++
            }
            cursor += work
            energy -= work
            if (cursor == BRANCHES) {
                samples.removeFirst()
                if (kernel == LEGACY_KERNEL) legacyPending--
                completed++
                lastPaths = paths
                lastKernelVersion = kernel
                cursor = 0
                paths = 0
                throughput = 1
                if (completed == Long.MAX_VALUE) enabled = false
            }
        }
        research.observe(openingQueue, openingCursor, requested, branchesProcessed, throughput)
        val supplyBranches = if (!fieldAvailable) 0 else min(capacity, max(0, openingEnergy + supply - CONFINEMENT_COST - fieldCost))
        lastWindow = OrbitalWorkWindow.Settled(gameTick, capacity, supplyBranches, requested, branchesProcessed,
            throughput, supply, extracted, confinementSpent, if (energized) fieldCost else 0,
            openingEnergy, energy, openingQueue, pending, openingCursor, cursor)
        load = if (capacity == 0) 0 else work * 100 / capacity
        setState(when {
            !energized || work < requested || (openingQueue > 0 && work == 0) -> State.PROTECTED
            load == 100 -> State.LIMIT
            load >= 75 -> State.HIGH
            else -> State.STABLE
        }, gameTick)
        return (!initialized && state != State.PROTECTED).also { if (it) initialized = true }
    }

    // These observations describe a single server sample, not the persisted ledger.
    private fun clearSample() {
        lastWindow = null
        extractorDraw.fill(0)
        clusterBranches.fill(0)
        extractorWorkingMask = 0
        clusterWorkingMask = 0
        dysonActiveMask = 0
        fieldSpent = 0
        throughput = 0
        branchesProcessed = 0
        captureWorkingMask = 0
        extracted = 0
        load = 0
        energized = false
    }

    private fun setState(next: State, gameTick: Long, preserveDrives: Boolean = false) {
        // Re-reading an already certified archive suspends work. No new mechanical command was issued.
        val stopped = next in STOPPED && !(next == State.PROTECTED && computing)
        if (!preserveDrives) drives.drive(gameTick, step, energized && !stopped, load, stopped && next in TRIPPED)
        if (state == next && stateSince >= 0) return
        state = next
        stateSince = gameTick
    }

    fun save() = CompoundTag().apply {
        put("drives", drives.save())
        putBoolean("enabled", enabled)
        putBoolean("initialized", initialized)
        putInt("energy", energy)
        putInt("pending", pending)
        putIntArray("samplePorts", samples.toIntArray())
        putInt("legacyPending", legacyPending)
        putInt("cursor", cursor)
        putInt("paths", paths)
        putLong("completed", completed)
        putInt("lastPaths", lastPaths)
        putInt("lastKernelVersion", lastKernelVersion)
        put("researchProof", research.save())
        putInt("startupStep", step)
        putInt("startupTicks", stageTicks)
        putBoolean("startupComplete", startupComplete)
        putString("state", state.name)
        putLong("stateSince", stateSince)
        putLong("shutdownUntil", shutdownUntil)
    }

    fun read(tag: CompoundTag) {
        enabled = tag.getBoolean("enabled")
        initialized = tag.getBoolean("initialized")
        energy = tag.getInt("energy").coerceIn(0, BRANCHES)
        samples.clear()
        val savedPorts = tag.getIntArray("samplePorts")
        repeat(tag.getInt("pending").coerceIn(0, MAX_FEED)) { index ->
            val sector = savedPorts.getOrElse(index) { -1 }
            samples.addLast(if (sector in 0..6 && sector % 2 == 0) sector else -1)
        }
        legacyPending = if (tag.contains("legacyPending", Tag.TAG_INT.toInt()))
            tag.getInt("legacyPending").coerceIn(0, pending) else pending
        cursor = if (pending > 0) tag.getInt("cursor").coerceIn(0, BRANCHES - 1) else 0
        paths = tag.getInt("paths").coerceIn(0, cursor)
        completed = tag.getLong("completed").coerceAtLeast(0)
        research.read(tag.get("researchProof"), completed)
        lastPaths = tag.getInt("lastPaths").coerceIn(0, BRANCHES)
        lastKernelVersion = when {
            completed == 0L -> 0
            !tag.contains("lastKernelVersion", Tag.TAG_INT.toInt()) -> LEGACY_KERNEL
            else -> tag.getInt("lastKernelVersion").takeIf { it == LEGACY_KERNEL || it == CURRENT_KERNEL } ?: 0
        }
        if (completed == Long.MAX_VALUE) enabled = false
        startupComplete = enabled && if (tag.contains("startupComplete")) tag.getBoolean("startupComplete") else initialized
        step = if (startupComplete) STARTUP.size else tag.getInt("startupStep").coerceIn(0, STARTUP.size)
        val durations = if (initialized) RESTART else COMMISSIONING
        stageTicks = if (step == 0 || startupComplete) 0 else tag.getInt("startupTicks").coerceIn(0, durations[step - 1] - 1)
        val savedState = tag.getString("state")
        state = State.entries.firstOrNull { it.name == savedState } ?: State.UNFORMED
        stateSince = if (tag.contains("stateSince")) tag.getLong("stateSince") else -1L
        drives = if (tag.contains("drives")) OrbitalDrives.read(tag.getCompound("drives"))
            else {
                val legacyPowered = if (tag.contains("energized")) tag.getBoolean("energized")
                    else state in STEADY || (!tag.contains("state") && startupComplete) || state in POWERED_STARTUP
                val legacyLoad = if (tag.contains("load")) tag.getInt("load")
                    else when (state) { State.LIMIT -> 100; State.HIGH -> 75; else -> 0 }
                OrbitalDrives.legacy(stateSince, enabled && legacyPowered && (state !in STOPPED || !tag.contains("state")),
                    step, legacyLoad)
            }
        shutdownUntil = if (tag.contains("shutdownUntil")) tag.getLong("shutdownUntil") else -1L
        continuous = false
        lastTick = -1L
        startupSince = -1L
        stageSince = -1L
        dysonRouteMask = 0
        clearSample()
    }

    private fun endsInWindow(seed: Long, sample: Long, branch: Int, kernel: Int): Boolean {
        // x is Q16 and r is Q10 (3.4375..3.68359375). Q10 * Q16 * Q16 -> Q16: shift 26.
        // Old saves keep their exact shift (28) until all already accepted samples have settled.
        val partition = (seed xor (seed ushr 32) xor sample).toInt() and 0xffff
        var population = 128 + (branch * 977 + partition) % 65280
        val growth = 3520 + branch * 4
        val shift = if (kernel == LEGACY_KERNEL) 28 else 26
        repeat(24) {
            population = (growth.toLong() * population * (65536 - population) shr shift).toInt()
        }
        return population in 16384..49152
    }

    companion object {
        private val POWERED_STARTUP = setOf(State.DYSON_SYNC, State.CAUSAL_SYNC, State.COMPUTATION_SYNC,
            State.EXPANSION_SYNC, State.CLUSTER_SYNC)
        private val STEADY = setOf(State.STABLE, State.HIGH, State.LIMIT)
        private val TRIPPED = setOf(State.FAULT, State.PROTECTED, State.LOCAL_OFFLINE)
        private val STOPPED = TRIPPED + setOf(State.DORMANT, State.SHUTDOWN, State.UNFORMED)
        const val BRANCHES = 64
        private const val LEGACY_KERNEL = 1
        const val CURRENT_KERNEL = 2
        const val WINDOW_TICKS = 20
        private const val MAX_FEED = 64
        private const val CONFINEMENT_COST = 6
        private const val DYSON_STAGE = 4
        // Both operating layouts debit two units after confinement; legacy spends them on its eight shell sectors.
        private const val OPERATING_FIELD_COST = 2
        private const val EXTRACTION_STAGE = 3
        private const val SHUTDOWN_TICKS = 40L
        private val STARTUP = arrayOf(State.INITIALIZING, State.CONFINEMENT, State.EXTRACTION, State.DYSON_SYNC,
            State.CAUSAL_SYNC, State.COMPUTATION_SYNC, State.EXPANSION_SYNC, State.CLUSTER_SYNC)
        private val COMMISSIONING = intArrayOf(40, 120, 60, 60, 40, 60, 60, 60)
        private val RESTART = IntArray(STARTUP.size) { 20 }
        private val COMMISSIONING_OFFSETS = COMMISSIONING.runningFold(0, Int::plus)
        private val RESTART_OFFSETS = RESTART.runningFold(0, Int::plus)
    }
}
