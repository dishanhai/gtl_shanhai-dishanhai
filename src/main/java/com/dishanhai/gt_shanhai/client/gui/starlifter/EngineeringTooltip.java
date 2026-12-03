package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Product;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.TEXT;

/** Shared native lines for equipment without a dossier and for compact/third-party tooltip surfaces. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class EngineeringTooltip {
    private EngineeringTooltip() {}

    public static Component plate(Product product) {
        return Component.translatable(TEXT + "model", product.getModel(), product.getRevisionCode());
    }

    public static Component classification(Product product) {
        return Component.translatable(TEXT + "classification",
                Component.translatable(EngineeringCatalog.series(product.getSeries()).getTextKey()),
                Component.translatable(TEXT + "category." + product.getCategory()));
    }

    @SubscribeEvent
    public static void append(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var product = EngineeringCatalog.product(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        if (product == null) return;
        event.getToolTip().add(plate(product).copy().withStyle(ChatFormatting.AQUA));
        if (Screen.hasShiftDown()) {
            event.getToolTip().add(classification(product).copy().withStyle(ChatFormatting.GRAY));
            if (!(stack.getItem() instanceof BlockItem item && item.getBlock() instanceof StellarTierBlock)) {
                event.getToolTip().add(Component.translatable(TEXT + "device_grade", product.getTechnicalGrade())
                        .withStyle(ChatFormatting.GRAY));
            }
            event.getToolTip().add(Component.translatable(product.getTextKey()).withStyle(ChatFormatting.GRAY));
        }
        var brand = com.dishanhai.gt_shanhai.common.branding.BrandRegistry.forMachine(product.getItemKey());
        if (brand != null && !PrimordialIdentity.ENGINE.equals(product.getItemKey())) {
            event.getToolTip().add(brand.affiliation().copy().withStyle(ChatFormatting.GRAY));
        }
    }
}
