// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data.recipe;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.hepdd.gtmthings.GTMThings;
import com.hepdd.gtmthings.data.CustomItems;
import com.hepdd.gtmthings.data.WirelessMachines;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import com.shanhai.integration.ahatch.common.data.AHItems;
import com.shanhai.integration.ahatch.common.data.AHMachines;
import com.shanhai.integration.ahatch.common.data.MachinesConstants;
import com.shanhai.integration.ahatch.common.data.RecipeConstants;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

public class AHRecipes {
   public static void initRecipes(Consumer<FinishedRecipe> provider) {
      for (int tier : GTValues.tiersBetween(0, GTCEuAPI.isHighTier() ? 14 : 8)) {
         if (tier <= 4) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("lock_item_output_bus_" + GTValues.VN[tier].toLowerCase()), new Object[0])
               .outputItems(AHMachines.LOCK_ITEM_OUTPUT_BUS[tier], 1)
               .inputItems(GTMachines.ITEM_EXPORT_BUS[tier], 1)
               .inputItems(GTItems.COVER_ITEM_DETECTOR)
               .duration(100)
               .EUt(GTValues.VA[tier])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("lock_item_output_bus_" + GTValues.VN[tier].toLowerCase()), new Object[0])
               .outputItems(AHMachines.LOCK_ITEM_OUTPUT_BUS[tier], 1)
               .inputItems(GTMachines.ITEM_EXPORT_BUS[tier], 1)
               .inputItems(GTItems.COVER_ITEM_DETECTOR_ADVANCED)
               .duration(200)
               .EUt(GTValues.VA[tier])
               .save(provider);
         }
      }

      for (int tierx : GTValues.tiersBetween(0, GTCEuAPI.isHighTier() ? 14 : 8)) {
         if (tierx >= 4) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_input_8x"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_ITEM_INPUT_BUS_8X[tierx], 1)
               .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 4)
               .inputItems(GTMachines.ITEM_IMPORT_BUS[tierx], 1)
               .inputItems((Supplier)RecipeConstants.CONVEYOR_MODULE.get(tierx), 2)
               .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 2)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
               .duration(300)
               .EUt(GTValues.VA[tierx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_input_16x"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_ITEM_INPUT_BUS_16X[tierx], 1)
               .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 8)
               .inputItems(GTMachines.ITEM_IMPORT_BUS[tierx], 1)
               .inputItems((Supplier)RecipeConstants.CONVEYOR_MODULE.get(tierx), 4)
               .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 4)
               .duration(400)
               .EUt(GTValues.VA[tierx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_output_8x"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_ITEM_OUTPUT_BUS_8X[tierx], 1)
               .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 4)
               .inputItems(GTMachines.ITEM_EXPORT_BUS[tierx], 1)
               .inputItems((Supplier)RecipeConstants.CONVEYOR_MODULE.get(tierx), 2)
               .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 2)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
               .duration(300)
               .EUt(GTValues.VA[tierx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_output_16x"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_ITEM_OUTPUT_BUS_16X[tierx], 1)
               .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 8)
               .inputItems(GTMachines.ITEM_EXPORT_BUS[tierx], 1)
               .inputItems((Supplier)RecipeConstants.CONVEYOR_MODULE.get(tierx), 4)
               .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 4)
               .duration(400)
               .EUt(GTValues.VA[tierx])
               .save(provider);
         }

         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_input_4x"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_ITEM_INPUT_BUS_4X[tierx], 1)
            .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 2)
            .inputItems(GTMachines.ITEM_IMPORT_BUS[tierx], 1)
            .inputItems((Supplier)RecipeConstants.FIELD_GENERATOR.get(tierx), 1)
            .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 1)
            .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
            .duration(200)
            .EUt(GTValues.VA[tierx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_item_bus_output_4x"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_ITEM_OUTPUT_BUS_4X[tierx], 1)
            .inputItems(RecipeConstants.HUGE_CHEST.get(tierx), 2)
            .inputItems(GTMachines.ITEM_EXPORT_BUS[tierx], 1)
            .inputItems((Supplier)RecipeConstants.FIELD_GENERATOR.get(tierx), 1)
            .inputItems((Supplier)RecipeConstants.ROBOT_ARM.get(tierx), 1)
            .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
            .duration(200)
            .EUt(GTValues.VA[tierx])
            .save(provider);
      }

      for (int tierx : GTValues.tiersBetween(0, GTCEuAPI.isHighTier() ? 14 : 8)) {
         if (tierx <= 2) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_input"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_IMPORT_1X[tierx], 1)
               .inputItems(GTMachines.FLUID_IMPORT_HATCH[tierx], 1)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .duration(200)
               .EUt(GTValues.VA[tierx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_output"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_EXPORT_1X[tierx], 1)
               .inputItems(GTMachines.FLUID_EXPORT_HATCH[tierx], 1)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .duration(200)
               .EUt(GTValues.VA[tierx])
               .save(provider);
         } else {
            if (tierx >= 4) {
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_input_8x"), new Object[0])
                  .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_IMPORT_8X[tierx], 1)
                  .inputItems(GTMachines.FLUID_IMPORT_HATCH_4X[tierx], 1)
                  .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 2)
                  .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 2)
                  .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
                  .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
                  .duration(300)
                  .EUt(GTValues.VA[tierx])
                  .save(provider);
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_input_16x"), new Object[0])
                  .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_IMPORT_16X[tierx], 1)
                  .inputItems(GTMachines.FLUID_IMPORT_HATCH_9X[tierx], 1)
                  .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 4)
                  .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 4)
                  .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
                  .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
                  .duration(400)
                  .EUt(GTValues.VA[tierx])
                  .save(provider);
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_output_8x"), new Object[0])
                  .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_EXPORT_8X[tierx], 1)
                  .inputItems(GTMachines.FLUID_EXPORT_HATCH_4X[tierx], 1)
                  .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 2)
                  .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 2)
                  .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
                  .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
                  .duration(300)
                  .EUt(GTValues.VA[tierx])
                  .save(provider);
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_output_16x"), new Object[0])
                  .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_EXPORT_16X[tierx], 1)
                  .inputItems(GTMachines.FLUID_EXPORT_HATCH_9X[tierx], 1)
                  .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 4)
                  .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 4)
                  .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
                  .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
                  .duration(400)
                  .EUt(GTValues.VA[tierx])
                  .save(provider);
            }

            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_input"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_IMPORT_1X[tierx], 1)
               .inputItems(GTMachines.FLUID_IMPORT_HATCH[tierx], 1)
               .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
               .duration(200)
               .EUt(GTValues.VA[tierx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierx].toLowerCase() + "configurable_fluid_hatch_output"), new Object[0])
               .outputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_EXPORT_1X[tierx], 1)
               .inputItems(GTMachines.FLUID_EXPORT_HATCH[tierx], 1)
               .inputItems(RecipeConstants.HUGE_TANK.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.FLUID_REGULATOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.SENSOR.get(tierx), 1)
               .inputItems((Supplier)RecipeConstants.EMITTER.get(tierx), 1)
               .duration(200)
               .EUt(GTValues.VA[tierx])
               .save(provider);
         }
      }

      for (int tierxx : GTValues.tiersBetween(4, GTCEuAPI.isHighTier() ? 14 : 8)) {
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierxx].toLowerCase() + "configurable_dual_hatch_input"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_IMPORT_1P[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_ITEM_INPUT_BUS_8X[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_IMPORT_8X[tierxx], 1)
            .duration(300)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierxx].toLowerCase() + "configurable_dual_hatch_input_16p"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_IMPORT_16P[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_IMPORT_1P[tierxx], 16)
            .inputItems((Supplier)RecipeConstants.FIELD_GENERATOR.get(tierxx), 1)
            .duration(600)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierxx].toLowerCase() + "configurable_dual_hatch_output"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_EXPORT_1P[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_ITEM_OUTPUT_BUS_8X[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_FLUID_HATCH_EXPORT_8X[tierxx], 1)
            .duration(300)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id(GTValues.VN[tierxx].toLowerCase() + "configurable_dual_hatch_output_16p"), new Object[0])
            .outputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_EXPORT_16P[tierxx], 1)
            .inputItems(AHMachines.CONFIGURABLE_DUAL_HATCH_EXPORT_1P[tierxx], 16)
            .inputItems((Supplier)RecipeConstants.FIELD_GENERATOR.get(tierxx), 1)
            .duration(600)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
      }

      for (int tierxx : GTValues.tiersBetween(1, GTCEuAPI.isHighTier() ? 14 : 9)) {
         try {
         final boolean hasHighLaser = tierxx >= 0
               && tierxx < WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_256A.length
               && WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_256A[tierxx] != null;
         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_input_hatch_" + GTValues.VN[14].toLowerCase()))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[14].toLowerCase()), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH[14], 1)
               .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase()), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_output_hatch_" + GTValues.VN[14].toLowerCase()))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[14].toLowerCase()), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH[14], 1)
               .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase()), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_4a"))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_4a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_4A[14], 1)
               .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH_4A[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_2A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_4a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_4A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_4A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_2A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_4a"))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_4a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16A[14], 1)
               .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16A[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_2A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_4a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_4A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_4A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_2A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_16a"))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_16a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_16A[14], 1)
               .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH_16A[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_4A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_16A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_16A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_4A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_16a"))) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_16a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16A[14], 1)
               .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16A[13], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_4A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[14])
               .save(provider);
         } else {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_16A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.HI_AMP_TRANSFORMER_4A[getTierTransformer(tierxx)], 1)
               .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(400)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }

         if (tierxx >= 4) {
            ResourceLocation wireless_input_64 = GTMThings.id(GTValues.VN[tierxx].toLowerCase() + "_64a_wireless_energy_input_hatch");
            ResourceLocation wireless_output_64 = GTMThings.id(GTValues.VN[tierxx].toLowerCase() + "_64a_wireless_energy_output_hatch");
            ItemStack stack = WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_16A[tierxx].asStack(16);
            if (isRegisted(wireless_input_64)) {
               stack = new ItemStack(Objects.requireNonNull((Block)ForgeRegistries.BLOCKS.getValue(wireless_input_64)), 4);
            }

            if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_64a"))) {
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[14].toLowerCase() + "_64a"), new Object[0])
                  .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_64A[14], 1)
                  .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH_64A[13], 16)
                  .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
                  .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
                  .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER_4A.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
                  .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
                  .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
                  .duration(400)
                  .EUt(GTValues.VA[14])
                  .save(provider);
            } else {
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_64a"), new Object[0])
                  .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_64A[tierxx], 1)
                  .inputItems(stack)
                  .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
                  .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
                  .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER_4A.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
                  .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
                  .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
                  .duration(400)
                  .EUt(GTValues.VA[tierxx])
                  .save(provider);
            }

            stack = WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_16A[tierxx].asStack(16);
            if (isRegisted(wireless_output_64)) {
               stack = new ItemStack(Objects.requireNonNull((Block)ForgeRegistries.BLOCKS.getValue(wireless_output_64)), 4);
            }

            if (tierxx == 14 && !isRegistedRecipe(GTMThings.id("wireless_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_64a"))) {
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[14].toLowerCase() + "_64a"), new Object[0])
                  .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_64A[14], 1)
                  .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_64A[13], 16)
                  .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(14)], 1)
                  .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
                  .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER_4A.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
                  .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
                  .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
                  .duration(400)
                  .EUt(GTValues.VA[14])
                  .save(provider);
            } else {
               GTRecipeTypes.ASSEMBLER_RECIPES
                  .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_64a"), new Object[0])
                  .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_64A[tierxx], 1)
                  .inputItems(stack)
                  .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
                  .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
                  .inputItems((Supplier)MachinesConstants.WIRELESS_ENERGY_RECEIVE_COVER_4A.get(getTierWirelessEnergyRecieverCover(tierxx)), 1)
                  .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
                  .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
                  .duration(400)
                  .EUt(GTValues.VA[tierxx])
                  .save(provider);
            }

         // 2026-11-28：EV(4) 档的高电流激光仓在 gtmthings 里【本来就不存在】——
         //   实测 gtmthings 自己的 WIRELESS_ENERGY_INPUT_HATCH_256A = [0:-,1:-,2:-,3:-,4:-,5:+,…,14:+]
         //   （只有 [4] 空），且用户在 JEI 里搜「256安」也确认没有 EV 那两台。
         //   ⇒ 这一档的 8 段激光仓配方【整体跳过】，而不是靠 try/catch 吞异常（那是靠异常控流程）。
         if (hasHighLaser) {
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_256a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_256A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_256A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_256a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_256A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_256A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_1024a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_1024A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_1024A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_1024a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_1024A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_1024A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_4096a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_4096A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_4096A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_4096a"), new Object[0])
               .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_4096A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_4096A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16384a"), new Object[0])
               .outputItems(AHMachines.NET_LASER_INPUT_HATCH_16384A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_16384A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16384a"), new Object[0])
               .outputItems(AHMachines.NET_LASER_OUTPUT_HATCH_16384A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_16384A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_65536a"), new Object[0])
               .outputItems(AHMachines.NET_LASER_INPUT_HATCH_65536A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_INPUT_HATCH_65536A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
            GTRecipeTypes.ASSEMBLER_RECIPES
               .recipeBuilder(GTMAdvancedHatch.id("net_laser_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_65536a"), new Object[0])
               .outputItems(AHMachines.NET_LASER_OUTPUT_HATCH_65536A[tierxx], 1)
               .inputItems(WirelessMachines.WIRELESS_ENERGY_OUTPUT_HATCH_65536A[tierxx], 4)
               .inputItems(GTMachines.WORLD_ACCELERATOR[getTierWorldAccelerator(tierxx)], 1)
               .inputItems(GTMachines.POWER_TRANSFORMER[getTierTransformer(tierxx)], 1)
               .inputItems(GTItems.COVER_ENERGY_DETECTOR_ADVANCED, 1)
               .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
               .duration(800)
               .EUt(GTValues.VA[tierxx])
               .save(provider);
         }
         }
         } catch (Throwable shanhaiTierErr) {
            // 2026-11-28：WirelessMachines（gtmthings）的高电流仓在某些档位是 null，
            // 直接 inputItems(null, n) 会在 asStack(int) 上抛 NPE；而这条链在
            // GTRecipes.recipeAddition 的单个 List.forEach 里跑 ⇒ 一档炸掉会把
            // 【后面所有 addon 的配方】一起中断（＝ JEI 里看不到配方）。
            // ⇒ 逐档兜住：坏档只丢它自己，其余档照常注册。
            GTMAdvancedHatch.LOGGER.warn("[SHANHAI-AHATCH] recipe_tier_skipped tier={} err={}",
                  GTValues.VN[Math.min(tierxx, GTValues.VN.length - 1)], shanhaiTierErr.toString());
         }
      }

      for (int tierxx : AHMachines.NET_HIGH_TIERS2) {
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16384a"), new Object[0])
            .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_16384A[tierxx], 1)
            .inputItems(AHMachines.NET_LASER_INPUT_HATCH_16384A[tierxx], 1)
            .duration(400)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_input_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_65536a"), new Object[0])
            .outputItems(AHMachines.NET_ENERGY_INPUT_HATCH_65536A[tierxx], 1)
            .inputItems(AHMachines.NET_LASER_INPUT_HATCH_65536A[tierxx], 1)
            .duration(400)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_16384a"), new Object[0])
            .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_16384A[tierxx], 1)
            .inputItems(AHMachines.NET_LASER_OUTPUT_HATCH_16384A[tierxx], 1)
            .duration(400)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
         GTRecipeTypes.ASSEMBLER_RECIPES
            .recipeBuilder(GTMAdvancedHatch.id("net_energy_output_hatch_" + GTValues.VN[tierxx].toLowerCase() + "_65536a"), new Object[0])
            .outputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_65536A[tierxx], 1)
            .inputItems(AHMachines.NET_LASER_OUTPUT_HATCH_65536A[tierxx], 1)
            .duration(400)
            .EUt(GTValues.VA[tierxx])
            .save(provider);
      }

      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("tool_net_data_stick"), new Object[0])
         .outputItems(AHItems.TOOL_NET_DATA_STICK, 1)
         .inputItems(GTItems.EPOXY_BOARD, 1)
         .inputItems(CustomTags.EV_CIRCUITS, 1)
         .inputItems(TagPrefix.wireFine, GTMaterials.Electrum, 16)
         .inputItems(TagPrefix.plate, GTMaterials.PolyvinylChloride, 4)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[3])
         .save(provider);
      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("adaptive_net_energy_output_hatch"), new Object[0])
         .outputItems(AHMachines.ADAPTIVE_NET_ENERGY_OUTPUT_HATCH, 1)
         .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH[3], 4)
         .inputItems(GTItems.SENSOR_HV, 4)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_INTERFACE, 1)
         .inputItems(CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_HV_4A, 1)
         .inputItems(GTBlocks.COIL_NICHROME, 1)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[3])
         .save(provider);
      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("adaptive_net_energy_input_hatch"), new Object[0])
         .outputItems(AHMachines.ADAPTIVE_NET_ENERGY_INPUT_HATCH, 1)
         .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH[3], 4)
         .inputItems(GTItems.SENSOR_HV, 4)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_INTERFACE, 1)
         .inputItems(CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_HV_4A, 1)
         .inputItems(GTBlocks.COIL_NICHROME, 1)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[3])
         .save(provider);
      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("adaptive_net_laser_output_hatch"), new Object[0])
         .outputItems(AHMachines.ADAPTIVE_NET_LASER_OUTPUT_HATCH, 1)
         .inputItems(AHMachines.NET_ENERGY_OUTPUT_HATCH_256A[6], 4)
         .inputItems(GTItems.SENSOR_LuV, 4)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_INTERFACE, 1)
         .inputItems(CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LUV_4A, 1)
         .inputItems(GTBlocks.COIL_HSSG, 1)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[5])
         .save(provider);
      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("adaptive_net_laser_input_hatch"), new Object[0])
         .outputItems(AHMachines.ADAPTIVE_NET_LASER_INPUT_HATCH, 1)
         .inputItems(AHMachines.NET_ENERGY_INPUT_HATCH_256A[6], 4)
         .inputItems(GTItems.SENSOR_LuV, 4)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_INTERFACE, 1)
         .inputItems(CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LUV_4A, 1)
         .inputItems(GTBlocks.COIL_HSSG, 1)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[5])
         .save(provider);
      GTRecipeTypes.ASSEMBLER_RECIPES
         .recipeBuilder(GTMAdvancedHatch.id("adaptive_net_energy_terminal"), new Object[0])
         .outputItems(AHMachines.ADAPTIVE_NET_ENERGY_TERMINAL, 1)
         .inputItems(GTItems.SENSOR_HV, 4)
         .inputItems(GTItems.EMITTER_HV, 4)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_INTERFACE, 1)
         .inputItems(WirelessMachines.WIRELESS_ENERGY_MONITOR, 1)
         .inputFluids(GTMaterials.SolderingAlloy.getFluid(576L))
         .duration(400)
         .EUt(GTValues.VA[3])
         .save(provider);
   }

   public static int getTierWorldAccelerator(int tier) {
      if (tier <= 2) {
         tier = 2;
      }

      if (tier >= 8) {
         tier = 8;
      }

      return tier;
   }

   public static int getTierWirelessEnergyRecieverCover(int tier) {
      if (tier <= 1) {
         tier = 1;
      }

      if (tier >= 13) {
         tier = 13;
      }

      return tier - 1;
   }

   public static int getTierTransformer(int tier) {
      if (tier >= 13) {
         tier = 13;
      }

      return tier;
   }

   private static boolean isRegisted(ResourceLocation name) {
      return ForgeRegistries.BLOCKS.containsKey(name);
   }

   private static boolean isRegistedRecipe(ResourceLocation recipe_name) {
      return ForgeRegistries.RECIPE_SERIALIZERS.containsKey(recipe_name);
   }
}
