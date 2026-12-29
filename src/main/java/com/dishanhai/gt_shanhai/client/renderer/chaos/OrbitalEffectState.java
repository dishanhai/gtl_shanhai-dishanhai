// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalComputation;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics.Sample;

/** Smooths presentation towards the latest server receipt. It never advances the facility. */
final class OrbitalEffectState {
    enum Layer { CORE, BOUNDARY, CONFINEMENT, ENERGY, NODES, CAUSAL, DATA, EXPANSION, SHELL, COMPUTE, MATTER, ALERT }

    private static final Layer[] LAYERS = Layer.values();
    private final float[] current = new float[LAYERS.length];
    private final OrbitalMotionPlayback[] mechanical = {new OrbitalMotionPlayback(), new OrbitalMotionPlayback(),
            new OrbitalMotionPlayback(), new OrbitalMotionPlayback()};
    private final OrbitalInstallationEffects.CompletionPlayback completion = new OrbitalInstallationEffects.CompletionPlayback();
    private double last = Double.NaN;
    private double presentationTick;
    private float load;
    private float work;
    private float convergence;

    void update(VisualState state, double tick, boolean animateStartup) {
        update(state, tick, animateStartup, false);
    }

    void update(VisualState state, double tick, boolean animateStartup, boolean reducedMotion) {
        boolean first = Double.isNaN(last);
        double delta = 0;
        if (first) {
            last = presentationTick = tick;
        } else if (tick >= last) {
            delta = tick - last;
            presentationTick += delta;
            last = tick;
        } else if (tick < last - 1) {
            // Rebase elapsed time on the server clock without rewinding a visible effect.
            last = tick;
        }
        long worldTick = (long) tick;
        boolean recentWork = state.hasRecentWork(worldTick);
        completion.observe(state, worldTick, seconds(false), reducedMotion, recentWork);
        work = recentWork ? Math.min(1, state.branchesProcessed() / (float) OrbitalComputation.BRANCHES) : 0;
        // A sample can arrive late. Start the stroke on observation, without replaying missed windows.
        float age = (float) completion.workAge(seconds(false));
        convergence = work == 0 ? 0 : reducedMotion || state.state().equals("protected") ? 1
                : age < .5f ? smooth(age * 2) : 1 - smooth((age - .62f) / .38f);
        float settle = first ? 1 : (float) -Math.expm1(-Math.min(delta, 100) / 8);
        float demand = Math.clamp(state.load() / 100f, 0, 1);
        load += (demand - load) * settle;
        boolean protect = state.state().equals("protected") || state.state().equals("local_offline");
        boolean fault = state.state().equals("fault");
        boolean formed = state.formed();
        boolean seen = formed || state.certifiedBefore();
        boolean power = formed && state.energized() && (!protect || recentWork) && !fault;
        int stage = state.stage();
        float extraction = (float) Math.sqrt(Math.clamp(state.extracted() / (float) OrbitalComputation.BRANCHES, 0, 1));
        float warmup = animateStartup && state.startupSince() >= 0
                ? smooth((float) ((tick - state.stageSince() + 2) / 15)) : 1;
        for (Layer layer : LAYERS) {
            float target = switch (layer) {
                case CORE -> seen ? (power ? 1 : stage >= 2 ? .59f : .36f) : 0;
                case BOUNDARY -> seen ? (protect ? .38f : fault ? .30f : stage >= 2 ? .86f : .30f) : 0;
                case CONFINEMENT -> formed && stage >= 2 && !fault ? (protect ? .28f : .75f * warmup) : 0;
                case ENERGY -> formed && !fault && stage >= 3 && state.extractorWorkingMask() != 0
                        ? (.42f + .54f * extraction) * warmup : 0;
                case NODES -> power && stage >= 4 ? (.52f + .38f * load) * warmup : 0;
                case CAUSAL -> power && stage >= 5 ? (.50f + .22f * load) * warmup : 0;
                case DATA -> (power || work > 0) && stage >= 6 ? (.32f + .62f * load) * warmup : 0;
                case EXPANSION -> power && stage >= 7 ? (.36f + .55f * load) * warmup : 0;
                case SHELL -> power && stage >= 7 ? (.34f + .60f * load) * warmup : 0;
                case COMPUTE -> (power || work > 0) && stage >= 6 ? (.32f + .63f * load) * warmup : 0;
                case MATTER -> recentWork && stage >= 8 && state.materialWorking() ? (.48f + .46f * load) * warmup : 0;
                case ALERT -> fault ? .74f : protect ? .38f : 0;
            };
            if (layer == Layer.MATTER && target == 0) current[layer.ordinal()] = 0;
            else current[layer.ordinal()] += (target - current[layer.ordinal()]) * settle;
        }
    }

    float get(Layer layer) { return current[layer.ordinal()]; }

    float load() { return load; }

    float work() { return work; }

    float convergence() { return convergence; }

    double seconds(boolean reducedMotion) { return reducedMotion ? 0 : presentationTick / 20; }

    OrbitalInstallationEffects.Reply completion() { return completion.at(seconds(false)); }

    Sample sampleDrive(int drive, VisualState receipt, double tick) {
        return mechanical[drive].sample(receipt.drives().at(4 + drive), tick);
    }

    private static float smooth(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
