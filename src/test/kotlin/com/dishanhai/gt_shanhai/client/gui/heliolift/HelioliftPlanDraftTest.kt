package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftPlanDraftTest {
    private fun recipe(id: String) = requireNotNull(HelioliftRecipe.find(id))

    @Test fun legacyTiersFillOriginalRecipesButRejectAllNewSpecialties() {
        val roster = HelioliftRecipe.all()
        assertEquals(64, roster.size)
        for ((tier, max) in listOf(Tier.STANDARD to 6, Tier.AB to 24, Tier.O to 96)) {
            for ((index, recipe) in roster.withIndex()) {
                val supported = index < 40 && recipe.minimum() <= tier
                checkFill(HelioliftPlanDraft(tier, max, 0, null), recipe, supported)
            }
        }
    }

    @Test fun unifiedStationsFillAllEligibleRecipesAtEveryMilestone() {
        for (slots in HelioliftUpgrades.MILESTONES) {
            val mask = HelioliftUpgrades.Node.entries.filter { it.slots() <= slots }.sumOf { it.bit() }
            for (recipe in HelioliftRecipe.all()) {
                val node = HelioliftUpgrades.nodeOf(recipe)
                checkFill(HelioliftPlanDraft(Tier.O, slots, 0, null, mask), recipe, node.slots() <= slots)
                if (node.parents().isNotEmpty())
                    checkFill(HelioliftPlanDraft(Tier.O, slots, 0, null, 0), recipe, false)
            }
        }
    }

    private fun checkFill(draft: HelioliftPlanDraft, recipe: HelioliftRecipe, supported: Boolean) {
        assertEquals(supported, draft.add(recipe, fill = true), recipe.id())
        if (!supported) {
            assertFalse(draft.dirty)
            assertTrue(draft.orders.isEmpty())
            return
        }
        assertTrue(draft.valid, recipe.id())
        assertEquals(draft.unlocked / recipe.beams(), draft.order!!.groups().size)
        assertEquals(draft.unlocked, draft.slots)
        assertTrue(draft.available(recipe).isEmpty())
        assertFalse(draft.add(recipe))
        draft.undo()
        assertFalse(draft.dirty)
    }

    @Test fun mixedOrdersShareOneLayerButNeverABeam() {
        val draft = HelioliftPlanDraft(Tier.O, 96, 7, null)
        assertTrue(draft.add(recipe("stellar_confinement")))
        assertTrue(draft.setGroup(0, 1, 0x2d))
        assertTrue(draft.add(recipe("chaos")))
        assertEquals(Group(1, 0xd2), draft.order!!.groups().single())
        assertFalse(draft.setGroup(0, 1, 0x1b))
        assertFalse(draft.setGroup(0, 1, 0x2d))
        assertFalse(draft.setGroup(0, 1, 0x0f))
        assertFalse(draft.setGroup(1, 13, 0xe4))
        draft.fill()
        assertEquals(96, draft.slots)
        assertEquals(23, draft.order!!.groups().size)
        assertEquals(Group(1, 0x2d), draft.orders[0].groups().single())
        assertTrue(draft.valid)
        draft.undo()
        assertEquals(8, draft.slots)
        draft.removeGroup(0)
        assertEquals(4, draft.slots)
        assertEquals("stellar_confinement", draft.order!!.recipe())
    }

    @Test fun stockAndBatchTargetsSurviveEditsWithoutMutatingTheOriginal() {
        val original = HelioliftProgram.presets(Tier.AB, 24).last()
        val draft = HelioliftPlanDraft(Tier.AB, 24, 1, original)
        assertFalse(draft.dirty)
        draft.focus(1)
        assertFalse(draft.dirty)
        for (mode in Policy.entries) {
            val target = if (mode == Policy.LOOP) 0L else Long.MAX_VALUE
            draft.policy(mode, 1, target)
            assertTrue(draft.valid)
            assertEquals(mode, draft.order!!.policy())
            assertEquals(1, draft.order!!.product())
            assertEquals(target, draft.order!!.target())
            assertEquals(Policy.BATCHES, original.orders()[1].policy())
            draft.undo()
            assertEquals(original, draft.plan)
        }
        draft.policy(Policy.BATCHES, 0, 0L)
        draft.policy(Policy.LOOP, 0, 1L)
        draft.policy(Policy.AMOUNT, -1, 100L)
        draft.policy(Policy.STOCK, 999, 100L)
        for (name in listOf(" ", "a".repeat(25), "§7", "A\nB")) draft.rename(name)
        assertEquals(original, draft.plan)
        draft.rename("生产方案".repeat(6))
        assertTrue(draft.valid)
        assertTrue(draft.dirty)
        assertEquals(24, draft.name.length)
        draft.undo()
        assertFalse(draft.dirty)
    }

    @Test fun partiallyUnlockedLayersAndAlternatePairsRespectTheSharedValidator() {
        val draft = HelioliftPlanDraft(Tier.AB, 12, 2, null)
        assertTrue(draft.add(recipe("cosmic_matter")))
        assertTrue(draft.setGroup(1, 2, 0x09))
        assertFalse(draft.setGroup(1, 2, 0x12))
        assertFalse(draft.setGroup(1, 1, 256))
        assertFalse(draft.setGroup(1, 0, 1))
        assertFalse(draft.setGroup(1, 2, 0))
        assertEquals(Group(2, 0x09), draft.order!!.groups().last())
        assertTrue(draft.add(recipe("refractory_metals"), true))
        assertEquals(12, draft.slots)
        assertTrue(draft.valid)
    }

    @Test fun presetsAreReversibleAndCannotBeAppliedToALockedStation() {
        val presets = HelioliftProgram.presets(Tier.O, 96)
        assertEquals(4, presets.size)
        val draft = HelioliftPlanDraft(Tier.O, 96, 0, null)
        for (preset in presets) {
            draft.preset(preset)
            assertEquals(preset, draft.plan)
            assertTrue(draft.valid)
            draft.undo()
            assertFalse(draft.dirty)
        }
        val standard = HelioliftPlanDraft(Tier.STANDARD, 6, 0, null)
        standard.preset(presets.last())
        assertNull(standard.plan)
    }

    @Test fun accessMessagesAndRetryUseACentredWindowWithASeparateFooter() {
        for ((w, h) in listOf(320 to 174, 320 to 240, 480 to 270, 640 to 360, 960 to 540, 1920 to 1080)) {
            val desk = HelioliftDesk(w, h)
            val grid = HelioliftPlanGrid(desk, connection = true)
            assertEquals((w - grid.width) / 2, grid.x)
            assertEquals((h - grid.height) / 2, grid.y)
            assertTrue(grid.y >= desk.margin && grid.x >= desk.margin)
            assertEquals(3, grid.capacity)
            val retry = grid.cell(grid.rows - 2)
            val footer = grid.cell(grid.rows - 1)
            assertTrue(grid.cell(1 + grid.capacity).bottom < retry.y)
            assertTrue(retry.bottom < footer.y && footer.bottom <= grid.y + grid.height)
            assertTrue(retry.contains(retry.cx.toDouble(), retry.cy.toDouble()))
            assertFalse(retry.contains(retry.cx.toDouble(), footer.cy.toDouble()))
            assertEquals(3, grid.offset(5, 6))
        }
    }

    @Test fun rowsAndShortcutsHaveDisjointReachableTargetsAtEveryConsoleScale() {
        for ((w, h) in listOf(320 to 174, 320 to 180, 360 to 240, 480 to 270,
            560 to 300, 640 to 360, 960 to 540, 1920 to 1080)) {
            val desk = HelioliftDesk(w, h)
            val grid = HelioliftPlanGrid(desk)
            assertTrue(grid.capacity >= 6)
            assertTrue(grid.y + grid.height <= h - desk.margin)
            for (columns in 1..8) for (line in 0 until grid.rows) {
                val areas = (0 until columns).map { col -> grid.cell(line, col, columns) }
                assertTrue(areas.zipWithNext().all { (a, b) -> a.x + a.w < b.x })
                for (area in areas) {
                    assertTrue(area.x >= desk.margin && area.x + area.w <= w - desk.margin)
                    assertTrue(area.w >= desk.u(30) && area.h >= desk.u(13))
                    assertTrue(area.contains(area.x.toDouble(), area.y.toDouble()))
                    assertFalse(area.contains((area.x + area.w).toDouble(), area.y.toDouble()))
                    assertFalse(area.contains(area.x.toDouble(), (area.y + area.h).toDouble()))
                }
                if (line + 1 < grid.rows) assertTrue(areas.first().let { it.y + it.h < grid.cell(line + 1).y })
            }
            for (total in listOf(1, 8, 23, 96, 126)) {
                assertEquals(0, grid.offset(-1, total))
                assertEquals(maxOf(0, total - grid.capacity), grid.offset(Int.MAX_VALUE, total))
            }
        }
    }
}
