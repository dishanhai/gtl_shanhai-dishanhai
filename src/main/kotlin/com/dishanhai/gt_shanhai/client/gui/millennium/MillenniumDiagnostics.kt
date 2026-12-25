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
    return !batch.wireless() && formed() && !unloaded() && enabled() && phase() != "pending" && maxVoltage() >= 0 &&
        batch.progress() >= 0 && batch.progress() < batch.duration() && batch.eut() > maxVoltage()
}

// GTL and plan failures are identified by key. A failed lookup does not establish a shortage.
private fun Component.isRecipeFailure() = when ((contents as? TranslatableContents)?.key) {
    "gtceu.recipe.fail.Input", "gtceu.recipe.fail.Output", "gtceu.recipe.fail.voltage.tier",
    "gt_shanhai.production.reason.missing", "gt_shanhai.production.reason.output",
    "gt_shanhai.production.reason.locked", "gt_shanhai.production.reason.voltage",
    "gt_shanhai.production.reason.transmitter", "gt_shanhai.production.reason.recipe",
    "gt_shanhai.production.reason.damaged", "gt_shanhai.production.reason.wireless_owner",
    "gt_shanhai.production.reason.wireless_full", "gt_shanhai.production.reason.wireless_unavailable",
    "gtceu.recipe.fail.no.enough.eu.out" -> true
    else -> false
}

internal fun Component.millenniumPlanSource() =
    (contents as? TranslatableContents)?.key?.startsWith("gt_shanhai.production.reason.") == true

internal fun Snapshot.millenniumReportedFailure(): Component? {
    if (!formed() || unloaded() || !enabled() || (phase() != "idle" && phase() != "waiting")) return null
    // Telemetry appends each source as a plain copy. Do not scan hover text, arguments or nested advice.
    val message = reason() ?: return null
    return if (message.isRecipeFailure()) message else message.siblings.firstOrNull { it.isRecipeFailure() }
}

// These facts describe the server queue, not a failure of an item bus or a player permission.
internal fun Snapshot.millenniumPlanNotice(): Component? {
    if (!millenniumEmptyIdle()) return null
    val message = reason() ?: return null
    fun notice(part: Component) = when ((part.contents as? TranslatableContents)?.key) {
        "gt_shanhai.production.reason.queue_empty", "gt_shanhai.production.reason.queue_ready",
        "gt_shanhai.production.reason.complete", "gt_shanhai.production.reason.stock",
        "gt_shanhai.production.reason.waiting" -> true
        else -> false
    }
    val result = message.takeIf(::notice) ?: message.siblings.firstOrNull(::notice) ?: return null
    return if (result.siblings.isEmpty()) result else result.plainCopy()
}

// A lookup miss describes a lookup, not an admission verdict or a shortage of any material.
internal fun Snapshot.millenniumLookup(): Component? {
    if (!formed() || unloaded() || !enabled() || phase() != "idle" && phase() != "waiting") return null
    val source = reason() ?: return null
    fun exact(value: Component) = (value.contents as? TranslatableContents)?.key == "gtceu.recipe.fail.find"
    return source.takeIf(::exact) ?: source.siblings.firstOrNull(::exact)
}

// A lookup for the next mode cannot diagnose the already paid job. Keep GT's own text
// in the native report, and an explicit rejection (e.g. full output) in the current facts.
internal fun Snapshot.millenniumCurrentEvidence(includeNote: Boolean = false): Component? {
    // Show the outcome only. Siblings may describe a different lookup and stay in the original report.
    val outcome = millenniumReportedFailure() ?: millenniumPlanNotice() ?: millenniumLookup()?.let {
        if (!millenniumMissedRecipe()) return null
        it
    }
    if (outcome != null) return if (outcome.siblings.isEmpty()) outcome else outcome.plainCopy()
    return reason()?.takeIf { includeNote && formed() && !unloaded() && enabled() &&
        (phase() == "idle" || phase() == "waiting") }
}

// The GT widget and the world installation list are independent streams. Only the same menu
// sample that drives the header may declare a missing structure or a disabled machine.
internal fun Snapshot?.millenniumPreviewState(stale: Boolean, failed: Boolean) = when {
    stale -> "stale"
    this == null -> "pending"
    !formed() -> "unformed"
    !enabled() -> "off"
    failed -> "failed"
    else -> "sync"
}

internal fun Snapshot.millenniumEmptyIdle() =
    formed() && enabled() && !unloaded() && phase() == "idle" && job() == null

// Availability of a read-only catalog is independent of permission to modify machine settings.
// A lookup may be stale, belong to the next batch, or sit beside an explicit rejection.
internal fun Snapshot.millenniumMissedRecipe(): Boolean {
    if (!millenniumEmptyIdle() || millenniumLookup() == null) return false
    val message = reason() ?: return false
    // An additional GT failure, including a new type we cannot explain, rules out the shortcut.
    fun otherFailure(component: Component): Boolean {
        val key = (component.contents as? TranslatableContents)?.key ?: return false
        return component.isRecipeFailure() || key.startsWith("gtceu.recipe.fail.") && key != "gtceu.recipe.fail.find"
    }
    return !otherFailure(message) && message.siblings.none(::otherFailure)
}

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

// Resolve on first entry, not every draw: the player may already be inspecting another row.
// A GT lookup hint cannot outrank a concrete failure or be attributed to a paid batch.
internal fun Snapshot.millenniumEvidenceKey(): String = when {
    unloaded() -> "chunks"
    !formed() -> if (failedPos() != null) "gap" else "frame"
    phase() == "pending" -> "operation"
    !enabled() -> "enable"
    millenniumPowerShortfall() -> "voltage"
    millenniumReportedFailure() != null -> "reason"
    millenniumPlanNotice() != null -> "plan_state"
    millenniumMissedRecipe() -> "lookup"
    millenniumOperation() == "working" -> "batch"
    else -> "operation"
}

// Front view, not hatch facing. Matches MillenniumStructure.symbolAt in all four orientations.
internal fun millenniumSocket(center: BlockPos, front: Direction, cell: Int): BlockPos =
    center.above(1 - cell / 3).relative(front.clockWise, 1 - cell % 3)

internal fun millenniumRatio(value: Long, capacity: Long): Float? =
    if (capacity <= 0 || value !in 0L..capacity) null else value.toFloat() / capacity

// Inputs are already paid when a batch begins. This is a stock comparison, not a server verdict.
internal fun millenniumNextDeficit(need: Long, stock: Long): Long? =
    if (need < 0 || stock < 0) null else (need - stock).coerceAtLeast(0)

// The catalogue includes both modes, but a default must come from the setting in this sample.
internal fun Snapshot.millenniumMatchesMode(recipe: Job) = mode() in 0..1 && mode() == recipe.mode()

internal fun Snapshot.millenniumCatalogDefault(): Job? =
    if (detailed()) recipes().firstOrNull(::millenniumMatchesMode) else null

// A paid batch can belong to the old mode. Only a browsed recipe is a different-mode preview.
internal fun Snapshot.millenniumPreviewOnly(selected: ResourceLocation?, recipe: Job) =
    selected != null && !millenniumMatchesMode(recipe)

// Output handling keeps a completed batch only while it waits; a full bar isn't proof of delivery.
internal fun Snapshot.millenniumOperation(): String =
    when {
        !formed() || unloaded() -> "unavailable"
        phase() == "working" && job()?.let { it.duration() > 0 && it.progress() in 0..it.duration() } != true -> "pending"
        enabled() && phase() == "waiting" &&
            job()?.let { it.duration() > 0 && it.progress() >= it.duration() } == true -> "awaiting_output"
        else -> when (val value = phase()) {
            "idle", "working", "waiting", "suspended", "pending" -> value
            else -> "unavailable"
        }
    }

// An explicit preview ID must never fall back to a different, paid batch after a recipe reload.
internal fun Snapshot.millenniumTarget(tab: Int, selected: ResourceLocation?): Job? =
    if (tab == 0 || selected == null) job() else recipes().singleOrNull { it.id() == selected }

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
    // A record appearing twice by reference is still one port. Two independent observations at
    // one address cannot prove which holder owns the slots; exclude those addresses from matching.
    private val observed = if (sample.formed() && !sample.unloaded()) sample.ports() else emptyList()
    private val unique = observed.distinctBy { it.pos() }
    private val collisions = if (unique.size == observed.size) emptySet() else observed
        .filter { candidate -> unique.any { it.pos() == candidate.pos() && it !== candidate } }
        .mapTo(mutableSetOf()) { it.pos() }
    val ports = if (collisions.isEmpty()) unique else unique.filterNot { it.pos() in collisions }
    val inputs = ports.count { "item_in" in it.roles() || "fluid_in" in it.roles() }
    val outputs = ports.count { "item_out" in it.roles() || "fluid_out" in it.roles() || "energy_out" in it.roles() }
    private val inventory = mutableMapOf<BlockPos, List<Slot>>()
    private val stored = mutableMapOf<Triple<String, Boolean, ResourceLocation>, MutableMap<BlockPos, Long>>()

    init {
        if (sample.detailed() && sample.canControl()) {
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
        if (!sample.formed() || sample.unloaded() || !sample.canControl() || flow.available() < 0 ||
            flow.kind() != "item" && flow.kind() != "fluid") return -1
        if (collisions.isNotEmpty()) return -1
        if (!sample.detailed()) return flow.available()
        // A partial, hidden inventory must not accidentally verify an apparent zero.
        if (ports.any { !it.accessible() && flow.kind() + "_in" in it.roles() }) return -1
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
