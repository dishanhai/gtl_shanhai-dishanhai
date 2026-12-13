package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalAudio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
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
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        silence(Minecraft.getInstance());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || GuixuMemorialScore.blocksBackground()
                || game.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0
                || game.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) {
            silence(game);
            return;
        }
        if (game.isPaused()) return;
        // A terminal or the witnessed first solution takes precedence over proximity scores.
        boolean foreground = UniverseAmbience.hasScore() || OrbitalAudio.firstSolutionPlaying(game);
        float volume = ShanhaiUiClientConfig.guixuVolume();
        STARS_END.tick(game, volume, !foreground);
        AETHER.tick(game, 1, !foreground && !STARS_END.hasScore());
    }

    static void silence(Minecraft game) {
        STARS_END.silence(game);
        AETHER.silence(game);
    }

    record Sample(ClientLevel level, BlockPos pos, long tick, int phase, long session,
                          long completion, double distance) {
        boolean follows(Sample previous) {
            return previous != null && level == previous.level && pos.equals(previous.pos) && session == previous.session;
        }

        boolean settled(Sample previous, long now) {
            if (!follows(previous)) return false;
            return (phase == 2 && previous.phase != 2)
                    || (completion >= 0 && completion > previous.completion
                    && completion <= now && now - completion <= 12);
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

        boolean hasScore() {
            return loop != null && loop.target > 0 && loop.ready()
                    || finale != null && finale.target > 0 && finale.ready();
        }

        void tick(Minecraft game, float volume, boolean audible) {
            var manager = game.getSoundManager();
            var level = game.level;
            if (volume <= 0) {
                silence(game);
                return;
            }
            long now = level.getGameTime();
            if (observed != null && (observed.level != level || observed.tick > now || now - observed.tick > 8)) observed = null;
            Sample next = observed;
            if (outgoing != null && (outgoing.level != level || !outgoing.retained(manager))) {
                outgoing.discard(manager);
                outgoing = null;
            }
            boolean same = next != null && next.follows(previous);
            boolean resolved = next != null && next.settled(previous, now);
            if (finale != null && (finale.level != level || !same || finale.age > 120 || !finale.retained(manager))) {
                finale.discard(manager);
                finale = null;
            }
            float target = gain * volume;
            // A cluster of receipts is a single phrase; never restart the ending mid-note.
            if (resolved && audible && finale == null && manager.getSoundEvent(cues[2].getLocation()) != null) {
                finale = new Track(level, cues[2], 2, target);
                manager.play(finale);
            }
            int want = !audible || next == null || next.phase == 2 || finale != null ? -1 : next.phase;
            if (loop != null && (loop.level != level || !loop.retained(manager))) {
                loop.discard(manager);
                loop = null;
            }
            if (want >= 0 && (loop == null || loop.phase != want)) {
                // Only two looping phases exist. Reversing an unfinished transition swaps roles.
                Track returning = outgoing != null && outgoing.phase == want ? outgoing : null;
                if (returning != null) outgoing = null;
                if (loop != null) outgoing = loop;
                loop = returning;
                if (loop == null && manager.getSoundEvent(cues[want].getLocation()) != null) {
                    loop = new Track(level, cues[want], want, target);
                    manager.play(loop);
                }
            }
            if (finale != null) finale.target = audible ? target : 0;
            if (loop != null) {
                loop.target = want >= 0 ? target : 0;
                loop.successor = audible ? finale : null;
            }
            if (outgoing != null) {
                outgoing.target = 0;
                outgoing.successor = want >= 0 ? loop : audible ? finale : null;
            }
            previous = next;
        }

        void silence(Minecraft game) {
            var sounds = game.getSoundManager();
            if (loop != null) loop.discard(sounds);
            if (outgoing != null) outgoing.discard(sounds);
            if (finale != null) finale.discard(sounds);
            loop = outgoing = finale = null;
            previous = observed = null;
        }
    }

    private static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(GTDishanhaiMod.MOD_ID, "universe_score." + id));
    }

    private static final class Track extends ScoreVoice {
        private final ClientLevel level;
        private final int phase;
        private float target;
        private Track successor;
        private int age;

        Track(ClientLevel level, SoundEvent event, int phase, float target) {
            super(event, SoundSource.MUSIC, phase != 2);
            this.level = level;
            this.phase = phase;
            this.target = target;
        }

        @Override public void tick() {
            if (Minecraft.getInstance().level != level) {
                stop();
                return;
            }
            if (ready()) age++;
            mix(target, phase == 2 || successor != null && successor.phase == 2 ? 4 : 1, successor);
        }
    }
}

