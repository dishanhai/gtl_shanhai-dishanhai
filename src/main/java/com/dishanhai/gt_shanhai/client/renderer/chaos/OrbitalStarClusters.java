// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Galaxy;
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Point;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/** Resolved stellar populations in the same material coordinates as their host disks and halos. */
final class OrbitalStarClusters {
    private static final float TAU = (float) (2 * Math.PI);
    private static final float GOLDEN_ANGLE = 2.399963f;
    private static final float BOUNDARY = OrbitalCosmicScene.RADIUS * .964f;
    private static final int[] TEMPERATURES = {3200, 4600, 6500, 9500, 16000, 32000};
    private static final int[] COLORS = {0xffaa70, 0xffd0a5, 0xfff4e8, 0xd4e4ff, 0xa5c6ff, 0x83adff};

    enum Kind {
        GLOBULAR(80, .13f, .18f),
        OPEN(44, .13f, .20f),
        ASSOCIATION(40, .20f, .28f),
        COMPACT(60, .055f, .092f),
        NURSERY(44, .16f, .24f);

        private final int members;
        private final float minRadius, maxRadius;

        Kind(int members, float minRadius, float maxRadius) {
            this.members = members;
            this.minRadius = minRadius;
            this.maxRadius = maxRadius;
        }
    }

    record Cluster(Kind kind, int galaxy, Vector3f center, float radius, int members) {
        Cluster {
            center = new Vector3f(center);
        }

        @Override
        public Vector3f center() {
            return new Vector3f(center);
        }
    }

    private OrbitalStarClusters() {}

    static List<Cluster> populate(long seed, List<Galaxy> galaxies, int primaryCount, ArrayList<Point> points) {
        var random = new SplittableRandom(seed ^ 0xd27dd6d90bd24599L);
        var clusters = new ArrayList<Cluster>();
        int[] hosts = new int[primaryCount];
        for (int pass = 0; pass < 2; pass++) {
            boolean featured = pass == 0;
            for (Kind kind : Kind.values()) {
                Cluster cluster = place(random.split(), kind, galaxies, hosts, clusters, featured);
                if (cluster == null) continue;
                clusters.add(cluster);
                hosts[cluster.galaxy]++;
                addMembers(random.split(), cluster, galaxies.get(cluster.galaxy), points);
            }
        }
        return List.copyOf(clusters);
    }

    private static Cluster place(SplittableRandom random, Kind kind, List<Galaxy> galaxies, int[] hosts,
                                 List<Cluster> clusters, boolean featured) {
        Cluster best = null;
        float bestScore = 0;
        int members = kind.members + random.nextInt(9);
        for (int i = 0; i < hosts.length; i++) {
            Galaxy host = galaxies.get(i);
            if (host.radius() < (featured ? 1.8f : .79f)) continue;
            float suitability = suitability(kind, host);
            if (suitability == 0) continue;
            float radius = host.radius() * between(random, kind.minRadius, kind.maxRadius);
            float preference = suitability * (.55f + .45f * host.luminosity()) / (1 + hosts[i] * 1.25f);
            preference *= featured ? between(random, .94f, 1.06f) : between(random, .54f, 1.76f);
            float hostHeight = host.center().dot(host.axis());
            float hostPlanar = (float) Math.sqrt(Math.max(0, host.center().lengthSquared() - hostHeight * hostHeight));
            for (int attempt = 0; attempt < (featured ? 4 : 2); attempt++) {
                var local = anchor(random, kind, host, i);
                // The furthest point of the orbit occurs when the host and cluster's planar offsets align.
                double farthest = Math.hypot(hostPlanar + Math.hypot(local.x, local.z), hostHeight + local.y);
                if (farthest + radius >= BOUNDARY) continue;
                var center = host.orientation().transform(local).add(host.center());
                float score = preference * radius / (5 + center.length());
                if (score > bestScore && hasRoom(center, radius, clusters)) {
                    best = new Cluster(kind, i, center, radius, members);
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private static float suitability(Kind kind, Galaxy host) {
        return switch (host.type()) {
            case ELLIPTICAL -> switch (kind) {
                case GLOBULAR -> 1.55f;
                case COMPACT -> 1.12f;
                default -> 0;
            };
            case LENTICULAR -> switch (kind) {
                case GLOBULAR, COMPACT -> 1.25f;
                case OPEN -> .55f;
                default -> 0;
            };
            case INTERACTING, IRREGULAR -> switch (kind) {
                case ASSOCIATION, COMPACT, NURSERY -> 1.18f + .28f * host.dust();
                default -> .90f;
            };
            default -> switch (kind) {
                case OPEN -> 1.30f;
                case ASSOCIATION, NURSERY -> .88f + .45f * host.dust();
                default -> 1;
            };
        };
    }

    private static Vector3f anchor(SplittableRandom random, Kind kind, Galaxy host, int galaxy) {
        float radial = switch (kind) {
            case GLOBULAR -> between(random, .42f, .78f);
            case OPEN -> between(random, .45f, .76f);
            case ASSOCIATION -> between(random, .59f, .81f);
            case COMPACT -> between(random, .30f, .57f);
            case NURSERY -> between(random, .51f, .73f);
        };
        float theta = between(random, 0, TAU);
        float height = between(random, -.23f, .23f) * host.thickness();
        if (kind == Kind.GLOBULAR) {
            height = between(random, .29f, .50f) * (random.nextBoolean() ? 1 : -1);
        } else {
            switch (host.type()) {
                case SPIRAL, BARRED, INTERACTING, MULTI_ARM, FLOCCULENT -> {
                    theta = random.nextInt(host.arms()) * TAU / host.arms()
                            + host.winding() * (float) Math.log1p(3 * radial) - galaxy * GOLDEN_ANGLE
                            + between(random, -.12f, .12f);
                    height += host.disturbance() * Math.max(0, radial - .39f) * (float) Math.sin(theta + .9f) * .32f;
                }
                default -> { }
            }
        }
        float x = radial * (float) Math.cos(theta);
        float z = radial * (float) Math.sin(theta);
        if (host.type() == OrbitalCosmicScene.Morphology.ELLIPTICAL) z *= .74f;
        return new Vector3f(x, height, z).mul(host.radius());
    }

    private static boolean hasRoom(Vector3f center, float radius, List<Cluster> clusters) {
        for (Cluster other : clusters) {
            float separation = radius + other.radius;
            if (center.distanceSquared(other.center) < separation * separation) return false;
        }
        return true;
    }

    private static void addMembers(SplittableRandom random, Cluster cluster, Galaxy host, ArrayList<Point> points) {
        float youth = switch (cluster.kind) {
            case GLOBULAR -> .045f;
            case OPEN -> between(random, .32f, .58f);
            case ASSOCIATION -> between(random, .70f, .92f);
            case COMPACT -> between(random, .16f, .42f);
            case NURSERY -> between(random, .84f, .98f);
        };
        float dust = switch (cluster.kind) {
            case GLOBULAR -> 0;
            case NURSERY -> host.dust();
            default -> host.dust() * .24f;
        };
        float yaw = between(random, 0, TAU);
        for (int i = 0; i < cluster.members; i++) {
            Vector3f offset = offset(random, cluster.kind);
            float central = 1 - offset.length();
            boolean giant = random.nextFloat() < (1 - youth) * .13f;
            boolean hot = !giant && random.nextFloat() < youth * (.24f + .64f * central);
            float temperature = giant ? between(random, 3450, 4850) : hot ? between(random, 8300, 30000)
                    : between(random, 3800, 6900) + youth * 750;
            float size = host.radius() * between(random, .008f, .017f) * (giant || hot ? 1.4f : 1);
            float opacity = between(random, .16f, .40f) * (.64f + .36f * host.luminosity());
            opacity *= (giant || hot ? 1.45f : 1) * (1 - dust * between(random, .10f, .42f));
            int tier = i < 2 ? 0 : i < 8 ? 1 : 2 + i % 3;
            Vector3f p = host.orientation().transform(offset.rotateY(yaw).mul(cluster.radius)).add(cluster.center);
            points.add(new Point(p, temperatureColor(temperature * (1 - dust * .12f)), opacity, size, cluster.galaxy, tier, true));
        }
    }

    private static Vector3f offset(SplittableRandom random, Kind kind) {
        // Radial exponents put more members in the core than a uniform volume would.
        return switch (kind) {
            case GLOBULAR -> sphere(random, 1.70f);
            case OPEN -> sphere(random, .66f).mul(1, .57f, .82f);
            case ASSOCIATION -> {
                int knot = random.nextInt(4);
                yield sphere(random, .57f).mul(.43f, .25f, .44f)
                        .add((knot - 1.5f) * .34f, .10f * (knot % 2), knot % 2 == 0 ? -.21f : .13f);
            }
            case COMPACT -> sphere(random, 1.25f).mul(1, .67f, .81f);
            case NURSERY -> {
                boolean core = random.nextFloat() < .70f;
                yield sphere(random, core ? 1.24f : .49f).mul(.57f, .56f, .46f)
                        .add(core ? .18f : -.34f, core ? .04f : -.07f, core ? -.09f : .23f);
            }
        };
    }

    private static Vector3f sphere(SplittableRandom random, float exponent) {
        float y = between(random, -1, 1);
        float angle = between(random, 0, TAU);
        float planar = (float) Math.sqrt(1 - y * y);
        return new Vector3f(planar * (float) Math.cos(angle), y, planar * (float) Math.sin(angle))
                .mul((float) Math.pow(random.nextFloat(), exponent));
    }

    private static int temperatureColor(float temperature) {
        int band = 0;
        while (band + 2 < TEMPERATURES.length && temperature > TEMPERATURES[band + 1]) band++;
        float blend = Math.clamp((temperature - TEMPERATURES[band]) / (TEMPERATURES[band + 1] - TEMPERATURES[band]), 0, 1);
        int cool = COLORS[band], hot = COLORS[band + 1];
        return channel(cool, hot, blend, 16) << 16 | channel(cool, hot, blend, 8) << 8 | channel(cool, hot, blend, 0);
    }

    private static int channel(int first, int second, float blend, int shift) {
        int a = first >> shift & 255, b = second >> shift & 255;
        return Math.round(a + (b - a) * blend);
    }

    private static float between(SplittableRandom random, float low, float high) {
        return low + (high - low) * random.nextFloat();
    }
}
