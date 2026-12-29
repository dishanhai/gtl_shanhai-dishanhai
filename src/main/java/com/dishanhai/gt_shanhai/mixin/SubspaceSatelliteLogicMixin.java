package com.dishanhai.gt_shanhai.mixin;

// Author: dishanhai
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gtladd.gtladditions.api.machine.logic.GTLAddMultipleRecipesLogic;
import com.gtladd.gtladditions.api.machine.multiblock.GTLAddWorkableElectricMultipleRecipesMachine;
import com.gtladd.gtladditions.common.data.ParallelData;
import org.gtlcore.gtlcore.api.machine.multiblock.IModularMachineModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** ADD 3.6.12 satellite factories MK I–IV. Earlier packs use a different station and logic. */
@Pseudo
@Mixin(targets = "com.gtladd.gtladditions.common.machine.multiblock.controller.module."
        + "SubspaceCorridorHubIndustrialArrayModuleBase$Companion$SubspaceCorridorHubIndustrialArrayModuleBaseLogic",
        remap = false)
public abstract class SubspaceSatelliteLogicMixin extends GTLAddMultipleRecipesLogic {
    protected SubspaceSatelliteLogicMixin(GTLAddWorkableElectricMultipleRecipesMachine machine) {
        super(machine);
    }

    @Unique
    private static boolean gtShanhai$independentSatellite(IRecipeLogicMachine machine) {
        return machine instanceof IModularMachineModule<?, ?> module && module.getHost() == null
                && DShanhaiConfig.COMMON.modulesWorkWithoutHost.get();
    }

    // ADD reads the stored predicate directly after checking IO, voltage and wireless power.
    @ModifyArg(method = "<init>", index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lcom/gtladd/gtladditions/api/machine/logic/GTLAddMultipleRecipesLogic;<init>("
                    + "Lcom/gtladd/gtladditions/api/machine/multiblock/GTLAddWorkableElectricMultipleRecipesMachine;"
                    + "Ljava/util/function/Predicate;)V"))
    private static Predicate<IRecipeLogicMachine> gtShanhai$satelliteGate(Predicate<IRecipeLogicMachine> original) {
        return machine -> original.test(machine) || gtShanhai$independentSatellite(machine);
    }

    // The satellite override dereferences its host. Use ADD's regular path without the host-only bonus.
    @Inject(method = "calculateParallels", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtShanhai$satelliteParallels(CallbackInfoReturnable<ParallelData> cir) {
        if (gtShanhai$independentSatellite(getMachine())) cir.setReturnValue(super.calculateParallels());
    }
}
