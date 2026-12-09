package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.math.BigInteger


/** Journal points are server receipts. A gap stays empty; the local progress animation never feeds this plot. */
internal class StellarEngineeringInspection(private val sync: StarLifterTerminalSync) {
    var controlsRevision = 0L
        private set
    private var revision = -1L
    private var points = emptyList<StellarEngineeringSamples.Interval>()
    private val spans = intArrayOf(600, 1800, 4800)
    var channel = 0
        private set
    var range = 1
        private set
    var eventFilter = 0
        private set
    private val metricNames = listOf("intake", "spent", "items", "fluid", "reserve", "parallel", "cycles")
    private var eventOffset = 0
    private var filteredCount = 0
    private val filters = listOf("all", "operation", "research", "condition")

    private fun refresh() {
        if (revision == sync.historyRevision()) return
        points = StellarEngineeringSamples.read(sync.engineeringHistory())
        revision = sync.historyRevision()
    }
    fun switchMetric() { channel = (channel + 1) % metricNames.size; controlsRevision++ }
    fun switchRange() { range = (range + 1) % spans.size; controlsRevision++ }
    fun switchFilter() { eventFilter = (eventFilter + 1) % filters.size; eventOffset = 0; controlsRevision++ }
    fun switchEventPage() { eventOffset = if (eventOffset + 5 >= filteredCount) 0 else eventOffset + 5; controlsRevision++ }
    fun eventPage() = readout("event_page", if (filteredCount == 0) 0 else eventOffset / 5 + 1, (filteredCount + 4) / 5)
    fun metric() = readout("metric." + metricNames[channel])
    fun rangeLabel() = readout("range", spans[range])
    fun filterLabel() = readout("filter." + filters[eventFilter])

    fun forecast(advancing: Boolean, accessible: BigInteger?): BigInteger? {
        return StellarEngineeringSamples.remainingCycles(accessible, number(sync.group("evolution"), "homeDebitForTwoSettlements"), advancing)
    }

    fun rates(advancing: Boolean, accessible: BigInteger?): List<Component> {
        refresh()
        val tick = sync.group("engineeringClock").getLong("tick")
        val p = points.lastOrNull()?.takeIf { tick >= it.tick() && tick - it.tick() < 2 * StellarTerminalLog.STEP }
        val result = if (p == null) mutableListOf(readout("no_window")) else mutableListOf(
            readout("interval", p.tick()-p.span(), p.tick()), readout("rate_intake", p.rate(p.intake())),
            readout("rate_items", p.rate(p.items())), readout("rate_fluid", p.rate(p.fluid())))
        val forecast = forecast(advancing, accessible)
        result += if (forecast == null) readout("no_forecast") else readout("forecast", forecast.toString())
        return result
    }
    fun events(limit: Int): List<Component> {
        val entries = sync.engineeringHistory().getList("events", 10)
        val lines = mutableListOf<Component>()
        var count = 0
        for (i in entries.size - 1 downTo 0) {
            val entry = entries.getCompound(i)
            val kind = entry.getString("kind")
            val group = when (kind) {
                "enabled", "paused", "settled", "interrupted" -> "operation"
                "promotion", "certified", "material" -> "research"
                else -> "condition"
            }
            if (eventFilter != 0 && group != filters[eventFilter]) continue
            if (count++ < eventOffset || lines.size >= limit) continue
            val detail = when (kind) {
                "blocker", "recovery" -> entry.getString("detail").let { reason ->
                    val key = "gt_shanhai.star_lifter.evolution.limit." + reason
                    if (net.minecraft.client.resources.language.I18n.exists(key)) Component.translatable(key) else Component.literal(reason)
                }
                else -> Component.literal(entry.getString("detail"))
            }
            lines += readout("event", entry.getLong("t"), readout("event." + kind, detail))
        }
        filteredCount = count
        if (eventOffset >= count) eventOffset = 0
        return lines.ifEmpty { listOf(readout("no_events")) }
    }
    fun chart(g: GuiGraphics, area: WorkbenchArea, pointerX: Int, pointerY: Int): Component? {
        refresh()
        if (area.width < 12 || area.height < 10 || points.isEmpty()) return null
        val end = sync.group("engineeringClock").getLong("tick")
        val span = spans[range].toLong()
        val start = end - span
        val first = points.indexOfFirst { it.tick() > start && it.tick() <= end }
        if (first < 0) return null
        var peak = BigInteger.ONE
        for (i in first until points.size) peak = peak.max(points[i].value(channel))
        g.hLine(area.x, area.right - 1, area.bottom - 1, StellarTerminalPresentation.RULE)
        var hover: Component? = null
        for (i in first until points.size) {
            val p = points[i]
            if (p.tick() > end) break
            val x1 = area.x + (((p.tick() - p.span() - start).coerceAtLeast(0) * area.width) / span).toInt()
            val x2 = area.x + ((p.tick() - start) * area.width / span).toInt()
            val value = p.value(channel)
            val h = value.multiply(BigInteger.valueOf((area.height - 2).toLong())).divide(peak).toInt()
            val inside = area.contains(pointerX.toDouble(), pointerY.toDouble()) && pointerX >= x1 && pointerX < x2
            g.fill(x1, area.bottom - 1 - h, minOf(area.right, maxOf(x1+1, x2-1)), area.bottom,
                if (inside) StellarTerminalPresentation.GOLD else StellarTerminalPresentation.CYAN)
            if (inside) hover = readout("point", p.tick() - p.span(), p.tick(), metric(), value.toString())
        }
        return hover
    }
    companion object {
        /** Omit a caption when all four sides are occupied rather than painting it over the star. */
        fun outsideSurface(area: WorkbenchArea, cx: Int, cy: Int, rx: Int, ry: Int, width: Int): WorkbenchArea? {
            if (rx <= 0 || ry <= 0 || width <= 8) return null
            fun place(x: Int, y: Int) = if (x >= area.x + 2 && x + width <= area.right - 2 &&
                y >= area.y + 18 && y + 12 <= area.bottom - 4) WorkbenchArea(x, y, width, 12) else null
            return place(cx + rx + 5, cy - 6) ?: place(cx - rx - width - 5, cy - 6) ?:
                place(cx - width / 2, cy - ry - 17) ?: place(cx - width / 2, cy + ry + 5)
        }

        fun readout(key: String, vararg args: Any) =
            Component.translatable(StarLifterTerminal.TEXT + "engineering_station." + key, *args)
        fun parallelCap(tag: CompoundTag): Component? =
            if (tag.contains("theoretical", Tag.TAG_LONG.toInt()))
                readout("parallel_current_cap", tag.getLong("theoretical")) else null

        fun number(tag: CompoundTag, key: String): BigInteger? =
            if (tag.contains(key, 8)) tag.getString(key).toBigIntegerOrNull() else null
    }
}
