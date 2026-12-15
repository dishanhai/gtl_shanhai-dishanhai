package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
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
import net.minecraft.network.chat.HoverEvent
import net.minecraft.util.FormattedCharSequence
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraftforge.fluids.FluidStack
import org.lwjgl.glfw.GLFW.*
import kotlin.math.abs

private const val PREFIX = "gt_shanhai.millennium.ui."
private fun ui(key: String, vararg args: Any) = Component.translatable(PREFIX + "work." + key, *args)
private fun read(key: String) = Component.translatable(PREFIX + "readings." + key)
private fun observe(key: String, vararg args: Any) = Component.translatable(PREFIX + "observation." + key, *args)
private fun section(page: MillenniumOpsPage) = Component.translatable(PREFIX + "shell.ops_" + page.key)
private fun literal(value: Any) = Component.literal(value.toString())
private fun pair(label: Component, value: Component) = ui("pair", label, value)
private fun position(pos: BlockPos) = ui("position", pos.x, pos.y, pos.z)
private fun mode(index: Int) = when (index) {
    0 -> Component.translatable("gtceu.millennium_generation")
    1 -> Component.translatable("gtceu.millennium_synthesis")
    else -> ui("unknown")
}
private fun enabled(value: Boolean) = read(if (value) "enabled" else "disabled")
private fun switchLabel(target: Boolean) = ui(if (target) "enable" else "disable")
private fun modeLabel(target: Int) = ui("switch_mode", ui(if (target == 1) "synthesis" else "generation"))
private fun quantity(value: Long, unit: String) = if (value < 0) ui("unknown") else ui(unit, value)
private fun available(s: Snapshot, amount: Long, unit: String) =
    if (s.formed()) quantity(amount, unit) else ui("na")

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
// is advice, never proof of missing stock. The complete GT message remains in the native row.
internal fun Snapshot.millenniumIdleRow(diagnose: () -> Unit): MillenniumWorkspace.Row {
    val failure = millenniumReportedFailure()
    val hint = failure ?: millenniumLookup() ?: reason() ?: ui("no_detail")
    val notes = if (failure == null) listOf(ui("check_hint"), ui("hint_note")) else listOf(ui("original_fields"))
    return MillenniumWorkspace.Row("job", ui("gt_note"), hint, notes, ui("check_idle") to diagnose,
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
    private val navigate: (MillenniumOpsPage, Int) -> Unit,
    private val command: (String, Int) -> Unit,
    private val port: (BlockPos) -> Unit,
    private val machine: MillenniumControllerMachine,
    previous: MillenniumWorkspace? = null,
) {
    internal class Cursor(var filter: Int = 0) {
        var origin: Int? = null
        var index = 0
        var lost = false
        var cargo: Pair<String, ResourceLocation>? = null
        var locate: Pair<String, ResourceLocation>? = null
        var direction = 0
        var selected: String? = null
        var recipe: ResourceLocation? = null
        var first = 0
        var line = 0
        var expanded = false
        var reveal = false
        private var parkedFirst: Int? = null
        private var previousVisible = 0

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

        fun reset(key: String? = null, expand: Boolean = false) {
            selected = key
            cargo = null
            locate = null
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
            if (selected == null || rows.isEmpty()) return
            var found = rows.indexOfFirst { it.key == selected && (cargo == null || it.cargo == cargo) }
            if (found < 0 && cargo != null && byMaterial) found = rows.indexOfFirst { it.cargo == cargo }
            if (found >= 0) {
                if (index != found) reveal = true
                index = found
                selected = rows[found].key
                cargo = rows[found].cargo
            } else if (complete) {
                val nearest = index.coerceIn(rows.indices)
                val row = rows[nearest]
                remember(row.key, nearest, row.cargo)
                if (row.recipe != null) recipe = row.recipe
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
        val denied: Component? = null, val disabledLabel: Component? = null
    )
    private class Target(val box: WorkbenchArea, val key: String, val click: () -> Unit)

    // During a handoff each visible page owns only its own drawing/target list. The cursor
    // book remains singular so a cross-link still lands on the exact material it requested.
    private val cursors: Array<Cursor> = previous?.cursors ?: Array(MillenniumOpsPage.entries.size) { Cursor() }
    private val jobCursors: Array<Cursor> = previous?.jobCursors ?: Array(4) { if (it == 0) cursors[JOB.ordinal] else Cursor(it) }

    fun resume(parked: MillenniumWorkspace?): MillenniumWorkspace {
        if (parked == null) return MillenniumWorkspace(navigate, command, port, machine, this)
            .also { it.nativeReadings = nativeReadings }
        // A cross-link can change the shared cursor while its previous sheet is still leaving.
        // Rebuild rows and commands even if telemetry itself has not changed on a quick reversal.
        parked.dirty = true
        parked.dense = dense
        parked.preferredDetails = preferredDetails
        return parked
    }

    private var page = OVERVIEW
    private val cursor get() = cursors[page.ordinal]
    private var rows = emptyList<Row>()
    private var filters = emptyList<String>()
    private val targets = mutableListOf<Target>()
    private var held: String? = null
    val captured get() = held != null
    private var list: WorkbenchArea? = null
    private var batchGap: WorkbenchArea? = null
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
    var observationZoom = 1f
    var nativeReadings: MillenniumReadings? = null
    private var nativePreview: List<FormattedCharSequence>? = null
    private var nativeWidth = 0
    private var nativeMetrics = Long.MIN_VALUE
    private var sheetBounds: WorkbenchArea? = null
    val readingBottom get() = maxOf(sheetBounds?.bottom ?: 0, inspector?.bottom ?: 0)
    private var evidence: MillenniumDiagnostics? = null
    private val overviewBounds = mutableListOf<WorkbenchArea>()
    private var auxiliary: String? = null
    private var sharedUnit: String? = null
    private var footnote: Component? = null
    private var switchRow: Row? = null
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
    private var measured = Long.MIN_VALUE
    private var headersHaveUnits = false
    private var cellWidthNeeded = 0
    private var valueWidthNeeded = 0

    private fun go(page: MillenniumOpsPage): Action = section(page) to { navigate(page, -1) }
    private fun part(index: Int): Action = ui("locate") to { navigate(OBSERVATION, index) }

    // No input from a retired sheet can act between a route change and the next frame.
    private fun invalidateRows() {
        dirty = true
        cancel(keepView = true)
    }

    private fun group(index: Int, selected: String? = null, expand: Boolean = false) {
        cursor.filter = index
        cursor.reset(selected, expand)
        invalidateRows()
    }

    private fun jobTab(index: Int, recipe: ResourceLocation? = cursor.recipe) {
        val c = jobCursors[index]
        c.origin = if (index !in 1..2 || page != JOB) null else when (cursor.filter) {
            0, 3 -> cursor.filter
            else -> cursor.origin
        }
        if (index in 1..2 && recipe != c.recipe) {
            c.reset()
            c.recipe = recipe
        }
        cursors[JOB.ordinal] = c
        invalidateRows()
    }

    private fun switchTab(index: Int) {
        when {
            page == JOB -> jobTab(index)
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
        navigate(domain, -1)
    }

    private fun inspectPort(p: Port): Action = ui("port_info") to {
        openAt(IO, 0, portKey(p))
    }

    private fun portKey(p: Port) = "port:" + p.pos().asLong() + ":" + p.id()
    private fun slotKey(p: Port, slot: Slot) =
        portKey(p) + ":" + slot.kind() + ":" + slot.output() + ":" + slot.index()

    private fun phase(s: Snapshot) = read(if (s.formed()) s.phase() else "unavailable")
    private fun problem(s: Snapshot): Component? = when (val issue = s.millenniumAttention()) {
        null -> s.millenniumReportedFailure()
        "failed_at" -> s.failedPos()?.let { ui(issue, position(it)) }
        "waiting" -> s.millenniumReportedFailure() ?: read(issue)
        "unformed" -> read(issue)
        else -> ui(issue)
    }

    // Match the controller's aggregate voltage, not the tier of an individual hatch.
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
            add(pair(ui("paid_progress"), ui("progress", job.progress(), job.duration())))
            if (job.progress() >= job.duration()) add(ui("finish_note"))
        }
        add(pair(ui("recipe_id"), literal(job.id())))
        add(pair(ui(if (job.progress() < 0) "recipe_mode" else "batch_mode"), mode(job.mode())))
        add(pair(ui("duration"), quantity(job.duration().toLong(), "ticks")))
        if (job.eut() > 0) add(pair(ui("rated_output"), quantity(job.eut(), "eut")))
        for (entry in job.inputs()) add(ui("ingredient", material(entry.id(), entry.kind()), quantity(entry.amount(), entry.kind())))
        for (entry in job.outputs()) add(ui("product", material(entry.id(), entry.kind()), quantity(entry.amount(), entry.kind())))
    }

    private fun portInfo(p: Port): List<Component> = buildList {
        add(literal(p.id()))
        add(position(p.pos()))
        add(pair(ui("facing"), ui(p.facing().serializedName)))
        if (p.tier() >= 0) add(pair(ui("tier"), literal(p.tier())))
        p.roles().forEach { add(ui(it)) }
        if ("energy_out" in p.roles()) {
            add(pair(ui("voltage"), quantity(p.voltage(), "volts")))
            add(pair(ui("amps"), quantity(p.amperage(), "amps_unit")))
            add(pair(ui("buffer"), quantity(p.stored(), "eu")))
            add(pair(ui("capacity"), quantity(p.capacity(), "eu")))
        }
    }

    private fun buildRows(s: Snapshot, data: MillenniumDiagnostics, switch: Boolean, modes: Boolean,
                          directions: Boolean, pending: Boolean): List<Row> = buildList {
        val c = cursor
        val job = s.job()
        val ports = data.ports
        val warning = problem(s)
        val toggle: Action? = if (!switch || !s.canControl() || pending) null else
            switchLabel(!s.enabled()) to { command("enable", if (s.enabled()) 0 else 1) }
        val changeMode: Action? = if (!modes || !s.canControl() || pending || s.mode() !in 0..1) null else
            modeLabel(1 - s.mode()) to { command("mode", 1 - s.mode()) }
        val pos = position(machine.pos)
        val face = ui(machine.frontFacing.serializedName)
        val location = listOf(pos, pair(ui("facing"), face))
        val formed = read(if (s.formed()) "formed" else "unformed")
        val current = phase(s)
        val avail = available(s, s.available(), "cwu")
        val capacity = available(s, s.capacity(), "cwu")
        val limit = available(s, s.maxVoltage(), "eut")
        val tier = if (s.formed()) voltageTier(s.maxVoltage()) else ui("na")
        val supply = if (!s.formed()) ui("na") else if (s.available() < 0 || s.capacity() < 0) ui("unknown")
            else ui("budget_pair", s.available(), s.capacity())
        val inputs = data.inputs
        val outputs = data.outputs
        val ioCount = if (s.formed()) ui("port_counts", inputs, outputs) else ui("na")
        fun portCount(count: Int) = if (s.formed()) literal(count) else ui("na")
        val card = job?.let { jobInfo(it) }.orEmpty()
        val ratio = job?.let { millenniumRatio(it.progress().toLong(), it.duration().toLong()) }
        val batch = job?.let(::jobLabel) ?: ui("no_batch")
        // Integer truncation avoids reporting 100% before the last tick. Status remains server-owned.
        val amount = when {
            job == null -> current
            job.progress() < 0 || job.duration() <= 0 -> ui("unknown")
            else -> pair(current, ui("percent", minOf(job.progress(), job.duration()) * 100L / job.duration()))
        }
        val missing = s.failedPos()
        val origin = machine.pos.y
        val level = machine.level
        val range = if (level != null) {
            val low = level.minBuildHeight + Geometry.SWEEP_RADIUS
            val high = level.maxBuildHeight - 1 - Geometry.SWEEP_RADIUS
            if (low <= high) Component.translatable(PREFIX + "diagnostics.range", origin, low, high)
            else Component.translatable(PREFIX + "diagnostics.shallow")
        } else ui("unknown")
        val next = if (job != null && job.mode() != s.mode())
            listOf(Component.translatable("gt_shanhai.multiblock.millennium_stars.next_mode")) else emptyList()
        fun blocked(action: Action?): Component? = when {
            action != null -> null
            pending -> ui("pending")
            !s.canControl() -> ui("readonly")
            else -> ui("unavailable")
        }
        val modeDetail = next + ui("mode_note")
        val modeRow = Row("mode", ui("mode"), mode(s.mode()), modeDetail, changeMode,
            denied = blocked(changeMode), disabledLabel = if (s.mode() in 0..1)
                modeLabel(1 - s.mode()) else ui("mode"))
        val onOff = Row("enable", read("switch"), enabled(s.enabled()),
            listOf(ui("switch_note"), pair(read("operation"), current)), toggle,
            denied = blocked(toggle), disabledLabel = switchLabel(!s.enabled()))
        // GT's full lookup, lock and maximum recipe tier live on the native panel; preserve its glyphs.
        val report: Action = read("report") to { command("report", 0) }
        val gt = Row("gt", ui("lookup_lock"), read("report"), listOfNotNull(s.reason(), ui("original_fields")), report)
        val recipeTier = Row("recipe_tier", ui("recipe_tier"), read("report"),
            listOf(ui("original_fields")), report)
        val maximum = Row("limit", ui("power_limit"), limit,
            listOf(pair(ui("machine_tier"), tier), ui("limit_note"), ui("original_fields")), report)
        val sockets = Component.translatable("gt_shanhai.multiblock.millennium_stars.ports")
        filters = emptyList()
        primary = null
        footnote = null
        switchRow = null
        sharedUnit = null
        banner = section(page)
        when (page) {
            OVERVIEW -> {
                switchRow = onOff
                val reason = warning ?: s.reason() ?: if (s.phase() == "waiting") read("no_reason") else current
                primary = ui(when {
                    !s.formed() -> "check_frame"
                    s.phase() == "waiting" || warning != null -> "check_reason"
                    s.phase() == "idle" && s.enabled() -> "check_idle"
                    else -> "view_diagnostics"
                }) to { navigate(DIAGNOSTICS, -1) }
                add(Row("attention", if (s.reason() == null && warning == null) read("operation") else
                    ui(if (warning == null) "gt_note" else "reason"), reason, action = go(DIAGNOSTICS),
                    warn = warning != null))
                add(Row("mode", ui("mode"), mode(s.mode()), action = go(CONTROL)))
                add(Row("job", ui("batch"), batch, card + next, go(JOB), fill = ratio))
                add(Row("power", ui("power_limit"), limit, action = go(RESOURCES)))
                add(Row("budget", ui("budget_scope"), supply, action = go(RESOURCES)))
                add(Row("shared", read("shared"), quantity(MillenniumControllerMachine.CWU_PER_TICK.toLong(), "cwu"),
                    listOf(ui("compute_note")), go(RESOURCES)))
                add(Row("io", section(IO), ioCount, action = go(IO)))
                add(Row("front", ui("front"), ui("front_face", face), action = ui("front_open") to {
                    openAt(STRUCTURE, if (s.formed()) 2 else 4)
                }))
            }
            JOB -> {
                filters = listOf("batch", "inputs", "outputs", "catalog")
                primary = if (c.filter in 1..2) ui("catalog") to { jobTab(3) } else go(DIAGNOSTICS)

                val target = s.millenniumTarget(c.filter, c.recipe)
                banner = when {
                    c.filter == 3 -> pair(ui("mode"), mode(s.mode()))
                    c.filter in 1..2 && c.recipe != null && !s.detailed() -> read("pending")
                    c.filter in 1..2 && c.recipe != null && target == null -> ui(if (s.complete()) "removed" else "partial")
                    c.filter in 1..2 && target != null -> ui("preview", jobLabel(target), mode(target.mode()))
                    job == null -> ui("no_batch")
                    else -> ui("batch_line", batch, amount)
                }
                if (c.filter == 3) footnote = ui("catalog_note")
                when (c.filter) {
                    0 -> {
                        val idle = s.millenniumEmptyIdle()
                        if (idle) add(s.millenniumIdleRow { navigate(DIAGNOSTICS, -1) })
                        else add(Row("job", batch, amount, card + next, go(DIAGNOSTICS), fill = ratio))
                        if (job != null && job.progress() >= 0 && job.duration() > 0)
                            add(Row("paid", ui("paid_progress"), ui("progress", job.progress(), job.duration()), card, go(DIAGNOSTICS)))
                        add(modeRow)
                        add(maximum)
                        add(gt)
                        if (job != null) {
                            add(Row("active_mode", ui("batch_mode"), mode(job.mode()), card))
                            if (job.eut() > 0) add(Row("output", ui("rated_output"), quantity(job.eut(), "eut"),
                                listOf(pair(ui("power_limit"), limit), ui("limit_note")), go(RESOURCES)))
                            add(Row("input", ui("inputs"), literal(job.inputs().size), card,
                                ui("compare") to { jobTab(1, null) }))
                            add(Row("result", ui("outputs"), literal(job.outputs().size), card,
                                ui("view_output") to { jobTab(2, null) }))
                        }
                        if (!idle && warning != null) add(Row("reason", ui("reason"), warning, action = go(DIAGNOSTICS), warn = true))
                    }
                    1, 2 -> if (target != null) {
                        val outgoing = c.filter == 2
                        val streams = (if (outgoing) target.outputs() else target.inputs()).millenniumGrouped()
                        sharedUnit = if (!outgoing) streams.map { it.kind() }.distinct().singleOrNull() else null
                        footnote = ui(if (outgoing) "outputs_note" else "stock_scope")
                        for ((i, flow) in streams.withIndex()) {
                            val kind = flow.kind()
                            val id = flow.id()
                            val name = material(id, kind)
                            val need = quantity(flow.amount(), kind)
                            val available = if (outgoing) -1L else data.stock(flow)
                            val stock = quantity(available, kind)
                            val gap = millenniumNextDeficit(flow.amount(), available)
                            val role = kind + if (outgoing) "_out" else "_in"
                            val source = ui(role)
                            val matches = data.matches(kind, outgoing, id)
                            val info = buildList<Component> {
                                add(pair(ui("source"), source))
                                add(pair(ui(if (outgoing) "planned" else "need"), need))
                                if (!outgoing) {
                                    add(pair(ui("stock"), stock))
                                    add(pair(ui("supply_gap"), quantity(gap ?: -1L, kind)))
                                    add(if (s.canControl()) ui("stock_note") else ui("readonly"))
                                } else add(ui("outputs_note"))
                                for ((p, count) in matches) {
                                    if (count != null) add(ui("stock_at", position(p.pos()), quantity(count, kind)))
                                    else add(pair(ui("role_only"), position(p.pos())))
                                }
                                add(ui("source_note"))
                                add(literal(id))
                                add(pair(ui("recipe_id"), literal(target.id())))
                            }
                            val locate: Action = ui("port_info") to {
                                val io = cursors[IO.ordinal]
                                io.reset(matches.firstOrNull()?.let { portKey(it.first) })
                                io.filter = 0
                                io.direction = if (outgoing) 2 else 1
                                io.locate = kind to id
                                invalidateRows()
                                navigate(IO, -1)
                            }
                            add(Row("flow:" + target.id() + ":" + c.filter + ":" + i, name, need, info, locate,
                                cells = if (outgoing) listOf(need, source) else listOf(need, stock, quantity(gap ?: -1L, kind)),
                                numbers = if (sharedUnit != null)
                                    listOf(flow.amount(), available, gap ?: -1L).map { if (it < 0) ui("unknown") else literal(it) }
                                    else emptyList(), cargo = kind to id))
                        }
                        if (outgoing && target.eut() > 0) add(Row("eu", ui("rated_output"), quantity(target.eut(), "eut"),
                            listOf(literal(target.id())), go(RESOURCES), cells = listOf(quantity(target.eut(), "eut"), ui("energy_out"))))
                    }
                    else -> for (recipe in s.recipes()) {
                        val id = recipe.id()
                        add(Row("catalog:" + id, jobLabel(recipe), mode(recipe.mode()), jobInfo(recipe),
                            ui("compare") to { jobTab(1, id) }, recipe = id))
                    }
                }
            }
            RESOURCES -> {
                filters = listOf("compute", "power", "sources")
                primary = go(DIAGNOSTICS)
                val transmitters = ports.filter { "transmitter" in it.roles() }
                val generators = ports.filter { "energy_out" in it.roles() }
                val budget = Component.translatable(PREFIX + "diagnostics.shared", MillenniumControllerMachine.CWU_PER_TICK)
                banner = when (c.filter) {
                    0 -> budget
                    1 -> ui("power_note")
                    else -> ui("sources_note")
                }
                if (c.filter == 0) {
                    val occupied = if (s.capacity() >= s.available() && s.available() >= 0)
                        s.capacity() - s.available() else -1L
                    val rated = quantity(MillenniumControllerMachine.CWU_PER_TICK.toLong(), "cwu")
                    add(Row("supply", ui("budget_scope"), supply,
                        listOf(pair(ui("available"), avail), pair(ui("capacity"), capacity), ui("compute_note")),
                        go(DIAGNOSTICS), fill = millenniumRatio(s.available(), s.capacity()),
                        cells = listOf(supply, ui("synchronized"))))
                    add(Row("rated", read("shared"), rated, listOf(budget, ui("compute_note")), go(JOB),
                        cells = listOf(rated, ui("on_progress"))))
                    add(Row("limit", maximum.name, limit, maximum.extra, report, cells = listOf(limit, ui("ceiling"))))
                    add(Row("recipe_tier", recipeTier.name, recipeTier.value, recipeTier.extra, report,
                        cells = listOf(recipeTier.value, ui("ceiling"))))
                    val used = available(s, occupied, "cwu")
                    add(Row("occupied", ui("occupied"), used, listOf(ui("occupied_note")),
                        fill = millenniumRatio(occupied, s.capacity()), cells = listOf(used, ui("difference"))))
                    add(Row("transmitters", ui("transmitter"), portCount(transmitters.size), transmitters.map { position(it.pos()) },
                        ui("sources") to { group(2) }, cells = listOf(portCount(transmitters.size), ui("ports"))))
                } else if (c.filter == 1) {
                    add(Row("power", ui("rated_output"), if (job != null && job.eut() > 0) quantity(job.eut(), "eut")
                        else ui("na"), card, go(JOB)))
                    add(maximum)
                    add(recipeTier)
                    add(Row("max", ui("max_voltage"), available(s, s.maxVoltage(), "volts"),
                        listOf(ui("voltage_note")), go(DIAGNOSTICS)))
                    add(Row("tier", ui("machine_tier"), tier,
                        listOf(pair(ui("max_voltage"), available(s, s.maxVoltage(), "volts")), ui("limit_note")), report))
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
                banner = if (s.detailed() && !s.complete()) ui("partial") else ioCount
                primary = go(DIAGNOSTICS)
                fun openPort(p: Port): Action? {
                    if (!s.canControl() || !p.accessible() || pending) return null
                    return ui("open_inventory") to {
                        auxiliary = portKey(p)
                        port(p.pos())
                    }
                }
                fun portBlocked(p: Port, action: Action?) =
                    if (s.canControl() && !p.accessible()) ui("view_only") else blocked(action)
                val locating = c.locate
                if (locating != null && c.filter == 0) {
                    val (kind, id) = locating
                    val outgoing = c.direction == 2
                    val name = material(id, kind)
                    val source = ui(kind + if (outgoing) "_out" else "_in")
                    banner = ui("preview", name, source)
                    footnote = ui("source_note")
                    val matches = data.matches(kind, outgoing, id)
                    for ((p, count) in matches) {
                        val role = ui(if (count == null) "role_only" else "held")
                        val amount = if (count == null) ui("unverified") else quantity(count, kind)
                        val info = listOf(pair(ui("material"), name), literal(id), pair(ui("source"), source),
                            pair(ui("stock"), amount), ui("source_note")) + portInfo(p)
                        val open = openPort(p)
                        add(Row(portKey(p), role, amount, info, open,
                            cells = listOf(position(p.pos()), amount), cargo = locating,
                            denied = portBlocked(p, open), disabledLabel = ui("open_inventory")))
                    }
                } else if (c.filter == 3) {
                    val cause = s.reason() ?: if (s.phase() == "waiting") ui("no_detail") else null
                    if (cause != null) add(Row("blocked", ui("gt_note"), cause, action = go(DIAGNOSTICS),
                        warn = s.phase() == "waiting" || s.millenniumReportedFailure() != null))
                    fun gaps(recipe: Job, paid: Boolean) {
                        for ((i, flow) in recipe.inputs().millenniumGrouped().withIndex()) {
                            val available = data.stock(flow)
                            val gap = millenniumNextDeficit(flow.amount(), available) ?: continue
                            if (gap == 0L) continue
                            val kind = flow.kind()
                            val label = ui(if (paid) "next_batch" else "candidate")
                            val detail = listOf(pair(label, jobLabel(recipe)), literal(recipe.id()),
                                pair(ui("need"), quantity(flow.amount(), kind)),
                                pair(ui("stock"), quantity(available, kind)),
                                ui(if (paid) "stock_note" else "candidate_note"))
                            add(Row("gap:" + paid + ":" + recipe.id() + ":" + i, pair(label, material(flow.id(), kind)),
                                pair(ui("deficit"), quantity(gap, kind)), detail, ui("compare") to {
                                    jobTab(1, if (paid) null else recipe.id())
                                    jobCursors[1].reset("flow:" + recipe.id() + ":1:" + i, true)
                                    jobCursors[1].cargo = kind to flow.id()
                                    navigate(JOB, -1)
                                }))
                        }
                    }
                    if (job != null) gaps(job, true)
                    for (recipe in s.recipes()) if (recipe.mode() >= 0 && recipe.mode() == s.mode() && recipe.id() != job?.id())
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
                    banner = if (!s.complete()) ui("partial") else ui("compare_note")
                } else for (p in ports) {
                    if (c.direction == 1 && p.roles().none { it.endsWith("_in") }) continue
                    if (c.direction == 2 && p.roles().none { it.endsWith("_out") || it == "transmitter" }) continue
                    val key = portKey(p)
                    val name = material(p.id(), "item")
                    val open = openPort(p)
                    val slots = data.slots(p)
                    if (c.filter == 0) {
                        val info = if (slots.isNotEmpty()) portInfo(p) + ui("slots_count", slots.size) else portInfo(p)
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
                            pair(ui("capacity"), quantity(slot.capacity(), kind))) + listOfNotNull(id?.let(::literal),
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
                banner = ui("overview", pos, face)
                primary = go(IO)
                if (c.filter == 0 || c.filter == 3) {
                    if (c.filter == 0) {
                        add(Row("anchor", ui("controller"), pos, location + range, go(DIAGNOSTICS)))
                        add(Row("facing", ui("facing"), face, location, go(CONTROL)))
                        add(Row("envelope", ui("height"), range, listOf(range), go(DIAGNOSTICS)))
                        val faceCount = (0..8).count { i -> i != 4 && ports.any {
                            it.pos() == millenniumSocket(machine.pos, machine.frontFacing, i)
                        } }
                        add(Row("ports", ui("face_count"), portCount(faceCount),
                            listOf(ioCount, sockets),
                            ui("port_info") to { group(2) }))
                        add(Row("io", section(IO), ioCount, listOf(ui("count_note")), go(IO)))
                    }
                    if (!s.formed() || c.filter == 0)
                        add(Row("formed", ui("formed"), formed, location + range, go(DIAGNOSTICS), !s.formed()))
                    if (s.unloaded()) add(Row("unloaded", ui("chunks"), ui("unloaded"), action = go(DIAGNOSTICS), warn = true))
                    if (missing != null) add(Row("gap", ui("failed"), position(missing), listOf(range), go(DIAGNOSTICS), true))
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
                            installed != null -> add(Row("dock:" + installed.pos().asLong(),
                                ui(installed.roles().firstOrNull() ?: "other"), position(installed.pos()),
                                listOf(material(installed.id(), "item")) + portInfo(installed), inspectPort(installed)))
                            else -> add(Row("unseen:" + i, ui("not_observed"), ui("unknown"), listOf(sockets), go(IO)))
                        }
                    }
                }
            }
            DIAGNOSTICS -> {
                filters = listOf("conditions", "issues")
                val lookup = s.millenniumLookup()
                banner = warning ?: lookup ?: ui("diagnosis_note")
                footnote = ui("advice_note")
                fun check(key: String, label: Component, actual: Component, required: Component,
                          action: Action, alert: Boolean = false, info: List<Component> = emptyList(),
                          review: Boolean = alert) {
                    if (!review && c.filter != 0) return
                    val result = if (alert) "check" else if (review) "review" else "fact"
                    add(Row(key, label, actual, listOf(pair(ui("requirements"), required)) + info, action, alert,
                        cells = listOf(actual, required, ui(result))))
                }
                val frame: Action = section(STRUCTURE) to { openAt(STRUCTURE, 0, when {
                    s.unloaded() -> "unloaded"
                    missing != null -> "gap"
                    else -> "formed"
                }) }
                val settings: Action = section(CONTROL) to { openAt(CONTROL, 0, "enable") }
                val power: Action = section(RESOURCES) to { openAt(RESOURCES, 1, "limit") }
                val compare: Action = ui("check_io") to { openAt(IO, 3) }
                val waiting = s.phase() == "waiting"
                val rejection = s.millenniumReportedFailure()
                val catalog: Action = ui("view_catalog") to {
                    jobTab(3)
                    navigate(JOB, -1)
                }
                check("lookup", ui("lookup"), lookup ?: read("report"), ui("gt_source"), report,
                    info = listOfNotNull(s.reason(), ui("hint_note")), review = lookup != null)
                check("lock", ui("lock"), read("report"), ui("gt_source"), report, info = listOf(ui("original_fields")))
                check("recipe_mode", ui("mode"), mode(s.mode()), ui("selection"), catalog, info = next + ui("mode_note"))
                check("batch", ui("batch"), batch, ui("server"), go(JOB), info = card)
                check("frame", ui("formed"), formed, read("formed"), frame, !s.formed(), location + range)
                if (s.unloaded()) check("chunks", ui("chunks"), ui("unloaded"), ui("loaded"), frame, true, location)
                if (missing != null) check("gap", ui("failed"), position(missing), ui("match"), frame, true, location + range)
                check("enable", read("switch"), enabled(s.enabled()), enabled(true), settings,
                    info = onOff.extra, review = !s.enabled())
                check("operation", read("operation"), current, ui("server"), go(JOB), waiting,
                    listOfNotNull(pair(ui("mode"), mode(s.mode())), job?.let { pair(ui("batch_mode"), mode(it.mode())) },
                        s.reason()?.let { pair(ui("gt_note"), it) }) + next, waiting || s.phase() == "pending")
                if (rejection != null)
                    check("reason", ui("reason"), rejection, read("report"), report,
                        alert = true, info = listOfNotNull(s.reason()))
                else if (s.reason() != null || waiting)
                    check("reason", ui("gt_note"), s.reason() ?: ui("no_detail"), read("report"), report,
                        info = listOf(ui("hint_note")), review = waiting)
                if (job != null && job.eut() > 0) {
                    check("voltage", ui("power_limit"), limit, quantity(job.eut(), "eut"), power,
                        s.millenniumPowerShortfall(), listOf(pair(ui("batch_mode"), mode(job.mode())), ui("voltage_note")) +
                            if (job.progress() >= job.duration()) listOf(ui("finish_note")) else emptyList())
                }
                check("io", ui("ports"), ioCount, ui("per_recipe"), compare, info = listOf(ui("compare_note")))
                if (!s.complete() && s.detailed())
                    check("partial", ui("details"), ui("partial"), ui("server"), report, review = true)
                if (s.formed() && s.enabled() && (waiting || s.phase() == "idle"))
                    check("advice", ui("advice"), ui("check_hint"), ui("not_verdict"), catalog,
                        info = listOf(ui("hint_note")), review = true)
                primary = when {
                    !s.formed() || s.unloaded() -> frame
                    !s.enabled() -> settings
                    s.millenniumPowerShortfall() -> power
                    waiting -> report
                    else -> catalog
                }
            }
            CONTROL -> {
                filters = listOf("machine", "terminal")
                if (c.filter == 0) {
                    banner = when {
                        !s.canControl() -> ui("readonly")
                        else -> ui("switch_note")
                    }
                    add(onOff)
                    add(modeRow)
                    add(Row("actual", read("operation"), current, listOfNotNull(s.reason()), go(DIAGNOSTICS)))
                    add(Row("active", ui("batch_mode"), if (job == null) ui("no_batch") else mode(job.mode()), card + next, go(JOB)))
                    val configure: Action? = if (directions && s.canControl() && !pending)
                        ui("directions") to { auxiliary = "direction"; command("directions", 0) } else null
                    add(Row("direction", ui("facing"), face, location, configure,
                        denied = blocked(configure), disabledLabel = ui("directions")))
                    val native = Component.translatable(PREFIX + "shell.panel")
                    add(Row("native", native, ui("controller"), location, native to { command("panel", 0) }))
                    primary = go(DIAGNOSTICS)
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
                        action = if (config) ui("cycle_sky") to { command("sky", 0) } else null,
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
        val key = c.intentPrefix(page)
        fun intent(row: Row?, fallback: Action? = null): MillenniumDockAction? {
            val action = row?.action ?: if (row?.disabledLabel == null) fallback else null
            val label = action?.first ?: row?.disabledLabel ?: return null
            val target = when (row?.key) {
                "enable" -> !s.enabled()
                "mode" -> 1 - s.mode()
                "sky" -> skyIndex
                "density" -> dense
                "details" -> preferredDetails
                else -> row?.cargo ?: row?.recipe ?: label.string
            }
            val reason = if (c.lost) ui("reselect") else row?.denied
            return MillenniumDockAction(key + row?.key + ":" + target, label,
                if (reason != null) null else action?.second, reason)
        }
        mainAction = when {
            page == OVERVIEW || c.selected == null && page == DIAGNOSTICS -> intent(null, primary)
            c.selected != null && selection == null -> null
            else -> intent(selection, primary)
        }
        secondaryAction = when {
            page == OVERVIEW -> intent(switchRow)
            page == JOB && c.filter == 3 && selection?.recipe != null && !c.lost ->
                MillenniumDockAction(key + "results:" + selection.recipe, ui("view_output"),
                    { jobTab(2, selection.recipe) })
            page == JOB && c.filter in 1..2 -> {
                val origin = c.origin ?: if (c.recipe == null) 0 else 3
                MillenniumDockAction(key + "back:" + origin, ui(if (origin == 3) "back_catalog" else "back_batch"),
                    { jobTab(origin) })
            }
            page == STRUCTURE && c.filter != 1 -> intent(null, part(observationPart))
            else -> null
        }
    }

    /** Three short reading groups. Their interstices and the entire model viewport are untouched. */
    private fun overview(g: GuiGraphics, area: WorkbenchArea, letters: TerminalTypography,
                         mx: Double, my: Double, feedback: Component?): Component? {
        val font = Minecraft.getInstance().font
        var tip: Component? = null
        val tiny = area.height < 240
        val pad = if (tiny || area.width < 174 || area.height < 302) 4 else 8
        // A pending or late control readback must not replace a real failure position.
        val head = if (tiny) (if (feedback == null) 0 else 12) else if (pad == 4) 16 else 20
        val gap = if (tiny) 0 else 5
        // A compact fourth line may need both the budget and its full unit on separate baselines.
        val room = area.height - pad * 2 - head
        val h = if (tiny) minOf(room / 4, (room - 22) / 3)
            else minOf(32, (area.height - 6 * pad - 3 * head - 2 * gap) / 8)
        fun label(box: WorkbenchArea, source: Component, role: Role, em: Int, ink: Int, right: Boolean = false) {
            val size = letters.width(font, source, em, role)
            val value = if (right && size > box.width) ui("more") else source
            val width = if (value === source) size else letters.width(font, value, em, role)
            val clipped = letters.cellInk(g, font, value, box, em, ink, role, right = right, measured = width)
            if ((clipped || value !== source) && box.contains(mx, my)) tip = source
        }
        var y = area.y
        fun group(title: Component?, vararg indices: Int) {
            val box = WorkbenchArea(area.x, y, area.width, if (tiny) area.height else pad * 2 + head + indices.size * h)
            overviewBounds.add(box)
            box.glass(g)
            val body = box.inset(pad)
            if (title != null) {
                val size = letters.fittedEm(font, title, body.width, Role.ACTION, minOf(head - 2, 13))
                label(body.copy(height = head), title, Role.ACTION, size, M_TITLE)
                g.fill(body.x, body.y + head - 1, body.right, body.y + head, M_LINE)
            }
            for ((n, i) in indices.withIndex()) {
                val row = rows[i]
                val source = row.value
                val top = body.y + head + n * h
                val cell = WorkbenchArea(body.x, top, body.width, if (tiny && n == indices.lastIndex) body.bottom - top else h)
                val hot = cell.contains(mx, my)
                val key = "summary:" + row.key
                val light = touch.value(key, hot, held == key && hot)
                if (hot) cell.tab(g, true, held == key, false)
                cell.reflection(g, light)
                val warn = row.warn
                if (warn) alertMark(g, cell)
                val line = if (warn) cell.copy(x = cell.x + 15, width = cell.width - 15) else cell
                val em = if (tiny || h < 22) 10 else letters.fittedEm(font, source, line.width, Role.BODY, 12)
                val value = if (i == 1 && letters.width(font, source, em, Role.BODY) > line.width) {
                    when (snapshot?.mode()) {
                        0 -> ui("generation")
                        1 -> ui("synthesis")
                        else -> source
                    }
                } else source
                val size = letters.width(font, value, em, Role.BODY)
                val ink = if (warn) M_WARN else if (hot || i == 0) M_TITLE else M_TEXT
                val labelEm = if (tiny) 9 else 10
                val nameWidth = if (i == 0 && tiny) 0 else letters.width(font, row.name, labelEm, Role.LABEL)
                val budget = if (i == 4 && size > line.width && line.height >= 22)
                    letters.wrap(font, value, line.width) else emptyList()
                if (budget.size == 2) {
                    val first = line.y + (line.height - 21) / 2
                    letters.inkRow(g, font, budget[0], line.x, first, ink)
                    letters.inkRow(g, font, budget[1], line.x, first + 11, ink)
                } else if (nameWidth > 0 && nameWidth + size + 5 <= line.width) {
                    label(line.copy(width = nameWidth + 1), row.name, Role.LABEL, labelEm, M_MUTED)
                    label(line.copy(x = line.x + nameWidth + 4, width = line.width - nameWidth - 4),
                        value, Role.BODY, em, ink, true)
                } else if (nameWidth in 1..line.width && line.height >= 22) {
                    label(line.copy(height = 10), row.name, Role.LABEL, 9, M_MUTED)
                    label(line.copy(y = line.y + 10, height = line.height - 10), value, Role.BODY, 10, ink, true)
                } else {
                    label(line, value, Role.BODY, 10, ink, i >= 3)
                }
                if (hot) tip = pair(row.name, source)
                if (row.action != null) targets.add(Target(cell, key, row.action.second))
            }
            y = box.bottom + gap
        }
        if (tiny) group(feedback, 0, 1, 2, 4)
        else {
            group(feedback ?: ui("watch"), 0, 1, 2)
            group(ui("readings"), 3, 4, 5)
            group(ui("interfaces"), 6, 7)
        }
        return tip
    }

    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography, mx: Int, my: Int,
             page: MillenniumOpsPage, data: Snapshot?, pending: Boolean, targetEnabled: Boolean?, targetMode: Int?,
             feedback: String?, stale: Boolean, hasSwitch: Boolean, hasModes: Boolean, hasDirections: Boolean,
             lift: Int = 0, now: Long = System.nanoTime(), rail: WorkbenchArea? = null): Component? {
        val font = Minecraft.getInstance().font
        if ((snapshot !== data || dirty) && page == JOB && data?.detailed() == true && data.complete() && cursors[JOB.ordinal].filter in 1..2) {
            val id = cursors[JOB.ordinal].recipe
            if (id != null && data.recipes().none { it.id() == id }) {
                jobTab(3)
                jobCursors[3].lost = true
            }
        }
        val c = cursors[page.ordinal]
        val docked = layout.sideBySide && preferredDetails
        val batch = page == JOB && c.filter == 0
        val sheet = when {
            page == OVERVIEW -> layout.overviewInfo
            batch -> layout.batchSheet(docked, observationZoom)
            docked -> layout.table
            else -> layout.workspace
        }.moved(0, lift)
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
            nativePreview = null
            if (data != null) {
                rows = buildRows(data, requireNotNull(evidence), hasSwitch, hasModes, hasDirections, pending)
                // The catalog's highlighted default is a real choice even when its dock is used directly.
                if (page == JOB && c.filter == 3 && c.selected == null) rows.firstOrNull()?.let {
                    c.remember(it.key, 0, null)
                    c.recipe = it.recipe
                }
                if (data.detailed() || page != JOB && page != IO) c.restore(rows, page == JOB, data.complete())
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
        batchGap = null
        overviewBounds.clear()
        inspector = null
        list = null
        drawerOpen = false
        compactOverlay = false

        fun width(value: Component, role: Role = Role.BODY, em: Int = 10) = letters.width(font, value, em, role)
        fun text(source: Component, box: WorkbenchArea, color: Int = M_TEXT, role: Role = Role.BODY,
                 em: Int = 10, right: Boolean = false, center: Boolean = false, exact: Boolean = false) {
            val preferred = if (box.height < 16) em else maxOf(em, role.em(g.guiWidth(), g.guiHeight(), box.height - 4))
            val size = letters.fittedEm(font, source, box.width, role, preferred, em)
            val w = width(source, role, size)
            val disclose = exact && w > box.width
            val value = if (disclose) ui("more") else source
            val measure = if (disclose) width(value, role, size) else w
            val clipped = letters.cellInk(g, font, value, box, size, color, role, center, right, measure)
            if ((clipped || disclose) && box.contains(x, y)) tip = source
        }

        fun button(box: WorkbenchArea, key: String, action: Action, active: Boolean = false,
                   enabled: Boolean = true) {
            val hover = enabled && box.contains(x, y)
            val down = held == key && hover
            box.control(g, hover, down, active, touch.value(key, hover, down))
            text(action.first, box.inset(2), if (active || hover) M_TITLE else M_TEXT, Role.ACTION, center = true)
            if (enabled) targets.add(Target(box, key, action.second))
        }

        fun track(box: WorkbenchArea, position: Int, limit: Int, lines: Int) {
            if (limit <= 0) return
            val length = (box.height * lines / (limit + lines)).coerceAtLeast(8)
            val top = box.y + position * (box.height - length) / limit
            g.fill(box.right - 2, box.y, box.right, box.bottom, M_LINE)
            g.fill(box.right - 2, top, box.right, top + length, M_ACCENT)
            if (box.contains(x, y) && mx >= box.right - 5) tip = Component.translatable(PREFIX + "diagnostics.scroll")
        }

        val related = millenniumFeedbackRow(targetEnabled, targetMode)
        if (feedback == null || related != null) auxiliary = null
        val ordinal = if (c.selected == null) 0 else rows.indexOfFirst {
            it.key == c.selected && (c.cargo == null || it.cargo == c.cargo)
        }
        val selected = rows.getOrNull(ordinal)
        val showFeedback = when {
            related != null -> millenniumFeedbackVisible(page, c.filter, selected?.key, related)
            page == CONTROL && c.filter == 0 -> selected != null && selected.key == auxiliary
            page == IO -> auxiliary?.let { key -> selected?.key == key || selected?.key?.startsWith(key + ":") == true } == true
            else -> false
        }
        val goal = if (showFeedback) targetEnabled?.let(::enabled) ?: targetMode?.let(::mode) else null
        val status = if (showFeedback && feedback != null) ui(feedback) else null
        val controlStatus = if (status != null && goal != null) pair(status, goal) else status
        val urgent = controlStatus != null && feedback != "matched" && feedback != "pending"
        // A narrow menu can cover the first digits of a reading but leave its unit visible.
        // Suppress that card as a whole, including its hit targets. The dock keeps its real state.
        val coveredOverview = page == OVERVIEW && rail?.overlaps(sheet) == true
        if (data == null) {
            cancel()
            val slot = c.waitingSlot(page, feedback, targetEnabled, targetMode)
            if (coveredOverview) return null
            val notice = sheet.copy(height = (if (slot == null) 22 else 44) + 2 * pad)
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
                if (page == OVERVIEW) {
                    mainAction = MillenniumDockAction("overview:offline", ui("view_diagnostics"), null, full)
                    secondaryAction = slot
                } else mainAction = slot
                val statusLine = line.copy(y = line.bottom)
                val reason = requireNotNull(slot.reason)
                val brief = width(reason, Role.ACTION) > line.width
                text(if (brief) ui(requireNotNull(feedback)) else reason, statusLine,
                    if (feedback == "timeout") M_WARN else M_TEXT, Role.ACTION, center = true)
                if (brief && statusLine.contains(x, y)) tip = reason
            }
            return tip
        }

        bindDock(data, selected)
        if (coveredOverview) return null
        if (page == OVERVIEW) return overview(g, sheet, letters, x, y, controlStatus)
        val hasDetail = selected != null
        val advice = page == JOB && c.filter == 0 && selected?.key == "job" && data.millenniumEmptyIdle()
        val title = if (advice) ui("advice") else selected?.name ?: ui("removed")
        val titleEm = if (compact) 11 else 12
        val drawer = (if (batch) layout.batchDrawer(observationZoom) else layout.drawer).moved(0, lift)
        val detailWidth = drawer.width - 2 * pad
        val setting = (selected?.key == "enable" || selected?.key == "mode") &&
            ((page == CONTROL || page == JOB) && c.filter == 0)
        val large = selected != null && !setting && !advice && width(selected.value, Role.FIGURE, 14) <= detailWidth - 15
        // GT owns the shaping and updates independently. Sample at most once per telemetry revision;
        // never parse the translated glyphs. If the whole report cannot fit, G still has full pan.
        val native = if ((docked || c.expanded || slide.value > 0f) && when (selected?.key) {
                "lookup", "lock", "recipe_tier", "gt" -> true
                else -> false
            }) {
            if (nativePreview == null || nativeWidth != detailWidth || nativeMetrics != letters.metricsGeneration()) {
                nativeWidth = detailWidth
                nativeMetrics = letters.metricsGeneration()
                nativePreview = nativeReadings?.report()?.takeIf { source ->
                    font.lineHeight <= 13 && source.all { font.width(it) <= detailWidth - 6 }
                }?.toList().orEmpty()
            }
            nativePreview.orEmpty()
        } else emptyList()
        val paragraphs = if (selected != null) buildList<Component> {
            // A compact drawer covers the source row. Repeat the evidence only when it is hidden.
            if (advice && !docked) add(pair(selected.name, selected.value))
            else if (!large && !advice) add(if (setting) pair(ui("latest"), selected.value) else selected.value)
            if (goal != null) add(pair(ui("target"), goal))
            if (status != null) add(pair(ui("sync"), status))
            if (selected.denied != null && !showFeedback) add(selected.denied)
            if (width(title, Role.ACTION, titleEm) > detailWidth) add(title)
            addAll(selected.extra)
        } else emptyList()
        val paragraphEm = Role.BODY.em(g.guiWidth(), g.guiHeight(), 12)
        val texts = paragraphs.flatMap { letters.wrap(font, it, detailWidth - 6, paragraphEm) }
        val footer = if (docked) 0 else 26
        val detailLines = texts.size + native.size
        val required = 2 * pad + 24 + footer + (if (large) 22 else 0) + detailLines * 14
        val overlay = drawer.copy(height = if (docked) minOf(drawer.height, maxOf(80, required))
            else drawer.height)
        drawerOpen = !docked && c.expanded && hasDetail
        val mask = if (docked) {
            slide.reset()
            if (hasDetail) overlay else null
        } else {
            if (!hasDetail) slide.reset()
            slide.frame(drawerOpen, MillenniumGlass.reduceMotion, now)
            slide.visible(overlay, fromRight = true)
        }
        compactOverlay = !docked && mask != null
        val covered = mask?.contains(x, y) == true
        val height = if (compact) 22 else 24
        val ioFilter = page == IO && c.filter < 3
        val detailButton = !docked && selected != null
        val heading = WorkbenchArea(inner.x, inner.y + if (filters.isEmpty()) 0 else height + 3,
            inner.width - (if (ioFilter) 78 else 0) - (if (detailButton) 48 else 0),
            if (detailButton || ioFilter) 22 else if (compact) 16 else 20)
        fun headers() {
            if (filters.isNotEmpty()) {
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
                    val key = "filter:" + id
                    box.tab(g, hover, hover && held == key, i == c.filter)
                    box.reflection(g, touch.value(key, hover, hover && held == key))
                    if (i == c.filter && hover && held == key)
                        g.fill(box.x + 3, box.y + 2, box.right - 3, box.bottom - 2, 0x28d5e1ff)
                    text(ui(id), box.inset(1), if (i == c.filter || hover) M_TITLE else M_MUTED,
                        Role.ACTION, if (compact) 10 else 11, center = true)
                    if (hover) tip = ui("tab_hint", ui(id))
                    targets.add(Target(box, key) { switchTab(i) })
                }
            }
            if (ioFilter) {
                val label = when (c.direction) {
                    1 -> "only_in"
                    2 -> "only_out"
                    else -> "all_ports"
                }
                button(WorkbenchArea(heading.right + 4, heading.y, 74, 22), "direction:" + label, ui(label) to {
                    c.direction = (c.direction + 1) % 3
                    group(c.filter)
                }, c.direction != 0)
            }
            if (detailButton) {
                val box = WorkbenchArea(inner.right - 44, heading.y, 44, 22)
                button(box, "details", ui("inspect") to { select(selected) })
                if (box.contains(x, y)) tip = ui("inspect_hint")
            }
            val headline = if (c.lost) ui("removed") else controlStatus ?: banner
            if (urgent) alertMark(g, heading)
            text(headline, if (urgent) heading.copy(x = heading.x + 15, width = heading.width - 15) else heading,
                if (urgent) M_WARN else M_ACCENT, Role.ACTION, if (compact) 10 else 11)
        }
        val grid = page == IO && c.filter == 1
        val blueprint = page == STRUCTURE && (c.filter == 4 || c.filter == 2 && rows.size == 9)
        val fields = when {
            page == JOB && c.filter == 1 -> listOf("material", "need", "stock", "deficit")
            page == JOB && c.filter == 2 -> listOf("product_type", "planned", "source")
            page == DIAGNOSTICS -> listOf("condition", "actual", "requirements", "result")
            page == RESOURCES && c.filter == 0 -> listOf("field", "reading", "basis")
            page == IO && c.locate != null -> listOf("evidence", "location", "stock")
            page == IO && c.filter == 0 -> listOf("ports", "role", "location")
            page == IO && c.filter == 2 -> listOf("tanks", "slot", "stock", "capacity")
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
                if (fields.isNotEmpty() && (page != DIAGNOSTICS || row.key == "voltage" || row.key == "gap" || row.key == "io"))
                    for (cell in cells(row)) cellWidthNeeded = maxOf(cellWidthNeeded, width(cell))
            }
        }
        val multiline = fields.isNotEmpty() &&
            (inner.width < 286 && !unitHeader || cellWidthNeeded + 4 > (contentW - nameShare) / nValues)
        val stacked = multiline && cellWidthNeeded + 4 > contentW / nValues
        val names = if (multiline) 0 else nameShare
        val twoLines = fields.isEmpty() && !grid && !blueprint && valueWidthNeeded + 8 > contentW * 3 / 5
        fun column(index: Int, at: Int, rowHeight: Int): WorkbenchArea {
            val gap = contentW - names
            val left = inner.x + names + gap * index / nValues
            val right = inner.x + names + gap * (index + 1) / nValues
            return WorkbenchArea(left + 2, at, right - left - 4, rowHeight)
        }
        val head = heading.bottom + 2
        val top = head + if (fields.isNotEmpty() && !stacked) 17 else 0
        val note = footnote?.let { letters.wrap(font, it, contentW - 6, paragraphEm) }.orEmpty()
        val room = inner.bottom - top
        val noteLines = minOf(note.size, if (compact) 2 else 3, ((room - 68) / 14).coerceAtLeast(0))
        val noteHeight = if (noteLines > 0) 5 + 14 * noteLines else 0
        val remaining = (room - noteHeight).coerceAtLeast(1)
        val rowHeight = when {
            blueprint -> minOf(72, remaining / 3).coerceAtLeast(1)
            grid -> if (dense) 30 else 35
            stacked -> fields.size * 13 + 3
            multiline || twoLines -> if (dense) 30 else 34
            compact -> if (dense) 20 else 24
            else -> if (dense) 23 else 30
        }
        columns = when {
            blueprint -> 3
            grid -> maxOf(1, contentW / maxOf(54, valueWidthNeeded + 6))
            else -> 1
        }
        val total = (rows.size + columns - 1) / columns
        val lines = minOf(maxOf(1, total), maxOf(1, remaining / rowHeight))
        val area = WorkbenchArea(inner.x, top, inner.width, minOf(lines * rowHeight, remaining))
        list = area
        val surface = sheet.copy(height = area.bottom - sheet.y + noteHeight + pad)
        sheetBounds = surface
        val gap = if (batch && data.formed() && data.enabled() && !twoLines)
            layout.batchWindow(sheet.moved(0, -lift), top - lift, observationZoom)?.moved(0, lift)
                ?.takeIf { valueWidthNeeded <= inner.right - it.right - 16 } else null
        batchGap = gap
        visible = columns * lines
        val last = (total - lines).coerceAtLeast(0)
        c.fitWindow(ordinal, columns, visible, last)
        val visibleRows = minOf(rows.size - c.first, visible)
        val focus = ordinal - c.first
        if (focus in 0 until visibleRows && c.selected != null) {
            val l = inner.x + contentW * (focus % columns) / columns
            val r = inner.x + contentW * (focus % columns + 1) / columns
            selection.frame(WorkbenchArea(l, top + focus / columns * rowHeight, r - l - 1, rowHeight - 1),
                MillenniumGlass.reduceMotion, now)
        } else selection.reset()
        // Do not trigger an off-screen setting. The visible detail drawer still identifies the selection.
        if (!docked && !drawerOpen && selected != null && ordinal !in c.first until c.first + visible &&
            (c.selected != null || page == CONTROL)) {
            mainAction = mainAction?.let { MillenniumDockAction(it.id, it.label, null, ui("reselect")) }
            if (page == JOB && c.filter == 3) secondaryAction = null
        }
        // Do not paint a second layer behind the moving drawer, even in the clear margins.
        val edge = if (mask != null && !docked) (mask.x - 2).coerceAtLeast(sheet.x) else sheet.right
        if (compactOverlay) g.enableScissor(sheet.x, sheet.y, edge, sheet.bottom)
        try {
            if (gap == null) surface.glass(g, dense = true) else {
                surface.copy(height = top - surface.y - 1).glass(g, dense = true)
                val lane = surface.copy(y = top, height = surface.bottom - top)
                lane.copy(width = gap.x - surface.x).glass(g, dense = true)
                lane.copy(x = gap.right, width = surface.right - gap.right).glass(g, dense = true)
            }
            headers()
            if (head != top) {
                g.fill(inner.x, head, inner.right, head + 1, M_LINE)
                if (!multiline) text(ui(fields[0]), WorkbenchArea(inner.x + 3, head, names - 5, 17), M_MUTED, Role.LABEL, 9)
                for (i in 1 until fields.size)
                    text(columnTitle(i), column(i - 1, head, 17), M_MUTED, Role.LABEL, 9, right = true)
            }
            if (gap == null) g.fill(inner.x, top - 1, inner.right, top, M_LINE)
            if (rows.isEmpty()) {
                val state = when {
                    !data.detailed() && (page == IO || page == JOB || page == DIAGNOSTICS || page == STRUCTURE) -> read("pending")
                    !data.complete() && data.detailed() -> ui("partial")
                    !data.formed() && (page == IO || page == RESOURCES && c.filter == 2 ||
                        page == STRUCTURE && c.filter == 2) -> read("unformed")
                    page == JOB && c.filter in 1..2 && c.recipe == null && data.job() == null -> ui("choose_recipe")
                    c.filter < filters.size && (filters[c.filter] == "issues" || filters[c.filter] == "blocked") -> ui("no_issue")
                    else -> ui("no_entries")
                }
                text(state, area, M_MUTED, Role.BODY, center = true)
            }
            for (i in 0 until visibleRows) {
                val row = rows[c.first + i]
                val left = inner.x + contentW * (i % columns) / columns
                val right = inner.x + contentW * (i % columns + 1) / columns
                val box = WorkbenchArea(left, top + i / columns * rowHeight, right - left - 1, rowHeight - 1)
                val nameBox = if (gap == null) box else box.copy(width = gap.x - pad - box.x)
                val valueBox = if (gap == null) box else box.copy(x = gap.right + pad, width = box.right - gap.right - pad)
                val key = "row:" + row.key
                val on = row === selected
                val hot = !covered && (nameBox.contains(x, y) || valueBox.contains(x, y))
                val light = touch.value(key, hot, held == key && hot)
                val fill = if (selection.ready) selection.weight(box) else if (on) .34f else 0f
                val alpha = minOf(118, (fill * 65 + light * 52).toInt())
                val face = if (alpha == 0) 0 else (alpha shl 24) or if (on) 0x575fa5 else 0x506ea2
                fun line(cell: WorkbenchArea) {
                    if (face != 0) g.fill(cell.x, cell.y, cell.right, cell.bottom, face)
                    if (!grid && !blueprint) g.fill(cell.x + 3, cell.bottom, cell.right, cell.bottom + 1, 0x366c7d9a)
                }
                line(nameBox)
                if (gap != null) line(valueBox)
                nameBox.reflection(g, light)
                if (gap != null) valueBox.reflection(g, light)
                if (on) {
                    val middle = box.y + box.height / 2
                    val half = (2 + (box.height / 2 - 4) * fill).toInt()
                    g.fill(box.x, middle - half, box.x + 2, middle + half, if (c.selected == null) M_MUTED else M_ACCENT)
                }
                if (grid || blueprint) {
                    if (i % columns != 0) g.fill(box.x - 1, box.y + 2, box.x, box.bottom - 1, M_LINE)
                    if (i >= columns) g.fill(box.x + 2, box.y - 1, box.right - 1, box.y, M_LINE)
                }
                val ink = if (row.warn) M_WARN else if (on || hot) M_TITLE else M_TEXT
                val labelX = box.x + if (row.warn) 16 else 5
                if (row.warn) alertMark(g, box.copy(height = if (multiline || twoLines) 14 else box.height))
                if (blueprint) {
                    val map = c.filter == 2 && box.height >= 37
                    val cell = if (map) box.copy(height = box.height - 15) else box
                    text(row.name, cell.inset(2), if (i == 4) M_ACCENT else ink, Role.ACTION,
                        if (compact) 10 else 11, center = true)
                    if (map) text(row.value, WorkbenchArea(box.x + 2, cell.bottom, box.width - 4, 14),
                        M_MUTED, Role.LABEL, 9, center = true, exact = true)
                    if (hot) tip = pair(row.name, row.value)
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
                        gap != null -> end - valueBox.x
                        twoLines -> end - box.x - 5
                        else -> maxOf(box.width / 3, minOf(box.width * 3 / 5, valueWidthNeeded + 3))
                    }
                    val labelEnd = if (gap != null) nameBox.right - 2 else if (twoLines) end else end - valueW - 4
                    val bodyEm = if (!twoLines && box.width >= 480 && box.height >= 28) 12 else 10
                    text(row.name, WorkbenchArea(labelX, box.y, labelEnd - labelX, if (twoLines) 14 else box.height),
                        if (on) M_TITLE else M_MUTED, Role.ACTION, if (compact) 10 else maxOf(11, bodyEm))
                    val valueHeight = if (twoLines) box.height - 14 else box.height
                    val tint = if (row.denied != null) M_MUTED else ink
                    text(row.value, WorkbenchArea(end - valueW, box.bottom - valueHeight, valueW, valueHeight),
                        tint, em = if (bodyEm > 10 && width(row.value, Role.BODY, bodyEm) > valueW) 10 else bodyEm,
                        right = true, exact = true)
                }
                row.fill?.let { fill ->
                    val start = valueBox.x + 3
                    g.fill(start, box.bottom - 1, box.right - 2, box.bottom + 1, M_LINE)
                    if (fill > 0f) g.fill(start, box.bottom - 1, start + ((valueBox.width - 5) * fill).toInt(), box.bottom + 1, M_ACCENT)
                }
                val choose = { select(row, docked || c.selected == row.key) }
                targets += Target(nameBox.copy(height = rowHeight), key, choose)
                if (gap != null) targets += Target(valueBox.copy(height = rowHeight), key, choose)
            }
            track(area, c.first / columns, last, lines)

            if (noteLines > 0) {
                val foot = WorkbenchArea(inner.x + 3, area.bottom + 5, contentW - 6, noteHeight - 5)
                for (i in 0 until noteLines) letters.inkRow(g, font, note[i], foot.x, foot.y + 14 * i, M_MUTED, paragraphEm)
                if (foot.contains(x, y)) tip = footnote
            }
        } finally {
            if (compactOverlay) g.disableScissor()
        }

        // Positions and font metrics stay fixed inside the moving panel. Only the exposed strip is interactive.
        if (mask != null) {
            if (compactOverlay) {
                targets.removeAll { it.box.right > edge }
                if (x >= edge) tip = null
                list = area.copy(width = (edge - area.x).coerceAtLeast(0))
            }
            inspector = mask
            val window = overlay.moved(mask.x - overlay.x, 0)
            val clip = window != mask
            if (clip) g.enableScissor(mask.x, mask.y, mask.right, mask.bottom)
            try {
                window.glass(g, dense = true)
                if (compactOverlay) mask.seam(g, true, slide.value)
                val content = window.inset(pad)
                text(title, content.copy(height = 19), M_TITLE, Role.ACTION, titleEm)
                g.fill(content.x, content.y + 20, content.right, content.y + 21, M_LINE)
                val info = WorkbenchArea(content.x, content.y + 24, content.width, content.height - 24 - footer)
                val close = if (docked) 0 else if (content.width >= 155) 46 else 38
                if (!docked) {
                    val collapse = WorkbenchArea(content.x, content.bottom - 22, close, 22)
                    button(collapse, "collapse", ui("close") to { c.expanded = false },
                        enabled = drawerOpen && mask.contains(collapse))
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
                        if (n < native.size) {
                            val raw = native[n]
                            g.drawString(font, millenniumInk(raw), detail.x, ty, M_TEXT, !MillenniumGlass.reduceTransparency)
                            if (covered && mx in detail.x until detail.right && my in ty until ty + font.lineHeight)
                                tip = font.splitter.componentStyleAtWidth(raw, mx - detail.x)?.hoverEvent
                                    ?.getValue(HoverEvent.Action.SHOW_TEXT)
                        } else {
                            letters.inkRow(g, font, texts[n - native.size], detail.x, ty,
                                if (n == native.size && !large) if (selected.warn) M_WARN else M_ACCENT else M_TEXT, paragraphEm)
                        }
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
        c.remember(row.key, rows.indexOf(row), row.cargo)
        if (row.recipe != null) c.recipe = row.recipe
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
        nativePreview = null
        touch.clear()
        if (!keepView) {
            slide.reset()
            tabMotion.reset()
            selection.reset()
        }
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (captured || button != GLFW_MOUSE_BUTTON_LEFT) return false
        held = targets.lastOrNull { it.box.contains(x, y) }?.key
        return captured
    }

    fun drag(x: Double, y: Double, button: Int): Boolean {
        if (!captured || button != GLFW_MOUSE_BUTTON_LEFT) return false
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
        targets.clear()
    }

    fun scroll(x: Double, y: Double, delta: Double): Boolean {
        if (delta == 0.0 || captured) return false
        val step = if (delta > 0) -1 else 1
        if (inspector?.contains(x, y) == true) {
            if (!compactOverlay || drawerOpen) cursor.line = (cursor.line + step).coerceIn(0, detailLimit)
        }
        else if (list?.contains(x, y) == true && batchGap?.contains(x, y) != true) scrollBy(step)
        else return false
        return true
    }

    fun key(key: Int): Boolean {
        if (dirty || captured || list == null) return false
        val c = cursor
        when (key) {
            GLFW_KEY_ESCAPE -> {
                if (drawerOpen) {
                    c.expanded = false
                    c.line = 0
                } else if (page == JOB && c.filter in 1..2) {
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
                val current = rows.indexOfFirst { it.key == c.selected }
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
                    val invoke = mainAction?.run ?: return true
                    mainAction = null
                    secondaryAction = null
                    invoke()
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
