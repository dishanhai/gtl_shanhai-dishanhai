package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterRust;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFxQuality;
import org.lwjgl.opengl.GL;

import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL33.*;

/** Keeps view-dependent detail continuous and limits expensive passes to the closest visible device. */
final class StarLifterQualityBudget {
    private static final long ADJUST_INTERVAL = 750_000_000L;
    private static final Map<String, Sample> DEVICES = new HashMap<>();
    private static long frame, previousFrame, lastAdjustment, lastQueryFrame, submitStart, opticsCooldown;
    private static double frameMs = 12, cpuMs, gpuMs, dt;
    private static int tier = 2, queryStart, queryEnd;
    private static boolean pending, measuring;

    private record Sample(float detail, long frame) {}

    private StarLifterQualityBudget() {}

    static void begin(long now) {
        frame++;
        dt = previousFrame == 0 ? 1.0 / 60 : Math.min(.12, (now - previousFrame) * 1e-9);
        previousFrame = now;
        frameMs += (dt * 1000 - frameMs) * -Math.expm1(-dt / .38);
        if (pending && frame - lastQueryFrame >= 4 && glGetQueryObjecti(queryEnd, GL_QUERY_RESULT_AVAILABLE) != 0) {
            double measured = (glGetQueryObjectui64(queryEnd, GL_QUERY_RESULT)
                    - glGetQueryObjectui64(queryStart, GL_QUERY_RESULT)) / 1_000_000.0;
            gpuMs += (measured - gpuMs) * .35;
            pending = false;
        }
        if (frame % 64 == 0) DEVICES.values().removeIf(sample -> frame - sample.frame() > 64);
        if (now - lastAdjustment >= ADJUST_INTERVAL) {
            tier = StarLifterRust.budget(frameMs, cpuMs, gpuMs, tier);
            lastAdjustment = now;
        }
    }

    static float detail(String name, double diameter, double radiusDistance, int rank, boolean enhanced) {
        var preference = StarLifterFxQuality.current();
        int maximum = preference == StarLifterFxQuality.ADAPTIVE ? tier : preference.ordinal();
        if (!enhanced) maximum = Math.min(maximum, 1);
        float target = StarLifterRust.detail(diameter, radiusDistance, rank, maximum);
        Sample prior = DEVICES.get(name);
        float value = prior == null ? target
                : (float) (prior.detail() + (target - prior.detail()) * -Math.expm1(-dt / .22));
        if (Math.abs(value - target) < .01f) value = target;
        DEVICES.put(name, new Sample(value, frame));
        return value;
    }

    static void startSubmission() {
        submitStart = System.nanoTime();
        if (StarLifterFxQuality.current() != StarLifterFxQuality.ADAPTIVE || pending || frame - lastQueryFrame < 24) return;
        var caps = GL.getCapabilities();
        if (!caps.OpenGL33 && !caps.GL_ARB_timer_query) return;
        if (queryStart == 0) {
            queryStart = glGenQueries();
            queryEnd = glGenQueries();
        }
        glQueryCounter(queryStart, GL_TIMESTAMP);
        measuring = true;
    }

    static void endSubmission() {
        cpuMs += ((System.nanoTime() - submitStart) / 1_000_000.0 - cpuMs) * .12;
        if (measuring) {
            glQueryCounter(queryEnd, GL_TIMESTAMP);
            measuring = false;
            pending = true;
            lastQueryFrame = frame;
        }
    }

    static boolean canRefract() {
        if (StarLifterFxQuality.current() != StarLifterFxQuality.ADAPTIVE) return true;
        if (previousFrame < opticsCooldown) return false;
        if (gpuMs < 1.45 && cpuMs < 1.2) return true;
        opticsCooldown = previousFrame + 2_000_000_000L;
        return false;
    }

    static String diagnostics() {
        return String.format(java.util.Locale.ROOT, "%s/%d %.2f / %.3f / %.3f ms",
                StarLifterFxQuality.current(), tier, frameMs, cpuMs, gpuMs);
    }

    static void release() {
        DEVICES.clear();
        if (queryStart != 0) {
            glDeleteQueries(queryStart);
            glDeleteQueries(queryEnd);
            queryStart = queryEnd = 0;
        }
        pending = measuring = false;
        previousFrame = lastAdjustment = opticsCooldown = 0;
        frameMs = 12;
        cpuMs = gpuMs = 0;
        tier = 2;
    }
}
