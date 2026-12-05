package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform;
import com.dishanhai.gt_shanhai.client.shop.ShopJeiProductGridSource;
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = IngredientGridWithNavigation.class, remap = false, priority = 900)
public abstract class JeiShopProductGridSourceMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static IIngredientGridSource gtShanhai$projectIngredientList(IIngredientGridSource source) {
        if (!ShopJeiProductGridSource.isStandardJeiFilter(source)) return source;
        return SeriesJeiPlatform.project(source);
    }
}
