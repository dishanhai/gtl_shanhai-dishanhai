// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

public class AdaptiveMaster {
   private final INetEndpoint host;
   private final String type;
   private long frequency;
   private boolean registered;
   @Nullable
   private UUID uuid;

   public AdaptiveMaster(INetEndpoint host, String type) {
      this.host = host;
      this.type = type;
   }

   public boolean setUUIDAndFrequency(UUID uuid, long frequency) {
      boolean result = false;
      if (this.uuid != uuid || this.frequency != frequency) {
         if (this.registered) {
            this.unregister();
         }

         this.uuid = uuid;
         this.frequency = frequency;
      }

      if (!this.host.isEndpointRemoved()) {
         if (!this.registered) {
            result = this.register();
         }
      } else if (this.registered) {
         this.unregister();
      }

      return result;
   }

   public boolean register() {
      if (this.frequency == 0L) {
         return false;
      } else {
         boolean ok = NetMasterRegistry.register(this.type, this.frequency, this.uuid, this.host);
         this.registered = ok;
         return ok;
      }
   }

   public void unregister() {
      if (this.registered && this.frequency != 0L) {
         NetMasterRegistry.unregister(this.type, this.frequency, this.uuid, this.host);
         this.registered = false;
      }
   }

   public void onUnloadOrRemove() {
      this.unregister();
   }

   public long getFrequency() {
      return this.frequency;
   }

   public boolean isRegistered() {
      return this.registered;
   }

   public void setRegistered(final boolean registered) {
      this.registered = registered;
   }
}
