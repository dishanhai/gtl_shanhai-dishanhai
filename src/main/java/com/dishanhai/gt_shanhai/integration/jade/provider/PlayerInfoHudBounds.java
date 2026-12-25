package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Render-thread only. Keep the optional Jade plugin out of the SHCLIB render path. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class PlayerInfoHudBounds {
    private static Rect last, drawn;
    private static int width, height, world;
    private static double scale;

    private PlayerInfoHudBounds() {}

    // UUK can paint after Jade in RenderGuiEvent.Post. Expire the previous area after one frame.
    @SubscribeEvent
    public static void begin(RenderGuiEvent.Pre event) {
        var client = Minecraft.getInstance();
        var viewport = event.getWindow();
        int id = System.identityHashCode(client.level);
        last = client.screen == null && world == id && width == viewport.getGuiScaledWidth()
                && height == viewport.getGuiScaledHeight() && scale == viewport.getGuiScale() ? drawn : null;
        drawn = null;
        world = id;
        width = viewport.getGuiScaledWidth();
        height = viewport.getGuiScaledHeight();
        scale = viewport.getGuiScale();
    }

    public static void record(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0 || Minecraft.getInstance().screen != null) return;
        drawn = last != null && last.x() == x && last.y() == y && last.width() == w && last.height() == h
                ? last : new Rect(x, y, w, h);
    }

    static @Nullable Rect visible() {
        return Minecraft.getInstance().screen == null ? (drawn == null ? last : drawn) : null;
    }
}
