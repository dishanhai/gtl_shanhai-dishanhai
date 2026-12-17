package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumLightTest {
    @Test
    void discOrientationMatchesTheVanillaSkyEvenWhenTheCameraTurns() {
        var view = new Matrix4f().rotationYXZ(.91f, -.38f, .14f).translate(140, -32, 45);
        for (int i = 0; i < 32; i++) {
            float angle = (float) (Math.TAU * i / 32);
            var sky = MillenniumLight.sky(view, angle, true, 0, 0, 0, 1);
            var quad = new Matrix4f(view).rotateY((float) (-Math.PI / 2)).rotateX(angle);
            var sun = new Vector3f(sky.sun().x, sky.sun().y, sky.sun().z);
            var u = new Vector3f(sky.skyAxis().x, sky.skyAxis().y, sky.skyAxis().z);
            assertTrue(quad.transformDirection(0, 1, 0, new Vector3f()).equals(sun, 1e-5f));
            assertTrue(quad.transformDirection(1, 0, 0, new Vector3f()).equals(u, 1e-5f));
            assertTrue(quad.transformDirection(0, 0, 1, new Vector3f()).equals(u.cross(sun), 1e-5f));
            assertEquals(0f, sky.sun().w * sky.skyAxis().w);
        }
    }

    @Test
    void moonlightFollowsAllEightPhasesAndWeather() {
        float[] phases = {1, .75f, .5f, .25f, 0, .25f, .5f, .75f};
        for (int i = 0; i < phases.length; i++) {
            var night = MillenniumLight.sky(new Matrix4f(), (float) Math.PI, true, .5f, .5f, i, phases[i]);
            assertEquals(i, night.moonPhase());
            assertEquals(.375f * phases[i], night.skyAxis().w);
            assertEquals(0f, night.sun().w);
            assertTrue(night.extended());
        }
        var day = MillenniumLight.sky(new Matrix4f(), 0, true, 0, 0, 4, 0);
        assertEquals(1f, day.sun().w);
        assertEquals(0f, day.skyAxis().w);
    }

    @Test
    void overcastOrSkylessWorldKeepsItsGeometryAndStudioViewsHaveNoCelestialDisc() {
        for (float angle : new float[]{0, (float) Math.PI}) {
            for (boolean hasSky : new boolean[]{false, true}) {
                var dark = MillenniumLight.sky(new Matrix4f(), angle, hasSky, hasSky ? 1 : 0, 0, 0, 1);
                assertTrue(dark.extended());
                assertTrue(dark.worldSpace());
                assertEquals(0f, dark.sun().w + dark.skyAxis().w);
            }
        }
        var display = MillenniumLight.fixed(new Vector4f(0, 1, 0, .86f));
        assertTrue(display.extended());
        assertFalse(display.worldSpace());
        assertEquals(new Vector4f(0f), display.skyAxis());
        var fallback = MillenniumLight.fixed(new Vector4f(0, 0, 0, 1));
        assertFalse(fallback.extended());
        assertFalse(fallback.worldSpace());
        assertEquals(0f, fallback.skyAxis().w);
    }

    @Test
    void liveObservationResumesAtWorldPhaseAndUsesIndependentColourAndLensTargets() {
        var optics = MillenniumOptics.INSTANCE;
        assertEquals(2000.5, optics.pose(126., 2000., 2000.5, false, true));
        assertEquals(2000.5, optics.pose(126., 2000., 2000.5, true, true));
        assertEquals(126., optics.pose(126., 2000., 2000.5, false, false));
        assertEquals(126.5, optics.pose(126., 2000., 2000.5, true, false));
        assertNotSame(MillenniumBloom.WORLD, MillenniumBloom.TERMINAL);
        assertNotSame(MillenniumBloom.WORLD.lenses, MillenniumBloom.TERMINAL.lenses);
    }
}
