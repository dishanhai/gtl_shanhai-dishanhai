package com.dishanhai.gt_shanhai.client.jei.series;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class SeriesInputEvents {
    private SeriesInputEvents() {}

    public static SeriesOverlay current() {
        if (!SeriesJeiVersion.supported()) return null;
        var runtime = ShanhaiJEIPlugin.getRuntime();
        return runtime != null && runtime.getIngredientListOverlay() instanceof SeriesJeiPlatform.Overlay overlay
                ? overlay.gtShanhai$seriesOverlay() : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre event) {
        var overlay = current();
        if (overlay != null && overlay.mouse(event.getMouseX(), event.getMouseY(), event.getButton())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void released(ScreenEvent.MouseButtonReleased.Pre event) {
        var overlay = current();
        if (overlay != null && overlay.release(event.getButton())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        var overlay = current();
        if (overlay == null) return;
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double x = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
        double y = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
        if (overlay.keyboard(event.getKeyCode(), event.getScanCode(), event.getModifiers(), x, y)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void typed(ScreenEvent.CharacterTyped.Pre event) {
        var overlay = current();
        if (overlay != null && overlay.charTyped(event.getCodePoint(), event.getModifiers())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void keyReleased(ScreenEvent.KeyReleased.Pre event) {
        var overlay = current();
        if (overlay != null) overlay.keyReleased(event.getKeyCode());
    }
}
