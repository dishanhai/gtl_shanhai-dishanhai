package com.dishanhai.gt_shanhai.client.gui.recipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecipeSceneMotionTest {
    @Test void opensOnceAndRetargetsFromTheDisplayedBlend() {
        var motion = new RecipeSceneMotion();
        motion.sample(100, 0, "harvest", false, 0, 0, .2f);
        assertEquals(0, motion.structure());
        for (long t = 116; t <= 1300; t += 16) motion.sample(t, 0, "harvest", false, 0, 0, .2f);
        assertEquals(1, motion.structure());
        double phase = motion.getPhase();
        motion.sample(1316, 0, "harvest", false, .5f, 0, .2f);
        assertEquals(1, motion.identity());
        assertTrue(motion.getPhase() > phase);
        assertTrue(motion.getPointerX() > 0 && motion.getPointerX() < .5f);
        assertEquals(0, motion.pulse());

        motion.sample(3316, 0, "harvest", false, .5f, 0, .2f, true);
        assertEquals(1, motion.structure());

        motion.sample(3332, 3, "harvest", false, 0, 0, .8f);
        float outgoing = weight(motion, 0), incoming = weight(motion, 3);
        assertEquals(1, outgoing + incoming, .001f);
        assertTrue(incoming > 0 && incoming < .5f);
        assertTrue(motion.pulse() > .8f);
        assertTrue(motion.load() > .2f && motion.load() < .8f);
        motion.sample(3332, 0, "harvest", false, 0, 0, .2f);
        assertEquals(incoming, weight(motion, 3));
        motion.sample(3348, 0, "harvest", false, 0, 0, .2f);
        assertTrue(weight(motion, 3) < incoming);
        assertEquals(1, motion.structure());
    }

    @Test void reducedMotionFreezesCameraAndPhaseAndSettlesPresentation() {
        var motion = new RecipeSceneMotion();
        motion.sample(1, 1, "a", false, .5f, -.2f, .2f);
        motion.sample(21, 2, "b", true, 1, -1, .5f);
        assertEquals(0, motion.getPhase());
        assertEquals(0, motion.getPointerX());
        assertEquals(0, motion.getPointerY());
        assertEquals(1, weight(motion, 2));
        assertEquals(0, weight(motion, 1));
        assertEquals(1, motion.data());
        assertEquals(0, motion.pulse());
        motion.sample(2021, 2, "b", false, 0, 0, .5f);
        assertEquals(0, motion.getPhase());
        assertEquals(0, motion.identity());
    }

    @Test void supportsAThemeIdBeyondTheFourBuiltInModels() {
        var motion = new RecipeSceneMotion();
        motion.sample(100, 2, "a", true, 0, 0, .2f);
        motion.sample(116, 27, "b", false, 0, 0, .2f);
        assertEquals(1, weight(motion, 2) + weight(motion, 27), .001f);
        assertTrue(weight(motion, 27) > 0);
    }

    @Test void primordialBootUsesItsOwnDurationAndCanSettleImmediately() {
        var motion = new RecipeSceneMotion(2.7);
        motion.sample(100, 4, "standby", false, 0, 0, 0);
        for (long t = 110; t <= 1450; t += 10) {
            motion.sample(t, 4, "standby", false, 0, 0, 0);
        }
        assertEquals(.5f, motion.bootProgress(), .001f);
        motion.sample(1460, 4, "standby", true, 0, 0, 0, true);
        assertEquals(1, motion.bootProgress());
        double phase = motion.getPhase();
        motion.sample(1470, 4, "running", false, 0, 0, .5f, true);
        assertEquals(1, motion.bootProgress());
        assertTrue(motion.getPhase() > phase);
    }

    @Test void bootDeadlineAdvancesAcrossRenderHitchesWithoutAdvancingTheMechanicalPhase() {
        var motion = new RecipeSceneMotion(2.7);
        motion.sample(100, 4, "standby", false, 0, 0, 0);
        motion.sample(1450, 4, "standby", false, 0, 0, 0, true, 0);
        motion.advanceBootTo(.5);
        assertEquals(.5f, motion.bootProgress());
        assertEquals(0, motion.getPhase());

        motion.sample(2800, 4, "standby", false, 0, 0, 0, true, 0);
        motion.advanceBootTo(1);
        motion.advanceBootTo(.5);
        assertEquals(1, motion.bootProgress());
        motion.sample(2816, 4, "running", false, 0, 0, .7f, true, .7f);
        assertTrue(motion.getPhase() > 0);
    }

    private static float weight(RecipeSceneMotion motion, int theme) {
        for (int i = 0; i < motion.getSceneIds().length; i++) {
            if (motion.getSceneIds()[i] == theme) return motion.getWeights()[i];
        }
        return 0;
    }
}
