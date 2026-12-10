// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.guide.GuixuMemorialScore;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;

import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind.*;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class OrbitalAudio {
    private enum Band {
        CORE("core", MICROCOSM_CENTER, 55, .22f, .68f),
        FIELD("field", CONFINEMENT_AXIS, 42, .12f, .86f),
        EXTRACTION("flow", ENERGY_EXTRACTION_PORT, 44, .19f, .78f),
        NODE("flow", DYSON_NODE_CENTER, 46, .14f, .64f),
        COMPUTE("field", COMPUTE_CLUSTER, 37, .15f, 1.10f),
        MATTER("capture", MATTER_CAPTURE_INTAKE, 67, .19f, .81f),
        ROTOR("kinetic_rotor", null, 59, .29f, .76f),
        GYRO("kinetic_gyroscope", null, 39, .19f, .8f),
        PANEL("kinetic_panel", null, 34, .22f, .74f);

        final SoundEvent sound;
        final Kind kind;
        final double range;
        final float volume, pitch;

        Band(String sound, Kind kind, double range, float volume, float pitch) {
            this.sound = cue(sound);
            this.kind = kind;
            this.range = range;
            this.volume = volume;
            this.pitch = pitch;
        }
    }

    private record Source(Vec3 position, float volume, float pitch) {}
    private record Transition(long since, long observed, long completed, OrbitalControllerBlockEntity.VisualState mechanical) {}
    private static final Band[] BANDS = Band.values();
    private static final Layer[] LAYERS = new Layer[BANDS.length];
    private static final Source[] MIX = new Source[BANDS.length];
    private static final HashMap<BlockPos, Transition> RECEIPTS = new HashMap<>();
    private record Signal(String name, Vec3 position, int priority, double distance, boolean first) {
        boolean precedes(Signal other) {
            return other == null || priority > other.priority || (priority == other.priority && distance < other.distance);
        }
    }
    private static ClientLevel current;
    private static long nextSignal, nextWarning;
    private static FirstSolution score;

    private OrbitalAudio() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft game = Minecraft.getInstance();
        if (current != game.level) {
            clear();
            current = game.level;
        }
        if (current == null || game.player == null || game.isPaused() || current.getGameTime() % 5 != 0) return;
        float gain = OrbitalClientConfig.spatialAudio();
        var sites = OrbitalControllerBlockEntity.visibleIn(current);
        if (gain <= 0 || sites.isEmpty()) {
            RECEIPTS.clear();
            for (Layer layer : LAYERS) if (layer != null) layer.target = null;
            return;
        }
        try (var ignored = StarLifterProfile.begin("Chaos.Audio", false)) {
            java.util.Arrays.fill(MIX, null);
            long tick = current.getGameTime();
            Vec3 listener = game.player.getEyePosition();
            Signal signal = null;
            var topology = OrbitalEffectTopology.get();
            for (var site : sites) {
                Vec3 origin = Vec3.atCenterOf(site.origin());
                if (listener.distanceToSqr(origin) > 210 * 210) continue;
                boolean mechanical = OrbitalClientConfig.kinetic() && OrbitalClientConfig.quality() != OrbitalClientConfig.Quality.OFF
                        && site.certifiedBefore();
                var before = RECEIPTS.put(site.origin(), new Transition(site.stateSince(), tick, site.completed(),
                        mechanical ? site : null));
                if (mechanical) {
                    mixMechanics(game, site, origin, listener, tick, gain, before);
                }
                long age = tick - site.stateSince();
                if (before != null && before.since() != site.stateSince() && age >= 0 && age < 21) {
                    String eventName = switch (site.state()) {
                        case "initializing" -> OrbitalClientConfig.startupMotion() ? "start" : "";
                        case "causal_sync", "expansion_sync" -> "sync";
                        case "fault", "protected", "local_offline" -> "warning";
                        default -> "";
                    };
                    Vec3 source = site.faultPos() == null ? origin : Vec3.atCenterOf(site.faultPos());
                    boolean warn = eventName.equals("warning");
                    double distance = listener.distanceToSqr(source);
                    if (!eventName.isEmpty() && distance < 80 * 80 && tick >= (warn ? nextWarning : nextSignal)) {
                        var candidate = new Signal(eventName, source, warn ? 3 : 1, distance, false);
                        if (candidate.precedes(signal)) signal = candidate;
                    }
                }
                // Only a witnessed settled sample, never a pre-existing counter on first observation.
                if (before != null && OrbitalReceiptEdge.isSingleStep(before.completed(), site.completed(),
                        tick - before.observed()) && tick >= nextSignal) {
                    double distance = listener.distanceToSqr(origin);
                    if (distance < 48 * 48) {
                        boolean first = before.completed() == 0;
                        var candidate = new Signal("receipt", origin, first ? 2 : 0, distance, first);
                        if (candidate.precedes(signal)) signal = candidate;
                    }
                }
                for (Band band : BANDS) {
                    if (band.kind == null) continue;
                    int mask = switch (band) {
                        case CORE -> site.certifiedBefore() ? -1 : 0;
                        case FIELD -> site.formed() && site.stage() >= 2 ? site.extractorMask() : 0;
                        case EXTRACTION -> site.energized() && site.stage() >= 3 ? site.extractorMask() : 0;
                        case NODE -> site.energized() && site.stage() >= 4 ? site.nodeMask() : 0;
                        case COMPUTE -> site.computing() ? site.clusterMask() : 0;
                        case MATTER -> site.energized() && site.materialWorking() ? site.captureWorkingMask() : 0;
                        default -> 0;
                    };
                    if (mask == 0) continue;
                    for (var anchor : topology.anchors(band.kind)) {
                        if (anchor.index() >= 0 && (mask & (1 << anchor.index())) == 0) continue;
                        if (band == Band.NODE && !anchor.powered()) continue;
                        Vec3 position = origin.add(anchor.position());
                        double distance = listener.distanceTo(position);
                        if (distance >= band.range) continue;
                        float falloff = (float) (1 - distance / band.range);
                        float activity = .62f + .0038f * site.load();
                        float volume = gain * band.volume * falloff * falloff * activity;
                        int index = band.ordinal();
                        if (MIX[index] == null || MIX[index].volume() < volume) {
                            MIX[index] = new Source(position, volume, band.pitch + activity * .08f);
                        }
                    }
                }
            }
            if (signal != null) {
                Vec3 source = signal.position();
                if (signal.priority() == 3) {
                    nextWarning = tick + 80;
                    if (score != null) game.getSoundManager().stop(score);
                    score = null;
                }
                nextSignal = tick + (signal.name().equals("receipt") ? 100 : 10);
                game.getSoundManager().play(new SimpleSoundInstance(cue(signal.name()), SoundSource.BLOCKS,
                        gain * .4f, 1f, SoundInstance.createUnseededRandom(), source.x, source.y, source.z));
                if (signal.first() && OrbitalClientConfig.firstSolutionMusic() && !GuixuMemorialScore.blocksBackground()
                        && (score == null || !game.getSoundManager().isActive(score))) {
                    score = new FirstSolution(current, source, gain);
                    game.getSoundManager().play(score);
                }
            }
            RECEIPTS.values().removeIf(value -> tick - value.observed() > 100);
            for (Band band : BANDS) {
                int index = band.ordinal();
                Source next = MIX[index];
                Layer existing = LAYERS[index];
                if (next != null && (existing == null || (existing.age > 15 && !game.getSoundManager().isActive(existing)))) {
                    existing = new Layer(band.sound, next);
                    LAYERS[index] = existing;
                    game.getSoundManager().play(existing);
                }
                if (existing != null) existing.target = next;
            }
        }
    }

    private static void mixMechanics(Minecraft game, OrbitalControllerBlockEntity.VisualState site, Vec3 origin,
                                     Vec3 listener, long tick, float gain, Transition before) {
        Vec3 local = listener.subtract(origin);
        for (int stage = site.rift() ? 5 : 4; stage <= 7; stage++) {
            var drive = site.drives().at(stage);
            var motion = drive.sample(tick);
            var state = motion.getState();
            var prior = before != null && before.mechanical() != null && tick - before.observed() <= 10
                    ? before.mechanical().drives().at(stage).sample(before.observed()).getState() : state;
            if (prior == state && (state == OrbitalKinematics.State.PARKED || state == OrbitalKinematics.State.LOCKED)) continue;
            var band = stage == 4 ? Band.GYRO : Band.ROTOR;
            Vec3 source = stage == 4 ? nearestAnchor("node", 8, site.nodeMask(), local)
                    : (site.ringMask() & (1 << (stage - 5))) == 0 ? null : OrbitalKineticRenderer.nearestRing(stage - 5, local);
            mechanicalLayer(band, source, local, origin, gain,
                    (float) (stage == 4 ? motion.getInnerSpeed() : motion.getSpeed()));
            if (stage == 7) {
                var panel = nearestAnchor("panel", 24, site.shellMask(), local);
                float rate = (float) Math.abs(motion.getDeployment() - drive.sample(tick - 5).getDeployment());
                mechanicalLayer(Band.PANEL, panel, local, origin, gain, Math.min(1, 21 * rate));
                if (prior != state && (state == OrbitalKinematics.State.UNLOCKING || state == OrbitalKinematics.State.LOCKED)) {
                    playCue(game, state == OrbitalKinematics.State.LOCKED ? "lock" : "unlock", panel, local, origin, gain);
                }
            }
            if (prior == state) continue;
            if (stage > 4 && state == OrbitalKinematics.State.STARTING) playCue(game, "spin_up", source, local, origin, gain);
            if (stage > 4 && state == OrbitalKinematics.State.BRAKING) playCue(game, "brake", source, local, origin, gain);
            if (stage == 7 && prior == OrbitalKinematics.State.SYNCHRONIZING
                    && (state == OrbitalKinematics.State.RUNNING || state == OrbitalKinematics.State.HIGH_LOAD)) {
                playCue(game, "exchange_sync", nearestAnchor("panel", 24, site.shellMask(), local), local, origin, gain);
            }
        }
    }

    private static void playCue(Minecraft game, String name, Vec3 source, Vec3 listener, Vec3 origin, float gain) {
        if (source == null || source.distanceToSqr(listener) > 48 * 48) return;
        Vec3 position = origin.add(source);
        game.getSoundManager().play(new SimpleSoundInstance(cue("kinetic_" + name), SoundSource.BLOCKS,
                .48f * gain, .89f, SoundInstance.createUnseededRandom(), position.x, position.y, position.z));
    }

    private static Vec3 nearestAnchor(String kind, int count, int mask, Vec3 listener) {
        Vec3 closest = null;
        for (int index = 0; index < count; index++) {
            if ((mask & (1 << index)) == 0) continue;
            Vec3 local = OrbitalKineticRenderer.anchor(kind, index);
            if (local != null && (closest == null || listener.distanceToSqr(local) < listener.distanceToSqr(closest))) {
                closest = local;
            }
        }
        return closest;
    }

    private static void mechanicalLayer(Band band, Vec3 local, Vec3 listener, Vec3 origin, float gain, float speed) {
        if (speed <= .001f || local == null) return;
        double attenuation = 1 - listener.distanceTo(local) / band.range;
        if (attenuation <= 0) return;
        float volume = (float) (band.volume * gain * attenuation * attenuation * Math.min(1, speed));
        int index = band.ordinal();
        if (MIX[index] == null || MIX[index].volume() < volume) {
            MIX[index] = new Source(origin.add(local), volume, band.pitch + .22f * speed);
        }
    }

    private static SoundEvent cue(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_orbital." + name));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    private static void clear() {
        var sounds = Minecraft.getInstance().getSoundManager();
        for (int i = 0; i < LAYERS.length; i++) {
            if (LAYERS[i] != null) sounds.stop(LAYERS[i]);
            LAYERS[i] = null;
        }
        RECEIPTS.clear();
        if (score != null) sounds.stop(score);
        score = null;
        nextSignal = nextWarning = 0;
        current = null;
    }

    /** Non-looping; the MUSIC slider affects only the score, not machine feedback. */
    private static final class FirstSolution extends AbstractTickableSoundInstance {
        private final ClientLevel level;
        private final Vec3 origin;
        FirstSolution(ClientLevel level, Vec3 origin, float gain) {
            super(cue("first_solution"), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.level = level;
            this.origin = origin;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = gain * .42f;
        }
        @Override public void tick() {
            var game = Minecraft.getInstance();
            if (game.level != level || game.player == null || !OrbitalClientConfig.firstSolutionMusic()
                    || OrbitalClientConfig.spatialAudio() <= 0 || GuixuMemorialScore.blocksBackground()
                    || game.player.getEyePosition().distanceToSqr(origin) > 56 * 56) stop();
        }
    }

    private static final class Layer extends AbstractTickableSoundInstance {
        Source target;
        int age;

        Layer(SoundEvent sound, Source initial) {
            super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            target = initial;
            looping = true;
            attenuation = Attenuation.NONE;
            x = initial.position().x;
            y = initial.position().y;
            z = initial.position().z;
            pitch = initial.pitch();
            volume = .003f;
        }

        @Override public void tick() {
            age++;
            if (target != null) {
                x += (target.position().x - x) * .18;
                y += (target.position().y - y) * .18;
                z += (target.position().z - z) * .18;
                pitch += (target.pitch() - pitch) * .10f;
            }
            volume += ((target == null ? 0 : target.volume()) - volume) * .12f;
            if (target == null && volume < .002f) stop();
        }
    }
}
