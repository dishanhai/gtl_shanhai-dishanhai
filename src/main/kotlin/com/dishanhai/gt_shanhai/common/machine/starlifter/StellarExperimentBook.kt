package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import java.math.BigInteger

internal class StellarExperimentBook {
    enum class Protocol(val id: String, val technology: String) {
        PARALLEL("parallel", "basic_parallel"),
        ENERGY("energy", "energy_coupling"),
        THROUGHPUT("throughput", "curvature_computing"),
        STABILITY("stability", "ring_synchronization");

        internal fun complete(report: Report): Boolean = when (this) {
            PARALLEL -> report.batches >= 2 && report.peakParallel >= 2
            ENERGY -> report.batches >= 2 && report.energy.signum() > 0 &&
                (report.items.signum() > 0 || report.fluids.signum() > 0)
            THROUGHPUT -> report.batches >= 3 && (report.items.signum() > 0 || report.fluids.signum() > 0)
            STABILITY -> report.bestStreak >= 160
        }

        companion object {
            @JvmStatic fun fromId(id: String): Protocol? = entries.firstOrNull { it.id == id }
        }
    }

    enum class Action { START, PAUSE, RESUME, CANCEL }

    internal class Report(val protocol: Protocol, val recipe: String) {
        val recipeId: ResourceLocation = requireNotNull(ResourceLocation.tryParse(recipe))
        var batches = 0L
        var workTicks = 0L
        var bestStreak = 0L
        var peakParallel = 0L
        var jobs = BigInteger.ZERO
        var energy = BigInteger.ZERO
        var items = BigInteger.ZERO
        var fluids = BigInteger.ZERO
        var srp = BigInteger.ZERO
        var completedTick = -1L
        var paused = false

        fun save(): CompoundTag = CompoundTag().apply {
            putString("protocol", protocol.id)
            putString("recipe", recipe)
            putLong("batches", batches)
            putLong("workTicks", workTicks)
            putLong("bestStreak", bestStreak)
            putLong("peakParallel", peakParallel)
            putString("jobs", jobs.toString())
            putString("energy", energy.toString())
            putString("items", items.toString())
            putString("fluids", fluids.toString())
            putString("srp", srp.toString())
            putLong("completedTick", completedTick)
            putBoolean("paused", paused)
        }
    }

    private val completed = LinkedHashMap<Protocol, Report>()
    private var run: Report? = null
    private var snapshot: CompoundTag? = null
    var revision = 0L
        private set
    private var duration = 0
    private var observedSteps = 0
    private var lastWork = -1L
    private var lastContinuousTick = -1L
    private var lastSettlementWait = -1L
    private var streak = 0L
    private var batchWorkTicks = 0L
    private var batchBestStreak = 0L

    fun start(protocol: Protocol, recipe: String): Boolean {
        if (run != null) return false
        run = Report(protocol, recipe)
        interrupt()
        changed()
        return true
    }

    fun pause(): Boolean {
        val current = run ?: return false
        if (current.paused) return false
        current.paused = true
        interrupt()
        changed()
        return true
    }

    fun resume(): Boolean {
        val current = run ?: return false
        if (!current.paused) return false
        current.paused = false
        changed()
        return true
    }

    fun cancel(): Boolean {
        if (run == null) return false
        run = null
        interrupt()
        changed()
        return true
    }

    fun activeProtocol(recipe: ResourceLocation): Protocol? =
        run?.takeIf { !it.paused && it.recipeId == recipe }?.protocol

    fun completed(protocol: Protocol): Boolean = completed.containsKey(protocol)

    fun interrupt() {
        duration = 0
        observedSteps = 0
        lastWork = -1
        lastContinuousTick = -1
        lastSettlementWait = -1
        streak = 0
        batchWorkTicks = 0
        batchBestStreak = 0
    }

    fun advance(tick: Long, step: Int, batchDuration: Int) {
        if (run?.paused != false) return
        if (step == 1) {
            if (duration != 0) interrupt()
            duration = batchDuration
            batchWorkTicks = 0
            batchBestStreak = 0
        }
        if (duration <= 0 || duration != batchDuration || step != observedSteps + 1 || tick < lastWork) {
            interrupt()
            return
        }
        if (tick != lastWork) {
            // Accelerated callbacks can apply multiple recipe steps within the same world tick.
            if (lastContinuousTick < 0 || tick - lastContinuousTick > 1) streak = 0
            batchWorkTicks++
            streak++
        }
        batchBestStreak = maxOf(batchBestStreak, streak)
        observedSteps++
        lastWork = tick
        lastContinuousTick = tick
    }

    /** A healthy machine is waiting for the scheduled transfer. Keep continuity without crediting idle ticks. */
    fun deferScheduledSettlement(tick: Long, batchDuration: Int) {
        if (duration == batchDuration && duration > 0 && observedSteps == duration
            && lastContinuousTick >= 0 && tick - lastContinuousTick == 1L && tick - lastWork <= 3) {
            lastContinuousTick = tick
        }
    }

    fun awaitSettlement(tick: Long) {
        if (duration > 0 && observedSteps == duration && withinSettlementWindow(tick)) {
            lastSettlementWait = tick
            if (tick > lastWork) lastContinuousTick = -1
        }
    }

    private fun withinSettlementWindow(tick: Long) =
        tick - lastWork in 0..3 || lastSettlementWait >= 0 && tick - lastSettlementWait in 0..4

    fun settle(tick: Long, parallel: Long, energy: BigInteger, items: BigInteger, fluids: BigInteger, srp: BigInteger) {
        val current = run ?: return
        // Harvest finishes on the next four-tick transfer pass. Never fill an observation gap with elapsed time.
        if (current.paused || parallel <= 0 || duration == 0 || observedSteps != duration ||
            !withinSettlementWindow(tick)) {
            interrupt()
            return
        }
        current.batches++
        current.workTicks += batchWorkTicks
        current.bestStreak = maxOf(current.bestStreak, batchBestStreak)
        current.peakParallel = maxOf(current.peakParallel, parallel)
        current.jobs += BigInteger.valueOf(parallel)
        current.energy += energy
        current.items += items
        current.fluids += fluids
        current.srp += srp
        duration = 0
        observedSteps = 0
        lastSettlementWait = -1
        if (current.protocol.complete(current)) {
            current.completedTick = tick
            completed[current.protocol] = current
            run = null
            interrupt()
            changed()
        } else snapshot = null
    }

    private fun changed() {
        revision++
        snapshot = null
    }

    fun snapshot(): CompoundTag {
        snapshot?.let { return it }
        return CompoundTag().apply {
            putLong("revision", revision)
            run?.let { put("run", it.save()) }
            put("completed", CompoundTag().apply {
                completed.forEach { (protocol, report) -> put(protocol.id, report.save()) }
            })
        }.also { snapshot = it }
    }

    fun save(): CompoundTag = snapshot().copy().apply { putInt("Version", 1) }

    fun hasData(): Boolean = revision != 0L

    companion object {
        @JvmStatic fun load(tag: CompoundTag): StellarExperimentBook {
            require(tag.getInt("Version") == 1) { "Unknown stellar experiment version" }
            val book = StellarExperimentBook()
            book.revision = tag.getLong("revision")
            if (tag.contains("run", Tag.TAG_COMPOUND.toInt())) book.run = report(tag.getCompound("run"))
            val finished = tag.getCompound("completed")
            for (protocol in Protocol.entries) {
                if (finished.contains(protocol.id, Tag.TAG_COMPOUND.toInt())) {
                    val completion = report(finished.getCompound(protocol.id))
                    require(completion.protocol == protocol && completion.completedTick >= 0 && protocol.complete(completion)) {
                        "Invalid stellar experiment result"
                    }
                    book.completed[protocol] = completion
                }
            }
            return book
        }

        private fun report(tag: CompoundTag): Report {
            val protocol = requireNotNull(Protocol.fromId(tag.getString("protocol"))) { "Unknown stellar experiment" }
            val recipe = tag.getString("recipe")
            return Report(protocol, recipe).apply {
                batches = tag.getLong("batches")
                workTicks = tag.getLong("workTicks")
                bestStreak = tag.getLong("bestStreak")
                peakParallel = tag.getLong("peakParallel")
                jobs = StellarEvolutionSavedData.parseSavedAmount(tag.getString("jobs"))
                energy = StellarEvolutionSavedData.parseSavedAmount(tag.getString("energy"))
                items = StellarEvolutionSavedData.parseSavedAmount(tag.getString("items"))
                fluids = StellarEvolutionSavedData.parseSavedAmount(tag.getString("fluids"))
                srp = StellarEvolutionSavedData.parseSavedAmount(tag.getString("srp"))
                completedTick = tag.getLong("completedTick")
                paused = tag.getBoolean("paused")
            }
        }
    }
}
