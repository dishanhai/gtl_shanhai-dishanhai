// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalCosmicSceneTest {
    private static final long LIVE_SEED = -9049056397827770569L;

    @Test
    void wallZeroOutsideItsRadiusDoesNotChangeDensityAtTheTaper() {
        float radius = 4f;
        var flat = new OrbitalCosmicScene.Wall(new Vector3f(), new Vector3f(0, 1, 0), radius, .61f);
        assertTrue(flat.sample(Math.nextDown(radius), 0, 0) > 0f);
        assertEquals(0f, flat.sample(radius, 0, 0));
        assertEquals(0f, flat.sample(Math.nextUp(radius), 0, 0));

        var tilted = new OrbitalCosmicScene.Wall(new Vector3f(.31f, -.27f, .73f),
                new Vector3f(.49f, .74f, -.40f).normalize(), 4.73f, .57f);
        for (var wall : java.util.List.of(flat, tilted)) {
            for (float x : new float[]{-12f, -radius, -3f, -.4f, 0f, .8f, Math.nextDown(radius), radius, Math.nextUp(radius), 12f}) {
                for (float y : new float[]{-2f, -.5f, 0f, .4f, .9f, 3f}) {
                    for (float z : new float[]{-8f, -2.2f, -.3f, 0f, 1.7f, 8f}) {
                        assertEquals(Float.floatToRawIntBits(wallBeforeCulling(wall, x, y, z)),
                                Float.floatToRawIntBits(wall.sample(x, y, z)));
                    }
                }
            }
        }
    }

    private static float wallBeforeCulling(OrbitalCosmicScene.Wall wall, float x, float y, float z) {
        var center = wall.center();
        var normal = wall.normal();
        float dx = x - center.x, dy = y - center.y, dz = z - center.z;
        float planar = dx * normal.x + dy * normal.y + dz * normal.z;
        float side = Math.max(0f, 1 - (dx * dx + dy * dy + dz * dz - planar * planar) / (wall.radius() * wall.radius()));
        float fold = .62f * (float) Math.sin(dx * .74f + dz * .31f) + .39f * (float) Math.cos(dy * .82f - dz * .63f);
        return side * side * Math.max(0f, 1 - Math.abs(planar - fold) / wall.width());
    }

    @Test
    void featuredGalaxyAndCurvedClusterBridgesRetainTheirWorldAnchors() {
        var scene = new OrbitalCosmicScene(439661L);
        var featured = scene.galaxies.getFirst();
        assertEquals(scene.macroField.roots().getFirst(), featured.center());
        assertTrue(featured.radius() >= 1.9f && featured.radius() <= 3.05f);
        assertEquals(OrbitalCosmicScene.Morphology.SPIRAL, featured.type());
        assertEquals(32, scene.clusterCenters.size());
        assertTrue(scene.network.size() >= 60 && scene.network.size() <= 96);
        assertEquals(5, scene.voidRegions.size());
        var endpoints = new java.util.HashSet<org.joml.Vector3f>();
        for (var link : scene.network) {
            endpoints.add(link.start());
            endpoints.add(link.end());
            assertTrue(link.at(0).distance(link.start()) < .00001f);
            assertTrue(link.at(1).distance(link.end()) < .00001f);
            assertTrue(link.at(.5f).length() <= OrbitalCosmicScene.RADIUS);
        }
        assertTrue(endpoints.containsAll(scene.clusterCenters));
        for (var region : scene.voidRegions) {
            var p = region.center();
            assertTrue(scene.macroField.voidWeight(p.x, p.y, p.z) < .1f);
            int offset = OrbitalCosmicScene.atlasIndex(voxel(p.x), voxel(p.y), voxel(p.z));
            assertTrue(Byte.toUnsignedInt(scene.atlas[offset]) < 15);
            assertTrue(Byte.toUnsignedInt(scene.nebulaAtlas[offset + 3]) < 15);
        }
    }

    @Test
    void worldSeedDeterminesFieldMorphologyAndQualityPrefixes() {
        var first = new OrbitalCosmicScene(439661L);
        var reload = new OrbitalCosmicScene(439661L);
        var other = new OrbitalCosmicScene(439662L);
        assertEquals(first.profile, reload.profile);
        assertEquals(first.clusterCenters, reload.clusterCenters);
        assertEquals(first.voidRegions, reload.voidRegions);
        assertEquals(first.galaxies, reload.galaxies);
        assertArrayEquals(first.atlas, reload.atlas);
        assertArrayEquals(first.nebulaAtlas, reload.nebulaAtlas);
        assertArrayEquals(first.occupied, reload.occupied);
        assertArrayEquals(first.stars, reload.stars);
        assertArrayEquals(first.web, reload.web);
        assertEquals(first.stellarClusters, reload.stellarClusters);
        assertNotEquals(first.galaxies, other.galaxies);
        assertFalse(Arrays.equals(first.atlas, other.atlas));

        var types = EnumSet.noneOf(OrbitalCosmicScene.Morphology.class);
        first.galaxies.stream().filter(galaxy -> galaxy.type().isGalaxy()).forEach(galaxy -> types.add(galaxy.type()));
        var expectedTypes = EnumSet.allOf(OrbitalCosmicScene.Morphology.class);
        expectedTypes.removeIf(type -> !type.isGalaxy());
        assertEquals(expectedTypes, types);
        long focus = first.galaxies.stream().filter(g -> g.radius() > 1.8f).count();
        long middle = first.galaxies.stream().filter(g -> g.radius() >= .48f && g.radius() <= 1.8f).count();
        long micro = first.galaxies.stream().filter(g -> g.radius() < .32f).count();
        assertTrue(focus >= 8 && focus <= 16, "focus=" + focus);
        assertTrue(middle >= 64 && middle <= 128, "middle=" + middle);
        assertTrue(micro >= 512 && micro <= 2048, "micro=" + micro);
        assertTrue(Arrays.stream(first.stars).filter(point -> point.galaxy() < 0).count() >= 4096);
        assertTrue(first.clusters >= 24 && first.clusters <= 48);
        assertTrue(first.branches >= 32 && first.branches <= 96);
        var radialBands = new int[4];
        for (var galaxy : first.galaxies) {
            var band = Math.min(3, (int) (4 * galaxy.center().length() / OrbitalCosmicScene.RADIUS));
            radialBands[band]++;
        }
        for (int band : radialBands) assertTrue(band > 0, Arrays.toString(radialBands));
        assertTrue(radialBands[3] * 2 < first.galaxies.size(), Arrays.toString(radialBands));
        assertTrue(radialBands[0] * 8 < first.galaxies.size(), Arrays.toString(radialBands));
        int[] octants = new int[8];
        for (var galaxy : first.galaxies) {
            var p = galaxy.center();
            if (p.length() < .73f * OrbitalCosmicScene.RADIUS) continue;
            octants[(p.x > 0 ? 1 : 0) | (p.y > 0 ? 2 : 0) | (p.z > 0 ? 4 : 0)]++;
        }
        assertTrue(Arrays.stream(octants).filter(count -> count >= 2).count() >= 6, Arrays.toString(octants));

        int smallestQuality = 0;
        int previousTier = 0;
        for (var star : first.stars) {
            assertTrue(star.tier() >= previousTier);
            assertTrue(star.position().lengthSquared() < OrbitalCosmicScene.RADIUS * OrbitalCosmicScene.RADIUS);
            if (star.tier() <= 1) smallestQuality++;
            previousTier = star.tier();
        }
        assertTrue(smallestQuality >= first.galaxies.size());
        assertTrue(smallestQuality < first.stars.length / 8);
    }

    @Test
    void tendenciesChangeCompositionAndDensitiesWithAStableRareBudget() {
        var quiet = new OrbitalCosmicScene(2L);
        var active = new OrbitalCosmicScene(5L);
        var golden = OrbitalUniverseProfile.fromSeed(8L);
        var blue = OrbitalUniverseProfile.fromSeed(3L);
        assertEquals(OrbitalUniverseProfile.Tendency.QUIET, quiet.profile.tendency());
        assertEquals(OrbitalUniverseProfile.Tendency.ENERGETIC, active.profile.tendency());
        assertEquals(OrbitalUniverseProfile.Tendency.INTERWOVEN, OrbitalUniverseProfile.fromSeed(LIVE_SEED).tendency());
        assertTrue(quiet.profile.voidScale() > active.profile.voidScale());
        assertTrue(quiet.galaxies.size() < active.galaxies.size());
        assertTrue(quiet.nebulae.size() < active.nebulae.size());
        assertTrue(quiet.profile.rareBudget() < active.profile.rareBudget());
        for (var scene : new OrbitalCosmicScene[]{quiet, active}) {
            long rare = scene.galaxies.stream().filter(galaxy -> !galaxy.type().isGalaxy()).count();
            assertTrue(rare > 0 && rare <= scene.profile.rareBudget());
        }
        assertTrue(golden.temperature() > .55f && blue.temperature() < -.55f);
        assertTrue(golden.galaxyFavor(OrbitalCosmicScene.Morphology.ELLIPTICAL)
                > blue.galaxyFavor(OrbitalCosmicScene.Morphology.ELLIPTICAL));
        assertTrue(blue.nebulaFavor(OrbitalNebulae.Kind.REFLECTION) > golden.nebulaFavor(OrbitalNebulae.Kind.REFLECTION));
    }

    @Test
    void resolvedObjectsKeepTheirHostsAndTheirBudget() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        var clusters = EnumSet.noneOf(OrbitalStarClusters.Kind.class);
        int members = 0;
        for (var cluster : scene.stellarClusters) {
            clusters.add(cluster.kind());
            assertTrue(cluster.galaxy() >= 0 && cluster.galaxy() < scene.primaryCount);
            assertTrue(cluster.center().distance(scene.galaxies.get(cluster.galaxy()).center()) < 2.8f);
            members += cluster.members();
        }
        assertEquals(EnumSet.allOf(OrbitalStarClusters.Kind.class), clusters);
        assertTrue(members < 700);
        var selection = new OrbitalGalaxySelection(scene);
        int bodies = 0;
        for (int id = scene.primaryCount; id < scene.galaxies.size(); id++) {
            if (scene.galaxies.get(id).type().isGalaxy()) continue;
            bodies++;
            assertTrue(selection.rank(id) < selection.count(4));
        }
        assertTrue(bodies >= 1 && bodies <= 5);
    }

    @Test
    void nearbyGroupsAndDistantStarsBothContributeParallax() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        double halfRadiusSquared = Math.pow(OrbitalCosmicScene.RADIUS * .5, 2);
        long innerGalaxies = scene.galaxies.stream().filter(galaxy -> galaxy.center().lengthSquared() < halfRadiusSquared).count();
        assertTrue(innerGalaxies >= scene.galaxies.size() * .175,
                "inner galaxies=" + innerGalaxies + "/" + scene.galaxies.size());

        var background = Arrays.stream(scene.stars).filter(point -> point.galaxy() < 0).toList();
        double farRadiusSquared = Math.pow(OrbitalCosmicScene.RADIUS * .72, 2);
        long near = background.stream().filter(point -> point.position().lengthSquared() < halfRadiusSquared).count();
        long far = background.stream().filter(point -> point.position().lengthSquared() >= farRadiusSquared).count();
        assertTrue(near >= background.size() * .08, "near background=" + near + "/" + background.size());
        assertTrue(far >= background.size() * .35 && far <= background.size() * .70,
                "far background=" + far + "/" + background.size());
    }

    @Test
    void largeGalaxiesOutshineTheSurroundingGroupsAndDwarfs() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        double largest = scene.galaxies.stream().filter(galaxy -> galaxy.radius() > 1.8f)
                .mapToDouble(OrbitalCosmicScene.Galaxy::luminosity).average().orElseThrow();
        double middle = scene.galaxies.stream().filter(galaxy -> galaxy.radius() >= .48f && galaxy.radius() <= 1.8f)
                .mapToDouble(OrbitalCosmicScene.Galaxy::luminosity).average().orElseThrow();
        double dwarf = scene.galaxies.stream().filter(galaxy -> galaxy.radius() < .32f)
                .mapToDouble(OrbitalCosmicScene.Galaxy::luminosity).average().orElseThrow();
        assertTrue(largest > middle * 1.4 && middle > dwarf * 1.5,
                "luminosity by size=" + largest + ", " + middle + ", " + dwarf);
    }

    @Test
    void smallSatellitesFollowTheLocalMatterDensity() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        var satellites = scene.galaxies.subList(scene.primaryCount, scene.galaxies.size());
        double embedded = satellites.stream().filter(galaxy -> galaxy.radius() < .16f && matter(scene, galaxy) >= 70)
                .mapToDouble(OrbitalCosmicScene.Galaxy::luminosity).average().orElseThrow();
        double isolated = satellites.stream().filter(galaxy -> galaxy.radius() < .16f && matter(scene, galaxy) <= 2)
                .mapToDouble(OrbitalCosmicScene.Galaxy::luminosity).average().orElseThrow();
        assertTrue(embedded > isolated * 1.45, "embedded and isolated luminosity=" + embedded + ", " + isolated);
    }

    private static int matter(OrbitalCosmicScene scene, OrbitalCosmicScene.Galaxy galaxy) {
        var point = galaxy.center();
        int offset = OrbitalCosmicScene.atlasIndex(voxel(point.x), voxel(point.y), voxel(point.z));
        return Byte.toUnsignedInt(scene.atlas[offset]) + Byte.toUnsignedInt(scene.atlas[offset + 1])
                + Byte.toUnsignedInt(scene.atlas[offset + 3]);
    }

    @Test
    void diffuseMatterFollowsTheIntergroupFilaments() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        int bridges = 0, threaded = 0;
        for (var link : scene.network) {
            if (link.width() < .74f) continue;
            bridges++;
            int samples = 0;
            for (int sample = 1; sample < 10; sample++) {
                var point = link.at(sample / 10f);
                int offset = OrbitalCosmicScene.atlasIndex(voxel(point.x), voxel(point.y), voxel(point.z));
                if (Byte.toUnsignedInt(scene.atlas[offset + 1]) >= 20) samples++;
            }
            if (samples >= 6) threaded++;
        }
        assertTrue(bridges >= 4 && threaded >= bridges * .75, "diffuse bridges=" + threaded + "/" + bridges);
    }

    @Test
    void typedNebulaeOccupyBoundedVolumeAndParticipateInTheOpticalField() {
        var scene = new OrbitalCosmicScene(LIVE_SEED);
        var types = EnumSet.noneOf(OrbitalNebulae.Kind.class);
        for (var nebula : scene.nebulae) {
            types.add(nebula.kind());
            assertTrue(nebula.center().lengthSquared() < OrbitalCosmicScene.RADIUS * OrbitalCosmicScene.RADIUS);
            if (nebula.kind() != OrbitalNebulae.Kind.INTERGALACTIC) {
                assertTrue(nebula.host() >= 0 && nebula.host() < scene.primaryCount);
            }
        }
        assertEquals(EnumSet.allOf(OrbitalNebulae.Kind.class), types);
        assertTrue(scene.nebulae.size() <= 18);
        int dense = 0;
        for (int i = 0; i < scene.atlas.length; i += 4) {
            if (Byte.toUnsignedInt(scene.nebulaAtlas[i + 3]) <= 15) continue;
            dense++;
            assertTrue((scene.atlas[i + 1] | scene.atlas[i + 2]) != 0);
        }
        assertTrue(dense >= 500 && dense < 40_000, "voxel support=" + dense);
    }

    @Test
    void densityFieldContainsDarkVoidsAndVolumetricFilaments() {
        var scene = new OrbitalCosmicScene(439661L);
        int broad = 0, filament = 0, voids = 0;
        for (int i = 0; i < scene.atlas.length; i += 4) {
            broad++;
            if (Byte.toUnsignedInt(scene.atlas[i]) > 45) filament++;
            if ((scene.atlas[i] | scene.atlas[i + 1] | scene.atlas[i + 2] | scene.atlas[i + 3]) == 0) voids++;
        }
        assertTrue(filament >= 400);
        assertTrue(voids >= broad / 2);
        long emptyBricks = 0;
        for (byte occupied : scene.occupied) if (occupied == 0) emptyBricks++;
        assertTrue(emptyBricks > scene.occupied.length / 4);
        assertTrue(outerSlicesAreClear(scene.atlas));
    }

    private static boolean outerSlicesAreClear(byte[] atlas) {
        int size = OrbitalCosmicScene.LAYERS;
        int stride = size * OrbitalCosmicScene.COLUMNS;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int first = (y * stride + x) * 4;
                int last = (((size / OrbitalCosmicScene.COLUMNS - 1) * size + y) * stride + stride - size + x) * 4;
                if (atlas[first + 3] != 0 || atlas[last + 3] != 0) return false;
            }
        }
        return true;
    }

    private static int voxel(float position) {
        return Math.round((position / OrbitalCosmicScene.RADIUS * .5f + .5f) * (OrbitalCosmicScene.LAYERS - 1));
    }
}
