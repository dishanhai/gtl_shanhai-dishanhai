// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.branding.BrandOpeningScreen;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 主菜单初始化完成后显示当前最高版本的更新公告。
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class ChangelogClientEvents {

    private static boolean shownThisLaunch;

    private ChangelogClientEvents() {
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof UiScreen ui && AnnouncementEdition.owns(ui)) {
            AnnouncementEdition.controls(ui);
        }
        if (!(event.getScreen() instanceof TitleScreen titleScreen)) return;
        var client = Minecraft.getInstance();
        event.addListener(Button.builder(Component.translatable("gui.gt_shanhai.announcement.open"), button -> {
            titleScreen.setFocused(button);
            new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openLatest(titleScreen);
        }).bounds(titleScreen.width - 100, 29, 94, 20).build());
        event.addListener(Button.builder(Component.translatable("gt_shanhai.brand.opening.standard"), button -> {
            titleScreen.setFocused(button);
            if (new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openLatest(titleScreen)) {
                BrandOpeningScreen.openStandard();
            }
        }).bounds(titleScreen.width - 124, 51, 118, 20).build());
        if (shownThisLaunch) return;
        client.tell(() -> {
            if (shownThisLaunch || client.screen != titleScreen) return;
            shownThisLaunch = true;
            new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openUnread(titleScreen);
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpening(ScreenEvent.Opening event) {
        if (!event.isCanceled() && event.getCurrentScreen() instanceof UiScreen previous
                && AnnouncementEdition.owns(previous) && event.getNewScreen() instanceof UiScreen next) {
            AnnouncementEdition.follow(next);
        }
    }
}
