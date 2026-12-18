package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaRenderer.Layers;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaPreviewTest {
    @Test void scrubUsesWorldTimelineWithoutAPlaybackClock() {
        var live = AsteriaCycle.previewFrame(184 / 320f, 184, true, false);
        assertEquals((int) (65535 * ((184 / 320f - .08f) / .775f)), live.cut());
        assertEquals(1, live.laser());
        assertEquals(1, live.flow(1));
        var paused = AsteriaCycle.previewFrame(live.phase(), 184, false, false);
        assertEquals(live.cut(), paused.cut());
        assertEquals(live.orbit(), paused.orbit());
        assertEquals(0, paused.flow(.5f));
        assertEquals(0, paused.laser());
        assertEquals(65535, AsteriaCycle.previewFrame(1, 320, false, false).cut());
        assertEquals(0, AsteriaCycle.previewFrame(0, 0, false, false).cut());
        var still = AsteriaCycle.previewFrame(live.phase(), 184, true, true);
        assertEquals(live.cut(), still.cut());
        assertEquals(0, still.orbit());
        assertEquals(0, still.yaw());
        assertEquals(0, still.clock());
    }

    @Test void cameraFitsNarrowAndWideViewportsAtNativeZoom() {
        for (int width : new int[] {170, 640, 1920}) {
            for (var layers : new Layers[]{Layers.ALL, Layers.EQUATOR, Layers.OBLIQUE, Layers.ORE, Layers.BRIDGE}) {
                float yaw = layers == Layers.OBLIQUE ? -92 : layers == Layers.BRIDGE ? 21 : 18;
                float pitch = layers == Layers.ALL || layers == Layers.ORE ? 25 : layers == Layers.BRIDGE ? 14 : 42;
                var view = new AsteriaPreview.View(width, 640, yaw, pitch, 1, layers,
                        AsteriaCycle.previewFrame(0, 0, false, false));
                var pose = view.pose();
                var projection = view.projection(pose);
                assertEquals(projection.m00() * width, projection.m11() * 640, 1e-4f);
                var transform = projection.mul(pose);
                var center = layers == Layers.BRIDGE ? new Vector3f(0, -4, 141) : new Vector3f();
                assertTrue(transform.transformPosition(center).length() < 1e-4f);
                if (layers.bridge()) {
                    for (int x : new int[]{-23, 23}) for (int y : new int[]{-17, 9}) for (int z : new int[]{131, 151})
                        assertInside(transform.transformPosition(new Vector3f(x, y, z)));
                }
                if (layers.asteroid()) {
                    for (var p : new Vector3f[]{new Vector3f(0, 0, 36), new Vector3f(0, 36, 0), new Vector3f(-36, 0, 0)})
                        assertInside(transform.transformPosition(p));
                }
                if (layers.equator()) for (int i = 0; i < 360; i += 5) {
                    var edge = new Vector3f(129, 23, 0).rotateY((float) Math.toRadians(i));
                    assertInside(transform.transformPosition(edge));
                }
                if (layers.oblique()) {
                    var axis = new Vector3f(-.70062927f, .5f, -.50903696f).normalize();
                    var edge = new Vector3f(0, 1, 0).cross(axis).normalize(172);
                    for (int i = 0; i < 360; i += 5) {
                        var point = new Vector3f(edge).rotateAxis((float) Math.toRadians(i), axis.x, axis.y, axis.z);
                        assertInside(transform.transformPosition(point.fma(12, axis)));
                    }
                }
            }
        }
    }

    private static void assertInside(Vector3f p) {
        assertTrue(Math.abs(p.x) < .891f && Math.abs(p.y) < .891f && Math.abs(p.z) < 1, p::toString);
    }

    @Test void individualComponentsFilterTheAssociatedWorkEffects() {
        assertTrue(Layers.EQUATOR.transfer() && !Layers.EQUATOR.cutters());
        assertTrue(!Layers.OBLIQUE.transfer() && Layers.OBLIQUE.cutters());
        assertTrue(Layers.ORE.cutters() && Layers.ORE.transfer() && Layers.ORE.asteroid());
        assertFalse(Layers.BRIDGE.cutters() || Layers.BRIDGE.transfer());
    }
}
