package com.dishanhai.gt_shanhai.api.structure;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class GuideNativeGeometryTest {
    @Test
    void projectsAllProfilesThroughThePackagedJniBridge() {
        String os = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT);
        String family = os.startsWith("windows") ? "windows" : os.startsWith("linux") ? "linux" : "macos";
        String arch = switch (System.getProperty("os.arch")) {
            case "amd64", "x86_64" -> "x86_64";
            case "arm64", "aarch64" -> "aarch64";
            default -> "";
        };
        String resource = "/META-INF/gtbss/native/" + family + "-" + arch + "/" + System.mapLibraryName("gtbss_native");
        assumeTrue(getClass().getResource(resource) != null, "This build explicitly omitted the host native library");

        // Windows keeps the loaded DLL locked until this JVM terminates.
        Path cache = Path.of("build", "gtbss-test-cache", "native");
        float[] points = GTStructureNative.guideEllipsePaths(cache, new double[]{4, 0, 0, 3, 2, 5, -6, 7}, 8);
        assertNotNull(points);
        assertEquals(36, points.length);
        assertEquals(4f, points[0]);
        assertEquals(4f, points[16]);
        assertEquals(2f, points[18]);
        assertEquals(-6f, points[19]);
        assertEquals(5f, points[22], 0.00001f);
        assertEquals(7f, points[23], 0.00001f);
        assertThrows(IllegalArgumentException.class,
                () -> GTStructureNative.guideEllipsePaths(cache, new double[]{4, 0, 0, Double.NaN}, 8));
        assertArrayEquals(new float[]{0, 0, 190, -29.5f, 190, 29.5f, 380, 0},
                GTStructureNative.guideGraphLayout(cache, 4, new int[]{0, 1, 0, 2, 1, 3, 2, 3}, false));
        assertThrows(IllegalArgumentException.class,
                () -> GTStructureNative.guideGraphLayout(cache, 1, new int[]{0, 1}, true));
    }
}
