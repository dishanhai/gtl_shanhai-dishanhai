package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlanSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftEnergy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Pace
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

internal fun industrialPlanName(name: String): Component {
    val index = HelioliftProgram.presetIndex(name)
    return if (index < 0) plain(name) else planText("preset.$index")
}

internal object HelioliftPlannerControls {
    /** The physical shell is a preview hint. A saved contract, including a read-only v1 view, sets its own tariff. */
    fun unified(view: View?, preview: Boolean) = if (view == null) preview else view.machine()?.unified() == true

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
        val bounds = if (machine.unified()) {
            val next = HelioliftUpgrades.next(v.unlocked())
            if (next <= v.unlocked()) return IntRange.EMPTY
            next..next
        } else v.unlocked() + 1..HelioliftTariff.of(v.tier()).nextLimit(v.unlocked())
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
        a.machine()?.target() == b.machine()?.target() && a.machine()?.connection() == b.machine()?.connection() &&
        a.machine()?.unified() == b.machine()?.unified()

    /** Server ticks can change an order or quote without changing the control revision. */
    fun validAction(v: View, action: Action, slot: Int = -1): Boolean {
        // Legacy snapshots are readable, but no write may be sent without a bound machine target.
        if (v.machine() == null) return false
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
            Action.VIEW, Action.COMMISSION -> false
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
            Action.RUN -> previous.calibrated() == current.calibrated() &&
                firstSupply(previous) == firstSupply(current)
            else -> true
        }
    }

    fun firstSupply(v: View): List<HelioliftFirstSupply.Line>? {
        val orders = v.plans()[v.selected()]?.orders() ?: return null
        return HelioliftFirstSupply.quote(v, orders.mapNotNull { HelioliftRecipe.find(it.recipe()) })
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

    private fun grew(draft: HelioliftPlanDraft, previous: View, current: View) =
        sameStation(previous, current) && draft.tier == current.tier() &&
            draft.unlocked == previous.unlocked() && current.unlocked() > draft.unlocked

    fun extend(draft: HelioliftPlanDraft, previous: View, current: View): Boolean {
        if (previous.revision() != current.revision() || !grew(draft, previous, current)) return false
        draft.extend(current.unlocked())
        return true
    }

    fun keepEdits(draft: HelioliftPlanDraft, previous: View, current: View): HelioliftPlanDraft? {
        if (!draft.dirty || previous.revision() >= current.revision() || !grew(draft, previous, current)) return null
        // Keep the original base. A concurrent slot edit must still block Save until a confirmed reload.
        return draft.copyAfterExpansion(current.unlocked(), current.machine()?.branches() ?: -1)
    }
}

/** All station changes go through an explicit, revision-bound confirmation. Editing affects only the local draft. */
internal class HelioliftPlanner(
    anchor: BlockPos, tier: Tier, dimension: ResourceLocation, wire: Connection?, attached: () -> Boolean,
    private val initialUnified: Boolean, announce: () -> Unit, private val purged: () -> Unit, private val leave: () -> Unit
) : HelioliftPlanPanel(announce), AutoCloseable {
    private enum class Page { WORK, TREE, PLAN, RECIPES, PRESETS, RECIPE, ORDER, GROUP, FIELD, CONFIRM }
    private class Confirmation(
        val from: Page, val title: Component, val lines: List<Component>,
        val basis: View?, val action: Action? = null, val slot: Int = -1, val commit: () -> Unit
    )

    private val session = HelioliftPlanSession(anchor, tier, attached, HelioliftPlanSession.Channel(wire, dimension),
        received = ::received).also { it.withdrawn = ::withdraw }
    private val unified get() = HelioliftPlannerControls.unified(session.view, initialUnified || session.offer != null)
    private val stationName = planText("commission.station", anchor.toShortString())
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
    private val presets = mutableMapOf<Triple<Tier, Int, Int>, List<Plan>>()
    private var branch = Node.SEPARATION
    private var destination: Node? = null
    private var branchModel: HelioliftBranches? = null

    fun treeSky(): HelioliftTreeSky? = if (page == Page.TREE && unified)
        projection(branch.main().ordinal, (session.view?.machine()?.branches() ?: 0).coerceAtLeast(0).countOneBits())
    else null
    private var filter: Node? = null
    private var inventory = emptyList<Component>()

    private fun received(request: Request, view: View) {
        refresh(view, if (request.action() == Action.SAVE) request.slot() else null)
        if (request.action() != Action.VIEW) {
            visit(when (request.action()) {
                Action.SAVE -> Page.PLAN
                Action.COMMISSION -> Page.TREE
                Action.UPGRADE -> if (unified) Page.TREE else Page.WORK
                else -> Page.WORK
            })
            notice = planText("accepted", actionName(request.action()))
        }
    }

    private fun refresh(view: View, saved: Int? = null) {
        val prior = lastView
        if (prior != null && !HelioliftPlannerControls.sameStation(prior, view)) withdraw()
        if (!unified && (page == Page.TREE || filter != null)) {
            filter = null
            visit(Page.WORK)
        }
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
        if (prior == null || prior.revision() != view.revision() || prior.mode() != view.mode() ||
            prior.machine()?.branches() != view.machine()?.branches()) {
            notice = null
            resetInput()
        }
        val replaced = old != null && !old.dirty && old.base != view.plans()[old.slot]
        val retained = if (switched && saved == null)
            HelioliftPlannerControls.keepEdits(old, prior, view) else null
        if (retained != null) {
            draft = retained
            visit(Page.PLAN)
            notice = planText("tree.kept")
        } else if (old == null || switched || saved != null || replaced) {
            val slot = when {
                saved != null -> saved
                old == null || switched -> view.selected().coerceAtLeast(0)
                else -> old.slot
            }
            load(view, slot)
            if (switched || replaced && saved == null) visit(Page.WORK)
        }
        draft?.progress(view.machine()?.branches() ?: -1)
        recheck(view)
    }

    private fun load(view: View, slot: Int) {
        draft = HelioliftPlanDraft(view.tier(), view.unlocked(), slot, view.plans()[slot], view.machine()?.branches() ?: -1)
    }

    /** Drop callbacks as well as visible rows: a field or an uncommitted prompt may capture a whole plan. */
    private fun withdraw() {
        // An expired invitation must never be reused. The public catalogue can stay open.
        if (lastView == null && session.state == State.TIMEOUT && initialUnified &&
            (page == Page.TREE || page == Page.RECIPES || page == Page.RECIPE)) {
            resetInput()
            return
        }
        lastView = null
        draft = null
        previous = Page.WORK
        detail = HelioliftRecipe.all().first()
        layer = 1
        mask = 1
        groupIndex = 0
        productNames.clear()
        presets.clear()
        branchModel = null
        branch = Node.SEPARATION
        destination = null
        filter = null
        inventory = emptyList()
        visit(Page.WORK)
        purged()
    }

    override fun close() = session.close()

    fun tick(active: Boolean) {
        session.check(poll = tickInput(active))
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
            Page.ORDER, Page.PRESETS -> visit(Page.PLAN)
            Page.RECIPES -> visit(if (filter != null || session.view == null) Page.TREE else Page.PLAN)
            Page.TREE -> visit(Page.WORK)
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
        if (page == Page.CONFIRM || page == Page.FIELD || session.state == State.WAITING)
            return listOf(Cell(planText("title"), weight = 3), Cell(planText("back"), icon = "previous", action = ::back))
        return buildList {
            add(Cell(planText("work"), icon = "play", selected = page == Page.WORK) { visit(Page.WORK) })
            if (unified) add(Cell(planText("tree"), icon = "status_orbit", selected = page == Page.TREE) { visit(Page.TREE) })
            if (session.view != null) {
                add(Cell(planText("plans"), icon = "layers", selected = page == Page.PLAN || page == Page.ORDER || page == Page.GROUP ||
                    page == Page.PRESETS) { visit(Page.PLAN) })
                add(Cell(planText("recipes"), icon = "knowledge", selected = page == Page.RECIPES || page == Page.RECIPE) {
                    filter = null
                    visit(Page.RECIPES)
                })
            }
            add(Cell(planText("back"), icon = "previous", action = ::back))
        }
    }

    override fun status(): Component {
        val view = session.view
        if (session.state == State.WAITING) return planText("state.WAITING")
        if (page == Page.CONFIRM && confirm?.basis != null && !session.ready) return planText("state.LOADING")
        if (view == null) return when {
            page == Page.TREE -> planText("tree.preview")
            session.offer != null -> planText("commission.title")
            else -> planText("state.${session.state.name}")
        }
        if (page == Page.WORK && (session.state == State.UNCERTAIN || session.state == State.REJECTED))
            return planText("state.${session.state.name}")
        notice?.let { return it }
        if (page == Page.TREE) return planText("tree.title", activePlan(view), view.unlocked(),
            (view.machine()?.branches() ?: 0).coerceAtLeast(0).countOneBits())
        val name = if (unified) label("tier.unified") else HelioliftArt.tier(view.tier())
        val station = if (unified) stationName else plain(view.system())
        if (page == Page.WORK) return planText("current", station, name)
        return planText("summary", station, name, production("mode.${view.mode()}"),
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
            if (unified) when (page) {
                Page.TREE -> return tree(null, null)
                Page.RECIPES -> return catalog()
                Page.RECIPE -> return recipe(canvas, null, null)
                else -> Unit
            }
            val offer = session.offer
            if (offer != null && unified) {
                if (page == Page.CONFIRM) {
                    val q = confirm ?: return
                    row(Cell(q.title, warning = true))
                    q.lines.forEach { paragraph(canvas, it) }
                    row(Cell(planText("cancel"), action = ::back),
                        Cell(planText("confirm"), primary = true, action = q.commit))
                } else {
                    paragraph(canvas, planText("commission.ready", offer.target().anchor().toShortString(), amount(offer.quota())))
                    row(Cell(actionName(Action.COMMISSION), primary = true) {
                        confirm = Confirmation(page, actionName(Action.COMMISSION), listOf(
                            planText("commission.ready", offer.target().anchor().toShortString(), amount(offer.quota())),
                            planText("commission.notice")), null) {
                            visit(Page.WORK)
                            if (!session.commission(offer)) notice = planText("changed")
                        }
                        page = Page.CONFIRM
                        pageChanged()
                    }, Cell(planText("tree.research")) {
                        filter = branch
                        visit(Page.RECIPES)
                    })
                    paragraph(canvas, planText("commission.how"))
                    branches(drawTree(0, 0, preview = true))
                    paragraph(canvas, planText("commission.prepare"))
                    paragraph(canvas, planText("tree.stock"))
                    paragraph(canvas, batchTimes())
                }
                return
            }
            val loading = session.state == State.WAITING || session.state == State.LOADING
            val warning = session.state == State.UNCERTAIN || session.state == State.REJECTED
            val retry = if (loading || session.state == State.UNSUPPORTED) null else {
                val pending = session.awaitingReply
                Cell(planText(if (pending) "state.LOADING" else "control.retry"),
                    enabled = !pending, primary = true) { session.retry() }
            }
            connectionPanel(warning, retry)
            if (loading) return
            paragraph(canvas, planText("access"))
            if (session.state == State.UNAVAILABLE) paragraph(canvas,
                planText(if (unified) "commission.unavailable" else "serverHint"))
            return
        }
        when (page) {
            Page.WORK -> work(canvas, v)
            Page.TREE -> tree(v, d)
            Page.PLAN -> plans(canvas, v, d)
            Page.RECIPES -> catalog()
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
                    Cell(planText("confirm"), enabled = q.basis == null || session.ready, primary = true,
                        confirmation = q.basis != null, action = q.commit))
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
                Cell(if (machine.unified()) planText("tree") else calibration,
                    enabled = writable && (machine.unified() || !targets.isEmpty()),
                    primary = writable && !targets.isEmpty() && (v.unlocked() == 0 || unfinished)) {
                    if (machine.unified()) visit(Page.TREE)
                    else if (unfinished) ask(v, Action.UPGRADE, machine.calibrationTarget()) else editSetting(v, Action.UPGRADE)
                }, control(if (machine.refund()) Action.REFUND_OFF else Action.REFUND_ON), control(Action.RELINK))
        } else paragraph(c, planText("control.legacy"), true)
        if (session.state == State.UNCERTAIN || session.state == State.REJECTED)
            paragraph(c, planText("state.${session.state.name}"), true)
        paragraph(c, limits(v))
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
                if (machine.unified()) industry.step()?.pace()?.let { paragraph(c, paceText(it)) }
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
            Cell(planText("rename")) {
                val displayed = industrialPlanName(d.name).string
                field("rename", displayed, 24, false) {
                    if (it.isBlank()) false else { if (it != displayed) d.rename(it); true }
                }
            })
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
        row(Cell(planText("add")) { filter = null; visit(Page.RECIPES) }, Cell(planText("presets")) { visit(Page.PRESETS) })
        if (!same) paragraph(c, planText("conflict"), true)
        val machine = v.machine()
        if (machine == null) paragraph(c, planText("control.legacy"), true)
        else if (HelioliftPlannerControls.calibrating(v))
            paragraph(c, planText("control.unfinished", machine.calibrationTarget()), true)
        else if (!idle) paragraph(c, planText("pauseHint"), true)
        else if (v.unlocked() == 0) paragraph(c, planText("control.buildFirst"), true)
        if (v.selected() < 0 && v.pending() > 0) paragraph(c, planText("control.collectFirst"), true)
        if (d.orders.isEmpty()) paragraph(c, planText("emptyHint"))
        d.orders.forEachIndexed { i, order ->
            row(Cell(orderLine(i, order), weight = 4, hint = planText("editOrder")) { d.focus(i); visit(Page.ORDER) },
                Cell(planText("remove")) { d.focus(i); d.remove(); resetInput() })
        }
        if (machine != null) paragraph(c, planText("saveHint"))
    }

    private fun nodeName(node: Node) = Component.translatable(node.key())

    private fun requirement(node: Node, unlocked: Int, mask: Int): Component? {
        val missing = node.parents().filterNot { it.finished(mask) }
        val need = planText("tree.needs", node.slots(), unlocked).takeIf { unlocked < node.slots() }
        if (missing.isEmpty()) return need
        val names = Component.empty()
        for ((i, parent) in missing.withIndex()) {
            if (i > 0) names.append(" + ")
            names.append(nodeName(parent))
        }
        val parents = planText("tree.parent", names)
        return need?.append("  ")?.append(parents) ?: parents
    }

    private fun programs(d: HelioliftPlanDraft): List<Plan> =
        presets.getOrPut(Triple(d.tier, d.unlocked, d.branches)) {
            if (d.branches >= 0) HelioliftProgram.presets(d.tier, d.unlocked, d.branches)
            else HelioliftProgram.presets(d.tier, d.unlocked)
        }

    private fun limits(v: View) = if (unified)
        planText("tree.limits", v.unlocked(), minOf(v.unlocked(), v.cap()), number(v.free()))
    else planText("control.limits", v.unlocked(), v.cap(), number(v.free()))

    private fun drawTree(capacity: Int, mask: Int, preview: Boolean = false): HelioliftBranches {
        val nodes = if (preview) Node.MAINS else Node.entries
        val selected = if (preview) branch.main() else branch
        val goal = if (preview) null else destination
        // Keep the translated components and click targets while only the background is moving.
        branchModel?.let {
            if (it.capacity == capacity && it.completed == mask && it.selected == selected &&
                it.cells.size == nodes.size && it.destination == goal) return it
        }
        return HelioliftBranches(capacity, mask, nodes.associateWith { node ->
            val requirement = requirement(node, capacity, mask)
            val state = if (node.finished(mask)) "done" else if (requirement == null) "open" else "locked"
            val name = nodeName(node)
            val hint = planText("tree.select", name, planText("tree.$state"),
                node.slots(), HelioliftBranches.recipes.getValue(node).size)
            if (requirement != null) hint.append("  ").append(requirement)
            Cell(name, selected = selected == node, hint = hint) {
                branch = node
                destination = null
                if (preview) visit(Page.TREE) else {
                    notice = null
                    resetInput(keepFocus = true)
                }
            }
        }, goal).also { branchModel = it }
    }

    private fun tree(v: View?, d: HelioliftPlanDraft?) {
        val capacity = v?.unlocked() ?: 0
        val mask = (v?.machine()?.branches() ?: 0).coerceAtLeast(0)
        val next = HelioliftUpgrades.next(capacity)
        val ready = v != null && v.machine()?.unified() == true && next in HelioliftPlannerControls.targets(v)
        val busy = v != null && HelioliftPlannerControls.calibrating(v)
        val target = v?.machine()?.calibrationTarget() ?: 0
        val classic = v != null && capacity < 96 && v.free() > 0 && HelioliftPlannerControls.validAction(v, Action.CLASSIC)
        val writable = session.state != State.WAITING
        val reason = when {
            v == null && session.state == State.TIMEOUT -> planText("tree.expired")
            v == null -> planText("tree.preview")
            Node.COSMOGENESIS.finished(mask) -> planText("tree.complete", HelioliftRecipe.all().size)
            Node.COSMOGENESIS.available(capacity, mask) -> planText("tree.openAll", HelioliftRecipe.all().size)
            capacity >= 96 -> planText("tree.full", HelioliftBranches.recipes.entries.sumOf { (node, recipes) ->
                if (node.available(capacity, mask)) recipes.size else 0
            }, HelioliftRecipe.all().size)
            busy -> planText("control.unfinished", target)
            v.free() <= 0 -> planText("tree.quota")
            classic -> planText("tree.return", next)
            !ready -> planText("tree.wait")
            else -> planText("tree.cost", capacity, next)
        }
        val quote = if (v != null && ready) HelioliftPlannerControls.quote(v, next) else emptyList()
        val cost = quote.firstOrNull { it.supply == LiftSupply.EU }?.let { plain("${amount(it.required)} EU") }
        val stage = when {
            v == null && session.state == State.TIMEOUT -> Cell(planText("control.retry"), hint = reason) {
                visit(Page.WORK)
                session.retry()
            }
            v == null -> Cell(planText("tree.all"), hint = reason) {
                filter = null
                visit(Page.RECIPES)
            }
            classic -> Cell(actionName(Action.CLASSIC), enabled = writable, hint = reason) { ask(v, Action.CLASSIC) }
            else -> Cell(when {
                capacity == 96 -> planText("tree.fullShort")
                v.mode() == "UPGRADE" -> planText("tree.inProgress", capacity, target)
                busy -> planText("control.resume")
                else -> planText("tree.upgrade", next)
            }, enabled = ready && writable, primary = ready, hint = reason) {
                ask(v, Action.UPGRADE, if (busy) target else next)
            }
        }
        val research = Cell(planText("tree.research"), hint = planText("tree.hint").append(" ").append(batchTimes())) {
            filter = branch
            visit(Page.RECIPES)
        }
        val guide = if (d != null && branch.available(capacity, mask))
            programs(d).firstOrNull { HelioliftProgram.presetIndex(it.name()) == HelioliftProgram.guideIndex(branch) } else null
        val load = if (guide != null && d != null) Cell(planText("tree.guide"), enabled = writable, primary = true,
            hint = industrialPlanName(guide.name()).copy().append(" · ").append(planText("presetHint"))) {
            val apply = {
                d.preset(guide)
                visit(Page.PLAN)
            }
            if (d.dirty) {
                confirm = Confirmation(page, planText("tree.replace", industrialPlanName(guide.name())),
                    listOf(planText("presetHint")), null, commit = apply)
                page = Page.CONFIRM
                pageChanged()
            } else apply()
        } else null
        val feedback = when (session.state) {
            State.WAITING, State.REJECTED, State.UNCERTAIN -> planText("state.${session.state.name}")
            else -> notice
        }
        treeSheet(HelioliftTreeSheet(drawTree(capacity, mask), v == null, v?.let(::limits) ?: reason, stage,
            reason, cost, research, load, guide?.let { industrialPlanName(it.name()) },
            v?.let(::activePlan) ?: planText("tree.stages"), feedback) { node ->
            // Inspector links preserve the original goal. Picking a node on the map starts a new route.
            val goal = destination ?: branch
            destination = goal.takeUnless { it == node }
            branch = node
            notice = null
            resetInput()
        })
    }

    private fun catalog() {
        if (filter != null) {
            row(Cell(nodeName(requireNotNull(filter)), weight = 2), Cell(planText("tree")) { visit(Page.TREE) },
                Cell(planText("tree.all")) { filter = null; visit(Page.RECIPES) })
        }
        for ((index, entry) in HelioliftRecipe.all().withIndex()) {
            val node = HelioliftUpgrades.nodeOf(entry)
            if (!unified && node.specialty()) continue
            if (filter != null && filter != node) continue
            val family = Component.translatable("gt_shanhai.heliolift.jei.family.${entry.family().name.lowercase()}")
            val label = if (unified) planText("tree.branch", nodeName(node), node.slots(), entry.beams())
                else planText("family", family, HelioliftArt.tier(entry.minimum()), entry.beams())
            val locked = draft?.unlocked(entry) != true
            row(Cell(recipeName(entry.id()), ordinal = plain(channelId(index)), weight = 3) {
                detail = entry
                visit(Page.RECIPE)
            }, Cell(if (locked && unified) planText("tree.locked").append(" · ").append(label) else label,
                weight = if (unified) 3 else 2, warning = locked))
        }
    }

    private fun presetPage(c: HelioliftCanvas, d: HelioliftPlanDraft) {
        val programs = programs(d)
        paragraph(c, planText(if (programs.isEmpty()) "noPreset" else "presetHint"))
        programs.forEach { plan ->
            row(Cell(industrialPlanName(plan.name()), primary = true) {
                d.preset(plan)
                visit(Page.PLAN)
            })
            plan.orders().forEachIndexed { index, order -> row(Cell(orderLine(index, order))) }
        }
    }

    /** Start an isolated local draft. Never overwrite a stored slot or silently drop an edit. */
    private fun single(v: View, d: HelioliftPlanDraft, recipe: HelioliftRecipe, slot: Int) {
        val create = {
            val latest = session.view
            val next = latest?.takeIf { HelioliftPlannerControls.sameStation(v, it) &&
                slot !in it.plans() && draft === d && it.revision() == v.revision() }?.let {
                HelioliftPlanDraft(it.tier(), it.unlocked(), slot, null, it.machine()?.branches() ?: -1)
            }
            if (next != null && next.add(recipe, once = true)) {
                draft = next
                visit(Page.ORDER)
            } else {
                visit(Page.RECIPE)
                notice = planText("changed")
            }
        }
        if (d.dirty) discard(create) else create()
    }

    private fun recipe(c: HelioliftCanvas, v: View?, d: HelioliftPlanDraft?) {
        val ready = detail.family() == Family.SEPARATION || v?.calibrated()?.contains(detail.id()) == true
        row(Cell(recipeName(detail.id()), weight = 2), Cell(planText(if (ready) "calibrated" else "first"), warning = !ready))
        val node = HelioliftUpgrades.nodeOf(detail)
        if (d != null && v != null) {
            val available = d.available(detail)
            fun add(fill: Boolean = false, once: Boolean = false) {
                if (d.add(detail, fill, once)) visit(Page.ORDER)
            }
            val free = available.isNotEmpty()
            val occupied = unified && (d.orders.isNotEmpty() || d.base != null)
            if (occupied && d.unlocked(detail)) {
                val slot = (0..7).firstOrNull { it != d.slot && it !in v.plans() }
                if (slot != null) {
                    val recipe = detail
                    row(Cell(planText("once.new", slot + 1), primary = true, hint = planText("once.newHint")) {
                        single(v, d, recipe, slot)
                    }, Cell(planText("once.current", d.slot + 1, d.orders.size), weight = 2))
                } else paragraph(c, planText("once.full"), true)
            }
            row(Cell(planText(if (occupied) "once.append" else "once"), enabled = free, primary = free && !occupied,
                hint = planText(if (occupied) "once.appendHint" else "onceHint")) { add(once = true) },
                Cell(planText("one"), enabled = free) { add() },
                Cell(planText("fillN", available.size), enabled = free, weight = 2) { add(fill = true) })
            val locked = if (d.branches >= 0) requirement(node, d.unlocked, d.branches) else null
            if (available.isEmpty()) paragraph(c, locked ?: planText(if (detail.minimum() > v.tier()) "locked" else "occupied"), true)
        } else {
            requirement(node, 0, 0)?.let { paragraph(c, it, true) }
        }
        if (unified) {
            val beams = detail.beams()
            val rate = planText("tree.rate", beams, if (beams >= 4) beams / 4 else beams, if (beams >= 4) "MAX" else "OpV")
            val energy = HelioliftEnergy.UNIFIED_PER_SLOT * beams.toBigInteger()
            row(Cell(planText("tree.group", rate, amount(energy), Pace.BASE.ticksPerBatch()), weight = 3),
                Cell(nodeName(node)) {
                    if (branch != node) destination = null
                    branch = node
                    visit(Page.TREE)
                })
            paragraph(c, batchTimes())
            paragraph(c, planText("pace.millennium"))
            paragraph(c, planText("pace.harvester"))
        } else row(Cell(planText("cost", detail.beams(), HelioliftArt.tier(detail.minimum()))))
        if (!ready) paragraph(c, planText("sampleHint"))
        detail.outputs().forEachIndexed { index, p ->
            val output = planText("product", index + 1, productName(p), amount(p, p.amount()))
            if (ready) row(Cell(output, hint = plain(p.id())))
            else row(Cell(output, weight = 3, hint = plain(p.id())),
                Cell(planText("once.sample", amount(p, HelioliftProgram.sample(p))), warning = true))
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
                    lines.add(planText("tree.stock"))
                    if (v.machine()?.unified() == true) lines.add(batchTimes())
                    lines.add(planText("tree.meter", amount(HelioliftEnergy.perSlot(v.tier(), v.machine()?.unified() == true)),
                        amount(HelioliftProgram.water(v.tier()))))
                    var items = BigInteger.ZERO
                    var fluid = BigInteger.ZERO
                    for (order in active.orders()) {
                        val recipe = HelioliftRecipe.find(order.recipe()) ?: continue
                        for (product in recipe.outputs()) {
                            val qty = product.amount().toBigInteger() * order.groups().size.toBigInteger()
                            if (product.fluid()) fluid += qty else items += qty
                        }
                    }
                    lines.add(planText("tree.output", amount(items), amount(fluid)))
                    val supply = HelioliftPlannerControls.firstSupply(v)
                    if (supply != null) {
                        if (supply.isNotEmpty()) lines.add(planText("once.bill"))
                        for (line in supply) {
                            fun fmt(n: Long) = if (line.fluid) planText("mb", amount(n)) else items(n)
                            lines.add(planText("control.bill", industrialResource(line.id, line.fluid),
                                fmt(line.required), fmt(line.stored), fmt(line.missing)))
                        }
                    } else {
                        // A legacy reader may lack input balances. Keep the per-process requirements.
                        val recipes = active.orders().mapNotNull { HelioliftRecipe.find(it.recipe()) }.distinct()
                        val first = recipes.filter { it.family() != Family.SEPARATION && it.id() !in v.calibrated() }
                        if (first.isNotEmpty()) lines.add(planText("sampleHint"))
                        for (recipe in first) {
                            val inputs = recipe.outputs().joinToString(" / ") { productName(it).string }
                            lines.add(planText("samples", recipeName(recipe.id()), inputs))
                        }
                        val industry = v.machine()?.industrial()
                        if (industry?.coil() != true && recipes.any { it.family() != Family.SEPARATION }) lines.add(planText("coil"))
                        if (industry?.sync() != true && recipes.any { it.family() == Family.RING }) lines.add(planText("sync"))
                    }
                    lines.add(planText("refund"))
                }
            }
            Action.VIEW, Action.COMMISSION -> return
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
