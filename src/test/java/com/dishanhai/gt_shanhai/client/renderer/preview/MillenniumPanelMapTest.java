package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumPanelMap.SIZE;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumPanelMapTest {
    private static final int[] PIXELS = MillenniumPanelMap.pixels();

    private static int sample(Vector3fc point) {
        var d = point.normalize(new Vector3f());
        int x = (int) (SIZE * (.5f + .42f * d.x / (1f - d.y)));
        int y = (int) (SIZE * (.5f + .42f * d.z / (1f - d.y)));
        return PIXELS[y * SIZE + x];
    }

    @Test
    void centersAndLightsFollowTheActualPlateAxes() {
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var center = panel.center();
            int pixel = sample(center);
            assertEquals(255, pixel & 255);
            assertEquals(panel.hub() ? 255 : 0, pixel >> 16 & 255);
            if (panel.hub()) continue;
            var u = new Vector3f(panel.corners().getFirst()).sub(center);
            var v = panel.normal().cross(u, new Vector3f());
            float offset = .344f * (1f - MillenniumGeometry.BEVEL_INSET);
            assertTrue((sample(new Vector3f(center).fma(offset, v)) >> 16 & 255) > 0);
            assertTrue((sample(new Vector3f(center).fma(-offset, v)) >> 16 & 255) > 0);
        }
    }

    @Test
    void bevelsStopAtRealSlitsAndTipsCrossTheEquator() {
        int tips = 0;
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var a = panel.corners().getLast();
            for (var b : panel.corners()) {
                var midpoint = new Vector3f(a).lerp(b, .5f);
                var bevel = panel.center().lerp(midpoint, 1f - MillenniumGeometry.BEVEL_INSET / 2);
                assertTrue((sample(bevel) >> 8 & 255) > 0);
                // Undo the 12.4% inset to reach the original shared edge, now an open gap.
                assertEquals(0, sample(panel.center().lerp(midpoint, 1f / .876f)));
                var tip = panel.center().lerp(b, .86f);
                if (tip.y > 0) {
                    assertEquals(255, sample(tip) & 255);
                    tips++;
                }
                a = b;
            }
        }
        assertTrue(tips > 0);
    }

    @Test
    void filteredChannelsArePremultipliedAndTextureBordersStayBlack() {
        assertEquals(SIZE * SIZE, PIXELS.length);
        int partial = 0;
        for (int i = 0; i < PIXELS.length; i++) {
            int pixel = PIXELS[i];
            if (i % SIZE == 0 || i % SIZE == SIZE - 1 || i / SIZE == 0 || i / SIZE == SIZE - 1) {
                assertEquals(0, pixel);
            }
            int cover = pixel & 255;
            if (cover > 0 && cover < 255) partial++;
            assertTrue((pixel >> 8 & 255) <= cover && (pixel >> 16 & 255) <= cover);
            assertTrue((pixel >>> 24) <= cover && (pixel >>> 24) >= Math.round(.4f * cover));
        }
        assertTrue(partial > 0);
    }
}
