package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalFocusTest {
    @Test void lockReachesTheActualPointInThreeHundredMillisecondsRegardlessOfFrameRate() {
        var a = new OrbitalFocus();
        var b = new OrbitalFocus();
        var sparse = new Vector3f(0, 1, -2);
        var dense = new Vector3f(sparse);
        var goal = new Vector3f(8, 5, 0);
        a.begin(sparse, goal, 0L);
        b.begin(dense, goal, 0L);
        for (long t = 0; t < 150_000_000L; t += 6_000_000) b.sample(dense, goal, t, false);
        a.sample(sparse, goal, 150_000_000L, false);
        b.sample(dense, goal, 150_000_000L, false);
        assertEquals(new Vector3f(4, 3, -1), dense);
        assertEquals(dense, sparse);
        a.sample(sparse, goal, 300_000_000L, false);
        assertEquals(goal, sparse);
        assertFalse(a.interrupt());
        goal.x = 12;
        a.sample(sparse, goal, 316_000_000L, false);
        assertEquals(goal, sparse);
    }

    @Test void retargetUsesVisiblePoseAndManualTakeoverOnlyInterruptsActiveAcquisition() {
        var focus = new OrbitalFocus(); var center = new Vector3f();
        var goal = new Vector3f(8, 6, 2);
        focus.begin(center, goal, 0L);
        focus.sample(center, goal, 150_000_000L, false);
        var visible = new Vector3f(center);
        goal.set(6, -4, 20);
        focus.begin(center, goal, 150_000_000L);
        focus.sample(center, goal, 150_000_000L, false);
        assertEquals(visible, center);
        assertTrue(focus.interrupt()); assertFalse(focus.interrupt());
        // The camera owner preserves the last presented point when it gives control to the mouse.
        goal.set(center);
        focus.sample(center, goal, 166_000_000L, false);
        assertEquals(visible, center);
    }

    @Test void reducedMotionSnapsToTheSameRealTargetAndDoesNotReplay() {
        var focus = new OrbitalFocus();
        var center = new Vector3f(); var goal = new Vector3f(4, 9, 12);
        focus.begin(center, goal, 0L);
        focus.sample(center, goal, 0L, true);
        assertEquals(goal, center); assertFalse(focus.interrupt());
        focus.sample(center, goal, 15_000_000L, false);
        assertEquals(goal, center);
    }
}
