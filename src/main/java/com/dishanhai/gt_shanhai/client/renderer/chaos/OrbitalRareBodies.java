// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Galaxy;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Morphology;

/** Seeds a small population in existing galaxy environments. */
final class OrbitalRareBodies {
    private static final long SALT = 0x8d58ac26afe12e47L;
    private static final double TAU = Math.PI * 2;

    private OrbitalRareBodies() {}

    static List<Galaxy> generate(long seed, List<Galaxy> galaxies, int primaryCount,
                                 OrbitalUniverseProfile profile, OrbitalMacroField macro) {
        var random = new SplittableRandom(seed ^ SALT);
        var hosts = new ArrayList<>(galaxies.subList(0, primaryCount));
        float richness = 0;
        int sites = 0;
        for (var host : hosts) {
            if (host.radius() < .85f || host.center().length() > OrbitalCosmicScene.RADIUS * .86f) continue;
            var p = host.center();
            richness += macro.richness(p.x, p.y, p.z);
            sites++;
        }
        richness = sites == 0 ? 0 : richness / sites;
        float activity = profile.energeticChance() * (.54f + .76f * richness);
        int count = 1;
        for (int slot = 1; slot < profile.rareBudget(); slot++) {
            if (random.nextFloat() < .33f + .27f * richness + .19f * profile.activity()) count++;
        }
        var population = new ArrayList<>(List.of(Morphology.PLANETARY_NEBULA, Morphology.SUPERNOVA_REMNANT));
        if (random.nextFloat() < .52f * activity) population.add(Morphology.BLACK_HOLE);
        if (random.nextFloat() < .40f * activity) population.add(Morphology.PULSAR);
        if (random.nextFloat() < .43f * activity) {
            // The quieter massive hole and the jetting nucleus share a slot.
            population.add(random.nextFloat() < .32f * activity
                    ? Morphology.QUASAR : Morphology.SUPERMASSIVE_BLACK_HOLE);
        }
        var bodies = new ArrayList<Galaxy>(count);
        boolean largeLandmark = random.nextFloat() < .12f * activity;
        while (bodies.size() < count && !population.isEmpty()) {
            Morphology type = population.remove(random.nextInt(population.size()));
            var host = selectHost(random, hosts, type, macro);
            if (host == null) continue;
            boolean landmark = largeLandmark && host.radius() >= 1.4f
                    && (nuclear(type) || type == Morphology.SUPERNOVA_REMNANT);
            bodies.add(body(random.nextLong(), host, type, profile, landmark));
            largeLandmark &= !landmark;
            hosts.remove(host);
        }
        return List.copyOf(bodies);
    }

    private static Galaxy selectHost(SplittableRandom random, List<Galaxy> hosts, Morphology type,
                                     OrbitalMacroField macro) {
        boolean central = nuclear(type);
        Galaxy selected = null;
        double total = 0;
        for (var host : hosts) {
            var center = host.center();
            float distance = center.length();
            if (distance > OrbitalCosmicScene.RADIUS * .86f || host.radius() < (central ? 1.20f : .62f)) continue;
            if ((type == Morphology.QUASAR || type == Morphology.PULSAR || type == Morphology.SUPERNOVA_REMNANT)
                    && (host.type() == Morphology.ELLIPTICAL || host.type() == Morphology.LENTICULAR)) continue;
            // Give the inner structures more opportunities to host bodies approachable from the core.
            double inward = 1 - distance / OrbitalCosmicScene.RADIUS;
            float richness = macro.richness(center.x, center.y, center.z);
            double weight = host.radius() * (1 + 4 * inward * inward) * (.33 + .67 * richness);
            if (type == Morphology.QUASAR && host.type() == Morphology.ACTIVE_NUCLEUS) weight *= 2.5;
            total += weight;
            if (random.nextDouble(total) < weight) selected = host;
        }
        return selected;
    }

    private static Galaxy body(long seed, Galaxy host, Morphology type, OrbitalUniverseProfile profile, boolean landmark) {
        var random = new SplittableRandom(seed ^ SALT);
        var center = new Vector3f(host.center());
        var orientation = new Quaternionf(host.orientation());
        if (nuclear(type)) {
            // Jets and accretion disks can be tilted relative to the host's principal axis.
            orientation.rotateY(angle(random)).rotateX(random.nextFloat(-.46f, .46f));
        } else {
            float azimuth = angle(random);
            float orbit = random.nextFloat(.38f, .81f) * host.radius();
            var offset = new Vector3f(orbit * (float) Math.cos(azimuth),
                    random.nextFloat(-.18f, .18f) * host.radius(), orbit * (float) Math.sin(azimuth));
            center.add(host.orientation().transform(offset));
            orientation.rotateXYZ(angle(random), angle(random), angle(random));
        }

        float radius;
        float thickness;
        float luminosity;
        int color;
        switch (type) {
            case BLACK_HOLE -> { radius = .53f; thickness = .15f; luminosity = .92f; color = 8; }
            case SUPERMASSIVE_BLACK_HOLE -> { radius = .76f; thickness = .23f; luminosity = 1.04f; color = 8; }
            case QUASAR -> { radius = .81f; thickness = .30f; luminosity = 1.12f; color = 6; }
            case PULSAR -> { radius = .43f; thickness = .23f; luminosity = 1.00f; color = 7; }
            case SUPERNOVA_REMNANT -> { radius = .68f; thickness = .74f; luminosity = .90f; color = 11; }
            case PLANETARY_NEBULA -> { radius = .50f; thickness = .56f; luminosity = .91f; color = 10; }
            default -> throw new IllegalArgumentException("No rare body morphology for " + type);
        }
        radius = landmark ? Math.min(radius * random.nextFloat(1.37f, 1.62f), host.radius() * .72f)
                : Math.min(radius * random.nextFloat(.83f, 1.16f), host.radius() * .57f);
        if (landmark) luminosity *= 1.18f;
        float outerLimit = OrbitalCosmicScene.RADIUS - radius * 1.32f;
        if (center.lengthSquared() > outerLimit * outerLimit) center.normalize(outerLimit);
        int tint = OrbitalGalaxyCatalog.temperatureTint(OrbitalCosmicScene.palette(color), profile.temperature() * .45f);
        return new Galaxy(center, orientation, orientation.transform(new Vector3f(0, 1, 0)), type, radius,
                thickness, 0, 0, luminosity * random.nextFloat(.88f, 1.08f), 0, 0, tint,
                random.nextFloat(.032f, .075f) * (random.nextBoolean() ? 1 : -1), 0);
    }

    private static boolean nuclear(Morphology type) {
        return type == Morphology.QUASAR || type == Morphology.SUPERMASSIVE_BLACK_HOLE;
    }

    private static float angle(SplittableRandom random) {
        return (float) (random.nextDouble() * TAU);
    }
}
