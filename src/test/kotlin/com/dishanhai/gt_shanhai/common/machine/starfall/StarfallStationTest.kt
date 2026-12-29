package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

internal class StarfallStationTest {
    private val uuid = UUID(909, 121)
    private val site = StarfallSite(requireNotNull(ResourceLocation.tryParse("minecraft:overworld")), 3000)
    private var data = StarfallData()
    private var station = data.station(uuid, site, 89)
    private val c get() = station.campaign
    private var now = 3_000_000_000L
    private val intent = StarfallOrder(Action.FIRE, 0, Program.CRACK, 0, listOf(Target(0, 0)))
    private val quote get() = c.quote(intent).plan!!
    private var payments = 0

    private fun start() {
        val price = quote
        assertEquals(Notice.STARTED, station.start(now, intent, price) {
            assertEquals(price, it)
            payments++
            Notice.NONE
        })
        data.changed(station)
    }

    private fun tick(status: Notice = Notice.NONE, supply: Notice = Notice.NONE) {
        now++
        val progress = station.local(now, { status }, {
            if (supply == Notice.NONE) payments++
            supply
        })
        assertFalse(station.local(now, { error("duplicate check") }, { error("duplicate pay") }))
        val world = station.world(now)
        assertFalse(station.world(now))
        if (progress || world) data.changed(station)
    }

    private fun restart() {
        val nbt = data.save(CompoundTag())
        val loaded = StarfallData.load(nbt)
        assertTrue(loaded.writable)
        assertEquals(nbt, loaded.save(CompoundTag()))
        data = loaded
        station = data.station(uuid, site, 89)
        if (station.phase == Phase.IDLE) assertTrue(data.active.isEmpty())
        else assertSame(station, data.active[site])
    }

    @Test
    fun oneUpfrontDebitPaidTicksAndNoAutomaticCatchUp() {
        val price = quote
        assertEquals(Notice.STALE, station.start(now, intent, null) { error("no quotation") })
        val changed = StarfallOrder(Action.FIRE, 0, Program.SHIELD, 0, listOf(Target(0, 0)))
        assertEquals(Notice.STALE, station.start(now, changed, price) { error("a different order") })
        assertEquals(Notice.PLASMA, station.start(now, intent, price) { Notice.PLASMA })
        assertEquals(Phase.IDLE, station.phase)
        assertEquals(0, station.charged)
        start()
        assertEquals(Notice.BUSY, station.start(now, intent, price) { error("paid twice") })
        repeat(7) { tick() }
        assertEquals(8, station.charged)
        repeat(5) { tick(supply = Notice.POWER) }
        assertEquals(Notice.POWER, station.blocked)
        assertEquals(8, station.charged)
        assertEquals(Notice.PAUSED, station.control(Action.PAUSE, 0))
        repeat(10) { tick() }
        restart()
        assertEquals(Phase.PAUSED, station.phase)
        assertEquals(8, payments)
        assertEquals(Notice.RESUMED, station.control(Action.RESUME, 0))
        tick(supply = Notice.COMPUTE)
        assertEquals(Notice.COMPUTE, station.blocked)
        tick(Notice.SPEAR)
        assertEquals(Notice.SPEAR, station.blocked)
        now += 10000
        assertFalse(station.world(now))
        assertEquals(Notice.CONSOLE, station.blocked)
        assertEquals(8, station.charged)
        tick()
        assertEquals(9, station.charged)
        repeat(351) { tick() }
        assertEquals(360, payments)
        assertEquals(Phase.PULSE, station.phase)
        assertEquals(0, station.pulse)
        repeat(29) { tick() }
        assertEquals(Notice.CANCELLED, station.control(Action.CANCEL, 0))
        data.changed(station)
        assertEquals(0, c.reserved())
        assertEquals(0, c.points)
        assertEquals(360, payments)
        assertNull(station.receipt)
        assertEquals(Phase.IDLE, station.phase)
        assertEquals(0, c.nodes[0].broken())
    }

    @Test
    fun interruptionBeforeTheGateRestartsOnlyThePulseAndRevalidatesThePath() {
        start()
        repeat(359) { tick() }
        repeat(29) { tick() }
        tick(Notice.SPEAR)
        assertEquals(Phase.CHARGING, station.phase)
        assertEquals(360, station.charged)
        assertEquals(0, station.pulse)
        repeat(5) { tick(Notice.SPEAR) }
        restart()
        var deepChecks = 0
        repeat(20) {
            station.local(++now, { deep -> if (deep) deepChecks++; Notice.NONE }, { error("already paid") })
        }
        assertEquals(1, deepChecks)
        assertEquals(19, station.pulse)
        assertTrue(station.world(++now))
        assertEquals(Phase.CHARGING, station.phase)
        repeat(31) {
            station.local(++now, { deep -> if (deep) deepChecks++; Notice.NONE }, { error("no recharge") })
        }
        assertEquals(3, deepChecks)
        assertEquals(Phase.TRANSIT, station.phase)
        assertEquals(30, station.pulse)
        assertEquals(Notice.BUSY, station.control(Action.CANCEL, 0))
        assertEquals(360, payments)
    }

    @Test
    fun reloadAtEachBoundaryCompletesWithoutTheConsoleAndClaimIsOnceOnly() {
        start()
        repeat(359) { tick() }
        repeat(29) { tick() }
        restart()
        tick()
        assertEquals(Phase.TRANSIT, station.phase)
        restart()
        repeat(59) { assertTrue(station.world(++now)) }
        assertEquals(89, station.pulse)
        assertEquals(0, c.points)
        assertEquals(0, c.loot[0])
        assertEquals(0, c.nodes[0].broken())
        restart()
        assertTrue(station.world(++now))
        assertFalse(station.world(now))
        assertEquals(90, station.pulse)
        assertEquals(1, c.points)
        assertEquals(1, c.loot[0])
        assertEquals(1, c.nodes[0].broken())
        assertEquals(0, c.reserved())
        restart()
        assertEquals(Notice.INVENTORY, c.claim(0) { _, _ -> false })
        assertEquals(1, c.loot[0])
        var delivered = 0
        assertEquals(Notice.CLAIMED, c.claim(0) { reward, count ->
            assertEquals(Reward.DEBRIS, reward)
            delivered += count
            true
        })
        assertEquals(1, delivered)
        assertEquals(0, c.loot[0])
        restart()
        assertEquals(Notice.UNAVAILABLE, c.claim(0) { _, _ -> error("duplicate claim") })
        assertEquals(Notice.INVALID, c.claim(-1) { _, _ -> error("bad id") })
        repeat(10) { assertTrue(station.world(++now)) }
        assertEquals(Phase.COOLING, station.phase)
        assertEquals(360, station.cooldown)
        restart()
        repeat(359) { tick() }
        assertEquals(1, station.cooldown)
        restart()
        tick()
        assertEquals(Phase.IDLE, station.phase)
        restart()
        assertEquals(1, c.points)
        assertEquals(0, c.loot[0])
        assertEquals(Notice.UNAVAILABLE, c.quote(intent).reason)
        assertNotNull(station.receipt)
        assertTrue(data.active.isEmpty())
    }

    @Test
    fun aCompetingConsoleCannotUseTheSameRingsOrMutateResearchDuringFlight() {
        val other = data.station(uuid, site.copy(position = 4000), 89)
        assertSame(c, other.campaign)
        val stale = quote
        start()
        assertEquals(Notice.LOCKED, c.quote(intent).reason)
        assertEquals(Notice.STALE, other.start(now, intent, stale) { error("double spend") })
        assertEquals(Notice.LOCKED, c.quote(StarfallOrder(Action.FIRE, 0, Program.FALL, 0, listOf(Target(0, -1)))).reason)
        assertEquals(Notice.BUSY, c.survey { error("cannot change the visibility of the chart") })
        assertEquals(Notice.BUSY, c.learn(Tech.TARGETING.ordinal) { error("cannot race a charge") })
        val independent = StarfallOrder(Action.FIRE, 0, Program.SHIELD, 0, listOf(Target(2, 0)))
        assertEquals(Notice.STARTED, other.start(now, independent, c.quote(independent).plan) { Notice.NONE })
        data.changed(other)
        assertEquals(5, c.reserved())
        assertEquals(2, data.active.size)
        restart()
        assertEquals(5, c.reserved())
        assertEquals(2, data.active.size)
        assertTrue(c.chart()[0].locked())
        assertFalse(c.chart()[1].locked())
        assertTrue(c.chart()[2].locked())
        val remote = data.station(UUID(123, 111), site.copy(position = 5000), 89)
        assertEquals(0, remote.campaign.reserved())
        assertNotNull(remote.campaign.quote(intent).plan)
    }

    @Test
    fun anInterruptedOrEditedSaveStaysIntactAndCannotPayOut() {
        start()
        repeat(100) { tick() }
        val original = data.save(CompoundTag())
        fun malformed(mutate: (CompoundTag, CompoundTag, CompoundTag) -> Unit) {
            val bad = original.copy()
            val op = bad.getList("operators", Tag.TAG_COMPOUND.toInt()).getCompound(0)
            val entry = op.getList("sites", Tag.TAG_COMPOUND.toInt()).getCompound(0)
            mutate(bad, op, entry)
            val loaded = StarfallData.load(bad)
            assertFalse(loaded.writable)
            assertEquals(bad, loaded.save(CompoundTag()))
            assertTrue(loaded.active.isEmpty())
            assertThrows(IllegalStateException::class.java) { loaded.station(uuid, site, 3) }
        }
        malformed { t, _, _ -> t.putInt("version", 20) }
        malformed { _, t, _ -> t.remove("chart") }
        malformed { _, t, _ -> t.putIntArray("loot", intArrayOf(-1, 0, 0, 0, 0)) }
        malformed { _, t, _ -> t.putIntArray("tech", intArrayOf(6, 0, 0, 0, 0, 0)) }
        malformed { _, _, e -> e.putInt("charged", 361) }
        malformed { _, _, e -> e.putString("phase", "TRANSIT") }
        malformed { _, _, e -> e.getCompound("plan").putInt("matter", 63) }
        malformed { _, _, e -> e.getCompound("plan").getList("hits", Tag.TAG_COMPOUND.toInt()).getCompound(0)
            .putInt("amount", 9) }
        malformed { _, op, e -> op.getList("sites", Tag.TAG_COMPOUND.toInt()).add(e.copy()) }
        restart()
        assertEquals(101, station.charged)
    }
}
