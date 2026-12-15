package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation

// Looking at the front, as in MillenniumControlPanel: KLM / N~O / PQP.
internal val millenniumPorts = listOf(
    "input_bus", "dynamo", "output_bus",
    "fuel_hatch", "stars", "product_hatch",
    "transmitter", "reagent_hatch", "transmitter"
)

// The controller checks this limit while advancing a paid recipe, not when exporting its final products.
internal fun Snapshot.millenniumPowerShortfall(): Boolean {
    val batch = job() ?: return false
    return formed() && enabled() && phase() != "pending" && maxVoltage() >= 0 &&
        batch.progress() >= 0 && batch.progress() < batch.duration() && batch.eut() > maxVoltage()
}

// RecipeResult keys from GTL, not translated strings. A failed lookup is not a diagnosis of missing inputs.
private fun Component.isRecipeFailure() = when ((contents as? TranslatableContents)?.key) {
    "gtceu.recipe.fail.Input", "gtceu.recipe.fail.Output", "gtceu.recipe.fail.voltage.tier",
    "gtceu.recipe.fail.no.enough.eu.out" -> true
    else -> false
}

internal fun Snapshot.millenniumReportedFailure(): Component? {
    if (!formed() || !enabled() || (phase() != "idle" && phase() != "waiting")) return null
    // Telemetry appends each source as a plain copy. Do not scan hover text, arguments or nested advice.
    val message = reason() ?: return null
    return if (message.isRecipeFailure()) message else message.siblings.firstOrNull { it.isRecipeFailure() }
}

// A lookup miss describes a lookup, not an admission verdict or a shortage of any material.
internal fun Snapshot.millenniumLookup(): Component? {
    if (!formed() || !enabled() || phase() != "idle" && phase() != "waiting") return null
    val source = reason() ?: return null
    fun exact(value: Component) = (value.contents as? TranslatableContents)?.key == "gtceu.recipe.fail.find"
    return source.takeIf(::exact) ?: source.siblings.firstOrNull(::exact)
}

// The GT widget and the world installation list are independent streams. Only the same menu
// sample that drives the header may declare a missing structure or a disabled machine.
internal fun Snapshot?.millenniumPreviewState(stale: Boolean, failed: Boolean) = when {
    this == null -> if (stale) "stale" else "pending"
    !formed() -> "unformed"
    !enabled() -> "off"
    failed -> "failed"
    else -> "sync"
}

internal fun Snapshot.millenniumEmptyIdle() =
    formed() && enabled() && !unloaded() && phase() == "idle" && job() == null

// GT's reason also includes advisory tooltip text. A hint alone must never be promoted to a machine fault.
internal fun Snapshot.millenniumAttention(): String? = when {
    unloaded() -> "unloaded"
    !formed() -> if (failedPos() == null) "unformed" else "failed_at"
    millenniumPowerShortfall() -> "power_low"
    phase() == "waiting" -> "waiting"
    else -> null
}

internal fun millenniumDiagnosis(y: Int, low: Int, high: Int, formed: Boolean, enabled: Boolean) = when {
    low > high -> "shallow"
    y !in low..high -> "height"
    !formed -> "unformed"
    !enabled -> "stopped"
    else -> "formed"
}

// Front view, not hatch facing. Matches MillenniumStructure.symbolAt in all four orientations.
internal fun millenniumSocket(center: BlockPos, front: Direction, cell: Int): BlockPos =
    center.above(1 - cell / 3).relative(front.clockWise, 1 - cell % 3)

internal fun millenniumRatio(value: Long, capacity: Long): Float? =
    if (value < 0 || capacity <= 0) null else (value.toFloat() / capacity).coerceIn(0f, 1f)

// Inputs are already paid when a batch begins. This is a stock comparison, not a server verdict.
internal fun millenniumNextDeficit(need: Long, stock: Long): Long? =
    if (need < 0 || stock < 0) null else (need - stock).coerceAtLeast(0)

// An explicit preview ID must never fall back to a different, paid batch after a recipe reload.
internal fun Snapshot.millenniumTarget(tab: Int, selected: ResourceLocation?): Job? =
    if (tab == 0 || selected == null) job() else recipes().firstOrNull { it.id() == selected }

private fun addAmount(current: Long, amount: Long): Long =
    if (current < 0 || amount < 0 || current > Long.MAX_VALUE - amount) -1L else current + amount

// The server only publishes guaranteed, single-ID terms. Count a repeated ingredient's demand twice,
// but never spend its one observed stock twice. No tag expansion or substitutions on the client.
internal fun List<Flow>.millenniumGrouped(): List<Flow> {
    if (size < 2) return this
    val grouped = linkedMapOf<Pair<String, ResourceLocation>, Flow>()
    for (term in this) {
        val key = term.kind() to term.id()
        val previous = grouped[key]
        grouped[key] = if (previous == null) term else Flow(term.kind(), term.id(),
            addAmount(previous.amount(), term.amount()),
            if (previous.available() == term.available()) term.available() else -1L)
    }
    return if (grouped.size == size) this else grouped.values.toList()
}

/** One disposable, client-only index per machine sample. No level, recipe-manager or inventory queries. */
internal class MillenniumDiagnostics(private val sample: Snapshot) {
    val ports = sample.ports().distinctBy { it.pos() }
    val inputs = ports.count { "item_in" in it.roles() || "fluid_in" in it.roles() }
    val outputs = ports.count { "item_out" in it.roles() || "fluid_out" in it.roles() || "energy_out" in it.roles() }
    private val inventory = mutableMapOf<BlockPos, List<Slot>>()
    private val stored = mutableMapOf<Triple<String, Boolean, ResourceLocation>, MutableMap<BlockPos, Long>>()

    init {
        if (sample.formed() && sample.detailed() && sample.canControl()) {
            for (port in ports) {
                if (!port.accessible()) continue
                val slots = port.slots().distinctBy { Triple(it.kind(), it.output(), it.index()) }
                inventory[port.pos()] = slots
                for (slot in slots) {
                    val id = slot.id() ?: continue
                    if (slot.amount() <= 0 || slot.kind() + (if (slot.output()) "_out" else "_in") !in port.roles()) continue
                    val amounts = stored.getOrPut(Triple(slot.kind(), slot.output(), id)) { linkedMapOf() }
                    amounts[port.pos()] = addAmount(amounts[port.pos()] ?: 0L, slot.amount())
                }
            }
        }
    }

    fun slots(port: Port) = inventory[port.pos()].orEmpty()

    /** Keep the server's unknown sentinel. Never upgrade a partial list of local hatches into total stock. */
    fun stock(flow: Flow): Long {
        if (!sample.formed() || !sample.canControl() || flow.available() < 0 ||
            flow.kind() != "item" && flow.kind() != "fluid") return -1
        if (!sample.detailed()) return flow.available()
        val amounts = stored[Triple(flow.kind(), false, flow.id())]
        val observed = amounts?.values?.fold(0L, ::addAmount) ?: 0L
        return if (observed == flow.available()) observed else -1
    }

    /** A matching role is not evidence of contents or free capacity. Keep actual and type-only groups separate. */
    fun matches(kind: String, output: Boolean, id: ResourceLocation): List<Pair<Port, Long?>> {
        val amounts = stored[Triple(kind, output, id)]
        val role = kind + if (output) "_out" else "_in"
        return ports.filter { role in it.roles() }
            .map { it to amounts?.get(it.pos())?.takeIf { amount -> amount > 0 } }
            .sortedBy { it.second == null }
    }
}
