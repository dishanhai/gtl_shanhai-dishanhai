package com.dishanhai.gt_shanhai.client.loading;

import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** 山海：只列出登入流程中的原生畫面，避免擋住錯誤與返回畫面。 */
final class ShanhaiLoadingScreens {
    private ShanhaiLoadingScreens() {}

    // WorldOpenFlows continues directly into doWorldLoad on acceptance. The question
    // must keep the session alive without drawing the backdrop over its buttons.
    static boolean awaitsPackChoice(Class<?> type, Component title) {
        return ConfirmScreen.class.isAssignableFrom(type)
                && title.getContents() instanceof TranslatableContents text
                && text.getKey().equals("multiplayer.texturePrompt.failure.line1");
    }

    static boolean contains(Class<?> type) {
        return ConnectScreen.class.isAssignableFrom(type) || GenericDirtMessageScreen.class.isAssignableFrom(type)
                || LevelLoadingScreen.class.isAssignableFrom(type) || ReceivingLevelScreen.class.isAssignableFrom(type)
                || ProgressScreen.class.isAssignableFrom(type);
    }
}
