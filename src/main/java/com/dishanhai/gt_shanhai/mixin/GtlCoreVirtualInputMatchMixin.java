package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.part.StellarPatternParallelCapture;
import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Core 1.2.3.4: virtual storage bypasses the native input helper. Never touch the probe, or debit twice. */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.api.recipe.RecipeRunner$InputMatch", remap = false)
public abstract class GtlCoreVirtualInputMatchMixin {
    @Shadow @Final private IRecipeLogicMachine holder;

    @Inject(method = "consume", at = @At(value = "INVOKE",
            target = "Lorg/gtlcore/gtlcore/api/recipe/RecipeRunner$InputMatch;run(Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;Z)Z"),
            cancellable = true, require = 1)
    private void gtShanhai$guardVirtualPayment(GTRecipe recipe, CallbackInfoReturnable<Boolean> cir) {
        // The original has already rejected reused or mismatched inputs here.
        Boolean decision = NativeRecipeThreadRuntime.inputDecision(holder, recipe);
        if (decision != null) cir.setReturnValue(decision);
    }

    @ModifyExpressionValue(method = "consume", at = @At(value = "INVOKE",
            target = "Lorg/gtlcore/gtlcore/api/recipe/RecipeRunner$InputMatch;run(Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;Z)Z"),
            require = 1)
    private boolean gtShanhai$recordVirtualPayment(boolean success, GTRecipe recipe) {
        if (success) {
            NativeRecipeThreadRuntime.recordInput(holder, recipe);
            StellarPatternParallelCapture.inputHandled(holder, recipe);
        }
        return success;
    }
}
