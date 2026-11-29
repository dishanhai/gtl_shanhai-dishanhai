// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.util.UUID;
import javax.annotation.Nonnull;
import org.jetbrains.annotations.Nullable;

public class AdaptiveSlave {
   private final INetEndpoint host;
   private INetEndpoint master;
   private long frequency;
   @Nullable
   private UUID uuid;
   private String type;
   private boolean shutdown = true;

   public AdaptiveSlave(@Nonnull INetEndpoint host, @Nonnull String type) {
      this.host = host;
      this.type = type;
   }

   public boolean setUUIDAndFrequency(UUID uuid, long frequency) {
      if (this.uuid == uuid && this.frequency == frequency) {
         return false;
      } else {
         this.uuid = uuid;
         this.frequency = frequency;
         this.updateStatus();
         return !this.shutdown;
      }
   }

   public boolean isConnected() {
      return !this.shutdown;
   }

   public void updateStatus() {
      if (!this.host.isEndpointRemoved() && this.frequency != 0L) {
         if (!this.syncData()) {
            this.master = NetMasterRegistry.get(this.type, this.frequency, this.uuid);
            this.syncData();
         }
      }
   }

   private boolean syncData() {
      boolean flag = false;
      this.shutdown = false;
      this.shutdown = this.master == null || this.master.isEndpointRemoved();
      if (!this.shutdown) {
         flag = this.host.encodeData(this.master.getData().get());
      }

      return flag;
   }

   public long getFrequency() {
      return this.frequency;
   }

   public void setUuid(@Nullable final UUID uuid) {
      this.uuid = uuid;
   }
}
