package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.glass.GlassBlur;
import com.dishanhai.sh_better_ui.client.blur.GlassStyle;
import com.dishanhai.sh_better_ui.client.glass.GuiRect;
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.theme.ThemeScope;
import com.dishanhai.sh_better_ui.theme.ThemeSnapshot;
import com.dishanhai.sh_better_ui.theme.token.ColorValue;
import com.dishanhai.sh_better_ui.theme.token.ThemeToken;
import com.dishanhai.sh_better_ui.theme.token.ThemeTokens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;

final class TerminalTheme {
    enum Material { FULL, BALANCED, PERFORMANCE }
    enum Surface { FLAT, FLOAT, INSET, RISK }
    enum Ink {
        BACKGROUND(0xff0a131e, ThemeTokens.BACKGROUND), SURFACE(0xff122231, ThemeTokens.SURFACE),
        RAISED(0xff192d3d, ThemeTokens.SURFACE_ELEVATED), INTERACTIVE(0xff203747, ThemeTokens.SURFACE_SECONDARY),
        HOVER(0xff2b4a5e, ThemeTokens.BORDER), ACCENT(0xff71ddf4, ThemeTokens.ACCENT),
        ACTION(0xffeaf6ff, ThemeTokens.TEXT), PRIMARY(0xffc8dbea, ThemeTokens.TEXT),
        SECONDARY(0xff91a9ba, ThemeTokens.TEXT_SECONDARY), TERTIARY(0xff71899c, ThemeTokens.TEXT_SECONDARY),
        DISABLED(0xff526477, ThemeTokens.TEXT_DISABLED), SUCCESS(0xff6edcb2, ThemeTokens.SUCCESS),
        WARNING(0xfff2be73, ThemeTokens.WARNING), DANGER(0xfff47780, ThemeTokens.ERROR);

        final int base;
        final ThemeToken<ColorValue> token;
        Ink(int base, ThemeToken<ColorValue> token) { this.base = base; this.token = token; }
    }

    private static final Ink[] INKS = Ink.values();
    private final int[] palette = new int[INKS.length];
    private ThemeScope scope;
    private ThemeSnapshot snapshot;
    private boolean highContrast;
    private GuiRect backdrop;
    boolean reduced;

    void frame() {
        scope = ShBetterUiApi.themes().global();
        var preferences = UiPreferences.configured().withTheme(scope);
        reduced = TerminalGlassUi.reduced() || preferences.reducedMotion();
        var current = scope.snapshot();
        if (snapshot == current && highContrast == preferences.highContrast()) return;
        snapshot = current;
        highContrast = preferences.highContrast();
        for (Ink ink : INKS) {
            int change = scope.resolve(ink.token).argb();
            boolean text = ink == Ink.SECONDARY || ink == Ink.TERTIARY || ink == Ink.PRIMARY || ink == Ink.ACTION;
            palette[ink.ordinal()] = highContrast && text ? 0xff000000 | scope.resolve(ThemeTokens.TEXT).argb()
                    : blend(ink.base, 0xff000000 | change, .17f);
        }
    }

    Material effective(Material chosen) {
        if (scope.preferences().lowPerformance() || highContrast) return Material.PERFORMANCE;
        var window = Minecraft.getInstance().getWindow();
        return chosen == Material.FULL && (long) window.getWidth() * window.getHeight() > 3600000
                ? Material.BALANCED : chosen;
    }

    int color(Ink ink) { return palette[ink.ordinal()]; }

    static int blend(int from, int to, float amount) {
        return ShBetterUiApi.motion().lerpColor(from, to, amount);
    }

    static int alpha(int color, int alpha) { return (color & 0xffffff) | (alpha << 24); }

    static void box(GuiGraphics g, int x, int y, int w, int h, float corner, int fill, int edge) {
        RoundedCorners.draw(g, x, y, w, h, corner, edge == 0 ? 0 : .75f, edge, fill);
    }

    void layout(int x, int y, int w, int h) {
        backdrop = new GuiRect(x, y, w, h);
    }

    void panel(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, Material material, float reveal) {
        boolean full = material == Material.FULL;
        if (material != Material.PERFORMANCE) {
            GlassBlur.tryBackdrop(g, backdrop, (full ? .40f : .24f) * reveal,
                    full ? GlassStyle.LIQUID_REGULAR : GlassStyle.BACKDROP, full ? 6f : 3f, 12f);
            if (full) box(g, x - 4, y - 1, w + 8, h + 9, 15, 0x2a000000, 0);
            box(g, x - 1, y + 2, w + 2, h + 3, 13, 0x4a000000, 0);
        }
        int edge = alpha(color(Ink.SECONDARY), full ? 80 : 52);
        box(g, x, y, w, h, 12, alpha(color(Ink.BACKGROUND), material == Material.PERFORMANCE ? 255 : 202), edge);
        if (material != Material.PERFORMANCE) {
            g.fillGradient(x + 12, y + 1, x + w - 12, y + 8, alpha(color(Ink.SECONDARY), full ? 39 : 24), 0);
            g.fillGradient(x + 12, y + h - 9, x + w - 12, y + h - 1, 0, 0x51000000);
        }
        if (full && !reduced && mouseY >= y && mouseY < y + h && mouseX >= x && mouseX < x + w) {
            int start = Math.max(x + 12, mouseX - 30);
            int end = Math.min(x + w - 12, mouseX + 30);
            if (end > start) g.fill(start, y + 1, end, y + 2, alpha(color(Ink.ACCENT), 35));
        }
    }

    void surface(GuiGraphics g, Surface surface, int x, int y, int w, int h, Ink tint,
                 float active, float hover, boolean focused, Material quality, int pointerX, boolean pressed) {
        if (surface == Surface.FLAT && !focused && !pressed && active < .01f && hover < .01f) return;
        boolean inset = surface == Surface.INSET;
        boolean risk = surface == Surface.RISK;
        boolean full = quality == Material.FULL;
        int accent = color(tint);
        int shade = color(inset ? Ink.BACKGROUND : Ink.INTERACTIVE);
        float illumination = pressed ? .04f : hover * .32f;
        int opacity = surface == Surface.FLAT ? Math.round(158 * Math.max(active, Math.max(illumination, hover)))
                : risk ? Math.round(170 + active * 55) : inset ? 205 : 230;
        int fill = alpha(blend(blend(shade, color(Ink.HOVER), illumination), accent,
                risk ? .16f + active * .16f : active * .22f), opacity);
        int edge = focused ? accent : alpha(blend(color(Ink.SECONDARY), accent, active), Math.round(25 + 91 * active));
        if (full && surface == Surface.FLOAT && !pressed) box(g, x, y + 1, w, h + 1, 5, 0x47000000, 0);
        box(g, x, y, w, h, 5, fill, edge);
        if (quality == Material.PERFORMANCE || w < 12 || h < 8) return;
        int highlight = alpha(blend(color(Ink.ACTION), accent, active), full ? 42 : 24);
        g.fillGradient(x + 5, y + 1, x + w - 5, y + 5, inset ? 0x68000000 : highlight, 0);
        g.fill(x + 5, y + h - 2, x + w - 5, y + h - 1, inset ? 0x18ffffff : 0x39000000);
        if (full && !reduced && hover > .02f && !pressed) {
            int start = Math.max(x + 5, pointerX - 15), end = Math.min(x + w - 5, pointerX + 15);
            if (end > start) g.fill(start, y + 1, end, y + 2, alpha(accent, Math.round(73 * hover)));
        }
    }
}
