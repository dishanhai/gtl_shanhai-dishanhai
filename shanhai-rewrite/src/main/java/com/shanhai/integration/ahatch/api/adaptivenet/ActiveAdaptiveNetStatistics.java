// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nonnull;
import joptsimple.internal.Strings;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ActiveAdaptiveNetStatistics {
   public static final HashMap<ActiveAdaptiveNetStatistics.StatisticsKey, Set<Vec3>> activeAdaptiveNetSet = new HashMap<>();

   private ActiveAdaptiveNetStatistics() {
   }

   public static synchronized boolean existOrCleared(@Nonnull String type, long frequency, @Nullable UUID uuid, String special) {
      boolean exists = NetMasterRegistry.hasRegistered(type, frequency, uuid);
      if (!exists) {
         activeAdaptiveNetSet.remove(new ActiveAdaptiveNetStatistics.StatisticsKey(type, frequency, uuid, special));
      }

      return exists;
   }

   public static synchronized boolean increment(@Nonnull String type, long frequency, @Nullable UUID uuid, String special, Vec3i location) {
      if (frequency == 0L) {
         return false;
      } else if (!existOrCleared(type, frequency, uuid, special)) {
         return false;
      } else {
         ActiveAdaptiveNetStatistics.StatisticsKey statisticsKey = new ActiveAdaptiveNetStatistics.StatisticsKey(type, frequency, uuid, special);
         if (activeAdaptiveNetSet.containsKey(statisticsKey) && activeAdaptiveNetSet.get(statisticsKey) instanceof HashSet<Vec3> set) {
            set.add(Vec3.atLowerCornerOf(location));
         } else {
            HashSet<Vec3> set = new HashSet<>();
            set.add(Vec3.atLowerCornerOf(location));
            activeAdaptiveNetSet.put(statisticsKey, set);
         }

         return true;
      }
   }

   public static synchronized boolean decrement(@Nonnull String type, long frequency, @Nullable UUID uuid, String special, Vec3i location) {
      if (frequency == 0L) {
         return false;
      } else if (!existOrCleared(type, frequency, uuid, special)) {
         return false;
      } else {
         ActiveAdaptiveNetStatistics.StatisticsKey statisticsKey = new ActiveAdaptiveNetStatistics.StatisticsKey(type, frequency, uuid, special);
         return activeAdaptiveNetSet.containsKey(statisticsKey)
            && activeAdaptiveNetSet.get(statisticsKey) instanceof HashSet<Vec3> set
            && set.remove(Vec3.atLowerCornerOf(location));
      }
   }

   public static synchronized int getNum(@Nonnull String type, long frequency, @Nullable UUID uuid, String special) {
      if (frequency == 0L) {
         return 0;
      } else {
         if (existOrCleared(type, frequency, uuid, special)) {
            ActiveAdaptiveNetStatistics.StatisticsKey statisticsKey = new ActiveAdaptiveNetStatistics.StatisticsKey(type, frequency, uuid, special);
            if (activeAdaptiveNetSet.containsKey(statisticsKey) && activeAdaptiveNetSet.get(statisticsKey) instanceof HashSet<Vec3> set) {
               return set.size();
            }
         }

         return 0;
      }
   }

   public record StatisticsKey(@Nonnull String type, long freq, UUID owner, String special) {
      @NotNull
      @Override
      public String toString() {
         return "$" + (Strings.isNullOrEmpty(this.type) ? "empty" : this.type) + "#" + this.freq + "@" + this.owner + "*" + this.special;
      }

      public CompoundTag toTag() {
         CompoundTag tag = new CompoundTag();
         tag.putString("type", this.type);
         tag.putLong("adaptive_net_frequency", this.freq);
         tag.putUUID("adaptive_net_uuid", this.owner);
         tag.putString("special", this.special);
         return tag;
      }

      @Override
      public boolean equals(Object object) {
         if (this == object) {
            return true;
         } else {
            return !(object instanceof ActiveAdaptiveNetStatistics.StatisticsKey st)
               ? false
               : st.type.equals(this.type) && st.freq == this.freq && st.owner.equals(this.owner) && st.special.equals(this.special);
         }
      }
   }
}
