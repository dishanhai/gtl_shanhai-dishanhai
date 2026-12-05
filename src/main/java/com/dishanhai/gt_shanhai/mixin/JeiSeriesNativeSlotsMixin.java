package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesGridSource.SeriesSlot;
import mezz.jei.gui.overlay.elements.IElement;
import mezz.jei.gui.overlay.ingredients.IngredientListSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = IngredientListSlot.class, remap = false)
public abstract class JeiSeriesNativeSlotsMixin {
    @Shadow public abstract IElement<?> getElement();

    @Inject(method = {"getOptionalElement", "getClickableIngredient", "getDraggableIngredient"},
            at = @At("HEAD"), cancellable = true, require = 3)
    private void gtShanhai$exposeOnlyRealIngredients(CallbackInfoReturnable<Optional<?>> cir) {
        if (getElement() instanceof SeriesSlot) cir.setReturnValue(Optional.empty());
    }
}
