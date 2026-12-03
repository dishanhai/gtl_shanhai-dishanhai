// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import net.minecraft.client.Minecraft
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.math.ceil

object ArchivePerformance {
    internal enum class Stage { FRAME_CPU, PAGE_LAYOUT, TEXT_LAYOUT, MODEL, SVG, GRAPH }

    private class Sample {
        val buffer = LongArray(512)
        var seen = 0L
        fun add(nanos: Long) { buffer[(seen++ % buffer.size).toInt()] = nanos }
        fun values() = buffer.copyOf(minOf(seen, buffer.size.toLong()).toInt()).sortedArray()
    }

    private val samples = Stage.entries.map { Sample() }.toTypedArray()
    private val threads = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
    private var enabled = false
    private var hit = 0L
    private var miss = 0L
    private var bytes = 0L
    private var allocations = 0L

    @JvmStatic fun start() {
        samples.forEach { it.seen = 0 }
        hit = 0; miss = 0; bytes = 0; allocations = 0
        enabled = true
    }

    @JvmStatic fun stop() { enabled = false }

    internal fun cache(cached: Boolean) {
        if (enabled) if (cached) hit++ else miss++
    }

    internal inline fun <T> measure(stage: Stage, action: () -> T): T {
        if (!enabled) return action()
        val before = System.nanoTime()
        val allocated = if (stage == Stage.FRAME_CPU) allocated() else -1
        try {
            return action()
        } finally {
            record(stage, System.nanoTime() - before, allocated)
        }
    }

    private fun allocated(): Long = threads?.takeIf { it.isThreadAllocatedMemoryEnabled }
        ?.getThreadAllocatedBytes(Thread.currentThread().threadId()) ?: -1L

    private fun record(stage: Stage, nanos: Long, allocated: Long) {
        samples[stage.ordinal].add(nanos)
        if (allocated >= 0) {
            bytes += (allocated() - allocated).coerceAtLeast(0)
            allocations++
        }
    }

    @JvmStatic fun report(): List<String> = buildList {
        val timer = Minecraft.getInstance().frameTimer
        val values = timer.log
        val frames = values.filter { it > 0 }.sorted().toLongArray()
        if (frames.isNotEmpty()) add(distribution("client_frame", frames))
        for (stage in Stage.entries) {
            val bucket = samples[stage.ordinal].values()
            if (bucket.isNotEmpty()) add(distribution(stage.name.lowercase(Locale.ROOT), bucket))
        }
        add("text_layout_cache hit=$hit miss=$miss")
        if (allocations > 0) add("ukn_render_allocated_bytes_per_frame=${bytes / allocations}")
    }

    private fun distribution(label: String, values: LongArray): String {
        fun percentile(fraction: Double) = values[ceil(values.size * fraction).toInt() - 1] / 1e6
        return String.format(Locale.ROOT, "%s n=%d P50=%.2f ms P95=%.2f ms P99=%.2f ms", label, values.size,
            percentile(.50), percentile(.95), percentile(.99))
    }
}
