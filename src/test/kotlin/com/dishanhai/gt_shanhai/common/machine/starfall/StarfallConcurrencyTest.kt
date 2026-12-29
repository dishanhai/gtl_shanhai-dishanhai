package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse.IMPACT_TICK
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

internal class StarfallConcurrencyTest {
    private val data = StarfallData()
    private val owner = UUID(101, 202)
    private val site = StarfallSite(requireNotNull(ResourceLocation.tryParse("minecraft:overworld")), 64L)
    private val first = data.station(owner, site, 89L)
    private val second = data.station(owner, site.copy(position = 128L), 89L)
    private val campaign = first.campaign
    private val impactAt = 3_000_000_000L

    private fun order(program: Program, system: Int) = StarfallOrder(
        Action.FIRE, 0, program, 0, listOf(Target(system, if (program.planetary()) 0 else -1))
    )

    private fun launch(station: StarfallStation, order: StarfallOrder) {
        val plan = checkNotNull(campaign.quote(order).plan)
        val start = impactAt - IMPACT_TICK - plan.ticks() + 1
        assertEquals(Notice.STARTED, station.start(start, order, plan) { Notice.NONE })
        data.changed(station)
    }

    private fun approachImpact() {
        for (tick in (data.active.values.minOf { it.lastTick } + 1) until impactAt) {
            for (station in data.active.values) {
                station.local(tick, { Notice.NONE }, { Notice.NONE })
                station.world(tick)
            }
        }
        for (station in data.active.values) {
            assertEquals(Phase.TRANSIT, station.phase)
            assertEquals(IMPACT_TICK - 1, station.pulse)
            assertNull(station.receipt)
        }
    }

    private fun reload(source: StarfallData): StarfallData {
        val tag = source.save(CompoundTag())
        val loaded = StarfallData.load(tag)
        assertTrue(loaded.writable)
        assertEquals(tag, loaded.save(CompoundTag()))
        return loaded
    }

    @Test
    fun simultaneousImpactsFollowSiteOrderAcrossReloadEvenWhenLaunchOrderIsReversed() {
        // SHOCK starts earlier. SHIELD must resolve first for the crisis in system 2 to reach system 1.
        launch(second, order(Program.SHOCK, 2))
        launch(first, order(Program.SHIELD, 0))
        approachImpact()
        val restored = reload(data)
        for (run in listOf(data, restored)) {
            assertEquals(listOf(first.site, second.site), run.active.keys.toList())
            val chart = run.campaigns.getValue(owner)
            assertFalse(chart.nodes[1].crisis())
            for (station in run.active.values) {
                assertTrue(station.world(impactAt))
                assertFalse(station.world(impactAt))
                assertEquals(station.plan, station.receipt)
            }
            assertTrue(chart.nodes[1].crisis())
            assertEquals(1, chart.nodes[0].protectedMask())
            assertFalse(chart.nodes[2].crisis())
            assertFalse(chart.nodes[2].fleet())
            assertEquals(4, chart.points)
            assertEquals(1, chart.loot[Reward.RELIC.ordinal])
            assertEquals(0, chart.reserved())
        }
        assertEquals(data.save(CompoundTag()), restored.save(CompoundTag()))
    }

    @Test
    fun identicalCoordinatesInDifferentDimensionsKeepBothReservations() {
        val nether = site.copy(dimension = requireNotNull(ResourceLocation.tryParse("minecraft:the_nether")))
        launch(data.station(owner, nether, 89L), order(Program.SHOCK, 2))
        launch(first, order(Program.SHIELD, 0))
        val restored = reload(data)
        for (run in listOf(data, restored)) {
            assertEquals(listOf(site, nether), run.active.keys.toList())
            assertEquals(5, run.campaigns.getValue(owner).reserved())
        }
    }

    private fun rejectOverbooking(program: Program) {
        val other = order(program, 2)
        val earlierQuote = checkNotNull(campaign.quote(other).plan)
        launch(first, order(program, 0))
        assertEquals(Notice.CAPACITY, campaign.quote(other).reason)
        assertEquals(Notice.STALE, second.start(first.lastTick, other, earlierQuote) {
            error("An overbooked order must not debit its console")
        })
        assertEquals(Phase.IDLE, second.phase)
        approachImpact()
        val restored = reload(data)
        assertEquals(listOf(first.site), restored.active.keys.toList())
        assertEquals(Notice.CAPACITY, restored.campaigns.getValue(owner).quote(other).reason)
    }

    @Test
    fun pendingResearchPointsCountAgainstOtherConsoles() {
        campaign.points = Int.MAX_VALUE - 5
        rejectOverbooking(Program.FALL)
    }

    @Test
    fun pendingSalvageReservesOnlyItsOwnRewardBalance() {
        campaign.loot[Reward.DEBRIS.ordinal] = Int.MAX_VALUE - 1
        rejectOverbooking(Program.CRACK)
        assertEquals(Notice.PREVIEW, campaign.quote(order(Program.SHOCK, 2)).reason)
    }

    @Test
    fun exactCapacitySurvivesReloadBeforeBetweenAndAfterTwoImpacts() {
        val reward = Reward.SINGULARITY.ordinal
        campaign.points = Int.MAX_VALUE - 6
        campaign.loot[reward] = Int.MAX_VALUE - (2 + campaign.nodes[0].intact() + campaign.nodes[2].intact())
        launch(first, order(Program.FALL, 0))
        launch(second, order(Program.FALL, 2))
        approachImpact()
        val before = reload(data)
        assertTrue(before.active.getValue(first.site).world(impactAt))
        val between = reload(before)
        assertEquals(Int.MAX_VALUE - 3, between.campaigns.getValue(owner).points)
        assertFalse(between.active.getValue(first.site).world(impactAt))
        assertTrue(between.active.getValue(second.site).world(impactAt))
        val after = reload(between)
        val settled = after.campaigns.getValue(owner)
        assertEquals(Int.MAX_VALUE, settled.points)
        assertEquals(Int.MAX_VALUE, settled.loot[reward])
        assertEquals(0, settled.reserved())
        assertTrue(after.active.values.all { !it.world(impactAt) })
    }
}
