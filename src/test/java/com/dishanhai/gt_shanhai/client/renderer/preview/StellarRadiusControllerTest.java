package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarRadiusControllerTest {
    @Test
    void resolvesEightCalibratedRadiiAndIndependentAtmosphericBounds() {
        float[] ratios = {.35f, .46f, .54f, .64f, .78f, .73f, .83f, .88f};
        var envelope = StellarRadiusController.geometry();
        for (int i = 0; i < ratios.length; i++) {
            var star = StellarRadiusController.settled(i + 1, 4, 30);
            assertEquals(ratios[i], star.currentRadius() / envelope.maxSafeRadius(), 1e-6, "stage " + (i + 1));
            assertEquals(star.currentRadius(), star.targetRadius());
            assertTrue(star.coronaRadius() > star.photosphereRadius() + star.chromosphereThickness());
            assertTrue(star.radiationRadius() >= star.coronaRadius());
            assertTrue(star.collectionRadius() > star.maxSafeRadius());
            assertTrue(star.withDisplayScale(.8f).radiationRadius() > star.collectionRadius());
            assertTrue(star.photosphereRadius() + star.radiusPerturbation() + star.prominenceMaxHeight() <= star.maxSafeRadius() + 1e-6);
            assertTrue(star.solidAngle(1) > star.solidAngle(10));
        }
        var red = StellarRadiusController.settled(5, 4, 30);
        var blue = StellarRadiusController.settled(6, 4, 30);
        assertTrue(red.physicalRadiatingArea() > blue.physicalRadiatingArea());
        assertTrue(red.visualRadius() > blue.visualRadius());
        assertTrue(red.coronaRadius() < blue.coronaRadius());
        assertEquals(blue.physicalRadius(), blue.withDisplayScale(.8f).physicalRadius());
        assertEquals(blue.collectionRadius(), blue.withDisplayScale(.8f).collectionRadius());
        assertEquals(blue.maxSafeRadius(), blue.withDisplayScale(.8f).maxSafeRadius());
    }

    @Test
    void testsEveryRingSweepAndCollectorClearanceAtMaximumPreviewSize() {
        var envelope = StellarRadiusController.geometry();
        var controller = new StellarRadiusController();
        var red = controller.sample(5, 4, 0, new StellarRadiusController.Overrides(1, 2.6f, 3));
        var blue = controller.sample(6, 4, 0, new StellarRadiusController.Overrides(1, 2.6f, 3));
        float limit = Math.max(red.photosphereRadius() + red.radiusPerturbation() + red.prominenceMaxHeight(),
                blue.photosphereRadius() + blue.radiusPerturbation() + blue.prominenceMaxHeight());
        assertTrue(limit <= envelope.maxSafeRadius() + 1e-6);
        assertTrue(limit < envelope.fixedClearance());
        for (int i = 0; i < StarLifterGeometry.RINGS.size(); i++) {
            var ring = StarLifterGeometry.RINGS.get(i);
            var sweep = envelope.rings().get(i);
            var nearestFace = new Vector3d(3, 0, 0);
            StarLifterGeometry.ring(i, (surface, a, b, c, d) -> {
                var center = new Vector3d((a.x() + b.x() + c.x() + d.x()) * .25,
                        (a.y() + b.y() + c.y() + d.y()) * .25, (a.z() + b.z() + c.z() + d.z()) * .25);
                if (center.lengthSquared() < nearestFace.lengthSquared()) nearestFace.set(center);
            });
            assertTrue(sweep.inner() > limit);
            assertTrue(nearestFace.length() >= sweep.inner());
            assertTrue(sweep.outer() > sweep.inner());
            assertTrue(sweep.halfHeight() >= ring.height() * .48);
            int period = Math.abs(ring.spatialPeriod() + ring.rimPeriod());
            for (int tick = 0; tick <= period; tick++) {
                var orientation = ring.orientation(tick);
                var boundary = orientation.transform(new Vector3d(sweep.inner(), 0, 0));
                assertEquals(sweep.inner(), boundary.length(), 2e-6, "swept radius at tick " + tick);
                assertTrue(boundary.length() > limit);
                assertTrue(orientation.transform(new Vector3d(nearestFace)).length() > limit);
            }
        }
        assertTrue(envelope.rings().getFirst().inner() < StarLifterGeometry.collectorFaceRadius() - .07);
    }

    @Test
    void reverseAndInterruptWithoutRadiusOrSpectralDiscontinuity() {
        var controller = new StellarRadiusController();
        var small = controller.sample(1, 4, 100);
        var first = controller.sample(8, 4, 110);
        assertEquals(small.currentRadius(), first.currentRadius());
        var before = controller.sample(8, 4, 127.999);
        var forward = controller.sample(8, 4, 128);
        var interrupted = controller.sample(2, 4, 128);
        var after = controller.sample(2, 4, 128.001);
        assertEquals(forward.currentRadius(), interrupted.currentRadius());
        assertArrayEquals(forward.spectralWeights(), interrupted.spectralWeights());
        assertTrue(forward.currentRadius() > small.currentRadius());
        assertEquals(forward.currentRadius() - before.currentRadius(), after.currentRadius() - interrupted.currentRadius(), 1e-7);
        var paused = controller.sample(2, 4, 128.001);
        assertEquals(after.radiusPerturbation(), paused.radiusPerturbation());
        assertEquals(after.currentRadius(), paused.currentRadius());
        assertArrayEquals(after.spectralWeights(), paused.spectralWeights());
        for (int tick = 129; tick < 240; tick++) {
            var sample = controller.sample(2, 4, tick);
            float sum = 0;
            for (float weight : sample.spectralWeights()) {
                assertTrue(weight >= -1e-6f && weight <= 1f + 1e-6f);
                sum += weight;
            }
            assertEquals(1, sum, 1e-6);
            assertTrue(sample.occupancy() < 1.0f);
        }
        var settled = controller.sample(2, 4, 240);
        assertEquals(1, settled.transitionProgress());
        assertEquals(1, settled.spectralWeights()[2]);
        assertEquals(settled.targetRadius(), settled.currentRadius());
    }
}
