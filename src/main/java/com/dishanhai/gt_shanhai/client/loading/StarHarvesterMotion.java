package com.dishanhai.gt_shanhai.client.loading;

import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Control.*;

/** The presentation clock is independent of loading progress and device ticks. */
final class StarHarvesterMotion {
    enum State {
        STANDBY(.02f, .08f, 0, 0, 0),
        INITIALIZING(.08f, .42f, .10f, 0, 0),
        CALIBRATING(.32f, .72f, .66f, .08f, 0),
        HARVESTING(.75f, .88f, .83f, .71f, .05f),
        FULL_POWER(1, 1, 1, 1, .14f),
        OVERLOAD(1.24f, 1, 1.25f, 1.28f, .8f),
        SHUTDOWN(0, .28f, .15f, .06f, .2f);

        final float speed, node, field, flow, stress;
        State(float speed, float node, float field, float flow, float stress) {
            this.speed = speed;
            this.node = node;
            this.field = field;
            this.flow = flow;
            this.stress = stress;
        }
    }

    private static final double INTRO_LENGTH = 9.5;
    long previous;
    double introTime, seconds, ringTicks = 145, flowCycles;
    float delta, space, star, scan, nodes, field, flow, stress, speed, brand, x, y, reveal, orbit;
    float reserve = 1;
    boolean paused, skipped;
    State state = State.STANDBY;

    void update(long now, StarHarvesterSettings cfg, State real, float power, float actualReserve,
                boolean focused, boolean reduced, float pointerX, float pointerY) {
        boolean first = previous == 0;
        delta = first ? 0 : (float) Math.clamp((now - previous) * 1e-9, 0, .12);
        previous = now;
        boolean animate = focused && !reduced;
        if (animate) seconds += delta;
        boolean sequence = cfg.intro && !skipped && !reduced;
        if (animate && !paused) introTime = Math.min(INTRO_LENGTH, introTime + delta);
        boolean booting = sequence && introTime < INTRO_LENGTH;
        boolean demo = cfg.source == StarHarvesterSettings.Source.DEMO;
        state = demo ? (booting ? bootState(introTime) : reduced ? State.HARVESTING : demoState(seconds))
                : real == null ? State.STANDBY : real;

        float response = (float) -Math.expm1(-delta * 5);
        if (first) response = 1;
        float during = (float) introTime;
        float starLight = sequence ? smooth(0.65f, 2.05f, during) : 1;
        float grid = sequence ? smooth(1.45f, 2.75f, during) * (1 - smooth(7.0f, 8.45f, during)) : 0;
        float supply = demo ? 1 : real == null ? 0 : Math.clamp(.32f + .68f * power, 0, 1);
        space = approach(space, sequence ? smooth(0, 1.1f, during) : 1, response);
        star = approach(star, starLight, response);
        reveal = approach(reveal, sequence ? smooth(2.2f, 3.95f, during) : 1, response);
        scan = approach(scan, grid, response);
        nodes = approach(nodes, state.node * (sequence ? smooth(3.5f, 5.0f, during) : 1), response);
        field = approach(field, state.field * supply * (sequence ? smooth(4.6f, 6.2f, during) : 1), response);
        flow = approach(flow, state.flow * supply * (sequence ? smooth(5.85f, 7.35f, during) : 1), response);
        stress = approach(stress, state.stress * supply, response);
        reserve = approach(reserve, real == null || demo ? 1 : actualReserve, response);
        speed = approach(speed, state.speed, response);
        brand = approach(brand, sequence ? smooth(7.2f, 7.9f, during) * (1 - smooth(8.55f, 9.3f, during)) : 0, response);
        float parallax = cfg.camera && animate ? cfg.ratio(PARALLAX) : 0;
        x = approach(x, pointerX * parallax, response);
        y = approach(y, pointerY * parallax, response);
        orbit = approach(orbit, cfg.camera && !reduced ? cfg.ratio(ORBIT) : 0, response);
        if (animate) {
            ringTicks += delta * 92 * cfg.ratio(RING_SPEED) * speed;
            flowCycles += delta * (.12 + .57 * flow);
        }
    }

    float phase() { return (float) ((seconds % 120) * (Math.TAU / 120)); }
    float flowPhase() { return (float) ((flowCycles % 1) * Math.TAU); }

    private static State bootState(double t) {
        if (t < 1.4) return State.STANDBY;
        if (t < 4.3) return State.INITIALIZING;
        if (t < 6.1) return State.CALIBRATING;
        return t < 8.5 ? State.HARVESTING : State.FULL_POWER;
    }

    static State demoState(double t) {
        double cycle = (t + 13) % 64;
        if (cycle < 4) return State.STANDBY;
        if (cycle < 8) return State.INITIALIZING;
        if (cycle < 12) return State.CALIBRATING;
        if (cycle < 38) return State.HARVESTING;
        if (cycle < 54) return State.FULL_POWER;
        if (cycle < 59) return State.OVERLOAD;
        return State.SHUTDOWN;
    }

    private static float smooth(float start, float end, float x) {
        float t = Math.clamp((x - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float approach(float value, float target, float response) {
        return value + (target - value) * response;
    }
}
