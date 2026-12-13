package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine;
import com.dishanhai.gt_shanhai.common.util.HubMachineHelper;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.logic.OCParams;
import com.gregtechceu.gtceu.api.recipe.logic.OCResult;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

/**
 * GTLCore 的 handleSpecialPart 遇到 IParallelHatch 会提前 return。
 * 终焉聚合枢纽同时实现并行、维护和数据访问接口，因此在工作机 upDate 完成后
 * 补回维护和数据字段。若原生并行仓也是枢纽，则使用同一个坐标选中的枢纽；
 * 独立并行仓保留 GTLCore 原本的选择。
 * 此修复最初用于奥术星图；接口冲突存在于所有工作机，故共享同一条补齐路径。
 */
@Mixin(value = WorkableMultiblockMachine.class, remap = false, priority = 1500)
public abstract class ArcanicAstrographMaintenanceCapabilityMixin {

    @Unique
    private static final Logger GT_SHANHAI$LOG =
            LoggerFactory.getLogger("gt_shanhai:hub_capabilities");

    @Inject(method = "upDate", at = @At("TAIL"), remap = false)
    private void gtShanhai$restoreAstrographHubCapabilities(CallbackInfo ci) {
        if (!DShanhaiConfig.COMMON.maintenanceHatchEnabled.get()) return;
        Object self = this;
        if (!(self instanceof IMultiController controller) || !controller.isFormed()) {
            return;
        }
        var hatch = HubMachineHelper.findHub(controller);
        if (hatch == null) return;
        boolean maintenance = gtShanhai$setField(self, "maintenanceMachine", hatch);
        boolean data = gtShanhai$setField(self, "dataAccessHatch", hatch);
        boolean parallelNormalized = self instanceof IRecipeCapabilityMachine capabilities
                && capabilities.getParallelHatch() instanceof DShanhaiMaintenanceHatchMachine nativeHub
                && nativeHub != hatch
                && gtShanhai$setField(self, "parallelHatch", hatch);
        GT_SHANHAI$LOG.debug("[hubCapabilities] hub=true maintenance={} data={} parallelNormalized={}",
                maintenance, data, parallelNormalized);
    }

    // Maintenance and data access dispatch the same method on a hub. Enforce research separately,
    // otherwise the maintenance call would also reject the recipe before a real data hatch can validate it.
    @Inject(method = "doModifyRecipe", at = @At("HEAD"), cancellable = true)
    private void gtShanhai$checkHubResearch(GTRecipe recipe, OCParams params, OCResult result,
                                          CallbackInfoReturnable<GTRecipe> cir) {
        if (!HubMachineHelper.requiresResearch(recipe)) return;
        Object self = this;
        if (!(self instanceof IMultiController controller)) return;
        var hub = HubMachineHelper.findMountedHub(controller);
        if (hub != null && !HubMachineHelper.permitsResearch(controller, hub, recipe)) cir.setReturnValue(null);
    }

    @Unique
    private static boolean gtShanhai$setField(Object target, String name, Object value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return true;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (ReflectiveOperationException | RuntimeException e) {
                GT_SHANHAI$LOG.warn("[hubCapabilities] failed to set {}", name, e);
                return false;
            }
        }
        GT_SHANHAI$LOG.warn("[hubCapabilities] field not found: {}", name);
        return false;
    }
}
