// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.SplittableRandom;

/** Sparse, local transients in the pocket's bounded presentation clock. */
final class OrbitalCosmicEvents {
    static final float PERIOD = 18_000f;
    private static final long SALT = 0x238e24ded829c5b1L;
    private static final float BOUNDARY = OrbitalCosmicScene.RADIUS - .18f;
    private static final Sample QUIET = new Sample(0, 0, 0, 0, 0, -1);

    private enum Kind {
        STAR(0, 4, 7.5f, .43f, .66f),
        IONIZATION(1, 8, 14, .40f, .82f),
        NUCLEUS(2, 5.5f, 10, .27f, .96f),
        GROUP_FLOW(3, 6, 11, .48f, .78f),
        REMNANT(4, 5, 10, .24f, 1);

        private final int id;
        private final float minimum, maximum, rise, strength;

        Kind(int id, float minimum, float maximum, float rise, float strength) {
            this.id = id;
            this.minimum = minimum;
            this.maximum = maximum;
            this.rise = rise;
            this.strength = strength;
        }

        float weight(OrbitalUniverseProfile profile) {
            return switch (this) {
                case STAR -> 2.9f;
                case IONIZATION -> 2.2f * profile.nebulaFormation();
                case NUCLEUS -> .85f * profile.energeticChance();
                case GROUP_FLOW -> 1.8f * profile.filamentDensity();
                case REMNANT -> .52f * profile.energeticChance();
            };
        }
    }

    record Sample(float x, float y, float z, float radius, float intensity, int kind) {}

    record Window(float start, float peak, float end, float x, float y, float z, float radius, float amplitude, int kind) {
        private Sample at(float phase) {
            float stage = phase < peak ? (phase - start) / (peak - start) : (end - phase) / (end - peak);
            float intensity = amplitude * (stage * stage * (3 - 2 * stage));
            return new Sample(x, y, z, radius, intensity, kind);
        }
    }

    private record Host(Vector3f position, float radius) {}

    private final List<Window> windows;

    OrbitalCosmicEvents(OrbitalCosmicScene scene, long seed) {
        var random = new SplittableRandom(seed ^ SALT);
        var hosts = collectHosts(scene);
        var available = List.copyOf(hosts.keySet());
        int count = Math.clamp(Math.round(12 * scene.profile.activity()), 8, 18);
        // Include each hosted event family, then use the site's formation rates for the other windows.
        var kinds = new ArrayList<>(available);
        while (kinds.size() < count) kinds.add(pick(random, available, scene.profile));
        for (int i = kinds.size() - 1; i > 0; i--) Collections.swap(kinds, i, random.nextInt(i + 1));

        var schedule = new ArrayList<Window>(count);
        float slot = PERIOD / count;
        float activityStrength = .82f + .18f * scene.profile.activity();
        float corePhase=OrbitalPrimordialCore.fromSeed(seed,OrbitalCosmicScene.RADIUS).phase();
        for (int i = 0; i < count; i++) {
            Kind kind = kinds.get(i);
            var candidates = hosts.get(kind);
            var host = pickHost(candidates,kind,corePhase,random);
            float start = clockTick(slot * (i + random.nextFloat(.17f, .79f)));
            float duration = random.nextFloat(kind.minimum, kind.maximum);
            float peak = clockTick(start + duration * kind.rise);
            float end = clockTick(start + duration);
            float amplitude = Math.min(1, activityStrength * kind.strength * random.nextFloat(.74f, .98f));
            var p = host.position;
            schedule.add(new Window(start, peak, end, p.x, p.y, p.z, host.radius, amplitude, kind.id));
        }
        windows = List.copyOf(schedule);
    }

    List<Window> windows() { return windows; }

    private static Host pickHost(List<Host> candidates,Kind kind,float phase,SplittableRandom random) {
        if(kind!=Kind.IONIZATION && kind!=Kind.STAR && kind!=Kind.GROUP_FLOW)
            return candidates.get(random.nextInt(candidates.size()));
        float[] weights=new float[candidates.size()];
        float total=0;
        for(int i=0;i<weights.length;i++) {
            var zones=OrbitalGenesisNetwork.zones(candidates.get(i).position,OrbitalCosmicScene.RADIUS,phase);
            weights[i]=kind==Kind.GROUP_FLOW ? .41f+1.39f*zones.mature() : .32f+1.57f*zones.formation()+.26f*zones.ejecta();
            total+=weights[i];
        }
        float sample=random.nextFloat(total);
        for(int i=0;i<weights.length-1;i++) {
            sample-=weights[i];
            if(sample<0) return candidates.get(i);
        }
        return candidates.getLast();
    }

    Sample sample(float seconds) {
        if (!Float.isFinite(seconds)) return QUIET;
        float phase = seconds % PERIOD;
        if (phase < 0) phase += PERIOD;
        for (int i = 0; i < windows.size(); i++) {
            Window window = windows.get(i);
            if (phase <= window.start) break;
            if (phase < window.end) return window.at(phase);
        }
        return QUIET;
    }

    private static float clockTick(float seconds) {
        return Math.round(seconds * 16) / 16f;
    }

    private static Kind pick(SplittableRandom random, List<Kind> available, OrbitalUniverseProfile profile) {
        Kind selected = available.getFirst();
        float total = 0;
        for (Kind kind : available) {
            float weight = kind.weight(profile);
            total += weight;
            if (random.nextFloat(total) < weight) selected = kind;
        }
        return selected;
    }

    private static EnumMap<Kind, List<Host>> collectHosts(OrbitalCosmicScene scene) {
        var hosts = new EnumMap<Kind, List<Host>>(Kind.class);
        for (var point : scene.stars) {
            // Free stars keep their coordinates and tier zero survives every projected point budget.
            if (point.galaxy() < 0 && point.tier() == 0 && point.opacity() >= .15f) {
                add(hosts, Kind.STAR, point.position(), Math.clamp(point.size() * 27, .56f, 1.14f));
            }
        }
        for (var nebula : scene.nebulae) {
            var axes = nebula.radii();
            float radius = .52f * Math.max(axes.x, Math.max(axes.y, axes.z));
            switch (nebula.kind()) {
                case EMISSION, NURSERY, PLANETARY -> add(hosts, Kind.IONIZATION, nebula.center(), Math.clamp(radius, .85f, 2.6f));
                case SUPERNOVA -> add(hosts, Kind.REMNANT, nebula.center(), Math.clamp(radius, .85f, 2.6f));
                default -> { }
            }
        }
        for (var galaxy : scene.galaxies) {
            switch (galaxy.type()) {
                case ACTIVE_NUCLEUS, SUPERMASSIVE_BLACK_HOLE, QUASAR ->
                        add(hosts, Kind.NUCLEUS, galaxy.center(), Math.clamp(galaxy.radius() * .78f, .56f, 1.75f));
                case SUPERNOVA_REMNANT ->
                        add(hosts, Kind.REMNANT, galaxy.center(), Math.clamp(galaxy.radius() * 1.32f, .56f, 1.8f));
                default -> { }
            }
        }
        for (var center : scene.clusterCenters) {
            add(hosts, Kind.GROUP_FLOW, center, 1.56f * scene.profile.clusterScale());
        }
        return hosts;
    }

    private static void add(EnumMap<Kind, List<Host>> hosts, Kind kind, Vector3f center, float radius) {
        radius = Math.min(radius, BOUNDARY - center.length());
        if (radius >= .32f) hosts.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(new Host(center, radius));
    }
}
