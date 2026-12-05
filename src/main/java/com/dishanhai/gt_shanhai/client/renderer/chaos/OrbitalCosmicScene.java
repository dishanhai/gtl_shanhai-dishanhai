// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/** The positions and morphology are independent of the camera, clock, and graphics quality. */
final class OrbitalCosmicScene {
    static final float RADIUS = 22.25f; // Inside the generated 22.5-block core clearance.
    static final int LAYERS = 96, COLUMNS = 12, ROWS = LAYERS / COLUMNS;
    static final int BRICKS = LAYERS / 4, BRICK_COLUMNS = 4;
    private static final float TAU = (float) (2 * Math.PI);
    private static final int[] PALETTE = {0xc3d5ff, 0xe4eaff, 0xffedcd, 0xd2c6b3, 0x95b0d9, 0x957b74};

    enum Morphology { SPIRAL, BARRED, ELLIPTICAL, LENTICULAR, IRREGULAR, INTERACTING, MULTI_ARM, FLOCCULENT }

    record Galaxy(Vector3f center, Quaternionf orientation, Vector3f axis, Morphology type, float radius,
                  float thickness, int arms, float winding, float luminosity, float dust, float density,
                  int color, float angularSpeed, float disturbance) {}

    record Point(Vector3f position, int color, float opacity, float size, int galaxy, int tier) {}

    record Filament(Vector3f start, Vector3f end, Vector3f bend, Vector3f secondary, float width) {
        Vector3f at(float t) {
            var p = curve(start, end, bend, secondary, t);
            constrain(p, .967f);
            return p;
        }
    }

    private record Segment(float x, float y, float z, float dx, float dy, float dz, float inverseLength,
                           float width, float strength, float longitudinal, float span) {
        Segment(Vector3f a, Vector3f b, float width, float strength, float longitudinal, float span) {
            this(a.x, a.y, a.z, b.x - a.x, b.y - a.y, b.z - a.z, 1f / Math.max(.001f, a.distanceSquared(b)),
                    width, strength, longitudinal, span);
        }

        float density(float px, float py, float pz) {
            float x0 = px - x, y0 = py - y, z0 = pz - z;
            float t = clamp((x0 * dx + y0 * dy + z0 * dz) * inverseLength);
            float ex = x0 - t * dx, ey = y0 - t * dy, ez = z0 - t * dz;
            float along = longitudinal + t * span;
            float size = width * (.94f + .16f * sin(along * 11.3f));
            float axisDistance = (ex * ex + ey * ey + ez * ez) / (size * size);
            if (axisDistance >= 1.65f) return 0;
            // A broad faint skirt surrounds two uneven ridges. World-space offsets prevent
            // the ridges from changing frame at each polyline joint.
            float bx = .32f * sin(along * 8f), by = .31f * cos(along * 8f), bz = .24f * sin(along * 5f);
            ex /= size; ey /= size; ez /= size;
            float a = clamp(1 - 2.45f * ((ex-bx)*(ex-bx) + (ey-by)*(ey-by) + (ez-bz)*(ez-bz)));
            float b = clamp(1 - 4.4f * ((ex+bx)*(ex+bx) + (ey+by)*(ey+by) + (ez+bz)*(ez+bz)));
            return strength * (.15f * ease(clamp(1 - .72f * axisDistance)) + .85f * ease(a) + .47f * ease(b))
                    * (.69f + .21f * sin(along * 19.1f) + .10f * cos(along * 37.7f));
        }
    }

    record Cloud(Vector3f center, Vector3f size, float density) {
        float sample(float x, float y, float z) {
            float dx = (x - center.x) / size.x, dy = (y - center.y) / size.y, dz = (z - center.z) / size.z;
            float v = Math.max(0f, 1 - dx * dx - dy * dy - dz * dz);
            return v * v * density;
        }
    }

    private record Wall(Vector3f center, Vector3f normal, float radius, float width) {
        float sample(float x, float y, float z) {
            float dx = x - center.x, dy = y - center.y, dz = z - center.z;
            float planar = dx * normal.x + dy * normal.y + dz * normal.z;
            float side = Math.max(0f, 1 - (dx * dx + dy * dy + dz * dz - planar * planar) / (radius * radius));
            float fold = .62f * sin(dx * .74f + dz * .31f) + .39f * cos(dy * .82f - dz * .63f);
            return side * side * Math.max(0f, 1 - Math.abs(planar - fold) / width);
        }
    }

    final List<Galaxy> galaxies;
    final List<Filament> network;
    final List<Cloud> voidRegions;
    final List<Vector3f> clusterCenters;
    final Point[] stars;
    final Point[] web;
    final byte[] atlas;
    final byte[] occupied;
    final int clusters, branches, primaryCount;
    final long generationNanos;

    OrbitalCosmicScene(long seed) {
        long started = System.nanoTime();
        var random = new SplittableRandom(seed);
        var filaments = new ArrayList<Segment>();
        var network = new ArrayList<Filament>();
        var clouds = new ArrayList<Cloud>();
        var walls = new ArrayList<Wall>();
        var inventory = new ArrayList<Galaxy>();
        var stream = new ArrayList<Point>();
        var roots = new ArrayList<Vector3f>();
        var groups = new ArrayList<Vector3f>();
        var rotation = orientation(random);
        var voids = new ArrayList<Cloud>();
        int groupCount = 8;
        int clustersPerRoot = 4;
        for (int i = 0; i < 5; i++) {
            var center = direction(random).mul(RADIUS * between(random, .29f, .75f));
            voids.add(new Cloud(center, new Vector3f(between(random, 4f, 8f),
                    between(random, 4f, 8f), between(random, 4f, 8f)), 1));
        }
        for (int i = 0; i < groupCount; i++) {
            float y = 1 - (2 * i + 1f) / groupCount;
            float angle = i * 2.399963f + between(random, -.35f, .35f);
            float radial = (float) Math.sqrt(1 - y * y);
            var axis = rotation.transform(new Vector3f(radial * cos(angle), y, radial * sin(angle)));
            var root = new Vector3f(axis).mul(RADIUS * (i == 3 ? shell(random, .13f, .24f)
                    : i == 6 ? shell(random, .38f, .52f) : shell(random, .63f, .82f)));
            roots.add(root);
            inventory.add(galaxy(random, root, Morphology.values()[i], between(random, 1.9f, 3.05f)));
            for (int cluster = 0; cluster < clustersPerRoot; cluster++) {
                float inner = switch (cluster) { case 0 -> .82f; case 1 -> .68f; case 2 -> .52f; default -> .29f; };
                Vector3f at = clusterPosition(random, axis, groups, voids, inner, inner + .13f);
                groups.add(at);
                var groupAxis = direction(random);
                clouds.add(new Cloud(at, new Vector3f(between(random, .8f, 1.9f),
                        between(random, .55f, 1.35f), between(random, .95f, 1.85f)), between(random, .20f, .42f)));
                network.add(link(random, root, at, filaments, stream, between(random, .49f, .73f), .78f, 10));
                int members = random.nextInt(3, 6);
                for (int member = 0; member < members; member++) {
                    var center = new Vector3f(at);
                    if (member > 0) center.fma(between(random, .45f, 1.83f), direction(random))
                            .fma(between(random, -.6f, .6f), groupAxis);
                    constrain(center, .955f);
                    Morphology type = Morphology.values()[random.nextInt(Morphology.values().length)];
                    inventory.add(galaxy(random, center, type, member == 0
                            ? between(random, .85f, 1.64f) : .30f + .48f * (float) Math.pow(random.nextDouble(), 1.65)));
                }
            }
        }
        for (int i = 0; i < roots.size(); i++) {
            Vector3f a = roots.get(i);
            Vector3f outer = groups.get(i * clustersPerRoot);
            Vector3f b = groups.get(((i + 3) % groupCount) * clustersPerRoot + 1);
            network.add(link(random, outer, b, filaments, stream, .76f, .90f, 25));
            Vector3f spur = new Vector3f(outer).fma(between(random, 2, 4), direction(random));
            constrain(spur, .94f);
            network.add(link(random, outer, spur, filaments, stream, .37f, .58f, 7));
            Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(outer).sub(a)).normalize();
            var wallCenter = new Vector3f(outer).lerp(b, .32f);
            walls.add(new Wall(wallCenter, normal, between(random, 3.6f, 5.8f), between(random, .43f, .77f)));
            for (int j = 0; j < 2; j++) {
                var center = new Vector3f(wallCenter).add(direction(random).mul(between(random, 1.2f, 4.2f)));
                float height = new Vector3f(center).sub(wallCenter).dot(normal);
                center.fma(-height * .91f, normal);
                constrain(center, .94f);
                inventory.add(galaxy(random, center, Morphology.values()[(i + j + 2) % groupCount], between(random, .37f, .81f)));
            }
            var isolated = direction(random).mul(RADIUS * shell(random, .79f, .95f));
            inventory.add(galaxy(random, isolated, Morphology.values()[i], between(random, .47f, .85f)));
        }
        // Cross-links connect outer groups to adjacent sheets and leave the interstices empty.
        for (int i = 0; i < groups.size(); i++) {
            Vector3f a = groups.get(i);
            int neighbor = closest(a, groups, i);
            if (neighbor < i && closest(groups.get(neighbor), groups, neighbor) == i) continue;
            Vector3f b = groups.get(neighbor);
            if (a.distanceSquared(b) > 2.7f * 2.7f) {
                network.add(link(random, a, b, filaments, stream, between(random, .36f, .48f), .58f, 7));
            }
        }
        clusters = groups.size();
        branches = network.size();
        this.network = List.copyOf(network);
        voidRegions = List.copyOf(voids);
        clusterCenters = List.copyOf(groups);
        primaryCount = inventory.size();
        // Keep V3's eight focus galaxies and the skeleton that places the existing groups.
        // Populate the outskirts and walls with a separate random stream so their density
        // does not change the major galaxies or the filament connections for this seed.
        var smaller = random.split();
        for (int i = 0; i < groups.size(); i++) {
            Vector3f group = groups.get(i);
            for (int j = 0; j < 24; j++) {
                Vector3f p = new Vector3f(group).fma(between(smaller, 1.2f, 5.2f), direction(smaller));
                if (j >= 2 && (j & 1) == 0) {
                    var wall = walls.get(i / clustersPerRoot);
                    p.lerp(wall.center, between(smaller, .15f, .75f));
                    p.fma(-new Vector3f(p).sub(wall.center).dot(wall.normal) * .88f, wall.normal);
                }
                if (j % 4 == 1) {
                    p.normalize(RADIUS * shell(smaller, .77f, .965f));
                }
                if (p.lengthSquared() >= RADIUS * RADIUS * .97f
                        || smaller.nextFloat() > voidWindow(voids, p.x, p.y, p.z)) continue;
                float radius = j == 0 ? between(smaller, .48f, .93f)
                        : .026f * (float) Math.pow(12, smaller.nextDouble());
                inventory.add(galaxy(smaller, p, Morphology.values()[smaller.nextInt(groupCount)], radius));
            }
        }
        // Superclusters have sheets, sparsely populated bridges and crowded junctions.
        // Satellites follow the same curved bridge which is rasterized into the density atlas.
        var bridgeRandom = new SplittableRandom(seed ^ 0x9d246b5c11b67385L);
        for (Filament filament : network) {
            int knots = Math.max(2, (int) (filament.start.distance(filament.end) * .32f));
            for (int k = 0; k < knots; k++) {
                float t = (k + between(bridgeRandom, .16f, .84f)) / knots;
                Vector3f center = filament.at(t);
                float scatter = filament.width * between(bridgeRandom, .38f, 1.4f);
                int satellites = bridgeRandom.nextInt(2, 6);
                for (int j = 0; j < satellites; j++) {
                    Vector3f p = new Vector3f(center).fma(scatter * shell(bridgeRandom, 0, 1), direction(bridgeRandom));
                    if (p.lengthSquared() > RADIUS * RADIUS * .94f
                            || bridgeRandom.nextFloat() > voidWindow(voids, p.x, p.y, p.z)) continue;
                    float radius = .022f * (float) Math.pow(8.0, bridgeRandom.nextDouble());
                    inventory.add(galaxy(bridgeRandom, p, Morphology.values()[bridgeRandom.nextInt(groupCount)], radius));
                }
            }
        }
        galaxies = List.copyOf(inventory);
        var points = new ArrayList<Point>();
        for (int i = 0; i < primaryCount; i++) stars(random, galaxies.get(i), i, points);
        // Real 3-D aggregates behind and between the local structures. These have
        // world-space positions and move with the same camera and depth test as stars.
        for (int i = 0; i < 12288; i++) {
            var p = direction(smaller).mul(RADIUS * shell(smaller, .54f, .992f));
            if (smaller.nextFloat() > .74f * voidWindow(voids, p.x, p.y, p.z)) continue;
            float size = .022f * (float) Math.pow(4.5, smaller.nextDouble());
            points.add(new Point(p, PALETTE[i % 5], between(smaller, .12f, .29f), size, -1, 1 + i % 4));
        }
        stars = ordered(points);
        web = ordered(stream);
        atlas = volume(seed, filaments.toArray(Segment[]::new), clouds.toArray(Cloud[]::new),
                walls.toArray(Wall[]::new), voids);
        occupied = occupancy(atlas);
        generationNanos = System.nanoTime() - started;
    }

    private static Vector3f clusterPosition(SplittableRandom random, Vector3f axis,
                                            List<Vector3f> existing, List<Cloud> voids, float inner, float outer) {
        Vector3f best = new Vector3f();
        float bestWeight = -1;
        for (int attempt = 0; attempt < 18; attempt++) {
            var candidate = direction(random).fma(between(random, 1.7f, 2.7f), axis)
                    .normalize(RADIUS * shell(random, inner, outer));
            float spacing = existing.isEmpty() ? 1 : clamp(candidate.distanceSquared(existing.get(closest(candidate, existing, -1))) / 18f);
            float weight = spacing * voidWindow(voids, candidate.x, candidate.y, candidate.z);
            if (weight >= .97f) return candidate;
            if (weight > bestWeight) {
                best = candidate;
                bestWeight = weight;
            }
        }
        return best;
    }

    private static int closest(Vector3f at, List<Vector3f> points, int except) {
        int index = -1;
        float nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < points.size(); i++) {
            if (i == except) continue;
            float distance = at.distanceSquared(points.get(i));
            if (distance >= nearest) continue;
            nearest = distance;
            index = i;
        }
        return index;
    }

    private static void constrain(Vector3f center, float fraction) {
        float max = fraction * RADIUS;
        if (center.lengthSquared() > max * max) center.normalize(max);
    }

    private static Point[] ordered(ArrayList<Point> points) {
        points.sort(java.util.Comparator.comparingInt(Point::tier));
        return points.toArray(Point[]::new);
    }

    private static Galaxy galaxy(SplittableRandom random, Vector3f center, Morphology type, float radius) {
        var orientation = orientation(random);
        float thickness = switch (type) {
            case ELLIPTICAL -> between(random, .42f, .71f);
            case LENTICULAR -> between(random, .14f, .21f);
            case IRREGULAR, INTERACTING -> between(random, .18f, .33f);
            default -> between(random, .07f, .16f);
        };
        return new Galaxy(center, orientation, orientation.transform(new Vector3f(0, 1, 0)), type,
                radius, thickness, type == Morphology.SPIRAL ? 2 : random.nextInt(3, 6), between(random, 1.45f, 3.65f),
                between(random, .56f, 1.0f), between(random, .28f, .74f), between(random, .7f, 1.2f),
                random.nextInt(PALETTE.length - 1), between(random, .009f, .039f) * (random.nextBoolean() ? -1 : 1),
                between(random, .13f, .32f));
    }

    private static void stars(SplittableRandom random, Galaxy galaxy, int id, ArrayList<Point> points) {
        boolean focus = galaxy.radius > 1.8f;
        int count = Math.round((focus ? 760 + 460 * galaxy.radius : 7 + 25 * galaxy.radius) * galaxy.density);
        for (int i = 0; i < count; i++) {
            float radius = (float) Math.pow(random.nextDouble(), focus ? .81 : 1.62);
            float theta = between(random, 0, TAU);
            float y = triangular(random) * galaxy.thickness * (.4f + .6f * radius);
            float x, z;
            boolean lane = false;
            switch (galaxy.type) {
                case SPIRAL, MULTI_ARM, FLOCCULENT, BARRED, INTERACTING -> {
                    if (galaxy.type == Morphology.BARRED && i % 6 == 0) {
                        x = triangular(random) * .51f;
                        z = triangular(random) * .105f;
                    } else {
                        float local = triangular(random);
                        lane = local > .25f && local < .59f && radius > .21f;
                        theta = (i % galaxy.arms) * TAU / galaxy.arms
                                + galaxy.winding * (float) Math.log1p(3 * radius)
                                - id * 2.399963f + local * (galaxy.type == Morphology.FLOCCULENT ? 2.3f : 1.17f);
                        x = radius * cos(theta);
                        z = radius * sin(theta);
                        if (galaxy.type == Morphology.INTERACTING) {
                            x += radius * radius * galaxy.disturbance * cos(theta * 2);
                            z *= 1.27f;
                            y += .17f * radius * sin(theta);
                        }
                    }
                }
                case ELLIPTICAL -> {
                    x = radius * cos(theta);
                    z = radius * sin(theta) * .74f;
                    y *= 1.3f - .5f * radius;
                }
                case LENTICULAR -> {
                    float rim = i % 4 == 0 ? .48f + .4f * radius : radius;
                    x = rim * cos(theta);
                    z = rim * sin(theta);
                    y += triangular(random) * .22f * (1 - radius) * (1 - radius);
                    lane = rim > .5f && rim < .58f;
                }
                case IRREGULAR -> {
                    x = radius * cos(theta) + .26f * cos(i % 3 * 2.399963f);
                    z = radius * sin(theta) + .32f * sin(i % 3 * 2.399963f);
                    y += .12f * sin(theta * 3) * radius;
                }
                default -> throw new IllegalStateException();
            }
            boolean nucleus = i == 0;
            var p = nucleus ? direction(random).mul(.035f * i)
                    : galaxy.orientation.transform(new Vector3f(x, y, z)).mul(galaxy.radius);
            p.add(galaxy.center);
            float opacity = galaxy.luminosity * (nucleus ? .38f : between(random, .16f, .65f));
            if (lane) opacity *= 1 - galaxy.dust;
            int color = nucleus ? 0xffedcd : PALETTE[lane ? 5 : i % 5 == 0 ? random.nextInt(5) : galaxy.color];
            float diameter = galaxy.radius * (nucleus ? .075f : focus
                    ? between(random, .0038f, .014f) : between(random, .014f, .044f));
            if (p.lengthSquared() < RADIUS * RADIUS * .935f) {
                int tier = nucleus ? 0 : i % 19 == 0 ? 1 : 2 + i % 3;
                points.add(new Point(p, color, opacity, diameter, id, tier));
            }
        }
    }

    private static Filament link(SplittableRandom random, Vector3f start, Vector3f end, List<Segment> segments,
                             List<Point> stream, float width, float strength, int count) {
        float length = start.distance(end);
        var bend = direction(random).mul(Math.min(3.0f, length * .29f));
        var midpoint = new Vector3f(start).lerp(end, .5f);
        if (width > .7f) bend.add(midpoint.mul(.28f));
        var secondary = direction(random).mul(Math.min(1.4f, length * .25f));
        var filament = new Filament(start, end, bend, secondary, width);
        int segmentsCount = Math.max(2, (int) (length / .9f));
        var previous = start;
        float variation = between(random, 0, 2);
        for (int i = 1; i <= segmentsCount; i++) {
            var next = filament.at(i / (float) segmentsCount);
            segments.add(new Segment(previous, next, width, strength, variation + (i - 1f) / segmentsCount, 1f / segmentsCount));
            previous = next;
        }
        for (int i = 0; i < count; i++) {
            Vector3f p = curve(start, end, bend, secondary, between(random, 0, 1))
                    .add(direction(random).mul(width * between(random, .06f, .94f)));
            if (p.lengthSquared() < RADIUS * RADIUS * .96f) {
                stream.add(new Point(p, i % 5 == 0 ? 0xd2c5ae : 0x8198bd, between(random, .045f, .16f),
                        between(random, .045f, .125f), -1, i % 5));
            }
        }
        return filament;
    }

    private static Vector3f curve(Vector3f start, Vector3f end, Vector3f bend, Vector3f secondary, float t) {
        return new Vector3f(start).lerp(end, t).fma(sin(t * (TAU / 2)), bend).fma(sin(t * TAU), secondary);
    }

    private static byte[] volume(long seed, Segment[] filaments, Cloud[] clouds, Wall[] walls, List<Cloud> voids) {
        byte[] result = new byte[LAYERS * LAYERS * LAYERS * 4];
        float[] strands = rasterize(seed, filaments);
        for (int z = 0; z < LAYERS; z++) {
            for (int y = 0; y < LAYERS; y++) {
                for (int x = 0; x < LAYERS; x++) {
                    float px = grid(x), py = grid(y), pz = grid(z);
                    float r = (float) Math.sqrt(px * px + py * py + pz * pz);
                    float filament = strands[(z * LAYERS + y) * LAYERS + x];
                    if (r >= RADIUS) continue;
                    float nebula = 0, wall = 0;
                    for (Cloud cloud : clouds) nebula = Math.max(nebula, cloud.sample(px, py, pz));
                    for (Wall sheet : walls) wall = Math.max(wall, sheet.sample(px, py, pz));
                    if (filament + nebula + wall < .004f) continue;
                    float broad = noise(seed, px * .16f, py * .16f, pz * .16f);
                    float small = noise(seed ^ 0x8a5cd789635d2dffL, px * .91f, py * .91f, pz * .91f);
                    float window = ease(clamp((RADIUS - r) / .95f)) * voidWindow(voids, px, py, pz);
                    int offset = atlasIndex(x, y, z);
                    result[offset] = channel(window * filament * (.43f + .64f * small + .20f * nebula));
                    result[offset + 1] = channel(window * nebula * (.12f + .40f * broad) * (.28f + .72f * small));
                    result[offset + 2] = channel(window * (filament * .19f + wall * .32f) * (1 - small));
                    result[offset + 3] = channel(window * wall * (.06f + .27f * broad) * (.31f + .69f * small));
                }
            }
        }
        return result;
    }

    private static float voidWindow(List<Cloud> voids, float x, float y, float z) {
        float mask = 1;
        float px = x + .8f * sin(z * .4f), py = y + .7f * cos(x * .53f);
        for (int i = 0; i < voids.size(); i++) {
            float warped = voids.get(i).sample(px, py, z);
            mask = Math.min(mask, 1 - ease(clamp(warped * 1.55f)));
        }
        return mask;
    }

    private static float[] rasterize(long seed, Segment[] filaments) {
        float[] density = new float[LAYERS * LAYERS * LAYERS];
        for (Segment segment : filaments) {
            float pad = 1.45f * segment.width + .25f;
            int minX = voxel(Math.min(segment.x, segment.x + segment.dx) - pad);
            int minY = voxel(Math.min(segment.y, segment.y + segment.dy) - pad);
            int minZ = voxel(Math.min(segment.z, segment.z + segment.dz) - pad);
            int maxX = voxel(Math.max(segment.x, segment.x + segment.dx) + pad);
            int maxY = voxel(Math.max(segment.y, segment.y + segment.dy) + pad);
            int maxZ = voxel(Math.max(segment.z, segment.z + segment.dz) + pad);
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int x = minX; x <= maxX; x++) {
                        float px = grid(x), py = grid(y), pz = grid(z);
                        float warp = .45f * (noise(seed, px * .16f, py * .16f, pz * .16f) - .5f);
                        int index = (z * LAYERS + y) * LAYERS + x;
                        density[index] = Math.max(density[index], segment.density(px + warp, py - warp, pz + warp * .8f));
                    }
                }
            }
        }
        return density;
    }

    private static int voxel(float p) {
        return Math.clamp((int) ((p / RADIUS * .5f + .5f) * (LAYERS - 1)), 0, LAYERS - 1);
    }

    private static byte[] occupancy(byte[] density) {
        byte[] result = new byte[BRICKS * BRICKS * BRICKS];
        for (int z = 0; z < BRICKS; z++) {
            for (int y = 0; y < BRICKS; y++) {
                for (int x = 0; x < BRICKS; x++) {
                    boolean filled = false;
                    // The halo covers trilinear filtering, spatial jitter, and field drift at brick edges.
                    for (int dz = Math.max(0, z * 4 - 2); dz < Math.min(LAYERS, z * 4 + 6) && !filled; dz++) {
                        for (int dy = Math.max(0, y * 4 - 2); dy < Math.min(LAYERS, y * 4 + 6) && !filled; dy++) {
                            for (int dx = Math.max(0, x * 4 - 2); dx < Math.min(LAYERS, x * 4 + 6); dx++) {
                                int i = atlasIndex(dx, dy, dz);
                                if ((density[i] | density[i + 1] | density[i + 2] | density[i + 3]) == 0) continue;
                                filled = true;
                                break;
                            }
                        }
                    }
                    int i = ((z / BRICK_COLUMNS * BRICKS + y) * BRICK_COLUMNS + z % BRICK_COLUMNS) * BRICKS + x;
                    result[i] = (byte) (filled ? 255 : 0);
                }
            }
        }
        return result;
    }

    static int atlasIndex(int x, int y, int z) {
        return ((z / COLUMNS * LAYERS + y) * (LAYERS * COLUMNS) + z % COLUMNS * LAYERS + x) * 4;
    }

    private static float grid(int index) { return (2 * index / (LAYERS - 1f) - 1) * RADIUS; }
    private static byte channel(float value) { return (byte) Math.round(clamp(value) * 255); }

    private static float noise(long seed, float x, float y, float z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = ease(x - ix), fy = ease(y - iy), fz = ease(z - iz);
        float a = lerp(lerp(hash(seed, ix, iy, iz), hash(seed, ix + 1, iy, iz), fx),
                lerp(hash(seed, ix, iy + 1, iz), hash(seed, ix + 1, iy + 1, iz), fx), fy);
        float b = lerp(lerp(hash(seed, ix, iy, iz + 1), hash(seed, ix + 1, iy, iz + 1), fx),
                lerp(hash(seed, ix, iy + 1, iz + 1), hash(seed, ix + 1, iy + 1, iz + 1), fx), fy);
        return lerp(a, b, fz);
    }

    private static float hash(long seed, int x, int y, int z) {
        long value = seed ^ x * 0x9e3779b97f4a7c15L ^ y * 0xd1b54a32d192ed03L ^ z * 0x94d049bb133111ebL;
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        return (value >>> 40) * 0x1.0p-24f;
    }

    static int palette(int index) { return PALETTE[index]; }

    private static Quaternionf orientation(SplittableRandom random) {
        return new Quaternionf().rotateAxis(between(random, 0, TAU), direction(random));
    }

    private static Vector3f direction(SplittableRandom random) {
        float y = between(random, -1, 1), t = between(random, 0, TAU);
        float r = (float) Math.sqrt(1 - y * y);
        return new Vector3f(r * cos(t), y, r * sin(t));
    }

    private static float triangular(SplittableRandom random) {
        return (float) (random.nextDouble() - random.nextDouble());
    }

    private static float shell(SplittableRandom random, float inner, float outer) {
        return (float) Math.cbrt(between(random, inner * inner * inner, outer * outer * outer));
    }

    private static float between(SplittableRandom random, float min, float max) {
        return min + (max - min) * (float) random.nextDouble();
    }

    private static float ease(float t) { return t * t * (3 - 2 * t); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float sin(float v) { return (float) Math.sin(v); }
}
