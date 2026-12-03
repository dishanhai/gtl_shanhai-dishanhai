package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingState.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

class BrandMotionTest {
    @Test void broadcastCloseStartsAtItsCurrentVisibleState() {
        var transition = new LoadingSurfaceTransition(0);
        transition.target(100, 1, 240);
        float entering = transition.value(180);
        assertTrue(entering > 0 && entering < 1);
        transition.target(180, 0, 160);
        assertEquals(entering, transition.value(180));
        assertTrue(transition.value(210) < entering);
        assertEquals(0, transition.value(340));
        transition.target(340, 1, 0);
        assertEquals(1, transition.value(340));
    }
    @Test void phaseChangesPreserveRealCountsAndUnknownParallelWork() {
        var session = new ShanhaiLoadingState();
        assertEquals(IDLE, session.snapshot(0, false).phase());
        long owner = session.begin(0);
        assertEquals(INITIALIZING, session.snapshot(0, false).phase());
        session.phase(LOADING);
        session.update(owner, "a", "a", "", 10, 20);
        session.update(owner, "b", "b", "", 15, 100);
        assertEquals(25 / 120f, session.snapshot(10, false).fraction());
        session.phase(SYNCHRONIZING);
        session.update(owner, "remote", "remote", "", 0, -1);
        assertEquals(-1, session.snapshot(100_000, false).fraction());
        session.completeExisting(owner, "remote");
        session.phase(FINALIZING);
        assertEquals(25 / 120f, session.snapshot(100_500, false).fraction());
        session.finish(100_500);
        assertEquals(COMPLETED, session.snapshot(100_500, false).phase());
        assertFalse(session.active());
    }

    @Test void failedAndCancelledWorkCannotPublishIntoTheNextAttempt() {
        var session = new ShanhaiLoadingState();
        long first = session.begin(0);
        session.end(17, FAILED);
        assertEquals(FAILED, session.snapshot(17, false).phase());
        session.begin(28);
        session.update(first, "old", "old", "", 1, 1);
        assertTrue(session.snapshot(30, false).tasks().isEmpty());
        session.end(34, CANCELLED);
        session.finish(40);
        assertEquals(CANCELLED, session.snapshot(40, false).phase());
        assertEquals(0, session.snapshot(40, false).opacity());
    }

    @Test void completionHasNoDependencyOnThePresentationClock() {
        var motion = new BrandMotion();
        var task = new ShanhaiLoadingState();
        motion.begin(0, BrandMotion.Intro.FULL);
        task.begin(0);
        task.finish(37);
        assertEquals(COMPLETED, task.snapshot(37, false).phase());
        assertTrue(motion.sample(37) < .02f);
        assertEquals(1, motion.sample(2400));
    }

    @Test void clockKeepsItsPositionAcrossDifferentFrameIntervalsAndInterruptions() {
        for (int fps : new int[]{30, 60, 144, 240}) {
            var motion = new BrandMotion();
            motion.begin(1_000, BrandMotion.Intro.FULL);
            for (int frame = 0; frame < fps; frame++) motion.sample(1_000 + frame * 1000L / fps);
            assertEquals(1000 / 2400f, motion.sample(2_000));
            motion.speed(2_000, 0);
            assertEquals(1000 / 2400f, motion.sample(2_350));
            motion.speed(2_350, -2);
            assertEquals(500 / 2400f, motion.sample(2_600));
            motion.speed(2_600, 2);
            assertEquals(700 / 2400f, motion.sample(2_700));
            motion.skip();
            assertEquals(1, motion.sample(2_700));
        }
    }

    @Test void resourceCompletionResolvesTheCurrentPhaseEvenWhenPaused() {
        var motion = new BrandMotion();
        motion.begin(0, BrandMotion.Intro.FULL);
        motion.speed(1700, 0);
        float position = motion.construction(1800, false, false);
        assertEquals(BrandMotion.Stage.DIMENSIONAL_CONVERGENCE, BrandMotion.stage(position));
        assertEquals(position, motion.construction(1800, true, false));
        assertEquals(0, motion.contraction(1800));
        assertTrue(motion.construction(1950, true, false) > position);
        assertTrue(motion.contraction(1950) > 0);
        assertEquals(1, motion.construction(2000, true, false));
        assertEquals(1, motion.contraction(2120));
        motion.begin(3500, BrandMotion.Intro.QUICK);
        assertEquals(0, motion.construction(3500, false, false));
        assertEquals(0, motion.contraction(3500));
    }

    @Test void visualStageIsStableAfterTheFirstSequence() {
        var motion = new BrandMotion();
        motion.begin(0, BrandMotion.Intro.FULL);
        for (var stage : BrandMotion.Stage.values()) {
            assertEquals(stage, BrandMotion.stage(stage.getStart(), stage == BrandMotion.Stage.GENESIS_COMPLETE,
                    stage == BrandMotion.Stage.TRANSITION_TO_GAME));
        }
        assertEquals(2000 / 2400f, motion.construction(2000, false, false));
        assertEquals(2, motion.seconds(), .001);
        for (int frame = 1; frame <= 300; frame++) motion.construction(2000 + frame * 16, false, false);
        assertEquals(1, motion.construction(3_600_000, false, false));
        assertEquals(BrandMotion.Stage.STABLE_INITIALIZATION, BrandMotion.stage(motion.sample(3_600_010)));
    }

    @Test void realProgressBoundsTheVisualReadingAndOnlySuccessCanReachOne() {
        var motion = new BrandMotion();
        motion.begin(0, BrandMotion.Intro.FULL);
        assertEquals(-1, motion.progress(50, Float.NaN, false, false));
        assertEquals(.35f, motion.progress(100, .35f, false, false));
        float advanced = motion.progress(150, .95f, false, false);
        assertTrue(advanced > .35f && advanced < .95f);
        assertEquals(.20f, motion.progress(200, .20f, false, false));
        assertEquals(.999f, motion.progress(250, 1, false, true));
        assertEquals(1, motion.progress(500, 1, true, false));
        assertEquals(-1, motion.progress(550, -1, false, false));
    }
}
