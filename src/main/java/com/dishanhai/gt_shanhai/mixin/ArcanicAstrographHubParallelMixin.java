package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.util.HubMachineHelper;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gtladd.gtladditions.common.machine.multiblock.controller.ArcanicAstrograph;
import org.gtlcore.gtlcore.api.recipe.IParallelLogic;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 只提高宇宙模拟的并行候选。配方复制、输入输出校验和启动扣费仍由原机执行一次。 */
@Mixin(targets = "com.gtladd.gtladditions.common.machine.multiblock.controller.ArcanicAstrograph$Companion$ArcanicAstrographRecipeLogic", remap = false)
public class ArcanicAstrographHubParallelMixin {

    @Redirect(method = "findCosmosSimulationRecipe", require = 1, allow = 1,
            at = @At(value = "INVOKE", target = "Lorg/gtlcore/gtlcore/api/recipe/IParallelLogic;getParallel(Lcom/gregtechceu/gtceu/api/capability/recipe/IRecipeCapabilityHolder;Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;J)J"))
    private long gtShanhai$applyHubParallel(IRecipeCapabilityHolder holder, GTRecipe recipe, long maxParallel) {
        if (holder instanceof ArcanicAstrograph machine) {
            var hub = HubMachineHelper.findHub(machine);
            if (hub != null) {
                // 与主机 getParallelAmount 一致：浑天仪未就绪时保留原有 int 上限。
                long hatchParallel = machine.readyArmillary() == null ? hub.getCurrentParallel() : hub.getRawParallel();
                if (hatchParallel > maxParallel) {
                    long applied = IParallelLogic.getParallel(holder, recipe, hatchParallel);
                    if (applied >= maxParallel) return gtShanhai$boundVoidedOutputs(machine, recipe, applied);
                }
            }
        }
        return IParallelLogic.getParallel(holder, recipe, maxParallel);
    }

    // GTLCore 跳过可销毁产物的容量检查；即使销毁，配方复制时的数量也必须能用 long 表示。
    private static long gtShanhai$boundVoidedOutputs(ArcanicAstrograph machine, GTRecipe recipe, long parallel) {
        for (var entry : recipe.outputs.entrySet()) {
            if (!machine.canVoidRecipeOutputs(entry.getKey())) continue;
            for (var content : entry.getValue()) {
                Object value = content.getContent();
                long amount = value instanceof LongIngredient large ? large.getActualAmount()
                        : value instanceof SizedIngredient sized ? sized.getAmount()
                        : value instanceof FluidIngredient fluid ? fluid.getAmount() : 1;
                if (amount > 1) parallel = Math.min(parallel, Long.MAX_VALUE / amount);
            }
        }
        return parallel;
    }
}
