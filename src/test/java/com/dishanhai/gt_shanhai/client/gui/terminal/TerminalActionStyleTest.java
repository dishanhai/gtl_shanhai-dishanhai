package com.dishanhai.gt_shanhai.client.gui.terminal;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TerminalActionStyleTest {
    @Test void foregroundSurvivesBothBoundsOfTheLocalLdrComposite() {
        for (var style : TerminalActionStyle.values()) {
            for (int scene : new int[]{0, 0xffffff}) {
                assertTrue(contrast(luminance(style.ink), luminance(over(style.face, scene))) >= 4.5,
                        style + " on " + Integer.toHexString(scene));
            }
        }
    }

    @Test void atLeastOneFocusRingRemainsDistinctOverTheEntireLuminanceRange() {
        for (int level = 0; level <= 255; level++) {
            double scene = luminance(level * 0x010101);
            assertTrue(Math.max(contrast(scene, luminance(TerminalActionStyle.FOCUS_LIGHT)),
                    contrast(scene, luminance(TerminalActionStyle.FOCUS_DARK))) >= 3.0);
        }
    }

    @Test void disabledWinsOverHoverAndConfirmation() {
        assertSame(TerminalActionStyle.DISABLED, TerminalActionStyle.action(false, true, true, true));
        assertSame(TerminalActionStyle.ARMED, TerminalActionStyle.action(true, true, true, false));
        assertSame(TerminalActionStyle.PRESSED, TerminalActionStyle.action(true, false, true, true));
        assertSame(TerminalActionStyle.HOVER, TerminalActionStyle.action(true, false, true, false));
        assertSame(TerminalActionStyle.READY, TerminalActionStyle.action(true, false, false, false));
    }

    private static int over(int face, int scene) {
        int out = 0, alpha = face >>> 24;
        for (int shift : new int[]{16, 8, 0}) {
            int fg = face >>> shift & 255, bg = scene >>> shift & 255;
            out |= ((fg * alpha + bg * (255 - alpha) + 127) / 255) << shift;
        }
        return out;
    }

    private static double luminance(int color) {
        return .2126 * linear(color >> 16) + .7152 * linear(color >> 8) + .0722 * linear(color);
    }

    private static double linear(int value) {
        double s = (value & 255) / 255d;
        return s <= .04045 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4);
    }

    private static double contrast(double a, double b) {
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }
}
