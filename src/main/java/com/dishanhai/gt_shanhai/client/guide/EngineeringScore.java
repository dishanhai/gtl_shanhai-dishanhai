package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class EngineeringScore {
    private static final Channel STARS_END = new Channel("stars_end", .17f);
    private static final Channel AETHER = new Channel("aetherophasic", .15f);

    private EngineeringScore() {}

    public static void starsEnd(ClientLevel level, BlockPos pos, long start, long now, int phase) {
        STARS_END.observe(level, pos, now, phase, start, -1);
    }

    public static void aether(ClientLevel level, BlockPos pos, long now, boolean active, long completion) {
        AETHER.observe(level, pos, now, active ? 1 : 0, 0, completion);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var game = Minecraft.getInstance();
        if (GuixuMemorialScore.blocksBackground()) {
            silence(game);
            return;
        }
        if (game.level == null || game.player == null || !game.isPaused()) {
            STARS_END.tick(game, ShanhaiUiClientConfig.guixuVolume());
            AETHER.tick(game, 1);
        }
    }

    static void silence(Minecraft game) {
        STARS_END.silence(game);
        AETHER.silence(game);
    }

    private record Sample(ClientLevel level, BlockPos pos, long tick, int phase, long session,
                          long completion, double distance) {
        boolean follows(Sample previous) {
            return previous != null && level == previous.level && pos.equals(previous.pos) && session == previous.session;
        }
    }

    private static final class Channel {
        private final SoundEvent[] cues;
        private final float gain;
        private Sample observed;
        private Sample previous;
        private Track loop;
        private Track outgoing;
        private Track finale;

        Channel(String name, float gain) {
            this.gain = gain;
            cues = new SoundEvent[]{sound(name + "_await"), sound(name + "_active"), sound(name + "_resolve")};
        }

        void observe(ClientLevel level, BlockPos pos, long tick, int phase, long session, long completion) {
            var game = Minecraft.getInstance();
            if (game.player == null || game.level != level) return;
            double distance = game.player.position().distanceToSqr(Vec3.atCenterOf(pos));
            if (distance >= 128 * 128 || (observed != null && observed.level == level
                    && observed.tick == tick && observed.distance < distance)) return;
            observed = new Sample(level, pos.immutable(), tick, phase, session, completion, distance);
        }

        void tick(Minecraft game, float volume) {
            var manager = game.getSoundManager();
            var level = game.level;
            if (level == null || game.player == null || volume <= 0 ||
                    game.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0 ||
                    game.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) {
                silence(game);
                return;
            }
            long now = level.getGameTime();
            Sample next = observed != null && observed.level == level && now - observed.tick <= 8 ? observed : null;
            boolean same = next != null && next.follows(previous);
            boolean resolved = same && ((next.phase == 2 && previous.phase != 2)
                    || (next.completion >= 0 && next.completion != previous.completion
                        && now - next.completion >= 0 && now - next.completion <= 12));
            if (finale != null && (!finale.level.equals(level) || !same || finale.age > 120 ||
                    (finale.age > 10 && !manager.isActive(finale)))) {
                manager.stop(finale);
                finale = null;
            }
            float target = gain * volume;
            if (resolved) {
                if (finale != null) manager.stop(finale);
                finale = new Track(level, cues[2], 2, target);
                manager.play(finale);
            }
            int want = next == null || next.phase == 2 || finale != null ? -1 : next.phase;
            if (loop != null && (loop.level != level || !same || loop.phase != want
                    || (loop.age > 15 && !manager.isActive(loop)))) {
                if (outgoing != null) manager.stop(outgoing);
                if (loop.level == level) {
                    loop.target = 0;
                    outgoing = loop;
                } else {
                    manager.stop(loop);
                    outgoing = null;
                }
                loop = null;
            }
            if (loop == null && want >= 0) {
                loop = new Track(level, cues[want], want, target);
                manager.play(loop);
            }
            if (loop != null) loop.target = target;
            if (finale != null) finale.target = target;
            previous = next;
        }

        void silence(Minecraft game) {
            var sounds = game.getSoundManager();
            if (loop != null) sounds.stop(loop);
            if (outgoing != null) sounds.stop(outgoing);
            if (finale != null) sounds.stop(finale);
            loop = outgoing = finale = null;
            previous = observed = null;
        }
    }

    private static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(GTDishanhaiMod.MOD_ID, "universe_score." + id));
    }

    private static final class Track extends AbstractTickableSoundInstance {
        private final ClientLevel level;
        private final int phase;
        private float target;
        private int age;

        Track(ClientLevel level, SoundEvent event, int phase, float target) {
            super(event, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.level = level;
            this.phase = phase;
            this.target = target;
            relative = true;
            attenuation = Attenuation.NONE;
            looping = phase != 2;
            volume = 0;
        }

        @Override public boolean canStartSilent() { return true; }

        @Override public void tick() {
            if (Minecraft.getInstance().level != level) {
                stop();
                return;
            }
            age++;
            volume += (target - volume) * .15f;
            if (target == 0 && volume < .001f) stop();
        }
    }
}

