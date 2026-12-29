package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.canDrain
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.canRun
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.extend
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.quantity
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.quote
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.saveHint
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.stillValid
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.targets
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.validAction
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.classic
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.math.BigInteger
import java.util.UUID

class HelioliftPlannerControlsTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private val ring = HelioliftProgram.presets(Tier.O, 96).last()
    private val target = Target(UUID.randomUUID(), UUID.randomUUID(), 1,
        ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"), BlockPos.ZERO)
    private val price = HelioliftTariff.of(Tier.STANDARD)

    private fun view(
        plan: Plan? = ring, completed: List<Long> = listOf(0L), free: Int = 691200,
        mode: String = "PAUSED", active: Int = 0, unlocked: Int = 96,
        system: String = "test", revision: Long = 42L, machine: HelioliftMachineState? = null, pending: Long = 0L
    ) = View(system, revision, Tier.O, unlocked, 96, free, false, mode, if (plan == null) -1 else 0,
        if (plan == null) emptyMap() else mapOf(0 to plan), if (plan == null) emptyList() else completed,
        List(96) { if (it < active) 239 else 0 }, emptyList(), "", pending, machine)

    /** The same verified frame format used by the transport, with a partially paid classic bill. */
    private fun station(
        unlocked: Int = 0, goal: Int = unlocked, paid: Long = if (unlocked == 0) 0 else price.powerBill(unlocked),
        balances: Map<LiftSupply, Long> = emptyMap(), binding: Target = target, connection: Long = 1L,
        frame: Long = 1L, mode: String = "PAUSED", cap: Int = price.slots, refund: Boolean = false,
        revision: Long = 10L, pending: Long = 0L, free: Int = price.quota
    ): View {
        val initial = classic(binding, connection, frame, frame, revision)
        val state = requireNotNull(initial.machine())
        val machine = HelioliftMachineState(binding, connection, frame, frame, goal, paid, refund,
            state.balances() + balances.mapKeys { it.key.id }, state.ports(), null)
        return View(initial.system(), revision, initial.tier(), unlocked, cap, free, false, mode, -1, emptyMap(),
            emptyList(), initial.progress(), emptyList(), "", pending, machine).also { machine.validate(it) }
    }

    @Test fun aReplacementControllerCannotChangeThePriceOrTreeOfAnExistingStation() {
        val old = requireNotNull(station().machine())
        val fresh = HelioliftMachineState(target, 1L, 1L, 1L, 0, 0L, false, old.balances(), old.ports(), null, 0)
        with(HelioliftPlannerControls) {
            assertTrue(unified(null, true))
            assertFalse(unified(null, false))
            assertFalse(unified(view(null), true))
            assertFalse(unified(view(null, machine = old), true))
            assertTrue(unified(view(null, machine = fresh, unlocked = 0), false))
        }
    }

    @Test fun legacyViewsNeverOfferWritesWithoutABoundMachine() {
        val legacy = view(null, unlocked = 1)
        assertFalse(validAction(legacy, Action.RUN))
        assertFalse(validAction(legacy, Action.EXPORT_ON))
        assertFalse(validAction(legacy, Action.SAVE, 2))
        assertFalse(validAction(view(active = -1), Action.SELECT, 0))
        assertFalse(validAction(view(mode = "RUN"), Action.PAUSE))
        assertTrue(validAction(station(unlocked = 1), Action.SAVE, 2))
        assertTrue(targets(legacy).isEmpty())
        assertTrue(quote(legacy, 2).isEmpty())
        assertFalse(validAction(legacy, Action.CAP, 0))
        assertFalse(validAction(legacy, Action.UPGRADE, 2))
        assertFalse(validAction(legacy, Action.REFUND_ON))
        assertFalse(validAction(legacy, Action.RELINK))
    }

    @Test fun capUsesPhysicalBoundsWhileReturnsAndRelinkingNeedPause() {
        val initial = station()
        assertTrue(validAction(initial, Action.CAP, 0))
        assertTrue(validAction(initial, Action.CAP, 5))
        assertFalse(validAction(initial, Action.CAP, 6))
        assertFalse(validAction(initial, Action.CAP, -1))
        assertFalse(validAction(initial, Action.CAP, 7))
        assertFalse(validAction(initial, Action.CAP, 96))
        assertTrue(validAction(initial, Action.REFUND_ON))
        assertFalse(validAction(initial, Action.REFUND_OFF))
        assertTrue(validAction(station(refund = true), Action.REFUND_OFF))
        assertTrue(validAction(initial, Action.RELINK))
        assertFalse(validAction(initial, Action.RELINK, 0))
        val running = station(unlocked = 2, mode = "RUN", cap = 0)
        assertTrue(validAction(running, Action.CAP, 6))
        assertFalse(validAction(running, Action.REFUND_ON))
        assertFalse(validAction(running, Action.RELINK))
    }

    @Test fun unfinishedCalibrationResumesOnlyItsOriginalTargetEvenWithUnlockedSlots() {
        assertEquals(1..6, targets(station()))
        val paused = station(unlocked = 1, goal = 3)
        assertEquals(3..3, targets(paused))
        assertTrue(validAction(paused, Action.UPGRADE, 3))
        assertFalse(validAction(paused, Action.UPGRADE, 2))
        assertFalse(validAction(paused, Action.UPGRADE, 4))
        assertFalse(validAction(paused, Action.SAVE, 0))
        assertFalse(canRun(paused))
        assertFalse(canDrain(paused))
        assertTrue(validAction(paused, Action.EXPORT_ON))
        assertTrue(validAction(paused, Action.REFUND_ON))
        val active = station(unlocked = 1, goal = 3, mode = "UPGRADE")
        assertTrue(validAction(active, Action.PAUSE))
        assertTrue(targets(active).isEmpty())
        assertFalse(validAction(active, Action.RELINK))
        assertTrue(targets(station(unlocked = 6)).isEmpty())
        assertTrue(targets(station(unlocked = 1, pending = 1)).isEmpty())
        assertTrue(targets(station(unlocked = 1, free = 0)).isEmpty())
        assertFalse(HelioliftPlannerControls.canSelect(station(unlocked = 1, pending = 1)))
    }

    @Test fun shellAndSlotBillsDeductActualPaymentsAndStockExactlyOnce() {
        val half = price.fabrication / 2
        val shell = station(goal = 3, paid = half, balances = mapOf(
            LiftSupply.TITANIUM to 5L, LiftSupply.EU to 500L, LiftSupply.POLYETHYLENE to 144L))
        val due = quote(shell, 3).associateBy { it.supply }
        assertEquals(price.powerBill(3) - half - 500L, due.getValue(LiftSupply.EU).missing)
        assertEquals(price.shellCost(LiftSupply.TITANIUM) - 5L, due.getValue(LiftSupply.TITANIUM).missing)
        assertEquals(price.shellCost(LiftSupply.POLYETHYLENE) - 144L, due.getValue(LiftSupply.POLYETHYLENE).missing)
        assertFalse(due.containsKey(LiftSupply.WATER))
        assertTrue(quote(shell, 1).isEmpty())
        val paid = price.powerBill(1) + HelioliftTariff.SLOT_EU / 2
        val slot = station(unlocked = 1, goal = 3, paid = paid, balances = mapOf(
            LiftSupply.SENSOR to 2L, LiftSupply.PIPE to 64L))
        val rest = quote(slot, 3).associateBy { it.supply }
        assertEquals(price.powerBill(3) - paid, rest.getValue(LiftSupply.EU).required)
        assertFalse(rest.containsKey(LiftSupply.TITANIUM))
        assertFalse(rest.containsKey(LiftSupply.POLYETHYLENE))
        assertEquals(8L, rest.getValue(LiftSupply.SENSOR).required)
        assertEquals(6L, rest.getValue(LiftSupply.SENSOR).missing)
        assertEquals(0L, rest.getValue(LiftSupply.PIPE).missing)
    }

    @Test fun confirmationSurvivesAnEquivalentReadButNotRebindingOrAChangedBill() {
        val before = station(goal = 3)
        val next = station(goal = 3, frame = 2)
        assertTrue(stillValid(before, next, Action.UPGRADE, 3))
        for (updated in listOf(
            station(goal = 3, frame = 2, revision = 11),
            station(goal = 3, frame = 2, mode = "UPGRADE"),
            station(goal = 3, frame = 2, connection = 2),
            station(goal = 3, frame = 2, balances = mapOf(LiftSupply.PIPE to 1L)),
            station(goal = 3, frame = 2, paid = 1L),
            station(goal = 3, frame = 2, binding = Target(target.serverSession(), UUID.randomUUID(), 1,
                target.dimension(), target.anchor()))
        )) assertFalse(stillValid(before, updated, Action.UPGRADE, 3))
        assertFalse(stillValid(before, station(goal = 3, cap = 0), Action.CAP, 1))
    }

    @Test fun industrialReturnsAndExportsAreSeparateFromLifetimeDelivery() {
        fun state(items: Stock, fluid: Stock): Industrial = Industrial(0, 0, 0, 0, 0, false, false, false,
            mapOf("test:item" to items, "test:fluid" to fluid), null, null)
        fun selected(industry: Industrial) = view(machine = HelioliftMachineState(target, 1, 1, 1, 96,
            HelioliftTariff.of(Tier.O).powerBill(96), false, emptyMap(), emptyMap(), industry))
        val item = Stock(false, 1, 0, 0, 1, 100, 0, 0, 7)
        val fluid = Stock(true, 0, 0, 0, 0, 5000, 0, 500, 1500)
        val emptyItem = Stock(false, 1, 0, 1, 0, 100, 0, 0, 7)
        val emptyFluid = Stock(true, 0, 0, 0, 0, 5000, 0, 0, 2000)
        val stock = state(item, fluid)
        assertEquals(BigInteger.ONE, quantity(stock, Stock::balance).items)
        assertEquals(BigInteger.ZERO, quantity(stock, Stock::balance).fluid)
        assertEquals(500.toBigInteger(), quantity(stock, Stock::waiting).fluid)
        assertEquals(7.toBigInteger(), quantity(stock, Stock::delivered).items)
        assertEquals(1500.toBigInteger(), quantity(stock, Stock::delivered).fluid)
        assertFalse(validAction(selected(state(item, emptyFluid)), Action.CLASSIC))
        assertFalse(validAction(selected(state(emptyItem, fluid)), Action.CLASSIC))
        assertTrue(validAction(selected(state(emptyItem, emptyFluid)), Action.CLASSIC))
        assertTrue(validAction(selected(stock), Action.REFUND_ON))
        assertTrue(validAction(selected(stock), Action.EXPORT_ON))
        assertFalse(validAction(selected(stock), Action.UPGRADE, 1))
    }

    @Test fun drainNeedsAnInFlightGroupAndCanBeReversed() {
        for (plan in listOf(ring, null)) {
            assertFalse(canDrain(view(plan)))
            assertFalse(canDrain(view(plan, mode = "RUN")))
            assertTrue(canDrain(view(plan, active = 8)))
            assertTrue(canDrain(view(plan, mode = "RUN", active = 8)))
            assertFalse(canDrain(view(plan, mode = "DRAIN", active = 8)))
            assertTrue(canRun(view(plan, mode = "DRAIN", free = 0, active = 8)))
            assertFalse(canRun(view(plan, mode = "RUN", active = 8)))
            assertFalse(canRun(view(plan, mode = "UPGRADE")))
        }
        assertFalse(canRun(view(null, unlocked = 0)))
        assertFalse(canRun(view(null, free = 0)))
    }

    @Test fun ringTargetIsSharedAcrossAllTwelveGroups() {
        val order = ring.orders().single()
        assertEquals(12, order.groups().size)
        assertEquals(625L, order.target())
        assertTrue(canRun(view(completed = listOf(624L), free = 8)))
        assertFalse(canRun(view(completed = listOf(624L), free = 7)))
        assertFalse(canRun(view(completed = listOf(625L))))
        assertTrue(canRun(view(completed = listOf(624L), free = 0, active = 8)))
    }

    @Test fun exhaustedQuotaOrAnOpenEndedOrderIsNotCompletion() {
        val day = HelioliftProgram.presets(Tier.O, 96)[2]
        assertTrue(HelioliftPlannerControls.reachedTarget(view(day, listOf(8L, 16L))))
        assertFalse(HelioliftPlannerControls.reachedTarget(view(day, listOf(8L, 15L), free = 0)))
        assertFalse(HelioliftPlannerControls.reachedTarget(view(completed = listOf(624L), free = 0, active = 8)))
        assertTrue(HelioliftPlannerControls.reachedTarget(view(completed = listOf(625L), free = 0)))
        assertFalse(HelioliftPlannerControls.reachedTarget(view(null)))
    }

    @Test fun quantityUsesTheChosenProductAndRoundsUpWithoutOverflow() {
        val base = ring.orders().single()
        val recipe = requireNotNull(HelioliftRecipe.find(base.recipe()))
        val unit = recipe.outputs()[1].amount()
        for (target in listOf(unit, unit + 1, Long.MAX_VALUE)) {
            val order = Order(base.recipe(), base.groups(), Policy.AMOUNT, 1, target)
            val plan = Plan("quantity", listOf(order))
            val needed = 1 + (target - 1) / unit
            assertTrue(canRun(view(plan, listOf(needed - 1))))
            assertFalse(canRun(view(plan, listOf(needed))))
            assertTrue(HelioliftPlannerControls.reachedTarget(view(plan, listOf(needed))))
        }
    }

    @Test fun pendingOrdersAndInventoryPoliciesStayResumable() {
        val mixed = HelioliftProgram.presets(Tier.O, 96)[2]
        assertFalse(canRun(view(mixed, listOf(8L, 16L))))
        assertTrue(canRun(view(mixed, listOf(8L, 15L))))
        assertTrue(canRun(view(mixed, listOf(7L, 16L))))
        val base = ring.orders().single()
        for (policy in listOf(Policy.LOOP, Policy.STOCK, Policy.PRIORITY)) {
            val order = Order(base.recipe(), base.groups(), policy, 0, if (policy == Policy.LOOP) 0L else 10L)
            assertTrue(canRun(view(Plan("live", listOf(order)), listOf(100L))))
            assertFalse(HelioliftPlannerControls.reachedTarget(view(Plan("live", listOf(order)), listOf(100L), free = 0)))
        }
    }

    @Test fun onlyATitleChangeKeepsCompletionCounts() {
        assertEquals("renameOnly", saveHint(ring, Plan("other", ring.orders())))
        val draft = HelioliftPlanDraft(Tier.O, 96, 0, ring)
        draft.policy(Policy.BATCHES, 0, 620L)
        assertEquals("overwrite", saveHint(ring, requireNotNull(draft.plan)))
        draft.undo()
        draft.removeGroup(0)
        assertEquals("overwrite", saveHint(ring, requireNotNull(draft.plan)))
    }

    @Test fun simultaneousControlAndCapacityUpdatesKeepEditsWithoutAuthorizingAnOverwrite() {
        val draft = HelioliftPlanDraft(Tier.O, 8, 0, null)
        val before = view(null, unlocked = 8)
        val after = view(plan = ring, revision = 43L)
        fun carried(v: View) = HelioliftPlannerControls.keepEdits(draft, before, v)
        assertTrue(carried(after) == null)
        assertTrue(draft.add(requireNotNull(HelioliftRecipe.find("spacetime_torrent")), true))
        draft.rename("local")
        assertTrue(carried(view(null, revision = 42L)) == null)
        assertTrue(carried(view(null, revision = 41L)) == null)
        assertTrue(carried(view(null, revision = 43L, system = "other")) == null)
        assertTrue(carried(view(null, revision = 43L, unlocked = 8)) == null)
        val retained = requireNotNull(carried(after))
        assertEquals(8, draft.unlocked)
        assertEquals(96, retained.unlocked)
        assertEquals(draft.plan, retained.plan)
        assertTrue(retained.valid && retained.dirty)
        assertFalse(retained.canUndo)
        assertTrue(retained.base != after.plans()[retained.slot])
    }

    @Test fun constructionKeepsHistoryOnlyForTheSameBindingAndRevision() {
        val draft = HelioliftPlanDraft(Tier.O, 8, 0, null)
        assertTrue(draft.add(requireNotNull(HelioliftRecipe.find("spacetime_torrent")), true))
        draft.rename("local")
        val old = view(null, unlocked = 8)
        assertFalse(extend(draft, old, view(null, system = "other")))
        assertFalse(extend(draft, old, view(null, revision = 43L)))
        assertFalse(extend(draft, old, view(null, unlocked = 0)))
        assertEquals(8, draft.unlocked)
        assertTrue(extend(draft, old, view(null)))
        assertEquals("local", draft.name)
        draft.fill()
        assertEquals(96, draft.slots)
        assertTrue(draft.valid)
        draft.undo()
        assertEquals(8, draft.slots)
        draft.undo()
        assertEquals("P1", draft.name)
        draft.undo()
        assertFalse(draft.dirty)
    }
}
