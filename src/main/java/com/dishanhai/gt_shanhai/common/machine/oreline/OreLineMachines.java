package com.dishanhai.gt_shanhai.common.machine.oreline;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.OverclockingLogic;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.gtlcore.gtlcore.common.data.GTLRecipeTypes;

public final class OreLineMachines {
    private OreLineMachines() {}

    public static void register() {
        register("gantry_fragment_collector", GTLRecipeTypes.FRAGMENT_WORLD_COLLECTION,
                "block/multiblock/large_miner", 4, true);
        register("compact_ore_processor", GTLRecipeTypes.INTEGRATED_ORE_PROCESSOR,
                "block/machines/ore_washer", 16, false);
        UvOreLineMachine.register("prism_fragment_collector", GTLRecipeTypes.FRAGMENT_WORLD_COLLECTION,
                "block/multiblock/large_miner", UvOreProfile.PRISM);
        UvOreLineMachine.register("cascade_ore_processor", GTLRecipeTypes.INTEGRATED_ORE_PROCESSOR,
                "block/machines/ore_washer", UvOreProfile.CASCADE);
    }

    private static void register(String id, GTRecipeType recipes, String overlay, int parallel, boolean fluidOutput) {
        String key = "gt_shanhai.machine." + id;
        GTDishanhaiRegistration.REGISTRATE
                .multiblock(id, WorkableElectricMultiblockMachine::new)
                .rotationState(RotationState.NON_Y_AXIS)
                .recipeType(recipes)
                .recipeModifiers(true, parallelLimit(parallel), (machine, recipe, params, result) ->
                        RecipeHelper.applyOverclock(OverclockingLogic.NON_PERFECT_OVERCLOCK,
                                recipe, voltage(machine), params, result))
                .appearanceBlock(GTBlocks.CASING_STAINLESS_CLEAN)
                .pattern(definition -> OreLineStructure.create(id, definition, fluidOutput))
                .workableCasingRenderer(new ResourceLocation("gtceu", "block/casings/solid/machine_casing_clean_stainless_steel"),
                        new ResourceLocation("gtceu", overlay))
                .tooltips(Component.translatable(key + ".process"),
                        Component.translatable(key + ".routing"),
                        Component.translatable("gt_shanhai.machine.ore_line.limits", parallel, GTValues.V[GTValues.HV]),
                        Component.translatable("gt_shanhai.machine.ore_line.ports"))
                .register();
    }

    private static long voltage(MetaMachine machine) {
        var electric = (WorkableElectricMultiblockMachine) machine;
        return Math.min(GTValues.V[GTValues.HV], Math.min(electric.getMaxVoltage(), electric.getOverclockVoltage()));
    }

    static int affordableParallel(long eut, long voltage, int limit) {
        if (eut <= 0 || voltage < eut) return 0;
        return (int) Math.min(limit, voltage / eut);
    }

    private static RecipeModifier parallelLimit(int limit) {
        return (machine, recipe, params, result) -> {
            int count = affordableParallel(RecipeHelper.getInputEUt(recipe), voltage(machine), limit);
            if (count == 0) return null;
            // GTL checks available inputs and output space before the standard overclock step.
            var batch = ParallelLogic.applyParallel(machine, recipe, count, false);
            return batch.getSecond() > 0 ? batch.getFirst() : null;
        };
    }
}
