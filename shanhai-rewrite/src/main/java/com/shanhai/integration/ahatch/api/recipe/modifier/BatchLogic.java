// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.recipe.modifier;

import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.function.Predicate;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.MethodsReturnNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BatchLogic {
   public static Pair<GTRecipe, Integer> applyBatch(MetaMachine machine, GTRecipe recipe, int batchLimit) {
      return machine instanceof IRecipeLogicMachine rlm ? doBatchRecipes(recipe, rlm, batchLimit) : Pair.of(recipe, 1);
   }

   public static int getMaxRecipeMultiplier(GTRecipe recipe, IRecipeCapabilityHolder holder, int batchAmount) {
      IntSet multipliers = new IntOpenHashSet();

      for (RecipeCapability<?> cap : recipe.inputs.keySet()) {
         if (cap.doMatchInRecipe()) {
            multipliers.add(cap.getMaxParallelRatio(holder, recipe, batchAmount));
         }
      }

      return multipliers.intStream().allMatch(value -> value == Integer.MAX_VALUE) ? 0 : multipliers.intStream().min().orElse(0);
   }

   public static int limitByOutputMerging(GTRecipe recipe, IRecipeCapabilityHolder holder, int batchAmount, Predicate<RecipeCapability<?>> canVoid) {
      Object2IntMap<RecipeCapability<?>> modifiedBatchAmounts = new Object2IntOpenHashMap();
      boolean canVoidAll = true;

      for (RecipeCapability<?> cap : recipe.outputs.keySet()) {
         modifiedBatchAmounts.put(cap, Integer.MAX_VALUE);
         if (!canVoid.test(cap)) {
            canVoidAll = false;
         }
      }

      if (canVoidAll) {
         return batchAmount;
      } else {
         for (RecipeCapability<?> capx : recipe.outputs.keySet()) {
            if (capx.doMatchInRecipe() && !recipe.getOutputContents(capx).isEmpty()) {
               boolean voiding = canVoid.test(capx);
               if (voiding) {
                  modifiedBatchAmounts.put(capx, batchAmount);
               } else {
                  modifiedBatchAmounts.put(capx, capx.limitParallel(recipe, holder, batchAmount));
               }

               if (modifiedBatchAmounts.getInt(capx) == 0 && !voiding) {
                  return 0;
               }
            }
         }

         return modifiedBatchAmounts.values().intStream().min().orElse(0);
      }
   }

   public static Pair<GTRecipe, Integer> doBatchRecipes(GTRecipe currentRecipe, IRecipeLogicMachine machine, int batchAmount) {
      int multiplierByInputs = getMaxRecipeMultiplier(currentRecipe, machine, batchAmount);
      if (multiplierByInputs == 0) {
         return Pair.of(currentRecipe, 1);
      } else {
         int limitByOutput = limitByOutputMerging(currentRecipe, machine, multiplierByInputs, machine::canVoidRecipeOutputs);
         if (limitByOutput > 0) {
            GTRecipe multiRecipe = currentRecipe.copy(ContentModifier.multiplier(limitByOutput), true);
            multiRecipe.parallels = limitByOutput;
            RecipeHelper.setOutputEUt(multiRecipe, RecipeHelper.getOutputEUt(currentRecipe));
            RecipeHelper.setInputEUt(multiRecipe, RecipeHelper.getInputEUt(currentRecipe));
            return Pair.of(multiRecipe, limitByOutput);
         } else {
            return Pair.of(currentRecipe, limitByOutput);
         }
      }
   }
}
