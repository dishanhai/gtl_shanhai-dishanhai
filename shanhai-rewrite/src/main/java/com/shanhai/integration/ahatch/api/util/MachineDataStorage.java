// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.util;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.mojang.datafixers.util.Pair;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.WeakHashMap;

public class MachineDataStorage {
   private static WeakHashMap<Pair<UUID, MetaMachine>, BigDecimal> convertedData = new WeakHashMap<>();

   public static void put(Pair<UUID, MetaMachine> key, BigDecimal value) {
      convertedData.put(key, value);
   }

   public static BigDecimal get(Pair<UUID, MetaMachine> key) {
      return convertedData.get(key);
   }

   public static WeakHashMap<Pair<UUID, MetaMachine>, BigDecimal> getConvertedData() {
      return convertedData;
   }

   public static void setConvertedData(final WeakHashMap<Pair<UUID, MetaMachine>, BigDecimal> convertedData) {
      MachineDataStorage.convertedData = convertedData;
   }
}
