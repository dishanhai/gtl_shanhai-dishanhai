package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesGridSource.SeriesSlot;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.gui.input.handlers.DeleteItemInputHandler;
import mezz.jei.gui.overlay.ingredients.IIngredientGrid;
import mezz.jei.gui.overlay.ingredients.IngredientGrid;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DeleteItemInputHandler.class, remap = false)
public abstract class JeiSeriesDeleteGuardMixin {
    @Shadow @Final private IIngredientGrid ingredientGrid;
    @Shadow @Final private IClientToggleState toggleState;

    @Inject(method = "shouldDeleteItemOnClick", at = @At("HEAD"), cancellable = true)
    private void gtShanhai$protectVirtualSlot(Minecraft client, double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (toggleState.isCheatItemsEnabled() && ingredientGrid instanceof IngredientGrid grid
                && grid.getSlots().anyMatch(slot -> slot.getElement() instanceof SeriesSlot && slot.getArea().contains(x, y))) {
            cir.setReturnValue(false);
        }
    }
}
