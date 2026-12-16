package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkView.*
import com.dishanhai.gt_shanhai.client.gui.millennium.millenniumWorkLabel as ui
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.gregtechceu.gtceu.api.GTValues
import com.gregtechceu.gtceu.utils.GTUtil
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraftforge.fluids.FluidStack
import org.lwjgl.glfw.GLFW.*
import kotlin.math.abs

private const val PREFIX = "gt_shanhai.millennium.ui."
private fun read(key: String) = Component.translatable(PREFIX + "readings." + key)
private fun observe(key: String, vararg args: Any) = Component.translatable(PREFIX + "observation." + key, *args)
private fun section(page: MillenniumOpsPage) = Component.translatable(PREFIX + "shell.ops_" + page.key)
private fun literal(value: Any) = Component.literal(value.toString())
private fun pair(label: Component, value: Component) = ui("pair", label, value)
private fun position(pos: BlockPos) = ui("position", pos.x, pos.y, pos.z)
internal fun millenniumModeName(index: Int) = when (index) {
    0 -> Component.translatable("gtceu.millennium_generation")
    1 -> Component.translatable("gtceu.millennium_synthesis")
    else -> ui("unknown")
}
private fun mode(index: Int) = millenniumModeName(index)
private fun enabled(value: Boolean) = read(if (value) "enabled" else "disabled")
private fun switchLabel(target: Boolean) = ui(if (target) "enable" else "disable")
private fun modeLabel(target: Int) = ui("switch_mode", ui(if (target == 1) "synthesis" else "generation"))
// Pass decimal strings to the translator. In particular a Long must never take a round trip through Double.
private fun grouped(value: Long) = if (value < 1_000) value.toString() else "%,d".format(java.util.Locale.ROOT, value)
internal fun quantity(value: Long, unit: String): Component =
    if (value < 0) ui("unknown") else ui(unit, grouped(value))
// Count the same rows the player will see, including the electrical-only output of a generator.
internal fun Job.millenniumTerms(output: Boolean) =
    if (output) outputs().millenniumGrouped().size + if (eut() > 0) 1 else 0
    else inputs().millenniumGrouped().size

// Only the menu sample knows whether this catalogue is ready. A missing subscription
// is not an empty recipe list; an ambiguous ID is not a safe default.
internal fun Snapshot.millenniumCatalogReachable(): Boolean =
    formed() && !unloaded() && millenniumCatalogDefault()?.let { first ->
        recipes().count { it.id() == first.id() } == 1
    } == true

internal fun Port.millenniumPortKey() = "port:" + pos().asLong() + ":" + id() + ":" +
    roles().distinct().sorted().joinToString(",") + ":" + facing().serializedName + ":" + tier()

private fun flowKey(job: Job, tab: Int, flow: Flow) =
    "flow:" + job.id() + ":" + tab + ":" + flow.kind() + ":" + flow.id()

private fun progress(job: Job) = ui("progress", grouped(job.progress().toLong()), grouped(job.duration().toLong()))
private fun available(s: Snapshot, amount: Long, unit: String) =
    if (s.formed()) quantity(amount, unit) else ui("na")

// In the supported GTLCore build, a generator's aggregate maxVoltage() is the saturated
// power sum (V × A). Only the individual dynamo snapshots are a source of voltages.
internal fun Snapshot.millenniumPeakVoltage(generators: List<Port>): Component {
    if (!formed()) return ui("na")
    if (!complete() || generators.any { it.voltage() < 0L }) return ui("unknown")
    val peak = generators.maxOfOrNull { it.voltage() } ?: return ui("na")
    return quantity(peak, "volts")
}

internal fun Snapshot.millenniumSupply(): Component {
    if (!formed()) return ui("na")
    fun count(n: Long) = if (n < 0) ui("unknown") else literal(grouped(n))
    return ui("budget_pair", count(available()), count(capacity()))
}

// ComputationBuffer reports the shared pool, not this machine's consumption. A zero capacity
// has no denominator; a partial or inconsistent sample cannot substantiate an allocation.
internal fun Snapshot.millenniumAllocated(): Long? =
    if (formed() && capacity() > 0 && available() in 0..capacity()) capacity() - available() else null

internal fun Snapshot.millenniumBudgetHeading(): Component = when {
    !formed() -> read("unformed")
    available() < 0 || capacity() < 0 -> ui("pool_unknown")
    available() > capacity() -> ui("pool_conflict")
    capacity() == 0L -> ui("empty_pool")
    else -> pair(ui("budget_scope"), millenniumSupply())
}

// The same completion bit covers inaccessible ports, filtered slot contents and partial recipes.
// A synchronized subset can be counted, but it cannot establish the total number installed.
internal fun Snapshot.millenniumInstalled(count: Component): Component = when {
    !formed() -> ui("na")
    !complete() -> ui("seen", count)
    else -> count
}

internal fun Snapshot.millenniumNextStep() = when {
    unloaded() || !formed() -> "check_frame"
    phase() == "pending" -> "view_diagnostics"
    !enabled() -> "review_control"
    millenniumPowerShortfall() || millenniumReportedFailure() != null || phase() == "waiting" -> "check_reason"
    millenniumOperation() == "working" -> "view_batch"
    millenniumMissedRecipe() && millenniumCatalogReachable() -> "mode_recipes"
    millenniumEmptyIdle() -> "check_idle"
    else -> "view_diagnostics"
}

// Tick, progress and stock may change under a press. A different action, batch, failed
// position or first recipe is a different destination, even if its translated label matches.
internal fun Snapshot.millenniumTaskIdentity(): String =
    mode().toString() + ":" + job()?.id() + ":" + job()?.mode() + ":" + failedPos()?.asLong() + ":" +
        millenniumCatalogDefault()?.id() + ":" + millenniumEvidenceKey() + ":" + millenniumNextStep()

// A lookup identifies neither a shortage nor the contents of an unobserved catalog.
internal fun Snapshot.millenniumLookupGuide(): Component = when {
    !millenniumMissedRecipe() -> ui("view_evidence_scope")
    mode() !in 0..1 -> ui("mode_unknown")
    !detailed() -> ui("mode_recipes_sync")
    millenniumCatalogReachable() -> ui("check_recipes", mode(mode()))
    complete() && millenniumCatalogDefault() == null -> ui("no_mode_recipes")
    else -> ui("catalog_unknown")
}

// Keep the observed operation even when a replacement dynamo cannot sustain the paid batch.
// Only structured GT results are promoted. Diagnostic details carry the evidence, not a verdict.
internal fun Snapshot.millenniumHeadline(): Component {
    val state = when {
        !formed() -> read("unformed")
        else -> when (val operation = millenniumOperation()) {
            "idle", "working", "waiting", "awaiting_output", "suspended", "pending" -> read(operation)
            else -> read("unavailable")
        }
    }
    val evidence = when {
        unloaded() -> ui("unloaded")
        !formed() -> failedPos()?.let { ui("failed_at", position(it)) }
        millenniumPowerShortfall() -> ui("power_low")
        else -> millenniumCurrentEvidence()
    }
    return if (evidence == null) state else ui("batch_line", state, evidence)
}

internal fun Snapshot.millenniumSubtitle(compact: Boolean = false): Component {
    val join = if (compact) "compact_line" else "batch_line"
    fun state(key: String) = if (compact) Component.translatable(PREFIX + "shell.state_" + key) else read(key)
    fun context(key: String, id: Int): Component {
        if (!compact) return Component.translatable(PREFIX + "shell." + key + "_context", mode(id))
        val value = if (id in 0..1) Component.translatable(PREFIX + "shell.context_" +
            if (id == 0) "generation" else "synthesis") else ui("unknown")
        return ui(key + "_short", value)
    }
    val permission = ui(join, state(if (formed()) "formed" else "unformed"), state(if (enabled()) "enabled" else "disabled"))
    val setting = context("mode", mode())
    val paid = job() ?: return ui(join, permission, setting)
    return ui(join, permission, ui(join, setting, context("batch", paid.mode())))
}

internal fun Snapshot.millenniumBatchMode(): Component {
    job()?.let { return mode(it.mode()) }
    return when (phase()) {
        "pending" -> read("pending")
        "working" -> ui("unknown")
        else -> ui("no_batch")
    }
}

// A missing batch while synchronizing or working is not evidence of zero or inapplicable output.
internal fun Snapshot.millenniumRatedOutput(): Component =
    job()?.let { quantity(it.eut(), "eut") } ?: when (phase()) {
        "working", "pending" -> millenniumBatchMode()
        else -> ui("na")
    }

private fun material(id: ResourceLocation, kind: String): Component {
    if (kind == "fluid") {
        val fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(null)
        if (fluid != null) return FluidStack(fluid, 1).displayName
    } else {
        val item = BuiltInRegistries.ITEM.getOptional(id).orElse(null)
        if (item != null) return item.defaultInstance.hoverName
    }
    return literal(id)
}

private typealias Action = Pair<Component, () -> Unit>

// Keep the stable row identity when an unpaid lookup becomes a real batch. A GT lookup result
// is advice, never proof of missing stock. The diagnostics page retains its source.
internal fun Snapshot.millenniumIdleRow(diagnose: () -> Unit): MillenniumWorkspace.Row {
    val failure = millenniumReportedFailure()
    val hint = failure ?: millenniumLookup() ?: reason() ?: ui("no_detail")
    val notes = if (failure == null) listOf(ui("check_hint"), ui("hint_note")) else listOf(ui("view_evidence_scope"))
    // This row opens diagnosis, unlike the overview's qualified direct catalog shortcut.
    val label = ui(if (failure == null) "check_idle" else "check_reason")
    return MillenniumWorkspace.Row("job", ui("gt_note"), hint, notes, label to diagnose,
        warn = failure != null)
}

private fun alertMark(g: GuiGraphics, box: WorkbenchArea) {
    val x = box.x + 7
    val y = box.y + box.height / 2
    g.fill(x - 4, y - 4, x + 5, y + 5, M_WARN)
    g.fill(x, y - 3, x + 1, y + 1, M_SURFACE)
    g.fill(x, y + 2, x + 1, y + 3, M_SURFACE)
}

/** One shell owns the menu. Rows describe inspected objects, not a second copy of machine state. */
internal class MillenniumWorkspace(
    private val route: (MillenniumOpsPage, Int, Boolean) -> Unit,
    private val command: (String, Int) -> Unit,
    private val port: (BlockPos) -> Unit,
    private val machine: MillenniumControllerMachine,
) {
    internal class Cursor(var filter: Int = 0) {
        var origin: Int? = null
        var originFocus: String? = null
        var index = 0
        var lost = false
        var cargo: Pair<String, ResourceLocation>? = null
        var locate: Pair<String, ResourceLocation>? = null
        var direction = 0
        var selected: String? = null
        var recipe: ResourceLocation? = null
        // A null recipe denotes the paid batch. Keep its identity as well: replacing that
        // batch must never silently retarget a stock check or an already-open port list.
        private var operatingMode: Int? = null
        private var subject: Pair<Int, ResourceLocation>? = null
        var expired = false
            private set
        var first = 0
        var line = 0
        var expanded = false
        var reveal = false
        private var parkedFirst: Int? = null
        private var previousVisible = 0

        val backTab get() = origin ?: if (recipe == null) 0 else 3

        // An external context takes precedence only when the flow has no local origin.
        // Keep valid material/port links; suppress just the fallback to the same catalog.
        fun catalogIsBack(external: Boolean) =
            filter in 1..2 && backTab == 3 && (origin != null || !external)

        // Only actual setting rows own the isolated switch. The overview's “mode” is
        // a navigation link; a tab, filter or row with a different purpose never inherits it.
        fun setting(page: MillenniumOpsPage) = filter == 0 && when (page) {
            CONTROL -> selected == null || selected == "enable" || selected == "mode"
            JOB -> selected == "mode"
            else -> false
        }

        fun switchSite(page: MillenniumOpsPage, layout: MillenniumLayout, reviewing: Boolean) = when {
            !setting(page) -> null
            reviewing -> layout.action
            else -> layout.sky
        }

        fun bookmark() = Cursor(filter).also {
            it.origin = origin
            it.originFocus = originFocus
            it.index = index
            it.lost = lost
            it.cargo = cargo
            it.locate = locate
            it.direction = direction
            it.selected = selected
            it.follow(this)
            it.first = first
            it.line = line
            it.expanded = expanded
            it.reveal = reveal
            it.parkedFirst = parkedFirst
            it.previousVisible = previousVisible
        }

        fun bindRecipe(s: Snapshot, id: ResourceLocation?) {
            recipe = id
            operatingMode = s.mode()
            val job = if (id == null) s.job() else s.recipes().singleOrNull { it.id() == id }
            subject = job?.let { it.mode() to it.id() }
            expired = id != null && job == null
        }

        fun clearBinding() {
            recipe = null
            subject = null
            operatingMode = null
            expired = false
        }

        fun follow(from: Cursor) {
            recipe = from.recipe
            operatingMode = from.operatingMode
            subject = from.subject
            expired = from.expired
        }

        // Resolve only against the current sample. Suspended subscriptions or an incomplete
        // list are not proof of removal. A confirmed mode/identity change requires a new choice.
        private fun reviewStatus(s: Snapshot): String? {
            if (expired) return "review_changed"
            val expected = subject ?: return null
            if (s.unloaded() && locate != null) return "unloaded"
            if (!s.formed() && locate != null) return "candidates_unknown"
            if (s.mode() !in 0..1 && operatingMode != s.mode()) return "mode_unknown"
            if (s.mode() == operatingMode) {
                if (!s.detailed()) return "mode_recipes_sync"
                val current = if (recipe == null) s.job() else s.recipes().singleOrNull { it.id() == recipe }
                if (current == null && (!s.complete() || s.unloaded() || !s.formed())) return "partial"
                if (current != null && current.mode() == expected.first && current.id() == expected.second) {
                    val material = locate ?: return null
                    val terms = if (direction == 2) current.outputs() else current.inputs()
                    if (terms.any { it.kind() == material.first && it.id() == material.second }) return null
                    if (!s.complete()) return "partial"
                }
            }
            return "review_changed"
        }

        fun reviewProblem(s: Snapshot) = reviewStatus(s).also {
            if (it == "review_changed") {
                expired = true
                selected = null
                expanded = false
                lost = true
            }
        }

        // A recipe can disappear between drawing the row and GT opening its inventory.
        // Recheck the live recipe and directed material without mutating the displayed cursor.
        fun validPortContext(s: Snapshot): Boolean =
            !lost && !expired && s.detailed() && s.formed() && !s.unloaded() && s.canControl() &&
                s.phase() != "pending" && (locate == null || filter == 0 && direction in 1..2 &&
                    selected != null && subject != null && cargo == locate && reviewStatus(s) == null)

        // Pin the first visible target on entry only. Later snapshots may sort the same
        // candidates differently, but may not decide that a different hatch is selected.
        fun reconcile(page: MillenniumOpsPage, rows: List<Row>, s: Snapshot) {
            if (!lost && selected == null && s.detailed() && !expired) {
                if (page == JOB && filter == 3 && s.millenniumCatalogReachable()) {
                    val id = s.millenniumCatalogDefault()?.id()
                    val at = rows.indexOfFirst { it.recipe == id }
                    if (at >= 0) {
                        remember(rows[at].key, at, null)
                        bindRecipe(s, id)
                        reveal = true
                    }
                } else if (rows.isNotEmpty() && (page == JOB && filter in 1..2 || page == IO && locate != null)) {
                    remember(rows.first().key, 0, rows.first().cargo)
                    if (page == JOB && subject == null) bindRecipe(s, recipe)
                    reveal = true
                }
            }
            if (s.detailed() || page != JOB && page != IO) {
                val available = subject == null || !s.unloaded() && s.formed()
                restore(rows, page == JOB, s.complete() && available)
            }
        }

        fun intentPrefix(page: MillenniumOpsPage) = page.key + ":" + filter + ":" + direction + ":" + recipe + ":"

        // Show only what was requested. Never retain a sample, guessed current value or executable callback.
        fun waitingSlot(page: MillenniumOpsPage, feedback: String?, power: Boolean?, modeIndex: Int?): MillenniumDockAction? {
            if (feedback != "pending" && feedback != "timeout") return null
            val row = millenniumFeedbackRow(power, modeIndex) ?: return null
            val focus = selected ?: if (page == CONTROL) "enable" else null
            if (!millenniumFeedbackVisible(page, filter, focus, row)) return null
            val label = when {
                power != null -> switchLabel(power)
                modeIndex != null && modeIndex in 0..1 -> modeLabel(modeIndex)
                else -> return null
            }
            val goal = power?.let(::enabled) ?: mode(requireNotNull(modeIndex))
            return MillenniumDockAction(intentPrefix(page) + row + ":" + (power ?: modeIndex), label,
                null, pair(ui(feedback), pair(ui("target"), goal)))
        }

        fun explicitIndex(rows: List<Row>) = if (selected == null) -1 else rows.indexOfFirst {
            it.key == selected && (cargo == null || it.cargo == cargo)
        }

        fun visibleIndex(page: MillenniumOpsPage, rows: List<Row>): Int = when {
            lost -> -1
            selected != null -> explicitIndex(rows)
            rows.isEmpty() || page == JOB && filter == 3 -> -1
            page == IO -> first.coerceIn(rows.indices)
            else -> 0
        }

        fun ensureVisible(at: Int, columns: Int, visible: Int) {
            if (at < first) first = at / columns * columns
            if (at >= first + visible) first = (at / columns + 1) * columns - visible
        }

        // A summary may have no rows while the detailed subscription catches up. Clamp its hit area,
        // not the saved viewport. A deliberate wheel scroll away from the selection must still stick.
        fun fitWindow(at: Int, columns: Int, visible: Int, last: Int) {
            if (selected != null && at < 0) {
                if (parkedFirst == null) parkedFirst = first
                first = (first / columns).coerceIn(0, last) * columns
                return
            }
            parkedFirst?.let { first = it; parkedFirst = null }
            val keep = at >= 0 && (reveal || at in first until first + previousVisible)
            first = (first / columns).coerceIn(0, last) * columns
            if (keep) ensureVisible(at, columns, visible)
            reveal = false
            previousVisible = visible
        }

        // Locate is a transient recipe constraint, not a filter the player chose in Ports.
        fun leaveMaterialScope(): Boolean {
            if (locate == null) return false
            filter = 0
            direction = 0
            reset()
            return true
        }

        fun reset(key: String? = null, expand: Boolean = false) {
            selected = key
            cargo = null
            locate = null
            clearBinding()
            expanded = expand
            reveal = key != null
            first = 0
            parkedFirst = null
            previousVisible = 0
            line = 0
            index = 0
            lost = false
        }

        fun remember(key: String, ordinal: Int, material: Pair<String, ResourceLocation>?) {
            selected = key
            cargo = material
            index = ordinal
            parkedFirst = null
            line = 0
            lost = false
        }

        // Reordering must keep the same material, not merely the same row number. If it disappeared,
        // focus a neighbour, but require explicit selection before arming the newly focused action.
        fun restore(rows: List<Row>, byMaterial: Boolean, complete: Boolean = true) {
            if (selected == null) return
            var found = rows.indexOfFirst { it.key == selected && (cargo == null || it.cargo == cargo) }
            if (found < 0 && cargo != null && byMaterial) found = rows.indexOfFirst { it.cargo == cargo }
            if (found >= 0) {
                if (index != found) reveal = true
                index = found
                selected = rows[found].key
                cargo = rows[found].cargo
            } else if (complete) {
                // A neighbour is a keyboard landmark only. Never select its recipe or
                // warehouse, even if it occupies the exact same screen coordinates.
                index = index.coerceIn(0, rows.lastIndex.coerceAtLeast(0))
                cargo = locate ?: rows.getOrNull(index)?.cargo
                selected = null
                parkedFirst = null
                line = 0
                expanded = false
                lost = true
                reveal = true
            }
        }
    }

    internal class Row(
        val key: String, val name: Component, val value: Component,
        val extra: List<Component> = emptyList(), val action: Action? = null,
        val warn: Boolean = false, val fill: Float? = null, val cells: List<Component> = emptyList(),
        val icon: ItemStack? = null, val numbers: List<Component> = emptyList(),
        val recipe: ResourceLocation? = null, val cargo: Pair<String, ResourceLocation>? = null,
        val denied: Component? = null, val disabledLabel: Component? = null,
        val group: Component? = null
    )
    private class Target(val box: WorkbenchArea, val key: String, val click: () -> Unit)

    private val cursors = Array(MillenniumOpsPage.entries.size) { Cursor() }
    private val jobCursors = Array(4) { if (it == 0) cursors[JOB.ordinal] else Cursor(it) }

    fun bookmark(domain: MillenniumOpsPage) = cursors[domain.ordinal].filter to
        if (domain == JOB) jobCursors.map(Cursor::bookmark) else listOf(cursors[domain.ordinal].bookmark())

    fun restore(domain: MillenniumOpsPage, saved: Pair<Int, List<Cursor>>) {
        if (domain == JOB) {
            for (i in jobCursors.indices) jobCursors[i] = saved.second[i]
            cursors[domain.ordinal] = jobCursors[saved.first]
        } else cursors[domain.ordinal] = saved.second.single()
        invalidateRows()
    }

    fun leavePage() {
        if (confirmingChange) cancelReview() else cancel(keepView = true)
    }

    fun beginPorts() {
        if (cursors[IO.ordinal].leaveMaterialScope()) invalidateRows()
    }

    fun validPortContext(s: Snapshot) = page == IO && !dirty && cursor.validPortContext(s)

    fun beginDiagnosis() {
        cursors[DIAGNOSTICS.ordinal].apply { filter = 0; reset() }
        invalidateRows()
    }

    // Wide tables put the source next to the reading. The inspection text keeps it on narrow screens.
    private fun fact(key: String, name: Component, value: Component, source: Component, action: Action?,
                     details: List<Component> = emptyList(), warn: Boolean = false,
                     denied: Component? = null, disabledLabel: Component? = null, group: Component? = null) =
        Row(key, name, value, details + pair(ui("origin"), source), action, warn,
            cells = listOf(value, source), denied = denied, disabledLabel = disabledLabel, group = group)

    private var page = OVERVIEW
    private val cursor get() = cursors[page.ordinal]
    private var rows = emptyList<Row>()
    private var filters = emptyList<String>()
    private val targets = mutableListOf<Target>()
    private var held: String? = null
    private var heldX = 0.0
    private var heldY = 0.0
    private var lostPress = false
    private var taskIdentity = ""
    val captured get() = held != null
    private var list: WorkbenchArea? = null
    private var inspector: WorkbenchArea? = null
    private var columns = 1
    private var visible = 1
    private var detailLimit = 0
    private var primary: Action? = null
    var mainAction: MillenniumDockAction? = null
        private set
    var secondaryAction: MillenniumDockAction? = null
        private set
    val subTitle: Component? get() = filters.getOrNull(cursor.filter)?.let { ui(it) }
    val returnsToBatch get() = page == JOB && cursor.filter in 1..2 && cursor.origin != null
    var observationPart: Int = 0
    private val summaryMotion = MillenniumMotion.Panel(200L, 180L).apply { frame(true, true, 0L) }
    var overviewVisible = true
        private set
    var returnPage: MillenniumOpsPage? = null
    // Both revoking permission and switching a recipe mode (clears GT's lock target)
    // start at the isolated trailing slot. Confirmation leaves that slot inert, even between clicks.
    fun switchSite(layout: MillenniumLayout) = cursor.switchSite(page, layout, confirmingChange)
    val mainTask get() = if (cursor.setting(page) && !confirmingChange) secondaryAction else mainAction

    fun foldOverview() {
        overviewVisible = !overviewVisible
        releaseTargets()
    }
    private var sheetBounds: WorkbenchArea? = null
    val readingBottom get() = maxOf(sheetBounds?.bottom ?: 0, inspector?.bottom ?: 0)
    private var evidence: MillenniumDiagnostics? = null
    private val overviewBounds = mutableListOf<WorkbenchArea>()
    private var auxiliary: String? = null
    private var modeConfirmation: Int? = null
    private var stopReviewMode: Int? = null
    val confirmingMode get() = modeConfirmation != null
    val confirmingStop get() = stopReviewMode != null
    val confirmingChange get() = confirmingMode || confirmingStop
    private var sharedUnit: String? = null
    private var footnote: Component? = null
    private var switchRow: Row? = null
    private var comparingOtherMode = false
    private var reviewIssue: String? = null
    private var banner: Component = Component.empty()
    private var dense = ShanhaiUiClientConfig.millenniumDense()
    private var preferredDetails = ShanhaiUiClientConfig.millenniumDetails()
    private var snapshot: Snapshot? = null
    private var dirty = true
    private var flags = 0
    private var skyIndex = -1
    private var drawerOpen = false
    private val slide = MillenniumMotion.Panel()
    private val tabMotion = MillenniumMotion()
    private val touch = MillenniumMotion.Touch()
    private val selection = MillenniumMotion()
    private var tabStrip: WorkbenchArea? = null
    private var compactOverlay = false
    val layerStable get() = !slide.moving
    private var detailReturn: String? = null
    private var jobDock: MillenniumDock? = null
    private var measured = Long.MIN_VALUE
    private var headersHaveUnits = false
    private var cellWidthNeeded = 0
    private var valueWidthNeeded = 0

    private fun navigate(page: MillenniumOpsPage, part: Int = -1, contextual: Boolean = false) =
        route(page, part, contextual)

    // Compare live destinations, not localized captions. A contextual catalog link into Job / 3
    // is intentionally distinct from a plain return to Job / 0, even in the same language.
    private val routes = MillenniumOpsPage.entries.associateWith { target -> section(target) to { navigate(target) } }
    private fun go(page: MillenniumOpsPage): Action = routes.getValue(page)
    private val skySwitch: Action = ui("cycle_sky") to { command("sky", 0) }
    private fun Action.fixedInDock() = second === skySwitch.second
    private fun part(index: Int): Action = ui("locate") to { navigate(OBSERVATION, index, contextual = true) }

    private fun clearReview() {
        modeConfirmation = null
        stopReviewMode = null
    }

    private fun cancelReview() {
        clearReview()
        cursor.expanded = false
        invalidateRows()
    }

    private fun reviewSetting(key: String, target: Int) {
        // A route retires the old sheet and its callbacks. Arm only after leaving the overview.
        if (page == OVERVIEW) openAt(CONTROL, 0, key)
        else {
            cursor.remember(key, rows.indexOfFirst { it.key == key }.coerceAtLeast(0), null)
            cursor.expanded = true
            cursor.reveal = true
            invalidateRows()
        }
        modeConfirmation = target.takeIf { key == "mode" }
        stopReviewMode = target.takeIf { key == "enable" }
    }

    // No input from a retired sheet can act between a route change and the next frame.
    private fun invalidateRows() {
        dirty = true
        cancel(keepView = true)
    }

    private fun group(index: Int, selected: String? = null, expand: Boolean = false) {
        clearReview()
        cursor.filter = index
        cursor.reset(selected, expand)
        invalidateRows()
    }

    private fun jobTab(index: Int, recipe: ResourceLocation? = cursor.recipe) {
        clearReview()
        val c = jobCursors[index]
        if (page == JOB && cursor.origin == index) jobDock?.restore(cursor.originFocus)
        if (index in 1..2) {
            val sample = snapshot ?: return
            // An empty catalogue selection must not open the machine's unrelated active batch.
            if (page == JOB && cursor.filter == 3 && (cursor.lost || recipe == null)) return
            val sibling = page == JOB && cursor.filter in 1..2
            if (sibling && cursor.reviewProblem(sample) != null) return
            if (recipe != c.recipe || c.reviewProblem(sample) != null || c.lost) c.reset()
            if (sibling) c.follow(cursor) else c.bindRecipe(sample, recipe)
            c.originFocus = when {
                page != JOB -> null
                sibling -> cursor.originFocus
                else -> jobDock?.bookmark(-1)?.second
            }
        }
        c.origin = if (index !in 1..2 || page != JOB) null else when (cursor.filter) {
            0, 3 -> cursor.filter
            else -> cursor.origin
        }
        cursors[JOB.ordinal] = c
        invalidateRows()
    }

    private fun viewBatch(): Action = ui("view_batch") to {
        jobTab(0)
        navigate(JOB, contextual = true)
    }

    private fun activeModeCatalog(): Action = ui("mode_recipes") to {
        for (i in 1..3) jobCursors[i].reset()
        jobTab(3)
        navigate(JOB, contextual = true)
    }

    private fun switchTab(index: Int) {
        when {
            page == JOB -> jobTab(index)
            page == CONTROL && filters.getOrNull(index) == "research" -> command("research", 0)
            page == STRUCTURE && index == 1 -> group(1, when (observationPart) {
                Geometry.LAYERS.size -> "cage"
                Geometry.LAYERS.size + 1 -> "core"
                else -> "part:" + observationPart
            })
            else -> group(index)
        }
    }

    fun stepTab(delta: Int): Boolean {
        if (captured || list == null || filters.size < 2 || delta == 0) return false
        switchTab((cursor.filter + delta).mod(filters.size))
        return true
    }

    private fun openAt(domain: MillenniumOpsPage, filter: Int, selected: String? = null) {
        val target = cursors[domain.ordinal]
        target.filter = filter
        target.reset(selected, selected != null)
        if (domain == IO) target.direction = 0
        invalidateRows()
        navigate(domain, contextual = true)
    }

    private fun inspectPort(p: Port): Action = ui("port_info") to {
        openAt(IO, 0, portKey(p))
    }

    private fun portKey(p: Port) = p.millenniumPortKey()
    private fun slotKey(p: Port, slot: Slot) =
        portKey(p) + ":" + slot.kind() + ":" + slot.output() + ":" + slot.index()

    private fun phase(s: Snapshot) = read(s.millenniumOperation())
    private fun problem(s: Snapshot): Component? = when (val issue = s.millenniumAttention()) {
        null -> s.millenniumReportedFailure()
        "failed_at" -> s.failedPos()?.let { ui(issue, position(it)) }
        "waiting" -> s.millenniumReportedFailure() ?: read(issue)
        "unformed" -> read(issue)
        else -> ui(issue)
    }

    // Equivalent GT tier of the aggregate power cap, never the voltage of an individual hatch.
    private fun voltageTier(voltage: Long): Component {
        if (voltage < 0) return ui("unknown")
        val tier = GTUtil.getFloorTierByVoltage(voltage).toInt()
        return GTValues.VNF.getOrNull(tier)?.let(::literal) ?: ui("unknown")
    }

    private fun jobLabel(job: Job): Component {
        val main = job.outputs().firstOrNull() ?: job.inputs().firstOrNull() ?: return literal(job.id())
        return material(main.id(), main.kind())
    }

    private fun jobInfo(job: Job): List<Component> = buildList {
        if (job.progress() >= 0 && job.duration() > 0) {
            add(pair(ui("paid_progress"), progress(job)))
            if (job.progress() >= job.duration()) add(ui("finish_note"))
        }
        add(pair(ui(if (job.progress() < 0) "recipe_mode" else "batch_mode"), mode(job.mode())))
        add(pair(ui("duration"), quantity(job.duration().toLong(), "ticks")))
        if (job.eut() > 0) add(pair(ui("rated_output"), quantity(job.eut(), "eut")))
        for (entry in job.inputs()) add(ui("ingredient", material(entry.id(), entry.kind()), quantity(entry.amount(), entry.kind())))
        for (entry in job.outputs()) add(ui("product", material(entry.id(), entry.kind()), quantity(entry.amount(), entry.kind())))
        add(pair(ui("recipe_id"), literal(job.id())))
    }

    private fun portInfo(p: Port, showPosition: Boolean = true): List<Component> = buildList {
        if (showPosition) add(position(p.pos()))
        add(pair(ui("facing"), ui(p.facing().serializedName)))
        if (p.tier() >= 0) add(pair(ui("tier"), literal(p.tier())))
        p.roles().forEach { add(ui(it)) }
        if ("energy_out" in p.roles()) {
            add(pair(ui("voltage"), quantity(p.voltage(), "volts")))
            add(pair(ui("amps"), quantity(p.amperage(), "amps_unit")))
            add(pair(ui("buffer"), quantity(p.stored(), "eu")))
            add(pair(ui("capacity"), quantity(p.capacity(), "eu")))
        }
        add(literal(p.id()))
    }

    internal fun nextStep(s: Snapshot): Pair<Component, () -> Unit> = when (val step = s.millenniumNextStep()) {
        "check_frame" -> ui(step) to {
            openAt(STRUCTURE, 3, when {
                s.unloaded() -> "unloaded"
                s.failedPos() != null -> "gap"
                else -> "formed"
            })
        }
        "review_control" -> ui(step) to { openAt(CONTROL, 0, "enable") }
        "view_batch" -> viewBatch()
        "mode_recipes" -> activeModeCatalog()
        else -> ui(step) to go(DIAGNOSTICS).second
    }

    private fun buildRows(s: Snapshot, data: MillenniumDiagnostics, switch: Boolean, modes: Boolean,
                          directions: Boolean, pending: Boolean): List<Row> = buildList {
        val c = cursor
        val job = s.job()
        taskIdentity = s.millenniumTaskIdentity()
        val ports = data.ports
        val portsKnown = s.complete() && s.formed() && s.detailed() && !s.unloaded() &&
            s.ports().all { original -> ports.any { it === original } }
        val warning = problem(s)
        val switchStage = s.millenniumSwitchStage(stopReviewMode, switch && !pending)
        if (switchStage != "confirm") stopReviewMode = null
        val toggle: Action? = when (switchStage) {
            "unavailable" -> null
            "enable" -> switchLabel(true) to { command("enable", 1) }
            "confirm" -> ui("confirm_stop") to {
                if (stopReviewMode == s.mode()) {
                    cancelReview()
                    command("enable", 0)
                }
            }
            else -> switchLabel(false) to { reviewSetting("enable", s.mode()) }
        }
        val nextMode = 1 - s.mode()
        val modeStage = millenniumModeStage(modeConfirmation, s.mode(), modes && s.canControl() && !pending)
        if (modeStage != "confirm") modeConfirmation = null
        val changeMode: Action? = when (modeStage) {
            "unavailable" -> null
            "confirm" -> ui("confirm_mode") to {
                if (modeConfirmation == nextMode) {
                    clearReview()
                    invalidateRows()
                    command("mode", nextMode)
                }
            }
            else -> modeLabel(nextMode) to { reviewSetting("mode", nextMode) }
        }
        val pos = position(machine.pos)
        val face = ui(machine.frontFacing.serializedName)
        val location = listOf(pos, pair(ui("facing"), face))
        val formed = read(if (s.formed()) "formed" else "unformed")
        val current = phase(s)
        val avail = available(s, s.available(), "cwu")
        val capacity = available(s, s.capacity(), "cwu")
        val limit = available(s, s.maxVoltage(), "eut")
        val tier = if (s.formed()) voltageTier(s.maxVoltage()) else ui("na")
        val supply = s.millenniumSupply()
        val inputs = data.inputs
        val outputs = data.outputs
        val ioCount = s.millenniumInstalled(ui("port_counts", inputs, outputs))
        fun portCount(count: Int) = s.millenniumInstalled(literal(count))
        val card = job?.let { jobInfo(it) }.orEmpty()
        val ratio = job?.let { millenniumRatio(it.progress().toLong(), it.duration().toLong()) }
        val batch = job?.let(::jobLabel) ?: s.millenniumBatchMode()
        // Integer truncation avoids reporting 100% before the last tick. Status remains server-owned.
        val amount = when {
            job == null -> current
            job.progress() < 0 || job.duration() <= 0 -> ui("unknown")
            else -> pair(current, ui("percent", minOf(job.progress(), job.duration()) * 100L / job.duration()))
        }
        val missing = s.failedPos()
        val origin = machine.pos.y
        val level = machine.level
        val low = level?.minBuildHeight?.plus(Geometry.SWEEP_RADIUS)
        val high = level?.maxBuildHeight?.minus(1 + Geometry.SWEEP_RADIUS)
        val range = when {
            low == null || high == null -> ui("unknown")
            low > high -> Component.translatable(PREFIX + "diagnostics.shallow")
            else -> Component.translatable(PREFIX + "diagnostics.range", origin, low, high)
        }
        val next = if (job != null && job.mode() != s.mode())
            listOf(Component.translatable("gt_shanhai.multiblock.millennium_stars.next_mode")) else emptyList()
        fun blocked(action: Action?): Component? = when {
            action != null -> null
            pending -> ui("pending")
            !s.canControl() -> ui("readonly")
            else -> ui("unavailable")
        }
        val modeDetail = listOfNotNull(
            modeConfirmation?.let { pair(ui("mode_preview"), mode(it)) },
            ui("mode_note"), ui("mode_lock_note")
        ) + if (confirmingMode) emptyList() else next
        val modeRow = fact("mode", ui("mode"), mode(s.mode()), ui("selection"), changeMode, modeDetail,
            denied = blocked(changeMode), disabledLabel = if (s.mode() in 0..1)
                modeLabel(1 - s.mode()) else ui("mode"))
        val onOff = fact("enable", ui("permission"), enabled(s.enabled()), read("switch"), toggle,
            listOfNotNull(if (confirmingStop) ui("stop_preview") else null,
                pair(read("operation"), current), ui(if (s.enabled()) "stop_note" else "allow_note"), ui("switch_note")),
            denied = blocked(toggle), disabledLabel = switchLabel(!s.enabled()))
        // There is no synchronized recipe-lock/tier or instantaneous power field in Snapshot.
        val maximum = Row("limit", ui("power_limit"), limit,
            listOf(pair(ui("machine_tier"), tier), ui("limit_note")), go(DIAGNOSTICS))
        val sockets = Component.translatable("gt_shanhai.multiblock.millennium_stars.ports")
        filters = emptyList()
        primary = null
        footnote = null
        switchRow = null
        comparingOtherMode = false
        reviewIssue = if (page == JOB && c.filter != 0 || page == IO && c.locate != null)
            c.reviewProblem(s) else null
        sharedUnit = null
        banner = section(page)
        when (page) {
            OVERVIEW -> {
                primary = nextStep(s)
                val step = s.millenniumNextStep()
                val evidenceAction = ui("evidence_action") to go(DIAGNOSTICS).second
                switchRow = when (step) {
                    "mode_recipes" -> Row("evidence", ui("evidence_action"), current, action = evidenceAction)
                    "review_control" -> null
                    else -> Row("controls", section(CONTROL), enabled(s.enabled()), action = go(CONTROL))
                }
                val issue = warning?.takeUnless { s.millenniumAttention() == "waiting" }
                val reason = when {
                    s.millenniumMissedRecipe() -> s.millenniumLookupGuide()
                    issue != null -> issue
                    s.phase() == "waiting" -> s.millenniumCurrentEvidence() ?: if (job == null) read("no_reason") else current
                    s.millenniumEmptyIdle() -> ui("cause_unknown")
                    step == "view_batch" -> progress(requireNotNull(job))
                    else -> current
                }
                val label = when {
                    step == "view_batch" -> ui("paid_progress")
                    issue != null -> ui("reason")
                    s.millenniumMissedRecipe() -> ui("advice")
                    else -> read("operation")
                }
                add(Row("attention", label, reason, action = primary, warn = warning != null))
                if (s.millenniumMissedRecipe())
                    add(Row("scope", ui("lookup"), ui("shortage_unknown"), action = evidenceAction))
                else add(Row("mode", ui("mode"), mode(s.mode()), action = go(CONTROL)))
                add(Row("job", ui("batch"), batch, card + next, if (job == null) primary else viewBatch(), fill = ratio))
                add(Row("power", ui("power_limit"), limit, action = go(RESOURCES)))
                add(Row("budget", ui("budget_scope"), supply, action = go(RESOURCES)))
                add(Row("shared", read("shared"), quantity(s.ratedCwu().toLong(), "cwu"),
                    listOf(ui("compute_note")), go(RESOURCES)))
                add(Row("io", ui("interfaces"), ioCount, listOf(ui("io_scope")), go(IO)))
                add(Row("front", ui("front"), ui("front_face", face), action = ui("front_open") to {
                    openAt(STRUCTURE, if (s.formed()) 2 else 4)
                }))
            }
            JOB -> {
                filters = listOf("batch", "inputs", "outputs", "catalog")
                primary = when (c.filter) {
                    1, 2 -> ui("catalog") to { jobTab(3) }
                    3 -> null
                    else -> go(DIAGNOSTICS)
                }

                val target = if (reviewIssue == null) s.millenniumTarget(c.filter, c.recipe) else null
                val previewOnly = target != null && s.millenniumPreviewOnly(c.recipe, target)
                comparingOtherMode = c.filter in 1..2 && previewOnly
                banner = when {
                    c.filter == 3 -> pair(ui("mode"), mode(s.mode()))
                    c.filter in 1..2 && c.recipe != null && !s.detailed() -> read("pending")
                    c.filter in 1..2 && c.recipe != null && target == null -> ui(if (s.complete()) "removed" else "partial")
                    c.filter in 1..2 && target != null && c.recipe == null ->
                        ui("batch_line", pair(ui("batch"), jobLabel(target)), mode(target.mode()))
                    c.filter in 1..2 && target != null ->
                        ui(if (previewOnly) "other_mode_preview" else "preview", jobLabel(target), mode(target.mode()))
                    job == null -> batch
                    else -> ui("batch_line", batch, amount)
                }
                if (c.filter == 3) footnote = ui(when {
                    !s.detailed() -> "mode_recipes_sync"
                    s.mode() !in 0..1 -> "mode_unknown"
                    s.complete() && s.millenniumCatalogDefault() == null -> "no_mode_recipes"
                    else -> "catalog_note"
                })
                when (c.filter) {
                    0 -> {
                        val idle = s.millenniumEmptyIdle()
                        if (idle) add(s.millenniumIdleRow(go(DIAGNOSTICS).second))
                        else add(Row("job", batch, amount, card + next, go(DIAGNOSTICS), fill = ratio))
                        if (job != null && job.progress() >= 0 && job.duration() > 0)
                            add(Row("paid", ui("paid_progress"), progress(job), card, go(DIAGNOSTICS)))
                        add(modeRow)
                        if (job != null) add(Row("active_mode", ui("batch_mode"), mode(job.mode()), next + card))
                        add(maximum)
                        if (job != null) {
                            if (job.eut() > 0) add(Row("output", ui("rated_output"), quantity(job.eut(), "eut"),
                                listOf(pair(ui("power_limit"), limit), ui("limit_note")), go(RESOURCES)))
                            add(Row("input", ui("inputs"), literal(job.millenniumTerms(false)), card,
                                ui("compare") to { jobTab(1, null) }))
                            add(Row("result", ui("outputs"), literal(job.millenniumTerms(true)), card,
                                ui("view_output") to { jobTab(2, null) }))
                        }
                        if (!idle && warning != null) add(Row("reason", ui("reason"), warning, action = go(DIAGNOSTICS), warn = true))
                    }
                    1, 2 -> if (target != null) {
                        val outgoing = c.filter == 2
                        val streams = (if (outgoing) target.outputs() else target.inputs()).millenniumGrouped()
                        sharedUnit = if (!outgoing) streams.map { it.kind() }.distinct().singleOrNull() else null
                        footnote = ui(when {
                            previewOnly -> "other_mode_note"
                            outgoing -> "outputs_note"
                            else -> "stock_scope"
                        })
                        for (flow in streams) {
                            val kind = flow.kind()
                            val id = flow.id()
                            val name = material(id, kind)
                            fun checked(amount: Long) = if (amount < 0L) ui("unverified") else quantity(amount, kind)
                            val need = checked(flow.amount())
                            val available = if (outgoing || previewOnly || !s.detailed()) -1L else data.stock(flow)
                            val stock = checked(available)
                            val gap = millenniumNextDeficit(flow.amount(), available)
                            val deficit = checked(gap ?: -1L)
                            val role = kind + if (outgoing) "_out" else "_in"
                            val source = ui(role)
                            val matches = if (previewOnly) emptyList() else data.matches(kind, outgoing, id)
                            val info = buildList<Component> {
                                if (previewOnly) add(ui("other_mode_note"))
                                else if (matches.isNotEmpty()) add(ui("candidate_count", matches.size))
                                else add(ui(if (portsKnown) "no_candidate" else "candidates_unknown"))
                                for ((p, count) in matches) {
                                    if (count != null) add(ui("stock_at", position(p.pos()), quantity(count, kind)))
                                    else add(pair(position(p.pos()), ui("unverified")))
                                }
                                if (matches.any { it.second == null }) add(ui("source_note"))
                                add(pair(ui(if (outgoing) "planned" else "need"), need))
                                if (!previewOnly && !outgoing) {
                                    add(pair(ui("stock"), stock))
                                    add(pair(ui("supply_gap"), deficit))
                                    add(if (s.canControl()) ui("stock_note") else ui("readonly"))
                                } else if (outgoing) add(ui("outputs_note"))
                                add(pair(ui("material_id"), literal(id)))
                                add(pair(ui("recipe_id"), literal(target.id())))
                            }
                            val locate: Action? = if (previewOnly) null else ui("port_info") to {
                                val io = cursors[IO.ordinal]
                                io.reset(matches.firstOrNull()?.let { portKey(it.first) })
                                io.follow(c)
                                io.filter = 0
                                io.direction = if (outgoing) 2 else 1
                                io.locate = kind to id
                                io.cargo = io.locate
                                invalidateRows()
                                navigate(IO, contextual = true)
                            }
                            val cells = when {
                                previewOnly -> listOf(need)
                                outgoing -> listOf(need, source)
                                else -> listOf(need, stock, deficit)
                            }
                            val numbers = if (sharedUnit == null) emptyList()
                                else (if (previewOnly) listOf(flow.amount()) else listOf(flow.amount(), available, gap ?: -1L))
                                    .map { if (it < 0) ui("unverified") else literal(grouped(it)) }
                            add(Row(flowKey(target, c.filter, flow), name, source, info, locate,
                                cells = cells, numbers = numbers, cargo = kind to id))
                        }
                        if (outgoing && target.eut() > 0) {
                            val energy = quantity(target.eut(), "eut")
                            add(Row("eu", ui("rated_output"), energy, listOf(literal(target.id())),
                                if (previewOnly) null else go(RESOURCES),
                                cells = if (previewOnly) listOf(energy) else listOf(energy, ui("energy_out"))))
                        }
                    }
                    else -> for (recipe in s.recipes().sortedBy { !s.millenniumMatchesMode(it) }.distinctBy { it.id() }) {
                        val id = recipe.id()
                        if (s.recipes().count { it.id() == id } != 1) {
                            add(Row("ambiguous:" + id, literal(id), ui("ambiguous_recipe"),
                                denied = ui("ambiguous_recipe"), disabledLabel = ui("compare")))
                            continue
                        }
                        val other = s.millenniumPreviewOnly(id, recipe)
                        val recipeMode = mode(recipe.mode())
                        val notes = listOf(ui(if (other) "other_mode_note" else "candidate_note")) + jobInfo(recipe)
                        add(Row("catalog:" + id, jobLabel(recipe), if (other) pair(recipeMode, ui("preview_only")) else recipeMode, notes,
                            ui(if (other) "preview_inputs" else "compare") to { jobTab(1, id) }, recipe = id,
                            group = ui(if (other) "view_preview_group" else "view_current_group", recipeMode)))
                    }
                }
            }
            RESOURCES -> {
                filters = listOf("compute", "power", "sources")
                primary = nextStep(s)
                val transmitters = ports.filter { "transmitter" in it.roles() }
                val generators = ports.filter { "energy_out" in it.roles() }
                val budget = Component.translatable(PREFIX + "diagnostics.shared", s.ratedCwu())
                banner = when (c.filter) {
                    0 -> s.millenniumBudgetHeading()
                    1 -> ui("power_note")
                    else -> ui("sources_note")
                }
                if (c.filter == 0) {
                    val occupied = s.millenniumAllocated()
                    val poolNote = when {
                        occupied != null -> ui("occupied_note")
                        s.formed() && s.capacity() == 0L && s.available() == 0L -> ui("zero_capacity")
                        else -> s.millenniumBudgetHeading()
                    }
                    val rated = quantity(s.ratedCwu().toLong(), "cwu")
                    val pool = listOf(poolNote, ui("compute_note"), pair(ui("power_limit"), limit), ui("limit_note"))
                    val source = ui(if (s.formed() && s.available() >= 0 && s.available() <= s.capacity())
                        "synchronized" else "unverified")
                    add(Row("supply", ui("available"), avail, pool, go(DIAGNOSTICS),
                        fill = occupied?.let { millenniumRatio(s.available(), s.capacity()) },
                        cells = listOf(avail, source)))
                    add(Row("capacity", ui("pool_capacity"), capacity, pool, go(DIAGNOSTICS),
                        cells = listOf(capacity, source)))
                    add(Row("rated", read("shared"), rated, listOf(budget, ui("compute_note")),
                        if (job == null) activeModeCatalog() else viewBatch(),
                        cells = listOf(rated, ui("on_progress"))))
                    add(Row("limit", maximum.name, limit, maximum.extra, maximum.action, cells = listOf(limit, ui("ceiling"))))
                    val used = if (s.capacity() == 0L && s.available() == 0L) ui("na")
                        else available(s, occupied ?: -1L, "cwu")
                    add(Row("occupied", ui("occupied"), used, pool,
                        fill = occupied?.let { millenniumRatio(it, s.capacity()) },
                        cells = listOf(used, if (occupied == null) used else ui("difference"))))
                    add(Row("transmitters", ui("transmitter"), portCount(transmitters.size), transmitters.map { position(it.pos()) },
                        ui("sources") to { group(2) }, cells = listOf(portCount(transmitters.size), ui("ports"))))
                } else if (c.filter == 1) {
                    add(Row("power", ui("rated_output"), s.millenniumRatedOutput(),
                        listOf(ui("power_note")) + card, if (job == null) activeModeCatalog() else viewBatch()))
                    add(maximum)
                    add(Row("measured", ui("view_measured_power"), ui("view_not_sampled"),
                        listOf(ui("view_power_no_measurement"))))
                    add(Row("max", ui("max_voltage"), s.millenniumPeakVoltage(generators),
                        listOf(ui("voltage_note")), go(DIAGNOSTICS)))
                    add(Row("tier", ui("machine_tier"), tier,
                        listOf(pair(ui("power_limit"), limit), ui("limit_note")), go(DIAGNOSTICS)))
                    add(Row("dynamos", ui("energy_out"), portCount(generators.size), generators.map { position(it.pos()) }, go(IO)))
                    for (p in generators) add(Row("energy:" + p.pos().asLong(), position(p.pos()),
                        quantity(p.stored(), "eu"), portInfo(p), inspectPort(p), fill = millenniumRatio(p.stored(), p.capacity())))
                } else for (p in (transmitters + generators).distinctBy { it.pos() }) {
                    add(Row("source:" + p.pos().asLong(), ui(if ("transmitter" in p.roles()) "transmitter" else "energy_out"),
                        position(p.pos()), portInfo(p), inspectPort(p)))
                }
            }
            IO -> {
                filters = listOf("ports", "items", "tanks", "blocked")
                banner = pair(ui("interfaces"), ioCount)
                footnote = ui(if (c.filter == 0) "io_scope" else "stock_not_flow")
                primary = if (c.locate == null) nextStep(s) else null
                fun openPort(p: Port): Action? {
                    if (!s.detailed() || !s.formed() || s.unloaded() || s.phase() == "pending" ||
                        !s.canControl() || !p.accessible() ||
                        pending || s.ports().count { it.pos() == p.pos() } != 1) return null
                    return ui("open_inventory") to {
                        auxiliary = portKey(p)
                        port(p.pos())
                    }
                }
                fun portBlocked(p: Port, action: Action?) = when {
                    s.unloaded() -> ui("unloaded")
                    !s.formed() -> read("unformed")
                    !s.detailed() || s.phase() == "pending" -> read("pending")
                    s.canControl() && !p.accessible() -> ui("view_only")
                    else -> blocked(action)
                }
                val locating = c.locate
                if (locating != null && c.filter == 0) {
                    val (kind, id) = locating
                    val outgoing = c.direction == 2
                    val name = material(id, kind)
                    val source = ui(kind + if (outgoing) "_out" else "_in")
                    val matches = if (reviewIssue == null && s.formed() && !s.unloaded() && s.detailed())
                        data.matches(kind, outgoing, id) else emptyList()
                    if (matches.isEmpty() && !portsKnown && reviewIssue == null) reviewIssue = "candidates_unknown"
                    banner = if (matches.isEmpty() && portsKnown)
                        ui("no_matching_port", name, source) else ui("preview", name, source)
                    footnote = when {
                        matches.isEmpty() -> pair(ui("material_id"), literal(id))
                        matches.any { it.second == null } -> ui("source_note")
                        else -> ui("stock_not_flow")
                    }
                    for ((p, count) in matches) {
                        val amount = if (count == null) ui("unverified") else quantity(count, kind)
                        val info = buildList {
                            add(pair(ui("material"), name))
                            add(pair(ui("port_stock"), amount))
                            add(if (count == null) ui("source_note") else ui("stock_not_flow"))
                            addAll(portInfo(p, showPosition = false))
                            add(pair(ui("material_id"), literal(id)))
                            c.recipe?.let { add(pair(ui("recipe_id"), literal(it))) }
                        }
                        val open = openPort(p)
                        add(Row(portKey(p), source, position(p.pos()), info, open,
                            cells = listOf(position(p.pos()), amount), cargo = locating,
                            denied = portBlocked(p, open), disabledLabel = ui("open_inventory")))
                    }
                } else if (c.filter == 3) {
                    val cause = s.millenniumCurrentEvidence(includeNote = true)
                        ?: if (job == null && s.phase() == "waiting") ui("no_detail") else null
                    if (cause != null) add(Row("blocked", ui("gt_note"), cause, action = go(DIAGNOSTICS),
                        warn = s.phase() == "waiting" || s.millenniumReportedFailure() != null))
                    fun gaps(recipe: Job, paid: Boolean) {
                        if (!paid && s.recipes().count { it.id() == recipe.id() } != 1) return
                        for (flow in recipe.inputs().millenniumGrouped()) {
                            val available = data.stock(flow)
                            val gap = millenniumNextDeficit(flow.amount(), available) ?: continue
                            if (gap == 0L) continue
                            val kind = flow.kind()
                            val label = ui(if (paid) "next_batch" else "candidate")
                            val detail = listOf(pair(label, jobLabel(recipe)), literal(recipe.id()),
                                pair(ui("need"), quantity(flow.amount(), kind)),
                                pair(ui("stock"), quantity(available, kind)),
                                ui(if (paid) "stock_note" else "candidate_note"))
                            val rowKey = flowKey(recipe, 1, flow)
                            add(Row("gap:" + paid + ":" + rowKey, pair(label, material(flow.id(), kind)),
                                pair(ui("deficit"), quantity(gap, kind)), detail, ui("compare") to {
                                    jobTab(1, if (paid) null else recipe.id())
                                    jobCursors[1].apply {
                                        remember(rowKey, 0, kind to flow.id())
                                        expanded = true
                                        reveal = true
                                    }
                                    navigate(JOB, contextual = true)
                                }))
                        }
                    }
                    if (job != null && s.millenniumMatchesMode(job)) gaps(job, true)
                    for (recipe in s.recipes()) if (s.millenniumMatchesMode(recipe) && recipe.id() != job?.id())
                        gaps(recipe, false)
                    // A full or locked output slot is an observation, not a server rejection.
                    for (p in ports) for (slot in data.slots(p)) {
                        if (!slot.output()) continue
                        val lock = slot.locked()
                        val full = slot.capacity() > 0 && slot.amount() >= slot.capacity()
                        if (!full && lock == null) continue
                        val id = slotKey(p, slot)
                        val info = listOfNotNull(position(p.pos()), ui("slot_index", slot.index() + 1),
                            slot.id()?.let { material(it, slot.kind()) }, pair(ui("stock"), quantity(slot.amount(), slot.kind())),
                            pair(ui("capacity"), quantity(slot.capacity(), slot.kind())),
                            lock?.let { pair(ui("locked"), material(it, "fluid")) })
                        add(Row(id, ui(if (full) "full_slot" else "locked"),
                            if (full) quantity(slot.amount(), slot.kind()) else material(requireNotNull(lock), "fluid"),
                            info, ui("port_info") to {
                                cursor.direction = 2
                                group(if (slot.kind() == "item") 1 else 2, id, true)
                            }))
                    }
                    banner = ui("compare_note")
                    footnote = null
                } else for (p in ports) {
                    if (c.direction == 1 && p.roles().none { it.endsWith("_in") }) continue
                    if (c.direction == 2 && p.roles().none { it.endsWith("_out") || it == "transmitter" }) continue
                    val key = portKey(p)
                    val name = material(p.id(), "item")
                    val open = openPort(p)
                    val slots = data.slots(p)
                    if (c.filter == 0) {
                        val info = portInfo(p) + listOfNotNull(
                            slots.takeIf { it.isNotEmpty() }?.let { ui("slots_count", it.size) }, ui("io_scope"))
                        add(Row(key, name, position(p.pos()), info, open,
                            cells = listOf(ui(p.roles().firstOrNull() ?: "other"), position(p.pos())),
                            denied = portBlocked(p, open), disabledLabel = ui("open_inventory")))
                    } else for (slot in slots) {
                        if (c.direction != 0 && slot.output() != (c.direction == 2)) continue
                        val kind = slot.kind()
                        if ((c.filter == 1) != (kind == "item")) continue
                        val role = ui(kind + if (slot.output()) "_out" else "_in")
                        val id = slot.id()
                        val value = quantity(slot.amount(), kind)
                        val title = if (id == null) slot.locked()?.let { ui("reserved", material(it, "fluid")) } ?: ui("empty")
                            else material(id, kind)
                        val info = listOf(name, position(p.pos()), role, ui("slot_index", slot.index() + 1),
                            pair(ui("capacity"), quantity(slot.capacity(), kind)), ui("stock_not_flow")) + listOfNotNull(id?.let(::literal),
                                slot.locked()?.let { pair(ui("locked"), material(it, "fluid")) })
                        val icon = if (kind == "item" && id != null)
                            BuiltInRegistries.ITEM.getOptional(id).orElse(null)?.defaultInstance else null
                        add(Row(slotKey(p, slot), title, value, info,
                            open, fill = millenniumRatio(slot.amount(), slot.capacity()),
                            cells = listOf(ui("slot_index", slot.index() + 1), value, quantity(slot.capacity(), kind)), icon = icon,
                            denied = portBlocked(p, open), disabledLabel = ui("open_inventory")))
                    }
                }
            }
            STRUCTURE -> {
                filters = listOf("assembly", "layers", "ports", "issues", "blueprint")
                banner = if (s.unloaded()) ui("unloaded") else ui("preview", formed, ui("front_face", face))
                primary = go(IO)
                if (c.filter == 0 || c.filter == 3) {
                    val diagnose = go(DIAGNOSTICS)
                    val source = ui("controller")
                    val server = ui("server")
                    val outside = low != null && high != null && origin !in low..high
                    val height = if (low == null || high == null || low > high) range else ui("height_span", low, high)
                    if (c.filter == 0) {
                        add(fact("anchor", ui("host_position"), pos, source, diagnose, listOf(ui("front_face", face), range)))
                        add(fact("facing", ui("facing"), face, source, go(CONTROL), listOf(pos, sockets)))
                    }
                    if (c.filter == 0 || outside)
                        add(fact("envelope", ui("height"), height, ui("world_limit"), diagnose, listOf(range), outside))
                    if (c.filter == 0) {
                        val faceCount = millenniumPorts.indices.count { i -> i != 4 && ports.any {
                            it.pos() == millenniumSocket(machine.pos, machine.frontFacing, i)
                        } }
                        add(fact("ports", ui("face_count"), portCount(faceCount), ui("ports"),
                            ui("port_info") to { group(2) }, listOf(ioCount, ui("count_note"), sockets)))
                        add(fact("io", section(IO), ioCount, ui("ports"), go(IO), listOf(ui("count_note"))))
                    }
                    if (!s.formed() || c.filter == 0)
                        add(fact("formed", ui("formed"), formed, server, diagnose,
                            listOf(pair(ui("permission"), enabled(s.enabled())), pair(read("operation"), current)) + location + range,
                            !s.formed()))
                    if (s.unloaded()) add(fact("unloaded", ui("chunks"), ui("unloaded"), server, diagnose, location, true))
                    if (missing != null) add(fact("gap", ui("failed"), position(missing), server, diagnose, listOf(range), true))
                } else if (c.filter == 1) {
                    banner = ui("design")
                    for ((index, layer) in Geometry.LAYERS.withIndex()) {
                        val radius = observe("unit_blocks", layer.radius().toString().removeSuffix(".0"))
                        add(Row("part:" + index, observe("shell", index + 1), radius,
                            listOf(observe("panels", layer.panels().size), observe("period", abs(layer.period())), ui("design")), part(index)))
                    }
                    add(Row("cage", observe("cage"), observe("unit_blocks", Geometry.CAGE_RADIUS.toString().removeSuffix(".0")),
                        listOf(observe("struts", Geometry.CAGE.size), ui("design")), part(Geometry.LAYERS.size)))
                    add(Row("core", observe("star"), observe("unit_blocks", Geometry.CORE_RADIUS.toString().removeSuffix(".0")),
                        listOf(observe("diameter", (2 * Geometry.CORE_RADIUS).toString().removeSuffix(".0")), ui("design")),
                        part(Geometry.LAYERS.size + 1)))
                } else if (c.filter == 4 || s.formed()) {
                    val plan = c.filter == 4
                    banner = if (plan) Component.translatable(PREFIX + "diagnostics.panel")
                        else if (!s.complete()) ui("partial") else ui("front_live")
                    footnote = if (plan) ui("plan_note") else ioCount
                    millenniumPorts.forEachIndexed { i, role ->
                        val coord = millenniumSocket(machine.pos, machine.frontFacing, i)
                        val installed = ports.firstOrNull { it.pos() == coord }
                        val host: Action = ui("assembly") to { group(0, "anchor", true) }
                        when {
                            plan -> {
                                val actual = installed?.let { pair(ui("actual"), material(it.id(), "item")) }
                                add(Row("plan:" + i, Component.translatable(PREFIX + "diagnostics." + role),
                                    Component.translatable("block.gt_shanhai.millennium_" + role),
                                    listOfNotNull(ui("plan_note"), actual, installed?.let { position(it.pos()) }, sockets),
                                    if (i == 4) host else installed?.let(::inspectPort) ?: go(IO)))
                            }
                            i == 4 -> add(Row("anchor", ui("controller"), pos, location + sockets, host))
                            installed != null -> add(Row("dock:" + portKey(installed),
                                ui(installed.roles().firstOrNull() ?: "other"), position(installed.pos()),
                                listOf(material(installed.id(), "item")) + portInfo(installed), inspectPort(installed)))
                            else -> add(Row("unseen:" + i, ui("not_observed"), ui("unknown"), listOf(sockets), go(IO)))
                        }
                    }
                }
            }
            DIAGNOSTICS -> {
                filters = listOf("conditions", "issues")
                // Wait for the first real sample, then keep the player's choice across refresh and back.
                if (c.filter == 0 && c.selected == null && !c.lost) c.reset(s.millenniumEvidenceKey())
                val lookup = s.millenniumLookup()
                val rejection = s.millenniumReportedFailure()
                val checkingMode = s.millenniumMissedRecipe()
                val direct = checkingMode && s.millenniumCatalogReachable()
                val server = ui("server")
                val gtSource = ui("gt_source")
                val evidenceGroups = List(3) { mutableListOf<Row>() }
                val evidenceLabels = listOf(ui("view_evidence_gt"), ui("view_evidence_state"), ui("view_evidence_next"))
                banner = when {
                    checkingMode -> s.millenniumLookupGuide()
                    warning != null -> warning
                    s.phase() == "pending" -> read("pending")
                    !s.enabled() -> pair(ui("permission"), enabled(false))
                    s.millenniumEmptyIdle() -> ui("cause_unknown")
                    else -> current
                }
                fun check(key: String, label: Component, actual: Component, source: Component,
                          action: Action?, alert: Boolean = false, info: List<Component> = emptyList(),
                          review: Boolean = alert) {
                    if (!review && c.filter != 0) return
                    val rank = when (key) {
                        "lookup", "reason" -> 0
                        "io", "shell_design", "partial", "advice" -> 2
                        else -> if (key.startsWith("dock:")) 2 else 1
                    }
                    evidenceGroups[rank] += fact(key, label, actual, source, action, info, alert,
                        group = evidenceLabels[rank])
                }
                // This pair restores the original cursor in either direction. A contextual
                // open would reset the same destination just before history restores it.
                val frame = if (returnPage == STRUCTURE) go(STRUCTURE) else section(STRUCTURE) to {
                    openAt(STRUCTURE, 0, when {
                        s.unloaded() -> "unloaded"
                        missing != null -> "gap"
                        !s.formed() -> "formed"
                        else -> "anchor"
                    })
                }
                val settings: Action = section(CONTROL) to { openAt(CONTROL, 0, "enable") }
                val power: Action = section(RESOURCES) to { openAt(RESOURCES, 1, "limit") }
                val compare: Action = ui("check_io") to { openAt(IO, 3) }
                val waiting = s.phase() == "waiting"
                val catalog = if (s.millenniumCatalogReachable()) activeModeCatalog() else null
                fun detail(key: String): Action = ui("inspect") to { group(c.filter, key, true) }
                val lookupNotes = when {
                    direct -> listOf(ui("lookup_limit"), ui("check_hint"))
                    checkingMode -> listOf(ui("lookup_limit"), s.millenniumLookupGuide())
                    job != null && lookup != null -> listOf(ui("lookup_not_batch"))
                    else -> listOf(ui("view_evidence_scope"))
                }
                check("lookup", ui("lookup"), lookup ?: ui("unverified"), gtSource,
                    if (direct) catalog else detail("lookup"),
                    info = lookupNotes, review = checkingMode)
                check("recipe_mode", ui("mode"), mode(s.mode()), ui("selection"), catalog, info = next + ui("mode_note"))
                check("batch", ui("batch"), batch, server, if (job != null) viewBatch() else catalog,
                    info = if (job != null) card else listOf(pair(read("operation"), current),
                        if (checkingMode) ui("check_hint") else ui("view_evidence_scope")))
                check("frame", ui("formed"), formed, server, frame, !s.formed(), location + range)
                if (s.unloaded()) check("chunks", ui("chunks"), ui("unloaded"), server, frame, true, location)
                if (missing != null) check("gap", ui("failed"), position(missing), server, frame, true, location + range)
                check("enable", ui("permission"), enabled(s.enabled()), read("switch"), settings,
                    info = listOf(ui("switch_note"), pair(read("operation"), current)), review = !s.enabled())
                val examine = when {
                    job != null -> viewBatch()
                    direct -> catalog
                    else -> detail("operation")
                }
                check("operation", read("operation"), current, server, examine, waiting,
                    listOfNotNull(pair(ui("mode"), mode(s.mode())), job?.let { pair(ui("batch_mode"), mode(it.mode())) },
                        s.millenniumCurrentEvidence(includeNote = true)?.let { pair(ui("gt_note"), it) }) + next, waiting || s.phase() == "pending")
                if (rejection != null)
                    check("reason", ui("reason"), s.millenniumCurrentEvidence() ?: rejection, gtSource, detail("reason"),
                        alert = true, info = listOf(ui("view_evidence_scope")))
                else if (!checkingMode && (s.reason() != null || waiting))
                    check("reason", ui("gt_note"), s.reason() ?: ui("no_detail"), gtSource, detail("reason"),
                        info = listOfNotNull(s.reason(), ui("hint_note")), review = waiting)
                if (job != null && job.eut() > 0) {
                    check("voltage", ui("power_limit"), limit, server, power, s.millenniumPowerShortfall(),
                        listOf(pair(ui("need"), quantity(job.eut(), "eut")), pair(ui("batch_mode"), mode(job.mode())), ui("voltage_note")) +
                            if (job.progress() >= job.duration()) listOf(ui("finish_note")) else emptyList())
                }
                check("io", ui("ports"), ioCount, server, compare, info = listOf(ui("count_note"), ui("compare_note")))
                // These are live, two-dimensional inspection links, not inferred failures.
                // A shell always links to design data. A port must also occupy a real front socket.
                if (c.filter == 0 && returnPage != STRUCTURE) {
                    if (!s.formed() || s.unloaded() || missing != null)
                        check("host_position", ui("host_position"), pos, server,
                            ui("controller") to { openAt(STRUCTURE, 0, "anchor") }, info = location)
                    if (Geometry.LAYERS.isNotEmpty()) {
                        val layer = observationPart.takeIf { it in Geometry.LAYERS.indices } ?: 0
                        check("shell_design", ui("shell_design"), ui("design_layers", Geometry.LAYERS.size),
                            ui("layers"), ui("shell_design") to { openAt(STRUCTURE, 1, "part:" + layer) },
                            info = listOf(ui("design")))
                    }
                    if (s.detailed() && s.formed() && !s.unloaded()) {
                        val actual = millenniumPorts.indices.firstNotNullOfOrNull { i ->
                            if (i == 4) null else ports.singleOrNull {
                                it.pos() == millenniumSocket(machine.pos, machine.frontFacing, i)
                            }
                        }
                        if (actual != null) {
                            val key = "dock:" + portKey(actual)
                            check(key, ui("face_count"), position(actual.pos()), server,
                                ui("locate_port") to { openAt(STRUCTURE, 2, key) },
                                info = listOf(material(actual.id(), "item"), ui("count_note")))
                        }
                    }
                }
                if (!s.complete() && s.detailed())
                    check("partial", ui("details"), ui("partial"), server, detail("partial"), review = true)
                if (s.millenniumEmptyIdle() && rejection == null)
                    check("advice", ui("advice"), ui("check_inputs"), ui("not_verdict"), catalog,
                        info = listOf(ui("check_hint"), ui("hint_note")), review = true)
                evidenceGroups.forEach { addAll(it) }
                primary = when {
                    !s.formed() || s.unloaded() -> frame
                    !s.enabled() -> settings
                    s.millenniumPowerShortfall() -> power
                    rejection != null -> detail("reason")
                    waiting && !checkingMode -> detail("operation")
                    s.millenniumNextStep() == "view_batch" -> viewBatch()
                    direct -> catalog
                    else -> detail("operation")
                }
            }
            CONTROL -> {
                filters = listOf("machine", "terminal", "research")
                if (c.filter == 0) {
                    banner = when {
                        !s.canControl() -> ui("readonly")
                        confirmingStop -> ui("stop_preview")
                        confirmingMode -> pair(ui("mode_preview"), mode(nextMode))
                        pending -> ui("pending")
                        else -> ui("permission_state", enabled(s.enabled()), current)
                    }
                    val diagnose = if (s.millenniumEmptyIdle()) ui("check_idle") to go(DIAGNOSTICS).second else go(DIAGNOSTICS)
                    add(onOff)
                    add(fact("actual", read("operation"), current, ui("server"), diagnose,
                        listOfNotNull(s.millenniumCurrentEvidence(includeNote = true))))
                    add(modeRow)
                    add(fact("active", ui("batch_mode"), s.millenniumBatchMode(),
                        ui("server"), if (job == null) diagnose else viewBatch(), card + next))
                    val configure: Action? = if (directions && s.canControl() && !pending)
                        ui("directions") to { auxiliary = "direction"; command("directions", 0) } else null
                    add(fact("direction", ui("facing"), face, ui("controller"), configure, location,
                        denied = blocked(configure), disabledLabel = ui("directions")))
                    primary = if (!s.formed() || s.unloaded()) go(STRUCTURE) else diagnose
                } else {
                    banner = ui("local")
                    val appearance = Component.translatable(PREFIX + "shell.appearance")
                    val config = ShanhaiUiClientConfig.SPEC.isLoaded
                    val reason = if (config) null else ui("settings_offline")
                    add(Row("appearance", appearance, ui("session"), listOf(ui("session_note")),
                        action = appearance to { command("glass", 0) }))
                    add(Row("density", ui("density"), ui(if (dense) "dense" else "normal"),
                        action = if (config) ui("change_density") to {
                            ShanhaiUiClientConfig.setMillenniumDense(!dense)
                            dense = ShanhaiUiClientConfig.millenniumDense()
                            dirty = true
                        } else null, denied = reason, disabledLabel = ui("change_density")))
                    add(Row("details", ui("details"), ui(if (preferredDetails) "show" else "hide"),
                        listOf(ui("details_note")), action = if (config) ui("toggle_details") to {
                            ShanhaiUiClientConfig.setMillenniumDetails(!preferredDetails)
                            preferredDetails = ShanhaiUiClientConfig.millenniumDetails()
                            c.expanded = false
                            dirty = true
                        } else null, denied = reason, disabledLabel = ui("toggle_details")))
                    val theme = listOf("tide", "vangogh", "sky_off", "eternal")[MillenniumSky.theme()]
                    add(Row("sky", ui("sky"), Component.translatable(PREFIX + "shell." + theme),
                        action = if (config) skySwitch else null,
                        denied = reason, disabledLabel = ui("cycle_sky")))
                    primary = go(OBSERVATION)
                }
            }
            OBSERVATION -> Unit
        }
        if (!s.complete() && s.detailed() && page in listOf(JOB, IO, STRUCTURE))
            banner = ui("preview", ui("partial"), banner)
    }

    private fun bindDock(s: Snapshot, selection: Row?) {
        val c = cursor
        val key = c.intentPrefix(page) + when (page) {
            OVERVIEW, DIAGNOSTICS, RESOURCES -> taskIdentity + ":"
            IO, JOB -> "mode:" + s.mode() + ":"
            else -> ""
        }
        fun intent(row: Row?, fallback: Action? = null): MillenniumDockAction? {
            val action = row?.action ?: if (row?.disabledLabel == null) fallback else null
            if (action != null && (action.fixedInDock() || action.second === returnPage?.let { go(it).second }))
                return null
            val label = action?.first ?: row?.disabledLabel ?: return null
            val target = when (row?.key) {
                "enable" -> Triple(!s.enabled(), s.mode(), confirmingStop)
                "mode" -> (1 - s.mode()) to confirmingMode
                "density" -> dense
                "details" -> preferredDetails
                else -> row?.cargo ?: row?.recipe ?: s.mode()
            }
            val reason = if (c.lost) ui("reselect") else row?.denied
            val intent = (label.contents as? net.minecraft.network.chat.contents.TranslatableContents)?.key ?: label.string
            return MillenniumDockAction(key + row?.key + ":" + target + ":" + intent, label,
                if (reason != null) null else action?.second, reason,
                when {
                    row?.key == "mode" && confirmingMode -> ui("mode_confirm_hint", mode(1 - s.mode()))
                    row?.key == "enable" && confirmingStop -> ui("stop_confirm_hint")
                    else -> null
                })
        }
        mainAction = when {
            page == IO && c.locate != null && selection == null -> null
            page == JOB && c.filter in 1..2 && reviewIssue != null -> null
            page == OVERVIEW || c.selected == null && (page == DIAGNOSTICS || page == IO || page == RESOURCES) ->
                intent(null, primary)
            c.selected != null && selection == null -> null
            page == JOB && c.catalogIsBack(returnPage != null) -> intent(selection)
            else -> intent(selection, primary)
        }
        secondaryAction = when {
            confirmingMode -> MillenniumDockAction(key + "mode:cancel", ui("cancel_mode"), ::cancelReview)
            confirmingStop -> MillenniumDockAction(key + "enable:cancel", ui("cancel_stop"), ::cancelReview)
            c.setting(page) -> intent(null, primary)
            page == OVERVIEW -> switchRow?.let { intent(it) }
            page == JOB && c.filter == 3 && selection?.recipe != null && !c.lost -> {
                val other = s.recipes().firstOrNull { it.id() == selection.recipe }?.let {
                    s.millenniumPreviewOnly(selection.recipe, it)
                } == true
                MillenniumDockAction(key + "results:" + selection.recipe, ui(if (other) "preview_outputs" else "view_output"),
                    { jobTab(2, selection.recipe) })
            }
            page == JOB && c.filter in 1..2 -> {
                val origin = c.backTab
                MillenniumDockAction(key + "back:" + origin, ui(if (origin == 3) "back_catalog" else "back_batch"),
                    { jobTab(origin) })
            }
            page == STRUCTURE && c.filter != 1 -> intent(null, part(observationPart))
            else -> null
        }
    }

    /** Three short reading groups. Their interstices and the entire model viewport are untouched. */
    private fun overview(g: GuiGraphics, area: WorkbenchArea, letters: TerminalTypography,
                         mx: Double, my: Double, feedback: Component?, bright: Boolean, protectModel: Boolean): Component? {
        val font = Minecraft.getInstance().font
        var tip: Component? = null
        val labelTone = if (bright) M_TEXT else M_MUTED
        val alpha = summaryMotion.value
        val inkAlpha = summaryMotion.readingInk
        val live = overviewVisible && !summaryMotion.moving
        fun fade(color: Int): Int = (((color ushr 24) * inkAlpha).toInt() shl 24) or (color and 0xffffff)
        val tiny = area.height < 214
        val pad = if (tiny || area.width < 174 || area.height < 302) 4 else 8
        // A pending or late control readback must not replace a real failure position.
        val head = if (tiny) (if (feedback == null) 0 else 12) else if (pad == 4) 16 else 20
        val gap = if (tiny) 0 else 5
        // Prefer complete readings over a bare number. Compact layouts omit secondary links
        // before losing the label, the unit or the last row's hit box.
        val room = area.height - if (tiny) 2 * pad + head else 6 * pad + 3 * head + 2 * gap
        val count = when {
            tiny -> (room / 22).coerceIn(4, 7)
            area.width >= 174 && room >= 8 * 21 -> 8
            else -> (room / 22).coerceIn(6, 8)
        }
        val h = room / count
        fun label(box: WorkbenchArea, source: Component, role: Role, em: Int, ink: Int, right: Boolean = false) {
            val size = letters.width(font, source, em, role)
            val value = if (right && size > box.width) ui("more") else source
            val width = if (value === source) size else letters.width(font, value, em, role)
            val clipped = letters.cellInk(g, font, value, box, em, fade(ink), role, right = right, measured = width)
            if (live && (clipped || value !== source) && box.contains(mx, my)) tip = source
        }
        var y = area.y
        fun group(title: Component?, icon: String?, vararg indices: Int) {
            val box = WorkbenchArea(area.x, y, area.width, if (tiny) area.height else pad * 2 + head + indices.size * h)
            if (live) overviewBounds.add(box)
            MillenniumGlass.draw(g, box, if (protectModel) 4 else 0, 0f, alpha)
            // Stay within the original padding. No sliding crop may separate a digit from its unit.
            if (inkAlpha < .04f) {
                y = box.bottom + gap
                return
            }
            val body = box.inset(pad).copy(y = box.y + pad + ((1f - inkAlpha) * (pad - 1)).toInt())
            if (title != null) {
                val side = head - 4
                val lead = if (icon != null && letters.width(font, title, 10, Role.ACTION) + side + 5 <= body.width &&
                    TerminalIcons.drawIfPresent(g, icon, body.x, body.y + 1, side, fade(M_ACCENT))) side + 5 else 0
                val slot = body.copy(x = body.x + lead, width = body.width - lead, height = head)
                val size = letters.fittedEm(font, title, slot.width, Role.ACTION, minOf(head - 2, 11), 9)
                label(slot, title, Role.ACTION, size, M_TITLE)
                g.fill(body.x, body.y + head - 1, body.right, body.y + head, fade(M_LINE))
            }
            for ((n, i) in indices.withIndex()) {
                val row = rows[i]
                val source = row.value
                val top = body.y + head + n * h
                val cell = WorkbenchArea(body.x, top, body.width, if (tiny && n == indices.lastIndex) body.bottom - top else h)
                val hot = live && cell.contains(mx, my)
                val intent = (row.action?.first?.contents as? net.minecraft.network.chat.contents.TranslatableContents)?.key
                // Repainting between press and release must not retarget a new mode or a new batch.
                val key = "summary:" + row.key + ":" + taskIdentity + ":" + intent
                val light = touch.value(key, hot, held == key && hot)
                if (hot) cell.tab(g, true, held == key, false)
                cell.reflection(g, light * inkAlpha)
                val warn = row.warn
                if (warn && inkAlpha > .6f) alertMark(g, cell)
                // Give the next step and its evidence limit one continuous reading edge. The
                // recommendation opens the catalog, the limit opens the matching diagnostic row.
                if (i in 0..1 && rows[1].key == "scope") {
                    val edge = if (i == 0) 2 else 0
                    g.fill(cell.x, cell.y + edge, cell.x + 1, cell.bottom - (2 - edge), fade(M_ACCENT))
                    val note = cell.copy(x = cell.x + 5, width = cell.width - 5)
                    val role = if (i == 0) Role.ACTION else Role.BODY
                    val em = letters.fittedEm(font, source, note.width, role, if (i == 0) 11 else 9, 9)
                    label(note, source, role, em, if (hot) M_TITLE else if (i == 0) M_ACCENT else labelTone)
                    if (hot) tip = row.action?.let { pair(source, it.first) } ?: source
                    if (live && row.action != null) targets.add(Target(cell, key, row.action.second))
                    continue
                }
                val line = if (warn) cell.copy(x = cell.x + 15, width = cell.width - 15) else cell
                val role = when (row.key) {
                    "power", "budget", "shared" -> Role.FIGURE
                    "job" -> if (snapshot?.job() == null) Role.BODY else Role.FIGURE
                    else -> Role.BODY
                }
                val em = letters.fittedEm(font, source, line.width, role, if (tiny || h < 22) 10 else 11, 9)
                val value = if (row.key == "mode" && letters.width(font, source, em, role) > line.width) {
                    when (snapshot?.mode()) {
                        0 -> ui("generation")
                        1 -> ui("synthesis")
                        else -> source
                    }
                } else source
                val size = letters.width(font, value, em, role)
                val ink = if (warn) M_WARN else if (hot || i == 0) M_TITLE else M_TEXT
                val labelEm = if (tiny) 9 else 10
                val nameWidth = if (i == 6 && !tiny) 0 else letters.width(font, row.name, labelEm, Role.LABEL)
                if (i == 0 && warn) {
                    label(line, value, Role.ACTION, letters.fittedEm(font, value, line.width, Role.ACTION, 11, 9), ink)
                } else if (nameWidth > 0 && nameWidth + size + 5 <= line.width) {
                    label(line.copy(width = nameWidth + 1), row.name, Role.LABEL, labelEm, labelTone)
                    label(line.copy(x = line.x + nameWidth + 4, width = line.width - nameWidth - 4),
                        value, role, em, ink, true)
                } else if (nameWidth in 1..line.width && line.height >= 21) {
                    label(line.copy(height = 10), row.name, Role.LABEL, 9, labelTone)
                    label(line.copy(y = line.y + 10, height = line.height - 10), value, role, minOf(em, 10), ink, true)
                } else {
                    label(line, value, role, em, ink, i >= 3)
                }
                if (hot) tip = pair(row.name, source)
                if (live && row.action != null) targets.add(Target(cell, key, row.action.second))
            }
            y = box.bottom + gap
        }
        val first = if (rows[0].warn) 0 else 2
        val second = 2 - first
        if (tiny) when (count) {
            4 -> group(feedback, null, first, second, 1, 3)
            5 -> group(feedback, null, first, second, 1, 3, 4)
            6 -> group(feedback, null, first, second, 1, 3, 4, 6)
            else -> group(feedback, null, first, second, 1, 3, 4, 5, 6)
        } else {
            val title = feedback ?: ui("watch")
            group(title, "order", first, second, 1)
            if (count >= 7) group(ui("readings"), "cal", 3, 4, 5)
            else group(ui("readings"), "cal", 3, 4)
            if (count == 8) group(ui("interfaces"), "network", 6, 7)
            else group(ui("interfaces"), "network", 6)
        }
        return tip
    }

    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography, mx: Int, my: Int,
             page: MillenniumOpsPage, data: Snapshot?, pending: Boolean, targetEnabled: Boolean?, targetMode: Int?,
             feedback: String?, stale: Boolean, hasSwitch: Boolean, hasModes: Boolean, hasDirections: Boolean,
             now: Long = System.nanoTime(), rail: WorkbenchArea? = null, focusDock: MillenniumDock? = null,
             bright: Boolean = false, protectModel: Boolean = false): Component? {
        val font = Minecraft.getInstance().font
        if (data == null && confirmingChange) cancelReview()
        jobDock = if (page == JOB) focusDock else null
        val c = cursors[page.ordinal]
        val locateOnModel = layout.sideBySide && page == STRUCTURE && c.filter == 0
        val brief = layout.diagnosticBrief.takeIf { page == DIAGNOSTICS && layout.sideBySide }
        val docked = layout.sideBySide && preferredDetails && !locateOnModel && brief == null
        val sheet = when {
            page == OVERVIEW -> layout.overviewInfo
            brief != null -> layout.diagnosticEvidence
            locateOnModel -> layout.inspector
            docked -> layout.table
            else -> layout.workspace
        }
        if (page == OVERVIEW) summaryMotion.frame(overviewVisible, this.page != page ||
            MillenniumGlass.reduceMotion || data == null || rail?.overlaps(sheet) == true, now)
        val compact = sheet.width < 300 || sheet.height < 230
        val pad = if (compact) 5 else 9
        val inner = sheet.inset(pad)
        val x = mx.toDouble()
        val y = my.toDouble()
        touch.begin(now, MillenniumGlass.reduceMotion)
        var tip: Component? = null
        val permissions = (if (pending) 1 else 0) + (if (hasSwitch) 2 else 0) +
            (if (hasModes) 4 else 0) + (if (hasDirections) 8 else 0)
        val theme = MillenniumSky.theme()
        if (this.page != page || snapshot !== data || dirty || flags != permissions || skyIndex != theme) {
            val anchor = if (!dirty && this.page == page) rows.getOrNull(c.first)?.key else null
            if (this.page != page) {
                slide.reset()
                tabMotion.reset()
            }
            if (snapshot !== data) evidence = data?.let(::MillenniumDiagnostics)
            this.page = page
            snapshot = data
            flags = permissions
            skyIndex = theme
            dirty = false
            measured = Long.MIN_VALUE
            if (data != null) {
                rows = buildRows(data, requireNotNull(evidence), hasSwitch, hasModes, hasDirections, pending)
                c.reconcile(page, rows, data)
                if (anchor != null) rows.indexOfFirst { it.key == anchor }.takeIf { it >= 0 }?.let { c.first = it }
            } else {
                rows = emptyList()
                filters = emptyList()
                primary = null
            }
        }
        targets.clear()
        mainAction = null
        secondaryAction = null
        sheetBounds = null
        overviewBounds.clear()
        inspector = null
        list = null
        drawerOpen = false
        compactOverlay = false
        if (inner.height < 16 || inner.width < 30) return null

        fun width(value: Component, role: Role = Role.BODY, em: Int = 10) = letters.width(font, value, em, role)
        fun text(source: Component, box: WorkbenchArea, color: Int = M_TEXT, role: Role = Role.BODY,
                 em: Int = 10, right: Boolean = false, center: Boolean = false, exact: Boolean = false) {
            val preferred = when {
                box.height < 16 || role == Role.BODY || role == Role.LABEL -> em
                role == Role.ACTION -> maxOf(em, minOf(11, box.height - 4))
                else -> maxOf(em, role.em(g.guiWidth(), g.guiHeight(), box.height - 4))
            }
            val size = letters.fittedEm(font, source, box.width, role, preferred, em)
            val w = width(source, role, size)
            val disclose = exact && w > box.width
            val value = if (disclose) ui("more") else source
            val measure = if (disclose) width(value, role, size) else w
            val clipped = letters.cellInk(g, font, value, box, size, color, role, center, right, measure)
            if ((clipped || disclose) && box.contains(x, y)) tip = source
        }

        fun bind(box: WorkbenchArea, key: String, action: Action, hint: Component? = null, enabled: Boolean = true) {
            if (rail?.overlaps(box) != true)
                focusDock?.bind(box, MillenniumDockAction(key, action.first, action.second.takeIf { enabled },
                    hint.takeUnless { enabled }, hint.takeIf { enabled }))
        }

        fun focus(box: WorkbenchArea) {
            if (focusDock?.focused(box) == true)
                TerminalActionStyle.focus(g, box.x, box.y, box.width, box.height, 5f)
        }

        fun control(box: WorkbenchArea, key: String, action: Action, active: Boolean = false,
                    enabled: Boolean = true, hint: Component? = null) {
            bind(box, key, action, hint, enabled)
            val over = focusDock != null && box.contains(x, y)
            val hover = enabled && over
            val down = hover && focusDock?.down(box) == true
            box.control(g, hover, down, active, touch.value(key, hover, down))
            text(action.first, box.inset(2), if (!enabled) M_MUTED else if (active || hover) M_TITLE else M_TEXT,
                Role.ACTION, center = true)
            focus(box)
            if (over && hint != null) tip = hint
        }

        fun track(box: WorkbenchArea, position: Int, limit: Int, lines: Int) {
            if (limit <= 0) return
            val length = (box.height * lines / (limit + lines)).coerceAtLeast(8)
            val top = box.y + position * (box.height - length) / limit
            g.fill(box.right - 2, box.y, box.right, box.bottom, M_LINE)
            g.fill(box.right - 2, top, box.right, top + length, M_ACCENT)
            if (box.contains(x, y) && mx >= box.right - 5) tip = Component.translatable(PREFIX + "diagnostics.scroll")
        }

        val paragraphEm = Role.BODY.em(g.guiWidth(), g.guiHeight(), 12)
        val related = millenniumFeedbackRow(targetEnabled, targetMode)
        if (feedback == null || related != null) auxiliary = null
        fun showingFeedback(row: Row?): Boolean = when {
            related != null -> millenniumFeedbackVisible(page, c.filter, row?.key, related)
            page == CONTROL && c.filter == 0 -> row != null && row.key == auxiliary
            page == IO -> auxiliary?.let { key -> row?.key == key || row?.key?.startsWith(key + ":") == true } == true
            else -> false
        }
        val requested = targetEnabled?.let(::enabled) ?: targetMode?.let(::mode)
        fun controlStatus(row: Row?): Component? =
            feedback?.takeIf { !confirmingChange && showingFeedback(row) }?.let { status ->
                if (requested == null) ui(status) else pair(ui(status), requested)
            }
        // A narrow menu can cover the first digits of a reading but leave its unit visible.
        // Suppress that card as a whole, including its hit targets. The dock keeps its real state.
        val coveredOverview = page == OVERVIEW && (summaryMotion.value <= 0f || rail?.overlaps(sheet) == true)
        if (data == null) {
            if (captured) lostPress = true
            cancel()
            val slot = c.waitingSlot(page, feedback, targetEnabled, targetMode)
            if (slot != null) {
                if (page == OVERVIEW) secondaryAction = slot else mainAction = slot
            }
            if (coveredOverview) return null
            val notice = (brief ?: sheet).copy(height = (if (slot == null) 22 else 44) + 2 * pad)
            sheetBounds = notice
            notice.glass(g, dense = true)
            val line = notice.inset(pad).copy(height = 22)
            val state = if (stale) "stale" else "pending"
            val full = read(state)
            val short = width(full, Role.ACTION) > line.width
            text(if (short) Component.translatable(PREFIX + "shell.state_" + state) else full, line,
                if (stale) M_WARN else M_MUTED, Role.ACTION, center = true)
            if (short && line.contains(x, y)) tip = full
            if (slot != null) {
                val statusLine = line.copy(y = line.bottom)
                val reason = requireNotNull(slot.reason)
                val brief = width(reason, Role.ACTION) > line.width
                text(if (brief) ui(requireNotNull(feedback)) else reason, statusLine,
                    if (feedback == "timeout") M_WARN else M_TEXT, Role.ACTION, center = true)
                if (brief && statusLine.contains(x, y)) tip = reason
            }
            return tip
        }

        if (page == OVERVIEW) {
            val selected = rows.getOrNull(c.visibleIndex(page, rows))
            bindDock(data, selected)
            return if (coveredOverview) null else overview(g, sheet, letters, x, y, controlStatus(selected), bright, protectModel)
        }
        val view = millenniumWorkView(page, c.filter) ?: return null
        val height = if (compact) 22 else 24
        val ioFilter = page == IO && c.filter < 3
        val detailButton = !docked && c.visibleIndex(page, rows) >= 0
        val showTabs = filters.isNotEmpty()
        val heading = WorkbenchArea(inner.x, inner.y + if (showTabs) height + 3 else 0,
            inner.width - (if (ioFilter) 78 else 0) - (if (detailButton) 48 else 0),
            if (detailButton || ioFilter) 22 else if (compact) 16 else 20)
        val grid = view == ITEM_TRAY
        val blueprint = view.face
        val fields = when (view) {
            INPUT_MATRIX -> if (comparingOtherMode) listOf("material", "need")
                else listOf("material", "need", "stock", "deficit")
            COMPUTE_BUDGET -> listOf("field", "reading", "basis")
            else -> emptyList()
        }

        // Choose one layout for the whole sample. A large number never pushes neighbouring rows sideways.
        val contentW = inner.width - 6
        val nValues = (fields.size - 1).coerceAtLeast(1)
        val nameShare = contentW * (if (fields.size == 3) 36 else 30) / 100
        val unit = sharedUnit?.takeIf { inner.width < 330 }
        val unitHeader = unit != null && fields.drop(1).all {
            width(ui("column_" + unit, ui(it)), Role.LABEL, 9) + 4 <= (contentW - nameShare) / nValues
        }
        fun cells(row: Row) = if (unitHeader && row.numbers.isNotEmpty()) row.numbers else row.cells
        fun columnTitle(n: Int) = if (unitHeader) ui("column_" + unit, ui(fields[n])) else ui(fields[n])
        if (measured != letters.metricsGeneration() || unitHeader != headersHaveUnits) {
            headersHaveUnits = unitHeader
            measured = letters.metricsGeneration()
            cellWidthNeeded = 0
            valueWidthNeeded = 0
            for (row in rows) {
                if (fields.isEmpty() || grid) valueWidthNeeded = maxOf(valueWidthNeeded, width(row.value))
                if (fields.isNotEmpty())
                    for (cell in cells(row)) cellWidthNeeded = maxOf(cellWidthNeeded, width(cell))
            }
        }
        val multiline = fields.isNotEmpty() &&
            (inner.width < 286 && !unitHeader || cellWidthNeeded + 4 > (contentW - nameShare) / nValues)
        // A coordinate is an identity, not a decorative number. Keep its three components on one
        // line with its label; display them in a wide lane rather than ellipsising the Z.
        val stacked = multiline && cellWidthNeeded + 4 > contentW / nValues
        val names = if (multiline) 0 else nameShare
        val twoLines = fields.isEmpty() && !grid && !blueprint && valueWidthNeeded + 8 > contentW * 3 / 5
        fun column(index: Int, at: Int, rowHeight: Int): WorkbenchArea {
            val gap = contentW - names
            val left = inner.x + names + gap * index / nValues
            val right = inner.x + names + gap * (index + 1) / nValues
            return WorkbenchArea(left + 2, at, right - left - 4, rowHeight)
        }
        val gapHeader = view == INPUT_MATRIX && !comparingOtherMode &&
            inner.height - (heading.bottom - inner.y) >= 128 && rows.isNotEmpty()
        val introBottom = heading.bottom + if (gapHeader) 24 else 2
        val columnHead = if (fields.isNotEmpty() && !stacked) 17 else 0
        val feature = if (brief == null) view.featureHeight(inner.bottom - introBottom - columnHead, view.compact) else 0
        val head = introBottom + feature
        val top = head + columnHead
        val note = footnote?.let { letters.wrap(font, it, contentW - 6, paragraphEm) }.orEmpty()
        val room = inner.bottom - top
        val noteLines = minOf(note.size, if (compact) 2 else 3, ((room - 58) / 14).coerceAtLeast(0))
        val noteHeight = if (noteLines > 0) 5 + 14 * noteLines else 0
        val remaining = (room - noteHeight).coerceAtLeast(1)
        val minHeight = when {
            stacked -> fields.size * 13 + 3
            multiline -> 32
            brief != null && view == EVIDENCE_STACK -> 34
            else -> 1
        }
        val rowHeight = view.rowHeight(remaining, compact, dense, minHeight)
        columns = view.columns(contentW, valueWidthNeeded, c.locate != null)
        val total = (rows.size + columns - 1) / columns
        val lines = minOf(maxOf(1, total), maxOf(1, remaining / rowHeight))
        val area = WorkbenchArea(inner.x, top, inner.width, minOf(lines * rowHeight, remaining))
        val rowArea = area.copy(width = contentW)
        val surface = sheet.copy(height = minOf(sheet.height, area.bottom - sheet.y + noteHeight + pad))
        visible = columns * lines
        val last = (total - lines).coerceAtLeast(0)
        c.fitWindow(c.explicitIndex(rows), columns, visible, last)
        val ordinal = c.visibleIndex(page, rows)
        val selected = rows.getOrNull(ordinal)
        val visibleRows = minOf(rows.size - c.first, visible)
        val showingFeedback = showingFeedback(selected)
        val goal = requested.takeIf { showingFeedback }
        val status = feedback?.takeIf { showingFeedback }?.let { ui(it) }
        val feedbackLine = controlStatus(selected)
        val urgent = feedbackLine != null && feedback != "matched" && feedback != "pending"
        bindDock(data, selected)
        val hasDetail = selected != null
        val advice = page == JOB && c.filter == 0 && selected?.key == "job" && data.millenniumEmptyIdle()
        val title = when {
            advice -> ui("advice")
            page == IO && c.locate != null -> ui("selected_port")
            else -> selected?.name ?: ui("removed")
        }
        val titleEm = if (compact) 11 else 12
        val drawer = if (locateOnModel) layout.inspector else layout.drawer
        val detailWidth = drawer.width - 2 * pad
        val setting = (selected?.key == "enable" || selected?.key == "mode") &&
            ((page == CONTROL || page == JOB) && c.filter == 0)
        val large = selected != null && !setting && !advice &&
            width(selected.value, Role.FIGURE, 14) <= detailWidth - 15
        val paragraphs = if (selected != null) buildList<Component> {
            if (setting && confirmingChange) addAll(selected.extra)
            else {
                // A compact drawer covers the source row. Repeat the evidence only when it is hidden.
                if (advice && !docked) add(pair(selected.name, selected.value))
                else if (!large && !advice) add(if (setting) pair(ui("latest"), selected.value) else selected.value)
                if (goal != null) add(pair(ui("target"), goal))
                if (status != null) add(pair(ui("sync"), status))
                if (status != null && goal != null && (feedback == "timeout" || feedback == "mismatch" || feedback == "unavailable"))
                    add(ui(if (!data.canControl()) "readonly" else "unconfirmed"))
                if (selected.denied != null && !showingFeedback) add(selected.denied)
                if (width(title, Role.ACTION, titleEm) > detailWidth) add(title)
                addAll(selected.extra)
            }
        } else emptyList()
        val texts = paragraphs.flatMap { letters.wrap(font, it, detailWidth - 6, paragraphEm) }
        val footer = if (docked) 0 else 26
        val detailLines = texts.size
        val header = if (docked) 24 else 38
        val overlay = if (docked) drawer.copy(height = minOf(drawer.height,
            2 * pad + header + (if (large) 22 else 0) + (detailLines * 14).coerceAtLeast(28) + 4)) else drawer
        drawerOpen = !docked && c.expanded && hasDetail
        val mask = if (docked) {
            slide.reset()
            if (hasDetail) overlay else null
        } else {
            if (!hasDetail) slide.reset()
            slide.frame(drawerOpen, MillenniumGlass.reduceMotion, now)
            slide.visible(overlay, fromRight = true)
        }
        compactOverlay = !docked && (drawerOpen || mask != null)
        val covered = mask?.contains(x, y) == true
        val rowVisible = selected != null && ordinal in c.first until c.first + visibleRows
        val detailsKey = selected?.let { c.intentPrefix(page) + "details:" + it.key }
        detailReturn = detailsKey
        if (!compactOverlay) list = area
        sheetBounds = if (compactOverlay) mask else surface
        fun headers() {
            if (showTabs) {
                fun tab(i: Int): WorkbenchArea {
                    val left = inner.x + (inner.width + 2) * i / filters.size
                    val right = inner.x + (inner.width + 2) * (i + 1) / filters.size
                    return WorkbenchArea(left, inner.y, right - left - 2, height)
                }
                val current = tab(c.filter)
                val strip = inner.copy(height = height)
                tabStrip?.let { tabMotion.rebase(it, strip) }
                tabStrip = strip
                tabMotion.frame(current, MillenniumGlass.reduceMotion, now)
                filters.forEachIndexed { i, id ->
                    val box = tab(i)
                    box.lens(g, tabMotion)
                    val hover = !covered && box.contains(x, y)
                    val key = page.key + ":filter:" + id
                    val action = { switchTab(i) }
                    bind(box, key, ui(id) to action, ui("tab_hint", ui(id)))
                    val down = hover && focusDock?.down(box) == true
                    box.tab(g, hover, down, i == c.filter)
                    box.reflection(g, touch.value(key, hover, down))
                    if (i == c.filter && down)
                        g.fill(box.x + 3, box.y + 2, box.right - 3, box.bottom - 2, 0x28d5e1ff)
                    text(ui(id), box.inset(1), if (i == c.filter || hover) M_TITLE else M_TEXT,
                        if (i == c.filter) Role.ACTION else Role.BODY, 10, center = true)
                    if (hover) tip = ui("tab_hint", ui(id))
                    focus(box)
                }
            }
            if (ioFilter) {
                val label = when (c.direction) {
                    1 -> "only_in"
                    2 -> "only_out"
                    else -> "all_ports"
                }
                control(WorkbenchArea(heading.right + 4, heading.y, 74, 22), "direction:" + label, ui(label) to {
                    c.direction = (c.direction + 1) % 3
                    group(c.filter)
                    val next = when (c.direction) { 1 -> "only_in"; 2 -> "only_out"; else -> "all_ports" }
                    focusDock?.restore("direction:" + next)
                }, c.direction != 0)
            }
            if (detailButton && selected != null && detailsKey != null) {
                val box = WorkbenchArea(inner.right - 44, heading.y, 44, 22)
                control(box, detailsKey, ui("inspect") to { select(selected) }, enabled = rowVisible,
                    hint = if (rowVisible) ui("inspect_selected", selected.name) else ui("reselect"))
            }
            val headline = when {
                reviewIssue != null -> ui(requireNotNull(reviewIssue))
                c.lost -> ui("removed_reselect")
                brief != null -> ui("diagnostic_list")
                else -> feedbackLine ?: banner
            }
            if (urgent) alertMark(g, heading)
            text(headline, if (urgent) heading.copy(x = heading.x + 15, width = heading.width - 15) else heading,
                if (urgent) M_WARN else M_ACCENT, Role.ACTION, if (compact) 10 else 11)
            if (gapHeader && selected != null && selected.cells.size == 3) {
                val gapLine = WorkbenchArea(inner.x, heading.bottom + 1, contentW, 21)
                text(ui("chosen_gap", selected.cells.last()), gapLine, M_TITLE, Role.ACTION, 11, exact = true)
            }
        }
        val focus = ordinal - c.first
        if (focus in 0 until visibleRows && c.selected != null) {
            selection.frame(view.rowBox(rowArea, focus, columns, rowHeight), MillenniumGlass.reduceMotion, now)
        } else selection.reset()
        // Do not trigger an off-screen setting. The visible detail drawer still identifies the selection.
        if (!docked && !drawerOpen && selected != null && ordinal !in c.first until c.first + visible &&
            (c.selected != null || page == CONTROL || page == IO)) {
            mainAction = mainAction?.let { MillenniumDockAction(it.id, it.label, null, ui("reselect")) }
            if (page == JOB && c.filter == 3) secondaryAction = null
        }
        // A compact inspection is a replacement page, not a translucent overlay over another
        // text layer. Reserve its workspace during the entire reveal, including the first frame.
        if (!compactOverlay) {
            if (brief != null) {
                brief.glass(g, dense = true)
                val card = brief.inset(pad)
                val finding = if (data.millenniumMissedRecipe()) data.millenniumLookup() ?: banner else banner
                text(ui("diagnostic_brief"), card.copy(height = 11), M_MUTED, Role.LABEL, 9)
                text(finding, card.copy(y = card.y + 12, height = 17),
                    if (data.millenniumAttention() == null) M_TITLE else M_WARN, Role.ACTION, 11)
                val next = if (finding != banner) banner else mainAction?.label
                if (next != null && next != finding)
                    text(ui("diagnostic_next", next), card.copy(y = card.y + 30, height = card.height - 30), M_ACCENT, Role.BODY, 9)
            }
            surface.glass(g, dense = true)
            headers()
            val art = MillenniumWorkArt(g, ::text)
            if (feature > 0)
                art.feature(view, WorkbenchArea(inner.x, introBottom, contentW, feature - 2), data, rows)
            if (head != top) {
                g.fill(inner.x, head, inner.right, head + 1, M_LINE)
                if (!multiline) text(ui(fields[0]), WorkbenchArea(inner.x + 3, head, names - 5, 17), M_MUTED, Role.LABEL, 9)
                for (i in 1 until fields.size)
                    text(columnTitle(i), column(i - 1, head, 17), M_MUTED, Role.LABEL, 9, right = true)
            }
            g.fill(inner.x, top - 1, inner.right, top, M_LINE)
            if (rows.isEmpty()) {
                val state = when {
                    !data.detailed() && (page == IO || page == JOB || page == DIAGNOSTICS || page == STRUCTURE) -> read("pending")
                    reviewIssue != null -> ui(requireNotNull(reviewIssue))
                    !data.complete() && data.detailed() -> ui("partial")
                    !data.formed() && (page == IO || page == RESOURCES && c.filter == 2 ||
                        page == STRUCTURE && c.filter == 2) -> read("unformed")
                    page == JOB && c.filter in 1..2 && c.recipe == null && data.job() == null -> ui("choose_recipe")
                    page == IO && c.locate != null -> ui("no_candidate")
                    c.filter < filters.size && (filters[c.filter] == "issues" || filters[c.filter] == "blocked") -> ui("no_issue")
                    else -> ui("no_entries")
                }
                text(state, area, M_MUTED, Role.BODY, center = true)
            }
            for (i in 0 until visibleRows) {
                val row = rows[c.first + i]
                val hit = view.rowBox(rowArea, i, columns, rowHeight)
                val box = hit.copy(height = (hit.height - 1).coerceAtLeast(0))
                val key = "row:" + row.key + when (page) {
                    IO, JOB -> ":mode:" + data.mode()
                    DIAGNOSTICS, RESOURCES, STRUCTURE -> ":" + taskIdentity
                    else -> ""
                }
                val on = row === selected
                val hot = !covered && box.contains(x, y)
                val light = touch.value(key, hot, held == key && hot)
                val fill = if (selection.ready) selection.weight(box) else if (on) .34f else 0f
                val alpha = minOf(118, (fill * 65 + light * 52).toInt())
                val face = if (alpha == 0) 0 else (alpha shl 24) or if (on) 0x575fa5 else 0x506ea2
                if (fields.isNotEmpty() && box.width > 3)
                    g.fill(box.x + 2, box.y + 1, box.right, box.bottom, 0x4910182c)
                if (face != 0) g.fill(box.x, box.y, box.right, box.bottom, face)
                if (!grid && !blueprint && columns == 1)
                    g.fill(box.x + 3, box.bottom, box.right, box.bottom + 1, 0x366c7d9a)
                box.reflection(g, light)
                if (on) {
                    val middle = box.y + box.height / 2
                    val half = (2 + (box.height / 2 - 4) * fill).toInt()
                    g.fill(box.x, middle - half, box.x + 2, middle + half, if (c.selected == null) M_MUTED else M_ACCENT)
                }
                if (grid) {
                    if (i % columns != 0) g.fill(box.x - 1, box.y + 2, box.x, box.bottom - 1, M_LINE)
                    if (i >= columns) g.fill(box.x + 2, box.y - 1, box.right - 1, box.y, M_LINE)
                }
                val ink = if (row.warn) M_WARN else if (on || hot) M_TITLE else M_TEXT
                val labelX = box.x + if (row.warn) 16 else 5
                val groupStart = i == 0 || rows[c.first + i - 1].group != row.group
                val handled = art.row(view, box, row, on, groupStart, c.first + i, ink, brief != null)
                if (handled) {
                    if (hot && tip == null) tip = pair(row.name, row.value)
                } else if (grid) {
                    if (row.icon != null && (mask == null || !box.overlaps(mask)))
                        g.renderItem(row.icon, box.x + 3, box.y + 1)
                    text(row.cells.first(), WorkbenchArea(box.x + 19, box.y + 1, box.width - 21, 13), M_MUTED, Role.LABEL, 9, right = true)
                    text(row.value, WorkbenchArea(box.x + 2, box.bottom - 12, box.width - 4, 12), ink, right = true, exact = true)
                    if (hot) tip = pair(row.name, row.value)
                } else if (fields.isNotEmpty() && row.cells.size == nValues) {
                    val nameHeight = if (multiline) 14 else box.height
                    val nameEnd = if (multiline) box.right else box.x + names
                    text(row.name, WorkbenchArea(labelX, box.y, nameEnd - labelX - 2, nameHeight), ink)
                    for (n in row.cells.indices) {
                        if (stacked) {
                            val label = columnTitle(n + 1)
                            val line = WorkbenchArea(box.x + 5, box.y + 14 + 13 * n, box.width - 10, 13)
                            val part = minOf(width(label, Role.LABEL, 9) + 4, line.width / 3)
                            text(label, line.copy(width = part - 2), M_MUTED, Role.LABEL, 9)
                            text(cells(row)[n], line.copy(x = line.x + part, width = line.width - part), ink, right = true, exact = true)
                        } else {
                            val h = if (multiline) box.height - 14 else box.height
                            val value = cells(row)[n]
                            val cell = column(n, box.bottom - h, h)
                            text(value, cell, ink, right = true, exact = true)
                            if (unitHeader && cell.contains(x, y)) tip = row.cells[n]
                        }
                    }
                } else {
                    val end = box.right - 4
                    val valueW = when {
                        twoLines -> end - box.x - 5
                        else -> maxOf(box.width / 3, minOf(box.width * 3 / 5, valueWidthNeeded + 3))
                    }
                    val labelEnd = if (twoLines) end else end - valueW - 4
                    val bodyEm = if (!twoLines && box.width >= 480 && box.height >= 28) 12 else 10
                    text(row.name, WorkbenchArea(labelX, box.y, labelEnd - labelX, if (twoLines) 14 else box.height),
                        if (on) M_TITLE else M_MUTED, Role.ACTION, if (compact) 10 else maxOf(11, bodyEm))
                    val valueHeight = if (twoLines) box.height - 14 else box.height
                    val tint = if (row.denied != null) M_MUTED else ink
                    text(row.value, WorkbenchArea(end - valueW, box.bottom - valueHeight, valueW, valueHeight),
                        tint, em = if (bodyEm > 10 && width(row.value, Role.BODY, bodyEm) > valueW) 10 else bodyEm,
                        right = true, exact = true)
                }
                row.fill?.takeIf { !handled }?.let { fill ->
                    val start = box.x + 3
                    g.fill(start, box.bottom - 1, box.right - 2, box.bottom + 1, M_LINE)
                    if (fill > 0f) g.fill(start, box.bottom - 1, start + ((box.width - 5) * fill).toInt(), box.bottom + 1, M_ACCENT)
                }
                val choose = { select(row, docked || c.selected == row.key) }
                if (hit.height > 0) targets += Target(hit, key, choose)
            }
            track(area, c.first / columns, last, lines)

            if (noteLines > 0) {
                val foot = WorkbenchArea(inner.x + 3, area.bottom + 5, contentW - 6, noteHeight - 5)
                for (i in 0 until noteLines) letters.inkRow(g, font, note[i], foot.x, foot.y + 14 * i, M_MUTED, paragraphEm)
                if (foot.contains(x, y)) tip = footnote
            }
        }

        // The details sheet owns the whole foreground while it opens and closes.
        if (mask != null) {
            inspector = mask
            val window = overlay.moved(mask.x - overlay.x, 0)
            val clip = window != mask
            if (clip) g.enableScissor(mask.x, mask.y, mask.right, mask.bottom)
            try {
                window.glass(g, dense = true)
                if (compactOverlay) mask.seam(g, true, slide.value)
                // Animate the material, not a cropped row of glyphs or its live hit targets.
                if (clip) return tip
                val content = window.inset(pad)
                val base = if (docked) content.y else content.y + 14
                if (!docked) text(subTitle?.let { pair(section(page), it) } ?: section(page),
                    content.copy(height = 12), M_MUTED, Role.LABEL, 9)
                text(title, content.copy(y = base, height = 19), M_TITLE, Role.ACTION, titleEm)
                g.fill(content.x, base + 20, content.right, base + 21, M_LINE)
                val info = WorkbenchArea(content.x, content.y + header, content.width, content.height - header - footer)
                if (!docked) {
                    val collapse = WorkbenchArea(content.x, content.bottom - 22, minOf(content.width, 94), 22)
                    control(collapse, "inspect-back:" + page.key, ui("back_list") to {
                        closeInspector(focusDock)
                    }, enabled = drawerOpen && !slide.moving && mask.contains(collapse))
                }
                if (selected != null) {
                    val detail = if (large) info.copy(y = info.y + 22, height = info.height - 22) else info
                    if (large) {
                        if (selected.warn) alertMark(g, info.copy(height = 20))
                        val offset = if (selected.warn) 14 else 0
                        text(selected.value, WorkbenchArea(info.x + offset, info.y, info.width - offset, 20),
                            if (selected.warn) M_WARN else M_ACCENT, Role.FIGURE, 14)
                    }
                    val count = (detail.height / 14).coerceAtLeast(1)
                    detailLimit = (detailLines - count).coerceAtLeast(0)
                    c.line = c.line.coerceIn(0, detailLimit)
                    for (k in 0 until minOf(count, detailLines - c.line)) {
                        val n = c.line + k
                        val ty = detail.y + k * 14
                        letters.inkRow(g, font, texts[n], detail.x, ty,
                            if (n == 0 && !large) if (selected.warn) M_WARN else M_ACCENT else M_TEXT, paragraphEm)
                    }
                    track(detail, c.line, detailLimit, count)
                } else {
                    detailLimit = 0
                    text(ui("reselect"), info, M_MUTED)
                }
            } finally {
                if (clip) g.disableScissor()
            }
        }
        return tip
    }

    private fun select(row: Row, expand: Boolean = true) {
        val c = cursor
        if (confirmingMode && row.key != "mode" || confirmingStop && row.key != "enable") {
            clearReview()
            invalidateRows()
        }
        c.remember(row.key, rows.indexOf(row), row.cargo)
        if (page == JOB && c.filter == 3) {
            val s = snapshot ?: return
            if (row.recipe != null) c.bindRecipe(s, row.recipe) else c.clearBinding()
            if (reviewIssue != null) invalidateRows()
        }
        c.expanded = expand
        c.reveal = false
        mainAction = null
        secondaryAction = null
    }

    fun releaseTargets() {
        mainAction = null
        secondaryAction = null
        held = null
        targets.clear()
        list = null
        inspector = null
        drawerOpen = false
        compactOverlay = false
    }

    fun cancel(keepView: Boolean = false) {
        releaseTargets()
        measured = Long.MIN_VALUE
        touch.clear()
        if (!keepView) {
            clearReview()
            dirty = true
            slide.reset()
            tabMotion.reset()
            selection.reset()
        }
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (captured || button != GLFW_MOUSE_BUTTON_LEFT) return false
        heldX = x
        heldY = y
        held = targets.lastOrNull { it.box.contains(x, y) }?.key
        return captured
    }

    // Rebind the same live row only. A transient disappearance also cancels the press;
    // otherwise a disappearing target could rearm itself before the button is released.
    fun finishPress(): Boolean {
        val key = held
        if (key != null && targets.none { it.key == key && it.box.contains(heldX, heldY) }) {
            held = null
            return true
        }
        if (!lostPress) return false
        lostPress = false
        return true
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (!captured || button != GLFW_MOUSE_BUTTON_LEFT) return false
        heldX = x
        heldY = y
        if (targets.none { it.key == held && it.box.contains(x, y) }) held = null
        return true
    }

    fun release(x: Double, y: Double, button: Int): Boolean {
        if (!captured || button != GLFW_MOUSE_BUTTON_LEFT) return false
        val target = targets.lastOrNull { it.key == held && it.box.contains(x, y) }
        held = null
        if (target != null) {
            // Do not reuse targets from a previous page, control value or collapsed drawer.
            targets.clear()
            target.click()
        }
        return true
    }

    private fun scrollBy(lines: Int) {
        val last = ((rows.size + columns - 1) / columns - visible / columns).coerceAtLeast(0)
        cursor.first = (cursor.first / columns + lines).coerceIn(0, last) * columns
        mainAction = null
        secondaryAction = null
        targets.clear()
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (delta == 0.0 || captured) return false
        val step = if (delta > 0) -1 else 1
        if (inspector?.contains(x, y) == true) {
            if (!compactOverlay || drawerOpen) cursor.line = (cursor.line + step).coerceIn(0, detailLimit)
        }
        else if (list?.contains(x, y) == true) scrollBy(step)
        else return false
        return true
    }

    private fun closeInspector(dock: MillenniumDock?) {
        if (confirmingChange) cancelReview() else cursor.expanded = false
        dock?.restore(detailReturn)
        targets.clear()
        mainAction = null
        secondaryAction = null
    }

    fun key(key: Int, dock: MillenniumDock? = null): Boolean {
        if (key == GLFW_KEY_ESCAPE && (confirmingChange || drawerOpen)) {
            closeInspector(dock)
            return true
        }
        // Shell dispatches a focused button before the row shortcut. An unfocused second
        // Space on the selected row is not an explicit confirmation, even inside a drawer.
        if (key == GLFW_KEY_SPACE && confirmingChange) return true
        if (dirty || captured || list == null && !compactOverlay) return false
        val c = cursor
        if (compactOverlay) {
            if (!drawerOpen || !layerStable) return true
            when (key) {
                GLFW_KEY_UP, GLFW_KEY_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> {
                    val step = when (key) { GLFW_KEY_UP -> -1; GLFW_KEY_DOWN -> 1; GLFW_KEY_PAGE_UP -> -4; else -> 4 }
                    c.line = (c.line + step).coerceIn(0, detailLimit)
                }
                GLFW_KEY_HOME -> c.line = 0
                GLFW_KEY_END -> c.line = detailLimit
                GLFW_KEY_SPACE -> if (!c.lost) {
                    val invoke = mainAction?.run ?: return true
                    mainAction = null
                    secondaryAction = null
                    invoke()
                }
            }
            return true
        }
        when (key) {
            GLFW_KEY_ESCAPE -> {
                if (page == JOB && c.filter in 1..2) {
                    jobTab(c.origin ?: return false)
                } else return false
            }
            GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> {
                val step = if (key == GLFW_KEY_PAGE_UP) -1 else 1
                if (inspector != null && c.expanded && detailLimit > 0) c.line = (c.line + step * 4).coerceIn(0, detailLimit)
                else if (!compactOverlay && !drawerOpen) scrollBy(step * visible / columns)
            }
            GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_DOWN, GLFW_KEY_HOME, GLFW_KEY_END,
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> {
                if (rows.isEmpty()) return false
                val current = if (page == IO) c.visibleIndex(page, rows) else c.explicitIndex(rows)
                val index = when {
                    key == GLFW_KEY_HOME -> 0
                    key == GLFW_KEY_END -> rows.lastIndex
                    current < 0 -> c.first
                    key == GLFW_KEY_UP -> (current - columns).coerceAtLeast(0)
                    key == GLFW_KEY_DOWN -> (current + columns).coerceAtMost(rows.lastIndex)
                    key == GLFW_KEY_LEFT -> (current - 1).coerceAtLeast(0)
                    key == GLFW_KEY_RIGHT -> (current + 1).coerceAtMost(rows.lastIndex)
                    else -> current
                }
                if (index == current && (key == GLFW_KEY_UP || key == GLFW_KEY_DOWN || key == GLFW_KEY_HOME || key == GLFW_KEY_END) &&
                    c.expanded && index in c.first until c.first + visible) return true
                val row = rows[index]
                if (key == GLFW_KEY_SPACE && current >= 0 && !c.lost) {
                    if (inspector == null && current !in c.first until c.first + visible) {
                        c.ensureVisible(current, columns, visible)
                        targets.clear()
                        return true
                    }
                    // Before an explicit selection the dock shows a general task, but Space acts
                    // on the very same visible port as the row focus and never on a hidden hatch.
                    val invoke = if (page == IO && c.selected == null || row.action?.fixedInDock() == true)
                        row.action?.second?.takeIf { row.denied == null } else mainAction?.run
                    mainAction = null
                    secondaryAction = null
                    invoke?.invoke()
                } else {
                    val enter = key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER
                    select(row, enter || drawerOpen || inspector != null && !compactOverlay)
                    c.ensureVisible(index, columns, visible)
                }
            }
            else -> return false
        }
        targets.clear()
        return true
    }
}
