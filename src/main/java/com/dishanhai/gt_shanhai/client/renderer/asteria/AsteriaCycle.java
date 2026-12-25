package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaRotation;
import com.dishanhai.gt_shanhai.network.AsteriaSyncPacket;

/** World instances only interpolate acknowledged samples. The loading illustration has no instance state. */
final class AsteriaCycle {
    private AsteriaSyncPacket sample;
    private double received, tickDistance, progressDistance;
    private double drainStart = Double.NEGATIVE_INFINITY;
    private double span;
    private final AsteriaIntake intake = new AsteriaIntake();

    void update(AsteriaSyncPacket next, double now) {
        boolean same = sample != null && now >= received && next.ticks() >= sample.ticks()
                && next.completion() == sample.completion() && next.duration() == sample.duration()
                && next.progress() >= sample.progress();
        if (same && sample.working() && !next.working()) drainStart = now;
        if (!same || next.working()) drainStart = Double.NEGATIVE_INFINITY;
        // The rings have one cumulative paid clock. Only excavation restarts at a batch boundary.
        boolean interpolate = sample != null && sample.working() && next.working()
                && now >= received && now - received <= 6 && next.ticks() >= sample.ticks()
                && next.ticks() - sample.ticks() <= 4;
        // A nearby observer gets a packet every tick. If it arrives early, finish the
        // outstanding fraction in the next segment instead of snapping to the last packet.
        // Bound the carry so a burst cannot leave the visible ring far behind its collider.
        double left = remaining(now - received);
        long step = interpolate ? next.ticks() - sample.ticks() : 0;
        double carry = step > 0 && tickDistance > 0
                ? Math.min(left, 1 / tickDistance) : 0;
        tickDistance = step + tickDistance * carry;
        progressDistance = same && interpolate ? next.progress() - sample.progress() + progressDistance * carry : 0;
        // Spend one client tick per paid tick, including the carried fraction. Compressing
        // it into 'step' would alternate between speeding up and holding on late packets.
        span = interpolate ? Math.max(tickDistance, 1) : 0;
        intake.sample(next.duration() > 0, next.completion(), next.duration(), now);
        sample = next;
        received = now;
    }

    private double remaining(double elapsed) {
        return span == 0 ? 0 : 1 - Math.clamp(elapsed / span, 0, 1);
    }

    record Frame(int cut, float phase, float clock, float yaw, float orbit, float power,
                 float laser, float gate, float drain, boolean reduced, float parallel, float reception, float delivery,
                 float intake) {
        // Work.z only lights surfaces. Keep Work.w (lens travel), excavation and collision clocks independent.
        float emission() {
            return Math.max(power * (1 + .6f * parallel), .8f * parallel) + .42f * reception + .9f * delivery;
        }

        float flow(float path) {
            float u = phase - .105f * path;
            return smooth(.115f, .153f, u) * (1 - smooth(.80f, .855f, u))
                    * (1 - smooth(path, path + .12f, drain));
        }
    }

    Frame frame(double now, boolean reduced) {
        return frame(now, reduced, StellarLoad.NONE);
    }

    Frame frame(double now, boolean reduced, StellarLoad load) {
        double dt = Math.max(0, now - received);
        boolean live = sample.working() && dt < 12;
        double left = remaining(dt);
        // Reduce the integral clock before interpolation. Both rings repeat within 57,600 ticks.
        double ticks = sample.ticks() % 57600L - tickDistance * left;
        if (ticks < 0) ticks += 57600;
        double progress = sample.progress() - progressDistance * left;
        float phase = sample.duration() > 0 ? (float) (progress / sample.duration()) :
                sample.completion() >= 0 ? 1 : 0;
        float drain = live ? 0 : (float) Math.clamp((now - drainStart) / 24, 0, 1.5);
        if (reduced && !live) drain = 1.5f;
        // Short jobs can already have stopped by the time the server reports their paid tick.
        return compose(phase, ticks, live, drain, reduced, load, load.transferLight(now, reduced), intake.amount(now, reduced));
    }

    static Frame loadingFrame(double seconds, boolean reduced) {
        // Stay on the first group of seams (cut < 36%) with both transfer channels already full.
        // Reverse smoothly before exhausting the lode, so no new asteroid pops into view.
        double time = reduced ? 0 : seconds;
        float phase = .30f + .04f * (float) Math.sin(time * Math.TAU / 24);
        return compose(phase, time * 20, true, 0, reduced, StellarLoad.NONE, 0, 1);
    }

    /** A terminal can scrub the displayed batch without advancing or resetting a world sample. */
    static Frame previewFrame(float phase, double ticks, boolean working, boolean reduced) {
        return previewFrame(phase, ticks, working, reduced, 1);
    }

    static Frame previewFrame(float phase, double ticks, boolean working, boolean reduced, float intake) {
        return compose(Math.clamp(phase, 0, 1), reduced ? 0 : ticks, working, working ? 0 : 1.5f, reduced,
                StellarLoad.NONE, 0, intake);
    }

    private static Frame compose(float phase, double ticks, boolean live, float drain, boolean reduced,
                                 StellarLoad load, float reception, float intake) {
        // Opening the seam and clearing the transfer chamber occupy their own portions of each job.
        int cut = (int) (65535 * Math.clamp((phase - .08f) / .775f, 0, 1));
        float power = smooth(0, .065f, phase) * (1 - smooth(.855f, 1, phase));
        float laser = live ? smooth(.022f, .074f, phase) * (1 - smooth(.822f, .855f, phase))
                * smooth(.80f, 1, intake) : 0;
        float gate = smooth(.06f, .155f, phase) * (1 - smooth(.93f, 1, phase)) * (1 - smooth(.76f, 1.45f, drain));
        // Tile animation follows paid ring ticks, not the independently draining transfer effect.
        float clock = reduced ? 0 : (float) (ticks % 57600);
        // Only standalone illustrations can freeze the pose. In the world even
        // reduced motion needs the same solid geometry that constrains players.
        return new Frame(cut, phase, clock, AsteriaRotation.yaw(ticks), AsteriaRotation.orbit(ticks),
                power * (1 - smooth(0, 1.25f, drain)), laser, gate, drain, reduced, load.parallel(), reception, load.delivery(), intake);
    }

    static float smooth(float a, float b, float t) {
        float u = Math.clamp((t - a) / (b - a), 0, 1);
        return u * u * (3 - 2 * u);
    }
}
