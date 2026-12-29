package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

internal class StarfallCampaignTest {
    private val data = StarfallData()
    private val owner = UUID(733L, 21L)
    private fun station(id: Long) = data.station(owner, StarfallSite(ResourceLocation("minecraft:overworld"), id), 819L)
    private val s = station(1L)
    private val c = s.campaign

    private fun order(p: Program, vararg targets: Int, range: Int = 0) =
        StarfallOrder(Action.FIRE, 0, p, range, targets.map {
            if (p.planetary()) Target(it / 10, it % 10) else Target(it, -1)
        })

    private fun quote(p: Program, vararg targets: Int, range: Int = 0) =
        requireNotNull(c.quote(order(p, *targets, range = range)).plan)

    private fun resolve(p: Program, vararg targets: Int, range: Int = 0): Plan {
        val intent = order(p, *targets, range = range)
        val plan = requireNotNull(c.quote(intent).plan)
        var now = s.lastTick + 1
        assertEquals(Notice.STARTED, s.start(now, intent, plan) { Notice.NONE })
        while (s.phase == Phase.CHARGING || s.phase == Phase.PULSE) {
            assertTrue(s.local(++now, { Notice.NONE }, { Notice.NONE }))
        }
        while (s.phase != Phase.IDLE) assertTrue(s.world(++now))
        return requireNotNull(s.receipt)
    }

    @Test
    fun previewIsPureAndFourRingsCanBeProbedBeforeTheHeavyShot() {
        val before = c.nodes.toList()
        val shot = quote(FALL, 1)
        assertTrue(shot.hits().single().intercepted())
        assertEquals(0, shot.hits().single().ringsAfter())
        assertEquals(320, shot.matter())
        assertEquals(7200, shot.cooldown())
        assertEquals(1440, shot.ticks())
        assertEquals(102400, shot.plasma())
        assertEquals(before, c.nodes.toList())
        val probe = resolve(CRACK, 10)
        assertEquals(64, probe.matter())
        assertEquals(720, probe.cooldown())
        assertEquals(3, c.nodes[1].rings())
        assertEquals(0, c.nodes[1].broken())
        assertTrue(c.loot.all { it == 0 })
        val hit = resolve(FALL, 1)
        assertFalse(hit.hits().single().intercepted())
        assertEquals(3, hit.hits().single().ringsAfter())
        assertEquals(384, probe.matter() + hit.matter())
        assertEquals(640, 2 * shot.matter())
        assertEquals(Fate.BLACK_HOLE, c.nodes[1].fate())
        assertEquals(1 + before[1].planets(), c.loot[Reward.SINGULARITY.ordinal])
        for (p in Program.values()) assertNull(c.quote(order(p, if (p.planetary()) 10 else 1)).plan)
    }

    @Test
    fun simultaneousInterceptionsUseSelectionOrderAndOneOpeningCharge() {
        c.tech[Tech.TARGETING.ordinal] = 3
        val n = c.nodes[1]
        c.nodes[1] = Node(1, n.spectrum(), 1, n.planets(), 0, 0, true, false, false, 0, false, Fate.NORMAL)
        val plan = resolve(CRACK, 11, 10, 0)
        assertEquals(listOf(true, false, false), plan.hits().map { it.intercepted() })
        assertEquals(192, plan.matter())
        assertEquals(64000, plan.spacetime())
        assertEquals(600, plan.ticks())
        assertEquals(720, plan.cooldown())
        assertEquals(1, c.nodes[1].broken())
        assertEquals(2, c.loot[Reward.DEBRIS.ordinal])
        assertEquals(2, c.points)
        assertEquals(Notice.UNAVAILABLE, c.quote(order(SHIELD, 10)).reason)
        assertEquals(Notice.INVALID, c.quote(order(CRACK, 11, 11)).reason)
    }

    @Test
    fun absenceOfGuardsAndTerminalFatesCannotMintAnotherRelic() {
        assertEquals(Reward.RELIC, resolve(SHOCK, 0).hits().single().reward())
        assertEquals(Notice.UNAVAILABLE, c.quote(order(SHOCK, 0)).reason)
        assertEquals(1, c.loot[Reward.RELIC.ordinal])
        val initial = c.nodes[0].planets()
        resolve(SHIELD, 0)
        resolve(CRACK, 1)
        assertEquals(1, c.nodes[0].protectedMask())
        assertEquals(initial - 2, c.nodes[0].intact())
        assertFalse(c.nodes[0].crisis())
        val final = resolve(FALL, 0)
        assertEquals(initial - 1, final.hits().single().amount())
        assertEquals(1, c.nodes[0].protectedMask())
        assertEquals(0, c.nodes[0].intact())
        assertEquals(1, c.loot[Reward.RELIC.ordinal])
        assertEquals(8, c.points)
    }

    @Test
    fun hazardMovesOneLaneAndShieldIsolationAndStormAffectRoutes() {
        assertTrue(c.nodes[2].crisis())
        resolve(CRACK, 0)
        assertTrue(c.nodes[1].crisis())
        assertFalse(c.nodes[0].crisis())
        resolve(CRACK, 1)
        assertTrue(c.nodes[0].crisis())
        assertEquals(Notice.CRISIS, c.survey { error("survey should not debit") })
        resolve(STORM, 0)
        assertEquals(listOf(3, 3, 0), c.nodes.take(3).map { it.storm() })
        assertFalse(c.nodes[0].crisis())
        assertFalse(c.nodes[1].crisis())
        assertEquals(Notice.SURVEYED, c.survey { Notice.NONE })
        resolve(ISOLATE, 2)
        assertTrue(c.nodes[2].sealed())
        assertFalse(c.nodes[2].crisis())
        assertEquals(2, c.nodes[0].storm())
        c.tech[Tech.RANGE.ordinal] = 5
        assertEquals(setOf(0, 1), quote(STORM, 0, range = 5).hits().map { it.target().system() }.toSet())
        assertEquals(Notice.UNAVAILABLE, c.quote(order(ISOLATE, 2)).reason)
    }

    @Test
    fun knownOnlyExpansionDeduplicatesOverlappingSelectionsAndStopsAtNine() {
        assertEquals(3, c.chart().count { it.known() })
        assertTrue(c.chart().drop(3).all { !it.fleet() && it.rings() == 0 && it.spectrum() == 0 && !it.crisis() })
        assertEquals(Notice.COMPUTE, c.survey { Notice.COMPUTE })
        assertEquals(3, c.known)
        assertEquals(Notice.UNKNOWN, c.quote(order(FALL, 3)).reason)
        assertEquals(Notice.RESEARCH, c.quote(order(STORM, 0, range = 1)).reason)
        c.tech[Tech.RANGE.ordinal] = 5
        c.tech[Tech.TARGETING.ordinal] = 5
        assertEquals(3, quote(STORM, 1, 2, range = 5).hits().size)
        repeat(6) { assertEquals(Notice.SURVEYED, c.survey { Notice.NONE }) }
        assertEquals(Notice.FINISH, c.survey { error("already complete") })
        val p = quote(STORM, 1, 4, 6, range = 5)
        assertEquals(9, p.hits().map { it.target() }.distinct().size)
        assertEquals(3, p.targets().size)
        assertEquals(2880, p.matter())
        assertEquals(4560, p.ticks())
        assertEquals(2_295_123_148_800L, p.energy())
        assertEquals(74_711_040L, p.computation())
        assertEquals(0, p.plasma())
        assertEquals(3840, quote(FALL, 0, 1, 2).ticks())
        assertEquals(307200, quote(FALL, 0, 1, 2).plasma())
        assertEquals(Notice.INVALID, c.quote(order(FALL, 0, range = 1)).reason)
        assertEquals(Notice.INVALID, c.quote(order(CRACK, 0, range = 1)).reason)
        assertEquals(Notice.CAPACITY, c.quote(order(FALL, 0, 1, 2, 3)).reason)
        assertEquals(Notice.CAPACITY, c.quote(order(SHIELD, 0, 1, 2, 10, 11, 12)).reason)
        assertEquals(Notice.INVALID, c.quote(order(SHIELD, 5)).reason)
    }

    @Test
    fun allResearchIsReachableAndForecastsAreChargedExactlyOnce() {
        assertEquals(Notice.RESEARCH, c.quote(order(STRANGE, 0)).reason)
        assertEquals(Notice.RESEARCH, c.quote(order(SACRIFICE, 0)).reason)
        assertEquals(Notice.POINTS, c.learn(Tech.RANGE.ordinal) { error("not enough points") })
        val levels = Tech.values().sumOf { it.max() * (it.max() + 1) / 2 }
        // Earn the entire cost via real single-use, never-regenerated rewards.
        var relics = 0
        while (c.points < levels || relics < 5) {
            repeat(6) { assertEquals(Notice.SURVEYED, c.survey { Notice.NONE }) }
            for (i in 0..2 step 2) {
                resolve(SHOCK, i)
                assertEquals(Notice.CLAIMED, c.claim(Reward.RELIC.ordinal) { _, n -> relics += n; true })
                for (orbit in 0 until c.nodes[i].planets()) resolve(SHIELD, i * 10 + orbit)
                resolve(FALL, i)
            }
            val saved = c.loot.copyOf()
            assertEquals(Notice.ARCHIVED, c.archive())
            assertArrayEquals(saved, c.loot)
            assertNull(s.receipt)
            assertEquals(3, c.known)
            assertTrue(c.sector <= 6)
        }
        val before = c.points
        val forecasts = relics
        assertEquals(Notice.PREDICTION, c.learn(Tech.RANGE.ordinal) { false })
        assertEquals(before, c.points)
        for (t in Tech.values()) {
            repeat(t.max()) { index ->
                assertEquals(Notice.LEARNED, c.learn(t.ordinal) { relics--; true })
                if (t == Tech.TARGETING) {
                    assertEquals(minOf(5, 3 + index), c.planetLimit())
                    assertEquals(1 + maxOf(0, index - 2), c.systemLimit())
                }
            }
            assertEquals(Notice.FINISH, c.learn(t.ordinal) { error("maxed") })
        }
        assertEquals(forecasts - 5, relics)
        assertEquals(before - levels, c.points)
        assertEquals(48, quote(CRACK, 0).matter())
        assertEquals(180, quote(CRACK, 0).cooldown())
        assertEquals(240, quote(STRANGE, 0).matter())
        assertEquals(3600, quote(STRANGE, 0).cooldown())
        val strange = resolve(STRANGE, 0).hits().single()
        assertEquals(c.nodes[0].planets() + 4, strange.amount())
        assertEquals(if (c.nodes[0].spectrum() < 3) Fate.PULSAR else Fate.NEUTRON, strange.fate())
        val sacrifice = resolve(SACRIFICE, 2).hits().single()
        assertEquals(Fate.SHROUD, sacrifice.fate())
        assertEquals(c.nodes[2].planets() + 3, sacrifice.amount())
    }
}
