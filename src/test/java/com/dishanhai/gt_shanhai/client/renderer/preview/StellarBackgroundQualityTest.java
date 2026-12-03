package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StellarBackgroundQualityTest {
    private static final double UI_FRAME_BUDGET = 1000.0 / 60;

    @Test
    void cappedSceneKeepsItsQualityWhenTheInterfaceRunsAtFullFrameRate() {
        for (int sceneStep : new int[]{2, 3}) {
            var quality = new StellarBackgroundRenderer.AdaptiveQuality();
            for (int frame = 0; frame <= 360; frame++) {
                long now = Math.round(frame * UI_FRAME_BUDGET);
                assertEquals(3, quality.sample(now, () -> UI_FRAME_BUDGET));
                if (frame % sceneStep == 0) assertEquals(3, quality.sample(now, () -> UI_FRAME_BUDGET));
            }
        }
    }

    @Test
    void realSlowFramesStillLowerQuality() {
        var quality = new StellarBackgroundRenderer.AdaptiveQuality();
        int rank = 3;
        for (int frame = 0; frame <= 40; frame++) {
            rank = quality.sample(frame * 50L, () -> UI_FRAME_BUDGET);
        }
        assertEquals(2, rank);
    }
}
