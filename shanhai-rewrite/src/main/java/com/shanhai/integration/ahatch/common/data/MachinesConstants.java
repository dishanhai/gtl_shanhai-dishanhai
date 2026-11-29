// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.hepdd.gtmthings.data.CustomItems;
import com.tterrag.registrate.util.entry.ItemEntry;
import java.util.List;
import java.util.UUID;

public final class MachinesConstants {
   public static final boolean debugGUI = false;
   public static final UUID UUID_ZERO = new UUID(0L, 0L);
   public static final int MOUSE_LEFT_CLICK_ACTION_ID = 1;
   public static final int MOUSE_RIGHT_CLICK_ACTION_ID = 2;
   public static final int MOUSE_MIDDLE_CLICK_ACTION_ID = 3;
   public static final int SCROLL_ACTION_ID = 65537;
   public static List<ItemEntry<ComponentItem>> WIRELESS_ENERGY_RECEIVE_COVER = List.of(
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_MV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_HV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_EV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_IV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LUV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_ZPM,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UHV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UEV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UIV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UXV,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_OPV
   );
   public static List<ItemEntry<ComponentItem>> WIRELESS_ENERGY_RECEIVE_COVER_4A = List.of(
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_MV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_HV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_EV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_IV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_LUV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_ZPM_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UHV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UEV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UIV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_UXV_4A,
      CustomItems.WIRELESS_ENERGY_RECEIVE_COVER_OPV_4A
   );

   private MachinesConstants() {
   }

   public static int getLockItemOutputBusSlotRow(int tier) {
      return 1 + Math.min(9, 2 * tier);
   }

   public static int getLockItemOutputBusSlotCol(int tier) {
      return 1 + Math.min(9, tier);
   }

   public static int getLockItemOutputBusSlot(int tier) {
      return getLockItemOutputBusSlotRow(tier) * getLockItemOutputBusSlotCol(tier);
   }

   public static long getMaxCapacity(IO io, long amps, long voltage) {
      long capacity = 9223372036854775806L;
      if (io == IO.OUT) {
         if (amps < Long.MAX_VALUE / voltage / 128L) {
            capacity = voltage * 64L * amps;
         }
      } else if (amps < Long.MAX_VALUE / voltage / 32L) {
         capacity = voltage * 16L * amps;
      }

      return capacity;
   }
}
