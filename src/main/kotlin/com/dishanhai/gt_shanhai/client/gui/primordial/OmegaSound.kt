package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.gui.scaled.UiSoundThrottle
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import java.util.Locale

internal enum class OmegaSound(private val gain: Float) {
    HOVER(.17f), NAVIGATE(.32f), ENABLE(.38f), DISABLE(.38f), START(.42f), STOP(.36f), COMPLETE(.36f), WARNING(.40f);

    private val sound = SoundEvent.createVariableRangeEvent(ResourceLocation("gt_shanhai", "omega.${name.lowercase(Locale.ROOT)}"))

    fun play() {
        val volume = ShanhaiUiClientConfig.engineeringVolume()
        val channel = if (this == HOVER) "hover" else "action"
        if (volume > 0 && throttle.allow(channel, if (this == HOVER) 200 else 140, ShBetterUiApi.motion().nowMs())) {
            Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, 1f, gain * volume))
        }
    }

    companion object {
        private val throttle = UiSoundThrottle()

        fun observe(before: OmegaMonitor.Reading, after: OmegaMonitor.Reading) {
            if (before.state == "syncing" || !OmegaFrame.owns(Minecraft.getInstance().screen)) return
            val running = after.running > 0
            val wasRunning = before.running > 0
            val cue = when {
                before.state != after.state && after.state in faultStates -> WARNING
                before.protocols != after.protocols -> if ((after.protocols - before.protocols).isEmpty()) DISABLE else ENABLE
                running != wasRunning -> if (running) START else STOP
                after.data.getLong("done") > before.data.getLong("done") -> COMPLETE
                else -> null
            }
            cue?.play()
        }

        private val faultStates = setOf("fault", "blocked", "low_power", "low_resources")
    }
}
