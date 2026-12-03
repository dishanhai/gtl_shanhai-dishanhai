package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static com.dishanhai.gt_shanhai.client.renderer.preview.CoronaProfile.Morphology.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.CoronaProfile.Parameter.*;
import static org.junit.jupiter.api.Assertions.*;

class StellarCoronaSystemTest {
    @Test
    void allStageProfilesBlendWithRadiusAndKeepIndependentSpectra() {
        var stages = new CoronaProfile.Morphology[]{COMPACT, HELMET_STREAMER, DIFFUSE, RADIAL_WIND, CLUMPED,
                RADIAL_WIND, WIND_SHOCK, ORIGIN_PHASE};
        float[][] extents = {{.08f, .18f}, {.15f, .35f}, {.03f, .10f}, {.20f, .45f}, {.30f, .65f},
                {.35f, .70f}, {.45f, .85f}, {.20f, .50f}};
        for (int stage = 1; stage <= stages.length; stage++) {
            var size = StellarRadiusController.settled(stage, 4, 120);
            var profile = CoronaProfile.mix(size.spectralWeights());
            float normalized = size.coronaRadius() / size.photosphereRadius() - 1;
            assertEquals(stages[stage - 1], profile.primaryMorphology());
            assertTrue(normalized >= extents[stage - 1][0] - 1e-6 && normalized <= extents[stage - 1][1] + 1e-6);
            assertNotEquals(StellarSpectrum.profile(stage, 4).temperature(), profile.value(CORONA_TEMPERATURE));
            assertTrue(size.coronaRadius() > size.photosphereRadius() + size.radiusPerturbation());
        }
        float[] mix = new float[StellarRadiusController.PROFILE_IDS.size()];
        mix[1] = .25f;
        mix[4] = .75f;
        var profile = CoronaProfile.mix(mix);
        assertTrue(profile.morphologyWeights()[COMPACT.ordinal()] > 0);
        assertTrue(profile.morphologyWeights()[RADIAL_WIND.ordinal()] > .55f);
        float total = 0;
        for (float weight : profile.morphologyWeights()) total += weight;
        assertEquals(1, total, 1e-6f);
        assertTrue(CoronaProfile.outerRadius(mix, 5, 2) - 5 <= profile.value(MAX_DISPLAY_THICKNESS) + 1e-6f);
    }

    @Test
    void everyEventHasAReproducibleLocalEnvelopeAndExpires() {
        var profile = CoronaProfile.mix(StellarRadiusController.settled(8, 4, 0).spectralWeights());
        var activity = new StarLifterEffects.Activity(1, .7f, .2f, 0, 1, 20, 1, 1, 0,
                4, 0, .8f, 1, -1, 0, 0, 0, 4, 1, 8,
                new StarLifterMaterialRender.Reconstruction(4, 4, 112));
        for (var kind : CoronaEvents.Kind.values()) {
            var first = CoronaEvents.sample(profile, 42, 60, activity, 1, kind, 30);
            var repeat = CoronaEvents.sample(profile, 42, 60, activity, 1, kind, 30);
            assertTrue(Arrays.equals(first, repeat));
            var grown = CoronaEvents.sample(profile, 42, 42 + kind.growth, activity, 1, kind, 42)[kind.ordinal()];
            assertNotNull(grown);
            assertTrue(grown.strength() > .1f);
            assertEquals(1f, grown.x() * grown.x() + grown.y() * grown.y() + grown.z() * grown.z(), 1e-5f);
            assertNull(CoronaEvents.sample(profile, 42, 42 + kind.duration, activity, 1, kind, 42)[kind.ordinal()]);
        }
    }
}
