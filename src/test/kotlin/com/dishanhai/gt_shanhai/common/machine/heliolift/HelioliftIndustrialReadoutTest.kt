package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.Section.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.DRAIN
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.PAUSE
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue
import net.minecraft.SharedConstants
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

/** Use the actual scheduler and validated projection. Only external links and translated registry names are stand-ins. */
class HelioliftIndustrialReadoutTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private val panel = HelioliftProductionReadout { id, _ -> plain(id) }
    private val observation = HelioliftIndustrialObservation()
    private fun rows(v: View, section: Section, beam: Int = 0): List<Row> {
        panel.select(section)
        val n = HelioliftTariff.of(v.tier()).beams
        val local = HelioliftSurvey.Reading(true,
            List(n) { HelioliftSurvey.Channel(HelioliftSurvey.Status.CLEAR, null) }, n, 0)
        return panel.industrialRows(v, local, beam, 2, 1)
    }

    private fun Component.key() = (contents as? TranslatableContents)?.key?.substringAfter("heliolift.ui.production.")
    private fun List<Row>.named(key: String) = first { it.name.key() == key }
    private fun List<Row>.current() = takeWhile { it.name.key() != "step.last" }
    private fun units(n: Number, unit: String) = plain(NumberFormat.getIntegerInstance(Locale.US).format(n) + " " + unit)

    @Test fun aRunningPlanWithoutAnInspectionShowsNeitherZeroPaymentNorACompletedPath() {
        val f = start(Tier.O, "spacetime_torrent", 255, 2)
        val v = snapshot(f.star, 1, observation)
        assertEquals(production("source.missing"), rows(v, WORK).named("mode.RUN").value)
        assertFalse(rows(v, WORK).any { it.name.key() in setOf("step.eu", "step.cwu", "industry.water") })
        val path = rows(v, PATH)
        assertEquals(label("status.clear"), path.named("source.local").value)
        assertEquals(production("source.missing"), path.named("source.server").value)
        assertFalse(path.any { it.name.key() in setOf("path.clear", "path.closed", "path.serverIssue") })
        val legacy = HelioliftPlanService.view(UUID.randomUUID(), f.star)
        for (section in Section.entries) {
            val fallback = rows(legacy, section)
            assertEquals("view.UNAVAILABLE", fallback.first().name.key())
            assertTrue(fallback.none { it.action != null || it.value != null || it.progress != null })
        }
    }

    @Test fun resonanceFollowsActualPaymentsAndOnlyTheHistoryKeepsTheOldPaceAfterUnlinking() {
        val samples = HelioliftIndustrialSamples.resonance()
        val paid = rows(samples.paid(), WORK).current()
        assertEquals(production("port.LINKED"), paid.named("industry.harvester").value)
        assertTrue(paid.any { it.name == paceText(Pace.BOTH) })
        assertEquals(plain("3"), rows(samples.paid(), STAR).named("industry.extra").value)
        assertEquals(4, rows(samples.paid(), JOBS).named("industry.progress").progress)
        assertTrue(rows(samples.paid(), COST).any { it.name == batchTimes() })
        val stopped = rows(samples.disconnected(), WORK)
        assertEquals(production("port.UNLINKED"), stopped.named("industry.harvester").value)
        assertEquals(plain("0 EU"), stopped.current().named("step.eu").value)
        assertFalse(stopped.current().any { it.name == paceText(Pace.BOTH) })
        assertEquals(1, stopped.count { it.name == paceText(Pace.BOTH) })
        val resumed = rows(samples.resumed(), WORK)
        assertTrue(resumed.current().any { it.name == paceText(Pace.BASE) })
        assertFalse(resumed.any { it.name == paceText(Pace.BOTH) })
        assertEquals(6, rows(samples.resumed(), JOBS).named("industry.progress").progress)
    }

    @Test fun slotTicksArePaidIndividuallyButWaterIsChargedOnlyOnStart() {
        val f = start(Tier.O, "spacetime_torrent", 255, 2)
        val first = measure(f, observation, 1)
        val now = rows(first, WORK).current()
        assertEquals(production("step.WORK", "8"), now.named("mode.RUN").value)
        assertEquals(units(f.link.spent, "EU"), now.named("step.eu").value)
        assertEquals(units(f.link.computed, "CWU"), now.named("step.cwu").value)
        assertEquals(units(f.link.taken.getValue(WATER), "mB"), now.named("industry.water").value)
        assertEquals(units(power(Tier.O), "EU"), rows(first, COST).named("step.eu").value)
        assertEquals(units(water(Tier.O), "mB"), rows(first, COST).named("industry.firstWater").value)
        val second = measure(f, observation, 2)
        assertEquals(plain("0 mB"), rows(second, WORK).current().named("industry.water").value)
        val totals = rows(second, STAR)
        assertEquals(plain("16"), totals.named("industry.paid").value)
        assertEquals(units(f.link.spent, "EU"), totals.named("step.eu").value)
        assertEquals(units(f.link.computed, "CWU"), totals.named("step.cwu").value)
        assertEquals(units(f.link.taken.getValue(WATER), "mB"), totals.named("industry.water").value)
        f.link.refuseCompute = true
        val failed = measure(f, observation, 3)
        val blocked = rows(failed, WORK)
        assertEquals(production("step.NONE"), blocked.named("mode.RUN").value)
        assertEquals(plain("0 EU"), blocked.current().named("step.eu").value)
        assertEquals(Jump(PORTS), blocked.named("gt_shanhai.heliolift.limit.cwu").action)
        assertEquals(units(f.link.spent, "EU"), rows(failed, STAR).named("step.eu").value)
        val old = rows(snapshot(f.star, 5, observation), WORK)
        assertEquals(production("source.missing"), old.named("mode.RUN").value)
        assertFalse(old.current().any { it.name.key() == "step.eu" })
        assertTrue(old.any { it.name == production("source.paidAt", 2L) })
    }

    @Test fun aSampleAndItsExportKeepIndependentReceiptsAcrossAStallAndPausedPartialDelivery() {
        val f = start(Tier.O, "spacetime_torrent", 255, 2)
        f.link.insertLimit = 0
        val product = "gtceu:transcendentmetal"
        val first = measure(f, observation, 1)
        rows(first, INPUTS)
        panel.activate(StockKey(product))
        val input = rows(first, INPUTS)
        assertEquals(plain("1,000 mB"), input.named("input.received").value)
        assertEquals(plain("1,000 mB"), input.named("input.spent").value)
        assertEquals(plain("0 mB"), input.single { it.selected }.value)
        assertTrue(input.none { it.name.key() == "industry.delivered" })
        assertTrue(rows(first, OUTPUT).none { it.selected })
        panel.activate(StockKey(product))
        val pending = rows(first, OUTPUT)
        assertEquals(plain("16,000,000,000 mB"), pending.named("product.reserved").value)
        assertEquals(plain("0 mB"), pending.named("industry.waiting").value)
        repeat(HelioliftTariff.DURATION - 2) { f.tick(f.s.site.all) }
        val finished = measure(f, observation, 240)
        val stalled = rows(finished, OUTPUT)
        assertEquals(plain("0 mB"), stalled.named("product.reserved").value)
        assertEquals(plain("16,000,000,000 mB"), stalled.named("industry.waiting").value)
        assertEquals(plain("0 mB"), stalled.named("industry.delivered").value)
        assertEquals(Jump(OUTPUT), rows(finished, WORK).named("gt_shanhai.heliolift.limit.output").action)
        assertEquals(plain("25,216,000,000 mB"), rows(finished, WORK).named("industry.waiting").value)
        assertEquals(1, rows(finished, WORK).count { it.action == Jump(OUTPUT) })
        val energy = f.link.spent
        assertTrue(f.act(PAUSE, -1, null))
        observation.changed(f.s)
        f.link.insertLimit = 17L
        val paused = measure(f, observation, 241)
        assertEquals(production("step.NONE"), rows(paused, WORK).named("mode.PAUSED").value)
        assertEquals(energy, f.link.spent)
        assertEquals(finished.completed(), paused.completed())
        rows(paused, OUTPUT)
        panel.activate(StockKey(product))
        val partial = rows(paused, OUTPUT)
        assertEquals(plain("15,999,999,983 mB"), partial.named("industry.waiting").value)
        assertEquals(units(f.link.sent.getValue(product), "mB"), partial.named("industry.delivered").value)
        f.link.insertLimit = Long.MAX_VALUE
        val delivered = measure(f, observation, 242)
        val sent = rows(delivered, OUTPUT)
        assertEquals(plain("0 mB"), sent.named("industry.waiting").value)
        assertEquals(plain("16,000,000,000 mB"), sent.named("industry.delivered").value)
        assertFalse(rows(delivered, WORK).any { it.name.key() == "industry.waiting" })
        panel.reset(keepSection = true)
        assertTrue(rows(paused, OUTPUT).none { it.selected || it.name.key() == "industry.delivered" })
    }

    @Test fun aPartialDrawAndRefundAreInputReceiptsWithoutPaymentsOrProducts() {
        val f = start(Tier.STANDARD, "armor", 1, 2)
        f.link.extractLimit = 17L
        val held = measure(f, observation, 1)
        rows(held, INPUTS)
        panel.activate(StockKey(WATER))
        val input = rows(held, INPUTS)
        assertEquals(plain("17 mB"), input.single { it.selected }.value)
        assertEquals(plain("17 mB"), input.named("input.received").value)
        assertEquals(plain("0 mB"), input.named("input.spent").value)
        assertTrue(f.act(PAUSE, -1, null))
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, HelioliftLedger.Control.REFUND, 1))
        observation.changed(f.s)
        val refunded = measure(f, observation, 2)
        val after = rows(refunded, INPUTS)
        assertEquals(plain("0 mB"), after.single { it.selected }.value)
        assertEquals(units(f.link.sent.getValue(WATER), "mB"), after.named("input.returned").value)
        assertEquals(0L, refunded.machine()!!.industrial()!!.paidSlots())
        assertTrue(rows(refunded, OUTPUT).none { it.action == StockKey(WATER) })
    }

    @Test fun aPartialSettlementKeepsBothThePaymentAndTheLimitAndDrainingStartsNoNewGroups() {
        val f = HelioliftIndustrialFixture(Tier.STANDARD)
        f.start(Plan("two", listOf(Order("armor", listOf(Group(1, 1), Group(1, 2)), Policy.BATCHES, 0, 2L))))
        f.link.cwu = CWU
        val first = measure(f, observation, 1)
        val work = rows(first, WORK)
        assertEquals(production("step.WORK", "1"), work.named("mode.RUN").value)
        assertEquals(Jump(PORTS), work.named("gt_shanhai.heliolift.limit.cwu").action)
        assertTrue(f.act(DRAIN, -1, null))
        observation.changed(f.s)
        f.link.cwu = Long.MAX_VALUE
        val drain = measure(f, observation, 2)
        val draining = rows(drain, WORK)
        assertEquals(production("step.WORK", "1"), draining.named("mode.DRAIN").value)
        assertTrue(draining.any { it.name.key() == "mode.drainHint" })
        assertEquals(production("unit.slots", "0"), draining.named("step.new").value)
        assertEquals(listOf(2, 0), drain.progress().take(2))
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun itemAmountsPhysicalSlotsAndPortsRemainDistinctOnEveryTier(tier: Tier) {
        val f = start(tier, "armor", 1, 2)
        val v = measure(f, observation, 1)
        val price = f.star.price
        val product = "gtceu:double_tritanium_plate"
        rows(v, INPUTS)
        panel.activate(StockKey(product))
        assertEquals(production("unit.items", "64"), rows(v, INPUTS).named("input.spent").value)
        rows(v, OUTPUT)
        panel.activate(StockKey(product))
        assertEquals(production("unit.items", "1,048,576"), rows(v, OUTPUT).named("product.reserved").value)
        for (beam in 0 until price.beams) {
            val jobs = rows(v, JOBS, beam)
            val keys = jobs.mapNotNull { it.action as? IndustrialSlot }
            assertEquals(List(price.ranks) { IndustrialSlot(beam, it, v.revision()) }, keys)
            assertEquals(if (beam == 0) listOf(1) else emptyList(), jobs.mapNotNull { it.progress })
            panel.activate(keys.last())
            assertEquals(keys.last(), rows(v, JOBS, beam).single { it.selected }.action)
            val physical = (price.ranks - 1) * price.beams + beam + 1
            assertEquals(production("job.location", beam + 1, price.ranks, physical), rows(v, COST, beam).first().name)
        }
        val ports = rows(v, PORTS)
        assertEquals(Role.entries.map { PortKey(it) }, ports.mapNotNull { it.action })
        for (role in Role.entries) {
            panel.activate(PortKey(role))
            val port = rows(v, PORTS)
            val offset = v.machine()!!.ports().getValue(role.name).offset()
            assertEquals(plain(f.s.site.center.offset(offset).toShortString()), port.named("port.location").value)
            assertEquals(PortKey(role), port.single { it.selected }.action)
        }
    }

    @Test fun aFaultOnOneRayIsReportedSeparatelyFromTheLocalViewAndTheWholeGroupProgress() {
        val f = start(Tier.O, "spacetime_torrent", 255, 2)
        val v = measure(f, observation, 1)
        val ids = plain("01 + 02 + 03 + 04 + 05 + 06 + 07 + 08")
        assertEquals(ids, rows(v, JOBS, 6).named("industry.group").value)
        val offset = f.star.price.layout.beams()[6].source()
        val open = 255 xor (1 shl 6)
        observation.settle(2, f.s, open, 0, listOf(Issue(6, Fault.LENS, offset))) { f.tick(open) }
        val blocked = snapshot(f.star, 2, observation)
        assertEquals(Jump(PATH, 6), rows(blocked, WORK).named("gt_shanhai.heliolift.limit.beam").action)
        val path = rows(blocked, PATH, 6)
        assertEquals(label("status.clear"), path.named("source.local").value)
        assertEquals(label("status.lens"), path.named("source.server").value)
        assertEquals(plain(f.s.site.center.offset(offset).toShortString()), path.named("path.serverIssue").value)
        assertEquals(listOf(1), rows(blocked, JOBS, 0).mapNotNull { it.progress })
        observation.settle(3, f.s, open, 1 shl 6, listOf(Issue(6, Fault.UNLOADED, offset))) { f.tick(open) }
        val unknown = rows(snapshot(f.star, 3, observation), PATH, 6)
        assertEquals(production("path.unknown"), unknown.named("source.server").value)
        assertEquals(plain("0"), unknown.named("path.closed").value)
        assertEquals(plain("1"), unknown.named("path.unverified").value)
    }

    @Test fun anIdleBrokenRayCannotTurnAnUnverifiedAssignedRayIntoAConfirmedObstruction() {
        val f = start(Tier.STANDARD, "armor", 2, 2)
        val beams = f.star.price.layout.beams()
        val open = f.s.site.all xor 3
        observation.settle(1, f.s, open, 2, listOf(
            Issue(0, Fault.LENS, beams[0].source()), Issue(1, Fault.UNLOADED, beams[1].source())
        )) { f.tick(open) }
        val v = snapshot(f.star, 1, observation)
        assertEquals("gt_shanhai.heliolift.limit.beam", v.limit())
        assertEquals(Jump(PATH, 1), rows(v, WORK).named("industry.pathPending").action)
    }

    @Test fun theRequestedStockLevelIsLabelledAsATargetEvenWhenActualMeStockIsUnavailable() {
        val f = HelioliftIndustrialFixture(Tier.STANDARD)
        f.start(Plan("stock", listOf(Order("armor", listOf(Group(1, 1)), Policy.STOCK, 0, 640L))))
        f.link.offlineStock = true
        val v = measure(f, observation, 1)
        assertEquals(Jump(OUTPUT), rows(v, WORK).named("gt_shanhai.heliolift.limit.stock").action)
        val target = rows(v, JOBS).named("industry.goal")
        assertEquals(production("industry.goal").append(" · ").append(planText("policy.STOCK")), target.name)
        assertEquals(plain("gtceu:double_tritanium_plate").append("  ").append(production("unit.items", "640")),
            target.value)
        assertEquals(0L, v.machine()!!.industrial()!!.paidSlots())
    }
}
