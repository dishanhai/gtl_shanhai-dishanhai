package com.dishanhai.gt_shanhai.client.gui.primordial;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiLayeredMotion;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class PrimordialTooltip {
    private static ResourceLocation shown;
    private static long lastFrame, began;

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

    @SubscribeEvent
    public static void append(ItemTooltipEvent event) {
        var role = itemRole(ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem()));
        if (role == null) return;
        event.getToolTip().add(PrimordialIdentity.text("associated_part").withStyle(ChatFormatting.GOLD));
        event.getToolTip().add(role.copy().withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void color(RenderTooltipEvent.Color event) {
        var id = ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem());
        boolean terminal = OmegaFrame.owns(Minecraft.getInstance().screen);
        if (!terminal && !PrimordialIdentity.ENGINE.equals(id) && itemRole(id) == null) return;
        long now = ShBetterUiApi.motion().nowMs();
        if (!java.util.Objects.equals(id, shown) || now - lastFrame > 200) {
            shown = id;
            began = now;
        }
        lastFrame = now;
        double reveal = UiPreferences.configured().reducedMotion() ? 1 : UiLayeredMotion.window((now - began) / 195.0, 0, 1);
        int alpha = (int) (105 + 150 * reveal) << 24;
        event.setBackgroundStart(0xf5100e0c);
        event.setBackgroundEnd(0xf216171d);
        event.setBorderStart(alpha | PrimordialIdentity.GOLD);
        event.setBorderEnd(alpha | PrimordialIdentity.BLUE);
    }
}
