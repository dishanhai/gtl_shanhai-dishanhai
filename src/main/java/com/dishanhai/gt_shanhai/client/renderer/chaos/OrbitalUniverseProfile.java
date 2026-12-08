// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.SplittableRandom;

/** Stable scene parameters derived from all bits of the persisted station seed. */
record OrbitalUniverseProfile(Tendency tendency, float matterDensity, float galaxyFormation, float clusterScale,
                              float filamentDensity, float voidScale, float nebulaFormation, float energeticChance,
                              float temperature, float dustDensity, float activity, float scaleMapping, int rareBudget) {
    enum Tendency { BLUE, GOLDEN, VIOLET, ENERGETIC, QUIET, INTERWOVEN }

    private static final long SALT = 0x5d04a76bcfe321b3L;

    static OrbitalUniverseProfile fromSeed(long seed) {
        var random = new SplittableRandom(seed ^ SALT);
        Tendency tendency = select(random.nextFloat());
        var target = switch (tendency) {
            case BLUE -> new OrbitalUniverseProfile(tendency, .99f, 1.18f, .95f, 1.05f, .91f,
                    1.27f, 1.12f, -.83f, .86f, 1.13f, 1.04f, 3);
            case GOLDEN -> new OrbitalUniverseProfile(tendency, 1.05f, .88f, 1.18f, 1.03f, 1.08f,
                    .82f, .73f, .83f, 1.26f, .77f, 1.14f, 2);
            case VIOLET -> new OrbitalUniverseProfile(tendency, 1.10f, 1.04f, 1.06f, 1.18f, .94f,
                    1.30f, 1.15f, -.19f, 1.24f, 1.10f, .94f, 3);
            case ENERGETIC -> new OrbitalUniverseProfile(tendency, 1.19f, 1.22f, 1.14f, 1.22f, .83f,
                    1.17f, 1.58f, .47f, 1.02f, 1.38f, 1.20f, 5);
            case QUIET -> new OrbitalUniverseProfile(tendency, .74f, .75f, .80f, .72f, 1.285f,
                    .63f, .43f, -.14f, .73f, .62f, .83f, 1);
            case INTERWOVEN -> new OrbitalUniverseProfile(tendency, 1, 1, 1, 1, 1, 1, 1, 0, 1, 1, 1, 3);
        };

        // A common amplitude keeps traits correlated as the individual values vary within a tendency.
        float amplitude = random.nextFloat(.75f, 1);
        float heat = target.temperature * amplitude + random.nextFloat(-.022f, .022f);
        int budget = Math.clamp(Math.round(3 + (target.rareBudget - 3) * amplitude + random.nextFloat(-.65f, .65f)), 1, 5);
        return new OrbitalUniverseProfile(tendency,
                vary(random, target.matterDensity, amplitude), vary(random, target.galaxyFormation, amplitude),
                vary(random, target.clusterScale, amplitude), vary(random, target.filamentDensity, amplitude),
                vary(random, target.voidScale, amplitude), vary(random, target.nebulaFormation, amplitude),
                vary(random, target.energeticChance, amplitude), heat, vary(random, target.dustDensity, amplitude),
                vary(random, target.activity, amplitude), vary(random, target.scaleMapping, amplitude), budget);
    }

    private static Tendency select(float fraction) {
        if (fraction < .29f) return Tendency.INTERWOVEN;
        if (fraction < .45f) return Tendency.BLUE;
        if (fraction < .585f) return Tendency.GOLDEN;
        if (fraction < .73f) return Tendency.VIOLET;
        if (fraction < .87f) return Tendency.ENERGETIC;
        return Tendency.QUIET;
    }

    private static float vary(SplittableRandom random, float target, float amplitude) {
        return 1 + (target - 1) * amplitude + random.nextFloat(-.014f, .014f);
    }

    float nebulaFavor(OrbitalNebulae.Kind kind) {
        float dust = dustDensity - 1, gas = nebulaFormation - 1, motion = activity - 1;
        float bias = switch (kind) {
            case EMISSION -> .63f * gas + .62f * motion;
            case REFLECTION -> -.54f * temperature + .49f * gas;
            case DARK -> 1.15f * dust - .37f * motion;
            case NURSERY -> 1.08f * (galaxyFormation - 1) + .82f * gas;
            case PLANETARY -> .29f * temperature - .47f * motion;
            case SUPERNOVA -> .86f * (energeticChance - 1) + .35f * motion;
            case MOLECULAR -> .91f * dust + .58f * gas;
            case DIFFUSE -> .74f * gas + (tendency == Tendency.VIOLET ? .34f : 0);
            case INTERGALACTIC -> .95f * (filamentDensity - 1) + .27f * (matterDensity - 1);
        };
        return Math.clamp(1 + bias, .40f, 1.65f);
    }

    float galaxyFavor(OrbitalCosmicScene.Morphology type) {
        float formation = galaxyFormation - 1, motion = activity - 1, energy = energeticChance - 1;
        float bias = switch (type) {
            case SPIRAL, BARRED, TIGHT_SPIRAL -> .76f * formation - .22f * temperature;
            case MULTI_ARM, FLOCCULENT, LOOSE_SPIRAL -> -.33f * temperature + .56f * (filamentDensity - 1);
            case ELLIPTICAL, LENTICULAR -> .47f * temperature - .85f * motion;
            case IRREGULAR, INTERACTING, RING, MERGER -> .76f * motion + .35f * formation;
            case DWARF -> .70f * (1 - matterDensity) - .18f * motion;
            case STARBURST, ACTIVE_NUCLEUS -> .74f * motion + .56f * energy;
            case SUPERMASSIVE_BLACK_HOLE, QUASAR, PULSAR, SUPERNOVA_REMNANT -> .76f * energy;
            case BLACK_HOLE, PLANETARY_NEBULA -> .19f * energy;
        };
        return Math.clamp(1 + bias, .40f, 1.65f);
    }
}
