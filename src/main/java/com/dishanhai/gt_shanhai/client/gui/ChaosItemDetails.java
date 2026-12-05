// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipInput;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class ChaosItemDetails {
    private static final String TEXT = ChaosDeviceBlock.TEXT;

    private ChaosItemDetails() {}

    @SubscribeEvent
    public static void append(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof BlockItem item)) return;
        var device = ChaosDeviceBlock.deviceOf(item.getBlock());
        if (device == null) return;
        var tooltip = event.getToolTip();
        if (device == ChaosDeviceBlock.Device.CONTROLLER) {
            String key = "gt_shanhai.tooltip.series.chaos.";
            tooltip.add(Component.translatable(key + "purpose"));
            tooltip.add(Component.translatable(key + "inscription").withStyle(style -> style.withItalic(true).withColor(0xd8bd89)));
            if (SeriesTooltipInput.details()) tooltip.add(Component.translatable(key + "specification"));
            if (SeriesTooltipInput.topology()) tooltip.add(Component.translatable(key + "structure"));
        }
        boolean details = SeriesTooltipInput.details();
        if (details || SeriesTooltipCatalog.chaosLevel(device) == SeriesTooltipCatalog.Level.T2) {
            tooltip.add(Component.translatable(TEXT + "detail.module",
                    Component.translatable(TEXT + "family." + device.family.id())).withStyle(ChatFormatting.AQUA));
        }
        if (details) {
            if (device == ChaosDeviceBlock.Device.CONTROLLER || device == ChaosDeviceBlock.Device.CAPTURE) {
                tooltip.add(Component.translatable(TEXT + "detail." + device.id()).withStyle(ChatFormatting.GRAY));
            }
        }
        tooltip.add(Component.translatable(TEXT + "manufacturer").withStyle(ChatFormatting.GRAY));
    }
}
