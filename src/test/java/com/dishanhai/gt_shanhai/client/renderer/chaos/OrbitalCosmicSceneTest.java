// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalCosmicSceneTest {
    @Test
    void featuredGalaxyAndCurvedClusterBridgesRetainTheirWorldAnchors() {
        var scene = new OrbitalCosmicScene(439661L);
        var featured = scene.galaxies.getFirst();
        assertEquals(6.178210f, featured.center().x, .000002f);
        assertEquals(13.770226f, featured.center().y, .000002f);
        assertEquals(-4.048147f, featured.center().z, .000002f);
        assertEquals(2.874140f, featured.radius(), .000002f);
        assertEquals(OrbitalCosmicScene.Morphology.SPIRAL, featured.type());
        assertEquals(32, scene.clusterCenters.size());
        assertEquals(69, scene.network.size());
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
    }

    @Test
    void worldSeedDeterminesFieldMorphologyAndQualityPrefixes() {
        var first = new OrbitalCosmicScene(439661L);
        var reload = new OrbitalCosmicScene(439661L);
        var other = new OrbitalCosmicScene(439662L);
        assertEquals(first.galaxies, reload.galaxies);
        assertArrayEquals(first.atlas, reload.atlas);
        assertArrayEquals(first.occupied, reload.occupied);
        assertArrayEquals(first.stars, reload.stars);
        assertArrayEquals(first.web, reload.web);
        assertNotEquals(first.galaxies, other.galaxies);
        assertFalse(Arrays.equals(first.atlas, other.atlas));

        var types = EnumSet.noneOf(OrbitalCosmicScene.Morphology.class);
        first.galaxies.forEach(galaxy -> types.add(galaxy.type()));
        assertEquals(EnumSet.allOf(OrbitalCosmicScene.Morphology.class), types);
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
        assertTrue(radialBands[3] * 3 > first.galaxies.size(), Arrays.toString(radialBands));
        assertTrue(radialBands[0] * 8 < first.galaxies.size(), Arrays.toString(radialBands));
        int[] octants = new int[8];
        for (var galaxy : first.galaxies) {
            var p = galaxy.center();
            if (p.length() < .73f * OrbitalCosmicScene.RADIUS) continue;
            octants[(p.x > 0 ? 1 : 0) | (p.y > 0 ? 2 : 0) | (p.z > 0 ? 4 : 0)]++;
        }
        for (int octant : octants) assertTrue(octant >= 2, Arrays.toString(octants));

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
}
