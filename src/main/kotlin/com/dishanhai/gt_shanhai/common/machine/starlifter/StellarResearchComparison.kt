package com.dishanhai.gt_shanhai.common.machine.starlifter

import appeng.api.stacks.AEFluidKey
import appeng.api.stacks.AEKey
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

internal object StellarResearchComparison {
    data class TraceLine(val title: Component, val text: Component, val source: String, val clipped: Boolean)
    data class Metric(val key: String, val title: Component, val before: Component, val after: Component,
                      val change: Component?, val changed: Boolean, val beforeBar: Float?, val afterBar: Float?,
                      val ratio: Component?, val afterCount: BigInteger?)
    data class Report(val notes: List<Component>, val metrics: List<Metric>, val limits: List<Metric>)

    fun trace(data: CompoundTag, field: String) = data.getList(field, Tag.TAG_COMPOUND.toInt()).map { item ->
        val row = item as CompoundTag
        val key = row.getString("key")
        val source = row.getString("source")
        val operation = label("trace.$key")
        val title = if (source.isEmpty()) operation else label("trace.source", StellarResearchCanvas.name(source), operation)
        val input = row.getString("input")
        val output = row.getString("output")
        val clipped = key in CAP_STEPS && input != output
        val formula = when {
            key in CAP_STEPS -> "min"
            key == "synergy" -> "percent"
            key in setOf("multiply", "scale_product", "compound_permille", "star_factor") -> "multiply"
            key == "scale_divisor" -> "divide"
            key == "add_permille" || key == "connection_bonus" -> "add"
            key == "subtract_permille" -> "subtract"
            else -> "values"
        }
        TraceLine(title, label("trace.formula.$formula", number(input), number(row.getString("operand")), number(output)),
            source, clipped)
    }

    fun prediction(data: CompoundTag): Report {
        val before = data.getCompound("before")
        val after = data.getCompound("after")
        val notes = buildList {
            add(label("prediction.condition", stage(data.getInt("stage"))))
            if (!data.getBoolean("running")) add(label("prediction.offline"))
            if (!data.getBoolean("catalysts")) add(label("prediction.catalyst"))
            if (!data.getBoolean("projected")) add(label("prediction.current_only"))
            if (data.getInt("afterStage") != data.getInt("stage")) add(label("prediction.higher_stage", stage(data.getInt("afterStage"))))
        }
        val metrics = mutableListOf<Metric>()
        val capacityScale = maxOf(before.getLong("theoretical"), after.getLong("theoretical"),
            before.getLong("actual"), after.getLong("actual")).toBigDecimal()
        fun metric(key: String, from: Any, to: Any, scale: BigDecimal? = null) {
            metrics.add(buildMetric(key, label("prediction.$key"), from, to, scale))
        }
        for (key in listOf("theoretical", "actual", "connections", "duration")) {
            metric(key, before.getLong(key).toBigDecimal(), after.getLong(key).toBigDecimal(),
                if (key == "theoretical" || key == "actual") capacityScale else null)
        }
        for (key in listOf("energyPerJob", "items", "fluids", "research", "extracted", "transfer")) {
            metric(key, BigDecimal(before.getString(key)), BigDecimal(after.getString(key)))
        }
        fun rate(snapshot: CompoundTag, key: String, scale: Int = 0): BigDecimal {
            // Cycle-equivalent throughput uses the recipe duration. Live telemetry includes waits and transport.
            return BigDecimal(snapshot.getString(key)).movePointLeft(scale).multiply(BigDecimal.valueOf(20))
                .divide(BigDecimal.valueOf(snapshot.getInt("duration").toLong()), 3, RoundingMode.HALF_UP)
                .stripTrailingZeros()
        }
        metric("research_rate", rate(before, "researchCredit", 6), rate(after, "researchCredit", 6))
        for (key in listOf("items", "fluids", "extracted")) metric("${key}_rate", rate(before, key), rate(after, key))
        fun lifetime(snapshot: CompoundTag): Any {
            val debit = snapshot.getString("extracted").toBigInteger()
            if (debit.signum() == 0) return Component.literal("—")
            val remaining = snapshot.getString("networkReserve").toBigInteger()
            val duration = snapshot.getInt("duration").toBigInteger()
            return (remaining * duration / (debit * 20.toBigInteger())).toBigDecimal()
        }
        metric("lifetime", lifetime(before), lifetime(after))
        metric("limit", StellarResearchCanvas.label("system.limit." + before.getString("limit")),
            StellarResearchCanvas.label("system.limit." + after.getString("limit")))
        val limits = listOf("request", "minimum", "input", "output", "energy", "reserve").map { key ->
            buildMetric(key, label("prediction.$key"), before.getLong(key).toBigDecimal(), after.getLong(key).toBigDecimal())
        }
        return Report(notes, metrics, limits)
    }

    fun clippedParallel(data: CompoundTag): Component? = if (data.contains("parallelClipped"))
        label("parallel_clipped", number(data.getString("parallelStageCap")), number(data.getString("parallelClipped"))) else null

    fun icon(key: String) = when (key) {
        "energy", "energyPerJob" -> "branch_energy"
        "research", "research_rate" -> "research_points"
        "connections", "reserve", "lifetime", "depth" -> "branch_resources"
        "synergy", "limit" -> "branch_gravity"
        "duration", "transfer", "output", "speed" -> "branch_spacetime"
        "yield", "items", "fluids", "extracted", "input", "items_rate", "fluids_rate", "extracted_rate" -> "branch_mining"
        "stage_limit", "fabrication" -> "certification_1"
        else -> "branch_parallel"
    }

    fun metrics(data: CompoundTag): List<Metric> = data.getList("rows", Tag.TAG_COMPOUND.toInt()).map { item ->
        val row = item as CompoundTag
        val key = row.getString("key")
        val resource = if (key == "yield") AEKey.fromTagGeneric(row.getCompound("resource")) else null
        val title = if (resource != null) label(if (resource is AEFluidKey) "yield_fluid" else "yield_item", resource.displayName)
            else label(key)
        buildMetric(key, title, value(key, row.getString("before")), value(key, row.getString("after")))
    }

    private fun buildMetric(key: String, title: Component, from: Any, to: Any, reference: BigDecimal? = null): Metric {
        fun decimal(value: BigDecimal) =
            if (value.stripTrailingZeros().scale() <= 0) StellarResearchWorkspace.format(value.toBigIntegerExact())
            else value.stripTrailingZeros().toPlainString()
        fun display(value: Any) = when (value) {
            is Component -> value
            is BigDecimal -> Component.literal(decimal(value))
            else -> Component.literal(value.toString())
        }
        fun signed(value: BigDecimal) = (if (value.signum() > 0) "+" else "") + decimal(value)
        val changed = if (from is BigDecimal && to is BigDecimal) from.compareTo(to) != 0 else from != to
        val change = if (changed && from is BigDecimal && to is BigDecimal) {
            val delta = to - from
            if (from.signum() == 0) label("delta_zero", signed(delta))
            else label("delta", signed(delta), signed(delta.movePointRight(2).divide(from.abs(), 2, RoundingMode.HALF_UP)))
        } else null
        if (from is BigDecimal && to is BigDecimal) {
            val scale = reference ?: from.abs().max(to.abs())
            val ratio = if (changed) StellarResearchTerminalNumbers.ratio(from, to)?.let { label("ratio", decimal(it)) } else null
            return Metric(key, title, display(from), display(to), change, changed,
                StellarResearchTerminalNumbers.fraction(from, scale), StellarResearchTerminalNumbers.fraction(to, scale), ratio,
                if (to.stripTrailingZeros().scale() <= 0) to.toBigIntegerExact() else null)
        }
        return Metric(key, title, display(from), display(to), change, changed, null, null, null, null)
    }

    fun lines(data: CompoundTag, rows: List<Metric>) = buildList {
        fun heading(key: String, vararg args: Any) { add(label(key, *args) to true) }
        fun note(key: String, vararg args: Any) { add(label(key, *args) to false) }
        val before = data.getInt("before")
        val after = data.getInt("after")
        val stage = stage(data.getInt("stage"))
        when {
            data.getBoolean("complete") -> heading("complete", before, after)
            data.getBoolean("capped") -> heading("capped", after)
            else -> heading("levels", before, after)
        }
        if (data.getBoolean("conditional")) note("conditional", stage)
        else note("current", stage)
        if (data.getBoolean("noRecipe")) note("no_recipe")
        if (data.contains("recipe")) note("recipe", data.getString("recipe"))
        val changedMetrics = rows.any { it.changed && it.key != "parallel_before_stage_limit" }
        var changed = changedMetrics
        clippedParallel(data)?.let { add(it to true) }
        if (data.contains("material")) note("material", Component.translatable(data.getString("material")))
        if (data.contains("operation")) {
            val old = permission(data.getBoolean("beforePermission"))
            val next = permission(data.getBoolean("afterPermission"))
            heading("row", label(data.getString("operation")), old, next)
            if (!data.getBoolean("operationActive")) note("requires_omega")
            changed = changed || old != next
        }
        if (!changed && !data.getBoolean("noRecipe")) note("unchanged")

        val promotions = data.getList("promotions", Tag.TAG_COMPOUND.toInt())
        for (index in promotions.indices) {
            val entry = promotions.getCompound(index)
            heading("promotion", stage(entry.getInt("stage")), number(entry.getString("cost")))
            heading("row", label("stage_limit"), number(entry.getLong("previousCap").toString()),
                number(entry.getLong("capacity").toString()))
            val previousDepth = entry.getInt("previousDepth")
            if (previousDepth != entry.getInt("depth"))
                heading("row", label("depth"), previousDepth, entry.getInt("depth"))
            val previousSlots = entry.getInt("previousConnections")
            if (previousSlots != entry.getInt("connections"))
                heading("row", label("connections"), previousSlots, entry.getInt("connections"))
            val stars = entry.getList("stars", Tag.TAG_STRING.toInt())
            for (star in stars) note("star", Component.translatable(StarLifterTerminal.TEXT +
                "evolution.network.type." + star.asString))
        }
    }

    private fun value(key: String, raw: String): Any = when (key) {
        "research" -> BigDecimal(raw).movePointLeft(6)
        "fabrication" -> if (raw == "0") permission(false)
            else StellarResearchWorkspace.roman(raw.toInt())
        else -> BigDecimal(raw)
    }

    private fun permission(value: Boolean) = label(if (value) "authorized" else "unauthorized")
    private fun stage(value: Int) = if (value == 14) "Ω" else "T$value"
    private fun number(value: String) = StellarResearchWorkspace.format(value.toBigInteger())
    private fun label(key: String, vararg args: Any) = StellarResearchCanvas.label("compare.$key", *args)
    private val CAP_STEPS = setOf("compute", "stability", "extraction", "transfer", "stage_limit", "hard_cap",
        "connection_cap", "yield_cap", "request_cap", "input_cap", "output_cap", "energy_cap", "reserve_cap")
}
