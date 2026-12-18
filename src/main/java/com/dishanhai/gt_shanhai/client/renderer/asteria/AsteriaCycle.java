package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.network.AsteriaSyncPacket;

/** World instances only interpolate acknowledged samples. The loading illustration has no instance state. */
final class AsteriaCycle {
    private AsteriaSyncPacket sample;
    private double received, previousTicks, previousProgress;
    private double drainStart = Double.NEGATIVE_INFINITY;
    private double span;

    void update(AsteriaSyncPacket next, double now) {
        boolean same = sample != null && now >= received && next.ticks() >= sample.ticks()
                && next.completion() == sample.completion() && next.duration() == sample.duration()
                && next.progress() >= sample.progress();
        if (same && sample.working() && !next.working()) drainStart = now;
        if (!same || next.working()) drainStart = Double.NEGATIVE_INFINITY;
        boolean interpolate = same && sample.working() && next.working();
        previousTicks = interpolate ? sample.ticks() : next.ticks();
        previousProgress = interpolate ? sample.progress() : next.progress();
        span = interpolate ? Math.clamp(next.ticks() - sample.ticks(), 1, 4) : 0;
        sample = next;
        received = now;
    }

    record Frame(int cut, float phase, float clock, float yaw, float orbit, float power,
                 float laser, float gate, float drain, boolean reduced) {
        float flow(float path) {
            float u = phase - .105f * path;
            return smooth(.115f, .153f, u) * (1 - smooth(.80f, .855f, u))
                    * (1 - smooth(path, path + .12f, drain));
        }
    }

    Frame frame(double now, boolean reduced) {
        double dt = Math.max(0, now - received);
        boolean live = sample.working() && dt < 12;
        double fraction = span == 0 || reduced ? 1 : Math.clamp(dt / span, 0, 1);
        double ticks = previousTicks + (sample.ticks() - previousTicks) * fraction;
        double progress = previousProgress + (sample.progress() - previousProgress) * fraction;
        float phase = sample.duration() > 0 ? (float) (progress / sample.duration()) :
                sample.completion() >= 0 ? 1 : 0;
        float drain = live ? 0 : (float) Math.clamp((now - drainStart) / 24, 0, 1.5);
        if (reduced && !live) drain = 1.5f;
        return compose(phase, ticks, live, drain, reduced);
    }

    static Frame loadingFrame(double seconds, boolean reduced) {
        // Stay on the first group of seams (cut < 36%) with both transfer channels already full.
        // Reverse smoothly before exhausting the lode, so no new asteroid pops into view.
        double time = reduced ? 0 : seconds;
        float phase = .30f + .04f * (float) Math.sin(time * Math.TAU / 24);
        return compose(phase, time * 20, true, 0, reduced);
    }

    /** A terminal can scrub the displayed batch without advancing or resetting a world sample. */
    static Frame previewFrame(float phase, double ticks, boolean working, boolean reduced) {
        return compose(Math.clamp(phase, 0, 1), ticks, working, working ? 0 : 1.5f, reduced);
    }

    private static Frame compose(float phase, double ticks, boolean live, float drain, boolean reduced) {
        // Opening the seam and clearing the transfer chamber occupy their own portions of each job.
        int cut = (int) (65535 * Math.clamp((phase - .08f) / .775f, 0, 1));
        float power = smooth(0, .065f, phase) * (1 - smooth(.855f, 1, phase));
        float laser = live ? smooth(.022f, .074f, phase) * (1 - smooth(.822f, .855f, phase)) : 0;
        float gate = smooth(.06f, .155f, phase) * (1 - smooth(.93f, 1, phase)) * (1 - smooth(.76f, 1.45f, drain));
        float clock = reduced ? 0 : (float) (ticks % 57600 + Math.min(1.2f, drain) * 24);
        return new Frame(cut, phase, clock,
                reduced ? 0 : (float) (ticks % 3600 * Math.PI / 1800),
                reduced ? 0 : (float) (-ticks % 1440 * Math.PI / 720),
                power * (1 - smooth(0, 1.25f, drain)), laser, gate, drain, reduced);
    }

    static float smooth(float a, float b, float t) {
        float u = Math.clamp((t - a) / (b - a), 0, 1);
        return u * u * (3 - 2 * u);
    }
}
