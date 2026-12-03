package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StellarSpectrumTest {
    @Test
    void planckLutRetainsPhysicalLuminosityAndChromaticity() {
        var warm = StellarSpectrum.xyz(3000);
        var solar = StellarSpectrum.xyz(5772);
        var hot = StellarSpectrum.xyz(35000);
        assertTrue(warm.y < solar.y && solar.y < hot.y);
        assertEquals(.4366, warm.x / (warm.x + warm.y + warm.z), .001);
        assertEquals(.3264, solar.x / (solar.x + solar.y + solar.z), .001);
        assertEquals(.2484, hot.x / (hot.x + hot.y + hot.z), .001);
        var warmRgb = StellarSpectrum.linearRgb(3000);
        var hotRgb = StellarSpectrum.linearRgb(35000);
        assertTrue(warmRgb.x > warmRgb.y && warmRgb.y > warmRgb.z);
        assertTrue(hotRgb.z > hotRgb.y && hotRgb.y > hotRgb.x);
    }

    @Test
    void profilesUseTheirOwnPhysicalAndDisplayParameters() {
        float[] temperatures = {3000, 5772, 9500, 22000, 3500, 35000, 50000, 0};
        for (int index = 0; index < temperatures.length; index++) {
            assertEquals(temperatures[index], StellarSpectrum.profile(index + 1, 4).temperature());
        }
        assertTrue(StellarSpectrum.profile(6, 4).displayGain() > StellarSpectrum.profile(4, 4).displayGain());
        assertTrue(StellarSpectrum.profile(5, 4).convection()[0] < StellarSpectrum.profile(2, 4).convection()[0]);
        float[] weights = new float[10];
        weights[1] = .5f;
        weights[4] = .5f;
        var mixed = StellarSpectrum.mix(weights);
        assertEquals(Math.sqrt(3000.0 * 22000), mixed.temperature(), .02);
    }
}
