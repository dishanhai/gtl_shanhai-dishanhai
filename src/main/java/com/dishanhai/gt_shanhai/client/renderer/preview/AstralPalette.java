// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.preview;

/** Opaque sRGB colors shared by the group's scene and foreground palettes. */
public final class AstralPalette {
    public static final int DEEP_SPACE = 0xff060a12;
    public static final int SPACE_ALLOY = 0xff142132;
    public static final int CIVILIZATION_SILVER = 0xffa8bfd4;
    public static final int IMAGINARY_GOLD = 0xffcbb58b;
    public static final int ORIGIN_BLUE = 0xff91bce8;
    public static final int INVERSE_VIOLET = 0xff9b89c6;
    public static final int STELLAR_AMBER = 0xffe5b77a;
    public static final int HORIZON_WHITE = 0xffe1e9f3;
    public static final int HORIZON_BLACK = 0xff08080e;
    public static final int KNOWLEDGE_BLUE = 0xff83acc9;
    public static final int MEMORIAL_GOLD = 0xffb4a182;
    public static final int PRIMARY_TEXT = 0xffedf5ff;
    public static final int SECONDARY_TEXT = 0xffa3b3c7;
    public static final int MUTED_TEXT = 0xff879fb4;
    public static final int SUCCESS = 0xff8bd8bf;
    public static final int WARNING = 0xffe3b477;
    public static final int CRITICAL = 0xffe17a80;

    private AstralPalette() {}

    public static int withOpacity(int color, int opacity) {
        return (color & 0xffffff) | (opacity << 24);
    }
}
