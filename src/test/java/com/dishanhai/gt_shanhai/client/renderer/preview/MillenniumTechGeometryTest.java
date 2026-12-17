package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFlares;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumTechGeometryTest {
    @Test void theSameFourDeviceMeshCanBeDrawnAtBothPolesWithoutShellPickOverlap() {
        var paints = new HashSet<Integer>();
        var range = new double[]{Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};
        float shell = MillenniumGeometry.LAYERS.getFirst().panels().stream()
                .flatMap(panel -> panel.corners().stream()).max(java.util.Comparator.comparingDouble(v -> v.length()))
                .orElseThrow().length();
        assertEquals(17, MillenniumPoles.LAYER, "Staged polar vertices keep their shader ABI");
        assertFalse(MillenniumRingRenderer.poleFallback(6, true), "Do not double draw the qualified animated path");
        assertTrue(MillenniumRingRenderer.poleFallback(6, false), "Completed poles remain visible on downgrade");
        for (int grade = 0; grade < 6; grade++) {
            assertFalse(MillenniumRingRenderer.poleFallback(grade, false), "An unbuilt polar platform must not be presented");
        }
        record Vertex(double x, double y, double z, int paint) {}
        var animated = new java.util.ArrayList<Vertex>();
        MillenniumPoles.emit((x, y, z, u, v, layer, paint, seed, edge, color) -> {
            assertEquals(MillenniumPoles.LAYER, layer);
            assertEquals(0, color, "Qualified shader owns the dynamic material colour");
            assertTrue(seed >= 0 && seed <= 5, "Only defined mechanical joints use the polar shader");
            animated.add(new Vertex(x, y, z, paint));
        });
        var hitByRadius = java.util.Arrays.stream(MillenniumOptics.class.getDeclaredMethods())
                .filter(method -> method.getName().startsWith("partAtRadius$") && method.getReturnType() == int.class
                        && java.util.Arrays.equals(method.getParameterTypes(), new Class<?>[]{float.class}))
                .findFirst().orElseThrow();
        var fallback = new java.util.ArrayList<Vertex>();
        MillenniumPoles.emitFallback((x, y, z, u, v, layer, paint, seed, edge, color) -> {
            assertEquals(MillenniumPoles.LAYER, layer);
            assertEquals(255, color >>> 24, "Fallback paint remains opaque");
            fallback.add(new Vertex(x, y, z, paint));
            paints.add(paint);
            double height = MillenniumPoles.HEIGHT + MillenniumPoles.SCALE * y;
            double radius = Math.hypot(height, Math.hypot(x, z) * MillenniumPoles.SCALE);
            assertTrue(radius > shell, "A polar platform must not look like a normal shell depth hit");
            // The Kotlin classifier is internal; inspect its test bridge without making it public in production.
            int part = assertDoesNotThrow(() -> (int) hitByRadius.invoke(MillenniumOptics.INSTANCE, (float) radius));
            assertEquals(-1, part, "Polar meshes are not shell or core hotspots");
            range[0] = Math.min(range[0], x);
            range[1] = Math.max(range[1], x);
            range[2] = Math.min(range[2], z);
            range[3] = Math.max(range[3], z);
        });
        assertFalse(animated.isEmpty());
        assertEquals(animated, fallback, "Downgrade preserves all vertices, their radius, and device paints");
        assertTrue(paints.size() >= 10);
        assertTrue(range[0] < -55 && range[1] > 58, "processor and amplifier");
        assertTrue(range[2] < -12 && range[3] > 24, "central deflector and forward magnetic yokes");
    }

    @Test void reducedMotionDoesNotDisplaceTheCollisionCentredFlareEnvelope() {
        var paths = new MillenniumFlares();
        paths.sample(64);
        var out = new java.util.ArrayList<Float>();
        var eye = new Matrix4f().translate(0, 0, -150);
        MillenniumFlux.emitFlares(paths, (x, y, z, color) -> {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            if (color == 0xeaff992d) { out.add(x); out.add(y); out.add(z); }
        }, eye, 64);
        int nonReduced = out.size();
        assertEquals(MillenniumFlares.LOOPS * MillenniumFlares.SEGMENTS * 2 * 2 * 3, nonReduced);
        var solid = new java.util.ArrayList<Float>();
        MillenniumFlux.emitFlares(paths, (x, y, z, color) -> {
            if (color == 0xeaff992d) { solid.add(x); solid.add(y); solid.add(z); }
        }, eye, 0);
        assertEquals(out, solid);
    }
}
