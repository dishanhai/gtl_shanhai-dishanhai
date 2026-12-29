package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Section.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Tone.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftEnergy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.registries.ForgeRegistries

/** Registry names for both the editor and inspector. Missing registrations keep their exact IDs. */
internal fun industrialResource(id: String, fluid: Boolean): Component {
    val key = ResourceLocation.tryParse(id) ?: return plain(id)
    if (fluid) {
        if (!ForgeRegistries.FLUIDS.containsKey(key)) return plain(id)
        return ForgeRegistries.FLUIDS.getValue(key)?.let { FluidStack(it, 1).displayName } ?: plain(id)
    }
    if (!ForgeRegistries.ITEMS.containsKey(key)) return plain(id)
    return ForgeRegistries.ITEMS.getValue(key)?.defaultInstance?.hoverName ?: plain(id)
}

internal fun paceText(pace: Pace): Component = planText("pace." + pace.name, pace.work())

internal fun batchTimes(): Component = planText("pace.times", Pace.BASE.ticksPerBatch(),
    Pace.MILLENNIUM.ticksPerBatch(), Pace.BOTH.ticksPerBatch())

/** A read-only sheet of the selected industrial plan. No command, sampled rate or network stock is inferred here. */
internal class HelioliftIndustrialReadout(
    private val view: View, private val machine: HelioliftMachineState,
    private val data: Industrial, private val plan: Plan, private val beam: Int, private val rank: Int,
    private val stockId: String?, private val resource: (String, Boolean) -> Component
) : SheetRows() {
    private val price = HelioliftTariff.of(view.tier())
    private val center = machine.target().anchor().subtract(price.layout.anchor())
    private val step = data.step()
    private val active = view.progress().count { it > 0 }

    fun read(section: Section, port: Role?, local: HelioliftSurvey.Reading, localAge: Int, age: Int?): List<Row> {
        when (section) {
            WORK -> settlement()
            BUILD -> calibration()
            INPUTS -> stock(false)
            OUTPUT -> stock(true)
            PORTS -> {
                ports(machine.ports(), port, center, view.export(), machine.refund(), true)
                if (machine.unified()) {
                    note(planText("pace.millennium"))
                    note(planText("pace.harvester"))
                }
            }
            STAR -> station()
            PATH -> pathComparison(local, localAge, beam, center, price.beams, step?.openMask() ?: 0,
                step?.unknownMask() ?: 0, step?.issues().orEmpty(), step?.condition())
            JOBS -> jobs()
            COST -> cost()
        }
        note(production("source.sampleAt", machine.sampledAt()), MUTED, section != PATH)
        if (age != null) note(production("source.received", age))
        return rows
    }

    private fun slots(n: Int) = named(n, "slots")
    private fun quantity(n: Long, fluid: Boolean) = if (fluid) units(n, "mB") else named(n, "items")
    private fun title() = plain("#" + (view.selected() + 1) + "  ").append(industrialPlanName(plan.name()))
    private fun payment(pulse: Pulse?) = when {
        pulse == null -> production("source.missing")
        pulse.parallel() == 0 -> production("step.NONE")
        else -> production("step.WORK", count(pulse.parallel()))
    }

    // Industrial energy and computation accrue per paid slot-tick. Water is debited once per start.
    private fun energy(ticks: Long) {
        pair("step.eu", units(HelioliftEnergy.perSlot(view.tier(), machine.unified()) * ticks.toBigInteger(), "EU"))
        pair("step.cwu", units(CWU * ticks, "CWU"))
    }

    private fun expense(pulse: Pulse) {
        if (machine.unified()) pulse.pace()?.let { note(paceText(it), EMPHASIS) }
        energy(pulse.parallel().toLong())
        pair("industry.water", units(water(view.tier()) * pulse.starts(), "mB"))
    }

    private fun settlement() {
        rows += Row(production("mode." + view.mode()), payment(step), if (step == null) UNKNOWN else EMPHASIS)
        val complete = HelioliftPlannerControls.reachedTarget(view)
        val limit = view.limit().removePrefix("gt_shanhai.heliolift.limit.")
        if (step != null && limit.isNotEmpty() && !(complete && limit == "quota")) {
            // The scheduler reports "beam" for both known obstructions and unloaded chunks.
            // Only point at affected beams assigned to this plan, even if an earlier idle ray is also broken.
            val issue = if (limit == "beam") step.issues().filter { fault ->
                plan.orders().any { order -> order.groups().any { it.mask() and (1 shl fault.beam()) != 0 } }
            }.minByOrNull { if (it.fault() == Fault.UNLOADED) 1 else 0 } else null
            val reason = if (limit == "beam" && (issue == null || issue.fault() == Fault.UNLOADED))
                production("industry.pathPending") else Component.translatable(view.limit())
            val target = when (limit) {
                "beam" -> issue?.let { Jump(PATH, it.beam()) }
                "energy", "cwu", "input" -> Jump(PORTS)
                "held", "stock", "output" -> Jump(OUTPUT)
                "water", "stabilizer", "matrix", "coil", "sync", "sample" -> Jump(INPUTS)
                "cap" -> Jump(BUILD)
                "quota" -> Jump(STAR)
                else -> null
            }
            if (target == null) note(reason, CAUTION)
            else jump(reason, target, target.beam?.let { plain(channelId(it)) }, CAUTION)
        }
        if (complete) note(planText("complete"), EMPHASIS)
        else if (view.mode() == "DRAIN") note(production("mode.drainHint"))
        if (view.pending() > 0) {
            // A finite order can pause on its last paid tick while all its products are still here.
            val (items, fluid) = HelioliftPlannerControls.quantity(data) { it.waiting() }
            val value = when {
                items.signum() == 0 -> units(fluid, "mB")
                fluid.signum() == 0 -> named(items, "items")
                else -> named(items, "items").copy().append(" · ").append(units(fluid, "mB"))
            }
            val output = Jump(OUTPUT)
            if (rows.any { it.action == output }) pair("industry.waiting", value, EMPHASIS)
            else jump(production("industry.waiting"), output, value)
        }
        pair("industry.plan", title())
        if (machine.unified()) pair("industry.harvester", production(if (data.harvesterLinked()) "port.LINKED" else "port.UNLINKED"))
        pair("industry.active", slots(active))
        if (step != null) {
            pair("step.new", slots(step.starts()))
            pair("step.finished", slots(step.finished()))
            expense(step)
            id("step.tick", step.tick())
            note(production("condition." + step.condition()), if (step.condition() == "READY") MUTED else UNKNOWN)
        }
        pair("build.limit", slots(view.cap()), divider = true)
        pair("star.free", slots(view.free()))
        pair("site.export", flag(view.export()))
        pair("site.refund", flag(machine.refund()))
        note(production("step.last"), EMPHASIS, true)
        data.lastPaid()?.let {
            note(production("source.paidAt", it.tick()))
            note(payment(it), NORMAL)
            expense(it)
        } ?: note(production("source.missing"), UNKNOWN)
        note(production("source.schedule"))
    }

    private fun calibration() {
        pair("build.unlocked", plain(view.unlocked().toString() + " / " + price.slots), EMPHASIS)
        pair("build.limit", slots(view.cap()))
        pair("build.paid", units(machine.paidConstruction(), "EU"))
        note(production("industry.parts"), EMPHASIS, true)
        rows += Row(resource(COIL, false), flag(data.coil()))
        if (view.tier() == Tier.O) rows += Row(resource(SYNC, false), flag(data.sync()))
        pair("industry.credits", named(data.credit(), "credits"))
        note(production("industry.samples"), EMPHASIS, true)
        for (recipe in recipes()) {
            val value = when {
                recipe.family() == Family.SEPARATION -> production("industry.noSample")
                recipe.id() in view.calibrated() -> planText("calibrated")
                else -> planText("first")
            }
            rows += Row(Component.translatable(recipe.translationKey()), value)
        }
    }

    private fun recipes() = plan.orders().distinctBy { it.recipe() }.map { requireNotNull(HelioliftRecipe.find(it.recipe())) }

    /** A calibrant can also be an output. It has two independent ledgers even when IDs match. */
    private fun stock(output: Boolean) {
        if (output) {
            pair("site.export", flag(view.export()), EMPHASIS)
            note(production("industry.output"))
        } else {
            pair("site.refund", flag(machine.refund()))
            pair("industry.credits", named(data.credit(), "credits"))
            note(production("industry.input"))
        }
        val current = linkedSetOf<String>()
        if (!output) {
            current += WATER
            current += STABILIZER
        }
        for (recipe in recipes()) {
            if (!output) {
                if (recipe.family() == Family.SEPARATION) continue
                current += COIL
                current += MATRIX
                if (recipe.family() == Family.RING) current += SYNC
            }
            for (product in recipe.outputs()) current += product.id()
        }
        // Preserve plan order on updates and keep receipts from earlier plans visible below it.
        val entries = data.stock()
        val history = entries.keys.filter { id ->
            val item = entries.getValue(id)
            id !in current && if (output) item.waiting() > 0 || item.delivered() > 0 else item.received() > 0
        }.sorted()
        for (id in current + history) {
            val item = entries.getValue(id)
            val selected = id == stockId
            fun amount(n: Long) = quantity(n, item.fluid())
            if (id == history.firstOrNull()) note(production("industry.history"), MUTED, true)
            val value = if (output) item.waiting() else item.balance()
            rows += Row(resource(id, item.fluid()), amount(value), if (selected) EMPHASIS else NORMAL,
                StockKey(id), selected)
            if (!selected) continue
            note(plain(id))
            if (output) {
                pair("product.reserved", amount(item.reserved()))
                pair("industry.waiting", amount(item.waiting()))
                pair("industry.delivered", amount(item.delivered()))
                pair("industry.capacity", amount(item.capacity()))
            } else {
                pair("input.received", amount(item.received()))
                pair("input.spent", amount(item.spent()))
                pair("input.returned", amount(item.returned()))
            }
        }
    }

    private fun station() {
        pair("industry.plan", title(), EMPHASIS)
        pair("star.free", slots(view.free()))
        note(production("industry.lifetime"), EMPHASIS, true)
        pair("industry.active", slots(active))
        pair("star.completed", slots(data.done()))
        pair("star.lost", slots(data.lost()))
        id("industry.paid", count(data.paidSlots()))
        if (machine.unified()) id("industry.extra", count(data.extraWork()))
        energy(data.paidSlots())
        pair("industry.water", units(data.stock().getValue(WATER).spent(), "mB"))
        val target = machine.target()
        pair("industry.system", plain(view.system()), divider = true)
        id("industry.dimension", target.dimension())
        id("industry.anchor", target.anchor().toShortString())
        id("site.project", target.project())
        id("site.generation", target.generation())
        id("site.connection", machine.connection())
        id("site.frame", machine.frame())
    }

    private fun jobs() {
        pair("path.number", plain(channelId(beam)))
        val status = HelioliftProductionReadout.path(step, beam)
        pair("source.server", if (step == null) production("source.missing") else pathName(status), pathTone(status))
        repeat(price.ranks) { layer ->
            val slot = HelioliftProductionReadout.slot(beam, layer, price.beams)
            val index = plan.orders().indexOfFirst { order ->
                order.groups().any { it.layer() == layer + 1 && it.mask() and (1 shl beam) != 0 }
            }
            val order = plan.orders().getOrNull(index)
            val recipe = order?.let { HelioliftRecipe.find(it.recipe()) }
            val value = when {
                slot >= view.unlocked() -> production("job.locked")
                recipe == null -> production("job.idle")
                else -> Component.translatable(recipe.translationKey())
            }
            val progress = view.progress()[slot]
            rows += Row(production("job.slot", layer + 1, slot + 1), value, if (progress > 0) EMPHASIS else MUTED,
                IndustrialSlot(beam, layer, view.revision()), layer == rank)
            if (recipe == null) return@repeat
            val key = if (machine.unified()) "industry.progress" else "step.paidTicks"
            rows += Row(production(key, progress), progress = progress)
            if (layer != rank) return@repeat
            val group = order.groups().first { it.layer() == layer + 1 && it.mask() and (1 shl beam) != 0 }
            id("industry.order", index + 1)
            id("industry.group", (0 until price.beams).filter { group.mask() and (1 shl it) != 0 }
                .joinToString(" + ") { channelId(it) })
            id("industry.batches", count(view.completed()[index]))
            val goal = when (order.policy()) {
                Policy.LOOP -> null
                Policy.BATCHES -> plain(count(order.target()))
                else -> recipe.outputs()[order.product()].let {
                    resource(it.id(), it.fluid()).copy().append("  ").append(quantity(order.target(), it.fluid()))
                }
            }
            val policy = planText("policy." + order.policy().name)
            // This is the operator's requested level. A machine snapshot contains no live ME inventory.
            rows += Row(if (goal == null) policy else production("industry.goal").append(" · ").append(policy), goal)
        }
        if (machine.unified()) note(batchTimes()) else note(production("job.discrete"))
    }

    private fun cost() {
        val i = HelioliftProductionReadout.slot(beam, rank, price.beams)
        note(production("job.location", beam + 1, rank + 1, i + 1), EMPHASIS)
        if (i >= view.unlocked()) note(production("job.locked"))
        note(production("step.price"), NORMAL)
        energy(1)
        pair("industry.firstWater", units(water(view.tier()), "mB"))
        if (machine.unified()) note(batchTimes()) else note(production("job.discrete"))
        note(production("step.global"), EMPHASIS, true)
        note(payment(step), if (step == null) UNKNOWN else NORMAL)
        if (step != null) {
            expense(step)
            id("step.tick", step.tick())
        }
    }
}
