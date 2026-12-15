package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMiniaturePose.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumMiniaturePoseTest {
    @Test
    void bothScalesKeepScreenPositionDepthAndUnitLightingAxes() {
        var camera = new Matrix4f().translation(.3f, -.4f, -7f).rotateY(.93f);
        var projection = new Matrix4f().perspective(1.2f, 1.6f, .05f, 600f);
        for (float scale : new float[]{BLOCK_SCALE, SOCKET_SCALE}) {
            var model = modelView(camera, scale, 300);
            var actual = new Matrix4f(projection).scale(scale).mul(model);
            var expected = new Matrix4f(projection).mul(camera).rotateX((float) Math.toRadians(12))
                    .rotateY(.34f + (float) Math.PI / 2).scale(scale);
            assertTrue(expected.equals(actual, 2e-5f));
            assertEquals(1f, model.determinant3x3(), 1e-5f);
            assertTrue(model.equals(modelView(camera, scale, 1500), 1e-6f));
            assertFalse(model.equals(modelView(camera, scale, 301), 1e-6f));
        }
    }

    @Test
    void displayCentersRemainOnTheirSocketsForEveryControllerHeading() {
        for (int i = 0; i < 4; i++) for (int side : new int[]{-1, 1}) {
            var heading = new Matrix4f().rotateY(i * (float) Math.PI / 2);
            var pose = socket(new Matrix4f(), heading, side);
            var p = heading.invert().transformPosition(pose.getTranslation(new Vector3f()));
            assertEquals(136.5, Math.hypot(p.x, p.z), 1e-4);
            assertEquals(9 * side, Math.toDegrees(Math.atan2(-p.z, p.x)), 1e-4);
            assertTrue(p.y - 121 * SOCKET_SCALE > 3.23);
            assertTrue(Math.abs(p.z) - 188 * SOCKET_SCALE > 6.5);
        }
    }

    @Test
    void offscreenAndDistantExhibitsAreCulledAndTheBlockFitsOneCell() {
        var projection = new Matrix4f().perspective(1.2f, 1.6f, .05f, 600f);
        assertTrue(visible(new Matrix4f().translation(0, 0, -32), projection));
        assertFalse(visible(new Matrix4f().translation(0, 0, -81), projection));
        assertFalse(visible(new Matrix4f().translation(20, 0, -4), projection));
        assertFalse(visible(new Matrix4f().translation(0, 0, 10), projection));
        assertTrue(BLOCK_SCALE * MillenniumFixtures.EXTENT < .5);
        assertTrue(BLOCK_HEIGHT - 121 * BLOCK_SCALE > 3. / 16);
        assertTrue(BLOCK_HEIGHT + 121 * BLOCK_SCALE < 1);
    }
}
