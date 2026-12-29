package com.dishanhai.gt_shanhai.client.gui.terminal;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.IconButton;
import appeng.menu.implementations.PatternAccessTermMenu;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.network.StellarCloudTerminalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

public final class PatternAccessCloudButton extends IconButton {
    public PatternAccessCloudButton(PatternAccessTermMenu menu) {
        super(button -> {
            var client = Minecraft.getInstance();
            var listener = client.getConnection();
            if (listener != null && client.player != null && client.player.containerMenu == menu) {
                StellarCloudTerminalNetwork.request(listener.getConnection(), menu.containerId);
            }
        });
        setMessage(Component.translatable("gt_shanhai.cloud.title"));
    }

    @Override
    protected Icon getIcon() {
        return Icon.TOOLBAR_BUTTON_BACKGROUND;
    }

    @Override
    protected Item getItemOverlay() {
        return DShanhaiMachines.CLOUD_PATTERN_LIBRARY.getBlock().asItem();
    }
}
