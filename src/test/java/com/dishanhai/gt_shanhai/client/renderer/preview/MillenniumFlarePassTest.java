package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFlares;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumFlarePassTest {
    private static List<Vector3f> render(MillenniumFlares paths, Matrix4f pose, double lightTick) {
        var vertices = new ArrayList<Vector3f>();
        MillenniumFlux.emitFlares(paths, (x, y, z, argb) -> vertices.add(new Vector3f(x, y, z)), pose, lightTick);
        assertEquals(MillenniumFlares.SEGMENTS * MillenniumFlares.LOOPS * 24, vertices.size());
        assertTrue(vertices.stream().allMatch(Vector3f::isFinite));
        return vertices;
    }

    @Test
    void worldAndReducedMotionShareEveryHazardEdgeAndOnlyTheInnerFilamentsShift() {
        var paths = new MillenniumFlares();
        paths.sample(432);
        var pose = new Matrix4f().translation(9, 2, -14).rotateY(.7f);
        var active = render(paths, pose, 432);
        var reduced = render(paths, pose, 0);
        assertNotEquals(active, reduced);
        for (int loop = 0; loop < MillenniumFlares.LOOPS; loop++) {
            for (int i = 0; i < MillenniumFlares.SEGMENTS; i++) {
                int index = (loop * MillenniumFlares.SEGMENTS + i) * 24;
                var left = active.get(index + 4);
                var right = active.get(index + 16);
                assertEquals(left, reduced.get(index + 4));
                assertEquals(right, reduced.get(index + 16));
                assertEquals(2 * MillenniumFlares.RADIUS, left.distance(right), 1e-5);
                var center = pose.transformPosition(paths.point(loop, i), new Vector3f());
                assertTrue(center.equals(new Vector3f(left).lerp(right, .5f), 1e-5f));
            }
        }
    }

    @Test
    void cameraAtTheTipAndScaledObservationDoNotProduceAnInvalidRibbon() {
        var paths = new MillenniumFlares();
        paths.sample(0);
        var tip = new Vector3f(paths.point(0, 16));
        var camera = new Matrix4f().translation(tip.negate());
        render(paths, camera, 0);
        var thumbnail = render(paths, new Matrix4f().scaling(.25f), 0);
        assertEquals(.5 * MillenniumFlares.RADIUS, thumbnail.get(4).distance(thumbnail.get(16)), 1e-5);
    }
}
