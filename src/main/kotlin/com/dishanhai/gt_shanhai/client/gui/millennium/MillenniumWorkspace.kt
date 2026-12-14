package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumOpsPage.*
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry as Geometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.gregtechceu.gtceu.api.GTValues
import com.gregtechceu.gtceu.utils.GTUtil
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraftforge.fluids.FluidStack
import org.lwjgl.glfw.GLFW.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
private fun quantity(value: Long, unit: String) = if (value < 0) ui("unknown") else ui(unit, value)
private fun available(s: Snapshot, amount: Long, unit: String) =
    if (s.formed()) quantity(amount, unit) else ui("na")

// Front view, not hatch facing. Matches MillenniumStructure.symbolAt in all four orientations.
private fun socket(center: BlockPos, front: Direction, cell: Int): BlockPos =
    center.above(1 - cell / 3).relative(front.clockWise, 1 - cell % 3)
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

// Inputs are already paid when a batch begins. This is a stock comparison, not a server verdict.
internal fun millenniumNextDeficit(need: Long, stock: Long): Long? =
    if (need < 0 || stock < 0) null else (need - stock).coerceAtLeast(0)

private typealias Action = Pair<Component, () -> Unit>

private fun alertMark(g: GuiGraphics, box: WorkbenchArea) {
    val x = box.x + 7
    val y = box.y + box.height / 2
    g.fill(x - 4, y - 4, x + 5, y + 5, M_WARN)
    g.fill(x, y - 3, x + 1, y + 1, M_SURFACE)
    g.fill(x, y + 2, x + 1, y + 3, M_SURFACE)
}

// Static engineering section, scaled from the catalogue. It carries no live motion or production state.
private fun plotLayers(g: GuiGraphics, box: WorkbenchArea) {
    val matrix = g.pose().last().pose()
    val out = g.bufferSource().getBuffer(RenderType.gui())
    val x = box.x + box.width * .32f
    val y = box.y + box.height * .5f
    val radius = minOf(box.height * .46f, box.width * .61f)
    val unit = radius / Geometry.LAYERS.first().radius()
    fun vertex(dx: Float, dy: Float, r: Float, color: Int) {
        out.vertex(matrix, x + dx * r, y + dy * r, 0f)
            .color(color shr 16 and 255, color shr 8 and 255, color and 255, color ushr 24).endVertex()
    }
    fun arc(inner: Float, outer: Float, sweep: Double, color: Int) {
        var dx = cos(-sweep).toFloat()
        var dy = sin(-sweep).toFloat()
        for (i in 1..24) {
            val angle = (i - 12) * sweep / 12
            val nx = cos(angle).toFloat()
            val ny = sin(angle).toFloat()
            vertex(dx, dy, inner, color)
            vertex(nx, ny, inner, color)
            vertex(nx, ny, outer, color)
            vertex(dx, dy, outer, color)
            dx = nx
            dy = ny
        }
    }
    for ((index, layer) in Geometry.LAYERS.withIndex()) {
        val r = layer.radius() * unit
        arc(r * .83f, r, 1.92, if (index == 0) 0xb24a5f83.toInt() else 0xb23c4065.toInt())
        arc(r - 1f, r, 1.92, if (index == 0) M_ACCENT else M_MUTED)
    }
    val core = maxOf(3f, Geometry.CORE_RADIUS * unit)
    arc(0f, core, Math.PI, M_ACCENT)
    arc(0f, core * .54f, Math.PI, M_TITLE)
}

/** One shell owns the menu. Rows describe inspected objects, not a second copy of machine state. */
internal class MillenniumWorkspace(
    private val navigate: (MillenniumOpsPage, Int) -> Unit,
    private val command: (String, Int) -> Unit,
    private val port: (BlockPos) -> Unit,
    private val machine: MillenniumControllerMachine,
) {
    private class Cursor {
        var filter = 0
        var direction = 0
        var selected: String? = null
        var recipe: ResourceLocation? = null
        var first = 0
        var line = 0
        var expanded = false
        var reveal = false
    }

    private class Row(
        val key: String, val name: Component, val value: Component,
        val extra: List<Component> = emptyList(), val action: Action? = null,
        val warn: Boolean = false, val fill: Float? = null, val cells: List<Component> = emptyList(),
        val icon: ItemStack? = null
    )
    private class Target(val box: WorkbenchArea, val key: String, val click: () -> Unit)

    private val cursors = Array(MillenniumOpsPage.entries.size) { Cursor() }
    private var page = OVERVIEW
    private val cursor get() = cursors[page.ordinal]
    private var rows = emptyList<Row>()
    private var filters = emptyList<String>()
    private val targets = mutableListOf<Target>()
    private var held: String? = null
    val captured get() = held != null
    private var list: WorkbenchArea? = null
    private var inspector: WorkbenchArea? = null
    private var columns = 1
    private var visible = 1
    private var detailLimit = 0
    private var primary: Action? = null
    private var banner: Component = Component.empty()
    private var dense = false
    private var preferredDetails = true
    private var snapshot: Snapshot? = null
    private var dirty = true
    private var flags = 0
    private var skyIndex = -1
    private var drawerOpen = false
    private val slide = MillenniumMotion.Panel()
    private val tabMotion = MillenniumMotion()
    private var tabStrip: WorkbenchArea? = null
    private var compactOverlay = false
    private var measured = Long.MIN_VALUE
    private var cellWidthNeeded = 0
    private var valueWidthNeeded = 0

    private fun go(page: MillenniumOpsPage): Action = section(page) to { navigate(page, -1) }
    private fun part(index: Int): Action = ui("locate") to { navigate(OBSERVATION, index) }

    private fun group(index: Int, selected: String? = null, expand: Boolean = false) {
        cursor.filter = index
        cursor.selected = selected
        cursor.first = 0
        cursor.line = 0
        cursor.expanded = expand
        cursor.reveal = expand && selected != null
        dirty = true
    }

    private fun switchTab(index: Int) {
        if (page == JOB && (index == 0 || index == 3)) cursor.recipe = null
        group(index)
        targets.clear()
    }

    fun stepTab(delta: Int): Boolean {
        if (captured || list == null || filters.size < 2 || delta == 0) return false
        switchTab((cursor.filter + delta).mod(filters.size))
        return true
    }

    private fun openAt(domain: MillenniumOpsPage, filter: Int, selected: String? = null) {
        val target = cursors[domain.ordinal]
        target.filter = filter
        target.selected = selected
        target.first = 0
        target.line = 0
        target.expanded = selected != null
        target.reveal = selected != null
        dirty = true
        navigate(domain, -1)
    }

    private fun inspectPort(p: Port): Action = ui("port_info") to {
        cursors[IO.ordinal].direction = 0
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

    private fun fraction(value: Long, max: Long): Float? =
        if (value < 0 || max <= 0) null else (value.toFloat() / max).coerceIn(0f, 1f)

    private fun jobLabel(job: Job): Component {
        val main = job.outputs().firstOrNull() ?: job.inputs().firstOrNull() ?: return literal(job.id())
        return material(main.id(), main.kind())
    }

    private fun jobInfo(job: Job): List<Component> = buildList {
        if (job.progress() >= 0 && job.duration() > 0) {
            add(pair(ui("paid_progress"), ui("progress", job.progress(), job.duration())))
            if (job.progress() >= job.duration()) add(ui("finish_note"))
        }
        add(literal(job.id()))
        add(pair(ui("mode"), mode(job.mode())))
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

    private fun buildRows(s: Snapshot, switch: Boolean, modes: Boolean, directions: Boolean, pending: Boolean): List<Row> = buildList {
        val c = cursor
        val job = s.job()
        val warning = problem(s)
        val toggle: Action? = if (!switch || !s.canControl() || pending) null else
            ui(if (s.enabled()) "disable" else "enable") to { command("enable", if (s.enabled()) 0 else 1) }
        val changeMode: Action? = if (!modes || !s.canControl() || pending || s.mode() !in 0..1) null else
            ui("switch_mode", ui(if (s.mode() == 1) "generation" else "synthesis")) to { command("mode", 1 - s.mode()) }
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
        val inputs = s.ports().count { "item_in" in it.roles() || "fluid_in" in it.roles() }
        val outputs = s.ports().count { "item_out" in it.roles() || "fluid_out" in it.roles() || "energy_out" in it.roles() }
        val ioCount = if (s.formed()) ui("port_counts", inputs, outputs) else ui("na")
        fun portCount(count: Int) = if (s.formed()) literal(count) else ui("na")
        val card = job?.let { jobInfo(it) }.orEmpty()
        val ratio = job?.let { fraction(it.progress().toLong(), it.duration().toLong()) }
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
        val modeDetail = next + listOfNotNull(blocked(changeMode), ui("mode_note"))
        val modeRow = Row("mode", ui("mode"), mode(s.mode()), modeDetail, changeMode)
        val onOff = Row("enable", read("switch"), enabled(s.enabled()),
            listOfNotNull(blocked(toggle), ui("switch_note"), current), toggle)
        val gates = listOf(Row("structure", ui("formed"), formed, location + range, go(STRUCTURE), !s.formed()),
            Row("switch", read("switch"), enabled(s.enabled()), listOf(ui("switch_note")), go(CONTROL)))
        // No machine-readable fields for GT's lookup result, lock or recipe tier. Keep the original glyphs.
        val report: Action = read("report") to { command("report", 0) }
        val gt = Row("gt", ui("lookup_lock"), read("report"), listOfNotNull(s.reason(), ui("original_fields")), report)
        val maximum = Row("limit", ui("power_limit"), limit,
            listOf(pair(ui("machine_tier"), tier), ui("limit_note"), ui("original_fields")), report)
        val sockets = Component.translatable("gt_shanhai.multiblock.millennium_stars.ports")
        filters = emptyList()
        primary = null
        banner = section(page)
        when (page) {
            OVERVIEW -> {
                primary = toggle ?: go(CONTROL)
                banner = ui("overview", pos, face)
                add(Row("attention", read("recipe"), current,
                    listOfNotNull(warning, s.reason()?.takeIf { it != warning }?.let { pair(ui("gt_note"), it) },
                        pair(ui("mode"), mode(s.mode())), pair(ui("formed"), formed),
                        pair(read("switch"), enabled(s.enabled())),
                        if (s.enabled() && s.reason() != null && (s.phase() == "idle" || s.phase() == "waiting"))
                            ui("check_hint") else null), go(DIAGNOSTICS), warning != null))
                addAll(gates)
                add(Row("mode", ui("mode"), mode(s.mode()), modeDetail, go(JOB)))
                add(maximum)
                add(Row("job", ui("batch"), if (job == null) batch else amount,
                    listOf(batch) + card + next, go(JOB), fill = ratio))
                add(gt)
                add(Row("budget", ui("budget_scope"), supply, listOf(pair(ui("available"), avail),
                    pair(ui("capacity"), capacity), ui("compute_note")), go(RESOURCES), fill = fraction(s.available(), s.capacity())))
                add(Row("io", section(IO), ioCount, listOf(sockets), go(IO)))
            }
            JOB -> {
                filters = listOf("batch", "inputs", "outputs", "catalog")
                primary = go(IO)
                val planned = c.recipe?.let { id -> s.recipes().firstOrNull { it.id() == id } }
                val target = if (c.filter == 0 || c.recipe == null) job else planned
                banner = if (c.filter == 3 && s.detailed() && !s.complete()) ui("partial")
                else if (c.filter == 3) ui("catalog_note") else if (planned != null && c.filter != 0)
                    ui("reference", jobLabel(planned)) else if (c.filter != 0 && c.recipe != null)
                    ui("removed") else if (job == null) ui("no_batch") else ui("batch_line", batch, amount)
                when (c.filter) {
                    0 -> {
                        add(Row("job", batch, amount, card + next, go(DIAGNOSTICS), fill = ratio))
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
                                ui("compare") to { cursor.recipe = null; group(1) }))
                            add(Row("result", ui("outputs"), literal(job.outputs().size), card,
                                ui("view_output") to { cursor.recipe = null; group(2) }))
                        }
                        if (warning != null) add(Row("reason", ui("reason"), warning, action = go(DIAGNOSTICS), warn = true))
                    }
                    1, 2 -> if (target != null) {
                        val outgoing = c.filter == 2
                        val streams = if (outgoing) target.outputs() else target.inputs()
                        for ((i, flow) in streams.withIndex()) {
                            val kind = flow.kind()
                            val need = quantity(flow.amount(), kind)
                            val stock = quantity(flow.available(), kind)
                            val gap = millenniumNextDeficit(flow.amount(), flow.available())?.let { quantity(it, kind) }
                            val role = kind + if (outgoing) "_out" else "_in"
                            val source = ui(role)
                            val ports = s.ports().filter { role in it.roles() }
                            // An interface role alone proves neither stock nor free space.
                            val observed = ports.mapNotNull { p ->
                                if (!p.accessible()) return@mapNotNull null
                                val count = p.slots().sumOf { slot ->
                                    if (slot.output() == outgoing && slot.kind() == kind && slot.id() == flow.id() &&
                                        slot.amount() > 0) slot.amount() else 0L
                                }
                                if (count > 0) p to count else null
                            }
                            val info = buildList<Component> {
                                add(literal(flow.id()))
                                add(pair(ui(if (outgoing) "planned" else "need"), need))
                                if (!outgoing) {
                                    add(pair(ui("stock"), stock))
                                    add(pair(ui("deficit"), gap ?: ui("unknown")))
                                    add(ui("stock_note"))
                                }
                                add(pair(ui("source"), source))
                                for ((p, count) in observed) add(ui("stock_at", position(p.pos()), quantity(count, kind)))
                                for (p in ports) if (observed.none { it.first === p })
                                    add(pair(ui("role_only"), position(p.pos())))
                                add(literal(target.id()))
                            }
                            val locate = observed.singleOrNull()?.let { inspectPort(it.first) } ?: (section(IO) to {
                                cursors[IO.ordinal].direction = if (outgoing) 2 else 1
                                openAt(IO, if (kind == "item") 1 else 2)
                            })
                            add(Row("flow:" + target.id() + ":" + c.filter + ":" + i, material(flow.id(), kind), need, info,
                                locate,
                                cells = if (outgoing) listOf(need, source) else listOf(need, stock, gap ?: ui("unknown"))))
                        }
                        if (outgoing && target.eut() > 0) add(Row("eu", ui("rated_output"), quantity(target.eut(), "eut"),
                            listOf(literal(target.id())), go(RESOURCES), cells = listOf(quantity(target.eut(), "eut"), ui("energy_out"))))
                    }
                    else -> for (recipe in s.recipes()) {
                        val id = recipe.id()
                        add(Row("catalog:" + id, jobLabel(recipe), mode(recipe.mode()), jobInfo(recipe),
                            ui("compare") to { cursor.recipe = id; group(1) }))
                    }
                }
            }
            RESOURCES -> {
                filters = listOf("compute", "power", "sources")
                primary = go(IO)
                val transmitters = s.ports().filter { "transmitter" in it.roles() }
                val generators = s.ports().filter { "energy_out" in it.roles() }
                val budget = Component.translatable(PREFIX + "diagnostics.shared", MillenniumControllerMachine.CWU_PER_TICK)
                banner = when (c.filter) {
                    0 -> budget
                    1 -> ui("power_note")
                    else -> ui("sources_note")
                }
                if (c.filter == 0) {
                    val occupied = if (s.capacity() >= s.available() && s.available() >= 0)
                        s.capacity() - s.available() else -1L
                    add(Row("rated", read("shared"), quantity(MillenniumControllerMachine.CWU_PER_TICK.toLong(), "cwu"),
                        listOf(budget, ui("compute_note")), go(JOB)))
                    add(Row("budget", ui("capacity"), capacity, listOf(budget, ui("compute_note"))))
                    add(Row("free", ui("available"), avail, listOf(ui("compute_note")), fill = fraction(s.available(), s.capacity())))
                    add(Row("occupied", ui("occupied"), available(s, occupied, "cwu"), listOf(ui("occupied_note")),
                        fill = fraction(occupied, s.capacity())))
                    add(Row("transmitters", ui("transmitter"), portCount(transmitters.size), transmitters.map { position(it.pos()) },
                        ui("sources") to { group(2) }))
                } else if (c.filter == 1) {
                    add(Row("power", ui("rated_output"), if (job != null && job.eut() > 0) quantity(job.eut(), "eut")
                        else ui("na"), card, go(JOB)))
                    add(maximum)
                    add(Row("max", ui("max_voltage"), available(s, s.maxVoltage(), "volts"),
                        listOf(ui("voltage_note")), go(DIAGNOSTICS)))
                    add(Row("tier", ui("machine_tier"), tier,
                        listOf(pair(ui("max_voltage"), available(s, s.maxVoltage(), "volts")), ui("limit_note")), report))
                    add(Row("dynamos", ui("energy_out"), portCount(generators.size), generators.map { position(it.pos()) }, go(IO)))
                    for (p in generators) add(Row("energy:" + p.pos().asLong(), position(p.pos()),
                        quantity(p.stored(), "eu"), portInfo(p), inspectPort(p), fill = fraction(p.stored(), p.capacity())))
                } else for (p in (transmitters + generators).distinctBy { it.pos() }) {
                    add(Row("source:" + p.pos().asLong(), ui(if ("transmitter" in p.roles()) "transmitter" else "energy_out"),
                        position(p.pos()), portInfo(p), inspectPort(p)))
                }
            }
            IO -> {
                filters = listOf("ports", "items", "tanks", "blocked")
                banner = if (s.detailed() && !s.complete()) ui("partial") else ioCount
                primary = go(DIAGNOSTICS)
                if (c.filter == 3) {
                    val cause = s.reason() ?: if (s.phase() == "waiting") ui("no_detail") else null
                    if (cause != null) add(Row("blocked", ui("gt_note"), cause, action = go(DIAGNOSTICS),
                        warn = s.phase() == "waiting" || s.millenniumReportedFailure() != null))
                    fun gaps(recipe: Job, paid: Boolean) {
                        for ((i, flow) in recipe.inputs().withIndex()) {
                            val gap = millenniumNextDeficit(flow.amount(), flow.available()) ?: continue
                            if (gap == 0L) continue
                            val kind = flow.kind()
                            val label = ui(if (paid) "next_batch" else "candidate")
                            val detail = listOf(pair(label, jobLabel(recipe)), literal(recipe.id()),
                                pair(ui("need"), quantity(flow.amount(), kind)),
                                pair(ui("stock"), quantity(flow.available(), kind)),
                                ui(if (paid) "stock_note" else "candidate_note"))
                            add(Row("gap:" + paid + ":" + recipe.id() + ":" + i, pair(label, material(flow.id(), kind)),
                                pair(ui("deficit"), quantity(gap, kind)), detail, ui("compare") to {
                                    cursors[JOB.ordinal].recipe = if (paid) null else recipe.id()
                                    openAt(JOB, 1, "flow:" + recipe.id() + ":1:" + i)
                                }))
                        }
                    }
                    if (job != null) gaps(job, true)
                    for (recipe in s.recipes()) if (recipe.mode() >= 0 && recipe.mode() == s.mode() && recipe.id() != job?.id())
                        gaps(recipe, false)
                    // A full or locked output slot is an observation, not a server rejection.
                    for (p in s.ports()) for (slot in p.slots()) {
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
                } else for (p in s.ports()) {
                    if (c.direction == 1 && p.roles().none { it.endsWith("_in") }) continue
                    if (c.direction == 2 && p.roles().none { it.endsWith("_out") || it == "transmitter" }) continue
                    val key = portKey(p)
                    val name = material(p.id(), "item")
                    val open: Action? = if (p.accessible() && !pending) ui("open_inventory") to { port(p.pos()) } else null
                    if (c.filter == 0) {
                        val info = portInfo(p) + listOfNotNull(
                            if (p.slots().isNotEmpty()) ui("slots_count", p.slots().size) else null,
                            if (!p.accessible()) ui("view_only") else if (pending) ui("pending") else null)
                        add(Row(key, name, position(p.pos()), info, open,
                            cells = listOf(ui(p.roles().firstOrNull() ?: "other"), position(p.pos()))))
                    } else for (slot in p.slots()) {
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
                            open, fill = fraction(slot.amount(), slot.capacity()),
                            cells = listOf(ui("slot_index", slot.index() + 1), value, quantity(slot.capacity(), kind)), icon = icon))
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
                        add(Row("ports", ui("ports"), portCount(s.ports().size),
                            listOf(sockets),
                            ui("port_info") to { group(2) }))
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
                    millenniumPorts.forEachIndexed { i, role ->
                        val coord = socket(machine.pos, machine.frontFacing, i)
                        val installed = s.ports().firstOrNull { it.pos() == coord }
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
                banner = warning ?: ui("diagnosis_note")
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
                if (s.reason() == null && !waiting)
                    check("gt", read("report"), Component.translatable(PREFIX + "shell.panel"), ui("server"), report,
                        info = listOf(ui("hint_note")))
                primary = when {
                    !s.formed() || s.unloaded() -> frame
                    !s.enabled() -> settings
                    s.millenniumPowerShortfall() -> power
                    waiting -> report
                    else -> go(JOB)
                }
            }
            CONTROL -> {
                filters = listOf("machine", "terminal")
                if (c.filter == 0) {
                    banner = when {
                        pending -> ui("pending")
                        !s.canControl() -> ui("readonly")
                        else -> ui("switch_note")
                    }
                    add(onOff)
                    add(modeRow)
                    add(Row("actual", read("operation"), current, listOfNotNull(s.reason()), go(DIAGNOSTICS)))
                    add(Row("active", ui("batch_mode"), if (job == null) ui("no_batch") else mode(job.mode()), card + next, go(JOB)))
                    if (directions && s.canControl() && !pending) add(Row("direction", ui("facing"), face, location,
                        ui("directions") to { command("directions", 0) }))
                    val native = Component.translatable(PREFIX + "shell.panel")
                    add(Row("native", native, ui("controller"), location, native to { command("panel", 0) }))
                    primary = toggle ?: go(DIAGNOSTICS)
                } else {
                    banner = ui("local")
                    val appearance = Component.translatable(PREFIX + "shell.appearance")
                    add(Row("appearance", appearance, ui("local"), action = appearance to { command("glass", 0) }))
                    add(Row("density", ui("density"), ui(if (dense) "dense" else "normal"),
                        action = ui("change_density") to { dense = !dense; dirty = true }))
                    add(Row("details", ui("details"), ui(if (preferredDetails) "show" else "hide"),
                        action = ui("toggle_details") to { preferredDetails = !preferredDetails; dirty = true }))
                    val theme = listOf("tide", "vangogh", "sky_off", "eternal")[MillenniumSky.theme()]
                    add(Row("sky", ui("sky"), Component.translatable(PREFIX + "shell." + theme),
                        action = ui("cycle_sky") to { command("sky", 0) }))
                    primary = go(OBSERVATION)
                }
            }
            OBSERVATION -> Unit
        }
    }
    fun draw(g: GuiGraphics, layout: MillenniumLayout, letters: TerminalTypography, mx: Int, my: Int,
             page: MillenniumOpsPage, data: Snapshot?, pending: Boolean, targetEnabled: Boolean?, targetMode: Int?,
             feedback: String?, stale: Boolean, hasSwitch: Boolean, hasModes: Boolean, hasDirections: Boolean): Component? {
        val font = Minecraft.getInstance().font
        val c = cursors[page.ordinal]
        val docked = layout.sideBySide && preferredDetails
        val a = if (docked) layout.table else layout.workspace
        val dashboard = data != null && page == OVERVIEW && docked && a.height >= 290 && a.width >= 300
        val tileHeight = if (dashboard) (a.height / 3).coerceIn(90, 162) else 0
        val sheet = if (dashboard) a.copy(height = a.height - tileHeight - 6) else a
        val compact = sheet.width < 300 || sheet.height < 230
        val pad = if (compact) 5 else 9
        val inner = sheet.inset(pad)
        val x = mx.toDouble()
        val y = my.toDouble()
        val now = System.nanoTime()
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
            this.page = page
            snapshot = data
            flags = permissions
            skyIndex = theme
            dirty = false
            measured = Long.MIN_VALUE
            if (data != null) {
                rows = buildRows(data, hasSwitch, hasModes, hasDirections, pending)
                if (anchor != null) rows.indexOfFirst { it.key == anchor }.takeIf { it >= 0 }?.let { c.first = it }
            } else {
                rows = emptyList()
                filters = emptyList()
                primary = null
            }
        }
        targets.clear()
        inspector = null
        list = null
        drawerOpen = false
        compactOverlay = false

        fun width(value: Component, role: Role = Role.BODY, em: Int = 10) = letters.width(font, value, em, role)
        fun text(source: Component, box: WorkbenchArea, color: Int = M_TEXT, role: Role = Role.BODY,
                 em: Int = 10, right: Boolean = false, center: Boolean = false, exact: Boolean = false) {
            val w = width(source, role, em)
            val disclose = exact && w > box.width
            val value = if (disclose) ui("more") else source
            val measure = if (disclose) width(value, role, em) else w
            val dx = when {
                right -> box.width - measure
                center -> (box.width - measure) / 2
                else -> 0
            }.coerceAtLeast(0)
            val clipped = letters.draw(g, font, value, box.x + dx, box.y + (box.height - em) / 2,
                box.width - dx, em, color, role)
            if ((clipped || disclose) && box.contains(x, y)) tip = source
        }

        fun button(box: WorkbenchArea, key: String, action: Action, active: Boolean = false,
                   main: Boolean = false, enabled: Boolean = true) {
            val hover = enabled && box.contains(x, y)
            val down = held == key && hover
            if (main) box.primary(g, hover, down) else box.control(g, hover, down, active)
            val ink = if (main) M_SURFACE else if (active || hover) M_TITLE else M_TEXT
            val room = box.width - 4
            val source = action.first
            val t = (source.contents as? TranslatableContents)?.key
            val short = t != null && t.startsWith(PREFIX + "shell.ops_") && width(source, Role.ACTION) > room
            val caption = if (short) Component.translatable(t!!.replace("shell.ops_", "shell.ops_short_")) else source
            val em = if (!compact && width(caption, Role.ACTION, 11) <= room) 11 else 10
            val wrap = if (width(caption, Role.ACTION, em) > room) letters.wrap(font, caption, room) else null
            if (wrap != null && wrap.size <= 2 && box.height >= 20) {
                for ((i, line) in wrap.withIndex())
                    letters.row(g, font, line, box.x + 2, box.y + (box.height - wrap.size * 10) / 2 + i * 10, ink)
            } else text(caption, box.inset(2), ink, Role.ACTION, em, center = true)
            if (short && hover) tip = source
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

        sheet.glass(g, dense = true)
        val controlStatus = if (feedback != null && (data == null || pending || page == CONTROL ||
                page == OVERVIEW || page == JOB || page == IO)) {
            val goal = targetEnabled?.let(::enabled) ?: targetMode?.let(::mode)
            if (goal != null) pair(ui(feedback), goal) else ui(feedback)
        } else null
        val urgent = controlStatus != null && feedback != "matched" && feedback != "pending"
        if (data == null) {
            cancel()
            val notice = if (controlStatus == null) inner else
                inner.copy(y = inner.y + inner.height / 2 - 21, height = 20)
            text(if (stale) read("stale") else read("pending"), notice,
                if (stale) M_WARN else M_MUTED, Role.ACTION, center = true)
            if (controlStatus != null) text(controlStatus, notice.moved(0, 22),
                if (urgent) M_WARN else M_ACCENT, Role.ACTION, center = true)
            return tip
        }

        val selected = if (c.selected == null && docked) rows.firstOrNull()
            else rows.firstOrNull { it.key == c.selected }
        val hasDetail = selected != null || c.selected != null
        val overlay = if (dashboard) layout.drawer.copy(height = layout.drawer.height - tileHeight - 6) else layout.drawer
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
        var top = inner.y
        val height = if (compact) 21 else 24
        if (filters.isNotEmpty()) {
            fun tab(i: Int): WorkbenchArea {
                val left = inner.x + (inner.width + 2) * i / filters.size
                val right = inner.x + (inner.width + 2) * (i + 1) / filters.size
                return WorkbenchArea(left, top, right - left - 2, height)
            }
            val current = tab(c.filter)
            val strip = inner.copy(height = height)
            tabStrip?.let { tabMotion.rebase(it, strip) }
            tabStrip = strip
            val lens = tabMotion.frame(current, MillenniumGlass.reduceMotion, now)
            lens.lens(g)
            filters.forEachIndexed { i, id ->
                val box = tab(i)
                val hover = !covered && box.contains(x, y)
                val key = "filter:" + id
                box.tab(g, hover, hover && held == key, i == c.filter)
                if (i == c.filter && hover && held == key)
                    g.fill(box.x + 3, box.y + 2, box.right - 3, box.bottom - 2, 0x28d5e1ff)
                text(ui(id), box.inset(1), if (i == c.filter || hover) M_TITLE else M_MUTED,
                    Role.ACTION, if (compact) 10 else 11, center = true)
                if (hover) tip = ui("tab_hint", ui(id))
                targets.add(Target(box, key) { switchTab(i) })
            }
            top += height + 3
        }
        val ioFilter = page == IO && c.filter < 3
        val heading = WorkbenchArea(inner.x, top, inner.width - if (ioFilter) 78 else 0,
            if (compact && !ioFilter) 16 else 20)
        if (ioFilter) {
            val label = when (c.direction) {
                1 -> "only_in"
                2 -> "only_out"
                else -> "all_ports"
            }
            button(WorkbenchArea(inner.right - 74, top, 74, 20), "direction:" + label, ui(label) to {
                c.direction = (c.direction + 1) % 3
                group(c.filter)
            }, c.direction != 0)
        }
        val headline = controlStatus ?: banner
        val titleW = if (page == OVERVIEW && heading.width >= 276 && controlStatus == null) 90 else 0
        if (titleW > 0) text(ui("readings"), heading.copy(width = titleW), M_TITLE, Role.ACTION, 12)
        val headlineBox = heading.copy(x = heading.x + titleW, width = heading.width - titleW)
        if (urgent) alertMark(g, headlineBox)
        text(headline, if (urgent) headlineBox.copy(x = headlineBox.x + 12, width = headlineBox.width - 12) else headlineBox,
            if (urgent) M_WARN else if (titleW > 0) M_MUTED else M_ACCENT,
            if (titleW > 0) Role.LABEL else Role.ACTION, if (compact || titleW > 0) 10 else 11, right = titleW > 0)
        top = heading.bottom + 2
        val grid = page == IO && c.filter == 1
        val blueprint = page == STRUCTURE && (c.filter == 4 || c.filter == 2 && rows.size == 9)
        val fields = when {
            page == JOB && c.filter == 1 -> listOf("material", "need", "stock", "deficit")
            page == JOB && c.filter == 2 -> listOf("product_type", "planned", "source")
            page == DIAGNOSTICS -> listOf("condition", "actual", "requirements", "result")
            page == IO && c.filter == 0 -> listOf("ports", "role", "location")
            page == IO && c.filter == 2 -> listOf("tanks", "slot", "stock", "capacity")
            else -> emptyList()
        }

        // Choose one layout for the whole sample. A large number never pushes neighbouring rows sideways.
        val contentW = inner.width - 6
        if (measured != letters.metricsGeneration()) {
            measured = letters.metricsGeneration()
            cellWidthNeeded = 0
            valueWidthNeeded = 0
            for (row in rows) {
                if (fields.isEmpty() || grid) valueWidthNeeded = maxOf(valueWidthNeeded, width(row.value))
                if (fields.isNotEmpty() && (page != DIAGNOSTICS || row.key == "voltage" || row.key == "gap" || row.key == "io"))
                    for (cell in row.cells) cellWidthNeeded = maxOf(cellWidthNeeded, width(cell))
            }
        }
        val nValues = (fields.size - 1).coerceAtLeast(1)
        val nameShare = contentW * (if (fields.size == 3) 36 else 30) / 100
        val multiline = fields.isNotEmpty() &&
            (inner.width < 286 || cellWidthNeeded + 4 > (contentW - nameShare) / nValues)
        val stacked = multiline && cellWidthNeeded + 4 > contentW / nValues
        val names = if (multiline) 0 else nameShare
        val routeW = if (page == OVERVIEW && contentW >= 286 &&
            valueWidthNeeded < contentW * 45 / 100) minOf(98, contentW / 4) else 0
        val twoLines = fields.isEmpty() && !grid && !blueprint && valueWidthNeeded + 8 > (contentW - routeW) * 3 / 5
        fun column(index: Int, at: Int, rowHeight: Int): WorkbenchArea {
            val gap = contentW - names
            val left = inner.x + names + gap * index / nValues
            val right = inner.x + names + gap * (index + 1) / nValues
            return WorkbenchArea(left + 2, at, right - left - 4, rowHeight)
        }
        if (!stacked && (fields.isNotEmpty() || page == OVERVIEW)) {
            g.fill(inner.x, top, inner.right, top + 1, M_LINE)
            if (fields.isNotEmpty()) {
                if (!multiline) text(ui(fields[0]), WorkbenchArea(inner.x + 3, top, names - 5, 17), M_MUTED, Role.LABEL)
                for (i in 1 until fields.size) text(ui(fields[i]), column(i - 1, top, 17), M_MUTED, Role.LABEL, right = true)
            } else {
                val head = WorkbenchArea(inner.x + 5, top, contentW - 10, 17)
                text(ui("field"), head.copy(width = head.width / 3), M_MUTED, Role.LABEL)
                text(ui("actual"), head.copy(width = head.width - routeW), M_MUTED, Role.LABEL, right = true)
                if (routeW > 0) text(ui("route"), head, M_MUTED, Role.LABEL, right = true)
            }
            top += 17
        }
        g.fill(inner.x, top - 1, inner.right, top, M_LINE)
        val area = WorkbenchArea(inner.x, top, inner.width, inner.bottom - top)
        list = area
        val rowHeight = when {
            blueprint -> minOf(72, area.height / 3)
            grid -> if (dense) 30 else 35
            stacked -> fields.size * 13 + 3
            multiline || twoLines -> if (dense) 30 else 34
            page == OVERVIEW -> (area.height / rows.size.coerceAtLeast(1)).coerceIn(20, if (dense) 25 else 54)
            compact -> if (dense) 20 else 24
            else -> if (dense) 23 else 30
        }
        columns = when {
            blueprint -> 3
            grid -> maxOf(1, contentW / maxOf(54, valueWidthNeeded + 6))
            else -> 1
        }
        val lines = maxOf(1, area.height / rowHeight)
        visible = columns * lines
        val last = ((rows.size + columns - 1) / columns - lines).coerceAtLeast(0)
        if (c.reveal && selected != null) {
            reveal(rows.indexOf(selected))
            c.reveal = false
        }
        c.first = (c.first / columns).coerceIn(0, last) * columns
        val visibleRows = minOf(rows.size - c.first, visible)
        if (rows.isEmpty()) {
            val state = when {
                !data.detailed() && (page == IO || page == JOB || page == DIAGNOSTICS || page == STRUCTURE) -> read("pending")
                !data.complete() && data.detailed() -> ui("partial")
                !data.formed() && (page == IO || page == RESOURCES && c.filter == 2 ||
                    page == STRUCTURE && c.filter == 2) -> read("unformed")
                page == JOB && c.filter in 1..2 -> ui("choose_recipe")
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
            val key = "row:" + row.key
            val on = row === selected
            val hot = !covered && box.contains(x, y)
            val face = when {
                held == key && hot -> 0x6f7771bb
                on -> 0x414f58a2
                hot -> 0x35476091
                i % 2 == 0 || grid || blueprint -> 0x135f739c
                else -> 0
            }
            if (face != 0) g.fill(box.x, box.y, box.right, box.bottom, face)
            if (on) g.fill(box.x, box.y + 2, box.x + 2, box.bottom - 2, M_ACCENT)
            if (!grid && !blueprint) g.fill(box.x + 3, box.bottom, box.right, box.bottom + 1, 0x366c7d9a)
            val ink = if (row.warn) M_WARN else if (on || hot) M_TITLE else M_TEXT
            val labelX = box.x + if (row.warn) 16 else 5
            if (row.warn) alertMark(g, box.copy(height = if (multiline || twoLines) 14 else box.height))
            if (blueprint) {
                text(row.name, box.inset(2), if (i == 4) M_ACCENT else ink, Role.ACTION,
                    if (compact) 10 else 11, center = true)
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
                        val label = ui(fields[n + 1])
                        val line = WorkbenchArea(box.x + 5, box.y + 14 + 13 * n, box.width - 10, 13)
                        val part = minOf(width(label, Role.LABEL, 9) + 4, line.width / 3)
                        text(label, line.copy(width = part - 2), M_MUTED, Role.LABEL, 9)
                        text(row.cells[n], line.copy(x = line.x + part, width = line.width - part), ink, right = true, exact = true)
                    } else {
                        val h = if (multiline) box.height - 14 else box.height
                        text(row.cells[n], column(n, box.bottom - h, h), ink, right = true, exact = true)
                    }
                }
            } else {
                val end = box.right - routeW - 4
                val valueW = if (twoLines) end - box.x - 5 else
                    maxOf((box.width - routeW) / 3, minOf((box.width - routeW) * 3 / 5, valueWidthNeeded + 3))
                val labelEnd = if (twoLines) end else end - valueW - 4
                val bodyEm = if (!twoLines && box.width >= 480 && box.height >= 28) 12 else 10
                text(row.name, WorkbenchArea(labelX, box.y, labelEnd - labelX, if (twoLines) 14 else box.height),
                    if (on) M_TITLE else M_MUTED, Role.ACTION, if (compact) 10 else maxOf(11, bodyEm))
                val valueHeight = if (twoLines) box.height - 14 else box.height
                val tint = if (row.key == "attention" && !row.warn) M_ACCENT else ink
                text(row.value, WorkbenchArea(end - valueW, box.bottom - valueHeight, valueW, valueHeight),
                    tint, em = if (bodyEm > 10 && width(row.value, Role.BODY, bodyEm) > valueW) 10 else bodyEm,
                    right = true, exact = true)
                if (routeW > 0 && row.action != null && row.action.first != row.value) {
                    val where = WorkbenchArea(box.right - routeW, box.y, routeW - 4, box.height)
                    text(row.action.first, where, if (hot) M_ACCENT else M_MUTED, Role.LABEL,
                        if (bodyEm == 12) 10 else 9, right = true)
                }
            }
            row.fill?.let { fill ->
                val start = box.x + 3
                g.fill(start, box.bottom - 1, box.right - 2, box.bottom + 1, M_LINE)
                if (fill > 0f) g.fill(start, box.bottom - 1, start + ((box.width - 5) * fill).toInt(), box.bottom + 1, M_ACCENT)
            }
            targets += Target(box.copy(height = rowHeight), key) { select(row) }
        }
        track(area, c.first / columns, last, lines)

        if (dashboard) {
            val half = (a.width - 6) / 2
            val fy = sheet.bottom + 6
            val front = WorkbenchArea(a.x, fy, half, tileHeight)
            val compute = WorkbenchArea(front.right + 6, fy, a.width - half - 6, tileHeight)
            val study = layout.drawer.copy(y = fy, height = tileHeight)
            fun card(box: WorkbenchArea, title: Component, key: String, action: Action): WorkbenchArea {
                box.glass(g, dense = true)
                val body = box.inset(7)
                val hover = box.contains(x, y)
                val ink = if (hover) M_ACCENT else M_TITLE
                text(title, body.copy(height = 15), ink, Role.ACTION, if (body.width < 150) 10 else 11)
                g.fill(body.x, body.y + 17, body.right, body.y + 18,
                    if (hover && held == key) M_TITLE else if (hover) M_ACCENT else M_LINE)
                if (hover) tip = action.first
                targets.add(Target(box, key, action.second))
                return body.copy(y = body.y + 20, height = body.height - 20)
            }
            val map = card(front, ui("front_title"), "front", ui("front_open") to {
                openAt(STRUCTURE, if (data.formed()) 2 else 4)
            })
            val side = minOf(20, map.height / 3, map.width / 7)
            val gridY = map.y + (map.height - 3 * side) / 2
            for (i in 0 until 9) {
                val px = map.x + i % 3 * side
                val py = gridY + i / 3 * side
                val coord = socket(machine.pos, machine.frontFacing, i)
                val occupied = data.ports().any { it.pos() == coord }
                val color = if (i == 4) M_ACCENT else if (occupied) M_MUTED else M_LINE
                g.fill(px, py, px + side - 2, py + side - 2, color)
                g.fill(px + 1, py + 1, px + side - 3, py + side - 3,
                    if (i == 4) 0xff4c4974.toInt() else if (occupied) 0xff283c5b.toInt() else M_SURFACE)
            }
            val col = map.x + side * 3 + 5
            val note = WorkbenchArea(col, map.y + (map.height - 42) / 2, map.right - col, 14)
            text(ui("controller"), note, M_ACCENT, Role.ACTION)
            text(ui(machine.frontFacing.serializedName), note.moved(0, 14), M_MUTED)
            text(if (data.formed()) ui("observed", data.ports().size) else read("unformed"), note.moved(0, 28))
            val budget = card(compute, section(RESOURCES), "supply", ui("compute") to { openAt(RESOURCES, 0) })
            val free = rows.first { it.key == "budget" }.value
            val rate = quantity(MillenniumControllerMachine.CWU_PER_TICK.toLong(), "cwu")
            fun metric(label: Component, value: Component, topY: Int) {
                val h = budget.height / 2
                val cell = WorkbenchArea(budget.x, topY, budget.width, h / 2)
                text(label, cell, M_MUTED, Role.LABEL, 9)
                val em = if (h >= 36 && width(value, Role.FIGURE, 13) <= cell.width) 13 else 10
                text(value, cell.copy(y = cell.bottom, height = h - cell.height), M_TITLE,
                    if (em == 13) Role.FIGURE else Role.BODY, em, right = true, exact = true)
            }
            metric(ui("budget_scope"), free, budget.y)
            metric(read("shared"), rate, budget.y + budget.height / 2)
            val cut = card(study, ui("shells"), "study", part(0))
            val layer = Geometry.LAYERS.first()
            val figure = minOf(cut.height, cut.width / 2, 82)
            plotLayers(g, cut.copy(width = figure))
            val numbers = WorkbenchArea(cut.x + figure, cut.y + (cut.height - 56) / 2, cut.width - figure, 14)
            text(observe("shell", 1), numbers, M_ACCENT, Role.ACTION, right = true)
            text(observe("radius", layer.radius().toString().removeSuffix(".0")), numbers.moved(0, 14), right = true)
            text(observe("panels", layer.panels().size), numbers.moved(0, 28), right = true)
            val period = observe("period", abs(layer.period()))
            text(if (width(period, Role.LABEL, 9) <= numbers.width) period else observe("unit_ticks", abs(layer.period())),
                numbers.moved(0, 42), M_MUTED, Role.LABEL, 9, right = true)
        }

        // Positions and font metrics stay fixed inside the moving panel. Only the exposed strip is interactive.
        if (mask != null) {
            if (compactOverlay) {
                targets.removeAll { it.box.overlaps(mask) }
                if (covered) tip = null
            }
            inspector = mask
            val window = overlay.moved(mask.x - overlay.x, 0)
            val clip = window != mask
            if (clip) g.enableScissor(mask.x, mask.y, mask.right, mask.bottom)
            try {
                window.glass(g, dense = true)
                val content = window.inset(pad)
                val watch = page == OVERVIEW && selected?.key == "attention"
                val title = if (watch) ui("watch") else selected?.name ?: ui("removed")
                text(title, content.copy(height = 19), M_TITLE, Role.ACTION, if (compact) 11 else 12)
                g.fill(content.x, content.y + 20, content.right, content.y + 21, M_LINE)
                val call = selected?.action
                val footer = if (docked && call == null) 0 else 26
                val info = WorkbenchArea(content.x, content.y + 24, content.width, content.height - 24 - footer)
                val close = if (docked) 0 else if (content.width >= 155) 46 else 38
                if (!docked) {
                    val collapse = WorkbenchArea(content.x, content.bottom - 22, close, 22)
                    button(collapse, "collapse", ui("close") to { c.expanded = false },
                        enabled = drawerOpen && mask.contains(collapse))
                }
                if (selected != null) {
                    val large = width(selected.value, Role.FIGURE, 14) <= info.width - 15
                    val detail = if (large) info.copy(y = info.y + 22, height = info.height - 22) else info
                    if (large) {
                        if (selected.warn) alertMark(g, info.copy(height = 20))
                        val offset = if (selected.warn) 14 else 0
                        text(selected.value, WorkbenchArea(info.x + offset, info.y, info.width - offset, 20),
                            if (selected.warn) M_WARN else M_ACCENT, Role.FIGURE, 14)
                    }
                    val paragraphs = listOfNotNull(if (large) null else selected.value, controlStatus,
                        title.takeIf { width(it, Role.ACTION, if (compact) 11 else 12) > content.width }) + selected.extra
                    val texts = paragraphs.flatMap { letters.wrap(font, it, detail.width - 6) }
                    val count = (detail.height / 14).coerceAtLeast(1)
                    detailLimit = (texts.size - count).coerceAtLeast(0)
                    c.line = c.line.coerceIn(0, detailLimit)
                    for (k in 0 until minOf(count, texts.size - c.line))
                        letters.row(g, font, texts[c.line + k], detail.x, detail.y + k * 14,
                            if (c.line + k == 0 && !large) if (selected.warn) M_WARN else M_ACCENT else M_TEXT)
                    track(detail, c.line, detailLimit, count)
                    if (call != null) {
                        val start = if (docked) content.x else content.x + close + 4
                        val hit = WorkbenchArea(start, content.bottom - 22, content.right - start, 22)
                        button(hit, "inspect:" + selected.key + ":" + call.first.string, call,
                            enabled = docked || drawerOpen && mask.contains(hit))
                    }
                } else {
                    detailLimit = 0
                    text(ui("reselect"), info, M_MUTED)
                }
            } finally {
                if (clip) g.disableScissor()
            }
        }
        val active = when {
            c.selected != null && selected == null -> null
            page == OVERVIEW || c.selected == null -> primary
            page == CONTROL || page == JOB && c.selected == "mode" -> selected?.action
            else -> selected?.action ?: primary
        }
        if (active != null) {
            button(layout.action, "action:" + page.key + ":" + c.selected + ":" + active.first.string, active,
                main = true, enabled = !compactOverlay || drawerOpen)
        }
        return tip
    }
    private fun select(row: Row) {
        val c = cursor
        c.selected = row.key
        c.expanded = true
        c.line = 0
        c.reveal = false
    }

    private fun reveal(index: Int) {
        val c = cursor
        if (index < c.first) c.first = index / columns * columns
        if (index >= c.first + visible) c.first = (index / columns + 1) * columns - visible
    }

    fun cancel(keepView: Boolean = false) {
        held = null
        targets.clear()
        list = null
        inspector = null
        drawerOpen = false
        compactOverlay = false
        if (!keepView) {
            slide.reset()
            tabMotion.reset()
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
        else if (list?.contains(x, y) == true) scrollBy(step)
        else return false
        return true
    }

    fun key(key: Int): Boolean {
        if (captured || list == null) return false
        val c = cursor
        when (key) {
            GLFW_KEY_ESCAPE -> {
                if (!drawerOpen) return false
                c.expanded = false
                c.line = 0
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
                if (key == GLFW_KEY_SPACE && c.expanded && current >= 0) {
                    row.action?.second?.invoke() ?: return false
                } else {
                    select(row)
                    reveal(index)
                }
            }
            else -> return false
        }
        targets.clear()
        return true
    }
}
