package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;

/** Local chrome only. Navigation, machine readings and hit testing never wait for these tracks. */
public final class TerminalFeedback implements AutoCloseable {
    private final InterruptibleAnimation page = new InterruptibleAnimation(Spring.PANEL, 0f);
    private int severity;
    private long warningAt;
    private boolean warningActive;

    public void pageChanged(long now, boolean still) {
        // Alternating endpoints gives a new accent from the current brightness, even on rapid A/B/A.
        float target = 1f - page.target();
        if (still) page.snapTo(target);
        else page.blendTo(target, now, 0, 180, InterruptibleAnimation.BlendCurve.SMOOTHSTEP);
    }

    public float pageAccent(long now, boolean still) {
        float t = page.sample(now, still);
        return 4f * t * (1f - t);
    }

    /** 0 = normal/unknown, 1 = warning, 2 = fault. Only a new or escalating condition calls attention. */
    public float warningAccent(int level, long now, boolean still) {
        if (level > severity) {
            warningAt = now;
            warningActive = true;
        }
        if (still || level < severity) warningActive = false;
        severity = level;
        if (!warningActive) return 0f;
        float t = Math.clamp((now - warningAt) / 200f, 0f, 1f);
        if (t == 1f) warningActive = false;
        return (1f - t) * (1f - t);
    }

    /** Same duration contract for both UIs. Reverse from the visible position, not the old endpoint. */
    public static void drawer(InterruptibleAnimation track, boolean open, long now, boolean still) {
        float target = open ? 1f : 0f;
        if (still) track.snapTo(target);
        else if (track.target() != target) {
            float remaining = Math.abs(target - track.sample(now));
            track.blendTo(target, now, 0, Math.max(1, Math.round((open ? 210 : 140) * remaining)),
                    InterruptibleAnimation.BlendCurve.SMOOTHSTEP);
        }
    }

    @Override public void close() { page.close(); }
}
