// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics.Sample;

/** Observer-local reconciliation of late commands. Drives alone own operational state and phase. */
final class OrbitalMotionPlayback {
    private static final double WINDOW = 10.0;
    private static final double TICKS_PER_MINUTE = 1200.0;
    private static final double RELATCH_TICKS = 12;
    private static final double CALIBRATION_SPEED = .4;
    private static final double MAX_CALIBRATION_TICKS = 360;

    private OrbitalKinematics previous;
    private Sample shown;
    private double lastTick;
    private double presentationTick;
    private double clockOffset;
    private double clockResetTick = Double.POSITIVE_INFINITY;
    private double start = Double.NEGATIVE_INFINITY;
    private double phase, speed, innerPhase, innerSpeed, panel, glow, latch;
    private int direction, innerDirection;
    private Calibration calibration;
    private double relatchSince = Double.NaN;
    private double relatchFrom;

    Sample sample(OrbitalKinematics drive, double tick) {
        if (previous == null || tick - lastTick >= WINDOW) {
            // A fresh observer uses the authoritative segment at the current tick.
            start = Double.NEGATIVE_INFINITY;
            calibration = null;
            relatchSince = Double.NaN;
            previous = drive;
            lastTick = presentationTick = tick;
            clockOffset = 0;
            clockResetTick = Double.POSITIVE_INFINITY;
            shown = drive.sample(tick);
            direction = direction(shown.getSpeed(), 0);
            innerDirection = direction(shown.getInnerSpeed(), 0);
            return shown;
        }
        if (tick < lastTick - 1) {
            // Keep the current pose through a server time correction. Let the drive clock
            // converge at half speed so a running rotor can keep moving in its usual direction.
            clockOffset += lastTick - tick;
            clockResetTick = Math.floor(tick);
        } else {
            tick = Math.max(tick, lastTick);
            double elapsed = tick - lastTick;
            clockOffset = Math.max(0, clockOffset - elapsed * .5);
            presentationTick += elapsed;
        }
        if (drive.getEpoch() < previous.getEpoch()
                && (drive.getEpoch() < clockResetTick || drive.getEpoch() > tick)) drive = previous;
        double driveTick = tick + clockOffset;
        Sample authoritative = drive.sample(driveTick);
        if (drive != previous) {
            Sample old = previous.sample(driveTick);
            if (!old.equals(authoritative)) {
                Sample visible = present(old, presentationTick);
                if (clockOffset > 0) authoritative = drive.sample(tick);
                clockOffset = 0;
                clockResetTick = Double.POSITIVE_INFINITY;
                phase = visible.getPhase() - authoritative.getPhase();
                speed = visible.getSpeed() - authoritative.getSpeed();
                innerPhase = visible.getInnerPhase() - authoritative.getInnerPhase();
                innerSpeed = visible.getInnerSpeed() - authoritative.getInnerSpeed();
                panel = visible.getDeployment() - authoritative.getDeployment();
                glow = visible.getGlow() - authoritative.getGlow();
                latch = visible.getLatchOpening() - authoritative.getLatchOpening();
                start = presentationTick;
                shown = visible;
                calibration = null;
            }
            previous = drive;
        }
        shown = present(authoritative, presentationTick);
        lastTick = tick;
        return shown;
    }

    private Sample present(Sample authoritative, double tick) {
        Sample target = corrected(authoritative, tick);
        direction = direction(authoritative.getSpeed(), direction);
        innerDirection = direction(authoritative.getInnerSpeed(), innerDirection);
        Shaft outer = guardDirection(target.getPhase(), target.getSpeed(), shown.getPhase(), shown.getSpeed(),
                authoritative.getSpeed(), direction);
        Shaft inner = guardDirection(target.getInnerPhase(), target.getInnerSpeed(), shown.getInnerPhase(),
                shown.getInnerSpeed(), authoritative.getInnerSpeed(), innerDirection);

        boolean stopping = switch (authoritative.getState()) {
            case BRAKING, LOCKED, PARKED -> true;
            default -> false;
        };
        boolean parked = stopping && tick - start >= WINDOW && target.getDeployment() == 0
                && authoritative.getSpeed() == 0 && authoritative.getInnerSpeed() == 0;
        if (parked) {
            if (calibration == null) {
                double error = Math.max(Math.abs(outer.phase() - target.getPhase()),
                        Math.abs(inner.phase() - target.getInnerPhase()));
                if (error > 0) {
                    // A delayed visual brake can coast past the final lock position.
                    double duration = 1.5 * error * TICKS_PER_MINUTE / CALIBRATION_SPEED;
                    if (duration <= MAX_CALIBRATION_TICKS) {
                        calibration = new Calibration(tick, Math.max(RELATCH_TICKS, duration),
                                outer.phase(), inner.phase(), shown.getLatchOpening());
                    } else {
                        outer = new Shaft(target.getPhase(), 0);
                        inner = new Shaft(target.getInnerPhase(), 0);
                        relatchSince = Double.POSITIVE_INFINITY;
                    }
                }
            }
            if (calibration != null) {
                double u = calibration.progress(tick);
                outer = calibration.shaft(calibration.outerFrom(), target.getPhase(), u);
                inner = calibration.shaft(calibration.innerFrom(), target.getInnerPhase(), u);
                if (u >= 1) calibration = null;
            }
        } else {
            calibration = null;
        }

        boolean moving = outer.speed() != 0 || inner.speed() != 0;
        double opening = latchOpening(target.getLatchOpening(), tick,
                target.getDeployment() > 0 || moving || calibration != null);
        if (calibration != null) opening = Math.max(opening, calibration.opening(tick));
        if (outer.phase() == target.getPhase() && outer.speed() == target.getSpeed()
                && inner.phase() == target.getInnerPhase() && inner.speed() == target.getInnerSpeed()
                && opening == target.getLatchOpening()) return target;
        return new Sample(outer.phase(), outer.speed(), inner.phase(), inner.speed(), target.getDeployment(),
                target.getGlow(), target.getLoad(), target.getState(), opening);
    }

    private static int direction(double speed, int previousDirection) {
        return speed == 0 ? previousDirection : speed > 0 ? 1 : -1;
    }

    private static Shaft guardDirection(double phase, double speed, double shownPhase, double shownSpeed,
                                        double authoritativeSpeed, int direction) {
        if (direction == 0 || authoritativeSpeed != 0 && shownSpeed * direction < 0 && speed * direction < 0) {
            return new Shaft(phase, speed);
        }
        if ((phase - shownPhase) * direction < 0) return new Shaft(shownPhase, 0);
        return new Shaft(phase, speed * direction < 0 ? 0 : speed);
    }

    private double latchOpening(double target, double tick, boolean unsafeToClose) {
        if (unsafeToClose) {
            if (target < shown.getLatchOpening()) {
                relatchSince = Double.POSITIVE_INFINITY;
                return shown.getLatchOpening();
            }
            relatchSince = Double.NaN;
            return target;
        }
        if (relatchSince == Double.POSITIVE_INFINITY) {
            relatchFrom = shown.getLatchOpening();
            relatchSince = tick;
        }
        if (Double.isNaN(relatchSince)) return target;
        double u = Math.clamp((tick - relatchSince) / RELATCH_TICKS, 0, 1);
        if (u >= 1) {
            relatchSince = Double.NaN;
            return target;
        }
        return Math.max(target, relatchFrom * (1 - smooth(u)));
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
        return new Sample(target.getPhase() + phase*positionWeight + speed*velocityWeight,
                target.getSpeed() + phase*positionRate + speed*velocityRate,
                target.getInnerPhase() + innerPhase*positionWeight + innerSpeed*velocityWeight,
                target.getInnerSpeed() + innerPhase*positionRate + innerSpeed*velocityRate,
                Math.clamp(target.getDeployment() + panel*positionWeight, 0, 1),
                Math.clamp(target.getGlow() + glow*positionWeight, 0, 1),
                target.getLoad(), target.getState(),
                Math.clamp(target.getLatchOpening() + latch*positionWeight, 0, 1));
    }

    private static double smooth(double u) {
        return u*u*(3 - 2*u);
    }

    private record Shaft(double phase, double speed) {}

    private record Calibration(double since, double duration, double outerFrom, double innerFrom, double latchFrom) {
        double progress(double tick) {
            double unlock = latchFrom < 1 ? RELATCH_TICKS : 0;
            return Math.clamp((tick - since - unlock) / duration, 0, 1);
        }

        double opening(double tick) {
            double u = Math.clamp((tick - since) / RELATCH_TICKS, 0, 1);
            return latchFrom + (1 - latchFrom) * smooth(u);
        }

        Shaft shaft(double from, double to, double u) {
            if (u >= 1) return new Shaft(to, 0);
            double distance = to - from;
            return new Shaft(from + distance*smooth(u),
                    distance * 6*u*(1 - u) * TICKS_PER_MINUTE / duration);
        }
    }
}
