// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.util;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.mojang.datafixers.util.Pair;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import java.util.stream.Collectors;

public class SortedEntriesStorage {
   private static List<Entry<Pair<UUID, MetaMachine>, BigDecimal>> sortedEntries = null;

   public static List<Entry<Pair<UUID, MetaMachine>, BigDecimal>> getSortedEntries(Long offsetTimer) {
      if (sortedEntries == null || offsetTimer % 20L == 0L) {
         WeakHashMap<Pair<UUID, MetaMachine>, BigDecimal> machineData = MachineDataStorage.getConvertedData();
         sortedEntries = machineData.entrySet().stream().filter(entry -> entry.getKey() != null).sorted((e1, e2) -> {
            BigDecimal v1 = e1.getValue();
            BigDecimal v2 = e2.getValue();
            if (v1.compareTo(BigDecimal.ZERO) >= 0 && v2.compareTo(BigDecimal.ZERO) >= 0) {
               return v2.compareTo(v1);
            } else if (v1.compareTo(BigDecimal.ZERO) < 0 && v2.compareTo(BigDecimal.ZERO) < 0) {
               return v1.compareTo(v2);
            } else {
               return v1.compareTo(BigDecimal.ZERO) >= 0 ? -1 : 1;
            }
         }).collect(Collectors.toList());
         machineData.clear();
      }

      return sortedEntries;
   }

   public static void setSortedEntries(final List<Entry<Pair<UUID, MetaMachine>, BigDecimal>> sortedEntries) {
      SortedEntriesStorage.sortedEntries = sortedEntries;
   }
}
