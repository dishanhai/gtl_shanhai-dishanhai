// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nonnull;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

public class NetMasterRegistry {
   public static final Map<NetKey, WeakReference<INetEndpoint>> MASTERS = new HashMap<>();

   private NetMasterRegistry() {
   }

   public static synchronized boolean hasRegistered(@Nonnull String type, long frequency, @Nullable UUID uuid) {
      NetKey netKey = new NetKey(type, frequency, uuid);
      cleanupIfCleared(netKey);
      WeakReference<INetEndpoint> existing = MASTERS.get(netKey);
      INetEndpoint existingVal = existing == null ? null : existing.get();
      return existingVal != null && !existingVal.isEndpointRemoved();
   }

   public static synchronized boolean register(@Nonnull String type, long frequency, @Nullable UUID uuid, INetEndpoint endpoint) {
      if (frequency == 0L) {
         return false;
      } else if (hasRegistered(type, frequency, uuid)) {
         return false;
      } else {
         NetKey netKey = new NetKey(type, frequency, uuid);
         MASTERS.put(netKey, new WeakReference<>(endpoint));
         return true;
      }
   }

   public static synchronized void unregister(@Nonnull String type, long frequency, @Nullable UUID uuid, INetEndpoint endpoint) {
      if (frequency != 0L) {
         NetKey netKey = new NetKey(type, frequency, uuid);
         WeakReference<INetEndpoint> ref = MASTERS.get(netKey);
         if (ref != null) {
            INetEndpoint cur = ref.get();
            if (cur == null || cur == endpoint) {
               MASTERS.remove(netKey);
            }
         }
      }
   }

   public static synchronized INetEndpoint get(@Nonnull String type, long frequency, @Nullable UUID uuid) {
      if (frequency == 0L) {
         return null;
      } else {
         NetKey netKey = new NetKey(type, frequency, uuid);
         cleanupIfCleared(netKey);
         WeakReference<INetEndpoint> ref = MASTERS.get(netKey);
         return ref == null ? null : ref.get();
      }
   }

   public static synchronized CompoundTag getData(@Nonnull String type, long frequency, @Nullable UUID uuid) {
      if (frequency == 0L) {
         return null;
      } else {
         NetKey netKey = new NetKey(type, frequency, uuid);
         cleanupIfCleared(netKey);
         return MASTERS.get(netKey).get() != null ? Objects.requireNonNull(MASTERS.get(netKey).get()).getData().get() : null;
      }
   }

   public static void cleanupIfCleared(NetKey netKey) {
      WeakReference<INetEndpoint> ref = MASTERS.get(netKey);
      if (ref != null && ref.get() == null) {
         MASTERS.remove(netKey);
      }
   }
}
