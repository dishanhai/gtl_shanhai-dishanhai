package com.dishanhai.gt_shanhai.client.loading;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** 山海：窄視窗仍保留完整字串，過長內容逐行換行。 */
public final class ShanhaiLoadingLayout {
    static final int CREDIT_WIDTH = 184;
    static final int CREDIT_HEIGHT = 52;
    private ShanhaiLoadingLayout() {}

    static Genesis genesis(int width, int height) {
        return genesis(width, height, false);
    }

    static Genesis genesis(int width, int height, boolean legacy) {
        boolean reference = !legacy && width >= 320 && width >= height * 1.4f;
        int contentLeft = reference ? Math.round(width * .105f) : 0;
        int contentWidth = reference ? Math.round(width * .32f) : width;
        int small = Math.clamp(Math.round(Math.min(height * .021f, width * .036f)), 6, 24);
        int title = Math.round(height * .066f);
        int stageTop = Math.max(title + small * 4, Math.round(height * .17f));
        int stageBottom = Math.round(height * .56f);
        int name = stageBottom + Math.round(height * .008f);
        int nameSize = Math.clamp(Math.round(Math.min(height * .045f, width * .074f)), 10, 60);
        int english = name + Math.round(nameSize * 1.34f);
        int era = english + Math.round(small * 1.75f);
        int creed = era + Math.round(small * 1.70f);
        int gaugeWidth = reference ? contentWidth : Math.round(Math.min(width * .84f, Math.max(width * .48f, small * 29f)));
        int gaugeY = Math.max(creed + small * 2, Math.round(height * .895f));
        gaugeY = Math.min(gaugeY, height - Math.round(small * 2.6f));
        return new Genesis(title, stageTop, stageBottom, name, english, era, creed, nameSize, small,
                reference ? contentLeft : (width - gaugeWidth) / 2, gaugeWidth, gaugeY,
                contentLeft, contentWidth, reference);
    }

    record Genesis(int titleY, int stageTop, int stageBottom, int nameY, int englishY, int eraY, int creedY,
                   int nameSize, int size, int gaugeLeft, int gaugeWidth, int gaugeY,
                   int contentLeft, int contentWidth, boolean reference) {
        float markSide(int width) { return Math.min(Math.min(width * .62f, contentWidth * .9f), (stageBottom - stageTop) * .88f); }
        float centerX() { return contentLeft + contentWidth * .5f; }
    }

    /** 原生 GUI 座標，小視窗改排版而不縮字。 */
    public static GlassPanel glassPanel(int guiWidth, int guiHeight) {
        return glassPanel(guiWidth, guiHeight, false);
    }

    static GlassPanel glassPanel(int guiWidth, int guiHeight, boolean showArtwork) {
        return glassPanel(guiWidth, guiHeight, showArtwork, false);
    }

    static GlassPanel glassPanel(int guiWidth, int guiHeight, boolean showArtwork, boolean reserveCredits) {
        int margin = guiHeight < 240 ? 10 : 16;
        int width = Math.max(1, Math.min(760, guiWidth - margin * 2));
        int height = Math.max(1, Math.min(440, guiHeight - margin * 2));
        boolean side = showArtwork && sideBySide(guiWidth, guiHeight);
        if (side) {
            width = Math.min(width, Math.min(460, Math.max(215, Math.round(guiWidth * .38f))));
            height = Math.min(height, Math.max(178, Math.round(guiHeight * .68f)));
        }
        int x = side ? margin : (guiWidth - width) / 2, y = (guiHeight - height) / 2;
        // Keep the bottom edge and native text size when the meteor needs its own header.
        if (reserveCredits && guiWidth >= CREDIT_WIDTH && guiWidth - x - width < CREDIT_WIDTH
                && guiHeight >= 220 && y < CREDIT_HEIGHT) {
            height -= CREDIT_HEIGHT - y;
            y = CREDIT_HEIGHT;
        }
        int padding = width >= 560 ? 18 : 12;
        int rail = width >= 560 ? 128 : 0;
        int header = height >= 220 ? 56 : 44;
        int contentX = x + padding + (rail > 0 ? rail + 18 : 0);
        int contentTop = y + header + 12;
        int contentWidth = width - padding * 2 - (rail > 0 ? rail + 18 : 0);
        int contentBottom = y + height - 38;
        return new GlassPanel(x, y, width, height, padding, rail, contentX, contentTop,
                contentWidth, contentBottom, Math.max(1, (contentBottom - contentTop - 20) / 16));
    }

    private static boolean sideBySide(int width, int height) {
        return width >= 370 && (long) width * 10 >= (long) height * 14;
    }

    static float artworkInset(int width, int height) {
        if (!sideBySide(width, height)) return 0;
        var panel = glassPanel(width, height, true);
        return (panel.x() + panel.width()) / (float) width;
    }

    public record GlassPanel(int x, int y, int width, int height, int padding, int railWidth,
                             int contentX, int contentTop, int contentWidth, int contentBottom, int rowCapacity) {
        public int lineHeight() { return 16; }
        public int footerY() { return y + height - 22; }
    }

    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
        var lines = new ArrayList<String>();
        StringBuilder line = new StringBuilder();
        for (int offset = 0; offset < text.length();) {
            int codepoint = text.codePointAt(offset);
            String character = new String(Character.toChars(codepoint));
            if (line.length() > 0 && (codepoint == '\n' || width.applyAsInt(line + character) > Math.max(1, maxWidth))) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (codepoint != '\n') line.append(character);
            offset += Character.charCount(codepoint);
        }
        if (line.length() > 0) lines.add(line.toString());
        return List.copyOf(lines);
    }
}
