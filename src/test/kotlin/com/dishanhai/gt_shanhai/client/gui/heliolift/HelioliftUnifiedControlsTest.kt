package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.quote
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.stillValid
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.targets
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftPlannerControls.validAction
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Section
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialSamples
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply
import net.minecraft.SharedConstants
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.math.BigInteger
import java.util.Locale

class HelioliftUnifiedControlsTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
        private val samples by lazy { HelioliftIndustrialSamples.ring() }
    }

    private val price = HelioliftTariff.of(Tier.O)
    private val stages = listOf(6, 8, 24, 48, 96)
    private fun mask(vararg nodes: Node) = nodes.fold(0) { bits, node -> bits or node.bit() }

    @Test fun everyBranchGuideAndRecipeRequiresBothCapacityAndItsParentWork() {
        val all = mask(*Node.entries.toTypedArray())
        val guides = HelioliftProgram.presets(Tier.O, 96, all).associateBy { HelioliftProgram.presetIndex(it.name()) }
        assertEquals((0..25).toSet(), guides.keys)
        assertEquals(64, Node.entries.sumOf { it.recipes().size })
        for ((index, guide) in guides) {
            val display = industrialPlanName(guide.name()).contents as TranslatableContents
            assertEquals("gt_shanhai.heliolift.ui.industrial.preset.$index", display.key)
        }
        assertEquals("My @hl/ion_sort", industrialPlanName("My @hl/ion_sort").string)

        fun checkFrontier(slots: Int, bits: Int) {
            val offered = HelioliftProgram.presets(Tier.O, slots, bits)
            if (Node.entries.any { it.finished(bits) && !it.available(slots, bits) }) {
                assertTrue(offered.isEmpty())
                return
            }
            val ids = offered.map { HelioliftProgram.presetIndex(it.name()) }
            assertEquals(ids.distinct(), ids)
            assertEquals(SPACETIME.finished(bits), 11 in ids)
            val draft = HelioliftPlanDraft(Tier.O, slots, 0, null, bits)
            for (node in Node.entries) {
                val open = slots >= node.slots() && node.parents().all { it.finished(bits) }
                val guide = guides.getValue(HelioliftProgram.guideIndex(node))
                assertEquals(open, guide in offered, node.name + " guide")
                draft.preset(guide)
                assertEquals(open, draft.valid)
                assertEquals(open, draft.canUndo)
                if (open) assertEquals(guide, draft.plan)
                draft.undo()
                for (recipe in node.recipes()) {
                    assertEquals(open, draft.unlocked(recipe), recipe.id())
                    assertEquals(open, draft.add(recipe), recipe.id())
                    assertEquals(open, draft.valid)
                    draft.undo()
                }
                assertNull(draft.plan)
                assertFalse(draft.dirty)
                assertEquals(bits, draft.branches)
            }
        }

        // Preserve every historical seven-bit state, then advance one real node at a time.
        for (slots in stages) for (bits in 0..127) checkFrontier(slots, bits)
        var done = 0
        for (slots in stages) {
            checkFrontier(slots, done)
            for (node in Node.entries.filter { it.slots() == slots }) {
                assertTrue(node.available(slots, done), node.name)
                done = done or node.bit()
                checkFrontier(slots, done)
                for (parent in node.parents()) {
                    val orphan = done xor parent.bit()
                    assertTrue(HelioliftProgram.presets(Tier.O, slots, orphan).isEmpty(), node.name)
                }
            }
        }
        assertEquals(all, done)
    }

    @Test fun legacyOShellRejectsSpecialtiesEvenWhenAllPhysicalSlotsFit() {
        val legacy = HelioliftPlanDraft(Tier.O, 96, 0, null)
        val guides = HelioliftProgram.presets(Tier.O, 96, (1 shl 21) - 1)
        for (plan in guides) {
            val original = HelioliftProgram.presetIndex(plan.name()) in 0..11
            assertTrue(HelioliftProgram.valid(plan, Tier.O, 96), plan.name())
            legacy.preset(plan)
            assertEquals(original, legacy.valid, plan.name())
            assertEquals(original, legacy.canUndo, plan.name())
            legacy.undo()
            assertNull(legacy.plan)
        }
        assertEquals(40, HelioliftRecipe.all().count { legacy.unlocked(it) })
        for (node in Node.SPECIALTIES) for (recipe in node.recipes()) {
            assertFalse(legacy.unlocked(recipe), recipe.id())
            assertTrue(legacy.available(recipe).isEmpty())
            assertFalse(legacy.add(recipe, once = true))
        }
        assertFalse(legacy.dirty)
        assertFalse(legacy.canUndo)
    }

    @Test fun specialtyGuidesUseOnlyTheirAncestorsAndRevalidateWithoutDiscardingEdits() {
        fun ancestors(node: Node): Int = node.parents().fold(0) { bits, parent ->
            bits or parent.bit() or ancestors(parent)
        }
        for (node in Node.SPECIALTIES) {
            val bits = ancestors(node)
            val guide = HelioliftProgram.presets(Tier.O, node.slots(), bits).single {
                HelioliftProgram.presetIndex(it.name()) == HelioliftProgram.guideIndex(node)
            }
            val draft = HelioliftPlanDraft(Tier.O, node.slots(), 0, null, bits)
            draft.preset(guide)
            assertTrue(draft.valid, node.name)
            for (parent in node.parents()) {
                draft.progress(bits xor parent.bit())
                assertFalse(draft.valid, parent.name)
                assertEquals(guide, draft.plan)
                draft.progress(bits)
                assertTrue(draft.valid, node.name)
            }
            draft.undo()
            assertFalse(draft.dirty)
            assertFalse(draft.canUndo)
        }
    }

    @Test fun routeCountsEachUnfinishedNodeOnceAcrossBothArms() {
        fun checkGoal(goal: Node, count: Int, slots: Int) {
            var completed = 0
            var remaining = slots
            for (i in 0..count) {
                val route = HelioliftRoute(goal, goal.slots(), completed)
                assertEquals(count, route.total, goal.name)
                assertEquals(i, route.done, goal.name)
                assertEquals(count - i, route.left)
                assertEquals(remaining, route.slots)
                val next = route.next
                if (i == count) {
                    assertNull(next)
                    assertTrue(goal.finished(completed))
                    break
                }
                requireNotNull(next)
                assertFalse(next.finished(completed))
                assertTrue(next.available(goal.slots(), completed))
                val width = next.recipes().map { it.beams() }.distinct().single()
                remaining -= width
                completed = completed or next.bit()
            }
        }
        checkGoal(RING, 7, 19)
        checkGoal(MICROFAB, 5, 5)
        checkGoal(CRYSTAL, 6, 9)
        checkGoal(COSMOGENESIS, 21, 57)
    }

    @Test fun routeSkipsUnrelatedCompletionsAndSurfacesTheFirstMissingMilestone() {
        val partial = SEPARATION.bit() or SMELTING.bit() or CERAMICS.bit()
        val route = HelioliftRoute(CRYSTAL, 8, partial)
        assertEquals(1, route.done)
        assertEquals(8, route.slots)
        assertEquals(ION_SORT, route.next)
        assertEquals(RECONSTRUCTION, HelioliftRoute(CRYSTAL, 6, partial or ION_SORT.bit()).next)
        assertEquals(SEPARATION, HelioliftRoute(COSMOGENESIS, 0, 0).next)
        assertEquals(SMELTING, HelioliftRoute(RING, 6, SEPARATION.bit()).next)
        assertEquals(RECONSTRUCTION, HelioliftRoute(RING, 8, SEPARATION.bit()).next)
    }

    @Test fun singleBatchAllocatesOneFreeGroupInOneUndoStepAndCannotSkipParents() {
        val draft = HelioliftPlanDraft(Tier.O, 24, 0, null, SEPARATION.bit())
        val single = SMELTING.recipes().first()
        val pair = RECONSTRUCTION.recipes().first()
        assertFalse(draft.add(ALLOYS.recipes().first(), once = true))
        assertFalse(draft.add(single, fill = true, once = true))
        assertFalse(draft.dirty)
        assertTrue(draft.add(single, once = true))
        val first = draft.plan
        assertTrue(draft.add(pair, once = true))
        assertTrue(draft.valid)
        assertEquals(single.beams() + pair.beams(), draft.slots)
        draft.orders.forEach {
            assertEquals(1, it.groups().size)
            assertEquals(HelioliftProgram.Policy.BATCHES, it.policy())
            assertEquals(1L, it.target())
        }
        draft.undo()
        assertEquals(first, draft.plan)
        draft.undo()
        assertFalse(draft.dirty)
        assertFalse(draft.canUndo)
        assertTrue(draft.add(single))
        assertEquals(HelioliftProgram.Policy.LOOP, draft.order!!.policy())
    }

    @Test fun liveBranchChangesRevalidateTheSameDocumentWithoutGrantingProgressOrSpendingUndo() {
        val left = mask(SEPARATION, SMELTING, RECONSTRUCTION, ALLOYS)
        val right = mask(SEPARATION, SMELTING, RECONSTRUCTION, SPACETIME)
        val both = left or right
        val draft = HelioliftPlanDraft(Tier.O, 48, 0, null, left)
        val recipe = requireNotNull(HelioliftRecipe.find("stellar_confinement"))
        draft.rename("local")
        assertFalse(draft.add(recipe))
        draft.progress(right)
        assertFalse(draft.add(recipe))
        draft.progress(both)
        assertTrue(draft.add(recipe))
        val plan = draft.plan
        assertTrue(draft.valid)
        draft.progress(left)
        assertFalse(draft.valid)
        assertFalse(draft.setGroup(0, 1, 0xe4))
        assertEquals(plan, draft.plan)
        draft.progress(both)
        assertTrue(draft.valid)
        draft.undo()
        assertNull(draft.plan)
        assertEquals("local", draft.name)
        assertEquals(both, draft.branches)
        draft.undo()
        assertFalse(draft.dirty)
        assertThrows(IllegalArgumentException::class.java) { draft.progress(-1) }
        val legacy = HelioliftPlanDraft(Tier.O, 48, 0, null)
        assertTrue(legacy.add(recipe))
        assertThrows(IllegalArgumentException::class.java) { legacy.progress(0) }
    }

    /** Use a real O controller's anchor and ports, and only balances actually held by this account. */
    private fun view(account: HelioliftAccount, bits: Int = 0): View {
        val source = requireNotNull(samples.paid().machine())
        val machine = HelioliftMachineState(source.target(), source.connection(), 1, 1, account.target,
            account.paidConstruction, false, LiftSupply.entries.associate { it.id to account.balance(it) },
            source.ports(), null, bits)
        return View("sol", 42, Tier.O, account.unlocked, account.cap, account.free, false, account.mode.name,
            -1, emptyMap(), emptyList(), List(price.slots) { account.progress(it) }, emptyList(), "", 0, machine)
            .also { machine.validate(it) }
    }

    private fun advance(account: HelioliftAccount) {
        for (key in LiftSupply.entries) {
            val room = account.room(key)
            if (room > 0) account.deposit(key, room)
        }
        assertTrue(account.tick(account.lastStep + 1, 0xff, 0) { false } > 0)
    }

    @Test fun fiveMilestonesAndPartialRestartsChargeExactlyTheQuotedRemainder() {
        assertEquals(stages, HelioliftUpgrades.MILESTONES)
        var account = HelioliftAccount(price, price.quota)
        for (goal in stages) {
            val before = view(account)
            assertEquals(goal..goal, targets(before))
            assertEquals(listOf(goal), (1..96).filter { validAction(before, Action.UPGRADE, it) })
            val initial = quote(before, goal).associate { it.supply to it.required }
            val spent = LiftSupply.entries.associateWith(account::spent)
            assertTrue(account.upgrade(goal))
            assertTrue(targets(view(account)).isEmpty())
            advance(account)
            account.pause()
            val paused = view(account)
            assertTrue(HelioliftPlannerControls.calibrating(paused))
            assertFalse(HelioliftPlannerControls.canRun(paused))
            assertFalse(validAction(paused, Action.SAVE, 0))
            assertFalse(stillValid(before, paused, Action.UPGRADE, goal))
            val resumed = HelioliftAccount.load(price, account.save())
            assertTrue(stillValid(paused, view(resumed), Action.UPGRADE, goal))
            account = resumed
            assertTrue(account.upgrade(goal))
            while (account.unlocked < goal - 1) advance(account)
            advance(account)
            account.pause()
            val partial = view(account)
            assertEquals(goal - 1, partial.unlocked())
            assertEquals(goal..goal, targets(partial))
            assertTrue(quote(partial, goal - 1).isEmpty())
            assertTrue(quote(partial, goal + 1).isEmpty())
            val remaining = quote(partial, goal).associateBy { it.supply }
            val paid = LiftSupply.entries.associateWith(account::spent)
            for ((key, charge) in remaining) {
                assertEquals(account.balance(key), charge.stored)
                assertEquals(maxOf(0L, charge.required - account.balance(key)), charge.missing)
            }
            account = HelioliftAccount.load(price, account.save())
            assertTrue(account.upgrade(goal))
            while (account.upgrading) advance(account)
            assertEquals(price.powerBill(goal), account.paidConstruction)
            for (key in LiftSupply.entries) {
                assertEquals(account.spent(key) - spent.getValue(key), initial[key] ?: 0L, key.id)
                assertEquals(account.spent(key) - paid.getValue(key), remaining[key]?.required ?: 0L, key.id)
            }
        }
        assertTrue(targets(view(account)).isEmpty())
        assertTrue(quote(view(account), 96).isEmpty())
    }

    @Test fun switchingBetweenLegacyAndUnifiedOShellsInvalidatesBothDraftAndPendingConfirmation() {
        val account = HelioliftAccount(price, price.quota)
        val unified = view(account)
        val legacy = view(account, -1)
        assertEquals(1..8, targets(legacy))
        assertEquals(6..6, targets(unified))
        assertFalse(HelioliftPlannerControls.sameStation(legacy, unified))
        assertFalse(stillValid(legacy, unified, Action.UPGRADE, 6))
        assertFalse(stillValid(unified, legacy, Action.UPGRADE, 6))
        val draft = HelioliftPlanDraft(Tier.O, 0, 2, null, 0)
        draft.rename("draft")
        assertTrue(account.upgrade(6))
        while (account.upgrading) advance(account)
        assertFalse(HelioliftPlannerControls.extend(draft, unified, view(account, -1)))
        assertTrue(HelioliftPlannerControls.extend(draft, unified, view(account)))
        assertEquals("draft", draft.name)
        assertTrue(draft.add(requireNotNull(HelioliftRecipe.find("refractory_metals"))))
        assertTrue(draft.valid)
    }

    private fun withBranches(v: View, branches: Int): View {
        val m = requireNotNull(v.machine())
        val machine = HelioliftMachineState(m.target(), m.connection(), m.frame(), m.sampledAt(),
            m.calibrationTarget(), m.paidConstruction(), m.refund(), m.balances(), m.ports(), m.industrial(), branches)
        return View(v.system(), v.revision(), v.tier(), v.unlocked(), v.cap(), v.free(), v.export(), v.mode(),
            v.selected(), v.plans(), v.completed(), v.progress(), v.calibrated(), v.limit(), v.pending(), machine)
            .also { machine.validate(it) }
    }

    @Test fun paidRingAndLifetimeSheetsUseTheActualStationTariffIncludingBeyondLongRange() {
        val local = HelioliftSurvey.Reading(true, List(8) { HelioliftSurvey.Channel(HelioliftSurvey.Status.CLEAR, null) }, 8, 0)
        val sheet = HelioliftProductionReadout { id, _ -> plain(id) }
        fun amounts(view: View, section: Section, key: String): List<String> {
            sheet.select(section)
            return sheet.industrialRows(view, local, 0, 0, 0).filter {
                (it.name.contents as? TranslatableContents)?.key == "gt_shanhai.heliolift.ui.production." + key
            }.map { requireNotNull(it.value).string }
        }
        for (unified in listOf(false, true)) {
            val paid = if (unified) withBranches(samples.paid(), RING.bit() - 1) else samples.paid()
            val closed = if (unified) withBranches(samples.empty(), RING.bit() * 2 - 1) else samples.empty()
            val rate = if (unified) BigInteger.valueOf(503_316_480L) else BigInteger.TEN.pow(32)
            fun eu(slots: Int) = String.format(Locale.ROOT, "%,d EU", rate * slots.toBigInteger())
            assertEquals(listOf(eu(1), eu(8)), amounts(paid, Section.COST, "step.eu"))
            assertEquals(listOf(eu(8), eu(8)), amounts(paid, Section.WORK, "step.eu"))
            assertEquals(listOf(eu(8 * 240)), amounts(closed, Section.STAR, "step.eu"))
            assertEquals(listOf("16,384 CWU", "131,072 CWU"), amounts(paid, Section.COST, "step.cwu"))
            assertEquals(listOf("524,288,000 mB"), amounts(paid, Section.COST, "industry.water"))
        }
    }
}
