// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics.Sample;

/** Observer-local reconciliation of late commands. Drives alone own operational state and phase. */
final class OrbitalMotionPlayback {
    private static final double WINDOW = 10.0;
    private static final double TICKS_PER_MINUTE = 1200.0;

    private OrbitalKinematics previous;
    private double lastTick;
    private double start = Double.NEGATIVE_INFINITY;
    private double phase, speed, innerPhase, innerSpeed, panel, glow, latch;

    Sample sample(OrbitalKinematics drive, double tick) {
        if (previous == null || tick < lastTick || tick - lastTick >= WINDOW) {
            // Fresh observation, restored clock, or a site returning from culling.
            start = Double.NEGATIVE_INFINITY;
            previous = drive;
        } else if (drive.getEpoch() < previous.getEpoch()) {
            drive = previous;
        }
        lastTick = tick;
        Sample authoritative = drive.sample(tick);
        if (drive != previous) {
            Sample old = previous.sample(tick);
            if (!old.equals(authoritative)) {
                Sample visible = corrected(old, tick);
                phase = visible.getPhase() - authoritative.getPhase();
                speed = visible.getSpeed() - authoritative.getSpeed();
                innerPhase = visible.getInnerPhase() - authoritative.getInnerPhase();
                innerSpeed = visible.getInnerSpeed() - authoritative.getInnerSpeed();
                panel = visible.getDeployment() - authoritative.getDeployment();
                glow = visible.getGlow() - authoritative.getGlow();
                latch = visible.getLatchOpening() - authoritative.getLatchOpening();
                start = tick;
            }
            previous = drive;
        }
        return corrected(authoritative, tick);
    }

    private Sample corrected(Sample target, double tick) {
        double u = (tick - start) / WINDOW;
        if (u >= 1) return target;
        // Hermite residual joins the visible phase and angular velocity at u=0.
        // Both the residual and its derivative vanish at u=1.
        double remaining = 1 - u;
        double positionWeight = (1 + 2*u) * remaining * remaining;
        double velocityWeight = u * remaining * remaining * WINDOW / TICKS_PER_MINUTE;
        double positionRate = -6 * u * remaining * TICKS_PER_MINUTE / WINDOW;
        double velocityRate = remaining * (1 - 3*u);
        double deployment = Math.clamp(target.getDeployment() + panel*positionWeight, 0, 1);
        double latchOpening = deployment > 0 ? 1 : Math.clamp(target.getLatchOpening() + latch*positionWeight, 0, 1);
        return new Sample(target.getPhase() + phase*positionWeight + speed*velocityWeight,
                target.getSpeed() + phase*positionRate + speed*velocityRate,
                target.getInnerPhase() + innerPhase*positionWeight + innerSpeed*velocityWeight,
                target.getInnerSpeed() + innerPhase*positionRate + innerSpeed*velocityRate,
                deployment,
                Math.clamp(target.getGlow() + glow*positionWeight, 0, 1),
                target.getLoad(), target.getState(), latchOpening);
    }
}
