package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.PortState
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request
import net.minecraft.core.BlockPos
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.math.BigInteger
import java.util.Locale

private val PRESET_NAMES = listOf("超并行仓", "递归逆转", "日相地脉", "星门基座")

internal fun industrialPlanName(name: String): Component {
    val index = PRESET_NAMES.indexOf(name)
    return if (index < 0) plain(name) else planText("preset.$index")
}

internal object HelioliftPlannerControls {
    fun calibrating(v: View) = v.mode() == "UPGRADE" || (v.machine()?.calibrationTarget() ?: 0) > v.unlocked()
    fun idle(v: View) = v.mode() == "PAUSED" && !calibrating(v) && v.progress().none { it > 0 }
    fun canDrain(v: View) = !calibrating(v) && (v.mode() == "PAUSED" || v.mode() == "RUN") &&
        v.progress().any { it > 0 }

    fun canSelect(v: View) = idle(v) && (v.selected() >= 0 || v.pending() == 0L)

    fun canReturn(v: View) = idle(v) && v.selected() >= 0 && v.pending() == 0L &&
        v.machine()?.industrial()?.stock()?.values?.any { it.balance() > 0 || it.waiting() > 0 } != true

    /** The original channel has neither a paid bill nor a target. Never offer a guessed target on it. */
    fun targets(v: View): IntRange {
        val machine = v.machine() ?: return IntRange.EMPTY
        if (v.mode() != "PAUSED" || v.selected() >= 0 || v.free() <= 0 || v.pending() != 0L ||
            v.progress().any { it > 0 }) return IntRange.EMPTY
        val target = machine.calibrationTarget()
        val bounds = v.unlocked() + 1..HelioliftTariff.of(v.tier()).nextLimit(v.unlocked())
        return when {
            target == v.unlocked() -> bounds
            target in bounds -> target..target
            else -> IntRange.EMPTY
        }
    }

    data class Charge(val supply: LiftSupply, val required: Long, val stored: Long) {
        val missing get() = (required - stored).coerceAtLeast(0L)
    }

    data class Quantity(val items: BigInteger, val fluid: BigInteger)

    /** The legacy pending total has no unit. Only combine resources with the same medium. */
    fun quantity(industry: Industrial, read: (Stock) -> Long): Quantity {
        var items = BigInteger.ZERO
        var fluid = BigInteger.ZERO
        for (resource in industry.stock().values) {
            val amount = read(resource).toBigInteger()
            if (resource.fluid()) fluid += amount else items += amount
        }
        return Quantity(items, fluid)
    }

    /** Match the station's cumulative bill, including a partially paid shell or slot. */
    fun quote(v: View, target: Int): List<Charge> {
        if (target !in targets(v)) return emptyList()
        val machine = requireNotNull(v.machine())
        val price = HelioliftTariff.of(v.tier())
        val built = machine.paidConstruction() >= price.fabrication
        return (listOf(LiftSupply.EU) + LiftSupply.entries.filter { it != LiftSupply.EU && it != LiftSupply.WATER })
            .mapNotNull { key ->
                val need = if (key == LiftSupply.EU) price.powerBill(target) - machine.paidConstruction()
                    else price.installation(key, target) - if (built) price.installation(key, v.unlocked()) else 0L
                if (need > 0L) Charge(key, need, machine.balances().getValue(key.id)) else null
            }
    }

    fun sameStation(a: View, b: View) = a.system() == b.system() && a.tier() == b.tier() &&
        a.machine()?.target() == b.machine()?.target() && a.machine()?.connection() == b.machine()?.connection()

    /** Server ticks can change an order or quote without changing the control revision. */
    fun validAction(v: View, action: Action, slot: Int = -1): Boolean {
        if (action.extended() && v.machine() == null) return false
        if (action != Action.SAVE && !action.valid(slot, null)) return false
        return when (action) {
            Action.CAP -> slot in 0..HelioliftTariff.of(v.tier()).slots && slot != v.cap()
            Action.UPGRADE -> slot in targets(v)
            Action.REFUND_ON, Action.REFUND_OFF -> v.mode() == "PAUSED" && v.machine()?.refund() == (action == Action.REFUND_OFF)
            Action.RELINK -> v.mode() == "PAUSED"
            Action.RUN -> canRun(v)
            Action.PAUSE -> v.mode() != "PAUSED"
            Action.DRAIN -> canDrain(v)
            Action.EXPORT_ON, Action.EXPORT_OFF -> v.export() == (action == Action.EXPORT_OFF)
            Action.SAVE -> idle(v) && slot in 0..7 && v.unlocked() > 0
            Action.SELECT -> canSelect(v) && slot != v.selected() && v.plans().containsKey(slot)
            Action.CLASSIC -> canReturn(v)
            Action.RESET -> idle(v) && v.selected() >= 0
            Action.VIEW -> false
        }
    }

    fun stillValid(previous: View, current: View, action: Action, slot: Int): Boolean {
        if (previous === current) return validAction(current, action, slot)
        if (!sameStation(previous, current) || previous.revision() != current.revision() ||
            previous.mode() != current.mode() || previous.selected() != current.selected() ||
            !validAction(current, action, slot)) return false
        return when (action) {
            Action.UPGRADE -> previous.unlocked() == current.unlocked() && quote(previous, slot) == quote(current, slot)
            Action.CAP -> previous.cap() == current.cap()
            Action.RELINK -> previous.machine()?.ports() == current.machine()?.ports()
            Action.RUN -> previous.calibrated() == current.calibrated()
            else -> true
        }
    }

    /** Completion refers to production. Goods may still be waiting for the export grid. */
    fun reachedTarget(v: View): Boolean {
        if (v.mode() != "PAUSED" || v.progress().any { it > 0 }) return false
        val orders = v.plans()[v.selected()]?.orders() ?: return false
        return orders.isNotEmpty() && orders.indices.all { i ->
            val order = orders[i]
            if (order.policy() != Policy.BATCHES && order.policy() != Policy.AMOUNT) return@all false
            val recipe = HelioliftRecipe.find(order.recipe()) ?: return@all false
            v.completed().getOrNull(i) == order.batches(recipe)
        }
    }

    fun canRun(v: View): Boolean {
        if (calibrating(v) || v.mode() != "PAUSED" && v.mode() != "DRAIN") return false
        // In-flight groups have already spent their quota and may resume even when no new group can start.
        if (v.progress().any { it > 0 }) return true
        if (v.selected() < 0) return v.unlocked() > 0 && v.free() > 0
        val orders = v.plans()[v.selected()]?.orders() ?: return false
        return orders.indices.any { index ->
            val order = orders[index]
            val recipe = HelioliftRecipe.find(order.recipe()) ?: return@any false
            val completed = v.completed().getOrNull(index) ?: return@any false
            recipe.beams() <= v.free() && completed < order.batches(recipe)
        }
    }

    fun saveHint(previous: Plan, next: Plan) =
        if (previous.orders() == next.orders()) "renameOnly" else "overwrite"

    fun extend(draft: HelioliftPlanDraft, previous: View, current: View): Boolean {
        if (!sameStation(previous, current) || previous.revision() != current.revision() || draft.tier != current.tier() ||
            draft.unlocked != previous.unlocked() || current.unlocked() <= draft.unlocked) return false
        draft.extend(current.unlocked())
        return true
    }
}

/** All station changes go through an explicit, revision-bound confirmation. Editing affects only the local draft. */
internal class HelioliftPlanner(
    anchor: BlockPos, tier: Tier, dimension: ResourceLocation, wire: Connection?, attached: () -> Boolean,
    announce: () -> Unit, private val purged: () -> Unit, private val leave: () -> Unit
) : HelioliftPlanPanel(announce), AutoCloseable {
    private enum class Page { WORK, PLAN, RECIPES, PRESETS, RECIPE, ORDER, GROUP, FIELD, CONFIRM }
    private class Confirmation(
        val from: Page, val title: Component, val lines: List<Component>,
        val basis: View?, val action: Action? = null, val slot: Int = -1, val commit: () -> Unit
    )

    private val session = HelioliftPlanSession(anchor, tier, attached, HelioliftPlanSession.Channel(wire, dimension),
        received = ::received).also { it.withdrawn = ::withdraw }
    private var lastView: View? = null
    private var page = Page.WORK
    private var previous = Page.WORK
    private var notice: Component? = null
    private var draft: HelioliftPlanDraft? = null
    private var confirm: Confirmation? = null
    private var detail = HelioliftRecipe.all().first()
    private var groupIndex = 0
    private var layer = 1
    private var mask = 1
    private var prompt: Component = Component.empty()
    private var setting: Pair<View, Action>? = null
    private var seen = State.LOADING
    private val productNames = mutableMapOf<String, Component>()
    private val presets = mutableMapOf<Pair<Tier, Int>, List<Plan>>()
    private var inventory = emptyList<Component>()

    private fun received(request: Request, view: View) {
        refresh(view, if (request.action() == Action.SAVE) request.slot() else null)
        if (request.action() != Action.VIEW) {
            visit(if (request.action() == Action.SAVE) Page.PLAN else Page.WORK)
            notice = planText("accepted", actionName(request.action()))
        }
    }

    private fun refresh(view: View, saved: Int? = null) {
        val prior = lastView
        if (prior != null && !HelioliftPlannerControls.sameStation(prior, view)) withdraw()
        val old = draft
        val switched = prior != null && old != null && old.unlocked != view.unlocked() &&
            !HelioliftPlannerControls.extend(old, prior, view)
        lastView = view
        inventory = view.machine()?.industrial()?.let { industry ->
            fun line(key: String, read: (Stock) -> Long): Component {
                val (items, fluid) = HelioliftPlannerControls.quantity(industry, read)
                return planText("control.$key", amount(items), amount(fluid))
            }
            listOf(line("held", Stock::balance), line("waiting", Stock::waiting), line("delivered", Stock::delivered))
        }.orEmpty()
        if (prior == null || prior.revision() != view.revision() || prior.mode() != view.mode()) {
            notice = null
            resetInput()
        }
        val replaced = old != null && !old.dirty && old.base != view.plans()[old.slot]
        if (old == null || switched || saved != null || replaced) {
            val slot = when {
                saved != null -> saved
                old == null || switched -> view.selected().coerceAtLeast(0)
                else -> old.slot
            }
            load(view, slot)
            if (switched || replaced && saved == null) visit(Page.WORK)
        }
        recheck(view)
    }

    private fun load(view: View, slot: Int) {
        draft = HelioliftPlanDraft(view.tier(), view.unlocked(), slot, view.plans()[slot])
    }

    /** Drop callbacks as well as visible rows: a field or an uncommitted prompt may capture a whole plan. */
    private fun withdraw() {
        lastView = null
        draft = null
        previous = Page.WORK
        detail = HelioliftRecipe.all().first()
        layer = 1
        mask = 1
        groupIndex = 0
        productNames.clear()
        presets.clear()
        inventory = emptyList()
        visit(Page.WORK)
        purged()
    }

    override fun close() = session.close()

    fun tick(active: Boolean) {
        tickInput(active)
        session.check(poll = active)
        beforeInput()
    }

    override fun beforeInput() {
        session.check()
        val current = session.state
        if (current != seen) {
            seen = current
            resetInput()
        }
        val currentView = session.view ?: return
        // Rejections may include a newer view. They never pass through the acceptance callback.
        if (currentView !== lastView) refresh(currentView)
    }

    /** Revalidate once per fresh snapshot, then again on commit. Never silently replace a displayed quote. */
    private fun recheck(currentView: View) {
        val question = confirm
        if (question?.basis != null && question.action != null &&
            !HelioliftPlannerControls.stillValid(question.basis, currentView, question.action, question.slot)) {
            visit(question.from)
            notice = planText("changed")
        }
        setting?.let { (basis, action) ->
            if (!HelioliftPlannerControls.sameStation(basis, currentView) || basis.revision() != currentView.revision() ||
                basis.mode() != currentView.mode() || action == Action.CAP && basis.cap() != currentView.cap() ||
                action == Action.UPGRADE &&
                HelioliftPlannerControls.targets(basis) != HelioliftPlannerControls.targets(currentView)) {
                visit(Page.WORK)
                notice = planText("changed")
            }
        }
    }

    private fun visit(target: Page) {
        page = target
        confirm = null
        notice = null
        setting = null
        prompt = Component.empty()
        applyText = null
        pageChanged()
    }

    override fun back() {
        when (page) {
            Page.FIELD -> visit(previous)
            Page.CONFIRM -> visit(confirm?.from ?: Page.WORK)
            Page.GROUP -> visit(Page.ORDER)
            Page.ORDER, Page.PRESETS, Page.RECIPES -> visit(Page.PLAN)
            Page.RECIPE -> visit(Page.RECIPES)
            Page.PLAN -> visit(Page.WORK)
            Page.WORK -> if (draft?.dirty == true && session.view != null)
                discard(leave) else leave()
        }
    }

    private fun discard(action: () -> Unit) {
        confirm = Confirmation(page, planText("discard"), listOf(planText("discardHint")), null, commit = action)
        page = Page.CONFIRM
        pageChanged()
    }

    override fun header(): List<Cell> {
        if (page == Page.CONFIRM || page == Page.FIELD || session.view == null || session.state == State.WAITING)
            return listOf(Cell(planText("title"), weight = 3), Cell(planText("back"), action = ::back))
        return listOf(
            Cell(planText("work"), selected = page == Page.WORK) { visit(Page.WORK) },
            Cell(planText("plans"), selected = page == Page.PLAN || page == Page.ORDER || page == Page.GROUP ||
                page == Page.PRESETS) { visit(Page.PLAN) },
            Cell(planText("recipes"), selected = page == Page.RECIPES || page == Page.RECIPE) { visit(Page.RECIPES) },
            Cell(planText("back"), action = ::back)
        )
    }

    override fun status(): Component {
        val view = session.view
        if (view == null || session.state == State.WAITING) return planText("state.${session.state.name}")
        if (page == Page.WORK && (session.state == State.UNCERTAIN || session.state == State.REJECTED))
            return planText("state.${session.state.name}")
        notice?.let { return it }
        if (page == Page.WORK) return planText("current", view.system(), HelioliftArt.tier(view.tier()))
        return planText("summary", view.system(), HelioliftArt.tier(view.tier()), production("mode.${view.mode()}"),
            activePlan(view))
    }

    private fun activePlan(view: View): Component {
        val plan = view.plans()[view.selected()] ?: return planText("classic")
        return slotLabel(view.selected(), plan.name())
    }

    private fun slotLabel(slot: Int, name: String) = plain("#${slot + 1}  ").append(industrialPlanName(name))

    private fun recipeName(id: String): Component = HelioliftRecipe.find(id)?.let {
        Component.translatable(it.translationKey())
    } ?: plain(id)

    private fun productName(p: Product) = productNames.getOrPut(p.id()) {
        industrialResource(p.id(), p.fluid())
    }

    private fun amount(v: Number) = String.format(Locale.ROOT, "%,d", v)
    private fun items(n: Long) =
        if (n == 1L) production("unit.items.one", amount(n)) else planText("items", amount(n))
    private fun amount(p: Product, v: Long) = if (p.fluid()) planText("mb", amount(v)) else items(v)
    private fun actionName(action: Action) =
        planText(if (action.extended()) "control.action.${action.name}" else "action.${action.name}")
    private fun policyName(policy: Policy) = planText("policy.${policy.name}")

    private fun goal(order: Order): Component {
        val policy = order.policy()
        if (policy == Policy.LOOP) return policyName(policy)
        if (policy == Policy.BATCHES) return planText("totalBatches", amount(order.target()))
        val product = HelioliftRecipe.find(order.recipe())?.outputs()?.getOrNull(order.product())
            ?: return policyName(policy)
        return planText("productGoal", policyName(policy), amount(product, order.target()), productName(product))
    }

    private fun orderLine(index: Int, order: Order) =
        planText("line", index + 1, recipeName(order.recipe()), order.groups().size, goal(order))

    override fun content(canvas: HelioliftCanvas) {
        val v = session.view
        val d = draft
        if (v == null || d == null) {
            if (session.state == State.UNCERTAIN || session.state == State.REJECTED)
                paragraph(canvas, planText("state.${session.state.name}"), true)
            paragraph(canvas, planText("access"))
            if (session.state == State.UNAVAILABLE) paragraph(canvas, planText("serverHint"))
            if (session.state != State.LOADING && session.state != State.WAITING && session.state != State.UNSUPPORTED)
                row(Cell(planText("control.retry"), primary = true) { session.retry() })
            return
        }
        when (page) {
            Page.WORK -> work(canvas, v)
            Page.PLAN -> plans(canvas, v, d)
            Page.RECIPES -> catalog(v)
            Page.PRESETS -> presetPage(canvas, d)
            Page.RECIPE -> recipe(canvas, v, d)
            Page.ORDER -> order(canvas, d)
            Page.GROUP -> group(canvas, d)
            Page.FIELD -> {
                paragraph(canvas, prompt)
                fieldRow()
                row(Cell(planText("apply"), primary = true, action = ::submitText), Cell(planText("cancel"), action = ::back))
            }
            Page.CONFIRM -> {
                val q = confirm ?: return
                row(Cell(q.title, warning = true))
                for (line in q.lines) paragraph(canvas, line)
                row(Cell(planText("cancel"), action = ::back),
                    Cell(planText("confirm"), enabled = q.basis == null || session.ready, primary = true, action = q.commit))
            }
        }
    }

    private fun work(c: HelioliftCanvas, v: View) {
        val machine = v.machine()
        val industrial = v.selected() >= 0
        val idle = HelioliftPlannerControls.idle(v)
        val unfinished = HelioliftPlannerControls.calibrating(v)
        val writable = session.state != State.WAITING
        val live = v.plans()[v.selected()]
        fun control(action: Action, primary: Boolean = false): Cell {
            val enabled = writable && HelioliftPlannerControls.validAction(v, action)
            return Cell(actionName(action), enabled = enabled, primary = enabled && primary) {
                ask(v, action)
            }
        }
        row(Cell(planText("current", activePlan(v), production("mode.${v.mode()}")), weight = 2),
            Cell(planText("editPlan"), enabled = writable) { visit(Page.PLAN) })
        row(control(Action.RUN, true), control(Action.PAUSE), control(Action.DRAIN))
        row(control(if (v.export()) Action.EXPORT_OFF else Action.EXPORT_ON),
            control(Action.CLASSIC), control(Action.RESET))
        if (machine != null) {
            val targets = HelioliftPlannerControls.targets(v)
            val calibration = when {
                v.mode() == "UPGRADE" -> production("mode.UPGRADE")
                unfinished -> planText("control.resume")
                else -> actionName(Action.UPGRADE)
            }
            row(Cell(actionName(Action.CAP), enabled = writable) { editSetting(v, Action.CAP) },
                Cell(calibration, enabled = writable && !targets.isEmpty(),
                    primary = writable && !targets.isEmpty() && (v.unlocked() == 0 || unfinished)) {
                    if (unfinished) ask(v, Action.UPGRADE, machine.calibrationTarget()) else editSetting(v, Action.UPGRADE)
                }, control(if (machine.refund()) Action.REFUND_OFF else Action.REFUND_ON), control(Action.RELINK))
        } else paragraph(c, planText("control.legacy"), true)
        if (session.state == State.UNCERTAIN || session.state == State.REJECTED)
            paragraph(c, planText("state.${session.state.name}"), true)
        paragraph(c, planText("control.limits", v.unlocked(), v.cap(), number(v.free())))
        val export = production(if (v.export()) "yes" else "no")
        if (machine != null) {
            val ports = machine.ports().values
            val linked = ports.count { it.state() == PortState.LINKED }
            val unknown = ports.count { it.state() == PortState.UNKNOWN }
            val settings = planText("control.switches", export, production(if (machine.refund()) "yes" else "no"))
                .append(" · ").append(production("site.ports")).append(" ").append(production("port.LINKED"))
                .append(" $linked / ${ports.size}")
            if (unknown > 0) settings.append(" · ").append(production("port.UNKNOWN")).append(" $unknown")
            paragraph(c, settings)
            if (!industrial) {
                paragraph(c, planText("control.construction", amount(machine.paidConstruction()), machine.calibrationTarget()))
                if (unfinished) paragraph(c, planText("control.unfinished", machine.calibrationTarget()), true)
                else if (v.unlocked() == 0) paragraph(c, planText("control.buildFirst"), true)
            }
        } else paragraph(c, planText("control.export", export))
        if (v.cap() == 0) paragraph(c, planText("control.zero"), true)
        val canRun = HelioliftPlannerControls.canRun(v)
        val finished = industrial && idle && !canRun && HelioliftPlannerControls.reachedTarget(v)
        val quotaLimit = v.limit() == "gt_shanhai.heliolift.limit.quota"
        if (v.limit().isNotEmpty() && !(finished && quotaLimit)) {
            val beam = v.limit() == "gt_shanhai.heliolift.limit.beam"
            val unverified = beam && machine?.industrial()?.step()?.issues()?.none { issue ->
                issue.fault() != Fault.UNLOADED && live?.orders()?.any { order ->
                    order.groups().any { it.mask() and (1 shl issue.beam()) != 0 }
                } == true
            } != false
            paragraph(c, if (unverified) production("industry.pathPending") else Component.translatable(v.limit()), true)
        }
        if (finished) paragraph(c, planText("complete"))
        else if (industrial && idle && !canRun && !quotaLimit) paragraph(c, planText("noWork"), true)
        if (!industrial) {
            paragraph(c, planText("control.classicStock", amount(v.pending())))
            if (v.pending() > 0) paragraph(c, planText("control.collectFirst"), true)
            if (v.free() == 0) paragraph(c, planText("control.exhausted"), true)
        } else {
            machine?.industrial()?.let { industry ->
                val paid = industry.step()?.let {
                    if (it.parallel() > 0) production("step.WORK", it.parallel()).copy()
                        .append(" · ").append(production("source.paidAt", it.tick())) else production("step.NONE")
                } ?: planText("control.unverified")
                paragraph(c, planText("control.paid", paid, amount(industry.paidSlots())))
                for (line in inventory) paragraph(c, line)
                if (idle && !HelioliftPlannerControls.canReturn(v)) paragraph(c, planText("control.clearFirst"), true)
            }
        }
        val running = v.progress().filter { it > 0 }
        if (running.isNotEmpty()) paragraph(c, planText("progress", running.size, running.max()))
        live?.orders()?.forEachIndexed { index, order ->
            paragraph(c, planText("done", recipeName(order.recipe()), v.completed().getOrNull(index)?.let(::amount) ?: "—",
                goal(order)))
        }
        paragraph(c, planText("control.details"))
        paragraph(c, planText("control.pauseExport"))
        paragraph(c, planText("pauseHint"))
        paragraph(c, planText("access"))
    }

    private fun plans(c: HelioliftCanvas, v: View, d: HelioliftPlanDraft) {
        val idle = HelioliftPlannerControls.idle(v)
        val same = d.base == v.plans()[d.slot]
        val writable = session.state != State.WAITING
        row(*(0..7).map { i ->
            val stored = v.plans()[i]
            val prefix = if (v.selected() == i) "▶" else if (stored != null) "•" else ""
            Cell(plain("$prefix${i + 1}"), selected = d.slot == i, enabled = writable,
                hint = stored?.let { industrialPlanName(it.name()) } ?: planText("empty")) {
                if (i != d.slot) {
                    val switch = { session.view?.let { load(it, i) }; visit(Page.PLAN) }
                    if (d.dirty) discard(switch) else switch()
                }
            }
        }.toTypedArray())
        row(Cell(planText("draft", slotLabel(d.slot, d.name), d.slots, if (d.dirty) "*" else ""), weight = 3),
            Cell(planText("rename")) { field("rename", d.name, 24, false) {
                if (it.isBlank()) false else { d.rename(it); true }
            } })
        row(Cell(actionName(Action.SAVE), enabled = writable && same && d.valid && d.dirty &&
            HelioliftPlannerControls.validAction(v, Action.SAVE, d.slot), primary = true) {
            ask(v, Action.SAVE, d.slot, d.plan)
        }, Cell(actionName(Action.SELECT), enabled = writable && same && !d.dirty && d.base != null &&
            HelioliftPlannerControls.validAction(v, Action.SELECT, d.slot)) {
            ask(v, Action.SELECT, d.slot)
        }, Cell(planText("undo"), enabled = d.canUndo) { d.undo(); resetInput() },
            Cell(planText("reload"), enabled = d.dirty || !same) {
                discard { session.view?.let { load(it, d.slot) }; visit(Page.PLAN) }
            })
        row(Cell(planText("add")) { visit(Page.RECIPES) }, Cell(planText("presets")) { visit(Page.PRESETS) })
        if (!same) paragraph(c, planText("conflict"), true)
        if (v.machine() != null && HelioliftPlannerControls.calibrating(v))
            paragraph(c, planText("control.unfinished", requireNotNull(v.machine()).calibrationTarget()), true)
        else if (!idle) paragraph(c, planText("pauseHint"), true)
        else if (v.unlocked() == 0) paragraph(c, planText(if (v.machine() == null) "control.legacy" else "control.buildFirst"), true)
        if (v.selected() < 0 && v.pending() > 0) paragraph(c, planText("control.collectFirst"), true)
        if (d.orders.isEmpty()) paragraph(c, planText("emptyHint"))
        d.orders.forEachIndexed { i, order ->
            row(Cell(orderLine(i, order), weight = 4, hint = planText("editOrder")) { d.focus(i); visit(Page.ORDER) },
                Cell(planText("remove")) { d.focus(i); d.remove(); resetInput() })
        }
        paragraph(c, planText("saveHint"))
    }

    private fun catalog(v: View) {
        for ((index, entry) in HelioliftRecipe.all().withIndex()) {
            val family = Component.translatable("gt_shanhai.heliolift.jei.family.${entry.family().name.lowercase()}")
            row(Cell(plain("${channelId(index)}   ").append(recipeName(entry.id())), weight = 3) {
                detail = entry
                visit(Page.RECIPE)
            }, Cell(planText("family", family, HelioliftArt.tier(entry.minimum()), entry.beams()), weight = 2,
                warning = v.tier() < entry.minimum()))
        }
    }

    private fun presetPage(c: HelioliftCanvas, d: HelioliftPlanDraft) {
        val programs = presets.getOrPut(d.tier to d.unlocked) { HelioliftProgram.presets(d.tier, d.unlocked) }
        paragraph(c, planText(if (programs.isEmpty()) "noPreset" else "presetHint"))
        programs.forEach { plan ->
            row(Cell(industrialPlanName(plan.name()), primary = true) {
                d.preset(plan)
                visit(Page.PLAN)
            })
            plan.orders().forEachIndexed { index, order -> row(Cell(orderLine(index, order))) }
        }
    }

    private fun recipe(c: HelioliftCanvas, v: View, d: HelioliftPlanDraft) {
        val available = d.available(detail)
        val ready = detail.family() == Family.SEPARATION || detail.id() in v.calibrated()
        row(Cell(recipeName(detail.id()), weight = 2), Cell(planText(if (ready) "calibrated" else "first"), warning = !ready))
        fun add(fill: Boolean) {
            if (d.add(detail, fill)) visit(Page.ORDER)
        }
        row(Cell(planText("one"), enabled = available.isNotEmpty()) { add(false) },
            Cell(planText("fillN", available.size), enabled = available.isNotEmpty(), primary = true) { add(true) })
        if (available.isEmpty()) paragraph(c, planText(if (detail.minimum() > v.tier()) "locked" else "occupied"), true)
        row(Cell(planText("cost", detail.beams(), HelioliftArt.tier(detail.minimum()))))
        if (!ready) paragraph(c, planText("sampleHint"))
        detail.outputs().forEachIndexed { index, p ->
            row(Cell(planText("product", index + 1, productName(p), amount(p, p.amount())), hint = plain(p.id())))
        }
    }

    private fun order(c: HelioliftCanvas, d: HelioliftPlanDraft) {
        val current = d.order ?: return
        val recipe = d.recipe ?: return
        val policy = current.policy()
        val product = current.product()
        val p = recipe.outputs()[product]
        val canAdd = d.available(recipe).isNotEmpty()
        val indexProduct = policy == Policy.STOCK || policy == Policy.PRIORITY || policy == Policy.AMOUNT
        row(Cell(orderLine(d.cursor, current), weight = 3),
            Cell(planText("doneEdit"), primary = true) { visit(Page.PLAN) })
        row(*Policy.entries.map { mode ->
            Cell(policyName(mode), selected = mode == policy) {
                d.policy(mode, product, when {
                    mode == Policy.LOOP -> 0L
                    mode == Policy.BATCHES -> if (policy == mode) current.target() else 1L
                    !indexProduct -> p.amount()
                    else -> current.target()
                })
                resetInput()
            }
        }.toTypedArray())
        paragraph(c, planText("policyHint.${policy.name}"))
        if (policy != Policy.LOOP) {
            val target = if (indexProduct) amount(p, current.target()) else plain(amount(current.target()))
            row(Cell(planText("target", target), weight = 3) {
                field("targetEdit", current.target().toString(), 19) { raw ->
                    val value = raw.toLongOrNull()?.takeIf { it > 0 } ?: return@field false
                    d.policy(policy, product, value)
                    true
                }
            }, Cell(planText("productIndex", product + 1), enabled = indexProduct) {
                field("productEdit", (product + 1).toString(), 3) { raw ->
                    val next = raw.toIntOrNull()?.takeIf { it in 1..recipe.outputs().size } ?: return@field false
                    d.policy(policy, next - 1, current.target())
                    true
                }
            })
            if (indexProduct) row(Cell(planText("product", product + 1, productName(p), amount(p, p.amount()))))
        }
        row(Cell(planText("addGroup"), enabled = canAdd) { editGroup(current.groups().size, d.available(recipe).first()) },
            Cell(planText("fill"), enabled = canAdd) { d.fill(); resetInput() },
            Cell(planText("undo"), enabled = d.canUndo) { d.undo(); visit(Page.PLAN) })
        current.groups().forEachIndexed { i, group ->
            row(Cell(planText("group", i + 1, group.layer(), group.mask(), beams(group.mask())), weight = 4) {
                editGroup(i, group)
            }, Cell(planText("remove")) {
                d.removeGroup(i)
                if (current.groups().size == 1) visit(Page.PLAN) else resetInput()
            })
        }
        recipe.outputs().forEachIndexed { index, output ->
            val text = planText("product", index + 1, productName(output), amount(output, output.amount()))
            if (indexProduct) row(Cell(text, selected = index == product, hint = plain(output.id())) {
                d.policy(policy, index, current.target())
                resetInput()
            }) else row(Cell(text, hint = plain(output.id())))
        }
    }

    private fun beams(mask: Int) = (0..7).filter { mask and (1 shl it) != 0 }.joinToString(" + ") { (it + 1).toString() }

    private fun editGroup(index: Int, group: Group) {
        groupIndex = index
        layer = group.layer()
        mask = group.mask()
        visit(Page.GROUP)
    }

    private fun group(c: HelioliftCanvas, d: HelioliftPlanDraft) {
        val recipe = d.recipe ?: return
        val max = if (d.tier == Tier.STANDARD) 6 else 8
        val layers = HelioliftProgram.groups(d.tier, d.unlocked, recipe.beams()).maxOfOrNull { it.layer() } ?: 0
        row(Cell(planText("group", groupIndex + 1, layer, mask, beams(mask))))
        row(Cell(planText("layer", layer, layers)) {
            field("layerEdit", layer.toString(), 2) { raw ->
                layer = raw.toIntOrNull()?.takeIf { it in 1..layers } ?: return@field false
                true
            }
        }, Cell(planText("mask", mask)) {
            field("maskEdit", mask.toString(), 3) { raw ->
                mask = raw.toIntOrNull()?.takeIf { it in 1 until (1 shl max) } ?: return@field false
                true
            }
        })
        row(*(0 until max).map { i ->
            Cell(plain(i + 1), selected = mask and (1 shl i) != 0) {
                mask = mask xor (1 shl i)
                notice = null
                resetInput()
            }
        }.toTypedArray())
        paragraph(c, planText("groupHint", recipe.beams()))
        paragraph(c, planText(if (max == 6) "pair6" else "pair8"))
        row(Cell(planText("apply"), enabled = mask.countOneBits() == recipe.beams(), primary = true) {
            if (d.setGroup(groupIndex, layer, mask)) visit(Page.ORDER)
            else notice = planText("invalidGroup")
        }, Cell(planText("cancel"), action = ::back))
    }

    private var applyText: ((String) -> Boolean)? = null

    private fun field(key: String, start: String, limit: Int, numeric: Boolean = true, apply: (String) -> Boolean) {
        previous = page
        visit(Page.FIELD)
        prompt = planText(key)
        applyText = apply
        editText(prompt, start, limit, numeric, ::submitText)
    }

    private fun submitText() {
        val edit = setting
        if (edit != null) {
            val current = session.view ?: return
            val next = value.trim().toIntOrNull()
            if (next == null || !HelioliftPlannerControls.validAction(current, edit.second, next)) {
                notice = planText(if (edit.second == Action.CAP && next == current.cap()) "control.sameCap" else "invalid")
                retryInput()
                return
            }
            visit(Page.WORK)
            ask(current, edit.second, next)
        } else if (applyText?.invoke(value.trim()) == true) visit(previous)
        else {
            notice = planText("invalid")
            retryInput()
        }
    }

    private fun editSetting(v: View, action: Action) {
        if (v.machine() == null) return
        val cap = action == Action.CAP
        val range = if (cap) 0..HelioliftTariff.of(v.tier()).slots else HelioliftPlannerControls.targets(v)
        if (range.isEmpty()) return
        previous = Page.WORK
        visit(Page.FIELD)
        setting = v to action
        prompt = if (cap) planText("control.editCap", v.cap(), range.last)
            else planText("control.editTarget", v.unlocked(), range.first, range.last)
        editText(prompt, (if (cap) v.cap() else range.first).toString(), 2, true, ::submitText)
    }

    private fun bill(charge: HelioliftPlannerControls.Charge): Component {
        fun format(value: Long) = when (charge.supply) {
            LiftSupply.EU -> plain("${amount(value)} EU")
            LiftSupply.POLYETHYLENE, LiftSupply.WATER -> planText("mb", amount(value))
            else -> items(value)
        }
        return planText("control.bill", production("supply.${charge.supply.name}"), format(charge.required),
            format(charge.stored), format(charge.missing))
    }

    private fun ask(v: View, action: Action, slot: Int = -1, plan: Plan? = null) {
        val current = session.view ?: return
        if (!HelioliftPlannerControls.stillValid(v, current, action, slot)) {
            notice = planText("changed")
            resetInput()
            return
        }
        val lines = mutableListOf<Component>()
        val active = v.plans()[v.selected()]
        when (action) {
            Action.SAVE -> {
                val next = plan ?: return
                lines.add(planText("saveConfirm", slotLabel(slot, next.name())))
                v.plans()[slot]?.let { previous ->
                    lines.add(planText(HelioliftPlannerControls.saveHint(previous, next), industrialPlanName(previous.name())))
                }
            }
            Action.SELECT -> lines.add(planText("selectConfirm", slotLabel(slot, v.plans().getValue(slot).name())))
            Action.CLASSIC -> lines.add(planText("classicHint"))
            Action.RESET -> lines.add(planText("resetHint", activePlan(v)))
            Action.PAUSE -> {
                lines.add(planText("pause"))
                if (v.mode() == "UPGRADE") lines.add(planText("control.pauseBuild"))
                lines.add(planText("control.pauseExport"))
            }
            Action.DRAIN -> lines.add(planText("drain"))
            Action.EXPORT_ON -> {
                lines.add(planText(if (active == null) "control.classicShip" else "ship"))
                lines.add(planText("control.pauseExport"))
            }
            Action.EXPORT_OFF -> lines.add(planText("hold"))
            Action.CAP -> {
                lines.add(planText("control.cap", v.cap(), slot))
                if (slot == 0) lines.add(planText("control.zero"))
                if (active != null) lines.add(planText("control.groupCap"))
            }
            Action.UPGRADE -> {
                val machine = v.machine() ?: return
                lines.add(planText("control.build", v.unlocked(), slot, amount(machine.paidConstruction())))
                lines.add(planText("control.buildHint"))
                for (charge in HelioliftPlannerControls.quote(v, slot)) lines.add(bill(charge))
            }
            Action.REFUND_ON -> lines.add(planText(if (active == null) "control.classicRefund" else "control.industrialRefund"))
            Action.REFUND_OFF -> lines.add(planText("control.stopRefund"))
            Action.RELINK -> {
                lines.add(planText("control.relink"))
                lines.add(production("port.reach"))
                if (draft?.dirty == true) lines.add(planText("discardHint"))
            }
            Action.RUN -> {
                lines.add(planText("run", activePlan(v)))
                if (active == null) lines.add(planText("control.classicRun"))
                else {
                    lines.add(planText("fees", amount(HelioliftProgram.power(v.tier())),
                        amount(HelioliftProgram.water(v.tier()))))
                    val recipes = active.orders().mapNotNull { HelioliftRecipe.find(it.recipe()) }.distinct()
                    val first = recipes.filter { it.family() != Family.SEPARATION && it.id() !in v.calibrated() }
                    if (first.isNotEmpty()) {
                        lines.add(planText("sampleHint"))
                        first.forEach { recipe ->
                            val inputs = recipe.outputs().map { productName(it).string }.joinToString(" / ")
                            lines.add(planText("samples", recipeName(recipe.id()), inputs))
                        }
                    }
                    val industry = v.machine()?.industrial()
                    if (industry?.coil() != true && recipes.any { it.family() != Family.SEPARATION }) lines.add(planText("coil"))
                    if (industry?.sync() != true && recipes.any { it.family() == Family.RING }) lines.add(planText("sync"))
                    lines.add(planText("refund"))
                }
            }
            Action.VIEW -> return
        }
        if (action == Action.DRAIN || action == Action.RUN || action == Action.UPGRADE) {
            if (v.machine()?.refund() == true) lines.add(planText("control.stopRefund"))
            if (action != Action.UPGRADE && v.cap() == 0) lines.add(planText("control.zero"))
        }
        val question = Confirmation(page, actionName(action), lines, v, action, slot) {
            val fresh = session.view ?: return@Confirmation
            if (!HelioliftPlannerControls.stillValid(v, fresh, action, slot)) {
                visit(Page.WORK)
                notice = planText("changed")
            } else if (session.ready && session.submit(v.revision(), action, slot, plan) && session.state == State.WAITING)
                visit(Page.WORK)
        }
        confirm = question
        page = Page.CONFIRM
        notice = null
        pageChanged()
    }
}
