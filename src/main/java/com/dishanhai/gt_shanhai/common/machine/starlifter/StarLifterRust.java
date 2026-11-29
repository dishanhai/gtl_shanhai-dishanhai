package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dylibso.chicory.runtime.ExportFunction;
import com.dylibso.chicory.runtime.Instance;
import com.dylibso.chicory.wasm.WasmModule;

/** Forge adapter for the Rust module compiled to JVM bytecode at build time. */
public final class StarLifterRust {
    private static final WasmModule MODULE = StarLifterModule.load();
    private static final ThreadLocal<Exports> THREAD = ThreadLocal.withInitial(Exports::new);

    private static final class Exports {
        final Instance instance = Instance.builder(MODULE).withMachineFactory(StarLifterModule::create).build();
        final ExportFunction motion = instance.export("motion"), envelope = instance.export("envelope"),
                target = instance.export("target_speed"), stage = instance.export("stage"),
                budget = instance.export("budget"), detail = instance.export("detail"),
                reconcile = instance.export("reconcile"), researchZoom = instance.export("research_zoom"),
                researchFrame = instance.export("research_frame"),
                researchLayout = instance.export("research_layout"), researchShow = instance.export("research_show"),
                researchBudget = instance.export("research_budget");
        final int layoutBuffer = (int) instance.export("research_layout_buffer").apply()[0];
        final int budgetBuffer = (int) instance.export("research_budget_buffer").apply()[0];
    }

    private StarLifterRust() {}

    static double motion(double t, double phase, double speed, double drive, double target, int output) {
        return number(THREAD.get().motion, bits(t), bits(phase), bits(speed), bits(drive), bits(target), output);
    }

    static double envelope(double t, double value, double input, boolean target, int output) {
        return number(THREAD.get().envelope, bits(t), bits(value), bits(input), bits(target ? 1 : 0), output);
    }

    static double targetSpeed(int mode, int power) { return number(THREAD.get().target, mode, power); }
    static double reconcile(double elapsed, double phaseError, double velocityError, boolean derivative) {
        return number(THREAD.get().reconcile, bits(elapsed), bits(phaseError), bits(velocityError), derivative ? 1 : 0);
    }
    static int stage(int mode, double charge, double speed) {
        return (int) THREAD.get().stage.apply(mode, bits(charge), bits(speed))[0];
    }

    public static int budget(double frameMs, double cpuMs, double gpuMs, int previous) {
        return (int) THREAD.get().budget.apply(bits(frameMs), bits(cpuMs), bits(gpuMs), previous)[0];
    }

    public static float detail(double diameter, double distance, int rank, int budget) {
        return (float) number(THREAD.get().detail, bits(diameter), bits(distance), rank, budget);
    }

    static double researchZoom(double scale, double wheel) {
        return number(THREAD.get().researchZoom, bits(scale), bits(wheel));
    }

    static void researchFrame(double[] output, double x, double y, double scale, double tx, double ty,
                              double targetScale, double vx, double vy, double ax, double ay,
                              double elapsed, double lod, int mode) {
        var core = THREAD.get();
        int address = (int) core.researchFrame.apply(bits(x), bits(y), bits(scale), bits(tx), bits(ty), bits(targetScale),
                bits(vx), bits(vy), bits(ax), bits(ay), bits(elapsed), bits(lod), mode)[0];
        var memory = core.instance.memory();
        for (int i = 0; i < output.length; i++) output[i] = memory.readDouble(address + i * Double.BYTES);
    }

    static void researchLayout(double[] coordinates) {
        var core = THREAD.get();
        var memory = core.instance.memory();
        int address = core.layoutBuffer;
        for (int start = 0; start < coordinates.length; start += 512) {
            int count = Math.min(512, coordinates.length - start);
            for (int i = 0; i < count; i++) memory.writeF64(address + i * Double.BYTES, coordinates[start + i]);
            int output = (int) core.researchLayout.apply(count / 2)[0];
            for (int i = 0; i < count; i++) coordinates[start + i] = memory.readDouble(output + i * Double.BYTES);
        }
    }

    static void researchShow(double[] output, long elapsed, int kind, float intensity, int roles, int stage) {
        var core = THREAD.get();
        int address = (int) core.researchShow.apply(bits(elapsed), kind, bits(intensity), roles, stage)[0];
        var memory = core.instance.memory();
        for (int i = 0; i < output.length; i++) output[i] = memory.readDouble(address + i * Double.BYTES);
    }

    static void researchBudget(double[] state, int mode, double elapsed, double cpu, double gpu,
                               int fps, int width, int height, boolean background) {
        var core = THREAD.get();
        var memory = core.instance.memory();
        int address = core.budgetBuffer;
        // Keep the accumulator per workbench. The WASM buffer is only the call's scratch space.
        for (int i = 0; i < 7; i++) memory.writeF64(address + i * Double.BYTES, state[i]);
        core.researchBudget.apply(mode, bits(elapsed), bits(cpu), bits(gpu), fps, width, height, background ? 1 : 0);
        for (int i = 0; i < state.length; i++) state[i] = memory.readDouble(address + i * Double.BYTES);
    }

    private static long bits(double value) { return Double.doubleToRawLongBits(value); }
    private static double number(ExportFunction function, long... values) {
        return Double.longBitsToDouble(function.apply(values)[0]);
    }
}
