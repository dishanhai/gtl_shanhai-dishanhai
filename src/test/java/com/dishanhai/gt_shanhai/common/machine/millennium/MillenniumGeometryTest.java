package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumGeometryTest {
    @Test
    void allFourShellsAreOutwardWoundAndClearEveryNeighbourAtAnyAngle() {
        float outside = MillenniumGeometry.SWEEP_RADIUS;
        assertEquals(4, MillenniumGeometry.LAYERS.size());
        for (var layer : MillenniumGeometry.LAYERS) {
            assertEquals(126, layer.panels().size());
            assertEquals(6, layer.panels().stream().filter(MillenniumGeometry.Panel::hub).count());
            float inside = Float.MAX_VALUE;
            for (var panel : layer.panels()) {
                assertEquals(panel.hub() ? 5 : 6, panel.corners().size());
                var center = panel.center();
                inside = Math.min(inside, center.length() - panel.thickness());
                var prior = panel.corners().getLast();
                for (var corner : panel.corners()) {
                    assertTrue(corner.length() < outside);
                    assertEquals(center.length(), corner.dot(panel.normal()), .001f);
                    var e = new Vector3f(corner).sub(prior);
                    assertTrue(e.cross(new Vector3f(center).sub(prior)).dot(panel.normal()) > 0);
                    prior = corner;
                }
            }
            outside = inside;
        }
        assertTrue(MillenniumGeometry.CAGE_RADIUS < outside);
    }

    @Test
    void eachLatticeNodeJoinsThreeStrutsAndTheSphereFitsBetweenThem() {
        var degree = new HashMap<Vector3fc, Integer>();
        for (var edge : MillenniumGeometry.CAGE) {
            degree.merge(edge.from(), 1, Integer::sum);
            degree.merge(edge.to(), 1, Integer::sum);
            var midpoint = new Vector3f(edge.from()).lerp(edge.to(), .5f);
            assertTrue(midpoint.length() > MillenniumGeometry.CORE_RADIUS);
        }
        assertEquals(80, degree.size());
        degree.forEach((point, count) -> {
            assertEquals(MillenniumGeometry.CAGE_RADIUS, point.length(), .001f);
            assertEquals(3, count);
        });
    }
}
