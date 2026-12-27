package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftProjectionTest {
    private final HelioliftProjection projection = new HelioliftProjection();
    private final HelioliftCamera camera = new HelioliftCamera();

    private static void check(Vector3f point, float x, float y, float z) {
        assertEquals(x, point.x, .00025f, "x");
        assertEquals(y, point.y, .00025f, "y");
        assertEquals(z, point.z, .00003f, "z");
    }

    @ParameterizedTest
    @CsvSource({"320,240,STANDARD,-20", "480,270,AB,1.5", "960,540,O,20", "1920,1080,STANDARD,0"})
    void levelViewKeepsTheOriginAndTheSignedAxes(int width, int height, Tier tier, double zoomSteps) {
        var desk = new HelioliftDesk(width, height);
        camera.turn(-camera.getYaw(), -camera.getPitch());
        camera.magnify(zoomSteps);
        projection.update(desk, camera, tier.width());

        float cx = desk.getCx(), cy = desk.getCy();
        float span = desk.getDiameter() * .94f * camera.getZoom() * 12f / tier.width();
        float dx = span * (float) Math.cos(.27), dy = span * (float) Math.sin(.27);
        check(projection.project(BlockPos.ZERO), cx, cy, 0);
        check(projection.project(new BlockPos(12, 0, 0)), cx + dx, cy + dy, 0);
        check(projection.project(new BlockPos(-12, 0, 0)), cx - dx, cy - dy, 0);
        check(projection.project(new BlockPos(0, 12, 0)), cx + dy, cy - dx, 0);
        check(projection.project(new BlockPos(0, 0, 12)), cx, cy, 12);
        check(projection.project(new BlockPos(0, 0, -12)), cx, cy, -12);
    }

    @Test
    void mixedAxesMatchTheShaderAndPreserveTheIncomingModelView() {
        var desk = new HelioliftDesk(854, 480);
        int width = Tier.AB.width();
        camera.turn((float) (Math.PI / 2) - camera.getYaw(), (float) (Math.PI / 6) - camera.getPitch());
        projection.update(desk, camera, width);

        // At 90° yaw the point becomes (-6, 8, -14), then pitch and the fixed bank apply.
        var rotated = projection.rotation().transformDirection(new Vector3f(14, 8, -6));
        check(rotated, -2.067536f, 15.023986f, -8.124356f);
        var marker = projection.project(new BlockPos(14, 8, -6));
        var view = new Matrix4f().translate(11f, -7f, 13f).scale(1.5f, 2f, .5f);
        assertSame(view, projection.transform(view));
        check(view.transformPosition(rotated), 11f + 1.5f * marker.x, -7f + 2f * marker.y,
                13f + .5f * (100f + 150f * marker.z / width));
    }

    @Test
    void eachUpdateReplacesTheEntireFrameAndZoomLeavesDepthAlone() {
        var desk = new HelioliftDesk(480, 270);
        var target = new BlockPos(-23, 7, 39);
        projection.update(desk, camera, Tier.STANDARD.width());
        var initial = projection.project(target);
        camera.magnify(3.5);
        assertEquals(initial, projection.project(target));
        projection.update(desk, camera, Tier.STANDARD.width());
        check(projection.project(target),
                desk.getCx() + (initial.x - desk.getCx()) * camera.getZoom(),
                desk.getCy() + (initial.y - desk.getCy()) * camera.getZoom(), initial.z);
        assertEquals(150f / Tier.STANDARD.width(), projection.transform(new Matrix4f()).m22(), .00001f);

        camera.turn(.8f, -.3f);
        projection.update(new HelioliftDesk(960, 540), camera, Tier.O.width());
        assertNotEquals(initial.z, projection.project(target).z);
        camera.reset();
        projection.update(desk, camera, Tier.STANDARD.width());
        assertEquals(initial, projection.project(target));
    }
}
