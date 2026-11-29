// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.loading.StarHarvesterBackdrop;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;

/**
 * 主菜单初始化完成后显示当前最高版本的更新公告。
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class ChangelogClientEvents {

    private static boolean shownThisLaunch;
    private static WeakReference<Screen> announcement = new WeakReference<>(null);

    private ChangelogClientEvents() {
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (shownThisLaunch || !(event.getScreen() instanceof TitleScreen titleScreen)) {
            return;
        }
        var client = Minecraft.getInstance();
        client.tell(() -> {
            if (shownThisLaunch || client.screen != titleScreen) return;
            shownThisLaunch = true;
            if (new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openUnread(titleScreen)) {
                announcement = new WeakReference<>(client.screen);
            }
        });
    }

    /** Called immediately before the shared announcement panel is drawn. */
    public static void renderBackground(UiScreen screen, UiFrame frame) {
        var client = Minecraft.getInstance();
        if (announcement.get() != screen || client.screen != screen || client.getOverlay() != null) return;
        frame.graphics().flush();
        StarHarvesterBackdrop.drawAnnouncement(screen);
    }
}
