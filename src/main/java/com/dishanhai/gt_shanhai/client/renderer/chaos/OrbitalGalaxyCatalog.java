// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Morphology;

/** Assigns stellar populations and disk properties after the spatial anchors are fixed. */
final class OrbitalGalaxyCatalog {
    private static final List<Morphology> COMMON = List.of(Morphology.SPIRAL, Morphology.BARRED,
            Morphology.ELLIPTICAL, Morphology.LENTICULAR, Morphology.IRREGULAR, Morphology.INTERACTING,
            Morphology.MULTI_ARM, Morphology.FLOCCULENT, Morphology.TIGHT_SPIRAL, Morphology.LOOSE_SPIRAL);
    private static final List<Morphology> FEATURED = List.of(Morphology.RING, Morphology.MERGER,
            Morphology.STARBURST, Morphology.ACTIVE_NUCLEUS);
    private static final List<Morphology> LANDMARKS = List.of(Morphology.INTERACTING, Morphology.RING, Morphology.MERGER);

    private OrbitalGalaxyCatalog() {}

    static void populate(long seed, ArrayList<OrbitalCosmicScene.Galaxy> galaxies, int primaries,
                         OrbitalMacroField macro, OrbitalUniverseProfile profile) {
        var random = new SplittableRandom(seed ^ 0x94780e20b972ad67L);
        var hosts = new ArrayList<Integer>();
        var dwarfs = new ArrayList<Integer>();
        for (int i = 1; i < primaries; i++) {
            float radius = galaxies.get(i).radius();
            if (radius >= .82f && radius <= 1.8f) hosts.add(i);
            else if (radius < .48f) dwarfs.add(i);
        }
        var featured = new Morphology[primaries];
        featured[0] = galaxies.getFirst().type();
        if (profile.tendency() == OrbitalUniverseProfile.Tendency.INTERWOVEN) {
            for (var type : COMMON) {
                if (type != featured[0]) assign(random, hosts, galaxies, featured, macro, type);
            }
            for (var type : FEATURED) assign(random, hosts, galaxies, featured, macro, type);
            if (!dwarfs.isEmpty()) featured[dwarfs.get(random.nextInt(dwarfs.size()))] = Morphology.DWARF;
        } else {
            var available = new ArrayList<>(FEATURED);
            int count = Math.min(available.size(), Math.round(profile.activity() * between(random, 1.4f, 2.8f)));
            for (int i = 0; i < count; i++) {
                var type = morphology(random, available, .65f, profile);
                assign(random, hosts, galaxies, featured, macro, type);
                available.remove(type);
            }
        }
        int landmark = landmark(random, galaxies, primaries, macro, profile);
        if (landmark >= 0) featured[landmark] = morphology(random, LANDMARKS, .83f, profile);

        for (int i = 0; i < galaxies.size(); i++) {
            var anchor = galaxies.get(i);
            var center = anchor.center();
            float richness = macro.richness(center.x, center.y, center.z);
            Morphology type = i < primaries ? featured[i] : null;
            if (type == null) {
                float dwarfChance = Math.clamp(.27f * profile.galaxyFavor(Morphology.DWARF)
                        * (1.15f - .42f * richness), .07f, .58f);
                type = anchor.radius() < .43f && random.nextFloat() < dwarfChance
                        ? Morphology.DWARF : morphology(random, COMMON, richness, profile);
            }
            galaxies.set(i, properties(anchor, type, random, macro, profile, richness, i == landmark));
        }
    }

    private static void assign(SplittableRandom random, ArrayList<Integer> hosts, List<OrbitalCosmicScene.Galaxy> galaxies,
                               Morphology[] featured, OrbitalMacroField macro, Morphology type) {
        if (hosts.isEmpty()) return;
        double total = 0;
        int selected = 0;
        for (int i = 0; i < hosts.size(); i++) {
            var host = galaxies.get(hosts.get(i));
            var p = host.center();
            double weight = host.radius() * (.30 + .70 * macro.richness(p.x, p.y, p.z));
            total += weight;
            if (random.nextDouble(total) < weight) selected = i;
        }
        featured[hosts.remove(selected)] = type;
    }

    private static Morphology morphology(SplittableRandom random, List<Morphology> types, float richness,
                                          OrbitalUniverseProfile profile) {
        Morphology selected = types.getFirst();
        double total = 0;
        for (var type : types) {
            double weight = profile.galaxyFavor(type) * switch (type) {
                case SPIRAL -> 2.5;
                case BARRED -> 2.0;
                case ELLIPTICAL -> .9 + 1.1 * richness;
                case LENTICULAR -> .65 + .52 * richness;
                case IRREGULAR -> 1.52 - .78 * richness;
                case INTERACTING -> .19 + .43 * richness;
                case MULTI_ARM -> .85 + .26 * richness;
                case FLOCCULENT -> 1.25 - .40 * richness;
                case TIGHT_SPIRAL, LOOSE_SPIRAL -> .86;
                case RING -> .76;
                case MERGER -> .53 + .52 * richness;
                case STARBURST -> .42 + .64 * richness;
                case ACTIVE_NUCLEUS -> .49 * profile.energeticChance();
                default -> throw new IllegalArgumentException("Unexpected sampled morphology: " + type);
            };
            total += weight;
            if (random.nextDouble(total) < weight) selected = type;
        }
        return selected;
    }

    private static int landmark(SplittableRandom random, List<OrbitalCosmicScene.Galaxy> galaxies, int primaries,
                                OrbitalMacroField macro, OrbitalUniverseProfile profile) {
        if (random.nextFloat() >= .054f * profile.energeticChance()) return -1;
        float best = 0;
        int selected = -1;
        for (int i = 1; i < primaries; i++) {
            var anchor = galaxies.get(i);
            var p = anchor.center();
            if (anchor.radius() <= 1.8f || p.length() + anchor.radius() * 1.32f >= OrbitalCosmicScene.RADIUS) continue;
            float appeal = anchor.radius() * macro.richness(p.x, p.y, p.z) * random.nextFloat();
            if (appeal > best) {
                best = appeal;
                selected = i;
            }
        }
        return selected;
    }

    private static OrbitalCosmicScene.Galaxy properties(OrbitalCosmicScene.Galaxy anchor, Morphology type,
            SplittableRandom random, OrbitalMacroField macro, OrbitalUniverseProfile profile,
            float richness, boolean landmark) {
        float thickness = anchor.thickness();
        float winding = anchor.winding();
        float dust = anchor.dust();
        float density = anchor.density();
        int arms = anchor.arms();
        int color = switch (type) {
            case SPIRAL -> choose(random, 0, 6, 8);
            case BARRED -> choose(random, 3, 8, 11);
            case ELLIPTICAL -> choose(random, 2, 3, 8);
            case LENTICULAR -> choose(random, 1, 3, 8);
            case IRREGULAR -> choose(random, 6, 9, 10);
            case INTERACTING -> choose(random, 6, 7, 9);
            case MULTI_ARM -> choose(random, 0, 6, 7);
            case FLOCCULENT -> choose(random, 4, 7, 10);
            case TIGHT_SPIRAL -> choose(random, 4, 7, 8);
            case LOOSE_SPIRAL -> choose(random, 6, 7, 10);
            case DWARF -> choose(random, 4, 8, 10);
            case RING -> choose(random, 6, 9, 11);
            case MERGER -> choose(random, 7, 9, 11);
            case STARBURST -> choose(random, 6, 9, 11);
            case ACTIVE_NUCLEUS -> choose(random, 6, 8, 10);
            default -> throw new IllegalArgumentException("Expected a galaxy morphology: " + type);
        };
        int tint = temperatureTint(macro.stellarColor(anchor.center(), OrbitalCosmicScene.palette(color)),
                profile.temperature());
        if (type != anchor.type()) {
            thickness = switch (type) {
                case ELLIPTICAL -> between(random, .42f, .71f);
                case LENTICULAR -> between(random, .14f, .21f);
                case IRREGULAR, INTERACTING -> between(random, .18f, .33f);
                default -> between(random, .07f, .16f);
            };
            if (type == Morphology.SPIRAL) arms = 2;
        }
        switch (type) {
            case TIGHT_SPIRAL -> {
                arms = 2;
                winding = between(random, 4.8f, 6.5f);
                thickness = between(random, .075f, .105f);
                dust = between(random, .53f, .77f);
            }
            case LOOSE_SPIRAL -> {
                arms = 2;
                winding = between(random, .9f, 1.5f);
                thickness = between(random, .08f, .13f);
            }
            case DWARF -> {
                thickness = between(random, .24f, .42f);
                dust *= .47f;
                density *= .65f;
            }
            case RING -> {
                thickness = between(random, .09f, .14f);
                density *= .87f;
            }
            case MERGER -> {
                thickness = between(random, .25f, .31f);
                dust = between(random, .43f, .63f);
            }
            case STARBURST -> {
                thickness = between(random, .14f, .21f);
                winding = between(random, 2.2f, 3.6f);
                arms = 3;
                dust = between(random, .67f, .9f);
                density *= 1.2f;
            }
            case ACTIVE_NUCLEUS -> {
                thickness = between(random, .12f, .18f);
                arms = 2;
                dust = between(random, .45f, .65f);
            }
            default -> { }
        }
        float radius = type == Morphology.DWARF ? Math.min(.54f, anchor.radius()) : anchor.radius();
        float luminosity = anchor.luminosity();
        float disturbance = anchor.disturbance();
        if (landmark) {
            radius *= between(random, 1.17f, 1.28f);
            luminosity *= 1.14f;
            disturbance *= 1.58f;
        }
        dust = Math.clamp(dust * profile.dustDensity() * (.78f + .42f * richness), 0f, .94f);
        return new OrbitalCosmicScene.Galaxy(anchor.center(), anchor.orientation(), anchor.axis(), type, radius,
                thickness, arms, winding, luminosity, dust, density, tint, anchor.angularSpeed(), disturbance);
    }

    static int temperatureTint(int color, float temperature) {
        int red = Math.min(255, Math.round((color >>> 16 & 255) * (1 + .20f * temperature)));
        int green = Math.round((color >>> 8 & 255) * (1 - .045f * Math.abs(temperature)));
        int blue = Math.min(255, Math.round((color & 255) * (1 - .32f * temperature)));
        return red << 16 | green << 8 | blue;
    }

    private static int choose(SplittableRandom random, int first, int second, int third) {
        return switch (random.nextInt(3)) { case 0 -> first; case 1 -> second; default -> third; };
    }

    private static float between(SplittableRandom random, float min, float max) {
        return min + random.nextFloat() * (max - min);
    }
}
