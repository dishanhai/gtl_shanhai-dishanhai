package com.dishanhai.gt_shanhai.integration.jade.provider;

/** All inputs except Jade's scale are in Minecraft GUI coordinates. */
record StellarJadeLayout(int width, int height) {
    static final int EDGE = 5;
    static final int BOTTOM_HUD = 52;
    static final int LINE = 11;
    static final int SECTION_HEADER = 12;

    static StellarJadeLayout measure(int viewportWidth, int viewportHeight, float scale,
                                    int horizontalPadding, int verticalPadding,
                                    double widthFraction, double heightFraction) {
        int safeWidth = Math.max(1, viewportWidth - EDGE * 2);
        int safeHeight = Math.max(1, viewportHeight - BOTTOM_HUD - EDGE);
        return new StellarJadeLayout(
                Math.max(1, (int) (safeWidth * widthFraction / scale) - horizontalPadding),
                Math.max(1, (int) (safeHeight * heightFraction / scale) - verticalPadding));
    }

    static int pages(int entries, int cells) {
        return Math.ceilDiv(entries, cells);
    }

    static int x(int proposed, int width, int viewport) {
        return Math.clamp(proposed, EDGE, Math.max(EDGE, viewport - width - EDGE));
    }

    static int y(int proposed, int width, int height, int viewportWidth, int viewportHeight, int x) {
        int bottom = Math.max(EDGE, viewportHeight - BOTTOM_HUD - height);
        int y = Math.clamp(proposed, EDGE, bottom);
        int centerX = viewportWidth / 2, centerY = viewportHeight / 2;
        if (x < centerX + 5 && x + width > centerX - 5 && y < centerY + 5 && y + height > centerY - 5) {
            int above = centerY - 5 - height;
            int below = centerY + 5;
            if (above >= EDGE) y = above;
            if (below <= bottom && (above < EDGE || Math.abs(below - proposed) < Math.abs(above - proposed))) y = below;
        }
        return y;
    }
}
