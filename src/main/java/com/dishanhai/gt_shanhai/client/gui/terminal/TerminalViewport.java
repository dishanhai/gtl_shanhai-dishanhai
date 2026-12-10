package com.dishanhai.gt_shanhai.client.gui.terminal;

/**
 * Responsive chrome measured in Minecraft GUI units; the window has already applied GUI Scale.
 * Small work areas reflow instead of shrinking text. Only the render target uses physical pixels.
 */
public record TerminalViewport(int width, int height) {
    public boolean shortWorkspace() { return height < 280; }
    public boolean compact() { return width < 525 || shortWorkspace(); }
    public boolean matches(int width, int height) { return this.width == width && this.height == height; }

    // Quarter steps avoid changing type sizes on each pixel of a window drag.
    public float chromeScale() {
        int quarters = Math.min(width / 180, (int) (height * 4L / 450));
        return Math.clamp(quarters, 4, 6) * .25f;
    }
    public int units(int nominal) { return Math.round(nominal * chromeScale()); }
    public int margin() { return compact() ? 8 : units(12); }
    public int gap() { return compact() ? 6 : units(8); }
    public int actionHeight() { return units(18); }
    public int dockActionHeight() { return compact() ? 26 : units(30); }
    public int drawerWidth() { return Math.min(units(224), Math.max(132, width / 3)); }

    /** Minimum correction for a fixed native menu whose side tabs extend to its left. */
    public int frameOffset(int parentX,int frameWidth,int tabOverhang){
        int last=Math.max(0,width-frameWidth);
        return Math.clamp(parentX,Math.min(last,tabOverhang),last)-parentX;
    }
    public static double pixelsPerGuiUnit(int physical, int logical) { return physical / (double) logical; }

    /** One isotropic offscreen density, bounded on both axes including portrait. Input stays in GUI units. */
    public static double rasterDensity(int viewWidth, int viewHeight, int screenWidth, int screenHeight,
                                       int physicalWidth, int physicalHeight, int maxEdge) {
        return Math.min(maxEdge / (double) Math.max(viewWidth, viewHeight),
                Math.min(pixelsPerGuiUnit(physicalWidth,screenWidth), pixelsPerGuiUnit(physicalHeight,screenHeight)));
    }
}
