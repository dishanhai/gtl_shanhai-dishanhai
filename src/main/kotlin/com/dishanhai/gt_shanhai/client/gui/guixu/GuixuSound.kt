package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentField
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Link
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Supply
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuOperationState
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.gt_shanhai.client.gui.scaled.UiSoundThrottle
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.event.level.LevelEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.fml.common.Mod
import java.util.Locale
import java.util.WeakHashMap

internal enum class GuixuSound(private val gain: Float, private val pitch: Float = 1f) {
    BOOT(.45f), SELECT(.24f), LINKED(.38f), RELEASE(.33f), WARNING(.42f), COLLAPSE(.43f),
    FIELD_OPEN(.36f), FIELD_CLOSE(.3f), TIER(.3f), HUM(.16f), FIELD_HUM(.18f),
    LOCK(.28f), ADDRESS(.26f), CONFLICT(.39f), INTERRUPTED(.32f), SUPPLY(.36f), RECOVERED(.31f),
    INSTALLED(.28f, 1.12f), REMOVED(.25f, .91f), COMPLETED(.31f, 1.09f), START(.36f, .92f), ARCHIVE(.31f, .94f);

    internal val event = SoundEvent.createVariableRangeEvent(ResourceLocation("gt_shanhai", "guixu.${name.lowercase(Locale.ROOT)}"))

    fun play() {
        val volume = ShanhaiUiClientConfig.guixuVolume()
        if (volume > 0 && throttle.allow(name, if (this == SELECT) 120 else 240, ShBetterUiApi.motion().nowMs())) {
            Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(event, pitch, gain * volume))
        }
    }

    private fun positional(game: Minecraft, pos: BlockPos) {
        val volume = ShanhaiUiClientConfig.guixuVolume()
        if (volume > 0) game.soundManager.play(SimpleSoundInstance(event, SoundSource.BLOCKS, gain * volume,
            pitch, SoundInstance.createUnseededRandom(), pos.x + .5, pos.y + .5, pos.z + .5))
    }

    private class Source {
        var last = GuixuArStatus.UNKNOWN
        var diagnostic = -1
        var tick = Long.MIN_VALUE
        var cueTick = Long.MIN_VALUE
        var completed = -1L
        var mounts = -1L
        var operation: Loop? = null
        var field: Loop? = null
    }

    private class Loop(private val level: ClientLevel, private val pos: BlockPos, private val field: Boolean,
                       private val cue: GuixuSound) :
        AbstractTickableSoundInstance(cue.event, SoundSource.BLOCKS, SoundInstance.createUnseededRandom()) {
        private var updated = level.gameTime
        var age = 0
            private set

        init {
            x = pos.x + .5
            y = pos.y + .5
            z = pos.z + .5
            volume = .001f
            looping = true
        }

        fun touch() { updated = level.gameTime }

        override fun canStartSilent() = true

        override fun tick() {
            age++
            val game = Minecraft.getInstance()
            if (game.level !== level || !level.hasChunkAt(pos)) {
                stop()
                return
            }
            val target = if (level.gameTime - updated < 12) cue.gain * ShanhaiUiClientConfig.guixuVolume() else 0f
            volume += (target - volume) * .2f
            if (target == 0f && volume < .002f) stop()
            if (field) pitch = .85f
        }
    }

    companion object {
        private val throttle = UiSoundThrottle()
        private val sources = WeakHashMap<GuixuVisionCoreMachine, Source>()
        private var currentLevel: ClientLevel? = null

        fun clear() {
            val soundManager = Minecraft.getInstance().soundManager
            for (source in sources.values) {
                source.operation?.let(soundManager::stop)
                source.field?.let(soundManager::stop)
            }
            sources.clear()
            currentLevel = null
        }

        fun unload(level: Any) { if (level === currentLevel) clear() }

        fun stage(before: GuixuArStatus, after: GuixuArStatus, previous: Int, diagnostic: Int): GuixuSound? = when {
            before.lockSeconds() <= 0 && after.lockSeconds() > 0 -> COLLAPSE
            before.containment() != after.containment() && after.containment() == GuixuContainmentField.Status.UNSTABLE.ordinal -> WARNING
            previous >= 0 && diagnostic >= 0 && previous and 7 != diagnostic and 7 -> when (diagnostic and 7) {
                Link.CONFLICT.ordinal -> CONFLICT
                Link.PENDING.ordinal -> ADDRESS
                Link.READY.ordinal -> LINKED
                Link.UNBOUND.ordinal -> RELEASE
                else -> INTERRUPTED
            }
            previous >= 0 && diagnostic >= 0 && previous shr 3 != diagnostic shr 3 && diagnostic shr 3 == Supply.SHORT.ordinal -> SUPPLY
            previous >= 0 && diagnostic >= 0 && previous shr 3 == Supply.SHORT.ordinal && diagnostic shr 3 == Supply.OK.ordinal -> RECOVERED
            before.lockSeconds() > 0 && after.lockSeconds() == 0 -> RECOVERED
            before.engineLink() != 2 && after.engineLink() == 2 -> LINKED
            before.engineLink() != 0 && after.engineLink() == 0 -> RELEASE
            !fieldOpen(before) && fieldOpen(after) -> FIELD_OPEN
            fieldOpen(before) && !fieldOpen(after) -> FIELD_CLOSE
            fieldOpen(before) && fieldOpen(after) && before.bonus().parallelMultiplier() != after.bonus().parallelMultiplier() -> TIER
            else -> null
        }

        private fun fieldOpen(status: GuixuArStatus) = status.containment() >= 0 &&
            status.containment() != GuixuContainmentField.Status.CLOSED.ordinal && status.lockSeconds() == 0

        fun track(host: GuixuVisionCoreMachine) {
            val level = host.level as? ClientLevel ?: return
            if (level !== currentLevel) {
                clear()
                currentLevel = level
            }
            sources.getOrPut(host, ::Source)
        }

        fun tick() {
            val game = Minecraft.getInstance()
            val level = game.level ?: return
            if (level !== currentLevel || level.gameTime % 2 != 0L) return
            val iterator = sources.iterator()
            while (iterator.hasNext()) {
                val (host, source) = iterator.next()
                if (host.isInValid || host.level !== level || !level.hasChunkAt(host.pos)) {
                    iterator.remove()
                    continue
                }
                observe(game, level, host, source)
            }
        }

        private fun observe(game: Minecraft, level: ClientLevel, host: GuixuVisionCoreMachine, source: Source) {
            val player = game.player ?: return
            val pos = host.pos
            if (player.distanceToSqr(pos.x + .5, pos.y + .5, pos.z + .5) > 1024.0 ||
                ShanhaiUiClientConfig.guixuVolume() <= 0) return
            val tick = level.gameTime
            val status = GuixuArStatus.fromWire(host.hostArStatus())
            if (!status.known() || !host.isHostFormedSync) return
            val diagnostic = host.engineeringAudioState
            val work = host.readMonitorWork()
            if (source.last.known() && tick - source.tick in 0..30) {
                val cue = stage(source.last, status, source.diagnostic, diagnostic) ?: when {
                    source.completed >= 0 && work.completed() > source.completed -> COMPLETED
                    source.mounts >= 0 && work.mounts() > source.mounts -> INSTALLED
                    work.mounts() >= 0 && work.mounts() < source.mounts -> REMOVED
                    !running(source.last) && running(status) -> START
                    else -> null
                }
                val urgent = cue == COLLAPSE || cue == WARNING
                if (cue != null && (urgent || source.cueTick == Long.MIN_VALUE || tick - source.cueTick >= 12)) {
                    cue.positional(game, pos)
                    source.cueTick = tick
                }
            }
            source.last = status
            source.diagnostic = diagnostic
            source.tick = tick
            source.completed = work.completed()
            source.mounts = work.mounts()
            source.operation = layer(game, level, pos, source.operation, running(status), HUM)
            source.field = layer(game, level, pos, source.field, fieldOpen(status), FIELD_HUM)
        }

        private fun running(status: GuixuArStatus): Boolean = status.enabled() && status.lockSeconds() == 0 &&
            (status.activeModules() > 0 || status.operation() == GuixuOperationState.PROCESSING.ordinal ||
                status.operation() == GuixuOperationState.GENERATING.ordinal)

        private fun layer(game: Minecraft, level: ClientLevel, pos: BlockPos, current: Loop?,
                          active: Boolean, cue: GuixuSound): Loop? {
            if (!active) return current
            val result = if (current == null || current.isStopped || current.age > 12 && !game.soundManager.isActive(current)) {
                Loop(level, pos, cue == FIELD_HUM, cue).also(game.soundManager::play)
            } else current
            result.touch()
            return result
        }
    }
}

@Mod.EventBusSubscriber(modid = "gt_shanhai", value = [Dist.CLIENT])
object GuixuWorldAudio {
    @JvmStatic fun track(host: GuixuVisionCoreMachine) = GuixuSound.track(host)
    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) { if (event.phase == TickEvent.Phase.END) GuixuSound.tick() }
    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) { GuixuSound.clear() }

    @JvmStatic @SubscribeEvent
    fun unload(event: LevelEvent.Unload) { GuixuSound.unload(event.level) }
}

