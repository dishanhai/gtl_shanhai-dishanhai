package com.dishanhai.gt_shanhai.mixin;

// Author: dishanhai
import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gtladd.gtladditions.common.machine.multiblock.controller.ConversationMachine;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep ADD's native settlement, but never start a second job from a finishing lane. */
@Mixin(targets = "com.gtladd.gtladditions.common.machine.multiblock.controller.ConversationMachine$Companion$ConversationRecipeLogic", remap = false)
public abstract class RecipeThreadConversationLogicMixin {
    @WrapWithCondition(method = "onRecipeFinish", at = @At(value = "INVOKE",
            target = "Lcom/gtladd/gtladditions/common/machine/multiblock/controller/ConversationMachine;afterWorking()V"),
            require = 1, allow = 1)
    private boolean shanhai$finishConversionOnce(ConversationMachine machine) {
        return !NativeRecipeThreadRuntime.isCellDeliveryRetry(machine);
    }

    @Inject(method = "findAndHandleRecipe", at = @At("HEAD"), cancellable = true)
    private void shanhai$blockRenewal(CallbackInfo ci) {
        var runtime = NativeRecipeThreadRuntime.of((RecipeLogic) (Object) this);
        if (runtime != null && runtime.isFinishing()) ci.cancel();
    }
    @Inject(method = "setupRecipe", at = @At("HEAD"), cancellable = true)
    private void shanhai$blockRenewalSetup(GTRecipe recipe, CallbackInfo ci) {
        var runtime = NativeRecipeThreadRuntime.of((RecipeLogic) (Object) this);
        if (runtime != null && runtime.isFinishing()) ci.cancel();
    }
    @Redirect(method = "handleRecipeWorking", at = @At(value = "INVOKE",
            target = "Lcom/gtladd/gtladditions/common/machine/multiblock/controller/ConversationMachine;onWorking()Z"))
    private boolean shanhai$machineWorkingOnce(ConversationMachine machine) {
        var runtime = NativeRecipeThreadRuntime.of((RecipeLogic) (Object) this);
        return runtime == null ? machine.onWorking() : runtime.onWorking(machine);
    }
}
