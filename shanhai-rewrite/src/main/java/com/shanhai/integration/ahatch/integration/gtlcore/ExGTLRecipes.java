// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtlcore;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import com.shanhai.integration.ahatch.common.data.AHMachines;
import com.shanhai.integration.ahatch.common.data.recipe.AHRecipes;
import java.util.function.Consumer;
import net.minecraft.data.recipes.FinishedRecipe;
import org.gtlcore.gtlcore.common.data.GTLMachines;

public class ExGTLRecipes {
   public static void initRecipes(Consumer<FinishedRecipe> provider) {
      boolean gtladd_is_on = LDLib.isModLoaded("gtladditions");

      for (int tier : AHMachines.NET_HIGH_TIERS) {
         // 2026-11-28：EV(4) 档的 262144A 无线激光仓在 gtlcore 里【本来就不存在】
         //   （gtlcore 调的是 gtmthings 的同一个 registerWirelessLaserHatch，实测 [4] 为 null、[5..14] 全有；
         //    用户在 JEI 里搜「256安」也确认没有 EV 那两台）⇒ 这一档整条跳过，不靠 try/catch 吞。
         if (GTLMachines.WIRELESS_ENERGY_INPUT_HATCH_262144A[tier] == null
               || GTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_262144A[tier] == null) {
            continue;
         }
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_262144a"), new Object[0])
            .outputItems(ExGTLMachines.NET_LASER_INPUT_HATCH_262144A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_INPUT_HATCH_262144A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_262144a"), new Object[0])
            .outputItems(ExGTLMachines.NET_LASER_OUTPUT_HATCH_262144A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_262144A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_1048576a"), new Object[0])
            .outputItems(ExGTLMachines.NET_LASER_INPUT_HATCH_1048576A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_INPUT_HATCH_1048576A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_1048576a"), new Object[0])
            .outputItems(ExGTLMachines.NET_LASER_OUTPUT_HATCH_1048576A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_1048576A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_4194304a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_4194304A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_INPUT_HATCH_4194304A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_4194304a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_4194304A[tier], 1)
            .inputItems(GTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_4194304A[tier], 4)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
      }

      for (int tier : ExGTLMachines.HIGHEST_TIERS) {
         if (gtladd_is_on) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_16777216a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_16777216A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_INPUT_HATCH_16777216A[tier - 1], 16)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_16777216a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_16777216A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_16777216A[tier - 1], 16)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_67108864a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_67108864A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_INPUT_HATCH_67108864A[tier - 1], 16)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_67108864a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_67108864A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_67108863A[tier - 1], 16)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_16777216a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_16777216A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_INPUT_HATCH_16777216A[tier], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_16777216a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_16777216A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_16777216A[tier], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_67108864a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_67108864A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_INPUT_HATCH_67108864A[tier], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_67108864a"), new Object[0])
               .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_67108864A[tier], 1)
               .inputItems(ExGTLMachines.WIRELESS_ENERGY_OUTPUT_HATCH_67108863A[tier], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(1600)
               .EUt(GTValues.VA[tier])
               .save(provider);
         }

         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_2147483647a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_2147483647A[tier], 1)
            .inputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_67108864A[tier], 16)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_2147483647a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_2147483647A[tier], 1)
            .inputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_67108864A[tier], 16)
            .inputItems(GTMachines.WORLD_ACCELERATOR[AHRecipes.getTierWorldAccelerator(tier)], 1)
            .inputItems(GTMachines.POWER_TRANSFORMER[AHRecipes.getTierTransformer(tier)], 1)
            .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
            .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
            .duration(1600)
            .EUt(GTValues.VA[tier])
            .save(provider);
      }

      for (int tier : AHMachines.NET_HIGH_TIERS2) {
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_262144a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_262144A[tier], 1)
            .inputItems(ExGTLMachines.NET_LASER_INPUT_HATCH_262144A[tier], 1)
            .duration(400)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tier].toLowerCase() + "_1048576a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_INPUT_HATCH_1048576A[tier], 1)
            .inputItems(ExGTLMachines.NET_LASER_INPUT_HATCH_1048576A[tier], 1)
            .duration(400)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_262144a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_262144A[tier], 1)
            .inputItems(ExGTLMachines.NET_LASER_OUTPUT_HATCH_262144A[tier], 1)
            .duration(400)
            .EUt(GTValues.VA[tier])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tier].toLowerCase() + "_1048576a"), new Object[0])
            .outputItems(ExGTLMachines.NET_ENERGY_OUTPUT_HATCH_1048576A[tier], 1)
            .inputItems(ExGTLMachines.NET_LASER_OUTPUT_HATCH_1048576A[tier], 1)
            .duration(400)
            .EUt(GTValues.VA[tier])
            .save(provider);
      }
   }
}
