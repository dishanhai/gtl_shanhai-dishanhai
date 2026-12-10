package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import net.minecraft.client.gui.GuiGraphics;

/** Local paint only. Eligibility, confirmation and receipts belong to the terminal. */
public enum TerminalActionStyle {
    READY(0xf4dadfe5, 0xffc7ced5, 0xff181b20),
    HOVER(0xf9f0f3f6, 0xffffffff, 0xff181b20),
    PRESSED(0xf5bdc6d0, 0xff9aa7b3, 0xff181b20),
    ARMED(0xf5ebc791, 0xfff5d5a6, 0xff292015),
    PENDING(0xf32f2921, 0xffa58962, 0xffffd294),
    SUCCESS(0xf127332e, 0xff77958b, 0xffd4ead9),
    ERROR(0xf33a282b, 0xffb58b89, 0xffffb9af),
    DISABLED(0xed282d34, 0xff59616b, 0xffb0b7c0);

    public static final int SECONDARY = 0xffc1c7d0, FOCUS_LIGHT = 0xfff5f6f8, FOCUS_DARK = 0xff171b21;
    public final int face, edge, ink;

    TerminalActionStyle(int face, int edge, int ink) {
        this.face = face;
        this.edge = edge;
        this.ink = ink;
    }

    public static TerminalActionStyle action(boolean enabled, boolean confirm, boolean hovered, boolean pressed) {
        if (!enabled) return DISABLED;
        if (confirm) return ARMED;
        return pressed ? PRESSED : hovered ? HOVER : READY;
    }

    public void paint(GuiGraphics g, int x, int y, int w, int h, float radius) {
        RoundedCorners.draw(g, x, y, w, h, radius, 1f, edge, face);
    }

    /** Both rings stay inside the original hit rectangle. One remains distinct on bright or dark glass. */
    public static void focus(GuiGraphics g, int x, int y, int w, int h, float radius) {
        RoundedCorners.draw(g, x, y, w, h, radius, 1f, FOCUS_LIGHT, 0);
        if (w > 4 && h > 4)
            RoundedCorners.draw(g, x + 1, y + 1, w - 2, h - 2, Math.max(0f, radius - 1f), 1f, FOCUS_DARK, 0);
    }
}
