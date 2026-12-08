package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;

/** A site's stable catalogue, with reusable camera-dependent slots for its few resolved objects. */
final class OrbitalCelestialSelection {
    sealed interface Subject permits Stellar, Compact, Cloud, Planet, Event {
        float radius();
        float extent();
        Vector3f position(float seconds, Vector3f result);
    }

    record Stellar(OrbitalStellarBody body, OrbitalPlanetarySystems.Binary pair, boolean secondary) implements Subject {
        public float radius() { return body.radius(); }
        public float extent() { return radius() * 2.1f; }
        public Vector3f position(float t, Vector3f out) {
            if (pair == null) return body.position(t, out);
            return out.set(secondary ? pair.companion(t) : pair.primary(t));
        }
    }

    record Compact(OrbitalCompactBody body, OrbitalPlanetarySystems.Binary pair) implements Subject {
        public float radius() { return body.radius(); }
        public float extent() { return radius() * (body.kind() == OrbitalCompactBody.Kind.KERR ? 1.85f : 6.3f); }
        public Vector3f position(float t, Vector3f out) { return out.set(pair == null ? body.center() : pair.companion(t)); }
    }

    record Cloud(OrbitalNebulaDetail detail, Vector3f center, float radius) implements Subject {
        public float extent() { return radius; }
        public Vector3f position(float t, Vector3f out) { return out.set(center); }
    }

    record Planet(OrbitalPlanetarySystems.Planet body) implements Subject {
        public float radius() { return body.radius(); }
        public float extent() { return radius() * (body.kind() == OrbitalPlanetarySystems.Kind.RINGED ? 2.28f : 1.13f); }
        public Vector3f position(float t, Vector3f out) { return out.set(body.position(t)); }
    }

    record Event(OrbitalPlanetarySystems.Event body) implements Subject {
        public float radius() { return body.radius(); }
        public float extent() { return radius() * 1.4f; }
        public Vector3f position(float t, Vector3f out) { return out.set(body.center()); }
    }

    static final class Slot {
        final Subject subject;
        final int id, point, galaxy;
        final Vector3f position = new Vector3f();
        float depth, pixels, weight, opacity;

        Slot(Subject subject, int id, int point, int galaxy) {
            this.subject = subject;
            this.id = id;
            this.point = point;
            this.galaxy = galaxy;
        }
    }

    private static final Comparator<Slot> IMPORTANCE = Comparator.<Slot>comparingDouble(s -> -s.weight)
            .thenComparingInt(s -> s.id);
    private static final Comparator<Slot> FAR_FIRST = Comparator.<Slot>comparingDouble(s -> -s.depth)
            .thenComparingInt(s -> s.id);
    final List<OrbitalStellarBody> stars;
    private final Slot[] catalogue, ranked;
    final Slot[] visible = new Slot[16];
    private int count;

    OrbitalCelestialSelection(long seed, OrbitalCosmicScene scene) {
        stars = OrbitalStellarBody.select(seed, scene);
        var compact = OrbitalCompactBody.select(seed, scene);
        var systems = OrbitalPlanetarySystems.create(seed, scene, stars);
        var slots = new ArrayList<Slot>();
        var ids = new HashMap<Vector3f,Integer>();
        for (int i = 0; i < scene.galaxies.size(); i++) ids.put(scene.galaxies.get(i).center(), i);
        var binary = systems.binary();
        for (int i = 0; i < stars.size(); i++) {
            var star = stars.get(i);
            slots.add(new Slot(new Stellar(star, binary != null && binary.host() == star ? binary : null, false),
                    slots.size(), i, -1));
        }
        if (binary != null) {
            Subject companion = binary.secondary() == null ? new Compact(binary.compact(), binary)
                    : new Stellar(binary.secondary(), binary, true);
            slots.add(new Slot(companion, slots.size(), -1, -1));
        }
        for (var body : compact)
            slots.add(new Slot(new Compact(body, null), slots.size(), -1, ids.getOrDefault(body.center(), -1)));
        for (var nebula : scene.nebulae)
            slots.add(new Slot(new Cloud(OrbitalNebulaDetail.from(seed, nebula), nebula.center(), nebula.radius()),
                    slots.size(), -1, -1));
        for (var planet : systems.planets()) slots.add(new Slot(new Planet(planet), slots.size(), -1, -1));
        for (var event : systems.events()) slots.add(new Slot(new Event(event), slots.size(), -1, -1));
        catalogue = slots.toArray(Slot[]::new);
        ranked = new Slot[catalogue.length];
    }

    /** Returns a back-to-front list. The white hole and macro field have their own reserved passes. */
    int select(Matrix4f view, Matrix4f projection, float pixelsPerRadian, float time, int limit,
               boolean detailedEvents, boolean companions, int primaryClouds) {
        return select(view, projection, pixelsPerRadian, time, limit, detailedEvents, companions, primaryClouds, s -> true);
    }

    int select(Matrix4f view, Matrix4f projection, float pixelsPerRadian, float time, int limit,
               boolean detailedEvents, boolean companions, int primaryClouds, Predicate<Subject> supported) {
        count = 0;
        if (limit <= 0) return 0;
        int n = 0, clouds = 0;
        for (var slot : catalogue) {
            var s = slot.subject;
            slot.opacity = 0;
            if (s instanceof Cloud && clouds++ >= primaryClouds && !companions) continue;
            if (!supported.test(s)) continue;
            if (s instanceof Event e && (!detailedEvents || (e.body.kind() != OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS
                    && e.body.stage(time) >= .18f))) continue;
            Vector3f p = s.position(time, slot.position);
            float z = -(view.m02()*p.x + view.m12()*p.y + view.m22()*p.z + view.m32());
            float x = view.m00()*p.x + view.m10()*p.y + view.m20()*p.z + view.m30();
            float y = view.m01()*p.x + view.m11()*p.y + view.m21()*p.z + view.m31();
            float r = s.extent();
            if (z + r <= .05f || Math.abs(x) > Math.max(0,z) / projection.m00() + 1.5f*r
                    || Math.abs(y) > Math.max(0,z) / projection.m11() + 1.5f*r) continue;
            float px = s.radius() * pixelsPerRadian / Math.max(.05f, z);
            float start = switch (s) {
                case Cloud ignored -> 50;
                case Compact ignored -> 8;
                case Event ignored -> 24;
                case Stellar ignored -> 2;
                case Planet ignored -> 2.5f;
            };
            if (px <= start) continue;
            float proximity = Math.max(.25f, (float)Math.sqrt(x*x + y*y + z*z));
            // Camera-centred angular extent still discriminates objects whose bounds intersect the near plane.
            float angular = s.radius() * pixelsPerRadian / proximity;
            slot.depth = z;
            slot.pixels = px;
            slot.opacity = smooth((px - start) / start);
            slot.weight = angular / start * slot.opacity;
            ranked[n++] = slot;
        }
        Arrays.sort(ranked, 0, n, IMPORTANCE);
        count = Math.min(Math.min(n, visible.length), Math.max(0, limit));
        float cutoff = count < n ? ranked[count].weight : 0;
        for (int i = 0; i < count; i++) {
            Slot slot = ranked[i];
            if (cutoff > 0) slot.opacity *= smooth((slot.weight / cutoff - 1) * 4);
            visible[i] = slot;
        }
        Arrays.sort(visible, 0, count, FAR_FIRST);
        return count;
    }

    Stellar terminalStar(int index) { return (Stellar)catalogue[index].subject; }

    int count() { return count; }

    static int detailLimit(int volumeDetail, boolean ultra, float projectedDomainRadius) {
        int qualityLimit = ultra ? 16 : switch (volumeDetail) {
            case 0 -> 14;
            case 1 -> 10;
            case 2 -> 7;
            case 3 -> 4;
            default -> 2;
        };
        int screenLimit = Math.clamp((int) (projectedDomainRadius / 13), 1, 16);
        return Math.min(qualityLimit, screenLimit);
    }

    /** Whole-frame allowance shared by all visible machines; distant/very-low sites stay on the baked field. */
    static int frameLimit(int detail, boolean ultra) {
        return ultra ? 12 : switch (detail) {
            case 0 -> 8;
            case 1 -> 6;
            case 2 -> 4;
            case 3 -> 2;
            default -> 0;
        };
    }

    static int siteShare(int limit, int nearestRank, int sites) {
        return sites == 0 ? 0 : limit / sites + (nearestRank < limit % sites ? 1 : 0);
    }

    static boolean enabled(Subject s, CosmicQuality quality, float compactLens) {
        return switch (s) {
            case Cloud ignored -> quality.nebulaLayers() > 0;
            case Compact ignored -> quality.energeticDetail() > 0;
            case Event e -> quality.specialPhenomena() && (e.body().kind() == OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS
                    ? compactLens > 0 : quality.events());
            default -> true;
        };
    }

    static int samples(int detail, boolean ultra, float projectedRadius) {
        int steps = ultra ? 56 : Math.max(12, 32 - 6 * detail);
        // A large screen footprint needs less subpixel integration; don't multiply a near-screen cover by 56 steps.
        return projectedRadius > 160 ? Math.min(steps, ultra ? 40 : 18) : steps;
    }

    private static float smooth(float x) {
        float t = Math.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
