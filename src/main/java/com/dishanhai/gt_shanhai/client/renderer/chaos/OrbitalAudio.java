// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.guide.GuixuMemorialScore;
import com.dishanhai.gt_shanhai.client.guide.ScoreVoice;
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
    private record Transition(long since, long observed, long completed, long workSample, OrbitalControllerBlockEntity.VisualState mechanical) {}
    private static final Band[] BANDS = Band.values();
    private static final Layer[] LAYERS = new Layer[BANDS.length];
    private static final Source[] MIX = new Source[BANDS.length];
    private static final HashMap<BlockPos, Transition> RECEIPTS = new HashMap<>();
    private record Signal(String name, Vec3 position, Vec3 siteOrigin, int priority, double distance, boolean first) {
        boolean precedes(Signal other) {
            return other == null || priority > other.priority || (priority == other.priority && distance < other.distance);
        }
    }
    private static ClientLevel current;
    private static long nextSignal, nextWarning;
    private static FirstSolution score;
    private static final boolean TRACE = Boolean.getBoolean("gt_shanhai.chaos.traceAudio");

    /** Optional QA evidence from an actual attached sound channel, not just an event requested by the mixer. */
    @SubscribeEvent
    public static void traceSource(net.minecraftforge.client.event.sound.SoundEvent.SoundSourceEvent event) {
        if (!TRACE) return;
        var id = event.getSound().getLocation();
        if (id.getNamespace().equals(GTDishanhaiMod.MOD_ID) && id.getPath().startsWith("chaos_orbital.")) {
            GTDishanhaiMod.LOGGER.info("[CHAOS-AUDIO] source={} playing={}", id, event.getChannel().playing());
        }
    }

    private static void stopScore(Minecraft game) {
        if (score != null) score.discard(game.getSoundManager());
        score = null;
    }

    public static boolean firstSolutionPlaying(Minecraft game) {
        return score != null && score.level == game.level && score.ready() && game.getSoundManager().isActive(score);
    }

    private OrbitalAudio() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft game = Minecraft.getInstance();
        if (current != game.level) {
            clear();
            current = game.level;
        }
        if (score != null && (game.player == null || GuixuMemorialScore.blocksBackground()
                || game.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0
                || game.options.getSoundSourceVolume(SoundSource.MASTER) <= 0
                || (!game.isPaused() && !score.retained(game.getSoundManager())))) stopScore(game);
        if (current == null || game.player == null || game.isPaused() || current.getGameTime() % 5 != 0) return;
        float gain = OrbitalClientConfig.spatialAudio();
        var sites = OrbitalControllerBlockEntity.visibleIn(current);
        if (gain <= 0 || sites.isEmpty()) {
            stopScore(game);
            RECEIPTS.clear();
            for (Layer layer : LAYERS) if (layer != null) layer.target = null;
            return;
        }
        try (var ignored = StarLifterProfile.begin("Chaos.Audio", false)) {
            java.util.Arrays.fill(MIX, null);
            long tick = current.getGameTime();
            Vec3 listener = game.player.getEyePosition();
            Signal signal = null;
            boolean scoreOwnerLive = false;
            var topology = OrbitalEffectTopology.get();
            for (var site : sites) {
                Vec3 origin = Vec3.atCenterOf(site.origin());
                if (listener.distanceToSqr(origin) > 210 * 210) continue;
                if (score != null && score.siteOrigin.equals(origin))
                    scoreOwnerLive = site.formed() && site.operational() && !site.state().equals("protected");
                boolean mechanical = OrbitalClientConfig.kinetic() && OrbitalClientConfig.quality() != OrbitalClientConfig.Quality.OFF
                        && site.certifiedBefore();
                var before = RECEIPTS.put(site.origin(), new Transition(site.stateSince(), tick, site.completed(), site.workSampleTick(),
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
                        var candidate = new Signal(eventName, source, origin, warn ? 3 : 1, distance, false);
                        if (candidate.precedes(signal)) signal = candidate;
                    }
                }
                // Only a witnessed settled sample, never a pre-existing counter on first observation.
                if (before != null && site.hasRecentWork(tick) && OrbitalReceiptEdge.isSingleStep(
                        before.completed(), site.completed(), tick - before.observed(), before.workSample(),
                        site.workSampleTick(), tick, site.throughput()) && (before.completed() == 0 || tick >= nextSignal)) {
                    var receiptSource = OrbitalReceiptEdge.closestStation(listener, origin, site.rift(), site.captureWorkingMask(), site.orientation());
                    double distance = listener.distanceToSqr(receiptSource);
                    if (distance < 48 * 48) {
                        boolean first = before.completed() == 0;
                        var candidate = new Signal("receipt", receiptSource, origin, first ? 2 : 0, distance, first);
                        if (candidate.precedes(signal)) signal = candidate;
                    }
                }
                for (Band band : BANDS) {
                    if (band.kind == null) continue;
                    int mask = switch (band) {
                        case CORE -> site.certifiedBefore() ? -1 : 0;
                        case FIELD -> site.formed() && site.stage() >= 2 ? site.extractorMask() : 0;
                        case EXTRACTION -> site.stage() >= 3 ? site.extractorWorkingMask() : 0;
                        case NODE -> !site.rift() && site.energized() ? site.dysonNodeMask() & site.nodeMask() : 0;
                        case COMPUTE -> site.hasRecentWork(tick) ? site.clusterWorkingMask() : 0;
                        case MATTER -> site.hasRecentWork(tick) && site.materialWorking() ? site.captureWorkingMask() : 0;
                        default -> 0;
                    };
                    if (mask == 0) continue;
                    for (var anchor : topology.anchors(band.kind)) {
                        if (anchor.index() >= 0 && (mask & (1 << anchor.index())) == 0) continue;
                        if (band == Band.NODE && !anchor.powered()) continue;
                        Vec3 position = origin.add(site.orientation().rotate(anchor.position()));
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
            if (score != null && !scoreOwnerLive) stopScore(game);
            if (signal != null) {
                Vec3 source = signal.position();
                if (signal.priority() == 3) {
                    nextWarning = tick + 80;
                    stopScore(game);
                }
                nextSignal = tick + (signal.name().equals("receipt") ? 100 : 10);
                if (TRACE) GTDishanhaiMod.LOGGER.info("[CHAOS-AUDIO] event={} worldTick={} first={} origin={} station={}",
                        signal.name(), tick, signal.first(), BlockPos.containing(signal.siteOrigin()), BlockPos.containing(source));
                game.getSoundManager().play(new SimpleSoundInstance(cue(signal.name()), SoundSource.BLOCKS,
                        gain * .4f, 1f, SoundInstance.createUnseededRandom(), source.x, source.y, source.z));
                if (signal.first() && OrbitalClientConfig.firstSolutionMusic() && !GuixuMemorialScore.blocksBackground()
                        && score == null && game.options.getSoundSourceVolume(SoundSource.MUSIC) > 0
                        && game.options.getSoundSourceVolume(SoundSource.MASTER) > 0) {
                    score = new FirstSolution(current, signal.siteOrigin(), source);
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
        var orientation = site.orientation();
        Vec3 local = orientation.inverse().rotate(listener.subtract(origin));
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
            mechanicalLayer(band, source, local, origin, orientation, gain,
                    (float) (stage == 4 ? motion.getInnerSpeed() : motion.getSpeed()));
            if (stage == 7) {
                var panel = nearestAnchor("panel", 24, site.shellMask(), local);
                float rate = (float) Math.abs(motion.getDeployment() - drive.sample(tick - 5).getDeployment());
                mechanicalLayer(Band.PANEL, panel, local, origin, orientation, gain, Math.min(1, 21 * rate));
                if (prior != state && (state == OrbitalKinematics.State.UNLOCKING || state == OrbitalKinematics.State.LOCKED)) {
                    playCue(game, state == OrbitalKinematics.State.LOCKED ? "lock" : "unlock", panel, local, origin, orientation, gain);
                }
            }
            if (prior == state) continue;
            if (stage > 4 && state == OrbitalKinematics.State.STARTING) playCue(game, "spin_up", source, local, origin, orientation, gain);
            if (stage > 4 && state == OrbitalKinematics.State.BRAKING) playCue(game, "brake", source, local, origin, orientation, gain);
            if (stage == 7 && prior == OrbitalKinematics.State.SYNCHRONIZING
                    && (state == OrbitalKinematics.State.RUNNING || state == OrbitalKinematics.State.HIGH_LOAD)) {
                playCue(game, "exchange_sync", nearestAnchor("panel", 24, site.shellMask(), local), local, origin, orientation, gain);
            }
        }
    }

    private static void playCue(Minecraft game, String name, Vec3 source, Vec3 listener, Vec3 origin, OrbitalOrientation orientation, float gain) {
        if (source == null || source.distanceToSqr(listener) > 48 * 48) return;
        Vec3 position = origin.add(orientation.rotate(source));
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

    private static void mechanicalLayer(Band band, Vec3 local, Vec3 listener, Vec3 origin, OrbitalOrientation orientation, float gain, float speed) {
        if (speed <= .001f || local == null) return;
        double attenuation = 1 - listener.distanceTo(local) / band.range;
        if (attenuation <= 0) return;
        float volume = (float) (band.volume * gain * attenuation * attenuation * Math.min(1, speed));
        int index = band.ordinal();
        if (MIX[index] == null || MIX[index].volume() < volume) {
            MIX[index] = new Source(origin.add(orientation.rotate(local)), volume, band.pitch + .22f * speed);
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
        stopScore(Minecraft.getInstance());
        nextSignal = nextWarning = 0;
        current = null;
    }

    /** Non-looping; the MUSIC slider affects only the score, not machine feedback. */
    private static final class FirstSolution extends ScoreVoice {
        private final ClientLevel level;
        private final Vec3 siteOrigin, listeningStation;
        FirstSolution(ClientLevel level, Vec3 siteOrigin, Vec3 listeningStation) {
            super(cue("first_solution"), SoundSource.MUSIC, false);
            this.level = level;
            this.siteOrigin = siteOrigin;
            this.listeningStation = listeningStation;
        }
        @Override public void tick() {
            var game = Minecraft.getInstance();
            if (game.level != level || game.player == null || !OrbitalClientConfig.firstSolutionMusic()
                    || OrbitalClientConfig.spatialAudio() <= 0 || GuixuMemorialScore.blocksBackground()
                    || game.player.getEyePosition().distanceToSqr(listeningStation) > 56 * 56) stop();
            else mix(OrbitalClientConfig.spatialAudio() * .42f, 4);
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
