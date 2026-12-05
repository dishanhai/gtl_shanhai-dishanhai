// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics.Sample;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalMotionPlaybackTest {
    @Test
    void lateBrakePreservesVisiblePoseAndSpeedThenJoinsTheServerCurve() {
        var running = OrbitalKinematics.legacy(10, true, 80);
        var brake = running.drive(120, false, 0, true);
        var client = new OrbitalMotionPlayback();
        assertEquals(running.sample(150), client.sample(running, 150));
        var first = client.sample(brake, 150.25);
        assertPose(running.sample(150.25), first);
        assertEquals(brake.sample(150.25).getState(), first.getState());
        assertNotEquals(brake.sample(150.25).getPhase(), first.getPhase());
        var middle = client.sample(brake, 155.25);
        var replay = OrbitalKinematics.read(brake.save());
        assertEquals(middle, client.sample(replay, 155.25));
        assertEquals(middle, client.sample(running, 155.25));
        var next = client.sample(replay, 155.2501);
        assertEquals(middle.getSpeed(), (next.getPhase() - middle.getPhase())*1200/.0001, 3e-4);
        assertEquals(brake.sample(160.25), client.sample(replay, 160.25));
    }

    @Test
    void interruptionStartsAtDisplayedPoseAndFreshObserversUseTheReceiptDirectly() {
        var running = OrbitalKinematics.legacy(10, true, 80);
        var brake = running.drive(120, false, 0, true);
        var restart = brake.drive(147, true, 65, false);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 150);
        client.sample(brake, 151);
        var previous = client.sample(brake, 154);
        assertPose(previous, client.sample(restart, 154));
        client.sample(restart, 161);
        assertEquals(restart.sample(164), client.sample(restart, 164));

        assertEquals(restart.sample(154), new OrbitalMotionPlayback().sample(restart, 154));
        assertEquals(brake.sample(185), client.sample(brake, 185));
        assertEquals(running.sample(80), client.sample(running, 80));
    }

    private static void assertPose(Sample expected, Sample actual) {
        assertEquals(expected.getPhase(), actual.getPhase(), 1e-14);
        assertEquals(expected.getInnerPhase(), actual.getInnerPhase(), 1e-14);
        assertEquals(expected.getSpeed(), actual.getSpeed(), 1e-12);
        assertEquals(expected.getInnerSpeed(), actual.getInnerSpeed(), 1e-12);
        assertEquals(expected.getDeployment(), actual.getDeployment(), 1e-12);
        assertEquals(expected.getGlow(), actual.getGlow(), 1e-12);
    }
}
