// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.buildinggadgets;

import com.direwolf20.buildinggadgets2.setup.Registration;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import java.util.function.Consumer;
import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public class BuildingGadgetRecipes {
   public static void initRecipes(Consumer<FinishedRecipe> provider) {
      VanillaRecipeHelper.addShapelessRecipe(
         provider,
         GTMAdvancedHatch.id("gadget_copy_paste_gt"),
         new ItemStack((ItemLike)BuildingGadgetRegistration.CopyPaste_Gadget_GT.get()),
         new Object[]{new ItemStack((ItemLike)Registration.CopyPaste_Gadget.get())}
      );
   }
}
