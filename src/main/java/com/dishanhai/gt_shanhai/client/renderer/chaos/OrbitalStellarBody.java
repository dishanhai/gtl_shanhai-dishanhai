package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;

/** Resolved members of the existing stellar field, with the same orbit as their distant points. */
record OrbitalStellarBody(Vector3f center, float radius, Kind kind, float phase,
                         OrbitalCosmicScene.Galaxy host, float orbitalRadius) implements OrbitalCelestialBody {
    enum Kind {
        RED_DWARF(.12f), YELLOW_DWARF(.21f), BLUE_GIANT(.46f), RED_GIANT(.54f),
        RED_SUPERGIANT(.70f), WHITE_DWARF(.078f), BLUE_WHITE_MAIN_SEQUENCE(.30f);
        final float nominalRadius;
        Kind(float radius) { nominalRadius = radius; }
    }

    @Override public Family family() { return Family.STELLAR; }

    static List<OrbitalStellarBody> select(long seed, OrbitalCosmicScene scene) {
        var random = new SplittableRandom(seed ^ 0xb6ed48393ac21077L);
        var candidates = new ArrayList<OrbitalCosmicScene.Point>();
        for (var point : scene.stars) {
            float distance = point.position().length();
            if (point.galaxy() >= 0 && point.tier() == 1 && distance > .32f * OrbitalCosmicScene.RADIUS
                    && distance < .84f * OrbitalCosmicScene.RADIUS) candidates.add(point);
        }
        var hosts = new HashSet<Integer>();
        var chosen = new ArrayList<OrbitalStellarBody>();
        var kinds = Kind.values();
        int existingKinds = Kind.BLUE_WHITE_MAIN_SEQUENCE.ordinal();
        for (int i = candidates.size(); i > 0 && chosen.size() < 2*kinds.length; i--) {
            int j = random.nextInt(i);
            var point = candidates.get(j);
            candidates.set(j, candidates.get(i-1));
            if (hosts.contains(point.galaxy()) || chosen.stream().anyMatch(star -> star.center.distanceSquared(point.position()) < 5.76f))
                continue;
            // Keep the existing hosts and add the cooler-blue point proxies after the established catalogue.
            boolean mainSequence = chosen.size() >= 2 * existingKinds;
            if (mainSequence && (point.color() & 255) < (point.color() >> 16 & 255)) continue;
            var host = scene.galaxies.get(point.galaxy());
            var offset = new Vector3f(point.position()).sub(host.center());
            float radial = offset.fma(-offset.dot(host.axis()), host.axis()).length() / host.radius();
            var kind = mainSequence ? Kind.BLUE_WHITE_MAIN_SEQUENCE : kinds[chosen.size() % existingKinds];
            chosen.add(new OrbitalStellarBody(new Vector3f(point.position()),
                    kind.nominalRadius * (.87f + .26f*random.nextFloat()), kind,
                    random.nextFloat() * 6.2831853f, host, radial));
            hosts.add(point.galaxy());
        }
        return List.copyOf(chosen);
    }

    Vector3f position(float seconds, Vector3f target) {
        target.set(center);
        if (host == null) return target;
        float speed = host.angularSpeed();
        float shear = ((float)Math.sin(clock(seconds, speed*.37f)) + .28f*(float)Math.sin(clock(seconds, speed*.63f)))
                * .43f/(.57f+orbitalRadius);
        var axis=host.axis();
        return target.sub(host.center()).rotateAxis(clock(seconds,speed)+shear,axis.x,axis.y,axis.z).add(host.center());
    }

    private static float clock(float seconds, float rate) {
        double turns = seconds*Math.floor(rate*18_000.0/(2*Math.PI)+.5)/18_000.0;
        return (float)(2*Math.PI*(turns-Math.floor(turns)));
    }
}
