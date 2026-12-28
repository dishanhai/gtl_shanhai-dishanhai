package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.tooltip.HatchTooltip;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.text.UiShortcutKeycaps;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import org.jetbrains.annotations.Nullable;
import snownee.jade.JadeClient;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;
import snownee.jade.overlay.OverlayRenderer;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.integration.jade.provider.HatchReadings.text;

/** A single measured element inside Jade. Its reading order is also its spoken order. */
final class HatchJadePanel extends Element {
    private record Line(int x, int y, FormattedCharSequence glyphs, int color) {}

    final BlockAccessor accessor;
    final TooltipTheme theme;
    private final Font font = Minecraft.getInstance().font;
    private final List<Line> lines = new ArrayList<>();
    private final StringBuilder speech = new StringBuilder();
    private final int width, rule, warning;
    private final ItemStack booster;
    private int y = 1, itemX, itemY = -1;

    HatchJadePanel(BlockAccessor accessor, HatchGuide guide, @Nullable CompoundTag part, HatchReadings readings, boolean detailed) {
        this.accessor = accessor;
        var window = Minecraft.getInstance().getWindow();
        var overlay = IWailaConfig.get().getOverlay();
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        theme = HatchTooltip.theme(TooltipTypes.TELEMETRY, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        warning = UiPreferences.configured().highContrast() ? theme.warning() : 0xffffc882;
        int[] padding = overlay.getTheme().padding;
        width = measure(window.getGuiScaledWidth(), overlay.getOverlayScale(), options.width(),
                padding[1] + padding[3], overlay.shouldShowIcon(), detailed);
        booster = readings.booster();
        pair(guide.socket(), mount(guide.kind(), part), false, false);
        rule = y + 1;
        y += 5;
        if (readings.rows().isEmpty()) paragraph(guide.specification(), theme.title(), 0, false);
        for (var row : readings.rows()) {
            pair(row.label(), row.value(), row.warning(), !booster.isEmpty() && row.label().equals(text("booster")));
        }
        if (detailed) {
            if (part == null || readings.rows().isEmpty()) paragraph(guide.purpose(), theme.body(), 0, false);
            else if (guide.kind() == HatchGuide.Kind.OVERCLOCK) paragraph(HatchGuide.text("use.round"), theme.body(), 0, false);
            else if (guide.kind() == HatchGuide.Kind.PROXY && readings.unbound()) {
                paragraph(guide.operation().getFirst(), theme.body(), 0, false);
            } else if (readings.rows().size() <= 3 && guide.kind() != HatchGuide.Kind.THREAD) {
                paragraph(guide.connection().getFirst(), theme.body(), 0, false);
            }
        } else {
            y += 1;
            // Narrators need the localized binding name, never a private-use keycap glyph.
            speech.append(text("details", JadeClient.showDetails.getTranslatedKeyMessage()).getString()).append('\n');
            wrap(text("details", UiShortcutKeycaps.binding(JadeClient.showDetails)), theme.secondary(), 0, false);
        }
        size = new Vec2(width, y);
        tag(HatchJadeData.ID);
    }

    static Component mount(HatchGuide.Kind kind, @Nullable CompoundTag part) {
        if (part == null) return text("unknown");
        if (kind == HatchGuide.Kind.SYNTHESIS) return text("standalone");
        if (!HatchJadeData.flag(part, "installed")) return text("unknown");
        if (part.getBoolean("installed")) return text("attached");
        return text(kind == HatchGuide.Kind.DISK ? "standalone" : "detached");
    }

    static int measure(int viewport, float scale, int maximum, int padding, boolean icon, boolean details) {
        int available = (int) (viewport * (details ? .61f : .52f) / Math.max(.25f, scale));
        return Math.max(88, Math.min(details ? 206 : 164, Math.min(maximum, available) - padding - (icon ? 19 : 0)));
    }

    private void pair(Component label, Component value, boolean alert, boolean item) {
        int gap = item ? 20 : 10;
        int ink = alert ? warning : theme.title();
        if (font.width(label) + gap + font.width(value) <= width) {
            int start = width - font.width(value);
            lines.add(new Line(0, y, label.getVisualOrderText(), theme.accent()));
            lines.add(new Line(start, y, value.getVisualOrderText(), ink));
            if (item) { itemX = start - 12; itemY = y; }
            y += font.lineHeight + 2;
            speech.append(label.getString()).append(' ').append(value.getString()).append('\n');
        } else {
            paragraph(label, theme.secondary(), 0, false);
            if (item) { itemX = 0; itemY = y; }
            paragraph(value, ink, item ? 12 : 0, true);
        }
    }

    private void paragraph(Component value, int color, int inset, boolean alignRight) {
        speech.append(value.getString()).append('\n');
        wrap(value, color, inset, alignRight);
    }

    private void wrap(Component value, int color, int inset, boolean alignRight) {
        for (var line : font.split(value, width - inset)) {
            lines.add(new Line(alignRight ? Math.max(inset, width - font.width(line)) : inset, y, line, color));
            y += font.lineHeight + 2;
        }
    }

    @Override public Vec2 getSize() { return size; }
    @Override public String getMessage() { return speech.toString().stripTrailing(); }

    @Override
    public void render(GuiGraphics g, float x, float top, float right, float bottom) {
        var pose = g.pose();
        float[] previous = OverlayRenderer.alpha < 1 ? RenderSystem.getShaderColor().clone() : null;
        pose.pushPose();
        try {
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3] * OverlayRenderer.alpha);
            pose.translate(Math.round(x), Math.round(top), 0);
            g.fill(0, rule, width, rule + 1, theme.edge());
            for (var line : lines) g.drawString(font, line.glyphs(), line.x(), line.y(), line.color(), false);
            if (itemY >= 0) {
                pose.translate(itemX, itemY, 0);
                pose.scale(.625f, .625f, 1);
                g.renderFakeItem(booster, 0, 0);
            }
        } finally {
            pose.popPose();
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3]);
        }
    }
}
