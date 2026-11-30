package com.dishanhai.gt_shanhai.client.guide

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraftforge.client.ForgeHooksClient

/** The first screen owns the native input transition. Child layers preserve their source screen. */
internal object KnowledgeScreens {
    fun open(client: Minecraft, screen: Screen, replaceRoot: Boolean = false): Boolean {
        if (client.screen == null || replaceRoot) client.setScreen(screen)
        else ForgeHooksClient.pushGuiLayer(client, screen)
        return client.screen === screen
    }
}
