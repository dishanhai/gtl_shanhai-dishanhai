package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesGridSource.SeriesSlot;
import mezz.jei.gui.overlay.elements.IElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "mezz.jei.gui.overlay.ingredients.IngredientGridPageState", remap = false)
public abstract class JeiSeriesPageAnchorMixin {
    @Inject(method = "isSameIngredientElement", at = @At("HEAD"), cancellable = true)
    private static void gtShanhai$compareDisplayAnchors(IElement<?> first, IElement<?> second,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (first instanceof SeriesSlot || second instanceof SeriesSlot) cir.setReturnValue(first == second);
    }
}
