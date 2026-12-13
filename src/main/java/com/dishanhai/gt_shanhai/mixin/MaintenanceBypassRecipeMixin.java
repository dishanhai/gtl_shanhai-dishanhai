package com.dishanhai.gt_shanhai.mixin;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.dishanhai.gt_shanhai.common.util.HubMachineHelper;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;

import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 维护仓绕过：注入 RecipeLogic.setupRecipe（免EU/耗时）和 handleTickRecipe（免CWU匹配+消费）。
 * 注意：不使用 @Shadow 访问 GTRecipe 字段（可能有 final 泛型字段 Shadow 绑定问题），
 * 而是通过方法参数 recipe 直接访问其 public 字段。
 */
// priority 必须高于 gtlcore RecipeLogicMixin(默认 1000)：其对 setupRecipe / handleSearchingRecipes /
// checkMatchedRecipeAvailable / findAndHandleRecipe 全部是 @Overwrite，同优先级时应用顺序不定——
// 山海先应用则注入落在 GTCEu 原方法体上、随后被整体替换掉，表现为「枢纽插上去完全不生效」且无任何日志。
// 显式 1500 保证落在改写后的方法体上。与 NativeVirtualFindHandleRecipeMixin 保持一致。
@Mixin(value = RecipeLogic.class, priority = 1500, remap = false)
public class MaintenanceBypassRecipeMixin {

    @Shadow
    @Final
    public com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine machine;

    // ========== 关于「匹配前清除 EU」：绝不能在 checkMatchedRecipeAvailable 的 HEAD 做 ==========
    //
    // 这里曾有一个 gtShanhai$stripEUBeforeMatch，注入 checkMatchedRecipeAvailable 的 @At("HEAD")
    // 并直接 recipe.inputs.remove(EURecipeCapability.CAP)。那是错的，会永久污染全局配方注册表：
    //
    //   gtlcore RecipeLogicMixin#checkMatchedRecipeAvailable(GTRecipe match) {
    //       GTRecipe modified = this.machine.fullModifyRecipe(match.copy(), ...);   // copy 在方法体内
    //   }
    //
    // copy() 发生在方法体内，@At("HEAD") 跑在它之前，拿到的 match 就是 RecipeIterator 从查找树里
    // 直接吐出来的注册表实例（gtlcore$searchRecipe 与 RecipeIterator#next 全程无 copy）。
    // 于是机器每搜索一轮，所有候选配方的 EU/算力需求就被永久删掉一批，波及全服所有同类机器与 JEI，
    // 只有 /reload 或重启才能恢复。
    //
    // 正确做法已经存在：VoltageBypassMixin 注入 WorkableMultiblockMachine#doModifyRecipe 的 HEAD，
    // 对 fullModifyRecipe 传进去的**副本**做完全相同的三行剥除。而 checkMatchedRecipeAvailable 的
    // HEAD 与 fullModifyRecipe 之间没有任何其它语句，两处时机对结果等价——所以这里不需要任何注入。

    // ========== setupRecipe：免去 EU 消耗和应用可调耗时倍率 ==========

    @Inject(method = "setupRecipe", at = @At("HEAD"))
    private void gtShanhai$bypassRecipe(GTRecipe recipe, CallbackInfo ci) {
        if (!DShanhaiConfig.COMMON.maintenanceHatchEnabled.get()) return;

        try {
            if (!(((IMachineFeature) machine).self() instanceof IMultiController controller)) return;
            var hatch = HubMachineHelper.findHub(controller);
            if (hatch == null) return;

            float multiplier = hatch.getDurationMultiplier();
            double totalMul = HubMachineHelper.outputMultiplier(hatch, HubMachineHelper.outputThreads(controller, hatch));
            // beforeWorking can refuse setup even though a custom builder already paid for this batch.
            boolean scale = (multiplier != 1.0f || totalMul > 1.0)
                    && NativeRecipeThreadRuntime.claimPaidHubScaling(machine, recipe);
            if (scale && multiplier != 1.0f) recipe.duration = Math.max(1, (int) (recipe.duration * multiplier));
            if (hatch.isVoltageBypassEnabled()) HubMachineHelper.stripConsumerCosts(recipe);

            if (scale && totalMul > 1.0) {
                var modifier = ContentModifier.multiplier(totalMul);
                GTRecipe multiplied = recipe.copy(modifier, false);
                if (!multiplied.outputs.isEmpty()) recipe.outputs.putAll(multiplied.outputs);
                if (!multiplied.tickOutputs.isEmpty()) recipe.tickOutputs.putAll(multiplied.tickOutputs);
                gtShanhai$multiplyGeneratedEU(recipe, modifier);
            }
        } catch (Exception ignored) {}
    }

    // 这里曾有一个 gtShanhai$forceHubDuration，注入 setupRecipe 的 @At(value="RETURN", ordinal=0)，
    // 试图在 gtlcore 改完 duration 后再覆写回枢纽的目标值。三个问题，已整体移除：
    //   1. gtlcore 覆写后的 setupRecipe 有两个 RETURN，ordinal=0 指的是字节码顺序第一个——
    //      即 beforeWorking() 失败的提早返回分支，正常成功路径永远不会执行到这个 handler。
    //   2. 因此 HUB_TARGET_DURATION.remove() 在成功路径上从不调用，ThreadLocal 常驻主线程；
    //      等到某台机器 beforeWorking 失败触发本 handler 时，读到的是另一台无关机器的残留值。
    //   3. 即便改成 ordinal=1，gtlcore 的 this.duration = recipe.duration 也已在 if 块内赋值完毕，
    //      事后再改 recipe.duration 影响不到 this.duration。
    // 倍率已在上面 HEAD 注入里写进 recipe.duration，gtlcore 的 this.duration = recipe.duration
    // 自然会读到，无需事后覆写。

    private static void gtShanhai$multiplyGeneratedEU(GTRecipe recipe, ContentModifier modifier) {
        var tickEU = recipe.tickInputs.get(EURecipeCapability.CAP);
        if (tickEU != null) {
            recipe.tickInputs.put(EURecipeCapability.CAP, tickEU.stream()
                    .map(content -> content.getContent() instanceof Long eu && eu < 0
                            ? content.copy(EURecipeCapability.CAP, modifier) : content).toList());
        }
    }

    // ========== handleTickRecipe：清除 CWU/EU，让后续 matchTickRecipe + handleTickRecipeIO 正常走完 ==========
    // 不能 cancellable 返回 SUCCESS，那样会跳过 handleTickRecipeIO 导致无产出，配方卡 100%。

    @Inject(method = "handleTickRecipe", at = @At("HEAD"))
    private void gtShanhai$stripCWUFromTick(GTRecipe recipe, CallbackInfoReturnable<GTRecipe.ActionResult> cir) {
        if (!DShanhaiConfig.COMMON.maintenanceHatchEnabled.get()
                || !recipe.tickInputs.containsKey(EURecipeCapability.CAP)
                    && !recipe.tickInputs.containsKey(com.gregtechceu.gtceu.api.capability.recipe.CWURecipeCapability.CAP)) return;

        try {
            if (!(((IMachineFeature) machine).self() instanceof IMultiController controller)) return;
            var hatch = HubMachineHelper.findHub(controller);
            if (hatch != null && hatch.isVoltageBypassEnabled()) HubMachineHelper.stripConsumerCosts(recipe);
        } catch (Exception ignored) {}
    }

}
