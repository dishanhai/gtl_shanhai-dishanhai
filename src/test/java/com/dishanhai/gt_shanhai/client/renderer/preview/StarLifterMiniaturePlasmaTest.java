package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMiniatureRenderer.*;
import static org.junit.jupiter.api.Assertions.*;

class StarLifterMiniaturePlasmaTest {
    @Test
    void exhibitPowersCollectorsAndCoronaOnItsOwnPlaybackClock() {
        var blueWhite = StellarSpectrum.profile(0, 1);
        for (double ticks : new double[]{0, 120.25, 10000}) {
            var activity = stellarActivity(ticks);
            assertEquals(ticks, activity.ringTicks());
            assertEquals(1f, activity.ignition(), 1e-5f);
            assertTrue(activity.load() > 0 && activity.hasStreamSignal() && activity.canEmitMotes());
            assertEquals(0, activity.nodeFaults());
            assertEquals(1f, activity.reserveFraction());
            assertEquals(blueWhite.temperature(), activity.stellarProfile().temperature());
            assertArrayEquals(blueWhite.convection(), activity.stellarProfile().convection());
            var radius = activity.radius();
            assertTrue(radius.coronaRadius() > radius.photosphereRadius() + radius.chromosphereThickness());
            assertTrue(radius.photosphereRadius() + radius.radiusPerturbation() <= radius.maxSafeRadius());
            assertTrue(radius.photosphereRadius() < radius.collectionRadius());
            assertEquals(radius.radiusPerturbation(), stellarActivity(ticks).radius().radiusPerturbation());
        }
        assertNotEquals(stellarActivity(0).radius().radiusPerturbation(),
                stellarActivity(120.25).radius().radiusPerturbation());
    }

    @Test
    void shaderAndBakedSphereShareRadiusAndDepthWithoutMovingTheRings() {
        var model = new Matrix4f().translation(.72f, -.51f, -5.4f).rotateX(.32f).rotateY(-.7f).scale(SCALE);
        var rings = new Matrix4f(model);
        var activity = stellarActivity(120.25);
        var eye = localEye(model);
        var viewOrigin = model.transformPosition(new Vector3f((float) eye.x, (float) eye.y, (float) eye.z));
        assertTrue(viewOrigin.length() < 2e-6f);
        var pole = new Vector3f(0, (float) StarLifterGeometry.STAR_RADIUS, 0);
        var expected = rings.transformPosition(new Vector3f(pole));
        var actual = model.transformPosition(pole.mul(activity.stellarScale()));
        assertEquals(StarLifterGeometry.STAR_RADIUS, activity.photosphereRadius(), 1e-6);
        assertTrue(expected.equals(actual, 1e-6f));
        assertEquals(.1479f, actual.distance(rings.getTranslation(new Vector3f())), 1e-6f);
        assertEquals(rings, model);
    }
}
