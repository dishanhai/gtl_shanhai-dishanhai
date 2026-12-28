package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.time.Clock

/** Runs on the logical server, including the local integrated server. Never use world time. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
object NewYearServer {
    private val schedule = NewYearSchedule(Clock.systemDefaultZone().zone)
    private var last = NewYearWindow.CLOSED

    private fun current(now: Long): NewYearWindow {
        val window = schedule.at(now)
        if (window == NewYearWindow.CLOSED || !CultureEvents.enabled("employee_care") ||
            !ReplaySaveGuard.allowsMutation()) return NewYearWindow.CLOSED
        return window
    }

    @JvmStatic @SubscribeEvent
    fun login(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        val now = Clock.systemDefaultZone().millis()
        val window = current(now)
        if (window != NewYearWindow.CLOSED && player !is FakePlayer)
            CultureNetwork.season(player, window, schedule.remaining(now))
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ServerTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val now = Clock.systemDefaultZone().millis()
        val window = current(now)
        if (window == last) return
        last = window
        val remaining = if (window == NewYearWindow.CLOSED) 0L else schedule.remaining(now)
        for (player in event.server.playerList.players) {
            if (player !is FakePlayer) CultureNetwork.season(player, window, remaining)
        }
    }

    @JvmStatic @SubscribeEvent
    fun stopped(event: ServerStoppedEvent) {
        last = NewYearWindow.CLOSED
    }
}
