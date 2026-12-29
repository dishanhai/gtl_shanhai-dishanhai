package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import com.dishanhai.gt_shanhai.common.machine.part.RecipeTypePatternBufferPartMachine;
import com.gregtechceu.gtceu.utils.TaskHandler;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;

/**
 * 星律样板总成的父类私有方法桥接。
 * 所有行为入口必须先限定为 RecipeTypePatternBufferPartMachine，不能改变同父类的超级样板总成。
 *
 * <p>priority 必须高于 gtladditions MEPatternBufferPartMachineMixin(默认1000)：其对 getRealPattern
 * 是 @Overwrite，山海的 RETURN 注入必须在其之后应用，否则会随旧方法体一起被丢弃而静默失效。
 */
@Mixin(value = MEPatternBufferPartMachine.class, priority = 1500, remap = false)
public abstract class SuperPatternAutoMatchMixin {

    @Inject(method = "onLoad", at = @At("TAIL"), remap = false)
    private void gtShanhai$refreshLoadedPatternCache(CallbackInfo ci) {
        MEPatternBufferPartMachine self = (MEPatternBufferPartMachine) (Object) this;
        if (!(self instanceof RecipeTypePatternBufferPartMachine stellar)) return;
        if (!(self.getLevel() instanceof ServerLevel serverLevel)) return;

        // TickTask 的数值是入队时间，两个 tell 可能在同一 tick、扩展槽恢复前执行。
        Runnable refresh = () -> DShanhaiRecipeModifierAPI.restoreLoadedPatternControllers(stellar);
        TaskHandler.enqueueServerTask(serverLevel, refresh, 1);
        TaskHandler.enqueueServerTask(serverLevel, refresh, 20);
    }

    @Inject(method = "getRealPattern", at = @At("RETURN"), cancellable = true, remap = false)
    private void gtShanhai$rewriteStellarPatternMultiplier(int slot, ItemStack stack,
            CallbackInfoReturnable<IPatternDetails> cir) {
        MEPatternBufferPartMachine self = (MEPatternBufferPartMachine) (Object) this;
        if (!(self instanceof RecipeTypePatternBufferPartMachine stellar)) return;
        cir.setReturnValue(stellar.gtShanhai$applyOutputMultiplier(cir.getReturnValue(), stack));
    }

}
