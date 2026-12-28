package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftFirstSupply
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftFirstSupply.Line
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.snapshot
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.Companion.DURATION
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node
import net.minecraft.SharedConstants
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

/** Check first-use quotes against validated server projections and actual scheduler debits. */
class HelioliftFirstSupplyTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private fun recipes(view: View) = view.plans().getValue(view.selected()).orders().map {
        requireNotNull(HelioliftRecipe.find(it.recipe()))
    }

    private fun quote(view: View): Map<String, Line> {
        val lines = requireNotNull(HelioliftFirstSupply.quote(view, recipes(view)))
        return lines.associateBy { it.id }.also { assertEquals(lines.size, it.size) }
    }

    private fun assertDebits(f: HelioliftIndustrialFixture, bill: Map<String, Line>) {
        val taken = f.link.taken.filterKeys { it != WATER && it != STABILIZER }
        assertEquals(bill.mapValues { it.value.required }, taken)
        for (line in bill.values) assertEquals(line.fluid, f.link.media.getValue(line.id))
    }

    @Test fun repeatedOrdersOnAnOldStationShareCalibrationAndKeepPartialDeliveries() {
        val f = HelioliftIndustrialFixture(Tier.STANDARD)
        f.start(Plan("plates", listOf(
            Order("armor", listOf(Group(1, 1), Group(1, 2)), Policy.BATCHES, 0, 2L),
            Order("armor", listOf(Group(1, 4)), Policy.BATCHES, 0, 1L))))
        val before = snapshot(f.star, 0, null)
        val bill = quote(before)
        assertEquals(Line(COIL, false, 1L, 0L), bill[COIL])
        assertEquals(Line(MATRIX, false, 1L, 0L), bill[MATRIX])
        val plate = "gtceu:double_tritanium_plate"
        assertEquals(Line(plate, false, 64L, 0L), bill[plate])
        assertNull(HelioliftFirstSupply.quote(HelioliftPlanService.view(UUID.randomUUID(), f.star), recipes(before)))
        assertNull(HelioliftFirstSupply.quote(before, listOf(requireNotNull(HelioliftRecipe.find("cosmic_torrent")))))

        f.link.inputs[plate] = 17L
        f.tick(f.s.site.all)
        val partial = quote(snapshot(f.star, 1, null))
        assertEquals(47L, partial.getValue(plate).missing)
        assertEquals(0L, partial.getValue(MATRIX).missing)
        assertEquals(bill, quote(before))
        f.link.inputs[plate] = 47L
        f.tick(f.s.site.all)
        assertDebits(f, bill)
        assertTrue(quote(snapshot(f.star, 2, null)).isEmpty())
    }

    @Test fun unifiedGuidesSkipSeparationAndUseStationStockUntilTheFirstPaidTick() {
        val f = HelioliftIndustrialFixture(Tier.O, true)
        fun startGuide(node: Node) {
            val guides = presets(Tier.O, f.s.account.unlocked, HelioliftUpgrades.completed(f.s.industry))
            f.start(guides.single { presetIndex(it.name()) == guideIndex(node) })
        }
        startGuide(Node.SEPARATION)
        assertTrue(quote(snapshot(f.star, 0, null)).isEmpty())
        repeat(DURATION) { f.tick(f.s.site.all) }
        startGuide(Node.SMELTING)
        val bill = quote(snapshot(f.star, DURATION.toLong(), null))
        assertEquals(2L, bill.getValue(MATRIX).required)
        assertEquals(6, bill.values.count { !it.fluid && it.required == 64L })
        f.link.refuseDebit = true
        f.tick(f.s.site.all)
        val held = quote(snapshot(f.star, DURATION + 1L, null))
        assertEquals(bill.keys, held.keys)
        assertTrue(held.values.all { it.stored == it.required && it.missing == 0L })
        f.link.refuseDebit = false
        f.tick(f.s.site.all)
        assertDebits(f, bill)
        assertTrue(quote(snapshot(f.star, DURATION + 2L, null)).isEmpty())
    }

    @Test fun distinctRecipesAddSharedFluidSamplesButWaitingProductsNeverFundThem() {
        val f = HelioliftIndustrialFixture(Tier.O)
        f.start(Plan("cores", listOf("stellar_cores", "time_reversal", "chronal_bond").mapIndexed { i, id ->
            Order(id, listOf(Group(i + 1, 0x1b)), Policy.BATCHES, 0, 1L)
        }))
        val cores = quote(snapshot(f.star, 0, null))
        assertEquals(3L, cores.getValue(MATRIX).required)
        assertEquals(3, cores.values.count { it.fluid && it.required == 2_000L })
        f.link.insertLimit = 0L
        repeat(DURATION) { f.tick(f.s.site.all) }
        assertDebits(f, cores)

        f.start(Plan("ring", listOf("phase_torrent", "millennium_torrent").mapIndexed { i, id ->
            Order(id, listOf(Group(i + 1, 0xff)), Policy.BATCHES, 0, 1L)
        }))
        val before = snapshot(f.star, DURATION.toLong(), null)
        val plasma = "gtceu:raw_star_matter_plasma"
        assertTrue(before.machine()!!.industrial()!!.stock().getValue(plasma).waiting() > 0)
        val ring = quote(before)
        assertFalse(COIL in ring)
        assertEquals(Line(SYNC, false, 1L, 0L), ring[SYNC])
        assertEquals(Line(plasma, true, 2_000L, 0L), ring[plasma])

        f.link.cwu = 8L * CWU
        f.link.refuseCompute = true
        f.tick(f.s.site.all)
        val held = quote(snapshot(f.star, DURATION + 1L, null))
        assertEquals(Line(plasma, true, 2_000L, 1_000L), held[plasma])
        assertEquals(1_000L, held.getValue(plasma).missing)
        f.link.refuseCompute = false
        f.tick(f.s.site.all)
        val next = quote(snapshot(f.star, DURATION + 2L, null))
        assertFalse(SYNC in next)
        assertEquals(1L, next.getValue(MATRIX).required)
        assertEquals(1_000L, next.getValue(plasma).missing)
    }
}
