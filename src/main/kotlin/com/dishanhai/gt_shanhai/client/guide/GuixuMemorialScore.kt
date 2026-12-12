// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.mojang.blaze3d.audio.OggAudioStream
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.AudioStream
import net.minecraft.client.sounds.SoundBufferLibrary
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.Resource
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.client.event.sound.PlaySoundEvent
import net.minecraftforge.client.event.sound.SoundEngineLoadEvent
import net.minecraftforge.client.event.sound.SoundEvent.SoundSourceEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture

/** One non-looping cue for an entire visit, including the directory and spatial drawer. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
object GuixuMemorialScore {
    internal enum class Status { LOADING, PLAYING, FINISHED, MUTED, UNAVAILABLE, STOPPED }

    internal const val DURATION_SECONDS = 28.4
    private const val FADE_MS = 500L
    private const val LOAD_TIMEOUT_MS = 5_000L
    private const val FINISH_TOLERANCE_MS = 250L
    private val cue = SoundEvent.createVariableRangeEvent(ResourceLocation(GTDishanhaiMod.MOD_ID, "universe_score.guixu_memorial"))
    private val asset = ResourceLocation(GTDishanhaiMod.MOD_ID, "sounds/universe_score/guixu_memorial.ogg")
    @Volatile private var owner: Screen? = null
    private var world: ClientLevel? = null
    @Volatile private var track: Track? = null
    private var requested: Resource? = null
    private var outcome = Status.STOPPED
    @JvmStatic @Volatile var engineRevision = 0
        private set
    private var visitEngineRevision = 0

    @JvmStatic
    fun blocksBackground() = owner != null || track != null

    internal fun status(): Status {
        if (muted(Minecraft.getInstance())) return Status.MUTED
        return when {
            track?.readyAt != null -> Status.PLAYING
            track != null || requested != null -> Status.LOADING
            else -> outcome
        }
    }

    internal fun open(screen: Screen) {
        if (owner === screen) return
        val game = Minecraft.getInstance()
        owner = screen
        stop(game)
        world = game.level
        visitEngineRevision = engineRevision
        // Reserve the visit before either background manager can start or resume a track.
        UniverseAmbience.silence(game)
        EngineeringScore.silence(game)
        game.musicManager.stopPlaying()
        game.soundManager.stop(null, SoundSource.MUSIC)
        val muted = muted(game)
        requested = if (!muted && game.soundManager.getSoundEvent(cue.location) != null) {
            game.resourceManager.getResource(asset).orElse(null)
        } else null
        outcome = if (muted || requested != null) Status.STOPPED else Status.UNAVAILABLE
    }

    internal fun close(screen: Screen) {
        if (owner !== screen) return
        owner = null
        requested = null
        outcome = Status.STOPPED
        val game = Minecraft.getInstance()
        val current = track
        if (current == null) {
            world = null
            return
        }
        if (muted(game) || current.readyAt == null || current.getVolume() <= 0f || !game.soundManager.isActive(current)) stop(game)
        else current.fadeAt = Util.getMillis()
    }

    internal fun mute() {
        requested = null
        outcome = Status.STOPPED
        stop(Minecraft.getInstance())
    }

    @JvmStatic
    @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) {
        owner = null
        mute()
    }

    @JvmStatic
    @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END || !blocksBackground()) return
        val game = Minecraft.getInstance()
        if (world !== game.level || game.player == null) {
            owner = null
            mute()
            return
        }
        if (visitEngineRevision != engineRevision) {
            visitEngineRevision = engineRevision
            if (requested != null || track != null) mute()
            return
        }
        if (muted(game)) {
            if (requested != null || track != null) mute()
            return
        }
        val now = Util.getMillis()
        track?.let { current ->
            val readyAt = current.readyAt
            when {
                current.fadeAt != 0L && now - current.fadeAt >= FADE_MS -> stop(game)
                current.failed || (readyAt == null && now - current.started >= LOAD_TIMEOUT_MS) -> {
                    outcome = Status.UNAVAILABLE
                    stop(game)
                }
                readyAt != null && !game.soundManager.isActive(current) -> {
                    val elapsed = now - readyAt
                    outcome = if (elapsed + FINISH_TOLERANCE_MS >= DURATION_SECONDS * 1_000) Status.FINISHED else Status.STOPPED
                    stop(game)
                }
            }
        }
        val resource = requested ?: return
        requested = null
        val next = Track(now, resource)
        track = next
        game.soundManager.play(next)
    }

    @JvmStatic
    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun suppressOtherMusic(event: PlaySoundEvent) {
        val sound = event.sound ?: return
        if (sound !is Track && blocksBackground() && backgroundSound(sound)) event.sound = null
    }

    @JvmStatic
    @SubscribeEvent
    fun checkAttachedSource(event: SoundSourceEvent) {
        val sound = event.sound
        val memorial = sound as? Track
        if (memorial != null) {
            if (track === memorial && event.channel.playing() && memorial.acceptSource()) return
        } else if (!blocksBackground() || !backgroundSound(sound)) return
        event.channel.setVolume(0f)
        event.channel.stop()
    }

    private fun backgroundSound(sound: SoundInstance): Boolean {
        val id = sound.location
        return sound.source == SoundSource.MUSIC || id.namespace == GTDishanhaiMod.MOD_ID &&
            (id.path.startsWith("universe_score.") || id.path.startsWith("universe_ambience."))
    }

    private fun muted(game: Minecraft) = ShanhaiUiClientConfig.guixuMemorialMuted() ||
        game.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0f ||
        game.options.getSoundSourceVolume(SoundSource.MASTER) <= 0f

    private fun stop(game: Minecraft) {
        track?.let {
            it.cancel()
            game.soundManager.stop(it)
        }
        track = null
        if (owner == null) world = null
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
    object EngineEvents {
        @JvmStatic
        @SubscribeEvent
        fun reloaded(event: SoundEngineLoadEvent) {
            engineRevision++
        }
    }

    private class Track(val started: Long, private val resource: Resource) :
        AbstractTickableSoundInstance(cue, SoundSource.MUSIC, SoundInstance.createUnseededRandom()) {
        var fadeAt = 0L
        @Volatile var readyAt: Long? = null
            private set
        @Volatile var failed = false
            private set
        @Volatile private var cancelled = false
        private var pendingStream: PendingStream? = null
        private var fadeFrom = 0f

        init {
            relative = true
            attenuation = SoundInstance.Attenuation.NONE
            looping = false
            volume = 0f
        }

        override fun canStartSilent() = true
        override fun canPlaySound() = !cancelled

        override fun getStream(soundBuffers: SoundBufferLibrary, sound: Sound, looping: Boolean): CompletableFuture<AudioStream> =
            CompletableFuture.supplyAsync<AudioStream>({
                if (cancelled) throw CancellationException()
                val input = resource.open()
                val pending = try {
                    PendingStream(OggAudioStream(input))
                } catch (failure: Exception) {
                    runCatching(input::close)
                    throw failure
                }
                synchronized(this) {
                    if (!cancelled) {
                        pendingStream = pending
                        return@supplyAsync pending
                    }
                }
                pending.close()
                throw CancellationException()
            }, Util.backgroundExecutor()).whenComplete { _, error ->
                if (error != null && !cancelled) failed = true
            }

        @Synchronized
        fun acceptSource(): Boolean {
            if (cancelled) return false
            pendingStream = null
            readyAt = Util.getMillis()
            return true
        }

        fun cancel() {
            val pending = synchronized(this) {
                cancelled = true
                pendingStream.also { pendingStream = null }
            }
            // A released channel may skip the queued attach callback entirely.
            pending?.let { Util.backgroundExecutor().execute { runCatching(it::close) } }
        }

        override fun tick() {
            if (cancelled) {
                stop()
                return
            }
            if (fadeAt == 0L) {
                if (readyAt != null) {
                    val target = .16f * ShanhaiUiClientConfig.guixuMemorialMusic().toFloat()
                    volume += (target - volume).coerceIn(-.04f, .04f)
                }
                fadeFrom = volume
            } else {
                val remaining = 1f - (Util.getMillis() - fadeAt) / FADE_MS.toFloat()
                volume = fadeFrom * remaining.coerceIn(0f, 1f)
                if (remaining <= 0) stop()
            }
        }
    }

    internal class PendingStream(private val stream: AudioStream) : AudioStream {
        private val format = stream.format
        private var closed = false

        override fun getFormat() = format

        // Minecraft's Channel skips null reads when a cancelled stream is attached late.
        @Suppress("WRONG_NULLABILITY_FOR_JAVA_OVERRIDE")
        @Synchronized
        override fun read(size: Int): ByteBuffer? = if (closed) null else stream.read(size)

        @Synchronized
        override fun close() {
            if (closed) return
            closed = true
            stream.close()
        }
    }
}
