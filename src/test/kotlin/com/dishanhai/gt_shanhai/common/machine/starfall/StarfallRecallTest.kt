package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

internal class StarfallRecallTest {
    private val id = UUID(949, 222)
    private val data = StarfallData()
    private val site = StarfallSite(requireNotNull(ResourceLocation.tryParse("minecraft:overworld")), 1)
    private val remote = data.station(id, site, 1)
    private val local = data.station(id, site.copy(position = 2), 1)
    private val c = remote.campaign
    private val order = StarfallOrder(Action.FIRE, 0, Program.CRACK, 0, listOf(Target(0, 0), Target(1, 0)))

    private fun start() {
        assertEquals(Notice.STARTED, remote.start(1, order, c.quote(order).plan) { Notice.NONE })
        data.changed(remote)
    }

    @Test fun onlyTheOriginalOwnerMayCancelTheWholeUncommittedOrder() {
        start()
        assertTrue(c.remoteOrders(remote).isEmpty())
        assertSame(remote, c.remoteOrders(local)[3])
        val earlier = c.revision
        assertEquals(Notice.PAUSED, remote.control(Action.PAUSE, 0))
        assertNull(data.recall(local, 3, earlier))
        for (mask in intArrayOf(-1, 0, 1, 2, 7, 512)) assertNull(data.recall(local, mask, c.revision))
        val alien = data.station(UUID(123, 456), site.copy(position = 3), 1)
        assertNull(data.recall(alien, 3, c.revision))
        assertNull(data.recall(remote, 3, c.revision))
        assertEquals(Phase.PAUSED, remote.phase)
        val fromSave = StarfallData.load(data.save(CompoundTag()))
        val replacement = fromSave.station(id, local.site, 1)
        val cancelled = fromSave.recall(replacement, 3, c.revision)
        assertEquals(site, cancelled?.site)
        assertEquals(Phase.IDLE, cancelled?.phase)
        assertTrue(fromSave.active.isEmpty())
        assertEquals(0, replacement.campaign.reserved())
        assertEquals(0, replacement.campaign.points)
        assertTrue(replacement.campaign.loot.all { it == 0 })
        assertNull(fromSave.recall(replacement, 3, c.revision))
    }

    @Test fun remoteRecallClosesAtTheGateAndDoesNotSkipCooldown() {
        start()
        var now = 1L
        repeat(479 + 29) { remote.local(++now, { Notice.NONE }, { Notice.NONE }) }
        assertEquals(29, remote.pulse)
        assertSame(remote, c.remoteOrders(local)[3])
        val old = c.revision
        remote.local(++now, { Notice.NONE }, { error("no more power") })
        assertEquals(Phase.TRANSIT, remote.phase)
        assertTrue(c.remoteOrders(local).isEmpty())
        assertNull(data.recall(local, 3, old))
        assertNull(data.recall(local, 3, c.revision))
        repeat(70) { remote.world(++now) }
        assertEquals(Phase.COOLING, remote.phase)
        assertNull(data.recall(local, 3, c.revision))
        assertEquals(720, remote.cooldown)
        assertEquals(1, c.loot[Reward.DEBRIS.ordinal])
        assertEquals(3, c.nodes[1].rings())
    }
}
