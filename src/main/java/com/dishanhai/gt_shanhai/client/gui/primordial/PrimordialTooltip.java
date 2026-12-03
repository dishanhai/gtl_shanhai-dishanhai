package com.dishanhai.gt_shanhai.client.gui.primordial;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class PrimordialTooltip {
    private PrimordialTooltip() {}

    public static Component role(ResourceLocation id) {
        var key = PrimordialIdentity.roleKey(id);
        return key == null || !I18n.exists(key) ? null : Component.translatable(key);
    }

    private static Component itemRole(ResourceLocation id) {
        if (id == null) return null;
        var part = role(id);
        if (part != null) return part;
        int level = PrimordialOmegaEngineModuleBase.getModuleLevelById(id.toString());
        if (level > 0) return PrimordialIdentity.text("matter_grade", level);
        long boost = PrimordialOmegaEngineModuleBase.getThreadBoostValue(id.toString());
        return boost > 0 ? PrimordialIdentity.text("thread_grade", boost == Long.MAX_VALUE ? "∞" : boost) : null;
    }

    public static boolean hasAugmentation(ResourceLocation id) {
        return PrimordialIdentity.ENGINE.equals(id) || itemRole(id) != null;
    }

    @SubscribeEvent
    public static void append(ItemTooltipEvent event) {
        var id = ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem());
        if (PrimordialIdentity.ENGINE.equals(id)) {
            var tips = event.getToolTip();
            boolean spec = Screen.hasShiftDown(), structure = Screen.hasControlDown(), lore = Screen.hasAltDown();
            tips.add(PrimordialIdentity.affiliation());
            if (spec) {
                tips.add(Component.empty());
                tips.add(PrimordialIdentity.text("theoretical").withStyle(ChatFormatting.WHITE));
                tips.add(PrimordialIdentity.text("engineering").withStyle(ChatFormatting.GRAY));
            }
            if (structure) {
                tips.add(Component.empty());
                tips.add(PrimordialIdentity.text("craft_set").withStyle(ChatFormatting.WHITE));
                tips.add(PrimordialIdentity.text("tooltip.structure").withStyle(ChatFormatting.GRAY));
            }
            if (lore) {
                tips.add(Component.empty());
                tips.add(PrimordialIdentity.text("lore.1").withStyle(ChatFormatting.GRAY));
                tips.add(PrimordialIdentity.text("lore.2").withStyle(ChatFormatting.GRAY));
                tips.add(PrimordialIdentity.text("lore.3").append(PrimordialIdentity.text("lore.4")).withStyle(ChatFormatting.GRAY));
            }
            if (!spec && !structure && !lore) tips.add(PrimordialIdentity.text("tooltip.keys").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        var role = itemRole(id);
        if (role == null) return;
        event.getToolTip().add(PrimordialIdentity.text("associated_part").withStyle(ChatFormatting.GOLD));
        event.getToolTip().add(role.copy().withStyle(ChatFormatting.GRAY));
    }

}
