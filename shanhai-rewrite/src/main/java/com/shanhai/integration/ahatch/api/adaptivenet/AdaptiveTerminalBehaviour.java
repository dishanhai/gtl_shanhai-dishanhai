// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.shanhai.integration.ahatch.common.data.AHMachines;
import com.shanhai.integration.ahatch.common.data.recipe.AHCustomTags;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;

public class AdaptiveTerminalBehaviour {
   public static final List<ItemStack> ALL_NET_ENERGY_OUTPUT_HATCH_ITEM_LIST = AHMachines.ALL_NET_ENERGY_OUTPUT_HATCH
      .stream()
      .filter(Objects::nonNull)
      .<ItemStack>map(MachineDefinition::asStack)
      .toList();
   public static final List<ItemStack> ALL_NET_ENERGY_INPUT_HATCH_ITEM_LIST = AHMachines.ALL_NET_ENERGY_INPUT_HATCH
      .stream()
      .filter(Objects::nonNull)
      .<ItemStack>map(MachineDefinition::asStack)
      .toList();
   public static final List<ItemStack> ALL_NET_LASER_OUTPUT_HATCH_ITEM_LIST = AHMachines.ALL_NET_LASER_OUTPUT_HATCH
      .stream()
      .filter(Objects::nonNull)
      .<ItemStack>map(MachineDefinition::asStack)
      .toList();
   public static final List<ItemStack> ALL_NET_LASER_INPUT_HATCH_ITEM_LIST = AHMachines.ALL_NET_LASER_INPUT_HATCH
      .stream()
      .filter(Objects::nonNull)
      .<ItemStack>map(MachineDefinition::asStack)
      .toList();

   public static boolean isNetEnergyOutputHatch(ItemStack itemStack) {
      return itemStack != null && !itemStack.isEmpty()
         ? hasItem(ALL_NET_ENERGY_OUTPUT_HATCH_ITEM_LIST, itemStack) || itemStack.is(AHCustomTags.ADAPTIVE_NET_ENERGY_OUT)
         : false;
   }

   public static boolean isNetEnergyInputHatch(ItemStack itemStack) {
      return itemStack != null && !itemStack.isEmpty()
         ? hasItem(ALL_NET_ENERGY_INPUT_HATCH_ITEM_LIST, itemStack) || itemStack.is(AHCustomTags.ADAPTIVE_NET_ENERGY_IN)
         : false;
   }

   public static boolean isNetLaserOutputHatch(ItemStack itemStack) {
      return itemStack != null && !itemStack.isEmpty()
         ? hasItem(ALL_NET_LASER_OUTPUT_HATCH_ITEM_LIST, itemStack) || itemStack.is(AHCustomTags.ADAPTIVE_NET_LASER_OUT)
         : false;
   }

   public static boolean isNetLaserInputHatch(ItemStack itemStack) {
      return itemStack != null && !itemStack.isEmpty()
         ? hasItem(ALL_NET_LASER_INPUT_HATCH_ITEM_LIST, itemStack) || itemStack.is(AHCustomTags.ADAPTIVE_NET_LASER_IN)
         : false;
   }

   public static boolean isAnyTag(ItemStack itemStack) {
      return itemStack.is(AHCustomTags.ADAPTIVE_NET_ENERGY_OUT)
         || itemStack.is(AHCustomTags.ADAPTIVE_NET_ENERGY_IN)
         || itemStack.is(AHCustomTags.ADAPTIVE_NET_LASER_OUT)
         || itemStack.is(AHCustomTags.ADAPTIVE_NET_LASER_IN);
   }

   private static boolean hasItem(List<ItemStack> itemList, ItemStack itemStack) {
      for (ItemStack item : itemList) {
         if (item.is(itemStack.getItem())) {
            return true;
         }
      }

      return false;
   }
}
