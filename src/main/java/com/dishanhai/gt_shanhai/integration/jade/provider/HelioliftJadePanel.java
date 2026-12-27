package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftArt;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Channel;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Reading;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Site;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt;
import com.dishanhai.gt_shanhai.client.gui.tooltip.HelioliftTooltip;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec2;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;
import snownee.jade.overlay.OverlayRenderer;

import java.util.ArrayList;
import java.util.List;

/** One Jade element. A dash is unknown, a cross is obstructed and an open diamond is a missing lens. */
final class HelioliftJadePanel extends Element {
    private static final int PAD = 4, BADGE = 38, STEP = 7;
    private static final String TEXT = "gt_shanhai.heliolift.jade.";
    private record Line(int x, int y, int color, FormattedCharSequence text) {}
    record Layout(int width, boolean badge, boolean detailed) {
        boolean usable() { return width >= 96; }
    }

    static Layout measure(int viewport, int maximum, float scale, int padding, boolean icon, boolean proxy,
                          boolean detailed) {
        int available = (int) (viewport * (detailed ? .56f : .50f) / scale);
        int box = Math.min(Math.min(maximum, available), detailed ? 256 : 232) - padding - 2;
        boolean badge = icon && proxy && box >= 164;
        // Jade adds a three-pixel gap even for the empty icon that yields its place to the badge.
        return new Layout(Math.max(0, box - (icon ? badge ? 3 : 19 : 0)), badge, detailed);
    }

    final TooltipTheme theme;
    private final Font font = Minecraft.getInstance().font;
    private final List<Line> lines = new ArrayList<>();
    private final StringBuilder narration = new StringBuilder();
    private final List<Channel> channels;
    private final @Nullable Tier tier;
    private final boolean badge, motion;
    private final int right, badgeY, rule;
    private int y = PAD, meterY;

    HelioliftJadePanel(Layout layout, Component title, String material, @Nullable Site site, @Nullable Reading reading) {
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        boolean contrast = UiPreferences.configured().highContrast();
        tier = site == null ? null : site.layout().tier();
        channels = reading == null ? List.of() : reading.channels();
        int accent = HelioliftArt.accent(tier);
        var base = ShanhaiTooltips.material(TooltipTypes.TELEMETRY, accent,
                window.getGuiScaledWidth(), window.getGuiScaledHeight());
        theme = contrast ? base : new TooltipTheme(
                Math.round(255 * options.opacity()) << 24 | 0x101526, 0xff465372, accent, base.shadow(), base.highlight(),
                0xfffff1db, 0xffdee5f5, 0xffbcc8e4, 0xff8f9bb9, base.good(), 0xffffc28c, 0xffff806f,
                1, 1, base.padding(), base.gap(), base.minimumWidth(), base.maximumWidth(), base.enterMs(), base.exitMs());
        badge = layout.badge();
        motion = !contrast && options.animated(false) && IWailaConfig.get().getOverlay().getAnimation();
        right = layout.width() - PAD;
        int left = badge ? BADGE + 7 : PAD;
        if (badge && site == null) y += 5;
        paragraph(left, title, theme.title());
        if (site == null || reading == null) {
            paragraph(left, text("unlinked"), theme.secondary());
        } else {
            paragraph(left, text(reading.mounted() ? "mounted" : "inspect", HelioliftArt.tier(tier)),
                    reading.mounted() ? theme.accent() : theme.warning());
            var paths = paths(reading);
            boolean inline = font.width(paths) + STEP * channels.size() + 4 <= right - left;
            meterY = y + 4;
            paragraph(left, paths, theme.body());
            if (!inline) {
                meterY = y + 1;
                y += 6;
            }
        }
        if (badge) y = Math.max(y, BADGE + 2);
        badgeY = (y - BADGE) / 2;
        if (layout.detailed()) {
            y += 3;
            if (site != null && reading != null) {
                var warning = diagnostic(reading);
                if (warning != null) paragraph(PAD, warning, theme.warning());
                paragraph(PAD, text("center", site.center().toShortString()), theme.body());
                paragraph(PAD, text("anchor", site.anchor().toShortString()), theme.body());
            }
            paragraph(PAD, HelioliftTooltip.description(material), theme.secondary());
        }
        rule = y + 1;
        y += 6;
        var use = client.options.keyUse;
        if (use.isUnbound()) {
            paragraph(PAD + 8, text("bind", Component.translatable("key.use")), theme.warning());
        } else {
            if (client.player != null && client.player.isShiftKeyDown()) paragraph(PAD + 8, text("stand"), theme.warning());
            String action = site == null ? "gt_shanhai.heliolift.ui.preview" : "gt_shanhai.heliolift.ui.open";
            paragraph(PAD + 8, Component.translatable(action, use.getTranslatedKeyMessage()), theme.body());
        }
        size = new Vec2(layout.width(), y + 1);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(TEXT + key, args);
    }

    static Component paths(Reading reading) {
        int known = reading.channels().size() - reading.unknown();
        if (!reading.mounted() || known == 0) return text("pending");
        return reading.unknown() == 0 ? text("paths", reading.clear(), known)
                : text("partial", reading.clear(), known, reading.unknown());
    }

    static @Nullable Component diagnostic(Reading reading) {
        if (!reading.mounted()) return null;
        Channel unknown = null;
        for (var channel : reading.channels()) {
            if (channel.status() == Status.CLEAR || channel.issue() == null) continue;
            if (channel.status() == Status.UNLOADED) {
                if (unknown == null) unknown = channel;
                continue;
            }
            return text(channel.status() == Status.LENS ? "lens" : "blocked", channel.issue().toShortString());
        }
        return unknown == null ? null : text("unloaded", unknown.issue().toShortString());
    }

    private void paragraph(int left, Component value, int ink) {
        narration.append(value.getString()).append('\n');
        for (var line : font.split(value, right - left)) {
            lines.add(new Line(left, y, ink, line));
            y += font.lineHeight + 2;
        }
    }

    @Override public Vec2 getSize() { return size; }
    @Override public String getMessage() { return narration.toString().stripTrailing(); }

    @Override
    public void render(GuiGraphics g, float x, float top, float rightEdge, float bottom) {
        var pose = g.pose();
        float[] previous = OverlayRenderer.alpha < 1 ? RenderSystem.getShaderColor().clone() : null;
        pose.pushPose();
        try {
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3] * OverlayRenderer.alpha);
            pose.translate(Math.round(x), Math.round(top), 0);
            if (badge) HelioliftArt.badge(g, 2, badgeY, BADGE, tier, motion);
            var pen = StellarEngineeringArt.vector(g);
            pen.line(PAD, rule, right, rule, theme.edge(), .75f);
            pen.diamond(PAD + 2, rule + 9, 2.1f, theme.fault());
            for (int i = 0; i < channels.size(); i++) {
                int cx = right - (channels.size() - i) * STEP + 4;
                switch (channels.get(i).status()) {
                    case CLEAR -> pen.diamond(cx, meterY, 2.3f, theme.accent());
                    case LENS -> {
                        pen.diamond(cx, meterY, 2.6f, theme.fault());
                        pen.diamond(cx, meterY, 1.1f, theme.background());
                    }
                    case BLOCKED -> {
                        pen.line(cx - 2, meterY - 2, cx + 2, meterY + 2, theme.fault(), 1.1f);
                        pen.line(cx - 2, meterY + 2, cx + 2, meterY - 2, theme.fault(), 1.1f);
                    }
                    case UNLOADED -> pen.line(cx - 2, meterY, cx + 2, meterY, theme.muted(), 1f);
                }
            }
            g.flush();
            for (var line : lines) g.drawString(font, line.text(), line.x(), line.y(), line.color(), false);
        } finally {
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3]);
            pose.popPose();
        }
    }
}
