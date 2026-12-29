package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.item.PatternNotConsumableFilter;
import com.dishanhai.gt_shanhai.common.item.PatternRecipeExecutionGuard;
import com.dishanhai.gt_shanhai.common.item.VirtualPatternBufferMachineAccess;
import com.dishanhai.gt_shanhai.common.machine.part.StellarSuperPatternBufferPartMachine;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;

import java.util.List;

import org.gtlcore.gtlcore.api.capability.IMERecipeHandler;
import org.gtlcore.gtlcore.api.machine.trait.MEPatternRecipeHandlePart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MEPatternRecipeHandlePart.class, remap = false)
public abstract class MEPatternRecipeHandlePartVirtualProviderMixin {

    @Shadow
    public abstract IMERecipeHandler<?, ?>[] getMERecipeHandlers();

    @Inject(method = "handleRecipe", at = @At("RETURN"), remap = false)
    private void gtShanhai$stripVirtualTargetsAfterPatternRecipe(GTRecipe recipe,
            Reference2ObjectMap<RecipeCapability<?>, List<Object>> contents, boolean simulate, boolean setSlotCache,
            CallbackInfoReturnable<Integer> cir) {
        if (!simulate) gtShanhai$finishPatternPayment(recipe, cir.getReturnValueI());
    }

    // Core 1.2.3.4 的 InputMatch 通过 consumeSlot 实扣已选槽位，旧版只有 handleRecipe。
    @Inject(method = "consumeSlot", at = @At("RETURN"), require = 0, remap = false)
    private void gtShanhai$stripVirtualTargetsAfterSlotConsumption(GTRecipe recipe,
            Reference2ObjectMap<RecipeCapability<?>, List<Object>> contents, int slot,
            CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) gtShanhai$finishPatternPayment(recipe, slot);
    }

    @Unique
    private void gtShanhai$finishPatternPayment(GTRecipe recipe, int slot) {
        if (slot < 0 || PatternRecipeExecutionGuard.isAuxiliaryIORecipe(recipe)) return;
        VirtualPatternBufferMachineAccess access = gtShanhai$getPatternBufferAccess();
        if (access == null) return;

        // 催化剂保留谓词只在整笔扣料成功后读取配方，模拟或扣料中途抛错不会遗留上下文。
        PatternNotConsumableFilter.setActiveRecipe(recipe);
        try {
            access.gtShanhai$stripVirtualTargetsInSlot(slot);
        } finally {
            PatternNotConsumableFilter.clearActiveRecipe();
        }
    }

    @Unique
    private VirtualPatternBufferMachineAccess gtShanhai$getPatternBufferAccess() {
        // 物品与流体处理器共享同一个槽号，任一处理器都能定位宿主，只结算一次。
        for (var handler : getMERecipeHandlers()) {
            if (!(handler instanceof MachineTrait trait)) continue;
            Object machine = trait.getMachine();
            if (machine instanceof MEPatternBufferProxyAccessor proxy) machine = proxy.gtShanhai$getBoundBuffer();
            if (machine instanceof StellarSuperPatternBufferPartMachine
                    && machine instanceof VirtualPatternBufferMachineAccess access) {
                return access;
            }
        }
        return null;
    }
}
