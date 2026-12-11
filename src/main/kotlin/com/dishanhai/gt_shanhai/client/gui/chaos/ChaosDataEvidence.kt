package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component

/** Presentation provenance: a cached observation can carry a number, but is never current. */
internal enum class ChaosDataValidity { CURRENT, STALE, UNREPORTED, UNAVAILABLE }
internal enum class ChaosDataSource { WINDOW, MACHINE_SAMPLE, CONTROLLER, CONFIGURATION }

internal data class ChaosDataReading<T>(
    val value: T?, val validity: ChaosDataValidity, val source: ChaosDataSource, val tick: Long?,
) {
    fun label(render: (T) -> Component): Component {
        val measured = value?.let(render)
        return when (validity) {
            ChaosDataValidity.CURRENT -> measured ?: chaosText("workbench.unreported")
            ChaosDataValidity.STALE -> measured?.let { chaosText("lastValue", it) }
                ?: chaosText("workbench.unreported")
            ChaosDataValidity.UNREPORTED -> chaosText("workbench.unreported")
            ChaosDataValidity.UNAVAILABLE -> chaosText("data.notApplicable")
        }
    }

    companion object {
        fun <T> observed(value: T?, current: Boolean, source: ChaosDataSource, tick: Long?) =
            ChaosDataReading(value, when {
                value == null -> ChaosDataValidity.UNREPORTED
                current -> ChaosDataValidity.CURRENT
                else -> ChaosDataValidity.STALE
            }, source, tick)
    }
}

/** Read-only projection of one terminal session. Never add a second counter or derive a receipt. */
internal class ChaosDataEvidence(
    private val live: TerminalTelemetry, private val now: Long, val reading: ChaosWorkbenchReadings,
) {
    val window get() = reading.window
    val sampleTick get() = live.sampled.takeIf { it >= 0 }
    val serverTick get() = live.serverTick.takeIf { it >= 0 }
    val sequence get() = live.sequence.takeIf { it > 0 }
    val link get() = live.link(now)

    fun number(key: String): ChaosDataReading<Long> {
        val value = when {
            live.data.contains(key, Tag.TAG_LONG.toInt()) -> live.data.getLong(key)
            live.data.contains(key, Tag.TAG_INT.toInt()) -> live.data.getInt(key).toLong()
            else -> null
        }?.takeIf { it >= 0 }
        val configuration = key == "perExtractor" || key == "perWorker"
        // terminalSnapshot overlays today's controller buffer separately from its last settled window.
        val snapshot = configuration || key == "bufferEnergy"
        val source = when {
            configuration -> ChaosDataSource.CONFIGURATION
            snapshot -> ChaosDataSource.CONTROLLER
            else -> ChaosDataSource.MACHINE_SAMPLE
        }
        return ChaosDataReading.observed(value, if (snapshot) reading.controllerCurrent else reading.current,
            source, if (snapshot) null else sampleTick)
    }

    fun flag(key: String): ChaosDataReading<Boolean> {
        val value = live.data.takeIf { it.contains(key, Tag.TAG_BYTE.toInt()) }?.getBoolean(key)
        val fromController = key == "formed" || key == "enabled"
        return ChaosDataReading.observed(value, if (fromController) reading.controllerCurrent else reading.current,
            if (fromController) ChaosDataSource.CONTROLLER else ChaosDataSource.MACHINE_SAMPLE,
            if (fromController) null else sampleTick)
    }

    fun count(key: String): ChaosDataReading<Int> {
        val mask = live.data.takeIf { it.contains(key, Tag.TAG_INT.toInt()) }?.getInt(key)
        return ChaosDataReading.observed(mask?.let(Integer::bitCount), reading.current,
            ChaosDataSource.MACHINE_SAMPLE, sampleTick)
    }

    data class Head(val waiting: Boolean, val cursor: Int?)
    fun head(): Head? {
        if (!reading.current) return null
        val pending = number("pending").value ?: return null
        return if (pending == 0L) Head(waiting = false, cursor = null)
        else Head(waiting = true, cursor = number("branchCursor").value
            ?.takeIf { it < OrbitalComputation.BRANCHES.toLong() }?.toInt())
    }

    data class Settlement(val completed: ChaosDataReading<Long>, val paths: Long?, val kernel: Long?)
    fun settlement(): Settlement {
        val completed = number("completed")
        if (completed.value == null || completed.value <= 0L) return Settlement(completed, null, null)
        return Settlement(completed, number("lastPaths").value?.takeIf { it <= OrbitalComputation.BRANCHES },
            number("lastKernelVersion").value?.takeIf { it == 1L || it == 2L })
    }

    /** Server ticks; only truly adjacent authoritative windows may be joined. */
    data class LoadPoint(val tick: Long, val percent: Int, val continues: Boolean)
    fun loadTrend(): List<LoadPoint> = buildList {
        var previous: Long? = null
        var lastAccepted = -1L
        for (sample in live.samples) {
            if (sample.tick() <= lastAccepted || sample.load() !in 0..100) {
                previous = null
                continue
            }
            val tick = sample.tick()
            add(LoadPoint(tick, sample.load(), previous?.let { tick - it == OrbitalComputation.WINDOW_TICKS.toLong() } == true))
            previous = tick
            lastAccepted = tick
        }
    }

    fun events(): List<TerminalTelemetry.Event> = live.events.descendingIterator().asSequence().toList()
}
