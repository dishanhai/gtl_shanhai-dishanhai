// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Cue
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.AbstractSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource

internal class SkeletonOpeningAudio {
    private val sounds = Minecraft.getInstance().soundManager
    private val playing = mutableMapOf<Cue, SoundInstance>()

    fun play(cue: Cue) {
        if (cue == Cue.SIGNAL) stop()
        val config = CultureDisplayConfig.get()
        val loudness = config.skeletonVolume()
        if (!config.sounds() || loudness <= 0) return
        val score = cue == Cue.MUSIC
        val language = when (Minecraft.getInstance().languageManager.selected) {
            "zh_cn" -> "zh_cn"
            "zh_tw", "zh_hk" -> "zh_tw"
            else -> "en_us"
        }
        val clip = when (cue) {
            Cue.HIT -> 1
            Cue.LOOT -> 2
            Cue.RISE -> 3
            Cue.MUSIC -> 4
            Cue.VOICE_1 -> 5
            Cue.VOICE_2 -> 6
            Cue.VOICE_3 -> 7
            Cue.VOICE_4 -> 8
            Cue.WIN -> 9
            Cue.COIN -> 10
            Cue.PROMOTION -> 11
            Cue.SIGNAL -> 12
        }
        val voice = clip in 5..8
        val suffix = if (voice) "_$language" else ""
        val resource = StarHarvesterOpening.id("culture.scene_01.${clip.toString().padStart(2, '0')}$suffix")
        val event = SoundEvent.createVariableRangeEvent(resource)
        val sound = object : AbstractSoundInstance(event, if (score) SoundSource.MUSIC else SoundSource.MASTER,
            SoundInstance.createUnseededRandom()) {
            init {
                relative = true
                attenuation = SoundInstance.Attenuation.NONE
                looping = score
                volume = loudness * if (score) .58f else 1f
            }
            override fun resolve(manager: SoundManager): WeighedSoundEvents? {
                val resolved = super.resolve(manager) ?: return null
                if (!voice) return resolved
                return object : WeighedSoundEvents(resource, null) {
                    override fun getSubtitle(): Component = StarHarvesterOpening.text("voice_${clip - 4}")
                    override fun getWeight(): Int = resolved.weight
                    override fun getSound(random: net.minecraft.util.RandomSource) = resolved.getSound(random)
                }
            }
        }
        playing.put(cue, sound)?.let(sounds::stop)
        sounds.play(sound)
    }

    fun stop() {
        playing.values.forEach(sounds::stop)
        playing.clear()
    }
}
