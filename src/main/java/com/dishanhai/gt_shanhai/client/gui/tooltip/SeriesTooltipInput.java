// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.text.UiShortcutKeycaps;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Observes held bindings without taking keyboard or mouse events from the hosting screen. */
public final class SeriesTooltipInput {
    private SeriesTooltipInput() {}

    public static boolean details() {
        return detailsHeld() || !topology() && ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().defaultDetails();
    }

    public static boolean detailsHeld() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_DETAILS;
        return useDefault(mapping) ? Screen.hasShiftDown() : held(mapping);
    }

    public static boolean topology() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_TOPOLOGY;
        return useDefault(mapping) ? Screen.hasControlDown() : held(mapping);
    }

    public static Component detailsKey() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_DETAILS;
        return useDefault(mapping) ? Component.translatable("key.keyboard.left.shift") : mapping.getTranslatedKeyMessage();
    }

    public static Component topologyKey() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_TOPOLOGY;
        String name = Minecraft.ON_OSX ? "key.keyboard.left.win" : "key.keyboard.left.control";
        return useDefault(mapping) ? Component.translatable(name) : mapping.getTranslatedKeyMessage();
    }

    static Component detailsCap() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_DETAILS;
        return useDefault(mapping) ? UiShortcutKeycaps.key(GLFW.GLFW_KEY_LEFT_SHIFT) : UiShortcutKeycaps.binding(mapping);
    }

    static Component topologyCap() {
        var mapping = ShanhaiKeyMappings.SERIES_TOOLTIP_TOPOLOGY;
        return useDefault(mapping) ? UiShortcutKeycaps.key(Minecraft.ON_OSX ? GLFW.GLFW_KEY_LEFT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL)
                : UiShortcutKeycaps.binding(mapping);
    }

    static boolean detailsBound() { return bound(ShanhaiKeyMappings.SERIES_TOOLTIP_DETAILS); }

    static boolean topologyBound() { return bound(ShanhaiKeyMappings.SERIES_TOOLTIP_TOPOLOGY); }

    private static boolean bound(KeyMapping mapping) { return mapping == null || !mapping.isUnbound(); }

    private static boolean useDefault(KeyMapping mapping) { return mapping == null || mapping.isDefault(); }

    private static boolean held(KeyMapping mapping) {
        if (mapping.isUnbound()) return false;
        var key = mapping.getKey();
        if (!mapping.isActiveAndMatches(key)) return false;
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) return InputConstants.isKeyDown(window, key.getValue());
        return key.getType() == InputConstants.Type.MOUSE && GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
    }
}
