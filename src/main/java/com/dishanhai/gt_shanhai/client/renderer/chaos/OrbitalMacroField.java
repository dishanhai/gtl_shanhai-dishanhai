// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/** Seeded large-scale composition shared by matter and stellar populations in the pocket. */
final class OrbitalMacroField {
    private record HubSite(float x, float y, float z, float reach, float density, int color) {}

    // Offset concentrations give the superclusters crowded and open directions at every depth.
    private static final HubSite[] HUB_SITES = {
            new HubSite(11, 9, -5.8f, 9.5f, .93f, 0xbad2ff),
            new HubSite(13.4f, 6.9f, 1.8f, 8.7f, .84f, 0xf6c487),
            new HubSite(5.4f, 12.4f, 9.5f, 10.7f, .91f, 0x7cadff),
            new HubSite(-2.8f, -1.5f, 1.7f, 8.1f, .76f, 0xba99ef),
            new HubSite(-12, -7.5f, 7.3f, 9.4f, .89f, 0xefb77c),
            new HubSite(-15, -4.7f, .7f, 7.8f, .81f, 0xd4d6dc),
            new HubSite(3.3f, -8.2f, -5.5f, 9.9f, .86f, 0xf09bbe),
            new HubSite(3.7f, -9.2f, -13.4f, 8.5f, .93f, 0x8eccff)
    };

    private record CavitySite(float x, float y, float z, float major, float middle, float minor) {}

    private static final CavitySite[] CAVITY_SITES = {
            new CavitySite(0, 4, -10, 12.1f, 8.5f, 6.6f),
            new CavitySite(-11, 4, -3, 12.4f, 8.2f, 5.9f),
            new CavitySite(11, -6, 6, 10.3f, 8.4f, 6.5f),
            new CavitySite(-6, -9, -10, 11.2f, 7.6f, 6.1f),
            new CavitySite(0, 1, 12, 9.6f, 7.8f, 6.2f)
    };

    private static final float[] LINEAR_SRGB = new float[256];

    static {
        for (int i = 0; i < LINEAR_SRGB.length; i++) {
            float srgb = i / 255f;
            LINEAR_SRGB[i] = srgb <= .04045f ? srgb / 12.92f : (float) Math.pow((srgb + .055f) / 1.055f, 2.4);
        }
    }

    private record Hub(Vector3f center, float inverseReachSquared, float density, float red, float green, float blue) {
        float influence(float x, float y, float z) {
            return density * ease(1 - center.distanceSquared(x, y, z) * inverseReachSquared);
        }
    }

    private record Cavity(Vector3f center, Vector3f bounds, Vector3f major, Vector3f middle, Vector3f minor,
                          float taper, float floor) {
        static Cavity create(Vector3f center, Quaternionf rotation, float a, float b, float c,
                             float taper, float floor) {
            var major = rotation.transform(new Vector3f(1, 0, 0));
            var middle = rotation.transform(new Vector3f(0, 1, 0));
            var minor = rotation.transform(new Vector3f(0, 0, 1));
            float section = 1 + 1.1f * Math.abs(taper);
            var bounds = new Vector3f(
                    extent(a * major.x, b * middle.x * section, c * minor.x * section),
                    extent(a * major.y, b * middle.y * section, c * minor.y * section),
                    extent(a * major.z, b * middle.z * section, c * minor.z * section));
            return new Cavity(center, bounds, major.div(a), middle.div(b), minor.div(c), taper, floor);
        }

        private static float extent(float a, float b, float c) {
            return 1.1f * (float) Math.sqrt(a * a + b * b + c * c);
        }

        float distance(float x, float y, float z) {
            float dx = x - center.x, dy = y - center.y, dz = z - center.z;
            if (Math.abs(dx) >= bounds.x || Math.abs(dy) >= bounds.y || Math.abs(dz) >= bounds.z) return 2;
            float u = major.dot(dx, dy, dz);
            if (Math.abs(u) >= 1.1f) return 2;
            float v = middle.dot(dx, dy, dz), w = minor.dot(dx, dy, dz);
            float section = 1 + taper * u;
            return u * u + (v * v + w * w) / (section * section);
        }

        float transmission(float x, float y, float z) {
            return floor + (1 - floor) * ease((distance(x, y, z) - .38f) / .62f);
        }

        OrbitalCosmicScene.Cloud outerBounds() {
            return new OrbitalCosmicScene.Cloud(new Vector3f(center), new Vector3f(bounds), 1);
        }
    }

    private final Hub[] hubs = new Hub[HUB_SITES.length];
    private final Cavity[] cavities = new Cavity[CAVITY_SITES.length];
    private final float backgroundRichness, spectrumMix;
    private final float spectrumRed, spectrumGreen, spectrumBlue;

    OrbitalMacroField(long seed) {
        this(seed, OrbitalUniverseProfile.fromSeed(seed));
    }

    OrbitalMacroField(long seed, OrbitalUniverseProfile profile) {
        var random = new SplittableRandom(seed ^ 0x795bdfb22d37380fL);
        var frame = rotation(random);
        backgroundRichness = .16f * profile.matterDensity();
        float temperature = profile.temperature();
        var tendency = profile.tendency();
        int spectrum = switch (tendency) {
            case BLUE -> 0x80aaff;
            case GOLDEN -> 0xffc275;
            case VIOLET -> 0xba78f5;
            case ENERGETIC -> 0xff947c;
            case QUIET -> 0xa8b9d4;
            case INTERWOVEN -> temperature < 0 ? 0xa6c2f4 : 0xffd9a5;
        };
        spectrumMix = switch (tendency) {
            case BLUE, GOLDEN -> .12f + .21f * Math.abs(temperature);
            case VIOLET -> .15f + .36f * (profile.nebulaFormation() - 1);
            case ENERGETIC -> .12f + .39f * (profile.activity() - 1);
            case QUIET -> .11f + .2f * (1 - profile.matterDensity());
            case INTERWOVEN -> .12f * Math.abs(temperature);
        };
        spectrumRed = LINEAR_SRGB[spectrum >>> 16] * spectrumMix;
        spectrumGreen = LINEAR_SRGB[spectrum >>> 8 & 255] * spectrumMix;
        spectrumBlue = LINEAR_SRGB[spectrum & 255] * spectrumMix;
        float hubDensity = .5f + .5f * profile.matterDensity();
        for (int i = 0; i < hubs.length; i++) {
            var site = HUB_SITES[i];
            float jitter = i == 3 ? .8f : tendency == OrbitalUniverseProfile.Tendency.INTERWOVEN ? 1.65f : 3.2f;
            var source = hubShape(site, profile);
            var center = position(frame, random, source.x, source.y, source.z, jitter);
            float limit = OrbitalCosmicScene.RADIUS * .84f;
            if (center.lengthSquared() > limit * limit) center.normalize(limit);
            float reach = site.reach * between(random, .86f, 1.16f) * profile.clusterScale();
            float density = Math.min(1, site.density * between(random, .93f, 1.05f) * hubDensity);
            int color = site.color;
            hubs[i] = new Hub(center, 1 / (reach * reach), density,
                    LINEAR_SRGB[color >>> 16], LINEAR_SRGB[color >>> 8 & 255], LINEAR_SRGB[color & 255]);
        }
        float voidScale = profile.voidScale();
        int attempts = voidScale > 1.1f ? 32 : 18;
        for (int i = 0; i < cavities.length; i++) {
            var site = CAVITY_SITES[i];
            Cavity best = null;
            float bestScore = -1;
            for (int attempt = 0; attempt < attempts; attempt++) {
                var center = position(frame, random, site.x, site.y, site.z, 2.35f);
                // Give larger cavities room to reorient, then ease toward the base size when they reach a hub.
                float size = voidScale + (1 - voidScale) * Math.max(0, attempt - 17) / 14;
                var candidate = Cavity.create(center, rotation(random),
                        site.major * between(random, .91f, 1.1f) * size, site.middle * between(random, .91f, 1.1f) * size,
                        site.minor * between(random, .91f, 1.1f) * size, between(random, -.28f, -.13f),
                        between(random, .018f, .046f));
                float clearance = 1;
                for (Hub hub : hubs) {
                    var at = hub.center;
                    clearance = Math.min(clearance, candidate.transmission(at.x, at.y, at.z));
                }
                for (int before = 0; before < i; before++) {
                    clearance = Math.min(clearance, cavities[before].transmission(center.x, center.y, center.z));
                }
                if (clearance > bestScore) {
                    best = candidate;
                    bestScore = clearance;
                }
                if (clearance >= .99f) break;
            }
            cavities[i] = best;
        }
    }

    private static Vector3f hubShape(HubSite site, OrbitalUniverseProfile profile) {
        float x = site.x, y = site.y, z = site.z;
        float spacing = profile.clusterScale();
        return switch (profile.tendency()) {
            case BLUE -> new Vector3f(x * 1.06f, .60f * y + .32f * z, z);
            case GOLDEN -> new Vector3f(x / spacing, .73f * y - .23f * x, z * spacing);
            case VIOLET -> new Vector3f(.79f * x + .32f * z, y, z - .28f * y + .023f * x * x);
            case ENERGETIC -> new Vector3f(x, .85f * y - .23f * x + .29f * z, z - .30f * y);
            case QUIET -> new Vector3f(x * 1.09f, y, z * 1.08f);
            case INTERWOVEN -> new Vector3f(x, y, z);
        };
    }

    List<Vector3f> roots() {
        return Arrays.stream(hubs).map(hub -> new Vector3f(hub.center)).toList();
    }

    List<OrbitalCosmicScene.Cloud> voids() {
        return Arrays.stream(cavities).map(Cavity::outerBounds).toList();
    }

    /** Remaining matter fraction, with a sparse residual population in the deepest regions. */
    float voidWeight(float x, float y, float z) {
        float transmission = 1;
        for (Cavity cavity : cavities) transmission = Math.min(transmission, cavity.transmission(x, y, z));
        return transmission;
    }

    /** Local boost for pre-existing matter where a cavity opens onto a wall. */
    float voidRim(float x, float y, float z) {
        float rim = 0;
        for (Cavity cavity : cavities) {
            float distance = cavity.distance(x, y, z);
            rim = Math.max(rim, ease((distance - .62f) / .24f) * ease((1.21f - distance) / .35f));
        }
        return rim;
    }

    float richness(float x, float y, float z) {
        float quiet = 1;
        for (Hub hub : hubs) quiet *= 1 - hub.influence(x, y, z);
        return (1 - (1 - backgroundRichness) * quiet) * (.12f + .88f * voidWeight(x, y, z));
    }

    int stellarColor(Vector3f at, int fallback) {
        float red = 0, green = 0, blue = 0, total = 0;
        for (Hub hub : hubs) {
            float influence = hub.influence(at.x, at.y, at.z);
            float weight = influence * influence;
            red += hub.red * weight;
            green += hub.green * weight;
            blue += hub.blue * weight;
            total += weight;
        }
        float tint = total > 0 ? Math.min(.76f / total, .9f) * voidWeight(at.x, at.y, at.z) : 0;
        float original = 1 - total * tint;
        return srgb((red * tint + LINEAR_SRGB[fallback >>> 16 & 255] * original) * (1 - spectrumMix) + spectrumRed) << 16
                | srgb((green * tint + LINEAR_SRGB[fallback >>> 8 & 255] * original) * (1 - spectrumMix) + spectrumGreen) << 8
                | srgb((blue * tint + LINEAR_SRGB[fallback & 255] * original) * (1 - spectrumMix) + spectrumBlue);
    }

    private static Vector3f position(Quaternionf frame, SplittableRandom random, float x, float y, float z, float jitter) {
        return frame.transform(new Vector3f(x + between(random, -jitter, jitter),
                y + between(random, -jitter, jitter), z + between(random, -jitter, jitter)));
    }

    private static Quaternionf rotation(SplittableRandom random) {
        double a = random.nextDouble(), b = 2 * Math.PI * random.nextDouble(), c = 2 * Math.PI * random.nextDouble();
        double u = Math.sqrt(1 - a), v = Math.sqrt(a);
        return new Quaternionf((float) (u * Math.sin(b)), (float) (u * Math.cos(b)),
                (float) (v * Math.sin(c)), (float) (v * Math.cos(c)));
    }

    private static float between(SplittableRandom random, float min, float max) {
        return min + (max - min) * random.nextFloat();
    }

    private static float ease(float t) {
        t = Math.clamp(t, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private static int srgb(float linear) {
        float value = linear <= .0031308f ? linear * 12.92f : 1.055f * (float) Math.pow(linear, 1 / 2.4) - .055f;
        return Math.round(value * 255);
    }
}
