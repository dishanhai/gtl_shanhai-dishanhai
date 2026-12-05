package com.dishanhai.gt_shanhai.client;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StellarPatternBufferAdmissionTooltip {
    private static final String PREFIX = "tooltip.gt_shanhai.stellar_pattern_admission.";
    private static final Set<String> INCOMPATIBLE = Set.of(
            "block.gtceu.me_pattern_buffer",
            "block.gtceu.me_pattern_buffer_proxy",
            "block.gtceu.me_extend_pattern_buffer",
            "block.gtceu.me_final_pattern_buffer",
            "block.gtceu.me_mini_pattern_buffer",
            "block.gtceu.me_stocking_pattern_buffer",
            "block.gtceu.me_wildcard_pattern_buffer",
            "block.gtceu.me_recipe_pattern_buffer",
            "block.gtceu.me_stocking_wildcard_pattern_buffer",
            "block.gtladditions.me_super_pattern_buffer",
            "block.gtladditions.me_super_pattern_buffer_proxy",
            "block.gtl_enhancedcore.cloud_pattern_buffer");

    private StellarPatternBufferAdmissionTooltip() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        String key = event.getItemStack().getDescriptionId();
        if (INCOMPATIBLE.contains(key)) {
            event.getToolTip().add(Component.translatable(PREFIX + "blocked").withStyle(ChatFormatting.RED));
        } else if ("block.gt_shanhai.recipe_type_pattern_buffer".equals(key)
                || "block.gt_shanhai.recipe_type_pattern_buffer_proxy".equals(key)) {
            event.getToolTip().add(Component.translatable(PREFIX + "allowed").withStyle(ChatFormatting.GREEN));
        }
    }
}
