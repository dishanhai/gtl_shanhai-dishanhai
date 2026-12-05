// Author: dishanhai
package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipArt;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.ui.Element;

/** A bounded Jade decoration using only the data already attached to the overlay. */
final class SeriesJadeArt extends Element {
    private final String art;
    private final float activity;
    private final int indicator;
    private final Vec2 size;

    SeriesJadeArt(String art, float activity, int indicator, boolean compact) {
        this.art = art;
        this.activity = activity;
        this.indicator = indicator;
        this.size = compact ? new Vec2(24, 16) : new Vec2(44, 29);
    }

    @Override public Vec2 getSize() { return size; }

    @Override
    public void render(GuiGraphics g, float x, float y, float maxX, float maxY) {
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        if (!options.themed() || !options.proxy()) return;
        int left = Math.round(x), top = Math.round(y), width = (int) size.x, height = (int) size.y;
        // Jade translates and scales the overlay before rendering elements. Minecraft 1.20.1 scissoring uses screen coordinates.
        var pose = g.pose().last().pose();
        float screenX = pose.m30() + left * pose.m00(), screenY = pose.m31() + top * pose.m11();
        g.enableScissor(Mth.floor(screenX), Mth.floor(screenY),
                Mth.ceil(screenX + width * pose.m00()), Mth.ceil(screenY + height * pose.m11()));
        try {
            SeriesTooltipArt.draw(g, art, left + 2, top, width - 3, height,
                    activity > 0 && options.animated(false) ? Util.getMillis() / 1000.0 : 0,
                    activity, activity > 0 ? .98f : .58f, false);
            g.fill(left, top + 4, left + 1, top + height - 4, indicator);
        } finally {
            g.disableScissor();
        }
    }
}
