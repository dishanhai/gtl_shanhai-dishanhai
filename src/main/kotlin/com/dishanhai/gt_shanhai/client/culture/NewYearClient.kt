package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Scope
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.stableId
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient
import com.dishanhai.gt_shanhai.client.personnel.PersonnelClient
import com.dishanhai.gt_shanhai.common.culture.NewYearWindow
import com.dishanhai.gt_shanhai.common.culture.NewYearWindow.*
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent

object NewYearClient {
    private val show = NewYearPlayback()
    private val nightId = stableId("gt_shanhai:culture/local/new_year_2027/eve")
    private val dayId = stableId("gt_shanhai:culture/local/new_year_2027/day")
    private val sound = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "culture.new_year"))
    private var narrated: Boolean? = null
    private var lastFrame = 0L

    @JvmStatic
    fun receive(connection: Connection, window: NewYearWindow, remaining: Long) {
        if (Minecraft.getInstance().connection?.connection !== connection) return
        if (window == CLOSED || !CultureDisplayConfig.get().care()) return reset()
        show.receive(window, remaining, Util.getMillis())
        if (show.playing == CLOSED) clearFrame()
    }

    private fun seen(id: Long) = CultureClient.discoveryStore.count(Scope.LOCAL, id) > 0

    internal fun tick(client: Minecraft, free: Boolean): Boolean {
        if (show.window == CLOSED) return false
        if (!CultureDisplayConfig.get().care()) {
            reset()
            return false
        }
        val ready = show.playing == CLOSED && free && client.screen == null && client.overlay == null &&
            !client.options.hideGui && client.player?.isAlive == true && ShanhaiLoadingClient.entryPresentationReady() &&
            client.connection?.connection?.let(PersonnelClient::entryScreenPending) == false
        show.advance(Util.getMillis(), ready, seen(nightId), seen(dayId))
        return show.playing != CLOSED
    }

    internal fun render(g: GuiGraphics) {
        if (show.playing == CLOSED) return
        val now = Util.getMillis()
        val options = CultureDisplayConfig.get()
        show.advance(now, false, false, false)
        if (show.playing == CLOSED || !options.care()) return
        val elapsed = show.elapsed(now)
        val day = show.day(now)
        val reduced = CultureArt.reduced()
        NewYearArt.draw(g, elapsed, show.turn(now), day, show.playing == LEAD_IN, reduced)
        if (narrated != day) {
            val id = if (day) dayId else nightId
            if (!seen(id)) CultureClient.discoveryStore.record(Scope.LOCAL, id, 1)
            val key = if (day) "gt_shanhai.new_year.day" else "gt_shanhai.new_year.eve"
            Minecraft.getInstance().narrator.sayNow(Component.translatable("$key.title")
                .append("　").append(Component.translatable("$key.message")))
            narrated = day
        }
        if (!reduced && options.sounds() && options.volume() > 0 && elapsed - lastFrame < 500 &&
            NewYearArt.popBetween(lastFrame, elapsed)) {
            Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, 1f, options.volume()))
        }
        lastFrame = elapsed
    }

    internal fun dismiss() {
        if (show.playing != CLOSED) reset()
    }

    internal fun reset() {
        show.reset()
        clearFrame()
    }

    private fun clearFrame() {
        narrated = null
        lastFrame = 0L
    }
}
