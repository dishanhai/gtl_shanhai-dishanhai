package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.*;
import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftObservatory.Frame;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftLensTest {
    private final HelioliftLens lens = new HelioliftLens();
    private final HelioliftCamera camera = new HelioliftCamera();

    @ParameterizedTest @EnumSource(Tier.class)
    void worldCameraMatchesEastControllerAndOpticalNorthWithoutMovingLevelMatrices(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        float radius = HelioliftWorldArt.radius(layout);
        var view = new Matrix4f().translation(-2, -5, -360);
        var projection = new Matrix4f().setPerspective(1.2f, 1.6f, .05f, 900);
        lens.world(view, projection, radius);
        assertEquals(new Matrix4f().translation(-2, -5, -360), view);
        assertEquals(projection, new Matrix4f().set(lens.projectionMatrix));
        var modelView = new Matrix4f().set(lens.viewMatrix).mul(new Matrix4f().set(lens.modelMatrix));
        var east = modelView.transform(new Vector4f(0, 1.931344f, 0, 1));
        assertEquals(layout.controller().getX() - .5f, east.x + 2, .0001f);
        assertEquals(-5, east.y, .0001f);
        assertEquals(radius - 5, modelView.transform(new Vector4f(-1, 0, 0, 1)).y, .0001f);
        assertEquals(-5, lens.eye.x, .0001f);
        assertEquals(2, lens.eye.y, .0001f);
        assertEquals(360, lens.eye.z, .0001f);
        int[] viewport = {12, 17, 2048, 1280}, bounds = new int[4];
        lens.compositeBounds(viewport, bounds, 256);
        assertTrue(bounds[0] > viewport[0] && bounds[2] < viewport[2]);
        assertTrue(bounds[0] < 1024 && bounds[0] + bounds[2] > 1024);
        lens.world(new Matrix4f(), projection, radius);
        lens.compositeBounds(viewport, bounds, 256);
        assertArrayEquals(viewport, bounds);
    }

    @Test void shellReuseTracksTheLastDrawNotThePreviousDisplayTime() {
        var previous = new Frame(View.OVERVIEW, Spectrum.G, 6.015f, true, false, 255, -1, -128);
        var focus = new Frame(View.OVERVIEW, Spectrum.G, 6.025f, true, false, 243, 4, -128);
        assertTrue(focus.retainsShell(previous, 6));
        assertFalse(focus.retainsShell(null, 6));
        assertFalse(focus.retainsShell(previous, 5.99f));
        assertFalse(previous.retainsShell(focus, 6));
        assertFalse(new Frame(View.OVERVIEW, Spectrum.G, 6.025f, true, false, 243, 4, 0)
                .retainsShell(previous, 6));
        assertFalse(new Frame(View.OVERVIEW, Spectrum.O, 6.025f, true, false, 243, 4, -128)
                .retainsShell(previous, 6));
        assertFalse(new Frame(View.MATCH, Spectrum.G, 6.025f, true, false, 243, 4, -128)
                .retainsShell(previous, 6));
        assertFalse(new Frame(View.OVERVIEW, Spectrum.G, 6.025f, false, false, 243, 4, -128)
                .retainsShell(previous, 6));
    }

    @Test void onlyAnEnabledOutletChangesTheOpticalFocus() {
        var unselected = new Frame(View.OVERVIEW, Spectrum.G, 6, true, false, 1, -1, -128);
        for (int focus : new int[]{-1, 1, 7, 8, 32}) {
            assertEquals(unselected, new Frame(View.OVERVIEW, Spectrum.G, 6, true, false, 1, focus, -128));
        }
        assertNotEquals(unselected, new Frame(View.OVERVIEW, Spectrum.G, 6, true, false, 1, 0, -128));
    }

    @Test void referenceLensHasTheAuthoredAsymmetricPrincipalPoint() {
        lens.update(1131, 833, View.MATCH, Spectrum.O, camera);
        var centre = lens.project(0, 0, 0);
        assertEquals(602., 1131 * centre.x, .001);
        assertEquals(432., 833 * centre.y, .001);
        assertEquals(6.74736 * 2.4, lens.eye.length(), .0001);
        assertEquals(1. / Math.tan(Math.toRadians(30.158 / 2)), lens.projectionMatrix[5], .00001);
        assertEquals(2.4, lens.modelMatrix[0], .000001);
    }

    @Test void allDetailZoomStepsStillChangeMagnificationOutsideTheHardware() {
        assertArrayEquals(new View[]{View.MATCH, View.OVERVIEW, View.DETAIL, View.SECTION}, View.values());
        double previous = 0;
        camera.magnify(-100);
        for (int i = 0; i < 15; i++) {
            lens.update(1920, 1080, View.DETAIL, Spectrum.O, camera);
            double distance = lens.eye.distance(0, (float) (View.DETAIL.target * 2.4), 0);
            double mag = lens.projectionMatrix[5] / distance;
            assertTrue(mag > previous);
            assertTrue(lens.eye.length() >= 2.22999 * 2.4);
            previous = mag;
            camera.magnify(1);
        }
    }

    @ParameterizedTest @EnumSource(View.class)
    void cameraAndLabelsUseTheSameTransformEvenOffAxisAndAtMaximumZoom(View view) {
        for (var star : Spectrum.values()) {
            for (int i = 0; i < 8; i++) {
                camera.turn(.72f, i < 4 ? .76f : -1f);
                camera.magnify(i % 2 == 0 ? 100 : -100);
                lens.update(879, 1432, view, star, camera);
                var matrix = new Matrix4f().set(lens.projectionMatrix).mul(new Matrix4f().set(lens.viewMatrix))
                        .mul(new Matrix4f().set(lens.modelMatrix));
                assertTrue(lens.eye.length() / lens.modelMatrix[0] >= 2.22999f);
                var position = new Vector4f(.68f, -1.21f, .75f, 1);
                var point = lens.project(position.x, position.y, position.z);
                matrix.transform(position);
                assertEquals((1 + position.x / position.w) * .5f, point.x, .00001f);
                assertEquals((1 - position.y / position.w) * .5f, point.y, .00001f);
            }
        }
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void eachObservedChannelHasOneUniqueOutletOppositeItsPartner(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var beams = layout.beams();
        int count = beams.size();
        var desk = new HelioliftDesk(480, 270);
        var projection = new HelioliftProjection();
        int active = 0;
        lens.update(desk.getSplit() - desk.getViewportX(), desk.getDock() - desk.getHead(), View.OVERVIEW,
                Spectrum.O, camera);
        projection.observe(desk, lens);
        for (int i = 0; i < count; i++) {
            int assigned = HelioliftProjection.outlet(count, i);
            int mask = HelioliftProjection.lights(count, 1 << i);
            assertEquals(1 << assigned, mask);
            assertEquals(0, active & mask);
            active |= mask;
            var beam = beams.get(i);
            var opposite = beam.sink().multiply(-1);
            int other = java.util.stream.IntStream.range(0, count)
                    .filter(n -> beams.get(n).sink().equals(opposite)).findFirst().orElseThrow();
            assertEquals(assigned ^ 1, HelioliftProjection.outlet(count, other));
            var a = projection.path(layout, i, beam.source());
            var b = projection.path(layout, i, beam.sink());
            var mid = projection.path(layout, i, beam.path().get(beam.path().size() / 2));
            assertTrue(a.isFinite() && b.isFinite() && mid.isFinite());
            assertTrue(a.distance(b) > 1);
            assertTrue(mid.distance(a) < a.distance(b) && mid.distance(b) < a.distance(b));
        }
        assertEquals(count, Integer.bitCount(active));
        assertEquals(0, HelioliftProjection.lights(count, 0));
        assertEquals(active, HelioliftProjection.lights(count, 255));
        assertEquals(-1, HelioliftProjection.outlet(count, -1));
        assertEquals(-1, HelioliftProjection.outlet(count, count));
        assertThrows(IllegalStateException.class, () -> projection.project(BlockPos.ZERO));
        projection.update(desk, camera, tier.width());
        assertEquals(projection.project(beams.get(0).sink()), projection.path(layout, 0, beams.get(0).sink()));
    }
}
