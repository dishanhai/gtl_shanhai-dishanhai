package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.gui.recipe.MillenniumRecipeAtlas.SIZE;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumRecipeAtlasTest {
    private static final byte[] ATLAS = MillenniumRecipeAtlas.bake();

    @Test
    void everyPanelCenterCarriesItsNormalAndCorrectKind() {
        assertEquals(1024, SIZE);
        assertEquals(SIZE * SIZE * 4, ATLAS.length);
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var center = project(panel.center());
            assertEquals(panel.normal().x(), sample(center, 0) / 127.5 - 1, .004);
            assertEquals(panel.normal().z(), sample(center, 1) / 127.5 - 1, .004);
            assertTrue(sample(center, 2) > 240);
            assertEquals(panel.hub() ? 255 : 128, sample(center, 3));
        }
    }

    @Test
    void insetFadesAcrossEachFanAndStopsAtThePhysicalGap() {
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var center = project(panel.center());
            var previous = project(panel.corners().getLast());
            for (var corner : panel.corners()) {
                var next = project(corner);
                var edge = new Vector2f(previous).lerp(next, .5f);
                assertEquals(127.5, sample(new Vector2f(center).lerp(edge, .5f), 2), 12);
                assertEquals(0, sample(new Vector2f(center).lerp(edge, 1.06f), 3));
                previous = next;
            }
        }
    }

    @Test
    void cageUsesOnlyRedAndGreenAndCoversBothDepthsAtSubpixelResolution() {
        boolean[] antialiased = new boolean[2];
        for (int y = 0; y < 144; y++) {
            for (int x = 0; x < 144; x++) {
                int offset = (y * SIZE + x) * 4;
                assertEquals(0, ATLAS[offset + 2]);
                assertEquals(0, ATLAS[offset + 3]);
                for (int c = 0; c < 2; c++) {
                    int value = Byte.toUnsignedInt(ATLAS[offset + c]);
                    antialiased[c] |= value > 0 && value < 255;
                }
            }
        }
        assertTrue(antialiased[0] && antialiased[1]);
        for (var rod : MillenniumGeometry.CAGE) {
            var middle = new Vector3f(rod.from()).lerp(rod.to(), .5f);
            var point = new Vector2f(middle.x, middle.y).mul(68f / MillenniumGeometry.CAGE_RADIUS).add(72, 72);
            // The nearest pixel center is at most sqrt(0.5) units from the segment.
            assertTrue(sample(point, middle.z >= 0 ? 0 : 1) >= 106);
        }
    }

    private static Vector2f project(Vector3fc point) {
        var n = new Vector3f(point).normalize();
        return new Vector2f(n.x, n.z).mul(.47f / (1f - n.y)).add(.5f, .5f).mul(SIZE);
    }

    private static int sample(Vector2f p, int channel) {
        return Byte.toUnsignedInt(ATLAS[((int) p.y * SIZE + (int) p.x) * 4 + channel]);
    }
}
