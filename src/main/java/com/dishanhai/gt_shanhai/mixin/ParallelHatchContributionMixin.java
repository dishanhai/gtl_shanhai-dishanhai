package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.api.machine.part.IMaintenanceBypassPart;
import com.dishanhai.gt_shanhai.common.machine.misc.ProxyExecutorMachine;
import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiDivergenceEngineMachine;
import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine;
import com.gregtechceu.gtceu.api.capability.IParallelHatch;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import org.gtlcore.gtlcore.api.machine.multiblock.IModularMachineModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 维护仓及并行部件对各设备已声明方法的覆写。 */
@Mixin(value = {
        org.gtlcore.gtlcore.common.machine.multiblock.electric.WorkableElectricMultipleRecipesMachine.class,
        org.gtlcore.gtlcore.common.machine.multiblock.electric.CoilWorkableElectricMultipleRecipesMultiblockMachine.class,
        com.gtladd.gtladditions.api.machine.multiblock.GTLAddCoilWorkableElectricMultipleRecipesMultiblockMachine.class,
        com.dishanhai.gt_shanhai.common.machine.spacetime.SpacetimeWaveMatrixMachine.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialBiologicalCore.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.furnace.PrimordialChaoticEphemeralDeconstructionCrystallizationFurnace.class,
        com.dishanhai.gt_shanhai.common.machine.stripping.WorldLineStrippingOscillationGenerator.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialMatterRecombinatorCore.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.matrix.PrimordialCausalWeavingMatrix.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialSingularityInversionCore.class,
        com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialOmegaVoidInductionArmature.class,
        com.dishanhai.gt_shanhai.common.machine.misc.ZeroPhotonCondenserMachine.class,
        com.dishanhai.gt_shanhai.common.machine.misc.ProxyExecutorMachine.class,
        // gtlcore molecular assembler (AE 合成并行)
        org.gtlcore.gtlcore.api.machine.multiblock.MolecularAssemblerMultiblockMachineBase.class,
        // gtladditions machines with getMaxParallel override
        com.gtladd.gtladditions.common.machine.multiblock.controller.AdvancedSpaceElevatorModuleMachine.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.ApocalypticTorsionQuantumMatrix.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.BiologicalSimulationLaboratory.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.DimensionFocusInfinityCraftingArray.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.HeartOfTheUniverse.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.MacroAtomicResonantFragmentStripper.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.SkeletonShiftRiftEngine.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.TaixuTurbidArray.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.CreateAggregation.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.DoorOfCreate.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.MutableFusionReactorMachine.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.MutablePCBFactoryMachine.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.MutableSuprachronalAssemblyLineMachine.class,
        com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.MutableTierCasingMachine.class,
}, remap = false)
public class ParallelHatchContributionMixin {

    private static final Logger LOG = LoggerFactory.getLogger("gt_shanhai:parallel");

    // ========== 并行覆写（RETURN 替换模式） ==========

    /**
     * 在 {@code getMaxParallel()} 的 RETURN 处：
     * 如果并行仓的值 > 机器原生值，用并行仓值替换。
     * 精准覆写模式——只作用于 @Mixin 列表中的已知类。
     * 全面覆写由 AccurateParallelOverrideMixin + forceMode=true 处理。
     */
    @Inject(method = "getMaxParallel", at = @At("RETURN"), cancellable = true)
    private void gtShanhai$boostMaxParallel(CallbackInfoReturnable<Integer> cir) {
        try {
            if (!((Object) this instanceof IMultiController controller)) return;
            if (!controller.isFormed()) return;

            // ADD 多配方机器会把 getMaxParallel() 作为 ContentModifier.multiplier(parallel)
            // 构造并行配方。对这些机器注入外部并行仓会变成直接输出倍率，跳过该覆写。
            if (gtShanhai$isGTLAddExternalMachine(controller)) return;

            int original = cir.getReturnValue();
            long hatchParallel = 0;
            for (IMultiPart part : controller.getParts()) {
                if (controller instanceof ProxyExecutorMachine && !gtShanhai$isProxyParallelOverridePart(part)) {
                    continue;
                }
                if (part instanceof DShanhaiMaintenanceHatchMachine
                        && !com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.hubOutputMultiplier.get()) {
                    continue;
                }
                if (part instanceof IParallelHatch hatch) {
                    int p = hatch.getCurrentParallel();
                    if (p > 0) hatchParallel += p;
                }
            }

            // 只有并行仓值大于原生值时才替换（原生值已包括机器自身并行）
            if (hatchParallel > original) {
                int result = hatchParallel > (long) Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) hatchParallel;
                cir.setReturnValue(result);
                if (LOG.isDebugEnabled()) {
                    LOG.debug("[boostMaxParallel] {} original={} hatch={} → {}", getClass().getSimpleName(), original, hatchParallel, result);
                }
                return;
            }

            // 分子操纵者：检测到 SUPER_PARALLEL_CORE 部件时直接设 MAX_VALUE
            if (controller.getClass().getName().contains("MolecularAssembler")) {
                for (IMultiPart part : controller.getParts()) {
                    if (part instanceof com.dishanhai.gt_shanhai.common.machine.part.DShanhaiSuperParallelCoreMachine) {
                        cir.setReturnValue(Integer.MAX_VALUE);
                        return;
                    }
                }
            }
        } catch (Exception e) {
            LOG.error("[boostMaxParallel] 异常", e);
        }
    }

    private static boolean gtShanhai$isProxyParallelOverridePart(IMultiPart part) {
        return part instanceof DShanhaiMaintenanceHatchMachine
                || part instanceof DShanhaiDivergenceEngineMachine;
    }

    private static boolean gtShanhai$isGTLAddExternalMachine(IMultiController controller) {
        // ...controller.mutable. 本身就以 ...controller. 开头，无需单独再判一次
        return controller.getClass().getName()
                .startsWith("com.gtladd.gtladditions.common.machine.multiblock.controller.");
    }

    @Mixin(value = {
            com.dishanhai.gt_shanhai.common.machine.spacetime.SpacetimeWaveMatrixMachine.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine.class,
            com.dishanhai.gt_shanhai.common.machine.misc.ProxyExecutorMachine.class,
    }, remap = false)
    public static class Threads {
        @Inject(method = "getAdditionalThread", at = @At("RETURN"), cancellable = true, require = 1)
        private void gtShanhai$addHatchThreads(CallbackInfoReturnable<Integer> cir) {
            try {
                if (!((Object) this instanceof IMultiController controller)) return;
                if (controller instanceof IModularMachineModule<?, ?> module && module.getHost() != null) return;
                if (!controller.isFormed()) return;

                long extra = 0;
                for (IMultiPart part : controller.getParts()) {
                    if (part instanceof com.gtladd.gtladditions.api.machine.feature.IThreadModifierPart tp) {
                        int t = tp.getThreadCount();
                        if (t > 0) extra += t;
                    }
                }

                if (extra > 0) {
                    int original = cir.getReturnValue();
                    long total = (long) original + extra;
                    int result = total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
                    cir.setReturnValue(result);
                }
            } catch (Exception e) {
                LoggerFactory.getLogger("gt_shanhai:parallel").error("[getAdditionalThread] 异常", e);
            }
        }
    }

    @Mixin(value = {
            com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialBiologicalCore.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.furnace.PrimordialChaoticEphemeralDeconstructionCrystallizationFurnace.class,
            com.dishanhai.gt_shanhai.common.machine.stripping.WorldLineStrippingOscillationGenerator.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialMatterRecombinatorCore.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.matrix.PrimordialCausalWeavingMatrix.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialSingularityInversionCore.class,
            com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialOmegaVoidInductionArmature.class,
            com.dishanhai.gt_shanhai.common.machine.misc.ZeroPhotonCondenserMachine.class,
            com.gtladd.gtladditions.common.machine.multiblock.controller.mutable.MutableFusionReactorMachine.class,
    }, remap = false)
    public static class Voltage {
        @Inject(method = {"getMaxVoltage", "getOverclockVoltage"}, at = @At("RETURN"), cancellable = true, require = 1)
        private void gtShanhai$overrideMaintenanceVoltage(CallbackInfoReturnable<Long> cir) {
            try {
                if (!((Object) this instanceof IMultiController controller)) return;
                if (!controller.isFormed()) return;
                long maxVoltage = 0;
                for (IMultiPart part : controller.getParts()) {
                    if (part instanceof IMaintenanceBypassPart bp && bp.isVoltageBypassEnabled()) {
                        long v = bp.getBypassVoltage();
                        if (v > maxVoltage) maxVoltage = v;
                    }
                }
                if (maxVoltage > 0) {
                    cir.setReturnValue(maxVoltage);
                }
            } catch (Exception ignored) {}
        }
    }
}
