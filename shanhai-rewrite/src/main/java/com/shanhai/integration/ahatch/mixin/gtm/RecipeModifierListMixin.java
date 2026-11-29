// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin.gtm;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.logic.OCParams;
import com.gregtechceu.gtceu.api.recipe.logic.OCResult;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifierList;
import com.shanhai.integration.ahatch.api.IBatchable;
import com.shanhai.integration.ahatch.api.recipe.modifier.BatchLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({RecipeModifierList.class})
public abstract class RecipeModifierListMixin {
   @Inject(
      remap = false,
      method = {"apply"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void applyMixin(MetaMachine machine, GTRecipe recipe, OCParams params, OCResult result, CallbackInfoReturnable<GTRecipe> cir) {
      GTRecipe gtRecipe = (GTRecipe)cir.getReturnValue();
      if (gtRecipe != null && gtRecipe.duration < 20 && machine instanceof MultiblockControllerMachine mmachine) {
         boolean hasNetHatch = false;

         for (IMultiPart part : mmachine.getParts()) {
            if (part instanceof IBatchable ibatchable && ibatchable.isBatchEnable()) {
               hasNetHatch = true;
               break;
            }
         }

         if (!hasNetHatch) {
            return;
         }

         cir.setReturnValue((GTRecipe)BatchLogic.applyBatch(machine, gtRecipe, (int)Math.ceil(20.0 / gtRecipe.duration)).getFirst());
      }
   }
}
