package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import snownee.jade.api.ITooltip;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.overlay.OverlayRenderer;

final class JadePanelSurface {
    private JadePanelSurface() {}

    static boolean draw(ITooltip tooltip, Rect2i area, GuiGraphics graphics, ColorSetting colors, TooltipTheme theme) {
        float scale = MillenniumJadePanel.place(tooltip, graphics, area, 1);
        // Jade 11.13.3 omits renderBackgroundCallback from loadComplete's sorted callback lists.
        // Paint in screen coordinates here, before Jade applies its own translation and fade.
        if (colors.alpha <= 0) return false;
        var bounds = new Rect(0, 0, Math.round(area.getWidth() / scale), Math.round(area.getHeight() / scale));
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(area.getX(), area.getY(), Minecraft.getInstance().screen == null ? 1 : 100);
            pose.scale(scale, scale, 1);
            TooltipSurface.panel(graphics, bounds, theme, colors.alpha * OverlayRenderer.alpha);
            colors.alpha = 0;
        } finally {
            pose.popPose();
        }
        return false;
    }
}
