// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics.State.*;

class OrbitalKinematicsTest {
    @Test
    void mechanicalStartupStagesAndInterruptionKeepBothShaftsContinuous() {
        var stationary = OrbitalKinematics.parked();
        assertEquals(PARKED, stationary.sample(700).getState());
        var ramp = stationary.drive(700, true, 0, false);
        assertEquals(UNLOCKING, ramp.sample(709).getState());
        assertEquals(0, ramp.sample(709).getDeployment());
        assertTrue(ramp.sample(709).getLatchOpening() > 0);
        assertEquals(1, ramp.sample(723).getLatchOpening());
        assertEquals(STARTING, ramp.sample(723).getState());
        assertTrue(ramp.sample(723).getPhase() > 0);
        assertEquals(0, ramp.sample(723).getInnerPhase());
        assertEquals(ACCELERATING, ramp.sample(750).getState());
        assertTrue(ramp.sample(750).getSpeed() > ramp.sample(723).getSpeed());
        assertEquals(SYNCHRONIZING, ramp.sample(800).getState());
        assertEquals(RUNNING, ramp.sample(900).getState());
        assertEquals(ramp.sample(900).getPhase() + 1, ramp.sample(2100).getPhase(), 1e-12);
        var before = ramp.sample(759);
        var tripped = ramp.drive(759, false, 0, true);
        var after = tripped.sample(759);
        assertEquals(PROTECTION, after.getState());
        assertEquals(before.getPhase(), after.getPhase(), 1e-14);
        assertEquals(before.getInnerPhase(), after.getInnerPhase(), 1e-14);
        assertEquals(before.getSpeed(), after.getSpeed(), 1e-14);
        assertEquals(before.getInnerSpeed(), after.getInnerSpeed(), 1e-14);
        assertEquals(before.getDeployment(), after.getDeployment(), 1e-14);
        assertEquals(before.getGlow(), after.getGlow(), 1e-14);
        assertEquals(before.getLatchOpening(), after.getLatchOpening(), 1e-14);
        assertEquals(BRAKING, tripped.sample(780).getState());
        var closing = tripped.sample(840);
        assertEquals(0, closing.getDeployment());
        assertEquals(0, closing.getSpeed());
        assertTrue(closing.getLatchOpening() > 0 && closing.getLatchOpening() < 1);
        var locked = tripped.sample(850);
        assertEquals(0, locked.getLatchOpening());
        assertEquals(LOCKED, locked.getState());
        assertEquals(0, locked.getDeployment());
        assertEquals(0, locked.getSpeed());
        assertEquals(locked.getPhase(), tripped.sample(950).getPhase(), 1e-14);
    }

    @Test
    void serverCommissioningUnlocksOnlyEnergizedStagesAndPersistsAllShafts() {
        var site = new OrbitalComputation();
        site.toggle(0);
        for (int tick = 0; tick <= 720; tick += 20) {
            site.advance(tick, true, true, false, 12, 123, 6, 12, 1);
            for (int stage = 4; stage <= 7; stage++) {
                var at = site.getDrives().at(stage).sample(tick);
                assertEquals(stage > site.getStep(), at.getState() == PARKED);
            }
        }
        var copy = new OrbitalComputation();
        copy.read(site.save());
        copy.advance(740, true, true, false, 12, 123, 6, 12, 1);
        for (int stage = 4; stage <= 7; stage++) {
            assertEquals(site.getDrives().at(stage).sample(740), copy.getDrives().at(stage).sample(740));
            assertEquals(RUNNING, copy.getDrives().at(stage).sample(740).getState());
        }
        site.advance(760, true, false, false, 12, 123, 6, 12, 1);
        assertEquals(PROTECTION, site.getDrives().at(7).sample(760).getState());
        assertEquals(BRAKING, site.getDrives().at(7).sample(840).getState());
        // The expansion shaft stops after 75 × 1.36 ticks. Its latch then takes another 12 ticks.
        var stopped = site.getDrives().at(7).sample(862);
        assertEquals(0, stopped.getSpeed(), 1e-12);
        assertEquals(BRAKING, stopped.getState());
        assertEquals(BRAKING, site.getDrives().at(7).sample(873).getState());
        assertEquals(LOCKED, site.getDrives().at(7).sample(874).getState());
        assertEquals(LOCKED, site.getDrives().at(7).sample(875).getState());
    }

    @Test
    void savedSiteRecertificationPausesWorkButDoesNotIssueAnArtificialBrake() {
        var site = new OrbitalComputation();
        site.toggle(0);
        for (int t = 0; t <= 900; t += 20) site.advance(t, true, true, false, 12, 123, 6, 12, 1);
        var copy = new OrbitalComputation();
        copy.read(site.save());
        var original = copy.getDrives().at(7);
        for (int t = 920; t <= 1400; t += 20) {
            copy.advance(t, true, false, false, 12, 123, 0, 12, 1, true);
            assertFalse(copy.getComputing());
            assertFalse(copy.getEnergized());
            assertSame(original, copy.getDrives().at(7));
        }
        copy.advance(1420, true, true, false, 12, 123, 6, 12, 1);
        assertEquals(original.sample(1420), copy.getDrives().at(7).sample(1420));
        copy.advance(1440, true, false, true, 12, 123, 6, 12, 1, true);
        assertEquals(PROTECTION, copy.getDrives().at(7).sample(1440).getState());
        var old = site.save();
        old.remove("drives");
        old.putString("state", "SHUTDOWN");
        copy.read(old);
        assertEquals(PARKED, copy.getDrives().at(7).sample(1440).getState());
        old.putString("state", "HIGH");
        old.putInt("load", 83);
        copy.read(old);
        assertEquals(.83, copy.getDrives().at(7).sample(1440).getLoad(), 1e-12);
    }

    @Test
    void persistedSegmentAndLateObserversSampleAnIdenticalPose() {
        long now = 10_000_000_000L;
        var drive = OrbitalKinematics.legacy(now - 1020, true, 0).drive(now, true, 90, false);
        assertEquals(HIGH_LOAD, drive.sample(now + 50).getState());
        assertSame(drive, drive.drive(now + 40, true, 90, false));
        var reconstructed = OrbitalKinematics.read(drive.save());
        assertEquals(drive.sample(now + 40.5), reconstructed.sample(now + 40.5));
        var stop = drive.drive(now + 11, false, 0, false);
        assertEquals(stop.sample(now + 11).getPhase(), drive.sample(now + 11).getPhase(), 1e-14);
        assertEquals(stop.sample(now + 200), OrbitalKinematics.read(stop.save()).sample(now + 200));
    }
}
