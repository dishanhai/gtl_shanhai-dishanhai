// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives;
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
        var visible = client.sample(brake, 185);
        assertEquals(brake.sample(185), visible);
        assertEquals(visible, client.sample(running, 80));
    }

    @Test
    void delayedProtectionBrakesWithoutReversingThenCalibratesAndLocks() {
        for (int delay : new int[]{30, 40, 80}) {
            var running = OrbitalKinematics.legacy(0, true, 100);
            var brake = running.drive(100, false, 0, true);
            var client = new OrbitalMotionPlayback();
            double arrival = 100 + delay;
            client.sample(running, arrival - .25);
            Sample previous = client.sample(brake, arrival);
            assertPose(running.sample(arrival), previous);
            boolean calibrated = false;
            boolean latched = false;
            for (double tick = arrival + .25; tick <= arrival + 300; tick += .25) {
                Sample authoritative = brake.sample(tick);
                Sample actual = client.sample(brake, tick);
                if (actual.getPhase() < previous.getPhase() - 1e-12 || actual.getSpeed() < -1e-12
                        || actual.getInnerPhase() < previous.getInnerPhase() - 1e-12
                        || actual.getInnerSpeed() < -1e-12) {
                    assertEquals(0, authoritative.getSpeed(), 0, "Early outer reversal with delay " + delay);
                    assertEquals(0, authoritative.getInnerSpeed(), 0, "Early inner reversal with delay " + delay);
                    assertEquals(0, actual.getDeployment(), 0);
                    assertEquals(1, actual.getLatchOpening(), 0);
                    assertTrue(Math.abs(actual.getSpeed()) <= .4);
                    assertTrue(Math.abs(actual.getInnerSpeed()) <= .4);
                    calibrated = true;
                }
                if (actual.getLatchOpening() < previous.getLatchOpening()) {
                    assertEquals(0, actual.getSpeed(), 0);
                    assertEquals(0, actual.getInnerSpeed(), 0);
                    assertEquals(0, actual.getDeployment(), 0);
                    assertTrue(previous.getLatchOpening() - actual.getLatchOpening() <= .03125 + 1e-12,
                            "Lock pin jumped with delay " + delay);
                    latched = true;
                }
                previous = actual;
            }
            if (delay == 80) assertTrue(calibrated);
            assertTrue(latched);
            assertEquals(brake.sample(arrival + 300), previous);
        }
    }

    @Test
    void lateRelatchStartsFromTheOpenPinAfterTheDisplayedWingsFold() {
        var running = OrbitalKinematics.legacy(0, true, 100);
        var brake = running.drive(100, false, 0, true);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 179.75);
        client.sample(brake, 180);
        Sample before = client.sample(brake, 189.99);
        assertTrue(before.getDeployment() > 0);
        assertEquals(1, before.getLatchOpening(), 0);
        assertEquals(1, client.sample(brake, 190).getLatchOpening(), 0);
    }

    @Test
    void lateComputationRingBrakeUsesItsActualInertiaAndNeverSnapsToTheLock() {
        var drives = OrbitalDrives.legacy(0, true, 7, 100);
        var running = drives.at(6);
        drives.drive(100, 7, false, 0, true);
        var brake = drives.at(6);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 179.75);
        Sample shown = client.sample(brake, 180);
        boolean corrected = false;
        for (double tick = 180.25; tick <= 580; tick += .25) {
            Sample next = client.sample(brake, tick);
            double correction = Math.max(shown.getPhase() - next.getPhase(),
                    shown.getInnerPhase() - next.getInnerPhase());
            if (correction > 1e-12) {
                assertEquals(1, next.getLatchOpening(), 0);
                assertTrue(correction <= .4 * .25 / 1200 + 1e-12);
                corrected = true;
            }
            shown = next;
        }
        assertTrue(corrected);
        assertEquals(brake.sample(580), shown);
    }

    @Test
    void clockCorrectionHoldsTheDisplayedPoseAndDoesNotReplayAnOlderCommand() {
        var running = OrbitalKinematics.legacy(0, true, 100);
        var brake = running.drive(100, false, 0, true);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 104);
        client.sample(brake, 105);
        Sample before = client.sample(brake, 109);
        assertEquals(before, client.sample(running, 108.9));
        assertEquals(before, client.sample(brake, 109));
    }

    @Test
    void serverClockRollbackPreservesThePoseAndConvergesWhileTheShaftsKeepTurning() {
        var running = OrbitalKinematics.legacy(0, true, 100);
        var replay = OrbitalKinematics.read(running.save());
        var client = new OrbitalMotionPlayback();
        Sample previous = client.sample(running, 1000);
        assertEquals(previous, client.sample(replay, 980));
        for (int tick = 981; tick <= 1020; tick++) {
            Sample shown = client.sample(running, tick);
            assertTrue(shown.getPhase() > previous.getPhase());
            assertTrue(shown.getInnerPhase() > previous.getInnerPhase());
            previous = shown;
        }
        assertEquals(running.sample(1020), previous);
    }

    @Test
    void lowerEpochCommandCanStartAfterRollbackWithoutAdmittingAnOlderReceipt() {
        var running = OrbitalKinematics.legacy(990, true, 100);
        var obsolete = OrbitalKinematics.legacy(0, true, 100);
        var brake = running.drive(981, false, 0, true);
        var client = new OrbitalMotionPlayback();
        Sample before = client.sample(running, 1000);
        assertEquals(before, client.sample(obsolete, 980));
        Sample moving = client.sample(obsolete, 980.75);
        assertEquals(running.sample(1000.375), moving);
        Sample braked = client.sample(brake, 981);
        assertPose(running.sample(1000.5), braked);
        assertEquals(brake.sample(981).getState(), braked.getState());
        assertEquals(braked, client.sample(obsolete, 981));
        for (double tick = 981.25; tick < 1300; tick += .25) client.sample(brake, tick);
        assertEquals(brake.sample(1300), client.sample(brake, 1300));
    }

    @Test
    void samplesAnAuthoritativeReverseDirection() {
        var saved = OrbitalKinematics.legacy(0, true, 100).save();
        saved.putDouble("speed", -1.35);
        saved.putDouble("innerSpeed", -1.35);
        saved.putDouble("target", -1.35);
        var reverse = OrbitalKinematics.read(saved);
        var client = new OrbitalMotionPlayback();
        Sample first = client.sample(reverse, 20);
        Sample second = client.sample(reverse, 21);
        assertTrue(second.getPhase() < first.getPhase());
        assertEquals(reverse.sample(21), second);
    }

    @Test
    void olderPoseRebuildsOnlyAfterParkingWhenCalibrationWouldExceedTheWindow() {
        var running = OrbitalKinematics.legacy(0, true, 100);
        var brake = running.drive(100, false, 0, true);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 259.75);
        client.sample(brake, 260);
        for (double tick = 260.25; tick < 270; tick += .25) {
            assertEquals(1, client.sample(brake, tick).getLatchOpening(), 0);
        }
        Sample rebuilt = client.sample(brake, 270);
        assertEquals(brake.sample(270).getPhase(), rebuilt.getPhase(), 0);
        assertEquals(0, rebuilt.getSpeed(), 0);
        assertEquals(0, rebuilt.getDeployment(), 0);
        assertEquals(1, rebuilt.getLatchOpening(), 0);
        assertEquals(.5, client.sample(brake, 276).getLatchOpening(), 1e-12);
        assertEquals(brake.sample(282), client.sample(brake, 282));
    }

    @Test
    void restartDuringCalibrationKeepsTheVisiblePoseAndJoinsTheNewDrive() {
        var running = OrbitalKinematics.legacy(0, true, 100);
        var brake = running.drive(100, false, 0, true);
        var client = new OrbitalMotionPlayback();
        client.sample(running, 179.75);
        for (double tick = 180; tick < 200; tick += .25) client.sample(brake, tick);
        Sample before = client.sample(brake, 200);
        assertTrue(before.getSpeed() < 0);
        assertEquals(1, before.getLatchOpening(), 0);
        var restart = brake.drive(200, true, 80, false);
        Sample first = client.sample(restart, 200);
        assertEquals(before.getPhase(), first.getPhase(), 1e-14);
        assertEquals(before.getInnerPhase(), first.getInnerPhase(), 1e-14);
        assertEquals(before.getLatchOpening(), first.getLatchOpening(), 0);
        for (double tick = 200.25; tick < 400; tick += .25) client.sample(restart, tick);
        assertEquals(restart.sample(400), client.sample(restart, 400));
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
