package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent

/** Short local key sounds use the engineering mixer. Only an acknowledged change uses research audio. */
internal object MillenniumTechSounds {
    val keys = setOf("enter", "move", "select", "branch", "review", "submit", "cancel", "back", "locked")
    private var lastMove = -100L

    fun play(cue: String) {
        if (cue !in keys) return
        val gain = ShanhaiUiClientConfig.engineeringVolume()
        if (gain <= 0f) return
        if (cue == "move") {
            val now = Util.getMillis()
            if (now - lastMove < 85L) return
            lastMove = now
        }
        emit(cue, gain * if (cue == "move") .27f else .45f)
    }

    fun receiptCue(action: String, target: String): String? = when {
        (action == "research" || action == "resume") && MillenniumTech.node(target) != null -> target
        action == "tune" && MillenniumTech.validProfile(target) -> "tune_$target"
        action == "bind" && target.isEmpty() -> "bind"
        else -> null
    }

    fun receipt(action: String, target: String) {
        val cue = receiptCue(action, target) ?: return
        val gain = ShanhaiUiClientConfig.researchVolume()
        if (gain > 0f) emit(cue, gain * .62f)
    }

    private fun emit(cue: String, volume: Float) {
        val event = SoundEvent.createVariableRangeEvent(ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium.tech.$cue"))
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(event, 1f, volume))
    }
}
