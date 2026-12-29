package com.dishanhai.gt_shanhai.client.ftbq;

import com.dishanhai.gt_shanhai.client.loading.SponsorWallScreen;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.SimpleTextButton;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

/** Opens the existing public credits over the quest book, preserving its page and scroll position. */
public final class SponsorWallButton extends SimpleTextButton {
    public SponsorWallButton(Panel panel) {
        super(panel, Component.translatable("gt_shanhai.sponsor.wall").withStyle(ChatFormatting.GOLD)
                        .append(Component.literal("  [").append(Component.translatable("key.keyboard.enter"))
                                .append("]").withStyle(ChatFormatting.GRAY)),
                Icon.getIcon("gt_shanhai:textures/gui/ftbq/sponsor_star.png"));
        setHeight(17);
        setX(Math.max(0, (panel.width - width) / 2));
    }

    @Override
    public void onClicked(MouseButton button) {
        if (button.isLeft()) {
            playClickSound();
            SponsorWallScreen.open();
        }
    }

    @Override
    public boolean keyPressed(Key key) {
        if ((!key.enter() && !key.is(GLFW.GLFW_KEY_KP_ENTER)) || key.modifiers.control()
                || key.modifiers.alt() || key.modifiers.shift() || key.modifiers.start()) {
            return super.keyPressed(key);
        }
        onClicked(MouseButton.LEFT);
        return true;
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        list.add(Component.translatable("gt_shanhai.sponsor.public"));
        list.add(Component.translatable("gt_shanhai.sponsor.voluntary"));
    }
}
