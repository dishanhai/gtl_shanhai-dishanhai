package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftProductionReadout.*
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftStatusSession.State
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftObservationTest
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftProduct
import com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply
import net.minecraft.SharedConstants
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class HelioliftProductionReadoutTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    private val panel = HelioliftProductionReadout()
    private fun local(n: Int) = HelioliftSurvey.Reading(true,
        List(n) { HelioliftSurvey.Channel(HelioliftSurvey.Status.CLEAR, null) }, n, 0)
    private fun rows(detail: Detail, section: Section = Section.WORK, beam: Int = 0): List<Row> {
        panel.select(section)
        return panel.rows(State.FRESH, detail, local(detail.calibration().beams()), beam, 2)
    }
    private fun Component.key() = (contents as? TranslatableContents)?.key?.substringAfter("heliolift.ui.production.")
    private fun List<Row>.keys() = mapNotNull { it.name.key() }
    private fun List<Row>.named(key: String) = first { it.name.key() == key }

    @ParameterizedTest @EnumSource(Tier::class)
    fun onlyFreshCanDescribeTheSite(tier: Tier) {
        val d = HelioliftObservationTest.example(tier, true).detail()!!
        for (page in Section.entries) {
            panel.select(page)
            for (state in State.entries) {
                if (state == State.FRESH) continue
                for (detail in listOf(null, d)) {
                    val result = panel.rows(state, detail, local(d.calibration().beams()), 0, 1)
                    assertEquals("view." + state.name, result.first().name.key())
                    assertTrue(result.all { it.action == null && it.value == null && it.progress == null })
                    assertTrue(result.drop(1).all { it.name.key() in setOf("source.back", "source.retry") })
                }
            }
        }
    }

    @Test fun onlyExpiredDisplayCanRetainAnonymousAgeWithoutAFreshFrame() {
        val local = local(6)
        for (state in State.entries) {
            val rows = panel.rows(state, null, local, 0, 0, 41)
            assertEquals(state == State.STALE, "source.received" in rows.keys())
            assertFalse(rows.any { it.action != null || it.value != null || it.progress != null })
        }
        assertFalse(panel.rows(State.STALE, null, local, 0, 0).keys().contains("source.received"))
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun oneToOnePhysicalJobsAndAllTierPorts(tier: Tier) {
        val d = HelioliftObservationTest.example(tier, false).detail()!!
        val c = d.calibration()
        val found = mutableSetOf<Int>()
        repeat(c.beams()) { beam ->
            val orders = rows(d, Section.JOBS, beam)
            val keys = orders.mapNotNull { it.action as? JobKey }
            assertEquals(c.ranks(), keys.size)
            for (key in keys) {
                val i = HelioliftProductionReadout.slot(beam, key.rank, c.beams())
                assertTrue(found.add(i))
                assertEquals(d.jobs()[i].jobNumber(), key.number)
                panel.activate(key)
                val cost = rows(d, Section.COST, beam)
                val water = if (key.rank == 0) 5 else if (key.rank < 3) 6 else 7
                assertEquals(plain(water.toString() + " mB"), cost.named("step.water").value)
                assertEquals(plain(if (key.rank == 0) "0 CWU" else "4 CWU"), cost.named("step.cwu").value)
            }
            assertEquals(d.jobs().filterIndexed { i, _ -> i % c.beams() == beam }.map { it.progress() }.filter { it > 0 },
                orders.mapNotNull { it.progress })
        }
        assertEquals((0 until c.slots()).toSet(), found)
        for ((index, action) in rows(d, Section.PORTS).mapNotNull { it.action as? PortKey }.withIndex()) {
            assertNull(panel.port)
            panel.activate(action)
            val expected = d.ports().getValue(action.role.name)
            assertEquals(listOf("+X","−X","+Z","−Z","+Y")[index], HelioliftProductionReadout.direction(expected))
            val point = d.binding().center().offset(expected.offset())
            val selected = rows(d, Section.PORTS)
            assertEquals(plain(point.toShortString()), selected.named("port.location").value)
            assertEquals(action, selected.single { it.selected }.action)
            panel.activate(action)
        }
        assertNull(panel.port)
        assertEquals(5, rows(d, Section.PORTS).count { it.action != null })
        assertEquals(14, rows(d, Section.INPUTS).count { it.action is SupplyKey })
        for (item in LiftSupply.entries) {
            panel.activate(SupplyKey(item))
            assertTrue(rows(d, Section.INPUTS).keys().containsAll(listOf("input.received", "input.room",
                "input.spent", "input.returned")))
        }
        panel.reset()
        assertNull(panel.supply)
        assertNull(panel.port)
    }

    @Test fun serverCanDisagreeWithLocalAndUnknownIsNeverClassifiedAsObstructed() {
        val d = HelioliftObservationTest.example(Tier.O,true).detail()!!
        for (mask in 0..255) {
            val unknown = (mask.inv() and 0x55)
            val sample = Sample("READY",mask,unknown,emptyList(),null,null,null,null,emptyList())
            for (beam in 0..7) {
                val status = HelioliftProductionReadout.path(sample, beam)
                assertEquals(mask and (1 shl beam) != 0, status == HelioliftSurvey.Status.CLEAR)
                assertEquals(unknown and (1 shl beam) != 0, status == HelioliftSurvey.Status.UNLOADED)
            }
        }
        val unknown = rows(d, Section.PATH)
        assertEquals(plain(0), unknown.named("path.closed").value)
        assertEquals(plain(8), unknown.named("path.unverified").value)
        val sample = Sample("READY",254,0,emptyList(),null,null,null,null,listOf(Limit.NEED_ALL_PATHS))
        val reading = d.frame(10, observation = sample)
        val optics = rows(reading, Section.PATH)
        assertEquals(label("status.clear"), optics.named("source.local").value)
        assertEquals(production("path.blocked"), optics.named("source.server").value)
        assertFalse(optics.keys().contains("path.serverIssue"))
        assertEquals(Jump(Section.PATH, 0), rows(reading).single { it.action != null }.action)
    }

    @Test fun stepIsNotHistoryAndPositivePaymentCanCoexistWithLimits() {
        val d = HelioliftObservationTest.example(Tier.O,false).detail()!!
        val paid = Step(1, Kind.WORK, 84, 0, 84, 560L * 524288, 560, 308)
        val limits = listOf(Limit.JOB_PATH, Limit.WATER, Limit.CWU_DECLINED)
        val sample = Sample("READY",254,0,emptyList(),paid,paid,null,null,limits)
        val present = rows(d.frame(20,observation = sample))
        assertEquals("step.WORK", present.first().value!!.key())
        assertEquals(limits.map { HelioliftProductionReadout.limitKey(it) }, present.keys().filter { it.startsWith("limit.") })
        for (step in listOf(null, Step(1,Kind.NONE,0,0,0,0,0,0))) {
            val s = Sample("READY",255,0,emptyList(),step,paid,null,null,emptyList())
            val r = rows(d.frame(21, observation = s))
            assertEquals(if (step == null) "source.missing" else "step.NONE", r.first().value!!.key())
            assertTrue(r.keys().contains("source.paidAt"))
            assertEquals(step != null, "step.eu" in r.keys().takeWhile { it != "step.last" })
        }
        val quote = HelioliftObservationTest.example(Tier.STANDARD,true).detail()!!
        val table = rows(quote, Section.BUILD)
        assertTrue(table.keys().containsAll(listOf("build.segment","build.target","build.required",
            "build.shortage","build.goalList","build.segmentList")))
        assertFalse("build.target" in rows(d,Section.BUILD).keys())
    }

    @Test fun pendingConflictConfirmedZeroAndMissingAreSeparate() {
        val d = HelioliftObservationTest.example(Tier.STANDARD,true).detail()!!
        val id = 9_007_199_254_740_993L
        val key = LiftSupply.EU.id
        assertTrue("receipt.none" in rows(d,Section.OUTPUT).keys())
        for (state in ReceiptState.entries) {
            val ticket = Receipt(id,"SUPPLY",key,64, if (state == ReceiptState.CONFIRMED) 0L else null,state)
            val f = d.frame(id, ticket = ticket)
            val table = rows(f, Section.OUTPUT)
            assertEquals(plain(id), table.named("receipt.number").value)
            assertTrue("receipt." + state.name in table.keys())
            assertEquals(state == ReceiptState.CONFIRMED, "receipt.CONFIRMED" in table.keys())
            assertFalse(table.keys().any { it == "flow.PRODUCT" })
        }
    }

    @Test fun oneMoreNickelReleasesRoomAndTransitIsSubtractedExactlyOnce() {
        val stock = LiftProduct.entries.associate { k ->
            val size = 192L * k.pieces
            k.id to Product(size,0,size - k.pieces - 3,3,0)
        }.toMutableMap()
        assertEquals(1L, HelioliftProductionReadout.room(stock))
        stock[LiftProduct.NICKEL.id] = Product(9216,0,9169,0,0)
        assertEquals(0L, HelioliftProductionReadout.room(stock))
        assertEquals(47L, HelioliftProductionReadout.space(stock.getValue(LiftProduct.NICKEL.id)))
        stock[LiftProduct.NICKEL.id] = Product(9216,0,9168,0,1)
        assertEquals(1L, HelioliftProductionReadout.room(stock))
    }

    @Test fun eachSectionCyclesWithinItsOwnBank() {
        for (s in Section.entries) {
            assertSame(s, s.turn(1).turn(-1))
            assertSame(s, s.turn(s.count))
            assertEquals((0 until s.count).toSet(), (0 until s.count).map { s.turn(it).index }.toSet())
            assertTrue((0..s.count).all { s.paths == s.turn(it).paths })
        }
    }
}
