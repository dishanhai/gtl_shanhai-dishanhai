package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.SoundEvent.SoundSourceEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.commons.io.IOUtils;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/** A local, non-positional score. An allocated OpenAL handle is not yet a playing stream. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public abstract class ScoreVoice extends AbstractTickableSoundInstance {
    static final int FADE_TICKS = 24;
    private static final int LOAD_TICKS = 60;
    private static final float[] CURVE = new float[FADE_TICKS + 1];

    static {
        // Mirrored equal-power envelopes with a gentle attack and release.
        for (int i = 0; i <= FADE_TICKS; i++) {
            double x = (double) i / FADE_TICKS;
            CURVE[i] = (float) Math.sin(Math.PI * .5 * x * x * (3 - 2 * x));
        }
    }

    private final int engineRevision = GuixuMemorialScore.getEngineRevision();
    private volatile boolean attached;
    private volatile boolean cancelled;
    private GuixuMemorialScore.PendingStream pendingStream;
    private int pending;
    private int progress;
    private int held;
    private float gain;

    protected ScoreVoice(SoundEvent cue, SoundSource source, boolean loop) {
        super(cue, source, SoundInstance.createUnseededRandom());
        relative = true;
        attenuation = Attenuation.NONE;
        looping = loop;
        volume = 0;
    }

    @SubscribeEvent
    public static void started(SoundSourceEvent event) {
        if (!(event.getSound() instanceof ScoreVoice voice)) return;
        if (!voice.attach(event.getChannel().playing())) {
            // Decoding can finish after the screen or world was closed.
            event.getChannel().setVolume(0);
            event.getChannel().stop();
        }
    }

    @Override
    public final CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        // Reuse the memorial's close-once wrapper: a released handle may skip its queued callback.
        return buffers.getStream(sound.getPath(), looping).thenApply(this::decoded);
    }

    final AudioStream decoded(AudioStream stream) {
        var pending = new GuixuMemorialScore.PendingStream(stream);
        synchronized (this) {
            if (canPlaySound()) {
                pendingStream = pending;
                return pending;
            }
        }
        IOUtils.closeQuietly(pending);
        throw new CancellationException();
    }

    final synchronized boolean attach(boolean playing) {
        pendingStream = null; // Owned by the channel, including a failed start.
        attached = playing && canPlaySound();
        return attached;
    }

    public final boolean ready() { return attached && canPlaySound(); }

    @Override public final boolean canStartSilent() { return true; }
    @Override public final boolean canPlaySound() {
        return !cancelled && !isStopped() && engineRevision == GuixuMemorialScore.getEngineRevision();
    }

    /** Call once per client tick, not from the audio callback. Refused plays never receive tick(). */
    public final boolean retained(SoundManager sounds) {
        return retained(sounds.isActive(this));
    }

    final boolean retained(boolean allocated) {
        return canPlaySound() && (attached ? allocated : ++pending <= LOAD_TICKS);
    }

    public final void discard(SoundManager sounds) {
        cancel();
        sounds.stop(this);
    }

    final synchronized void cancel() {
        cancelled = true;
        stop();
        var abandoned = pendingStream;
        pendingStream = null;
        if (abandoned != null) Util.backgroundExecutor().execute(() -> IOUtils.closeQuietly(abandoned));
    }

    /** A reversal starts at the last rendered gain; it never jumps to the start of the curve. */
    protected final void mix(float target, int step) {
        mix(target, step, null);
    }

    protected final void mix(float target, int step, ScoreVoice successor) {
        if (!ready()) return;
        if (target > 0) {
            held = 0;
            gain = progress == 0 ? target : gain + (target - gain) * .15f;
            progress = Math.min(FADE_TICKS, progress + step);
        } else if (successor == null || successor.ready() || held >= 12) {
            progress = Math.max(0, progress - step);
        } else {
            // Protect the handoff while a stream loads, but never pin stale audio indefinitely.
            held++;
        }
        volume = gain * CURVE[progress];
        if (progress == 0) stop();
    }

    final float baseGain() { return gain; }
    final float gainNow() { return volume; }
}
