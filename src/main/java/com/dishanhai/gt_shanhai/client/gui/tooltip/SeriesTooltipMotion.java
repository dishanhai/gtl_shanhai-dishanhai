// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipLifecycle;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A hover session owns the decoration clock. Information renders immediately through the host tooltip.
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class SeriesTooltipMotion {
    record Sample(float entrance, float expansion, float seriesMix, int previousAccent) {}
    private record Trail(int x, int y, int width, int height, int accent, String art, int artWidth, boolean jei) {}

    private static final TooltipLifecycle HOVER = new TooltipLifecycle();
    private static final TooltipLifecycle EXPANSION = new TooltipLifecycle();
    private static final Object DETAILS = new Object();
    private static Screen owner;
    private static long frame, seenFrame, changedAt;
    private static String series;
    private static int accent, previousAccent;
    private static Trail trail;

    private SeriesTooltipMotion() {}

    static Sample show(String next, int nextAccent, String art, int x, int y, int width, int height,
                       int artWidth, boolean jei, boolean transition, long now) {
        Screen current = Minecraft.getInstance().screen;
        if (owner != current) clear();
        owner = current;
        if (series == null) {
            previousAccent = nextAccent;
        } else if (!series.equals(next)) {
            previousAccent = accent;
            changedAt = now;
        }
        series = next;
        accent = nextAccent;
        seenFrame = frame;
        trail = transition ? new Trail(x, y, width, height, nextAccent, art, artWidth, jei) : null;
        var entry = HOVER.show(DETAILS, next, now, 0, transition ? 110 : 0);
        boolean expanded = SeriesTooltipInput.details() || SeriesTooltipInput.topology();
        var detail = expanded ? EXPANSION.show(DETAILS, null, now, 0, transition ? 180 : 0)
                : EXPANSION.hide(now, transition ? 160 : 0);
        return new Sample(entry.opacity(), detail.opacity(),
                transition ? Math.min(1, Math.max(0, (now - changedAt) / 130f)) : 1, previousAccent);
    }

    @SubscribeEvent
    public static void startFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        frame++;
        if (owner != Minecraft.getInstance().screen) clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterScreen(ScreenEvent.Render.Post event) {
        if (trail == null || owner != event.getScreen() || frame - seenFrame <= 1) return;
        var opts = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        long now = Util.getMillis();
        var fade = HOVER.hide(now, opts.animated(trail.jei()) && opts.entrance() ? 80 : 0);
        if (fade.opacity() <= 0) {
            clear();
            return;
        }
        if (!opts.themed()) return;
        var g = event.getGuiGraphics();
        var last = trail;
        g.pose().pushPose();
        try {
            g.pose().translate(0, 0, 390);
            int y = last.y() + last.height() - 4;
            if (opts.frame()) {
                g.fill(last.x(), y, last.x() + last.width(), y + 1,
                        Math.round(80 * fade.opacity()) << 24 | last.accent() & 0xffffff);
            }
            if (opts.proxy() && last.artWidth() > 0) {
                int x = last.x() + last.width() - last.artWidth();
                g.enableScissor(x, last.y(), x + last.artWidth(), y);
                try {
                    SeriesTooltipArt.draw(g, last.art(), x, last.y() + 1, last.artWidth(), last.height() - 6,
                            now / 1000.0, .72f, fade.opacity() * .5f, false);
                } finally {
                    g.disableScissor();
                }
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static void clear() {
        HOVER.clear();
        EXPANSION.clear();
        trail = null;
        series = null;
        owner = null;
        changedAt = 0;
    }
}
