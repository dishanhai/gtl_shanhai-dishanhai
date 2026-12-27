package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Section.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Tone.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View as PlanView
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftProduct
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import java.util.Locale

internal fun production(key: String, vararg args: Any) = label("production." + key, *args)

/** A page uses one validated frame, either classic D1 or an owner-authorized industrial view. */
internal class HelioliftProductionReadout(
    private val resourceName: (String, Boolean) -> Component = ::industrialResource
) {
    enum class Section(val key: String) {
        WORK("site.settlement"), BUILD("site.build"), INPUTS("site.supply"), OUTPUT("site.output"),
        PORTS("site.ports"), STAR("site.star"), PATH("paths.path"), JOBS("paths.orders"), COST("paths.cost");

        val paths get() = ordinal >= PATH.ordinal
        val count get() = if (paths) 3 else 6
        val index get() = if (paths) ordinal - PATH.ordinal else ordinal
        fun turn(by: Int) = entries[ordinal - index + Math.floorMod(index + by, count)]
    }
    enum class Tone { NORMAL, MUTED, EMPHASIS, CAUTION, UNKNOWN }
    enum class Role { ENERGY, FLUID, MATERIAL, PRODUCT, COMPUTER }

    // Identity is independent of wrapping, scroll and frame. A replaced job is a different control.
    sealed interface Action
    data class PortKey(val role: Role) : Action
    data class SupplyKey(val item: LiftSupply) : Action
    data class StockKey(val id: String) : Action
    data class IndustrialSlot(val beam: Int, val rank: Int, val revision: Long) : Action
    data class JobKey(val beam: Int, val rank: Int, val number: Int) : Action
    data class Jump(val section: Section, val beam: Int? = null, val rank: Int? = null) : Action
    data class Row(val name: Component, val value: Component? = null, val tone: Tone = NORMAL,
                   val action: Action? = null, val selected: Boolean = false, val divider: Boolean = false,
                   val progress: Int? = null) {
        fun message(): Component = if (value == null) name else name.copy().append("  ").append(value)
    }

    var section = WORK
        private set
    var port: Role? = null
        private set
    var rank = 0
        private set
    var supply: LiftSupply? = null
        private set
    private var stockId: String? = null
    private val names = mutableMapOf<String, Component>()

    fun reset(keepSection: Boolean = false) {
        if (!keepSection) section = if (section.paths) PATH else WORK
        port = null
        supply = null
        stockId = null
        names.clear()
        rank = 0
    }

    fun select(next: Section) {
        if (section != next) {
            port = null
            supply = null
            stockId = null
            section = next
        }
    }

    fun activate(key: Action) {
        when (key) {
            is PortKey -> port = key.role.takeUnless { it == port }
            is SupplyKey -> supply = key.item.takeUnless { it == supply }
            is StockKey -> stockId = key.id.takeUnless { it == stockId }
            is IndustrialSlot -> rank = key.rank
            is JobKey -> rank = key.rank
            is Jump -> {
                select(key.section)
                key.rank?.let { rank = it }
            }
        }
    }

    fun rows(state: State, detail: Detail?, reading: HelioliftSurvey.Reading, beam: Int, localAge: Int,
             receivedTicks: Int? = null): List<Row> {
        if (state != State.FRESH || detail == null) {
            val reason = if (state == State.FRESH) State.UNAVAILABLE else state
            return buildList {
                add(Row(production("view." + reason.name), tone = if (reason == State.QUARANTINED) CAUTION else UNKNOWN))
                if (reason == State.STALE && receivedTicks != null)
                    add(Row(production("source.received", receivedTicks), tone = MUTED))
                if (reason != State.PENDING) add(Row(production("source.back"), tone = MUTED))
                if (reason == State.STALE) add(Row(production("source.retry"), tone = MUTED))
            }
        }
        return Sheet(detail, beam).read(reading, localAge, receivedTicks)
    }

    /** The owning session checks freshness and clears all selections on withdrawal or replacement. */
    fun industrialRows(view: PlanView, reading: HelioliftSurvey.Reading, beam: Int, localAge: Int, age: Int?): List<Row> {
        val machine = view.machine()
        val industry = machine?.industrial()
        val plan = view.plans()[view.selected()]
        if (machine == null || industry == null || plan == null || view.selected() < 0)
            return rows(State.UNAVAILABLE, null, reading, beam, localAge)
        return HelioliftIndustrialReadout(view, machine, industry, plan, beam, rank, stockId) { id, fluid ->
            names.getOrPut(id) { resourceName(id, fluid) }
        }.read(section, port, reading, localAge, age)
    }

    companion object {
        fun slot(beam: Int, rank: Int, beams: Int) = rank * beams + beam
        fun space(o: Product) = o.capacity() - o.reserved() - o.waiting() - o.inTransit()
        fun room(products: Map<String, Product>) = LiftProduct.entries.minOf {
            space(products.getValue(it.id)) / it.pieces
        }

        fun path(sample: Sample, beam: Int) = path(sample.openMask(), sample.unknownMask(), sample.issues(), beam)
        fun path(pulse: Pulse?, beam: Int) = if (pulse == null) HelioliftSurvey.Status.UNLOADED
            else path(pulse.openMask(), pulse.unknownMask(), pulse.issues(), beam)

        private fun path(open: Int, unknown: Int, issues: List<Issue>, beam: Int) = when {
            unknown and (1 shl beam) != 0 -> HelioliftSurvey.Status.UNLOADED
            open and (1 shl beam) != 0 -> HelioliftSurvey.Status.CLEAR
            issues.any { it.beam() == beam && it.fault() == Fault.LENS } -> HelioliftSurvey.Status.LENS
            else -> HelioliftSurvey.Status.BLOCKED
        }

        fun limitKey(limit: Limit) = when (limit) {
            Limit.DISABLED, Limit.FROZEN, Limit.OWNER, Limit.UNLOADED, Limit.BOUNDS, Limit.SHELL,
            Limit.BUDGET, Limit.UNCHECKED -> "condition." + limit.name
            else -> "limit." + limit.name
        }

        fun portLabel(role: Role, industrial: Boolean = false) =
            production((if (industrial && role != Role.COMPUTER) "industry.role." else "role.") + role.name)
        fun portStatus(port: Port) = production("port." + port.state().name)
        fun direction(port: Port): String {
            val side = port.outside()
            return (if (side.axisDirection.step > 0) "+" else "−") + side.axis.name.uppercase(Locale.ROOT)
        }
    }

    /** Shared presentation only. Industrial EU must never be narrowed to a signed 64-bit integer. */
    abstract class SheetRows {
        protected val rows = mutableListOf<Row>()
        protected fun count(v: Number) = String.format(Locale.ROOT, "%,d", v)
        protected fun units(n: Number, unit: String) = plain(count(n) + " " + unit)
        protected fun named(n: Number, unit: String) =
            production("unit." + unit + if (n.toLong() == 1L) ".one" else "", count(n))
        protected fun flag(v: Boolean) = production(if (v) "yes" else "no")
        protected fun note(v: Component, tone: Tone = MUTED, divider: Boolean = false) {
            rows += Row(v, tone = tone, divider = divider)
        }
        protected fun pair(name: String, value: Component, tone: Tone = NORMAL, divider: Boolean = false) {
            rows += Row(production(name), value, tone, divider = divider)
        }
        protected fun id(name: String, v: Any) = pair(name, plain(v))
        protected fun jump(text: Component, target: Jump, value: Component? = null, tone: Tone = EMPHASIS) {
            rows += Row(text, value, tone, target)
        }
        protected fun pathTone(status: HelioliftSurvey.Status) = when (status) {
            HelioliftSurvey.Status.CLEAR -> EMPHASIS
            HelioliftSurvey.Status.UNLOADED -> UNKNOWN
            else -> CAUTION
        }
        protected fun pathName(status: HelioliftSurvey.Status) = when (status) {
            HelioliftSurvey.Status.CLEAR -> label("status.clear")
            HelioliftSurvey.Status.UNLOADED -> production("path.unknown")
            HelioliftSurvey.Status.LENS -> label("status.lens")
            HelioliftSurvey.Status.BLOCKED -> production("path.blocked")
        }

        protected fun ports(ports: Map<String, Port>, selected: Role?, center: BlockPos,
                            export: Boolean, refund: Boolean, industrial: Boolean) {
            for (role in Role.entries) {
                val p = ports.getValue(role.name)
                val tone = when (p.state()) {
                    PortState.UNKNOWN -> UNKNOWN
                    PortState.LINKED -> NORMAL
                    PortState.ABSENT, PortState.UNLINKED -> CAUTION
                }
                rows += Row(portLabel(role, industrial).append("  " + direction(p)), portStatus(p), tone,
                    PortKey(role), role == selected)
            }
            if (selected != null) {
                val p = ports.getValue(selected.name)
                pair("port.outside", plain(direction(p)), EMPHASIS, true)
                pair("port.offset", plain(p.offset().toShortString()))
                pair("port.location", plain(center.offset(p.offset()).toShortString()))
                if (industrial) {
                    when (selected) {
                        Role.COMPUTER -> note(production("port.optical"))
                        Role.PRODUCT -> {
                            pair("site.export", flag(export))
                            pair("site.refund", flag(refund))
                        }
                        else -> note(production("industry.port." + selected.name))
                    }
                } else when (selected) {
                    Role.PRODUCT -> pair("site.export", flag(export))
                    Role.COMPUTER -> note(production("port.optical"))
                    else -> pair("site.refund", flag(refund))
                }
            } else note(production("port.locate"), MUTED, true)
            note(production("port.reach"))
        }

        protected fun pathComparison(local: HelioliftSurvey.Reading, age: Int, beam: Int, center: BlockPos,
                                     beams: Int, openMask: Int, unknownMask: Int, issues: List<Issue>,
                                     condition: String?) {
            val status = path(openMask, unknownMask, issues, beam)
            pair("source.local", local.pathStatus(beam))
            if (condition == null) pair("source.server", production("source.missing"), UNKNOWN)
            else pair("source.server", pathName(status), pathTone(status))
            pair("path.number", plain(channelId(beam)))
            if (local.mounted()) local.channels()[beam].issue()?.let { pair("path.localIssue", plain(it.toShortString())) }
            if (condition != null) {
                issues.firstOrNull { it.beam() == beam }?.let {
                    pair("path.serverIssue", plain(center.offset(it.offset()).toShortString()), pathTone(status))
                    note(production("fault." + it.fault().name), pathTone(status))
                }
                val open = Integer.bitCount(openMask)
                val unknown = Integer.bitCount(unknownMask)
                id("path.clear", open)
                id("path.closed", beams - open - unknown)
                id("path.unverified", unknown)
                note(production("condition." + condition))
            }
            note(production("path.localAge", age))
        }
    }

    private inner class Sheet(val data: Detail, val beam: Int) : SheetRows() {
        private val sample = data.sample()
        private val step = sample.step()
        private val c = data.calibration()
        private val total = data.totals()
        private val station = data.binding()

        private fun amount(v: Long, item: LiftSupply) = when (item) {
            LiftSupply.EU -> units(v, "EU")
            LiftSupply.WATER, LiftSupply.POLYETHYLENE -> units(v, "mB")
            else -> named(v, "items")
        }
        private fun amount(v: Long, key: String): Component {
            if (key == "cwu") return units(v, "CWU")
            val item = LiftSupply.entries.firstOrNull { it.id == key }
            return if (item != null) amount(v, item) else named(v, "items")
        }
        private fun itemName(k: LiftSupply) = production("supply." + k.name)
        private fun goodsName(k: LiftProduct) = production("goods." + k.name)

        fun read(local: HelioliftSurvey.Reading, age: Int, receivedTicks: Int?): List<Row> {
            when (section) {
                WORK -> settlement()
                BUILD -> calibration()
                INPUTS -> inputs()
                OUTPUT -> output()
                PORTS -> ports(data.ports(), port, station.center(), data.export(), data.refund(), false)
                STAR -> star()
                PATH -> pathComparison(local, age, beam, station.center(), c.beams(),
                    sample.openMask(), sample.unknownMask(), sample.issues(), sample.condition())
                JOBS -> jobs()
                COST -> cost()
            }
            note(production("source.sampleAt", data.sampledAt()), MUTED, section != PATH)
            if (receivedTicks != null) note(production("source.received", receivedTicks))
            return rows
        }

        private fun payment(s: Step?) = when (s?.kind()) {
            Kind.BUILD -> production("step.BUILD", count(s.eu()))
            Kind.WORK -> production("step.WORK", count(s.parallel()))
            Kind.NONE -> production("step.NONE")
            null -> production("source.missing")
        }
        private fun expense(s: Step) {
            pair("step.eu", units(s.eu(), "EU"), divider = true)
            pair("step.water", units(s.water(), "mB"))
            pair("step.cwu", units(s.cwu(), "CWU"))
        }

        private fun settlement() {
            val mode = production("mode." + data.mode().name)
            rows += Row(mode, payment(step), if (step == null) UNKNOWN else EMPHASIS)
            sample.autoPause()?.let {
                pair("step.before", production("mode." + sample.modeBefore()!!.name))
                note(production("auto." + it.name), EMPHASIS)
            }
            for (reason in sample.limits()) {
                val tone = when (reason) {
                    Limit.UNCHECKED, Limit.BUDGET, Limit.UNLOADED, Limit.PATH_UNKNOWN, Limit.UNRESOLVED -> UNKNOWN
                    Limit.DRAIN_ONLY, Limit.PAUSED -> MUTED
                    else -> CAUTION
                }
                val hint = production(limitKey(reason))
                val link = where(reason)
                if (link == null) note(hint, tone)
                else jump(hint, link, link.beam?.let { plain(channelId(it)) }, tone)
            }
            if (step != null) {
                pair("step.new", named(step.newStarts(), "jobs"))
                pair("step.finished", named(step.finished(), "jobs"))
            }
            pair("step.active", named(total.active(), "jobs"))
            if (step != null) {
                expense(step)
                id("step.tick", step.tick())
            }
            pair("build.limit", named(c.cap(), "slots"), divider = true)
            pair("star.free", named(total.free(), "jobs"))
            pair("step.charge", named(total.credit(), "credits"))
            pair("step.here", named(total.doneHere(), "jobs"))
            pair("site.enabled", flag(data.enabled()))
            note(production("condition." + sample.condition()), if (sample.condition() == "READY") MUTED else UNKNOWN)
            if (data.mode() == Mode.PAUSED && c.quote() != null)
                jump(production("build.resume", c.target()), Jump(BUILD))
            if (data.mode() == Mode.DRAIN) note(production("mode.drainHint"))
            note(production("step.last"), EMPHASIS, true)
            sample.lastPaid()?.let {
                note(production("source.paidAt", it.tick()))
                note(payment(it), NORMAL)
                expense(it)
            } ?: note(production("source.missing"), UNKNOWN)
            note(production("source.schedule"))
            note(production("source.command"))
        }

        private fun where(reason: Limit): Jump? = when (reason) {
            Limit.RECEIPT, Limit.OUTPUT -> Jump(OUTPUT)
            Limit.EU, Limit.WATER, Limit.SERVICE -> Jump(INPUTS)
            Limit.BUILD_MATERIAL, Limit.CAP -> Jump(BUILD)
            Limit.CWU, Limit.CWU_ROUTE, Limit.CWU_DECLINED -> Jump(PORTS)
            Limit.QUOTA, Limit.OWNER -> Jump(STAR)
            Limit.NO_OPEN_PATH, Limit.NEED_ALL_PATHS, Limit.PATH_UNKNOWN, Limit.JOB_PATH -> {
                val fault = (0 until c.beams()).firstOrNull { b ->
                    val status = path(sample, b)
                    when (reason) {
                        Limit.PATH_UNKNOWN -> status == HelioliftSurvey.Status.UNLOADED
                        Limit.JOB_PATH -> status != HelioliftSurvey.Status.CLEAR &&
                            (0 until c.ranks()).any { data.jobs()[slot(b, it, c.beams())].jobNumber() > 0 }
                        else -> status != HelioliftSurvey.Status.CLEAR
                    }
                }
                fault?.let { Jump(PATH, it) }
            }
            else -> null
        }

        private fun calibration() {
            pair("build.shell", production(if (c.built()) "build.paidShell" else "build.openShell"), EMPHASIS)
            pair("build.unlocked", plain(c.unlocked().toString() + " / " + c.slots()))
            val quote = c.quote()
            pair("build.goal", if (quote == null) production("build.none") else named(c.target(), "slots"))
            pair("build.next", named(c.nextLimit(), "slots"))
            pair("build.limit", named(c.cap(), "slots"))
            if (quote != null) {
                if (quote.segment() == 0) note(production("build.shell"), EMPHASIS, true)
                else {
                    val i = quote.segment() - 1
                    val b = i % c.beams()
                    val layer = i / c.beams()
                    jump(production("job.location", b + 1, layer + 1, i + 1), Jump(JOBS, b, layer))
                }
                pair("build.segment", units(quote.segmentDueEU(), "EU"), EMPHASIS)
                pair("build.target", units(quote.targetDueEU(), "EU"))
                pair("input.balance", units(data.supply().getValue(LiftSupply.EU.id).balance(), "EU"))
                if (data.mode() == Mode.PAUSED) note(production("build.resume", c.target()))
                sample.limits().filter { it == Limit.NEED_ALL_PATHS || it == Limit.BUILD_MATERIAL || it == Limit.EU }
                    .forEach { note(production(limitKey(it)), CAUTION) }
            }
            pair("build.paid", units(c.paidConstruction(), "EU"))
            if (quote == null) {
                note(production("source.unquoted"), MUTED)
                return
            }
            note(production("build.overlap"))
            materials("build.segmentList", quote.segmentMaterials())
            materials("build.goalList", quote.targetMaterials())
        }

        private fun materials(title: String, items: Map<String, Material>) {
            note(production(title), EMPHASIS, true)
            for (key in LiftSupply.entries) {
                val m = items[key.id] ?: continue
                note(itemName(key), NORMAL, true)
                pair("build.required", amount(m.required(), key))
                pair("input.balance", amount(m.balance(), key))
                pair("build.shortage", amount(m.shortage(), key), if (m.shortage() > 0) CAUTION else NORMAL)
            }
        }

        private fun inputs() {
            val stock = data.supply()
            val eu = LiftSupply.EU
            val water = LiftSupply.WATER
            pair("input.energy", amount(stock.getValue(eu.id).balance(), eu), EMPHASIS)
            pair("input.water", amount(stock.getValue(water.id).balance(), water), EMPHASIS)
            if (step == null) pair("step.global", production("source.missing"), UNKNOWN)
            else {
                id("step.tick", step.tick())
                expense(step)
            }
            pair("step.charge", named(total.credit(), "credits"))
            pair("site.refund", flag(data.refund()))
            if (data.mode() == Mode.PAUSED) note(production("input.paused"))
            note(production("input.inspect"), MUTED, true)
            val liquids = listOf(water, LiftSupply.POLYETHYLENE)
            for (key in listOf(eu) + liquids + LiftSupply.entries.filter { it != eu && it !in liquids }) {
                val s = stock.getValue(key.id)
                val selected = key == supply
                rows += Row(itemName(key), amount(s.balance(), key), if (selected) EMPHASIS else NORMAL,
                    SupplyKey(key), selected, divider = key == water || key == LiftSupply.TITANIUM)
                if (!selected) continue
                note(plain(key.id))
                pair("input.room", amount(s.room(), key))
                pair("input.received", amount(s.received(), key))
                pair("input.spent", amount(s.spent(), key))
                pair("input.returned", amount(s.returned(), key))
                note(production(when (key) {
                    eu -> "input.east"
                    in liquids -> "input.west"
                    else -> "input.south"
                }))
            }
        }

        private fun output() {
            pair("site.export", flag(data.export()), EMPHASIS)
            val products = data.products()
            val available = room(products)
            note(production("product.room", count(available)), if (available == 0L) CAUTION else NORMAL)
            for (item in LiftProduct.entries) {
                val stock = products.getValue(item.id)
                val missing = item.pieces - space(stock)
                if (missing > 0) note(production("product.need", count(missing), goodsName(item)), CAUTION)
            }
            note(production("product.downstream"))
            for (item in LiftProduct.entries) {
                val stock = products.getValue(item.id)
                note(goodsName(item), EMPHASIS, true)
                pair("product.reserved", named(stock.reserved(), "items"))
                pair("product.waiting", named(stock.waiting(), "items"))
                pair("product.inTransit", named(stock.inTransit(), "items"), if (stock.inTransit() > 0) UNKNOWN else NORMAL)
                pair("product.delivered", named(stock.delivered(), "items"))
                pair("product.capacity", named(stock.capacity(), "items"))
            }
            val ticket = data.receipt()
            note(production("receipt.title"), EMPHASIS, true)
            if (ticket == null) return note(production("receipt.none"))
            pair("receipt.number", plain(ticket.number()))
            pair("receipt.flow", production("flow." + ticket.flow()))
            note(plain(ticket.key()), NORMAL)
            pair("receipt.requested", amount(ticket.quantity(), ticket.key()))
            when (ticket.state()) {
                ReceiptState.CONFIRMED -> note(production("receipt.CONFIRMED",
                    amount(ticket.accepted()!!, ticket.key()), amount(ticket.quantity(), ticket.key())), NORMAL)
                ReceiptState.PENDING -> note(production("receipt.PENDING"), UNKNOWN)
                ReceiptState.CONFLICT -> note(production("receipt.CONFLICT"), CAUTION)
            }
        }

        private fun star() {
            pair("star.spectrum", plain(station.spectrum()), EMPHASIS)
            note(production("star.all"), EMPHASIS, true)
            pair("star.issued", named(total.issued(), "jobs"))
            pair("star.free", named(total.free(), "jobs"))
            pair("step.active", named(total.active(), "jobs"))
            pair("star.completed", named(total.completed(), "jobs"))
            pair("star.lost", named(total.lost(), "jobs"))
            note(production("star.here"), EMPHASIS, true)
            pair("star.started", named(total.startedHere(), "jobs"))
            pair("step.here", named(total.doneHere(), "jobs"))
            pair("star.lost", named(total.lostHere(), "jobs"))
            id("star.packs", count(total.packs()))
            pair("step.charge", named(total.credit(), "credits"))
            note(production("site.credits"))
            pair("site.enabled", flag(data.enabled()), divider = true)
            pair("site.export", flag(data.export()))
            pair("site.refund", flag(data.refund()))
            val reason = data.controlReason()
            note(production("control." + (reason?.name ?: "CHECK")), if (reason == null) MUTED else CAUTION)
            note(plain("/heliolift_production"), NORMAL)
            note(production("source.command"))
            note(production("site.identity", station.system(), station.star()), NORMAL, true)
            id("site.project", station.project())
            id("site.generation", station.generation())
            id("site.connection", station.connection())
            note(production("site.revision", station.revision()))
            id("site.frame", data.frame())
        }

        private fun jobs() {
            pair("path.number", plain(channelId(beam)))
            val status = path(sample, beam)
            pair("source.server", pathName(status), pathTone(status))
            repeat(c.ranks()) { layer ->
                val i = slot(beam, layer, c.beams())
                val job = data.jobs()[i]
                val filled = job.jobNumber() > 0
                val state = when {
                    i >= c.unlocked() -> production("job.locked")
                    !filled -> production("job.idle")
                    else -> production("job.number", job.jobNumber())
                }
                rows += Row(production("job.slot", layer + 1, i + 1), state,
                    if (filled) EMPHASIS else MUTED, JobKey(beam, layer, job.jobNumber()), layer == rank)
                if (filled) rows += Row(production("step.paidTicks", job.progress()), progress = job.progress())
            }
            note(production("job.discrete"))
        }

        private fun cost() {
            val i = slot(beam, rank, c.beams())
            val value = HelioliftTariff.weight(rank)
            note(production("job.location", beam + 1, rank + 1, i + 1), EMPHASIS)
            note(production("step.price"), NORMAL)
            pair("step.eu", units(value * HelioliftTariff.UNIT, "EU"))
            pair("step.water", units(value, "mB"))
            pair("step.cwu", units(if (rank == 0) 0 else 4, "CWU"))
            note(production("job.discrete"))
            note(production("step.global"), EMPHASIS, true)
            note(payment(step), if (step == null) UNKNOWN else NORMAL)
            if (step != null) {
                expense(step)
                id("step.tick", step.tick())
            }
        }
    }
}
